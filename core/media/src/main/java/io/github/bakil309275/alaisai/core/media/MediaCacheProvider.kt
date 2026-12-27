package io.github.bakil309275.alaisai.core.media

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import dagger.hilt.android.qualifiers.ApplicationContext
import okhttp3.OkHttpClient
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Provides a shared LRU SimpleCache (700 MB default) and a unified DataSource.Factory
 * that transparently serves both R2 byte-range HTTPS streams and `alaisai-d1://` chunked videos.
 */
@OptIn(UnstableApi::class)
@Singleton
class MediaCacheProvider @Inject constructor(
    @ApplicationContext context: Context,
    private val okHttpClient: OkHttpClient,
) {
    val simpleCache: SimpleCache by lazy {
        val cacheDir = File(context.cacheDir, "alaisai_media_cache")
        val evictor = LeastRecentlyUsedCacheEvictor(DEFAULT_CACHE_BYTES)
        val dbProvider = StandaloneDatabaseProvider(context)
        SimpleCache(cacheDir, evictor, dbProvider)
    }

    private val okHttpFactory = OkHttpDataSource.Factory(okHttpClient)
    private val d1Factory = D1ChunkDataSource.Factory(okHttpClient)

    private val upstreamFactory = DataSource.Factory {
        RoutingDataSource(
            httpDataSource = okHttpFactory.createDataSource(),
            d1DataSource = d1Factory.createDataSource(),
        )
    }

    val cachedDataSourceFactory: CacheDataSource.Factory by lazy {
        CacheDataSource.Factory()
            .setCache(simpleCache)
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    private class RoutingDataSource(
        private val httpDataSource: DataSource,
        private val d1DataSource: DataSource,
    ) : DataSource {
        private var active: DataSource = httpDataSource

        override fun addTransferListener(transferListener: TransferListener) {
            httpDataSource.addTransferListener(transferListener)
            d1DataSource.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            active = if (dataSpec.uri.scheme == D1ChunkDataSource.SCHEME) {
                d1DataSource
            } else {
                httpDataSource
            }
            return active.open(dataSpec)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            active.read(buffer, offset, length)

        override fun getUri(): Uri? = active.uri

        override fun getResponseHeaders(): Map<String, List<String>> = active.responseHeaders

        override fun close() {
            active.close()
        }
    }

    fun isCached(uri: Uri, minBytes: Long = 1L): Boolean = runCatching {
        simpleCache.getCachedBytes(uri.toString(), 0L, minBytes.coerceAtLeast(1L)) >= minBytes.coerceAtLeast(1L)
    }.getOrDefault(false)

    fun cacheSpaceBytes(): Long = runCatching { simpleCache.cacheSpace }.getOrDefault(0L)

    companion object {
        const val DEFAULT_CACHE_BYTES = MediaCachePolicy.MAX_BYTE_CAP
    }
}
