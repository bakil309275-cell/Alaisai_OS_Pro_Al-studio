package io.github.bakil309275.alaisai.feature.compat

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream

/**
 * Active isolated sandbox session owning a hardened [WebView] and its coroutine scope.
 * Call [dispose] when the add-on screen leaves composition or closes.
 */
class CompatSandboxSession internal constructor(
    val webView: WebView,
    val bundle: CompatSandboxBundle,
    private val scope: CoroutineScope,
    private val bridgeInstalled: Boolean,
) {
    @Volatile
    private var disposed = false

    fun loadEntry() {
        check(!disposed) { "sandbox-session-disposed" }
        webView.loadUrl(bundle.entryUrl)
    }

    fun dispose() {
        if (disposed) return
        disposed = true
        scope.cancel()
        runCatching {
            if (bridgeInstalled && WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
                WebViewCompat.removeWebMessageListener(webView, CompatBridgeProtocol.JS_PORT_NAME)
            }
        }
        runCatching { webView.stopLoading() }
        runCatching { webView.loadUrl("about:blank") }
        runCatching { webView.clearHistory() }
        runCatching { webView.clearFormData() }
        runCatching { webView.clearCache(true) }
        runCatching { webView.removeAllViews() }
        runCatching { webView.destroy() }
    }
}

/**
 * Builds a locked-down [WebView] runtime strictly for validated legacy add-on bundles.
 *
 * Hardening guarantees:
 * - Zero `@JavascriptInterface` exposure — communicates exclusively via `WebViewCompat.addWebMessageListener`
 *   pinned to the add-on's unique virtual HTTPS origin (`https://a-<hash>.addons.alaisai.internal`).
 * - `allowFileAccess = false`, `allowContentAccess = false`, file/universal access disabled.
 * - `MIXED_CONTENT_NEVER_ALLOW`, cookies disabled, third-party cookies disabled.
 * - Strict `WebViewAssetLoader` serving only verified in-memory bundle assets with CSP & `nosniff`.
 * - External network requests and out-of-origin navigations blocked by default.
 */
object CompatSandboxWebViewFactory {

    @SuppressLint("SetJavaScriptEnabled")
    fun create(
        context: Context,
        bundle: CompatSandboxBundle,
        kvStore: CompatKvStore,
        onToast: (String) -> Unit,
        onBlockedNavigation: (String) -> Unit = {},
        onRendererCrashed: () -> Unit = {},
        hostActionHandler: CompatHostActionHandler? = null,
        vaultPort: CompatVaultPort? = null,
    ): CompatSandboxSession {
        // Refuse to construct a WebView for unvalidated, empty, unsafe, or tampered bundles.
        bundle.requireVerified()

        val assetHandler = CompatAddonAssetHandler(bundle)
        val dispatcher = CompatBridgeDispatcher(
            bundle = bundle,
            kvStore = kvStore,
            hostActionHandler = hostActionHandler,
            vaultPort = vaultPort,
            onToast = onToast,
        )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        val assetLoader = WebViewAssetLoader.Builder()
            .setDomain(bundle.virtualHost)
            .setHttpAllowed(false)
            .addPathHandler("/") { path ->
                assetHandler.resolve(path).toWebResourceResponse()
            }
            .build()

        val webView = WebView(context).apply {
            isSaveEnabled = false
            overScrollMode = WebView.OVER_SCROLL_NEVER
        }

        // Disable remote WebView debugging unconditionally in the add-on sandbox.
        WebView.setWebContentsDebuggingEnabled(false)

        // Isolate cookies completely (no first-party or third-party cookies shared across add-ons/host).
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(false)
        cookieManager.setAcceptThirdPartyCookies(webView, false)

        configureSettings(webView.settings)

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?,
            ): WebResourceResponse? {
                val uri: Uri = request?.url ?: return blockedResponse(bundle.allowExternalNetwork, bundle.allowedExternalHosts)
                val rawUrl = uri.toString()

                if (!CompatSecurityPolicy.isAllowedRequestUrl(
                        rawUrl = rawUrl,
                        expectedVirtualHost = bundle.virtualHost,
                        allowExternalNetwork = bundle.allowExternalNetwork,
                        allowedExternalHosts = bundle.allowedExternalHosts,
                    )
                ) {
                    return blockedResponse(bundle.allowExternalNetwork, bundle.allowedExternalHosts)
                }

                val isVirtualOrigin = uri.scheme.equals("https", ignoreCase = true) &&
                    uri.host.equals(bundle.virtualHost, ignoreCase = true) &&
                    uri.userInfo.isNullOrEmpty()

                return if (isVirtualOrigin) {
                    assetLoader.shouldInterceptRequest(uri)
                        ?: blockedResponse(bundle.allowExternalNetwork, bundle.allowedExternalHosts)
                } else {
                    // Only reachable when bundle.allowExternalNetwork == true for allowlisted HTTPS hosts.
                    null
                }
            }

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?,
            ): Boolean {
                val rawUrl = request?.url?.toString().orEmpty()
                val sameOrigin = CompatSecurityPolicy.isAllowedRequestUrl(
                    rawUrl = rawUrl,
                    expectedVirtualHost = bundle.virtualHost,
                    allowExternalNetwork = false,
                )
                if (!sameOrigin) {
                    onBlockedNavigation(rawUrl)
                    return true
                }
                return false
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?,
            ): Boolean {
                onRendererCrashed()
                return true
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onGeolocationPermissionsShowPrompt(
                origin: String?,
                callback: GeolocationPermissions.Callback?,
            ) {
                callback?.invoke(origin, false, false)
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                request?.deny()
            }

            override fun onJsAlert(
                view: WebView?,
                url: String?,
                message: String?,
                result: JsResult?,
            ): Boolean {
                if (!message.isNullOrBlank()) {
                    onToast(message.trim().take(240))
                }
                result?.confirm()
                return true
            }

            override fun onJsConfirm(
                view: WebView?,
                url: String?,
                message: String?,
                result: JsResult?,
            ): Boolean {
                result?.cancel()
                return true
            }

            override fun onJsPrompt(
                view: WebView?,
                url: String?,
                message: String?,
                defaultValue: String?,
                result: JsPromptResult?,
            ): Boolean {
                result?.cancel()
                return true
            }
        }

        val bridgeInstalled = if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            WebViewCompat.addWebMessageListener(
                webView,
                CompatBridgeProtocol.JS_PORT_NAME,
                setOf(bundle.virtualOrigin),
            ) { _, message, sourceOrigin, isMainFrame, replyProxy ->
                val raw = message.data ?: return@addWebMessageListener
                val origin = sourceOrigin.toString().trimEnd('/')
                scope.launch {
                    val response = dispatcher.handleMessage(
                        rawMessage = raw,
                        sourceOrigin = origin,
                        isMainFrame = isMainFrame,
                    )
                    withContext(Dispatchers.Main) {
                        runCatching { replyProxy.postMessage(response) }
                    }
                }
            }
            true
        } else {
            false
        }

        return CompatSandboxSession(
            webView = webView,
            bundle = bundle,
            scope = scope,
            bridgeInstalled = bridgeInstalled,
        )
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureSettings(settings: WebSettings) {
        settings.javaScriptEnabled = true
        // Isolated per add-on by unique virtual HTTPS subdomain.
        settings.domStorageEnabled = true
        settings.databaseEnabled = false
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        @Suppress("DEPRECATION")
        settings.allowFileAccessFromFileURLs = false
        @Suppress("DEPRECATION")
        settings.allowUniversalAccessFromFileURLs = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        settings.javaScriptCanOpenWindowsAutomatically = false
        settings.setSupportMultipleWindows(false)
        @Suppress("DEPRECATION")
        settings.saveFormData = false
        settings.setGeolocationEnabled(false)
        settings.mediaPlaybackRequiresUserGesture = true
        settings.cacheMode = WebSettings.LOAD_NO_CACHE
    }

    private fun CompatAssetResponse.toWebResourceResponse(): WebResourceResponse =
        WebResourceResponse(
            mimeType,
            encoding,
            statusCode,
            reasonPhrase,
            headers,
            ByteArrayInputStream(bytes),
        )

    private fun blockedResponse(
        allowExternalNetwork: Boolean,
        allowedExternalHosts: Set<String> = emptySet(),
    ): WebResourceResponse =
        WebResourceResponse(
            "text/plain",
            "UTF-8",
            403,
            "Forbidden",
            CompatSecurityPolicy.responseHeaders(allowExternalNetwork, allowedExternalHosts),
            ByteArrayInputStream(ByteArray(0)),
        )
}
