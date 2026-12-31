package io.github.bakil309275.alaisai.feature.sync.work

import io.github.bakil309275.alaisai.feature.sync.LocalSyncMeta
import io.github.bakil309275.alaisai.feature.sync.SyncConfigHelper
import io.github.bakil309275.alaisai.feature.sync.SyncException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class BackgroundSyncCoordinatorTest {

    @Test
    fun `detects up to date remote newer and conflict without losing local sha`() {
        val base = LocalSyncMeta(lastSha = "sha_local_1", autoSyncEnabled = true)

        val same = BackgroundSyncCoordinator.evaluateRemoteSha(base, "sha_local_1", nowMs = 100L)
        assertEquals(BackgroundSyncStatus.UP_TO_DATE, same.status)
        assertNull(same.userNotice)

        val newer = BackgroundSyncCoordinator.evaluateRemoteSha(base, "sha_remote_2", nowMs = 200L)
        assertEquals(BackgroundSyncStatus.REMOTE_NEWER, newer.status)
        assertEquals("sha_local_1", newer.updatedMeta.lastSha)
        assertEquals("sha_remote_2", newer.updatedMeta.lastKnownRemoteSha)
        assertNotNull(newer.userNotice)

        val conflict = BackgroundSyncCoordinator.evaluateRemoteSha(
            localMeta = base,
            remoteSha = "sha_remote_3",
            nowMs = 300L,
            hasLocalUnsyncedChanges = true,
        )
        assertEquals(BackgroundSyncStatus.CONFLICT, conflict.status)
        assertEquals("sha_local_1", conflict.updatedMeta.lastSha)
        assertEquals(300L, conflict.updatedMeta.lastConflictAtMs)
        assertNotNull(conflict.userNotice)
    }

    @Test
    fun `persists status handles disabled locked and transient vs permanent errors`() = runTest {
        val dir = Files.createTempDirectory("alaisai_bg_sync").toFile()
        try {
            val file = File(dir, "sync_state.json")

            // Disabled by default
            val disabled = BackgroundSyncCoordinator.runCheckAndPersist(
                syncMetaFile = file,
                hasCredentialsAndRepo = true,
                fetchRemoteSha = { "abc" },
                nowMs = { 10L },
            )
            assertEquals(BackgroundSyncStatus.SKIPPED_DISABLED, disabled.status)
            assertTrue(disabled.workResult is SyncWorkExecutionResult.PermanentFailure)

            // Enabled but missing credentials
            SyncConfigHelper.saveSyncMeta(file, LocalSyncMeta(autoSyncEnabled = true, lastSha = "old"))
            val locked = BackgroundSyncCoordinator.runCheckAndPersist(
                syncMetaFile = file,
                hasCredentialsAndRepo = false,
                fetchRemoteSha = { "abc" },
                nowMs = { 20L },
            )
            assertEquals(BackgroundSyncStatus.SKIPPED_LOCKED, locked.status)

            // Transient offline error retries
            val offline = BackgroundSyncCoordinator.runCheckAndPersist(
                syncMetaFile = file,
                hasCredentialsAndRepo = true,
                fetchRemoteSha = { throw SyncException("offline", "no net") },
                nowMs = { 30L },
            )
            assertEquals(BackgroundSyncStatus.ERROR_TRANSIENT, offline.status)
            assertTrue(offline.workResult is SyncWorkExecutionResult.TransientFailure)

            // Auth error fails permanently
            val authFail = BackgroundSyncCoordinator.runCheckAndPersist(
                syncMetaFile = file,
                hasCredentialsAndRepo = true,
                fetchRemoteSha = { throw SyncException("auth", "bad pat", 401) },
                nowMs = { 40L },
            )
            assertEquals(BackgroundSyncStatus.ERROR_PERMANENT, authFail.status)
            assertTrue(authFail.workResult is SyncWorkExecutionResult.PermanentFailure)
            val savedRaw = file.readText(Charsets.UTF_8)
            assertTrue(savedRaw.contains("ERROR_PERMANENT:auth"))
        } finally {
            dir.deleteRecursively()
        }
    }
}
