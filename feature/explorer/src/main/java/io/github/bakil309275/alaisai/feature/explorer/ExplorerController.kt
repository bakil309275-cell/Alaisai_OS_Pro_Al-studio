package io.github.bakil309275.alaisai.feature.explorer

import io.github.bakil309275.alaisai.core.security.AlaisaiCryptoEngine
import io.github.bakil309275.alaisai.feature.addons.VaultIntegrityReport
import io.github.bakil309275.alaisai.feature.addons.VaultStorageEngine
import io.github.bakil309275.alaisai.feature.addons.VaultUsage
import io.github.bakil309275.alaisai.feature.sync.cloud.CloudSecurityPolicy
import io.github.bakil309275.alaisai.feature.sync.cloud.SafFileSystem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.security.MessageDigest

/**
 * Pure-JVM controller unifying app-private Vault (`filesDir/vault/` + Room v3 index)
 * and Android SAF local device folders (`ACTION_OPEN_DOCUMENT_TREE` + `DocumentFile`).
 *
 * Security:
 * - Enforces [ExplorerPathGuard] before every browse, import, preview, or delete call.
 * - Caps text previews to [ExplorerPathGuard.MAX_PREVIEW_BYTES] to avoid OOM on low-end devices.
 * - Never prints filenames, keys, digests, or file contents to logs.
 */
class ExplorerController(
    private val vaultEngine: VaultStorageEngine,
    private val vaultNamespace: String = DEFAULT_VAULT_NAMESPACE,
    private val safFileSystem: SafFileSystem? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

    suspend fun listEntries(
        source: ExplorerRootKind,
        query: String = "",
        sortField: ExplorerSortField = ExplorerSortField.NAME,
        sortOrder: ExplorerSortOrder = ExplorerSortOrder.ASC,
    ): List<ExplorerEntry> = withContext(ioDispatcher) {
        val raw = when (source) {
            ExplorerRootKind.SYSTEM_VAULT -> {
                vaultEngine.list(vaultNamespace).map { rec ->
                    ExplorerEntry(
                        id = rec.key,
                        name = rec.name,
                        path = rec.name,
                        isDirectory = false,
                        sizeBytes = rec.sizeBytes,
                        mimeType = rec.mimeType,
                        modifiedAtMs = rec.updatedAt,
                        sourceKind = ExplorerRootKind.SYSTEM_VAULT,
                        sha256 = rec.sha256,
                    )
                }
            }
            ExplorerRootKind.SAF_FOLDER -> {
                val fs = safFileSystem ?: throw ExplorerException("saf_unavailable", "لم يتم ربط مجلد على الجهاز بعد")
                fs.listFiles()
                    .filter { ExplorerPathGuard.isSafeRelativePath(it.name) && !ExplorerPathGuard.shouldSkip(it.name) }
                    .map { entry ->
                        ExplorerEntry(
                            id = entry.name,
                            name = entry.name,
                            path = entry.name,
                            isDirectory = false,
                            sizeBytes = entry.sizeBytes,
                            mimeType = entry.contentType,
                            modifiedAtMs = entry.modifiedAtMs,
                            sourceKind = ExplorerRootKind.SAF_FOLDER,
                        )
                    }
            }
            ExplorerRootKind.ADDON_FILES -> emptyList()
        }
        ExplorerFilterSort.filterAndSort(raw, query = query, sortField = sortField, sortOrder = sortOrder)
    }

    suspend fun importIntoVault(
        displayName: String,
        mimeType: String,
        inputStream: InputStream,
        explicitKey: String? = null,
    ): ExplorerEntry = withContext(ioDispatcher) {
        val safeName = ExplorerPathGuard.requireSafeRelativePath(displayName).substringAfterLast('/')
        val key = explicitKey?.also { VaultStorageEngine.validateKey(it) } ?: deriveVaultKey(safeName)
        val rec = vaultEngine.putStream(
            ns = vaultNamespace,
            key = key,
            displayName = safeName,
            mimeType = mimeType,
            inputStream = inputStream,
        )
        ExplorerEntry(
            id = rec.key,
            name = rec.name,
            path = rec.name,
            isDirectory = false,
            sizeBytes = rec.sizeBytes,
            mimeType = rec.mimeType,
            modifiedAtMs = rec.updatedAt,
            sourceKind = ExplorerRootKind.SYSTEM_VAULT,
            sha256 = rec.sha256,
        )
    }

    suspend fun importZipIntoVault(zipInputStream: InputStream): List<ExplorerEntry> = withContext(ioDispatcher) {
        val extracted = SafeZipExtractor.readEntries(zipInputStream)
        val imported = mutableListOf<ExplorerEntry>()
        for (item in extracted) {
            val safeBase = ExplorerPathGuard.baseName(item.path)
            val mime = guessMime(safeBase)
            val entry = importIntoVault(
                displayName = safeBase,
                mimeType = mime,
                inputStream = ByteArrayInputStream(item.bytes),
                explicitKey = deriveVaultKey(item.path),
            )
            imported.add(entry)
        }
        imported
    }

    suspend fun writeToSaf(
        fileName: String,
        bytes: ByteArray,
        mimeType: String = "application/octet-stream",
    ): ExplorerEntry = withContext(ioDispatcher) {
        val fs = safFileSystem ?: throw ExplorerException("saf_unavailable", "لم يتم ربط مجلد على الجهاز بعد")
        val safeName = ExplorerPathGuard.requireSafeRelativePath(fileName)
        if (!CloudSecurityPolicy.isSafeEntryRef(safeName)) {
            throw ExplorerException("invalid_path", "اسم الملف غير صالح للحفظ في مجلد الجهاز")
        }
        fs.writeFile(safeName = safeName, bytes = bytes, contentType = mimeType)
        ExplorerEntry(
            id = safeName,
            name = safeName,
            path = safeName,
            isDirectory = false,
            sizeBytes = bytes.size.toLong(),
            mimeType = mimeType,
            modifiedAtMs = System.currentTimeMillis(),
            sourceKind = ExplorerRootKind.SAF_FOLDER,
        )
    }

    suspend fun preview(entry: ExplorerEntry): ExplorerPreviewContent = withContext(ioDispatcher) {
        ExplorerPathGuard.requireSafeRelativePath(entry.path)
        when {
            entry.mimeType.startsWith("image/") -> {
                ExplorerPreviewContent.ImageMeta(entry.name, entry.mimeType, entry.sizeBytes)
            }
            entry.mimeType.startsWith("audio/") || entry.mimeType.startsWith("video/") -> {
                ExplorerPreviewContent.MediaMeta(entry.name, entry.mimeType, entry.sizeBytes)
            }
            !ExplorerPathGuard.isTextFile(entry.name, entry.mimeType) -> {
                ExplorerPreviewContent.Binary(entry.name, entry.mimeType, entry.sizeBytes)
            }
            entry.sizeBytes > ExplorerPathGuard.MAX_PREVIEW_BYTES -> {
                ExplorerPreviewContent.TooLarge(entry.name, entry.sizeBytes, ExplorerPathGuard.MAX_PREVIEW_BYTES)
            }
            else -> {
                val bytes = readBytes(entry)
                    ?: throw ExplorerException("not_found", "الملف غير موجود")
                val limit = ExplorerPathGuard.MAX_PREVIEW_BYTES.toInt()
                val truncated = bytes.size > limit
                val slice = if (truncated) bytes.copyOf(limit) else bytes
                ExplorerPreviewContent.Text(text = slice.toString(Charsets.UTF_8), truncated = truncated)
            }
        }
    }

    suspend fun deleteEntry(entry: ExplorerEntry): Boolean = withContext(ioDispatcher) {
        ExplorerPathGuard.requireSafeRelativePath(entry.path)
        when (entry.sourceKind) {
            ExplorerRootKind.SYSTEM_VAULT -> vaultEngine.delete(vaultNamespace, entry.id)
            ExplorerRootKind.SAF_FOLDER -> {
                val fs = safFileSystem ?: throw ExplorerException("saf_unavailable", "لم يتم ربط مجلد على الجهاز بعد")
                if (!CloudSecurityPolicy.isSafeEntryRef(entry.id)) {
                    throw ExplorerException("invalid_path", "مسار الملف غير صالح للحذف")
                }
                fs.deleteFile(entry.id)
                true
            }
            ExplorerRootKind.ADDON_FILES -> false
        }
    }

    suspend fun vaultUsage(): VaultUsage = withContext(ioDispatcher) {
        vaultEngine.usage(vaultNamespace)
    }

    suspend fun verifyVaultIntegrity(): VaultIntegrityReport = withContext(ioDispatcher) {
        vaultEngine.verifyIndexIntegrity(vaultNamespace)
    }

    private suspend fun readBytes(entry: ExplorerEntry): ByteArray? = when (entry.sourceKind) {
        ExplorerRootKind.SYSTEM_VAULT -> {
            vaultEngine.openInputStream(vaultNamespace, entry.id)?.use { it.readBytes() }
        }
        ExplorerRootKind.SAF_FOLDER -> {
            val fs = safFileSystem ?: throw ExplorerException("saf_unavailable", "لم يتم ربط مجلد على الجهاز بعد")
            if (!CloudSecurityPolicy.isSafeEntryRef(entry.id)) {
                throw ExplorerException("invalid_path", "مسار الملف غير صالح")
            }
            fs.readFile(entry.id)
        }
        ExplorerRootKind.ADDON_FILES -> null
    }

    private fun guessMime(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "txt", "md", "log" -> "text/plain"
        "json" -> "application/json"
        "js", "mjs" -> "application/javascript"
        "css" -> "text/css"
        "html", "htm" -> "text/html"
        "xml" -> "application/xml"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "mp3" -> "audio/mpeg"
        "mp4" -> "video/mp4"
        else -> "application/octet-stream"
    }

    companion object {
        const val DEFAULT_VAULT_NAMESPACE = "explorer"

        fun deriveVaultKey(pathOrName: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(pathOrName.toByteArray(Charsets.UTF_8))
            return "ex_${AlaisaiCryptoEngine.toHex(digest).take(20)}"
        }
    }
}
