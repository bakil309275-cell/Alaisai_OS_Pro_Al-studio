package io.github.bakil309275.alaisai.core.media

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import io.github.bakil309275.alaisai.core.network.ServerEndpoints
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import kotlin.math.min

/**
 * Custom Media3 DataSource for Alaisai Worker `mode: "d1"` videos stored as 256 KB sequential chunks
 * at `GET /v1/files/{fileId}/{chunkIndex}`.
 *
 * URI format: `alaisai-d1://<fileId>?size=<totalBytes>&chunks=<count>&chunkSize=262144`
 */
@OptIn(UnstableApi::class)
class D1ChunkDataSource(
    private val okHttpClient: OkHttpClient,
    private val baseUrl: String = ServerEndpoints.PRIMARY_API,
) : BaseDataSource(/* isNetwork = */ true) {

    private var currentUri: Uri? = null
    private var fileId: String = ""
    private var totalSize: Long = C.LENGTH_UNSET.toLong()
    private var chunkSize: Int = DEFAULT_CHUNK_SIZE
    private var readPosition: Long = 0L
    private var bytesRemaining: Long = C.LENGTH_UNSET.toLong()

    private var cachedChunkIndex: Int = -1
    private var cachedChunkBytes: ByteArray = ByteArray(0)
    private var opened: Boolean = false

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        val uri = dataSpec.uri
        currentUri = uri
        fileId = uri.host ?: throw IOException("Missing D1 fileId in URI: $uri")
        totalSize = uri.getQueryParameter(PARAM_SIZE)?.toLongOrNull() ?: C.LENGTH_UNSET.toLong()
        chunkSize = uri.getQueryParameter(PARAM_CHUNK_SIZE)?.toIntOrNull() ?: DEFAULT_CHUNK_SIZE
        readPosition = dataSpec.position

        if (totalSize != C.LENGTH_UNSET.toLong()) {
            val available = (totalSize - readPosition).coerceAtLeast(0L)
            bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                min(available, dataSpec.length)
            } else {
                available
            }
        } else {
            bytesRemaining = dataSpec.length
        }

        opened = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT

        val targetLength = if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            min(length.toLong(), bytesRemaining).toInt()
        } else {
            length
        }

        val chunkIndex = (readPosition / chunkSize).toInt()
        val offsetInChunk = (readPosition % chunkSize).toInt()

        if (chunkIndex != cachedChunkIndex) {
            cachedChunkBytes = fetchChunk(fileId, chunkIndex)
            cachedChunkIndex = chunkIndex
        }

        if (offsetInChunk >= cachedChunkBytes.size) {
            return C.RESULT_END_OF_INPUT
        }

        val bytesToCopy = min(targetLength, cachedChunkBytes.size - offsetInChunk)
        System.arraycopy(cachedChunkBytes, offsetInChunk, buffer, offset, bytesToCopy)

        readPosition += bytesToCopy
        if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            bytesRemaining -= bytesToCopy
        }
        bytesTransferred(bytesToCopy)
        return bytesToCopy
    }

    private fun fetchChunk(id: String, index: Int): ByteArray {
        val url = ServerEndpoints.fileChunkUrl(id, index, baseUrl)
        val request = Request.Builder().url(url).get().build()
        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Failed to fetch D1 chunk $id/$index: HTTP ${response.code}")
            }
            return response.body?.bytes() ?: ByteArray(0)
        }
    }

    override fun getUri(): Uri? = currentUri

    override fun close() {
        currentUri = null
        cachedChunkIndex = -1
        cachedChunkBytes = ByteArray(0)
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    class Factory(
        private val okHttpClient: OkHttpClient,
        private val baseUrl: String = ServerEndpoints.PRIMARY_API,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = D1ChunkDataSource(okHttpClient, baseUrl)
    }

    companion object {
        const val SCHEME = "alaisai-d1"
        const val DEFAULT_CHUNK_SIZE = 262_144 // 256 KB
        private const val PARAM_SIZE = "size"
        private const val PARAM_CHUNK_SIZE = "chunkSize"

        fun buildUri(
            fileId: String,
            totalSize: Long,
            chunkSize: Int = DEFAULT_CHUNK_SIZE,
        ): Uri = Uri.Builder()
            .scheme(SCHEME)
            .authority(fileId)
            .appendQueryParameter(PARAM_SIZE, totalSize.toString())
            .appendQueryParameter(PARAM_CHUNK_SIZE, chunkSize.toString())
            .build()
    }
}
