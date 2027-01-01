package io.github.bakil309275.alaisai.core.security

import android.content.Context
import android.os.Looper
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStoreException
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

private val Context.alaisaiSecureDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "alaisai_secure_session_ds",
)

@Serializable
data class WebDavCredentialRecord(
    val username: String,
    val password: String,
)

/**
 * Hardware-backed encrypted credential store powered by:
 * - **Android Keystore** (`android-keystore://alaisai_tink_master_key`)
 * - **Google Tink AEAD** (`AES256_GCM`)
 * - **Jetpack DataStore Preferences** (all values encrypted with key-bound AAD)
 *
 * Strictly preserves existing storage identifiers, keyset names, and AAD values for full
 * backward compatibility with previously encrypted data. Never wipes user data, auth tokens,
 * or keyset prefs automatically when Keystore or disk errors occur.
 *
 * Strictly excluded from Android auto-backup and device transfer (`allowBackup="false"`,
 * `data_extraction_rules.xml`, `backup_rules.xml`). Never logs tokens, keys, passwords, or hashes.
 */
@Singleton
class SecureSessionStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val dataStore: DataStore<Preferences> = context.alaisaiSecureDataStore
    private val json = Json { ignoreUnknownKeys = true }
    private val secureRandom = SecureRandom()
    private val aeadInitLock = Any()

    @Volatile
    private var aeadInstance: Aead? = null

    private val engine = SessionStoreEngine(
        knownKeys = KNOWN_KEYS,
        cipherProvider = { createOrGetCipher() },
        storage = object : SessionStorageBackend {
            override suspend fun readAll(keys: Collection<String>): Map<String, String> {
                val snapshot = dataStore.data.first()
                val out = LinkedHashMap<String, String>()
                for (keyName in keys) {
                    val encoded = snapshot[stringPreferencesKey(keyName)] ?: continue
                    out[keyName] = encoded
                }
                return out
            }

            override suspend fun writeBatch(updates: Map<String, String?>) {
                dataStore.edit { prefs ->
                    for ((keyName, encodedValue) in updates) {
                        val prefKey = stringPreferencesKey(keyName)
                        if (encodedValue == null) {
                            prefs.remove(prefKey)
                        } else {
                            prefs[prefKey] = encodedValue
                        }
                    }
                }
            }
        },
        mainThreadCheck = { isMainThreadSafe() },
        initErrorClassifier = { err -> classifyKeystoreError(err) },
    )

    val status: StateFlow<SessionStoreStatus> = engine.status

    init {
        // Eagerly hydrate off the main thread so startup UI never blocks on DataStore/Keystore IO.
        engine.startPreload()
    }

    private fun isMainThreadSafe(): Boolean = runCatching {
        Looper.getMainLooper()?.thread === Thread.currentThread()
    }.getOrDefault(false)

    private fun classifyKeystoreError(err: Throwable): SessionStoreHealth {
        val message = err.message.orEmpty().lowercase()
        return when {
            err is KeyStoreException || message.contains("keystore") ->
                SessionStoreHealth.KEYSTORE_UNAVAILABLE
            err is GeneralSecurityException &&
                (message.contains("keyset") || message.contains("decrypt") || message.contains("invalid")) ->
                SessionStoreHealth.KEYSET_CORRUPTED
            err is IOException -> SessionStoreHealth.KEYSET_CORRUPTED
            else -> SessionStoreHealth.KEYSTORE_UNAVAILABLE
        }
    }

    private fun createOrGetCipher(): SessionCipher {
        val aead = aeadInstance ?: synchronized(aeadInitLock) {
            aeadInstance ?: run {
                AeadConfig.register()
                // Never delete TINK_PREFS_NAME or rotate the master key automatically on error.
                val created = AndroidKeysetManager.Builder()
                    .withSharedPref(context, TINK_KEYSET_NAME, TINK_PREFS_NAME)
                    .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
                    .withMasterKeyUri(MASTER_KEY_URI)
                    .build()
                    .keysetHandle
                    .getPrimitive(RegistryConfiguration.get(), Aead::class.java)
                aeadInstance = created
                created
            }
        }
        return object : SessionCipher {
            override fun encrypt(aadKey: String, plaintext: String): String {
                val cipherBytes = aead.encrypt(
                    plaintext.toByteArray(Charsets.UTF_8),
                    aadKey.toByteArray(Charsets.UTF_8),
                )
                return AlaisaiCryptoEngine.encodeBase64(cipherBytes)
            }

            override fun decrypt(aadKey: String, encoded: String): String {
                val cipherBytes = AlaisaiCryptoEngine.decodeBase64(encoded)
                val plainBytes = aead.decrypt(cipherBytes, aadKey.toByteArray(Charsets.UTF_8))
                return String(plainBytes, Charsets.UTF_8)
            }
        }
    }

    suspend fun preloadAsync() {
        engine.awaitHydrated()
    }

    suspend fun awaitHydrated() {
        engine.awaitHydrated()
    }

    suspend fun flush(): Boolean = engine.flush()

    suspend fun retryRecovery(): SessionStoreStatus {
        synchronized(aeadInitLock) {
            aeadInstance = null
        }
        val status = engine.retryRecovery()
        if (engine.getPendingWriteCount() > 0) {
            engine.flush()
        }
        return status
    }

    fun isHealthy(): Boolean = engine.status.value.isHealthy

    private fun readString(keyName: String): String? = engine.readString(keyName)

    private fun writeString(keyName: String, value: String?) {
        engine.writeString(keyName, value)
    }

    private suspend fun writeStringAndPersist(
        keyName: String,
        value: String?,
        allowOverwriteLocked: Boolean = false,
    ): Boolean = engine.writeStringAndPersist(keyName, value, allowOverwriteLocked)

    private fun readLong(keyName: String): Long =
        readString(keyName)?.toLongOrNull() ?: 0L

    private fun writeLong(keyName: String, value: Long) =
        writeString(keyName, value.toString())

    private fun readInt(keyName: String): Int =
        readString(keyName)?.toIntOrNull() ?: 0

    private fun writeInt(keyName: String, value: Int) =
        writeString(keyName, value.toString())

    /**
     * Generates/returns a persistent anonymous device ID matching Worker regex `^[A-Za-z0-9_-]{16,64}$`.
     */
    fun getOrCreateDeviceId(): String {
        val existing = readString(KEY_DEVICE_ID)
        if (!existing.isNullOrBlank() && DEVICE_ID_REGEX.matches(existing)) {
            return existing
        }
        // If Keystore is temporarily unavailable or device ID key is locked on disk,
        // return an ephemeral ID without overwriting the stored encrypted ID.
        if (engine.getLockedKeys().contains(KEY_DEVICE_ID)) {
            val bytes = ByteArray(24)
            secureRandom.nextBytes(bytes)
            return AlaisaiCryptoEngine.encodeBase64UrlNoPad(bytes)
        }
        val bytes = ByteArray(24)
        secureRandom.nextBytes(bytes)
        val generated = AlaisaiCryptoEngine.encodeBase64UrlNoPad(bytes)
        writeString(KEY_DEVICE_ID, generated)
        return generated
    }

    fun getUserToken(): String? = readString(KEY_USER_TOKEN)
    fun setUserToken(token: String?) {
        writeString(KEY_USER_TOKEN, token?.takeIf { it.isNotBlank() })
    }
    suspend fun setUserTokenAndPersist(token: String?): Boolean =
        writeStringAndPersist(KEY_USER_TOKEN, token?.takeIf { it.isNotBlank() })

    fun getOwnerKey(): String? = readString(KEY_OWNER_KEY)
    fun setOwnerKey(key: String?) {
        writeString(KEY_OWNER_KEY, key?.takeIf { it.isNotBlank() })
    }
    suspend fun setOwnerKeyAndPersist(key: String?): Boolean =
        writeStringAndPersist(KEY_OWNER_KEY, key?.takeIf { it.isNotBlank() })

    fun getCloudKey(): String? = readString(KEY_CLOUD_KEY)
    fun setCloudKey(key: String?) {
        writeString(KEY_CLOUD_KEY, key?.takeIf { it.isNotBlank() })
    }
    suspend fun setCloudKeyAndPersist(key: String?): Boolean =
        writeStringAndPersist(KEY_CLOUD_KEY, key?.takeIf { it.isNotBlank() })

    fun getGithubPat(): String? = readString(KEY_GITHUB_PAT)
    fun setGithubPat(token: String?) {
        writeString(KEY_GITHUB_PAT, token?.takeIf { it.isNotBlank() })
    }
    suspend fun setGithubPatAndPersist(token: String?): Boolean =
        writeStringAndPersist(KEY_GITHUB_PAT, token?.takeIf { it.isNotBlank() })

    fun getWebDavCredentials(sourceId: String): WebDavCredentialRecord? {
        val key = sourceId.trim()
        if (key.isEmpty()) return null
        return loadWebDavCredsMap()[key]
    }

    fun saveWebDavCredentials(sourceId: String, username: String, password: String) {
        val key = sourceId.trim()
        if (key.isEmpty()) return
        val map = loadWebDavCredsMap().toMutableMap()
        map[key] = WebDavCredentialRecord(username = username.trim(), password = password)
        writeString(KEY_WEBDAV_CREDS, json.encodeToString(map))
    }

    suspend fun saveWebDavCredentialsAndPersist(
        sourceId: String,
        username: String,
        password: String,
    ): Boolean {
        val key = sourceId.trim()
        if (key.isEmpty()) return false
        engine.awaitHydrated()
        val map = loadWebDavCredsMap().toMutableMap()
        map[key] = WebDavCredentialRecord(username = username.trim(), password = password)
        return writeStringAndPersist(KEY_WEBDAV_CREDS, json.encodeToString(map))
    }

    fun removeWebDavCredentials(sourceId: String) {
        val key = sourceId.trim()
        if (key.isEmpty()) return
        val current = loadWebDavCredsMap()
        if (!current.containsKey(key)) return
        val updated = current.toMutableMap().apply { remove(key) }
        writeString(
            KEY_WEBDAV_CREDS,
            if (updated.isEmpty()) null else json.encodeToString(updated),
        )
    }

    suspend fun removeWebDavCredentialsAndPersist(sourceId: String): Boolean {
        val key = sourceId.trim()
        if (key.isEmpty()) return false
        engine.awaitHydrated()
        val current = loadWebDavCredsMap()
        if (!current.containsKey(key)) return true
        val updated = current.toMutableMap().apply { remove(key) }
        return writeStringAndPersist(
            KEY_WEBDAV_CREDS,
            if (updated.isEmpty()) null else json.encodeToString(updated),
        )
    }

    private fun loadWebDavCredsMap(): Map<String, WebDavCredentialRecord> {
        val raw = readString(KEY_WEBDAV_CREDS)?.takeIf { it.isNotBlank() } ?: return emptyMap()
        return runCatching {
            json.decodeFromString<Map<String, WebDavCredentialRecord>>(raw)
        }.getOrDefault(emptyMap())
    }

    fun getGoogleDriveTokensJson(): String? = readString(KEY_GDRIVE_TOKENS)
    suspend fun setGoogleDriveTokensJsonAndPersist(tokensJson: String?): Boolean =
        writeStringAndPersist(KEY_GDRIVE_TOKENS, tokensJson?.takeIf { it.isNotBlank() })
    suspend fun clearGoogleDriveTokensAndPersist(): Boolean =
        writeStringAndPersist(KEY_GDRIVE_TOKENS, null)

    fun getPendingFcmToken(): String? = readString(KEY_FCM_TOKEN)
    fun setPendingFcmToken(token: String?) {
        writeString(KEY_FCM_TOKEN, token?.takeIf { it.isNotBlank() })
    }
    suspend fun setPendingFcmTokenAndPersist(token: String?): Boolean =
        writeStringAndPersist(KEY_FCM_TOKEN, token?.takeIf { it.isNotBlank() })

    fun getCachedUserJson(): String? = readString(KEY_CACHED_USER)
    fun setCachedUserJson(userJson: String?) {
        writeString(KEY_CACHED_USER, userJson?.takeIf { it.isNotBlank() })
    }
    suspend fun setCachedUserJsonAndPersist(userJson: String?): Boolean =
        writeStringAndPersist(KEY_CACHED_USER, userJson?.takeIf { it.isNotBlank() })

    fun getPendingChallengeJson(): String? = readString(KEY_PENDING_CHALLENGE)
    fun setPendingChallengeJson(challengeJson: String?) {
        writeString(KEY_PENDING_CHALLENGE, challengeJson?.takeIf { it.isNotBlank() })
    }
    suspend fun setPendingChallengeJsonAndPersist(challengeJson: String?): Boolean =
        writeStringAndPersist(KEY_PENDING_CHALLENGE, challengeJson?.takeIf { it.isNotBlank() })

    fun getWalletVaultCardsJson(): String = readString(KEY_WALLET_VAULT_CARDS).orEmpty()
    fun setWalletVaultCardsJson(cardsJson: String?) {
        writeString(KEY_WALLET_VAULT_CARDS, cardsJson?.takeIf { it.isNotBlank() })
    }
    suspend fun setWalletVaultCardsJsonAndPersist(cardsJson: String?): Boolean =
        writeStringAndPersist(KEY_WALLET_VAULT_CARDS, cardsJson?.takeIf { it.isNotBlank() })

    fun getWalletAutoCharge(): Boolean = readString(KEY_WALLET_AUTO_CHARGE) == "1"
    fun setWalletAutoCharge(enabled: Boolean) {
        writeString(KEY_WALLET_AUTO_CHARGE, if (enabled) "1" else "0")
    }
    suspend fun setWalletAutoChargeAndPersist(enabled: Boolean): Boolean =
        writeStringAndPersist(KEY_WALLET_AUTO_CHARGE, if (enabled) "1" else "0")

    fun getSyncRepo(): String =
        readString(KEY_SYNC_REPO)?.takeIf { it.isNotBlank() }.orEmpty()

    fun setSyncRepo(repo: String) {
        writeString(KEY_SYNC_REPO, repo.trim())
    }
    suspend fun setSyncRepoAndPersist(repo: String): Boolean =
        writeStringAndPersist(KEY_SYNC_REPO, repo.trim())

    fun getSyncBranch(): String =
        readString(KEY_SYNC_BRANCH)?.takeIf { it.isNotBlank() } ?: "main"

    fun setSyncBranch(branch: String) {
        writeString(KEY_SYNC_BRANCH, branch.trim().ifBlank { "main" })
    }
    suspend fun setSyncBranchAndPersist(branch: String): Boolean =
        writeStringAndPersist(KEY_SYNC_BRANCH, branch.trim().ifBlank { "main" })

    fun isAdminPasswordSet(): Boolean = loadAdminHashRecord() != null

    fun getAdminLockRemainingMs(): Long {
        val until = readLong(KEY_ADMIN_LOCK_UNTIL)
        return (until - System.currentTimeMillis()).coerceAtLeast(0L)
    }

    fun isAdminSessionActive(): Boolean =
        readLong(KEY_ADMIN_SESSION_UNTIL) > System.currentTimeMillis()

    fun extendAdminSession(durationMs: Long = 5L * 60L * 1000L) {
        writeLong(KEY_ADMIN_SESSION_UNTIL, System.currentTimeMillis() + durationMs)
    }

    fun clearAdminSession() {
        writeString(KEY_ADMIN_SESSION_UNTIL, null)
    }

    /**
     * Hashes and stores the local admin password using `pbkdf2-sha256` at 600,000 iterations
     * on [Dispatchers.Default] so the main thread is never blocked.
     */
    suspend fun setAdminPasswordAsync(password: String) {
        val record = AlaisaiCryptoEngine.hashPassword(password, AlaisaiCryptoEngine.PBKDF2_ITERATIONS)
        engine.writeBatchAndPersist(
            mapOf(
                KEY_ADMIN_RECORD to json.encodeToString(record),
                KEY_ADMIN_SALT to null,
                KEY_ADMIN_HASH to null,
                KEY_ADMIN_FAILS to "0",
                KEY_ADMIN_LOCK_UNTIL to "0",
                KEY_ADMIN_SESSION_UNTIL to (System.currentTimeMillis() + 5L * 60L * 1000L).toString(),
            ),
        )
    }

    /**
     * Verifies the local admin password off the main thread ([Dispatchers.Default]).
     * Automatically upgrades legacy `120,000`-iteration PBKDF2 or `sha256-iter` (`60,000`) records
     * to `pbkdf2-sha256` at `600,000` iterations on a successful match.
     */
    suspend fun verifyAdminPasswordAsync(password: String): Boolean {
        engine.awaitHydrated()
        if (getAdminLockRemainingMs() > 0L) return false
        val record = loadAdminHashRecord() ?: return false
        val result = AlaisaiCryptoEngine.verifyAndCheckUpgrade(password, record)
        if (result.matched) {
            val updates = LinkedHashMap<String, String?>()
            if (result.needsUpgrade) {
                val upgraded = AlaisaiCryptoEngine.hashPassword(
                    password,
                    AlaisaiCryptoEngine.PBKDF2_ITERATIONS,
                )
                updates[KEY_ADMIN_RECORD] = json.encodeToString(upgraded)
                updates[KEY_ADMIN_SALT] = null
                updates[KEY_ADMIN_HASH] = null
            }
            updates[KEY_ADMIN_FAILS] = "0"
            updates[KEY_ADMIN_LOCK_UNTIL] = "0"
            updates[KEY_ADMIN_SESSION_UNTIL] = (System.currentTimeMillis() + 5L * 60L * 1000L).toString()
            engine.writeBatchAndPersist(updates)
            return true
        }
        val fails = readInt(KEY_ADMIN_FAILS) + 1
        val lockMs = if (fails >= 5) 60_000L * (1L shl (fails - 5).coerceAtMost(4)) else 0L
        engine.writeBatchAndPersist(
            mapOf(
                KEY_ADMIN_FAILS to fails.toString(),
                KEY_ADMIN_LOCK_UNTIL to (if (lockMs > 0L) System.currentTimeMillis() + lockMs else 0L).toString(),
            ),
        )
        return false
    }

    fun resetAdminPassword() {
        writeString(KEY_ADMIN_RECORD, null)
        writeString(KEY_ADMIN_SALT, null)
        writeString(KEY_ADMIN_HASH, null)
        writeString(KEY_ADMIN_FAILS, null)
        writeString(KEY_ADMIN_LOCK_UNTIL, null)
        writeString(KEY_ADMIN_SESSION_UNTIL, null)
    }

    private fun loadAdminHashRecord(): PasswordHashRecord? {
        val serialized = readString(KEY_ADMIN_RECORD)
        if (!serialized.isNullOrBlank()) {
            return runCatching { json.decodeFromString<PasswordHashRecord>(serialized) }
                .getOrNull()
                ?.takeIf { it.isValid() }
        }
        // Backward compatibility: read legacy 120k snapshot (`admin_salt` + `admin_hash` Base64).
        val legacySaltB64 = readString(KEY_ADMIN_SALT) ?: return null
        val legacyHashB64 = readString(KEY_ADMIN_HASH) ?: return null
        return runCatching {
            val saltHex = AlaisaiCryptoEngine.toHex(AlaisaiCryptoEngine.decodeBase64(legacySaltB64))
            val hashHex = AlaisaiCryptoEngine.toHex(AlaisaiCryptoEngine.decodeBase64(legacyHashB64))
            PasswordHashRecord(
                algo = AlaisaiCryptoEngine.ALGO_PBKDF2,
                iter = AlaisaiCryptoEngine.LEGACY_NATIVE_ITERATIONS,
                salt = saltHex,
                hash = hashHex,
            ).takeIf { it.isValid() }
        }.getOrNull()
    }

    fun getActiveBearerToken(preferOwner: Boolean = false): String? =
        if (preferOwner) {
            getOwnerKey()?.takeIf { it.isNotBlank() } ?: getUserToken()
        } else {
            getUserToken()?.takeIf { it.isNotBlank() } ?: getOwnerKey()
        }

    /**
     * Returns a stable 256-bit AES key (64 hex chars) stored encrypted under Android Keystore/Tink.
     * Never returns or logs the key outside the Vault encryption bridge, and never wipes an
     * existing locked key if Keystore is temporarily unavailable.
     */
    suspend fun getOrCreateVaultFileKeyHex(): String? {
        engine.awaitHydrated()
        val existing = readString(KEY_VAULT_FILE_KEY)?.trim().orEmpty()
        if (VAULT_KEY_HEX_REGEX.matches(existing)) return existing
        if (KEY_VAULT_FILE_KEY in engine.getLockedKeys()) return null
        val bytes = ByteArray(32).also { secureRandom.nextBytes(it) }
        val hex = AlaisaiCryptoEngine.toHex(bytes)
        val persisted = writeStringAndPersist(KEY_VAULT_FILE_KEY, hex)
        return if (persisted) hex else null
    }

    fun clearUserSession() {
        writeString(KEY_USER_TOKEN, null)
        writeString(KEY_CACHED_USER, null)
    }

    suspend fun clearUserSessionAndPersist(): Boolean =
        engine.writeBatchAndPersist(
            mapOf(
                KEY_USER_TOKEN to null,
                KEY_CACHED_USER to null,
            ),
        )

    companion object {
        private const val TINK_KEYSET_NAME = "alaisai_tink_keyset"
        private const val TINK_PREFS_NAME = "alaisai_tink_keyset_prefs"
        private const val MASTER_KEY_URI = "android-keystore://alaisai_tink_master_key"

        private const val KEY_DEVICE_ID = "did"
        private const val KEY_USER_TOKEN = "user_token"
        private const val KEY_OWNER_KEY = "owner_key"
        private const val KEY_CLOUD_KEY = "cloud_key"
        private const val KEY_GITHUB_PAT = "github_pat"
        private const val KEY_WEBDAV_CREDS = "webdav_creds_map"
        private const val KEY_GDRIVE_TOKENS = "gdrive_oauth_tokens_json"
        private const val KEY_FCM_TOKEN = "fcm_token"
        private const val KEY_CACHED_USER = "cached_user_json"
        private const val KEY_PENDING_CHALLENGE = "pending_challenge_json"
        private const val KEY_WALLET_VAULT_CARDS = "wallet_vault_cards_json"
        private const val KEY_VAULT_FILE_KEY = "vault_file_key_hex"
        private const val KEY_WALLET_AUTO_CHARGE = "wallet_auto_charge"
        private const val KEY_SYNC_REPO = "sync_repo"
        private const val KEY_SYNC_BRANCH = "sync_branch"
        private const val KEY_ADMIN_RECORD = "admin_hash_record"
        private const val KEY_ADMIN_SALT = "admin_salt"
        private const val KEY_ADMIN_HASH = "admin_hash"
        private const val KEY_ADMIN_FAILS = "admin_fails"
        private const val KEY_ADMIN_LOCK_UNTIL = "admin_lock_until"
        private const val KEY_ADMIN_SESSION_UNTIL = "admin_session_until"

        private val KNOWN_KEYS = listOf(
            KEY_DEVICE_ID,
            KEY_USER_TOKEN,
            KEY_OWNER_KEY,
            KEY_CLOUD_KEY,
            KEY_GITHUB_PAT,
            KEY_WEBDAV_CREDS,
            KEY_GDRIVE_TOKENS,
            KEY_FCM_TOKEN,
            KEY_CACHED_USER,
            KEY_PENDING_CHALLENGE,
            KEY_WALLET_VAULT_CARDS,
            KEY_VAULT_FILE_KEY,
            KEY_WALLET_AUTO_CHARGE,
            KEY_SYNC_REPO,
            KEY_SYNC_BRANCH,
            KEY_ADMIN_RECORD,
            KEY_ADMIN_SALT,
            KEY_ADMIN_HASH,
            KEY_ADMIN_FAILS,
            KEY_ADMIN_LOCK_UNTIL,
            KEY_ADMIN_SESSION_UNTIL,
        )

        private val DEVICE_ID_REGEX = Regex("^[A-Za-z0-9_-]{16,64}$")
        private val VAULT_KEY_HEX_REGEX = Regex("^[0-9a-fA-F]{64}$")
    }
}
