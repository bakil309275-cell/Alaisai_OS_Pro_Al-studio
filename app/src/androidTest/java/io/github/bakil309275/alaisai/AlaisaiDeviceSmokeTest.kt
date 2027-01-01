package io.github.bakil309275.alaisai

import android.content.pm.PackageManager
import android.security.NetworkSecurityPolicy
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.bakil309275.alaisai.core.database.AlaisaiDatabase
import io.github.bakil309275.alaisai.core.design.util.AlaisaiI18n
import io.github.bakil309275.alaisai.core.security.AesGcmVaultFileCipher
import io.github.bakil309275.alaisai.core.security.VaultFileCipher
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.GeneralSecurityException

/**
 * Android Instrumentation smoke test suite for running on real devices or emulators.
 * Verifies core runtime invariants:
 * - Application package identity
 * - Scoped FileProvider authority registration for CompatBridge shares
 * - Android NetworkSecurityConfig policy (blocks public HTTP, allows localhost/127.0.0.1 only)
 * - In-memory Room database creation without destructive fallback
 * - Real Android AES-256-GCM streaming Vault encryption and tamper detection
 * - Real runtime AR/EN localization lookup
 */
@RunWith(AndroidJUnit4::class)
class AlaisaiDeviceSmokeTest {

    @Test
    fun appContextAndFileProviderAreConfigured() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("io.github.bakil309275.alaisai", context.packageName)

        val expectedAuthority = "${context.packageName}.fileprovider"
        val provider = context.packageManager.resolveContentProvider(
            expectedAuthority,
            PackageManager.MATCH_DEFAULT_ONLY,
        )
        assertNotNull("Expected FileProvider registered for $expectedAuthority", provider)
        assertFalse("FileProvider must not be exported", provider?.exported ?: true)
    }

    @Test
    fun networkSecurityConfigBlocksPublicHttpAndScopesLocalhost() {
        val policy = NetworkSecurityPolicy.getInstance()
        assertFalse("Public cleartext HTTP must remain blocked", policy.isCleartextTrafficPermitted("example.com"))
        assertTrue("Localhost loopback should be permitted for local WebDAV tests", policy.isCleartextTrafficPermitted("127.0.0.1"))
        assertTrue("localhost loopback should be permitted for local WebDAV tests", policy.isCleartextTrafficPermitted("localhost"))
    }

    @Test
    fun roomDatabaseOpensCleanlyInMemory() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, AlaisaiDatabase::class.java)
            .build()
        try {
            assertTrue(db.openHelper.writableDatabase.isOpen)
        } finally {
            db.close()
        }
    }

    @Test
    fun vaultCipherRoundTripAndTamperDetectionWorkOnAndroidRuntime() {
        val cipher = AesGcmVaultFileCipher.fromHex(AesGcmVaultFileCipher.generateKeyHex(), chunkSizeBytes = 128)
        val payload = "محتوى مشفر على جهاز أندرويد حقيقي — اختبار AES-256-GCM".toByteArray(Charsets.UTF_8)
        val encrypted = ByteArrayOutputStream()
        cipher.encryptStream(ByteArrayInputStream(payload), encrypted, "device|smoke") { _, _ -> }
        val ciphertext = encrypted.toByteArray()
        assertTrue(VaultFileCipher.hasVaultMagic(ciphertext))

        val decrypted = ByteArrayOutputStream()
        cipher.decryptStream(ByteArrayInputStream(ciphertext), decrypted, "device|smoke") { _, _ -> }
        assertArrayEquals(payload, decrypted.toByteArray())

        val tampered = ciphertext.copyOf()
        tampered[tampered.size - 1] = (tampered[tampered.size - 1].toInt() xor 0x01).toByte()
        var rejected = false
        try {
            cipher.decryptStream(ByteArrayInputStream(tampered), ByteArrayOutputStream(), "device|smoke") { _, _ -> }
        } catch (_: GeneralSecurityException) {
            rejected = true
        }
        assertTrue("Tampered ciphertext must fail GCM authentication", rejected)
    }

    @Test
    fun localizationSwitchesCleanlyBetweenArabicAndEnglish() {
        assertEquals("Alaisai Pro", AlaisaiI18n.t("العيسائي برو", "en"))
        assertEquals("العيسائي برو", AlaisaiI18n.t("العيسائي برو", "ar"))
    }
}
