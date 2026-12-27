package io.github.bakil309275.alaisai.feature.sync

import io.github.bakil309275.alaisai.core.security.AlaisaiCryptoEngine
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RollingBackupStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json { encodeDefaults = true }

    @Test
    fun rejectsInvalidAndBlankPayloads() {
        val store = RollingBackupStore(File(tempFolder.root, "rolling"))
        assertTrue(store.saveSnapshot("") is RollingBackupSaveResult.Rejected)
        assertTrue(store.saveSnapshot("not json") is RollingBackupSaveResult.Rejected)
        assertTrue(store.saveSnapshot("""{"hello":"world"}""") is RollingBackupSaveResult.Rejected)
        assertTrue(store.listSnapshots().isEmpty())
    }

    @Test
    fun deduplicatesConsecutiveIdenticalSnapshotAndVerifiesShaOnRead() {
        val store = RollingBackupStore(File(tempFolder.root, "rolling"), maxBackups = 5)
        val snap = """{"shortcuts":[{"id":"a"}],"notes":[]}"""

        val first = store.saveSnapshot(snap, reason = "manual", nowMs = 1_000L)
        assertTrue(first is RollingBackupSaveResult.Saved)
        val entry = (first as RollingBackupSaveResult.Saved).entry
        assertEquals(snap, store.readSnapshot(entry.id))

        val dup = store.saveSnapshot(snap, reason = "manual-2", nowMs = 2_000L)
        assertTrue(dup is RollingBackupSaveResult.SkippedDuplicate)
        assertEquals(1, store.listSnapshots().size)
    }

    @Test
    fun rotatesOldestBackupsBeyondLimitAndDeletesFiles() {
        val dir = File(tempFolder.root, "rolling")
        val store = RollingBackupStore(dir, maxBackups = 3)

        val ids = mutableListOf<String>()
        for (i in 1..5) {
            val res = store.saveSnapshot(
                rawJson = """{"shortcuts":[{"id":"app_$i"}],"notes":[]}""",
                reason = "snap-$i",
                nowMs = 10_000L + i,
            )
            assertTrue(res is RollingBackupSaveResult.Saved)
            ids.add((res as RollingBackupSaveResult.Saved).entry.id)
        }

        val list = store.listSnapshots()
        assertEquals(3, list.size)
        assertEquals(listOf("snap-5", "snap-4", "snap-3"), list.map { it.reason })
        assertNull(store.readSnapshot(ids[0]))
        assertNull(store.readSnapshot(ids[1]))
        assertNotNull(store.readSnapshot(ids[4]))

        val snapFilesOnDisk = dir.listFiles { _, name -> name.startsWith("snap_") }.orEmpty()
        assertEquals(3, snapFilesOnDisk.size)
    }

    @Test
    fun rejectsTamperedSnapshotAndFailsClosedOnCorruptIndex() {
        val dir = File(tempFolder.root, "rolling")
        val store = RollingBackupStore(dir)
        val saved = store.saveSnapshot(
            rawJson = """{"shortcuts":[{"id":"safe"}],"notes":[]}""",
            reason = "check",
            nowMs = 5_000L,
        ) as RollingBackupSaveResult.Saved

        val snapFile = File(dir, saved.entry.fileName)
        snapFile.writeText("""{"shortcuts":[{"id":"tampered"}],"notes":[]}""", Charsets.UTF_8)
        assertNull(store.readSnapshot(saved.entry.id))

        File(dir, "index.json").writeText("{broken-json", Charsets.UTF_8)
        assertTrue(store.listSnapshots().isEmpty())
    }

    @Test
    fun supportsEncryptedV2EnvelopesAndDelete() = runTest {
        val store = RollingBackupStore(File(tempFolder.root, "rolling"))
        val env = AlaisaiCryptoEngine.encryptBackup(
            plaintext = """{"shortcuts":[],"notes":[{"title":"n1","body":"b1"}]}""",
            passphrase = "strong-test-passphrase",
            iterations = 1_000,
        )
        val encJson = json.encodeToString(env)
        val saved = store.saveSnapshot(encJson, reason = "encrypted", nowMs = 9_000L)
        assertTrue(saved is RollingBackupSaveResult.Saved)
        val id = (saved as RollingBackupSaveResult.Saved).entry.id
        assertEquals(encJson, store.readSnapshot(id))

        assertTrue(store.deleteSnapshot(id))
        assertFalse(store.deleteSnapshot(id))
        assertTrue(store.listSnapshots().isEmpty())
    }
}
