package android.graphics.drawable

/** Minimal GradientDrawable stub. */
open class GradientDrawable : android.graphics.drawable.Drawable() {
    private var color: Int = 0
    private var cornerRadius: Float = 0f
    private var shape: Int = 0

    fun setColor(color: Int) {
        this.color = color
    }

    fun setShape(shape: Int) {
        this.shape = shape
    }

    fun setCornerRadius(radius: Float) {
        cornerRadius = radius
    }

    fun setCornerRadii(radii: FloatArray?) = Unit
    fun setStroke(width: Int, color: Int) = Unit
    fun setGradientType(gradientType: Int) = Unit
    fun setOrientation(orientation: Int) = Unit
}
