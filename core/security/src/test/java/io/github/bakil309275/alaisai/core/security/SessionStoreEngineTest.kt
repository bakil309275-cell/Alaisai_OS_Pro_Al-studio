package io.github.bakil309275.alaisai.core.security

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.security.GeneralSecurityException
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class SessionStoreEngineTest {

    private class FakeAadCipher(private val tag: String = "v1") : SessionCipher {
        override fun encrypt(aadKey: String, plaintext: String): String {
            val payload = "$tag|$aadKey|$plaintext"
            return Base64.getEncoder().encodeToString(payload.toByteArray(Charsets.UTF_8))
        }

        override fun decrypt(aadKey: String, encoded: String): String {
            val decoded = String(Base64.getDecoder().decode(encoded), Charsets.UTF_8)
            val parts = decoded.split("|", limit = 3)
            if (parts.size != 3 || parts[0] != tag || parts[1] != aadKey) {
                throw GeneralSecurityException("AAD or tag mismatch for $aadKey")
            }
            return parts[2]
        }
    }

    private class InMemoryBackend(
        initial: Map<String, String> = emptyMap(),
    ) : SessionStorageBackend {
        val data = ConcurrentHashMap<String, String>(initial)
        val writeBatches = mutableListOf<Map<String, String?>>()
        val readCount = AtomicInteger(0)
        var readGate: CompletableDeferred<Unit>? = null
        var failNextWrites = AtomicInteger(0)
        var writeGate: CompletableDeferred<Unit>? = null

        override suspend fun readAll(keys: Collection<String>): Map<String, String> {
            readCount.incrementAndGet()
            readGate?.await()
            val out = LinkedHashMap<String, String>()
            for (k in keys) {
                data[k]?.let { out[k] = it }
            }
            return out
        }

        override suspend fun writeBatch(updates: Map<String, String?>) {
            writeGate?.await()
            if (failNextWrites.get() > 0) {
                failNextWrites.decrementAndGet()
                throw IOException("simulated disk failure")
            }
            synchronized(writeBatches) {
                writeBatches.add(LinkedHashMap(updates))
            }
            for ((k, v) in updates) {
                if (v == null) data.remove(k) else data[k] = v
            }
        }
    }

    @Test
    fun rapidSequentialWrites_neverLoseLatestValue() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val backend = InMemoryBackend()
        val cipher = FakeAadCipher()
        val engine = SessionStoreEngine(
            knownKeys = listOf("user_token", "owner_key"),
            cipherProvider = { cipher },
            storage = backend,
            ioDispatcher = dispatcher,
            scope = TestScope(dispatcher),
        )

        engine.awaitHydrated()
        val write1 = async(dispatcher) { engine.writeStringAndPersist("user_token", "tok_1") }
        val write2 = async(dispatcher) { engine.writeStringAndPersist("user_token", "tok_2") }
        val write3 = async(dispatcher) { engine.writeStringAndPersist("user_token", "tok_final") }
        testScheduler.advanceUntilIdle()

        assertTrue(write1.await())
        assertTrue(write2.await())
        assertTrue(write3.await())
        assertEquals("tok_final", engine.readString("user_token"))
        val persisted = cipher.decrypt("user_token", backend.data.getValue("user_token"))
        assertEquals("tok_final", persisted)
        assertEquals(0, engine.getPendingWriteCount())
        assertTrue(engine.status.value.isHealthy)
    }

    @Test
    fun persistenceFailure_retainsDirtyWriteAndRetriesOnNextFlush() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val backend = InMemoryBackend()
        val cipher = FakeAadCipher()
        backend.failNextWrites.set(1)

        val engine = SessionStoreEngine(
            knownKeys = listOf("user_token"),
            cipherProvider = { cipher },
            storage = backend,
            ioDispatcher = dispatcher,
            scope = TestScope(dispatcher),
        )

        val okFirst = engine.writeStringAndPersist("user_token", "tok_retry")
        assertFalse(okFirst)
        assertEquals("tok_retry", engine.readString("user_token"))
        assertEquals(1, engine.getPendingWriteCount())
        assertEquals(SessionStoreHealth.PERSISTENCE_ERROR, engine.status.value.health)
        assertFalse(backend.data.containsKey("user_token"))

        // Second flush succeeds and persists the retained value.
        val okRetry = engine.flush()
        assertTrue(okRetry)
        assertEquals(0, engine.getPendingWriteCount())
        assertEquals("tok_retry", cipher.decrypt("user_token", backend.data.getValue("user_token")))
        assertTrue(engine.status.value.isHealthy)
    }

    @Test
    fun keystoreInitFailure_neverWipesExistingCiphertextAndBlocksOverwrite() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val originalCipher = FakeAadCipher("old_key")
        val existingTokenCipher = originalCipher.encrypt("user_token", "secret_token_keep")
        val existingOwnerCipher = originalCipher.encrypt("owner_key", "secret_owner_keep")
        val backend = InMemoryBackend(
            initial = mapOf(
                "user_token" to existingTokenCipher,
                "owner_key" to existingOwnerCipher,
            ),
        )

        val engine = SessionStoreEngine(
            knownKeys = listOf("user_token", "owner_key"),
            cipherProvider = { throw GeneralSecurityException("Keystore unavailable") },
            storage = backend,
            ioDispatcher = dispatcher,
            scope = TestScope(dispatcher),
        )

        engine.awaitHydrated()
        assertEquals(SessionStoreHealth.KEYSTORE_UNAVAILABLE, engine.status.value.health)
        assertEquals(setOf("user_token", "owner_key"), engine.getLockedKeys())
        assertNull(engine.readString("user_token"))

        // Attempting to clear or overwrite while locked MUST NOT touch existing disk ciphertext.
        assertFalse(engine.writeStringAndPersist("user_token", null))
        assertFalse(engine.writeStringAndPersist("owner_key", "replacement"))
        assertEquals(existingTokenCipher, backend.data["user_token"])
        assertEquals(existingOwnerCipher, backend.data["owner_key"])
        assertTrue(backend.writeBatches.isEmpty())
    }

    @Test
    fun singleKeyDecryptionFailure_preservesCorruptedKeyWhileOtherKeysRemainReadable() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val goodCipher = FakeAadCipher("v1")
        val wrongKeyCipher = FakeAadCipher("v0_lost")
        val goodTokenCipher = goodCipher.encrypt("user_token", "valid_tok")
        val badOwnerCipher = wrongKeyCipher.encrypt("owner_key", "locked_owner")
        val backend = InMemoryBackend(
            initial = mapOf(
                "user_token" to goodTokenCipher,
                "owner_key" to badOwnerCipher,
            ),
        )

        val engine = SessionStoreEngine(
            knownKeys = listOf("user_token", "owner_key"),
            cipherProvider = { goodCipher },
            storage = backend,
            ioDispatcher = dispatcher,
            scope = TestScope(dispatcher),
        )

        engine.awaitHydrated()
        assertEquals(SessionStoreHealth.DECRYPTION_ERROR, engine.status.value.health)
        assertEquals(setOf("owner_key"), engine.status.value.failedKeys)
        assertEquals("valid_tok", engine.readString("user_token"))
        assertNull(engine.readString("owner_key"))

        // Healthy key can still be updated.
        assertTrue(engine.writeStringAndPersist("user_token", "valid_tok_2"))
        assertEquals("valid_tok_2", goodCipher.decrypt("user_token", backend.data.getValue("user_token")))

        // Corrupted key remains intact on disk and cannot be wiped silently.
        assertFalse(engine.writeStringAndPersist("owner_key", null))
        assertEquals(badOwnerCipher, backend.data["owner_key"])
    }

    @Test
    fun mainThreadReadBeforeHydration_returnsImmediatelyWithoutBlocking() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val cipher = FakeAadCipher()
        val backend = InMemoryBackend(
            initial = mapOf("sync_repo" to cipher.encrypt("sync_repo", "bakil/app")),
        )
        backend.readGate = CompletableDeferred()

        val engine = SessionStoreEngine(
            knownKeys = listOf("sync_repo"),
            cipherProvider = { cipher },
            storage = backend,
            ioDispatcher = dispatcher,
            mainThreadCheck = { true },
            scope = TestScope(dispatcher),
        )

        // Must return immediately even though storage readGate is still blocked.
        val valueBeforeHydration = engine.readString("sync_repo")
        assertNull(valueBeforeHydration)
        assertFalse(engine.isHydrated)

        // Release disk read and complete hydration asynchronously.
        backend.readGate!!.complete(Unit)
        testScheduler.advanceUntilIdle()
        assertTrue(engine.isHydrated)
        assertEquals("bakil/app", engine.readString("sync_repo"))
    }

    @Test
    fun writeBeforeHydrationCompletes_isNotOverwrittenByStaleDiskValue() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val cipher = FakeAadCipher()
        val backend = InMemoryBackend(
            initial = mapOf("user_token" to cipher.encrypt("user_token", "stale_token")),
        )
        backend.readGate = CompletableDeferred()

        val engine = SessionStoreEngine(
            knownKeys = listOf("user_token"),
            cipherProvider = { cipher },
            storage = backend,
            ioDispatcher = dispatcher,
            mainThreadCheck = { true },
            scope = TestScope(dispatcher),
        )

        // User signs in with a new token before startup read finishes.
        engine.writeString("user_token", "fresh_token")
        assertEquals("fresh_token", engine.readString("user_token"))

        backend.readGate!!.complete(Unit)
        testScheduler.advanceUntilIdle()

        assertEquals("fresh_token", engine.readString("user_token"))
        assertEquals("fresh_token", cipher.decrypt("user_token", backend.data.getValue("user_token")))
    }

    @Test
    fun mismatchedAad_isRejectedAndOriginalEntryIsPreserved() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val cipher = FakeAadCipher()
        val swappedCiphertext = cipher.encrypt("owner_key", "sensitive_value")
        val backend = InMemoryBackend(
            initial = mapOf("user_token" to swappedCiphertext),
        )

        val engine = SessionStoreEngine(
            knownKeys = listOf("user_token"),
            cipherProvider = { cipher },
            storage = backend,
            ioDispatcher = dispatcher,
            scope = TestScope(dispatcher),
        )

        engine.awaitHydrated()
        assertNull(engine.readString("user_token"))
        assertEquals(setOf("user_token"), engine.getLockedKeys())
        assertEquals(swappedCiphertext, backend.data["user_token"])
    }

    @Test
    fun explicitForcedOverwrite_unlocksAndReplacesLockedKeyWhenUserRequestsIt() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val goodCipher = FakeAadCipher("v1")
        val oldCipher = FakeAadCipher("v0")
        val backend = InMemoryBackend(
            initial = mapOf("owner_key" to oldCipher.encrypt("owner_key", "stale_encrypted")),
        )

        val engine = SessionStoreEngine(
            knownKeys = listOf("owner_key"),
            cipherProvider = { goodCipher },
            storage = backend,
            ioDispatcher = dispatcher,
            scope = TestScope(dispatcher),
        )

        engine.awaitHydrated()
        assertEquals(setOf("owner_key"), engine.getLockedKeys())

        assertTrue(engine.writeStringAndPersist("owner_key", "new_owner_key", allowOverwriteLocked = true))
        assertTrue(engine.getLockedKeys().isEmpty())
        assertEquals("new_owner_key", engine.readString("owner_key"))
        assertEquals("new_owner_key", goodCipher.decrypt("owner_key", backend.data.getValue("owner_key")))
    }

    @Test
    fun writeBatchAndPersist_updatesAndRemovesKeysAtomically() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val cipher = FakeAadCipher()
        val backend = InMemoryBackend()
        val engine = SessionStoreEngine(
            knownKeys = listOf("user_token", "cached_user_json", "owner_key"),
            cipherProvider = { cipher },
            storage = backend,
            ioDispatcher = dispatcher,
            scope = TestScope(dispatcher),
        )

        assertTrue(
            engine.writeBatchAndPersist(
                mapOf(
                    "user_token" to "tok_abc",
                    "cached_user_json" to "{\"id\":7}",
                    "owner_key" to "own_xyz",
                ),
            ),
        )
        assertTrue(
            engine.writeBatchAndPersist(
                mapOf(
                    "user_token" to null,
                    "cached_user_json" to null,
                ),
            ),
        )

        assertNull(engine.readString("user_token"))
        assertNull(engine.readString("cached_user_json"))
        assertEquals("own_xyz", engine.readString("owner_key"))
        assertFalse(backend.data.containsKey("user_token"))
        assertFalse(backend.data.containsKey("cached_user_json"))
        assertEquals("own_xyz", cipher.decrypt("owner_key", backend.data.getValue("owner_key")))
    }
}
