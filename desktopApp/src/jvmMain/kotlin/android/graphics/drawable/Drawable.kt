package android.graphics.drawable

/** Minimal Android Drawable stub. */
open class Drawable {
    private var alphaValue: Int = 255
    var bounds: android.graphics.Rect? = null

    open fun setBounds(left: Int, top: Int, right: Int, bottom: Int) = Unit
    open fun setAlpha(alpha: Int) {
        alphaValue = alpha
    }

    open fun getAlpha(): Int = alphaValue
    open fun setColorFilter(color: Int) = Unit
    open fun setTint(color: Int) = Unit
}
