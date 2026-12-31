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
        CompatSecurityPolicy.responseHeaders(bundle.allowExternalNetwork, bundle.allowedExternalHosts)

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
        val uncommented = HTML_COMMENT_RE.replace(rawHtml, "")
        val expectedCsp = CompatSecurityPolicy.buildCspHeader(
            bundle.allowExternalNetwork,
            bundle.allowedExternalHosts,
        )
        val hasExactCspMeta = hasExactSandboxCspMeta(uncommented, expectedCsp)
        val cspMeta = if (hasExactCspMeta) {
            ""
        } else {
            """<meta data-alaisai-csp="$CSP_MARKER" http-equiv="Content-Security-Policy" content="$expectedCsp">"""
        }
        val hasShimScript = SHIM_TAG_RE.containsMatchIn(uncommented)
        val bridgeShim = if (hasShimScript) {
            ""
        } else {
            CompatBridgeProtocol.buildClientShimJs()
        }
        val bootstrap = buildString {
            if (cspMeta.isNotEmpty()) append(cspMeta).append('\n')
            if (bridgeShim.isNotEmpty()) append(bridgeShim).append('\n')
        }
        val extraStylesAndScripts = buildMissingManifestTags(rawHtml)
        val withBootstrap = when {
            bootstrap.isEmpty() -> rawHtml
            HEAD_OPEN_RE.find(rawHtml) != null -> {
                val headMatch = HEAD_OPEN_RE.find(rawHtml)!!
                val insertAt = headMatch.range.last + 1
                rawHtml.substring(0, insertAt) + "\n" + bootstrap + rawHtml.substring(insertAt)
            }
            HTML_OPEN_RE.find(rawHtml) != null -> {
                val htmlMatch = HTML_OPEN_RE.find(rawHtml)!!
                val insertAt = htmlMatch.range.last + 1
                rawHtml.substring(0, insertAt) +
                    "\n<head>\n$bootstrap</head>\n" +
                    rawHtml.substring(insertAt)
            }
            else -> "<head>\n$bootstrap</head>\n$rawHtml"
        }
        return if (extraStylesAndScripts.first.isEmpty() && extraStylesAndScripts.second.isEmpty()) {
            withBootstrap
        } else {
            val withStyles = if (extraStylesAndScripts.first.isNotEmpty()) {
                val headClose = HEAD_CLOSE_RE.find(withBootstrap)
                if (headClose != null) {
                    withBootstrap.substring(0, headClose.range.first) +
                        extraStylesAndScripts.first + "\n" +
                        withBootstrap.substring(headClose.range.first)
                } else {
                    extraStylesAndScripts.first + "\n" + withBootstrap
                }
            } else {
                withBootstrap
            }
            if (extraStylesAndScripts.second.isNotEmpty()) {
                val bodyClose = BODY_CLOSE_RE.find(withStyles)
                if (bodyClose != null) {
                    withStyles.substring(0, bodyClose.range.first) +
                        extraStylesAndScripts.second + "\n" +
                        withStyles.substring(bodyClose.range.first)
                } else {
                    withStyles + "\n" + extraStylesAndScripts.second
                }
            } else {
                withStyles
            }
        }
    }

    private fun buildMissingManifestTags(rawHtml: String): Pair<String, String> {
        val styleTags = bundle.manifest.styles
            .distinct()
            .filter { path ->
                val entry = fileMap[path]
                entry != null && !entry.isBinary &&
                    !rawHtml.contains(path, ignoreCase = true) &&
                    !rawHtml.contains(path.substringAfterLast('/'), ignoreCase = true)
            }
            .joinToString("\n") { path -> """<link rel="stylesheet" href="$path">""" }
        val scriptTags = bundle.manifest.scripts
            .distinct()
            .filter { path ->
                val entry = fileMap[path]
                entry != null && !entry.isBinary &&
                    !rawHtml.contains(path, ignoreCase = true) &&
                    !rawHtml.contains(path.substringAfterLast('/'), ignoreCase = true)
            }
            .joinToString("\n") { path -> """<script src="$path"></script>""" }
        return styleTags to scriptTags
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

    private fun hasExactSandboxCspMeta(uncommentedHtml: String, expectedCsp: String): Boolean {
        for (match in META_TAG_RE.findAll(uncommentedHtml)) {
            val tag = match.value
            val marker = extractAttr(tag, "data-alaisai-csp") ?: continue
            if (marker != CSP_MARKER) continue
            val httpEquiv = extractAttr(tag, "http-equiv") ?: continue
            if (!httpEquiv.equals("Content-Security-Policy", ignoreCase = true)) continue
            val content = extractAttr(tag, "content") ?: continue
            if (content == expectedCsp) return true
        }
        return false
    }

    private fun extractAttr(tag: String, attrName: String): String? {
        val re = Regex("""\b${Regex.escape(attrName)}\s*=\s*(?:"([^"]*)"|'([^']*)')""", RegexOption.IGNORE_CASE)
        val m = re.find(tag) ?: return null
        return m.groupValues[1].ifEmpty { m.groupValues[2] }
    }

    companion object {
        private const val CSP_MARKER = "alaisai-sandbox-csp-v1"
        private val HTML_COMMENT_RE = Regex("<!--.*?-->", setOf(RegexOption.DOT_MATCHES_ALL))
        private val META_TAG_RE = Regex("<meta\\b[^>]*>", RegexOption.IGNORE_CASE)
        private val SHIM_TAG_RE = Regex(
            """<script\b[^>]*\bdata-alaisai-shim\s*=\s*(?:"${CompatBridgeProtocol.SHIM_ATTR_VALUE}"|'${CompatBridgeProtocol.SHIM_ATTR_VALUE}')[^>]*>""",
            RegexOption.IGNORE_CASE,
        )
        private val HEAD_OPEN_RE = Regex("<head\\b[^>]*>", RegexOption.IGNORE_CASE)
        private val HEAD_CLOSE_RE = Regex("</head\\s*>", RegexOption.IGNORE_CASE)
        private val BODY_CLOSE_RE = Regex("</body\\s*>", RegexOption.IGNORE_CASE)
        private val HTML_OPEN_RE = Regex("<html\\b[^>]*>", RegexOption.IGNORE_CASE)
    }
}
