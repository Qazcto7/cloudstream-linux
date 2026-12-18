package android.app

import android.content.Context
import android.content.DialogInterface

/** No-op desktop stand-in for Android framework dialogs shown by extensions. */
open class AlertDialog(context: Context?) : DialogInterface {
    private var showing: Boolean = false
    private var dismissListener: DialogInterface.OnDismissListener? = null

    override fun dismiss() {
        showing = false
        dismissListener?.onDismiss(this)
    }

    override fun cancel() {
        dismiss()
    }

    fun show() {
        showing = true
    }

    fun isShowing(): Boolean = showing

    fun setOnDismissListener(listener: DialogInterface.OnDismissListener?) {
        dismissListener = listener
    }

    open class Builder(private val context: Context?) {
        fun setTitle(title: CharSequence?): Builder = this
        fun setTitle(title: Int): Builder = this
        fun setMessage(message: CharSequence?): Builder = this
        fun setMessage(message: Int): Builder = this
        fun setPositiveButton(text: CharSequence?, listener: DialogInterface.OnClickListener?): Builder = this
        fun setPositiveButton(text: Int, listener: DialogInterface.OnClickListener?): Builder = this
        fun setNegativeButton(text: CharSequence?, listener: DialogInterface.OnClickListener?): Builder = this
        fun setNegativeButton(text: Int, listener: DialogInterface.OnClickListener?): Builder = this
        fun setNeutralButton(text: CharSequence?, listener: DialogInterface.OnClickListener?): Builder = this
        fun setOnDismissListener(listener: DialogInterface.OnDismissListener?): Builder = this
        fun setOnCancelListener(listener: DialogInterface.OnCancelListener?): Builder = this
        fun setOnShowListener(listener: DialogInterface.OnShowListener?): Builder = this
        fun setCancelable(cancelable: Boolean): Builder = this
        fun create(): AlertDialog = AlertDialog(context)
        fun show(): AlertDialog = create().also { it.show() }
    }
}
