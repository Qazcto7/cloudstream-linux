package com.lagradost.cloudstream4.desktop

import androidx.compose.ui.graphics.ImageBitmap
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
}
