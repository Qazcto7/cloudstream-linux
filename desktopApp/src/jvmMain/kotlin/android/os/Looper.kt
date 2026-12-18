package android.os

import java.util.Timer
import java.util.TimerTask
import javax.swing.SwingUtilities

class Looper private constructor() {
    companion object {
        private val main = Looper()

        @JvmStatic
        fun getMainLooper(): Looper = main

        @JvmStatic
        fun myLooper(): Looper = main

        @JvmStatic
        fun prepare() = Unit

        @JvmStatic
        fun loop() = Unit
    }
}

/** Posts runnables onto the AWT/Swing event dispatch thread. */
open class Handler @JvmOverloads constructor(looper: Looper? = null) {
    fun post(r: Runnable): Boolean {
        SwingUtilities.invokeLater(r)
        return true
    }

    fun postDelayed(r: Runnable, delayMillis: Long): Boolean {
        if (delayMillis <= 0L) return post(r)
        val timer = Timer(true)
        timer.schedule(object : TimerTask() {
            override fun run() {
                SwingUtilities.invokeLater(r)
                timer.cancel()
            }
        }, delayMillis)
        return true
    }

    open fun removeCallbacks(r: Runnable?) = Unit

    open fun removeCallbacksAndMessages(token: Any?) = Unit
}
