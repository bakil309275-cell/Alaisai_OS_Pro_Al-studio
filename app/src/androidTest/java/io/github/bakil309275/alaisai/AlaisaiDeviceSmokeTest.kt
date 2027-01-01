package io.github.bakil309275.alaisai

import android.content.pm.PackageManager
import android.security.NetworkSecurityPolicy
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.bakil309275.alaisai.core.database.AlaisaiDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * First Android Instrumentation smoke test suite for running on real devices or emulators.
 * Verifies core runtime invariants:
 * - Application package identity
 * - Scoped FileProvider authority registration for CompatBridge shares
 * - Android NetworkSecurityConfig policy (blocks public HTTP, allows localhost/127.0.0.1 only)
 * - In-memory Room database creation without destructive fallback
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
}
