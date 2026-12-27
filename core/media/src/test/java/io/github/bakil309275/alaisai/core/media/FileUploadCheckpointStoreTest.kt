package io.github.bakil309275.alaisai.core.media

import io.github.bakil309275.alaisai.core.media.upload.FileUploadCheckpointStore
import io.github.bakil309275.alaisai.core.media.upload.UploadPhase
import io.github.bakil309275.alaisai.core.media.upload.UploadSessionState
import io.github.bakil309275.alaisai.core.media.upload.toPostMediaDto
import io.github.bakil309275.alaisai.core.network.model.UploadedFileDto
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class FileUploadCheckpointStoreTest {

    @Test
    fun saveLoadListAndRemove_survivesNewStoreInstanceAndPreventsTraversal() = runTest {
        val dir = createTempDirectory("alaisai_cp_test").toFile()
        try {
            val store1 = FileUploadCheckpointStore(dir)
            val traversalId = "../../evil/upload:1"
            val state = UploadSessionState(
                localId = traversalId,
                fileName = "clip.mp4",
                mimeType = "video/mp4",
                totalSize = 600_000L,
                ownerDeclared = true,
                remoteFileId = "f_123",
                mode = "d1",
                chunkSize = 262_144,
                totalChunks = 3,
                completedChunks = setOf(0, 1),
                phase = UploadPhase.PAUSED,
                errorCode = "offline",
            )
            store1.save(state)

            // Ensure file stays strictly inside checkpoint directory
            val writtenFiles = dir.listFiles().orEmpty()
            assertEquals(1, writtenFiles.size)
            assertEquals(dir.canonicalPath, writtenFiles[0].parentFile?.canonicalPath)
            assertTrue(writtenFiles[0].name.startsWith("up_") && writtenFiles[0].name.endsWith(".json"))

            // Reload via fresh store instance (simulates process restart)
            val store2 = FileUploadCheckpointStore(dir)
            val loaded = store2.load(traversalId)
            assertNotNull(loaded)
            assertEquals("f_123", loaded?.remoteFileId)
            assertEquals(setOf(0, 1), loaded?.completedChunks)

            val doneState = state.copy(localId = "completed_id", phase = UploadPhase.COMPLETED)
            store2.save(doneState)
            val pending = store2.listPending()
            assertEquals(listOf(traversalId), pending.map { it.localId })

            store2.remove(traversalId)
            assertNull(store2.load(traversalId))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun uploadedFileDto_toPostMediaDto_mapsExpectedWorkerFields() {
        val dto = UploadedFileDto(
            id = "file_abc",
            name = "photo.jpg",
            type = "image/jpeg",
            size = 42_000L,
            mode = "r2",
        )
        val media = dto.toPostMediaDto()
        assertEquals("file", media.t)
        assertEquals("file_abc", media.id)
        assertEquals("photo.jpg", media.name)
        assertEquals("image/jpeg", media.type)
        assertEquals(42_000L, media.size)
        assertEquals("r2", media.mode)
        assertTrue(media.isImage)
    }
}
