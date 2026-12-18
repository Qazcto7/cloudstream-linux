package android.os

object SystemClock {
    @JvmStatic
    fun uptimeMillis(): Long = System.nanoTime() / 1_000_000L

    @JvmStatic
    fun elapsedRealtime(): Long = System.nanoTime() / 1_000_000L

    @JvmStatic
    fun elapsedRealtimeNanos(): Long = System.nanoTime()

    @JvmStatic
    fun currentThreadTimeMillis(): Long = System.currentTimeMillis()

    @JvmStatic
    fun sleep(milliseconds: Long) {
        try {
            Thread.sleep(milliseconds.coerceAtLeast(0L))
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }
}
