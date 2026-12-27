package io.github.bakil309275.alaisai.feature.addons.sdk

import kotlinx.coroutines.CancellationException
import java.net.URI
import java.util.ArrayDeque
import java.util.concurrent.ConcurrentHashMap

/**
 * Default thread-safe namespace-isolated in-memory [NativePluginStorage] implementation
 * suitable for unit tests and ephemeral plugin runs.
 */
class InMemoryNativePluginStorage : NativePluginStorage {
    private val buckets = ConcurrentHashMap<String, ConcurrentHashMap<String, String>>()

    override suspend fun get(namespace: String, key: String): String? =
        buckets[namespace]?.get(key)

    override suspend fun set(namespace: String, key: String, value: String) {
        buckets.computeIfAbsent(namespace) { ConcurrentHashMap() }[key] = value
    }

    override suspend fun remove(namespace: String, key: String) {
        buckets[namespace]?.remove(key)
    }

    override suspend fun keys(namespace: String): List<String> =
        buckets[namespace]?.keys()?.toList()?.sorted().orEmpty()

    override suspend fun clear(namespace: String) {
        buckets.remove(namespace)
    }
}

/**
 * Capability-scoped runtime handle supplied to a single [AlaisaiNativePlugin].
 *
 * Enforces:
 * - Least-privilege permission checks before every storage, network, or UI operation
 * - Isolated per-plugin storage namespace (`native-plugin:<id>`) with key & byte quotas
 * - Strict HTTPS host allowlisting, SSRF blocking, restricted header stripping, and RPM rate limiting
 * - Exception containment returning sanitized [PluginResult.Failed] records instead of crashing the host
 *
 * Never exposes Android `Context`, Room DAOs, raw OkHttp clients, `SecureSessionStore`, or host tokens.
 */
class NativePluginContext internal constructor(
    val pluginId: String,
    val declaredPermissions: Set<PluginPermission>,
    val limits: PluginResourceLimits,
    private val storage: NativePluginStorage,
    private val networkTransport: NativePluginNetworkTransport?,
    private val hostBridge: NativePluginHostBridge,
    private val clockMs: () -> Long,
) {
    val storageNamespace: String = "native-plugin:$pluginId"

    private val requestTimestamps = ArrayDeque<Long>()

    fun hasPermission(permission: PluginPermission): Boolean =
        permission in declaredPermissions

    suspend fun readStorage(key: String): PluginResult<String?> {
        if (!hasPermission(PluginPermission.STORAGE_LOCAL_READ)) {
            return denied(PluginPermission.STORAGE_LOCAL_READ)
        }
        if (!VALID_KEY_RE.matches(key)) {
            return PluginResult.Denied("invalid-storage-key")
        }
        return contain("storage.read") {
            storage.get(storageNamespace, key)
        }
    }

    suspend fun writeStorage(key: String, value: String): PluginResult<Unit> {
        if (!hasPermission(PluginPermission.STORAGE_LOCAL_WRITE)) {
            return denied(PluginPermission.STORAGE_LOCAL_WRITE)
        }
        if (!VALID_KEY_RE.matches(key)) {
            return PluginResult.Denied("invalid-storage-key")
        }
        return when (val check = enforceStorageQuota(key, value)) {
            is PluginResult.Success -> contain("storage.write") {
                storage.set(storageNamespace, key, value)
            }
            is PluginResult.Denied -> check
            is PluginResult.Failed -> check
        }
    }

    suspend fun removeStorage(key: String): PluginResult<Unit> {
        if (!hasPermission(PluginPermission.STORAGE_LOCAL_WRITE)) {
            return denied(PluginPermission.STORAGE_LOCAL_WRITE)
        }
        if (!VALID_KEY_RE.matches(key)) {
            return PluginResult.Denied("invalid-storage-key")
        }
        return contain("storage.remove") {
            storage.remove(storageNamespace, key)
        }
    }

    suspend fun listStorageKeys(): PluginResult<List<String>> {
        if (!hasPermission(PluginPermission.STORAGE_LOCAL_READ)) {
            return denied(PluginPermission.STORAGE_LOCAL_READ)
        }
        return contain("storage.keys") {
            storage.keys(storageNamespace)
        }
    }

    suspend fun executeHttpsRequest(request: PluginHttpRequest): PluginResult<PluginHttpResponse> {
        if (!hasPermission(PluginPermission.NETWORK_HTTPS_ALLOWED_HOSTS)) {
            return denied(PluginPermission.NETWORK_HTTPS_ALLOWED_HOSTS)
        }
        val transport = networkTransport
            ?: return PluginResult.Denied("network-unavailable", PluginPermission.NETWORK_HTTPS_ALLOWED_HOSTS)

        val method = request.method.uppercase()
        if (method !in ALLOWED_HTTP_METHODS) {
            return PluginResult.Denied("http-method-blocked", PluginPermission.NETWORK_HTTPS_ALLOWED_HOSTS)
        }
        val bodySize = request.body?.size ?: 0
        if (bodySize > limits.maxRequestBytes) {
            return PluginResult.Denied("request-too-large", PluginPermission.NETWORK_HTTPS_ALLOWED_HOSTS)
        }

        val uri = runCatching { URI(request.url) }.getOrNull()
            ?: return PluginResult.Denied("invalid-url", PluginPermission.NETWORK_HTTPS_ALLOWED_HOSTS)
        val scheme = uri.scheme?.lowercase()
        val host = uri.host?.lowercase()
        if (scheme != "https" || host.isNullOrBlank() || !uri.rawUserInfo.isNullOrEmpty()) {
            return PluginResult.Denied("https-origin-required", PluginPermission.NETWORK_HTTPS_ALLOWED_HOSTS)
        }
        if (isDisallowedHost(host)) {
            return PluginResult.Denied("network-host-forbidden", PluginPermission.NETWORK_HTTPS_ALLOWED_HOSTS)
        }
        val normalizedAllowlist = limits.allowedNetworkHosts.map { it.lowercase() }.toSet()
        if (host !in normalizedAllowlist) {
            return PluginResult.Denied("network-host-not-declared", PluginPermission.NETWORK_HTTPS_ALLOWED_HOSTS)
        }
        if (!acquireRateLimitSlot()) {
            return PluginResult.Denied("network-rate-limited", PluginPermission.NETWORK_HTTPS_ALLOWED_HOSTS)
        }

        val sanitizedHeaders = request.headers.filterKeys { key ->
            key.lowercase() !in STRIPPED_HEADERS
        }
        val sanitizedRequest = request.copy(method = method, headers = sanitizedHeaders)

        return contain("network.execute") {
            transport.execute(sanitizedRequest)
        }
    }

    suspend fun showToast(message: String): PluginResult<Unit> {
        if (!hasPermission(PluginPermission.UI_TOAST)) {
            return denied(PluginPermission.UI_TOAST)
        }
        val clean = message.trim().take(MAX_TOAST_CHARS)
        if (clean.isEmpty()) return PluginResult.Success(Unit)
        return contain("ui.toast") {
            hostBridge.showToast(clean)
        }
    }

    suspend fun shareText(text: String): PluginResult<Unit> {
        if (!hasPermission(PluginPermission.SHARE_SHEET)) {
            return denied(PluginPermission.SHARE_SHEET)
        }
        val clean = text.take(MAX_SHARE_CHARS)
        return contain("share.sheet") {
            hostBridge.shareText(clean)
        }
    }

    suspend fun copyToClipboard(text: String): PluginResult<Unit> {
        if (!hasPermission(PluginPermission.CLIPBOARD_WRITE)) {
            return denied(PluginPermission.CLIPBOARD_WRITE)
        }
        val clean = text.take(MAX_CLIPBOARD_CHARS)
        return contain("clipboard.write") {
            hostBridge.copyToClipboard(clean)
        }
    }

    private suspend fun enforceStorageQuota(key: String, value: String): PluginResult<Unit> {
        return when (val keysResult = contain("storage.quota") { storage.keys(storageNamespace) }) {
            is PluginResult.Success -> {
                val existingKeys = keysResult.value
                if (key !in existingKeys && existingKeys.size >= limits.maxStorageKeys) {
                    return PluginResult.Denied("storage-key-limit", PluginPermission.STORAGE_LOCAL_WRITE)
                }
                val otherBytes = contain("storage.quota") {
                    existingKeys
                        .filter { it != key }
                        .sumOf { existingKey ->
                            storage.get(storageNamespace, existingKey)?.toByteArray(Charsets.UTF_8)?.size ?: 0
                        }
                }
                when (otherBytes) {
                    is PluginResult.Success -> {
                        val total = otherBytes.value.toLong() + value.toByteArray(Charsets.UTF_8).size.toLong()
                        if (total > limits.maxStorageBytes.toLong()) {
                            PluginResult.Denied("storage-quota-exceeded", PluginPermission.STORAGE_LOCAL_WRITE)
                        } else {
                            PluginResult.Success(Unit)
                        }
                    }
                    is PluginResult.Denied -> otherBytes
                    is PluginResult.Failed -> otherBytes
                }
            }
            is PluginResult.Denied -> keysResult
            is PluginResult.Failed -> keysResult
        }
    }

    private fun acquireRateLimitSlot(): Boolean {
        val rpm = limits.maxNetworkRequestsPerMinute
        if (rpm <= 0) return false
        val now = clockMs()
        val windowStart = now - 60_000L
        synchronized(requestTimestamps) {
            while (requestTimestamps.isNotEmpty() && requestTimestamps.first() <= windowStart) {
                requestTimestamps.removeFirst()
            }
            if (requestTimestamps.size >= rpm) return false
            requestTimestamps.addLast(now)
            return true
        }
    }

    private fun denied(permission: PluginPermission): PluginResult.Denied =
        PluginResult.Denied("permission-denied:${permission.id}", permission)

    private suspend fun <T> contain(phase: String, block: suspend () -> T): PluginResult<T> =
        try {
            PluginResult.Success(block())
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            PluginResult.Failed(
                PluginFaultRecord(
                    pluginId = pluginId,
                    phase = phase,
                    errorCode = t::class.simpleName ?: "unexpected-error",
                    timestampMs = clockMs(),
                ),
            )
        }

    companion object {
        const val MAX_TOAST_CHARS = 240
        const val MAX_SHARE_CHARS = 4_000
        const val MAX_CLIPBOARD_CHARS = 4_000

        val VALID_KEY_RE = Regex("^[\\w.:-]{1,64}$")
        private val ALLOWED_HTTP_METHODS = setOf("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD")
        private val STRIPPED_HEADERS = setOf(
            "authorization",
            "proxy-authorization",
            "cookie",
            "set-cookie",
            "x-owner-key",
            "x-cloud-key",
            "x-github-token",
        )
        private val HOSTNAME_RE = Regex("^(?=.{1,253}$)([a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}$")
        private val IPV4_RE = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$")

        /**
         * Validates that a declared HTTPS host is a public DNS name (blocks wildcards, IPs,
         * localhost, and private/loopback ranges to prevent SSRF).
         */
        fun isDisallowedHost(rawHost: String): Boolean {
            val host = rawHost.lowercase()
            if (host.isEmpty() || '*' in host || '/' in host || ':' in host || '@' in host) return true
            if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".internal") || host.endsWith(".local")) {
                return true
            }
            if (IPV4_RE.matches(host)) return true
            return !HOSTNAME_RE.matches(host)
        }
    }
}
