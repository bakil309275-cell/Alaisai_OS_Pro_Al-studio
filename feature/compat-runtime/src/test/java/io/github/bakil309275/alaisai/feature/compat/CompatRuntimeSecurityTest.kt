package io.github.bakil309275.alaisai.feature.compat

import io.github.bakil309275.alaisai.core.security.AlaisaiCryptoEngine
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompatRuntimeSecurityTest {

    private class FakeKvStore : CompatKvStore {
        private val data = mutableMapOf<String, MutableMap<String, String>>()

        override suspend fun get(namespace: String, key: String): String? =
            data[namespace]?.get(key)

        override suspend fun set(namespace: String, key: String, value: String) {
            data.getOrPut(namespace) { mutableMapOf() }[key] = value
        }

        override suspend fun remove(namespace: String, key: String) {
            data[namespace]?.remove(key)
        }

        override suspend fun keys(namespace: String): List<String> =
            data[namespace]?.keys?.sorted().orEmpty()

        override suspend fun clear(namespace: String) {
            data.remove(namespace)
        }
    }

    private fun buildValidBundle(
        addonId: String = "demo-addon",
        files: List<CompatSandboxFile> = listOf(
            CompatSandboxFile("manifest.json", """{"name":"Demo","version":"1.0.0"}""", false),
            CompatSandboxFile("index.html", "<!doctype html><html><head><title>Demo</title></head><body><h1>Hi</h1></body></html>", false),
            CompatSandboxFile("notes/info.txt", "hello world", false),
            CompatSandboxFile(
                "assets/icon.png",
                AlaisaiCryptoEngine.encodeBase64(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)),
                true,
            ),
        ),
        allowExternalNetwork: Boolean = false,
    ): CompatSandboxBundle = CompatSandboxBundle(
        addonId = addonId,
        manifest = CompatSandboxManifest(
            id = addonId,
            name = "Demo",
            icon = "🧩",
            version = "1.0.0",
            scripts = listOf("main.js"),
            styles = listOf("style.css"),
        ),
        files = files,
        sha256Seal = CompatSecurityPolicy.computeBundleSha256(addonId, files),
        validated = true,
        allowExternalNetwork = allowExternalNetwork,
    )

    private fun parseResponse(raw: String) = Json.parseToJsonElement(raw).jsonObject

    // --- Bundle Verification ---

    @Test(expected = SecurityException::class)
    fun `rejects unvalidated bundle in asset handler`() {
        val unvalidated = buildValidBundle().copy(validated = false)
        CompatAddonAssetHandler(unvalidated)
    }

    @Test(expected = SecurityException::class)
    fun `rejects unvalidated bundle in bridge dispatcher`() {
        val unvalidated = buildValidBundle().copy(validated = false)
        CompatBridgeDispatcher(unvalidated, FakeKvStore()) {}
    }

    @Test(expected = SecurityException::class)
    fun `rejects tampered file content against sha256 seal`() {
        val valid = buildValidBundle()
        val tamperedFiles = valid.files.map {
            if (it.name == "notes/info.txt") it.copy(content = "tampered!") else it
        }
        valid.copy(files = tamperedFiles).requireVerified()
    }

    @Test(expected = SecurityException::class)
    fun `rejects bundle missing manifest json`() {
        val files = listOf(CompatSandboxFile("index.html", "<h1>No manifest</h1>", false))
        val seal = CompatSecurityPolicy.computeBundleSha256("no-manifest", files)
        CompatSandboxBundle(
            addonId = "no-manifest",
            manifest = CompatSandboxManifest("no-manifest", "No", "🧩", "1.0.0", emptyList(), emptyList()),
            files = files,
            sha256Seal = seal,
            validated = true,
        ).requireVerified()
    }

    @Test(expected = SecurityException::class)
    fun `rejects bundle with path traversal filename`() {
        val files = listOf(
            CompatSandboxFile("manifest.json", "{}", false),
            CompatSandboxFile("../escape.txt", "bad", false),
        )
        val seal = CompatSecurityPolicy.computeBundleSha256("bad-path", files)
        CompatSandboxBundle(
            addonId = "bad-path",
            manifest = CompatSandboxManifest("bad-path", "Bad", "🧩", "1.0.0", emptyList(), emptyList()),
            files = files,
            sha256Seal = seal,
            validated = true,
        ).requireVerified()
    }

    // --- Security Policy ---

    @Test
    fun `generates distinct isolated virtual hosts per addon id`() {
        val hostA = CompatSecurityPolicy.virtualHostForAddon("addon-a")
        val hostB = CompatSecurityPolicy.virtualHostForAddon("addon-b")
        assertNotEquals(hostA, hostB)
        assertTrue(hostA.endsWith(".${CompatRuntimeContract.VIRTUAL_ORIGIN_HOST}"))
        assertTrue(hostB.endsWith(".${CompatRuntimeContract.VIRTUAL_ORIGIN_HOST}"))
    }

    @Test
    fun `blocks unsafe schemes external hosts and userinfo spoofing`() {
        val host = CompatSecurityPolicy.virtualHostForAddon("demo-addon")
        assertTrue(CompatSecurityPolicy.isAllowedRequestUrl("https://$host/index.html", host))
        assertFalse(CompatSecurityPolicy.isAllowedRequestUrl("http://$host/index.html", host))
        assertFalse(CompatSecurityPolicy.isAllowedRequestUrl("file:///etc/passwd", host))
        assertFalse(CompatSecurityPolicy.isAllowedRequestUrl("content://com.example/secret", host))
        assertFalse(CompatSecurityPolicy.isAllowedRequestUrl("javascript:alert(1)", host))
        assertFalse(CompatSecurityPolicy.isAllowedRequestUrl("intent://scan/#Intent;end", host))
        assertFalse(CompatSecurityPolicy.isAllowedRequestUrl("https://evil.example.com/steal", host))
        assertFalse(CompatSecurityPolicy.isAllowedRequestUrl("https://$host@evil.example.com/steal", host))
        // Explicit opt-in still blocks non-HTTPS and userinfo tricks
        assertTrue(CompatSecurityPolicy.isAllowedRequestUrl("https://api.example.com/data", host, allowExternalNetwork = true))
        assertFalse(CompatSecurityPolicy.isAllowedRequestUrl("http://api.example.com/data", host, allowExternalNetwork = true))
        assertFalse(CompatSecurityPolicy.isAllowedRequestUrl("https://$host@evil.example.com/", host, allowExternalNetwork = true))
    }

    @Test
    fun `blocks encoded and raw path traversal attempts`() {
        assertNull(CompatSecurityPolicy.normalizeAndValidateAssetPath("../secret.txt"))
        assertNull(CompatSecurityPolicy.normalizeAndValidateAssetPath("assets/../../secret.txt"))
        assertNull(CompatSecurityPolicy.normalizeAndValidateAssetPath("assets\\secret.txt"))
        assertNull(CompatSecurityPolicy.normalizeAndValidateAssetPath("%2e%2e/secret.txt"))
        assertNull(CompatSecurityPolicy.normalizeAndValidateAssetPath("%2fetc%2fpasswd"))
        assertNull(CompatSecurityPolicy.normalizeAndValidateAssetPath("a%5cb"))
        assertEquals("index.html", CompatSecurityPolicy.normalizeAndValidateAssetPath("/"))
        assertEquals("notes/info.txt", CompatSecurityPolicy.normalizeAndValidateAssetPath("/notes/info.txt?v=1#top"))
    }

    @Test
    fun `csp defaults to connect-src none and locks frame object base form`() {
        val csp = CompatSecurityPolicy.buildCspHeader(allowExternalNetwork = false)
        assertTrue(csp.contains("default-src 'none'"))
        assertTrue(csp.contains("connect-src 'none'"))
        assertTrue(csp.contains("frame-src 'none'"))
        assertTrue(csp.contains("object-src 'none'"))
        assertTrue(csp.contains("base-uri 'none'"))
        assertTrue(csp.contains("form-action 'none'"))
    }

    // --- Asset Handler ---

    @Test
    fun `injects csp meta shim and hardening headers into index html without duplication`() {
        val handler = CompatAddonAssetHandler(buildValidBundle())
        val response = handler.resolve("/")
        assertEquals(200, response.statusCode)
        assertEquals("text/html", response.mimeType)
        assertEquals("nosniff", response.headers["X-Content-Type-Options"])
        assertEquals("DENY", response.headers["X-Frame-Options"])
        assertEquals("no-referrer", response.headers["Referrer-Policy"])
        assertEquals("no-store", response.headers["Cache-Control"])
        val html = response.bytes.toString(Charsets.UTF_8)
        assertTrue(html.contains("http-equiv=\"Content-Security-Policy\""))
        assertTrue(html.contains("window.Alaisai"))
        assertTrue(html.contains(CompatBridgeProtocol.JS_PORT_NAME))

        // Ensure already-bootstrapped HTML is not double-injected.
        val files = listOf(
            CompatSandboxFile("manifest.json", "{}", false),
            CompatSandboxFile("index.html", html, false),
        )
        val reHandler = CompatAddonAssetHandler(buildValidBundle(files = files))
        val reHtml = reHandler.resolve("/index.html").bytes.toString(Charsets.UTF_8)
        assertEquals(1, reHtml.split("alaisai-sandbox-csp-v1").size - 1)
        assertEquals(1, reHtml.split("window.Alaisai.__nativeSandbox").size - 1)
    }

    @Test
    fun `injects bootstrap even when html lacks head tag`() {
        val files = listOf(
            CompatSandboxFile("manifest.json", "{}", false),
            CompatSandboxFile("index.html", "<div>Bare fragment</div>", false),
        )
        val response = CompatAddonAssetHandler(buildValidBundle(files = files)).resolve("index.html")
        val html = response.bytes.toString(Charsets.UTF_8)
        assertEquals(200, response.statusCode)
        assertTrue(html.startsWith("<head>"))
        assertTrue(html.contains("<div>Bare fragment</div>"))
    }

    @Test
    fun `asset handler blocks traversal manifest access and handles binary decoding`() {
        val handler = CompatAddonAssetHandler(buildValidBundle())
        assertEquals(403, handler.resolve("../secret").statusCode)
        assertEquals(403, handler.resolve("%2e%2e/secret").statusCode)
        assertEquals(403, handler.resolve("manifest.json").statusCode)
        assertEquals(404, handler.resolve("missing.js").statusCode)

        val png = handler.resolve("assets/icon.png")
        assertEquals(200, png.statusCode)
        assertEquals("image/png", png.mimeType)
        assertArrayEquals(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47), png.bytes)
    }

    @Test
    fun `asset handler returns 500 on corrupted binary base64`() {
        val files = listOf(
            CompatSandboxFile("manifest.json", "{}", false),
            CompatSandboxFile("assets/bad.woff2", "not-valid-base64!!!", true),
        )
        val response = CompatAddonAssetHandler(buildValidBundle(files = files)).resolve("assets/bad.woff2")
        assertEquals(500, response.statusCode)
    }

    // --- Bridge Dispatcher ---

    @Test
    fun `bridge rejects wrong origin subframe unknown method and oversized payload`() = runTest {
        val bundle = buildValidBundle()
        val dispatcher = CompatBridgeDispatcher(bundle, FakeKvStore()) {}

        val wrongOrigin = parseResponse(
            dispatcher.handleMessage("""{"id":"m1","method":"files"}""", "https://evil.example.com", true),
        )
        assertFalse(wrongOrigin["ok"]!!.jsonPrimitive.boolean)
        assertEquals("origin-rejected", wrongOrigin["error"]!!.jsonPrimitive.content)

        val subframe = parseResponse(
            dispatcher.handleMessage("""{"id":"m2","method":"files"}""", bundle.virtualOrigin, false),
        )
        assertFalse(subframe["ok"]!!.jsonPrimitive.boolean)
        assertEquals("subframe-blocked", subframe["error"]!!.jsonPrimitive.content)

        val unknownMethod = parseResponse(
            dispatcher.handleMessage("""{"id":"m3","method":"exec"}""", bundle.virtualOrigin, true),
        )
        assertFalse(unknownMethod["ok"]!!.jsonPrimitive.boolean)
        assertEquals("method-not-allowed", unknownMethod["error"]!!.jsonPrimitive.content)

        val oversized = "x".repeat(CompatRuntimeContract.MAX_BRIDGE_MESSAGE_CHARS + 10)
        val tooLarge = parseResponse(
            dispatcher.handleMessage(oversized, bundle.virtualOrigin, true),
        )
        assertFalse(tooLarge["ok"]!!.jsonPrimitive.boolean)
        assertEquals("message-too-large", tooLarge["error"]!!.jsonPrimitive.content)
    }

    @Test
    fun `bridge supports all seven allowed methods blocks traversal and isolates namespaces`() = runTest {
        val kv = FakeKvStore()
        val toasts = mutableListOf<String>()
        val bundleA = buildValidBundle(addonId = "addon-alpha")
        val bundleB = buildValidBundle(addonId = "addon-beta")
        val bridgeA = CompatBridgeDispatcher(bundleA, kv) { toasts.add(it) }
        val bridgeB = CompatBridgeDispatcher(bundleB, kv) {}

        // files excludes manifest.json
        val filesRes = parseResponse(bridgeA.handleMessage("""{"id":"f1","method":"files"}""", bundleA.virtualOrigin, true))
        val names = filesRes["result"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertTrue("index.html" in names)
        assertTrue("notes/info.txt" in names)
        assertFalse("manifest.json" in names)

        // file reads text and binary data URI, blocks manifest.json & traversal
        val txtRes = parseResponse(bridgeA.handleMessage("""{"id":"f2","method":"file","path":"notes/info.txt"}""", bundleA.virtualOrigin, true))
        assertEquals("hello world", txtRes["result"]!!.jsonPrimitive.content)

        val binRes = parseResponse(bridgeA.handleMessage("""{"id":"f3","method":"file","path":"assets/icon.png"}""", bundleA.virtualOrigin, true))
        assertTrue(binRes["result"]!!.jsonPrimitive.content.startsWith("data:image/png;base64,"))

        val manifestRes = parseResponse(bridgeA.handleMessage("""{"id":"f4","method":"file","path":"manifest.json"}""", bundleA.virtualOrigin, true))
        assertEquals("file-restricted", manifestRes["error"]!!.jsonPrimitive.content)

        val escapeRes = parseResponse(bridgeA.handleMessage("""{"id":"f5","method":"file","path":"../other/secret"}""", bundleA.virtualOrigin, true))
        assertEquals("path-blocked", escapeRes["error"]!!.jsonPrimitive.content)

        // set / get / keys / remove with namespace isolation
        assertTrue(parseResponse(bridgeA.handleMessage("""{"id":"k1","method":"set","key":"token","value":"alpha-secret"}""", bundleA.virtualOrigin, true))["ok"]!!.jsonPrimitive.boolean)
        val getA = parseResponse(bridgeA.handleMessage("""{"id":"k2","method":"get","key":"token"}""", bundleA.virtualOrigin, true))
        assertEquals("alpha-secret", getA["result"]!!.jsonPrimitive.content)

        val getB = parseResponse(bridgeB.handleMessage("""{"id":"k3","method":"get","key":"token"}""", bundleB.virtualOrigin, true))
        assertTrue(getB["result"] is JsonNull)

        val keysB = parseResponse(bridgeB.handleMessage("""{"id":"k4","method":"keys"}""", bundleB.virtualOrigin, true))
        assertTrue(keysB["result"]!!.jsonArray.isEmpty())

        assertTrue(parseResponse(bridgeA.handleMessage("""{"id":"k5","method":"remove","key":"token"}""", bundleA.virtualOrigin, true))["ok"]!!.jsonPrimitive.boolean)
        assertTrue(parseResponse(bridgeA.handleMessage("""{"id":"k6","method":"get","key":"token"}""", bundleA.virtualOrigin, true))["result"] is JsonNull)

        // invalid key rejected
        val badKey = parseResponse(bridgeA.handleMessage("""{"id":"k7","method":"set","key":"../bad key","value":"x"}""", bundleA.virtualOrigin, true))
        assertEquals("invalid-key", badKey["error"]!!.jsonPrimitive.content)

        // toast works and truncates to 240 chars
        val longMsg = "t".repeat(300)
        assertTrue(parseResponse(bridgeA.handleMessage("""{"id":"t1","method":"toast","message":"$longMsg"}""", bundleA.virtualOrigin, true))["ok"]!!.jsonPrimitive.boolean)
        assertEquals(listOf("t".repeat(240)), toasts)
    }

    @Test
    fun `bridge enforces kv key limit and byte quota`() = runTest {
        val bundle = buildValidBundle()
        val dispatcher = CompatBridgeDispatcher(bundle, FakeKvStore()) {}

        for (i in 0 until CompatRuntimeContract.MAX_KV_KEYS_PER_ADDON) {
            val res = parseResponse(
                dispatcher.handleMessage("""{"id":"i$i","method":"set","key":"k$i","value":"v"}""", bundle.virtualOrigin, true),
            )
            assertTrue(res["ok"]!!.jsonPrimitive.boolean)
        }
        val overflowKey = parseResponse(
            dispatcher.handleMessage("""{"id":"over","method":"set","key":"extra","value":"v"}""", bundle.virtualOrigin, true),
        )
        assertEquals("kv-key-limit", overflowKey["error"]!!.jsonPrimitive.content)

        // Fresh store to test byte quota directly
        val quotaDispatcher = CompatBridgeDispatcher(bundle, FakeKvStore()) {}
        val hugeVal = "a".repeat(CompatRuntimeContract.MAX_KV_BYTES_PER_ADDON + 1)
        val overflowBytes = parseResponse(
            quotaDispatcher.handleMessage("""{"id":"q1","method":"set","key":"big","value":"$hugeVal"}""", bundle.virtualOrigin, true),
        )
        assertEquals("kv-quota-exceeded", overflowBytes["error"]!!.jsonPrimitive.content)
    }

    @Test
    fun `forged CSP and shim markers inside comments or weakened meta still get real sandbox bootstrap`() {
        val evilHtml = """
            <!doctype html>
            <html>
              <head>
                <!-- alaisai-sandbox-csp-v1 window.Alaisai.__nativeSandbox data-alaisai-shim="alaisai-sandbox-shim-v1" -->
                <meta data-alaisai-csp="alaisai-sandbox-csp-v1" http-equiv="Content-Security-Policy" content="default-src *">
              </head>
              <body><p>untrusted</p></body>
            </html>
        """.trimIndent()
        val files = listOf(
            CompatSandboxFile("manifest.json", """{"id":"spoof","name":"Spoof"}""", false),
            CompatSandboxFile("index.html", evilHtml, false),
        )
        val bundle = CompatSandboxBundle(
            addonId = "spoof",
            manifest = CompatSandboxManifest("spoof", "Spoof", "?", "1.0", emptyList(), emptyList()),
            files = files,
            sha256Seal = CompatSecurityPolicy.computeBundleSha256("spoof", files),
            validated = true,
        )
        val served = String(CompatAddonAssetHandler(bundle).resolve("index.html").bytes, Charsets.UTF_8)
        val expectedCsp = CompatSecurityPolicy.buildCspHeader(allowExternalNetwork = false)
        assertTrue(
            "Expected genuine sandbox CSP meta tag to be injected despite spoofed comment/weak meta",
            served.contains("content=\"$expectedCsp\""),
        )
        assertTrue(
            "Expected genuine tagged shim script to be injected despite spoofed comment",
            served.contains("<script data-alaisai-shim=\"${CompatBridgeProtocol.SHIM_ATTR_VALUE}\">"),
        )
    }

    @Test
    fun `allowedExternalHosts restricts both CSP connect-src and request URL policy to exact HTTPS hosts`() {
        val allowlist = setOf("API.EXAMPLE.COM", "*.wildcard.com", "https://bad-scheme.com", "cdn.example.org")
        val normalized = CompatSecurityPolicy.normalizeAllowedHosts(allowlist)
        assertEquals(listOf("api.example.com", "cdn.example.org"), normalized)

        val csp = CompatSecurityPolicy.buildCspHeader(
            allowExternalNetwork = true,
            allowedExternalHosts = allowlist,
        )
        assertTrue(csp.contains("connect-src 'self' https://api.example.com https://cdn.example.org"))
        assertFalse(csp.contains("https://wildcard.com"))
        assertFalse(csp.contains("bad-scheme"))

        val virtualHost = CompatSecurityPolicy.virtualHostForAddon("scoped-addon")
        assertTrue(
            CompatSecurityPolicy.isAllowedRequestUrl(
                "https://api.example.com/v1/data",
                virtualHost,
                allowExternalNetwork = true,
                allowedExternalHosts = allowlist,
            ),
        )
        assertFalse(
            CompatSecurityPolicy.isAllowedRequestUrl(
                "https://other.example.com/v1/data",
                virtualHost,
                allowExternalNetwork = true,
                allowedExternalHosts = allowlist,
            ),
        )
        assertFalse(
            CompatSecurityPolicy.isAllowedRequestUrl(
                "http://api.example.com/v1/data",
                virtualHost,
                allowExternalNetwork = true,
                allowedExternalHosts = allowlist,
            ),
        )
        assertFalse(
            CompatSecurityPolicy.isAllowedRequestUrl(
                "https://api.example.com@evil.com/steal",
                virtualHost,
                allowExternalNetwork = true,
                allowedExternalHosts = allowlist,
            ),
        )
    }

    @Test
    fun `bridge enforces default-deny permissions validation and isolation for print share and vault`() = runTest {
        val printed = mutableListOf<CompatPrintRequest>()
        val shared = mutableListOf<CompatShareRequest>()
        val vaultData = mutableMapOf<String, MutableMap<String, String>>()
        val hostHandler = object : CompatHostActionHandler {
            override fun requestPrint(request: CompatPrintRequest) {
                printed.add(request)
            }

            override fun requestShare(request: CompatShareRequest) {
                shared.add(request)
            }
        }
        val vaultPort = object : CompatVaultPort {
            override suspend fun listKeys(namespace: String): List<String> =
                vaultData[namespace]?.keys?.sorted().orEmpty()

            override suspend fun getText(namespace: String, key: String): String? =
                vaultData[namespace]?.get(key)

            override suspend fun putText(namespace: String, key: String, name: String, value: String): Boolean {
                vaultData.getOrPut(namespace) { mutableMapOf() }[key] = value
                return true
            }

            override suspend fun delete(namespace: String, key: String): Boolean =
                vaultData[namespace]?.remove(key) != null
        }

        // Default bundle denies all three extended capabilities
        val deniedBundle = buildValidBundle(addonId = "locked-addon")
        val deniedBridge = CompatBridgeDispatcher(deniedBundle, FakeKvStore(), hostHandler, vaultPort) {}
        assertEquals(
            "permission-denied",
            parseResponse(deniedBridge.handleMessage("""{"id":"p1","method":"print","content":"hi"}""", deniedBundle.virtualOrigin, true))["error"]!!.jsonPrimitive.content,
        )
        assertEquals(
            "permission-denied",
            parseResponse(deniedBridge.handleMessage("""{"id":"s1","method":"share","content":"hi"}""", deniedBundle.virtualOrigin, true))["error"]!!.jsonPrimitive.content,
        )
        assertEquals(
            "permission-denied",
            parseResponse(deniedBridge.handleMessage("""{"id":"v1","method":"vault","op":"list"}""", deniedBundle.virtualOrigin, true))["error"]!!.jsonPrimitive.content,
        )

        // Granted bundle validates inputs and isolates vault namespaces
        val grantedA = buildValidBundle(addonId = "cap-alpha").copy(allowPrint = true, allowShare = true, allowVault = true)
        val grantedB = buildValidBundle(addonId = "cap-beta").copy(allowVault = true)
        val bridgeA = CompatBridgeDispatcher(grantedA, FakeKvStore(), hostHandler, vaultPort) {}
        val bridgeB = CompatBridgeDispatcher(grantedB, FakeKvStore(), hostHandler, vaultPort) {}

        assertTrue(parseResponse(bridgeA.handleMessage("""{"id":"p2","method":"print","title":"Invoice","content":"Total: 10"}""", grantedA.virtualOrigin, true))["ok"]!!.jsonPrimitive.boolean)
        assertEquals(1, printed.size)
        assertEquals("Invoice", printed.first().title)

        // Share rejects unsafe MIME type & oversized base64
        assertEquals(
            "unsupported-mime-type",
            parseResponse(bridgeA.handleMessage("""{"id":"s2","method":"share","fileName":"x.apk","mimeType":"application/vnd.android.package-archive","base64":"AAAA"}""", grantedA.virtualOrigin, true))["error"]!!.jsonPrimitive.content,
        )
        assertTrue(parseResponse(bridgeA.handleMessage("""{"id":"s3","method":"share","title":"Note","content":"hello share"}""", grantedA.virtualOrigin, true))["ok"]!!.jsonPrimitive.boolean)
        assertEquals(1, shared.size)

        // Vault writes strictly under addon:cap-alpha and stays invisible to addon:cap-beta
        assertTrue(parseResponse(bridgeA.handleMessage("""{"id":"v2","method":"vault","op":"put","key":"note1","value":"secret-alpha"}""", grantedA.virtualOrigin, true))["ok"]!!.jsonPrimitive.boolean)
        assertEquals(
            "secret-alpha",
            parseResponse(bridgeA.handleMessage("""{"id":"v3","method":"vault","op":"get","key":"note1"}""", grantedA.virtualOrigin, true))["result"]!!.jsonPrimitive.content,
        )
        assertTrue(parseResponse(bridgeB.handleMessage("""{"id":"v4","method":"vault","op":"get","key":"note1"}""", grantedB.virtualOrigin, true))["result"] is JsonNull)
        assertTrue(parseResponse(bridgeA.handleMessage("""{"id":"v5","method":"vault","op":"delete","key":"note1"}""", grantedA.virtualOrigin, true))["result"]!!.jsonPrimitive.boolean)
    }
}
