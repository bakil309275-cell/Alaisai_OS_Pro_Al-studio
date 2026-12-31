package io.github.bakil309275.alaisai.core.network.model

/**
 * Pure-JVM contract helper matching `POST /v1/auth/google` in `tools/worker/worker.js:1096-1133`.
 *
 * Server contract verified:
 * - Request: `{ idToken, did, challengeId?, challengeCs? }`
 * - Rejects missing `googleClientId` on server with HTTP `400 { error, unavailable: true }`
 * - Verifies `idToken` against Google tokeninfo + expected `aud` (`401` on invalid)
 * - Binds optional trusted-device challenge (`challengeId` 16-hex + `challengeCs` 24-hex; `410` expired/done, `403` mismatch)
 * - Never embeds any `client_secret` on the Android client.
 */
object GoogleAuthContractHelper {

    const val MIN_ID_TOKEN_LENGTH = 20
    const val MAX_ID_TOKEN_LENGTH = 4096

    private val DID_RE = Regex("^[A-Za-z0-9_-]{16,64}$")
    private val HEX_16_RE = Regex("^[0-9a-fA-F]{16}$")
    private val HEX_24_RE = Regex("^[0-9a-fA-F]{24}$")

    sealed interface ValidationResult {
        data class Valid(val request: GoogleAuthRequest) : ValidationResult
        data class Invalid(val errorMessage: String) : ValidationResult
    }

    sealed interface Outcome {
        data class Authenticated(val token: String, val user: UserPrivateDto) : Outcome
        data class Unavailable(val message: String) : Outcome
        data class Failed(val code: Int?, val message: String) : Outcome
    }

    fun buildValidatedRequest(
        idToken: String,
        did: String,
        challengeId: String? = null,
        challengeCs: String? = null,
    ): ValidationResult {
        val cleanToken = idToken.trim()
        if (cleanToken.length !in MIN_ID_TOKEN_LENGTH..MAX_ID_TOKEN_LENGTH) {
            return ValidationResult.Invalid("رمز الدخول من Google غير صالح")
        }
        val cleanDid = did.trim()
        if (!DID_RE.matches(cleanDid)) {
            return ValidationResult.Invalid("معرّف الجهاز غير صالح")
        }
        val cleanChId = challengeId?.trim()?.takeIf { it.isNotEmpty() }
        val cleanChCs = challengeCs?.trim()?.takeIf { it.isNotEmpty() }
        if ((cleanChId != null) != (cleanChCs != null)) {
            return ValidationResult.Invalid("بيانات تحدي التحقق غير مكتملة")
        }
        if (cleanChId != null && !HEX_16_RE.matches(cleanChId)) {
            return ValidationResult.Invalid("معرّف تحدي التحقق غير صالح")
        }
        if (cleanChCs != null && !HEX_24_RE.matches(cleanChCs)) {
            return ValidationResult.Invalid("رمز حماية التحدي غير صالح")
        }
        return ValidationResult.Valid(
            GoogleAuthRequest(
                idToken = cleanToken,
                did = cleanDid,
                challengeId = cleanChId?.lowercase(),
                challengeCs = cleanChCs?.lowercase(),
            ),
        )
    }

    fun classifyResponse(res: GoogleAuthResponse): Outcome {
        if (res.unavailable == true) {
            return Outcome.Unavailable(
                res.error?.takeIf { it.isNotBlank() }
                    ?: "خدمة الدخول عبر Google غير مفعلة حالياً في إعدادات الخادم.",
            )
        }
        val token = res.token?.takeIf { it.isNotBlank() }
        val user = res.user
        if (token != null && user != null) {
            return Outcome.Authenticated(token = token, user = user)
        }
        return Outcome.Failed(
            code = null,
            message = res.error?.takeIf { it.isNotBlank() } ?: "تعذّر إتمام تسجيل الدخول عبر Google.",
        )
    }

    fun mapHttpError(statusCode: Int, serverMessage: String? = null): Outcome = when (statusCode) {
        400 -> if (serverMessage?.contains("غير مفعلة") == true || serverMessage?.contains("unavailable", true) == true) {
            Outcome.Unavailable(serverMessage ?: "خدمة الدخول عبر Google غير مفعلة حالياً في إعدادات الخادم.")
        } else {
            Outcome.Failed(400, serverMessage ?: "تعذّر قراءة طلب الدخول عبر Google.")
        }
        401 -> Outcome.Failed(401, serverMessage ?: "تعذّر التحقق من رمز Google، أعد المحاولة.")
        403 -> Outcome.Failed(403, serverMessage ?: "هذا الحساب غير متاح أو لا يطابق حساب التحدي.")
        410 -> Outcome.Failed(410, serverMessage ?: "انتهت صلاحية جلسة التحقق، ابدأ من جديد.")
        429 -> Outcome.Failed(429, serverMessage ?: "محاولات كثيرة، انتظر قليلاً ثم أعد المحاولة.")
        else -> Outcome.Failed(statusCode, serverMessage ?: "تعذّر الاتصال بخادم الحساب ($statusCode).")
    }
}
