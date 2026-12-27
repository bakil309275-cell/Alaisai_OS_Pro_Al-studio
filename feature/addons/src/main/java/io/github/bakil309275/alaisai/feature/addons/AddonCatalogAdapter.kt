package io.github.bakil309275.alaisai.feature.addons

import androidx.compose.runtime.Composable
import io.github.bakil309275.alaisai.feature.addons.sdk.AlaisaiNativePlugin
import io.github.bakil309275.alaisai.feature.addons.sdk.NativePluginManifest
import io.github.bakil309275.alaisai.feature.addons.sdk.NativePluginRegistry
import io.github.bakil309275.alaisai.feature.addons.sdk.PluginLifecycleState
import io.github.bakil309275.alaisai.feature.addons.sdk.PluginPermission
import io.github.bakil309275.alaisai.feature.addons.sdk.PluginResult
import io.github.bakil309275.alaisai.feature.compat.CompatSandboxBundle
import java.util.concurrent.ConcurrentHashMap

/**
 * Explicit runtime classification separating legacy HTML/CSS/JS/WOFF2 add-ons (Phase 7b)
 * from native Kotlin + Jetpack Compose SDK plugins (Phase 7c).
 */
enum class AddonRuntimeKind {
    /** Runs inside `:feature:compat-runtime` (`WebViewAssetLoader` + restricted `WebMessageListener`). */
    COMPAT_WEB_SANDBOX,

    /** Runs natively via `:feature:addons` Native Plugin SDK with Jetpack Compose and zero WebView. */
    NATIVE_COMPOSE_SDK,
}

/**
 * Unified catalog representation surfacing runtime kind and declared permissions before launch.
 */
sealed interface CatalogAddonDescriptor {
    val id: String
    val name: String
    val icon: String
    val version: String
    val runtimeKind: AddonRuntimeKind
    val declaredPermissions: Set<PluginPermission>

    data class LegacyCompatAddon(
        override val id: String,
        override val name: String,
        override val icon: String,
        override val version: String,
        val sha256Seal: String,
        val allowExternalNetwork: Boolean,
    ) : CatalogAddonDescriptor {
        override val runtimeKind: AddonRuntimeKind = AddonRuntimeKind.COMPAT_WEB_SANDBOX
        override val declaredPermissions: Set<PluginPermission> = emptySet()
    }

    data class NativeSdkAddon(
        val manifest: NativePluginManifest,
        val lifecycleState: PluginLifecycleState,
    ) : CatalogAddonDescriptor {
        override val id: String = manifest.id
        override val name: String = manifest.name
        override val icon: String = manifest.icon
        override val version: String = manifest.version
        override val runtimeKind: AddonRuntimeKind = AddonRuntimeKind.NATIVE_COMPOSE_SDK
        override val declaredPermissions: Set<PluginPermission> = manifest.declaredPermissions
    }
}

/**
 * Safe, typed launch outcome directing the host shell to either the isolated Web sandbox (7b)
 * or a native Jetpack Compose entry point (7c) without throwing exceptions into host UI.
 */
sealed interface AddonLaunchOutcome {
    data class LaunchCompatSandbox(
        val bundle: CompatSandboxBundle,
    ) : AddonLaunchOutcome

    data class LaunchNativePlugin(
        val pluginId: String,
        val entryPoint: @Composable () -> Unit,
    ) : AddonLaunchOutcome

    data class Rejected(
        val addonId: String,
        val runtimeKind: AddonRuntimeKind?,
        val errorCode: String,
    ) : AddonLaunchOutcome
}

/**
 * Unified adapter/registry bridging both legacy compatibility add-ons (7b) and
 * Native Plugin SDK add-ons (7c) inside the catalog and launcher.
 *
 * Prevents ID collisions across runtime kinds and guarantees legacy bundles still pass
 * `AddonPackageValidator` + SHA-256 verification before launching.
 */
class UnifiedAddonCatalog(
    val nativeRegistry: NativePluginRegistry = NativePluginRegistry(),
) {
    private val legacyBundles = ConcurrentHashMap<String, CompatSandboxBundle>()

    fun registerLegacyPackageJson(
        rawJson: String,
        allowExternalNetwork: Boolean = false,
    ): PluginResult<CatalogAddonDescriptor.LegacyCompatAddon> {
        val bundle = runCatching {
            ValidatedAddonSandboxLauncher.fromRawJson(rawJson, allowExternalNetwork)
        }.getOrElse { err ->
            return PluginResult.Denied(err.message ?: "legacy-validation-failed")
        }
        return storeLegacyBundle(bundle)
    }

    fun registerLegacyValidated(
        pkg: ValidatedAddonPackage,
        allowExternalNetwork: Boolean = false,
    ): PluginResult<CatalogAddonDescriptor.LegacyCompatAddon> {
        val bundle = runCatching {
            ValidatedAddonSandboxLauncher.fromValidatedPackage(pkg, allowExternalNetwork)
        }.getOrElse { err ->
            return PluginResult.Denied(err.message ?: "legacy-validation-failed")
        }
        return storeLegacyBundle(bundle)
    }

    fun registerNativePlugin(
        plugin: AlaisaiNativePlugin,
    ): PluginResult<CatalogAddonDescriptor.NativeSdkAddon> {
        val id = plugin.manifest.id
        if (legacyBundles.containsKey(id)) {
            return PluginResult.Denied("addon-id-conflict-with-compat")
        }
        return when (val result = nativeRegistry.register(plugin)) {
            is PluginResult.Success -> {
                val state = nativeRegistry.stateOf(id) ?: PluginLifecycleState.REGISTERED
                PluginResult.Success(
                    CatalogAddonDescriptor.NativeSdkAddon(
                        manifest = result.value,
                        lifecycleState = state,
                    ),
                )
            }
            is PluginResult.Denied -> result
            is PluginResult.Failed -> result
        }
    }

    fun runtimeKindOf(addonId: String): AddonRuntimeKind? = when {
        legacyBundles.containsKey(addonId) -> AddonRuntimeKind.COMPAT_WEB_SANDBOX
        nativeRegistry.stateOf(addonId) != null -> AddonRuntimeKind.NATIVE_COMPOSE_SDK
        else -> null
    }

    fun listCatalog(): List<CatalogAddonDescriptor> {
        val compat = legacyBundles.values.map { bundle ->
            CatalogAddonDescriptor.LegacyCompatAddon(
                id = bundle.addonId,
                name = bundle.manifest.name,
                icon = bundle.manifest.icon,
                version = bundle.manifest.version,
                sha256Seal = bundle.sha256Seal,
                allowExternalNetwork = bundle.allowExternalNetwork,
            )
        }
        val native = nativeRegistry.listRegistered().map { manifest ->
            CatalogAddonDescriptor.NativeSdkAddon(
                manifest = manifest,
                lifecycleState = nativeRegistry.stateOf(manifest.id) ?: PluginLifecycleState.REGISTERED,
            )
        }
        return (compat + native).sortedBy { it.id }
    }

    fun listByKind(kind: AddonRuntimeKind): List<CatalogAddonDescriptor> =
        listCatalog().filter { it.runtimeKind == kind }

    suspend fun prepareLaunch(addonId: String): AddonLaunchOutcome {
        val legacy = legacyBundles[addonId]
        if (legacy != null) {
            return runCatching {
                legacy.requireVerified()
                AddonLaunchOutcome.LaunchCompatSandbox(legacy)
            }.getOrElse { err ->
                AddonLaunchOutcome.Rejected(
                    addonId = addonId,
                    runtimeKind = AddonRuntimeKind.COMPAT_WEB_SANDBOX,
                    errorCode = err.message ?: "compat-verification-failed",
                )
            }
        }

        val state = nativeRegistry.stateOf(addonId)
            ?: return AddonLaunchOutcome.Rejected(addonId, null, "addon-not-found")

        when (state) {
            PluginLifecycleState.REGISTERED -> {
                when (val initRes = nativeRegistry.initialize(addonId)) {
                    is PluginResult.Success -> Unit
                    is PluginResult.Denied -> return AddonLaunchOutcome.Rejected(
                        addonId, AddonRuntimeKind.NATIVE_COMPOSE_SDK, initRes.code,
                    )
                    is PluginResult.Failed -> return AddonLaunchOutcome.Rejected(
                        addonId, AddonRuntimeKind.NATIVE_COMPOSE_SDK, initRes.fault.errorCode,
                    )
                }
                when (val startRes = nativeRegistry.start(addonId)) {
                    is PluginResult.Success -> Unit
                    is PluginResult.Denied -> return AddonLaunchOutcome.Rejected(
                        addonId, AddonRuntimeKind.NATIVE_COMPOSE_SDK, startRes.code,
                    )
                    is PluginResult.Failed -> return AddonLaunchOutcome.Rejected(
                        addonId, AddonRuntimeKind.NATIVE_COMPOSE_SDK, startRes.fault.errorCode,
                    )
                }
            }
            PluginLifecycleState.INITIALIZED,
            PluginLifecycleState.PAUSED,
            PluginLifecycleState.STOPPED,
            -> {
                when (val startRes = nativeRegistry.start(addonId)) {
                    is PluginResult.Success -> Unit
                    is PluginResult.Denied -> return AddonLaunchOutcome.Rejected(
                        addonId, AddonRuntimeKind.NATIVE_COMPOSE_SDK, startRes.code,
                    )
                    is PluginResult.Failed -> return AddonLaunchOutcome.Rejected(
                        addonId, AddonRuntimeKind.NATIVE_COMPOSE_SDK, startRes.fault.errorCode,
                    )
                }
            }
            PluginLifecycleState.STARTED -> Unit
            PluginLifecycleState.FAILED,
            PluginLifecycleState.DISPOSED,
            -> {
                return AddonLaunchOutcome.Rejected(
                    addonId = addonId,
                    runtimeKind = AddonRuntimeKind.NATIVE_COMPOSE_SDK,
                    errorCode = "plugin-state-${state.name.lowercase()}",
                )
            }
        }

        return when (val renderRes = nativeRegistry.renderEntryPointSafely(addonId)) {
            is PluginResult.Success -> AddonLaunchOutcome.LaunchNativePlugin(addonId, renderRes.value)
            is PluginResult.Denied -> AddonLaunchOutcome.Rejected(
                addonId, AddonRuntimeKind.NATIVE_COMPOSE_SDK, renderRes.code,
            )
            is PluginResult.Failed -> AddonLaunchOutcome.Rejected(
                addonId, AddonRuntimeKind.NATIVE_COMPOSE_SDK, renderRes.fault.errorCode,
            )
        }
    }

    private fun storeLegacyBundle(
        bundle: CompatSandboxBundle,
    ): PluginResult<CatalogAddonDescriptor.LegacyCompatAddon> {
        if (nativeRegistry.stateOf(bundle.addonId) != null) {
            return PluginResult.Denied("addon-id-conflict-with-native")
        }
        val existing = legacyBundles.putIfAbsent(bundle.addonId, bundle)
        if (existing != null) {
            return PluginResult.Denied("addon-already-registered")
        }
        return PluginResult.Success(
            CatalogAddonDescriptor.LegacyCompatAddon(
                id = bundle.addonId,
                name = bundle.manifest.name,
                icon = bundle.manifest.icon,
                version = bundle.manifest.version,
                sha256Seal = bundle.sha256Seal,
                allowExternalNetwork = bundle.allowExternalNetwork,
            ),
        )
    }
}
