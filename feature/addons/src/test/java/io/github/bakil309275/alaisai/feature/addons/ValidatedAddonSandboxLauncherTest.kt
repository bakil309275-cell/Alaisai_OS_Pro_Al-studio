package io.github.bakil309275.alaisai.feature.addons

import io.github.bakil309275.alaisai.feature.compat.CompatAddonAssetHandler
import io.github.bakil309275.alaisai.feature.compat.CompatSecurityPolicy
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidatedAddonSandboxLauncherTest {

    private val json = Json

    private fun validPackageJson(addonId: String = "sample-addon"): String =
        json.encodeToString(
            AddonPackageDto(
                format = AddonPackageValidator.FORMAT,
                version = AddonPackageValidator.SUPPORTED_VERSION,
                id = addonId,
                files = listOf(
                    AddonPackageFileDto(
                        name = "manifest.json",
                        content = """{"name":"Sample","version":"1.0.2","icon":"🧩","scripts":["main.js"],"styles":["style.css"]}""",
                        bin = false,
                    ),
                    AddonPackageFileDto(
                        name = "index.html",
                        content = "<html><head></head><body>OK</body></html>",
                        bin = false,
                    ),
                ),
            ),
        )

    @Test
    fun `valid package produces verified compat sandbox bundle with matching sha256 seal`() {
        val raw = validPackageJson("sample-addon")
        val bundle = ValidatedAddonSandboxLauncher.fromRawJson(raw)
        bundle.requireVerified()

        assertEquals("sample-addon", bundle.addonId)
        assertTrue(bundle.validated)
        assertEquals(
            CompatSecurityPolicy.computeBundleSha256(bundle.addonId, bundle.files),
            bundle.sha256Seal,
        )

        val response = CompatAddonAssetHandler(bundle).resolve("/")
        assertEquals(200, response.statusCode)
        assertTrue(response.bytes.toString(Charsets.UTF_8).contains("window.Alaisai"))
    }

    @Test(expected = SecurityException::class)
    fun `rejects invalid package with path traversal before launching sandbox`() {
        val bad = json.encodeToString(
            AddonPackageDto(
                format = AddonPackageValidator.FORMAT,
                version = AddonPackageValidator.SUPPORTED_VERSION,
                id = "evil-addon",
                files = listOf(
                    AddonPackageFileDto("manifest.json", "{}", false),
                    AddonPackageFileDto("../escape.html", "<html></html>", false),
                ),
            ),
        )
        ValidatedAddonSandboxLauncher.fromRawJson(bad)
    }

    @Test(expected = SecurityException::class)
    fun `rejects tampered validated package seal mismatch`() {
        val result = AddonPackageValidator.validateJson(validPackageJson("tamper-test"))
        val valid = (result as AddonValidationResult.Valid).pkg
        val tampered = valid.copy(
            files = valid.files.map {
                if (it.name == "index.html") it.copy(content = "<html>hacked</html>") else it
            },
        )
        ValidatedAddonSandboxLauncher.fromValidatedPackage(tampered)
    }

    @Test
    fun `in memory kv store isolates keys across addon namespaces`() = runTest {
        val store = InMemoryAddonKvStore()
        store.set("addon:alpha", "key", "alpha-value")
        store.set("addon:beta", "key", "beta-value")

        assertEquals("alpha-value", store.get("addon:alpha", "key"))
        assertEquals("beta-value", store.get("addon:beta", "key"))
        store.clear("addon:alpha")
        assertNull(store.get("addon:alpha", "key"))
        assertEquals("beta-value", store.get("addon:beta", "key"))
    }
}
