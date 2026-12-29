package io.github.bakil309275.alaisai.core.security

import android.content.Context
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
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
 * - **Google Tink AEAD** (`AES256_GCM`, replacing the deprecated legacy preferences wrapper)
 * - **Jetpack DataStore Preferences** (all values encrypted with key-bound AAD)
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
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val secureRandom = SecureRandom()

    private val aead: Aead = run {
        AeadConfig.register()
        AndroidKeysetManager.Builder()
            .withSharedPref(context, TINK_KEYSET_NAME, TINK_PREFS_NAME)
            .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
            .withMasterKeyUri(MASTER_KEY_URI)
            .build()
            .keysetHandle
            .getPrimitive(RegistryConfiguration.get(), Aead::class.java)
    }

    private val cache = ConcurrentHashMap<String, String>()
    private val hydrateLock = Any()

    @Volatile
    private var hydrated = false

    private fun ensureHydrated() {
        if (hydrated) return
        synchronized(hydrateLock) {
            if (hydrated) return
            val snapshot = runCatching {
                runBlocking(Dispatchers.IO) { dataStore.data.first() }
            }.getOrNull()
            if (snapshot != null) {
                for (keyName in KNOWN_KEYS) {
                    val encoded = snapshot[stringPreferencesKey(keyName)] ?: continue
                    val plain = decryptValue(keyName, encoded)
                    if (plain != null) {
                        cache[keyName] = plain
                    }
                }
            }
            hydrated = true
        }
    }

    private fun readString(keyName: String): String? {
        ensureHydrated()
        return cache[keyName]
    }

    private fun writeString(keyName: String, value: String?) {
        ensureHydrated()
        if (value == null) {
            cache.remove(keyName)
        } else {
            cache[keyName] = value
        }
        ioScope.launch {
            persistString(keyName, value)
        }
    }

    private suspend fun persistString(keyName: String, value: String?) {
        val prefKey = stringPreferencesKey(keyName)
        dataStore.edit { prefs ->
            if (value == null) {
                prefs.remove(prefKey)
            } else {
                prefs[prefKey] = encryptValue(keyName, value)
            }
        }
    }

    private fun readLong(keyName: String): Long =
        readString(keyName)?.toLongOrNull() ?: 0L

    private fun writeLong(keyName: String, value: Long) =
        writeString(keyName, value.toString())

    private fun readInt(keyName: String): Int =
        readString(keyName)?.toIntOrNull() ?: 0

    private fun writeInt(keyName: String, value: Int) =
        writeString(keyName, value.toString())

    private fun encryptValue(aadKey: String, plaintext: String): String {
        val cipherBytes = aead.encrypt(
            plaintext.toByteArray(Charsets.UTF_8),
            aadKey.toByteArray(Charsets.UTF_8),
        )
        return AlaisaiCryptoEngine.encodeBase64(cipherBytes)
    }

    private fun decryptValue(aadKey: String, encoded: String): String? = runCatching {
        val cipherBytes = AlaisaiCryptoEngine.decodeBase64(encoded)
        val plainBytes = aead.decrypt(cipherBytes, aadKey.toByteArray(Charsets.UTF_8))
        String(plainBytes, Charsets.UTF_8)
    }.getOrNull()

    /**
     * Generates/returns a persistent anonymous device ID matching Worker regex `^[A-Za-z0-9_-]{16,64}$`.
     */
    fun getOrCreateDeviceId(): String {
        val existing = readString(KEY_DEVICE_ID)
        if (!existing.isNullOrBlank() && DEVICE_ID_REGEX.matches(existing)) {
            return existing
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

    fun getOwnerKey(): String? = readString(KEY_OWNER_KEY)
    fun setOwnerKey(key: String?) {
        writeString(KEY_OWNER_KEY, key?.takeIf { it.isNotBlank() })
    }

    fun getCloudKey(): String? = readString(KEY_CLOUD_KEY)
    fun setCloudKey(key: String?) {
        writeString(KEY_CLOUD_KEY, key?.takeIf { it.isNotBlank() })
    }

    fun getGithubPat(): String? = readString(KEY_GITHUB_PAT)
    fun setGithubPat(token: String?) {
        writeString(KEY_GITHUB_PAT, token?.takeIf { it.isNotBlank() })
    }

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

    private fun loadWebDavCredsMap(): Map<String, WebDavCredentialRecord> {
        val raw = readString(KEY_WEBDAV_CREDS)?.takeIf { it.isNotBlank() } ?: return emptyMap()
        return runCatching {
            json.decodeFromString<Map<String, WebDavCredentialRecord>>(raw)
        }.getOrDefault(emptyMap())
    }

    fun getPendingFcmToken(): String? = readString(KEY_FCM_TOKEN)
    fun setPendingFcmToken(token: String?) {
        writeString(KEY_FCM_TOKEN, token?.takeIf { it.isNotBlank() })
    }

    fun getCachedUserJson(): String? = readString(KEY_CACHED_USER)
    fun setCachedUserJson(userJson: String?) {
        writeString(KEY_CACHED_USER, userJson?.takeIf { it.isNotBlank() })
    }

    fun getPendingChallengeJson(): String? = readString(KEY_PENDING_CHALLENGE)
    fun setPendingChallengeJson(challengeJson: String?) {
        writeString(KEY_PENDING_CHALLENGE, challengeJson?.takeIf { it.isNotBlank() })
    }

    fun getWalletVaultCardsJson(): String = readString(KEY_WALLET_VAULT_CARDS).orEmpty()
    fun setWalletVaultCardsJson(cardsJson: String?) {
        writeString(KEY_WALLET_VAULT_CARDS, cardsJson?.takeIf { it.isNotBlank() })
    }

    fun getWalletAutoCharge(): Boolean = readString(KEY_WALLET_AUTO_CHARGE) == "1"
    fun setWalletAutoCharge(enabled: Boolean) {
        writeString(KEY_WALLET_AUTO_CHARGE, if (enabled) "1" else "0")
    }

    fun getSyncRepo(): String =
        readString(KEY_SYNC_REPO)?.takeIf { it.isNotBlank() } ?: "bakil309275-cell/Alaisai_OS_Pro"

    fun setSyncRepo(repo: String) {
        writeString(KEY_SYNC_REPO, repo.trim())
    }

    fun getSyncBranch(): String =
        readString(KEY_SYNC_BRANCH)?.takeIf { it.isNotBlank() } ?: "main"

    fun setSyncBranch(branch: String) {
        writeString(KEY_SYNC_BRANCH, branch.trim().ifBlank { "main" })
    }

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
        saveAdminHashRecord(record)
        writeInt(KEY_ADMIN_FAILS, 0)
        writeLong(KEY_ADMIN_LOCK_UNTIL, 0L)
        extendAdminSession()
    }

    /**
     * Verifies the local admin password off the main thread ([Dispatchers.Default]).
     * Automatically upgrades legacy `120,000`-iteration PBKDF2 or `sha256-iter` (`60,000`) records
     * to `pbkdf2-sha256` at `600,000` iterations on a successful match.
     */
    suspend fun verifyAdminPasswordAsync(password: String): Boolean {
        if (getAdminLockRemainingMs() > 0L) return false
        val record = loadAdminHashRecord() ?: return false
        val result = AlaisaiCryptoEngine.verifyAndCheckUpgrade(password, record)
        if (result.matched) {
            if (result.needsUpgrade) {
                val upgraded = AlaisaiCryptoEngine.hashPassword(
                    password,
                    AlaisaiCryptoEngine.PBKDF2_ITERATIONS,
                )
                saveAdminHashRecord(upgraded)
            }
            writeInt(KEY_ADMIN_FAILS, 0)
            writeLong(KEY_ADMIN_LOCK_UNTIL, 0L)
            extendAdminSession()
            return true
        }
        val fails = readInt(KEY_ADMIN_FAILS) + 1
        val lockMs = if (fails >= 5) 60_000L * (1L shl (fails - 5).coerceAtMost(4)) else 0L
        writeInt(KEY_ADMIN_FAILS, fails)
        writeLong(KEY_ADMIN_LOCK_UNTIL, if (lockMs > 0L) System.currentTimeMillis() + lockMs else 0L)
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

    private fun saveAdminHashRecord(record: PasswordHashRecord) {
        writeString(KEY_ADMIN_RECORD, json.encodeToString(record))
        writeString(KEY_ADMIN_SALT, null)
        writeString(KEY_ADMIN_HASH, null)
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

    fun clearUserSession() {
        writeString(KEY_USER_TOKEN, null)
        writeString(KEY_CACHED_USER, null)
    }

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
        private const val KEY_FCM_TOKEN = "fcm_token"
        private const val KEY_CACHED_USER = "cached_user_json"
        private const val KEY_PENDING_CHALLENGE = "pending_challenge_json"
        private const val KEY_WALLET_VAULT_CARDS = "wallet_vault_cards_json"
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
            KEY_FCM_TOKEN,
            KEY_CACHED_USER,
            KEY_PENDING_CHALLENGE,
            KEY_WALLET_VAULT_CARDS,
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
    }
}
