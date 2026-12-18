package android.util

/** Desktop `android.util.Log` that writes to stdout/stderr. */
object Log {
    const val VERBOSE = 2
    const val DEBUG = 3
    const val INFO = 4
    const val WARN = 5
    const val ERROR = 6
    const val ASSERT = 7

    @JvmStatic
    fun v(tag: String?, msg: String?): Int = print("V", tag, msg)

    @JvmStatic
    fun d(tag: String?, msg: String?): Int = print("D", tag, msg)

    @JvmStatic
    fun i(tag: String?, msg: String?): Int = print("I", tag, msg)

    @JvmStatic
    fun w(tag: String?, msg: String?): Int = print("W", tag, msg)

    @JvmStatic
    fun e(tag: String?, msg: String?): Int = print("E", tag, msg, error = true)

    @JvmStatic
    fun wtf(tag: String?, msg: String?): Int = print("A", tag, msg, error = true)

    @JvmStatic
    fun v(tag: String?, msg: String?, tr: Throwable?): Int = print("V", tag, msg, tr)

    @JvmStatic
    fun d(tag: String?, msg: String?, tr: Throwable?): Int = print("D", tag, msg, tr)

    @JvmStatic
    fun i(tag: String?, msg: String?, tr: Throwable?): Int = print("I", tag, msg, tr)

    @JvmStatic
    fun w(tag: String?, msg: String?, tr: Throwable?): Int = print("W", tag, msg, tr)

    @JvmStatic
    fun e(tag: String?, msg: String?, tr: Throwable?): Int = print("E", tag, msg, tr, error = true)

    @JvmStatic
    fun wtf(tag: String?, msg: String?, tr: Throwable?): Int = print("A", tag, msg, tr, error = true)

    @JvmStatic
    fun println(priority: Int, tag: String?, msg: String?): Int = print(priority.toString(), tag, msg)

    @JvmStatic
    fun isLoggable(tag: String?, level: Int): Boolean = true

    private fun print(level: String, tag: String?, msg: String?, tr: Throwable? = null, error: Boolean = false): Int {
        val line = "$level/$tag: $msg" + (tr?.let { " ${it}" } ?: "")
        if (error) System.err.println(line) else println(line)
        return 0
    }
}
