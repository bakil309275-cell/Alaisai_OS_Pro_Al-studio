package io.github.bakil309275.alaisai.core.network.interceptor

import io.github.bakil309275.alaisai.core.security.SecureSessionStore
import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Attaches `Authorization: Bearer <token>` when a session token or owner key is present,
 * unless the caller explicitly provided an Authorization header (e.g. Owner-only calls).
 */
@Singleton
class AuthHeaderInterceptor @Inject constructor(
    private val sessionStore: SecureSessionStore,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        if (original.header(HEADER_AUTH) != null) {
            return chain.proceed(original)
        }
        val token = sessionStore.getActiveBearerToken(preferOwner = false)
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
