package io.github.bakil309275.alaisai.core.network.model

import kotlinx.serialization.Serializable

/**
 * Persisted client state for an active new-device verification challenge
 * (mirrors `this.st.vch` in `reference/Alaisai_OS_Pro_v2.33.2/src/community.js`).
 */
@Serializable
data class PersistedChallengeState(
    val challenge: LoginChallengeDto,
    val method: String = "",
    val st: String = "pending", // "pending" | "ok" | "no"
    val ownerReq: Boolean = false,
    val expires: Long = 0L,
    val infoMsg: String? = null,
    val warnMsg: String? = null,
)

/**
 * Pure, unit-testable rules for new-device verification, owner approval status badges,
 * and expiration checks matching `worker.js` + `community.js`.
 */
object DeviceVerificationLogic {
    const val STATUS_PENDING = "pending"
    const val STATUS_OK = "ok"
    const val STATUS_NO = "no"
    const val STATUS_DONE = "done"

    const val METHOD_SMS = "sms"
    const val METHOD_EMAIL = "email"
    const val METHOD_TRUSTED = "trusted"
    const val METHOD_OWNER = "owner"

    const val OWNER_REQUEST_TTL_MS = 24L * 60L * 60L * 1000L

    fun isExpired(expiresMs: Long, nowMs: Long): Boolean =
        expiresMs > 0L && nowMs > expiresMs

    fun shouldPoll(state: PersistedChallengeState?, nowMs: Long): Boolean {
        if (state == null) return false
        if (state.challenge.id.isBlank() || state.challenge.cs.isBlank()) return false
        if (state.st != STATUS_PENDING) return false
        return !isExpired(state.expires.takeIf { it > 0L } ?: state.challenge.expires, nowMs)
    }

    fun applySendResponse(
        current: PersistedChallengeState,
        method: String,
        response: ChallengeSendResponse,
    ): PersistedChallengeState {
        if (response.unavailable) {
            val msg = response.error?.takeIf { it.isNotBlank() }
                ?: "هذه الوسيلة غير متاحة حالياً. جرّب وسيلة تحقق أخرى."
            return current.copy(
                method = method,
                infoMsg = null,
                warnMsg = msg,
            )
        }
        if (!response.ok) {
            return current.copy(
                infoMsg = null,
                warnMsg = response.error?.takeIf { it.isNotBlank() } ?: "تعذّر إرسال طلب التحقق",
            )
        }
        val nextOwnerReq = current.ownerReq || response.ownerReq || method == METHOD_OWNER
        val nextExpires = when {
            response.expires > 0L -> response.expires
            else -> current.expires.takeIf { it > 0L } ?: current.challenge.expires
        }
        return current.copy(
            method = method,
            st = response.st.ifBlank { current.st },
            ownerReq = nextOwnerReq,
            expires = nextExpires,
            infoMsg = response.msg.ifBlank { "تم إرسال طلب التحقق بنجاح" },
            warnMsg = null,
        )
    }

    fun applyPeekResponse(
        current: PersistedChallengeState,
        response: AuthResponse,
    ): PersistedChallengeState {
        val nextSt = when (response.st) {
            STATUS_OK -> STATUS_OK
            STATUS_NO -> STATUS_NO
            else -> current.st
        }
        val nextExpires = if (response.expires > 0L) response.expires else current.expires
        return current.copy(
            st = nextSt,
            method = response.method.ifBlank { current.method },
            ownerReq = current.ownerReq || response.ownerReq,
            expires = nextExpires,
        )
    }

    /** Matches `community.js:806`: `newdevice` (plus legacy `newdev`) or `pwreset` awaiting decision. */
    fun canOwnerApproveGuardItem(item: AdminGuardItemDto, isArchivedView: Boolean): Boolean {
        if (isArchivedView || item.st == STATUS_DONE || item.st == "dismissed") return false
        val isDeviceOrReset = item.kind == "newdevice" || item.kind == "newdev" || item.kind == "pwreset"
        if (!isDeviceOrReset) return false
        return item.chal.isBlank() || item.chal == STATUS_PENDING
    }

    fun ownerApprovalButtonLabel(kind: String): String =
        if (kind == "pwreset") "✅ اعتماد الاستعادة" else "✅ اعتماد الجهاز"

    fun approvalNotificationBody(ownerReq: Boolean, deviceLabel: String): String {
        val safeLabel = deviceLabel.ifBlank { "جهاز جديد" }
        return if (ownerReq) {
            "تم اعتماد جهازك ($safeLabel) من المالك، يمكنك الدخول الآن"
        } else {
            "تمت الموافقة على جهازك ($safeLabel) من جهازك المعتمد، يمكنك الدخول الآن"
        }
    }

    fun isValidSixDigitCode(code: String): Boolean = SIX_DIGIT_REGEX.matches(code.trim())

    private val SIX_DIGIT_REGEX = Regex("^\\d{6}$")
}
