package io.github.bakil309275.alaisai.feature.sync.cloud

import io.github.bakil309275.alaisai.feature.sync.SyncException
import io.github.bakil309275.alaisai.feature.sync.work.SyncWorkPolicy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class MultiCloudHubTest {

    // -------------------------------------------------------------------------
    // CloudSecurityPolicy (davOk, HTTPS enforcement, key/ref sanitization)
    // -------------------------------------------------------------------------

    @Test
    fun davOk_acceptsHttpsAndLocalLanHttp_rejectsPublicAndSpoofedUrls() {
        assertTrue(CloudSecurityPolicy.isDavUrlAllowed("https://dav.example.com/remote.php/dav"))
        assertTrue(CloudSecurityPolicy.isDavUrlAllowed("http://localhost:8080"))
        assertTrue(CloudSecurityPolicy.isDavUrlAllowed("http://127.0.0.1:8080/dav"))
        assertTrue(CloudSecurityPolicy.isDavUrlAllowed("http://10.0.0.5:5005")) // NOSONAR — LAN policy test fixture
        assertTrue(CloudSecurityPolicy.isDavUrlAllowed("http://192.168.1.20:5005")) // NOSONAR — LAN policy test fixture
        assertTrue(CloudSecurityPolicy.isDavUrlAllowed("http://172.16.0.1:5005")) // NOSONAR — LAN policy test fixture
        assertTrue(CloudSecurityPolicy.isDavUrlAllowed("http://172.31.255.254:5005")) // NOSONAR — LAN policy test fixture
        assertTrue(CloudSecurityPolicy.isDavUrlAllowed("http://nas.local:5005"))

        assertFalse(CloudSecurityPolicy.isDavUrlAllowed("http://dav.example.com"))
        assertFalse(CloudSecurityPolicy.isDavUrlAllowed("http://172.15.0.1")) // NOSONAR — boundary rejection test fixture
        assertFalse(CloudSecurityPolicy.isDavUrlAllowed("http://172.32.0.1")) // NOSONAR — boundary rejection test fixture
        assertFalse(CloudSecurityPolicy.isDavUrlAllowed("http://127.999.0.1"))
        assertFalse(CloudSecurityPolicy.isDavUrlAllowed("https://nas.local@evil.com/dav"))
        assertFalse(CloudSecurityPolicy.isDavUrlAllowed("http://user:pass@localhost:8080"))
        assertFalse(CloudSecurityPolicy.isDavUrlAllowed("ftp://nas.local/share"))
        assertFalse(CloudSecurityPolicy.isDavUrlAllowed("javascript:alert(1)"))
        assertFalse(CloudSecurityPolicy.isDavUrlAllowed("file:///etc/passwd"))
        assertFalse(CloudSecurityPolicy.isDavUrlAllowed(""))
    }

    @Test
    fun entryRefAndKeyValidation_rejectsTraversalAndBadFormats() {
        assertTrue(CloudSecurityPolicy.isSafeEntryRef("backup-2026.json"))
        assertFalse(CloudSecurityPolicy.isSafeEntryRef("../secret.json"))
        assertFalse(CloudSecurityPolicy.isSafeEntryRef("dir/file.json"))
        assertFalse(CloudSecurityPolicy.isSafeEntryRef("dir\\file.json"))
        assertFalse(CloudSecurityPolicy.isSafeEntryRef("bad%2fref.json"))
        assertFalse(CloudSecurityPolicy.isSafeEntryRef(".."))
        assertFalse(CloudSecurityPolicy.isSafeEntryRef(""))

        assertTrue(CloudSecurityPolicy.isValidAlaisaiCloudKey("alc_1234abcd_xyz"))
        assertFalse(CloudSecurityPolicy.isValidAlaisaiCloudKey("alc_short"))
        assertFalse(CloudSecurityPolicy.isValidAlaisaiCloudKey("bad_1234567890"))

        assertTrue(CloudSecurityPolicy.isValidGoogleClientId("12345-abc.apps.googleusercontent.com"))
        assertFalse(CloudSecurityPolicy.isValidGoogleClientId("not-a-valid-client-id"))
    }

    // -------------------------------------------------------------------------
    // WebDavCloudProvider (MKCOL/PROPFIND/PUT/GET/DELETE/quota/XXE)
    // -------------------------------------------------------------------------

    @Test
    fun webDav_rejectsUnauthorizedHttpUrlOnConstruction() {
        val fakeTransport = RecordingTransport { CloudHttpResponse(200) }
        try {
            WebDavCloudProvider(
                config = WebDavConfig(
                    sourceId = "dav-bad",
                    sourceName = "Bad DAV",
                    serverUrl = "http://public.example.com/dav",
                    username = "u",
                ),
                password = "secret-password",
                transport = fakeTransport,
            )
            fail("Expected SyncException for non-local HTTP WebDAV URL")
        } catch (e: SyncException) {
            assertEquals("insecure_cloud_url", e.code)
            assertFalse(e.message.contains("secret-password"))
        }
        assertTrue(fakeTransport.requests.isEmpty())
    }

    @Test
    fun webDav_supportsCrudAndQuotaAndFiltersCollections() = runTest {
        val store = mutableMapOf<String, ByteArray>()
        val listXml = """
            <?xml version="1.0" encoding="utf-8"?>
            <d:multistatus xmlns:d="DAV:">
              <d:response>
                <d:href>/dav/AlaisaiPro/</d:href>
                <d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat>
              </d:response>
              <d:response>
                <d:href>/dav/AlaisaiPro/notes.txt</d:href>
                <d:propstat><d:prop>
                  <d:getcontentlength>11</d:getcontentlength>
                  <d:getcontenttype>text/plain</d:getcontenttype>
                  <d:getlastmodified>Mon, 14 Dec 2026 10:00:00 GMT</d:getlastmodified>
                </d:prop></d:propstat>
              </d:response>
              <d:response>
                <d:href>/dav/AlaisaiPro/..%2Fescape.txt</d:href>
                <d:propstat><d:prop><d:getcontentlength>5</d:getcontentlength></d:prop></d:propstat>
              </d:response>
            </d:multistatus>
        """.trimIndent()
        val quotaXml = """
            <?xml version="1.0" encoding="utf-8"?>
            <d:multistatus xmlns:d="DAV:">
              <d:response><d:propstat><d:prop>
                <d:quota-used-bytes>2048</d:quota-used-bytes>
                <d:quota-available-bytes>8192</d:quota-available-bytes>
              </d:prop></d:propstat></d:response>
            </d:multistatus>
        """.trimIndent()

        val transport = RecordingTransport { req ->
            assertTrue(req.headers["Authorization"].orEmpty().startsWith("Basic "))
            when (req.method) {
                "MKCOL" -> CloudHttpResponse(201)
                "PROPFIND" -> {
                    val depth = req.headers["Depth"]
                    CloudHttpResponse(207, body = (if (depth == "0") quotaXml else listXml).toByteArray(Charsets.UTF_8))
                }
                "PUT" -> {
                    val key = req.url.substringAfterLast('/')
                    store[key] = req.body ?: ByteArray(0)
                    CloudHttpResponse(201)
                }
                "GET" -> {
                    val key = req.url.substringAfterLast('/')
                    val data = store[key] ?: return@RecordingTransport CloudHttpResponse(404)
                    CloudHttpResponse(200, body = data)
                }
                "DELETE" -> {
                    val key = req.url.substringAfterLast('/')
                    store.remove(key)
                    CloudHttpResponse(204)
                }
                else -> CloudHttpResponse(405)
            }
        }

        val provider = WebDavCloudProvider(
            config = WebDavConfig(
                sourceId = "dav-local",
                sourceName = "Home NAS",
                serverUrl = "http://192.168.1.20:5005/dav", // NOSONAR — local test mock URL
                username = "owner",
            ),
            password = "super-secret-dav-password",
            transport = transport,
        )

        val listed = provider.list()
        assertEquals(1, listed.size)
        assertEquals("notes.txt", listed.first().name)
        assertEquals(11L, listed.first().sizeBytes)

        val putPayload = "hello-nas".toByteArray(Charsets.UTF_8)
        val putRes = provider.put("backup.bin", putPayload, "application/octet-stream")
        assertEquals("backup.bin", putRes.ref)
        assertArrayEquals(putPayload, provider.get("backup.bin"))

        val q = provider.quota()
        assertNotNull(q)
        assertEquals(2048L, q!!.usedBytes)
        assertEquals(10240L, q.totalBytes)

        provider.delete("backup.bin")
        assertFalse(store.containsKey("backup.bin"))
        assertTrue(transport.requests.any { it.method == "MKCOL" })

        try {
            provider.get("../secret.txt")
            fail("Expected invalid_ref on path traversal")
        } catch (e: SyncException) {
            assertEquals("invalid_ref", e.code)
        }
    }

    @Test
    fun webDav_rejectsXxeDoctypeInPropfindResponse() = runTest {
        val evilXml = """<!DOCTYPE foo [ <!ENTITY xxe SYSTEM "file:///etc/passwd"> ]><d:multistatus xmlns:d="DAV:"/>"""
        val transport = RecordingTransport { req ->
            when (req.method) {
                "MKCOL" -> CloudHttpResponse(201)
                "PROPFIND" -> CloudHttpResponse(207, body = evilXml.toByteArray(Charsets.UTF_8))
                else -> CloudHttpResponse(404)
            }
        }
        val provider = WebDavCloudProvider(
            config = WebDavConfig("dav-xxe", "DAV", "https://dav.example.com", "u"),
            password = "pw",
            transport = transport,
        )
        try {
            provider.list()
            fail("Expected unsafe_xml on DOCTYPE/ENTITY payload")
        } catch (e: SyncException) {
            assertEquals("unsafe_xml", e.code)
        }
    }

    // -------------------------------------------------------------------------
    // AlaisaiCloudProvider (alc_, encrypted v2 round-trip, HTTP error mapping)
    // -------------------------------------------------------------------------

    @Test
    fun alaisaiCloud_rejectsInvalidKeyAndInsecureUrl() {
        val transport = RecordingTransport { CloudHttpResponse(200) }
        try {
            AlaisaiCloudProvider(
                sourceId = "ac-1",
                apiKey = "not_an_alc_key",
                transport = transport,
            )
            fail("Expected invalid_acloud_key")
        } catch (e: SyncException) {
            assertEquals("invalid_acloud_key", e.code)
        }

        try {
            AlaisaiCloudProvider(
                sourceId = "ac-2",
                baseUrl = "http://alaisai-cloud.example.com/api",
                apiKey = "alc_validkey_12345",
                transport = transport,
            )
            fail("Expected insecure_cloud_url")
        } catch (e: SyncException) {
            assertEquals("insecure_cloud_url", e.code)
        }
    }

    @Test
    fun alaisaiCloud_encryptedRoundTripAndQuotaAndErrorMapping() = runTest {
        val remoteStore = mutableMapOf<String, ByteArray>()
        val apiKey = "alc_test_secret_987654"
        var forcedStatus: Int? = null

        val transport = RecordingTransport { req ->
            assertEquals("Bearer $apiKey", req.headers["Authorization"])
            forcedStatus?.let { return@RecordingTransport CloudHttpResponse(it) }
            when {
                req.method == "GET" && req.url.endsWith("/sync") -> {
                    val jsonBody = """
                        {
                          "files": [
                            {"key": "vault.enc", "size": 42, "updatedAt": "2026-12-14T10:00:00Z"}
                          ],
                          "usage": {"usedBytes": 42, "quotaBytes": 1000}
                        }
                    """.trimIndent()
                    CloudHttpResponse(200, body = jsonBody.toByteArray(Charsets.UTF_8))
                }
                req.method == "PUT" && "/sync/" in req.url -> {
                    val key = req.url.substringAfter("/sync/")
                    remoteStore[key] = req.body ?: ByteArray(0)
                    CloudHttpResponse(200)
                }
                req.method == "GET" && "/sync/" in req.url -> {
                    val key = req.url.substringAfter("/sync/")
                    val data = remoteStore[key] ?: return@RecordingTransport CloudHttpResponse(404)
                    CloudHttpResponse(200, body = data)
                }
                req.method == "DELETE" && "/sync/" in req.url -> {
                    val key = req.url.substringAfter("/sync/")
                    remoteStore.remove(key)
                    CloudHttpResponse(200)
                }
                else -> CloudHttpResponse(404)
            }
        }

        val provider = AlaisaiCloudProvider(
            sourceId = "ac-main",
            apiKey = apiKey,
            transport = transport,
        )

        val secretPlaintext = "TOP_SECRET_NOTES_العيسائي"
        val putRes = provider.putEncrypted(
            name = "vault.enc",
            plaintext = secretPlaintext,
            passphrase = "StrongPassphrase!2026",
            iterations = 1000,
        )
        assertEquals("vault.enc", putRes.ref)
        val rawStored = remoteStore["vault.enc"]!!.toString(Charsets.UTF_8)
        assertFalse("Remote payload must not contain plaintext", rawStored.contains(secretPlaintext))
        assertTrue(rawStored.contains("\"format\":\"alaisai-backup\""))

        val decrypted = provider.getDecrypted("vault.enc", "StrongPassphrase!2026")
        assertEquals(secretPlaintext, decrypted)

        val listed = provider.list()
        assertEquals(1, listed.size)
        assertEquals("vault.enc", listed.first().ref)

        val quota = provider.quota()
        assertNotNull(quota)
        assertEquals(42L, quota!!.usedBytes)
        assertEquals(1000L, quota.totalBytes)

        // Verify error mapping never leaks apiKey
        forcedStatus = 401
        try {
            provider.list()
            fail("Expected auth exception on 401")
        } catch (e: SyncException) {
            assertEquals("auth", e.code)
            assertFalse(e.message.contains(apiKey))
        }

        forcedStatus = 413
        try {
            provider.put("big.bin", byteArrayOf(1, 2, 3))
            fail("Expected quota_exceeded on 413")
        } catch (e: SyncException) {
            assertEquals("quota_exceeded", e.code)
            assertFalse(e.message.contains(apiKey))
        }

        forcedStatus = 429
        try {
            provider.list()
            fail("Expected rate exception on 429")
        } catch (e: SyncException) {
            assertEquals("rate", e.code)
            assertFalse(e.message.contains(apiKey))
        }
    }

    // -------------------------------------------------------------------------
    // GoogleDriveCloudProvider (drive.file scope, CRUD, 401 invalidation)
    // -------------------------------------------------------------------------

    @Test
    fun googleDrive_rejectsInvalidClientId() {
        val providerTokens = FakeDriveTokenProvider("tok")
        try {
            GoogleDriveCloudProvider(
                sourceId = "gd-bad",
                clientId = "bad-client-id",
                tokenProvider = providerTokens,
                transport = RecordingTransport { CloudHttpResponse(200) },
            )
            fail("Expected invalid_gdrive_client_id")
        } catch (e: SyncException) {
            assertEquals("invalid_gdrive_client_id", e.code)
        }
    }

    @Test
    fun googleDrive_enforcesDriveFileScopeAndSupportsCrudAnd401Invalidation() = runTest {
        val tokens = FakeDriveTokenProvider("drive-token-1")
        var return401 = false
        var lastUploadBody = ""

        val transport = RecordingTransport { req ->
            assertEquals("Bearer drive-token-1", req.headers["Authorization"])
            if (return401) return@RecordingTransport CloudHttpResponse(401)
            when {
                req.method == "GET" && ("mimeType%3D" in req.url || "mimeType=" in req.url) -> {
                    CloudHttpResponse(200, body = """{"files":[]}""".toByteArray(Charsets.UTF_8))
                }
                req.method == "POST" && req.url.endsWith("/files?fields=id") -> {
                    CloudHttpResponse(200, body = """{"id":"folder_1234"}""".toByteArray(Charsets.UTF_8))
                }
                req.method == "GET" && "parents" in req.url -> {
                    CloudHttpResponse(
                        200,
                        body = """{"files":[{"id":"file_5678","name":"doc.txt","size":"5","mimeType":"text/plain"}]}"""
                            .toByteArray(Charsets.UTF_8),
                    )
                }
                req.method == "POST" && "uploadType=multipart" in req.url -> {
                    lastUploadBody = (req.body ?: ByteArray(0)).toString(Charsets.UTF_8)
                    CloudHttpResponse(200, body = """{"id":"file_9999","size":"5"}""".toByteArray(Charsets.UTF_8))
                }
                req.method == "GET" && "alt=media" in req.url -> {
                    CloudHttpResponse(200, body = "hello".toByteArray(Charsets.UTF_8))
                }
                req.method == "DELETE" -> CloudHttpResponse(204)
                req.method == "GET" && "/about?" in req.url -> {
                    CloudHttpResponse(
                        200,
                        body = """{"storageQuota":{"usage":"500","limit":"15000"}}""".toByteArray(Charsets.UTF_8),
                    )
                }
                else -> CloudHttpResponse(404)
            }
        }

        val provider = GoogleDriveCloudProvider(
            sourceId = "gd-main",
            clientId = "123456.apps.googleusercontent.com",
            tokenProvider = tokens,
            transport = transport,
        )

        val items = provider.list()
        assertEquals(1, items.size)
        assertEquals("file_5678", items.first().ref)
        assertEquals(GoogleDriveCloudProvider.DRIVE_FILE_SCOPE, tokens.lastRequestedScope)

        val uploaded = provider.put("doc.txt", "hello".toByteArray(Charsets.UTF_8), "text/plain")
        assertEquals("file_9999", uploaded.ref)
        assertTrue(lastUploadBody.contains("folder_1234"))
        assertTrue(lastUploadBody.contains("hello"))

        assertArrayEquals("hello".toByteArray(Charsets.UTF_8), provider.get("file_5678"))
        provider.delete("file_5678")

        val quota = provider.quota()
        assertNotNull(quota)
        assertEquals(500L, quota!!.usedBytes)
        assertEquals(15000L, quota.totalBytes)

        try {
            provider.get("../escape")
            fail("Expected invalid_ref for invalid Drive ID")
        } catch (e: SyncException) {
            assertEquals("invalid_ref", e.code)
        }

        return401 = true
        try {
            provider.list()
            fail("Expected auth exception on 401")
        } catch (e: SyncException) {
            assertEquals("auth", e.code)
        }
        assertEquals(1, tokens.invalidatedCount)
    }

    // -------------------------------------------------------------------------
    // SafFolderCloudProvider (local device folder + path traversal defense)
    // -------------------------------------------------------------------------

    @Test
    fun safFolder_supportsCrudAndBlocksTraversalRefs() = runTest {
        val fakeFs = InMemorySafFileSystem()
        fakeFs.extraListedEntries.add(SafFileEntry("../evil.txt", 10L, "text/plain", 1L))

        val provider = SafFolderCloudProvider(
            sourceId = "saf-local",
            fileSystem = fakeFs,
        )

        val payload = "saf-data".toByteArray(Charsets.UTF_8)
        val putRes = provider.put("note.txt", payload, "text/plain")
        assertEquals("note.txt", putRes.ref)
        assertArrayEquals(payload, provider.get("note.txt"))

        val listed = provider.list()
        assertEquals(1, listed.size)
        assertEquals("note.txt", listed.first().name)

        provider.delete("note.txt")
        assertTrue(provider.list().isEmpty())

        try {
            provider.get("../evil.txt")
            fail("Expected invalid_ref on traversal")
        } catch (e: SyncException) {
            assertEquals("invalid_ref", e.code)
        }
        try {
            provider.delete("sub/file.txt")
            fail("Expected invalid_ref on nested path")
        } catch (e: SyncException) {
            assertEquals("invalid_ref", e.code)
        }
    }

    // -------------------------------------------------------------------------
    // MultiCloudHub (fault isolation, quota fallback, totals)
    // -------------------------------------------------------------------------

    @Test
    fun multiCloudHub_isolatesFailuresAndFallsBackOnQuotaExceeded() = runTest {
        val hub = MultiCloudHub()
        val failingProvider = StubCloudProvider(
            sourceId = "a_failing",
            sourceName = "Broken Cloud",
            type = CloudProviderType.WEBDAV,
            listError = SyncException("offline", "unreachable"),
            putError = SyncException("quota_exceeded", "full"),
            quotaValue = CloudQuota(1000L, 1000L),
        )
        val healthyProvider = StubCloudProvider(
            sourceId = "b_healthy",
            sourceName = "Healthy Cloud",
            type = CloudProviderType.ACLOUD,
            items = listOf(
                CloudStorageItem("b_healthy", "Healthy Cloud", "f1", "f1", 256L, modifiedAtMs = 500L),
            ),
            quotaValue = CloudQuota(256L, 2048L),
        )
        val unknownQuotaSaf = StubCloudProvider(
            sourceId = "c_saf",
            sourceName = "Phone Folder",
            type = CloudProviderType.SAF_FOLDER,
            quotaValue = null,
        )
        val linkOnly = StubCloudProvider(
            sourceId = "d_link",
            sourceName = "Links",
            type = CloudProviderType.LINK,
            quotaValue = CloudQuota(9999L, 9999L),
        )

        hub.registerProvider(failingProvider)
        hub.registerProvider(healthyProvider)
        hub.registerProvider(unknownQuotaSaf)
        hub.registerProvider(linkOnly)

        val listAll = hub.listAll()
        assertEquals(1, listAll.files.size)
        assertEquals("f1", listAll.files.first().ref)
        assertEquals(1, listAll.errors.size)
        assertEquals("a_failing", listAll.errors.first().sourceId)

        val putResult = hub.put("backup.enc", byteArrayOf(1, 2, 3))
        assertEquals("b_healthy", putResult.sourceId)

        val totals = hub.totals()
        assertEquals(1256L, totals.usedBytes)
        assertEquals(3048L, totals.totalKnownBytes)
        assertEquals(1, totals.unknownQuotaCount)
        assertEquals(4, totals.sourceCount)
    }

    // -------------------------------------------------------------------------
    // SyncWorkPolicy (WorkManager constraints & bounded retries)
    // -------------------------------------------------------------------------

    @Test
    fun syncWorkPolicy_clampsPeriodicIntervalAndRetriesOnlyTransientErrors() {
        assertEquals(15L, SyncWorkPolicy.normalizeIntervalMinutes(5L))
        assertEquals(15L, SyncWorkPolicy.normalizeIntervalMinutes(0L))
        assertEquals(120L, SyncWorkPolicy.normalizeIntervalMinutes(120L))

        assertTrue(SyncWorkPolicy.shouldRetry("offline", 0))
        assertTrue(SyncWorkPolicy.shouldRetry("rate", 2))
        assertTrue(SyncWorkPolicy.shouldRetry("http", 1))
        assertFalse(SyncWorkPolicy.shouldRetry("offline", SyncWorkPolicy.MAX_RETRY_ATTEMPTS))
        assertFalse(SyncWorkPolicy.shouldRetry("auth", 0))
        assertFalse(SyncWorkPolicy.shouldRetry("invalid_acloud_key", 0))
        assertFalse(SyncWorkPolicy.shouldRetry("insecure_cloud_url", 0))
    }

    // -------------------------------------------------------------------------
    // Deterministic Fakes
    // -------------------------------------------------------------------------

    private class RecordingTransport(
        private val handler: (CloudHttpRequest) -> CloudHttpResponse,
    ) : CloudHttpTransport {
        val requests = mutableListOf<CloudHttpRequest>()
        override suspend fun execute(request: CloudHttpRequest): CloudHttpResponse {
            requests.add(request)
            return handler(request)
        }
    }

    private class FakeDriveTokenProvider(private val token: String) : GoogleDriveTokenProvider {
        var lastRequestedScope: String? = null
        var invalidatedCount: Int = 0

        override suspend fun getAccessToken(clientId: String, scope: String, interactive: Boolean): String {
            lastRequestedScope = scope
            return token
        }

        override suspend fun invalidateToken(clientId: String) {
            invalidatedCount++
        }
    }

    private class InMemorySafFileSystem : SafFileSystem {
        private val files = mutableMapOf<String, ByteArray>()
        val extraListedEntries = mutableListOf<SafFileEntry>()

        override suspend fun listFiles(): List<SafFileEntry> =
            files.map { (name, bytes) -> SafFileEntry(name, bytes.size.toLong(), "text/plain", 10L) } +
                extraListedEntries

        override suspend fun writeFile(safeName: String, bytes: ByteArray, contentType: String) {
            files[safeName] = bytes.copyOf()
        }

        override suspend fun readFile(safeName: String): ByteArray =
            files[safeName]?.copyOf() ?: throw SyncException("not_found", "missing")

        override suspend fun deleteFile(safeName: String) {
            files.remove(safeName)
        }
    }

    private class StubCloudProvider(
        override val sourceId: String,
        override val sourceName: String,
        override val type: CloudProviderType,
        private val items: List<CloudStorageItem> = emptyList(),
        private val listError: SyncException? = null,
        private val putError: SyncException? = null,
        private val quotaValue: CloudQuota? = null,
    ) : CloudStorageProvider {
        override suspend fun list(): List<CloudStorageItem> {
            listError?.let { throw it }
            return items
        }

        override suspend fun put(name: String, bytes: ByteArray, contentType: String): CloudPutResult {
            putError?.let { throw it }
            return CloudPutResult(sourceId = sourceId, ref = name, sizeBytes = bytes.size.toLong())
        }

        override suspend fun get(ref: String): ByteArray = ByteArray(0)
        override suspend fun delete(ref: String) = Unit
        override suspend fun quota(): CloudQuota? = quotaValue
    }
}
