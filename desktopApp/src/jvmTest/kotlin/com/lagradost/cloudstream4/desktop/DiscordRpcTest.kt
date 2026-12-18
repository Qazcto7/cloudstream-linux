package com.lagradost.cloudstream4.desktop

import com.lagradost.cloudstream4.inMemoryAppSettings
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.ServerSocketChannel
import java.nio.channels.SocketChannel
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertTrue

class DiscordRpcTest {
    @Test
    fun handshakeAndActivityFrames() {
        val dir = Files.createTempDirectory("cs-discord-test")
        val path = dir.resolve("discord-ipc-0")
        val server = ServerSocketChannel.open(StandardProtocolFamily.UNIX)
            .bind(UnixDomainSocketAddress.of(path))
        val handshakeRef = AtomicReference<String?>()
        val activityRef = AtomicReference<String?>()
        val done = CountDownLatch(1)

        Thread({
            try {
                server.accept().use { client ->
                    handshakeRef.set(readFrame(client))
                    writeFrame(client, 1, """{"cmd":"DISPATCH","evt":"READY","data":{}}""")
                    activityRef.set(readFrame(client))
                    done.countDown()
                }
            } catch (_: Throwable) {
                done.countDown()
            }
        }, "discord-rpc-test-server").apply {
            isDaemon = true
            start()
        }

        val client = DiscordIpcClient(listOf(path))
        try {
            assertTrue(client.connect("12345"), "client did not complete handshake")
            assertTrue(client.isConnected())
            val activity = buildJsonObject {
                put("details", "Test Movie")
                putJsonObject("assets") { put("large_image", "logo") }
            }
            assertTrue(client.sendActivity(activity), "activity frame was not sent")
            assertTrue(done.await(5, TimeUnit.SECONDS), "server did not receive frames")
            val handshake = handshakeRef.get().orEmpty()
            assertTrue(handshake.contains("\"v\":1"), "handshake missing version: $handshake")
            assertTrue(handshake.contains("\"client_id\":\"12345\""), "handshake missing client id: $handshake")
            val sent = activityRef.get().orEmpty()
            assertTrue(sent.contains("SET_ACTIVITY"), "missing SET_ACTIVITY: $sent")
            assertTrue(sent.contains("Test Movie"), "missing details: $sent")
            assertTrue(sent.contains("logo"), "missing asset: $sent")
        } finally {
            client.close()
            runCatching { server.close() }
            runCatching { Files.deleteIfExists(path) }
            runCatching { Files.deleteIfExists(dir) }
        }
    }


    @Test
    fun managerSendsBrowsingAndPlayingActivities() {
        val dir = Files.createTempDirectory("cs-discord-mgr-test")
        val path = dir.resolve("discord-ipc-0")
        val server = ServerSocketChannel.open(StandardProtocolFamily.UNIX)
            .bind(UnixDomainSocketAddress.of(path))
        val frames = CopyOnWriteArrayList<String>()
        Thread({
            try {
                server.accept().use { client ->
                    frames.add(readFrame(client).orEmpty())
                    writeFrame(client, 1, """{"cmd":"DISPATCH","evt":"READY","data":{}}""")
                    while (true) {
                        val frame = readFrame(client) ?: break
                        frames.add(frame)
                    }
                }
            } catch (_: Throwable) {
            }
        }, "discord-rpc-manager-test-server").apply {
            isDaemon = true
            start()
        }
        val settings = inMemoryAppSettings()
        settings.general.locale.set("en")
        val manager = DiscordRpcManager(settings, listOf(path))
        try {
            manager.updateBrowsing("Home")
            awaitCondition(6_000) { frames.any { it.contains("Browsing Home") } }
            assertTrue(frames.first().contains("client_id"), "handshake not received")
            val browsing = frames.first { it.contains("Browsing Home") }
            assertTrue(browsing.contains("SET_ACTIVITY"))

            manager.updatePlaying(
                title = "Test Movie",
                positionSec = 12,
                durationSec = 120,
                paused = false,
                posterUrl = "https://example.com/poster.jpg",
            )
            awaitCondition(6_000) { frames.any { it.contains("Test Movie") } }
            val playing = frames.first { it.contains("Test Movie") }
            assertTrue(playing.contains("poster.jpg"), "poster missing: $playing")
            assertTrue(playing.contains("timestamps"), "timestamps missing: $playing")
            assertTrue(playing.contains("Watching on CloudStream"), "state missing: $playing")
        } finally {
            runCatching { manager.shutdown() }
            runCatching { server.close() }
            runCatching { Files.deleteIfExists(path) }
            runCatching { Files.deleteIfExists(dir) }
        }
    }

    private fun awaitCondition(timeoutMs: Long, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(50)
        }
        assertTrue(condition(), "condition not met within ${timeoutMs}ms")
    }

    private fun readFrame(channel: SocketChannel): String? {
        val header = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        while (header.hasRemaining()) {
            if (channel.read(header) < 0) return null
        }
        header.flip()
        val opcode = header.int
        val length = header.int
        if (opcode == 2) return null
        if (length <= 0 || length > 1024 * 1024) return null
        val body = ByteBuffer.allocate(length)
        while (body.hasRemaining()) {
            if (channel.read(body) < 0) return null
        }
        return String(body.array(), Charsets.UTF_8)
    }

    private fun writeFrame(channel: SocketChannel, opcode: Int, json: String) {
        val payload = json.toByteArray(Charsets.UTF_8)
        val buffer = ByteBuffer.allocate(8 + payload.size).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(opcode)
        buffer.putInt(payload.size)
        buffer.put(payload)
        buffer.flip()
        while (buffer.hasRemaining()) channel.write(buffer)
    }
}
