package io.github.bakil309275.alaisai.feature.sync

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

/**
 * Persisted checkpoint for chunked GitFlash uploads (GitHub, Alaisai Cloud, or future targets).
 *
 * Never stores secrets (no PAT, no Cloud API key, no OAuth tokens).
 * Only records non-sensitive target metadata and exact relative paths already saved remotely
 * so interrupted uploads can safely resume without re-uploading completed batches.
 */
@Serializable
data class UploadProgressCheckpoint(
    val id: String,
    val dest: String,
    val targetLabel: String,
    val rootPath: String = "",
    val chunkSize: Int = GitFlashEngine.DEFAULT_CONCURRENCY,
    val totalFiles: Int = 0,
    val completedPaths: Set<String> = emptySet(),
    val lastCommitSha: String? = null,
    val lastChunk: Int = 0,
    val totalChunks: Int = 0,
    val status: String = STATUS_IN_PROGRESS,
    val errorMessage: String? = null,
    val updatedAtMs: Long = 0L,
) {
    val completedCount: Int get() = completedPaths.size

    companion object {
        const val DEST_GITHUB = "github"
        const val DEST_CLOUD = "cloud"
        const val DEST_GDRIVE = "gdrive"
        const val DEST_WEBDAV = "webdav"
        const val DEST_SAF = "saf"
        const val STATUS_IN_PROGRESS = "in_progress"
        const val STATUS_PAUSED = "paused"
        const val STATUS_FAILED = "failed"
    }
}

@Serializable
private data class UploadProgressFile(
    val version: Int = 1,
    val checkpoints: List<UploadProgressCheckpoint> = emptyList(),
)

/**
 * Pure-JVM atomic JSON store for resumable upload checkpoints across GitHub & Alaisai Cloud.
 */
class UploadProgressStore(
    private val file: File,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    private val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    },
) {
    private val lock = Any()

    fun loadAll(): List<UploadProgressCheckpoint> = synchronized(lock) {
        readFileUnsafe().checkpoints.sortedByDescending { it.updatedAtMs }
    }

    fun find(id: String): UploadProgressCheckpoint? = synchronized(lock) {
        readFileUnsafe().checkpoints.firstOrNull { it.id == id }
    }

    fun findForTarget(
        dest: String,
        targetLabel: String,
        rootPath: String = "",
    ): UploadProgressCheckpoint? = find(buildCheckpointId(dest, targetLabel, rootPath))

    /**
     * Atomically appends [newlySavedPaths] to the checkpoint for `(dest, targetLabel, rootPath)`.
     */
    fun recordBatchSaved(
        dest: String,
        targetLabel: String,
        rootPath: String,
        chunkSize: Int,
        totalFiles: Int,
        newlySavedPaths: Collection<String>,
        lastChunk: Int,
        totalChunks: Int,
        lastCommitSha: String? = null,
    ): UploadProgressCheckpoint = synchronized(lock) {
        val id = buildCheckpointId(dest, targetLabel, rootPath)
        val current = readFileUnsafe().checkpoints.toMutableList()
        val existing = current.firstOrNull { it.id == id }
        val mergedPaths = LinkedHashSet<String>()
        if (existing != null) mergedPaths.addAll(existing.completedPaths)
        mergedPaths.addAll(newlySavedPaths.filter { it.isNotBlank() })

        val updated = UploadProgressCheckpoint(
            id = id,
            dest = dest,
            targetLabel = targetLabel.trim(),
            rootPath = normalizeRoot(rootPath),
            chunkSize = chunkSize.coerceIn(1, 40),
            totalFiles = maxOf(totalFiles, mergedPaths.size),
            completedPaths = mergedPaths,
            lastCommitSha = lastCommitSha ?: existing?.lastCommitSha,
            lastChunk = maxOf(lastChunk, existing?.lastChunk ?: 0),
            totalChunks = maxOf(totalChunks, existing?.totalChunks ?: 0),
            status = UploadProgressCheckpoint.STATUS_IN_PROGRESS,
            errorMessage = null,
            updatedAtMs = nowMs(),
        )
        current.removeAll { it.id == id }
        current.add(updated)
        writeFileUnsafe(UploadProgressFile(checkpoints = current.takeLast(MAX_CHECKPOINTS)))
        updated
    }

    fun markStatus(
        dest: String,
        targetLabel: String,
        rootPath: String,
        status: String,
        errorMessage: String? = null,
        totalFiles: Int? = null,
        chunkSize: Int? = null,
    ): UploadProgressCheckpoint? = synchronized(lock) {
        val id = buildCheckpointId(dest, targetLabel, rootPath)
        val current = readFileUnsafe().checkpoints.toMutableList()
        val existing = current.firstOrNull { it.id == id } ?: return@synchronized null
        val updated = existing.copy(
            status = status,
            errorMessage = errorMessage,
            totalFiles = totalFiles?.let { maxOf(it, existing.completedPaths.size) } ?: existing.totalFiles,
            chunkSize = chunkSize?.coerceIn(1, 40) ?: existing.chunkSize,
            updatedAtMs = nowMs(),
        )
        current.removeAll { it.id == id }
        current.add(updated)
        writeFileUnsafe(UploadProgressFile(checkpoints = current))
        updated
    }

    fun clear(id: String) = synchronized(lock) {
        val current = readFileUnsafe().checkpoints.toMutableList()
        val changed = current.removeAll { it.id == id }
        if (changed) {
            writeFileUnsafe(UploadProgressFile(checkpoints = current))
        }
    }

    fun clearForTarget(dest: String, targetLabel: String, rootPath: String = "") {
        clear(buildCheckpointId(dest, targetLabel, rootPath))
    }

    private fun readFileUnsafe(): UploadProgressFile {
        if (!file.exists()) return UploadProgressFile()
        return runCatching {
            val raw = file.readText(Charsets.UTF_8)
            if (raw.isBlank()) UploadProgressFile() else json.decodeFromString(UploadProgressFile.serializer(), raw)
        }.getOrDefault(UploadProgressFile())
    }

    private fun writeFileUnsafe(data: UploadProgressFile) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(json.encodeToString(UploadProgressFile.serializer(), data), Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.writeText(json.encodeToString(UploadProgressFile.serializer(), data), Charsets.UTF_8)
            tmp.delete()
        }
    }

    companion object {
        private const val MAX_CHECKPOINTS = 20

        fun normalizeRoot(rootPath: String): String =
            rootPath.trim().replace('\\', '/').trim('/')

        fun buildCheckpointId(dest: String, targetLabel: String, rootPath: String = ""): String {
            val raw = "${dest.trim().lowercase()}|${targetLabel.trim().lowercase()}|${normalizeRoot(rootPath)}"
            val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
            return digest.take(12).joinToString("") { "%02x".format(it) }
        }
    }
}
