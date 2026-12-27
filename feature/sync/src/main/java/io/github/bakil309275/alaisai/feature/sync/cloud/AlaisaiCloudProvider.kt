package io.github.bakil309275.alaisai.feature.sync.cloud

import io.github.bakil309275.alaisai.core.network.api.AlaisaiCloudApi
import io.github.bakil309275.alaisai.core.network.api.CloudSyncListResponse
import io.github.bakil309275.alaisai.core.security.AlaisaiCryptoEngine
import io.github.bakil309275.alaisai.core.security.BackupEnvelopeV2
import io.github.bakil309275.alaisai.feature.sync.SyncException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Alaisai Cloud (`alc_`) provider matching `src/cloud.js` (`acloud`).
 *
 * Security:
 * - Validates `alc_` key format (`^alc_[\w-]{8,}$`) and requires HTTPS URL (`requireAllowedDavUrl` allows local LAN only for dev mocks).
 * - Client-side encryption ([putEncrypted] / [getDecrypted]) uses [AlaisaiCryptoEngine] (`alaisai-backup` v2,
 *   PBKDF2-SHA256 600,000 iterations + AES-256-GCM off the main thread). Server never sees plaintext.
 * - Never leaks the `alc_` key in errors or logs.
 */
class AlaisaiCloudProvider(
    override val sourceId: String,
    override val sourceName: String = "العيسائي كلاود",
    baseUrl: String = CloudSecurityPolicy.DEFAULT_ACLOUD_BASE_URL,
    private val apiKey: String,
    private val transport: CloudHttpTransport,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = false
        encodeDefaults = true
    },
) : CloudStorageProvider {

    override val type: CloudProviderType = CloudProviderType.ACLOUD
    private val cleanBaseUrl: String = CloudSecurityPolicy.requireAllowedDavUrl(baseUrl)

    init {
        if (!CloudSecurityPolicy.isValidAlaisaiCloudKey(apiKey)) {
            throw SyncException("invalid_acloud_key", "صيغة المفتاح غير صحيحة (يبدأ بـ alc_)")
        }
    }

    suspend fun checkAccount(): String {
        val res = call("/auth/me", method = "GET")
        if (!res.isSuccessful) {
            throw SyncException("http", "تعذّر التحقق من المفتاح (${res.statusCode})", res.statusCode)
        }
        return res.bodyText()
    }

    override suspend fun list(): List<CloudStorageItem> {
        val parsed = fetchListResponse()
        return parsed.allEntries.map { entry ->
            CloudStorageItem(
                sourceId = sourceId,
                sourceName = sourceName,
                ref = entry.key,
                name = entry.key,
                sizeBytes = entry.size,
                contentType = "application/octet-stream",
                modifiedAtMs = parseIsoDate(entry.updatedAt ?: entry.updated),
            )
        }
    }

    override suspend fun put(
        name: String,
        bytes: ByteArray,
        contentType: String,
    ): CloudPutResult {
        val key = CloudSecurityPolicy.safeCloudKey(name)
        val res = call(
            path = "/sync/${CloudSecurityPolicy.encodeSegment(key)}",
            method = "PUT",
            body = bytes,
            contentType = "application/octet-stream",
        )
        if (res.statusCode == 413) {
            throw SyncException("quota_exceeded", "الملف أكبر من الحد المسموح أو امتلأت المساحة", 413)
        }
        if (!res.isSuccessful) {
            throw SyncException("http", "فشل الرفع (${res.statusCode})", res.statusCode)
        }
        return CloudPutResult(sourceId = sourceId, ref = key, sizeBytes = bytes.size.toLong())
    }

    /**
     * Encrypts [plaintext] locally into an `alaisai-backup` v2 envelope before uploading.
     */
    suspend fun putEncrypted(
        name: String,
        plaintext: String,
        passphrase: String,
        iterations: Int = AlaisaiCryptoEngine.PBKDF2_ITERATIONS,
    ): CloudPutResult {
        val envelope = AlaisaiCryptoEngine.encryptBackup(
            plaintext = plaintext,
            passphrase = passphrase,
            iterations = iterations,
        )
        val bytes = json.encodeToString(envelope).toByteArray(Charsets.UTF_8)
        return put(name = name, bytes = bytes, contentType = "application/json")
    }

    override suspend fun get(ref: String): ByteArray {
        if (!CloudSecurityPolicy.isSafeEntryRef(ref)) {
            throw SyncException("invalid_ref", "مفتاح الملف غير صالح")
        }
        val res = call("/sync/${CloudSecurityPolicy.encodeSegment(ref)}", method = "GET")
        if (!res.isSuccessful) {
            throw SyncException("not_found", "الملف غير موجود", res.statusCode)
        }
        return res.body
    }

    /**
     * Downloads and decrypts an `alaisai-backup` v2 envelope locally using [passphrase].
     */
    suspend fun getDecrypted(ref: String, passphrase: String): String {
        val raw = get(ref).toString(Charsets.UTF_8)
        val envelope = runCatching {
            json.decodeFromString(BackupEnvelopeV2.serializer(), raw)
        }.getOrElse {
            throw SyncException("bad_envelope", "الملف السحابي تالف")
        }
        return try {
            AlaisaiCryptoEngine.decryptBackup(envelope, passphrase)
        } catch (_: Throwable) {
            throw SyncException("pass", "عبارة التشفير خاطئة أو الملف تالف")
        }
    }

    override suspend fun delete(ref: String) {
        if (!CloudSecurityPolicy.isSafeEntryRef(ref)) {
            throw SyncException("invalid_ref", "مفتاح الملف غير صالح")
        }
        val res = call("/sync/${CloudSecurityPolicy.encodeSegment(ref)}", method = "DELETE")
        if (!res.isSuccessful && res.statusCode != 404) {
            throw SyncException("http", "فشل الحذف (${res.statusCode})", res.statusCode)
        }
    }

    override suspend fun quota(): CloudQuota? = runCatching {
        val usage = fetchListResponse().usage ?: return@runCatching null
        CloudQuota(usedBytes = usage.usedBytes, totalBytes = usage.quotaBytes)
    }.getOrNull()

    private suspend fun fetchListResponse(): CloudSyncListResponse {
        val res = call("/sync", method = "GET")
        if (!res.isSuccessful) {
            throw SyncException("http", "تعذّر قراءة السحابة (${res.statusCode})", res.statusCode)
        }
        return json.decodeFromString(CloudSyncListResponse.serializer(), res.bodyText())
    }

    private suspend fun call(
        path: String,
        method: String,
        body: ByteArray? = null,
        contentType: String? = null,
    ): CloudHttpResponse {
        val res = try {
            transport.execute(
                CloudHttpRequest(
                    method = method,
                    url = cleanBaseUrl + path,
                    headers = mapOf("Authorization" to "Bearer $apiKey"),
                    body = body,
                    contentType = contentType,
                ),
            )
        } catch (e: SyncException) {
            throw e
        } catch (_: Throwable) {
            throw SyncException("offline", "تعذّر الوصول إلى العيسائي كلاود")
        }
        if (res.statusCode == 401) {
            throw SyncException("auth", "مفتاح العيسائي كلاود غير صالح أو أُلغي", 401)
        }
        if (res.statusCode == 429) {
            throw SyncException("rate", "طلبات كثيرة، حاول بعد قليل", 429)
        }
        return res
    }

    private fun parseIsoDate(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val patterns = arrayOf("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", "yyyy-MM-dd'T'HH:mm:ss'Z'")
        for (pattern in patterns) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }.parse(raw.trim())?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return 0L
    }
}

/**
 * Production adapter bridging [AlaisaiCloudProvider] onto the existing Retrofit [AlaisaiCloudApi].
 */
class RetrofitAlaisaiCloudTransport(
    private val api: AlaisaiCloudApi,
) : CloudHttpTransport {

    override suspend fun execute(request: CloudHttpRequest): CloudHttpResponse {
        val bearer = request.headers["Authorization"]
            ?: throw SyncException("auth", "مفتاح العيسائي كلاود مفقود", 401)
        val marker = "/sync/"
        return try {
            val body = when {
                request.method == "GET" && request.url.endsWith("/auth/me") -> api.checkAccount(bearer)
                request.method == "GET" && request.url.endsWith("/sync") -> api.listSync(bearer)
                request.method == "PUT" && marker in request.url -> {
                    val key = request.url.substringAfter(marker)
                    val mediaType = (request.contentType ?: "application/octet-stream").toMediaType()
                    api.putSync(bearer, key, (request.body ?: ByteArray(0)).toRequestBody(mediaType))
                }
                request.method == "GET" && marker in request.url -> {
                    val key = request.url.substringAfter(marker)
                    api.getSync(bearer, key)
                }
                request.method == "DELETE" && marker in request.url -> {
                    val key = request.url.substringAfter(marker)
                    api.deleteSync(bearer, key)
                }
                else -> return CloudHttpResponse(statusCode = 404)
            }
            CloudHttpResponse(statusCode = 200, body = body.bytes())
        } catch (e: retrofit2.HttpException) {
            CloudHttpResponse(statusCode = e.code())
        }
    }
}
