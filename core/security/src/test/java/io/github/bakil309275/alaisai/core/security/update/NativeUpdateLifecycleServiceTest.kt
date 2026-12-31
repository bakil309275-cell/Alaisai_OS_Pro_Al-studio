package io.github.bakil309275.alaisai.core.security.update

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files

class NativeUpdateLifecycleServiceTest {

    @Test
    fun `boot guard arms flag persists rollback on crash and clears on safe render`() {
        val dir = Files.createTempDirectory("alaisai_update_guard").toFile()
        try {
            val file = File(dir, "update_guard.json")
            val store = UpdateGuardStore(file)
            store.save(UpdateBootGuardState(activeVersion = "2.34.0", bootFlagSet = false))

            val service = NativeUpdateLifecycleService(
                guardStore = store,
                fetcher = object : UpdateManifestFetcher {
                    override suspend fun fetchUtf8(url: String, maxBytes: Int): ByteArray = ByteArray(0)
                },
                clockMs = { 5_000L },
            )

            // First boot arms the boot guard flag.
            assertNull(service.onAppStart())
            assertTrue(store.load().bootFlagSet)

            // Safe render clears the flag.
            service.markUiRenderedSafe(elapsedSinceStartMs = 3_000L, uiAnchorVisible = true)
            assertFalse(store.load().bootFlagSet)

            // Crash during update boot triggers safe rollback.
            store.save(store.load().copy(bootFlagSet = true))
            val rollback = service.onAppStart()
            assertNotNull(rollback)
            assertEquals(NativeUpdateState.ROLLBACK_TRIGGERED, rollback!!.state)
            assertNull(store.load().activeVersion)
            assertFalse(store.load().bootFlagSet)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `blocks untrusted origins downgrades offline errors and requires user consent for upgrades`() = runTest {
        val dir = Files.createTempDirectory("alaisai_update_check").toFile()
        try {
            val store = UpdateGuardStore(File(dir, "guard.json"))
            var payload = """{"version":"2.34.0","versionCode":23400}"""
            var throwOffline = false

            val service = NativeUpdateLifecycleService(
                guardStore = store,
                fetcher = object : UpdateManifestFetcher {
                    override suspend fun fetchUtf8(url: String, maxBytes: Int): ByteArray {
                        if (throwOffline) throw IOException("offline")
                        return payload.toByteArray(Charsets.UTF_8)
                    }
                },
                clockMs = { 100_000L },
            )

            // Untrusted origin rejected
            val badOrigin = service.checkForUpdates(
                manifestUrl = "https://evil.example.com/manifest.json",
                installedVersionName = "2.33.2-native",
                installedVersionCode = 23320,
                isOnline = true,
                manual = true,
            )
            assertEquals(NativeUpdateState.ERROR, badOrigin.result.state)
            assertEquals("untrusted_update_origin", badOrigin.result.reason)
            assertFalse(badOrigin.requiresUserConsent)

            // Cleartext HTTP rejected
            val httpOrigin = service.checkForUpdates(
                manifestUrl = "http://bakil309275-cell.github.io/Alaisai_OS_Pro/release-manifest.json",
                installedVersionName = "2.33.2-native",
                installedVersionCode = 23320,
                isOnline = true,
                manual = true,
            )
            assertEquals(NativeUpdateState.ERROR, httpOrigin.result.state)

            // Valid upgrade requires explicit user consent & uses trusted release URL
            val upgrade = service.checkForUpdates(
                installedVersionName = "2.33.2-native",
                installedVersionCode = 23320,
                isOnline = true,
                manual = true,
            )
            assertEquals(NativeUpdateState.UPDATE_AVAILABLE, upgrade.result.state)
            assertTrue(upgrade.requiresUserConsent)
            assertEquals(TrustedUpdateOrigins.DEFAULT_RELEASES_URL, upgrade.releaseUrl)

            // Downgrade blocked (older versionCode)
            payload = """{"version":"2.30.0","versionCode":23000}"""
            val downgrade = service.checkForUpdates(
                installedVersionName = "2.33.2-native",
                installedVersionCode = 23320,
                isOnline = true,
                manual = true,
            )
            assertEquals(NativeUpdateState.CURRENT, downgrade.result.state)
            assertFalse(downgrade.requiresUserConsent)

            // Network interruption handled cleanly
            throwOffline = true
            val offline = service.checkForUpdates(
                installedVersionName = "2.33.2-native",
                installedVersionCode = 23320,
                isOnline = true,
                manual = true,
            )
            assertEquals(NativeUpdateState.OFFLINE, offline.result.state)

            // Corrupted JSON rejected safely
            throwOffline = false
            payload = "{broken"
            val badJson = service.checkForUpdates(
                installedVersionName = "2.33.2-native",
                installedVersionCode = 23320,
                isOnline = true,
                manual = true,
            )
            assertEquals(NativeUpdateState.ERROR, badJson.result.state)
            assertEquals("invalid_manifest_json", badJson.result.reason)

            // Artifact SHA-256 verification
            val bytes = "official-release".toByteArray(Charsets.UTF_8)
            val goodHash = NativeUpdatePolicy.sha256Hex(bytes)
            assertTrue(service.verifyDownloadedArtifact(bytes, goodHash))
            assertFalse(service.verifyDownloadedArtifact("tampered".toByteArray(Charsets.UTF_8), goodHash))
        } finally {
            dir.deleteRecursively()
        }
    }
}
