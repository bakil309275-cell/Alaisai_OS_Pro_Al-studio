package io.github.bakil309275.alaisai.feature.compat

import io.github.bakil309275.alaisai.core.security.AlaisaiCryptoEngine

/**
 * Pure JVM HTTP-like response produced by [CompatAddonAssetHandler] and mapped into
 * `android.webkit.WebResourceResponse` by [CompatSandboxWebViewFactory].
 */
data class CompatAssetResponse(
    val statusCode: Int,
    val reasonPhrase: String,
    val mimeType: String,
    val encoding: String?,
    val headers: Map<String, String>,
    val bytes: ByteArray,
)

/**
 * Strict in-memory bundle asset resolver enforcing:
 * - End-to-end bundle verification (`requireVerified()`)
 * - Path confinement inside the verified bundle (403 on traversal/escape/manifest.json)
 * - Hardened CSP + typed `window.Alaisai` shim injection into `index.html`
 * - Security headers (`Content-Security-Policy`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer`, `X-Frame-Options: DENY`, `Cache-Control: no-store`)
 * - Safe Base64 decoding for binary assets (e.g. WOFF2 fonts, PNG/WEBP images)
 */
class CompatAddonAssetHandler(
    private val bundle: CompatSandboxBundle,
) {
    private val fileMap: Map<String, CompatSandboxFile> =
        bundle.files.associateBy { it.name }

    private val defaultHeaders: Map<String, String> =
        CompatSecurityPolicy.responseHeaders(bundle.allowExternalNetwork)

    init {
        bundle.requireVerified()
    }

    /**
     * Resolves an incoming virtual origin path strictly within [bundle].
     */
    fun resolve(rawPath: String): CompatAssetResponse {
        val normalized = CompatSecurityPolicy.normalizeAndValidateAssetPath(rawPath)
            ?: return errorResponse(403, "Forbidden", "forbidden")

        if (normalized == "manifest.json") {
            return errorResponse(403, "Forbidden", "restricted")
        }

        val entry = fileMap[normalized]
            ?: return errorResponse(404, "Not Found", "not-found")

        if (normalized == "index.html" && !entry.isBinary) {
            val hardenedHtml = injectSecurityBootstrap(entry.content)
            return CompatAssetResponse(
                statusCode = 200,
                reasonPhrase = "OK",
                mimeType = "text/html",
                encoding = "UTF-8",
                headers = defaultHeaders,
                bytes = hardenedHtml.toByteArray(Charsets.UTF_8),
            )
        }

        if (entry.isBinary) {
            val decoded = runCatching {
                AlaisaiCryptoEngine.decodeBase64(entry.content)
            }.getOrElse {
                return errorResponse(500, "Internal Error", "corrupt-binary")
            }
            return CompatAssetResponse(
                statusCode = 200,
                reasonPhrase = "OK",
                mimeType = CompatSecurityPolicy.mimeTypeFor(entry.name),
                encoding = null,
                headers = defaultHeaders,
                bytes = decoded,
            )
        }

        return CompatAssetResponse(
            statusCode = 200,
            reasonPhrase = "OK",
            mimeType = CompatSecurityPolicy.mimeTypeFor(entry.name),
            encoding = "UTF-8",
            headers = defaultHeaders,
            bytes = entry.content.toByteArray(Charsets.UTF_8),
        )
    }

    private fun injectSecurityBootstrap(rawHtml: String): String {
        val cspMeta = if (CSP_MARKER in rawHtml) {
            ""
        } else {
            val cspValue = CompatSecurityPolicy.buildCspHeader(bundle.allowExternalNetwork)
            """<meta data-alaisai-csp="$CSP_MARKER" http-equiv="Content-Security-Policy" content="$cspValue">"""
        }
        val bridgeShim = if (SHIM_MARKER in rawHtml) {
            ""
        } else {
            CompatBridgeProtocol.buildClientShimJs()
        }
        val bootstrap = buildString {
            if (cspMeta.isNotEmpty()) append(cspMeta).append('\n')
            if (bridgeShim.isNotEmpty()) append(bridgeShim).append('\n')
        }
        if (bootstrap.isEmpty()) return rawHtml

        val headMatch = HEAD_OPEN_RE.find(rawHtml)
        if (headMatch != null) {
            val insertAt = headMatch.range.last + 1
            return rawHtml.substring(0, insertAt) + "\n" + bootstrap + rawHtml.substring(insertAt)
        }

        val htmlMatch = HTML_OPEN_RE.find(rawHtml)
        if (htmlMatch != null) {
            val insertAt = htmlMatch.range.last + 1
            return rawHtml.substring(0, insertAt) +
                "\n<head>\n$bootstrap</head>\n" +
                rawHtml.substring(insertAt)
        }

        return "<head>\n$bootstrap</head>\n$rawHtml"
    }

    private fun errorResponse(statusCode: Int, reason: String, body: String): CompatAssetResponse =
        CompatAssetResponse(
            statusCode = statusCode,
            reasonPhrase = reason,
            mimeType = "text/plain",
            encoding = "UTF-8",
            headers = defaultHeaders,
            bytes = body.toByteArray(Charsets.UTF_8),
        )

    companion object {
        private const val CSP_MARKER = "alaisai-sandbox-csp-v1"
        private const val SHIM_MARKER = "window.Alaisai.__nativeSandbox"
        private val HEAD_OPEN_RE = Regex("<head\\b[^>]*>", RegexOption.IGNORE_CASE)
        private val HTML_OPEN_RE = Regex("<html\\b[^>]*>", RegexOption.IGNORE_CASE)
    }
}
