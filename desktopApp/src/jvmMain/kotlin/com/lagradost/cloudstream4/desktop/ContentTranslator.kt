package com.lagradost.cloudstream4.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.time.Duration
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Translates provider content titles/category names to the selected UI language
 * using Google Translate's public web endpoint, with an on-disk cache.
 * Failures are silently ignored and the original text is kept.
 */
object ContentTranslator {
    private val json = Json { ignoreUnknownKeys = true }
    private val cacheFile = DesktopPaths.cacheDir.resolve("content-translations.json")
    private val cache: MutableMap<String, String> = Collections.synchronizedMap(
        runCatching {
            if (Files.isRegularFile(cacheFile)) {
                val mapSerializer = MapSerializer(String.serializer(), String.serializer())
                HashMap(json.decodeFromString(mapSerializer, Files.readString(cacheFile)))
            } else {
                HashMap()
            }
        }.getOrDefault(HashMap())
    )
    private val httpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(8))
        .build()
    private val semaphore = Semaphore(4)
    private val saveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val saveScheduled = AtomicBoolean(false)

    private fun key(text: String, target: String): String = "$target\u0000$text"

    fun cached(text: String, target: String): String? = cache[key(text, target)]

    suspend fun translate(text: String, target: String): String? {
        val clean = text.trim()
        if (clean.length < 2) return null
        val cacheKey = key(clean, target)
        cache[cacheKey]?.let { return it }
        return semaphore.withPermit {
            cache[cacheKey]?.let { return@withPermit it }
            val translated = withContext(Dispatchers.IO) {
                runCatching { requestTranslation(clean, target) }.getOrNull()
            }?.trim()?.takeIf { it.isNotEmpty() }
            if (translated != null) {
                cache[cacheKey] = translated
                scheduleSave()
            }
            translated
        }
    }

    private fun requestTranslation(text: String, target: String): String? {
        val encoded = URLEncoder.encode(text, Charsets.UTF_8)
        val url = "https://translate.googleapis.com/translate_a/single" +
            "?client=gtx&sl=auto&tl=${URLEncoder.encode(target, Charsets.UTF_8)}&dt=t&q=$encoded"
        val request = HttpRequest.newBuilder(URI.create(url))
            .header("User-Agent", "Mozilla/5.0")
            .timeout(Duration.ofSeconds(10))
            .GET()
            .build()
        val response = httpClient.send(request, HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() !in 200..299) return null
        val root = json.parseToJsonElement(response.body()).jsonArray
        val segments = root.getOrNull(0)?.jsonArray ?: return null
        val result = buildString {
            segments.forEach { segment ->
                val part = segment.jsonArray.getOrNull(0)?.jsonPrimitive?.content
                if (part != null) append(part)
            }
        }
        return result.takeIf { it.isNotBlank() }
    }

    private fun scheduleSave() {
        if (!saveScheduled.compareAndSet(false, true)) return
        saveScope.launch {
            delay(1_500L)
            saveScheduled.set(false)
            runCatching {
                val target = cacheFile.toAbsolutePath()
                val parent = target.parent ?: return@runCatching
                Files.createDirectories(parent)
                val snapshot = synchronized(cache) { HashMap(cache) }
                val mapSerializer = MapSerializer(String.serializer(), String.serializer())
                val temp = Files.createTempFile(parent, "translations-", ".json.tmp")
                try {
                    Files.writeString(temp, json.encodeToString(mapSerializer, snapshot))
                    try {
                        Files.move(
                            temp,
                            target,
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                            java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                        )
                    } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                        Files.move(
                            temp,
                            target,
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                        )
                    }
                } catch (t: Throwable) {
                    Files.deleteIfExists(temp)
                    throw t
                }
            }
        }
    }
}

@Composable
fun rememberTranslatedContent(text: String?): String? {
    val language = LocalDesktopLanguage.current
    val target = if (language == DesktopLanguage.English) "en" else "tr"
    val original = text
    var translated by remember(original, target) {
        mutableStateOf(
            original?.let { ContentTranslator.cached(it, target) } ?: original
        )
    }
    LaunchedEffect(original, target) {
        if (original.isNullOrBlank()) {
            translated = original
            return@LaunchedEffect
        }
        val cached = ContentTranslator.cached(original, target)
        if (cached != null) {
            translated = cached
            return@LaunchedEffect
        }
        val result = ContentTranslator.translate(original, target)
        translated = result?.takeIf { it.isNotBlank() } ?: original
    }
    return translated
}
