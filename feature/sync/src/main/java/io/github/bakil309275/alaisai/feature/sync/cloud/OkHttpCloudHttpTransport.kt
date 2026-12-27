package io.github.bakil309275.alaisai.feature.sync.cloud

import io.github.bakil309275.alaisai.feature.sync.SyncException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

/**
 * Production OkHttp implementation of [CloudHttpTransport] supporting WebDAV verbs
 * (`MKCOL`, `PROPFIND`, `MOVE`, `PUT`, `GET`, `DELETE`) with strict timeouts and zero
 * header/credential logging.
 */
class OkHttpCloudHttpTransport(
    connectTimeoutSeconds: Long = 15L,
    readTimeoutSeconds: Long = 30L,
    writeTimeoutSeconds: Long = 30L,
) : CloudHttpTransport {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(connectTimeoutSeconds, TimeUnit.SECONDS)
        .readTimeout(readTimeoutSeconds, TimeUnit.SECONDS)
        .writeTimeout(writeTimeoutSeconds, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    override suspend fun execute(request: CloudHttpRequest): CloudHttpResponse =
        withContext(Dispatchers.IO) {
            val upperMethod = request.method.uppercase()
            val mediaType = (request.contentType ?: "application/octet-stream").toMediaType()
            val body = when {
                upperMethod == "GET" || upperMethod == "HEAD" -> null
                upperMethod in METHODS_REQUIRING_BODY -> (request.body ?: ByteArray(0)).toRequestBody(mediaType)
                request.body != null -> request.body.toRequestBody(mediaType)
                else -> null
            }

            val builder = Request.Builder()
                .url(request.url)
                .method(upperMethod, body)

            request.headers.forEach { (k, v) ->
                builder.header(k, v)
            }

            try {
                client.newCall(builder.build()).execute().use { response ->
                    val responseHeaders = mutableMapOf<String, String>()
                    for (name in response.headers.names()) {
                        response.header(name)?.let { value ->
                            responseHeaders[name] = value
                        }
                    }
                    CloudHttpResponse(
                        statusCode = response.code,
                        headers = responseHeaders,
                        body = response.body?.bytes() ?: ByteArray(0),
                    )
                }
            } catch (_: SocketTimeoutException) {
                throw SyncException("timeout", "انتهت مهلة الاتصال بالخادم")
            } catch (_: IOException) {
                throw SyncException("network", "تعذّر الاتصال بالخادم")
            }
        }

    companion object {
        private val METHODS_REQUIRING_BODY = setOf("POST", "PUT", "PATCH", "PROPPATCH", "REPORT")
    }
}
