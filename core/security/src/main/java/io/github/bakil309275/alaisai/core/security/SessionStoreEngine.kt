package io.github.bakil309275.alaisai.core.security

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

enum class SessionStoreHealth {
    HEALTHY,
    KEYSTORE_UNAVAILABLE,
    KEYSET_CORRUPTED,
    DECRYPTION_ERROR,
    PERSISTENCE_ERROR,
}

data class SessionStoreStatus(
    val health: SessionStoreHealth = SessionStoreHealth.HEALTHY,
    val failedKeys: Set<String> = emptySet(),
    val pendingWrites: Int = 0,
    val errorCode: String? = null,
) {
    val isHealthy: Boolean
        get() = health == SessionStoreHealth.HEALTHY && failedKeys.isEmpty() && pendingWrites == 0
}

interface SessionCipher {
    fun encrypt(aadKey: String, plaintext: String): String
    fun decrypt(aadKey: String, encoded: String): String
}

interface SessionStorageBackend {
    suspend fun readAll(keys: Collection<String>): Map<String, String>
    suspend fun writeBatch(updates: Map<String, String?>)
}

/**
 * Pure-JVM, thread-safe session storage engine providing:
 * 1. Non-blocking hydration on background IO (never calls `runBlocking` on Android main thread).
 * 2. Serialized, race-free write queue with retained retry on persistence failures (`flush()` / `*AndPersist`).
 * 3. Safe handling of Android Keystore / Tink keyset loss or single-key decryption failures:
 *    never wipes existing ciphertext on disk and blocks destructive overwrites of locked keys.
 * 4. Strict preservation of user-written values during startup hydration.
 */
class SessionStoreEngine(
    private val knownKeys: List<String>,
    private val cipherProvider: () -> SessionCipher?,
    private val storage: SessionStorageBackend,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val mainThreadCheck: () -> Boolean = { false },
    private val initErrorClassifier: (Throwable) -> SessionStoreHealth = {
        SessionStoreHealth.KEYSTORE_UNAVAILABLE
    },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + ioDispatcher),
) {
    private val stateLock = Any()
    private val writeMutex = Mutex()
    private val cache = ConcurrentHashMap<String, String>()

    // Guarded by stateLock
    private val lockedEncryptedKeys = LinkedHashSet<String>()
    private val dirtyPending = LinkedHashMap<String, String?>()
    private val forcedOverwriteKeys = LinkedHashSet<String>()
    private var lastCipherHealth: SessionStoreHealth = SessionStoreHealth.HEALTHY
    private var lastErrorCode: String? = null
    private var hydrateDeferred: Deferred<Unit>? = null
    private var diskReadAttempted = false

    @Volatile
    private var hydrated = false

    @Volatile
    private var cachedCipher: SessionCipher? = null

    private val _status = MutableStateFlow(SessionStoreStatus())
    val status: StateFlow<SessionStoreStatus> = _status.asStateFlow()

    val isHydrated: Boolean
        get() = hydrated

    fun startPreload() {
        synchronized(stateLock) {
            if (hydrated || hydrateDeferred != null) return
            hydrateDeferred = scope.async(ioDispatcher) {
                performHydration()
            }
        }
    }

    suspend fun awaitHydrated() {
        if (hydrated) return
        val job = synchronized(stateLock) {
            if (hydrated) return
            hydrateDeferred ?: scope.async(ioDispatcher) {
                performHydration()
            }.also { hydrateDeferred = it }
        }
        job.await()
    }

    private fun resolveCipherLocked(): SessionCipher? {
        cachedCipher?.let { return it }
        return try {
            val resolved = cipherProvider()
            if (resolved == null) {
                synchronized(stateLock) {
                    if (lastCipherHealth == SessionStoreHealth.HEALTHY) {
                        lastCipherHealth = SessionStoreHealth.KEYSTORE_UNAVAILABLE
                        lastErrorCode = "cipher_unavailable"
                    }
                }
                null
            } else {
                cachedCipher = resolved
                synchronized(stateLock) {
                    if (lastCipherHealth == SessionStoreHealth.KEYSTORE_UNAVAILABLE ||
                        lastCipherHealth == SessionStoreHealth.KEYSET_CORRUPTED
                    ) {
                        lastCipherHealth = SessionStoreHealth.HEALTHY
                        lastErrorCode = null
                    }
                }
                resolved
            }
        } catch (err: Throwable) {
            val classified = initErrorClassifier(err)
            synchronized(stateLock) {
                lastCipherHealth = classified
                lastErrorCode = err.javaClass.simpleName.ifBlank { "keystore_error" }
            }
            null
        }
    }

    private suspend fun performHydration() {
        val rawSnapshot: Map<String, String> = try {
            storage.readAll(knownKeys)
        } catch (err: Throwable) {
            synchronized(stateLock) {
                lastErrorCode = "read_failed:${err.javaClass.simpleName}"
                hydrateDeferred = null
                publishStatusLocked(persistenceError = true)
            }
            // Do not set hydrated = true so caller can retry cleanly without assuming empty storage.
            return
        }

        val cipher = resolveCipherLocked()
        val failedKeys = LinkedHashSet<String>()

        if (cipher == null) {
            // Preserve every existing encrypted entry on disk; do NOT wipe or overwrite.
            for ((key, value) in rawSnapshot) {
                if (value.isNotEmpty()) {
                    failedKeys.add(key)
                }
            }
        } else {
            for ((key, encoded) in rawSnapshot) {
                if (encoded.isEmpty()) continue
                val shouldSkipBecausePending = synchronized(stateLock) {
                    dirtyPending.containsKey(key)
                }
                if (shouldSkipBecausePending) continue
                try {
                    val plain = cipher.decrypt(key, encoded)
                    cache[key] = plain
                } catch (_: Throwable) {
                    failedKeys.add(key)
                }
            }
        }

        synchronized(stateLock) {
            diskReadAttempted = true
            lockedEncryptedKeys.clear()
            lockedEncryptedKeys.addAll(failedKeys)
            // Keep any pending in-memory values written before hydration completed.
            for ((pendingKey, pendingVal) in dirtyPending) {
                if (pendingVal == null) {
                    cache.remove(pendingKey)
                } else {
                    cache[pendingKey] = pendingVal
                }
            }
            hydrated = true
            hydrateDeferred = null
            publishStatusLocked(persistenceError = false)
        }

        // If any writes arrived before hydration finished, drain them now safely.
        val hasPending = synchronized(stateLock) { dirtyPending.isNotEmpty() }
        if (hasPending) {
            scope.launch(ioDispatcher) { flush() }
        }
    }

    fun readString(keyName: String): String? {
        if (!hydrated) {
            if (mainThreadCheck()) {
                // Never block the Android main thread with runBlocking.
                startPreload()
                return cache[keyName]
            }
            runBlocking(ioDispatcher) {
                awaitHydrated()
            }
        }
        return cache[keyName]
    }

    suspend fun readStringAsync(keyName: String): String? {
        awaitHydrated()
        return cache[keyName]
    }

    fun writeString(keyName: String, value: String?, allowOverwriteLocked: Boolean = false) {
        val accepted = enqueueWrite(mapOf(keyName to value), allowOverwriteLocked)
        if (!accepted) return
        scope.launch(ioDispatcher) {
            flush()
        }
    }

    suspend fun writeStringAndPersist(
        keyName: String,
        value: String?,
        allowOverwriteLocked: Boolean = false,
    ): Boolean {
        return writeBatchAndPersist(mapOf(keyName to value), allowOverwriteLocked)
    }

    suspend fun writeBatchAndPersist(
        updates: Map<String, String?>,
        allowOverwriteLocked: Boolean = false,
    ): Boolean {
        if (updates.isEmpty()) return true
        awaitHydrated()
        val accepted = enqueueWrite(updates, allowOverwriteLocked)
        if (!accepted) return false
        return flush()
    }

    private fun enqueueWrite(updates: Map<String, String?>, allowOverwriteLocked: Boolean): Boolean {
        var blocked = false
        synchronized(stateLock) {
            for ((keyName, value) in updates) {
                val isLocked = lockedEncryptedKeys.contains(keyName)
                if (isLocked && !allowOverwriteLocked) {
                    // Never silently wipe or overwrite undecryptable user data.
                    blocked = true
                    lastErrorCode = "key_locked"
                    continue
                }
                if (allowOverwriteLocked) {
                    forcedOverwriteKeys.add(keyName)
                }
                dirtyPending[keyName] = value
                if (value == null) {
                    cache.remove(keyName)
                } else {
                    cache[keyName] = value
                }
            }
            publishStatusLocked(persistenceError = false)
        }
        return !blocked || synchronized(stateLock) { dirtyPending.isNotEmpty() }
    }

    /**
     * Serializes all pending writes in exact latest-value order.
     * On encryption or disk failure, retains dirty entries in memory for safe retry without deleting data.
     */
    suspend fun flush(): Boolean = writeMutex.withLock {
        if (!hydrated) {
            awaitHydrated()
        }
        if (!diskReadAttempted) {
            synchronized(stateLock) {
                publishStatusLocked(persistenceError = true)
            }
            return@withLock false
        }

        val batchSnapshot: LinkedHashMap<String, String?>
        val forcedSnapshot: Set<String>
        synchronized(stateLock) {
            if (dirtyPending.isEmpty()) {
                publishStatusLocked(persistenceError = false)
                return@withLock _status.value.isHealthy
            }
            batchSnapshot = LinkedHashMap(dirtyPending)
            forcedSnapshot = LinkedHashSet(forcedOverwriteKeys)
        }

        val cipher = resolveCipherLocked()
        val encryptedUpdates = LinkedHashMap<String, String?>()
        val skippedLockedKeys = LinkedHashSet<String>()
        val unencryptedRetryKeys = LinkedHashSet<String>()

        for ((keyName, plainValue) in batchSnapshot) {
            val isLocked = synchronized(stateLock) { lockedEncryptedKeys.contains(keyName) }
            val forced = forcedSnapshot.contains(keyName)
            if (isLocked && !forced) {
                skippedLockedKeys.add(keyName)
                continue
            }
            if (plainValue == null) {
                encryptedUpdates[keyName] = null
            } else {
                if (cipher == null) {
                    // Keep ciphertext on disk untouched; retain dirty value for retry once Keystore recovers.
                    unencryptedRetryKeys.add(keyName)
                    continue
                }
                try {
                    encryptedUpdates[keyName] = cipher.encrypt(keyName, plainValue)
                } catch (err: Throwable) {
                    synchronized(stateLock) {
                        lastCipherHealth = SessionStoreHealth.KEYSTORE_UNAVAILABLE
                        lastErrorCode = "encrypt_failed:${err.javaClass.simpleName}"
                    }
                    unencryptedRetryKeys.add(keyName)
                }
            }
        }

        if (encryptedUpdates.isEmpty()) {
            synchronized(stateLock) {
                // Remove keys blocked by lock policy so pending queue doesn't spin endlessly.
                for (lockedKey in skippedLockedKeys) {
                    if (dirtyPending[lockedKey] == batchSnapshot[lockedKey]) {
                        dirtyPending.remove(lockedKey)
                    }
                    forcedOverwriteKeys.remove(lockedKey)
                }
                publishStatusLocked(persistenceError = false)
            }
            return@withLock false
        }

        return@withLock try {
            storage.writeBatch(encryptedUpdates)
            synchronized(stateLock) {
                for ((keyName, submittedPlain) in batchSnapshot) {
                    if (unencryptedRetryKeys.contains(keyName)) continue
                    if (skippedLockedKeys.contains(keyName)) {
                        if (dirtyPending[keyName] == submittedPlain) {
                            dirtyPending.remove(keyName)
                        }
                        forcedOverwriteKeys.remove(keyName)
                        continue
                    }
                    // Only remove from pending queue if no newer write arrived during IO.
                    if (dirtyPending.containsKey(keyName) && dirtyPending[keyName] == submittedPlain) {
                        dirtyPending.remove(keyName)
                    }
                    if (forcedSnapshot.contains(keyName)) {
                        lockedEncryptedKeys.remove(keyName)
                        forcedOverwriteKeys.remove(keyName)
                    }
                }
                if (dirtyPending.isEmpty() && lastErrorCode?.startsWith("write_failed") == true) {
                    lastErrorCode = null
                }
                publishStatusLocked(persistenceError = false)
            }
            unencryptedRetryKeys.isEmpty() && skippedLockedKeys.isEmpty()
        } catch (err: Throwable) {
            synchronized(stateLock) {
                // Retain all unpersisted dirty entries so the next flush retries them safely.
                lastErrorCode = "write_failed:${err.javaClass.simpleName}"
                publishStatusLocked(persistenceError = true)
            }
            false
        }
    }

    /**
     * Retries cipher initialization and re-reads disk ciphertext safely without clearing any data.
     */
    suspend fun retryRecovery(): SessionStoreStatus = writeMutex.withLock {
        synchronized(stateLock) {
            cachedCipher = null
            lastCipherHealth = SessionStoreHealth.HEALTHY
            lastErrorCode = null
            hydrated = false
            hydrateDeferred = null
        }
        awaitHydrated()
        val hasPending = synchronized(stateLock) { dirtyPending.isNotEmpty() }
        if (hasPending) {
            // Drain outside recursion via direct write impossible while holding writeMutex,
            // so caller can inspect status or call flush() right after.
        }
        _status.value
    }

    fun getPendingWriteCount(): Int = synchronized(stateLock) { dirtyPending.size }

    fun getLockedKeys(): Set<String> = synchronized(stateLock) { LinkedHashSet(lockedEncryptedKeys) }

    private fun publishStatusLocked(persistenceError: Boolean) {
        val health = when {
            lastCipherHealth == SessionStoreHealth.KEYSET_CORRUPTED -> SessionStoreHealth.KEYSET_CORRUPTED
            lastCipherHealth == SessionStoreHealth.KEYSTORE_UNAVAILABLE -> SessionStoreHealth.KEYSTORE_UNAVAILABLE
            lockedEncryptedKeys.isNotEmpty() -> SessionStoreHealth.DECRYPTION_ERROR
            persistenceError || lastErrorCode?.startsWith("write_failed") == true || lastErrorCode?.startsWith("read_failed") == true ->
                SessionStoreHealth.PERSISTENCE_ERROR
            else -> SessionStoreHealth.HEALTHY
        }
        _status.value = SessionStoreStatus(
            health = health,
            failedKeys = LinkedHashSet(lockedEncryptedKeys),
            pendingWrites = dirtyPending.size,
            errorCode = lastErrorCode,
        )
    }
}
