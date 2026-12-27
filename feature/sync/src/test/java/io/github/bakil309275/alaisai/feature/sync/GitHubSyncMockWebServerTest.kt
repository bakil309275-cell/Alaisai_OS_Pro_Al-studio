package io.github.bakil309275.alaisai.feature.sync

import io.github.bakil309275.alaisai.core.security.AlaisaiCryptoEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

/**
 * Real loopback [MockWebServer] contract tests for [EncryptedGitHubSyncEngine],
 * [GitFlashEngine], and [OkHttpGitHubHttpTransport] security guards,
 * mirroring `tests/gh_mock.py`, `e2e2.py`, and `e2e11.py` (CI Suite #26).
 *
 * Production [OkHttpGitHubHttpTransport] stays strictly locked to `https://api.github.com`;
 * loopback HTTP calls here execute through a test-local OkHttp [GitHubHttpTransport].
 */
class GitHubSyncMockWebServerTest {

    private lateinit var server: MockWebServer
    private lateinit var okHttp: OkHttpClient
    private val json = Json { ignoreUnknownKeys = true }
    private val testPat = "github_pat_mock_secret_1234567890"

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        okHttp = OkHttpClient.Builder()
            .connectTimeout(2, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .writeTimeout(3, TimeUnit.SECONDS)
            .followRedirects(false)
            .build()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun loopbackTransport(): GitHubHttpTransport = object : GitHubHttpTransport {
        override suspend fun execute(request: GitHubHttpRequest): GitHubHttpResponse =
            withContext(Dispatchers.IO) {
                val safePath = OkHttpGitHubHttpTransport.validateApiPath(request.path)
                val fullUrl = server.url(safePath.removePrefix("/"))
                val builder = Request.Builder().url(fullUrl)
                request.headers.forEach { (k, v) -> builder.header(k, v) }
                val body = request.body?.toRequestBody("application/json; charset=utf-8".toMediaType())
                when (request.method.uppercase()) {
                    "GET" -> builder.get()
                    "PUT" -> builder.put(body ?: ByteArray(0).toRequestBody("application/json".toMediaType()))
                    "POST" -> builder.post(body ?: ByteArray(0).toRequestBody("application/json".toMediaType()))
                    "PATCH" -> builder.patch(body ?: ByteArray(0).toRequestBody("application/json".toMediaType()))
                    "DELETE" -> if (body != null) builder.delete(body) else builder.delete()
                    else -> error("Unsupported method ${request.method}")
                }
                okHttp.newCall(builder.build()).execute().use { res ->
                    val headersMap = buildMap {
                        for (i in 0 until res.headers.size) {
                            put(res.headers.name(i), res.headers.value(i))
                        }
                    }
                    GitHubHttpResponse(
                        statusCode = res.code,
                        headers = headersMap,
                        body = res.body?.string().orEmpty(),
                    )
                }
            }
    }

    @Test
    fun okHttpTransportSecurityGuards_rejectForeignHostsHttpAndTraversal() {
        assertTrue(OkHttpGitHubHttpTransport.validateBaseUrl("https://api.github.com"))
        assertFalse(OkHttpGitHubHttpTransport.validateBaseUrl("http://api.github.com"))
        assertFalse(OkHttpGitHubHttpTransport.validateBaseUrl("https://evil.example.com"))
        assertFalse(OkHttpGitHubHttpTransport.validateBaseUrl("https://user@api.github.com"))
        assertFalse(OkHttpGitHubHttpTransport.isLockedGitHubUrl("https://api.github.com.evil.com/repos"))

        listOf("repos/a/b", "//evil.com/x", "/repos/a/../b", "/repos/a\\b", "/repos/a\nb").forEach { bad ->
            try {
                OkHttpGitHubHttpTransport.validateApiPath(bad)
                fail("Expected bad_path for $bad")
            } catch (e: SyncException) {
                assertEquals("bad_path", e.code)
            }
        }
    }

    @Test
    fun encryptedSync_pushPullRoundTripAndRateLimit_overMockWebServer() = runTest {
        var storedB64: String? = null
        var storedSha = "sha_gh_1"
        var simulateRateLimitStatus: Int? = null

        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                val pathOnly = path.substringBefore('?')
                if (request.getHeader("Authorization") != "Bearer $testPat") {
                    return MockResponse().setResponseCode(401).setBody("""{"message":"Bad credentials"}""")
                }
                simulateRateLimitStatus?.let { code ->
                    return MockResponse()
                        .setResponseCode(code)
                        .addHeader("X-RateLimit-Remaining", "0")
                        .setBody("""{"message":"API rate limit exceeded"}""")
                }
                return when {
                    request.method == "GET" && pathOnly == "/repos/bakil/private-sync" -> {
                        MockResponse().setResponseCode(200).setBody(
                            """{"full_name":"bakil/private-sync","private":true,"permissions":{"push":true}}""",
                        )
                    }
                    request.method == "GET" && pathOnly.contains("/contents/") -> {
                        val b64 = storedB64 ?: return MockResponse().setResponseCode(404)
                        MockResponse().setResponseCode(200).setBody(
                            """{"type":"file","sha":"$storedSha","encoding":"base64","content":"$b64"}""",
                        )
                    }
                    request.method == "PUT" && pathOnly.contains("/contents/") -> {
                        val obj = json.parseToJsonElement(request.body.readUtf8()).jsonObject
                        storedB64 = obj["content"]!!.jsonPrimitive.content
                        MockResponse().setResponseCode(201).setBody("""{"content":{"sha":"$storedSha"}}""")
                    }
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val engine = EncryptedGitHubSyncEngine(
            transport = loopbackTransport(),
            nowIsoProvider = { "2026-12-24T12:00:00.000Z" },
            nowMsProvider = { 1700000000L },
        )
        val cfg = GitHubSyncConfig(owner = "bakil", repo = "private-sync", branch = "main", path = "backup.json")
        val payload = """{"notes":["سر خاص جداً"]}"""

        val outcome = engine.push(
            config = cfg,
            token = testPat,
            passphrase = "gh-strong-passphrase",
            payloadJson = payload,
            iterations = 1_000,
        )
        assertTrue(outcome is SyncPushOutcome.Pushed)
        val pushed = outcome as SyncPushOutcome.Pushed

        // Wire content must be encrypted alaisai-cloud v1 (no plaintext)
        val rawDoc = AlaisaiCryptoEngine.decodeBase64(storedB64!!).toString(Charsets.UTF_8)
        assertTrue(rawDoc.contains("\"format\":\"alaisai-cloud\""))
        assertFalse(rawDoc.contains("سر خاص جداً"))

        val pulled = engine.fetchAndDecryptRemote(pushed.updatedConfig, testPat, "gh-strong-passphrase")
        assertEquals(payload, pulled.decryptedPayloadJson)

        // Wrong token returns auth error without leaking PAT
        val authErr = runCatching {
            engine.fetchAndDecryptRemote(pushed.updatedConfig, "bad_token_zzz", "gh-strong-passphrase")
        }.exceptionOrNull() as SyncException
        assertEquals("auth", authErr.code)
        assertEquals(401, authErr.httpStatus)
        assertFalse(authErr.message.contains("bad_token_zzz"))

        // Rate limit responses (429 and 403 with remaining=0) map cleanly to "rate"
        for (status in listOf(429, 403)) {
            simulateRateLimitStatus = status
            val rateErr = runCatching {
                engine.fetchAndDecryptRemote(pushed.updatedConfig, testPat, "gh-strong-passphrase")
            }.exceptionOrNull() as SyncException
            assertEquals("rate", rateErr.code)
            assertEquals(status, rateErr.httpStatus)
        }
    }

    @Test
    fun gitFlash_commitAtomic_sendsBlobsTreeCommitAndPatchesRefWithForceFalse() = runTest {
        var patchForceFlag: Boolean? = null
        val methodsSeen = mutableListOf<String>()

        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val p = request.path.orEmpty()
                methodsSeen.add("${request.method} ${p.substringBefore('?')}")
                return when {
                    request.method == "POST" && p.endsWith("/git/blobs") ->
                        MockResponse().setResponseCode(201).setBody("""{"sha":"blob_111"}""")
                    request.method == "GET" && p.contains("/git/ref/heads/") ->
                        MockResponse().setResponseCode(200).setBody("""{"object":{"sha":"commit_base"}}""")
                    request.method == "GET" && p.endsWith("/git/commits/commit_base") ->
                        MockResponse().setResponseCode(200).setBody("""{"sha":"commit_base","tree":{"sha":"tree_base"}}""")
                    request.method == "POST" && p.endsWith("/git/trees") ->
                        MockResponse().setResponseCode(201).setBody("""{"sha":"tree_new"}""")
                    request.method == "POST" && p.endsWith("/git/commits") ->
                        MockResponse().setResponseCode(201).setBody("""{"sha":"commit_new","tree":{"sha":"tree_new"}}""")
                    request.method == "PATCH" && p.contains("/git/refs/heads/") -> {
                        val bodyObj = json.parseToJsonElement(request.body.readUtf8()).jsonObject
                        patchForceFlag = bodyObj["force"]?.jsonPrimitive?.boolean
                        MockResponse().setResponseCode(200).setBody("""{"object":{"sha":"commit_new"}}""")
                    }
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val engine = GitFlashEngine(loopbackTransport())
        val ref = GitFlashRepoRef(owner = "bakil", repo = "alaisai-test", branch = "main")
        val contentB64 = AlaisaiCryptoEngine.encodeBase64("hello mock".toByteArray(Charsets.UTF_8))

        val res = engine.commitAtomic(
            ref = ref,
            token = testPat,
            entries = listOf(GitFlashCommitEntry(path = "docs/readme.txt", base64Content = contentB64)),
            message = "Batch 10 MockWebServer atomic commit",
        )
        assertTrue(res.committed)
        assertEquals("commit_new", res.commitSha)
        assertEquals(false, patchForceFlag)
        assertTrue(methodsSeen.any { it.startsWith("POST ") && it.endsWith("/git/blobs") })
        assertTrue(methodsSeen.any { it.startsWith("POST ") && it.endsWith("/git/trees") })
        assertTrue(methodsSeen.any { it.startsWith("POST ") && it.endsWith("/git/commits") })
        assertTrue(methodsSeen.any { it.startsWith("PATCH ") && it.contains("/git/refs/heads/") })
    }
}
