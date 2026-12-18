package android.content.pm

private const val OFFICIAL_PACKAGE_NAME = "com.lagradost.cloudstream3.prerelease.debug"

class Signature(private val bytes: ByteArray? = null) {
    fun toByteArray(): ByteArray = bytes?.copyOf() ?: ByteArray(0)

    override fun equals(other: Any?): Boolean =
        other is Signature && toByteArray().contentEquals(other.toByteArray())

    override fun hashCode(): Int = toByteArray().contentHashCode()
}

class SigningInfo {
    fun getApkContentsSigners(): Array<Signature>? = emptyArray()
    fun getSigningCertificateHistory(): Array<Signature>? = emptyArray()
    fun hasMultipleSigners(): Boolean = false
    fun hasPastSigningCertificates(): Boolean = false
}

open class ApplicationInfo {
    @JvmField
    var enabled: Boolean = true

    @JvmField
    var flags: Int = 0

    @JvmField
    var nativeLibraryDir: String? = null

    @JvmField
    var publicSourceDir: String? = null

    @JvmField
    var sourceDir: String? = null

    var packageName: String? = OFFICIAL_PACKAGE_NAME
    var processName: String? = OFFICIAL_PACKAGE_NAME
    var uid: Int = 1000
}

open class PackageInfo {
    @JvmField
    var applicationInfo: ApplicationInfo? = ApplicationInfo()

    @JvmField
    var packageName: String = OFFICIAL_PACKAGE_NAME

    @JvmField
    var versionName: String? = "4.9.1"

    @JvmField
    var signatures: Array<Signature>? = null

    @JvmField
    var signingInfo: SigningInfo? = null

    var versionCode: Int = 68
    var longVersionCode: Long = 68L
}

/**
 * Minimal desktop PackageManager.
 *
 * `getPackagesForUid` reports CloudStream's official prerelease package name so
 * extensions that only allow the official app package can run on the desktop port.
 */
open class PackageManager {
    open fun getPackagesForUid(uid: Int): Array<String>? = arrayOf(OFFICIAL_PACKAGE_NAME)

    open fun getPackageInfo(packageName: String?, flags: Int): PackageInfo =
        PackageInfo().also { info -> if (packageName != null) info.packageName = packageName }

    open fun getPackageArchiveInfo(archiveFilePath: String?, flags: Int): PackageInfo? = null

    open fun getApplicationLabel(info: ApplicationInfo?): CharSequence? = info?.packageName

    companion object {
        const val GET_SIGNATURES = 64
        const val GET_SIGNING_CERTIFICATES = 0x08000000
        const val GET_META_DATA = 128
        const val GET_PERMISSIONS = 4096
        const val MATCH_ALL = 0x00020000

        const val DESKTOP_PACKAGE_NAME = OFFICIAL_PACKAGE_NAME
    }
}
