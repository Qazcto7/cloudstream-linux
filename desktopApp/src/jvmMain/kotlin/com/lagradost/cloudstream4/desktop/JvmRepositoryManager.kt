package com.lagradost.cloudstream4.desktop

import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.USER_AGENT
import com.lagradost.cloudstream4.AppSettings
import com.lagradost.cloudstream4.viewmodels.DigestPair
import com.lagradost.cloudstream4.viewmodels.Plugin
import com.lagradost.cloudstream4.viewmodels.PluginDownloadSource
import com.lagradost.cloudstream4.viewmodels.PluginInfo
import com.lagradost.cloudstream4.viewmodels.PluginStatus
import com.lagradost.cloudstream4.viewmodels.RepositoryInfo
import com.lagradost.cloudstream4.viewmodels.RepositoryManager
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.time.Duration
import kotlin.uuid.Uuid

/**
 * JVM implementation of the shared extension repository contract.
 *
 * Fetches CloudStream repository manifests and plugin lists over HTTP, tracks
 * installed repositories in `~/.config/cloudstream/repositories.json` and stores
 * downloaded `.cs3` plugin packages under `~/.local/share/cloudstream/extensions`.
 *
 * Loading/executing `.cs3` plugins on the JVM is not implemented yet, so
 * [getLocalPlugins] returns an empty list and downloaded plugins only show up
 * as installed on their repository entry.
 */
class JvmRepositoryManager(
    private val settings: AppSettings,
    private val pluginsDir: Path = DesktopPaths.pluginsDir,
    private val repositoriesFile: Path = DesktopPaths.repositoriesFile,
) : RepositoryManager {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val httpClient: HttpClient = HttpClient.newBuilder()
        .followRedirects(HttpClient.Redirect.NORMAL)
        .connectTimeout(Duration.ofSeconds(15))
        .build()

    private val repositoriesLock = Any()
    private var repositoriesCache: List<StoredRepository>? = null

    override fun getRepositories(): List<RepositoryInfo> = synchronized(repositoriesLock) {
        (loadRepositoriesLocked().map { it.toInfo() } + PREBUILT_REPOSITORIES).distinctBy { it.url }
    }

    override suspend fun getPlugins(
        repository: RepositoryInfo,
        repositoryUuid: Uuid,
    ): Pair<RepositoryInfo, List<Plugin>> = withContext(Dispatchers.IO) {
        val url = normalizeRepositoryUrl(repository.url)
            ?: throw IOException("Invalid repository URL: ${repository.url}")

        val manifest = fetchJson(url, RepositoryManifest.serializer())
        require(manifest.pluginLists.size <= 10) {
            "Repository lists more than 10 plugin lists"
        }

        val entries = manifest.pluginLists.flatMap { listUrl ->
            fetchJson(listUrl, ListSerializer(PluginManifest.serializer()))
        }

        val plugins = entries.map { entry ->
            val target = pluginFilePath(entry.internalName, url)
            val language = entry.language?.trim()
            Plugin(
                info = PluginInfo(
                    name = entry.name.ifBlank { entry.internalName },
                    internalName = entry.internalName,
                    version = entry.version,
                    tvTypes = entry.tvTypes
                        ?.mapNotNull { runCatching { TvType.valueOf(it) }.getOrNull() }
                        ?.toPersistentList()
                        ?: persistentListOf(),
                    authors = entry.authors.toPersistentList(),
                    status = entry.status,
                    iconUrl = entry.iconUrl,
                    language = language?.takeIf { it.isNotEmpty() },
                    description = entry.description,
                    repositoryUrl = entry.repositoryUrl,
                ),
                source = PluginDownloadSource(
                    size = entry.fileSize,
                    internalName = entry.internalName,
                    pluginUrl = entry.url,
                    repositoryUrl = url,
                    digest = DigestPair.parse(entry.fileHash),
                ),
                status = PluginStatus.Idle,
                downloadLocation = target.takeIf { Files.isRegularFile(it) }?.toAbsolutePath()?.toString(),
                repository = repositoryUuid,
            )
        }

        val info = RepositoryInfo(
            iconUrl = manifest.iconUrl,
            name = manifest.name.ifBlank { repository.name },
            url = url,
            description = manifest.description,
        )
        info to plugins
    }

    override fun getLocalPlugins(localUuid: Uuid): List<Plugin> = emptyList()

    override suspend fun deletePlugin(location: String) = withContext(Dispatchers.IO) {
        Files.deleteIfExists(Path.of(location))
        Unit
    }

    override suspend fun deleteRepository(repository: RepositoryInfo) = withContext(Dispatchers.IO) {
        synchronized(repositoriesLock) {
            val current = loadRepositoriesLocked()
            val filtered = current.filterNot { it.url == repository.url }
            if (filtered.size != current.size) {
                saveRepositoriesLocked(filtered)
            }
        }
        Unit
    }

    override suspend fun updateRepositoryInfo(repository: RepositoryInfo) =
        withContext(Dispatchers.IO) {
            synchronized(repositoriesLock) {
                val current = loadRepositoriesLocked().toMutableList()
                val stored = StoredRepository(
                    name = repository.name,
                    url = repository.url,
                    iconUrl = repository.iconUrl,
                    description = repository.description,
                )
                val index = current.indexOfFirst { it.url == repository.url }
                if (index >= 0) current[index] = stored else current.add(stored)
                saveRepositoriesLocked(current)
            }
            Unit
        }

    override suspend fun downloadPlugin(
        source: PluginDownloadSource,
        downloadProgress: (Long, Long?) -> Unit,
    ): String = withContext(Dispatchers.IO) {
        val target = pluginFilePath(source.internalName, source.repositoryUrl)
        if (Files.isRegularFile(target) && digestMatches(target, source.digest)) {
            return@withContext target.toAbsolutePath().toString()
        }

        val parent = target.toAbsolutePath().parent
            ?: throw IOException("Invalid plugin target path: $target")
        Files.createDirectories(parent)

        val url = convertRawGitUrl(source.pluginUrl)
        val request = HttpRequest.newBuilder(URI.create(url))
            .header("User-Agent", USER_AGENT)
            .timeout(Duration.ofMinutes(5))
            .GET()
            .build()
        val response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream())
        if (response.statusCode() !in 200..299) {
            response.body().close()
            throw IOException("Download failed with HTTP ${response.statusCode()}: $url")
        }

        val total = source.size
            ?: response.headers().firstValueAsLong("Content-Length").orElse(-1L).takeIf { it >= 0 }
        val expectedDigest = source.digest
        val messageDigest = expectedDigest?.let {
            MessageDigest.getInstance(algorithmName(it.algorithm))
        }

        val temp = Files.createTempFile(parent, target.fileName.toString(), ".tmp")
        try {
            var downloaded = 0L
            var lastReported = 0L
            response.body().use { input ->
                Files.newOutputStream(temp).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        messageDigest?.update(buffer, 0, read)
                        downloaded += read
                        if (downloaded - lastReported >= PROGRESS_INTERVAL_BYTES) {
                            lastReported = downloaded
                            downloadProgress(downloaded, total)
                        }
                    }
                }
            }
            downloadProgress(downloaded, total)

            if (expectedDigest != null && messageDigest != null) {
                if (!messageDigest.digest().contentEquals(expectedDigest.digest)) {
                    throw IOException("Checksum mismatch while downloading ${source.internalName}")
                }
            }

            moveReplacing(temp, target)
        } catch (t: Throwable) {
            Files.deleteIfExists(temp)
            throw t
        }

        target.toAbsolutePath().toString()
    }

    fun pluginFilePath(internalName: String, repositoryUrl: String): Path {
        val folder = sanitizeFileName(repositoryUrl)
        val fileName = sanitizeFileName(internalName) + ".cs3"
        return pluginsDir.resolve(folder).resolve(fileName)
    }

    private fun loadRepositoriesLocked(): List<StoredRepository> {
        repositoriesCache?.let { return it }
        val loaded = if (Files.isRegularFile(repositoriesFile)) {
            runCatching {
                json.decodeFromString<List<StoredRepository>>(Files.readString(repositoriesFile))
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        repositoriesCache = loaded
        return loaded
    }

    private fun saveRepositoriesLocked(repositories: List<StoredRepository>) {
        repositoriesCache = repositories
        runCatching {
            val target = repositoriesFile.toAbsolutePath()
            val parent = target.parent ?: return@runCatching
            Files.createDirectories(parent)
            val temp = Files.createTempFile(parent, target.fileName.toString(), ".tmp")
            try {
                Files.writeString(temp, json.encodeToString(repositories))
                moveReplacing(temp, target)
            } catch (t: Throwable) {
                Files.deleteIfExists(temp)
                throw t
            }
        }.onFailure { error ->
            System.err.println("CloudStream: unable to save repositories to $repositoriesFile: ${error.message}")
        }
    }

    private suspend fun <T> fetchJson(
        rawUrl: String,
        deserializer: DeserializationStrategy<T>,
    ): T = withContext(Dispatchers.IO) {
        val url = convertRawGitUrl(rawUrl)
        val request = HttpRequest.newBuilder(URI.create(url))
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .timeout(Duration.ofSeconds(30))
            .GET()
            .build()
        val response = httpClient.send(request, HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() !in 200..299) {
            val hint = if (response.statusCode() == 404) " (not found — check the repository URL or branch)" else ""
            throw IOException("HTTP ${response.statusCode()} while fetching $url$hint")
        }
        json.decodeFromString(deserializer, response.body())
    }

    private fun convertRawGitUrl(url: String): String {
        if (!settings.general.jsdelivrProxy.get()) return url
        val match = RAW_GITHUB_REGEX.find(url) ?: return url
        val (user, repo, rest) = match.destructured
        return "https://cdn.jsdelivr.net/gh/$user/$repo@$rest"
    }

    private fun sanitizeFileName(name: String): String {
        val cleaned = name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(64)
        return "$cleaned.${name.hashCode()}"
    }

    private fun digestMatches(file: Path, digest: DigestPair?): Boolean {
        if (digest == null) return true
        val actual = runCatching {
            val md = MessageDigest.getInstance(algorithmName(digest.algorithm))
            Files.newInputStream(file).use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    md.update(buffer, 0, read)
                }
            }
            md.digest()
        }.getOrNull() ?: return false
        return actual.contentEquals(digest.digest)
    }

    private fun algorithmName(name: String): String = when (name.lowercase().replace("-", "")) {
        "sha256" -> "SHA-256"
        "sha512" -> "SHA-512"
        "sha1" -> "SHA-1"
        "md5" -> "MD5"
        else -> name
    }

    private fun moveReplacing(source: Path, target: Path) {
        try {
            Files.move(
                source,
                target,
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun StoredRepository.toInfo() = RepositoryInfo(
        iconUrl = iconUrl,
        name = name,
        url = url,
        description = description,
    )

    @Serializable
    private data class StoredRepository(
        val name: String,
        val url: String,
        val iconUrl: String? = null,
        val description: String? = null,
    )

    @Serializable
    private data class RepositoryManifest(
        val iconUrl: String? = null,
        val name: String = "",
        val description: String? = null,
        val manifestVersion: Int = 1,
        val pluginLists: List<String> = emptyList(),
    )

    @Serializable
    private data class PluginManifest(
        val url: String = "",
        val status: Int = 1,
        val version: Int = 0,
        val apiVersion: Int = 1,
        val name: String = "",
        val internalName: String = "",
        val authors: List<String> = emptyList(),
        val description: String? = null,
        val repositoryUrl: String? = null,
        val tvTypes: List<String>? = null,
        val language: String? = null,
        val iconUrl: String? = null,
        val fileSize: Long? = null,
        val fileHash: String? = null,
    )

    companion object {
        private const val PROGRESS_INTERVAL_BYTES = 256 * 1024L
        private val RAW_GITHUB_REGEX =
            Regex("^https://raw\\.githubusercontent\\.com/([A-Za-z0-9-]+)/([A-Za-z0-9_.-]+)/(.*)$")

        /** Repositories shown out of the box, like Android CloudStream's PREBUILT_REPOSITORIES. */
        val PREBUILT_REPOSITORIES: List<RepositoryInfo> = listOf(
            RepositoryInfo(
                iconUrl = "https://github.com/Qazcto7.png",
                name = "Qazcto7 Cloudstream Repo",
                url = "https://raw.githubusercontent.com/Qazcto7/cloudstream-repo/main/repo.json",
                description = "Cloudstream için 20 Türkçe film ve dizi kaynağı",
            ),
            RepositoryInfo(
                iconUrl = "https://raw.githubusercontent.com/Qazcto7/cs-kraptor/refs/heads/master/.github/icons/logo/kraptorfavicon.png",
                name = "Kraptor'un CloudStream Reposu | @kraptor123",
                url = "https://raw.githubusercontent.com/Qazcto7/cs-kraptor/refs/heads/master/repo.json",
                description = "Kraptor eklenti arşivi — Türkçe film, dizi ve anime kaynakları",
            ),
        )
    }
}

private val GITHUB_BLOB_REGEX =
    Regex("^https?://(?:www\\.)?github\\.com/([^/]+)/([^/]+)/blob/([^/]+)/([^?#]+)(?:[?#].*)?$")
private val GITHUB_TREE_REGEX =
    Regex("^https?://(?:www\\.)?github\\.com/([^/]+)/([^/]+)/tree/([^/]+)(?:/([^?#]+))?(?:[?#].*)?$")
private val GITHUB_REPO_REGEX =
    Regex("^https?://(?:www\\.)?github\\.com/([^/]+)/([^/?#]+?)(?:\\.git)?/?(?:[?#].*)?$")

/** Old repository manifests that moved to a maintained fork. Keys are lowercase substrings. */
private val LEGACY_REPOSITORY_REDIRECTS: List<Pair<String, String>> = listOf(
    "kraptor123/cs-kraptor" to "https://raw.githubusercontent.com/Qazcto7/cs-kraptor/refs/heads/master/repo.json",
)

/**
 * Normalizes the repository URL formats accepted by CloudStream:
 * plain URL, `cloudstreamrepo://...`, `https://cs.repo/?...` wrappers and
 * GitHub web URLs (`github.com/owner/repo`, `/blob/<branch>/<path>`, `/tree/<branch>`).
 */
internal fun normalizeRepositoryUrl(raw: String): String? {
    val fixed = raw.trim()
    if (fixed.isEmpty()) return null
    val unwrapped = fixed.replace(
        Regex("^(cloudstreamrepo://)|(https?://cs\\.repo/\\??)"),
        "",
    )
    val normalized = when {
        unwrapped.startsWith("http://") || unwrapped.startsWith("https://") -> unwrapped
        unwrapped.contains("://") -> return null
        else -> "https://$unwrapped"
    }

    val lower = normalized.lowercase()
    LEGACY_REPOSITORY_REDIRECTS.firstOrNull { (legacy, _) -> lower.contains(legacy) }
        ?.let { return it.second }

    GITHUB_BLOB_REGEX.find(normalized)?.let { match ->
        val (owner, repo, branch, path) = match.destructured
        return "https://raw.githubusercontent.com/$owner/$repo/$branch/$path"
    }
    GITHUB_TREE_REGEX.find(normalized)?.let { match ->
        val owner = match.groupValues[1]
        val repo = match.groupValues[2]
        val branch = match.groupValues[3]
        val path = match.groupValues[4].trim('/').ifBlank { "repo.json" }
        return "https://raw.githubusercontent.com/$owner/$repo/$branch/$path"
    }
    GITHUB_REPO_REGEX.find(normalized)?.let { match ->
        val owner = match.groupValues[1]
        val repo = match.groupValues[2].removeSuffix(".git")
        return "https://raw.githubusercontent.com/$owner/$repo/HEAD/repo.json"
    }

    val uri = runCatching { URI(normalized) }.getOrNull() ?: return null
    if (uri.scheme != "http" && uri.scheme != "https") return null
    if (uri.host.isNullOrBlank()) return null
    return normalized
}
