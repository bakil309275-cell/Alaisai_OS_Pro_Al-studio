package io.github.bakil309275.alaisai.ui

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns

/**
 * Local file picked via Android SAF (`OpenMultipleDocuments` or recursive `OpenDocumentTree`).
 */
data class GitFlashPickedFile(
    val relativePath: String,
    val bytes: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is GitFlashPickedFile) return false
        return relativePath == other.relativePath && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int = 31 * relativePath.hashCode() + bytes.contentHashCode()
}

/**
 * Shared SAF file & recursive folder reader for both GitHub and Alaisai Cloud panels inside [GitFlashWindow].
 */
object GitFlashDocumentHelper {
    private const val MAX_FILE_COUNT = 2_000
    private const val MAX_SINGLE_FILE_BYTES = 25 * 1024 * 1024

    fun readMultipleDocuments(
        context: Context,
        uris: List<Uri>,
    ): List<GitFlashPickedFile> {
        val out = ArrayList<GitFlashPickedFile>(uris.size)
        val resolver = context.contentResolver
        for (uri in uris.take(MAX_FILE_COUNT)) {
            val name = queryDisplayName(context, uri)
                ?.takeIf { it.isNotBlank() }
                ?: uri.lastPathSegment.orEmpty().substringAfterLast('/').ifBlank { "file" }
            val clean = sanitizeRelativePath(name) ?: continue
            val bytes = runCatching {
                resolver.openInputStream(uri)?.use { stream ->
                    val data = stream.readBytes()
                    if (data.size <= MAX_SINGLE_FILE_BYTES) data else null
                }
            }.getOrNull() ?: continue
            out.add(GitFlashPickedFile(relativePath = clean, bytes = bytes))
        }
        return out
    }

    fun readDocumentTree(
        context: Context,
        treeUri: Uri,
        stripRoot: Boolean,
    ): List<GitFlashPickedFile> {
        val out = ArrayList<GitFlashPickedFile>()
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootName = if (stripRoot) "" else {
            val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
            queryDisplayName(context, rootDocUri).orEmpty()
        }
        walkDirectory(
            context = context,
            treeUri = treeUri,
            parentDocId = rootDocId,
            prefix = rootName,
            out = out,
        )
        return out
    }

    private fun walkDirectory(
        context: Context,
        treeUri: Uri,
        parentDocId: String,
        prefix: String,
        out: MutableList<GitFlashPickedFile>,
    ) {
        if (out.size >= MAX_FILE_COUNT) return
        val resolver = context.contentResolver
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
        )
        runCatching {
            resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                while (cursor.moveToNext() && out.size < MAX_FILE_COUNT) {
                    val docId = cursor.getString(idIdx) ?: continue
                    val name = cursor.getString(nameIdx)?.trim().orEmpty()
                    if (name.isEmpty() || name == ".git" || name == "node_modules") continue
                    val mime = cursor.getString(mimeIdx).orEmpty()
                    val relPath = if (prefix.isEmpty()) name else "$prefix/$name"
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        walkDirectory(context, treeUri, docId, relPath, out)
                    } else {
                        val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                        if (size > MAX_SINGLE_FILE_BYTES) continue
                        val clean = sanitizeRelativePath(relPath) ?: continue
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        val bytes = runCatching {
                            resolver.openInputStream(docUri)?.use { stream ->
                                val data = stream.readBytes()
                                if (data.size <= MAX_SINGLE_FILE_BYTES) data else null
                            }
                        }.getOrNull() ?: continue
                        out.add(GitFlashPickedFile(relativePath = clean, bytes = bytes))
                    }
                }
            }
        }
    }

    fun applyRootPrefix(rootPath: String, relativePath: String): String {
        val cleanRoot = rootPath.trim().replace('\\', '/').trim('/')
        val cleanRel = relativePath.trim().replace('\\', '/').trim('/')
        return if (cleanRoot.isEmpty()) cleanRel else "$cleanRoot/$cleanRel"
    }

    fun sanitizeRelativePath(raw: String): String? {
        val normalized = raw.trim().replace('\\', '/').trim('/')
        if (normalized.isEmpty() || normalized.contains("//")) return null
        val parts = normalized.split('/')
        if (parts.any { it.isEmpty() || it == "." || it == ".." || it == ".git" }) return null
        return normalized
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}
