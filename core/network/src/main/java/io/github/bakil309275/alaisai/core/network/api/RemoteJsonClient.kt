package io.github.bakil309275.alaisai.core.network.api

import io.github.bakil309275.alaisai.core.network.SharedOkHttpPool
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lightweight standalone HTTPS client for public GitHub Pages JSON feeds
 * (`control/channel.json`, `catalog/index.json`) without injecting auth headers.
 *
 * Reuses [SharedOkHttpPool], disables redirects to avoid host hops, and enforces a strict
 * bounded streaming read ([MAX_FEED_BYTES]) to prevent unbounded heap allocation.
 */
@Singleton
class RemoteJsonClient @Inject constructor() {

    private val client: OkHttpClient = SharedOkHttpPool.newCleanBuilder(
        connectTimeoutSeconds = 12L,
        readTimeoutSeconds = 15L,
        writeTimeoutSeconds = 15L,
    ).build()

    suspend fun fetchText(url: String): String = withContext(Dispatchers.IO) {
        require(url.startsWith("https://")) { "يجب استخدام HTTPS" }
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("تعذّر الجلب (${response.code})")
            }
            val body = response.body ?: error("استجابة فارغة")
            body.byteStream().use { stream ->
                SharedOkHttpPool.readBoundedBytes(stream, MAX_FEED_BYTES).toString(Charsets.UTF_8)
            }
        }
    }

    companion object {
        const val MAX_FEED_BYTES = 4 * 1024 * 1024
        const val CHANNEL_URL = "https://bakil309275-cell.github.io/Alaisai_OS_Pro/control/channel.json"
        const val CATALOG_URL = "https://bakil309275-cell.github.io/Alaisai_OS_Pro/catalog/index.json"
        const val PUBLIC_APP_URL = "https://bakil309275-cell.github.io/Alaisai_OS_Pro/"
        const val PUBLIC_REPO_URL = "https://github.com/bakil309275-cell/Alaisai_OS_Pro"
    }
}
