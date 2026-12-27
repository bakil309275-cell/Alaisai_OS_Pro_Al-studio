package io.github.bakil309275.alaisai.core.network

import io.github.bakil309275.alaisai.core.network.interceptor.RelayFailoverInterceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Real [MockWebServer] failover contract tests for [RelayFailoverInterceptor] (CI Suite #24).
 *
 * Covers `e2e15.py`, `e2e30.py`, and `e2e38.py`:
 * - GET fails over from 5xx primary to healthy fallback relay.
 * - GET fails over from unreachable (closed) primary to healthy fallback relay.
 * - GET does NOT fail over on client errors (401/404).
 * - POST is NEVER retried on fallback relay (protects against duplicate writes).
 * - Unknown hosts bypass failover untouched.
 */
class RelayFailoverMockWebServerTest {

    private lateinit var primary: MockWebServer
    private lateinit var fallback: MockWebServer
    private lateinit var client: OkHttpClient

    @Before
    fun setUp() {
        primary = MockWebServer()
        fallback = MockWebServer()
        primary.start()
        fallback.start()

        val interceptor = RelayFailoverInterceptor {
            listOf(primary.url("/").toString(), fallback.url("/").toString())
        }
        client = OkHttpClient.Builder()
            .connectTimeout(1, TimeUnit.SECONDS)
            .readTimeout(2, TimeUnit.SECONDS)
            .addInterceptor(interceptor)
            .build()
    }

    @After
    fun tearDown() {
        runCatching { primary.shutdown() }
        runCatching { fallback.shutdown() }
    }

    @Test
    fun get_failsOverToFallbackOnHttp500() {
        primary.enqueue(MockResponse().setResponseCode(502).setBody("bad gateway"))
        fallback.enqueue(MockResponse().setResponseCode(200).setBody("""{"ok":true,"via":"fallback"}"""))

        val req = Request.Builder().url(primary.url("/v1/health")).get().build()
        client.newCall(req).execute().use { res ->
            assertEquals(200, res.code)
            assertTrue(res.body?.string().orEmpty().contains("fallback"))
        }
        assertEquals(1, primary.requestCount)
        assertEquals(1, fallback.requestCount)
        assertEquals("/v1/health", fallback.takeRequest().path)
    }

    @Test
    fun get_failsOverToFallbackOnPrimaryNetworkFailure() {
        primary.shutdown()
        fallback.enqueue(MockResponse().setResponseCode(200).setBody("""{"ok":true}"""))

        val req = Request.Builder().url(primary.url("/v1/channel")).get().build()
        client.newCall(req).execute().use { res ->
            assertEquals(200, res.code)
            assertEquals("""{"ok":true}""", res.body?.string())
        }
        assertEquals(1, fallback.requestCount)
        assertEquals("/v1/channel", fallback.takeRequest().path)
    }

    @Test
    fun get_doesNotFailOverOnClient4xxErrors() {
        listOf(401, 404).forEach { code ->
            primary.enqueue(MockResponse().setResponseCode(code).setBody("""{"error":"c_$code"}"""))
            val req = Request.Builder().url(primary.url("/v1/me")).get().build()
            client.newCall(req).execute().use { res ->
                assertEquals(code, res.code)
            }
        }
        assertEquals(0, fallback.requestCount)
    }

    @Test
    fun post_neverRetriesOnFallbackAfterHttp500() {
        primary.enqueue(MockResponse().setResponseCode(500).setBody("""{"error":"server_err"}"""))
        fallback.enqueue(MockResponse().setResponseCode(200).setBody("""{"ok":true}"""))

        val req = Request.Builder()
            .url(primary.url("/v1/posts"))
            .post("""{"text":"hello"}""".toRequestBody())
            .build()
        client.newCall(req).execute().use { res ->
            assertEquals(500, res.code)
        }
        assertEquals(1, primary.requestCount)
        assertEquals(0, fallback.requestCount)
    }

    @Test
    fun get_allRelaysDown_returnsLastServer5xxOrThrowsIOException() {
        primary.enqueue(MockResponse().setResponseCode(503))
        fallback.enqueue(MockResponse().setResponseCode(504))
        val req = Request.Builder().url(primary.url("/v1/health")).get().build()
        client.newCall(req).execute().use { res ->
            assertEquals(504, res.code)
        }

        primary.shutdown()
        fallback.shutdown()
        try {
            client.newCall(Request.Builder().url(primary.url("/v1/health")).get().build()).execute().close()
            fail("Expected IOException when every relay is unreachable")
        } catch (_: IOException) {
            // Expected failure when all relays are down.
        }
    }

    @Test
    fun get_sameHostDifferentPort_preservesPathAndQueryOnFailover() {
        primary.enqueue(MockResponse().setResponseCode(500))
        fallback.enqueue(MockResponse().setResponseCode(200).setBody("""{"ok":true}"""))

        val req = Request.Builder()
            .url(primary.url("/v1/posts?scope=official&before=42"))
            .get()
            .build()
        client.newCall(req).execute().use { res ->
            assertEquals(200, res.code)
        }
        assertEquals(1, primary.requestCount)
        assertEquals(1, fallback.requestCount)
        assertEquals("/v1/posts?scope=official&before=42", fallback.takeRequest().path)
    }
}
