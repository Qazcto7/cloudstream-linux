package com.lagradost.cloudstream3.network

import android.content.Context
import com.lagradost.cloudstream3.USER_AGENT
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.insecureApp
import com.lagradost.cloudstream4.desktop.DesktopPaths
import com.lagradost.nicehttp.Requests
import com.lagradost.nicehttp.ignoreAllSSLErrors
import okhttp3.Cache
import okhttp3.Headers
import okhttp3.Headers.Companion.toHeaders
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.dnsoverhttps.DnsOverHttps
import java.io.File
import java.io.IOException
import java.net.InetAddress

/**
 * Desktop counterpart of the Android app's network helpers.
 *
 * Extensions compiled against the Android app reference these top-level methods
 * (`RequestsHelperKt.getHeaders`, `buildDefaultClient`, `Requests.initClient`).
 * They also get the DnsOverHttps providers available in Android CloudStream so
 * ISP-level DNS blocks can be bypassed from the settings screen.
 */

/** Selected DNS-over-HTTPS provider, updated by [DesktopNetwork.install]. */
@Volatile
var desktopDnsMode: Int = 2

private const val QAZCTO7_DOMAIN_LIST =
    "https://raw.githubusercontent.com/Qazcto7/cs-kraptor/refs/heads/master/doms/eklenti_domainleri.txt"

private val DOMAIN_LIST_PATTERN =
    Regex("^/(?:Kraptor123|aytzey)/cs-kraptor(?:/refs/heads/(?:master|main))?/(?:doms/)?eklenti_domainleri\\.txt$")
private val LEGACY_DOMAIN_LIST_PATTERN =
    Regex("^/Kraptor123/domainListesi/(?:refs/heads/(?:master|main)/)?eklenti_domainleri\\.txt$")

internal fun rewriteLegacyDomainListUrl(url: HttpUrl): HttpUrl? {
    if (url.host != "raw.githubusercontent.com") return null
    val path = url.encodedPath
    return when {
        LEGACY_DOMAIN_LIST_PATTERN.matches(path) -> QAZCTO7_DOMAIN_LIST.toHttpUrl()
        DOMAIN_LIST_PATTERN.matches(path) &&
            (path.startsWith("/aytzey/cs-kraptor/") || path.startsWith("/Kraptor123/cs-kraptor/")) ->
            QAZCTO7_DOMAIN_LIST.toHttpUrl()
        else -> null
    }
}

/**
 * Old Kraptor builds fetched the domain list from the deleted
 * `Kraptor123/domainListesi` repository. Point them at the maintained copy in
 * `Qazcto7/cs-kraptor` so those plugins can resolve their current domains again.
 */
private val LEGACY_URL_REWRITE_INTERCEPTOR = Interceptor { chain ->
    val request = chain.request()
    val rewrittenUrl = rewriteLegacyDomainListUrl(request.url)
    if (rewrittenUrl != null) {
        val rewritten = request.newBuilder()
            .url(rewrittenUrl)
            .header("Accept", "text/plain")
            .build()
        chain.proceed(rewritten)
    } else {
        chain.proceed(request)
    }
}

fun OkHttpClient.Builder.addGenericDns(url: String, ips: List<String>) = dns(
    DnsOverHttps.Builder()
        .client(build())
        .url(url.toHttpUrl())
        .includeIPv6(false)
        .bootstrapDnsHosts(ips.map { InetAddress.getByName(it) })
        .build()
)

fun OkHttpClient.Builder.addGoogleDns() = addGenericDns(
    "https://dns.google/dns-query",
    listOf("8.8.4.4", "8.8.8.8"),
)

fun OkHttpClient.Builder.addCloudFlareDns() = addGenericDns(
    "https://cloudflare-dns.com/dns-query",
    listOf("1.1.1.1", "1.0.0.1"),
)

fun OkHttpClient.Builder.addAdGuardDns() = addGenericDns(
    "https://dns.adguard.com/dns-query",
    listOf("94.140.14.140", "94.140.14.141"),
)

fun OkHttpClient.Builder.addDNSWatchDns() = addGenericDns(
    "https://resolver2.dns.watch/dns-query",
    listOf("84.200.69.80", "84.200.70.40"),
)

fun OkHttpClient.Builder.addQuad9Dns() = addGenericDns(
    "https://dns.quad9.net/dns-query",
    listOf("9.9.9.9", "149.112.112.112"),
)

fun OkHttpClient.Builder.addDnsSbDns() = addGenericDns(
    "https://doh.dns.sb/dns-query",
    listOf("185.222.222.222", "45.11.45.11"),
)

fun OkHttpClient.Builder.addCanadianShieldDns() = addGenericDns(
    "https://private.canadianshield.cira.ca/dns-query",
    listOf("149.112.121.10", "149.112.122.10"),
)

internal fun buildDesktopHttpClient(ignoreSSL: Boolean = false, dnsMode: Int = desktopDnsMode): OkHttpClient {
    val cacheDir = DesktopPaths.cacheDir.resolve("http_cache")
    runCatching { cacheDir.toFile().mkdirs() }
    val builder = OkHttpClient.Builder()
        // Wrap non-IOException failures so OkHttp's dispatcher doesn't crash the app.
        .addInterceptor { chain ->
            try {
                chain.proceed(chain.request())
            } catch (e: IOException) {
                throw e
            } catch (t: Throwable) {
                throw IOException(t)
            }
        }
        .addInterceptor(LEGACY_URL_REWRITE_INTERCEPTOR)
        .followRedirects(true)
        .followSslRedirects(true)
        .apply {
            if (ignoreSSL) ignoreAllSSLErrors()
        }
        .cache(Cache(File(cacheDir.toFile(), "http_cache"), 50L * 1024L * 1024L))
        .apply {
            when (dnsMode) {
                1 -> addGoogleDns()
                2 -> addCloudFlareDns()
                4 -> addAdGuardDns()
                5 -> addDNSWatchDns()
                6 -> addQuad9Dns()
                7 -> addDnsSbDns()
                8 -> addCanadianShieldDns()
            }
        }
    return builder.build()
}

/** Desktop stand-in for Android's `buildDefaultClient(context)`. */
fun buildDefaultClient(context: Context): OkHttpClient =
    buildDesktopHttpClient(ignoreSSL = false, dnsMode = desktopDnsMode)

/** Desktop stand-in for Android's `buildDefaultClient(context, ignoreSSL)`. */
fun buildDefaultClient(context: Context, ignoreSSL: Boolean = false): OkHttpClient =
    buildDesktopHttpClient(ignoreSSL = ignoreSSL, dnsMode = desktopDnsMode)

/** Desktop stand-in for Android's `Requests.initClient(context)`. */
fun Requests.initClient(context: Context) {
    baseClient = buildDefaultClient(context)
}

/** Desktop stand-in for Android's `Requests.initClient(context, ignoreSSL)`. */
fun Requests.initClient(context: Context, ignoreSSL: Boolean = false) {
    baseClient = buildDefaultClient(context, ignoreSSL)
}

private val DEFAULT_HEADERS = mapOf("user-agent" to USER_AGENT)

/** Desktop counterpart of Android's `getHeaders(headers, cookie)`. */
fun getHeaders(
    headers: Map<String, String>,
    cookie: Map<String, String>,
): Headers {
    val cookieMap = if (cookie.isNotEmpty()) {
        mapOf(
            "Cookie" to cookie.entries.joinToString(" ") {
                "${it.key}=${it.value};"
            }
        )
    } else {
        emptyMap()
    }
    return (DEFAULT_HEADERS + headers + cookieMap).toHeaders()
}

/** Install the desktop HTTP clients on the shared CloudStream [app] instances. */
object DesktopNetwork {
    @Volatile
    private var installedDnsMode: Int = Int.MIN_VALUE

    fun install(dnsMode: Int) {
        desktopDnsMode = dnsMode
        if (installedDnsMode == dnsMode) return
        installedDnsMode = dnsMode
        app.baseClient = buildDesktopHttpClient(ignoreSSL = false, dnsMode = dnsMode)
        insecureApp.baseClient = buildDesktopHttpClient(ignoreSSL = true, dnsMode = dnsMode)
    }
}
