package com.lagradost.cloudstream4.desktop

import com.googlecode.d2j.dex.Dex2jar
import com.googlecode.d2j.reader.BaseDexFileReader
import com.googlecode.d2j.reader.DexFileReader
import com.googlecode.d2j.reader.MultiDexFileReader
import android.content.Context
import android.content.res.Resources
import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.plugins.BasePlugin
import com.lagradost.cloudstream3.plugins.Plugin as CloudStreamPlugin
import com.lagradost.cloudstream3.utils.extractorApis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.URLClassLoader
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.stream.Collectors
import java.util.zip.ZipFile

data class LoadedPlugin(
    val sourceFile: Path,
    val classJar: Path,
    val name: String,
    val version: Int?,
    val plugin: BasePlugin,
    val modifiedAt: Long,
    val size: Long,
    internal val classLoader: URLClassLoader,
)

data class PluginLoadFailure(
    val sourceFile: Path,
    val message: String,
)

data class PluginManagerState(
    val loaded: List<LoadedPlugin> = emptyList(),
    val failures: List<PluginLoadFailure> = emptyList(),
)

/**
 * Loads `.cs3` extension packages on the JVM.
 *
 * A `.cs3` file is a zip containing `manifest.json` and one or more `classes*.dex`
 * files. Android loads those directly with `PathClassLoader`; on the JVM the DEX
 * bytecode is translated to a JVM jar with dex2jar (cached by content hash under
 * `~/.cache/cloudstream/plugin-jars`) and loaded with a parent-first [URLClassLoader]
 * whose parent is the application class loader, so plugins resolve the shared
 * `com.lagradost.cloudstream3` library classes from the app.
 *
 * Only plugins extending `BasePlugin` without Android framework dependencies are
 * supported. Failures are captured per file and exposed through [state].
 */
class JvmPluginManager(
    private val pluginsDir: Path = DesktopPaths.pluginsDir,
    private val jarCacheDir: Path = DesktopPaths.cacheDir.resolve("plugin-jars"),
) {
    init {
        // Extensions using Kraptor's WebViewKernel download a Chromium bundle when this is unset.
        System.setProperty("kraptor.webview.kernel", "desktop")
    }

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }
    private val mutex = Mutex()
    private val loaded = LinkedHashMap<String, LoadedPlugin>()
    private val failures = LinkedHashMap<String, PluginLoadFailure>()
    private val _state = MutableStateFlow(PluginManagerState())
    val state: StateFlow<PluginManagerState> = _state.asStateFlow()

    suspend fun loadAllInstalled() = withContext(Dispatchers.IO) {
        val files = findInstalledPluginFiles()
        mutex.withLock {
            val present = files.map { it.toString() }.toSet()
            val missingLoaded = loaded.keys.filter { it !in present }
            for (key in missingLoaded) {
                loaded.remove(key)?.let { unloadEntry(it) }
            }
            val missingFailures = failures.keys.filter { it !in present }
            for (key in missingFailures) failures.remove(key)
            if (missingLoaded.isNotEmpty() || missingFailures.isNotEmpty()) publishLocked()
        }
        for (file in files) {
            ensureLoaded(file)
        }
    }

    suspend fun ensureLoaded(file: Path) = withContext(Dispatchers.IO) {
        val normalized = file.toAbsolutePath().normalize()
        val key = normalized.toString()
        mutex.withLock {
            if (!Files.isRegularFile(normalized)) {
                loaded.remove(key)?.let { unloadEntry(it) }
                failures.remove(key)
                publishLocked()
                return@withLock
            }

            val modifiedAt = Files.getLastModifiedTime(normalized).toMillis()
            val size = Files.size(normalized)
            val existing = loaded[key]
            if (existing != null && existing.modifiedAt == modifiedAt && existing.size == size) {
                return@withLock
            }
            if (existing != null) {
                unloadEntry(existing)
                loaded.remove(key)
            }
            failures.remove(key)

            runCatching { loadPluginInternal(normalized, modifiedAt, size) }
                .onSuccess { plugin ->
                    loaded[key] = plugin
                    failures.remove(key)
                }
                .onFailure { error ->
                    failures[key] = PluginLoadFailure(
                        sourceFile = normalized,
                        message = error.readableMessage(),
                    )
                }
            publishLocked()
        }
    }

    suspend fun unloadPlugin(file: Path) = withContext(Dispatchers.IO) {
        val key = file.toAbsolutePath().normalize().toString()
        mutex.withLock {
            loaded.remove(key)?.let { unloadEntry(it) }
            failures.remove(key)
            publishLocked()
        }
    }

    private fun publishLocked() {
        _state.value = PluginManagerState(
            loaded = loaded.values.toList(),
            failures = failures.values.toList(),
        )
    }

    private fun findInstalledPluginFiles(): List<Path> {
        if (!Files.isDirectory(pluginsDir)) return emptyList()
        return Files.walk(pluginsDir).use { stream ->
            stream
                .filter { path ->
                    Files.isRegularFile(path) && path.fileName.toString().endsWith(".cs3")
                }
                .map { it.toAbsolutePath().normalize() }
                .sorted()
                .collect(Collectors.toList())
        }
    }

    private fun loadPluginInternal(file: Path, modifiedAt: Long, size: Long): LoadedPlugin {
        val manifest: PluginManifest
        val dexBytes: List<ByteArray>
        ZipFile(file.toFile()).use { zip ->
            val manifestEntry = zip.getEntry("manifest.json")
                ?: throw IOException("No manifest.json in ${file.fileName}")
            manifest = zip.getInputStream(manifestEntry).use { input ->
                json.decodeFromString<PluginManifest>(input.readBytes().decodeToString())
            }
            val dexEntries = zip.entries().asSequence()
                .filter { it.name.matches(DEX_ENTRY_REGEX) }
                .sortedBy { entry ->
                    if (entry.name == "classes.dex") -1
                    else entry.name.removePrefix("classes").removeSuffix(".dex").toIntOrNull() ?: Int.MAX_VALUE
                }
                .toList()
            if (dexEntries.isEmpty()) {
                throw IOException("No classes.dex in ${file.fileName}")
            }
            dexBytes = dexEntries.map { entry ->
                zip.getInputStream(entry).use { it.readBytes() }
            }
        }

        val pluginClassName = manifest.pluginClassName?.takeIf { it.isNotBlank() }
            ?: throw IOException("manifest.json has no pluginClassName")
        val jar = translateDexToJar(dexBytes)
        val classLoader = URLClassLoader(
            arrayOf(jar.toUri().toURL()),
            BasePlugin::class.java.classLoader,
        )
        val filename = file.toString()
        var instance: BasePlugin? = null
        try {
            val pluginClass = classLoader.loadClass(pluginClassName)
            if (!BasePlugin::class.java.isAssignableFrom(pluginClass)) {
                throw IOException(
                    "$pluginClassName does not extend BasePlugin or Plugin"
                )
            }
            instance = pluginClass.getDeclaredConstructor().newInstance() as BasePlugin
            instance.filename = filename
            if (instance is CloudStreamPlugin) {
                if (manifest.requiresResources) {
                    instance.resources = Resources()
                }
                instance.load(desktopPluginContext)
            } else {
                instance.load()
            }
            return LoadedPlugin(
                sourceFile = file,
                classJar = jar,
                name = manifest.name ?: file.fileName.toString().removeSuffix(".cs3"),
                version = manifest.version,
                plugin = instance,
                modifiedAt = modifiedAt,
                size = size,
                classLoader = classLoader,
            )
        } catch (t: Throwable) {
            instance?.let { plugin ->
                runCatching { plugin.beforeUnload() }
            }
            removeRegistrations(filename)
            runCatching { classLoader.close() }
            throw t
        }
    }

    private fun translateDexToJar(dexBytes: List<ByteArray>): Path {
        val digest = MessageDigest.getInstance("SHA-256")
        dexBytes.forEach { digest.update(it) }
        val cacheKey = digest.digest().joinToString("") { "%02x".format(it) } + "-v2"
        Files.createDirectories(jarCacheDir)
        val target = jarCacheDir.resolve("$cacheKey.jar")
        if (Files.isRegularFile(target) && Files.size(target) > 0L) {
            return target
        }

        val readers = dexBytes.map { DexFileReader(it) }
        val reader: BaseDexFileReader = if (readers.size == 1) {
            readers.first()
        } else {
            MultiDexFileReader(readers)
        }
        val temp = Files.createTempFile(jarCacheDir, "plugin-", ".jar.tmp")
        try {
            Dex2jar.from(reader).dontSanitizeNames(true).to(temp)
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
        return target
    }

    private fun unloadEntry(entry: LoadedPlugin) {
        runCatching { entry.plugin.beforeUnload() }
        removeRegistrations(entry.plugin.filename ?: entry.sourceFile.toString())
        runCatching { entry.classLoader.close() }
    }

    private fun removeRegistrations(filename: String?) {
        if (filename == null) return
        runCatching {
            APIHolder.apis.filter { it.sourcePlugin == filename }.forEach {
                APIHolder.removePluginMapping(it)
            }
        }
        runCatching {
            APIHolder.allProviders.withLock {
                APIHolder.allProviders.removeAll { it.sourcePlugin == filename }
            }
        }
        runCatching {
            extractorApis.withLock {
                extractorApis.removeAll { it.sourcePlugin == filename }
            }
        }
    }

    @Serializable
    private data class PluginManifest(
        val name: String? = null,
        val pluginClassName: String? = null,
        val requiresResources: Boolean = false,
        val version: Int? = null,
    )

    companion object {
        private val DEX_ENTRY_REGEX = Regex("classes\\d*\\.dex")
    }
}

internal fun Throwable.readableMessage(): String =
    message?.takeIf { it.isNotBlank() } ?: this::class.simpleName ?: "Unknown error"
