package io.github.bakil309275.alaisai.feature.sync.cloud

import io.github.bakil309275.alaisai.feature.sync.SyncException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import java.io.OutputStream
import java.net.URI
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/**
 * Local file entry ready to upload to Google Drive, WebDAV, or SAF folder while preserving subfolders.
 */
data class DirectCloudFileEntry(
    val relativePath: String,
    val bytes: ByteArray,
    val contentType: String = "application/octet-stream",
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DirectCloudFileEntry) return false
        return relativePath == other.relativePath &&
            contentType == other.contentType &&
            bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        var r = relativePath.hashCode()
        r = 31 * r + contentType.hashCode()
        r = 31 * r + bytes.contentHashCode()
        return r
    }
}

data class DirectCloudChunkResult(
    val totalFiles: Int,
    val savedCount: Int,
    val savedPaths: List<String>,
    val completedChunks: Int,
    val totalChunks: Int,
    val failedAtChunk: Int? = null,
    val cancelled: Boolean = false,
    val errorMessage: String? = null,
)

data class DirectDriveConnectionInfo(
    val email: String = "",
    val targetFolderId: String = "",
    val targetFolderName: String = "",
    val quotaUsedBytes: Long? = null,
    val quotaLimitBytes: Long? = null,
)

/**
 * Pure-JVM Google Drive v3 direct client & chunked folder uploader for GitFlash Clouds mode.
 *
 * Security invariants:
 * - Never embeds or hardcodes any OAuth Client ID, Client Secret, Refresh Token, or Access Token.
 * - Accepts user-supplied runtime credentials only (temporary Access Token or OAuth 2.0 Refresh Token).
 * - Validates HTTPS endpoints strictly (`www.googleapis.com`, `oauth2.googleapis.com`) and strict Drive IDs.
 * - Never includes tokens or secrets in exception messages or return values.
 */
class DirectGoogleDriveClient(
    private val transport: CloudHttpTransport,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = false
        encodeDefaults = true
    },
    private val retryDelayMs: suspend (attempt: Int) -> Unit = { attempt ->
        kotlinx.coroutines.delay(450L * attempt)
    },
    private val maxRetries: Int = 2,
) {
    @Serializable
    private data class OAuthTokenResponse(
        @SerialName("access_token") val accessToken: String = "",
        val error: String? = null,
        @SerialName("error_description") val errorDescription: String? = null,
    )

    @Serializable
    private data class DriveAboutDto(
        val user: DriveUserDto? = null,
        val storageQuota: DriveQuotaDto? = null,
    )

    @Serializable
    private data class DriveUserDto(
        val emailAddress: String? = null,
        val displayName: String? = null,
    )

    @Serializable
    private data class DriveQuotaDto(
        val usage: String? = null,
        val limit: String? = null,
    )

    @Serializable
    private data class DriveFileDto(
        val id: String = "",
        val name: String = "",
        val mimeType: String = "application/octet-stream",
        val size: String? = null,
        val modifiedTime: String? = null,
    )

    @Serializable
    private data class DriveListDto(
        val files: List<DriveFileDto> = emptyList(),
    )

    @Serializable
    private data class DriveFolderMeta(
        val name: String,
        val mimeType: String = FOLDER_MIME,
        val parents: List<String>? = null,
    )

    @Serializable
    private data class DriveFileMeta(
        val name: String,
        val parents: List<String>? = null,
    )

    /**
     * Exchanges user-supplied OAuth 2.0 Refresh Token credentials for a short-lived Access Token.
     */
    suspend fun exchangeRefreshToken(
        clientId: String,
        clientSecret: String,
        refreshToken: String,
    ): String {
        val cid = clientId.trim()
        val csec = clientSecret.trim()
        val rtok = refreshToken.trim()
        if (cid.isEmpty() || csec.isEmpty() || rtok.isEmpty()) {
            throw SyncException("missing_oauth_fields", "أدخل Client ID و Client Secret و Refresh Token.")
        }
        val form = listOf(
            "grant_type" to "refresh_token",
            "client_id" to cid,
            "client_secret" to csec,
            "refresh_token" to rtok,
        ).joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, Charsets.UTF_8.name())}=${URLEncoder.encode(v, Charsets.UTF_8.name())}"
        }
        val res = transport.execute(
            CloudHttpRequest(
                method = "POST",
                url = OAUTH_TOKEN_URL,
                body = form.toByteArray(Charsets.UTF_8),
                contentType = "application/x-www-form-urlencoded",
            ),
        )
        val parsed = runCatching {
            json.decodeFromString(OAuthTokenResponse.serializer(), res.bodyText())
        }.getOrNull()
        if (!res.isSuccessful || parsed?.accessToken.isNullOrBlank()) {
            val detail = parsed?.errorDescription ?: parsed?.error ?: "HTTP ${res.statusCode}"
            throw SyncException("oauth_refresh_failed", "تعذّر تجديد توكن Google Drive: $detail", res.statusCode)
        }
        return parsed!!.accessToken
    }

    /**
     * Checks token validity and optionally validates the target folder ID/link.
     */
    suspend fun verifyConnection(
        accessToken: String,
        folderUrlOrId: String = "",
        createFolderIfName: String = "",
    ): DirectDriveConnectionInfo {
        val token = accessToken.trim()
        if (token.isEmpty()) {
            throw SyncException("missing_token", "أدخل رمز الدخول (Access Token) أو بيانات OAuth أولاً.")
        }
        val aboutRes = executeAuth(token, "$DRIVE_API_BASE/about?fields=user(emailAddress,displayName),storageQuota(usage,limit)")
        if (aboutRes.statusCode == 401) {
            throw SyncException("auth", "رمز الدخول غير صالح أو منتهي الصلاحية.", 401)
        }
        if (!aboutRes.isSuccessful) {
            throw SyncException("http", "تعذّر الاتصال بـ Google Drive (${aboutRes.statusCode})", aboutRes.statusCode)
        }
        val about = runCatching {
            json.decodeFromString(DriveAboutDto.serializer(), aboutRes.bodyText())
        }.getOrNull()

        var resolvedId = ""
        var resolvedName = ""
        val trimmedFolder = folderUrlOrId.trim()
        if (trimmedFolder.isNotEmpty()) {
            val folderId = extractGoogleDriveFolderId(trimmedFolder)
                ?: throw SyncException(
                    "invalid_folder_url",
                    "رابط أو معرّف مجلد Google Drive غير صالح.",
                )
            val metaRes = executeAuth(token, "$DRIVE_API_BASE/files/${CloudSecurityPolicy.encodeSegment(folderId)}?fields=id,name,mimeType")
            if (!metaRes.isSuccessful) {
                throw SyncException(
                    "folder_not_found",
                    "تعذّر الوصول للمجلد المحدد (${metaRes.statusCode}). تأكد من الرابط والصلاحية.",
                    metaRes.statusCode,
                )
            }
            val meta = json.decodeFromString(DriveFileDto.serializer(), metaRes.bodyText())
            if (meta.mimeType != FOLDER_MIME) {
                throw SyncException("not_a_folder", "الرابط المحدد ليس مجلداً في Google Drive.")
            }
            resolvedId = meta.id
            resolvedName = meta.name
        } else if (createFolderIfName.isNotBlank()) {
            resolvedId = ensureChildFolder(token, null, createFolderIfName.trim(), mutableMapOf())
            resolvedName = createFolderIfName.trim()
        }

        return DirectDriveConnectionInfo(
            email = about?.user?.emailAddress.orEmpty().ifBlank { about?.user?.displayName.orEmpty() },
            targetFolderId = resolvedId,
            targetFolderName = resolvedName,
            quotaUsedBytes = about?.storageQuota?.usage?.toLongOrNull(),
            quotaLimitBytes = about?.storageQuota?.limit?.toLongOrNull(),
        )
    }

    /**
     * Lists files and subfolders directly inside [parentFolderId] (or Drive root when blank).
     */
    suspend fun listFolder(
        accessToken: String,
        parentFolderId: String = "",
    ): List<CloudStorageItem> {
        val token = accessToken.trim()
        val parentQuery = if (parentFolderId.isBlank()) {
            "'root' in parents and trashed=false"
        } else {
            val safeId = requireValidDriveId(parentFolderId)
            "'$safeId' in parents and trashed=false"
        }
        val url = "$DRIVE_API_BASE/files?q=${CloudSecurityPolicy.encodeSegment(parentQuery)}" +
            "&pageSize=1000&fields=files(id,name,mimeType,size,modifiedTime)"
        val res = executeAuth(token, url)
        if (res.statusCode == 401) {
            throw SyncException("auth", "انتهت صلاحية رمز Google Drive.", 401)
        }
        if (!res.isSuccessful) {
            throw SyncException("http", "تعذّر قراءة ملفات Google Drive (${res.statusCode})", res.statusCode)
        }
        return json.decodeFromString(DriveListDto.serializer(), res.bodyText()).files
            .map { dto ->
                val isDir = dto.mimeType == FOLDER_MIME
                CloudStorageItem(
                    sourceId = "gdrive_direct",
                    sourceName = "Google Drive",
                    ref = dto.id,
                    name = dto.name,
                    sizeBytes = if (isDir) 0L else (dto.size?.toLongOrNull() ?: 0L),
                    contentType = dto.mimeType,
                    modifiedAtMs = parseIsoDate(dto.modifiedTime),
                    isDirectory = isDir,
                    relativePath = dto.name,
                )
            }
            .sortedWith(compareByDescending<CloudStorageItem> { it.isDirectory }.thenBy { it.name.lowercase(Locale.ROOT) })
    }

    /**
     * Finds or creates a child folder named [folderName] inside [parentFolderId] (or root if null/blank).
     */
    suspend fun ensureChildFolder(
        accessToken: String,
        parentFolderId: String?,
        folderName: String,
        folderCache: MutableMap<String, String>,
    ): String {
        val safeName = CloudSecurityPolicy.safeFileName(folderName)
        val parentKey = parentFolderId.orEmpty().ifBlank { "root" }
        val cacheKey = "$parentKey/$safeName"
        folderCache[cacheKey]?.let { return it }

        val escapedName = safeName.replace("\\", "\\\\").replace("'", "\\'")
        val query = "name='$escapedName' and mimeType='$FOLDER_MIME' and '$parentKey' in parents and trashed=false"
        val findRes = executeAuth(
            accessToken,
            "$DRIVE_API_BASE/files?q=${CloudSecurityPolicy.encodeSegment(query)}&fields=files(id,name)",
        )
        if (!findRes.isSuccessful) {
            throw SyncException("http", "تعذّر فحص مجلد Google Drive (${findRes.statusCode})", findRes.statusCode)
        }
        val existing = json.decodeFromString(DriveListDto.serializer(), findRes.bodyText())
            .files.firstOrNull()?.id
        val resolved = if (!existing.isNullOrBlank()) {
            existing
        } else {
            val parents = if (parentKey == "root") null else listOf(parentKey)
            val body = json.encodeToString(DriveFolderMeta(name = safeName, parents = parents))
                .toByteArray(Charsets.UTF_8)
            val createRes = executeAuth(
                token = accessToken,
                url = "$DRIVE_API_BASE/files?fields=id",
                method = "POST",
                body = body,
                contentType = "application/json; charset=UTF-8",
            )
            if (!createRes.isSuccessful) {
                throw SyncException("http", "تعذّر إنشاء مجلد '$safeName' (${createRes.statusCode})", createRes.statusCode)
            }
            json.decodeFromString(DriveFileDto.serializer(), createRes.bodyText()).id
        }
        folderCache[cacheKey] = resolved
        return resolved
    }

    /**
     * Uploads [files] in sequential batches of [chunkSize], recreating subfolders inside [targetFolderId]
     * and invoking [onBatchSaved] after every completed batch so progress checkpoints stay durable.
     */
    suspend fun uploadFilesInChunks(
        accessToken: String,
        targetFolderId: String,
        files: List<DirectCloudFileEntry>,
        chunkSize: Int = 10,
        isCancelled: () -> Boolean = { false },
        onProgress: (done: Int, total: Int, chunkNo: Int, totalChunks: Int) -> Unit = { _, _, _, _ -> },
        onBatchSaved: (chunkNo: Int, totalChunks: Int, savedPaths: List<String>) -> Unit = { _, _, _ -> },
    ): DirectCloudChunkResult {
        val token = accessToken.trim()
        if (files.isEmpty()) {
            return DirectCloudChunkResult(0, 0, emptyList(), 0, 0)
        }
        val baseFolder = targetFolderId.trim().takeIf { it.isNotEmpty() }?.let { requireValidDriveId(it) }
        val safeChunk = chunkSize.coerceIn(1, 30)
        val chunks = files.chunked(safeChunk)
        val folderCache = HashMap<String, String>()
        val savedPaths = ArrayList<String>(files.size)
        var doneCount = 0
        var completedChunks = 0

        for ((idx, batch) in chunks.withIndex()) {
            val chunkNo = idx + 1
            if (isCancelled()) {
                return DirectCloudChunkResult(
                    totalFiles = files.size,
                    savedCount = savedPaths.size,
                    savedPaths = savedPaths,
                    completedChunks = completedChunks,
                    totalChunks = chunks.size,
                    cancelled = true,
                )
            }
            val batchSaved = ArrayList<String>(batch.size)
            for (entry in batch) {
                if (isCancelled()) {
                    if (batchSaved.isNotEmpty()) {
                        savedPaths.addAll(batchSaved)
                        onBatchSaved(chunkNo, chunks.size, batchSaved)
                    }
                    return DirectCloudChunkResult(
                        totalFiles = files.size,
                        savedCount = savedPaths.size,
                        savedPaths = savedPaths,
                        completedChunks = completedChunks,
                        totalChunks = chunks.size,
                        cancelled = true,
                    )
                }
                val cleanRel = entry.relativePath.trim().replace('\\', '/').trim('/')
                if (cleanRel.isEmpty()) continue
                val parts = cleanRel.split('/').filter { it.isNotEmpty() && it != "." && it != ".." }
                if (parts.isEmpty()) continue

                try {
                    var currentParent = baseFolder
                    if (parts.size > 1) {
                        for (dirName in parts.dropLast(1)) {
                            currentParent = ensureChildFolder(token, currentParent, dirName, folderCache)
                        }
                    }
                    val fileName = CloudSecurityPolicy.safeFileName(parts.last())
                    if (entry.bytes.size.toLong() > MAX_SINGLE_FILE_BYTES) {
                        throw SyncException("file_too_large", "الملف '$fileName' يتجاوز الحد الأقصى المسموح (${MAX_SINGLE_FILE_BYTES / (1024 * 1024)} م.ب).")
                    }
                    uploadSingleFileWithRetry(token, currentParent, fileName, entry.bytes, entry.contentType)
                    batchSaved.add(cleanRel)
                    doneCount++
                    onProgress(doneCount, files.size, chunkNo, chunks.size)
                } catch (e: CancellationException) {
                    if (batchSaved.isNotEmpty()) {
                        savedPaths.addAll(batchSaved)
                        onBatchSaved(chunkNo, chunks.size, batchSaved)
                    }
                    throw e
                } catch (e: Exception) {
                    if (batchSaved.isNotEmpty()) {
                        savedPaths.addAll(batchSaved)
                        onBatchSaved(chunkNo, chunks.size, batchSaved)
                    }
                    return DirectCloudChunkResult(
                        totalFiles = files.size,
                        savedCount = savedPaths.size,
                        savedPaths = savedPaths,
                        completedChunks = completedChunks,
                        totalChunks = chunks.size,
                        failedAtChunk = chunkNo,
                        errorMessage = e.message ?: "فشل الرفع في الدفعة $chunkNo",
                    )
                }
            }
            if (batchSaved.isNotEmpty()) {
                savedPaths.addAll(batchSaved)
                completedChunks++
                onBatchSaved(chunkNo, chunks.size, batchSaved)
            }
        }

        return DirectCloudChunkResult(
            totalFiles = files.size,
            savedCount = savedPaths.size,
            savedPaths = savedPaths,
            completedChunks = completedChunks,
            totalChunks = chunks.size,
        )
    }

    /**
     * Deletes a Drive file or folder by ID.
     */
    suspend fun deleteItem(accessToken: String, itemId: String) {
        val safeId = requireValidDriveId(itemId)
        val res = executeAuth(
            token = accessToken.trim(),
            url = "$DRIVE_API_BASE/files/${CloudSecurityPolicy.encodeSegment(safeId)}",
            method = "DELETE",
        )
        if (!res.isSuccessful && res.statusCode != 404) {
            throw SyncException("http", "فشل الحذف من Google Drive (${res.statusCode})", res.statusCode)
        }
    }

    private suspend fun uploadSingleFileWithRetry(
        token: String,
        parentFolderId: String?,
        fileName: String,
        bytes: ByteArray,
        contentType: String,
    ) {
        val boundary = "alaisai_${UUID.randomUUID().toString().replace("-", "")}"
        val parents = parentFolderId?.takeIf { it.isNotBlank() }?.let { listOf(it) }
        val metaJson = json.encodeToString(DriveFileMeta(name = fileName, parents = parents))

        val part1 = "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$metaJson\r\n".toByteArray(Charsets.UTF_8)
        val part2 = "--$boundary\r\nContent-Type: $contentType\r\n\r\n".toByteArray(Charsets.UTF_8)
        val partEnd = "\r\n--$boundary--".toByteArray(Charsets.UTF_8)
        val totalLen = part1.size.toLong() + part2.size.toLong() + bytes.size.toLong() + partEnd.size.toLong()
        val writer: (OutputStream) -> Unit = { out ->
            out.write(part1)
            out.write(part2)
            out.write(bytes)
            out.write(partEnd)
        }

        var lastErr: Exception? = null
        for (attempt in 1..maxRetries) {
            val res = executeAuth(
                token = token,
                url = "$DRIVE_UPLOAD_BASE/files?uploadType=multipart&fields=id,name,size",
                method = "POST",
                bodyWriter = writer,
                bodyLength = totalLen,
                contentType = "multipart/related; boundary=$boundary",
            )
            if (res.isSuccessful) return
            if (res.statusCode == 401) {
                throw SyncException("auth", "انتهت صلاحية رمز Google Drive.", 401)
            }
            if (res.statusCode == 403) {
                throw SyncException("quota_exceeded", "لا صلاحية أو امتلأت مساحة Google Drive (403).", 403)
            }
            lastErr = SyncException("http", "فشل رفع '$fileName' (${res.statusCode})", res.statusCode)
            if (attempt < maxRetries && (res.statusCode == 429 || res.statusCode >= 500)) {
                retryDelayMs(attempt)
            } else {
                break
            }
        }
        throw lastErr ?: SyncException("upload_failed", "فشل رفع '$fileName'")
    }

    private suspend fun executeAuth(
        token: String,
        url: String,
        method: String = "GET",
        body: ByteArray? = null,
        bodyWriter: ((OutputStream) -> Unit)? = null,
        bodyLength: Long? = null,
        contentType: String? = null,
    ): CloudHttpResponse {
        CloudSecurityPolicy.requireHttpsUrl(url)
        return transport.execute(
            CloudHttpRequest(
                method = method,
                url = url,
                headers = mapOf("Authorization" to "Bearer $token"),
                body = body,
                bodyWriter = bodyWriter,
                bodyLength = bodyLength,
                contentType = contentType,
            ),
        )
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
        const val MAX_SINGLE_FILE_BYTES = 25L * 1024L * 1024L
        const val DRIVE_API_BASE = "https://www.googleapis.com/drive/v3"
        const val DRIVE_UPLOAD_BASE = "https://www.googleapis.com/upload/drive/v3"
        const val OAUTH_TOKEN_URL = "https://oauth2.googleapis.com/token"
        private const val FOLDER_MIME = "application/vnd.google-apps.folder"
        private val DRIVE_ID_RE = Regex("^[A-Za-z0-9_-]{4,120}$")
        private val FOLDERS_SEGMENT_RE = Regex("/folders/([A-Za-z0-9_-]{4,120})")

        /**
         * Extracts a validated Google Drive folder ID from either:
         * - a full link (`https://drive.google.com/drive/folders/<ID>?usp=sharing`)
         * - a user-scoped link (`https://drive.google.com/drive/u/0/folders/<ID>`)
         * - an open link (`https://drive.google.com/open?id=<ID>`)
         * - a raw folder ID (`<ID>`)
         */
        fun extractGoogleDriveFolderId(rawInput: String): String? {
            val s = rawInput.trim()
            if (s.isEmpty()) return null
            if (DRIVE_ID_RE.matches(s)) return s
            val uri = runCatching { URI(s) }.getOrNull() ?: return null
            val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
            if (host != "drive.google.com" && host != "www.drive.google.com") return null
            val pathMatch = FOLDERS_SEGMENT_RE.find(uri.path.orEmpty())
            if (pathMatch != null) {
                return pathMatch.groupValues[1]
            }
            val query = uri.rawQuery.orEmpty()
            for (pair in query.split('&')) {
                val eq = pair.indexOf('=')
                if (eq > 0 && pair.substring(0, eq) == "id") {
                    val candidate = pair.substring(eq + 1)
                    if (DRIVE_ID_RE.matches(candidate)) return candidate
                }
            }
            return null
        }

        fun requireValidDriveId(id: String): String {
            val clean = id.trim()
            if (!DRIVE_ID_RE.matches(clean)) {
                throw SyncException("invalid_folder_id", "معرّف Google Drive غير صالح.")
            }
            return clean
        }

        /**
         * Infers a clean MIME type from a filename extension for direct cloud uploads.
         */
        fun guessMimeType(fileName: String): String = when (fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
            "html", "htm" -> "text/html"
            "css" -> "text/css"
            "js", "mjs", "cjs" -> "application/javascript"
            "json" -> "application/json"
            "xml" -> "application/xml"
            "svg" -> "image/svg+xml"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "pdf" -> "application/pdf"
            "zip" -> "application/zip"
            "txt", "md", "csv", "log", "kt", "java", "py", "ts", "tsx", "jsx", "yml", "yaml", "toml", "gradle", "properties" -> "text/plain"
            else -> "application/octet-stream"
        }
    }
}
