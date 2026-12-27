package io.github.bakil309275.alaisai.core.network.interceptor

import io.github.bakil309275.alaisai.core.network.ServerEndpoints
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Multi-relay failover mirroring `Control.fetchApi`:
 * retries idempotent GET/HEAD requests across verified Worker / Vercel relay origins
 * (matching full scheme + host + port) on network failure or 5xx.
 */
@Singleton
class RelayFailoverInterceptor internal constructor(
    private val relayCandidatesProvider: () -> List<String>,
) : Interceptor {

    @Inject
    constructor() : this(relayCandidatesProvider = { ServerEndpoints.apiFailoverList })

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val isSafeMethod = original.method.equals("GET", ignoreCase = true) ||
            original.method.equals("HEAD", ignoreCase = true)

        if (!isSafeMethod) {
            return chain.proceed(original)
        }

        val candidates = relayCandidatesProvider()
            .mapNotNull { it.toHttpUrlOrNull() }
            .distinctBy { originKey(it) }
        val isKnownOrigin = candidates.any { isSameOrigin(it, original.url) }
        if (!isKnownOrigin || candidates.size < 2) {
            return chain.proceed(original)
        }

        // Try original origin first, then remaining fallback relay origins.
        val orderedHosts = buildList {
            add(original.url)
            candidates
                .filterNot { isSameOrigin(it, original.url) }
                .forEach { base ->
                    add(
                        original.url.newBuilder()
                            .scheme(base.scheme)
                            .host(base.host)
                            .port(base.port)
                            .build(),
                    )
                }
        }

        var lastError: IOException? = null
        var lastResponse: Response? = null

        for ((index, targetUrl) in orderedHosts.withIndex()) {
            val request: Request = original.newBuilder().url(targetUrl).build()
            try {
                lastResponse?.close()
                val response = chain.proceed(request)
                if (response.code < 500 || index == orderedHosts.lastIndex) {
                    return response
                }
                lastResponse = response
            } catch (io: IOException) {
                lastError = io
                if (index == orderedHosts.lastIndex) {
                    lastResponse?.close()
                    throw io
                }
            }
        }

        return lastResponse ?: throw (lastError ?: IOException("All API relays failed"))
    }

    private fun originKey(url: HttpUrl): String =
        "${url.scheme.lowercase()}://${url.host.lowercase()}:${url.port}"

    private fun isSameOrigin(a: HttpUrl, b: HttpUrl): Boolean =
        a.scheme.equals(b.scheme, ignoreCase = true) &&
            a.host.equals(b.host, ignoreCase = true) &&
            a.port == b.port
}
