package android.view

import android.content.Context
import android.graphics.drawable.Drawable

open class View @JvmOverloads constructor(protected var context: Context? = null) {
    interface OnClickListener {
        fun onClick(v: View?)
    }

    interface OnKeyListener {
        fun onKey(v: View?, keyCode: Int, event: KeyEvent?): Boolean
    }

    interface OnFocusChangeListener {
        fun onFocusChange(v: View?, hasFocus: Boolean)
    }

    private var onClickListener: OnClickListener? = null
    private var visibility: Int = VISIBLE
    private var layoutParams: ViewGroup.LayoutParams? = null
    private var parent: ViewParent? = null

    open fun setOnClickListener(listener: OnClickListener?) {
        onClickListener = listener
    }

    open fun setOnKeyListener(listener: OnKeyListener?) = Unit

    open fun setOnFocusChangeListener(listener: OnFocusChangeListener?) = Unit

    open fun performClick(): Boolean = onClickListener?.let { it.onClick(this); true } ?: false

    open fun setVisibility(visibility: Int) {
        this.visibility = visibility
    }

    open fun getVisibility(): Int = visibility

    open fun setLayoutParams(params: ViewGroup.LayoutParams?) {
        layoutParams = params
    }

    open fun getLayoutParams(): ViewGroup.LayoutParams? = layoutParams

    open fun getParent(): ViewParent? = parent

    internal fun setParentInternal(newParent: ViewParent?) {
        parent = newParent
    }

    open fun invalidate() = Unit

    open fun requestLayout() = Unit

    open fun setBackgroundColor(color: Int) = Unit

    open fun setBackground(drawable: Drawable?) = Unit

    open fun setBackgroundResource(resId: Int) = Unit

    open fun setPadding(left: Int, top: Int, right: Int, bottom: Int) = Unit

    open fun setTag(tag: Any?) = Unit

    open fun getTag(): Any? = null

    companion object {
        const val VISIBLE = 0
        const val INVISIBLE = 4
        const val GONE = 8
        const val NO_ID = -1
    }
}

interface ViewParent {
    fun requestLayout()
}

open class ViewGroup @JvmOverloads constructor(context: Context? = null) : View(context), ViewParent {
    open class LayoutParams @JvmOverloads constructor(
        var width: Int = 0,
        var height: Int = 0,
    ) {
        var weight: Float = 0f
        var gravity: Int = 0
    }

    private val children = mutableListOf<View?>()

    open fun addView(view: View?) {
        children.add(view)
        view?.setParentInternal(this)
    }

    open fun addView(view: View?, params: ViewGroup.LayoutParams?) {
        view?.setLayoutParams(params)
        addView(view)
    }

    open fun removeAllViews() {
        children.clear()
    }

    open fun removeView(view: View?) {
        children.remove(view)
    }

    open fun getChildCount(): Int = children.size

    open fun getChildAt(index: Int): View? = children.getOrNull(index)

    override fun setLayoutParams(params: ViewGroup.LayoutParams?) {
        super.setLayoutParams(params)
    }
}
