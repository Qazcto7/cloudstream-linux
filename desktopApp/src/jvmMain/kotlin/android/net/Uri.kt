package android.net

import java.io.File
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

/** Lightweight desktop implementation of the most common `android.net.Uri` APIs. */
class Uri private constructor(private val raw: String) {
    private val parsed: URI? = runCatching { URI(raw) }.getOrNull()

    override fun toString(): String = raw

    fun getScheme(): String? = parsed?.scheme

    fun getHost(): String? = parsed?.host

    fun getAuthority(): String? = parsed?.rawAuthority

    fun getPath(): String? = parsed?.path ?: raw.substringBefore('?').substringBefore('#').substringAfter("://", "").substringAfter('/', "").takeIf { it.isNotEmpty() }

    fun getQuery(): String? = parsed?.rawQuery ?: raw.substringAfter('?', "").substringBefore('#').takeIf { raw.contains('?') }

    fun getFragment(): String? = parsed?.rawFragment ?: raw.substringAfter('#', "").takeIf { raw.contains('#') }

    fun getPort(): Int = parsed?.port ?: -1

    fun getLastPathSegment(): String? {
        val path = getPath() ?: return null
        return path.trimEnd('/').substringAfterLast('/', "")
    }

    fun getPathSegments(): List<String> {
        val path = getPath() ?: return emptyList()
        return path.split('/').filter { it.isNotEmpty() }
    }

    fun getQueryParameter(key: String): String? {
        val query = getQuery() ?: return null
        val parts = query.split('&')
        for (part in parts) {
            if (part.isEmpty()) continue
            val name = decode(part.substringBefore('='))
            if (name == key) {
                return if (part.contains('=')) decode(part.substringAfter('=')) else ""
            }
        }
        return null
    }

    fun getQueryParameters(key: String): List<String> {
        val query = getQuery() ?: return emptyList()
        return query.split('&').mapNotNull { part ->
            if (part.isEmpty()) return@mapNotNull null
            val name = decode(part.substringBefore('='))
            if (name != key) return@mapNotNull null
            if (part.contains('=')) decode(part.substringAfter('=')) else ""
        }
    }

    fun getQueryParameterNames(): Set<String> {
        val query = getQuery() ?: return emptySet()
        return query.split('&').mapNotNull { part ->
            part.substringBefore('=').takeIf { it.isNotEmpty() }?.let(::decode)
        }.toCollection(LinkedHashSet())
    }

    fun isHierarchical(): Boolean = parsed?.isOpaque == false

    fun buildUpon(): Builder = Builder(raw)

    class Builder internal constructor(private var current: String) {
        fun appendPath(newSegment: String?): Builder {
            if (!newSegment.isNullOrEmpty()) {
                current = current.trimEnd('/') + "/" + encode(newSegment)
            }
            return this
        }

        fun appendQueryParameter(key: String, value: String?): Builder {
            val separator = if (current.contains('?')) "&" else "?"
            current = current + separator + encode(key) + "=" + encode(value ?: "")
            return this
        }

        fun appendEncodedPath(newSegment: String?): Builder {
            if (!newSegment.isNullOrEmpty()) {
                current = current.trimEnd('/') + "/" + newSegment
            }
            return this
        }

        fun build(): Uri = Uri(current)
    }

    companion object {
        @JvmField
        val EMPTY: Uri = Uri("")

        @JvmStatic
        fun parse(uriString: String?): Uri = Uri(uriString ?: "")

        @JvmStatic
        fun fromFile(file: File?): Uri = Uri(file?.toURI()?.toString() ?: "")

        @JvmStatic
        fun encode(s: String?): String? =
            s?.let { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }

        @JvmStatic
        fun decode(s: String?): String? =
            s?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
    }
}
