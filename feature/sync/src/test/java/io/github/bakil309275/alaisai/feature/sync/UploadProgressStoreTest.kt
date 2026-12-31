package io.github.bakil309275.alaisai.feature.sync

import io.github.bakil309275.alaisai.feature.sync.cloud.AlaisaiCloudGitFlashEngine
import io.github.bakil309275.alaisai.feature.sync.cloud.CloudGitFlashConfig
import io.github.bakil309275.alaisai.feature.sync.cloud.CloudHttpRequest
import io.github.bakil309275.alaisai.feature.sync.cloud.CloudHttpResponse
import io.github.bakil309275.alaisai.feature.sync.cloud.CloudHttpTransport
import io.github.bakil309275.alaisai.feature.sync.cloud.CloudUploadFileEntry
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class UploadProgressStoreTest {

    @Test
    fun `persists merges updates status and clears checkpoints without storing secrets`() {
        val dir = Files.createTempDirectory("alaisai_upload_cp").toFile()
        try {
            val file = File(dir, "upload_progress.json")
            var clock = 1_000L
            val store = UploadProgressStore(file = file, nowMs = { ++clock })

            val cp1 = store.recordBatchSaved(
                dest = UploadProgressCheckpoint.DEST_GITHUB,
                targetLabel = "user/repo@main",
                rootPath = "/src/",
                chunkSize = 15,
                totalFiles = 30,
                newlySavedPaths = listOf("src/a.txt", "src/b.txt"),
                lastChunk = 1,
                totalChunks = 2,
                lastCommitSha = "sha111",
            )
            assertEquals("src", cp1.rootPath)
            assertEquals(2, cp1.completedCount)
            assertEquals("sha111", cp1.lastCommitSha)

            val cp2 = store.recordBatchSaved(
                dest = UploadProgressCheckpoint.DEST_GITHUB,
                targetLabel = "user/repo@main",
                rootPath = "src",
                chunkSize = 15,
                totalFiles = 30,
                newlySavedPaths = listOf("src/b.txt", "src/c.txt"),
                lastChunk = 2,
                totalChunks = 2,
                lastCommitSha = "sha222",
            )
            assertEquals(cp1.id, cp2.id)
            assertEquals(3, cp2.completedCount)
            assertEquals("sha222", cp2.lastCommitSha)

            val reloaded = UploadProgressStore(file = file).findForTarget(
                dest = UploadProgressCheckpoint.DEST_GITHUB,
                targetLabel = "user/repo@main",
                rootPath = "src",
            )
            assertNotNull(reloaded)
            assertEquals(setOf("src/a.txt", "src/b.txt", "src/c.txt"), reloaded!!.completedPaths)

            val paused = store.markStatus(
                dest = UploadProgressCheckpoint.DEST_GITHUB,
                targetLabel = "user/repo@main",
                rootPath = "src",
                status = UploadProgressCheckpoint.STATUS_PAUSED,
                errorMessage = "Network dropped",
            )
            assertEquals(UploadProgressCheckpoint.STATUS_PAUSED, paused?.status)

            val raw = file.readText(Charsets.UTF_8)
            assertTrue(raw.contains("src/a.txt"))
            assertTrue(!raw.contains("github_pat_") && !raw.contains("alc_"))

            store.clearForTarget(UploadProgressCheckpoint.DEST_GITHUB, "user/repo@main", "src")
            assertNull(store.findForTarget(UploadProgressCheckpoint.DEST_GITHUB, "user/repo@main", "src"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `cloud uploadFilesInChunks saves every batch and reports partial progress on failure`() = runTest {
        var callNum = 0
        val savedBatches = mutableListOf<List<String>>()
        val transport = object : CloudHttpTransport {
            override suspend fun execute(request: CloudHttpRequest): CloudHttpResponse {
                callNum++
                return if (callNum <= 2) {
                    CloudHttpResponse(200, headers = emptyMap(), body = """{"count":10,"skipped":[]}""".toByteArray(Charsets.UTF_8))
                } else {
                    CloudHttpResponse(503, headers = emptyMap(), body = """{"error":"offline"}""".toByteArray(Charsets.UTF_8))
                }
            }
        }
        val engine = AlaisaiCloudGitFlashEngine(
            transport = transport,
            retryDelayMs = { _, _ -> 0L },
            maxRetries = 2,
        )
        val cfg = CloudGitFlashConfig(
            url = "https://alaisai-cloud.example.com",
            key = "alc_1234567890abcdef1234",
            projectName = "demo",
        )
        val files = (1..25).map { i ->
            CloudUploadFileEntry(path = "dir/file_$i.txt", contentBase64 = "aGVsbG8=")
        }
        val res = engine.uploadFilesInChunks(
            cfg = cfg,
            projectId = "proj-1",
            files = files,
            chunkSize = 10,
            onBatchSaved = { _, _, paths, _ -> savedBatches.add(paths) },
        )

        assertEquals(3, res.totalChunks)
        assertEquals(2, res.completedChunks)
        assertEquals(20, res.savedCount)
        assertEquals(20, res.savedPaths.size)
        assertEquals(3, res.failedAtChunk)
        assertEquals(2, savedBatches.size)
        assertTrue(res.errorMessage != null)
    }
}
