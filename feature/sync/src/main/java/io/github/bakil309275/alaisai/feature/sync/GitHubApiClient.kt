package io.github.bakil309275.alaisai.feature.sync

import io.github.bakil309275.alaisai.core.security.AlaisaiCryptoEngine
import java.net.URLEncoder
import java.security.MessageDigest

/**
 * Typed exception matching `Sync.SyncError` from `src/sync.js`.
 * Never includes raw GitHub tokens or passphrases in [message].
 */
class SyncException(
    val code: String,
    override val message: String,
    val httpStatus: Int? = null,
) : RuntimeException(message)

/**
 * Minimal pure-JVM HTTP request/response abstraction for GitHub Contents & Git Data APIs.
 * Allows direct JUnit verification with deterministic fake transports without Robolectric.
 */
data class GitHubHttpRequest(
    val method: String = "GET",
    val path: String,
    val headers: Map<String, String> = emptyMap(),
    val body: String? = null,
)

data class GitHubHttpResponse(
    val statusCode: Int,
    val headers: Map<String, String> = emptyMap(),
    val body: String = "",
) {
    val isSuccessful: Boolean
        get() = statusCode in 200..299

    fun headerIgnoreCase(name: String): String? =
        headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
}

interface GitHubHttpTransport {
    suspend fun execute(request: GitHubHttpRequest): GitHubHttpResponse
}

/**
 * Shared GitHub API helpers guaranteeing exact parity with `src/sync.js`, `src/gitflash.js`,
 * and `src/repo-addons.js`.
 */
object GitHubApiSupport {

    fun encodeSegment(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")

    fun encodePath(path: String): String =
        path.split('/').joinToString("/") { encodeSegment(it) }

    fun repoBasePath(owner: String, repo: String): String =
        "/repos/${encodeSegment(owner)}/${encodeSegment(repo)}"

    /**
     * Exact Git object SHA-1 digest: `SHA-1("blob <byteLength>\0" + bytes)`.
     * Matches `GitFlash.gitSha` and `RepoAddons.blobSha`.
     */
    fun computeGitBlobSha1(bytes: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-1") // NOSONAR — Git blob object ID protocol mandates SHA-1 (not for security/passwords)
        md.update("blob ${bytes.size}\u0000".toByteArray(Charsets.UTF_8))
        md.update(bytes)
        return AlaisaiCryptoEngine.toHex(md.digest())
    }

    fun computeGitBlobSha1(utf8Text: String): String =
        computeGitBlobSha1(utf8Text.toByteArray(Charsets.UTF_8))

    fun computeSha256Hex(utf8Text: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        return AlaisaiCryptoEngine.toHex(md.digest(utf8Text.toByteArray(Charsets.UTF_8)))
    }

    /**
     * Executes an authenticated GitHub request with standard error translation (`401`, `403`, `429`).
     * Never logs or leaks the bearer token.
     */
    suspend fun callGitHub(
        transport: GitHubHttpTransport,
        token: String,
        path: String,
        method: String = "GET",
        body: String? = null,
        accept: String = "application/vnd.github+json",
    ): GitHubHttpResponse {
        if (token.isBlank()) {
            throw SyncException("locked", "رمز الوصول غير متاح")
        }
        val headers = buildMap {
            put("Accept", accept)
            put("Authorization", "Bearer $token")
            put("X-GitHub-Api-Version", SyncModuleContract.GITHUB_API_VERSION)
            if (body != null) {
                put("Content-Type", "application/json")
            }
        }
        val response = try {
            transport.execute(
                GitHubHttpRequest(
                    method = method,
                    path = path,
                    headers = headers,
                    body = body,
                ),
            )
        } catch (e: SyncException) {
            throw e
        } catch (_: Throwable) {
            throw SyncException("offline", "تعذّر الاتصال بـ GitHub (لا إنترنت أو الطلب محجوب)")
        }

        if (response.statusCode == 401) {
            throw SyncException("auth", "رمز الوصول غير صالح أو منتهي", 401)
        }
        if (response.statusCode == 403 || response.statusCode == 429) {
            val remaining = response.headerIgnoreCase("x-ratelimit-remaining")
            val rateLimited = remaining == "0" || response.statusCode == 429
            throw SyncException(
                code = if (rateLimited) "rate" else "forbidden",
                message = if (rateLimited) {
                    "تجاوزت حدّ الطلبات، حاول لاحقاً"
                } else {
                    "الرمز لا يملك صلاحية Contents: Read and write على هذا المستودع"
                },
                httpStatus = response.statusCode,
            )
        }
        return response
    }
}
