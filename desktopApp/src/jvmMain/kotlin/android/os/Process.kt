package android.os

object Process {
    const val SYSTEM_UID = 1000
    const val THREAD_PRIORITY_DEFAULT = 0
    const val THREAD_PRIORITY_BACKGROUND = 10
    const val THREAD_PRIORITY_FOREGROUND = -2

    @JvmStatic
    fun myUid(): Int = SYSTEM_UID

    @JvmStatic
    fun myPid(): Int = ProcessHandle.current().pid().toInt()

    @JvmStatic
    fun myTid(): Int = myPid()

    @JvmStatic
    fun is64Bit(): Boolean = true

    @JvmStatic
    fun killProcess(pid: Int) = Unit

    @JvmStatic
    fun killProcessQuiet(pid: Int) = Unit

    @JvmStatic
    fun setThreadPriority(priority: Int) = Unit

    @JvmStatic
    fun sendSignal(pid: Int, signal: Int) = Unit
}
