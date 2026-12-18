package android.graphics

/** Minimal Android Color helper. */
object Color {
    const val BLACK = 0xFF000000.toInt()
    const val DKGRAY = 0xFF444444.toInt()
    const val GRAY = 0xFF888888.toInt()
    const val LTGRAY = 0xFFCCCCCC.toInt()
    const val WHITE = 0xFFFFFFFF.toInt()
    const val RED = 0xFFFF0000.toInt()
    const val GREEN = 0xFF00FF00.toInt()
    const val BLUE = 0xFF0000FF.toInt()
    const val YELLOW = 0xFFFFFF00.toInt()
    const val CYAN = 0xFF00FFFF.toInt()
    const val MAGENTA = 0xFFFF00FF.toInt()
    const val TRANSPARENT = 0

    @JvmStatic
    fun parseColor(colorString: String): Int {
        val value = colorString.trim().removePrefix("#")
        return when (value.length) {
            3 -> {
                val r = value[0].digitToInt(16) * 17
                val g = value[1].digitToInt(16) * 17
                val b = value[2].digitToInt(16) * 17
                0xFF000000.toInt() or (r shl 16) or (g shl 8) or b
            }
            6 -> 0xFF000000.toInt() or value.toInt(16)
            8 -> value.toLong(16).toInt()
            else -> 0
        }
    }

    @JvmStatic
    fun rgb(red: Int, green: Int, blue: Int): Int =
        0xFF000000.toInt() or ((red and 0xFF) shl 16) or ((green and 0xFF) shl 8) or (blue and 0xFF)

    @JvmStatic
    fun argb(alpha: Int, red: Int, green: Int, blue: Int): Int =
        ((alpha and 0xFF) shl 24) or ((red and 0xFF) shl 16) or ((green and 0xFF) shl 8) or (blue and 0xFF)

    @JvmStatic
    fun red(color: Int): Int = (color shr 16) and 0xFF

    @JvmStatic
    fun green(color: Int): Int = (color shr 8) and 0xFF

    @JvmStatic
    fun blue(color: Int): Int = color and 0xFF

    @JvmStatic
    fun alpha(color: Int): Int = (color ushr 24) and 0xFF
}
