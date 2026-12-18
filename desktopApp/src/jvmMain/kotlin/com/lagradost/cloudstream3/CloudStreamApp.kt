package com.lagradost.cloudstream3

import android.content.Context
import com.lagradost.cloudstream3.utils.DataStore.getKey
import com.lagradost.cloudstream3.utils.DataStore.getKeys
import com.lagradost.cloudstream3.utils.DataStore.removeKey
import com.lagradost.cloudstream3.utils.DataStore.removeKeys
import com.lagradost.cloudstream3.utils.DataStore.setKey

/**
 * Desktop stand-in for the Android app's application singleton. Extensions
 * reference `CloudStreamApp.Companion` for key/value persistence, so the
 * companion delegates to the shared desktop plugin context and DataStore.
 */
class CloudStreamApp : Context() {
    companion object {
        @Volatile
        @PublishedApi
        internal var appContext: Context? = Context()

        var context: Context?
            get() = appContext
            private set(value) {
                appContext = value
            }

        @PublishedApi
        internal fun currentContext(): Context? = appContext

        fun <T : Any> getKeyClass(path: String, valueType: Class<T>): T? =
            appContext?.getKey(path, valueType)

        fun <T : Any> setKeyClass(path: String, value: T) {
            appContext?.setKey(path, value)
        }

        fun removeKeys(folder: String): Int? = appContext?.removeKeys(folder)

        fun <T> setKey(path: String, value: T) {
            appContext?.setKey(path, value)
        }

        fun <T> setKey(folder: String, path: String, value: T) {
            appContext?.setKey(folder, path, value)
        }

        inline fun <reified T : Any> getKey(path: String, defVal: T?): T? =
            currentContext()?.getKey(path, defVal)

        inline fun <reified T : Any> getKey(path: String): T? =
            currentContext()?.getKey(path)

        inline fun <reified T : Any> getKey(folder: String, path: String): T? =
            currentContext()?.getKey(folder, path)

        inline fun <reified T : Any> getKey(folder: String, path: String, defVal: T?): T? =
            currentContext()?.getKey(folder, path, defVal)

        fun getKeys(folder: String): List<String>? = appContext?.getKeys(folder)

        fun removeKey(folder: String, path: String) {
            appContext?.removeKey(folder, path)
        }

        fun removeKey(path: String) {
            appContext?.removeKey(path)
        }
    }
}
