package io.github.bakil309275.alaisai.feature.sync.cloud

import io.github.bakil309275.alaisai.feature.sync.GitFlashTreeHelper
import io.github.bakil309275.alaisai.feature.sync.GitTreeBlobEntry
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class DirectCloudUploadEngineTest {

    @Test
    fun `extractGoogleDriveFolderId handles links raw ids and rejects invalid hosts`() {
        assertEquals(
            "1AbC_dEf-1234567890",
            DirectGoogleDriveClient.extractGoogleDriveFolderId(
                "https://drive.google.com/drive/folders/1AbC_dEf-1234567890?usp=sharing",
            ),
        )
        assertEquals(
            "1XyZ987654_abc",
            DirectGoogleDriveClient.extractGoogleDriveFolderId(
                "https://drive.google.com/drive/u/0/folders/1XyZ987654_abc",
            ),
        )
        assertEquals(
            "1OpenLink_FolderId",
            DirectGoogleDriveClient.extractGoogleDriveFolderId(
                "https://drive.google.com/open?id=1OpenLink_FolderId&authuser=0",
            ),
        )
        assertEquals(
            "1RawFolderId_9999",
            DirectGoogleDriveClient.extractGoogleDriveFolderId("1RawFolderId_9999"),
        )
        assertNull(
            DirectGoogleDriveClient.extractGoogleDriveFolderId("https://evil.example.com/drive/folders/1AbC_dEf-12345"),
        )
        assertNull(DirectGoogleDriveClient.extractGoogleDriveFolderId("ab"))
        assertNull(DirectGoogleDriveClient.extractGoogleDriveFolderId(""))
    }

    @Test
    fun `exchangeRefreshToken sends form payload and returns access token`() = runTest {
        var captured: CloudHttpRequest? = null
        val client = DirectGoogleDriveClient(
            transport = object : CloudHttpTransport {
                override suspend fun execute(request: CloudHttpRequest): CloudHttpResponse {
                    captured = request
                    return CloudHttpResponse(
                        statusCode = 200,
                        body = """{"access_token":"ya29.fresh_test_token"}""".toByteArray(Charsets.UTF_8),
                    )
                }
            },
        )
        val tok = client.exchangeRefreshToken(
            clientId = "123.apps.googleusercontent.com",
            clientSecret = "secret_val",
            refreshToken = "1//refresh_val",
        )
        assertEquals("ya29.fresh_test_token", tok)
        assertEquals("POST", captured?.method)
        assertEquals(DirectGoogleDriveClient.OAUTH_TOKEN_URL, captured?.url)
        val body = captured?.body?.toString(Charsets.UTF_8).orEmpty()
        assertTrue(body.contains("grant_type=refresh_token"))
        assertTrue(body.contains("client_id=123.apps.googleusercontent.com"))

        try {
            client.exchangeRefreshToken("", "s", "r")
            fail("Expected missing_oauth_fields")
        } catch (_: Exception) {
            // expected
        }
    }

    @Test
    fun `uploadFilesInChunks creates nested subfolders caches them and reports partial failure`() = runTest {
        val createdFolders = mutableListOf<String>()
        var uploadCalls = 0
        val savedBatches = mutableListOf<List<String>>()
        val transport = object : CloudHttpTransport {
            override suspend fun execute(request: CloudHttpRequest): CloudHttpResponse {
                return when {
                    request.method == "GET" && request.url.contains("/files?q=") -> {
                        CloudHttpResponse(200, body = """{"files":[]}""".toByteArray(Charsets.UTF_8))
                    }
                    request.method == "POST" && request.url.contains("/drive/v3/files?fields=id") -> {
                        val txt = request.body?.toString(Charsets.UTF_8).orEmpty()
                        createdFolders.add(txt)
                        val id = "folder_${createdFolders.size}_id"
                        CloudHttpResponse(200, body = """{"id":"$id","name":"dir"}""".toByteArray(Charsets.UTF_8))
                    }
                    request.method == "POST" && request.url.contains("uploadType=multipart") -> {
                        uploadCalls++
                        if (uploadCalls <= 2) {
                            CloudHttpResponse(200, body = """{"id":"file_${uploadCalls}_id","size":"5"}""".toByteArray(Charsets.UTF_8))
                        } else {
                            CloudHttpResponse(503, body = """{"error":"busy"}""".toByteArray(Charsets.UTF_8))
                        }
                    }
                    else -> CloudHttpResponse(404)
                }
            }
        }
        val client = DirectGoogleDriveClient(
            transport = transport,
            retryDelayMs = { },
            maxRetries = 2,
        )
        val files = listOf(
            DirectCloudFileEntry("src/a.txt", "hello".toByteArray(), "text/plain"),
            DirectCloudFileEntry("src/b.txt", "world".toByteArray(), "text/plain"),
            DirectCloudFileEntry("src/c.txt", "later".toByteArray(), "text/plain"),
        )
        val res = client.uploadFilesInChunks(
            accessToken = "ya29.test",
            targetFolderId = "root_folder_1234",
            files = files,
            chunkSize = 2,
            onBatchSaved = { _, _, paths -> savedBatches.add(paths) },
        )
        assertEquals(1, createdFolders.size) // 'src' folder created once and cached across all files
        assertEquals(2, res.savedCount)
        assertEquals(1, res.completedChunks)
        assertEquals(2, res.failedAtChunk)
        assertNotNull(res.errorMessage)
        assertEquals(listOf(listOf("src/a.txt", "src/b.txt")), savedBatches)
    }

    @Test
    fun `listFolder puts directories first and sorts alphabetically`() = runTest {
        val client = DirectGoogleDriveClient(
            transport = object : CloudHttpTransport {
                override suspend fun execute(request: CloudHttpRequest): CloudHttpResponse {
                    val json = """{"files":[
                        {"id":"f_001","name":"zeta.txt","mimeType":"text/plain","size":"12"},
                        {"id":"d_001","name":"assets","mimeType":"application/vnd.google-apps.folder"},
                        {"id":"f_002","name":"alpha.txt","mimeType":"text/plain","size":"4"}
                    ]}"""
                    return CloudHttpResponse(200, body = json.toByteArray(Charsets.UTF_8))
                }
            },
        )
        val items = client.listFolder("ya29.test", "root_folder_1234")
        assertEquals(listOf("assets", "alpha.txt", "zeta.txt"), items.map { it.name })
        assertTrue(items.first().isDirectory)
    }

    @Test
    fun `GitFlashTreeHelper folder selection toggles all descendants cleanly`() {
        val blobs = listOf(
            GitTreeBlobEntry("src/a.kt", "s1", 10),
            GitTreeBlobEntry("src/sub/b.kt", "s2", 20),
            GitTreeBlobEntry("README.md", "s3", 5),
        )
        val desc = GitFlashTreeHelper.descendantPathsUnder(blobs, "src")
        assertEquals(setOf("src/a.kt", "src/sub/b.kt"), desc)

        val afterSelect = GitFlashTreeHelper.toggleFolderSelection(setOf("README.md"), blobs, "src")
        assertEquals(setOf("README.md", "src/a.kt", "src/sub/b.kt"), afterSelect)

        val afterDeselect = GitFlashTreeHelper.toggleFolderSelection(afterSelect, blobs, "src")
        assertEquals(setOf("README.md"), afterDeselect)
    }
}
