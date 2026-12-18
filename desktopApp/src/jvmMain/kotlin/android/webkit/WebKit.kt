package android.webkit

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.view.View
import com.lagradost.cloudstream3.USER_AGENT
import java.io.ByteArrayInputStream
import java.io.InputStream

interface ValueCallback<T> {
    fun onReceiveValue(value: T?)
}

class WebResourceRequest(
    private val requestUrl: Uri = Uri.EMPTY,
    private val mainFrame: Boolean = true,
    private val requestMethod: String = "GET",
    private val requestHeaders: Map<String, String> = emptyMap(),
    private val isRedirectRequest: Boolean = false,
    private val hasUserGesture: Boolean = false,
) {
    fun getUrl(): Uri = requestUrl
    fun isForMainFrame(): Boolean = mainFrame
    fun getMethod(): String = requestMethod
    fun getRequestHeaders(): Map<String, String> = requestHeaders
    fun isRedirect(): Boolean = isRedirectRequest
    fun hasGesture(): Boolean = hasUserGesture
}

class WebResourceError(
    private val errorCode: Int = 0,
    private val description: CharSequence? = null,
) {
    fun getErrorCode(): Int = errorCode
    fun getDescription(): CharSequence? = description
}

open class WebResourceResponse(
    private var mimeType: String?,
    private var encoding: String?,
    private var statusCode: Int,
    private var reasonPhrase: String?,
    private var responseHeaders: Map<String, String>?,
    private var data: InputStream?,
) {
    constructor(mimeType: String?, encoding: String?, data: InputStream?) : this(
        mimeType = mimeType,
        encoding = encoding,
        statusCode = 200,
        reasonPhrase = null,
        responseHeaders = null,
        data = data,
    )

    constructor(
        mimeType: String?,
        encoding: String?,
        statusCode: Int,
        reasonPhrase: String?,
        responseHeaders: Map<String, String>?,
    ) : this(mimeType, encoding, statusCode, reasonPhrase, responseHeaders, null)

    fun getMimeType(): String? = mimeType
    fun setMimeType(type: String?) { mimeType = type }
    fun getEncoding(): String? = encoding
    fun setEncoding(encoding: String?) { this.encoding = encoding }
    fun getStatusCode(): Int = statusCode
    fun getReasonPhrase(): String? = reasonPhrase
    fun getResponseHeaders(): Map<String, String>? = responseHeaders
    fun getData(): InputStream = data ?: ByteArrayInputStream(ByteArray(0))
    fun setData(data: InputStream?) { this.data = data }
}

class ConsoleMessage(
    private val consoleMessage: String? = null,
    private val consoleSourceId: String? = null,
    private val consoleLineNumber: Int = 0,
    private val consoleLevel: MessageLevel = MessageLevel.LOG,
) {
    enum class MessageLevel { TIP, LOG, WARNING, ERROR, DEBUG }

    fun message(): String? = consoleMessage
    fun sourceId(): String? = consoleSourceId
    fun lineNumber(): Int = consoleLineNumber
    fun messageLevel(): MessageLevel = consoleLevel
}

open class WebSettings {
    private var userAgentString: String = USER_AGENT

    var javaScriptEnabled: Boolean = true
    var domStorageEnabled: Boolean = true
    var databaseEnabled: Boolean = true
    var loadsImagesAutomatically: Boolean = true
    var mediaPlaybackRequiresUserGesture: Boolean = false
    var allowFileAccess: Boolean = true
    var supportZoom: Boolean = true
    var builtInZoomControls: Boolean = false
    var displayZoomControls: Boolean = false
    var javaScriptCanOpenWindowsAutomatically: Boolean = true
    var mixedContentMode: Int = 0
    var cacheMode: Int = 0

    fun setUserAgentString(userAgent: String?) {
        userAgentString = userAgent ?: USER_AGENT
    }

    fun getUserAgentString(): String? = userAgentString

    companion object {
        @JvmStatic
        fun getDefaultUserAgent(context: Context?): String = USER_AGENT
    }
}

open class WebViewClient {
    open fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) = Unit
    open fun onPageFinished(view: WebView?, url: String?) = Unit
    open fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) = Unit
    open fun onReceivedError(
        view: WebView?,
        errorCode: Int,
        description: String?,
        failingUrl: String?,
    ) = Unit
    open fun onReceivedHttpError(
        view: WebView?,
        request: WebResourceRequest?,
        errorResponse: WebResourceResponse?,
    ) = Unit
    open fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = false
    open fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean = false
    open fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? = null
}

open class WebChromeClient {
    open fun onProgressChanged(view: WebView?, newProgress: Int) = Unit
    open fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean = true
    open fun onJsAlert(view: WebView?, url: String?, message: String?, result: Any?): Boolean = true
    open fun onJsConfirm(view: WebView?, url: String?, message: String?, result: Any?): Boolean = true
    open fun onJsPrompt(
        view: WebView?,
        url: String?,
        message: String?,
        defaultValue: String?,
        result: Any?,
    ): Boolean = true
}

/** No-op desktop WebView shim; extensions that need real WebView rendering cannot run. */
open class WebView @JvmOverloads constructor(context: Context? = null) : View(context) {
    private val webSettings = WebSettings()
    private var currentUrl: String? = null
    private var pageTitle: String? = null

    open fun getSettings(): WebSettings = webSettings
    open fun setWebViewClient(client: WebViewClient?) = Unit
    open fun setWebChromeClient(client: WebChromeClient?) = Unit
    open fun loadUrl(url: String?) { currentUrl = url }
    open fun loadUrl(url: String?, additionalHttpHeaders: Map<String, String>?) { currentUrl = url }
    open fun postUrl(url: String?, postData: ByteArray?) = Unit
    open fun reload() = Unit
    open fun stopLoading() = Unit
    open fun destroy() = Unit
    open fun clearCache(includeDiskFiles: Boolean) = Unit
    open fun clearHistory() = Unit
    open fun evaluateJavascript(script: String?, resultCallback: ValueCallback<String>?) {
        resultCallback?.onReceiveValue(null)
    }
    open fun getUrl(): String? = currentUrl
    open fun getOriginalUrl(): String? = currentUrl
    open fun getTitle(): String? = pageTitle

    companion object {
        @JvmStatic
        fun setWebContentsDebuggingEnabled(enabled: Boolean) = Unit
    }
}
