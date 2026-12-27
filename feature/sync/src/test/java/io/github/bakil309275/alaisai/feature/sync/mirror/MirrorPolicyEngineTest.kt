package io.github.bakil309275.alaisai.feature.sync.mirror

import io.github.bakil309275.alaisai.feature.sync.SyncException
import io.github.bakil309275.alaisai.feature.sync.cloud.CloudProviderType
import io.github.bakil309275.alaisai.feature.sync.cloud.CloudPutResult
import io.github.bakil309275.alaisai.feature.sync.cloud.CloudStorageItem
import io.github.bakil309275.alaisai.feature.sync.cloud.CloudStorageProvider
import io.github.bakil309275.alaisai.feature.sync.cloud.MultiCloudHub
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MirrorPolicyEngineTest {

    private class MemoryCloudProvider(
        override val sourceId: String,
        override val sourceName: String,
        override val type: CloudProviderType,
    ) : CloudStorageProvider {
        val files = linkedMapOf<String, Pair<CloudStorageItem, ByteArray>>()
        var seq = 1
        var deletedRefs = mutableListOf<String>()

        override suspend fun list(): List<CloudStorageItem> = files.values.map { it.first }

        override suspend fun put(name: String, bytes: ByteArray, contentType: String): CloudPutResult {
            val ref = "ref_${seq++}"
            files[ref] = CloudStorageItem(
                sourceId = sourceId,
                sourceName = sourceName,
                ref = ref,
                name = name,
                sizeBytes = bytes.size.toLong(),
                contentType = contentType,
                modifiedAtMs = seq * 1_000L,
            ) to bytes
            return CloudPutResult(sourceId, ref, bytes.size.toLong())
        }

        override suspend fun get(ref: String): ByteArray =
            files[ref]?.second ?: throw SyncException("not_found", "missing")

        override suspend fun delete(ref: String) {
            deletedRefs.add(ref)
            files.remove(ref)
        }
    }

    @Test
    fun enforcesDurableSourceAndMandatoryEncryptionForAlaisaiCloud() = runTest {
        val hub = MultiCloudHub()
        val engine = MirrorPolicyEngine(hub, iterations = 1_000)

        assertFalse(MirrorPolicyRules.isDurableSource(CloudProviderType.LOCAL))
        assertFalse(MirrorPolicyRules.isDurableSource(CloudProviderType.LINK))
        assertTrue(MirrorPolicyRules.isDurableSource(CloudProviderType.ACLOUD))

        val localCfg = MirrorConfig(sourceId = "local", sourceType = CloudProviderType.LOCAL)
        assertTrue(runCatching { MirrorPolicyRules.validateConfig(localCfg, null) }.isFailure)

        val unencAcloud = MirrorConfig(
            sourceId = "ac1",
            sourceType = CloudProviderType.ACLOUD,
            encrypted = false,
        )
        assertTrue(runCatching { MirrorPolicyRules.validateConfig(unencAcloud, null) }.isFailure)

        val shortPw = MirrorConfig(
            sourceId = "ac1",
            sourceType = CloudProviderType.ACLOUD,
            encrypted = true,
        )
        assertTrue(runCatching { MirrorPolicyRules.validateConfig(shortPw, "123") }.isFailure)

        // Ensure payload builder strips secrets
        val stripped = MirrorPolicyRules.stripSecrets(
            mapOf(
                "notes" to "hello",
                "access_token" to "SECRET",
                "github_pat" to "ghp_xxx",
                "primsec" to "sealed_pw",
                "owner_key" to "ok_123",
            ),
        )
        assertEquals(mapOf("notes" to "hello"), stripped)
        assertNotNull(engine.buildPayloadBytes(stripped, encrypted = true, passphrase = "StrongPassword!", nowMs = 5_000L))
    }

    @Test
    fun encryptedPushReplacesOldRefAndFetchRemoteDecryptsOrRejectsWrongPassword() = runTest {
        val acloud = MemoryCloudProvider("ac1", "Alaisai Cloud", CloudProviderType.ACLOUD)
        val hub = MultiCloudHub().apply { registerProvider(acloud) }
        val engine = MirrorPolicyEngine(hub, iterations = 1_000)

        val cfg0 = MirrorConfig(
            sourceId = "ac1",
            sourceType = CloudProviderType.ACLOUD,
            mode = MirrorMode.PRIMARY,
            encrypted = true,
            dirty = true,
        )
        val raw = mapOf("notes" to "ملاحظة مشفرة", "auth_token" to "NEVER_EXPORT")
        val cfg1 = engine.push(cfg0, raw, passphrase = "SecretPass#2026", isOnline = true, nowMs = 10_000L)
        assertFalse(cfg1.dirty)
        assertEquals(MirrorSyncStatus.OK, engine.status)
        assertNotNull(cfg1.lastRef)

        val cfg2 = engine.push(
            cfg1.copy(dirty = true),
            mapOf("notes" to "تحديث ثانٍ"),
            passphrase = "SecretPass#2026",
            isOnline = true,
            nowMs = 20_000L,
        )
        assertTrue(acloud.deletedRefs.contains(cfg1.lastRef))
        assertEquals(1, acloud.files.size)

        // Fetch remote decrypts cleanly and excludes stripped secrets
        val remote = engine.fetchRemote("ac1", encrypted = true, passphrase = "SecretPass#2026")
        assertNotNull(remote)
        assertEquals(20_000L, remote!!.timestampMs)
        assertEquals("تحديث ثانٍ", remote.data["notes"])
        assertNull(remote.data["auth_token"])

        // Wrong password rejected clearly
        val badPw = runCatching {
            engine.fetchRemote("ac1", encrypted = true, passphrase = "WrongPass#9999")
        }
        assertTrue(badPw.isFailure)
        assertEquals("mirror_wrong_password", (badPw.exceptionOrNull() as? SyncException)?.code)
    }

    @Test
    fun startupEvaluatesDirtyOfflineAndNewerRemoteRestorePrompt() = runTest {
        val dav = MemoryCloudProvider("dav1", "Nextcloud", CloudProviderType.WEBDAV)
        val hub = MultiCloudHub().apply { registerProvider(dav) }
        val engine = MirrorPolicyEngine(hub, iterations = 1_000)

        assertEquals(MirrorStartupDecision.None, engine.evaluateStartup(null, null, isOnline = true))

        val dirtyCfg = MirrorConfig("dav1", CloudProviderType.WEBDAV, mode = MirrorMode.MIRROR, dirty = true)
        assertEquals(MirrorStartupDecision.PushDirty, engine.evaluateStartup(dirtyCfg, null, isOnline = true))

        val primaryCfg = MirrorConfig("dav1", CloudProviderType.WEBDAV, mode = MirrorMode.PRIMARY, lastSyncedAtMs = 5_000L)
        assertEquals(MirrorStartupDecision.PushInitial, engine.evaluateStartup(primaryCfg, null, isOnline = true))

        // Insert newer remote snapshot (+5s > 2s skew tolerance)
        engine.push(primaryCfg.copy(dirty = true), mapOf("k" to "v"), passphrase = null, isOnline = true, nowMs = 12_000L)
        val decision = engine.evaluateStartup(primaryCfg, passphrase = null, isOnline = true)
        assertTrue(decision is MirrorStartupDecision.OfferRestore)
        assertEquals(12_000L, (decision as MirrorStartupDecision.OfferRestore).candidate.timestampMs)

        // Within 2s clock skew -> UpToDate
        val upToDate = engine.evaluateStartup(primaryCfg.copy(lastSyncedAtMs = 11_000L), passphrase = null, isOnline = true)
        assertEquals(MirrorStartupDecision.UpToDate, upToDate)

        // Offline non-SAF push waits
        val waited = engine.push(dirtyCfg, mapOf("k" to "v"), null, isOnline = false)
        assertTrue(waited.dirty)
        assertEquals(MirrorSyncStatus.WAIT_OFFLINE, engine.status)
    }
}
