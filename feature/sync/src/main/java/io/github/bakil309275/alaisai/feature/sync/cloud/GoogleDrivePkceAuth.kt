package io.github.bakil309275.alaisai.feature.sync.cloud

import io.github.bakil309275.alaisai.core.security.AlaisaiCryptoEngine
import io.github.bakil309275.alaisai.feature.sync.SyncException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Persisted OAuth 2.0 PKCE token snapshot for Google Drive (`drive.file` scope only).
 * Stored exclusively inside [io.github.bakil309275.alaisai.core.security.SecureSessionStore].
 * Never contains any `client_secret`.
 */
@Serializable
data class GoogleDriveTokenState(
    val clientId: String = "",
    val accessToken: String = "",
    val refreshToken: String = "",
    val expiresAtMs: Long = 0L,
    val scope: String = GoogleDriveCloudProvider.DRIVE_FILE_SCOPE,
) {
    val isConnected: Boolean
        get() = clientId.isNotBlank() && (accessToken.isNotBlank() || refreshToken.isNotBlank())

    fun isAccessTokenExpired(nowMs: Long, skewMs: Long = EXPIRY_SKEW_MS): Boolean =
        accessToken.isBlank() || expiresAtMs <= 0L || nowMs + skewMs >= expiresAtMs

    companion object {
        const val EXPIRY_SKEW_MS = 60_000L
    }
}

/**
 * Active in-memory PKCE authorization request held until the Android redirect URI returns.
 */
data class GoogleDrivePkceSession(
    val clientId: String,
    val redirectUri: String,
    val codeVerifier: String,
    val codeChallenge: String,
    val state: String,
    val authorizationUrl: String,
    val createdAtMs: Long,
)

/**
 * Pure-JVM OAuth 2.0 + PKCE (`S256`) engine for native Android Google Drive access.
 *
 * Security guarantees:
 * - Zero `client_secret` embedded in the APK or sent in token exchange / refresh requests.
 * - Uses cryptographically secure 32-byte `code_verifier` with SHA-256 (`S256`) `code_challenge`.
 * - Uses random 16-byte CSRF `state` verified in constant time on redirect callback.
 * - Scoped strictly to `https://www.googleapis.com/auth/drive.file`.
 * - Rejects non-HTTPS authorization/token/revocation endpoints and validates redirect scheme/host/path.
 */
class GoogleDrivePkceAuth(
    private val transport: CloudHttpTransport,
    private val secureRandom: SecureRandom = SecureRandom(),
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = false
    },
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    @Serializable
    private data class OAuthTokenResponse(
        @SerialName("access_token") val accessToken: String = "",
        @SerialName("refresh_token") val refreshToken: String? = null,
        @SerialName("expires_in") val expiresIn: Long = 3600L,
        @SerialName("scope") val scope: String? = null,
        @SerialName("error") val error: String? = null,
        @SerialName("error_description") val errorDescription: String? = null,
    )

    fun generateCodeVerifier(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        return AlaisaiCryptoEngine.encodeBase64UrlNoPad(bytes)
    }

    fun computeS256Challenge(codeVerifier: String): String {
        require(codeVerifier.length in 43..128) { "Invalid PKCE code_verifier length" }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(codeVerifier.toByteArray(Charsets.US_ASCII))
        return AlaisaiCryptoEngine.encodeBase64UrlNoPad(digest)
    }

    fun generateState(): String {
        val bytes = ByteArray(16)
        secureRandom.nextBytes(bytes)
        return AlaisaiCryptoEngine.encodeBase64UrlNoPad(bytes)
    }

    fun createAuthorizationRequest(
        clientId: String,
        redirectUri: String = DEFAULT_REDIRECT_URI,
        scope: String = GoogleDriveCloudProvider.DRIVE_FILE_SCOPE,
    ): GoogleDrivePkceSession {
        val cleanClientId = clientId.trim()
        if (!CloudSecurityPolicy.isValidGoogleClientId(cleanClientId)) {
            throw SyncException("invalid_gdrive_client_id", "صيغة Google Client ID غير صحيحة")
        }
        val cleanRedirect = redirectUri.trim()
        if (!isValidAndroidRedirectUri(cleanRedirect)) {
            throw SyncException("invalid_redirect_uri", "رابط إعادة التوجيه غير صالح")
        }
        val verifier = generateCodeVerifier()
        val challenge = computeS256Challenge(verifier)
        val state = generateState()
        val params = listOf(
            "response_type" to "code",
            "client_id" to cleanClientId,
            "redirect_uri" to cleanRedirect,
            "scope" to scope,
            "code_challenge" to challenge,
            "code_challenge_method" to "S256",
            "state" to state,
            "access_type" to "offline",
            "prompt" to "consent",
        ).joinToString("&") { (k, v) -> "${enc(k)}=${enc(v)}" }
        val authUrl = "$AUTH_ENDPOINT?$params"
        return GoogleDrivePkceSession(
            clientId = cleanClientId,
            redirectUri = cleanRedirect,
            codeVerifier = verifier,
            codeChallenge = challenge,
            state = state,
            authorizationUrl = authUrl,
            createdAtMs = clockMs(),
        )
    }

    /**
     * Parses and validates an incoming OAuth redirect URI against [expectedSession].
     * Returns the single-use authorization `code` after constant-time `state` & TTL verification.
     */
    fun extractAndValidateAuthCode(
        callbackUri: String,
        expectedSession: GoogleDrivePkceSession,
    ): String {
        val now = clockMs()
        if (now - expectedSession.createdAtMs > MAX_SESSION_AGE_MS) {
            throw SyncException("auth_expired", "انتهت مهلة جلسة الربط، أعد المحاولة", 401)
        }
        val parsed = runCatching { URI(callbackUri.trim()) }.getOrNull()
            ?: throw SyncException("invalid_callback", "استجابة Google غير صالحة")
        val expected = runCatching { URI(expectedSession.redirectUri) }.getOrNull()
            ?: throw SyncException("invalid_redirect_uri", "رابط إعادة التوجيه غير صالح")
        if (!parsed.scheme.equals(expected.scheme, ignoreCase = true) ||
            parsed.host.orEmpty().lowercase() != expected.host.orEmpty().lowercase() ||
            parsed.path.orEmpty() != expected.path.orEmpty()
        ) {
            throw SyncException("invalid_callback", "تم رفض إعادة التوجيه غير المطابقة")
        }

        val query = parseQuery(parsed.rawQuery)
        val oauthError = query["error"]
        if (!oauthError.isNullOrBlank()) {
            throw SyncException("auth_denied", "تم إلغاء الربط مع Google ($oauthError)", 401)
        }
        val returnedState = query["state"].orEmpty()
        if (returnedState.isEmpty() || !MessageDigest.isEqual(
                returnedState.toByteArray(Charsets.UTF_8),
                expectedSession.state.toByteArray(Charsets.UTF_8),
            )
        ) {
            throw SyncException("auth_state_mismatch", "تعذّر التحقق من أمان جلسة Google (state)", 401)
        }
        val code = query["code"].orEmpty()
        if (code.length < 8 || code.length > 2048) {
            throw SyncException("auth_missing_code", "لم يصل رمز التفويض من Google", 401)
        }
        return code
    }

    /**
     * Exchanges the authorization code + PKCE `code_verifier` for tokens without `client_secret`.
     */
    suspend fun exchangeAuthCode(
        session: GoogleDrivePkceSession,
        authCode: String,
    ): GoogleDriveTokenState {
        val form = listOf(
            "grant_type" to "authorization_code",
            "code" to authCode.trim(),
            "client_id" to session.clientId,
            "redirect_uri" to session.redirectUri,
            "code_verifier" to session.codeVerifier,
        ).joinToString("&") { (k, v) -> "${enc(k)}=${enc(v)}" }
        return executeTokenRequest(
            formBody = form,
            clientId = session.clientId,
            fallbackRefreshToken = "",
        )
    }

    /**
     * Refreshes an expired access token using the stored refresh token without `client_secret`.
     */
    suspend fun refreshAccessToken(current: GoogleDriveTokenState): GoogleDriveTokenState {
        if (!CloudSecurityPolicy.isValidGoogleClientId(current.clientId)) {
            throw SyncException("invalid_gdrive_client_id", "صيغة Google Client ID غير صحيحة", 401)
        }
        if (current.refreshToken.isBlank()) {
            throw SyncException("auth", "انتهت جلسة Google Drive، أعد تسجيل الدخول", 401)
        }
        val form = listOf(
            "grant_type" to "refresh_token",
            "refresh_token" to current.refreshToken,
            "client_id" to current.clientId,
        ).joinToString("&") { (k, v) -> "${enc(k)}=${enc(v)}" }
        return executeTokenRequest(
            formBody = form,
            clientId = current.clientId,
            fallbackRefreshToken = current.refreshToken,
        )
    }

    /**
     * Best-effort OAuth token revocation when the user disconnects Google Drive.
     * Never throws on transient network error so local credential wipe always completes.
     */
    suspend fun revokeToken(token: String): Boolean {
        val clean = token.trim()
        if (clean.isEmpty()) return false
        return try {
            CloudSecurityPolicy.requireHttpsUrl(REVOKE_ENDPOINT)
            val formBytes = "token=${enc(clean)}".toByteArray(Charsets.UTF_8)
            val res = transport.execute(
                CloudHttpRequest(
                    method = "POST",
                    url = REVOKE_ENDPOINT,
                    body = formBytes,
                    contentType = "application/x-www-form-urlencoded",
                ),
            )
            res.isSuccessful
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            false
        }
    }

    private suspend fun executeTokenRequest(
        formBody: String,
        clientId: String,
        fallbackRefreshToken: String,
    ): GoogleDriveTokenState {
        CloudSecurityPolicy.requireHttpsUrl(TOKEN_ENDPOINT)
        val res = try {
            transport.execute(
                CloudHttpRequest(
                    method = "POST",
                    url = TOKEN_ENDPOINT,
                    body = formBody.toByteArray(Charsets.UTF_8),
                    contentType = "application/x-www-form-urlencoded",
                ),
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            throw SyncException("offline", "تعذّر الاتصال بخادم مصادقة Google")
        }

        val parsed = runCatching {
            json.decodeFromString(OAuthTokenResponse.serializer(), res.bodyText())
        }.getOrNull()

        if (!res.isSuccessful) {
            val code = if (res.statusCode == 400 || res.statusCode == 401) "auth" else "http"
            val desc = parsed?.errorDescription?.take(120)
                ?: parsed?.error?.take(60)
                ?: "رمز ${res.statusCode}"
            throw SyncException(code, "تعذّر إكمال مصادقة Google ($desc)", res.statusCode)
        }
        val access = parsed?.accessToken.orEmpty()
        if (access.isBlank()) {
            throw SyncException("auth", "استجابة مصادقة Google غير مكتملة", 401)
        }
        val expiresInSec = (parsed?.expiresIn ?: 3600L).coerceIn(60L, 86_400L)
        return GoogleDriveTokenState(
            clientId = clientId,
            accessToken = access,
            refreshToken = parsed?.refreshToken?.takeIf { it.isNotBlank() } ?: fallbackRefreshToken,
            expiresAtMs = clockMs() + expiresInSec * 1000L,
            scope = parsed?.scope?.takeIf { it.isNotBlank() } ?: GoogleDriveCloudProvider.DRIVE_FILE_SCOPE,
        )
    }

    private fun isValidAndroidRedirectUri(raw: String): Boolean {
        val uri = runCatching { URI(raw) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase().orEmpty()
        // Allow reverse-DNS custom app scheme only (no http/https/javascript/file).
        return scheme.contains('.') && scheme.matches(Regex("^[a-z][a-z0-9._-]{4,120}$")) &&
            !uri.rawPath.isNullOrBlank() && uri.rawUserInfo.isNullOrEmpty()
    }

    private fun parseQuery(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val out = LinkedHashMap<String, String>()
        for (pair in rawQuery.split('&')) {
            if (pair.isBlank()) continue
            val idx = pair.indexOf('=')
            val key = if (idx >= 0) pair.substring(0, idx) else pair
            val value = if (idx >= 0) pair.substring(idx + 1) else ""
            val decodedKey = runCatching { URLDecoder.decode(key, Charsets.UTF_8.name()) }.getOrDefault(key)
            val decodedVal = runCatching { URLDecoder.decode(value, Charsets.UTF_8.name()) }.getOrDefault(value)
            out[decodedKey] = decodedVal
        }
        return out
    }

    private fun enc(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")

    companion object {
        const val DEFAULT_REDIRECT_URI = "io.github.bakil309275.alaisai:/oauth2redirect"
        const val AUTH_ENDPOINT = "https://accounts.google.com/o/oauth2/v2/auth"
        const val TOKEN_ENDPOINT = "https://oauth2.googleapis.com/token"
        const val REVOKE_ENDPOINT = "https://oauth2.googleapis.com/revoke"
        const val MAX_SESSION_AGE_MS = 10 * 60_000L
    }
}
