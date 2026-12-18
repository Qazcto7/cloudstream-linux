package com.lagradost.cloudstream3.network

import okhttp3.Headers
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Desktop counterpart of the Android WebView-based CloudflareKiller.
 * There is no WebView to solve challenges, so requests are passed through.
 */
class CloudflareKiller : Interceptor {
    val savedCookies: MutableMap<String, Map<String, String>> = mutableMapOf()

    fun getCookieHeaders(url: String): Headers = Headers.Builder().build()

    override fun intercept(chain: Interceptor.Chain): Response = chain.proceed(chain.request())

    companion object {
        const val TAG = "CloudflareKiller"

        fun parseCookieMap(cookie: String): Map<String, String> =
            cookie.split(";").mapNotNull { part ->
                val split = part.split("=", limit = 2)
                val key = split.getOrNull(0)?.trim().orEmpty()
                val value = split.getOrNull(1)?.trim().orEmpty()
                if (key.isNotBlank() && value.isNotBlank()) key to value else null
            }.toMap()
    }
}
