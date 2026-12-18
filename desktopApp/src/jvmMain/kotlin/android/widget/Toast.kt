package android.widget

import android.content.Context

/** No-op desktop Toast that logs its message to stderr. */
class Toast private constructor(private var text: CharSequence?) {
    fun show() {
        val message = text
        if (!message.isNullOrBlank()) System.err.println("Toast: $message")
    }

    fun cancel() = Unit

    fun setText(text: CharSequence?) {
        this.text = text
    }

    fun setDuration(duration: Int) = Unit

    companion object {
        const val LENGTH_SHORT = 0
        const val LENGTH_LONG = 1

        @JvmStatic
        fun makeText(context: Context?, text: CharSequence?, duration: Int): Toast = Toast(text)

        @JvmStatic
        fun makeText(context: Context?, resId: Int, duration: Int): Toast =
            Toast("Resource string #$resId")
    }
}
