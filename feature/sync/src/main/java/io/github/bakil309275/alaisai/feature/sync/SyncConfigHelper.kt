package io.github.bakil309275.alaisai.feature.sync

import io.github.bakil309275.alaisai.core.security.AlaisaiCryptoEngine
import io.github.bakil309275.alaisai.feature.sync.cloud.CloudSecurityPolicy
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

/**
 * Classification of an imported backup JSON payload (`alaisai-backup` v2 encrypted vs plain snapshot).
 */
enum class BackupPayloadKind {
    ENCRYPTED_V2,
    PLAIN_SNAPSHOT,
    INVALID,
}

/**
 * Non-secret local sync metadata persisted outside Room (zero schema migration required).
 * Never stores tokens, PATs, cloud keys, or encryption passphrases.
 */
@Serializable
data class LocalSyncMeta(
    val lastSha: String = "",
    val lastSyncMs: Long = 0L,
    val lastFingerprint: String = "",
    val autoSyncEnabled: Boolean = false,
    val addonShas: Map<String, Map<String, String>> = emptyMap(),
    val lastKnownRemoteSha: String = "",
    val lastConflictAtMs: Long = 0L,
    val lastBackgroundStatus: String = "",
    val lastBackgroundCheckMs: Long = 0L,
)

/**
 * Pure-JVM helpers for GitHub sync validation, encrypted backup classification,
 * Cloud Hub URL/URI checks, and atomic non-secret sync metadata persistence.
 */
object SyncConfigHelper {

    const val MAX_BACKUP_BYTES = 12 * 1024 * 1024
    const val DEFAULT_SYNC_FILE_PATH = "alaisai-backup.json"
    const val CLOUD_PRIMARY_ENCRYPTED_KEY = ".alaisai-primary.json.enc"

    private val CONTROL_CHARS_RE = Regex("[\\u0000-\\u001f\\u007f]")

    private val defaultJson = Json {
        ignoreUnknownKeys = true
        isLenient = false
        encodeDefaults = true
    }

    /**
     * Parses and strictly validates an `"owner/repo"` string against [EncryptedGitHubSyncEngine.OWNER_RE]
     * and [EncryptedGitHubSyncEngine.REPO_RE].
     */
    fun parseOwnerRepo(raw: String): Pair<String, String>? {
        val parts = raw.trim().split('/')
        if (parts.size != 2) return null
        val owner = parts[0].trim()
        val repo = parts[1].trim()
        if (!EncryptedGitHubSyncEngine.OWNER_RE.matches(owner)) return null
        if (!EncryptedGitHubSyncEngine.REPO_RE.matches(repo) || repo == "." || repo == "..") return null
        return owner to repo
    }

    /**
     * Enforces minimum passphrase length (`>= 8`) matching `src/sync.js`.
     */
    fun isValidPassphraseForSync(passphrase: String): Boolean =
        passphrase.length >= EncryptedGitHubSyncEngine.MIN_PASSPHRASE_LENGTH

    /**
     * Classifies backup JSON text before attempting decryption or Room restore.
     */
    fun classifyBackupPayload(rawJson: String): BackupPayloadKind {
        if (rawJson.isBlank()) return BackupPayloadKind.INVALID
        val byteLen = rawJson.toByteArray(Charsets.UTF_8).size
        if (byteLen > MAX_BACKUP_BYTES) return BackupPayloadKind.INVALID
        val obj = runCatching { defaultJson.parseToJsonElement(rawJson).jsonObject }.getOrNull()
            ?: return BackupPayloadKind.INVALID

        val format = obj["format"]?.jsonPrimitive?.content
        val version = obj["version"]?.jsonPrimitive?.intOrNull
        val encrypted = obj["encrypted"]?.jsonPrimitive?.booleanOrNull == true
        if (format == AlaisaiCryptoEngine.BACKUP_FORMAT && version == AlaisaiCryptoEngine.BACKUP_VERSION && encrypted) {
            val hasFields = !obj["salt"]?.jsonPrimitive?.content.isNullOrBlank() &&
                !obj["iv"]?.jsonPrimitive?.content.isNullOrBlank() &&
                !obj["data"]?.jsonPrimitive?.content.isNullOrBlank()
            return if (hasFields) BackupPayloadKind.ENCRYPTED_V2 else BackupPayloadKind.INVALID
        }

        val hasSnapshotArray = obj["shortcuts"] is JsonArray ||
            obj["notes"] is JsonArray ||
            obj["cloudSources"] is JsonArray
        return if (hasSnapshotArray) BackupPayloadKind.PLAIN_SNAPSHOT else BackupPayloadKind.INVALID
    }

    /**
     * Validates a Cloud Hub source URI/URL per source kind:
     * - `"saf_folder"`: Android SAF tree `content://` URI without control chars.
     * - `"webdav"`: `https://` anywhere or `http://` strictly for LAN/loopback (no userinfo).
     * - `"link"` (default): empty or `https://` without userinfo.
     */
    fun isSafeCloudSourceUrl(kind: String, rawUrl: String): Boolean {
        val clean = rawUrl.trim()
        if (CONTROL_CHARS_RE.containsMatchIn(clean)) return false
        return when (kind.trim().lowercase()) {
            "saf_folder" -> clean.startsWith("content://") && clean.length in 11..1024
            "webdav" -> clean.isNotEmpty() && CloudSecurityPolicy.isDavUrlAllowed(clean)
            else -> clean.isEmpty() || CloudSecurityPolicy.isHttpsUrl(clean)
        }
    }

    /**
     * Reads non-secret [LocalSyncMeta], returning defaults cleanly if missing or corrupt.
     */
    fun loadSyncMeta(file: File): LocalSyncMeta {
        if (!file.exists() || !file.isFile || file.length() > 64 * 1024L) return LocalSyncMeta()
        return runCatching {
            defaultJson.decodeFromString(LocalSyncMeta.serializer(), file.readText(Charsets.UTF_8))
        }.getOrDefault(LocalSyncMeta())
    }

    /**
     * Atomically writes non-secret [LocalSyncMeta] via temp-then-rename.
     */
    fun saveSyncMeta(file: File, meta: LocalSyncMeta) {
        val parent = file.parentFile
        if (parent != null && !parent.exists()) {
            parent.mkdirs()
        }
        val tmp = File(parent ?: File("."), "${file.name}.tmp")
        tmp.writeText(defaultJson.encodeToString(meta), Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            if (file.exists()) file.delete()
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }
}
