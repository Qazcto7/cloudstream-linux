package android.view

import android.content.Context

open class View @JvmOverloads constructor(protected var context: Context? = null) {
    interface OnClickListener {
        fun onClick(v: View?)
    }

    private var onClickListener: OnClickListener? = null
    private var visibility: Int = VISIBLE
    private var layoutParams: ViewGroup.LayoutParams? = null

    open fun setOnClickListener(listener: OnClickListener?) {
        onClickListener = listener
    }

    open fun performClick(): Boolean = onClickListener?.let { it.onClick(this); true } ?: false

    open fun setVisibility(visibility: Int) {
        this.visibility = visibility
    }

    open fun getVisibility(): Int = visibility

    open fun setLayoutParams(params: ViewGroup.LayoutParams?) {
        layoutParams = params
    }

    open fun getLayoutParams(): ViewGroup.LayoutParams? = layoutParams

    open fun getParent(): ViewGroup? = null

    open fun invalidate() = Unit

    open fun requestLayout() = Unit

    open fun setBackgroundColor(color: Int) = Unit

    companion object {
        const val VISIBLE = 0
        const val INVISIBLE = 4
        const val GONE = 8
    }
}

open class ViewGroup @JvmOverloads constructor(context: Context? = null) : View(context) {
    open class LayoutParams @JvmOverloads constructor(
        var width: Int = 0,
        var height: Int = 0,
    ) {
        var weight: Float = 0f
    }

    open fun addView(view: View?) = Unit
    open fun removeAllViews() = Unit
    open fun getChildCount(): Int = 0
    open fun getChildAt(index: Int): View? = null
}
