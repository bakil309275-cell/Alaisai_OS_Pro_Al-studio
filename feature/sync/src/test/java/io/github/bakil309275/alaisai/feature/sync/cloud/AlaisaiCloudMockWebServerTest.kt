package io.github.bakil309275.alaisai.feature.sync.cloud

import io.github.bakil309275.alaisai.feature.sync.SyncException
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

/**
 * Real loopback [MockWebServer] contract tests for [AlaisaiCloudProvider] + [OkHttpCloudHttpTransport]
 * mirroring `tests/acloud_mock.mjs` and `e2e42.py` (CI Suite #25).
 */
class AlaisaiCloudMockWebServerTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun baseUrl(): String = server.url("/api").toString().trimEnd('/')

    private fun newProvider(
        apiKey: String = "alc_test_key_1234567890",
        readTimeoutSeconds: Long = 5L,
    ) = AlaisaiCloudProvider(
        sourceId = "acloud-mock",
        baseUrl = baseUrl(),
        apiKey = apiKey,
        transport = OkHttpCloudHttpTransport(
            connectTimeoutSeconds = 2L,
            readTimeoutSeconds = readTimeoutSeconds,
            writeTimeoutSeconds = 2L,
        ),
    )

    @Test
    fun rejectsMalformedApiKeyBeforeAnyNetworkCall() {
        try {
            newProvider(apiKey = "not_a_valid_key")
            fail("Expected invalid_acloud_key SyncException")
        } catch (e: SyncException) {
            assertEquals("invalid_acloud_key", e.code)
        }
        assertEquals(0, server.requestCount)
    }

    @Test
    fun checkAccount_list_andQuota_sendBearerAndDecodeCombinedEntries() = runTest {
        val key = "alc_secret_bearer_999999"
        val provider = newProvider(apiKey = key)

        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"ok":true,"id":"u1"}"""))
        assertTrue(provider.checkAccount().contains("u1"))
        val meReq = server.takeRequest()
        assertEquals("GET", meReq.method)
        assertEquals("/api/auth/me", meReq.path)
        assertEquals("Bearer $key", meReq.getHeader("Authorization"))

        val listBody = """
            {
              "items":[{"key":"alpha.bin","size":12,"updatedAt":"2026-12-20T10:00:00.000Z"}],
              "files":[{"key":"beta.json","size":34,"updated":"2026-12-21T11:00:00Z"}],
              "objects":[{"key":"alpha.bin","size":12}],
              "usage":{"usedBytes":46,"quotaBytes":1048576}
            }
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setBody(listBody))
        server.enqueue(MockResponse().setResponseCode(200).setBody(listBody))

        val items = provider.list()
        assertEquals(2, items.size)
        assertEquals(listOf("alpha.bin", "beta.json"), items.map { it.ref })

        val quota = provider.quota()
        assertNotNull(quota)
        assertEquals(46L, quota!!.usedBytes)
        assertEquals(1048576L, quota.totalBytes)
    }

    @Test
    fun putEncrypted_andGetDecrypted_neverSendPlaintextOverWire() = runTest {
        val provider = newProvider()
        val plaintext = """{"secret":"بيانات سرية لا يجب أن تظهر على الخادم"}"""
        val passphrase = "strong-test-passphrase-2026"

        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"ok":true}"""))
        val putResult = provider.putEncrypted(
            name = "backup.json",
            plaintext = plaintext,
            passphrase = passphrase,
            iterations = 1_000,
        )
        assertEquals("backup.json", putResult.ref)

        val putReq = server.takeRequest()
        assertEquals("PUT", putReq.method)
        assertEquals("/api/sync/backup.json", putReq.path)
        val wireBody = putReq.body.readUtf8()
        assertTrue(wireBody.contains("\"format\":\"alaisai-backup\""))
        assertFalse(wireBody.contains("بيانات سرية"))

        server.enqueue(MockResponse().setResponseCode(200).setBody(wireBody))
        assertEquals(plaintext, provider.getDecrypted("backup.json", passphrase))

        server.enqueue(MockResponse().setResponseCode(200).setBody(wireBody))
        try {
            provider.getDecrypted("backup.json", "wrong-passphrase")
            fail("Expected pass SyncException on wrong passphrase")
        } catch (e: SyncException) {
            assertEquals("pass", e.code)
        }
    }

    @Test
    fun maps401_413_429_timeout_andIdempotentDelete404WithoutLeakingKey() = runTest {
        val key = "alc_ultra_secret_key_777"
        val provider = newProvider(apiKey = key)

        server.enqueue(MockResponse().setResponseCode(401))
        try {
            provider.checkAccount()
            fail("Expected auth")
        } catch (e: SyncException) {
            assertEquals("auth", e.code)
            assertEquals(401, e.httpStatus)
            assertFalse(e.message.contains(key))
        }

        server.enqueue(MockResponse().setResponseCode(413))
        try {
            provider.put("big.bin", ByteArray(4))
            fail("Expected quota_exceeded")
        } catch (e: SyncException) {
            assertEquals("quota_exceeded", e.code)
            assertEquals(413, e.httpStatus)
        }

        server.enqueue(MockResponse().setResponseCode(429))
        try {
            provider.list()
            fail("Expected rate")
        } catch (e: SyncException) {
            assertEquals("rate", e.code)
            assertEquals(429, e.httpStatus)
        }

        // Delete on 404 is idempotent
        server.enqueue(MockResponse().setResponseCode(404))
        provider.delete("missing.bin")

        // Read timeout maps cleanly
        server.enqueue(MockResponse().setResponseCode(200).setHeadersDelay(1800, TimeUnit.MILLISECONDS))
        try {
            newProvider(apiKey = key, readTimeoutSeconds = 1L).checkAccount()
            fail("Expected timeout")
        } catch (e: SyncException) {
            assertEquals("timeout", e.code)
        }
    }
}
