package io.github.bakil309275.alaisai.feature.explorer

import java.util.Locale

enum class ExplorerRootKind(val labelAr: String) {
    SYSTEM_VAULT("خزنة الجهاز (Vault)"),
    SAF_FOLDER("مجلد الهاتف (SAF)"),
    ADDON_FILES("ملفات الإضافة"),
}

enum class ExplorerSortField(val labelAr: String) {
    NAME("الاسم"),
    SIZE("الحجم"),
    MODIFIED("التاريخ"),
    TYPE("النوع"),
}

enum class ExplorerSortOrder {
    ASC,
    DESC,
}

data class ExplorerEntry(
    val id: String,
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val mimeType: String = "application/octet-stream",
    val modifiedAtMs: Long = 0L,
    val sourceKind: ExplorerRootKind = ExplorerRootKind.SYSTEM_VAULT,
    val sha256: String? = null,
    val childCount: Int = 0,
)

data class ExplorerBreadcrumb(
    val label: String,
    val path: String,
)

sealed interface ExplorerPreviewContent {
    data class Text(val text: String, val truncated: Boolean = false) : ExplorerPreviewContent
    data class ImageMeta(val name: String, val mimeType: String, val sizeBytes: Long) : ExplorerPreviewContent
    data class MediaMeta(val name: String, val mimeType: String, val sizeBytes: Long) : ExplorerPreviewContent
    data class Binary(val name: String, val mimeType: String, val sizeBytes: Long) : ExplorerPreviewContent
    data class TooLarge(val name: String, val sizeBytes: Long, val maxPreviewBytes: Long) : ExplorerPreviewContent
}

class ExplorerException(
    val code: String,
    override val message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

/**
 * Pure-JVM path security, normalization, and validation rules matching `src/explorer.js`.
 */
object ExplorerPathGuard {
    const val MAX_DEPTH = 8
    const val MAX_PATH_CHARS = 160
    const val MAX_FILES = 300
    const val MAX_PREVIEW_BYTES = 512L * 1024L
    const val KEEP_FILE = ".gitkeep"

    private val INVALID_CHARS_RE = Regex("[\\\\:*?\"<>|\\u0000-\\u001f]")
    private val ENCODED_TRAVERSAL_RE = Regex("%2e|%2f|%5c|%00", RegexOption.IGNORE_CASE)
    private val DRIVE_PREFIX_RE = Regex("^[A-Za-z]:")
    private val SKIP_RE = Regex(
        "(^|/)(\\.git|node_modules|__MACOSX|\\.DS_Store|Thumbs\\.db|desktop\\.ini)(/|$)",
        RegexOption.IGNORE_CASE,
    )

    private val TEXT_EXT_RE = Regex(
        "\\.(txt|md|json|js|mjs|ts|css|html?|xml|yml|yaml|kt|java|py|sh|csv|log|ini|toml|gradle)$",
        RegexOption.IGNORE_CASE,
    )

    fun isSafeRelativePath(rawPath: String): Boolean {
        if (rawPath.isBlank() || rawPath.length > MAX_PATH_CHARS) return false
        if (rawPath.startsWith('/') || rawPath.startsWith('\\') || rawPath.endsWith('/')) return false
        if ('\\' in rawPath) return false
        if (DRIVE_PREFIX_RE.containsMatchIn(rawPath)) return false
        if (ENCODED_TRAVERSAL_RE.containsMatchIn(rawPath)) return false
        if (INVALID_CHARS_RE.containsMatchIn(rawPath)) return false
        val parts = rawPath.split('/')
        if (parts.size > MAX_DEPTH) return false
        return parts.all { seg ->
            seg.isNotBlank() && seg != "." && seg != ".." && !seg.contains("..")
        }
    }

    fun requireSafeRelativePath(rawPath: String): String {
        val clean = rawPath.trim()
        if (!isSafeRelativePath(clean)) {
            throw ExplorerException(
                code = "invalid_path",
                message = "مسار غير صالح: يُمنع .. و\\ والرموز المحظورة أو أكثر من $MAX_DEPTH مستويات",
            )
        }
        return clean
    }

    fun shouldSkip(path: String): Boolean =
        SKIP_RE.containsMatchIn(path.replace('\\', '/'))

    fun isTextFile(name: String, mimeType: String): Boolean =
        mimeType.startsWith("text/") ||
            mimeType == "application/json" ||
            mimeType == "application/xml" ||
            mimeType == "application/javascript" ||
            TEXT_EXT_RE.containsMatchIn(name)

    fun parentOf(path: String): String {
        val clean = path.trim('/')
        return if ('/' in clean) clean.substringBeforeLast('/') else ""
    }

    fun baseName(path: String): String {
        val clean = path.trim('/')
        return if ('/' in clean) clean.substringAfterLast('/') else clean
    }

    fun breadcrumbs(rootLabel: String, currentDir: String): List<ExplorerBreadcrumb> {
        val list = mutableListOf(ExplorerBreadcrumb(label = rootLabel, path = ""))
        if (currentDir.isBlank()) return list
        val parts = currentDir.trim('/').split('/').filter { it.isNotBlank() }
        var acc = ""
        for (part in parts) {
            acc = if (acc.isEmpty()) part else "$acc/$part"
            list.add(ExplorerBreadcrumb(label = part, path = acc))
        }
        return list
    }

    /**
     * Validates creating a new file or folder against existing paths (`checkNew` in `src/explorer.js`).
     * Returns `null` when valid, or an Arabic error message when rejected.
     */
    fun validateNewPath(
        fullPath: String,
        existingPaths: Collection<String>,
        maxFiles: Int = MAX_FILES,
    ): String? {
        if (!isSafeRelativePath(fullPath)) {
            return "مسار غير صالح: لا يُسمح بـ \\ : * ? \" < > | ولا بـ .. ولا بأكثر من $MAX_DEPTH مستويات"
        }
        val realCount = existingPaths.count { baseName(it) != KEEP_FILE }
        if (realCount >= maxFiles) {
            return "بلغت الحد الأقصى للملفات ($maxFiles)"
        }
        val parts = fullPath.split('/')
        for (i in 1 until parts.size) {
            val prefix = parts.subList(0, i).joinToString("/")
            if (prefix in existingPaths) {
                return "لا يمكن إنشاء مجلد باسم ملف موجود: $prefix"
            }
        }
        if (fullPath in existingPaths) return "الاسم موجود مسبقاً كملف"
        if (existingPaths.any { it.startsWith("$fullPath/") }) return "الاسم موجود مسبقاً كمجلد"
        return null
    }

    fun formatSize(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe < 1024L -> "$safe B"
            safe < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", safe / 1024.0)
            safe < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
        }
    }
}

/**
 * Pure-JVM filtering and sorting helper for explorer entries.
 */
object ExplorerFilterSort {
    fun filterAndSort(
        entries: List<ExplorerEntry>,
        query: String = "",
        sortField: ExplorerSortField = ExplorerSortField.NAME,
        sortOrder: ExplorerSortOrder = ExplorerSortOrder.ASC,
        directoriesFirst: Boolean = true,
    ): List<ExplorerEntry> {
        val q = query.trim().lowercase(Locale.ROOT)
        val filtered = if (q.isEmpty()) {
            entries
        } else {
            entries.filter { entry ->
                entry.name.lowercase(Locale.ROOT).contains(q) ||
                    entry.path.lowercase(Locale.ROOT).contains(q) ||
                    entry.mimeType.lowercase(Locale.ROOT).contains(q)
            }
        }

        val comparator = Comparator<ExplorerEntry> { a, b ->
            if (directoriesFirst && a.isDirectory != b.isDirectory) {
                return@Comparator if (a.isDirectory) -1 else 1
            }
            val cmp = when (sortField) {
                ExplorerSortField.NAME -> a.name.lowercase(Locale.ROOT).compareTo(b.name.lowercase(Locale.ROOT))
                ExplorerSortField.SIZE -> a.sizeBytes.compareTo(b.sizeBytes)
                ExplorerSortField.MODIFIED -> a.modifiedAtMs.compareTo(b.modifiedAtMs)
                ExplorerSortField.TYPE -> a.mimeType.lowercase(Locale.ROOT).compareTo(b.mimeType.lowercase(Locale.ROOT))
                    .let { if (it == 0) a.name.lowercase(Locale.ROOT).compareTo(b.name.lowercase(Locale.ROOT)) else it }
            }
            if (sortOrder == ExplorerSortOrder.ASC) cmp else -cmp
        }
        return filtered.sortedWith(comparator)
    }
}
