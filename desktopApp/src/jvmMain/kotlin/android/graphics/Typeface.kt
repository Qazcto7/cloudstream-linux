package android.graphics

/** Minimal Android Typeface stub. */
open class Typeface private constructor(private val style: Int = NORMAL) {
    val isBold: Boolean get() = (style and BOLD) != 0
    val isItalic: Boolean get() = (style and ITALIC) != 0

    companion object {
        const val NORMAL = 0
        const val BOLD = 1
        const val ITALIC = 2
        const val BOLD_ITALIC = 3

        @JvmField
        val DEFAULT: Typeface = Typeface(NORMAL)

        @JvmField
        val DEFAULT_BOLD: Typeface = Typeface(BOLD)

        @JvmStatic
        fun create(typeface: Typeface?, style: Int): Typeface = Typeface(style)

        @JvmStatic
        fun createFromFile(path: String): Typeface? = null

        @JvmStatic
        fun defaultFromStyle(style: Int): Typeface = Typeface(style)
    }
}
