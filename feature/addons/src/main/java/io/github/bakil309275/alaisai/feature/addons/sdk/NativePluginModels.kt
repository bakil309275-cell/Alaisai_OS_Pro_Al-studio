package io.github.bakil309275.alaisai.feature.addons.sdk

import androidx.compose.runtime.Composable

/**
 * Current contract version for the Alaisai Native Plugin SDK (Phase 7c).
 * New add-ons built against this SDK execute natively in Kotlin + Jetpack Compose with zero WebView.
 */
const val NATIVE_PLUGIN_SDK_API_VERSION = 1

/**
 * Coarse risk classification surfaced to the user before granting plugin permissions.
 */
enum class PluginRiskLevel {
    LOW,
    MEDIUM,
    HIGH,
}

/**
 * Explicit, least-privilege permissions a Native SDK plugin may declare in [NativePluginManifest].
 *
 * Host secrets (Owner Key, Cloud Key, GitHub PAT, user session tokens), raw filesystem paths,
 * contacts, location, camera, microphone, and SMS are intentionally excluded from this contract.
 */
enum class PluginPermission(
    val id: String,
    val riskLevel: PluginRiskLevel,
) {
    STORAGE_LOCAL_READ("storage.local.read", PluginRiskLevel.LOW),
    STORAGE_LOCAL_WRITE("storage.local.write", PluginRiskLevel.LOW),
    NETWORK_HTTPS_ALLOWED_HOSTS("network.https.allowed_hosts", PluginRiskLevel.MEDIUM),
    UI_TOAST("ui.toast", PluginRiskLevel.LOW),
    SHARE_SHEET("share.sheet", PluginRiskLevel.MEDIUM),
    CLIPBOARD_WRITE("clipboard.write", PluginRiskLevel.MEDIUM),
    VAULT_NAMESPACE_ACCESS("vault.namespace", PluginRiskLevel.HIGH),
}

/**
 * Hard resource and network quotas enforced by the host runtime for every native plugin.
 */
data class PluginResourceLimits(
    val maxStorageBytes: Int = DEFAULT_MAX_STORAGE_BYTES,
    val maxStorageKeys: Int = DEFAULT_MAX_STORAGE_KEYS,
    val maxRequestBytes: Int = DEFAULT_MAX_REQUEST_BYTES,
    val allowedNetworkHosts: Set<String> = emptySet(),
    val maxNetworkRequestsPerMinute: Int = DEFAULT_MAX_NETWORK_RPM,
) {
    companion object {
        const val DEFAULT_MAX_STORAGE_BYTES = 2 * 1024 * 1024
        const val HARD_MAX_STORAGE_BYTES = 20 * 1024 * 1024
        const val DEFAULT_MAX_STORAGE_KEYS = 500
        const val HARD_MAX_STORAGE_KEYS = 2_000
        const val DEFAULT_MAX_REQUEST_BYTES = 1024 * 1024
        const val HARD_MAX_REQUEST_BYTES = 5 * 1024 * 1024
        const val DEFAULT_MAX_NETWORK_RPM = 30
        const val HARD_MAX_NETWORK_RPM = 120
    }
}

/**
 * Static declaration describing a Native SDK plugin before initialization.
 */
data class NativePluginManifest(
    val id: String,
    val name: String,
    val version: String,
    val icon: String = "🧩",
    val description: String = "",
    val author: String = "",
    val sdkApiVersion: Int = NATIVE_PLUGIN_SDK_API_VERSION,
    val declaredPermissions: Set<PluginPermission> = emptySet(),
    val limits: PluginResourceLimits = PluginResourceLimits(),
)

/**
 * Deterministic lifecycle state machine tracked independently per registered plugin.
 */
enum class PluginLifecycleState {
    REGISTERED,
    INITIALIZED,
    STARTED,
    PAUSED,
    STOPPED,
    DISPOSED,
    FAILED,
}

/**
 * Sanitized fault record captured when a plugin throws during lifecycle or capability execution.
 * Intentionally excludes raw stack traces, request payloads, and secrets.
 */
data class PluginFaultRecord(
    val pluginId: String,
    val phase: String,
    val errorCode: String,
    val timestampMs: Long,
)

/**
 * Explicit outcome wrapper preventing plugin failures or permission denials from crashing the host.
 */
sealed interface PluginResult<out T> {
    data class Success<T>(val value: T) : PluginResult<T>
    data class Denied(
        val code: String,
        val permission: PluginPermission? = null,
    ) : PluginResult<Nothing>
    data class Failed(val fault: PluginFaultRecord) : PluginResult<Nothing>
}

/**
 * Isolated per-plugin key-value storage backend (namespaced as `native-plugin:<id>`).
 */
interface NativePluginStorage {
    suspend fun get(namespace: String, key: String): String?
    suspend fun set(namespace: String, key: String, value: String)
    suspend fun remove(namespace: String, key: String)
    suspend fun keys(namespace: String): List<String>
    suspend fun clear(namespace: String)
}

/**
 * Scoped HTTPS request passed through [NativePluginNetworkTransport].
 */
data class PluginHttpRequest(
    val method: String = "GET",
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val body: ByteArray? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PluginHttpRequest) return false
        return method == other.method &&
            url == other.url &&
            headers == other.headers &&
            ((body == null && other.body == null) || (body != null && other.body != null && body.contentEquals(other.body)))
    }

    override fun hashCode(): Int {
        var result = method.hashCode()
        result = 31 * result + url.hashCode()
        result = 31 * result + headers.hashCode()
        result = 31 * result + (body?.contentHashCode() ?: 0)
        return result
    }
}

/**
 * Scoped HTTPS response returned by [NativePluginNetworkTransport].
 */
data class PluginHttpResponse(
    val statusCode: Int,
    val headers: Map<String, String> = emptyMap(),
    val body: ByteArray = ByteArray(0),
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PluginHttpResponse) return false
        return statusCode == other.statusCode &&
            headers == other.headers &&
            body.contentEquals(other.body)
    }

    override fun hashCode(): Int {
        var result = statusCode
        result = 31 * result + headers.hashCode()
        result = 31 * result + body.contentHashCode()
        return result
    }
}

/**
 * Network transport abstraction injected by the host app (never raw OkHttp clients).
 */
interface NativePluginNetworkTransport {
    suspend fun execute(request: PluginHttpRequest): PluginHttpResponse
}

/**
 * Narrow UI/system bridge injected by the host app.
 */
interface NativePluginHostBridge {
    suspend fun showToast(message: String)
    suspend fun shareText(text: String)
    suspend fun copyToClipboard(text: String)
}

/**
 * Core contract implemented by every future native Kotlin + Jetpack Compose add-on.
 * Legacy HTML/CSS/JS/WOFF2 add-ons remain strictly inside `:feature:compat-runtime` (Phase 7b).
 */
interface AlaisaiNativePlugin {
    val manifest: NativePluginManifest

    suspend fun onInitialize(context: NativePluginContext) {}
    suspend fun onStart(context: NativePluginContext) {}
    suspend fun onPause(context: NativePluginContext) {}
    suspend fun onStop(context: NativePluginContext) {}
    suspend fun onDispose(context: NativePluginContext) {}

    fun renderEntryPoint(context: NativePluginContext): @Composable () -> Unit
}
