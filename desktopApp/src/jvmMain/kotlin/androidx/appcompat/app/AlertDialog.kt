package androidx.appcompat.app

import android.content.Context
import android.content.DialogInterface

/** No-op desktop stand-in for AppCompat dialogs shown by extensions. */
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
        private var title: CharSequence? = null
        private var message: CharSequence? = null
        private var positiveText: CharSequence? = null
        private var positiveListener: DialogInterface.OnClickListener? = null
        private var negativeText: CharSequence? = null
        private var negativeListener: DialogInterface.OnClickListener? = null
        private var dismissListener: DialogInterface.OnDismissListener? = null
        private var cancelListener: DialogInterface.OnCancelListener? = null
        private var showListener: DialogInterface.OnShowListener? = null

        fun setTitle(title: CharSequence?): Builder {
            this.title = title
            return this
        }

        fun setTitle(title: Int): Builder = this

        fun setMessage(message: CharSequence?): Builder {
            this.message = message
            return this
        }

        fun setMessage(message: Int): Builder = this

        fun setPositiveButton(text: CharSequence?, listener: DialogInterface.OnClickListener?): Builder {
            positiveText = text
            positiveListener = listener
            return this
        }

        fun setPositiveButton(text: Int, listener: DialogInterface.OnClickListener?): Builder = this

        fun setNegativeButton(text: CharSequence?, listener: DialogInterface.OnClickListener?): Builder {
            negativeText = text
            negativeListener = listener
            return this
        }

        fun setNegativeButton(text: Int, listener: DialogInterface.OnClickListener?): Builder = this

        fun setNeutralButton(text: CharSequence?, listener: DialogInterface.OnClickListener?): Builder = this

        fun setOnDismissListener(listener: DialogInterface.OnDismissListener?): Builder {
            dismissListener = listener
            return this
        }

        fun setOnCancelListener(listener: DialogInterface.OnCancelListener?): Builder {
            cancelListener = listener
            return this
        }

        fun setOnShowListener(listener: DialogInterface.OnShowListener?): Builder {
            showListener = listener
            return this
        }

        fun setCancelable(cancelable: Boolean): Builder = this

        fun create(): AlertDialog {
            val dialog = AlertDialog(context)
            dialog.setOnDismissListener(dismissListener)
            return dialog
        }

        fun show(): AlertDialog {
            val dialog = create()
            dialog.show()
            return dialog
        }
    }
}
