package io.github.bakil309275.alaisai.feature.sync.cloud

import io.github.bakil309275.alaisai.feature.sync.SyncException
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * End-to-end JVM integration tests for [WebDavCloudProvider] + [OkHttpCloudHttpTransport]
 * against a real loopback [MockWebServer] (CI Suite #23).
 *
 * Covers folder browsing (`PROPFIND` with directories + files), `MKCOL`, `PUT`, `GET`,
 * `MOVE` rename headers, `DELETE`, auth (401), forbidden (403), quota (507), 404,
 * read timeouts, XXE defense, and path traversal rejection.
 */
class WebDavMockWebServerTest {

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

    private fun baseDavUrl(): String = server.url("/dav").toString().trimEnd('/')

    private fun newProvider(
        password: String = "dav-test-password-123",
        readTimeoutSeconds: Long = 5L,
    ): WebDavCloudProvider = WebDavCloudProvider(
        config = WebDavConfig(
            sourceId = "dav-mock",
            sourceName = "Local Mock DAV",
            serverUrl = baseDavUrl(),
            username = "tester",
        ),
        password = password,
        transport = OkHttpCloudHttpTransport(
            connectTimeoutSeconds = 2L,
            readTimeoutSeconds = readTimeoutSeconds,
            writeTimeoutSeconds = 2L,
        ),
    )

    @Test
    fun subPathHelpers_normalizeAndRejectTraversal() {
        assertEquals("", CloudSecurityPolicy.normalizeSubPath(""))
        assertEquals("", CloudSecurityPolicy.normalizeSubPath("/"))
        assertEquals("docs/2026", CloudSecurityPolicy.normalizeSubPath("/docs/2026/"))
        assertEquals("docs", CloudSecurityPolicy.parentSubPath("docs/2026"))
        assertEquals("", CloudSecurityPolicy.parentSubPath("docs"))
        assertEquals("docs/note.txt", CloudSecurityPolicy.joinSubPath("docs", "note.txt"))

        listOf("../secret", "docs/../up", "a\\b", "dir/%2e%2e", ".").forEach { bad ->
            try {
                CloudSecurityPolicy.normalizeSubPath(bad)
                fail("Expected invalid_path for $bad")
            } catch (e: SyncException) {
                assertEquals("invalid_path", e.code)
            }
        }
    }

    @Test
    fun listPath_returnsFoldersFirst_skipsSelfAndTraversalEntries() = runTest {
        val rootXml = """
            <?xml version="1.0" encoding="utf-8"?>
            <d:multistatus xmlns:d="DAV:">
              <d:response>
                <d:href>/dav/AlaisaiPro/</d:href>
                <d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat>
              </d:response>
              <d:response>
                <d:href>/dav/AlaisaiPro/Backups/</d:href>
                <d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat>
              </d:response>
              <d:response>
                <d:href>/dav/AlaisaiPro/readme.txt</d:href>
                <d:propstat><d:prop>
                  <d:getcontentlength>42</d:getcontentlength>
                  <d:getcontenttype>text/plain</d:getcontenttype>
                </d:prop></d:propstat>
              </d:response>
              <d:response>
                <d:href>/dav/AlaisaiPro/..%2Fescape.txt</d:href>
                <d:propstat><d:prop><d:getcontentlength>9</d:getcontentlength></d:prop></d:propstat>
              </d:response>
            </d:multistatus>
        """.trimIndent()

        server.enqueue(MockResponse().setResponseCode(201)) // MKCOL
        server.enqueue(MockResponse().setResponseCode(207).setBody(rootXml)) // PROPFIND

        val items = newProvider().listPath("")
        assertEquals(2, items.size)
        assertTrue(items[0].isDirectory)
        assertEquals("Backups", items[0].name)
        assertEquals("Backups", items[0].relativePath)
        assertFalse(items[1].isDirectory)
        assertEquals("readme.txt", items[1].name)
        assertEquals(42L, items[1].sizeBytes)

        val mkcol = server.takeRequest()
        assertEquals("MKCOL", mkcol.method)
        assertTrue(mkcol.getHeader("Authorization").orEmpty().startsWith("Basic "))

        val propfind = server.takeRequest()
        assertEquals("PROPFIND", propfind.method)
        assertEquals("1", propfind.getHeader("Depth"))
    }

    @Test
    fun fullCrudLifecycle_mkdirPutGetMoveDeleteWorksEndToEnd() = runTest {
        val files = ConcurrentHashMap<String, ByteArray>()
        var lastMoveDest: String? = null
        var lastMoveOverwrite: String? = null

        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when (request.method) {
                    "MKCOL" -> MockResponse().setResponseCode(201)
                    "PUT" -> {
                        files[path] = request.body.readByteArray()
                        MockResponse().setResponseCode(201)
                    }
                    "GET" -> {
                        val data = files[path] ?: return MockResponse().setResponseCode(404)
                        MockResponse().setResponseCode(200).setBody(okio.Buffer().write(data))
                    }
                    "MOVE" -> {
                        lastMoveDest = request.getHeader("Destination")
                        lastMoveOverwrite = request.getHeader("Overwrite")
                        val moved = files.remove(path) ?: return MockResponse().setResponseCode(404)
                        val destPath = lastMoveDest.orEmpty().substringAfter("/dav").let { "/dav$it" }
                        files[destPath] = moved
                        MockResponse().setResponseCode(201)
                    }
                    "DELETE" -> {
                        val existed = files.remove(path) != null
                        MockResponse().setResponseCode(if (existed) 204 else 404)
                    }
                    else -> MockResponse().setResponseCode(405)
                }
            }
        }

        val provider = newProvider()
        val created = provider.createDirectory("", "Docs")
        assertTrue(created.isDirectory)
        assertEquals("Docs", created.relativePath)

        val payload = "Alaisai WebDAV OK".toByteArray(Charsets.UTF_8)
        val uploaded = provider.putAt("Docs", "hello.txt", payload, "text/plain")
        assertEquals("Docs/hello.txt", uploaded.ref)

        val downloaded = provider.getAt("Docs", "hello.txt")
        assertArrayEquals(payload, downloaded)

        provider.renameAt("Docs", "hello.txt", "renamed.txt")
        assertEquals("F", lastMoveOverwrite)
        assertTrue(lastMoveDest.orEmpty().endsWith("/dav/AlaisaiPro/Docs/renamed.txt"))

        val afterRename = provider.getAt("Docs", "renamed.txt")
        assertArrayEquals(payload, afterRename)

        provider.deleteAt("Docs", "renamed.txt")
        // Second delete on 404 must succeed idempotently
        provider.deleteAt("Docs", "renamed.txt")
    }

    @Test
    fun auth401_forbidden403_quota507_notFound404_mapCleanlyWithoutLeakingPassword() = runTest {
        val secret = "ultra_secret_dav_pass_999"
        val provider = newProvider(password = secret)

        server.enqueue(MockResponse().setResponseCode(401))
        try {
            provider.listPath("")
            fail("Expected auth SyncException")
        } catch (e: SyncException) {
            assertEquals("auth", e.code)
            assertEquals(401, e.httpStatus)
            assertFalse(e.message.contains(secret))
        }

        server.enqueue(MockResponse().setResponseCode(403))
        try {
            provider.listPath("")
            fail("Expected forbidden SyncException")
        } catch (e: SyncException) {
            assertEquals("forbidden", e.code)
            assertEquals(403, e.httpStatus)
        }

        server.enqueue(MockResponse().setResponseCode(201)) // MKCOL
        server.enqueue(MockResponse().setResponseCode(507)) // PUT quota exceeded
        try {
            provider.putAt("", "big.bin", ByteArray(4), "application/octet-stream")
            fail("Expected quota_exceeded SyncException")
        } catch (e: SyncException) {
            assertEquals("quota_exceeded", e.code)
            assertEquals(507, e.httpStatus)
        }

        server.enqueue(MockResponse().setResponseCode(404))
        try {
            provider.getAt("", "missing.bin")
            fail("Expected not_found SyncException")
        } catch (e: SyncException) {
            assertEquals("not_found", e.code)
            assertEquals(404, e.httpStatus)
        }
    }

    @Test
    fun xxePayload_isRejectedBeforeXmlParsing() = runTest {
        val xxeXml = """<!DOCTYPE foo [<!ENTITY xxe SYSTEM "file:///etc/passwd">]><d:multistatus xmlns:d="DAV:"/>"""
        server.enqueue(MockResponse().setResponseCode(201)) // MKCOL
        server.enqueue(MockResponse().setResponseCode(207).setBody(xxeXml))

        try {
            newProvider().listPath("")
            fail("Expected unsafe_xml SyncException")
        } catch (e: SyncException) {
            assertEquals("unsafe_xml", e.code)
        }
    }

    @Test
    fun readTimeout_mapsToTimeoutSyncException() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(201)
                .setHeadersDelay(1800, TimeUnit.MILLISECONDS),
        )
        try {
            newProvider(readTimeoutSeconds = 1L).listPath("")
            fail("Expected timeout SyncException")
        } catch (e: SyncException) {
            assertEquals("timeout", e.code)
        }
    }
}
