package io.github.bakil309275.alaisai.feature.sync.cloud

import io.github.bakil309275.alaisai.feature.sync.SyncException
import java.io.OutputStream
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Storage provider types matching `src/cloud.js` (`TYPES`).
 */
enum class CloudProviderType {
    LOCAL,
    LINK,
    WEBDAV,
    ACLOUD,
    GDRIVE,
    SAF_FOLDER,
}

data class CloudStorageItem(
    val sourceId: String,
    val sourceName: String = "",
    val ref: String,
    val name: String,
    val sizeBytes: Long,
    val contentType: String = "application/octet-stream",
    val modifiedAtMs: Long = 0L,
    val isDirectory: Boolean = false,
    val relativePath: String = ref,
)

data class CloudQuota(
    val usedBytes: Long,
    val totalBytes: Long?,
)

data class CloudPutResult(
    val sourceId: String,
    val ref: String,
    val sizeBytes: Long,
)

data class CloudSourceDescriptor(
    val id: String,
    val type: CloudProviderType,
    val name: String,
)

data class CloudSourceError(
    val sourceId: String,
    val sourceName: String,
    val code: String,
    val message: String,
)

data class CloudListAllResult(
    val files: List<CloudStorageItem>,
    val errors: List<CloudSourceError>,
)

data class CloudTotals(
    val usedBytes: Long,
    val totalKnownBytes: Long,
    val unknownQuotaCount: Int,
    val sourceCount: Int,
)

/**
 * Pure-JVM HTTP abstraction for cloud providers (WebDAV / Alaisai Cloud / Google Drive).
 */
data class CloudHttpRequest(
    val method: String = "GET",
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val body: ByteArray? = null,
    val contentType: String? = null,
    val bodyWriter: ((OutputStream) -> Unit)? = null,
    val bodyLength: Long? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CloudHttpRequest) return false
        return method == other.method &&
            url == other.url &&
            headers == other.headers &&
            contentType == other.contentType &&
            bodyWriter == other.bodyWriter &&
            bodyLength == other.bodyLength &&
            ((body == null && other.body == null) || (body != null && other.body != null && body.contentEquals(other.body)))
    }

    override fun hashCode(): Int {
        var result = method.hashCode()
        result = 31 * result + url.hashCode()
        result = 31 * result + headers.hashCode()
        result = 31 * result + (contentType?.hashCode() ?: 0)
        result = 31 * result + (bodyWriter?.hashCode() ?: 0)
        result = 31 * result + (bodyLength?.hashCode() ?: 0)
        result = 31 * result + (body?.contentHashCode() ?: 0)
        return result
    }
}

data class CloudHttpResponse(
    val statusCode: Int,
    val headers: Map<String, String> = emptyMap(),
    val body: ByteArray = ByteArray(0),
) {
    val isSuccessful: Boolean
        get() = statusCode in 200..299

    fun bodyText(): String = body.toString(Charsets.UTF_8)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CloudHttpResponse) return false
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

interface CloudHttpTransport {
    suspend fun execute(request: CloudHttpRequest): CloudHttpResponse
}

/**
 * Common storage provider contract matching `src/cloud.js` (`list / put / get / del / quota`).
 */
interface CloudStorageProvider {
    val sourceId: String
    val sourceName: String
    val type: CloudProviderType

    suspend fun list(): List<CloudStorageItem>
    suspend fun put(
        name: String,
        bytes: ByteArray,
        contentType: String = "application/octet-stream",
    ): CloudPutResult
    suspend fun get(ref: String): ByteArray
    suspend fun delete(ref: String)
    suspend fun quota(): CloudQuota? = null
}

/**
 * Extended provider contract supporting real folder browsing, creation, renaming,
 * and path-scoped CRUD (WebDAV & Android SAF).
 */
interface BrowsableCloudProvider : CloudStorageProvider {
    suspend fun listPath(subPath: String = ""): List<CloudStorageItem>
    suspend fun createDirectory(subPath: String = "", folderName: String): CloudStorageItem
    suspend fun putAt(
        subPath: String = "",
        name: String,
        bytes: ByteArray,
        contentType: String = "application/octet-stream",
    ): CloudPutResult
    suspend fun getAt(subPath: String = "", name: String): ByteArray
    suspend fun renameAt(subPath: String = "", oldName: String, newName: String)
    suspend fun deleteAt(subPath: String = "", name: String)
}

/**
 * Security & normalization policy matching `src/cloud.js` (`davOk`, `safe`, `alc_`, `gdriveClient`).
 */
object CloudSecurityPolicy {
    const val DEFAULT_FOLDER = "AlaisaiPro"
    const val GDRIVE_FOLDER = "العيسائي برو"
    const val DEFAULT_ACLOUD_BASE_URL = "https://alaisai-cloud.bakil309275.workers.dev/api"

    private const val MAX_FILE_NAME_CHARS = 120

    private val UNSAFE_NAME_RE = Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]")
    private val UNSAFE_KEY_RE = Regex("[^A-Za-z0-9._-]")
    private val ACLOUD_KEY_RE = Regex("^alc_[\\w-]{8,}$")
    private val GDRIVE_CLIENT_ID_RE = Regex("^[\\w.-]+\\.apps\\.googleusercontent\\.com$")
    private val LOCAL_HOSTNAME_RE = Regex("^(localhost|[\\w-]+\\.local)$", RegexOption.IGNORE_CASE)
    private val IPV4_RE = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$")

    fun safeFileName(rawName: String): String =
        rawName.replace(UNSAFE_NAME_RE, "_")
            .trim()
            .take(MAX_FILE_NAME_CHARS)
            .ifEmpty { "ملف" }

    fun safeCloudKey(rawName: String): String =
        safeFileName(rawName)
            .replace(UNSAFE_KEY_RE, "_")
            .take(MAX_FILE_NAME_CHARS)
            .ifEmpty { "file" }

    /**
     * Rejects path traversal, separators, empty strings, and control chars on refs/keys.
     */
    fun isSafeEntryRef(ref: String): Boolean {
        if (ref.isBlank() || ref.length > MAX_FILE_NAME_CHARS) return false
        if (ref == "." || ref == ".." || ".." in ref) return false
        if ('/' in ref || '\\' in ref || '%' in ref) return false
        return !UNSAFE_NAME_RE.containsMatchIn(ref)
    }

    fun isValidAlaisaiCloudKey(key: String): Boolean =
        ACLOUD_KEY_RE.matches(key.trim())

    fun isValidGoogleClientId(clientId: String): Boolean =
        GDRIVE_CLIENT_ID_RE.matches(clientId.trim())

    fun encodeSegment(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")

    /**
     * Validates and normalizes a relative subfolder path inside a storage root.
     * Returns `""` for root or `"folder/sub"` with forward slashes only.
     * Rejects traversal (`..`, `.`), backslashes, percent-encoding, and unsafe characters.
     */
    fun normalizeSubPath(rawPath: String): String {
        val trimmed = rawPath.trim()
        if (trimmed.isEmpty() || trimmed == "/") return ""
        if ('\\' in trimmed || '%' in trimmed) {
            throw SyncException("invalid_path", "مسار المجلد غير صالح")
        }
        val stripped = trimmed.trim('/')
        if (stripped.isEmpty()) return ""
        val segments = stripped.split('/')
        for (seg in segments) {
            if (!isSafeEntryRef(seg)) {
                throw SyncException("invalid_path", "مسار المجلد غير صالح")
            }
        }
        return segments.joinToString("/")
    }

    fun parentSubPath(subPath: String): String {
        val clean = normalizeSubPath(subPath)
        if (clean.isEmpty() || '/' !in clean) return ""
        return clean.substringBeforeLast('/')
    }

    fun joinSubPath(subPath: String, name: String): String {
        val cleanParent = normalizeSubPath(subPath)
        if (!isSafeEntryRef(name)) {
            throw SyncException("invalid_ref", "اسم الملف أو المجلد غير صالح")
        }
        return if (cleanParent.isEmpty()) name else "$cleanParent/$name"
    }

    fun encodeSubPath(subPath: String): String {
        val clean = normalizeSubPath(subPath)
        if (clean.isEmpty()) return ""
        return clean.split('/').joinToString("/") { encodeSegment(it) }
    }

    /**
     * Exact parity with `davOk(u)` in `src/cloud.js` plus strict userinfo & IPv4 octet checks.
     *
     * - `https://` is permitted for any valid hostname without embedded credentials (`user@host`).
     * - `http://` is permitted **ONLY** for local LAN/loopback hosts:
     *   `localhost`, `127.*`, `10.*`, `192.168.*`, `172.16-31.*`, or `*.local`.
     * - Note: `network_security_config.xml` stays locked at `cleartextTrafficPermitted="false"`.
     */
    fun isDavUrlAllowed(rawUrl: String): Boolean {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        val host = uri.host?.lowercase() ?: return false
        if (host.isBlank() || !uri.rawUserInfo.isNullOrEmpty()) return false
        return when (scheme) {
            "https" -> true
            "http" -> isLocalLanHost(host)
            else -> false
        }
    }

    fun isHttpsUrl(rawUrl: String): Boolean {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        return uri.scheme?.lowercase() == "https" &&
            !uri.host.isNullOrBlank() &&
            uri.rawUserInfo.isNullOrEmpty()
    }

    /**
     * Checks whether [a] and [b] share the exact same scheme, host, and effective port.
     * Used to prevent credential (`Authorization`) leakage across cross-origin targets or redirects.
     */
    fun isSameOrigin(a: String, b: String): Boolean {
        val ua = runCatching { URI(a.trim()) }.getOrNull() ?: return false
        val ub = runCatching { URI(b.trim()) }.getOrNull() ?: return false
        val sa = ua.scheme?.lowercase() ?: return false
        val sb = ub.scheme?.lowercase() ?: return false
        val ha = ua.host?.lowercase() ?: return false
        val hb = ub.host?.lowercase() ?: return false
        if (sa != sb || ha != hb) return false
        val pa = if (ua.port != -1) ua.port else if (sa == "https") 443 else if (sa == "http") 80 else -1
        val pb = if (ub.port != -1) ub.port else if (sb == "https") 443 else if (sb == "http") 80 else -1
        return pa == pb && pa > 0
    }

    /**
     * Returns `true` when Android's scoped `network_security_config.xml` allows connecting directly:
     * - any valid `https://` origin
     * - loopback-only `http://localhost` or `http://127.0.0.1`
     *
     * Arbitrary LAN IPs (`192.168.*`, `10.*`, `172.16-31.*`, `*.local`) require HTTPS on Android 9+
     * because the OS cannot express RFC-1918 ranges in `network_security_config.xml` without
     * opening cleartext HTTP globally.
     */
    fun isAndroidOsCleartextAllowed(rawUrl: String): Boolean {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        val host = uri.host?.lowercase() ?: return false
        if (host.isBlank() || !uri.rawUserInfo.isNullOrEmpty()) return false
        return scheme == "https" || (scheme == "http" && (host == "localhost" || host == "127.0.0.1"))
    }

    fun isLocalLanHost(rawHost: String): Boolean {
        val host = rawHost.trim().lowercase()
        if (LOCAL_HOSTNAME_RE.matches(host)) return true
        val m = IPV4_RE.matchEntire(host) ?: return false
        val octets = m.groupValues.drop(1).map { it.toIntOrNull() ?: return false }
        if (octets.any { it !in 0..255 }) return false
        val (a, b) = octets[0] to octets[1]
        return a == 127 ||
            a == 10 ||
            (a == 192 && b == 168) ||
            (a == 172 && b in 16..31)
    }

    fun requireAllowedDavUrl(rawUrl: String): String {
        val clean = rawUrl.trim().trimEnd('/')
        if (!isDavUrlAllowed(clean)) {
            throw SyncException(
                code = "insecure_cloud_url",
                message = "استخدم https:// (لا يُقبل http:// إلا لعنوان محلي مثل 192.168.x.x أو localhost)",
            )
        }
        return clean
    }

    fun requireHttpsUrl(rawUrl: String): String {
        val clean = rawUrl.trim().trimEnd('/')
        if (!isHttpsUrl(clean)) {
            throw SyncException(
                code = "https_required",
                message = "يلزم عنوان https:// صالح دون بيانات مضمّنة في الرابط",
            )
        }
        return clean
    }
}

/**
 * Unified Multi-Cloud Hub orchestrator matching `Cloud` in `src/cloud.js`.
 *
 * Isolates failures per provider so one unreachable cloud never breaks listing or uploads
 * across healthy sources.
 */
class MultiCloudHub(
    @Volatile var defaultWriteSourceId: String = AUTO_SOURCE_ID,
) {
    private val providers = ConcurrentHashMap<String, CloudStorageProvider>()

    fun registerProvider(provider: CloudStorageProvider) {
        providers[provider.sourceId] = provider
    }

    fun unregisterProvider(sourceId: String) {
        providers.remove(sourceId)
    }

    fun listSources(): List<CloudSourceDescriptor> =
        providers.values
            .map { CloudSourceDescriptor(it.sourceId, it.type, it.sourceName) }
            .sortedBy { it.id }

    fun getProvider(sourceId: String): CloudStorageProvider? = providers[sourceId]

    suspend fun list(sourceId: String): List<CloudStorageItem> {
        val provider = providers[sourceId]
            ?: throw SyncException("source_not_found", "مصدر التخزين غير موجود")
        return provider.list()
    }

    /**
     * Uploads to [preferredSourceId], or [defaultWriteSourceId], or iterates writable sources
     * in order on quota-full failures (matching `Cloud.put` in `src/cloud.js`).
     */
    suspend fun put(
        name: String,
        bytes: ByteArray,
        contentType: String = "application/octet-stream",
        preferredSourceId: String? = null,
    ): CloudPutResult {
        val writable = providers.values
            .filter { it.type != CloudProviderType.LINK }
            .sortedBy { it.sourceId }

        val order = when {
            preferredSourceId != null -> listOfNotNull(providers[preferredSourceId])
            defaultWriteSourceId != AUTO_SOURCE_ID && providers.containsKey(defaultWriteSourceId) -> {
                listOfNotNull(providers[defaultWriteSourceId])
            }
            else -> writable
        }

        var lastError: Throwable? = null
        for (provider in order) {
            if (provider.type == CloudProviderType.LINK) continue
            try {
                return provider.put(name, bytes, contentType)
            } catch (e: SyncException) {
                lastError = e
                if (preferredSourceId != null || e.code != "quota_exceeded") {
                    throw e
                }
            } catch (t: Throwable) {
                lastError = t
                if (preferredSourceId != null) throw t
            }
        }
        throw lastError ?: SyncException("no_writable_source", "لا توجد مساحة متاحة")
    }

    suspend fun get(sourceId: String, ref: String): ByteArray {
        val provider = providers[sourceId]
            ?: throw SyncException("source_not_found", "مصدر التخزين غير موجود")
        return provider.get(ref)
    }

    suspend fun delete(sourceId: String, ref: String) {
        val provider = providers[sourceId] ?: return
        provider.delete(ref)
    }

    /**
     * Aggregates files across every registered source; failing sources are reported in [CloudListAllResult.errors]
     * without aborting healthy sources.
     */
    suspend fun listAll(): CloudListAllResult {
        val allItems = mutableListOf<CloudStorageItem>()
        val errors = mutableListOf<CloudSourceError>()

        for (provider in providers.values.sortedBy { it.sourceId }) {
            try {
                allItems.addAll(provider.list())
            } catch (e: SyncException) {
                errors.add(CloudSourceError(provider.sourceId, provider.sourceName, e.code, e.message))
            } catch (t: Throwable) {
                errors.add(
                    CloudSourceError(
                        provider.sourceId,
                        provider.sourceName,
                        t::class.simpleName ?: "cloud_error",
                        "تعذّر قراءة المصدر",
                    ),
                )
            }
        }
        return CloudListAllResult(
            files = allItems.sortedByDescending { it.modifiedAtMs },
            errors = errors,
        )
    }

    suspend fun totals(): CloudTotals {
        var used = 0L
        var total = 0L
        var unknown = 0
        val nonLink = providers.values.filter { it.type != CloudProviderType.LINK }
        for (provider in nonLink) {
            val q = runCatching { provider.quota() }.getOrNull()
            if (q != null) {
                used += q.usedBytes
                if (q.totalBytes != null) total += q.totalBytes else unknown++
            } else {
                unknown++
            }
        }
        return CloudTotals(
            usedBytes = used,
            totalKnownBytes = total,
            unknownQuotaCount = unknown,
            sourceCount = providers.size,
        )
    }

    companion object {
        const val AUTO_SOURCE_ID = "auto"
    }
}
