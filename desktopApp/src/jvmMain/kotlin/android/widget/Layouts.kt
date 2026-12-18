package android.widget

import android.content.Context
import android.view.ViewGroup

open class LinearLayout @JvmOverloads constructor(context: Context? = null) : ViewGroup(context) {
    private var orientation: Int = VERTICAL
    private var gravity: Int = 0

    fun setOrientation(orientation: Int) {
        this.orientation = orientation
    }

    fun getOrientation(): Int = orientation

    fun setGravity(gravity: Int) {
        this.gravity = gravity
    }

    class LayoutParams @JvmOverloads constructor(
        width: Int = 0,
        height: Int = 0,
    ) : ViewGroup.LayoutParams(width, height) {
        constructor(width: Int, height: Int, weight: Float) : this(width, height) {
            this.weight = weight
        }
    }

    companion object {
        const val HORIZONTAL = 0
        const val VERTICAL = 1
    }
}

open class FrameLayout @JvmOverloads constructor(context: Context? = null) : ViewGroup(context) {
    class LayoutParams @JvmOverloads constructor(
        width: Int = 0,
        height: Int = 0,
    ) : ViewGroup.LayoutParams(width, height)
}

open class RelativeLayout @JvmOverloads constructor(context: Context? = null) : ViewGroup(context) {
    class LayoutParams @JvmOverloads constructor(
        width: Int = 0,
        height: Int = 0,
    ) : ViewGroup.LayoutParams(width, height)
}

open class ScrollView @JvmOverloads constructor(context: Context? = null) : ViewGroup(context) {
    fun setFillViewport(fill: Boolean) = Unit
    fun setVerticalScrollBarEnabled(enabled: Boolean) = Unit
}
