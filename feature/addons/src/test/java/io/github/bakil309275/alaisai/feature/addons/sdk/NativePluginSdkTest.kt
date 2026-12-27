package io.github.bakil309275.alaisai.feature.addons.sdk

import androidx.compose.runtime.Composable
import io.github.bakil309275.alaisai.feature.addons.AddonLaunchOutcome
import io.github.bakil309275.alaisai.feature.addons.AddonPackageDto
import io.github.bakil309275.alaisai.feature.addons.AddonPackageFileDto
import io.github.bakil309275.alaisai.feature.addons.AddonPackageValidator
import io.github.bakil309275.alaisai.feature.addons.AddonRuntimeKind
import io.github.bakil309275.alaisai.feature.addons.UnifiedAddonCatalog
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NativePluginSdkTest {

    private class FakeHostBridge : NativePluginHostBridge {
        val toasts = mutableListOf<String>()
        val shares = mutableListOf<String>()
        val clips = mutableListOf<String>()

        override suspend fun showToast(message: String) { toasts.add(message) }
        override suspend fun shareText(text: String) { shares.add(text) }
        override suspend fun copyToClipboard(text: String) { clips.add(text) }
    }

    private class RecordingNetworkTransport(
        private val response: PluginHttpResponse = PluginHttpResponse(200, emptyMap(), "ok".toByteArray()),
    ) : NativePluginNetworkTransport {
        val captured = mutableListOf<PluginHttpRequest>()

        override suspend fun execute(request: PluginHttpRequest): PluginHttpResponse {
            captured.add(request)
            return response
        }
    }

    private class SamplePlugin(
        override val manifest: NativePluginManifest,
        private val failOnInit: Boolean = false,
        private val failOnStart: Boolean = false,
        private val failOnRender: Boolean = false,
    ) : AlaisaiNativePlugin {
        val events = mutableListOf<String>()

        override suspend fun onInitialize(context: NativePluginContext) {
            events.add("init")
            if (failOnInit) error("init-boom")
        }

        override suspend fun onStart(context: NativePluginContext) {
            events.add("start")
            if (failOnStart) error("start-boom")
        }

        override suspend fun onPause(context: NativePluginContext) {
            events.add("pause")
        }

        override suspend fun onStop(context: NativePluginContext) {
            events.add("stop")
        }

        override suspend fun onDispose(context: NativePluginContext) {
            events.add("dispose")
        }

        override fun renderEntryPoint(context: NativePluginContext): @Composable () -> Unit {
            events.add("render")
            if (failOnRender) throw IllegalStateException("render-boom")
            return {}
        }
    }

    private fun manifest(
        id: String = "native-notes",
        version: String = "1.0.0",
        sdkApiVersion: Int = NATIVE_PLUGIN_SDK_API_VERSION,
        permissions: Set<PluginPermission> = setOf(
            PluginPermission.STORAGE_LOCAL_READ,
            PluginPermission.STORAGE_LOCAL_WRITE,
            PluginPermission.UI_TOAST,
        ),
        limits: PluginResourceLimits = PluginResourceLimits(),
    ) = NativePluginManifest(
        id = id,
        name = "Native Notes",
        version = version,
        sdkApiVersion = sdkApiVersion,
        declaredPermissions = permissions,
        limits = limits,
    )

    private fun validLegacyAddonJson(id: String = "legacy-agri"): String =
        Json.encodeToString(
            AddonPackageDto(
                format = AddonPackageValidator.FORMAT,
                version = AddonPackageValidator.SUPPORTED_VERSION,
                id = id,
                files = listOf(
                    AddonPackageFileDto("manifest.json", """{"name":"Legacy Agri","version":"1.0.2"}""", false),
                    AddonPackageFileDto("index.html", "<html><body>Legacy</body></html>", false),
                ),
            ),
        )

    @Test
    fun `registers valid native plugin and executes complete lifecycle`() = runTest {
        val registry = NativePluginRegistry(clockMs = { 1000L })
        val plugin = SamplePlugin(manifest())

        assertTrue(registry.register(plugin) is PluginResult.Success)
        assertEquals(PluginLifecycleState.REGISTERED, registry.stateOf("native-notes"))

        assertTrue(registry.initialize("native-notes") is PluginResult.Success)
        assertEquals(PluginLifecycleState.INITIALIZED, registry.stateOf("native-notes"))

        // Invalid transition: cannot pause before starting
        val badPause = registry.pause("native-notes")
        assertTrue(badPause is PluginResult.Denied)

        assertTrue(registry.start("native-notes") is PluginResult.Success)
        assertEquals(PluginLifecycleState.STARTED, registry.stateOf("native-notes"))

        assertTrue(registry.renderEntryPointSafely("native-notes") is PluginResult.Success)
        assertTrue(registry.pause("native-notes") is PluginResult.Success)
        assertTrue(registry.stop("native-notes") is PluginResult.Success)
        assertTrue(registry.dispose("native-notes") is PluginResult.Success)
        assertEquals(PluginLifecycleState.DISPOSED, registry.stateOf("native-notes"))
        assertEquals(listOf("init", "start", "render", "pause", "stop", "dispose"), plugin.events)
    }

    @Test
    fun `rejects invalid manifests duplicate ids and unsafe network declarations`() {
        val registry = NativePluginRegistry()

        assertTrue(registry.register(SamplePlugin(manifest(id = "../evil"))) is PluginResult.Denied)
        assertTrue(registry.register(SamplePlugin(manifest(id = "bad-api", sdkApiVersion = 99))) is PluginResult.Denied)
        assertTrue(registry.register(SamplePlugin(manifest(id = "bad-ver", version = "v1"))) is PluginResult.Denied)

        // Declaring allowedNetworkHosts without network permission
        val undeclaredHosts = manifest(
            id = "undeclared-net",
            permissions = emptySet(),
            limits = PluginResourceLimits(allowedNetworkHosts = setOf("api.example.com")),
        )
        assertTrue(registry.register(SamplePlugin(undeclaredHosts)) is PluginResult.Denied)

        // Network permission with empty allowlist
        val emptyAllowlist = manifest(
            id = "empty-net",
            permissions = setOf(PluginPermission.NETWORK_HTTPS_ALLOWED_HOSTS),
            limits = PluginResourceLimits(allowedNetworkHosts = emptySet()),
        )
        assertTrue(registry.register(SamplePlugin(emptyAllowlist)) is PluginResult.Denied)

        // Wildcard, localhost, and private IP hosts forbidden
        for (badHost in listOf("*.example.com", "localhost", "127.0.0.1", "192.168.1.10", "internal.local")) { // NOSONAR — SSRF blocklist test fixtures
            val bad = manifest(
                id = "ssrf-test",
                permissions = setOf(PluginPermission.NETWORK_HTTPS_ALLOWED_HOSTS),
                limits = PluginResourceLimits(allowedNetworkHosts = setOf(badHost)),
            )
            assertTrue("Expected rejection for $badHost", registry.register(SamplePlugin(bad)) is PluginResult.Denied)
        }

        // Excessive storage quota rejected
        val hugeQuota = manifest(
            id = "huge-quota",
            limits = PluginResourceLimits(maxStorageBytes = PluginResourceLimits.HARD_MAX_STORAGE_BYTES + 1),
        )
        assertTrue(registry.register(SamplePlugin(hugeQuota)) is PluginResult.Denied)

        // Duplicate registration rejected
        assertTrue(registry.register(SamplePlugin(manifest(id = "dup-id"))) is PluginResult.Success)
        assertTrue(registry.register(SamplePlugin(manifest(id = "dup-id"))) is PluginResult.Denied)
    }

    @Test
    fun `denies undeclared permissions across storage network and host bridge`() = runTest {
        val bridge = FakeHostBridge()
        val transport = RecordingNetworkTransport()
        val registry = NativePluginRegistry(
            networkTransport = transport,
            hostBridge = bridge,
            clockMs = { 5000L },
        )
        val barePlugin = SamplePlugin(manifest(id = "bare-plugin", permissions = emptySet()))
        assertTrue(registry.register(barePlugin) is PluginResult.Success)
        val ctx = registry.contextOf("bare-plugin")!!

        val readRes = ctx.readStorage("k") as PluginResult.Denied
        assertEquals(PluginPermission.STORAGE_LOCAL_READ, readRes.permission)

        val writeRes = ctx.writeStorage("k", "v") as PluginResult.Denied
        assertEquals(PluginPermission.STORAGE_LOCAL_WRITE, writeRes.permission)

        val removeRes = ctx.removeStorage("k") as PluginResult.Denied
        assertEquals(PluginPermission.STORAGE_LOCAL_WRITE, removeRes.permission)

        val keysRes = ctx.listStorageKeys() as PluginResult.Denied
        assertEquals(PluginPermission.STORAGE_LOCAL_READ, keysRes.permission)

        val netRes = ctx.executeHttpsRequest(PluginHttpRequest(url = "https://api.example.com/data")) as PluginResult.Denied
        assertEquals(PluginPermission.NETWORK_HTTPS_ALLOWED_HOSTS, netRes.permission)
        assertTrue(transport.captured.isEmpty())

        val toastRes = ctx.showToast("hi") as PluginResult.Denied
        assertEquals(PluginPermission.UI_TOAST, toastRes.permission)
        val shareRes = ctx.shareText("hello") as PluginResult.Denied
        assertEquals(PluginPermission.SHARE_SHEET, shareRes.permission)
        val clipRes = ctx.copyToClipboard("clip") as PluginResult.Denied
        assertEquals(PluginPermission.CLIPBOARD_WRITE, clipRes.permission)

        assertTrue(bridge.toasts.isEmpty())
        assertTrue(bridge.shares.isEmpty())
        assertTrue(bridge.clips.isEmpty())
    }

    @Test
    fun `isolates storage namespaces and enforces key and byte quotas`() = runTest {
        val storage = InMemoryNativePluginStorage()
        val registry = NativePluginRegistry(storage = storage)
        val limits = PluginResourceLimits(maxStorageKeys = 2, maxStorageBytes = 20)

        registry.register(SamplePlugin(manifest(id = "plugin-a", limits = limits)))
        registry.register(SamplePlugin(manifest(id = "plugin-b", limits = limits)))
        val ctxA = registry.contextOf("plugin-a")!!
        val ctxB = registry.contextOf("plugin-b")!!

        assertTrue(ctxA.writeStorage("secret", "alpha") is PluginResult.Success)
        assertNull((ctxB.readStorage("secret") as PluginResult.Success).value)
        assertEquals("alpha", (ctxA.readStorage("secret") as PluginResult.Success).value)

        // Invalid key blocked
        assertTrue(ctxA.writeStorage("../escape", "x") is PluginResult.Denied)

        // Second key fits
        assertTrue(ctxA.writeStorage("k2", "12345") is PluginResult.Success)
        // Third key rejected by key limit
        assertEquals("storage-key-limit", (ctxA.writeStorage("k3", "x") as PluginResult.Denied).code)
        // Overwriting existing key beyond byte limit rejected
        assertEquals("storage-quota-exceeded", (ctxA.writeStorage("k2", "x".repeat(30)) as PluginResult.Denied).code)
    }

    @Test
    fun `enforces https host allowlist strips sensitive headers and rate limits`() = runTest {
        var now = 10_000L
        val transport = RecordingNetworkTransport()
        val registry = NativePluginRegistry(networkTransport = transport, clockMs = { now })
        val netPlugin = SamplePlugin(
            manifest(
                id = "net-plugin",
                permissions = setOf(PluginPermission.NETWORK_HTTPS_ALLOWED_HOSTS),
                limits = PluginResourceLimits(
                    allowedNetworkHosts = setOf("api.example.com"),
                    maxNetworkRequestsPerMinute = 2,
                    maxRequestBytes = 16,
                ),
            ),
        )
        assertTrue(registry.register(netPlugin) is PluginResult.Success)
        val ctx = registry.contextOf("net-plugin")!!

        // Non-HTTPS blocked
        assertEquals("https-origin-required", (ctx.executeHttpsRequest(PluginHttpRequest(url = "http://api.example.com/a")) as PluginResult.Denied).code)
        // Userinfo spoofing blocked
        assertEquals("https-origin-required", (ctx.executeHttpsRequest(PluginHttpRequest(url = "https://api.example.com@evil.com/a")) as PluginResult.Denied).code)
        // Host not in allowlist blocked
        assertEquals("network-host-not-declared", (ctx.executeHttpsRequest(PluginHttpRequest(url = "https://other.example.com/a")) as PluginResult.Denied).code)
        // Oversized body blocked
        assertEquals("request-too-large", (ctx.executeHttpsRequest(PluginHttpRequest(method = "POST", url = "https://api.example.com/a", body = ByteArray(32))) as PluginResult.Denied).code)

        // Allowed call strips sensitive headers
        val res1 = ctx.executeHttpsRequest(
            PluginHttpRequest(
                method = "get",
                url = "https://api.example.com/ok",
                headers = mapOf(
                    "Accept" to "application/json",
                    "Authorization" to "Bearer secret",
                    "Cookie" to "sid=123",
                    "X-Owner-Key" to "owner-secret",
                    "X-Cloud-Key" to "cloud-secret",
                ),
            ),
        )
        assertTrue(res1 is PluginResult.Success)
        val sentHeaders = transport.captured.single().headers
        assertEquals(mapOf("Accept" to "application/json"), sentHeaders)

        // Rate limit allows 2 calls per minute, blocks 3rd
        assertTrue(ctx.executeHttpsRequest(PluginHttpRequest(url = "https://api.example.com/2")) is PluginResult.Success)
        assertEquals("network-rate-limited", (ctx.executeHttpsRequest(PluginHttpRequest(url = "https://api.example.com/3")) as PluginResult.Denied).code)

        // Window rolls after 60s
        now += 61_000L
        assertTrue(ctx.executeHttpsRequest(PluginHttpRequest(url = "https://api.example.com/4")) is PluginResult.Success)
    }

    @Test
    fun `isolates faults so one crashing plugin never crashes host or sibling plugins`() = runTest {
        val registry = NativePluginRegistry(clockMs = { 777L })
        val crashingInit = SamplePlugin(manifest(id = "crash-init"), failOnInit = true)
        val crashingRender = SamplePlugin(manifest(id = "crash-render"), failOnRender = true)
        val healthy = SamplePlugin(manifest(id = "healthy-plugin"))

        registry.register(crashingInit)
        registry.register(crashingRender)
        registry.register(healthy)

        // Init crash contained
        val initRes = registry.initialize("crash-init") as PluginResult.Failed
        assertEquals("crash-init", initRes.fault.pluginId)
        assertEquals("onInitialize", initRes.fault.phase)
        assertEquals(PluginLifecycleState.FAILED, registry.stateOf("crash-init"))
        assertEquals(1, registry.faultsOf("crash-init").size)

        // Render crash contained
        assertTrue(registry.initialize("crash-render") is PluginResult.Success)
        assertTrue(registry.start("crash-render") is PluginResult.Success)
        val renderRes = registry.renderEntryPointSafely("crash-render") as PluginResult.Failed
        assertEquals("renderEntryPoint", renderRes.fault.phase)
        assertEquals(PluginLifecycleState.FAILED, registry.stateOf("crash-render"))

        // Healthy sibling completely unaffected
        assertTrue(registry.initialize("healthy-plugin") is PluginResult.Success)
        assertTrue(registry.start("healthy-plugin") is PluginResult.Success)
        assertTrue(registry.renderEntryPointSafely("healthy-plugin") is PluginResult.Success)
        assertEquals(PluginLifecycleState.STARTED, registry.stateOf("healthy-plugin"))
        assertTrue(registry.faultsOf("healthy-plugin").isEmpty())
    }

    @Test
    fun `unified catalog distinguishes 7b compat addons from 7c native plugins and blocks id conflicts`() = runTest {
        val catalog = UnifiedAddonCatalog()

        val legacyReg = catalog.registerLegacyPackageJson(validLegacyAddonJson("legacy-agri"))
        assertTrue(legacyReg is PluginResult.Success)
        val nativeReg = catalog.registerNativePlugin(SamplePlugin(manifest(id = "native-notes")))
        assertTrue(nativeReg is PluginResult.Success)

        // Cross-kind ID conflict rejected
        assertTrue(catalog.registerNativePlugin(SamplePlugin(manifest(id = "legacy-agri"))) is PluginResult.Denied)
        assertTrue(catalog.registerLegacyPackageJson(validLegacyAddonJson("native-notes")) is PluginResult.Denied)

        assertEquals(AddonRuntimeKind.COMPAT_WEB_SANDBOX, catalog.runtimeKindOf("legacy-agri"))
        assertEquals(AddonRuntimeKind.NATIVE_COMPOSE_SDK, catalog.runtimeKindOf("native-notes"))
        assertEquals(1, catalog.listByKind(AddonRuntimeKind.COMPAT_WEB_SANDBOX).size)
        assertEquals(1, catalog.listByKind(AddonRuntimeKind.NATIVE_COMPOSE_SDK).size)
        assertEquals(2, catalog.listCatalog().size)

        // Launch dispatches accurately per runtime kind
        val legacyLaunch = catalog.prepareLaunch("legacy-agri")
        assertTrue(legacyLaunch is AddonLaunchOutcome.LaunchCompatSandbox)

        val nativeLaunch = catalog.prepareLaunch("native-notes")
        assertTrue(nativeLaunch is AddonLaunchOutcome.LaunchNativePlugin)
        assertEquals(PluginLifecycleState.STARTED, catalog.nativeRegistry.stateOf("native-notes"))

        // Missing addon rejected cleanly
        val missing = catalog.prepareLaunch("does-not-exist") as AddonLaunchOutcome.Rejected
        assertEquals("addon-not-found", missing.errorCode)
        assertFalse(missing.addonId.isEmpty())
    }
}
