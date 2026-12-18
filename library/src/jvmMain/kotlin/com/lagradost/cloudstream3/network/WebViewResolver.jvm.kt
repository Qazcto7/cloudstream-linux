package com.lagradost.cloudstream3.network

import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.mvvm.debugException
import com.lagradost.cloudstream3.mvvm.logError
import com.lagradost.nicehttp.requestCreator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response

/**
 * Desktop fallback for the Android WebView-based request resolver. There is no
 * WebView on the JVM, so this performs the request directly and scans the final
 * URL/response body for matches of `interceptUrl`/`additionalUrls`. This covers
 * simple redirect/iframe/player-page cases and degrades to an empty result when
 * a page needs JavaScript execution.
 * @param interceptUrl will stop the WebView when reaching this url.
 * @param additionalUrls this will make resolveUsingWebView also return all other requests matching the list of Regex.
 * @param userAgent if null then will use the default user agent
 * @param useOkhttp will try to use the okhttp client as much as possible, but this might cause some requests to fail. Disable for cloudflare.
 * @param script pass custom js to execute
 * @param scriptCallback will be called with the result from custom js
 * @param timeout close webview after timeout
 */
actual class WebViewResolver actual constructor(
    interceptUrl: Regex,
    additionalUrls: List<Regex>,
    userAgent: String?,
    useOkhttp: Boolean,
    script: String?,
    scriptCallback: ((String) -> Unit)?,
    timeout: Long,
) : Interceptor {
    private val interceptRegex: Regex = interceptUrl
    private val extraRegexes: List<Regex> = additionalUrls
    private val configuredUserAgent: String? = userAgent
    private val scriptText: String? = script
    private val scriptCallbackFn: ((String) -> Unit)? = scriptCallback
    private val timeoutMs: Long = timeout

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        return chain.proceed(request)
    }

    actual companion object {
        actual val DEFAULT_TIMEOUT = 60_000L
        actual var webViewUserAgent: String? = null
    }

    actual suspend fun resolveUsingWebView(
        url: String,
        referer: String?,
        method: String,
        requestCallBack: (Request) -> Boolean,
    ): Pair<Request?, List<Request>> =
        resolveUsingWebView(url, referer, emptyMap(), method, requestCallBack)

    actual suspend fun resolveUsingWebView(
        url: String,
        referer: String?,
        headers: Map<String, String>,
        method: String,
        requestCallBack: (Request) -> Boolean,
    ): Pair<Request?, List<Request>> {
        return try {
            resolveUsingWebView(
                requestCreator(method, url, referer = referer, headers = headers), requestCallBack
            )
        } catch (e: IllegalArgumentException) {
            logError(e)
            debugException { "ILLEGAL URL IN resolveUsingWebView!" }
            null to emptyList()
        }
    }

    actual suspend fun resolveUsingWebView(
        request: Request,
        requestCallBack: (Request) -> Boolean,
    ): Pair<Request?, List<Request>> = withContext(Dispatchers.IO) {
        var target: Request? = null
        val extras = mutableListOf<Request>()
        runCatching {
            val finalHeaders = request.headers.toMap().toMutableMap()
            configuredUserAgent?.takeIf { it.isNotBlank() }?.let { agent ->
                finalHeaders.putIfAbsent("User-Agent", agent)
            }
            var currentRequest = request.newBuilder().apply {
                finalHeaders.forEach { (key, value) -> header(key, value) }
            }.build()
            if (scriptText != null && scriptCallbackFn != null) {
                scriptCallbackFn.invoke("")
            }
            val response = app.baseClient.newCall(currentRequest).execute()
            response.use { resp ->
                val finalUrl = resp.request.url.toString()
                val body = runCatching { resp.body.string() }.getOrElse { "" }
                val candidateUrls = buildList {
                    add(finalUrl)
                    interceptRegex.findAll(body).forEach { match ->
                        val value = match.groupValues.drop(1).firstOrNull { it.startsWith("http") }
                            ?: match.value.takeIf { it.startsWith("http") }
                        if (value != null) add(value)
                    }
                }
                for (candidate in candidateUrls) {
                    val matchedRequest = currentRequest.newBuilder().url(candidate).build()
                    if (interceptRegex.matches(candidate) || interceptRegex.containsMatchIn(candidate)) {
                        if (target == null) {
                            target = matchedRequest
                            if (requestCallBack(matchedRequest)) break
                        }
                    }
                }
                for (regex in extraRegexes) {
                    regex.findAll(body).forEach { match ->
                        val value = match.groupValues.drop(1).firstOrNull { it.startsWith("http") }
                            ?: match.value.takeIf { it.startsWith("http") }
                        if (value != null) {
                            val extra = currentRequest.newBuilder().url(value).build()
                            extras.add(extra)
                            requestCallBack(extra)
                        }
                    }
                }
            }
        }.onFailure {
            logError(it)
        }
        target to extras
    }
}
