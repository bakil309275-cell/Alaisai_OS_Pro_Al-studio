package io.github.bakil309275.alaisai.fcm

/**
 * Pure-JVM notification privacy, channel classification, and extra filtering policy
 * shared by [AlaisaiFirebaseMessagingService].
 */
object FcmNotificationPolicy {

    const val DEFAULT_TITLE = "العيسائي برو"
    const val SENSITIVE_PUBLIC_TEXT = "لديك إشعار جديد في العيسائي برو"
    private const val MAX_TITLE_CHARS = 120
    private const val MAX_BODY_CHARS = 500
    private const val MAX_EXTRA_VALUE_CHARS = 240

    private val ALLOWED_EXTRA_KEYS = setOf(
        "tag",
        "type",
        "post_id",
        "postId",
        "group_id",
        "groupId",
        "order_id",
        "orderId",
        "sub_id",
        "subId",
        "sender_id",
        "senderId",
    )

    private val SENSITIVE_KEY_TOKENS = listOf(
        "token",
        "secret",
        "key",
        "pin",
        "pass",
        "code",
        "otp",
        "auth",
        "bearer",
        "cookie",
        "session",
        "card",
    )

    private val SENSITIVE_CHANNELS = setOf(
        FcmChannels.TRANSFERS,
        FcmChannels.WITHDRAWALS,
        FcmChannels.OWNER_ALERT,
    )

    data class ResolvedMessage(
        val channelId: String,
        val title: String,
        val body: String,
        val isSensitive: Boolean,
        val publicPlaceholderBody: String,
        val isOwnerAlert: Boolean,
        val isDeviceApproved: Boolean,
        val isOwnerDeviceApproved: Boolean,
        val safeExtras: Map<String, String>,
    )

    fun resolve(
        notificationTitle: String?,
        notificationBody: String?,
        data: Map<String, String>,
    ): ResolvedMessage {
        val tag = data["tag"].orEmpty().trim()
        val type = tag.ifBlank { data["type"].orEmpty().trim() }
        val rawTitle = (notificationTitle ?: data["title"]).orEmpty().trim()
        val title = sanitizeText(rawTitle, MAX_TITLE_CHARS).ifBlank { DEFAULT_TITLE }
        val rawBody = (notificationBody ?: data["body"]).orEmpty().trim()
        val body = sanitizeText(rawBody, MAX_BODY_CHARS)

        val isOwnerAlert = tag == "alert" || type == "owner_alert" || type == "rate_limit" || type == "audit"
        val isDeviceApproved = tag == "owner-approved" || tag == "device-approved" ||
            type == "owner_approved" || type == "device_approved"
        val isOwnerReq = tag == "owner-approved" || type == "owner_approved"

        val channelId = when {
            tag == "xfer" || type == "transfer" || type == "wallet_transfer" -> FcmChannels.TRANSFERS
            tag.startsWith("sub-") || type == "request_status" || type == "order_status" -> FcmChannels.REQUESTS
            tag == "subreq" || type == "purchase" || type == "subscription" -> FcmChannels.PURCHASES
            tag == "payout" || type == "withdrawal" || type == "withdraw" -> FcmChannels.WITHDRAWALS
            tag == "agent" || type == "agency" || type == "agent_request" -> FcmChannels.AGENCY
            isOwnerAlert -> FcmChannels.OWNER_ALERT
            else -> FcmChannels.GENERAL
        }

        val isSensitive = channelId in SENSITIVE_CHANNELS || isDeviceApproved
        return ResolvedMessage(
            channelId = channelId,
            title = title,
            body = body,
            isSensitive = isSensitive,
            publicPlaceholderBody = SENSITIVE_PUBLIC_TEXT,
            isOwnerAlert = isOwnerAlert,
            isDeviceApproved = isDeviceApproved,
            isOwnerDeviceApproved = isOwnerReq,
            safeExtras = filterSafeExtras(data),
        )
    }

    /**
     * Allowlists non-sensitive routing keys only and strips any credential/code/OTP-like entries
     * so FCM payload secrets are never forwarded through Android `Intent` extras.
     */
    fun filterSafeExtras(data: Map<String, String>): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for ((k, v) in data) {
            val cleanKey = k.trim()
            if (cleanKey !in ALLOWED_EXTRA_KEYS) continue
            val lowerKey = cleanKey.lowercase()
            if (SENSITIVE_KEY_TOKENS.any { it in lowerKey }) continue
            val cleanVal = sanitizeText(v, MAX_EXTRA_VALUE_CHARS)
            if (cleanVal.isNotEmpty()) {
                out[cleanKey] = cleanVal
            }
        }
        return out
    }

    private fun sanitizeText(raw: String, maxLen: Int): String =
        raw.replace(Regex("[\\u0000-\\u0008\\u000b\\u000c\\u000e-\\u001f\\u007f]"), "")
            .trim()
            .take(maxLen)
}
