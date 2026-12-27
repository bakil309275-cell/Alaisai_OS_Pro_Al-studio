package io.github.bakil309275.alaisai.feature.addons.sdk

import androidx.compose.runtime.Composable
import io.github.bakil309275.alaisai.feature.addons.AddonPackageValidator
import kotlinx.coroutines.CancellationException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Default no-op [NativePluginHostBridge] useful for headless tests or previews.
 */
object NoOpPluginHostBridge : NativePluginHostBridge {
    override suspend fun showToast(message: String) = Unit
    override suspend fun shareText(text: String) = Unit
    override suspend fun copyToClipboard(text: String) = Unit
}

/**
 * Fault-isolated registry managing Native SDK plugins (Phase 7c).
 *
 * Guarantees:
 * - Strict manifest validation before any plugin code executes
 * - Deterministic lifecycle transitions per plugin
 * - Complete fault isolation: an exception thrown by one plugin transitions ONLY that plugin
 *   to [PluginLifecycleState.FAILED] and records a sanitized [PluginFaultRecord] without
 *   crashing the host app or affecting other registered plugins
 */
class NativePluginRegistry(
    private val storage: NativePluginStorage = InMemoryNativePluginStorage(),
    private val networkTransport: NativePluginNetworkTransport? = null,
    private val hostBridge: NativePluginHostBridge = NoOpPluginHostBridge,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private class Entry(
        val plugin: AlaisaiNativePlugin,
        val context: NativePluginContext,
        @Volatile var state: PluginLifecycleState = PluginLifecycleState.REGISTERED,
        val faults: CopyOnWriteArrayList<PluginFaultRecord> = CopyOnWriteArrayList(),
    )

    private val entries = ConcurrentHashMap<String, Entry>()

    /**
     * Validates [manifest] against SDK v1 security and resource rules.
     * Returns `null` when valid or a concise machine-readable error code when rejected.
     */
    fun validateManifest(manifest: NativePluginManifest): String? {
        if (!AddonPackageValidator.isValidAddonName(manifest.id)) return "invalid-plugin-id"
        if (manifest.sdkApiVersion != NATIVE_PLUGIN_SDK_API_VERSION) return "unsupported-sdk-api"
        if (manifest.name.isBlank() || manifest.name.length > MAX_NAME_CHARS) return "invalid-plugin-name"
        if (!AddonPackageValidator.VER_RE.matches(manifest.version)) return "invalid-plugin-version"
        if (manifest.description.length > MAX_DESCRIPTION_CHARS) return "description-too-long"
        if (manifest.author.length > MAX_AUTHOR_CHARS) return "author-too-long"

        val limits = manifest.limits
        if (limits.maxStorageBytes !in 1..PluginResourceLimits.HARD_MAX_STORAGE_BYTES) {
            return "invalid-storage-byte-limit"
        }
        if (limits.maxStorageKeys !in 1..PluginResourceLimits.HARD_MAX_STORAGE_KEYS) {
            return "invalid-storage-key-limit"
        }
        if (limits.maxRequestBytes !in 1..PluginResourceLimits.HARD_MAX_REQUEST_BYTES) {
            return "invalid-request-byte-limit"
        }
        if (limits.maxNetworkRequestsPerMinute !in 0..PluginResourceLimits.HARD_MAX_NETWORK_RPM) {
            return "invalid-network-rpm-limit"
        }

        val hasNetworkPermission = PluginPermission.NETWORK_HTTPS_ALLOWED_HOSTS in manifest.declaredPermissions
        if (!hasNetworkPermission && limits.allowedNetworkHosts.isNotEmpty()) {
            return "undeclared-network-hosts"
        }
        if (hasNetworkPermission) {
            if (limits.allowedNetworkHosts.isEmpty()) return "missing-allowed-hosts"
            for (host in limits.allowedNetworkHosts) {
                if (NativePluginContext.isDisallowedHost(host)) return "invalid-allowed-host"
            }
        }
        return null
    }

    /**
     * Validates and registers a Native SDK plugin without executing its code.
     */
    fun register(plugin: AlaisaiNativePlugin): PluginResult<NativePluginManifest> {
        val manifest = plugin.manifest
        val error = validateManifest(manifest)
        if (error != null) {
            return PluginResult.Denied(error)
        }
        val context = NativePluginContext(
            pluginId = manifest.id,
            declaredPermissions = manifest.declaredPermissions.toSet(),
            limits = manifest.limits.copy(
                allowedNetworkHosts = manifest.limits.allowedNetworkHosts.map { it.lowercase() }.toSet(),
            ),
            storage = storage,
            networkTransport = networkTransport,
            hostBridge = hostBridge,
            clockMs = clockMs,
        )
        val candidate = Entry(plugin = plugin, context = context)
        val existing = entries.putIfAbsent(manifest.id, candidate)
        if (existing != null) {
            return PluginResult.Denied("plugin-already-registered")
        }
        return PluginResult.Success(manifest)
    }

    fun listRegistered(): List<NativePluginManifest> =
        entries.values.map { it.plugin.manifest }.sortedBy { it.id }

    fun stateOf(pluginId: String): PluginLifecycleState? = entries[pluginId]?.state

    fun faultsOf(pluginId: String): List<PluginFaultRecord> =
        entries[pluginId]?.faults?.toList().orEmpty()

    fun contextOf(pluginId: String): NativePluginContext? = entries[pluginId]?.context

    suspend fun initialize(pluginId: String): PluginResult<PluginLifecycleState> =
        transition(
            pluginId = pluginId,
            phase = "onInitialize",
            allowedFrom = setOf(PluginLifecycleState.REGISTERED),
            target = PluginLifecycleState.INITIALIZED,
        ) { plugin, ctx -> plugin.onInitialize(ctx) }

    suspend fun start(pluginId: String): PluginResult<PluginLifecycleState> =
        transition(
            pluginId = pluginId,
            phase = "onStart",
            allowedFrom = setOf(
                PluginLifecycleState.INITIALIZED,
                PluginLifecycleState.PAUSED,
                PluginLifecycleState.STOPPED,
            ),
            target = PluginLifecycleState.STARTED,
        ) { plugin, ctx -> plugin.onStart(ctx) }

    suspend fun pause(pluginId: String): PluginResult<PluginLifecycleState> =
        transition(
            pluginId = pluginId,
            phase = "onPause",
            allowedFrom = setOf(PluginLifecycleState.STARTED),
            target = PluginLifecycleState.PAUSED,
        ) { plugin, ctx -> plugin.onPause(ctx) }

    suspend fun stop(pluginId: String): PluginResult<PluginLifecycleState> =
        transition(
            pluginId = pluginId,
            phase = "onStop",
            allowedFrom = setOf(PluginLifecycleState.STARTED, PluginLifecycleState.PAUSED),
            target = PluginLifecycleState.STOPPED,
        ) { plugin, ctx -> plugin.onStop(ctx) }

    suspend fun dispose(pluginId: String): PluginResult<PluginLifecycleState> =
        transition(
            pluginId = pluginId,
            phase = "onDispose",
            allowedFrom = setOf(
                PluginLifecycleState.REGISTERED,
                PluginLifecycleState.INITIALIZED,
                PluginLifecycleState.STARTED,
                PluginLifecycleState.PAUSED,
                PluginLifecycleState.STOPPED,
                PluginLifecycleState.FAILED,
            ),
            target = PluginLifecycleState.DISPOSED,
        ) { plugin, ctx -> plugin.onDispose(ctx) }

    /**
     * Safely obtains the plugin's Jetpack Compose entry point, isolating any exception.
     */
    fun renderEntryPointSafely(pluginId: String): PluginResult<@Composable () -> Unit> {
        val entry = entries[pluginId] ?: return PluginResult.Denied("plugin-not-found")
        if (entry.state != PluginLifecycleState.STARTED) {
            return PluginResult.Denied("plugin-not-started")
        }
        return try {
            PluginResult.Success(entry.plugin.renderEntryPoint(entry.context))
        } catch (t: Throwable) {
            val fault = recordFault(entry, "renderEntryPoint", t)
            PluginResult.Failed(fault)
        }
    }

    /**
     * Disposes (fault-isolated) and removes a plugin from the registry.
     */
    suspend fun unregister(pluginId: String): PluginResult<Boolean> {
        val entry = entries.remove(pluginId) ?: return PluginResult.Success(false)
        if (entry.state != PluginLifecycleState.DISPOSED) {
            try {
                entry.plugin.onDispose(entry.context)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                recordFault(entry, "onDispose", t)
            }
            entry.state = PluginLifecycleState.DISPOSED
        }
        return PluginResult.Success(true)
    }

    private suspend fun transition(
        pluginId: String,
        phase: String,
        allowedFrom: Set<PluginLifecycleState>,
        target: PluginLifecycleState,
        action: suspend (AlaisaiNativePlugin, NativePluginContext) -> Unit,
    ): PluginResult<PluginLifecycleState> {
        val entry = entries[pluginId] ?: return PluginResult.Denied("plugin-not-found")
        if (entry.state !in allowedFrom) {
            return PluginResult.Denied("invalid-lifecycle-transition:${entry.state}->${target}")
        }
        return try {
            action(entry.plugin, entry.context)
            entry.state = target
            PluginResult.Success(target)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val fault = recordFault(entry, phase, t)
            PluginResult.Failed(fault)
        }
    }

    private fun recordFault(entry: Entry, phase: String, error: Throwable): PluginFaultRecord {
        entry.state = PluginLifecycleState.FAILED
        val fault = PluginFaultRecord(
            pluginId = entry.plugin.manifest.id,
            phase = phase,
            errorCode = error::class.simpleName ?: "unexpected-error",
            timestampMs = clockMs(),
        )
        entry.faults.add(fault)
        return fault
    }

    companion object {
        private const val MAX_NAME_CHARS = 60
        private const val MAX_DESCRIPTION_CHARS = 240
        private const val MAX_AUTHOR_CHARS = 60
    }
}
