package io.github.bakil309275.alaisai.core.media.upload

import io.github.bakil309275.alaisai.core.network.model.PostMediaDto
import io.github.bakil309275.alaisai.core.network.model.UploadedFileDto
import kotlinx.serialization.Serializable
import java.security.MessageDigest

/**
 * Pure-JVM upload phase lifecycle for resumable media/file uploads.
 */
@Serializable
enum class UploadPhase {
    IDLE,
    INITIALIZING,
    UPLOADING,
    FINALIZING,
    COMPLETED,
    PAUSED,
    FAILED,
}

@Serializable
data class ChunkDescriptor(
    val index: Int,
    val offset: Long,
    val expectedSize: Int,
    val sha256Hex: String? = null,
)

@Serializable
data class UploadSessionState(
    val localId: String,
    val fileName: String,
    val mimeType: String,
    val totalSize: Long,
    val ownerDeclared: Boolean = false,
    val remoteFileId: String? = null,
    val mode: String = UploadChunkPlanner.MODE_D1,
    val chunkSize: Int = UploadChunkPlanner.DEFAULT_CHUNK_SIZE,
    val totalChunks: Int = 0,
    val completedChunks: Set<Int> = emptySet(),
    val chunkHashes: Map<Int, String> = emptyMap(),
    val phase: UploadPhase = UploadPhase.IDLE,
    val errorCode: String? = null,
    val errorMessage: String? = null,
) {
    val uploadedBytes: Long
        get() = completedChunks.sumOf { idx ->
            val expected = UploadChunkPlanner.expectedChunkSize(totalSize, chunkSize, idx)
            expected.toLong()
        }.coerceAtMost(totalSize)

    val progressFraction: Float
        get() = if (totalSize <= 0L) 0f else (uploadedBytes.toFloat() / totalSize.toFloat()).coerceIn(0f, 1f)
}

data class UploadProgress(
    val localId: String,
    val uploadedBytes: Long,
    val totalBytes: Long,
    val completedChunks: Int,
    val totalChunks: Int,
) {
    val fraction: Float
        get() = if (totalBytes <= 0L) 0f else (uploadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
}

sealed interface ChunkIntegrityResult {
    data object Valid : ChunkIntegrityResult
    data class SizeMismatch(val expected: Int, val actual: Int) : ChunkIntegrityResult
    data class HashMismatch(val expectedHex: String, val actualHex: String) : ChunkIntegrityResult
}

class UploadException(
    val code: String,
    override val message: String,
    val httpStatus: Int? = null,
    cause: Throwable? = null,
) : Exception(message, cause)

/**
 * Pure-JVM chunk planner, file validator, and integrity checker synced to
 * `worker_c3a0b9d2.js` (`CHUNK=262144`, `LIM`, `BAD_EXT`, `own`) and `src/uploader.js` (`SKIP`).
 */
object UploadChunkPlanner {
    const val MODE_D1 = "d1"
    const val MODE_R2 = "r2"

    const val DEFAULT_CHUNK_SIZE = 262_144 // 256 KB
    const val D1_MAX_FILE_BYTES = 8L * 1024L * 1024L
    const val R2_MAX_FILE_BYTES = 100L * 1024L * 1024L

    private const val MAX_NAME_CHARS = 120
    private val UNSAFE_NAME_RE = Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]")
    private val MIME_RE = Regex("^[\\w.+-]{1,60}/[\\w.+-]{1,80}$")

    // Exact parity with Worker v2.30.0 `BAD_EXT`
    private val BAD_EXT_RE = Regex(
        "\\.(exe|msi|bat|cmd|com|scr|pif|vbs|vbe|js|jse|wsf|wsh|ps1|psm1|jar|apk|dll|lnk|hta|html?|xhtml|svg|php|sh)$",
        RegexOption.IGNORE_CASE,
    )

    // Exact parity with `src/uploader.js` `SKIP`
    private val SKIP_PATH_RE = Regex(
        "(^|/)(\\.git|node_modules|__MACOSX|\\.DS_Store|Thumbs\\.db|desktop\\.ini)(/|$)",
        RegexOption.IGNORE_CASE,
    )

    fun sanitizeFileName(rawName: String): String =
        rawName.replace(UNSAFE_NAME_RE, "_")
            .trim()
            .take(MAX_NAME_CHARS)
            .ifEmpty { "file" }

    fun normalizeMimeType(rawMime: String?): String =
        rawMime?.trim()?.takeIf { MIME_RE.matches(it) } ?: "application/octet-stream"

    fun shouldSkipEntry(path: String): Boolean =
        SKIP_PATH_RE.containsMatchIn(path.replace('\\', '/'))

    fun maxBytesForMode(mode: String): Long =
        if (mode == MODE_R2) R2_MAX_FILE_BYTES else D1_MAX_FILE_BYTES

    /**
     * Validates file metadata before creating a remote upload session.
     * Throws [UploadException] with a permanent error code if rejected.
     */
    fun validateFile(
        name: String,
        mimeType: String,
        sizeBytes: Long,
        ownerDeclared: Boolean,
        mode: String = MODE_D1,
    ): String {
        val safeName = sanitizeFileName(name)
        val normalizedMime = normalizeMimeType(mimeType)
        if (BAD_EXT_RE.containsMatchIn(safeName)) {
            throw UploadException(
                code = "bad_ext",
                message = "نوع الملف غير مسموح (ملفات تنفيذية أو صفحات ويب)",
            )
        }
        if (normalizedMime.startsWith("video/") && !ownerDeclared) {
            throw UploadException(
                code = "own_required",
                message = "يلزم الإقرار بأن الفيديو من تصويرك أو تملك حقوقه",
            )
        }
        val limit = maxBytesForMode(mode)
        if (sizeBytes <= 0L) {
            throw UploadException(code = "empty_file", message = "الملف فارغ")
        }
        if (sizeBytes > limit) {
            val mb = limit / (1024L * 1024L)
            throw UploadException(
                code = "quota_exceeded",
                message = "الحد الأقصى للملف $mb ميغابايت",
            )
        }
        return safeName
    }

    fun chunkCount(totalSize: Long, chunkSize: Int = DEFAULT_CHUNK_SIZE): Int {
        require(totalSize > 0L) { "totalSize must be positive" }
        require(chunkSize > 0) { "chunkSize must be positive" }
        return ((totalSize + chunkSize - 1L) / chunkSize).toInt()
    }

    fun expectedChunkSize(
        totalSize: Long,
        chunkSize: Int,
        chunkIndex: Int,
    ): Int {
        val count = chunkCount(totalSize, chunkSize)
        if (chunkIndex !in 0 until count) return 0
        val offset = chunkIndex.toLong() * chunkSize.toLong()
        return minOf(chunkSize.toLong(), totalSize - offset).toInt()
    }

    fun planChunks(
        totalSize: Long,
        chunkSize: Int = DEFAULT_CHUNK_SIZE,
    ): List<ChunkDescriptor> {
        val count = chunkCount(totalSize, chunkSize)
        val list = ArrayList<ChunkDescriptor>(count)
        for (i in 0 until count) {
            val offset = i.toLong() * chunkSize.toLong()
            val expected = minOf(chunkSize.toLong(), totalSize - offset).toInt()
            list.add(ChunkDescriptor(index = i, offset = offset, expectedSize = expected))
        }
        return list
    }

    fun computeSha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val digits = "0123456789abcdef"
        val chars = CharArray(digest.size * 2)
        for (i in digest.indices) {
            val v = digest[i].toInt() and 0xFF
            chars[i * 2] = digits[v ushr 4]
            chars[i * 2 + 1] = digits[v and 0x0F]
        }
        return String(chars)
    }

    fun verifyChunkIntegrity(
        bytes: ByteArray,
        expectedSize: Int,
        expectedSha256Hex: String? = null,
    ): ChunkIntegrityResult {
        if (bytes.size != expectedSize) {
            return ChunkIntegrityResult.SizeMismatch(expected = expectedSize, actual = bytes.size)
        }
        if (!expectedSha256Hex.isNullOrBlank()) {
            val actualHex = computeSha256Hex(bytes)
            if (!actualHex.equals(expectedSha256Hex, ignoreCase = true)) {
                return ChunkIntegrityResult.HashMismatch(
                    expectedHex = expectedSha256Hex.lowercase(),
                    actualHex = actualHex,
                )
            }
        }
        return ChunkIntegrityResult.Valid
    }
}

fun UploadedFileDto.toPostMediaDto(): PostMediaDto = PostMediaDto(
    t = "file",
    id = id,
    name = name,
    type = type,
    size = size,
    mode = mode,
)
