package com.lagradost.cloudstream3.network

import com.lagradost.cloudstream3.app
import com.lagradost.nicehttp.Requests
import com.lagradost.nicehttp.cookies
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import java.util.concurrent.ConcurrentHashMap

/**
 * Desktop counterpart of the Android DDoS-Guard bypass interceptor. It fetches
 * the ddos-guard cookie from check.ddos-guard.net when a request returns 403.
 */
class DdosGuardKiller(private val alwaysBypass: Boolean) : Interceptor {
    val savedCookiesMap: MutableMap<String, Map<String, String>> = ConcurrentHashMap()

    @Volatile
    private var ddosBypassPath: String? = null

    override fun intercept(chain: Interceptor.Chain): Response = runBlocking {
        val request = chain.request()
        if (alwaysBypass) return@runBlocking bypassDdosGuard(request)

        val response = chain.proceed(request)
        if (response.code == 403) {
            response.close()
            bypassDdosGuard(request)
        } else {
            response
        }
    }

    private suspend fun bypassDdosGuard(request: Request): Response {
        val path = ddosBypassPath ?: runCatching {
            Regex("'(.*?)'").find(
                app.get("https://check.ddos-guard.net/check.js").text
            )?.groupValues?.get(1)
        }.getOrNull()?.also { ddosBypassPath = it }

        val cookies = savedCookiesMap[request.url.host]
            ?: (request.url.scheme + "://" + request.url.host + (path ?: "")).let { url ->
                Requests().get(url).cookies.also { cookies ->
                    savedCookiesMap[request.url.host] = cookies
                }
            }

        val headers = getHeaders(request.headers.toMap(), cookies + request.cookies)
        return app.baseClient.newCall(
            request.newBuilder()
                .headers(headers)
                .build()
        ).execute()
    }
}
