package android.webkit

/** Stub CookieManager; there is no WebView on the desktop runtime. */
class CookieManager private constructor() {
    @Deprecated("Use getCookie")
    fun getCookie(url: String?): String? = null

    fun setCookie(url: String?, value: String?) = Unit

    fun removeAllCookies(callback: Any?) = Unit

    fun removeSessionCookies(callback: Any?) = Unit

    fun setAcceptCookie(accept: Boolean) = Unit

    fun acceptCookie(): Boolean = false

    fun flush() = Unit

    fun removeAllCookies() = Unit

    companion object {
        private val instance = CookieManager()

        @JvmStatic
        fun getInstance(): CookieManager = instance

        @JvmStatic
        fun getInstance(context: android.content.Context?): CookieManager = instance

        @JvmStatic
        fun setAcceptFileSchemeCookies(accept: Boolean) = Unit

        @JvmStatic
        fun allowFileSchemeCookies(): Boolean = false
    }
}
