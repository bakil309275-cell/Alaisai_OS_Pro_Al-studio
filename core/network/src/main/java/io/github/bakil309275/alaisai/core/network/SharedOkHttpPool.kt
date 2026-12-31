package io.github.bakil309275.alaisai.core.network

import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit

/**
 * Process-wide shared OkHttp [ConnectionPool] and [Dispatcher] to prevent leaking thread pools,
 * file descriptors, and duplicate TLS sessions across feature modules and ad-hoc probes.
 *
 * Security defaults on [newCleanBuilder]:
 * - `followRedirects(false)` and `followSslRedirects(false)` prevent leaking `Authorization`,
 *   `Basic`, `X-Owner-Key`, or `X-Cloud-Key` headers across cross-origin redirects or HTTPS->HTTP
 *   downgrades.
 * - Callers requiring same-origin redirects must explicitly verify the target scheme+host+port.
 */
object SharedOkHttpPool {

    private val sharedPool: ConnectionPool = ConnectionPool(
        maxIdleConnections = 8,
        keepAliveDuration = 5L,
        timeUnit = TimeUnit.MINUTES,
    )

    private val sharedDispatcher: Dispatcher = Dispatcher().apply {
        maxRequests = 32
        maxRequestsPerHost = 8
    }

    /**
     * Returns a clean builder sharing the global connection pool and dispatcher,
     * with ZERO implicit auth interceptors and redirects disabled by default.
     */
    fun newCleanBuilder(
        connectTimeoutSeconds: Long = 15L,
        readTimeoutSeconds: Long = 25L,
        writeTimeoutSeconds: Long = 30L,
    ): OkHttpClient.Builder = OkHttpClient.Builder()
        .connectionPool(sharedPool)
        .dispatcher(sharedDispatcher)
        .connectTimeout(connectTimeoutSeconds, TimeUnit.SECONDS)
        .readTimeout(readTimeoutSeconds, TimeUnit.SECONDS)
        .writeTimeout(writeTimeoutSeconds, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)

    /**
     * Reusable clean singleton client for unauthenticated HTTPS feeds, probes, and public fetches.
     */
    val cleanClient: OkHttpClient by lazy { newCleanBuilder().build() }

    /**
     * Streams up to [maxBytes] from [inputStream], throwing [IOException] as soon as the limit
     * would be exceeded so oversized responses never trigger `OutOfMemoryError`.
     */
    fun readBoundedBytes(inputStream: InputStream, maxBytes: Int): ByteArray {
        require(maxBytes >= 0) { "maxBytes must be non-negative" }
        val buffer = ByteArray(8 * 1024)
        val out = ByteArrayOutputStream()
        var total = 0L
        while (true) {
            val read = inputStream.read(buffer)
            if (read <= 0) break
            total += read.toLong()
            if (total > maxBytes.toLong()) {
                throw IOException("Response body exceeds safety limit ($maxBytes bytes)")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }
}
