package com.lagradost.cloudstream4.desktop

import com.lagradost.cloudstream3.USER_AGENT
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

@Serializable
enum class DownloadStatus {
    Queued,
    Downloading,
    Completed,
    Failed,
}

@Serializable
data class DownloadEntry(
    val id: String,
    val title: String,
    val providerName: String = "",
    val posterUrl: String? = null,
    val filePath: String? = null,
    val sourceUrl: String = "",
    val linkType: String = ExtractorLinkType.VIDEO.name,
    val status: DownloadStatus = DownloadStatus.Queued,
    val downloadedBytes: Long = 0,
    val totalBytes: Long? = null,
    val error: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

/** Downloads resolved streams into `~/.local/share/cloudstream/downloads`. */
object DownloadManager {
    private const val MAX_ERROR_LENGTH = 500
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }
    private val lock = Any()
    private val _state = MutableStateFlow<List<DownloadEntry>>(emptyList())
    val state: StateFlow<List<DownloadEntry>> = _state.asStateFlow()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()
    private val processes = ConcurrentHashMap<String, Process>()

    init {
        load()
    }

    fun startDownload(
        title: String,
        providerName: String,
        posterUrl: String?,
        link: ExtractorLink,
    ): String {
        val id = UUID.randomUUID().toString()
        val extension = inferExtension(link)
        val safeTitle = title
            .replace(Regex("[^A-Za-z0-9._-]+"), "_")
            .trim('_', '.')
            .take(80)
            .ifBlank { "video" }
        val target = DesktopPaths.downloadsDir.resolve("${safeTitle}_${id.take(8)}.$extension")
        val entry = DownloadEntry(
            id = id,
            title = title,
            providerName = providerName,
            posterUrl = posterUrl,
            filePath = target.toAbsolutePath().toString(),
            sourceUrl = link.url,
            linkType = link.type.name,
            status = DownloadStatus.Queued,
            createdAt = System.currentTimeMillis(),
        )
        synchronized(lock) {
            val next = listOf(entry) + _state.value.filterNot { it.id == id }
            _state.value = next
            persistLocked(next)
        }
        val job = scope.launch {
            runDownload(id, link, target)
        }
        jobs[id] = job
        job.invokeOnCompletion { jobs.remove(id) }
        return id
    }

    fun cancelDownload(id: String) {
        jobs[id]?.cancel()
        processes[id]?.let { process ->
            runCatching { process.destroyForcibly() }
        }
    }

    fun deleteDownload(id: String) {
        cancelDownload(id)
        val entry = _state.value.firstOrNull { it.id == id }
        entry?.filePath?.let { path ->
            runCatching { Files.deleteIfExists(Path.of(path)) }
            runCatching { Files.deleteIfExists(Path.of("$path.part")) }
        }
        synchronized(lock) {
            val next = _state.value.filterNot { it.id == id }
            _state.value = next
            persistLocked(next)
        }
    }

    private suspend fun runDownload(id: String, link: ExtractorLink, target: Path) {
        updateEntry(id, persist = true) {
            it.copy(status = DownloadStatus.Downloading, error = null, downloadedBytes = 0)
        }
        var tempFile: Path? = null
        try {
            Files.createDirectories(target.parent)
            val headers = headersFor(link)
            val isHls = link.type == ExtractorLinkType.M3U8 ||
                link.url.substringBefore('?').endsWith(".m3u8", ignoreCase = true)
            if (isHls) {
                downloadWithFfmpeg(id, link, headers, target)
            } else {
                tempFile = target.resolveSibling("${target.fileName}.part")
                downloadHttp(id, link, headers, tempFile)
                moveReplacing(tempFile, target)
            }
            val size = runCatching { Files.size(target) }.getOrDefault(0L)
            updateEntry(id, persist = true) {
                it.copy(
                    status = DownloadStatus.Completed,
                    downloadedBytes = size,
                    totalBytes = size,
                    error = null,
                )
            }
        } catch (t: Throwable) {
            tempFile?.let { runCatching { Files.deleteIfExists(it) } }
            val message = if (t is CancellationException) {
                "Cancelled"
            } else {
                t.readableMessage().take(MAX_ERROR_LENGTH)
            }
            updateEntry(id, persist = true) {
                it.copy(status = DownloadStatus.Failed, error = message)
            }
        }
    }

    private suspend fun downloadHttp(
        id: String,
        link: ExtractorLink,
        headers: Map<String, String>,
        tempFile: Path,
    ) {
        val requestBuilder = Request.Builder().url(link.url).get()
        headers.forEach { (key, value) ->
            runCatching { requestBuilder.header(key, value) }
        }
        val call = app.baseClient.newCall(requestBuilder.build())
        try {
            call.execute().use { response ->
                if (response.code !in 200..299) {
                    throw IllegalStateException("HTTP ${response.code}")
                }
                val total = response.body.contentLength().takeIf { it > 0 }
                updateEntry(id, persist = false) {
                    it.copy(status = DownloadStatus.Downloading, totalBytes = total)
                }
                var downloaded = 0L
                var lastUpdate = 0L
                response.body.byteStream().use { input ->
                    Files.newOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            coroutineContextEnsureActive()
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastUpdate >= 200L || downloaded - (total ?: Long.MAX_VALUE) >= 0) {
                                lastUpdate = now
                                updateEntry(id, persist = false) {
                                    it.copy(downloadedBytes = downloaded, totalBytes = total)
                                }
                            }
                        }
                    }
                }
                updateEntry(id, persist = false) {
                    it.copy(downloadedBytes = downloaded, totalBytes = total ?: downloaded)
                }
            }
        } finally {
            runCatching { call.cancel() }
        }
    }

    private suspend fun downloadWithFfmpeg(
        id: String,
        link: ExtractorLink,
        headers: Map<String, String>,
        target: Path,
    ) {
        val ffmpeg = ExternalPlayer.findExecutable("ffmpeg")
            ?: throw IllegalStateException("ffmpeg is not installed")
        val temp = target.resolveSibling("${target.fileName}.part.mp4")
        val logFile = Files.createTempFile("cloudstream-ffmpeg-", ".log")
        val args = mutableListOf(
            ffmpeg,
            "-y",
            "-hide_banner",
            "-loglevel", "error",
        )
        val headerLines = headers.entries.joinToString("") { (key, value) ->
            "$key: ${value.replace("\r", " ").replace("\n", " ")}\r\n"
        }
        if (headerLines.isNotBlank()) {
            args.add("-headers")
            args.add(headerLines)
        }
        args.addAll(listOf("-i", link.url, "-c", "copy", "-bsf:a", "aac_adtstoasc", temp.toString()))
        Files.deleteIfExists(temp)
        var process: Process? = null
        try {
            process = ProcessBuilder(args)
                .redirectErrorStream(true)
                .redirectOutput(logFile.toFile())
                .start()
            processes[id] = process
            while (process.isAlive) {
                coroutineContextEnsureActive()
                Thread.sleep(150L)
                val size = runCatching { Files.size(temp) }.getOrDefault(0L)
                updateEntry(id, persist = false) {
                    it.copy(downloadedBytes = size, totalBytes = null)
                }
            }
            if (process.exitValue() != 0) {
                val log = runCatching {
                    String(Files.readAllBytes(logFile)).trim().takeLast(MAX_ERROR_LENGTH)
                }.getOrDefault("")
                throw IllegalStateException(log.ifBlank { "ffmpeg exited with ${process.exitValue()}" })
            }
            if (!Files.isRegularFile(temp) || Files.size(temp) == 0L) {
                throw IllegalStateException("ffmpeg produced no output")
            }
            moveReplacing(temp, target)
        } finally {
            processes.remove(id)
            runCatching { if (process?.isAlive == true) process.destroyForcibly() }
            runCatching { Files.deleteIfExists(temp) }
            runCatching { Files.deleteIfExists(logFile) }
        }
    }

    private suspend fun coroutineContextEnsureActive() {
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
    }

    private fun headersFor(link: ExtractorLink): Map<String, String> {
        val headers = link.getAllHeaders().toMutableMap()
        if (headers.keys.none { it.equals("user-agent", ignoreCase = true) }) {
            headers["User-Agent"] = USER_AGENT
        }
        if (link.referer.isNotBlank() && headers.keys.none { it.equals("referer", ignoreCase = true) }) {
            headers["Referer"] = link.referer
        }
        return headers
    }

    private fun inferExtension(link: ExtractorLink): String {
        val isHls = link.type == ExtractorLinkType.M3U8 ||
            link.url.substringBefore('?').endsWith(".m3u8", ignoreCase = true)
        if (isHls) return "mp4"
        val name = link.url.substringBefore('?').substringBefore('#').substringAfterLast('/')
        val ext = name.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "mp4", "mkv", "webm", "m4v", "mov", "avi", "ts" -> ext
            else -> "mp4"
        }
    }

    private fun moveReplacing(source: Path, target: Path) {
        try {
            Files.move(
                source,
                target,
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun updateEntry(
        id: String,
        persist: Boolean,
        block: (DownloadEntry) -> DownloadEntry,
    ) {
        synchronized(lock) {
            val current = _state.value
            val updated = current.map { if (it.id == id) block(it) else it }
            _state.value = updated
            if (persist) persistLocked(updated)
        }
    }

    private fun load() {
        val file = DesktopPaths.downloadsFile
        if (!Files.isRegularFile(file)) return
        runCatching {
            val decoded = json.decodeFromString<List<DownloadEntry>>(Files.readString(file))
            val normalized = decoded.map { entry ->
                if (entry.status == DownloadStatus.Queued || entry.status == DownloadStatus.Downloading) {
                    entry.copy(status = DownloadStatus.Failed, error = "Interrupted")
                } else if (entry.status == DownloadStatus.Completed &&
                    (entry.filePath == null || !Files.isRegularFile(Path.of(entry.filePath)))
                ) {
                    entry.copy(status = DownloadStatus.Failed, error = "File not found")
                } else {
                    entry
                }
            }
            synchronized(lock) {
                _state.value = normalized.sortedByDescending { it.createdAt }
            }
        }.onFailure {
            System.err.println("CloudStream: unable to read downloads from $file: ${it.message}")
        }
    }

    private fun persistLocked(entries: List<DownloadEntry>) {
        val file = DesktopPaths.downloadsFile
        runCatching {
            val target = file.toAbsolutePath()
            val parent = target.parent ?: return@runCatching
            Files.createDirectories(parent)
            val temp = Files.createTempFile(parent, "downloads-", ".json.tmp")
            try {
                Files.writeString(temp, json.encodeToString(entries))
                try {
                    Files.move(
                        temp,
                        target,
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE,
                    )
                } catch (_: AtomicMoveNotSupportedException) {
                    Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING)
                }
            } catch (t: Throwable) {
                Files.deleteIfExists(temp)
                throw t
            }
        }.onFailure {
            System.err.println("CloudStream: unable to save downloads to $file: ${it.message}")
        }
    }
}
