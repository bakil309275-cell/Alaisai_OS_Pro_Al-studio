package io.github.bakil309275.alaisai.core.network.model

import java.net.URI

/**
 * Pure JVM URL and telephone URI validation helpers used before handing external targets
 * to `Intent.ACTION_VIEW` or `Intent.ACTION_DIAL`.
 *
 * Blocks `javascript:`, `file:`, `content:`, `data:`, `intent:`, control characters,
 * and userinfo spoofing tricks (e.g., `https://trusted.example@evil.example`).
 */
object SafeUrlHelper {
    private const val MAX_URL_LEN = 2048
    private const val MAX_TEL_LEN = 24
    private val TEL_ALLOWED_RE = Regex("[^0-9+*#-]")

    fun isSafeHttpsUrl(raw: String): Boolean {
        val clean = raw.trim()
        if (clean.isEmpty() || clean.length > MAX_URL_LEN) return false
        if (clean.any { it.code < 0x20 || it.code == 0x7F }) return false
        val uri = runCatching { URI(clean) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        val host = uri.host?.lowercase() ?: return false
        if (scheme != "https" || host.isBlank()) return false
        if (!uri.rawUserInfo.isNullOrEmpty()) return false
        return true
    }

    fun isSafeWebUrl(raw: String): Boolean {
        val clean = raw.trim()
        if (clean.isEmpty() || clean.length > MAX_URL_LEN) return false
        if (clean.any { it.code < 0x20 || it.code == 0x7F }) return false
        val uri = runCatching { URI(clean) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        val host = uri.host?.lowercase() ?: return false
        if ((scheme != "https" && scheme != "http") || host.isBlank()) return false
        if (!uri.rawUserInfo.isNullOrEmpty()) return false
        return true
    }

    fun isSafeExternalShareUrl(raw: String): Boolean {
        val clean = raw.trim()
        if (clean.isEmpty() || clean.length > MAX_URL_LEN) return false
        if (clean.any { it.code < 0x20 || it.code == 0x7F }) return false
        if (clean.lowercase().startsWith("mailto:")) return true
        return isSafeHttpsUrl(clean)
    }

    fun sanitizeTelNumber(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val lower = trimmed.lowercase()
        if (
            lower.startsWith("javascript:") ||
            lower.startsWith("data:") ||
            lower.startsWith("file:") ||
            lower.startsWith("content:") ||
            lower.startsWith("intent:") ||
            lower.startsWith("http:") ||
            lower.startsWith("https:")
        ) {
            return ""
        }
        val cleaned = trimmed.replace(TEL_ALLOWED_RE, "").take(MAX_TEL_LEN)
        return if (cleaned.count(Char::isDigit) >= 3) cleaned else ""
    }
}
