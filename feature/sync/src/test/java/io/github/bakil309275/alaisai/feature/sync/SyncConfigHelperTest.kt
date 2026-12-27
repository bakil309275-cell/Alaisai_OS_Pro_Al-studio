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

class SyncConfigHelperTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json { encodeDefaults = true }

    @Test
    fun parseOwnerRepoAcceptsValidAndRejectsInvalid() {
        assertEquals(
            "bakil309275-cell" to "Alaisai_OS_Pro",
            SyncConfigHelper.parseOwnerRepo("  bakil309275-cell/Alaisai_OS_Pro  "),
        )
        assertNull(SyncConfigHelper.parseOwnerRepo("only-owner"))
        assertNull(SyncConfigHelper.parseOwnerRepo("a/b/c"))
        assertNull(SyncConfigHelper.parseOwnerRepo("owner/.."))
        assertNull(SyncConfigHelper.parseOwnerRepo("owner/."))
        assertNull(SyncConfigHelper.parseOwnerRepo("-bad/repo"))
        assertNull(SyncConfigHelper.parseOwnerRepo("owner/bad repo"))
    }

    @Test
    fun passphraseValidationEnforcesMinimumEightChars() {
        assertFalse(SyncConfigHelper.isValidPassphraseForSync(""))
        assertFalse(SyncConfigHelper.isValidPassphraseForSync("1234567"))
        assertTrue(SyncConfigHelper.isValidPassphraseForSync("12345678"))
        assertTrue(SyncConfigHelper.isValidPassphraseForSync("كلمة-سر-قوية"))
    }

    @Test
    fun classifyBackupPayloadDistinguishesEncryptedV2AndPlainAndInvalid() = runTest {
        val env = AlaisaiCryptoEngine.encryptBackup(
            plaintext = """{"shortcuts":[],"notes":[]}""",
            passphrase = "strong-test-password",
            iterations = 1_000,
        )
        val encJson = json.encodeToString(env)
        assertEquals(BackupPayloadKind.ENCRYPTED_V2, SyncConfigHelper.classifyBackupPayload(encJson))

        val decrypted = AlaisaiCryptoEngine.decryptBackup(env, "strong-test-password")
        assertEquals(BackupPayloadKind.PLAIN_SNAPSHOT, SyncConfigHelper.classifyBackupPayload(decrypted))

        assertEquals(BackupPayloadKind.INVALID, SyncConfigHelper.classifyBackupPayload(""))
        assertEquals(BackupPayloadKind.INVALID, SyncConfigHelper.classifyBackupPayload("not-json"))
        assertEquals(BackupPayloadKind.INVALID, SyncConfigHelper.classifyBackupPayload("""{"foo":"bar"}"""))
        assertEquals(
            BackupPayloadKind.INVALID,
            SyncConfigHelper.classifyBackupPayload("""{"format":"alaisai-backup","version":2,"encrypted":true}"""),
        )
    }

    @Test
    fun isSafeCloudSourceUrlEnforcesPerKindPolicy() {
        // Links: HTTPS only, no userinfo
        assertTrue(SyncConfigHelper.isSafeCloudSourceUrl("link", "https://example.com/files"))
        assertTrue(SyncConfigHelper.isSafeCloudSourceUrl("link", ""))
        assertFalse(SyncConfigHelper.isSafeCloudSourceUrl("link", "http://example.com/files"))
        assertFalse(SyncConfigHelper.isSafeCloudSourceUrl("link", "https://user:pass@example.com/files"))

        // WebDAV: HTTPS anywhere, HTTP LAN/loopback only, no userinfo
        assertTrue(SyncConfigHelper.isSafeCloudSourceUrl("webdav", "https://dav.example.com/remote.php/dav"))
        assertTrue(SyncConfigHelper.isSafeCloudSourceUrl("webdav", "http://192.168.1.50:8080/dav")) // NOSONAR — LAN policy test fixture
        assertTrue(SyncConfigHelper.isSafeCloudSourceUrl("webdav", "http://localhost:8080/dav"))
        assertFalse(SyncConfigHelper.isSafeCloudSourceUrl("webdav", "http://public.example.com/dav"))
        assertFalse(SyncConfigHelper.isSafeCloudSourceUrl("webdav", "https://user:pw@dav.example.com/dav"))
        assertFalse(SyncConfigHelper.isSafeCloudSourceUrl("webdav", ""))

        // SAF folder: content:// URI only
        assertTrue(
            SyncConfigHelper.isSafeCloudSourceUrl(
                "saf_folder",
                "content://com.android.externalstorage.documents/tree/primary%3AAlaisai",
            ),
        )
        assertFalse(SyncConfigHelper.isSafeCloudSourceUrl("saf_folder", "file:///sdcard/Alaisai"))
        assertFalse(SyncConfigHelper.isSafeCloudSourceUrl("saf_folder", "https://example.com/folder"))
        assertFalse(SyncConfigHelper.isSafeCloudSourceUrl("saf_folder", "content://a\nb"))
    }

    @Test
    fun syncMetaPersistsAtomicallyAndFailsClosedOnCorruption() {
        val file = File(tempFolder.root, "sync_state.json")
        assertEquals(LocalSyncMeta(), SyncConfigHelper.loadSyncMeta(file))

        val saved = LocalSyncMeta(
            lastSha = "abc123",
            lastSyncMs = 1_700_000_000_000L,
            lastFingerprint = "deadbeef",
            autoSyncEnabled = true,
        )
        SyncConfigHelper.saveSyncMeta(file, saved)
        assertEquals(saved, SyncConfigHelper.loadSyncMeta(file))

        file.writeText("{corrupt", Charsets.UTF_8)
        assertEquals(LocalSyncMeta(), SyncConfigHelper.loadSyncMeta(file))
    }

    @Test
    fun okHttpTransportEnforcesGitHubHostAndPathGuards() {
        assertTrue(OkHttpGitHubHttpTransport.validateBaseUrl("https://api.github.com"))
        assertFalse(OkHttpGitHubHttpTransport.validateBaseUrl("http://api.github.com"))
        assertFalse(OkHttpGitHubHttpTransport.validateBaseUrl("https://evil.example.com"))
        assertFalse(OkHttpGitHubHttpTransport.validateBaseUrl("https://user@api.github.com"))

        assertEquals(
            "/repos/owner/repo/contents/alaisai-backup.json?ref=main",
            OkHttpGitHubHttpTransport.validateApiPath("/repos/owner/repo/contents/alaisai-backup.json?ref=main"),
        )
        assertTrue(OkHttpGitHubHttpTransport.isLockedGitHubUrl("https://api.github.com/repos/a/b"))
        assertFalse(OkHttpGitHubHttpTransport.isLockedGitHubUrl("https://api.github.com.evil.com/repos/a/b"))

        val rejected = listOf(
            "repos/owner/repo",
            "//evil.com/repos/a/b",
            "/repos/../secret",
            "/repos/owner/https://evil.com",
            "/repos/owner\\evil",
        )
        for (bad in rejected) {
            val err = runCatching { OkHttpGitHubHttpTransport.validateApiPath(bad) }.exceptionOrNull()
            assertNotNull("Expected rejection for $bad", err)
            assertTrue(err is SyncException)
        }
    }
}
