package com.lagradost.cloudstream4.desktop

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.lagradost.cloudstream3.USER_AGENT
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.PointerByReference
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.SwingUtilities

/**
 * Embedded libmpv player using the software render API.
 *
 * Video frames are rendered into a native RGBA buffer on a dedicated render
 * thread, wrapped as a Skia raster image and delivered to Compose through
 * [onFrame]. mpv is configured with `vo=libmpv`, `config=no` and
 * `hwdec=no` so it never opens its own window.
 */
class MpvController(
    private val link: ExtractorLink,
    private val onFrame: (ImageBitmap) -> Unit,
    private val onError: (String) -> Unit,
    private val onEnded: () -> Unit = {},
    private val renderWidth: Int = DEFAULT_RENDER_WIDTH,
    private val renderHeight: Int = DEFAULT_RENDER_HEIGHT,
) {
    data class Snapshot(
        val position: Double,
        val duration: Double,
        val paused: Boolean,
        val eof: Boolean,
        val volume: Double,
    )

    private val lib = LibMpv.libraryOrThrow()
    private val mpv: Pointer = lib.mpv_create() ?: throw IllegalStateException("mpv_create() failed")

    private val pixelStride = renderWidth * 4
    private val pixels = Memory(pixelStride.toLong() * renderHeight)
    private val sizeMemory = Memory(8).also {
        it.setInt(0, renderWidth)
        it.setInt(4, renderHeight)
    }
    private val formatMemory = nativeString("rgb0")
    private val strideMemory = Memory(Native.SIZE_T_SIZE.toLong()).also {
        if (Native.SIZE_T_SIZE == 8) it.setLong(0, pixelStride.toLong()) else it.setInt(0, pixelStride)
    }
    private val renderParams = buildParams(
        listOf(
            PARAM_SW_SIZE to sizeMemory,
            PARAM_SW_FORMAT to formatMemory,
            PARAM_SW_STRIDE to strideMemory,
            PARAM_SW_POINTER to pixels,
        )
    )
    private val imageInfo = ImageInfo(
        renderWidth,
        renderHeight,
        ColorType.RGB_888X,
        ColorAlphaType.OPAQUE,
    )

    private val renderCtx: Pointer
    private val released = AtomicBoolean(false)
    private val renderRequested = AtomicBoolean(false)
    private val renderScheduled = AtomicBoolean(false)
    private val updateCallback = RenderUpdateCallback { requestRender() }

    private val renderExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "cloudstream-mpv-render").apply { isDaemon = true }
    }
    private val controlExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "cloudstream-mpv-control").apply { isDaemon = true }
    }
    private val eventExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "cloudstream-mpv-events").apply { isDaemon = true }
    }

    init {
        try {
            configureOptions()
            val initCode = lib.mpv_initialize(mpv)
            if (initCode < 0) {
                throw IllegalStateException("mpv_initialize failed: ${errorString(initCode)}")
            }

            val result = PointerByReference()
            val apiType = nativeString("sw")
            val createParams = buildParams(listOf(PARAM_API_TYPE to apiType))
            val createCode = lib.mpv_render_context_create(result, mpv, createParams)
            if (createCode < 0) {
                throw IllegalStateException("mpv_render_context_create failed: ${errorString(createCode)}")
            }
            renderCtx = result.value ?: throw IllegalStateException("mpv render context is null")

            lib.mpv_request_log_messages(mpv, "error")
            lib.mpv_render_context_set_update_callback(renderCtx, updateCallback, null)
            eventExecutor.execute { eventLoop() }
            controlExecutor.execute {
                runCatching { loadFile() }.onFailure { fail("Failed to open stream: ${it.message}") }
            }
        } catch (t: Throwable) {
            released.set(true)
            runCatching { lib.mpv_terminate_destroy(mpv) }
            throw RuntimeException(t.message ?: "Failed to start libmpv", t)
        }
    }

    fun snapshot(): Snapshot = Snapshot(
        position = getDouble("time-pos").coerceAtLeast(0.0),
        duration = getDouble("duration").coerceAtLeast(0.0),
        paused = getFlag("pause"),
        eof = getFlag("eof-reached"),
        volume = getDouble("volume").takeIf { it.isFinite() } ?: 100.0,
    )

    fun setPaused(paused: Boolean) = runControl {
        lib.mpv_set_property_string(mpv, "pause", if (paused) "yes" else "no")
    }

    fun setVolume(volume: Int) = runControl {
        lib.mpv_set_property_string(mpv, "volume", volume.coerceIn(0, 100).toString())
    }

    fun seekTo(seconds: Double) = runControl {
        command("seek", seconds.coerceAtLeast(0.0).toString(), "absolute")
    }

    fun replay() {
        runControl { command("seek", "0", "absolute") }
        setPaused(false)
    }

    fun release() {
        if (!released.compareAndSet(false, true)) return
        runCatching { lib.mpv_render_context_set_update_callback(renderCtx, null, null) }
        val freeFuture = runCatching {
            renderExecutor.submit { runCatching { lib.mpv_render_context_free(renderCtx) } }
        }.getOrNull()
        runCatching { freeFuture?.get(2, TimeUnit.SECONDS) }
        renderExecutor.shutdownNow()
        controlExecutor.shutdownNow()
        runCatching { lib.mpv_terminate_destroy(mpv) }
        eventExecutor.shutdownNow()
    }

    private fun configureOptions() {
        setOption("vo", "libmpv")
        setOption("config", "no")
        setOption("terminal", "no")
        setOption("osc", "no")
        setOption("input-default-bindings", "no")
        setOption("input-vo-keyboard", "no")
        setOption("video-timing-offset", "0")
        setOption("hwdec", "no")
        setOption("keep-open", "no")
        // mpv's yt-dlp hook can fail on direct HLS/video URLs (e.g. Beeg m3u8)
        // and abort loading; links are already resolved by CloudStream providers.
        setOption("ytdl", "no")
        setOption("msg-level", "all=error")
        setOption("audio-client-name", "CloudStream")

        val headers = link.getAllHeaders().toMutableMap()
        val userAgent = headers.entries
            .firstOrNull { it.key.equals("user-agent", ignoreCase = true) }
            ?.value
            ?: USER_AGENT
        val referer = headers.entries
            .firstOrNull { it.key.equals("referer", ignoreCase = true) }
            ?.value
            ?: link.referer
        val extraHeaders = headers.filterKeys {
            !it.equals("user-agent", ignoreCase = true) && !it.equals("referer", ignoreCase = true)
        }

        setOption("user-agent", userAgent)
        if (referer.isNotBlank()) {
            setOption("referrer", referer)
        }
        if (extraHeaders.isNotEmpty()) {
            val fields = extraHeaders.entries.joinToString(",") { (key, value) ->
                "$key: ${value.replace(",", " ")}"
            }
            setOption("http-header-fields", fields)
        }
    }

    private fun setOption(name: String, value: String) {
        lib.mpv_set_option_string(mpv, name, value)
    }

    private fun loadFile() {
        val url = link.url.let { raw ->
            if (raw.startsWith("file:/") && !raw.startsWith("file:///")) {
                "file:///" + raw.removePrefix("file:/").trimStart('/')
            } else {
                raw
            }
        }
        val code = command("loadfile", url)
        if (code < 0) {
            fail("Failed to open stream: ${errorString(code)}")
        }
    }

    private fun command(vararg args: String): Int {
        val encoded = args.map { (it + "\u0000").toByteArray(Charsets.UTF_8) }
        val buffers = encoded.map { bytes ->
            Memory(bytes.size.toLong()).also { memory -> memory.write(0, bytes, 0, bytes.size) }
        }
        val pointerArray = Memory(Native.POINTER_SIZE.toLong() * (args.size + 1))
        pointerArray.clear()
        buffers.forEachIndexed { index, buffer ->
            pointerArray.setPointer(Native.POINTER_SIZE.toLong() * index, buffer)
        }
        return lib.mpv_command(mpv, pointerArray)
    }

    private fun runControl(block: () -> Unit) {
        if (released.get()) return
        runCatching {
            controlExecutor.execute {
                if (!released.get()) runCatching(block)
            }
        }
    }

    private fun requestRender() {
        if (released.get()) return
        renderRequested.set(true)
        if (renderScheduled.compareAndSet(false, true)) {
            runCatching {
                renderExecutor.execute {
                    try {
                        while (!released.get() && renderRequested.getAndSet(false)) {
                            renderFrame()
                        }
                    } finally {
                        renderScheduled.set(false)
                        if (!released.get() && renderRequested.get()) requestRender()
                    }
                }
            }.onFailure { renderScheduled.set(false) }
        }
    }

    private fun renderFrame() {
        if (released.get()) return
        val ctx = renderCtx
        val flags = lib.mpv_render_context_update(ctx)
        if (flags and RENDER_UPDATE_FRAME == 0L) return
        val code = lib.mpv_render_context_render(ctx, renderParams)
        if (code < 0) {
            fail("Render failed: ${errorString(code)}")
            return
        }
        lib.mpv_render_context_report_swap(ctx)
        val bytes = pixels.getByteArray(0, pixelStride * renderHeight)
        val image = Image.makeRaster(imageInfo, bytes, pixelStride)
        val bitmap = image.toComposeImageBitmap()
        if (!released.get()) {
            SwingUtilities.invokeLater {
                if (!released.get()) onFrame(bitmap)
            }
        }
    }

    private fun eventLoop() {
        while (!released.get()) {
            val event = lib.mpv_wait_event(mpv, 0.25) ?: continue
            when (event.getInt(0)) {
                EVENT_SHUTDOWN -> break
                EVENT_LOG_MESSAGE -> {
                    val data = event.getPointer(EVENT_DATA_OFFSET) ?: continue
                    val prefix = data.getPointer(0)?.getString(0, "UTF-8") ?: "mpv"
                    val text = data.getPointer(16)?.getString(0, "UTF-8")?.trim() ?: continue
                    System.err.println("$prefix: $text")
                }
                EVENT_END_FILE -> {
                    val error = event.getInt(4)
                    val data = event.getPointer(EVENT_DATA_OFFSET)
                    val reason = data?.getInt(0) ?: END_FILE_REASON_EOF
                    val endError = data?.getInt(4) ?: error
                    when (reason) {
                        END_FILE_REASON_EOF -> SwingUtilities.invokeLater {
                            if (!released.get()) onEnded()
                        }

                        END_FILE_REASON_ERROR -> fail("Playback error: ${errorString(endError)}")
                        else -> Unit
                    }
                }

                else -> Unit
            }
        }
    }

    private fun getDouble(name: String): Double {
        val buffer = Memory(8)
        val code = lib.mpv_get_property(mpv, name, FORMAT_DOUBLE, buffer)
        return if (code >= 0) buffer.getDouble(0) else 0.0
    }

    private fun getFlag(name: String): Boolean {
        val buffer = Memory(4)
        val code = lib.mpv_get_property(mpv, name, FORMAT_FLAG, buffer)
        return code >= 0 && buffer.getInt(0) != 0
    }

    private fun fail(message: String) {
        if (released.get()) return
        SwingUtilities.invokeLater {
            if (!released.get()) onError(message)
        }
    }

    private fun errorString(code: Int): String =
        lib.mpv_error_string(code)?.takeIf { it.isNotBlank() } ?: "mpv error $code"

    private fun nativeString(value: String): Memory {
        val bytes = (value + "\u0000").toByteArray(Charsets.UTF_8)
        return Memory(bytes.size.toLong()).also { it.write(0, bytes, 0, bytes.size) }
    }

    private fun buildParams(entries: List<Pair<Int, Pointer>>): Memory {
        val alignment = Native.POINTER_SIZE
        val stride = alignment + Native.POINTER_SIZE
        val memory = Memory(stride.toLong() * (entries.size + 1))
        memory.clear()
        entries.forEachIndexed { index, (type, data) ->
            val base = stride.toLong() * index
            memory.setInt(base, type)
            memory.setPointer(base + alignment, data)
        }
        return memory
    }

    companion object {
        const val DEFAULT_RENDER_WIDTH = 960
        const val DEFAULT_RENDER_HEIGHT = 540

        private const val PARAM_API_TYPE = 1
        private const val PARAM_SW_SIZE = 17
        private const val PARAM_SW_FORMAT = 18
        private const val PARAM_SW_STRIDE = 19
        private const val PARAM_SW_POINTER = 20
        private const val FORMAT_FLAG = 3
        private const val FORMAT_DOUBLE = 5
        private const val RENDER_UPDATE_FRAME = 1L
        private const val EVENT_SHUTDOWN = 1
        private const val EVENT_LOG_MESSAGE = 2
        private const val EVENT_END_FILE = 7
        private const val END_FILE_REASON_EOF = 0
        private const val END_FILE_REASON_ERROR = 4
        private const val EVENT_DATA_OFFSET = 16L
    }
}
