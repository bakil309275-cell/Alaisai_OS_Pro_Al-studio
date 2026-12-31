package io.github.bakil309275.alaisai.feature.compat

import io.github.bakil309275.alaisai.core.security.AlaisaiCryptoEngine
import java.net.URI
import java.security.MessageDigest

/**
 * Centralized security policy for the legacy add-on compatibility sandbox.
 *
 * Enforces:
 * - Unique virtual HTTPS origin per add-on (`https://a-<hash>.addons.alaisai.internal`)
 * - Strict CSP blocking external scripts, frames, objects, base-uri hijacking, and network fetches
 * - Default-deny network & scheme blocking (`file://`, `content://`, `javascript:`, `intent://`, external hosts)
 * - Safe relative path normalization and MIME mapping for `WebViewAssetLoader`
 */
object CompatSecurityPolicy {

    private const val MAX_PATH_LENGTH = 200
    private const val MAX_PATH_SEGMENTS = 8
    private const val MAX_SEGMENT_LENGTH = 80

    private val BAD_CH_RE = Regex("[\\u0000-\\u001f\\u007f\\\\:*?\"<>|]")
    private val ENCODED_TRAVERSAL_RE = Regex("%2e|%2f|%5c", RegexOption.IGNORE_CASE)

    private val MIME_BY_EXT = mapOf(
        "html" to "text/html",
        "htm" to "text/html",
        "js" to "application/javascript",
        "mjs" to "application/javascript",
        "css" to "text/css",
        "json" to "application/json",
        "txt" to "text/plain",
        "md" to "text/markdown",
        "svg" to "image/svg+xml",
        "png" to "image/png",
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "gif" to "image/gif",
        "webp" to "image/webp",
        "avif" to "image/avif",
        "bmp" to "image/bmp",
        "ico" to "image/x-icon",
        "woff" to "font/woff",
        "woff2" to "font/woff2",
        "ttf" to "font/ttf",
        "otf" to "font/otf",
        "mp3" to "audio/mpeg",
        "wav" to "audio/wav",
        "ogg" to "audio/ogg",
        "m4a" to "audio/mp4",
        "mp4" to "video/mp4",
        "webm" to "video/webm",
        "pdf" to "application/pdf",
    )

    /**
     * Generates a deterministic, DNS-safe, isolated virtual hostname for an add-on ID.
     */
    fun virtualHostForAddon(addonId: String): String {
        val digest = sha256Hex("alaisai-origin:$addonId").take(16)
        return "a-$digest.${CompatRuntimeContract.VIRTUAL_ORIGIN_HOST}"
    }

    private val SAFE_HOST_RE = Regex("^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)*$")

    /**
     * Normalizes an exact HTTPS host allowlist (rejects wildcards, schemes, paths, ports, and blanks).
     */
    fun normalizeAllowedHosts(rawHosts: Set<String>): List<String> =
        rawHosts
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() && SAFE_HOST_RE.matches(it) }
            .distinct()
            .sorted()

    /**
     * Builds the strict Content Security Policy enforced on every HTML document served in the sandbox.
     */
    fun buildCspHeader(
        allowExternalNetwork: Boolean = false,
        allowedExternalHosts: Set<String> = emptySet(),
    ): String {
        val connectSrc = if (!allowExternalNetwork) {
            "'none'"
        } else {
            val exactHosts = normalizeAllowedHosts(allowedExternalHosts)
            if (exactHosts.isEmpty()) "'self' https:"
            else "'self' " + exactHosts.joinToString(" ") { "https://$it" }
        }
        return listOf(
            "default-src 'none'",
            "script-src 'self' 'unsafe-inline'",
            "style-src 'self' 'unsafe-inline'",
            "img-src 'self' data: blob:",
            "font-src 'self' data:",
            "media-src 'self' data: blob:",
            "connect-src $connectSrc",
            "frame-src 'none'",
            "object-src 'none'",
            "base-uri 'none'",
            "form-action 'none'",
        ).joinToString("; ")
    }

    /**
     * Default HTTP hardening headers attached to every asset response.
     */
    fun responseHeaders(
        allowExternalNetwork: Boolean = false,
        allowedExternalHosts: Set<String> = emptySet(),
    ): Map<String, String> = mapOf(
        "Content-Security-Policy" to buildCspHeader(allowExternalNetwork, allowedExternalHosts),
        "X-Content-Type-Options" to "nosniff",
        "Referrer-Policy" to "no-referrer",
        "Cache-Control" to "no-store",
        "X-Frame-Options" to "DENY",
    )

    /**
     * Validates a relative asset path strictly within an add-on bundle.
     */
    fun isSafeBundlePath(path: String): Boolean {
        if (path.length !in 1..MAX_PATH_LENGTH) return false
        if (path.startsWith('/') || path.endsWith('/') || path.contains('\\')) return false
        if (ENCODED_TRAVERSAL_RE.containsMatchIn(path)) return false
        val segments = path.split('/')
        if (segments.size > MAX_PATH_SEGMENTS) return false
        return segments.all { seg ->
            seg.length in 1..MAX_SEGMENT_LENGTH &&
                seg == seg.trim() &&
                !BAD_CH_RE.containsMatchIn(seg) &&
                seg != "." &&
                seg != ".."
        }
    }

    /**
     * Normalizes an incoming asset request path and returns `null` if traversal/escape is attempted.
     */
    fun normalizeAndValidateAssetPath(rawPath: String): String? {
        val withoutQuery = rawPath.substringBefore('?').substringBefore('#')
        if (withoutQuery.contains('\\') || ENCODED_TRAVERSAL_RE.containsMatchIn(withoutQuery)) {
            return null
        }
        val trimmed = withoutQuery.trimStart('/')
        val candidate = if (trimmed.isEmpty()) "index.html" else trimmed
        return if (isSafeBundlePath(candidate)) candidate else null
    }

    /**
     * Returns `true` ONLY when [rawUrl] belongs strictly to the add-on's exact virtual HTTPS origin.
     * Blocks `file://`, `content://`, `javascript:`, `intent://`, `http://`, and all external hosts.
     */
    fun isAllowedRequestUrl(
        rawUrl: String,
        expectedVirtualHost: String,
        allowExternalNetwork: Boolean = false,
        allowedExternalHosts: Set<String> = emptySet(),
    ): Boolean {
        val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        val host = uri.host?.lowercase() ?: return false

        // Reject userinfo tricks (e.g., https://a-xxx.addons.alaisai.internal@evil.com)
        if (!uri.rawUserInfo.isNullOrEmpty()) return false

        if (scheme == "https" && host == expectedVirtualHost.lowercase()) {
            return true
        }
        if (allowExternalNetwork && scheme == "https") {
            val exactHosts = normalizeAllowedHosts(allowedExternalHosts)
            return if (exactHosts.isEmpty()) true else host in exactHosts
        }
        return false
    }

    /**
     * Returns `true` ONLY for clean `https://` URLs safe to offer for user-confirmed
     * handoff to the system browser (e.g. `https://wa.me/...`).
     * Unconditionally blocks `http://`, `file://`, `content://`, `javascript:`, `data:`,
     * `intent://`, control chars, and userinfo spoofing tricks.
     */
    fun isSafeExternalLaunchUrl(rawUrl: String): Boolean {
        val clean = rawUrl.trim()
        if (clean.isEmpty() || clean.length > 2048) return false
        if (clean.any { it.code < 0x20 || it.code == 0x7F }) return false
        val uri = runCatching { URI(clean) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        val host = uri.host?.lowercase() ?: return false
        if (scheme != "https" || host.isBlank()) return false
        if (!uri.rawUserInfo.isNullOrEmpty()) return false
        return true
    }

    fun mimeTypeFor(path: String): String {
        val fileName = path.substringAfterLast('/')
        val ext = if ('.' in fileName) fileName.substringAfterLast('.').lowercase() else ""
        return MIME_BY_EXT[ext] ?: "application/octet-stream"
    }

    /**
     * Computes the exact canonical SHA-256 seal matching `AddonPackageValidator`.
     */
    fun computeBundleSha256(addonId: String, files: List<CompatSandboxFile>): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(addonId.toByteArray(Charsets.UTF_8))
        md.update(0.toByte())
        files.sortedBy { it.name }.forEach { f ->
            md.update(f.name.toByteArray(Charsets.UTF_8))
            md.update(if (f.isBinary) 1.toByte() else 0.toByte())
            md.update(f.content.toByteArray(Charsets.UTF_8))
            md.update(0.toByte())
        }
        return AlaisaiCryptoEngine.toHex(md.digest())
    }

    private fun sha256Hex(value: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        return AlaisaiCryptoEngine.toHex(md.digest(value.toByteArray(Charsets.UTF_8)))
    }
}
