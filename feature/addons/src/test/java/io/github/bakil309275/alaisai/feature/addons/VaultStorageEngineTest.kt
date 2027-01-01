package io.github.bakil309275.alaisai.feature.addons

import io.github.bakil309275.alaisai.core.security.AesGcmVaultFileCipher
import io.github.bakil309275.alaisai.core.security.VaultFileCipher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files

class VaultStorageEngineTest {

    private lateinit var tempRoot: File
    private lateinit var indexStore: InMemoryVaultIndexStore
    private lateinit var engine: VaultStorageEngine

    @Before
    fun setUp() {
        tempRoot = Files.createTempDirectory("alaisai-vault-test").toFile()
        indexStore = InMemoryVaultIndexStore()
        engine = VaultStorageEngine(
            vaultRootDir = File(tempRoot, "vault"),
            indexStore = indexStore,
            securityBridge = VaultSecurityBridge { "0123456789abcdef0123456789abcdef" },
            maxFileBytes = 1024L,
        )
    }

    @After
    fun tearDown() {
        tempRoot.deleteRecursively()
    }

    @Test
    fun importExportRoundTrip_andDoesNotExposeRawFilenameOnDisk() = runTest {
        val payload = "مرحباً من الخزنة الخاصة".toByteArray(Charsets.UTF_8)
        val record = engine.importFromStream(
            ns = "addon:مكتب المحامي",
            key = "doc_1",
            displayName = "تقرير سري/2026.txt",
            mimeType = "text/plain",
            inputStream = ByteArrayInputStream(payload),
        )

        assertEquals(payload.size.toLong(), record.sizeBytes)
        assertEquals(64, record.sha256.length)
        assertFalse(record.storageRelPath.contains("تقرير"))
        assertFalse(record.storageRelPath.contains(".."))
        assertTrue(record.storageRelPath.endsWith(".bin"))

        val out = ByteArrayOutputStream()
        assertTrue(engine.exportToStream("addon:مكتب المحامي", "doc_1", out))
        assertArrayEquals(payload, out.toByteArray())

        val usage = engine.usage("addon:مكتب المحامي")
        assertEquals(1, usage.count)
        assertEquals(payload.size.toLong(), usage.totalBytes)
    }

    @Test
    fun roomEntityMapping_preservesAllIndexFieldsAndCompositeId() = runTest {
        val payload = "index-check".toByteArray(Charsets.UTF_8)
        val saved = engine.putStream("notes", "item-1", "note.txt", "text/plain", ByteArrayInputStream(payload))
        val entity = saved.toEntity()
        assertEquals(VaultRecord.composeId("notes", "item-1"), entity.id)
        val roundTripped = entity.toRecord()
        assertEquals(saved, roundTripped)
    }

    @Test
    fun enforcesMaxFileLimit_andLeavesNoTempOrIndexGarbage() = runTest {
        val oversize = ByteArray(2048) { 0x41 }
        var failed = false
        try {
            engine.putStream("files", "too-big", "huge.bin", "application/octet-stream", ByteArrayInputStream(oversize))
        } catch (_: IllegalArgumentException) {
            failed = true
        }
        assertTrue(failed)
        assertNull(engine.getMetadata("files", "too-big"))
        assertEquals(0, engine.usage("files").count)
        val leftovers = File(tempRoot, "vault").walkTopDown().filter { it.isFile }.toList()
        assertTrue("Expected no leftover files on disk: $leftovers", leftovers.isEmpty())
    }

    @Test
    fun verifyIndexIntegrity_detectsMissingAndCorruptedFiles() = runTest {
        val okBytes = "healthy-data".toByteArray(Charsets.UTF_8)
        val corruptBytes = "will-corrupt".toByteArray(Charsets.UTF_8)
        val missingBytes = "will-delete".toByteArray(Charsets.UTF_8)

        engine.putStream("docs", "ok", "ok.txt", "text/plain", ByteArrayInputStream(okBytes))
        val corruptRec = engine.putStream("docs", "bad", "bad.txt", "text/plain", ByteArrayInputStream(corruptBytes))
        val missingRec = engine.putStream("docs", "gone", "gone.txt", "text/plain", ByteArrayInputStream(missingBytes))

        File(tempRoot, "vault/${corruptRec.storageRelPath}").writeBytes("tampered!".toByteArray(Charsets.UTF_8))
        File(tempRoot, "vault/${missingRec.storageRelPath}").delete()

        val report = engine.verifyIndexIntegrity("docs")
        assertFalse(report.isHealthy)
        assertEquals(1, report.validCount)
        assertEquals(listOf("gone"), report.missingFiles)
        assertEquals(listOf("bad"), report.corruptedFiles)
    }

    @Test
    fun clearNamespace_doesNotAffectOtherNamespaces() = runTest {
        engine.putStream("ns_a", "k1", "a.txt", "text/plain", ByteArrayInputStream("aaa".toByteArray()))
        engine.putStream("ns_b", "k1", "b.txt", "text/plain", ByteArrayInputStream("bbb".toByteArray()))

        engine.clear("ns_a")
        assertEquals(0, engine.usage("ns_a").count)
        assertEquals(1, engine.usage("ns_b").count)
        assertTrue(engine.verifyIndexIntegrity("ns_b").isHealthy)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsForbiddenNamespace() = runTest {
        engine.putStream("__proto__", "k1", "x.txt", "text/plain", ByteArrayInputStream("x".toByteArray()))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsTraversalKey() = runTest {
        engine.putStream("docs", "../escape", "x.txt", "text/plain", ByteArrayInputStream("x".toByteArray()))
    }

    @Test
    fun encryptedAtRest_encryptsOnDiskDecryptsOnReadAndDetectsTampering() = runTest {
        val cipher = AesGcmVaultFileCipher.fromHex(AesGcmVaultFileCipher.generateKeyHex(), chunkSizeBytes = 128)
        val encryptedEngine = VaultStorageEngine(
            vaultRootDir = File(tempRoot, "vault"),
            indexStore = indexStore,
            securityBridge = VaultSecurityBridge { "0123456789abcdef0123456789abcdef" },
            maxFileBytes = 2048L,
            fileCipherProvider = { cipher },
        )

        val secret = "سري للغاية — محتوى مشفر على القرص داخل الخزنة الخاصة".toByteArray(Charsets.UTF_8)
        val rec = encryptedEngine.putStream(
            ns = "addon:test_app",
            key = "secret_doc",
            displayName = "secret.txt",
            mimeType = "text/plain",
            inputStream = ByteArrayInputStream(secret),
        )
        assertTrue(rec.encryptedAtRest)
        assertEquals(secret.size.toLong(), rec.sizeBytes)

        val onDisk = File(tempRoot, "vault/${rec.storageRelPath}").readBytes()
        assertTrue(VaultFileCipher.hasVaultMagic(onDisk))
        assertFalse(String(onDisk, Charsets.ISO_8859_1).contains("secret"))

        val exported = ByteArrayOutputStream()
        assertTrue(encryptedEngine.exportToStream("addon:test_app", "secret_doc", exported))
        assertArrayEquals(secret, exported.toByteArray())

        val streamed = checkNotNull(encryptedEngine.openInputStream("addon:test_app", "secret_doc")).use { it.readBytes() }
        assertArrayEquals(secret, streamed)

        assertTrue(encryptedEngine.verifyIndexIntegrity("addon:test_app").isHealthy)

        // Legacy plaintext entry remains readable through encrypted engine.
        val legacyPayload = "legacy-plaintext-entry".toByteArray(Charsets.UTF_8)
        val legacyRec = engine.putStream("docs", "legacy_1", "old.txt", "text/plain", ByteArrayInputStream(legacyPayload))
        assertFalse(legacyRec.encryptedAtRest)
        val legacyOut = ByteArrayOutputStream()
        assertTrue(encryptedEngine.exportToStream("docs", "legacy_1", legacyOut))
        assertArrayEquals(legacyPayload, legacyOut.toByteArray())

        // Flip one byte on disk -> integrity check flags entry corrupted.
        val diskFile = File(tempRoot, "vault/${rec.storageRelPath}")
        val corrupted = diskFile.readBytes()
        corrupted[corrupted.size - 1] = (corrupted[corrupted.size - 1].toInt() xor 0xFF).toByte()
        diskFile.writeBytes(corrupted)
        val report = encryptedEngine.verifyIndexIntegrity("addon:test_app")
        assertFalse(report.isHealthy)
        assertEquals(listOf("secret_doc"), report.corruptedFiles)
    }

    private class InMemoryVaultIndexStore : VaultIndexStore {
        private val map = linkedMapOf<String, VaultRecord>()

        override suspend fun list(ns: String): List<VaultRecord> =
            map.values.filter { it.ns == ns }.sortedByDescending { it.updatedAt }

        override suspend fun get(ns: String, key: String): VaultRecord? =
            map[VaultRecord.composeId(ns, key)]

        override suspend fun upsert(record: VaultRecord) {
            map[record.id] = record
        }

        override suspend fun delete(ns: String, key: String) {
            map.remove(VaultRecord.composeId(ns, key))
        }

        override suspend fun clear(ns: String) {
            map.entries.removeAll { it.value.ns == ns }
        }

        override suspend fun usage(ns: String): VaultUsage {
            val items = map.values.filter { it.ns == ns }
            return VaultUsage(count = items.size, totalBytes = items.sumOf { it.sizeBytes })
        }
    }
}
