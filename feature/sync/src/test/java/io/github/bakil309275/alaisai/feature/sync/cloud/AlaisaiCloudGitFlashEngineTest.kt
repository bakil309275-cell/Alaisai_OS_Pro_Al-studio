package io.github.bakil309275.alaisai.feature.sync.cloud

import io.github.bakil309275.alaisai.feature.sync.SyncException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class AlaisaiCloudGitFlashEngineTest {

    private val validCfg = CloudGitFlashConfig(
        url = "https://cloud.example.com",
        key = "alc_1234567890abcdef",
        concurrency = 4,
    )

    private class FakeCloudTransport(
        private val handler: (CloudHttpRequest) -> CloudHttpResponse,
    ) : CloudHttpTransport {
        val requests = mutableListOf<CloudHttpRequest>()

        override suspend fun execute(request: CloudHttpRequest): CloudHttpResponse {
            synchronized(requests) { requests.add(request) }
            return handler(request)
        }
    }

    @Test
    fun validateCloudConfig_and_isValidCloudPath() {
        assertNull(AlaisaiCloudGitFlashEngine.validateCloudConfig(validCfg.url, validCfg.key))
        assertNotNull(AlaisaiCloudGitFlashEngine.validateCloudConfig("http://insecure.com", validCfg.key))
        assertNotNull(AlaisaiCloudGitFlashEngine.validateCloudConfig(validCfg.url, "bad_key"))
        assertNotNull(AlaisaiCloudGitFlashEngine.validateCloudConfig(validCfg.url, "alc_short"))

        assertTrue(AlaisaiCloudGitFlashEngine.isValidCloudPath("index.html"))
        assertTrue(AlaisaiCloudGitFlashEngine.isValidCloudPath("src/app/main.kt"))
        assertFalse(AlaisaiCloudGitFlashEngine.isValidCloudPath(""))
        assertFalse(AlaisaiCloudGitFlashEngine.isValidCloudPath("/leading.html"))
        assertFalse(AlaisaiCloudGitFlashEngine.isValidCloudPath("trailing/"))
        assertFalse(AlaisaiCloudGitFlashEngine.isValidCloudPath("a//b.txt"))
        assertFalse(AlaisaiCloudGitFlashEngine.isValidCloudPath("a/../b.txt"))
        assertFalse(AlaisaiCloudGitFlashEngine.isValidCloudPath(".git/config"))
    }

    @Test
    fun gitBlobSha1Hex_and_encodeBase64_matchCanonicalVectors() {
        // Known git hash-object vector: `printf "hello\n" | git hash-object --stdin`
        val sha = AlaisaiCloudGitFlashEngine.gitBlobSha1Hex("hello\n".toByteArray(Charsets.UTF_8))
        assertEquals("ce013625030ba8dba906f756967f9e9ca394464a", sha)
        // RFC-4648 Base64 test vectors
        assertEquals("", AlaisaiCloudGitFlashEngine.encodeBase64(ByteArray(0)))
        assertEquals("Zg==", AlaisaiCloudGitFlashEngine.encodeBase64("f".toByteArray(Charsets.UTF_8)))
        assertEquals("Zm8=", AlaisaiCloudGitFlashEngine.encodeBase64("fo".toByteArray(Charsets.UTF_8)))
        assertEquals("Zm9v", AlaisaiCloudGitFlashEngine.encodeBase64("foo".toByteArray(Charsets.UTF_8)))
        assertEquals("Zm9vYmFy", AlaisaiCloudGitFlashEngine.encodeBase64("foobar".toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun compareManifest_classifiesNewChangedSameAndExtra() {
        val sameBytes = "hello\n".toByteArray(Charsets.UTF_8)
        val sameSha = AlaisaiCloudGitFlashEngine.gitBlobSha1Hex(sameBytes)
        val remote = listOf(
            CloudManifestFile(path = "app/same.txt", sha = sameSha, sizeBytes = sameBytes.size.toLong()),
            CloudManifestFile(path = "app/changed.txt", sha = "0000000000000000000000000000000000000000", sizeBytes = 4L),
            CloudManifestFile(path = "app/extra.txt", sha = "1111111111111111111111111111111111111111", sizeBytes = 3L),
            CloudManifestFile(path = "other/keep.txt", sha = "2222222222222222222222222222222222222222", sizeBytes = 3L),
        )
        val local = listOf(
            CloudLocalFileEntry(path = "same.txt", bytes = sameBytes),
            CloudLocalFileEntry(path = "changed.txt", bytes = "updated".toByteArray(Charsets.UTF_8)),
            CloudLocalFileEntry(path = "new.txt", bytes = "brandnew".toByteArray(Charsets.UTF_8)),
        )
        val diff = AlaisaiCloudGitFlashEngine.compareManifest(local, remote, rootPrefix = "app")
        assertEquals(listOf("app/new.txt"), diff.newFiles.map { it.path })
        assertEquals(listOf("app/changed.txt"), diff.changedFiles.map { it.path })
        assertEquals(listOf("app/same.txt"), diff.sameFiles.map { it.path })
        assertEquals(listOf("app/extra.txt"), diff.extraFiles.map { it.path })
    }

    @Test
    fun checkAccount_list_create_and_filterProjects() = runBlocking {
        val transport = FakeCloudTransport { req ->
            when {
                req.url.endsWith("/api/auth/me") -> CloudHttpResponse(200, body = """{"user":{"email":"dev@alaisai.app","name":"Alaisai"}}""".toByteArray())
                req.method == "GET" && req.url.endsWith("/api/projects?limit=100") -> CloudHttpResponse(
                    200,
                    body = """{"projects":[{"id":"p1","name":"Alpha Site","slug":"alpha","status":"live"},{"id":"p2","name":"Beta App","slug":"beta","status":"draft"}]}""".toByteArray(),
                )
                req.method == "POST" && req.url.endsWith("/api/projects") -> CloudHttpResponse(
                    201,
                    body = """{"project":{"id":"p3","name":"Gamma","slug":"gamma","status":"draft"}}""".toByteArray(),
                )
                else -> CloudHttpResponse(404)
            }
        }
        val engine = AlaisaiCloudGitFlashEngine(transport, retryDelayMs = { _, _ -> 0L })
        val me = engine.checkAccount(validCfg)
        assertEquals("dev@alaisai.app", me.email)
        val list = engine.listProjects(validCfg)
        assertEquals(2, list.size)
        assertEquals(1, AlaisaiCloudGitFlashEngine.filterProjects(list, "beta").size)
        val created = engine.createProject(validCfg, "Gamma")
        assertEquals("p3", created.id)
        assertEquals("gamma", created.slug)
    }

    @Test
    fun uploadFilesParallel_retries503_and_respectsCancel() = runBlocking {
        val attempts = AtomicInteger(0)
        val transport = FakeCloudTransport { req ->
            if (req.url.endsWith("/api/projects/p1/upload-folder")) {
                val n = attempts.incrementAndGet()
                if (n == 1) CloudHttpResponse(503, body = """{"error":"busy"}""".toByteArray())
                else CloudHttpResponse(200, body = """{"count":1,"skipped":[]}""".toByteArray())
            } else CloudHttpResponse(404)
        }
        val engine = AlaisaiCloudGitFlashEngine(transport, retryDelayMs = { _, _ -> 0L })
        val progressHits = AtomicInteger(0)
        val res = engine.uploadFilesParallel(
            cfg = validCfg,
            projectId = "p1",
            files = listOf(
                CloudUploadFileEntry("index.html", AlaisaiCloudGitFlashEngine.encodeBase64("<h1>ok</h1>".toByteArray())),
                CloudUploadFileEntry("style.css", AlaisaiCloudGitFlashEngine.encodeBase64("body{}".toByteArray())),
            ),
            concurrency = 1,
            onProgress = { _, _ -> progressHits.incrementAndGet() },
        )
        assertFalse(res.cancelled)
        assertEquals(2, res.savedCount)
        assertTrue(res.skipped.isEmpty())
        assertEquals(2, progressHits.get())
        assertEquals(3, attempts.get())

        val cancelled = AtomicBoolean(true)
        val cancelledRes = engine.uploadFilesParallel(
            cfg = validCfg,
            projectId = "p1",
            files = listOf(CloudUploadFileEntry("a.txt", "")),
            isCancelled = cancelled,
        )
        assertTrue(cancelledRes.cancelled)
        assertEquals(0, cancelledRes.savedCount)
    }

    @Test
    fun deleteMany_chunksBy200_and_publish_check_downloadLink() = runBlocking {
        val transport = FakeCloudTransport { req ->
            when {
                req.url.endsWith("/api/projects/p1/delete-many") -> CloudHttpResponse(200, body = """{"ok":true}""".toByteArray())
                req.url.endsWith("/api/projects/p1/publish") -> CloudHttpResponse(200, body = """{"url":"/sites/alpha/"}""".toByteArray())
                req.url.endsWith("/api/site-origin") -> CloudHttpResponse(200, body = """{"origin":"https://sites.example.com"}""".toByteArray())
                req.url.endsWith("/api/projects/p1/check") -> CloudHttpResponse(200, body = """{"missing":[{"path":"logo.png","from":"index.html"}]}""".toByteArray())
                req.url.endsWith("/api/projects/p1/download-link") -> CloudHttpResponse(200, body = """{"token":"dl123","name":"alpha.zip","files":12}""".toByteArray())
                else -> CloudHttpResponse(404)
            }
        }
        val engine = AlaisaiCloudGitFlashEngine(transport, retryDelayMs = { _, _ -> 0L })
        val manyPaths = (1..205).map { "file_$it.txt" }
        assertEquals(205, engine.deleteMany(validCfg, "p1", manyPaths))
        assertEquals(2, transport.requests.count { it.url.endsWith("/delete-many") })

        val pub = engine.publishProject(validCfg, "p1", "alpha")
        assertEquals("https://sites.example.com/sites/alpha/", pub.url)
        assertEquals(1, pub.missingAfterCheck.size)
        assertEquals("logo.png", pub.missingAfterCheck.first().path)

        val dl = engine.createDownloadLink(validCfg, "p1")
        assertEquals("https://cloud.example.com/api/download/dl123", dl.downloadUrl)
        assertEquals(12, dl.fileCount)
        assertEquals("alpha.zip", dl.name)
    }

    @Test
    fun getManifest_invalidConfigThrowsSyncException() = runBlocking {
        val engine = AlaisaiCloudGitFlashEngine(FakeCloudTransport { CloudHttpResponse(200) })
        try {
            engine.getManifest(validCfg.copy(key = "invalid"), "p1")
            fail("Expected SyncException")
        } catch (e: SyncException) {
            assertEquals("invalid_config", e.code)
        }
    }
}
