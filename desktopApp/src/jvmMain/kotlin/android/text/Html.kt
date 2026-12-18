package android.text

/** Minimal `Spanned` marker; the desktop runtime stores plain text. */
interface Spanned : CharSequence

class SpannedString(private val text: String) : Spanned {
    override val length: Int get() = text.length
    override fun get(index: Int): Char = text[index]
    override fun subSequence(startIndex: Int, endIndex: Int): CharSequence =
        text.subSequence(startIndex, endIndex)

    override fun toString(): String = text
}

object Html {
    @JvmStatic
    fun fromHtml(source: String?): Spanned = SpannedString(htmlToPlainText(source ?: ""))

    @JvmStatic
    fun fromHtml(source: String?, flags: Int): Spanned = fromHtml(source)

    @JvmStatic
    fun escapeHtml(text: String?): String = text.orEmpty()
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    private fun htmlToPlainText(html: String): String {
        val withBreaks = html
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</p\\s*>"), "\n")
            .replace(Regex("(?i)</div\\s*>"), "\n")
        val stripped = withBreaks.replace(Regex("<[^>]+>"), "")
        return decodeEntities(stripped)
    }

    private fun decodeEntities(text: String): String {
        val numeric = Regex("&#(x?[0-9a-fA-F]+);").replace(text) { match ->
            val value = match.groupValues[1]
            val codePoint = runCatching {
                if (value.startsWith("x", ignoreCase = true)) value.drop(1).toInt(16)
                else value.toInt(10)
            }.getOrNull()
            codePoint?.let { String(Character.toChars(it)) } ?: match.value
        }
        return numeric
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
    }
}
