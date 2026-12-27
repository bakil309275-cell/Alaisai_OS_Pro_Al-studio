package io.github.bakil309275.alaisai.feature.sync.cloud

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import io.github.bakil309275.alaisai.feature.sync.SyncException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Pure-JVM entry descriptor for SAF directory contents.
 */
data class SafFileEntry(
    val name: String,
    val sizeBytes: Long,
    val contentType: String,
    val modifiedAtMs: Long,
    val isDirectory: Boolean = false,
)

/**
 * Pure-JVM storage gateway decoupling [SafFolderCloudProvider] from Android framework classes
 * so unit tests execute directly without Robolectric.
 */
interface SafFileSystem {
    suspend fun listFiles(): List<SafFileEntry>
    suspend fun writeFile(safeName: String, bytes: ByteArray, contentType: String)
    suspend fun readFile(safeName: String): ByteArray
    suspend fun deleteFile(safeName: String)
}

/**
 * Extended SAF gateway adding subfolder browsing, directory creation, rename, and path-scoped CRUD.
 */
interface SafBrowserFileSystem : SafFileSystem {
    suspend fun listEntriesAt(subPath: String): List<SafFileEntry>
    suspend fun createDirectoryAt(subPath: String, folderName: String): SafFileEntry
    suspend fun writeFileAt(subPath: String, safeName: String, bytes: ByteArray, contentType: String)
    suspend fun readFileAt(subPath: String, safeName: String): ByteArray
    suspend fun renameAt(subPath: String, oldName: String, newName: String)
    suspend fun deleteAt(subPath: String, name: String)
}

/**
 * Android SAF implementation backed by `androidx.documentfile.provider.DocumentFile`.
 * Always scopes reads/writes strictly under the user-picked tree's `AlaisaiPro` subfolder.
 */
class AndroidSafDocumentFileSystem(
    private val context: Context,
    private val treeUri: Uri,
    private val folderName: String = CloudSecurityPolicy.DEFAULT_FOLDER,
) : SafBrowserFileSystem {

    private val safeFolderName = CloudSecurityPolicy.safeFileName(folderName)

    private fun resolveTargetFolder(): DocumentFile {
        val root = DocumentFile.fromTreeUri(context, treeUri)
            ?: throw SyncException("saf_permission_lost", "انقطع الوصول للمجلد، أعد ربطه")
        if (!root.canRead()) {
            throw SyncException("saf_permission_lost", "لم يُسمح بقراءة المجلد، أعد ربطه")
        }
        val existing = root.findFile(safeFolderName)
        if (existing != null && existing.isDirectory) return existing
        if (!root.canWrite()) {
            throw SyncException("saf_permission_lost", "صلاحية الكتابة غير متاحة للمجلد، أعد ربطه بصلاحية كاملة")
        }
        return root.createDirectory(safeFolderName)
            ?: throw SyncException("saf_create_failed", "تعذّر إنشاء مجلد $safeFolderName")
    }

    private fun resolveFolderAt(subPath: String): DocumentFile {
        var current = resolveTargetFolder()
        val clean = CloudSecurityPolicy.normalizeSubPath(subPath)
        if (clean.isEmpty()) return current
        for (segment in clean.split('/')) {
            val next = current.findFile(segment)
                ?: throw SyncException("not_found", "المجلد غير موجود")
            if (!next.isDirectory) {
                throw SyncException("invalid_path", "المسار المحدد ليس مجلداً")
            }
            current = next
        }
        return current
    }

    override suspend fun listFiles(): List<SafFileEntry> = withContext(Dispatchers.IO) {
        val folder = resolveTargetFolder()
        folder.listFiles()
            .filter { it.isFile && !it.name.isNullOrBlank() }
            .map { file ->
                SafFileEntry(
                    name = file.name.orEmpty(),
                    sizeBytes = file.length(),
                    contentType = file.type ?: "application/octet-stream",
                    modifiedAtMs = file.lastModified(),
                    isDirectory = false,
                )
            }
    }

    override suspend fun listEntriesAt(subPath: String): List<SafFileEntry> = withContext(Dispatchers.IO) {
        val folder = resolveFolderAt(subPath)
        folder.listFiles()
            .filter { !it.name.isNullOrBlank() }
            .map { entry ->
                SafFileEntry(
                    name = entry.name.orEmpty(),
                    sizeBytes = if (entry.isDirectory) 0L else entry.length(),
                    contentType = if (entry.isDirectory) "inode/directory" else (entry.type ?: "application/octet-stream"),
                    modifiedAtMs = entry.lastModified(),
                    isDirectory = entry.isDirectory,
                )
            }
    }

    override suspend fun createDirectoryAt(subPath: String, folderName: String): SafFileEntry =
        withContext(Dispatchers.IO) {
            val parent = resolveFolderAt(subPath)
            if (!parent.canWrite()) {
                throw SyncException("saf_permission_lost", "ليست لديك صلاحية إنشاء مجلد هنا")
            }
            val safe = CloudSecurityPolicy.safeFileName(folderName)
            if (parent.findFile(safe) != null) {
                throw SyncException("exists", "يوجد عنصر بهذا الاسم بالفعل")
            }
            val created = parent.createDirectory(safe)
                ?: throw SyncException("saf_create_failed", "تعذّر إنشاء المجلد")
            SafFileEntry(
                name = created.name ?: safe,
                sizeBytes = 0L,
                contentType = "inode/directory",
                modifiedAtMs = created.lastModified(),
                isDirectory = true,
            )
        }

    override suspend fun writeFile(
        safeName: String,
        bytes: ByteArray,
        contentType: String,
    ) = writeFileAt(subPath = "", safeName = safeName, bytes = bytes, contentType = contentType)

    override suspend fun writeFileAt(
        subPath: String,
        safeName: String,
        bytes: ByteArray,
        contentType: String,
    ) = withContext(Dispatchers.IO) {
        val folder = resolveFolderAt(subPath)
        if (!folder.canWrite()) {
            throw SyncException("saf_permission_lost", "صلاحية الكتابة غير متاحة للمجلد")
        }
        val existing = folder.findFile(safeName)
        val target = existing ?: folder.createFile(contentType, safeName)
            ?: throw SyncException("saf_write_failed", "تعذّرت الكتابة في مجلد الهاتف")
        val stream = context.contentResolver.openOutputStream(target.uri, "wt")
            ?: throw SyncException("saf_write_failed", "تعذّر فتح الملف للكتابة")
        stream.use { it.write(bytes) }
    }

    override suspend fun readFile(safeName: String): ByteArray = readFileAt(subPath = "", safeName = safeName)

    override suspend fun readFileAt(subPath: String, safeName: String): ByteArray = withContext(Dispatchers.IO) {
        val folder = resolveFolderAt(subPath)
        val target = folder.findFile(safeName)
            ?: throw SyncException("not_found", "الملف غير موجود")
        val stream = context.contentResolver.openInputStream(target.uri)
            ?: throw SyncException("not_found", "تعذّرت قراءة الملف")
        stream.use { it.readBytes() }
    }

    override suspend fun renameAt(subPath: String, oldName: String, newName: String) = withContext(Dispatchers.IO) {
        val folder = resolveFolderAt(subPath)
        if (!folder.canWrite()) {
            throw SyncException("saf_permission_lost", "صلاحية التعديل غير متاحة للمجلد")
        }
        val target = folder.findFile(oldName)
            ?: throw SyncException("not_found", "العنصر غير موجود")
        val safeNew = CloudSecurityPolicy.safeFileName(newName)
        if (folder.findFile(safeNew) != null) {
            throw SyncException("exists", "يوجد عنصر بنفس الاسم الجديد")
        }
        if (!target.renameTo(safeNew)) {
            throw SyncException("saf_rename_failed", "تعذّرت إعادة التسمية في مجلد الجهاز")
        }
    }

    override suspend fun deleteFile(safeName: String) = deleteAt(subPath = "", name = safeName)

    override suspend fun deleteAt(subPath: String, name: String) = withContext(Dispatchers.IO) {
        val folder = resolveFolderAt(subPath)
        val target = folder.findFile(name) ?: return@withContext
        if (!folder.canWrite()) {
            throw SyncException("saf_permission_lost", "صلاحية الحذف غير متاحة للمجلد")
        }
        if (!target.delete()) {
            throw SyncException("saf_delete_failed", "تعذّر حذف العنصر من مجلد الجهاز")
        }
    }
}

/**
 * Local device folder provider (`fsa`/`capfs`) backed by Android SAF (`ACTION_OPEN_DOCUMENT_TREE`
 * + `DocumentFile`) with strict filename/traversal checks and full subfolder browsing.
 */
class SafFolderCloudProvider(
    override val sourceId: String,
    override val sourceName: String = "مجلد على الجهاز",
    private val fileSystem: SafFileSystem,
) : BrowsableCloudProvider {

    override val type: CloudProviderType = CloudProviderType.SAF_FOLDER

    override suspend fun list(): List<CloudStorageItem> =
        fileSystem.listFiles()
            .filter { CloudSecurityPolicy.isSafeEntryRef(it.name) }
            .map { entry ->
                CloudStorageItem(
                    sourceId = sourceId,
                    sourceName = sourceName,
                    ref = entry.name,
                    name = entry.name,
                    sizeBytes = entry.sizeBytes,
                    contentType = entry.contentType,
                    modifiedAtMs = entry.modifiedAtMs,
                    isDirectory = false,
                    relativePath = entry.name,
                )
            }

    override suspend fun listPath(subPath: String): List<CloudStorageItem> {
        val cleanSub = CloudSecurityPolicy.normalizeSubPath(subPath)
        val entries = if (fileSystem is SafBrowserFileSystem) {
            fileSystem.listEntriesAt(cleanSub)
        } else {
            if (cleanSub.isNotEmpty()) {
                throw SyncException("unsupported", "المجلد لا يدعم التصفح الفرعي")
            }
            fileSystem.listFiles()
        }
        return entries
            .filter { CloudSecurityPolicy.isSafeEntryRef(it.name) }
            .map { entry ->
                val rel = CloudSecurityPolicy.joinSubPath(cleanSub, entry.name)
                CloudStorageItem(
                    sourceId = sourceId,
                    sourceName = sourceName,
                    ref = rel,
                    name = entry.name,
                    sizeBytes = entry.sizeBytes,
                    contentType = entry.contentType,
                    modifiedAtMs = entry.modifiedAtMs,
                    isDirectory = entry.isDirectory,
                    relativePath = rel,
                )
            }
            .sortedWith(compareByDescending<CloudStorageItem> { it.isDirectory }.thenBy { it.name.lowercase(Locale.ROOT) })
    }

    override suspend fun createDirectory(subPath: String, folderName: String): CloudStorageItem {
        val cleanSub = CloudSecurityPolicy.normalizeSubPath(subPath)
        val safeName = CloudSecurityPolicy.safeFileName(folderName)
        if (!CloudSecurityPolicy.isSafeEntryRef(safeName)) {
            throw SyncException("invalid_ref", "اسم المجلد غير صالح")
        }
        val browser = fileSystem as? SafBrowserFileSystem
            ?: throw SyncException("unsupported", "المجلد لا يدعم إنشاء المجلدات")
        val entry = browser.createDirectoryAt(cleanSub, safeName)
        val rel = CloudSecurityPolicy.joinSubPath(cleanSub, entry.name)
        return CloudStorageItem(
            sourceId = sourceId,
            sourceName = sourceName,
            ref = rel,
            name = entry.name,
            sizeBytes = 0L,
            contentType = "inode/directory",
            modifiedAtMs = entry.modifiedAtMs,
            isDirectory = true,
            relativePath = rel,
        )
    }

    override suspend fun put(
        name: String,
        bytes: ByteArray,
        contentType: String,
    ): CloudPutResult = putAt(subPath = "", name = name, bytes = bytes, contentType = contentType)

    override suspend fun putAt(
        subPath: String,
        name: String,
        bytes: ByteArray,
        contentType: String,
    ): CloudPutResult {
        val cleanSub = CloudSecurityPolicy.normalizeSubPath(subPath)
        val safeName = CloudSecurityPolicy.safeFileName(name)
        if (!CloudSecurityPolicy.isSafeEntryRef(safeName)) {
            throw SyncException("invalid_ref", "اسم الملف غير صالح")
        }
        if (fileSystem is SafBrowserFileSystem) {
            fileSystem.writeFileAt(cleanSub, safeName, bytes, contentType)
        } else {
            if (cleanSub.isNotEmpty()) {
                throw SyncException("unsupported", "المجلد لا يدعم التصفح الفرعي")
            }
            fileSystem.writeFile(safeName = safeName, bytes = bytes, contentType = contentType)
        }
        val rel = CloudSecurityPolicy.joinSubPath(cleanSub, safeName)
        return CloudPutResult(sourceId = sourceId, ref = rel, sizeBytes = bytes.size.toLong())
    }

    override suspend fun get(ref: String): ByteArray = getAt(subPath = "", name = ref)

    override suspend fun getAt(subPath: String, name: String): ByteArray {
        val cleanSub = CloudSecurityPolicy.normalizeSubPath(subPath)
        if (!CloudSecurityPolicy.isSafeEntryRef(name)) {
            throw SyncException("invalid_ref", "مسار الملف غير صالح")
        }
        return if (fileSystem is SafBrowserFileSystem) {
            fileSystem.readFileAt(cleanSub, name)
        } else {
            if (cleanSub.isNotEmpty()) {
                throw SyncException("unsupported", "المجلد لا يدعم التصفح الفرعي")
            }
            fileSystem.readFile(name)
        }
    }

    override suspend fun renameAt(subPath: String, oldName: String, newName: String) {
        val cleanSub = CloudSecurityPolicy.normalizeSubPath(subPath)
        if (!CloudSecurityPolicy.isSafeEntryRef(oldName)) {
            throw SyncException("invalid_ref", "الاسم الحالي غير صالح")
        }
        val safeNew = CloudSecurityPolicy.safeFileName(newName)
        if (!CloudSecurityPolicy.isSafeEntryRef(safeNew)) {
            throw SyncException("invalid_ref", "الاسم الجديد غير صالح")
        }
        val browser = fileSystem as? SafBrowserFileSystem
            ?: throw SyncException("unsupported", "المجلد لا يدعم إعادة التسمية")
        browser.renameAt(cleanSub, oldName, safeNew)
    }

    override suspend fun delete(ref: String) = deleteAt(subPath = "", name = ref)

    override suspend fun deleteAt(subPath: String, name: String) {
        val cleanSub = CloudSecurityPolicy.normalizeSubPath(subPath)
        if (!CloudSecurityPolicy.isSafeEntryRef(name)) {
            throw SyncException("invalid_ref", "مسار الملف غير صالح")
        }
        if (fileSystem is SafBrowserFileSystem) {
            fileSystem.deleteAt(cleanSub, name)
        } else {
            if (cleanSub.isNotEmpty()) {
                throw SyncException("unsupported", "المجلد لا يدعم التصفح الفرعي")
            }
            fileSystem.deleteFile(name)
        }
    }

    companion object {
        /**
         * Builds the `ACTION_OPEN_DOCUMENT_TREE` intent for selecting a persistent user folder.
         */
        fun createOpenDocumentTreeIntent(): Intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION,
            )
        }

        /**
         * Persists read/write URI permission granted by the user after `ACTION_OPEN_DOCUMENT_TREE`.
         */
        fun persistTreePermission(context: Context, treeUri: Uri) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        }
    }
}
