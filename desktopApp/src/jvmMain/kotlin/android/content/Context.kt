package android.content

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.Resources
import com.lagradost.cloudstream4.desktop.DesktopPaths
import java.io.File

/**
 * Minimal desktop implementation of Android's `Context` so extensions that only
 * touch files/cache/resources can load on the JVM. Files resolve under the
 * CloudStream XDG data/cache directories.
 */
open class Context {
    open val filesDir: File
        get() = DesktopPaths.dataDir.resolve("files").toFile().apply { mkdirs() }

    open val cacheDir: File
        get() = DesktopPaths.cacheDir.resolve("context").toFile().apply { mkdirs() }

    open val packageName: String
        get() = "com.lagradost.cloudstream4"

    open val applicationContext: Context
        get() = this

    open val resources: Resources
        get() = Resources()

    open val packageManager: PackageManager
        get() = PackageManager()

    open val applicationInfo: ApplicationInfo
        get() = ApplicationInfo()

    open fun getExternalFilesDir(type: String?): File? {
        val target = DesktopPaths.dataDir.resolve("external").let {
            if (type.isNullOrBlank()) it else it.resolve(type)
        }
        return target.toFile().apply { mkdirs() }
    }

    open fun getExternalCacheDir(): File? =
        DesktopPaths.cacheDir.resolve("external").toFile().apply { mkdirs() }

    open fun getSharedPreferences(name: String?, mode: Int): SharedPreferences =
        InMemorySharedPreferences()

    open fun getSystemService(name: String?): Any? = null

    open fun getString(id: Int): String =
        throw Resources.NotFoundException("String resources are not available on the Linux desktop runtime")
}
