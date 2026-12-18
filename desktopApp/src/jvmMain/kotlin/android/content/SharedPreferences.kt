package android.content

import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Base64
import java.util.Properties

/** Minimal [SharedPreferences] interface backed by disk for extensions. */
interface SharedPreferences {
    fun getString(key: String?, defValue: String?): String? = defValue
    fun getStringSet(key: String?, defValues: Set<String>?): Set<String>? = defValues
    fun getInt(key: String?, defValue: Int): Int = defValue
    fun getLong(key: String?, defValue: Long): Long = defValue
    fun getFloat(key: String?, defValue: Float): Float = defValue
    fun getBoolean(key: String?, defValue: Boolean): Boolean = defValue
    fun contains(key: String?): Boolean
    fun getAll(): Map<String, *>
    fun edit(): Editor

    interface Editor {
        fun putString(key: String?, value: String?): Editor
        fun putStringSet(key: String?, values: Set<String>?): Editor
        fun putInt(key: String?, value: Int): Editor
        fun putLong(key: String?, value: Long): Editor
        fun putFloat(key: String?, value: Float): Editor
        fun putBoolean(key: String?, value: Boolean): Editor
        fun remove(key: String?): Editor
        fun clear(): Editor
        fun commit(): Boolean
        fun apply()
    }
}

/**
 * File-backed [SharedPreferences] stored as Java properties under
 * `~/.local/share/cloudstream/shared_prefs`. Extensions such as Kraptor's
 * providers cache their current domains here, so values must survive between
 * calls to `Context.getSharedPreferences`.
 */
internal class PersistentSharedPreferences(private val file: File) : SharedPreferences {
    private val lock = Any()
    private val values = LinkedHashMap<String, Any?>()

    init {
        loadLocked()
    }

    private fun loadLocked() {
        if (!file.isFile) return
        runCatching {
            val props = Properties()
            file.inputStream().use { props.load(it) }
            props.stringPropertyNames().forEach { key ->
                decodeValue(props.getProperty(key))?.let { value -> values[key] = value }
            }
        }.onFailure {
            System.err.println("CloudStream: unable to read shared preferences ${file.path}: ${it.message}")
        }
    }

    override fun getString(key: String?, defValue: String?): String? =
        synchronized(lock) { (values[key] as? String) ?: defValue }

    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String?, defValues: Set<String>?): Set<String>? =
        synchronized(lock) { (values[key] as? Set<String>) ?: defValues }

    override fun getInt(key: String?, defValue: Int): Int =
        synchronized(lock) { (values[key] as? Int) ?: defValue }

    override fun getLong(key: String?, defValue: Long): Long =
        synchronized(lock) { (values[key] as? Long) ?: defValue }

    override fun getFloat(key: String?, defValue: Float): Float =
        synchronized(lock) { (values[key] as? Float) ?: defValue }

    override fun getBoolean(key: String?, defValue: Boolean): Boolean =
        synchronized(lock) { (values[key] as? Boolean) ?: defValue }

    override fun contains(key: String?): Boolean = synchronized(lock) { values.containsKey(key) }

    override fun getAll(): Map<String, *> = synchronized(lock) { values.toMap() }

    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        private val updates = LinkedHashMap<String, Any?>()
        private val removals = LinkedHashSet<String>()
        private var clearAll = false

        private fun put(key: String?, value: Any?): SharedPreferences.Editor {
            if (key != null) {
                if (value == null) {
                    removals.add(key)
                    updates.remove(key)
                } else {
                    removals.remove(key)
                    updates[key] = value
                }
            }
            return this
        }

        override fun putString(key: String?, value: String?): SharedPreferences.Editor = put(key, value)

        override fun putStringSet(key: String?, values: Set<String>?): SharedPreferences.Editor {
            if (key != null && values == null) {
                removals.add(key)
                updates.remove(key)
                return this
            }
            return put(key, values?.toSet())
        }

        override fun putInt(key: String?, value: Int): SharedPreferences.Editor = put(key, value)

        override fun putLong(key: String?, value: Long): SharedPreferences.Editor = put(key, value)

        override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = put(key, value)

        override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = put(key, value)

        override fun remove(key: String?): SharedPreferences.Editor {
            if (key != null) {
                removals.add(key)
                updates.remove(key)
            }
            return this
        }

        override fun clear(): SharedPreferences.Editor {
            clearAll = true
            updates.clear()
            removals.clear()
            return this
        }

        override fun commit(): Boolean {
            synchronized(lock) {
                if (clearAll) values.clear()
                removals.forEach { values.remove(it) }
                values.putAll(updates)
                return saveLocked()
            }
        }

        override fun apply() {
            commit()
        }
    }

    private fun saveLocked(): Boolean = runCatching {
        val props = Properties()
        values.forEach { (key, value) ->
            encodeValue(value)?.let { props.setProperty(key, it) }
        }
        val parent = file.absoluteFile.parentFile
        parent?.mkdirs()
        val temp = File.createTempFile("prefs-", ".tmp", parent ?: file.absoluteFile.parentFile)
        try {
            temp.outputStream().use { props.store(it, "CloudStream shared preferences") }
            try {
                Files.move(
                    temp.toPath(),
                    file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } catch (t: Throwable) {
            temp.delete()
            throw t
        }
    }.onFailure {
        System.err.println("CloudStream: unable to save shared preferences ${file.path}: ${it.message}")
    }.isSuccess

    private fun encodeValue(value: Any?): String? = when (value) {
        is String -> "S:" + Base64.getEncoder().encodeToString(value.toByteArray(Charsets.UTF_8))
        is Set<*> -> "T:" + value.filterNotNull().joinToString(",") { item ->
            Base64.getEncoder().encodeToString(item.toString().toByteArray(Charsets.UTF_8))
        }
        is Int -> "I:$value"
        is Long -> "L:$value"
        is Float -> "F:$value"
        is Boolean -> "B:$value"
        else -> null
    }

    private fun decodeValue(raw: String?): Any? {
        if (raw == null || raw.length < 2) return null
        return when (raw.substring(0, 2)) {
            "S:" -> runCatching {
                String(Base64.getDecoder().decode(raw.substring(2)), Charsets.UTF_8)
            }.getOrNull()
            "T:" -> runCatching {
                val payload = raw.substring(2)
                if (payload.isEmpty()) emptySet() else payload.split(',').map { encoded ->
                    String(Base64.getDecoder().decode(encoded), Charsets.UTF_8)
                }.toSet()
            }.getOrNull()
            "I:" -> raw.substring(2).toIntOrNull()
            "L:" -> raw.substring(2).toLongOrNull()
            "F:" -> raw.substring(2).toFloatOrNull()
            "B:" -> raw.substring(2).toBooleanStrictOrNull()
            else -> null
        }
    }

    companion object {
        private val instances = HashMap<String, PersistentSharedPreferences>()

        fun forFile(file: File): SharedPreferences = synchronized(instances) {
            instances.getOrPut(file.absolutePath) { PersistentSharedPreferences(file) }
        }
    }
}

internal class InMemorySharedPreferences : SharedPreferences {
    private val values = LinkedHashMap<String, Any?>()

    override fun getString(key: String?, defValue: String?): String? =
        (values[key] as? String) ?: defValue

    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String?, defValues: Set<String>?): Set<String>? =
        (values[key] as? Set<String>) ?: defValues

    override fun getInt(key: String?, defValue: Int): Int = (values[key] as? Int) ?: defValue
    override fun getLong(key: String?, defValue: Long): Long = (values[key] as? Long) ?: defValue
    override fun getFloat(key: String?, defValue: Float): Float = (values[key] as? Float) ?: defValue
    override fun getBoolean(key: String?, defValue: Boolean): Boolean =
        (values[key] as? Boolean) ?: defValue

    override fun contains(key: String?): Boolean = values.containsKey(key)
    override fun getAll(): Map<String, *> = values.toMap()
    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        private val updates = LinkedHashMap<String, Any?>()
        private val removals = LinkedHashSet<String>()
        private var clearAll = false

        private fun put(key: String?, value: Any?): SharedPreferences.Editor {
            if (key != null) updates[key] = value
            return this
        }

        override fun putString(key: String?, value: String?): SharedPreferences.Editor = put(key, value)
        override fun putStringSet(key: String?, values: Set<String>?): SharedPreferences.Editor =
            put(key, values?.toSet())

        override fun putInt(key: String?, value: Int): SharedPreferences.Editor = put(key, value)
        override fun putLong(key: String?, value: Long): SharedPreferences.Editor = put(key, value)
        override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = put(key, value)
        override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = put(key, value)

        override fun remove(key: String?): SharedPreferences.Editor {
            if (key != null) {
                removals.add(key)
                updates.remove(key)
            }
            return this
        }

        override fun clear(): SharedPreferences.Editor {
            clearAll = true
            updates.clear()
            removals.clear()
            return this
        }

        override fun commit(): Boolean {
            if (clearAll) values.clear()
            removals.forEach { values.remove(it) }
            values.putAll(updates)
            return true
        }

        override fun apply() {
            commit()
        }
    }
}
