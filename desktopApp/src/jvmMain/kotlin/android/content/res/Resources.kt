package android.content.res

import android.util.DisplayMetrics

/** Stub Android resources; extension resources are not bundled on the JVM yet. */
class Resources {
    class NotFoundException(message: String?) : RuntimeException(message)

    fun getIdentifier(name: String?, defType: String?, defPackage: String?): Int = 0

    fun getString(id: Int): String =
        throw NotFoundException("String resources are not available on the Linux desktop runtime (id=$id)")

    fun getString(id: Int, vararg formatArgs: Any?): String = getString(id)

    val displayMetrics: DisplayMetrics = DisplayMetrics()

    companion object {
        @JvmStatic
        fun getSystem(): Resources = Resources()
    }
}
