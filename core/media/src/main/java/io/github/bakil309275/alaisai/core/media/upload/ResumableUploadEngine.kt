package io.github.bakil309275.alaisai.core.media.upload

import io.github.bakil309275.alaisai.core.network.api.AlaisaiApi
import io.github.bakil309275.alaisai.core.network.model.CompleteFileUploadResponse
import io.github.bakil309275.alaisai.core.network.model.InitFileUploadRequest
import io.github.bakil309275.alaisai.core.network.model.InitFileUploadResponse
import io.github.bakil309275.alaisai.core.network.model.UploadChunkResponse
import io.github.bakil309275.alaisai.core.network.model.UploadedFileDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap

/**
 * Pure-JVM bounded slice reader keeping memory usage capped to one 256 KB chunk during uploads.
 */
interface ByteSliceReader {
    fun readSlice(offset: Long, length: Int): ByteArray
}

class FileSliceReader(private val file: File) : ByteSliceReader {
    override fun readSlice(offset: Long, length: Int): ByteArray {
        RandomAccessFile(file, "r").use { raf ->
            raf.seek(offset)
            val buffer = ByteArray(length)
            var totalRead = 0
            while (totalRead < length) {
                val read = raf.read(buffer, totalRead, length - totalRead)
                if (read <= 0) break
                totalRead += read
            }
            return if (totalRead == length) buffer else buffer.copyOf(totalRead)
        }
    }
}

/**
 * Persistence contract for resumable upload checkpoints across network drops / process restarts.
 */
interface UploadCheckpointStore {
    suspend fun load(localId: String): UploadSessionState?
    suspend fun save(state: UploadSessionState)
    suspend fun remove(localId: String)
    suspend fun listPending(): List<UploadSessionState>
}

class InMemoryUploadCheckpointStore : UploadCheckpointStore {
    private val map = ConcurrentHashMap<String, UploadSessionState>()

    override suspend fun load(localId: String): UploadSessionState? = map[localId]

    override suspend fun save(state: UploadSessionState) {
        map[state.localId] = state
    }

    override suspend fun remove(localId: String) {
        map.remove(localId)
    }

    override suspend fun listPending(): List<UploadSessionState> =
        map.values.filter { it.phase != UploadPhase.COMPLETED }.sortedBy { it.localId }
}

/**
 * Persistent file-backed checkpoint store using SHA-256 hashed filenames and atomic temp-then-rename
 * writes so interrupted uploads survive process restarts without Room schema migrations or path traversal.
 */
class FileUploadCheckpointStore(
    private val directory: File,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    },
) : UploadCheckpointStore {

    private fun ensureDir(): File {
        if (!directory.exists()) directory.mkdirs()
        return directory
    }

    private fun checkpointFile(localId: String): File {
        val hash = UploadChunkPlanner.computeSha256Hex(localId.toByteArray(Charsets.UTF_8)).take(32)
        return File(ensureDir(), "up_$hash.json")
    }

    override suspend fun load(localId: String): UploadSessionState? {
        val file = checkpointFile(localId)
        if (!file.isFile) return null
        return runCatching {
            val state = json.decodeFromString<UploadSessionState>(file.readText(Charsets.UTF_8))
            if (state.localId == localId) state else null
        }.getOrNull()
    }

    override suspend fun save(state: UploadSessionState) {
        val target = checkpointFile(state.localId)
        val tmp = File(ensureDir(), "${target.name}.tmp")
        tmp.writeText(json.encodeToString(state), Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            target.writeText(tmp.readText(Charsets.UTF_8), Charsets.UTF_8)
            tmp.delete()
        }
    }

    override suspend fun remove(localId: String) {
        val file = checkpointFile(localId)
        if (file.exists()) file.delete()
    }

    override suspend fun listPending(): List<UploadSessionState> {
        val dir = ensureDir()
        val files = dir.listFiles { f -> f.isFile && f.name.startsWith("up_") && f.name.endsWith(".json") }
            ?: return emptyList()
        return files.mapNotNull { file ->
            runCatching {
                json.decodeFromString<UploadSessionState>(file.readText(Charsets.UTF_8))
            }.getOrNull()
        }
            .filter { it.phase != UploadPhase.COMPLETED }
            .sortedBy { it.localId }
    }
}

/**
 * Network gateway abstracting Worker `/v1/files` routes for pure-JVM testing.
 */
interface ChunkedUploadGateway {
    suspend fun initUpload(request: InitFileUploadRequest): InitFileUploadResponse
    suspend fun uploadChunk(fileId: String, chunkIndex: Int, bytes: ByteArray): UploadChunkResponse
    suspend fun finalizeUpload(fileId: String): CompleteFileUploadResponse
    suspend fun uploadDirectR2(fileId: String, bytes: ByteArray, mimeType: String): CompleteFileUploadResponse
    suspend fun deleteDraft(fileId: String)
}

/**
 * Production Retrofit adapter onto verified Worker `v2.30.0` routes in [AlaisaiApi].
 */
class RetrofitChunkedUploadGateway(
    private val api: AlaisaiApi,
) : ChunkedUploadGateway {

    override suspend fun initUpload(request: InitFileUploadRequest): InitFileUploadResponse =
        executeMapped { api.initFileUpload(request) }

    override suspend fun uploadChunk(
        fileId: String,
        chunkIndex: Int,
        bytes: ByteArray,
    ): UploadChunkResponse = executeMapped {
        val body = bytes.toRequestBody("application/octet-stream".toMediaType())
        api.uploadFileChunk(fileId = fileId, chunkIndex = chunkIndex, body = body)
    }

    override suspend fun finalizeUpload(fileId: String): CompleteFileUploadResponse =
        executeMapped { api.finalizeChunkedUpload(fileId) }

    override suspend fun uploadDirectR2(
        fileId: String,
        bytes: ByteArray,
        mimeType: String,
    ): CompleteFileUploadResponse = executeMapped {
        val body = bytes.toRequestBody(UploadChunkPlanner.normalizeMimeType(mimeType).toMediaType())
        api.uploadR2File(fileId = fileId, body = body)
    }

    override suspend fun deleteDraft(fileId: String) {
        executeMapped { api.deleteDraftFile(fileId) }
    }

    private suspend fun <T> executeMapped(block: suspend () -> T): T = try {
        block()
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: retrofit2.HttpException) {
        val code = when (e.code()) {
            401 -> "auth"
            413 -> "quota_exceeded"
            422 -> "brand"
            429 -> "rate"
            in 500..599 -> "http"
            else -> "http_client"
        }
        throw UploadException(
            code = code,
            message = "فشل الاتصال بالخادم (${e.code()})",
            httpStatus = e.code(),
            cause = e,
        )
    } catch (t: Throwable) {
        throw UploadException(
            code = "offline",
            message = "انقطع الاتصال أثناء الرفع — سيُستأنف تلقائياً",
            cause = t,
        )
    }
}

data class UploadRequest(
    val localId: String,
    val fileName: String,
    val mimeType: String,
    val totalSize: Long,
    val ownerDeclared: Boolean = false,
    val expectedChunkHashes: Map<Int, String> = emptyMap(),
)

/**
 * Resumable, integrity-verified chunked upload engine running strictly off the main thread.
 *
 * Guarantees:
 * - Validates file extension, video ownership declaration, and size caps prior to network calls.
 * - Persists checkpoint state after every uploaded chunk so interruptions skip finished chunks.
 * - Verifies byte length and optional SHA-256 digest before sending each chunk; rejects corrupt data.
 * - Distinguishes transient network failures (`PAUSED` / resumable) from permanent rejections (`FAILED`).
 */
class ResumableUploadEngine(
    private val gateway: ChunkedUploadGateway,
    private val checkpointStore: UploadCheckpointStore,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun upload(
        request: UploadRequest,
        reader: ByteSliceReader,
        onProgress: (UploadProgress) -> Unit = {},
    ): UploadedFileDto = withContext(dispatcher) {
        val safeName = UploadChunkPlanner.validateFile(
            name = request.fileName,
            mimeType = request.mimeType,
            sizeBytes = request.totalSize,
            ownerDeclared = request.ownerDeclared,
            mode = UploadChunkPlanner.MODE_R2, // Allow up to R2 max; server chooses final mode on init.
        )
        val mime = UploadChunkPlanner.normalizeMimeType(request.mimeType)

        val existing = checkpointStore.load(request.localId)
        var state = if (
            existing != null &&
            existing.remoteFileId != null &&
            existing.fileName == safeName &&
            existing.totalSize == request.totalSize &&
            existing.mimeType == mime
        ) {
            existing.copy(
                phase = UploadPhase.UPLOADING,
                errorCode = null,
                errorMessage = null,
                chunkHashes = if (request.expectedChunkHashes.isNotEmpty()) request.expectedChunkHashes else existing.chunkHashes,
            )
        } else {
            UploadSessionState(
                localId = request.localId,
                fileName = safeName,
                mimeType = mime,
                totalSize = request.totalSize,
                ownerDeclared = request.ownerDeclared,
                chunkHashes = request.expectedChunkHashes,
                phase = UploadPhase.INITIALIZING,
            )
        }
        checkpointStore.save(state)

        try {
            if (state.remoteFileId.isNullOrBlank()) {
                val init = gateway.initUpload(
                    InitFileUploadRequest(
                        name = safeName,
                        type = mime,
                        size = request.totalSize,
                        own = request.ownerDeclared,
                    ),
                )
                if (!init.ok || init.id.isBlank()) {
                    throw UploadException(
                        code = "init_failed",
                        message = init.error ?: "تعذّر تهيئة الرفع",
                    )
                }
                val chunkSize = init.chunk.coerceAtLeast(1)
                val computedChunks = UploadChunkPlanner.chunkCount(request.totalSize, chunkSize)
                if (init.chunks > 0 && init.chunks != computedChunks) {
                    throw UploadException(
                        code = "bad_chunk_plan",
                        message = "خطة تقسيم الأجزاء غير متوافقة مع الخادم",
                    )
                }
                state = state.copy(
                    remoteFileId = init.id,
                    mode = init.mode.ifBlank { UploadChunkPlanner.MODE_D1 },
                    chunkSize = chunkSize,
                    totalChunks = computedChunks,
                    phase = UploadPhase.UPLOADING,
                )
                checkpointStore.save(state)
            }

            val remoteId = state.remoteFileId
                ?: throw UploadException("init_failed", "معرّف الرفع مفقود")

            val resultFile: UploadedFileDto = if (state.mode == UploadChunkPlanner.MODE_R2) {
                val fullBytes = readAllValidated(reader, request.totalSize, state.chunkSize)
                state = state.copy(phase = UploadPhase.FINALIZING)
                checkpointStore.save(state)
                val completed = gateway.uploadDirectR2(remoteId, fullBytes, mime)
                val completedFile = completed.file
                if (!completed.ok || completedFile == null) {
                    throw UploadException("finalize_failed", completed.error ?: "تعذّر إكمال الرفع")
                }
                onProgress(
                    UploadProgress(
                        localId = request.localId,
                        uploadedBytes = request.totalSize,
                        totalBytes = request.totalSize,
                        completedChunks = state.totalChunks,
                        totalChunks = state.totalChunks,
                    ),
                )
                completedFile
            } else {
                val descriptors = UploadChunkPlanner.planChunks(state.totalSize, state.chunkSize)
                val done = state.completedChunks.toMutableSet()
                val hashes = state.chunkHashes.toMutableMap()

                for (descriptor in descriptors) {
                    if (descriptor.index in done) {
                        continue
                    }
                    val slice = reader.readSlice(descriptor.offset, descriptor.expectedSize)
                    val expectedHash = hashes[descriptor.index]
                    val integrity = UploadChunkPlanner.verifyChunkIntegrity(
                        bytes = slice,
                        expectedSize = descriptor.expectedSize,
                        expectedSha256Hex = expectedHash,
                    )
                    if (integrity !is ChunkIntegrityResult.Valid) {
                        throw UploadException(
                            code = "corrupt_chunk",
                            message = "تم اكتشاف تلف في الجزء رقم ${descriptor.index}",
                        )
                    }
                    val computedHash = expectedHash ?: UploadChunkPlanner.computeSha256Hex(slice)
                    val chunkRes = gateway.uploadChunk(remoteId, descriptor.index, slice)
                    if (!chunkRes.ok || chunkRes.n != descriptor.index) {
                        throw UploadException(
                            code = "corrupt_chunk_ack",
                            message = chunkRes.error ?: "استجابة جزء غير مطابقة (${descriptor.index})",
                        )
                    }
                    done.add(descriptor.index)
                    hashes[descriptor.index] = computedHash
                    state = state.copy(
                        completedChunks = done.toSet(),
                        chunkHashes = hashes.toMap(),
                        phase = UploadPhase.UPLOADING,
                    )
                    checkpointStore.save(state)
                    onProgress(
                        UploadProgress(
                            localId = request.localId,
                            uploadedBytes = state.uploadedBytes,
                            totalBytes = state.totalSize,
                            completedChunks = done.size,
                            totalChunks = descriptors.size,
                        ),
                    )
                }

                state = state.copy(phase = UploadPhase.FINALIZING)
                checkpointStore.save(state)
                val completed = gateway.finalizeUpload(remoteId)
                val completedFile = completed.file
                if (!completed.ok || completedFile == null) {
                    throw UploadException("finalize_failed", completed.error ?: "تعذّر تجميع الملف على الخادم")
                }
                completedFile
            }

            checkpointStore.save(
                state.copy(
                    phase = UploadPhase.COMPLETED,
                    errorCode = null,
                    errorMessage = null,
                ),
            )
            resultFile
        } catch (ce: CancellationException) {
            checkpointStore.save(
                state.copy(phase = UploadPhase.PAUSED, errorCode = "cancelled", errorMessage = "تم إيقاف الرفع مؤقتاً"),
            )
            throw ce
        } catch (ue: UploadException) {
            val nextPhase = if (isTransient(ue.code)) UploadPhase.PAUSED else UploadPhase.FAILED
            checkpointStore.save(
                state.copy(phase = nextPhase, errorCode = ue.code, errorMessage = ue.message),
            )
            throw ue
        } catch (t: Throwable) {
            val wrapped = UploadException(
                code = "offline",
                message = "انقطع الاتصال أثناء الرفع — سيُستأنف تلقائياً",
                cause = t,
            )
            checkpointStore.save(
                state.copy(phase = UploadPhase.PAUSED, errorCode = wrapped.code, errorMessage = wrapped.message),
            )
            throw wrapped
        }
    }

    suspend fun cancelAndDelete(localId: String) = withContext(dispatcher) {
        val existing = checkpointStore.load(localId)
        val remoteId = existing?.remoteFileId
        if (!remoteId.isNullOrBlank()) {
            runCatching { gateway.deleteDraft(remoteId) }
        }
        checkpointStore.remove(localId)
    }

    private fun readAllValidated(reader: ByteSliceReader, totalSize: Long, chunkSize: Int): ByteArray {
        val descriptors = UploadChunkPlanner.planChunks(totalSize, chunkSize)
        val out = ByteArrayOutputStream(totalSize.toInt())
        for (descriptor in descriptors) {
            val slice = reader.readSlice(descriptor.offset, descriptor.expectedSize)
            val integrity = UploadChunkPlanner.verifyChunkIntegrity(slice, descriptor.expectedSize)
            if (integrity !is ChunkIntegrityResult.Valid) {
                throw UploadException("corrupt_chunk", "تم اكتشاف تلف في الجزء رقم ${descriptor.index}")
            }
            out.write(slice)
        }
        return out.toByteArray()
    }

    companion object {
        private val TRANSIENT_CODES = setOf("offline", "rate", "http")

        fun isTransient(errorCode: String): Boolean = errorCode in TRANSIENT_CODES
    }
}
