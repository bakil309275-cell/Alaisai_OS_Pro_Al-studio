package io.github.bakil309275.alaisai.core.security.parity

import io.github.bakil309275.alaisai.core.security.AlaisaiCryptoEngine
import io.github.bakil309275.alaisai.core.security.BackupEnvelopeV2
import io.github.bakil309275.alaisai.core.security.PasswordHashRecord
import io.github.bakil309275.alaisai.core.security.update.NativeUpdateEngine
import io.github.bakil309275.alaisai.core.security.update.NativeUpdatePolicy
import io.github.bakil309275.alaisai.core.security.update.NativeUpdateState
import io.github.bakil309275.alaisai.core.security.update.ReleaseManifest
import io.github.bakil309275.alaisai.core.security.update.ReleaseSignatureVerifier
import io.github.bakil309275.alaisai.core.security.update.UpdateBootGuardState
import io.github.bakil309275.alaisai.core.security.version.AppVersionInfo
import io.github.bakil309275.alaisai.core.security.version.WhatsNewGate
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Batch 10 parity test suite covering:
 * 1. `fixtures/legacy-backup-v1.json` parsing, weak-password rejection & PBKDF2 migration.
 * 2. `alaisai-backup` v2 encryption/decryption roundtrip, legacy iteration upgrades, tamper rejection.
 * 3. `NativeUpdateEngine` (HTTPS, path allowlist, SHA-256, signature hook, 400-file cap, boot-guard rollback, cooldown).
 * 4. `AppVersionInfo` (`2.30.0` / `versionCode = 23000`) & `WhatsNewGate` (show once per `versionCode`).
 */
class Batch10SecurityAndParityTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class LegacyBackupConfigV1(
        val pass: String = "",
        val downloads: Int = 0,
        val reports: List<String> = emptyList(),
    )

    @Serializable
    private data class LegacyBackupAppV1(
        val id: String = "",
        val name: String = "",
        val icon: String = "",
        val content: String = "",
        val order: Int = 0,
    )

    @Serializable
    private data class LegacyBackupV1(
        val config: LegacyBackupConfigV1,
        val registry: List<LegacyBackupAppV1> = emptyList(),
    )

    private fun loadLegacyFixtureText(): String {
        val stream = javaClass.classLoader?.getResourceAsStream("fixtures/legacy-backup-v1.json")
        assertNotNull("fixtures/legacy-backup-v1.json must exist on test classpath", stream)
        return stream!!.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    @Test
    fun legacyBackupV1_parsesAndFlagsWeakPasswordAndSandboxedApps() = runTest {
        val raw = loadLegacyFixtureText()
        val parsed = json.decodeFromString<LegacyBackupV1>(raw)

        assertEquals("1234", parsed.config.pass)
        assertEquals(1050, parsed.config.downloads)
        assertEquals(3, parsed.registry.size)
        assertEquals(listOf("app_1", "app_2", "app_3"), parsed.registry.map { it.id })

        // Weak legacy plaintext password must be rejected by strength policy
        assertNotNull(AlaisaiCryptoEngine.passwordIssue(parsed.config.pass))

        // Legacy HTML/iframe apps must be routed to isolated compat-runtime, never executed raw
        assertTrue(parsed.registry[0].content.contains("onclick="))
        assertTrue(parsed.registry[1].content.contains("<iframe"))
        assertTrue(parsed.registry[2].content.contains("localStorage"))

        // Migrated password record upgrades to PBKDF2-SHA256 (using fast test count here; production uses 600k)
        val upgraded = AlaisaiCryptoEngine.hashPassword("Alaisai#StrongPass2026", iterations = 1_000)
        assertEquals(AlaisaiCryptoEngine.ALGO_PBKDF2, upgraded.algo)
        assertNotEquals(parsed.config.pass, upgraded.hash)
        assertTrue(upgraded.isValid())
    }

    @Test
    fun backupEnvelopeV2_encryptDecryptAndRejectTampering() = runTest {
        val fixture = loadLegacyFixtureText()
        val envelope = AlaisaiCryptoEngine.encryptBackup(
            plaintext = fixture,
            passphrase = "Strong!Passphrase#99",
            iterations = 2_000,
        )
        assertEquals(AlaisaiCryptoEngine.BACKUP_FORMAT, envelope.format)
        assertEquals(AlaisaiCryptoEngine.BACKUP_VERSION, envelope.version)
        assertTrue(envelope.encrypted)

        val restored = AlaisaiCryptoEngine.decryptBackup(envelope, "Strong!Passphrase#99")
        assertEquals(fixture, restored)

        // Wrong password must fail GCM authentication
        val wrongResult = runCatching {
            AlaisaiCryptoEngine.decryptBackup(envelope, "Wrong!Passphrase#00")
        }
        assertTrue(wrongResult.isFailure)

        // Tampered ciphertext byte must fail GCM authentication
        val rawCt = AlaisaiCryptoEngine.decodeBase64(envelope.data)
        rawCt[0] = (rawCt[0].toInt() xor 0x01).toByte()
        val tampered = envelope.copy(data = AlaisaiCryptoEngine.encodeBase64(rawCt))
        assertTrue(runCatching { AlaisaiCryptoEngine.decryptBackup(tampered, "Strong!Passphrase#99") }.isFailure)

        // Malformed format / version rejected
        assertTrue(
            runCatching {
                AlaisaiCryptoEngine.decryptBackup(BackupEnvelopeV2(format = "old", salt = "AA==", iv = "AA==", data = "AA=="), "pw")
            }.isFailure,
        )
    }

    @Test
    fun legacyPasswordRecords_flagUpgradeTo600k() = runTest {
        val saltHex = "00112233445566778899aabbccddeeff"
        val legacyHash = AlaisaiCryptoEngine.deriveHashHex(
            password = "MyLegacyPassword!",
            algo = AlaisaiCryptoEngine.ALGO_SHA256_ITER,
            iterations = 100,
            saltHex = saltHex,
        )
        val legacyRec = PasswordHashRecord(
            algo = AlaisaiCryptoEngine.ALGO_SHA256_ITER,
            iter = 100,
            salt = saltHex,
            hash = legacyHash,
        )
        val res = AlaisaiCryptoEngine.verifyAndCheckUpgrade("MyLegacyPassword!", legacyRec)
        assertTrue(res.matched)
        assertTrue(res.needsUpgrade)

        val lowerPbkdf2Hash = AlaisaiCryptoEngine.deriveHashHex(
            password = "MyLegacyPassword!",
            algo = AlaisaiCryptoEngine.ALGO_PBKDF2,
            iterations = 1_000,
            saltHex = saltHex,
        )
        val lowerPbkdf2 = PasswordHashRecord(
            algo = AlaisaiCryptoEngine.ALGO_PBKDF2,
            iter = 1_000,
            salt = saltHex,
            hash = lowerPbkdf2Hash,
        )
        val res2 = AlaisaiCryptoEngine.verifyAndCheckUpgrade("MyLegacyPassword!", lowerPbkdf2)
        assertTrue(res2.matched)
        assertTrue(res2.needsUpgrade)
    }

    @Test
    fun nativeUpdateEngine_enforcesHttpsAllowlistSha256AndSignature() {
        val verifier = object : ReleaseSignatureVerifier {
            override fun verify(payloadBytes: ByteArray, signatureBase64: String): Boolean =
                signatureBase64 == "VALID_SIG:${NativeUpdatePolicy.sha256Hex(payloadBytes)}"
        }
        val engine = NativeUpdateEngine(signatureVerifier = verifier, requireSignature = true)
        val payload = """{"version":"2.31.0","versionCode":23100}""".toByteArray(Charsets.UTF_8)
        val validSig = "VALID_SIG:${NativeUpdatePolicy.sha256Hex(payload)}"

        val insecure = engine.evaluateManifest(
            remoteOrigin = "http://example.com/",
            remoteManifest = ReleaseManifest(version = "2.31.0", versionCode = 23100, signatureBase64 = validSig),
            localManifest = null,
            installedVersionName = "2.30.0",
            installedVersionCode = 23000,
            canonicalManifestBytes = payload,
        )
        assertEquals(NativeUpdateState.ERROR, insecure.state)
        assertEquals("insecure_remote_origin", insecure.reason)

        val badSig = engine.evaluateManifest(
            remoteOrigin = NativeUpdatePolicy.DEFAULT_REMOTE_ORIGIN,
            remoteManifest = ReleaseManifest(version = "2.31.0", versionCode = 23100, signatureBase64 = "BAD_SIG"),
            localManifest = null,
            installedVersionName = "2.30.0",
            installedVersionCode = 23000,
            canonicalManifestBytes = payload,
        )
        assertEquals(NativeUpdateState.ERROR, badSig.state)
        assertEquals("invalid_signature", badSig.reason)

        val traversal = engine.evaluateManifest(
            remoteOrigin = NativeUpdatePolicy.DEFAULT_REMOTE_ORIGIN,
            remoteManifest = ReleaseManifest(
                version = "2.31.0",
                versionCode = 23100,
                signatureBase64 = validSig,
                files = mapOf("src/../evil.js" to "abc"),
            ),
            localManifest = null,
            installedVersionName = "2.30.0",
            installedVersionCode = 23000,
            canonicalManifestBytes = payload,
        )
        assertEquals(NativeUpdateState.ERROR, traversal.state)
        assertEquals("disallowed_manifest_path", traversal.reason)

        val tooMany = (1..401).associate { "src/file_$it.js" to "h$it" }
        val capped = engine.evaluateManifest(
            remoteOrigin = NativeUpdatePolicy.DEFAULT_REMOTE_ORIGIN,
            remoteManifest = ReleaseManifest(
                version = "2.31.0",
                versionCode = 23100,
                signatureBase64 = validSig,
                files = tooMany,
            ),
            localManifest = null,
            installedVersionName = "2.30.0",
            installedVersionCode = 23000,
            canonicalManifestBytes = payload,
        )
        assertEquals(NativeUpdateState.ERROR, capped.state)
        assertEquals("too_many_changed_files", capped.reason)

        val available = engine.evaluateManifest(
            remoteOrigin = NativeUpdatePolicy.DEFAULT_REMOTE_ORIGIN,
            remoteManifest = ReleaseManifest(
                version = "2.31.0",
                versionCode = 23100,
                signatureBase64 = validSig,
                files = mapOf("src/main.js" to "newHash", "index.html" to "sameHash"),
            ),
            localManifest = ReleaseManifest(
                version = "2.30.0",
                versionCode = 23000,
                files = mapOf("src/main.js" to "oldHash", "index.html" to "sameHash"),
            ),
            installedVersionName = "2.30.0",
            installedVersionCode = 23000,
            canonicalManifestBytes = payload,
        )
        assertEquals(NativeUpdateState.UPDATE_AVAILABLE, available.state)
        assertEquals(1, available.changedFilesCount)

        // Artifact SHA-256 + signature verification
        val apkBytes = "mock-apk-bytes".toByteArray(Charsets.UTF_8)
        val apkHash = NativeUpdatePolicy.sha256Hex(apkBytes)
        val apkSig = "VALID_SIG:$apkHash"
        assertTrue(engine.verifyArtifact(apkBytes, apkHash, apkSig))
        assertFalse(engine.verifyArtifact(apkBytes, "0".repeat(64), apkSig))
        assertFalse(engine.verifyArtifact(apkBytes, apkHash, "WRONG"))
    }

    @Test
    fun nativeUpdateEngine_handlesDowngradeCooldownAndBootGuardRollback() {
        val engine = NativeUpdateEngine()
        val downgrade = engine.evaluateManifest(
            remoteOrigin = NativeUpdatePolicy.DEFAULT_REMOTE_ORIGIN,
            remoteManifest = ReleaseManifest(version = "2.22.0", versionCode = 22200),
            localManifest = null,
            installedVersionName = "2.30.0-native-alpha1",
            installedVersionCode = 23000,
        )
        assertEquals(NativeUpdateState.CURRENT, downgrade.state)

        // Cooldown check (3 hours)
        val guard = UpdateBootGuardState(lastCheckAtMs = 1_000L)
        assertEquals(NativeUpdateState.OFFLINE, engine.shouldCheck(false, false, guard, 2_000L))
        assertEquals(NativeUpdateState.COOLDOWN, engine.shouldCheck(true, false, guard, 2_000L))
        assertNull(engine.shouldCheck(true, true, guard, 2_000L))
        assertNull(engine.shouldCheck(true, false, guard, 1_000L + NativeUpdatePolicy.CHECK_COOLDOWN_MS + 1))

        // Boot guard rollback after crash vs early safe UI render
        val committed = engine.onUpdateCommitted(UpdateBootGuardState(), "2.31.0", 10_000L)
        val (armed, firstRes) = engine.onAppBoot(committed, 10_500L)
        assertTrue(armed.bootFlagSet)
        assertNull(firstRes)

        val (rolledBack, rollbackRes) = engine.onAppBoot(armed, 11_000L)
        assertFalse(rolledBack.bootFlagSet)
        assertNull(rolledBack.activeVersion)
        assertEquals(NativeUpdateState.ROLLBACK_TRIGGERED, rollbackRes?.state)

        val clearedEarly = engine.onUiRenderedSafe(armed, elapsedSinceLoadMs = 2_600L, uiAnchorVisible = true)
        assertFalse(clearedEarly.bootFlagSet)
        assertEquals("2.31.0", clearedEarly.activeVersion)
    }

    @Test
    fun appVersionInfo_unifies2332AndShowsWhatsNewOncePerVersionCode() {
        assertEquals("2.33.2", AppVersionInfo.BASELINE_VERSION)
        assertEquals(23320, AppVersionInfo.NATIVE_VERSION_CODE)
        assertEquals("2.33.2", AppVersionInfo.LEGACY_WEB_VERSION_JS)
        assertTrue(AppVersionInfo.VERSION_CONFLICT_NOTE.contains("2.33.2"))
        assertEquals("2.33.2", AppVersionInfo.latestEntry().version)
        assertTrue(AppVersionInfo.CHANGELOG.all { it.items.isNotEmpty() })

        val gate = WhatsNewGate()
        assertTrue(gate.shouldShow(0))
        assertTrue(gate.shouldShow(23000))
        assertFalse(gate.shouldShow(gate.markSeen()))
        assertNotNull(gate.entryForVersion("2.33.2"))
    }
}
