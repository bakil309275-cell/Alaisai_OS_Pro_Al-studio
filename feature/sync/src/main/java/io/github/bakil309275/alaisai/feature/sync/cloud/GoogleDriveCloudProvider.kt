package io.github.bakil309275.alaisai.feature.sync.cloud

import io.github.bakil309275.alaisai.feature.sync.SyncException
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/**
 * Caller-supplied OAuth token broker for Google Drive (`drive.file` scope only).
 * No OAuth client secrets or hardcoded tokens are ever stored inside this module.
 */
interface GoogleDriveTokenProvider {
    suspend fun getAccessToken(clientId: String, scope: String, interactive: Boolean): String
    suspend fun invalidateToken(clientId: String)
}

/**
 * Google Drive v3 integration contract matching `src/cloud.js` (`gdrive`).
 * Access is scoped strictly to the app-created folder (`"العيسائي برو"`) via `drive.file`.
 */
class GoogleDriveCloudProvider(
    override val sourceId: String,
    override val sourceName: String = "Google Drive",
    private val clientId: String,
    private val tokenProvider: GoogleDriveTokenProvider,
    private val transport: CloudHttpTransport,
    private val folderName: String = CloudSecurityPolicy.GDRIVE_FOLDER,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = false
        encodeDefaults = true
    },
    @Volatile private var cachedFolderId: String? = null,
) : CloudStorageProvider {

    override val type: CloudProviderType = CloudProviderType.GDRIVE

    init {
        if (!CloudSecurityPolicy.isValidGoogleClientId(clientId)) {
            throw SyncException("invalid_gdrive_client_id", "صيغة Client ID غير صحيحة")
        }
    }

    @Serializable
    private data class DriveFileDto(
        val id: String = "",
        val name: String = "",
        val size: String? = null,
        val mimeType: String = "application/octet-stream",
        val modifiedTime: String? = null,
    )

    @Serializable
    private data class DriveListResponse(
        val files: List<DriveFileDto> = emptyList(),
    )

    @Serializable
    private data class DriveFolderRequest(
        val name: String,
        val mimeType: String = FOLDER_MIME,
    )

    @Serializable
    private data class DriveFileMetaRequest(
        val name: String,
        val parents: List<String>,
    )

    @Serializable
    private data class DriveAboutResponse(
        val storageQuota: DriveQuotaDto? = null,
    )

    @Serializable
    private data class DriveQuotaDto(
        val usage: String? = null,
        val limit: String? = null,
    )

    suspend fun ensureFolder(): String {
        cachedFolderId?.let { return it }
        val safeName = folderName.replace("'", "\\'")
        val query = "name='$safeName' and mimeType='$FOLDER_MIME' and trashed=false"
        val listRes = call("$DRIVE_API_BASE/files?q=${CloudSecurityPolicy.encodeSegment(query)}&fields=files(id)")
        if (!listRes.isSuccessful) {
            throw SyncException("http", "تعذّر الوصول إلى مجلد Google Drive (${listRes.statusCode})", listRes.statusCode)
        }
        val existing = json.decodeFromString(DriveListResponse.serializer(), listRes.bodyText())
            .files.firstOrNull()?.id
        val resolved = if (!existing.isNullOrBlank()) {
            existing
        } else {
            val createBody = json.encodeToString(DriveFolderRequest(name = folderName))
                .toByteArray(Charsets.UTF_8)
            val createRes = call(
                url = "$DRIVE_API_BASE/files?fields=id",
                method = "POST",
                body = createBody,
                contentType = "application/json; charset=UTF-8",
            )
            if (!createRes.isSuccessful) {
                throw SyncException("http", "تعذّر إنشاء مجلد Google Drive (${createRes.statusCode})", createRes.statusCode)
            }
            json.decodeFromString(DriveFileDto.serializer(), createRes.bodyText()).id
        }
        cachedFolderId = resolved
        return resolved
    }

    override suspend fun list(): List<CloudStorageItem> {
        val folderId = ensureFolder()
        val query = "'$folderId' in parents and trashed=false"
        val res = call(
            "$DRIVE_API_BASE/files?q=${CloudSecurityPolicy.encodeSegment(query)}" +
                "&pageSize=1000&fields=files(id,name,size,mimeType,modifiedTime)",
        )
        if (!res.isSuccessful) {
            throw SyncException("http", "تعذّر قراءة المجلد (${res.statusCode})", res.statusCode)
        }
        return json.decodeFromString(DriveListResponse.serializer(), res.bodyText()).files.map { file ->
            CloudStorageItem(
                sourceId = sourceId,
                sourceName = sourceName,
                ref = file.id,
                name = file.name,
                sizeBytes = file.size?.toLongOrNull() ?: 0L,
                contentType = file.mimeType,
                modifiedAtMs = parseIsoDate(file.modifiedTime),
            )
        }
    }

    override suspend fun put(
        name: String,
        bytes: ByteArray,
        contentType: String,
    ): CloudPutResult {
        val folderId = ensureFolder()
        val safeName = CloudSecurityPolicy.safeFileName(name)
        val boundary = "alaisai_${UUID.randomUUID().toString().replace("-", "")}"
        val metaJson = json.encodeToString(DriveFileMetaRequest(name = safeName, parents = listOf(folderId)))

        val bodyStream = ByteArrayOutputStream()
        bodyStream.write("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$metaJson\r\n".toByteArray(Charsets.UTF_8))
        bodyStream.write("--$boundary\r\nContent-Type: $contentType\r\n\r\n".toByteArray(Charsets.UTF_8))
        bodyStream.write(bytes)
        bodyStream.write("\r\n--$boundary--".toByteArray(Charsets.UTF_8))

        val res = call(
            url = "$DRIVE_UPLOAD_BASE/files?uploadType=multipart&fields=id,size",
            method = "POST",
            body = bodyStream.toByteArray(),
            contentType = "multipart/related; boundary=$boundary",
        )
        if (res.statusCode == 403) {
            throw SyncException("quota_exceeded", "امتلأت مساحة Google Drive أو لا صلاحية", 403)
        }
        if (!res.isSuccessful) {
            throw SyncException("http", "فشل الرفع (${res.statusCode})", res.statusCode)
        }
        val created = json.decodeFromString(DriveFileDto.serializer(), res.bodyText())
        return CloudPutResult(
            sourceId = sourceId,
            ref = created.id,
            sizeBytes = created.size?.toLongOrNull() ?: bytes.size.toLong(),
        )
    }

    override suspend fun get(ref: String): ByteArray {
        if (!DRIVE_ID_RE.matches(ref)) {
            throw SyncException("invalid_ref", "معرّف ملف Google Drive غير صالح")
        }
        val res = call("$DRIVE_API_BASE/files/${CloudSecurityPolicy.encodeSegment(ref)}?alt=media")
        if (!res.isSuccessful) {
            throw SyncException("not_found", "الملف غير موجود", res.statusCode)
        }
        return res.body
    }

    override suspend fun delete(ref: String) {
        if (!DRIVE_ID_RE.matches(ref)) {
            throw SyncException("invalid_ref", "معرّف ملف Google Drive غير صالح")
        }
        val res = call(
            url = "$DRIVE_API_BASE/files/${CloudSecurityPolicy.encodeSegment(ref)}",
            method = "DELETE",
        )
        if (!res.isSuccessful && res.statusCode != 404) {
            throw SyncException("http", "فشل الحذف (${res.statusCode})", res.statusCode)
        }
    }

    override suspend fun quota(): CloudQuota? = runCatching {
        val res = call("$DRIVE_API_BASE/about?fields=storageQuota")
        if (!res.isSuccessful) return@runCatching null
        val q = json.decodeFromString(DriveAboutResponse.serializer(), res.bodyText()).storageQuota
            ?: return@runCatching null
        CloudQuota(
            usedBytes = q.usage?.toLongOrNull() ?: 0L,
            totalBytes = q.limit?.toLongOrNull(),
        )
    }.getOrNull()

    private suspend fun call(
        url: String,
        method: String = "GET",
        body: ByteArray? = null,
        contentType: String? = null,
    ): CloudHttpResponse {
        CloudSecurityPolicy.requireHttpsUrl(url)
        val token = tokenProvider.getAccessToken(clientId = clientId, scope = DRIVE_FILE_SCOPE, interactive = false)
        val res = transport.execute(
            CloudHttpRequest(
                method = method,
                url = url,
                headers = mapOf("Authorization" to "Bearer $token"),
                body = body,
                contentType = contentType,
            ),
        )
        if (res.statusCode == 401) {
            tokenProvider.invalidateToken(clientId)
            throw SyncException("auth", "انتهت الجلسة، أعد الربط", 401)
        }
        return res
    }

    private fun parseIsoDate(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        return runCatching {
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.parse(raw.trim())?.time ?: 0L
        }.getOrDefault(0L)
    }

    companion object {
        const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
        const val DRIVE_API_BASE = "https://www.googleapis.com/drive/v3"
        const val DRIVE_UPLOAD_BASE = "https://www.googleapis.com/upload/drive/v3"
        private const val FOLDER_MIME = "application/vnd.google-apps.folder"
        private val DRIVE_ID_RE = Regex("^[A-Za-z0-9_-]{4,120}$")
    }
}
