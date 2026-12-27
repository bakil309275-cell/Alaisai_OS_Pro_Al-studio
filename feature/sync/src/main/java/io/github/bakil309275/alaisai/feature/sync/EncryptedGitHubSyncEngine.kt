package io.github.bakil309275.alaisai.feature.sync

import io.github.bakil309275.alaisai.core.security.AlaisaiCryptoEngine
import io.github.bakil309275.alaisai.core.security.BackupEnvelopeV2
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Sync state machine matching `Sync.STATES` from `src/sync.js`.
 */
enum class SyncState {
    OFF,
    IDLE,
    DIRTY,
    SYNCING,
    BEHIND,
    CONFLICT,
    ERROR,
    OFFLINE,
    LOCKED,
}

/**
 * Non-secret sync configuration. Secrets (`token`, `passphrase`) are held strictly outside
 * this config (persisted via `SecureSessionStore` backed by Android Keystore + Google Tink).
 */
@Serializable
data class GitHubSyncConfig(
    val owner: String,
    val repo: String,
    val branch: String = "main",
    val path: String = "alaisai-backup.json",
    val autoSync: Boolean = false,
    val mirrorAddons: Boolean = false,
    val plainTextAddonsRiskAcknowledged: Boolean = false,
    val lastSha: String = "",
    val lastSyncMs: Long = 0L,
    val lastFingerprint: String = "",
    val addonShas: Map<String, Map<String, String>> = emptyMap(),
)

/**
 * Wire envelope matching `alaisai-cloud` version 1 in `src/sync.js`.
 */
@Serializable
data class AlaisaiCloudDocument(
    val format: String = SyncModuleContract.CLOUD_FORMAT,
    val version: Int = SyncModuleContract.CLOUD_VERSION,
    val updatedAt: String,
    val appVersion: String = SyncModuleContract.BASELINE_APP_VERSION,
    val enc: BackupEnvelopeV2,
)

data class RemoteSyncFile(
    val sha: String,
    val text: String,
)

data class SyncRepoTestResult(
    val fullName: String,
    val isPrivate: Boolean,
    val warnings: List<String>,
)

sealed interface SyncPushOutcome {
    data class Pushed(val newSha: String, val fingerprint: String, val updatedConfig: GitHubSyncConfig) : SyncPushOutcome
    data class Conflict(val remote: RemoteSyncFile?) : SyncPushOutcome
}

data class SyncPullPreview(
    val remoteSha: String,
    val document: AlaisaiCloudDocument,
    val decryptedPayloadJson: String,
)

/**
 * Encrypted GitHub Contents API sync engine matching `src/sync.js` (baseline 2.30.0).
 *
 * Uses [AlaisaiCryptoEngine.encryptBackup] / [AlaisaiCryptoEngine.decryptBackup] (`alaisai-backup` v2,
 * PBKDF2-SHA256 600,000 iterations + AES-256-GCM off the main thread) wrapped in `alaisai-cloud` v1.
 */
class EncryptedGitHubSyncEngine(
    private val transport: GitHubHttpTransport,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = false
        encodeDefaults = true
    },
    private val nowIsoProvider: () -> String = {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())
    },
    private val nowMsProvider: () -> Long = { System.currentTimeMillis() },
) {

    @Serializable
    private data class PutContentRequest(
        val message: String,
        val content: String,
        val branch: String,
        val sha: String? = null,
    )

    @Serializable
    private data class PutContentResponse(
        val content: PutContentFile,
    )

    @Serializable
    private data class PutContentFile(
        val sha: String,
    )

    /**
     * Exact parity with `setup().validate` in `src/sync.js`.
     * Returns `null` when valid, or an Arabic validation error message.
     */
    fun validateSetup(
        owner: String,
        repo: String,
        branch: String,
        path: String,
        token: String?,
        passphrase: String?,
    ): String? {
        if (!OWNER_RE.matches(owner)) return "اسم المستخدم غير صالح"
        if (!REPO_RE.matches(repo) || repo == "." || repo == "..") return "اسم المستودع غير صالح"
        if (!BRANCH_RE.matches(branch) || ".." in branch || branch.startsWith('/') || branch.endsWith('/')) {
            return "اسم الفرع غير صالح"
        }
        if (!PATH_RE.matches(path) || ".." in path || path.endsWith('/')) return "مسار الملف غير صالح"
        if (!token.isNullOrEmpty() && !TOKEN_RE.matches(token.trim())) return "صيغة الرمز غير صحيحة"
        if (!passphrase.isNullOrEmpty() && passphrase.length < MIN_PASSPHRASE_LENGTH) {
            return "عبارة التشفير يجب ألا تقل عن 8 أحرف"
        }
        return null
    }

    /**
     * Computes the exact SHA-256 hex fingerprint over serialized sync payload JSON.
     */
    fun computeFingerprint(payloadDataJson: String): String =
        GitHubApiSupport.computeSha256Hex(payloadDataJson)

    /**
     * Tests repo accessibility, privacy warning, push permission, and branch existence.
     */
    suspend fun testConnection(config: GitHubSyncConfig, token: String): SyncRepoTestResult {
        val base = GitHubApiSupport.repoBasePath(config.owner, config.repo)
        val infoRes = GitHubApiSupport.callGitHub(transport, token, base)
        if (infoRes.statusCode == 404) {
            throw SyncException("repo", "المستودع غير موجود أو الرمز لا يصل إليه", 404)
        }
        if (!infoRes.isSuccessful) {
            throw SyncException("http", "GitHub أعاد الخطأ ${infoRes.statusCode}", infoRes.statusCode)
        }
        val info = json.parseToJsonElement(infoRes.body).jsonObject
        val fullName = info["full_name"]?.jsonPrimitive?.content ?: "${config.owner}/${config.repo}"
        val isPrivate = info["private"]?.jsonPrimitive?.booleanOrNull == true
        val warnings = mutableListOf<String>()
        if (!isPrivate) {
            warnings.add("المستودع عام! النسخة مشفّرة لكن يُنصح بمستودع خاص.")
        }
        val permissions = info["permissions"] as? JsonObject
        if (permissions != null && permissions["push"]?.jsonPrimitive?.booleanOrNull == false) {
            throw SyncException("forbidden", "الرمز يقرأ فقط: يلزم Contents: Read and write", 403)
        }

        val branchRes = GitHubApiSupport.callGitHub(
            transport,
            token,
            "$base/branches/${GitHubApiSupport.encodeSegment(config.branch)}",
        )
        if (branchRes.statusCode == 404) {
            throw SyncException("branch", "الفرع «${config.branch}» غير موجود.", 404)
        }
        if (!branchRes.isSuccessful) {
            throw SyncException("http", "GitHub أعاد الخطأ ${branchRes.statusCode}", branchRes.statusCode)
        }
        return SyncRepoTestResult(fullName = fullName, isPrivate = isPrivate, warnings = warnings)
    }

    /**
     * Fetches the remote encrypted file content, or returns `null` when the file does not exist yet.
     */
    suspend fun fetchRemoteFile(config: GitHubSyncConfig, token: String): RemoteSyncFile? {
        val base = GitHubApiSupport.repoBasePath(config.owner, config.repo)
        val encodedPath = GitHubApiSupport.encodePath(config.path)
        val encodedBranch = GitHubApiSupport.encodeSegment(config.branch)
        val res = GitHubApiSupport.callGitHub(
            transport,
            token,
            "$base/contents/$encodedPath?ref=$encodedBranch",
        )
        if (res.statusCode == 404) {
            // Confirm repo itself is reachable (throws if missing/inaccessible).
            val repoRes = GitHubApiSupport.callGitHub(transport, token, base)
            if (repoRes.statusCode == 404) {
                throw SyncException("repo", "المستودع غير موجود أو الرمز لا يصل إليه", 404)
            }
            if (!repoRes.isSuccessful) {
                throw SyncException("http", "GitHub أعاد الخطأ ${repoRes.statusCode}", repoRes.statusCode)
            }
            return null
        }
        if (!res.isSuccessful) {
            throw SyncException("http", "GitHub أعاد الخطأ ${res.statusCode}", res.statusCode)
        }

        val element = json.parseToJsonElement(res.body)
        if (element is JsonArray) {
            throw SyncException("path", "المسار المحدد مجلد وليس ملفاً")
        }
        val obj = element.jsonObject
        val type = obj["type"]?.jsonPrimitive?.content
        if (type != "file") {
            throw SyncException("path", "المسار المحدد مجلد وليس ملفاً")
        }
        val sha = obj["sha"]?.jsonPrimitive?.content
            ?: throw SyncException("bad", "استجابة GitHub تفتقد SHA")
        val encoding = obj["encoding"]?.jsonPrimitive?.content
        val rawContent = obj["content"]?.jsonPrimitive?.content

        val text = if (encoding == "base64" && !rawContent.isNullOrEmpty()) {
            val cleaned = rawContent.replace(WHITESPACE_RE, "")
            AlaisaiCryptoEngine.decodeBase64(cleaned).toString(Charsets.UTF_8)
        } else {
            val rawRes = GitHubApiSupport.callGitHub(
                transport = transport,
                token = token,
                path = "$base/contents/$encodedPath?ref=$encodedBranch",
                accept = "application/vnd.github.raw+json",
            )
            if (!rawRes.isSuccessful) {
                throw SyncException("http", "GitHub أعاد الخطأ ${rawRes.statusCode}", rawRes.statusCode)
            }
            rawRes.body
        }
        return RemoteSyncFile(sha = sha, text = text)
    }

    /**
     * Checks local fingerprint against remote SHA to classify the sync state cleanly.
     */
    suspend fun checkState(
        config: GitHubSyncConfig,
        token: String,
        localPayloadDataJson: String,
    ): SyncState {
        if (token.isBlank()) return SyncState.LOCKED
        val remote = fetchRemoteFile(config, token)
        val localFp = computeFingerprint(localPayloadDataJson)
        val localDirty = localFp != config.lastFingerprint
        return when {
            remote == null -> if (localDirty || config.lastSha.isEmpty()) SyncState.DIRTY else SyncState.IDLE
            remote.sha == config.lastSha -> if (localDirty) SyncState.DIRTY else SyncState.IDLE
            localDirty -> SyncState.CONFLICT
            else -> SyncState.BEHIND
        }
    }

    /**
     * Encrypts and uploads [payloadJson] in an `alaisai-cloud` v1 envelope.
     * Detects remote SHA mismatch (conflict) unless [force] is `true`.
     */
    suspend fun push(
        config: GitHubSyncConfig,
        token: String,
        passphrase: String,
        payloadJson: String,
        payloadDataJsonForFingerprint: String = payloadJson,
        force: Boolean = false,
        iterations: Int = AlaisaiCryptoEngine.PBKDF2_ITERATIONS,
    ): SyncPushOutcome {
        if (token.isBlank() || passphrase.isBlank()) {
            throw SyncException("locked", "أعد إدخال الرمز وعبارة التشفير من إعدادات المزامنة")
        }
        val remote = fetchRemoteFile(config, token)
        if (remote != null && !force && remote.sha != config.lastSha) {
            return SyncPushOutcome.Conflict(remote)
        }

        val fingerprint = computeFingerprint(payloadDataJsonForFingerprint)
        val envelope = AlaisaiCryptoEngine.encryptBackup(
            plaintext = payloadJson,
            passphrase = passphrase,
            iterations = iterations,
        )
        val cloudDoc = AlaisaiCloudDocument(
            format = SyncModuleContract.CLOUD_FORMAT,
            version = SyncModuleContract.CLOUD_VERSION,
            updatedAt = nowIsoProvider(),
            appVersion = SyncModuleContract.BASELINE_APP_VERSION,
            enc = envelope,
        )
        val encodedDoc = json.encodeToString(cloudDoc)
        val base64Content = AlaisaiCryptoEngine.encodeBase64(encodedDoc.toByteArray(Charsets.UTF_8))

        val reqBody = json.encodeToString(
            PutContentRequest(
                message = "Alaisai backup ${cloudDoc.updatedAt}",
                content = base64Content,
                branch = config.branch,
                sha = remote?.sha,
            ),
        )
        val base = GitHubApiSupport.repoBasePath(config.owner, config.repo)
        val encodedPath = GitHubApiSupport.encodePath(config.path)
        val putRes = GitHubApiSupport.callGitHub(
            transport = transport,
            token = token,
            path = "$base/contents/$encodedPath",
            method = "PUT",
            body = reqBody,
        )
        if (putRes.statusCode == 409 || putRes.statusCode == 422) {
            return SyncPushOutcome.Conflict(remote)
        }
        if (putRes.statusCode == 404) {
            throw SyncException("branch", "تعذّر الكتابة: تحقق من اسم الفرع والمستودع", 404)
        }
        if (!putRes.isSuccessful) {
            throw SyncException("http", "GitHub أعاد الخطأ ${putRes.statusCode}", putRes.statusCode)
        }
        val parsed = json.decodeFromString(PutContentResponse.serializer(), putRes.body)
        val newSha = parsed.content.sha
        val updatedConfig = config.copy(
            lastSha = newSha,
            lastSyncMs = nowMsProvider(),
            lastFingerprint = fingerprint,
        )
        return SyncPushOutcome.Pushed(
            newSha = newSha,
            fingerprint = fingerprint,
            updatedConfig = updatedConfig,
        )
    }

    /**
     * Fetches and decrypts the remote `alaisai-cloud` v1 document for preview without modifying local data.
     */
    suspend fun fetchAndDecryptRemote(
        config: GitHubSyncConfig,
        token: String,
        passphrase: String,
    ): SyncPullPreview {
        if (token.isBlank() || passphrase.isBlank()) {
            throw SyncException("locked", "أعد إدخال الرمز وعبارة التشفير")
        }
        val remote = fetchRemoteFile(config, token)
            ?: throw SyncException("none", "لا توجد نسخة في السحابة بعد")

        val doc = runCatching {
            json.decodeFromString(AlaisaiCloudDocument.serializer(), remote.text)
        }.getOrElse {
            throw SyncException("bad", "ملف السحابة تالف")
        }
        if (doc.format != SyncModuleContract.CLOUD_FORMAT || doc.version != SyncModuleContract.CLOUD_VERSION) {
            throw SyncException("bad", "الملف في المستودع ليس نسخة Alaisai")
        }
        val decrypted = try {
            AlaisaiCryptoEngine.decryptBackup(doc.enc, passphrase)
        } catch (_: Throwable) {
            throw SyncException("pass", "عبارة التشفير خاطئة أو الملف تالف")
        }
        return SyncPullPreview(
            remoteSha = remote.sha,
            document = doc,
            decryptedPayloadJson = decrypted,
        )
    }

    companion object {
        const val MIN_PASSPHRASE_LENGTH = 8

        val OWNER_RE = Regex("^[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})$")
        val REPO_RE = Regex("^[\\w.-]{1,100}$")
        val BRANCH_RE = Regex("^[\\w./-]{1,100}$")
        val PATH_RE = Regex("^[\\w][\\w./-]{0,149}$")
        val TOKEN_RE = Regex("^[\\w-]{20,255}$")
        private val WHITESPACE_RE = Regex("\\s+")
    }
}
