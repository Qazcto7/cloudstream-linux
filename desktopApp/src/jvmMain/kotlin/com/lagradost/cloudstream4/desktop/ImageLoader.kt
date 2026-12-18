package com.lagradost.cloudstream4.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.USER_AGENT
import com.lagradost.cloudstream4.generated.resources.Res
import com.lagradost.cloudstream4.generated.resources.default_icon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.skia.Image as SkiaImage
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.security.MessageDigest
import java.time.Duration

/** Asynchronous poster/backdrop loader backed by a memory + disk cache. */
object ImageStore {
    private const val MAX_MEMORY_ENTRIES = 180
    private const val MAX_IMAGE_BYTES = 12 * 1024 * 1024

    private val lock = Any()
    private val memory = object : LinkedHashMap<String, ImageBitmap>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean =
            size > MAX_MEMORY_ENTRIES
    }

    private val httpClient: HttpClient = HttpClient.newBuilder()
        .followRedirects(HttpClient.Redirect.NORMAL)
        .connectTimeout(Duration.ofSeconds(10))
        .build()

    fun cached(url: String): ImageBitmap? = synchronized(lock) { memory[url] }

    suspend fun load(url: String, headers: Map<String, String>? = null): ImageBitmap? =
        withContext(Dispatchers.IO) {
            cached(url)?.let { return@withContext it }
            val bytes = readDisk(url) ?: download(url, headers)?.also { writeDisk(url, it) }
                ?: return@withContext null
            val bitmap = runCatching {
                SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap()
            }.getOrNull() ?: return@withContext null
            synchronized(lock) { memory[url] = bitmap }
            bitmap
        }

    private fun diskFile(url: String) = DesktopPaths.cacheDir.resolve("images").resolve(sha256(url))

    private fun readDisk(url: String): ByteArray? = runCatching {
        val file = diskFile(url)
        if (Files.isRegularFile(file)) Files.readAllBytes(file) else null
    }.getOrNull()

    private fun writeDisk(url: String, bytes: ByteArray) {
        runCatching {
            val file = diskFile(url)
            Files.createDirectories(file.parent)
            Files.write(file, bytes)
        }
    }

    private fun download(url: String, headers: Map<String, String>?): ByteArray? {
        return runCatching {
            val uri = URI(url)
            if (uri.scheme != "http" && uri.scheme != "https") return null
            val builder = HttpRequest.newBuilder(uri)
                .header("User-Agent", USER_AGENT)
                .timeout(Duration.ofSeconds(20))
                .GET()
            headers?.forEach { (key, value) ->
                if (key.isNotBlank() && !key.equals("user-agent", ignoreCase = true)) {
                    runCatching { builder.header(key, value) }
                }
            }
            val response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray())
            if (response.statusCode() !in 200..299) return null
            response.body().takeIf { it.isNotEmpty() && it.size <= MAX_IMAGE_BYTES }
        }.getOrNull()
    }

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray())
            .joinToString("") { "%02x".format(it) }
}

@Composable
fun NetworkImage(
    url: String?,
    modifier: Modifier = Modifier,
    headers: Map<String, String>? = null,
    contentDescription: String? = null,
    contentScale: ContentScale = ContentScale.Crop,
) {
    if (url.isNullOrBlank()) {
        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(Res.drawable.default_icon),
                contentDescription = null,
                modifier = Modifier.size(32.dp).alpha(0.45f),
            )
        }
        return
    }
    val bitmap by produceState<ImageBitmap?>(
        initialValue = ImageStore.cached(url),
        key1 = url,
        key2 = headers,
    ) {
        if (value == null) {
            value = ImageStore.load(url, headers)
        }
    }
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Image(
                painter = painterResource(Res.drawable.default_icon),
                contentDescription = null,
                modifier = Modifier.size(32.dp).alpha(0.35f),
            )
        }
    }
}
