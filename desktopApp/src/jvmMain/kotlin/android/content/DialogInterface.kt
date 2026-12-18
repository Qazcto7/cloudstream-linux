package android.content

interface DialogInterface {
    fun dismiss()
    fun cancel()

    fun interface OnClickListener {
        fun onClick(dialog: DialogInterface?, which: Int)
    }

    fun interface OnDismissListener {
        fun onDismiss(dialog: DialogInterface?)
    }

    fun interface OnShowListener {
        fun onShow(dialog: DialogInterface?)
    }

    fun interface OnCancelListener {
        fun onCancel(dialog: DialogInterface?)
    }

    fun interface OnKeyListener {
        fun onKey(dialog: DialogInterface?, keyCode: Int, event: android.view.KeyEvent?): Boolean
    }
}
