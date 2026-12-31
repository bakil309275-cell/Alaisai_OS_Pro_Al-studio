package io.github.bakil309275.alaisai.feature.sync.cloud

import io.github.bakil309275.alaisai.feature.sync.SyncException
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.OutputStream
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
 * Supports both root [CloudStorageProvider] operations and [BrowsableCloudProvider] folder CRUD.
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
) : BrowsableCloudProvider {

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
        val parents: List<String>? = null,
    )

    @Serializable
    private data class DriveRenameRequest(
        val name: String,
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
        val safeName = escapeDriveQueryValue(folderName)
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

    override suspend fun list(): List<CloudStorageItem> = listPath("")

    override suspend fun listPath(subPath: String): List<CloudStorageItem> {
        val cleanPath = CloudSecurityPolicy.normalizeSubPath(subPath)
        val folderId = resolveFolderId(cleanPath)
        val query = "'$folderId' in parents and trashed=false"
        val res = call(
            "$DRIVE_API_BASE/files?q=${CloudSecurityPolicy.encodeSegment(query)}" +
                "&pageSize=1000&fields=files(id,name,size,mimeType,modifiedTime)",
        )
        if (!res.isSuccessful) {
            throw SyncException("http", "تعذّر قراءة المجلد (${res.statusCode})", res.statusCode)
        }
        return json.decodeFromString(DriveListResponse.serializer(), res.bodyText()).files.map { file ->
            val isDir = file.mimeType == FOLDER_MIME
            CloudStorageItem(
                sourceId = sourceId,
                sourceName = sourceName,
                ref = file.id,
                name = file.name,
                sizeBytes = if (isDir) 0L else (file.size?.toLongOrNull() ?: 0L),
                contentType = file.mimeType,
                modifiedAtMs = parseIsoDate(file.modifiedTime),
                isDirectory = isDir,
                relativePath = if (cleanPath.isEmpty()) file.name else "$cleanPath/${file.name}",
            )
        }.sortedWith(compareByDescending<CloudStorageItem> { it.isDirectory }.thenBy { it.name.lowercase() })
    }

    override suspend fun createDirectory(subPath: String, folderName: String): CloudStorageItem {
        val cleanParent = CloudSecurityPolicy.normalizeSubPath(subPath)
        val safeName = CloudSecurityPolicy.safeFileName(folderName)
        if (!CloudSecurityPolicy.isSafeEntryRef(safeName)) {
            throw SyncException("invalid_ref", "اسم المجلد غير صالح")
        }
        val parentId = resolveFolderId(cleanParent)
        val body = json.encodeToString(
            DriveFolderRequest(name = safeName, parents = listOf(parentId)),
        ).toByteArray(Charsets.UTF_8)
        val res = call(
            url = "$DRIVE_API_BASE/files?fields=id,name,mimeType,modifiedTime",
            method = "POST",
            body = body,
            contentType = "application/json; charset=UTF-8",
        )
        if (!res.isSuccessful) {
            throw SyncException("http", "تعذّر إنشاء المجلد (${res.statusCode})", res.statusCode)
        }
        val created = json.decodeFromString(DriveFileDto.serializer(), res.bodyText())
        val rel = if (cleanParent.isEmpty()) created.name else "$cleanParent/${created.name}"
        return CloudStorageItem(
            sourceId = sourceId,
            sourceName = sourceName,
            ref = created.id,
            name = created.name.ifBlank { safeName },
            sizeBytes = 0L,
            contentType = FOLDER_MIME,
            modifiedAtMs = parseIsoDate(created.modifiedTime),
            isDirectory = true,
            relativePath = rel,
        )
    }

    override suspend fun put(
        name: String,
        bytes: ByteArray,
        contentType: String,
    ): CloudPutResult = putToFolder(ensureFolder(), name, bytes, contentType)

    override suspend fun putAt(
        subPath: String,
        name: String,
        bytes: ByteArray,
        contentType: String,
    ): CloudPutResult {
        val folderId = resolveFolderId(CloudSecurityPolicy.normalizeSubPath(subPath))
        return putToFolder(folderId, name, bytes, contentType)
    }

    private suspend fun putToFolder(
        folderId: String,
        name: String,
        bytes: ByteArray,
        contentType: String,
    ): CloudPutResult {
        if (bytes.size > MAX_SINGLE_FILE_BYTES) {
            throw SyncException("file_too_large", "حجم الملف يتجاوز الحد المسموح للرفع المباشر (25 م.ب)")
        }
        val safeName = CloudSecurityPolicy.safeFileName(name)
        val boundary = "alaisai_${UUID.randomUUID().toString().replace("-", "")}"
        val metaJson = json.encodeToString(DriveFileMetaRequest(name = safeName, parents = listOf(folderId)))
        val safeContentType = contentType.trim().ifBlank { "application/octet-stream" }
            .replace(Regex("[\\r\\n]"), "")

        val part1 = "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$metaJson\r\n"
            .toByteArray(Charsets.UTF_8)
        val part2 = "--$boundary\r\nContent-Type: $safeContentType\r\n\r\n"
            .toByteArray(Charsets.UTF_8)
        val tail = "\r\n--$boundary--".toByteArray(Charsets.UTF_8)
        val totalLen = part1.size.toLong() + part2.size.toLong() + bytes.size.toLong() + tail.size.toLong()

        val res = if (bytes.size > STREAM_THRESHOLD_BYTES) {
            call(
                url = "$DRIVE_UPLOAD_BASE/files?uploadType=multipart&fields=id,size",
                method = "POST",
                contentType = "multipart/related; boundary=$boundary",
                bodyWriter = { out ->
                    out.write(part1)
                    out.write(part2)
                    out.write(bytes)
                    out.write(tail)
                },
                bodyLength = totalLen,
            )
        } else {
            val bodyStream = ByteArrayOutputStream(totalLen.toInt())
            bodyStream.write(part1)
            bodyStream.write(part2)
            bodyStream.write(bytes)
            bodyStream.write(tail)
            call(
                url = "$DRIVE_UPLOAD_BASE/files?uploadType=multipart&fields=id,size",
                method = "POST",
                body = bodyStream.toByteArray(),
                contentType = "multipart/related; boundary=$boundary",
            )
        }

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

    override suspend fun getAt(subPath: String, name: String): ByteArray {
        val entry = findEntryByName(subPath, name)
            ?: throw SyncException("not_found", "الملف غير موجود", 404)
        if (entry.isDirectory) {
            throw SyncException("invalid_ref", "لا يمكن تنزيل مجلد كملف")
        }
        return get(entry.ref)
    }

    override suspend fun renameAt(subPath: String, oldName: String, newName: String) {
        val safeNew = CloudSecurityPolicy.safeFileName(newName)
        if (!CloudSecurityPolicy.isSafeEntryRef(safeNew)) {
            throw SyncException("invalid_ref", "الاسم الجديد غير صالح")
        }
        val entry = findEntryByName(subPath, oldName)
            ?: throw SyncException("not_found", "العنصر غير موجود", 404)
        val body = json.encodeToString(DriveRenameRequest(name = safeNew)).toByteArray(Charsets.UTF_8)
        val res = call(
            url = "$DRIVE_API_BASE/files/${CloudSecurityPolicy.encodeSegment(entry.ref)}?fields=id,name",
            method = "PATCH",
            body = body,
            contentType = "application/json; charset=UTF-8",
        )
        if (!res.isSuccessful) {
            throw SyncException("http", "تعذّرت إعادة التسمية (${res.statusCode})", res.statusCode)
        }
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

    override suspend fun deleteAt(subPath: String, name: String) {
        val entry = findEntryByName(subPath, name)
            ?: throw SyncException("not_found", "العنصر غير موجود", 404)
        delete(entry.ref)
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

    private suspend fun findEntryByName(subPath: String, name: String): CloudStorageItem? {
        if (!CloudSecurityPolicy.isSafeEntryRef(name)) {
            throw SyncException("invalid_ref", "اسم الملف أو المجلد غير صالح")
        }
        val items = listPath(subPath)
        return items.firstOrNull { it.name == name }
    }

    private suspend fun resolveFolderId(cleanSubPath: String): String {
        var currentId = ensureFolder()
        if (cleanSubPath.isEmpty()) return currentId
        for (segment in cleanSubPath.split('/')) {
            val safeSeg = escapeDriveQueryValue(segment)
            val query = "'$currentId' in parents and name='$safeSeg' and mimeType='$FOLDER_MIME' and trashed=false"
            val res = call("$DRIVE_API_BASE/files?q=${CloudSecurityPolicy.encodeSegment(query)}&fields=files(id)")
            if (!res.isSuccessful) {
                throw SyncException("http", "تعذّر تصفّح المجلد (${res.statusCode})", res.statusCode)
            }
            val found = json.decodeFromString(DriveListResponse.serializer(), res.bodyText())
                .files.firstOrNull()?.id
            if (found.isNullOrBlank()) {
                throw SyncException("not_found", "المجلد غير موجود", 404)
            }
            currentId = found
        }
        return currentId
    }

    private fun escapeDriveQueryValue(value: String): String =
        value.replace("\\", "\\\\").replace("'", "\\'")

    private suspend fun call(
        url: String,
        method: String = "GET",
        body: ByteArray? = null,
        contentType: String? = null,
        bodyWriter: ((OutputStream) -> Unit)? = null,
        bodyLength: Long? = null,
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
                bodyWriter = bodyWriter,
                bodyLength = bodyLength,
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
        const val MAX_SINGLE_FILE_BYTES = 25 * 1024 * 1024
        private const val STREAM_THRESHOLD_BYTES = 256 * 1024
        private const val FOLDER_MIME = "application/vnd.google-apps.folder"
        private val DRIVE_ID_RE = Regex("^[A-Za-z0-9_-]{4,120}$")
    }
}
