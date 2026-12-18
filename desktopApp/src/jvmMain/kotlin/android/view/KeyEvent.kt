package android.view

/** Minimal Android KeyEvent stub. */
open class KeyEvent(
    private val action: Int = ACTION_DOWN,
    private val code: Int = KEYCODE_UNKNOWN,
) {
    fun getAction(): Int = action
    fun getKeyCode(): Int = code
    fun getRepeatCount(): Int = 0
    fun getDownTime(): Long = 0L
    fun getEventTime(): Long = 0L

    companion object {
        const val ACTION_DOWN = 0
        const val ACTION_UP = 1
        const val ACTION_MULTIPLE = 2
        const val KEYCODE_UNKNOWN = 0
        const val KEYCODE_BACK = 4
        const val KEYCODE_ENTER = 66
        const val KEYCODE_DPAD_CENTER = 23
        const val KEYCODE_DPAD_UP = 19
        const val KEYCODE_DPAD_DOWN = 20
        const val KEYCODE_DPAD_LEFT = 21
        const val KEYCODE_DPAD_RIGHT = 22
    }
}
