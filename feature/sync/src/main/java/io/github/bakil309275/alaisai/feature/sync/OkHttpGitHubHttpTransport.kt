package io.github.bakil309275.alaisai.feature.sync

import io.github.bakil309275.alaisai.core.network.SharedOkHttpPool
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URI
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Production OkHttp implementation of [GitHubHttpTransport] locked strictly to `https://api.github.com`.
 *
 * Security:
 * - Rejects any non-HTTPS URL, foreign host, userinfo (`user@host`), or path traversal before sending headers.
 * - Never logs request headers, tokens, or response bodies.
 * - Enforces explicit connect/read/write timeouts and bounded response body reads (`16 MB` max).
 */
class OkHttpGitHubHttpTransport(
    private val client: OkHttpClient = defaultClient(),
    private val baseUrl: String = SyncModuleContract.GITHUB_API_BASE,
) : GitHubHttpTransport {

    init {
        require(validateBaseUrl(baseUrl)) { "GitHub API base URL must be https://api.github.com" }
    }

    override suspend fun execute(request: GitHubHttpRequest): GitHubHttpResponse = withContext(Dispatchers.IO) {
        val safePath = validateApiPath(request.path)
        val cleanBase = baseUrl.trimEnd('/')
        val fullUrl = cleanBase + safePath
        if (!isLockedGitHubUrl(fullUrl)) {
            throw SyncException("insecure_url", "تم رفض عنوان GitHub غير موثوق")
        }

        val reqBuilder = Request.Builder().url(fullUrl)
        request.headers.forEach { (k, v) ->
            if (k.isNotBlank() && '\n' !in v && '\r' !in v) {
                reqBuilder.header(k, v)
            }
        }
        val method = request.method.uppercase()
        val body = request.body?.toRequestBody("application/json; charset=utf-8".toMediaType())
        when (method) {
            "GET" -> reqBuilder.get()
            "DELETE" -> if (body != null) reqBuilder.delete(body) else reqBuilder.delete()
            "PUT" -> reqBuilder.put(body ?: ByteArray(0).toRequestBody("application/json; charset=utf-8".toMediaType()))
            "POST" -> reqBuilder.post(body ?: ByteArray(0).toRequestBody("application/json; charset=utf-8".toMediaType()))
            "PATCH" -> reqBuilder.patch(body ?: ByteArray(0).toRequestBody("application/json; charset=utf-8".toMediaType()))
            else -> throw SyncException("bad_method", "طريقة HTTP غير مدعومة")
        }

        val call = client.newCall(reqBuilder.build())
        val response = suspendCancellableCoroutine<Response> { cont ->
            cont.invokeOnCancellation { runCatching { call.cancel() } }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    if (cont.isActive) cont.resume(response) else response.close()
                }
            })
        }
        response.use { resp ->
            val headersMap = buildMap {
                for (i in 0 until resp.headers.size) {
                    put(resp.headers.name(i), resp.headers.value(i))
                }
            }
            val text = resp.body?.byteStream()?.use { stream ->
                readBounded(stream, MAX_RESPONSE_BYTES).toString(Charsets.UTF_8)
            }.orEmpty()
            GitHubHttpResponse(
                statusCode = resp.code,
                headers = headersMap,
                body = text,
            )
        }
    }

    companion object {
        const val ALLOWED_HOST = "api.github.com"
        const val MAX_RESPONSE_BYTES = 16 * 1024 * 1024
        private val CONTROL_CHARS_RE = Regex("[\\u0000-\\u001f\\u007f]")

        fun validateBaseUrl(rawUrl: String): Boolean {
            val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
            return uri.scheme?.lowercase() == "https" &&
                uri.host?.lowercase() == ALLOWED_HOST &&
                uri.rawUserInfo.isNullOrEmpty() &&
                uri.rawQuery.isNullOrEmpty() &&
                uri.rawFragment.isNullOrEmpty()
        }

        fun validateApiPath(rawPath: String): String {
            val trimmed = rawPath.trim()
            if (!trimmed.startsWith('/')) {
                throw SyncException("bad_path", "مسار طلب GitHub غير صالح")
            }
            if (trimmed.startsWith("//") || "://" in trimmed || '\\' in trimmed || CONTROL_CHARS_RE.containsMatchIn(trimmed)) {
                throw SyncException("bad_path", "مسار طلب GitHub غير صالح")
            }
            val pathOnly = trimmed.substringBefore('?').substringBefore('#')
            if (pathOnly.split('/').any { it == ".." }) {
                throw SyncException("bad_path", "مسار طلب GitHub غير صالح")
            }
            return trimmed
        }

        fun isLockedGitHubUrl(rawUrl: String): Boolean {
            val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
            return uri.scheme?.lowercase() == "https" &&
                uri.host?.lowercase() == ALLOWED_HOST &&
                uri.rawUserInfo.isNullOrEmpty() &&
                !CONTROL_CHARS_RE.containsMatchIn(rawUrl)
        }

        private fun readBounded(input: InputStream, maxBytes: Int): ByteArray {
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    throw SyncException("too_large", "حجم استجابة GitHub يتجاوز الحد المسموح")
                }
                out.write(buf, 0, read)
            }
            return out.toByteArray()
        }

        private fun defaultClient(): OkHttpClient = SharedOkHttpPool.newCleanBuilder(
            connectTimeoutSeconds = 20L,
            readTimeoutSeconds = 30L,
            writeTimeoutSeconds = 30L,
        ).build()
    }
}
