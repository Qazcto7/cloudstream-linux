package android.text

/** Subset of `android.text.TextUtils`. */
object TextUtils {
    @JvmStatic
    fun isEmpty(str: CharSequence?): Boolean = str.isNullOrEmpty()

    @JvmStatic
    fun equals(a: CharSequence?, b: CharSequence?): Boolean = a == b

    @JvmStatic
    fun join(delimiter: CharSequence?, tokens: Iterable<*>?): String {
        if (tokens == null) return ""
        val sep = delimiter?.toString() ?: ""
        return tokens.joinToString(sep) { it?.toString() ?: "" }
    }

    @JvmStatic
    fun join(delimiter: CharSequence?, vararg tokens: Any?): String {
        val sep = delimiter?.toString() ?: ""
        return tokens.joinToString(sep) { it?.toString() ?: "" }
    }

    @JvmStatic
    fun split(text: String?, expression: String?): Array<String> {
        if (text.isNullOrEmpty() || expression.isNullOrEmpty()) return emptyArray()
        return text.split(Regex(expression)).dropLastWhile { it.isEmpty() }.toTypedArray()
    }

    @JvmStatic
    fun htmlEncode(s: String?): String? = s
        ?.replace("&", "&amp;")
        ?.replace("<", "&lt;")
        ?.replace(">", "&gt;")
        ?.replace("\"", "&quot;")
        ?.replace("'", "&#39;")
}
