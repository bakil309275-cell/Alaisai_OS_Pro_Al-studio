package io.github.bakil309275.alaisai.feature.addons

import io.github.bakil309275.alaisai.feature.compat.CompatSecurityPolicy
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LocalAddonAndKvStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json

    private fun validPackageJson(addonId: String = "المتجر الآمن"): String =
        json.encodeToString(
            AddonPackageDto(
                format = AddonPackageValidator.FORMAT,
                version = AddonPackageValidator.SUPPORTED_VERSION,
                id = addonId,
                files = listOf(
                    AddonPackageFileDto(
                        name = "manifest.json",
                        content = """{"name":"$addonId","version":"1.0.3","icon":"🛡️","description":"إضافة تجريبية","scripts":["main.js"],"styles":["style.css"]}""",
                        bin = false,
                    ),
                    AddonPackageFileDto(
                        name = "index.html",
                        content = "<!doctype html><html><head></head><body>OK</body></html>",
                        bin = false,
                    ),
                ),
            ),
        )

    // --- FileAddonKvStore ---

    @Test
    fun `file kv store persists across instances and isolates namespaces with hashed filenames`() = runTest {
        val dir = tempFolder.newFolder("compat_kv")
        val store1 = FileAddonKvStore(dir)
        store1.set("addon:alpha", "profile", """{"name":"A"}""")
        store1.set("addon:alpha", "count", "3")
        store1.set("addon:beta", "profile", """{"name":"B"}""")

        // Verify hashed filenames (raw addon IDs never leak to filesystem names).
        val files = dir.listFiles().orEmpty().map { it.name }
        assertEquals(2, files.size)
        assertTrue(files.all { it.startsWith("kv_") && it.endsWith(".json") })
        assertTrue(files.none { "alpha" in it || "beta" in it })

        // Reopen a fresh instance simulating app restart.
        val store2 = FileAddonKvStore(dir)
        assertEquals("""{"name":"A"}""", store2.get("addon:alpha", "profile"))
        assertEquals(listOf("count", "profile"), store2.keys("addon:alpha"))
        assertEquals("""{"name":"B"}""", store2.get("addon:beta", "profile"))

        store2.remove("addon:alpha", "count")
        assertNull(store2.get("addon:alpha", "count"))
        assertEquals(listOf("profile"), store2.keys("addon:alpha"))

        store2.clear("addon:alpha")
        assertTrue(store2.keys("addon:alpha").isEmpty())
        assertEquals("""{"name":"B"}""", store2.get("addon:beta", "profile"))
    }

    @Test
    fun `file kv store handles traversal namespace names and corrupt json safely`() = runTest {
        val dir = tempFolder.newFolder("compat_kv_sec")
        val store = FileAddonKvStore(dir)
        val evilNs = "../../etc/passwd"
        store.set(evilNs, "k", "v")
        assertEquals("v", store.get(evilNs, "k"))

        // Confirm file remained strictly inside dir.
        val canonicalDir = dir.canonicalFile.path + File.separator
        val storedFiles = dir.listFiles().orEmpty()
        assertEquals(1, storedFiles.size)
        assertTrue(storedFiles.first().canonicalFile.path.startsWith(canonicalDir))

        // Corrupt JSON fails closed to empty map.
        storedFiles.first().writeText("{not-valid-json", Charsets.UTF_8)
        assertNull(store.get(evilNs, "k"))
        assertTrue(store.keys(evilNs).isEmpty())
    }

    // --- LocalAddonPackageStore ---

    @Test
    fun `package store saves verifies sha256 loads sealed bundle and removes cleanly`() {
        val dir = tempFolder.newFolder("addon_pkgs")
        val store = LocalAddonPackageStore(dir)
        val raw = validPackageJson("مكتب آمن")
        val rawBytes = raw.toByteArray(Charsets.UTF_8)
        val sha = LocalAddonPackageStore.sha256Hex(rawBytes)

        val save = store.saveValidated(raw, expectedSha256 = sha, rawBytesForHash = rawBytes)
        assertTrue(save is AddonStoreSaveResult.Saved)
        val saved = save as AddonStoreSaveResult.Saved
        assertEquals("مكتب آمن", saved.pkg.id)
        assertEquals(sha, saved.fileSha256)
        assertTrue(saved.storageRelPath.startsWith("pkg_") && saved.storageRelPath.endsWith(".json"))
        assertTrue(store.exists("مكتب آمن"))

        val bundle = store.loadVerifiedBundle("مكتب آمن")
        bundle.requireVerified()
        assertEquals("مكتب آمن", bundle.addonId)
        assertTrue(bundle.validated)

        assertTrue(store.remove("مكتب آمن"))
        assertFalse(store.exists("مكتب آمن"))
    }

    @Test
    fun `package store rejects tampered sha256 and path traversal package`() {
        val dir = tempFolder.newFolder("addon_pkgs_sec")
        val store = LocalAddonPackageStore(dir)
        val raw = validPackageJson("good-id")
        val wrongSha = "0".repeat(64)

        val mismatch = store.saveValidated(raw, expectedSha256 = wrongSha)
        assertTrue(mismatch is AddonStoreSaveResult.Rejected)
        assertEquals("sha256-mismatch", (mismatch as AddonStoreSaveResult.Rejected).reasonCode)
        assertFalse(store.exists("good-id"))

        val traversalPkg = json.encodeToString(
            AddonPackageDto(
                format = AddonPackageValidator.FORMAT,
                version = AddonPackageValidator.SUPPORTED_VERSION,
                id = "evil-pkg",
                files = listOf(
                    AddonPackageFileDto("manifest.json", "{}", false),
                    AddonPackageFileDto("../escape.js", "alert(1)", false),
                ),
            ),
        )
        val rejected = store.saveValidated(traversalPkg)
        assertTrue(rejected is AddonStoreSaveResult.Rejected)
        assertFalse(store.exists("evil-pkg"))
    }

    @Test(expected = SecurityException::class)
    fun `package store rejects tampered file on disk during sandbox load`() {
        val dir = tempFolder.newFolder("addon_pkgs_tamper")
        val store = LocalAddonPackageStore(dir)
        val raw = validPackageJson("id-a")
        val saved = store.saveValidated(raw) as AddonStoreSaveResult.Saved

        // Overwrite with package carrying a mismatched ID.
        File(dir, saved.storageRelPath).writeText(validPackageJson("id-b"), Charsets.UTF_8)
        store.loadVerifiedBundle("id-a")
    }

    @Test
    fun `bundled asset path guard and external launch url validator block unsafe targets`() {
        assertTrue(LocalAddonPackageStore.isSafeBundledAssetPath("addons/p-3ba4d2b53abf.alaisai-addon.json"))
        assertFalse(LocalAddonPackageStore.isSafeBundledAssetPath("../addons/p-3ba4d2b53abf.alaisai-addon.json"))
        assertFalse(LocalAddonPackageStore.isSafeBundledAssetPath("addons/sub/p-1.alaisai-addon.json"))
        assertFalse(LocalAddonPackageStore.isSafeBundledAssetPath("addons/p-1.json"))
        assertFalse(LocalAddonPackageStore.isSafeBundledAssetPath("catalog_index.json"))

        assertTrue(CompatSecurityPolicy.isSafeExternalLaunchUrl("https://wa.me/967700000000"))
        assertFalse(CompatSecurityPolicy.isSafeExternalLaunchUrl("http://wa.me/967700000000"))
        assertFalse(CompatSecurityPolicy.isSafeExternalLaunchUrl("javascript:alert(1)"))
        assertFalse(CompatSecurityPolicy.isSafeExternalLaunchUrl("file:///etc/passwd"))
        assertFalse(CompatSecurityPolicy.isSafeExternalLaunchUrl("content://com.android.provider/1"))
        assertFalse(CompatSecurityPolicy.isSafeExternalLaunchUrl("intent://scan/#Intent;end"))
        assertFalse(CompatSecurityPolicy.isSafeExternalLaunchUrl("https://wa.me@evil.example/phish"))
    }
}
