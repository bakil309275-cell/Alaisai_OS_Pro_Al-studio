package io.github.bakil309275.alaisai.feature.sync

import io.github.bakil309275.alaisai.core.security.AlaisaiCryptoEngine

/**
 * Single folder or file row displayed inside the GitFlash tree browser.
 */
data class GitFlashChildItem(
    val name: String,
    val fullPath: String,
    val isDirectory: Boolean,
    val sha: String = "",
    val sizeBytes: Long? = null,
    val childCount: Int = 0,
)

/**
 * Pure-JVM helpers for GitFlash tree navigation, safe path filtering, atomic commit entry
 * construction, and RepoAddons Arabic status formatting.
 */
object GitFlashTreeHelper {

    private val TEXT_EXTENSIONS = setOf(
        "txt", "md", "markdown", "json", "js", "mjs", "cjs", "ts", "tsx", "jsx",
        "css", "scss", "html", "htm", "xml", "svg", "yml", "yaml", "toml", "ini",
        "kt", "kts", "java", "py", "sh", "gradle", "properties", "sql", "csv",
        "env", "example", "gitignore", "editorconfig", "log",
    )

    private val TEXT_FILENAMES = setOf(
        "readme", "license", "changelog", "dockerfile", "makefile", ".gitignore",
        ".editorconfig", ".gitattributes",
    )

    /**
     * Normalizes a folder prefix into `""` (root) or `"a/b"` without leading/trailing slashes.
     */
    fun normalizeDir(dir: String): String =
        dir.trim()
            .replace('\\', '/')
            .trim('/')
            .split('/')
            .filter { it.isNotEmpty() && it != "." && it != ".." }
            .joinToString("/")

    /**
     * Returns the immediate parent directory of [currentDir], or `""` when at root.
     */
    fun parentDirectory(currentDir: String): String {
        val clean = normalizeDir(currentDir)
        val idx = clean.lastIndexOf('/')
        return if (idx < 0) "" else clean.substring(0, idx)
    }

    /**
     * Lists direct child folders (with recursive blob counts) and direct child files inside [currentDir].
     */
    fun listChildrenAt(
        blobs: List<GitTreeBlobEntry>,
        currentDir: String,
    ): List<GitFlashChildItem> {
        val dir = normalizeDir(currentDir)
        val prefix = if (dir.isEmpty()) "" else "$dir/"
        val folderCounts = LinkedHashMap<String, Int>()
        val files = ArrayList<GitFlashChildItem>()

        for (blob in blobs) {
            if (prefix.isNotEmpty() && !blob.path.startsWith(prefix)) continue
            val remainder = blob.path.removePrefix(prefix)
            if (remainder.isEmpty()) continue
            val slashIdx = remainder.indexOf('/')
            if (slashIdx >= 0) {
                val folderName = remainder.substring(0, slashIdx)
                if (folderName.isEmpty()) continue
                folderCounts[folderName] = (folderCounts[folderName] ?: 0) + 1
            } else {
                files.add(
                    GitFlashChildItem(
                        name = remainder,
                        fullPath = blob.path,
                        isDirectory = false,
                        sha = blob.sha,
                        sizeBytes = blob.sizeBytes,
                    ),
                )
            }
        }

        val folders = folderCounts.entries
            .sortedBy { it.key.lowercase() }
            .map { (name, count) ->
                GitFlashChildItem(
                    name = name,
                    fullPath = if (prefix.isEmpty()) name else "$prefix$name",
                    isDirectory = true,
                    childCount = count,
                )
            }

        val sortedFiles = files.sortedBy { it.name.lowercase() }
        return folders + sortedFiles
    }

    /**
     * Returns all blob paths located inside [folderPath] (or all blobs when [folderPath] is blank).
     */
    fun descendantPathsUnder(
        blobs: List<GitTreeBlobEntry>,
        folderPath: String,
    ): Set<String> {
        val dir = normalizeDir(folderPath)
        if (dir.isEmpty()) return blobs.map { it.path }.toSet()
        val prefix = "$dir/"
        return blobs.asSequence()
            .map { it.path }
            .filter { it.startsWith(prefix) }
            .toSet()
    }

    /**
     * Toggles selection for an entire folder: selects all descendants if not all are selected,
     * otherwise deselects all descendants.
     */
    fun toggleFolderSelection(
        currentSelected: Set<String>,
        blobs: List<GitTreeBlobEntry>,
        folderPath: String,
    ): Set<String> {
        val descendants = descendantPathsUnder(blobs, folderPath)
        if (descendants.isEmpty()) return currentSelected
        return if (descendants.all { it in currentSelected }) {
            currentSelected - descendants
        } else {
            currentSelected + descendants
        }
    }

    /**
     * Builds breadcrumb segments as `(label, fullDirPath)` starting from root (`""`).
     */
    fun breadcrumbs(currentDir: String): List<Pair<String, String>> {
        val clean = normalizeDir(currentDir)
        val out = mutableListOf("الجذر" to "")
        if (clean.isEmpty()) return out
        var acc = ""
        for (segment in clean.split('/')) {
            acc = if (acc.isEmpty()) segment else "$acc/$segment"
            out.add(segment to acc)
        }
        return out
    }

    /**
     * Checks whether a remote repository path is safe and likely UTF-8 editable text.
     */
    fun isEditableTextPath(path: String): Boolean {
        val name = path.substringAfterLast('/').lowercase()
        if (name in TEXT_FILENAMES) return true
        val ext = name.substringAfterLast('.', "")
        return ext in TEXT_EXTENSIONS
    }

    /**
     * Builds a validated single-file upsert commit entry enforcing [GitFlashEngine.MAX_VIEW_BYTES].
     */
    fun buildSingleTextUpsertCommit(
        engine: GitFlashEngine,
        path: String,
        textContent: String,
    ): GitFlashCommitEntry {
        val clean = path.trim()
        require(engine.isValidRepoPath(clean)) { "مسار الملف غير صالح: $clean" }
        val bytes = textContent.toByteArray(Charsets.UTF_8)
        require(bytes.size <= GitFlashEngine.MAX_VIEW_BYTES) {
            "حجم الملف يتجاوز حد التعديل المباشر (1 م.ب)"
        }
        return GitFlashCommitEntry(
            path = clean,
            base64Content = AlaisaiCryptoEngine.encodeBase64(bytes),
        )
    }

    /**
     * Builds a validated single-file atomic delete entry (`sha = null`).
     */
    fun buildDeleteCommit(
        engine: GitFlashEngine,
        path: String,
    ): GitFlashCommitEntry {
        val clean = path.trim()
        require(engine.isValidRepoPath(clean)) { "مسار الملف غير صالح: $clean" }
        return GitFlashCommitEntry(path = clean, sha = null)
    }

    /**
     * Builds an atomic rename/move pair reusing the existing Git blob SHA without re-uploading bytes.
     */
    fun buildRenameCommit(
        engine: GitFlashEngine,
        oldPath: String,
        newPath: String,
        existingSha: String,
    ): List<GitFlashCommitEntry> {
        val cleanOld = oldPath.trim()
        val cleanNew = newPath.trim()
        val cleanSha = existingSha.trim()
        require(engine.isValidRepoPath(cleanOld)) { "المسار القديم غير صالح" }
        require(engine.isValidRepoPath(cleanNew)) { "المسار الجديد غير صالح" }
        require(cleanOld != cleanNew) { "المسار الجديد مطابق للمسار الحالي" }
        require(cleanSha.isNotEmpty()) { "معرّف SHA مفقود" }
        return listOf(
            GitFlashCommitEntry(path = cleanNew, sha = cleanSha),
            GitFlashCommitEntry(path = cleanOld, sha = null),
        )
    }

    /**
     * Filters blobs matching a case-insensitive path substring (capped for responsive mobile rendering).
     */
    fun searchBlobs(
        blobs: List<GitTreeBlobEntry>,
        query: String,
        limit: Int = 100,
    ): List<GitTreeBlobEntry> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        return blobs
            .filter { it.path.contains(q, ignoreCase = true) }
            .sortedBy { it.path.lowercase() }
            .take(limit)
    }

    /**
     * Human-readable Arabic label for each [RepoAddonSyncState].
     */
    fun syncStateLabelAr(state: RepoAddonSyncState): String = when (state) {
        RepoAddonSyncState.NEW -> "جديدة في المستودع"
        RepoAddonSyncState.UPDATE -> "تحديث متاح"
        RepoAddonSyncState.LOCAL_NEWER -> "النسخة المحلية أحدث"
        RepoAddonSyncState.CONFLICT -> "تعارض — راجع يدوياً"
        RepoAddonSyncState.CURRENT -> "مطابقة"
        RepoAddonSyncState.GONE -> "حُذفت من المستودع"
    }

    /**
     * Formats byte sizes compactly for mobile tree/backup rows.
     */
    fun formatSize(bytes: Long?): String {
        val safe = (bytes ?: 0L).coerceAtLeast(0L)
        return when {
            safe < 1024L -> "$safe B"
            safe < 1024L * 1024L -> "${safe / 1024L} KB"
            else -> String.format("%.1f MB", safe / (1024.0 * 1024.0))
        }
    }
}
