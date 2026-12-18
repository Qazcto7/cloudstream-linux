package android.widget

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View

open class TextView @JvmOverloads constructor(context: Context? = null) : View(context) {
    private var text: CharSequence? = ""
    private var textColor: Int = 0
    private var textSize: Float = 14f
    private var typeface: Typeface? = null
    private var gravity: Int = Gravity.START
    private var maxLines: Int = Int.MAX_VALUE
    private var singleLine: Boolean = false

    open fun setText(text: CharSequence?) {
        this.text = text
    }

    open fun setText(text: Int) {
        this.text = "Resource #$text"
    }

    open fun getText(): CharSequence? = text

    open fun setTextColor(color: Int) {
        textColor = color
    }

    open fun setTextSize(size: Float) {
        textSize = size
    }

    open fun setTypeface(tf: Typeface?) {
        typeface = tf
    }

    open fun setTypeface(tf: Typeface?, style: Int) {
        typeface = tf
    }

    open fun setGravity(gravity: Int) {
        this.gravity = gravity
    }

    open fun setMaxLines(maxLines: Int) {
        this.maxLines = maxLines
    }

    open fun setSingleLine(singleLine: Boolean) {
        this.singleLine = singleLine
    }

    open fun setAllCaps(allCaps: Boolean) = Unit

    override fun setBackground(drawable: Drawable?) = super.setBackground(drawable)
}

open class Button @JvmOverloads constructor(context: Context? = null) : TextView(context)

open class EditText @JvmOverloads constructor(context: Context? = null) : TextView(context) {
    private var hint: CharSequence? = null
    private val watchers = mutableListOf<TextWatcher>()

    fun setHint(hint: CharSequence?) {
        this.hint = hint
    }

    fun getHint(): CharSequence? = hint

    fun addTextChangedListener(watcher: TextWatcher?) {
        if (watcher != null) watchers.add(watcher)
    }

    fun removeTextChangedListener(watcher: TextWatcher?) {
        watchers.remove(watcher)
    }

    fun setSelection(index: Int) = Unit

    fun getTextEditable(): Editable? = null
}
