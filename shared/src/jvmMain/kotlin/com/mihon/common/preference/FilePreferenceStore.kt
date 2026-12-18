package com.mihon.common.preference

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.Base64
import java.util.Properties

/**
 * File-backed [PreferenceStore] for JVM/desktop targets.
 *
 * Values are stored in a standard [Properties] file so settings survive restarts
 * and can be edited by hand. Writes are synchronous and atomic (temp file + move).
 *
 * Default location: `${XDG_CONFIG_HOME:-~/.config}/cloudstream/settings.properties`
 * Override with the `cloudstream.preferences.file` system property.
 *
 * All values are persisted as strings; primitive accessors parse them back.
 */
class FilePreferenceStore(
    val file: Path = defaultFile(),
) : PreferenceStore {

    private val lock = Any()
    private val values = Properties()
    private val keyFlow = MutableSharedFlow<String?>(extraBufferCapacity = 64)

    @Volatile
    private var reportedWriteFailure = false

    init {
        loadFromDisk()
    }

    private fun loadFromDisk() {
        synchronized(lock) {
            if (!Files.isRegularFile(file)) return
            runCatching {
                Files.newBufferedReader(file, StandardCharsets.UTF_8).use { reader ->
                    values.load(reader)
                }
            }
        }
    }

    private fun persistLocked() {
        runCatching {
            val absolute = file.toAbsolutePath()
            val parent = absolute.parent ?: return@runCatching
            Files.createDirectories(parent)
            val temp = Files.createTempFile(parent, absolute.fileName.toString(), ".tmp")
            try {
                Files.newBufferedWriter(temp, StandardCharsets.UTF_8).use { writer ->
                    values.store(writer, "CloudStream settings")
                }
                try {
                    Files.move(
                        temp,
                        absolute,
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE
                    )
                } catch (_: AtomicMoveNotSupportedException) {
                    Files.move(temp, absolute, StandardCopyOption.REPLACE_EXISTING)
                }
            } catch (t: Throwable) {
                Files.deleteIfExists(temp)
                throw t
            }
        }.onFailure { error ->
            if (!reportedWriteFailure) {
                reportedWriteFailure = true
                System.err.println("CloudStream: unable to save preferences to $file: ${error.message}")
            }
        }
    }

    private fun rawValue(key: String): String? = synchronized(lock) { values.getProperty(key) }

    private fun store(key: String, value: String) {
        synchronized(lock) {
            values.setProperty(key, value)
            persistLocked()
        }
        keyFlow.tryEmit(key)
    }

    private fun remove(key: String) {
        val existed = synchronized(lock) {
            val removed = values.remove(key) != null
            if (removed) persistLocked()
            removed
        }
        if (existed) keyFlow.tryEmit(key)
    }

    private fun allValues(): Map<String, String> = synchronized(lock) {
        values.stringPropertyNames().associateWith { values.getProperty(it) }
    }

    override fun getString(key: String, defaultValue: String): PreferenceData<String> =
        preference(
            key = key,
            defaultValue = defaultValue,
            read = { it },
            write = { it },
        )

    override fun getLong(key: String, defaultValue: Long): PreferenceData<Long> =
        preference(
            key = key,
            defaultValue = defaultValue,
            read = { it.toLongOrNull() },
            write = { it.toString() },
        )

    override fun getInt(key: String, defaultValue: Int): PreferenceData<Int> =
        preference(
            key = key,
            defaultValue = defaultValue,
            read = { it.toIntOrNull() },
            write = { it.toString() },
        )

    override fun getFloat(key: String, defaultValue: Float): PreferenceData<Float> =
        preference(
            key = key,
            defaultValue = defaultValue,
            read = { it.toFloatOrNull() },
            write = { it.toString() },
        )

    override fun getBoolean(key: String, defaultValue: Boolean): PreferenceData<Boolean> =
        preference(
            key = key,
            defaultValue = defaultValue,
            read = { it.toBooleanStrictOrNull() },
            write = { it.toString() },
        )

    override fun getStringSet(
        key: String,
        defaultValue: Set<String>,
    ): PreferenceData<Set<String>> =
        preference(
            key = key,
            defaultValue = defaultValue,
            read = ::decodeSet,
            write = ::encodeSet,
        )

    override fun <T> getObjectFromString(
        key: String,
        defaultValue: T,
        serializer: (T) -> String,
        deserializer: (String) -> T,
    ): PreferenceData<T> = preference(
        key = key,
        defaultValue = defaultValue,
        read = { runCatching { deserializer(it) }.getOrNull() },
        write = serializer,
    )

    override fun <T> getObjectFromInt(
        key: String,
        defaultValue: T,
        serializer: (T) -> Int,
        deserializer: (Int) -> T,
    ): PreferenceData<T> = preference(
        key = key,
        defaultValue = defaultValue,
        read = { raw -> raw.toIntOrNull()?.let { runCatching { deserializer(it) }.getOrNull() } },
        write = { serializer(it).toString() },
    )

    override fun <T> getObjectSetFromStringSet(
        key: String,
        defaultValue: Set<T>,
        serializer: (T) -> String,
        deserializer: (String) -> T?,
    ): PreferenceData<Set<T>> = preference(
        key = key,
        defaultValue = defaultValue,
        read = { raw ->
            decodeSet(raw)?.mapNotNull { element ->
                runCatching { deserializer(element) }.getOrNull()
            }?.toSet()
        },
        write = { set -> encodeSet(set.map(serializer).toSet()) },
    )

    override fun getAll(): Map<String, *> = allValues()

    private fun <T> preference(
        key: String,
        defaultValue: T,
        read: (String) -> T?,
        write: (T) -> String,
    ): PreferenceData<T> = FilePreference(key, defaultValue, read, write)

    private inner class FilePreference<T>(
        private val prefKey: String,
        private val fallback: T,
        private val read: (String) -> T?,
        private val write: (T) -> String,
    ) : PreferenceData<T> {
        override fun key(): String = prefKey

        override fun get(): T {
            val raw = rawValue(prefKey) ?: return fallback
            return read(raw) ?: fallback
        }

        override fun set(value: T) {
            store(prefKey, write(value))
        }

        override fun isSet(): Boolean = synchronized(lock) { values.containsKey(prefKey) }

        override fun delete() = remove(prefKey)

        override fun defaultValue(): T = fallback

        override fun changes(): Flow<T> = keyFlow
            .filter { it == prefKey || it == null }
            .onStart { emit(null) }
            .map { get() }
            .conflate()

        override fun stateIn(scope: CoroutineScope): StateFlow<T> =
            changes().stateIn(scope, SharingStarted.Eagerly, get())
    }

    companion object {
        private const val SET_ELEMENT_PREFIX = "."

        fun defaultFile(): Path {
            val override = System.getProperty("cloudstream.preferences.file")
            if (!override.isNullOrBlank()) return Path.of(override)
            val configHome = System.getenv("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() }
                ?: Path.of(System.getProperty("user.home"), ".config").toString()
            return Path.of(configHome, "cloudstream", "settings.properties")
        }

        /** Empty set encodes as "", every element is prefixed with "." + base64(utf8). */
        internal fun encodeSet(values: Set<String>): String =
            values.joinToString(",") { SET_ELEMENT_PREFIX + Base64.getEncoder().encodeToString(it.toByteArray(StandardCharsets.UTF_8)) }

        internal fun decodeSet(raw: String): Set<String>? {
            if (raw.isEmpty()) return emptySet()
            return runCatching {
                raw.split(",").mapTo(LinkedHashSet()) { part ->
                    val encoded = part.removePrefix(SET_ELEMENT_PREFIX)
                    String(Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8)
                }
            }.getOrNull()
        }
    }
}
