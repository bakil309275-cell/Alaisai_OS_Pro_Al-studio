package io.github.bakil309275.alaisai.core.network.interceptor

import io.github.bakil309275.alaisai.core.network.ServerEndpoints
import io.github.bakil309275.alaisai.core.security.SecureSessionStore
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Attaches `Authorization: Bearer <user_token>` strictly for HTTPS requests targeting
 * verified Alaisai API relay origins when no explicit Authorization header is provided.
 *
 * Owner-only endpoints pass their own explicit `Authorization: Bearer <OWNER_KEY>` header
 * so the master owner key is never sent implicitly on regular user or public calls.
 */
@Singleton
class AuthHeaderInterceptor @Inject constructor(
    private val sessionStore: SecureSessionStore,
) : Interceptor {

    private val allowedOrigins: List<HttpUrl> by lazy {
        ServerEndpoints.apiFailoverList.mapNotNull { it.toHttpUrlOrNull() }
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        if (original.header(HEADER_AUTH) != null) {
            return chain.proceed(original)
        }
        val isTrustedHttpsOrigin = original.url.isHttps && allowedOrigins.any { base ->
            base.host.equals(original.url.host, ignoreCase = true) && base.port == original.url.port
        }
        if (!isTrustedHttpsOrigin) {
            return chain.proceed(original)
        }
        val token = sessionStore.getUserToken()
        val request = if (!token.isNullOrBlank()) {
            original.newBuilder()
                .header(HEADER_AUTH, "Bearer $token")
                .build()
        } else {
            original
        }
        return chain.proceed(request)
    }

    companion object {
        private const val HEADER_AUTH = "Authorization"
    }
}
