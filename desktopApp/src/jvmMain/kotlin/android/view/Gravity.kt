package android.view

/** Minimal Gravity constants used by extension UI stubs. */
object Gravity {
    const val NO_GRAVITY = 0
    const val TOP = 0x30
    const val BOTTOM = 0x50
    const val LEFT = 0x03
    const val RIGHT = 0x05
    const val START = 0x00800003.toInt()
    const val END = 0x00800005.toInt()
    const val CENTER_VERTICAL = 0x10
    const val CENTER_HORIZONTAL = 0x01
    const val CENTER = CENTER_VERTICAL or CENTER_HORIZONTAL
}
