package com.lagradost.cloudstream4.desktop

import com.lagradost.cloudstream4.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.SocketChannel
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID

internal fun defaultDiscordSocketPaths(): List<Path> {
    val bases = LinkedHashSet<Path>()
    fun addBase(value: String?) {
        if (!value.isNullOrBlank()) bases.add(Path.of(value))
    }

    val runtimeDir = System.getenv("XDG_RUNTIME_DIR")
    addBase(runtimeDir)
    addBase(runtimeDir?.let { "$it/app/com.discordapp.Discord" })
    addBase(runtimeDir?.let { "$it/app/com.discordapp.DiscordCanary" })
    addBase(runtimeDir?.let { "$it/snap.discord" })
    addBase(System.getenv("TMPDIR") ?: System.getenv("TMP") ?: System.getenv("TEMP"))
    addBase("/tmp")
    val uid = runCatching {
        Files.getAttribute(Path.of("/proc/self"), "unix:uid") as? Int
    }.getOrNull()
    if (uid != null) {
        addBase("/run/user/$uid")
        addBase("/run/user/$uid/app/com.discordapp.Discord")
    }

    return bases.flatMap { base -> (0..9).map { base.resolve("discord-ipc-$it") } }.distinct()
}

/** Minimal Discord IPC client over Unix domain sockets. */
internal class DiscordIpcClient(
    private val socketPaths: List<Path> = defaultDiscordSocketPaths(),
) {
    private var channel: SocketChannel? = null

    @Volatile
    private var connected = false

    private val ioLock = Any()

    fun isConnected(): Boolean = connected && channel?.isOpen == true

    fun connect(clientId: String): Boolean = synchronized(ioLock) {
        if (isConnected()) return true
        closeLocked()

        for (path in socketPaths) {
            if (!Files.exists(path)) continue
            var candidate: SocketChannel? = null
            try {
                candidate = SocketChannel.open(StandardProtocolFamily.UNIX)
                candidate.connect(UnixDomainSocketAddress.of(path))
                val handshake = buildJsonObject {
                    put("v", 1)
                    put("client_id", clientId)
                }.toString()
                if (!writeFrame(candidate, OP_HANDSHAKE, handshake)) {
                    candidate.close()
                    continue
                }
                val response = readFrame(candidate)
                if (response != null && response.contains("READY", ignoreCase = true)) {
                    channel = candidate
                    connected = true
                    startReader(candidate)
                    return true
                }
                candidate.close()
            } catch (_: Throwable) {
                runCatching { candidate?.close() }
            }
        }
        false
    }

    fun sendActivity(activity: JsonObject): Boolean = synchronized(ioLock) {
        val ch = channel ?: return false
        if (!ch.isOpen) {
            connected = false
            return false
        }
        val puzzle = buildJsonObject {
            put("cmd", "SET_ACTIVITY")
            putJsonObject("args") {
                put("pid", ProcessHandle.current().pid())
                put("activity", activity)
            }
            put("nonce", UUID.randomUUID().toString())
        }.toString()
        val ok = writeFrame(ch, OP_FRAME, puzzle)
        if (!ok) {
            connected = false
            runCatching { ch.close() }
            channel = null
        }
        ok
    }

    fun clearActivity(): Boolean = synchronized(ioLock) {
        val ch = channel ?: return false
        if (!ch.isOpen) return false
        val payload = buildJsonObject {
            put("cmd", "SET_ACTIVITY")
            putJsonObject("args") {
                put("pid", ProcessHandle.current().pid())
                put("activity", JsonNull)
            }
            put("nonce", UUID.randomUUID().toString())
        }.toString()
        writeFrame(ch, OP_FRAME, payload)
    }

    fun close() = synchronized(ioLock) {
        closeLocked()
    }

    private fun closeLocked() {
        connected = false
        val ch = channel
        channel = null
        if (ch != null) {
            runCatching { writeFrame(ch, OP_CLOSE, "{}") }
            runCatching { ch.close() }
        }
    }

    private fun startReader(ch: SocketChannel) {
        Thread({
            try {
                while (ch.isOpen && connected) {
                    readFrame(ch) ?: break
                }
            } catch (_: Throwable) {
            } finally {
                if (channel === ch) {
                    connected = false
                    runCatching { ch.close() }
                    channel = null
                }
            }
        }, "cloudstream-discord-rpc-reader").apply {
            isDaemon = true
            start()
        }
    }

    private fun writeFrame(ch: SocketChannel, opcode: Int, json: String): Boolean = runCatching {
        val payload = json.toByteArray(Charsets.UTF_8)
        val buffer = ByteBuffer.allocate(8 + payload.size).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(opcode)
        buffer.putInt(payload.size)
        buffer.put(payload)
        buffer.flip()
        while (buffer.hasRemaining()) {
            ch.write(buffer)
        }
        true
    }.getOrDefault(false)

    private fun readFrame(ch: SocketChannel): String? = runCatching {
        val header = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        while (header.hasRemaining()) {
            if (ch.read(header) < 0) return null
        }
        header.flip()
        val opcode = header.int
        val length = header.int
        if (opcode == OP_CLOSE) return null
        if (length <= 0 || length > 1024 * 1024) return null
        val body = ByteBuffer.allocate(length)
        while (body.hasRemaining()) {
            if (ch.read(body) < 0) return null
        }
        String(body.array(), Charsets.UTF_8)
    }.getOrNull()

    companion object {
        private const val OP_HANDSHAKE = 0
        private const val OP_FRAME = 1
        private const val OP_CLOSE = 2
    }
}

/** Manages Discord Rich Presence state and IPC reconnection. */
class DiscordRpcManager(
    private val settings: AppSettings,
    socketPaths: List<Path> = defaultDiscordSocketPaths(),
) {
    sealed interface Presence {
        data object None : Presence
        data class Browsing(val screen: String) : Presence
        data class Playing(
            val title: String,
            val episode: String?,
            val positionSec: Long,
            val durationSec: Long,
            val paused: Boolean,
            val posterUrl: String?,
            val live: Boolean,
        ) : Presence
    }

    private val client = DiscordIpcClient(socketPaths)
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val updates = Channel<Presence>(Channel.CONFLATED)
    private val sessionStartSec = System.currentTimeMillis() / 1000L

    @Volatile
    private var currentState: Presence = Presence.None

    @Volatile
    private var lastBrowsing: String =
        desktopStrings(desktopLanguageFromCode(settings.general.locale.get())).home

    @Volatile
    private var shuttingDown = false

    private var lastConnectAttemptMs = 0L
    private var lastSendMs = 0L
    private var lastSentBrowsing: Presence.Browsing? = null
    private var lastSentPlaying: Presence.Playing? = null

    init {
        scope.launch {
            for (state in updates) {
                runCatching { processState(state) }
            }
        }
        scope.launch {
            while (isActive && !shuttingDown) {
                delay(8_000L)
                val state = currentState
                if (isEnabled() && state !is Presence.None && !client.isConnected()) {
                    lastSentBrowsing = null
                    lastSentPlaying = null
                    lastConnectAttemptMs = 0L
                    updates.trySend(state)
                }
            }
        }
    }

    fun updateBrowsing(screen: String) {
        lastBrowsing = screen
        if (!isEnabled() || !settings.discord.showBrowsing.get()) {
            if (currentState !is Presence.Playing) setState(Presence.None)
            return
        }
        if (currentState is Presence.Playing) return
        setState(Presence.Browsing(screen))
    }

    fun updatePlaying(
        title: String,
        episode: String? = null,
        positionSec: Long,
        durationSec: Long,
        paused: Boolean,
        posterUrl: String? = null,
        live: Boolean = false,
    ) {
        if (!isEnabled()) {
            setState(Presence.None)
            return
        }
        val strings = desktopStrings(desktopLanguageFromCode(settings.general.locale.get()))
        val next = Presence.Playing(
            title = title.trim().ifEmpty { strings.discordMedia },
            episode = episode?.trim()?.takeIf { it.isNotEmpty() },
            positionSec = positionSec.coerceAtLeast(0L),
            durationSec = durationSec.coerceAtLeast(0L),
            paused = paused,
            posterUrl = posterUrl?.takeIf { it.startsWith("http") },
            live = live,
        )
        val previous = currentState as? Presence.Playing
        val significantChange = previous == null ||
            previous.title != next.title ||
            previous.episode != next.episode ||
            previous.paused != next.paused ||
            previous.live != next.live ||
            previous.posterUrl != next.posterUrl ||
            (next.durationSec > 0L && previous.durationSec != next.durationSec) ||
            kotlin.math.abs(next.positionSec - previous.positionSec) >= 5L
        if (significantChange) setState(next)
    }

    fun stopPlaying() {
        if (isEnabled() && settings.discord.showBrowsing.get()) {
            setState(Presence.Browsing(lastBrowsing))
        } else {
            setState(Presence.None)
        }
    }

    fun onSettingsChanged() {
        if (!isEnabled()) {
            setState(Presence.None)
            scope.launch {
                runCatching { if (client.isConnected()) client.clearActivity() }
                client.close()
            }
            return
        }
        lastConnectAttemptMs = 0L
        lastSentBrowsing = null
        lastSentPlaying = null
        val state = currentState
        when {
            state is Presence.Playing -> updates.trySend(state)
            settings.discord.showBrowsing.get() -> setState(Presence.Browsing(lastBrowsing))
            else -> setState(Presence.None)
        }
    }

    fun shutdown() {
        shuttingDown = true
        runCatching { if (client.isConnected()) client.clearActivity() }
        runCatching { client.close() }
        updates.close()
        scope.cancel()
    }

    private fun isEnabled(): Boolean = settings.discord.enabled.get()

    private fun clientId(): String =
        settings.discord.clientId.get().trim().takeIf { it.isNotEmpty() } ?: DEFAULT_CLIENT_ID

    private fun setState(state: Presence) {
        if (shuttingDown) return
        currentState = state
        updates.trySend(state)
    }

    private suspend fun processState(state: Presence) {
        if (!isEnabled() || state is Presence.None) {
            if (client.isConnected()) {
                runCatching { client.clearActivity() }
                client.close()
            }
            return
        }
        if (!client.isConnected()) {
            val now = System.currentTimeMillis()
            if (now - lastConnectAttemptMs < 3_000L) return
            lastConnectAttemptMs = now
            if (!client.connect(clientId())) return
            lastConnectAttemptMs = 0L
            lastSentBrowsing = null
            lastSentPlaying = null
        }

        if (state is Presence.Browsing && state == lastSentBrowsing) return
        if (state is Presence.Playing && state == lastSentPlaying) return

        val elapsed = System.currentTimeMillis() - lastSendMs
        if (elapsed < 1_000L) delay(1_000L - elapsed)
        if (!isEnabled() || shuttingDown) return

        val activity = buildActivity(state) ?: return
        val ok = client.sendActivity(activity)
        lastSendMs = System.currentTimeMillis()
        if (ok) {
            if (state is Presence.Browsing) {
                lastSentBrowsing = state
                lastSentPlaying = null
            } else if (state is Presence.Playing) {
                lastSentPlaying = state
                lastSentBrowsing = null
            }
        } else {
            client.close()
        }
    }

    private fun buildActivity(state: Presence): JsonObject? = when (state) {
        Presence.None -> null
        is Presence.Browsing -> buildJsonObject {
            val strings = desktopStrings(desktopLanguageFromCode(settings.general.locale.get()))
            put("type", 0)
            put("details", strings.discordBrowsing(state.screen).limit(128))
            put("state", strings.discordCloudStreamLinux)
            putJsonObject("timestamps") { put("start", sessionStartSec) }
            putJsonObject("assets") {
                put("large_image", "logo")
                put("large_text", "CloudStream")
            }
        }

        is Presence.Playing -> buildJsonObject {
            val strings = desktopStrings(desktopLanguageFromCode(settings.general.locale.get()))
            put("type", 3)
            val title = state.title.limit(128)
            put("details", title)
            val status = when {
                state.live && state.paused -> strings.discordLivePaused
                state.live -> strings.discordLive
                state.paused -> strings.discordPaused
                else -> strings.discordWatching
            }
            val stateText = state.episode?.let { "${it.limit(90)} • $status" } ?: status
            put("state", stateText.limit(128))
            val nowSec = System.currentTimeMillis() / 1000L
            if (!state.paused) {
                if (state.durationSec > 0L && !state.live) {
                    val start = nowSec - state.positionSec
                    putJsonObject("timestamps") {
                        put("start", start)
                        put("end", start + state.durationSec)
                    }
                } else {
                    putJsonObject("timestamps") { put("start", nowSec - state.positionSec) }
                }
            }
            putJsonObject("assets") {
                val poster = state.posterUrl
                if (poster != null && poster.startsWith("http")) {
                    put("large_image", poster)
                    put("large_text", title)
                    put("small_image", "logo")
                    put("small_text", if (state.paused) strings.discordPaused else "CloudStream")
                } else {
                    put("large_image", "logo")
                    put("large_text", title)
                }
            }
        }
    }

    private fun String.limit(max: Int): String {
        if (length <= max) return this
        val cut = substring(0, max - 1)
        val lastSpace = cut.lastIndexOf(' ')
        return if (lastSpace > max / 2) cut.substring(0, lastSpace).trimEnd() + "…" else cut + "…"
    }

    companion object {
        const val DEFAULT_CLIENT_ID = "1534799947826991266"
    }
}
