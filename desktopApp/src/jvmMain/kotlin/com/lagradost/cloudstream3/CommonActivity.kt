package com.lagradost.cloudstream3

import android.app.Activity
import android.util.DisplayMetrics

/**
 * Minimal desktop counterpart of the Android app's `CommonActivity` singleton.
 * Extensions use it for an `Activity` reference (WebView/Cloudflare solvers) and
 * for screen metrics; there is no real activity on the JVM, so solvers degrade
 * gracefully when [activity] is null.
 */
object CommonActivity {
    @Volatile
    var activity: Activity? = null
        private set

    fun setActivityInstance(newActivity: Activity?) {
        activity = newActivity
    }

    val displayMetrics: DisplayMetrics = DisplayMetrics()

    val screenWidth: Int
        get() = maxOf(displayMetrics.widthPixels, displayMetrics.heightPixels)

    val screenHeight: Int
        get() = minOf(displayMetrics.widthPixels, displayMetrics.heightPixels)

    val screenWidthWithOrientation: Int
        get() = displayMetrics.widthPixels

    val screenHeightWithOrientation: Int
        get() = displayMetrics.heightPixels

    fun showToast(message: String?, duration: Int? = null) = Unit

    fun showToast(message: Int, duration: Int? = null) = Unit
}
