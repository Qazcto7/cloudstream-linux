package android.graphics

/** Minimal Bitmap stub (used in WebView callback signatures). */
class Bitmap private constructor(
    private val bitmapWidth: Int = 0,
    private val bitmapHeight: Int = 0,
) {
    val width: Int get() = bitmapWidth
    val height: Int get() = bitmapHeight

    fun recycle() = Unit
    fun isRecycled(): Boolean = false

    companion object {
        @JvmStatic
        fun createBitmap(width: Int, height: Int, config: Config? = null): Bitmap =
            Bitmap(width, height)

        enum class Config { ARGB_8888, RGB_565, ALPHA_8 }
    }
}
