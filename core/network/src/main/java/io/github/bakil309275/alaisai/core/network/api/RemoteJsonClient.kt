package io.github.bakil309275.alaisai.core.network.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lightweight standalone HTTPS client for public GitHub Pages JSON feeds
 * (`control/channel.json`, `catalog/index.json`) without injecting auth headers.
 */
@Singleton
class RemoteJsonClient @Inject constructor() {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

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
            response.body?.string() ?: error("استجابة فارغة")
        }
    }

    companion object {
        const val CHANNEL_URL = "https://bakil309275-cell.github.io/Alaisai_OS_Pro/control/channel.json"
        const val CATALOG_URL = "https://bakil309275-cell.github.io/Alaisai_OS_Pro/catalog/index.json"
        const val PUBLIC_APP_URL = "https://bakil309275-cell.github.io/Alaisai_OS_Pro/"
        const val PUBLIC_REPO_URL = "https://github.com/bakil309275-cell/Alaisai_OS_Pro"
    }
}
