package io.github.bakil309275.alaisai.core.media

import io.github.bakil309275.alaisai.core.media.upload.ByteSliceReader
import io.github.bakil309275.alaisai.core.media.upload.ChunkIntegrityResult
import io.github.bakil309275.alaisai.core.media.upload.ChunkedUploadGateway
import io.github.bakil309275.alaisai.core.media.upload.InMemoryUploadCheckpointStore
import io.github.bakil309275.alaisai.core.media.upload.ResumableUploadEngine
import io.github.bakil309275.alaisai.core.media.upload.UploadChunkPlanner
import io.github.bakil309275.alaisai.core.media.upload.UploadException
import io.github.bakil309275.alaisai.core.media.upload.UploadPhase
import io.github.bakil309275.alaisai.core.media.upload.UploadProgress
import io.github.bakil309275.alaisai.core.media.upload.UploadRequest
import io.github.bakil309275.alaisai.core.media.upload.UploadWorkPolicy
import io.github.bakil309275.alaisai.core.network.model.CompleteFileUploadResponse
import io.github.bakil309275.alaisai.core.network.model.InitFileUploadRequest
import io.github.bakil309275.alaisai.core.network.model.InitFileUploadResponse
import io.github.bakil309275.alaisai.core.network.model.UploadChunkResponse
import io.github.bakil309275.alaisai.core.network.model.UploadedFileDto
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream

class UploadAndMediaStateTest {

    // -------------------------------------------------------------------------
    // Chunk planning, file validation & SHA-256 integrity
    // -------------------------------------------------------------------------

    @Test
    fun planChunks_handlesExactUnevenAndSingleChunkSizes() {
        val exact = UploadChunkPlanner.planChunks(totalSize = 524_288L, chunkSize = 262_144)
        assertEquals(2, exact.size)
        assertEquals(0L, exact[0].offset)
        assertEquals(262_144, exact[0].expectedSize)
        assertEquals(262_144L, exact[1].offset)
        assertEquals(262_144, exact[1].expectedSize)

        val uneven = UploadChunkPlanner.planChunks(totalSize = 600_000L, chunkSize = 262_144)
        assertEquals(3, uneven.size)
        assertEquals(600_000L - 524_288L, uneven[2].expectedSize.toLong())

        val tiny = UploadChunkPlanner.planChunks(totalSize = 17L, chunkSize = 262_144)
        assertEquals(1, tiny.size)
        assertEquals(17, tiny[0].expectedSize)

        assertTrue(UploadChunkPlanner.shouldSkipEntry("project/.git/HEAD"))
        assertTrue(UploadChunkPlanner.shouldSkipEntry("app/node_modules/pkg/index.js"))
        assertTrue(UploadChunkPlanner.shouldSkipEntry("photos/.DS_Store"))
        assertFalse(UploadChunkPlanner.shouldSkipEntry("videos/clip.mp4"))
    }

    @Test
    fun validateFile_rejectsBadExtMissingOwnershipAndOversizedFiles() {
        assertEquals(
            "clip.mp4",
            UploadChunkPlanner.validateFile("clip.mp4", "video/mp4", 1_000_000L, ownerDeclared = true, mode = "d1"),
        )

        try {
            UploadChunkPlanner.validateFile("malware.apk", "application/octet-stream", 100L, ownerDeclared = true)
            fail("Expected bad_ext rejection")
        } catch (e: UploadException) {
            assertEquals("bad_ext", e.code)
        }

        try {
            UploadChunkPlanner.validateFile("page.html", "text/html", 100L, ownerDeclared = true)
            fail("Expected bad_ext rejection for HTML")
        } catch (e: UploadException) {
            assertEquals("bad_ext", e.code)
        }

        try {
            UploadChunkPlanner.validateFile("video.mp4", "video/mp4", 500_000L, ownerDeclared = false)
            fail("Expected own_required for video without ownership declaration")
        } catch (e: UploadException) {
            assertEquals("own_required", e.code)
        }

        try {
            UploadChunkPlanner.validateFile("huge.bin", "application/octet-stream", 9L * 1024L * 1024L, ownerDeclared = true, mode = "d1")
            fail("Expected quota_exceeded for d1 > 8 MB")
        } catch (e: UploadException) {
            assertEquals("quota_exceeded", e.code)
        }
    }

    @Test
    fun verifyChunkIntegrity_rejectsWrongSizeAndTamperedHash() {
        val good = "alaisai-chunk-data".toByteArray(Charsets.UTF_8)
        val goodHash = UploadChunkPlanner.computeSha256Hex(good)

        assertEquals(ChunkIntegrityResult.Valid, UploadChunkPlanner.verifyChunkIntegrity(good, good.size, goodHash))

        val wrongSize = UploadChunkPlanner.verifyChunkIntegrity(good, good.size + 1, goodHash)
        assertTrue(wrongSize is ChunkIntegrityResult.SizeMismatch)

        val tampered = good.copyOf().also { it[0] = (it[0].toInt() xor 0xFF).toByte() }
        val hashMismatch = UploadChunkPlanner.verifyChunkIntegrity(tampered, tampered.size, goodHash)
        assertTrue(hashMismatch is ChunkIntegrityResult.HashMismatch)
    }

    // -------------------------------------------------------------------------
    // ResumableUploadEngine (resume after drop, corrupt chunk rejection, R2)
    // -------------------------------------------------------------------------

    @Test
    fun resumableUpload_resumesFromCheckpointWithoutReuploadingCompletedChunks() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val chunkSize = 100
        val payload = ByteArray(250) { (it * 7 and 0xFF).toByte() } // 3 chunks: 100, 100, 50
        val reader = InMemorySliceReader(payload)
        val store = InMemoryUploadCheckpointStore()
        val gateway = FakeChunkedUploadGateway(chunkSize = chunkSize, mode = "d1")
        gateway.failOnceOnChunkIndex = 1 // Drop network during chunk #1 after chunk #0 succeeds!

        val engine = ResumableUploadEngine(gateway, store, dispatcher)
        val req = UploadRequest(
            localId = "up-resume-1",
            fileName = "reel.mp4",
            mimeType = "video/mp4",
            totalSize = payload.size.toLong(),
            ownerDeclared = true,
        )
        val progressEvents = mutableListOf<UploadProgress>()

        // First attempt: chunk 0 uploads, chunk 1 fails with offline -> PAUSED checkpoint persisted.
        try {
            engine.upload(req, reader) { progressEvents.add(it) }
            fail("Expected offline UploadException on chunk 1")
        } catch (e: UploadException) {
            assertEquals("offline", e.code)
        }

        val pausedState = store.load("up-resume-1")
        assertNotNull(pausedState)
        assertEquals(UploadPhase.PAUSED, pausedState!!.phase)
        assertEquals(setOf(0), pausedState.completedChunks)
        assertEquals(listOf(0), gateway.uploadedChunkOrder)

        // Second attempt: resumes seamlessly from chunk 1 without calling init or re-uploading chunk 0!
        val uploaded = engine.upload(req, reader) { progressEvents.add(it) }
        assertEquals("remote_file_01", uploaded.id)
        assertEquals(1, gateway.initCalls)
        assertEquals(listOf(0, 1, 2), gateway.uploadedChunkOrder)
        assertArrayEquals(payload, gateway.reassembledBytes())

        val doneState = store.load("up-resume-1")
        assertEquals(UploadPhase.COMPLETED, doneState?.phase)
        assertEquals(setOf(0, 1, 2), doneState?.completedChunks)
        assertNull(doneState?.errorCode)
        assertEquals(1.0f, progressEvents.last().fraction, 0.0001f)
    }

    @Test
    fun resumableUpload_rejectsCorruptChunkBeforeSendingAndMarksFailed() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val payload = ByteArray(200) { (it + 3).toByte() }
        val wrongHashForChunk1 = "0".repeat(64)
        val store = InMemoryUploadCheckpointStore()
        val gateway = FakeChunkedUploadGateway(chunkSize = 100, mode = "d1")
        val engine = ResumableUploadEngine(gateway, store, dispatcher)

        val req = UploadRequest(
            localId = "up-corrupt-1",
            fileName = "clip.mp4",
            mimeType = "video/mp4",
            totalSize = payload.size.toLong(),
            ownerDeclared = true,
            expectedChunkHashes = mapOf(1 to wrongHashForChunk1),
        )

        try {
            engine.upload(req, InMemorySliceReader(payload))
            fail("Expected corrupt_chunk failure")
        } catch (e: UploadException) {
            assertEquals("corrupt_chunk", e.code)
        }

        // Chunk 1 must NOT have been sent to the server.
        assertEquals(listOf(0), gateway.uploadedChunkOrder)
        assertEquals(UploadPhase.FAILED, store.load("up-corrupt-1")?.phase)
    }

    @Test
    fun resumableUpload_rejectsMismatchedRemoteChunkAckAndSupportsR2DirectMode() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val payload = "r2-video-content".toByteArray(Charsets.UTF_8)
        val store = InMemoryUploadCheckpointStore()
        val gateway = FakeChunkedUploadGateway(chunkSize = 262_144, mode = "r2")
        val engine = ResumableUploadEngine(gateway, store, dispatcher)

        val uploaded = engine.upload(
            UploadRequest(
                localId = "up-r2-1",
                fileName = "hd.mp4",
                mimeType = "video/mp4",
                totalSize = payload.size.toLong(),
                ownerDeclared = true,
            ),
            InMemorySliceReader(payload),
        )
        assertEquals("r2", uploaded.mode)
        assertArrayEquals(payload, gateway.directR2Bytes)
        assertEquals(UploadPhase.COMPLETED, store.load("up-r2-1")?.phase)

        // Mismatched chunk acknowledgement from server
        val badAckGateway = FakeChunkedUploadGateway(chunkSize = 100, mode = "d1").apply {
            corruptAckIndex = true
        }
        val badAckEngine = ResumableUploadEngine(badAckGateway, InMemoryUploadCheckpointStore(), dispatcher)
        try {
            badAckEngine.upload(
                UploadRequest("up-bad-ack", "a.bin", "application/octet-stream", 120L, ownerDeclared = true),
                InMemorySliceReader(ByteArray(120) { 1 }),
            )
            fail("Expected corrupt_chunk_ack")
        } catch (e: UploadException) {
            assertEquals("corrupt_chunk_ack", e.code)
        }
    }

    // -------------------------------------------------------------------------
    // WorkManager upload retry policy
    // -------------------------------------------------------------------------

    @Test
    fun uploadWorkPolicy_retriesOnlyTransientErrorsUpToMaxAttempts() {
        assertTrue(UploadWorkPolicy.shouldRetry("offline", 0))
        assertTrue(UploadWorkPolicy.shouldRetry("rate", 4))
        assertTrue(UploadWorkPolicy.shouldRetry("http", 2))
        assertFalse(UploadWorkPolicy.shouldRetry("offline", UploadWorkPolicy.MAX_RETRY_ATTEMPTS))
        assertFalse(UploadWorkPolicy.shouldRetry("corrupt_chunk", 0))
        assertFalse(UploadWorkPolicy.shouldRetry("bad_ext", 0))
        assertFalse(UploadWorkPolicy.shouldRetry("own_required", 0))
        assertEquals("alaisai_media_upload_job42", UploadWorkPolicy.uniqueWorkName("job42"))
    }

    // -------------------------------------------------------------------------
    // MediaCachePolicy (LRU eviction, pinning, prefetch ordering, error map)
    // -------------------------------------------------------------------------

    @Test
    fun mediaCachePolicy_evictsOldestUnpinnedAndPreservesPinnedAndFloor() {
        val entries = (1..55).map { i ->
            MediaCacheEntry(
                id = "v$i",
                sizeBytes = 20L * MediaCachePolicy.MB,
                lastAccessMs = i.toLong() * 100L,
                pinned = (i == 1), // Oldest item is pinned and MUST NOT be evicted
            )
        }
        val evicted = MediaCachePolicy.selectEvictions(
            entries = entries,
            maxCount = 50,
            byteCapBytes = 700L * MediaCachePolicy.MB,
            floorCount = 50,
        )
        // 54 unpinned -> must evict 4 oldest unpinned (v2..v5), never v1 (pinned).
        assertEquals(listOf("v2", "v3", "v4", "v5"), evicted)
        assertFalse("v1" in evicted)

        val pinnedList = listOf(
            MediaCacheEntry("p1", 250L * MediaCachePolicy.MB, 1L, pinned = true),
        )
        assertTrue(MediaCachePolicy.canPin(pinnedList, "p2", 50L * MediaCachePolicy.MB))
        assertFalse(MediaCachePolicy.canPin(pinnedList, "p2", 60L * MediaCachePolicy.MB))
    }

    @Test
    fun mediaCachePolicy_prefetchIsLightestFirstAndDisabledInDataSaverOrOffline() {
        val candidates = listOf(
            PrefetchCandidate("heavy", 20L * MediaCachePolicy.MB),
            PrefetchCandidate("cached", 1L * MediaCachePolicy.MB),
            PrefetchCandidate("medium", 5L * MediaCachePolicy.MB),
            PrefetchCandidate("light", 2L * MediaCachePolicy.MB),
        )
        val plan = MediaCachePolicy.computePrefetchPlan(
            candidates = candidates,
            cachedIds = setOf("cached"),
            mode = VideoQualityMode.AUTO,
        )
        assertEquals(listOf("light", "medium", "heavy"), plan.map { it.id })

        assertTrue(
            MediaCachePolicy.computePrefetchPlan(candidates, emptySet(), mode = VideoQualityMode.DATA_SAVER).isEmpty(),
        )
        assertTrue(
            MediaCachePolicy.computePrefetchPlan(candidates, emptySet(), isOffline = true).isEmpty(),
        )

        assertEquals(1.25f, MediaCachePolicy.nextPlaybackSpeed(1.0f), 0.001f)
        assertEquals(0.5f, MediaCachePolicy.nextPlaybackSpeed(2.0f), 0.001f)
        assertTrue(MediaCachePolicy.mapPlaybackErrorMessage(2001).contains("الشبكة"))
    }

    // -------------------------------------------------------------------------
    // Deterministic fakes
    // -------------------------------------------------------------------------

    private class InMemorySliceReader(private val data: ByteArray) : ByteSliceReader {
        override fun readSlice(offset: Long, length: Int): ByteArray {
            val start = offset.toInt().coerceIn(0, data.size)
            val end = (start + length).coerceAtMost(data.size)
            return data.copyOfRange(start, end)
        }
    }

    private class FakeChunkedUploadGateway(
        private val chunkSize: Int,
        private val mode: String,
    ) : ChunkedUploadGateway {
        var initCalls = 0
        var failOnceOnChunkIndex: Int? = null
        var corruptAckIndex = false
        val uploadedChunkOrder = mutableListOf<Int>()
        private val chunks = sortedMapOf<Int, ByteArray>()
        var directR2Bytes: ByteArray? = null
        private var totalSize = 0L
        private var fileName = ""
        private var mimeType = ""

        override suspend fun initUpload(request: InitFileUploadRequest): InitFileUploadResponse {
            initCalls++
            totalSize = request.size
            fileName = request.name
            mimeType = request.type
            return InitFileUploadResponse(
                ok = true,
                id = "remote_file_01",
                mode = mode,
                chunk = chunkSize,
                chunks = UploadChunkPlanner.chunkCount(request.size, chunkSize),
                name = request.name,
                type = request.type,
                size = request.size,
            )
        }

        override suspend fun uploadChunk(
            fileId: String,
            chunkIndex: Int,
            bytes: ByteArray,
        ): UploadChunkResponse {
            if (failOnceOnChunkIndex == chunkIndex) {
                failOnceOnChunkIndex = null
                throw UploadException("offline", "simulated network drop")
            }
            uploadedChunkOrder.add(chunkIndex)
            chunks[chunkIndex] = bytes.copyOf()
            return UploadChunkResponse(ok = true, n = if (corruptAckIndex) chunkIndex + 99 else chunkIndex)
        }

        override suspend fun finalizeUpload(fileId: String): CompleteFileUploadResponse {
            return CompleteFileUploadResponse(
                ok = true,
                file = UploadedFileDto(id = fileId, name = fileName, type = mimeType, size = totalSize, mode = mode),
            )
        }

        override suspend fun uploadDirectR2(
            fileId: String,
            bytes: ByteArray,
            mimeType: String,
        ): CompleteFileUploadResponse {
            directR2Bytes = bytes.copyOf()
            return CompleteFileUploadResponse(
                ok = true,
                file = UploadedFileDto(id = fileId, name = fileName, type = mimeType, size = totalSize, mode = "r2"),
            )
        }

        override suspend fun deleteDraft(fileId: String) = Unit

        fun reassembledBytes(): ByteArray {
            val out = ByteArrayOutputStream()
            for ((_, bytes) in chunks) out.write(bytes)
            return out.toByteArray()
        }
    }
}
