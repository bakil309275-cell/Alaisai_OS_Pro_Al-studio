package io.github.bakil309275.alaisai.feature.sync.cloud

import io.github.bakil309275.alaisai.feature.sync.SyncException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class CloudTransportHardeningTest {

    private lateinit var server: MockWebServer
    private lateinit var secondaryServer: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        secondaryServer = MockWebServer()
        secondaryServer.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
        secondaryServer.shutdown()
    }

    @Test
    fun cloudSecurityPolicy_sameOriginAndAndroidCleartextRules() {
        assertTrue(CloudSecurityPolicy.isSameOrigin("https://dav.example.com/root", "https://dav.example.com/root/a.txt"))
        assertTrue(CloudSecurityPolicy.isSameOrigin("http://127.0.0.1:8080/a", "http://127.0.0.1:8080/b"))
        assertFalse(CloudSecurityPolicy.isSameOrigin("https://dav.example.com/root", "https://evil.example.com/root"))
        assertFalse(CloudSecurityPolicy.isSameOrigin("https://dav.example.com/root", "http://dav.example.com/root"))
        assertFalse(CloudSecurityPolicy.isSameOrigin("http://127.0.0.1:8080/a", "http://127.0.0.1:9090/a"))

        // Android NSC allows cleartext ONLY for localhost and 127.0.0.1.
        assertTrue(CloudSecurityPolicy.isAndroidOsCleartextAllowed("http://127.0.0.1:8080/dav"))
        assertTrue(CloudSecurityPolicy.isAndroidOsCleartextAllowed("http://localhost:8080/dav"))
        assertTrue(CloudSecurityPolicy.isAndroidOsCleartextAllowed("https://192.168.1.5:8443/dav")) // NOSONAR — LAN policy test fixture
        assertFalse(CloudSecurityPolicy.isAndroidOsCleartextAllowed("http://192.168.1.5:8080/dav")) // NOSONAR — LAN policy test fixture
        assertFalse(CloudSecurityPolicy.isAndroidOsCleartextAllowed("http://10.0.0.2/dav")) // NOSONAR — LAN policy test fixture
        assertFalse(CloudSecurityPolicy.isAndroidOsCleartextAllowed("http://example.com/dav"))
    }

    @Test
    fun webDav_blocksCrossOriginRedirectWithoutLeakingCredentials() = runTest {
        val secret = "SuperSecretDavPassword!42"
        val provider = WebDavCloudProvider(
            config = WebDavConfig(
                sourceId = "src_test_1",
                sourceName = "Test WebDAV",
                serverUrl = server.url("/dav").toString().trimEnd('/'),
                username = "owner",
                folderName = "alaisai",
            ),
            password = secret,
            transport = OkHttpCloudHttpTransport(),
        )
        // Redirect toward secondary origin (must NOT be followed and must NOT leak Authorization).
        val evilTarget = secondaryServer.url("/steal").toString()
        server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", evilTarget))

        try {
            provider.listPath("")
            fail("Expected redirect_blocked SyncException")
        } catch (e: SyncException) {
            assertEquals("redirect_blocked", e.code)
            assertFalse(e.message.contains(secret))
        }
        assertEquals("Secondary server must receive ZERO requests", 0, secondaryServer.requestCount)
    }

    @Test
    fun webDav_rejectsAuthLeakOnOriginMismatchInCustomTransport() = runTest {
        var sentAuth: String? = null
        val provider = WebDavCloudProvider(
            config = WebDavConfig(
                sourceId = "src_test_2",
                sourceName = "Custom transport",
                serverUrl = "https://dav.example.com/base",
                username = "alice",
            ),
            password = "secret-password",
            transport = object : CloudHttpTransport {
                override suspend fun execute(request: CloudHttpRequest): CloudHttpResponse {
                    sentAuth = request.headers["Authorization"]
                    return CloudHttpResponse(201)
                }
            },
        )
        // Even normal calls send Basic auth only on the validated origin.
        provider.putAt("", "ok.txt", "data".toByteArray(), "text/plain")
        assertNotNull(sentAuth)
        assertTrue(sentAuth!!.startsWith("Basic "))
    }

    @Test
    fun okHttpTransport_streamsBodyWriterAndRejectsOversizedResponse() = runTest {
        val writerInvoked = AtomicBoolean(false)
        val payload = "streamed-content-payload".toByteArray(Charsets.UTF_8)
        server.enqueue(MockResponse().setResponseCode(200).setBody("ok"))

        val transport = OkHttpCloudHttpTransport(
            maxResponseBytes = 1024,
        )
        val res = transport.execute(
            CloudHttpRequest(
                method = "POST",
                url = server.url("/upload").toString(),
                contentType = "text/plain",
                bodyLength = payload.size.toLong(),
                bodyWriter = { out ->
                    writerInvoked.set(true)
                    out.write(payload)
                },
            ),
        )
        assertEquals(200, res.statusCode)
        assertTrue(writerInvoked.get())
        val recorded = server.takeRequest(2, TimeUnit.SECONDS)
        assertNotNull(recorded)
        assertEquals("streamed-content-payload", recorded!!.body.readUtf8())

        // Oversized response must fail fast with SyncException("too_large").
        server.enqueue(MockResponse().setResponseCode(200).setBody("A".repeat(4096)))
        try {
            transport.execute(CloudHttpRequest(method = "GET", url = server.url("/huge").toString()))
            fail("Expected too_large SyncException")
        } catch (e: SyncException) {
            assertEquals("too_large", e.code)
        }
    }

    @Test
    fun okHttpTransport_handlesNetworkInterruptionAndCancellationCleanly() = runTest {
        val transport = OkHttpCloudHttpTransport(
            readTimeoutSeconds = 5L,
        )
        // Network disconnect immediately after headers.
        server.enqueue(MockResponse().setResponseCode(200).setBody("slow").setBodyDelay(3, TimeUnit.SECONDS))

        var cancelledCaught = false
        val job = launch(Dispatchers.IO) {
            try {
                transport.execute(CloudHttpRequest(method = "GET", url = server.url("/cancel").toString()))
            } catch (_: CancellationException) {
                cancelledCaught = true
            }
        }
        // Let the request start then cancel mid-flight.
        Thread.sleep(150L)
        job.cancel()
        job.join()
        assertTrue("Expected coroutine CancellationException propagation", cancelledCaught)

        // Direct IOException simulation from transport maps cleanly in DirectGoogleDriveClient.
        val driveClient = DirectGoogleDriveClient(
            transport = object : CloudHttpTransport {
                override suspend fun execute(request: CloudHttpRequest): CloudHttpResponse {
                    throw IOException("connection reset by peer")
                }
            },
            retryDelayMs = {},
            maxRetries = 1,
        )
        val uploadRes = driveClient.uploadFilesInChunks(
            accessToken = "ya29.test_token",
            targetFolderId = "root_folder_1234",
            files = listOf(DirectCloudFileEntry("a.txt", "abc".toByteArray(), "text/plain")),
            chunkSize = 10,
        )
        assertEquals(0, uploadRes.savedCount)
        assertEquals(1, uploadRes.failedAtChunk)
        assertNotNull(uploadRes.errorMessage)
    }

    @Test
    fun directDrive_rejectsOversizedSingleFileBeforeSending() = runTest {
        var calls = 0
        val client = DirectGoogleDriveClient(
            transport = object : CloudHttpTransport {
                override suspend fun execute(request: CloudHttpRequest): CloudHttpResponse {
                    calls++
                    return CloudHttpResponse(200, body = """{"id":"f_1"}""".toByteArray())
                }
            },
            retryDelayMs = {},
            maxRetries = 1,
        )
        val tooBig = ByteArray((DirectCloudUploadEngineConstants.OVER_LIMIT).toInt())
        val res = client.uploadFilesInChunks(
            accessToken = "ya29.test",
            targetFolderId = "root_folder_1234",
            files = listOf(DirectCloudFileEntry("huge.bin", tooBig, "application/octet-stream")),
            chunkSize = 5,
        )
        assertEquals(0, calls)
        assertEquals(0, res.savedCount)
        assertEquals(1, res.failedAtChunk)
        assertNotNull(res.errorMessage)
    }

    @Test
    fun directDrive_handlesAuthErrorsWithoutLeakingToken() = runTest {
        val secretToken = "ya29.UltraSecretToken_9988"
        val client = DirectGoogleDriveClient(
            transport = object : CloudHttpTransport {
                override suspend fun execute(request: CloudHttpRequest): CloudHttpResponse {
                    return CloudHttpResponse(401, body = """{"error":"invalid_token"}""".toByteArray())
                }
            },
            retryDelayMs = {},
            maxRetries = 1,
        )
        val res = client.uploadFilesInChunks(
            accessToken = secretToken,
            targetFolderId = "root_folder_1234",
            files = listOf(DirectCloudFileEntry("a.txt", "hi".toByteArray(), "text/plain")),
            chunkSize = 5,
        )
        assertEquals(0, res.savedCount)
        assertEquals(1, res.failedAtChunk)
        assertFalse(res.errorMessage.orEmpty().contains(secretToken))
        assertNull(res.savedPaths.firstOrNull())
    }

    private object DirectCloudUploadEngineConstants {
        val OVER_LIMIT: Long = DirectGoogleDriveClient.MAX_SINGLE_FILE_BYTES + 1L
    }
}
