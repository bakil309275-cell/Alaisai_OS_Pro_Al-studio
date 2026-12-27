package io.github.bakil309275.alaisai.core.security

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests proving byte-level compatibility with `src/security.js` (WebCrypto / OWASP 2.30.0 baseline).
 * Test vectors verified against both Python `hashlib` and Node.js WebCrypto `crypto.subtle`.
 */
class AlaisaiCryptoEngineTest {

    @Test
    fun pbkdf2_600k_matchesWebCryptoVector() = runTest {
        val actual = AlaisaiCryptoEngine.deriveHashHex(
            password = PASSWORD,
            algo = AlaisaiCryptoEngine.ALGO_PBKDF2,
            iterations = AlaisaiCryptoEngine.PBKDF2_ITERATIONS,
            saltHex = SALT_HEX,
        )
        assertEquals(EXPECTED_PBKDF2_600K, actual)
    }

    @Test
    fun pbkdf2_arabicUtf8_matchesWebCryptoVector() = runTest {
        val actual = AlaisaiCryptoEngine.deriveHashHex(
            password = ARABIC_PASSWORD,
            algo = AlaisaiCryptoEngine.ALGO_PBKDF2,
            iterations = 1_000,
            saltHex = ARABIC_SALT_HEX,
        )
        assertEquals(EXPECTED_PBKDF2_AR_1K, actual)
    }

    @Test
    fun legacyNative_120k_verifiesAndFlagsUpgrade() = runTest {
        val record = PasswordHashRecord(
            algo = AlaisaiCryptoEngine.ALGO_PBKDF2,
            iter = AlaisaiCryptoEngine.LEGACY_NATIVE_ITERATIONS,
            salt = SALT_HEX,
            hash = EXPECTED_PBKDF2_120K,
        )
        val ok = AlaisaiCryptoEngine.verifyAndCheckUpgrade(PASSWORD, record)
        assertTrue(ok.matched)
        assertTrue(ok.needsUpgrade)

        val bad = AlaisaiCryptoEngine.verifyAndCheckUpgrade("wrong-password", record)
        assertFalse(bad.matched)
        assertFalse(bad.needsUpgrade)
    }

    @Test
    fun legacySha256Iter_60k_verifiesAndFlagsUpgrade() = runTest {
        val record = PasswordHashRecord(
            algo = AlaisaiCryptoEngine.ALGO_SHA256_ITER,
            iter = AlaisaiCryptoEngine.LEGACY_FALLBACK_ITERATIONS,
            salt = SALT_HEX,
            hash = EXPECTED_SHA256_60K,
        )
        val ok = AlaisaiCryptoEngine.verifyAndCheckUpgrade(PASSWORD, record)
        assertTrue(ok.matched)
        assertTrue(ok.needsUpgrade)
    }

    @Test
    fun current_600k_verifiesWithoutUpgradeFlag() = runTest {
        val record = PasswordHashRecord(
            algo = AlaisaiCryptoEngine.ALGO_PBKDF2,
            iter = AlaisaiCryptoEngine.PBKDF2_ITERATIONS,
            salt = SALT_HEX,
            hash = EXPECTED_PBKDF2_600K,
        )
        val ok = AlaisaiCryptoEngine.verifyAndCheckUpgrade(PASSWORD, record)
        assertTrue(ok.matched)
        assertFalse(ok.needsUpgrade)
    }

    @Test
    fun decryptBackupV2_opensWebCryptoEnvelope() = runTest {
        val envelope = BackupEnvelopeV2(
            format = "alaisai-backup",
            version = 2,
            encrypted = true,
            kdf = "pbkdf2-sha256",
            iter = 600_000,
            salt = "ABEiM0RVZneImaq7zN3u/w==",
            iv = "ESIzRFVmd4iZAKq7",
            data = "i8HYG9PlWNC1vAu2QsYoj/x9llvR8Ne+XrSpS59UPqLy/SIRRHS7DoCnx1BazLC8XS8ETTeUi4aZ5MIARDP+MgLK1/dbdYB7T0+2nfRL9E+l0S69dFFuvpeqoqA=",
        )
        val plaintext = AlaisaiCryptoEngine.decryptBackup(envelope, PASSWORD)
        assertEquals(EXPECTED_BACKUP_PLAINTEXT, plaintext)
    }

    @Test
    fun backupV2_roundTrip_600k_and_legacy120k() = runTest {
        val payload = """{"format":"test","note":"النسخة الاحتياطية المشفّرة"}"""
        val env600 = AlaisaiCryptoEngine.encryptBackup(payload, PASSWORD, AlaisaiCryptoEngine.PBKDF2_ITERATIONS)
        assertEquals("alaisai-backup", env600.format)
        assertEquals(2, env600.version)
        assertTrue(env600.encrypted)
        assertEquals("pbkdf2-sha256", env600.kdf)
        assertEquals(600_000, env600.iter)
        assertEquals(payload, AlaisaiCryptoEngine.decryptBackup(env600, PASSWORD))

        val env120 = AlaisaiCryptoEngine.encryptBackup(payload, PASSWORD, AlaisaiCryptoEngine.LEGACY_NATIVE_ITERATIONS)
        assertEquals(120_000, env120.iter)
        assertEquals(payload, AlaisaiCryptoEngine.decryptBackup(env120, PASSWORD))
    }

    @Test(expected = IllegalArgumentException::class)
    fun decryptBackupV2_rejectsExcessiveIterations() = runTest {
        val bad = BackupEnvelopeV2(
            iter = 1_000_001,
            salt = "ABEiM0RVZneImaq7zN3u/w==",
            iv = "ESIzRFVmd4iZAKq7",
            data = "AAAA",
        )
        AlaisaiCryptoEngine.decryptBackup(bad, PASSWORD)
    }

    @Test
    fun passwordIssue_matchesLegacyRules() {
        assertNotNull(AlaisaiCryptoEngine.passwordIssue("12345"))
        assertNotNull(AlaisaiCryptoEngine.passwordIssue("123456"))
        assertNotNull(AlaisaiCryptoEngine.passwordIssue("aaaaaa"))
        assertNull(AlaisaiCryptoEngine.passwordIssue("Alaisai@2026"))
    }

    companion object {
        private const val PASSWORD = "Alaisai@2026"
        private const val SALT_HEX = "00112233445566778899aabbccddeeff"
        private const val ARABIC_PASSWORD = "العيسائي-2026"
        private const val ARABIC_SALT_HEX = "aabbccddeeff00112233445566778899"

        private const val EXPECTED_PBKDF2_600K =
            "21b0c375bf0324ef3ae170d2f9d502c1a535b12ff9612e7a110d987ec1eb1de1"
        private const val EXPECTED_PBKDF2_120K =
            "0e86560966805ce37ef5e3265bedee7d5a2d854e50351096b04afbfd556467b2"
        private const val EXPECTED_SHA256_60K =
            "eed993608145b37a20a095d909997562d78e40d3f4c93e541bc5ca933d6db7c7"
        private const val EXPECTED_PBKDF2_AR_1K =
            "b63f430f9855160970392a6f286202e4bf0817bd1f61d7fc37a453696e05e048"
        private const val EXPECTED_BACKUP_PLAINTEXT =
            """{"app":"alaisai-os-pro","ver":"2.30.0","note":"مرحباً بالعالم"}"""
    }
}
