package io.github.bakil309275.alaisai.feature.sync.cloud

import io.github.bakil309275.alaisai.core.network.SharedOkHttpPool
import io.github.bakil309275.alaisai.feature.sync.SyncException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSink
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Production OkHttp implementation of [CloudHttpTransport] supporting WebDAV verbs
 * (`MKCOL`, `PROPFIND`, `MOVE`, `PUT`, `GET`, `DELETE`) with:
 * - Shared connection pool & dispatcher via [SharedOkHttpPool] (no thread-pool leaks)
 * - Redirects disabled (`followRedirects(false)`, `followSslRedirects(false)`) to prevent
 *   leaking `Authorization` / `Basic` / `Bearer` / `X-Cloud-Key` headers across hosts or HTTP downgrades
 * - Streaming request bodies (`bodyWriter`) and bounded streaming response reads ([maxResponseBytes])
 * - Immediate coroutine cancellation propagated directly to `Call.cancel()`
 * - Zero header/credential logging
 */
class OkHttpCloudHttpTransport(
    connectTimeoutSeconds: Long = 15L,
    readTimeoutSeconds: Long = 30L,
    writeTimeoutSeconds: Long = 30L,
    private val maxResponseBytes: Int = DEFAULT_MAX_RESPONSE_BYTES,
    private val client: OkHttpClient = SharedOkHttpPool.newCleanBuilder(
        connectTimeoutSeconds = connectTimeoutSeconds,
        readTimeoutSeconds = readTimeoutSeconds,
        writeTimeoutSeconds = writeTimeoutSeconds,
    ).build(),
) : CloudHttpTransport {

    override suspend fun execute(request: CloudHttpRequest): CloudHttpResponse =
        withContext(Dispatchers.IO) {
            val upperMethod = request.method.uppercase()
            val mediaType = (request.contentType ?: "application/octet-stream").toMediaType()
            val body: RequestBody? = when {
                upperMethod == "GET" || upperMethod == "HEAD" -> null
                request.bodyWriter != null -> StreamingRequestBody(
                    contentType = mediaType,
                    length = request.bodyLength ?: -1L,
                    writer = request.bodyWriter,
                )
                upperMethod in METHODS_REQUIRING_BODY -> (request.body ?: ByteArray(0)).toRequestBody(mediaType)
                request.body != null -> request.body.toRequestBody(mediaType)
                else -> null
            }

            val builder = Request.Builder()
                .url(request.url)
                .method(upperMethod, body)

            request.headers.forEach { (k, v) ->
                if (k.isNotBlank() && '\n' !in v && '\r' !in v) {
                    builder.header(k, v)
                }
            }

            try {
                val call = client.newCall(builder.build())
                executeCancellable(call).use { response ->
                    val responseHeaders = mutableMapOf<String, String>()
                    for (name in response.headers.names()) {
                        response.header(name)?.let { value ->
                            responseHeaders[name] = value
                        }
                    }
                    val bytes = response.body?.byteStream()?.use { stream ->
                        SharedOkHttpPool.readBoundedBytes(stream, maxResponseBytes)
                    } ?: ByteArray(0)
                    CloudHttpResponse(
                        statusCode = response.code,
                        headers = responseHeaders,
                        body = bytes,
                    )
                }
            } catch (_: SocketTimeoutException) {
                throw SyncException("timeout", "انتهت مهلة الاتصال بالخادم")
            } catch (e: IOException) {
                if (e.message?.contains("safety limit", ignoreCase = true) == true) {
                    throw SyncException("too_large", "حجم الاستجابة يتجاوز الحد الآمن في الذاكرة")
                }
                throw SyncException("network", "تعذّر الاتصال بالخادم")
            }
        }

    private suspend fun executeCancellable(call: Call): Response =
        suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation {
                runCatching { call.cancel() }
            }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) {
                        cont.resumeWithException(e)
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    if (cont.isActive) {
                        cont.resume(response)
                    } else {
                        response.close()
                    }
                }
            })
        }

    private class StreamingRequestBody(
        private val contentType: MediaType,
        private val length: Long,
        private val writer: (java.io.OutputStream) -> Unit,
    ) : RequestBody() {
        override fun contentType(): MediaType = contentType
        override fun contentLength(): Long = length
        override fun isOneShot(): Boolean = true
        override fun writeTo(sink: BufferedSink) {
            writer(sink.outputStream())
        }
    }

    companion object {
        const val DEFAULT_MAX_RESPONSE_BYTES = 16 * 1024 * 1024
        private val METHODS_REQUIRING_BODY = setOf("POST", "PUT", "PATCH", "PROPPATCH", "REPORT")
    }
}
