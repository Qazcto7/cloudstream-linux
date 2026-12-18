package android.os

/** Static device info so extensions checking `Build.VERSION.SDK_INT` load on desktop. */
object Build {
    @JvmField val MODEL: String = "Linux"
    @JvmField val MANUFACTURER: String = "CloudStream"
    @JvmField val BRAND: String = "Linux"
    @JvmField val DEVICE: String = "desktop"
    @JvmField val PRODUCT: String = "cloudstream"
    @JvmField val FINGERPRINT: String = "cloudstream/linux/desktop:14/1:user/release-keys"
    @JvmField val HARDWARE: String = "desktop"
    @JvmField val TYPE: String = "user"
    @JvmField val TAGS: String = "release-keys"
    @JvmField val ID: String = "LINUX"

    object VERSION {
        @JvmField val SDK_INT: Int = 34
        @JvmField val RELEASE: String = "14"
        @JvmField val CODENAME: String = "REL"
        @JvmField val INCREMENTAL: String = "1"
        @JvmField val SDK: String = "14"
    }

    object VERSION_CODES {
        const val LOLLIPOP = 21
        const val M = 23
        const val N = 24
        const val O = 26
        const val P = 28
        const val Q = 29
        const val R = 30
        const val S = 31
        const val S_V2 = 32
        const val TIRAMISU = 33
        const val UPSIDE_DOWN_CAKE = 34
        const val VANILLA_ICE_CREAM = 35
    }
}
