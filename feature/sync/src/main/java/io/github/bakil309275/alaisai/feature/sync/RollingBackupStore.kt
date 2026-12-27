package io.github.bakil309275.alaisai.feature.sync

import io.github.bakil309275.alaisai.core.security.AlaisaiCryptoEngine
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

@Serializable
data class RollingBackupEntry(
    val id: String,
    val fileName: String,
    val createdAtMs: Long,
    val sizeBytes: Long,
    val sha256: String,
    val reason: String = "manual",
)

sealed interface RollingBackupSaveResult {
    data class Saved(val entry: RollingBackupEntry, val prunedCount: Int) : RollingBackupSaveResult
    data class SkippedDuplicate(val existing: RollingBackupEntry) : RollingBackupSaveResult
    data class Rejected(val reason: String) : RollingBackupSaveResult
}

/**
 * Pure-JVM atomic rotating local backup store matching `src/storage.js` rolling snapshot behavior.
 *
 * Security:
 * - Stores strictly non-secret snapshots (never PATs, tokens, cloud keys, or passphrases).
 * - Validates payload classification via [SyncConfigHelper.classifyBackupPayload] and size limit.
 * - Verifies canonical path containment inside [directory] before any read or delete.
 * - Checks SHA-256 in constant time (`MessageDigest.isEqual`) on read to reject tampered snapshots.
 * - Writes both snapshots and `index.json` atomically via temp-then-rename.
 */
class RollingBackupStore(
    private val directory: File,
    private val maxBackups: Int = DEFAULT_MAX_BACKUPS,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = false
        encodeDefaults = true
    },
) {
    private val lock = Any()
    private val indexFile: File
        get() = File(directory, INDEX_FILE_NAME)

    init {
        require(maxBackups in 1..20) { "maxBackups must be between 1 and 20" }
    }

    fun listSnapshots(): List<RollingBackupEntry> = synchronized(lock) {
        if (!directory.exists()) return emptyList()
        val entries = loadIndexLocked()
        val valid = entries.filter { entry ->
            val file = resolveSafeFile(entry.fileName) ?: return@filter false
            file.exists() && file.isFile
        }.sortedByDescending { it.createdAtMs }
        if (valid.size != entries.size) {
            saveIndexLocked(valid)
        }
        valid
    }

    fun saveSnapshot(
        rawJson: String,
        reason: String = "manual",
        nowMs: Long = System.currentTimeMillis(),
    ): RollingBackupSaveResult = synchronized(lock) {
        if (rawJson.isBlank()) {
            return RollingBackupSaveResult.Rejected("ملف النسخة الاحتياطية فارغ")
        }
        val bytes = rawJson.toByteArray(Charsets.UTF_8)
        if (bytes.size > SyncConfigHelper.MAX_BACKUP_BYTES) {
            return RollingBackupSaveResult.Rejected("حجم النسخة يتجاوز الحد المسموح (12 م.ب)")
        }
        if (SyncConfigHelper.classifyBackupPayload(rawJson) == BackupPayloadKind.INVALID) {
            return RollingBackupSaveResult.Rejected("صيغة النسخة الاحتياطية غير صالحة")
        }

        val sha = sha256Hex(bytes)
        val existing = loadIndexLocked().sortedByDescending { it.createdAtMs }
        val latest = existing.firstOrNull()
        if (latest != null && latest.sha256 == sha) {
            val latestFile = resolveSafeFile(latest.fileName)
            if (latestFile != null && latestFile.exists() && latestFile.isFile) {
                return RollingBackupSaveResult.SkippedDuplicate(latest)
            }
        }

        if (!directory.exists()) {
            directory.mkdirs()
        }
        val safeReason = reason.trim().take(48).ifEmpty { "manual" }
        val id = "${nowMs}_${sha.take(12)}"
        val fileName = "snap_${sha.take(16)}_${nowMs}.json"
        val target = resolveSafeFile(fileName)
            ?: return RollingBackupSaveResult.Rejected("تعذّر تحديد مسار آمن للحفظ")

        atomicWriteBytes(target, bytes)

        val newEntry = RollingBackupEntry(
            id = id,
            fileName = fileName,
            createdAtMs = nowMs,
            sizeBytes = bytes.size.toLong(),
            sha256 = sha,
            reason = safeReason,
        )

        val combined = listOf(newEntry) + existing.filterNot { it.id == id || it.fileName == fileName }
        val kept = combined.take(maxBackups)
        val evicted = combined.drop(maxBackups)
        var pruned = 0
        for (old in evicted) {
            val oldFile = resolveSafeFile(old.fileName)
            if (oldFile != null && oldFile.exists() && oldFile.delete()) {
                pruned++
            }
        }
        saveIndexLocked(kept)
        RollingBackupSaveResult.Saved(entry = newEntry, prunedCount = pruned)
    }

    /**
     * Reads and SHA-256 verifies a stored snapshot. Returns `null` if missing, invalid path, or tampered.
     */
    fun readSnapshot(id: String): String? = synchronized(lock) {
        val entry = loadIndexLocked().firstOrNull { it.id == id } ?: return null
        val file = resolveSafeFile(entry.fileName) ?: return null
        if (!file.exists() || !file.isFile) return null
        if (file.length() > SyncConfigHelper.MAX_BACKUP_BYTES.toLong()) return null
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
        val actualDigest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val expectedDigest = runCatching { AlaisaiCryptoEngine.fromHex(entry.sha256) }.getOrNull()
            ?: return null
        if (!MessageDigest.isEqual(actualDigest, expectedDigest)) return null
        return bytes.toString(Charsets.UTF_8)
    }

    fun deleteSnapshot(id: String): Boolean = synchronized(lock) {
        val entries = loadIndexLocked()
        val target = entries.firstOrNull { it.id == id } ?: return false
        val remaining = entries.filterNot { it.id == id }
        val deleted = resolveSafeFile(target.fileName)?.takeIf { it.exists() }?.delete() ?: false
        saveIndexLocked(remaining)
        deleted
    }

    fun clearAll() = synchronized(lock) {
        if (!directory.exists()) return
        for (entry in loadIndexLocked()) {
            resolveSafeFile(entry.fileName)?.takeIf { it.exists() }?.delete()
        }
        if (indexFile.exists()) {
            indexFile.delete()
        }
    }

    private fun resolveSafeFile(fileName: String): File? {
        if (!SAFE_FILE_NAME_RE.matches(fileName)) return null
        val baseCanonical = runCatching { directory.canonicalFile }.getOrNull() ?: return null
        val candidate = runCatching { File(baseCanonical, fileName).canonicalFile }.getOrNull() ?: return null
        val prefix = baseCanonical.path.let { if (it.endsWith(File.separator)) it else it + File.separator }
        return if (candidate.path.startsWith(prefix)) candidate else null
    }

    private fun loadIndexLocked(): List<RollingBackupEntry> {
        if (!indexFile.exists() || !indexFile.isFile || indexFile.length() > MAX_INDEX_BYTES) {
            return emptyList()
        }
        return runCatching {
            json.decodeFromString<List<RollingBackupEntry>>(indexFile.readText(Charsets.UTF_8))
        }.getOrDefault(emptyList())
    }

    private fun saveIndexLocked(entries: List<RollingBackupEntry>) {
        if (!directory.exists()) {
            directory.mkdirs()
        }
        atomicWriteBytes(indexFile, json.encodeToString(entries).toByteArray(Charsets.UTF_8))
    }

    private fun atomicWriteBytes(target: File, bytes: ByteArray) {
        val parent = target.parentFile ?: directory
        if (!parent.exists()) parent.mkdirs()
        val tmp = File(parent, "${target.name}.tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(target)) {
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        }
    }

    private fun sha256Hex(bytes: ByteArray): String =
        AlaisaiCryptoEngine.toHex(MessageDigest.getInstance("SHA-256").digest(bytes))

    companion object {
        const val DEFAULT_MAX_BACKUPS = 5
        private const val INDEX_FILE_NAME = "index.json"
        private const val MAX_INDEX_BYTES = 128 * 1024L
        private val SAFE_FILE_NAME_RE = Regex("^snap_[0-9a-f]{16}_\\d+\\.json$")
    }
}
