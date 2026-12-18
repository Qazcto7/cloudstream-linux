package com.lagradost.cloudstream4.desktop

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class MpvControllerTest {
    @Suppress("DEPRECATION_ERROR")
    @Test
    fun reportsErrorForMissingFile() {
        if (!LibMpv.isAvailable) {
            println("libmpv unavailable; skipping MpvController error test")
            return
        }
        val errorRef = AtomicReference<String?>()
        val errorLatch = CountDownLatch(1)
        val link = ExtractorLink(
            source = "Local",
            name = "Missing",
            url = "file:///nonexistent/cloudstream/missing-video.mp4",
            type = ExtractorLinkType.VIDEO,
        )
        val controller = MpvController(
            link = link,
            onFrame = {},
            onError = {
                errorRef.set(it)
                errorLatch.countDown()
            },
        )
        try {
            assertTrue(
                errorLatch.await(10, TimeUnit.SECONDS),
                "no error reported for missing file",
            )
            assertNotNull(errorRef.get())
        } finally {
            controller.release()
        }
    }

    @Suppress("DEPRECATION_ERROR")
    @Test
    fun rendersFramesFromLocalVideo() {
        if (!LibMpv.isAvailable) {
            println("libmpv unavailable; skipping MpvController test")
            return
        }
        val ffmpeg = ExternalPlayer.findExecutable("ffmpeg") ?: run {
            println("ffmpeg unavailable; skipping MpvController test")
            return
        }
        val dir = Files.createTempDirectory("cs-mpv-test").toFile()
        val video = File(dir, "test.mp4")
        val generator = ProcessBuilder(
            ffmpeg, "-y", "-loglevel", "error",
            "-f", "lavfi", "-i", "testsrc=size=320x180:rate=10",
            "-t", "1.5", "-pix_fmt", "yuv420p",
            video.absolutePath,
        ).redirectErrorStream(true).start()
        assertTrue(generator.waitFor(20, TimeUnit.SECONDS), "ffmpeg could not generate test video")

        val frameRef = AtomicReference<ImageBitmap?>()
        val errorRef = AtomicReference<String?>()
        val frameLatch = CountDownLatch(1)
        val link = ExtractorLink(
            source = "Local",
            name = "Local",
            url = video.toURI().toString(),
            type = ExtractorLinkType.VIDEO,
        )
        val controller = MpvController(
            link = link,
            onFrame = {
                frameRef.set(it)
                frameLatch.countDown()
            },
            onError = { errorRef.set(it) },
        )
        try {
            assertTrue(
                frameLatch.await(15, TimeUnit.SECONDS),
                "no frame rendered (error=${errorRef.get()})",
            )
            val frame = frameRef.get()
            assertNotNull(frame)
            assertTrue(frame.width > 0 && frame.height > 0)
        } finally {
            controller.release()
            video.delete()
            dir.delete()
        }
    }

    @Suppress("DEPRECATION_ERROR")
    @Test
    fun rendersCorrectRgbChannelOrder() {
        if (!LibMpv.isAvailable) {
            println("libmpv unavailable; skipping MpvController color test")
            return
        }
        val ffmpeg = ExternalPlayer.findExecutable("ffmpeg") ?: run {
            println("ffmpeg unavailable; skipping MpvController color test")
            return
        }
        val dir = Files.createTempDirectory("cs-mpv-color-test").toFile()
        val video = File(dir, "red.mp4")
        val generator = ProcessBuilder(
            ffmpeg, "-y", "-loglevel", "error",
            "-f", "lavfi", "-i", "color=c=red:size=160x90:rate=10",
            "-t", "2", "-pix_fmt", "yuv420p",
            video.absolutePath,
        ).redirectErrorStream(true).start()
        assertTrue(generator.waitFor(20, TimeUnit.SECONDS), "ffmpeg could not generate red video")

        val pixelRef = AtomicReference<FloatArray?>()
        val errorRef = AtomicReference<String?>()
        val pixelLatch = CountDownLatch(1)
        val link = ExtractorLink(
            source = "Local",
            name = "Red",
            url = video.toURI().toString(),
            type = ExtractorLinkType.VIDEO,
        )
        val controller = MpvController(
            link = link,
            onFrame = { frame ->
                if (pixelRef.get() == null) {
                    runCatching {
                        val color = frame.toPixelMap()[frame.width / 2, frame.height / 2]
                        val rgb = floatArrayOf(color.red, color.green, color.blue)
                        if (rgb.max() > 0.1f) {
                            pixelRef.set(rgb)
                            pixelLatch.countDown()
                        }
                    }
                }
            },
            onError = { errorRef.set(it) },
        )
        try {
            assertTrue(
                pixelLatch.await(15, TimeUnit.SECONDS),
                "no non-black frame rendered (error=${errorRef.get()})",
            )
            val rgb = pixelRef.get()!!
            assertTrue(rgb[0] > 0.5f, "red channel missing (rgb=${rgb.toList()})")
            assertTrue(rgb[0] > rgb[2] * 2f, "channels look swapped (rgb=${rgb.toList()})")
        } finally {
            controller.release()
            video.delete()
            dir.delete()
        }
    }
}
