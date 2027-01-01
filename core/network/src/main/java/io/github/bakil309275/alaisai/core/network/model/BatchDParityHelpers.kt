package io.github.bakil309275.alaisai.core.network.model

import java.net.URI

/**
 * Pure-JVM helpers covering reference parity flows previously lacking unit tests:
 * - `ShareAndQrPolicy` (`e2e9.py`): channel share URL normalization & safe QR payload checks.
 * - `OfflineAssistantFallback` (`e2e21.py`): graceful offline assistant guidance.
 * - `InPlaceRowUpdater` (`e2e31.py`): targeted delete/ban/update row mutations without full reloads.
 */
object ShareAndQrPolicy {
    private const val MAX_QR_PAYLOAD_CHARS = 1024

    fun sanitizeShareUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_QR_PAYLOAD_CHARS) return null
        if (trimmed.any { it.code < 0x20 || it.code == 0x7F }) return null
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "https" && scheme != "http") return null
        if (uri.userInfo != null) return null
        if (uri.host.isNullOrBlank()) return null
        return trimmed
    }

    fun isSafeQrPayload(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_QR_PAYLOAD_CHARS) return false
        if (trimmed.any { it.code < 0x20 && it != '\n' }) return false
        val lower = trimmed.lowercase()
        if (lower.startsWith("javascript:") || lower.startsWith("data:") || lower.startsWith("file:")) {
            return false
        }
        return true
    }

    fun buildChannelShareMessage(channelTitle: String, shareUrl: String): String? {
        val safeUrl = sanitizeShareUrl(shareUrl) ?: return null
        val cleanTitle = channelTitle.trim().replace(Regex("[\\r\\n\\u0000-\\u001f]+"), " ").take(80)
        return if (cleanTitle.isEmpty()) safeUrl else "$cleanTitle\n$safeUrl"
    }
}

object OfflineAssistantFallback {
    data class Reply(
        val text: String,
        val fromOfflineCache: Boolean,
        val suggestsRetryWhenOnline: Boolean,
    )

    fun answer(query: String, hasLocalCache: Boolean = false): Reply {
        val clean = query.trim().lowercase()
        val message = when {
            clean.isEmpty() ->
                "أنت الآن بدون اتصال بالإنترنت. اكتب سؤالك وسأجيبك بما يتوفر محلياً."
            "مزامنة" in clean || "sync" in clean || "جيت" in clean || "github" in clean ->
                "المزامنة السحابية تحتاج اتصالاً بالإنترنت. ستبقى بياناتك المحلية محفوظة بالكامل ويمكنك المزامنة فور عودة الاتصال."
            "تحديث" in clean || "update" in clean ->
                "يتطلب فحص التحديثات اتصالاً آمناً بالإنترنت. يعمل التطبيق حالياً بنسختك المحلية المثبتة."
            "خزنة" in clean || "vault" in clean || "ملف" in clean ->
                "الخزنة الخاصة والملفات المحلية متاحة دائماً بدون إنترنت ومحمية داخل الجهاز."
            hasLocalCache ->
                "لا يتوفر اتصال بالإنترنت حالياً. تم إبقاء البيانات المخزّنة محلياً متاحة للعرض فقط لحين عودة الشبكة."
            else ->
                "لا يتوفر اتصال بالإنترنت حالياً. يمكنك متابعة العمل على ملاحظاتك وإضافاتك المحلية وإعادة المحاولة عند توفر الشبكة."
        }
        return Reply(
            text = message,
            fromOfflineCache = hasLocalCache,
            suggestsRetryWhenOnline = true,
        )
    }
}

object InPlaceRowUpdater {
    fun <T> removeById(
        items: List<T>,
        targetId: String,
        idOf: (T) -> String,
    ): List<T> = items.filterNot { idOf(it) == targetId }

    fun <T> replaceById(
        items: List<T>,
        targetId: String,
        idOf: (T) -> String,
        transform: (T) -> T,
    ): List<T> = items.map { item -> if (idOf(item) == targetId) transform(item) else item }

    fun <T> removeAuthorItems(
        items: List<T>,
        bannedAuthorId: String,
        authorIdOf: (T) -> String?,
    ): List<T> = items.filterNot { authorIdOf(it) == bannedAuthorId }
}
