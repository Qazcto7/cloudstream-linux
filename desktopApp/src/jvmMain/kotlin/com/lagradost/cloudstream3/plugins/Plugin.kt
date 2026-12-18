package com.lagradost.cloudstream3.plugins

import android.content.Context
import android.content.res.Resources

/**
 * Desktop counterpart of CloudStream's Android `Plugin` base class.
 *
 * Extensions compiled against the Android app extend this class and override
 * either `load()` or `load(context)`. Both paths are supported on the JVM.
 */
abstract class Plugin : BasePlugin() {
    var resources: Resources? = null
    var openSettings: ((Context) -> Unit)? = null

    @Throws(Throwable::class)
    open fun load(context: Context) {
        load()
    }
}
