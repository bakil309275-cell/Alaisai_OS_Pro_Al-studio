package io.github.bakil309275.alaisai.feature.sync.mirror

import io.github.bakil309275.alaisai.core.security.AlaisaiCryptoEngine
import io.github.bakil309275.alaisai.core.security.BackupEnvelopeV2
import io.github.bakil309275.alaisai.feature.sync.SyncException
import io.github.bakil309275.alaisai.feature.sync.cloud.CloudProviderType
import io.github.bakil309275.alaisai.feature.sync.cloud.MultiCloudHub
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Primary / Mirror storage policy matching `src/mirror.js`:
 * - `MIRROR`: auto-pushes backup payloads (4s debounce, 60s retry) to the chosen durable source.
 * - `PRIMARY`: mirrors AND offers restore on startup if remote timestamp is newer (`> local + 2s`).
 * - Encryption: optional `alaisai-backup` v2 (PBKDF2 600k + AES-256-GCM) via [AlaisaiCryptoEngine],
 *   mandatory for `ACLOUD` (`Alaisai Cloud`).
 * - Secret hygiene: strips access tokens / session keys before serializing payloads.
 * - Rejects non-durable sources (`LOCAL` / `LINK`).
 */
enum class MirrorMode {
    MIRROR,
    PRIMARY,
}

enum class MirrorSyncStatus {
    OFF,
    OK,
    BUSY,
    WAIT_OFFLINE,
    ERROR,
}

data class MirrorConfig(
    val sourceId: String,
    val sourceType: CloudProviderType,
    val mode: MirrorMode = MirrorMode.MIRROR,
    val encrypted: Boolean = false,
    val dirty: Boolean = false,
    val lastSyncedAtMs: Long = 0L,
    val lastRef: String? = null,
)

@Serializable
data class MirrorPayloadEnvelope(
    val v: Int = 1,
    val t: Long,
    val data: Map<String, String>,
)

data class RemoteMirrorCandidate(
    val ref: String,
    val timestampMs: Long,
    val data: Map<String, String>,
)

sealed class MirrorStartupDecision {
    data object None : MirrorStartupDecision()
    data object PushDirty : MirrorStartupDecision()
    data object PushInitial : MirrorStartupDecision()
    data class OfferRestore(val candidate: RemoteMirrorCandidate) : MirrorStartupDecision()
    data object UpToDate : MirrorStartupDecision()
}

object MirrorPolicyRules {
    const val BASE_FILENAME = ".alaisai-primary.json"
    const val ENCRYPTED_FILENAME = ".alaisai-primary.json.enc"
    const val DEBOUNCE_MS = 4_000L
    const val RETRY_DELAY_MS = 60_000L
    const val STARTUP_CLOCK_SKEW_MS = 2_000L
    const val MIN_PASSWORD_LENGTH = 6

    private val DURABLE_TYPES = setOf(
        CloudProviderType.WEBDAV,
        CloudProviderType.ACLOUD,
        CloudProviderType.GDRIVE,
        CloudProviderType.SAF_FOLDER,
    )

    private val FORBIDDEN_SECRET_KEYS = setOf(
        "token", "access_token", "refresh_token", "auth_token", "session_token",
        "owner_key", "cloud_key", "github_pat", "pat", "primsec", "api_key", "secret",
    )

    fun fileName(encrypted: Boolean): String =
        if (encrypted) ENCRYPTED_FILENAME else BASE_FILENAME

    fun isMatchingRemoteFile(name: String, encrypted: Boolean): Boolean {
        val exact = fileName(encrypted)
        if (name == exact) return true
        return name.startsWith(".alaisai-primary") &&
            if (encrypted) name.endsWith(".enc") else name.endsWith(".json")
    }

    fun isDurableSource(type: CloudProviderType): Boolean = type in DURABLE_TYPES

    fun validateConfig(config: MirrorConfig, passphrase: String?) {
        if (!isDurableSource(config.sourceType)) {
            throw SyncException(
                code = "mirror_source_not_durable",
                message = "هذا المصدر لا يحمي بياناتك عند المسح؛ اختر مجلداً على الجهاز أو WebDAV أو Google Drive أو العيسائي كلاود",
            )
        }
        if (config.sourceType == CloudProviderType.ACLOUD && !config.encrypted) {
            throw SyncException(
                code = "mirror_encryption_required",
                message = "نسخ العيسائي كلاود تُشفَّر بكلمة مرور إلزامياً (6 أحرف فأكثر)",
            )
        }
        if (config.encrypted && passphrase != null && passphrase.length < MIN_PASSWORD_LENGTH) {
            throw SyncException(
                code = "mirror_password_too_short",
                message = "كلمة المرور 6 أحرف فأكثر",
            )
        }
    }

    /**
     * Strips sensitive keys (tokens, PATs, owner/cloud keys, `primsec`) so secrets never leave the device.
     */
    fun stripSecrets(raw: Map<String, String>): Map<String, String> =
        raw.filterKeys { key ->
            val lower = key.trim().lowercase()
            lower !in FORBIDDEN_SECRET_KEYS &&
                !lower.endsWith("_token") &&
                !lower.endsWith("_secret") &&
                !lower.endsWith("_pat")
        }
}

class MirrorPolicyEngine(
    private val hub: MultiCloudHub,
    private val iterations: Int = AlaisaiCryptoEngine.PBKDF2_ITERATIONS,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    @Volatile
    var status: MirrorSyncStatus = MirrorSyncStatus.OFF
        private set

    @Volatile
    var lastError: String = ""
        private set

    /**
     * Serializes (and optionally encrypts using `alaisai-backup` v2) a secret-stripped snapshot.
     */
    suspend fun buildPayloadBytes(
        rawData: Map<String, String>,
        encrypted: Boolean,
        passphrase: String?,
        nowMs: Long = System.currentTimeMillis(),
    ): ByteArray {
        val sanitized = MirrorPolicyRules.stripSecrets(rawData)
        val envelope = MirrorPayloadEnvelope(v = 1, t = nowMs, data = sanitized)
        val plainJson = json.encodeToString(envelope)
        if (!encrypted) {
            return plainJson.toByteArray(Charsets.UTF_8)
        }
        if (passphrase.isNullOrBlank()) {
            throw SyncException("mirror_password_missing", "كلمة المرور غير متاحة")
        }
        if (passphrase.length < MirrorPolicyRules.MIN_PASSWORD_LENGTH) {
            throw SyncException("mirror_password_too_short", "كلمة المرور 6 أحرف فأكثر")
        }
        val encryptedEnvelope = AlaisaiCryptoEngine.encryptBackup(
            plaintext = plainJson,
            passphrase = passphrase,
            iterations = iterations,
        )
        return json.encodeToString(encryptedEnvelope).toByteArray(Charsets.UTF_8)
    }

    /**
     * Pushes current snapshot to the configured durable source and removes the replaced remote ref.
     */
    suspend fun push(
        config: MirrorConfig,
        rawData: Map<String, String>,
        passphrase: String?,
        isOnline: Boolean,
        force: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
    ): MirrorConfig {
        MirrorPolicyRules.validateConfig(config, passphrase)
        if (!force && !config.dirty) return config

        if (!isOnline && config.sourceType != CloudProviderType.SAF_FOLDER) {
            status = MirrorSyncStatus.WAIT_OFFLINE
            return config
        }

        status = MirrorSyncStatus.BUSY
        lastError = ""
        return try {
            val bytes = buildPayloadBytes(rawData, config.encrypted, passphrase, nowMs)
            val result = hub.put(
                name = MirrorPolicyRules.fileName(config.encrypted),
                bytes = bytes,
                contentType = "application/json",
                preferredSourceId = config.sourceId,
            )
            val oldRef = config.lastRef
            if (!oldRef.isNullOrBlank() && oldRef != result.ref) {
                runCatching { hub.delete(config.sourceId, oldRef) }
            }
            status = MirrorSyncStatus.OK
            config.copy(
                dirty = false,
                lastSyncedAtMs = nowMs,
                lastRef = result.ref,
            )
        } catch (t: Throwable) {
            status = MirrorSyncStatus.ERROR
            lastError = t.message ?: "تعذّر النسخ"
            throw t
        }
    }

    /**
     * Reads newest valid remote mirror snapshot, skipping corrupt entries without failing early.
     */
    suspend fun fetchRemote(
        sourceId: String,
        encrypted: Boolean,
        passphrase: String?,
    ): RemoteMirrorCandidate? {
        val candidates = hub.list(sourceId)
            .filter { MirrorPolicyRules.isMatchingRemoteFile(it.name, encrypted) }
            .sortedByDescending { it.modifiedAtMs }

        if (candidates.isEmpty()) return null

        var sawAny = false
        for (item in candidates) {
            sawAny = true
            val rawText = runCatching {
                hub.get(sourceId, item.ref).toString(Charsets.UTF_8)
            }.getOrNull() ?: continue

            val payloadJson = if (encrypted) {
                val backupEnv = runCatching { json.decodeFromString<BackupEnvelopeV2>(rawText) }.getOrNull()
                    ?: continue
                if (passphrase.isNullOrBlank()) {
                    throw SyncException("mirror_password_required", "نسخة مشفّرة: كلمة المرور مطلوبة")
                }
                try {
                    AlaisaiCryptoEngine.decryptBackup(backupEnv, passphrase)
                } catch (_: Throwable) {
                    throw SyncException("mirror_wrong_password", "كلمة المرور خاطئة")
                }
            } else {
                rawText
            }

            val parsed = runCatching { json.decodeFromString<MirrorPayloadEnvelope>(payloadJson) }.getOrNull()
                ?: continue
            return RemoteMirrorCandidate(
                ref = item.ref,
                timestampMs = parsed.t,
                data = MirrorPolicyRules.stripSecrets(parsed.data),
            )
        }

        if (sawAny) {
            throw SyncException("mirror_invalid_file", "ملف غير صالح")
        }
        return null
    }

    /**
     * Startup evaluation matching `Mirror.startup()` in `src/mirror.js`.
     */
    suspend fun evaluateStartup(
        config: MirrorConfig?,
        passphrase: String?,
        isOnline: Boolean,
    ): MirrorStartupDecision {
        if (config == null) return MirrorStartupDecision.None
        if (config.dirty) return MirrorStartupDecision.PushDirty
        if (config.mode != MirrorMode.PRIMARY) return MirrorStartupDecision.None
        if (!isOnline && config.sourceType != CloudProviderType.SAF_FOLDER) {
            return MirrorStartupDecision.None
        }

        val remote = runCatching { fetchRemote(config.sourceId, config.encrypted, passphrase) }.getOrNull()
            ?: return MirrorStartupDecision.PushInitial

        return if (remote.timestampMs > config.lastSyncedAtMs + MirrorPolicyRules.STARTUP_CLOCK_SKEW_MS) {
            MirrorStartupDecision.OfferRestore(remote)
        } else {
            MirrorStartupDecision.UpToDate
        }
    }
}
