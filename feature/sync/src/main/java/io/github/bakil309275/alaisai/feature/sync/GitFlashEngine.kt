package io.github.bakil309275.alaisai.feature.sync

import io.github.bakil309275.alaisai.core.security.AlaisaiCryptoEngine
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

/**
 * Target repository connection details for GitFlash (non-secret; token stored via Keystore/Tink).
 */
data class GitFlashRepoRef(
    val owner: String,
    val repo: String,
    val branch: String = "main",
)

data class GitTreeBlobEntry(
    val path: String,
    val sha: String,
    val sizeBytes: Long? = null,
)

data class GitTreeSnapshot(
    val blobs: List<GitTreeBlobEntry>,
    val truncated: Boolean,
)

data class GitFlashLocalFile(
    val relativePath: String,
    val bytes: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is GitFlashLocalFile) return false
        return relativePath == other.relativePath && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int = 31 * relativePath.hashCode() + bytes.contentHashCode()
}

/**
 * Commit entry: supply [base64Content] to upload a new blob, or [sha] to reuse/move an existing blob,
 * or `sha = null` (with `base64Content = null`) to delete the path atomically.
 */
data class GitFlashCommitEntry(
    val path: String,
    val sha: String? = null,
    val base64Content: String? = null,
)

data class GitFlashComparison(
    val newFiles: List<GitFlashLocalFile>,
    val changedFiles: List<GitFlashLocalFile>,
    val sameFiles: List<GitFlashLocalFile>,
    val extraRemoteFiles: List<GitTreeBlobEntry>,
)

data class GitFlashCommitResult(
    val committed: Boolean,
    val commitSha: String? = null,
    val skippedGithubPaths: List<String> = emptyList(),
)

sealed interface GitFlashBlobPreview {
    data class Text(val content: String, val sizeBytes: Int) : GitFlashBlobPreview
    data class BinaryOrTooLarge(val sizeBytes: Int) : GitFlashBlobPreview
}

/**
 * Atomic single-commit GitHub repository manager matching `src/gitflash.js` (baseline 2.30.0).
 *
 * Strictly enforces:
 * - Git Data API atomic commits (`blobs` -> `trees` -> `commits` -> `refs`)
 * - **`force = false`** on every branch ref update (zero force-push)
 * - Strict path validation blocking `.git`, `..`, `.`, `\`, leading/trailing `/`, and control chars
 * - 1 MB UTF-8 text preview cap
 * - Automatic retry (up to 3 attempts) on HTTP 422 branch race conflicts
 */
class GitFlashEngine(
    private val transport: GitHubHttpTransport,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = false
    },
) {

    @Serializable
    private data class RefResponse(
        @SerialName("object") val obj: RefObject,
    )

    @Serializable
    private data class RefObject(val sha: String)

    @Serializable
    private data class CommitResponse(
        val sha: String = "",
        val tree: RefObject,
    )

    @Serializable
    private data class TreeNodeDto(
        val path: String,
        val type: String,
        val sha: String = "",
        val size: Long? = null,
    )

    @Serializable
    private data class TreeResponse(
        val sha: String = "",
        val tree: List<TreeNodeDto> = emptyList(),
        val truncated: Boolean = false,
    )

    @Serializable
    private data class BlobCreateRequest(
        val content: String,
        val encoding: String = "base64",
    )

    @Serializable
    private data class BlobContentResponse(
        val sha: String = "",
        val content: String = "",
    )

    private data class BranchHead(
        val commitSha: String,
        val treeSha: String,
    )

    fun validateRepoConnection(ref: GitFlashRepoRef, token: String): String? {
        if (!REPO_OWNER_RE.matches(ref.owner) ||
            !REPO_OWNER_RE.matches(ref.repo) ||
            !BRANCH_RE.matches(ref.branch) ||
            !TOKEN_RE.matches(token)
        ) {
            return "تحقق من اسم المالك والمستودع والفرع والرمز"
        }
        return null
    }

    /**
     * Exact parity with `okPath(p)` in `src/gitflash.js`.
     */
    fun isValidRepoPath(path: String): Boolean {
        if (path.isEmpty() || path.length >= MAX_PATH_CHARS) return false
        if (path.startsWith('/') || path.endsWith('/') || "//" in path || '\\' in path) return false
        if (CTRL_CH_RE.containsMatchIn(path)) return false
        return path.split('/').none { seg -> seg == "." || seg == ".." || seg == ".git" }
    }

    /**
     * Loads the recursive blob tree for [ref] (empty list if repo/branch has no commits yet).
     */
    suspend fun loadTree(ref: GitFlashRepoRef, token: String): GitTreeSnapshot {
        val base = GitHubApiSupport.repoBasePath(ref.owner, ref.repo)
        val head = fetchHead(base, ref.branch, token) ?: return GitTreeSnapshot(emptyList(), false)
        val res = GitHubApiSupport.callGitHub(
            transport = transport,
            token = token,
            path = "$base/git/trees/${GitHubApiSupport.encodeSegment(head.treeSha)}?recursive=1",
        )
        if (!res.isSuccessful) {
            throw SyncException("http", "GitHub أعاد الخطأ ${res.statusCode}", res.statusCode)
        }
        val parsed = json.decodeFromString(TreeResponse.serializer(), res.body)
        val blobs = parsed.tree
            .filter { it.type == "blob" && it.sha.isNotEmpty() }
            .map { GitTreeBlobEntry(path = it.path, sha = it.sha, sizeBytes = it.size) }
        return GitTreeSnapshot(blobs = blobs, truncated = parsed.truncated)
    }

    /**
     * Compares local files against the remote blob tree using exact Git blob SHA-1 digests.
     */
    fun compare(
        localFiles: List<GitFlashLocalFile>,
        remoteTree: List<GitTreeBlobEntry>,
        rootPrefix: String = "",
    ): GitFlashComparison {
        val cleanRoot = rootPrefix.trim().trim('/')
        if (cleanRoot.isNotEmpty() && !isValidRepoPath(cleanRoot)) {
            throw SyncException("path", "مسار الجذر غير صالح")
        }
        val prefix = if (cleanRoot.isEmpty()) "" else "$cleanRoot/"
        val have = remoteTree.associateBy { it.path }
        val seen = HashSet<String>(localFiles.size)
        val newFiles = mutableListOf<GitFlashLocalFile>()
        val changedFiles = mutableListOf<GitFlashLocalFile>()
        val sameFiles = mutableListOf<GitFlashLocalFile>()

        for (file in localFiles) {
            if (!isValidRepoPath(file.relativePath)) {
                throw SyncException("path", "مسار غير صالح: ${file.relativePath}")
            }
            val fullPath = prefix + file.relativePath
            seen.add(fullPath)
            val remote = have[fullPath]
            when {
                remote == null -> newFiles.add(file.copy(relativePath = fullPath))
                remote.sizeBytes != null && remote.sizeBytes != file.bytes.size.toLong() -> {
                    changedFiles.add(file.copy(relativePath = fullPath))
                }
                file.bytes.size > MAX_HASH_BYTES -> {
                    changedFiles.add(file.copy(relativePath = fullPath))
                }
                GitHubApiSupport.computeGitBlobSha1(file.bytes) == remote.sha -> {
                    sameFiles.add(file.copy(relativePath = fullPath))
                }
                else -> changedFiles.add(file.copy(relativePath = fullPath))
            }
        }

        val extra = remoteTree.filter { entry ->
            (prefix.isEmpty() || entry.path.startsWith(prefix)) && entry.path !in seen
        }
        return GitFlashComparison(
            newFiles = newFiles,
            changedFiles = changedFiles,
            sameFiles = sameFiles,
            extraRemoteFiles = extra,
        )
    }

    /**
     * Commits all [entries] in one atomic Git commit with `force = false`.
     * Returns `committed = false` if the resulting tree SHA matches the current branch tree.
     */
    suspend fun commitAtomic(
        ref: GitFlashRepoRef,
        token: String,
        entries: List<GitFlashCommitEntry>,
        message: String,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): GitFlashCommitResult {
        if (entries.isEmpty()) return GitFlashCommitResult(committed = false)
        for (entry in entries) {
            if (!isValidRepoPath(entry.path)) {
                throw SyncException("path", "مسار غير صالح: ${entry.path}")
            }
        }

        val base = GitHubApiSupport.repoBasePath(ref.owner, ref.repo)
        val resolvedEntries = ArrayList<GitFlashCommitEntry>(entries.size)
        val totalUploads = entries.count { it.base64Content != null }
        var uploaded = 0

        for (entry in entries) {
            if (entry.base64Content != null) {
                val blobRes = GitHubApiSupport.callGitHub(
                    transport = transport,
                    token = token,
                    path = "$base/git/blobs",
                    method = "POST",
                    body = json.encodeToString(BlobCreateRequest(content = entry.base64Content, encoding = "base64")),
                )
                if (!blobRes.isSuccessful) {
                    throw SyncException("http", "GitHub أعاد الخطأ ${blobRes.statusCode}", blobRes.statusCode)
                }
                val blobSha = json.decodeFromString(BlobContentResponse.serializer(), blobRes.body).sha
                resolvedEntries.add(GitFlashCommitEntry(path = entry.path, sha = blobSha))
                onProgress(++uploaded, totalUploads)
            } else {
                resolvedEntries.add(entry)
            }
        }

        var workingEntries: List<GitFlashCommitEntry> = resolvedEntries
        var skippedGithub = emptyList<String>()

        for (attempt in 0 until MAX_COMMIT_ATTEMPTS) {
            val head = fetchHead(base, ref.branch, token)
            val treeBody = buildTreeRequestJson(baseTreeSha = head?.treeSha, entries = workingEntries)
            var treeRes = GitHubApiSupport.callGitHub(
                transport = transport,
                token = token,
                path = "$base/git/trees",
                method = "POST",
                body = treeBody,
            )

            // Match gitflash.js behavior: if token lacks `workflow` scope, GitHub rejects `.github/` with 404.
            if (treeRes.statusCode == 404 && workingEntries.any { it.path.startsWith(".github/") }) {
                skippedGithub = workingEntries.filter { it.path.startsWith(".github/") }.map { it.path }
                val filtered = workingEntries.filterNot { it.path.startsWith(".github/") }
                if (filtered.isEmpty()) {
                    throw SyncException("workflow_scope", "كل الملفات داخل .github ولا تُرفع بهذا الرمز", 404)
                }
                workingEntries = filtered
                treeRes = GitHubApiSupport.callGitHub(
                    transport = transport,
                    token = token,
                    path = "$base/git/trees",
                    method = "POST",
                    body = buildTreeRequestJson(baseTreeSha = head?.treeSha, entries = workingEntries),
                )
            }

            if (!treeRes.isSuccessful) {
                throw SyncException("http", "GitHub أعاد الخطأ ${treeRes.statusCode}", treeRes.statusCode)
            }
            val newTreeSha = json.decodeFromString(TreeResponse.serializer(), treeRes.body).sha
            if (head != null && newTreeSha == head.treeSha) {
                return GitFlashCommitResult(committed = false, skippedGithubPaths = skippedGithub)
            }

            val commitBody = buildJsonObject {
                put("message", JsonPrimitive(message))
                put("tree", JsonPrimitive(newTreeSha))
                put("parents", buildJsonArray { if (head != null) add(JsonPrimitive(head.commitSha)) })
            }.toString()
            val commitRes = GitHubApiSupport.callGitHub(
                transport = transport,
                token = token,
                path = "$base/git/commits",
                method = "POST",
                body = commitBody,
            )
            if (!commitRes.isSuccessful) {
                throw SyncException("http", "GitHub أعاد الخطأ ${commitRes.statusCode}", commitRes.statusCode)
            }
            val newCommitSha = json.decodeFromString(CommitResponse.serializer(), commitRes.body).sha

            val refRes = if (head != null) {
                val patchBody = buildJsonObject {
                    put("sha", JsonPrimitive(newCommitSha))
                    put("force", JsonPrimitive(false))
                }.toString()
                GitHubApiSupport.callGitHub(
                    transport = transport,
                    token = token,
                    path = "$base/git/refs/heads/${GitHubApiSupport.encodePath(ref.branch)}",
                    method = "PATCH",
                    body = patchBody,
                )
            } else {
                val createBody = buildJsonObject {
                    put("ref", JsonPrimitive("refs/heads/${ref.branch}"))
                    put("sha", JsonPrimitive(newCommitSha))
                }.toString()
                GitHubApiSupport.callGitHub(
                    transport = transport,
                    token = token,
                    path = "$base/git/refs",
                    method = "POST",
                    body = createBody,
                )
            }

            if (refRes.isSuccessful) {
                return GitFlashCommitResult(
                    committed = true,
                    commitSha = newCommitSha,
                    skippedGithubPaths = skippedGithub,
                )
            }
            if (refRes.statusCode != 422 || attempt == MAX_COMMIT_ATTEMPTS - 1) {
                throw SyncException("http", "GitHub أعاد الخطأ ${refRes.statusCode}", refRes.statusCode)
            }
        }
        return GitFlashCommitResult(committed = false, skippedGithubPaths = skippedGithub)
    }

    /**
     * Fetches a blob and enforces the 1 MB UTF-8 preview cap (`MAX_VIEW_BYTES`).
     */
    suspend fun readBlobForPreview(
        ref: GitFlashRepoRef,
        token: String,
        blobSha: String,
        maxViewBytes: Int = MAX_VIEW_BYTES,
    ): GitFlashBlobPreview {
        val base = GitHubApiSupport.repoBasePath(ref.owner, ref.repo)
        val res = GitHubApiSupport.callGitHub(
            transport = transport,
            token = token,
            path = "$base/git/blobs/${GitHubApiSupport.encodeSegment(blobSha)}",
        )
        if (!res.isSuccessful) {
            throw SyncException("http", "GitHub أعاد الخطأ ${res.statusCode}", res.statusCode)
        }
        val b64 = json.decodeFromString(BlobContentResponse.serializer(), res.body)
            .content
            .replace(WHITESPACE_RE, "")
        val bytes = AlaisaiCryptoEngine.decodeBase64(b64)
        if (bytes.size > maxViewBytes) {
            return GitFlashBlobPreview.BinaryOrTooLarge(bytes.size)
        }
        val utf8 = runCatching {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        }.getOrNull()
        return if (utf8 != null) {
            GitFlashBlobPreview.Text(utf8, bytes.size)
        } else {
            GitFlashBlobPreview.BinaryOrTooLarge(bytes.size)
        }
    }

    private suspend fun fetchHead(base: String, branch: String, token: String): BranchHead? {
        val refRes = GitHubApiSupport.callGitHub(
            transport = transport,
            token = token,
            path = "$base/git/ref/heads/${GitHubApiSupport.encodePath(branch)}",
        )
        if (refRes.statusCode == 404 || refRes.statusCode == 409) return null
        if (!refRes.isSuccessful) {
            throw SyncException("http", "GitHub أعاد الخطأ ${refRes.statusCode}", refRes.statusCode)
        }
        val commitSha = json.decodeFromString(RefResponse.serializer(), refRes.body).obj.sha
        val commitRes = GitHubApiSupport.callGitHub(
            transport = transport,
            token = token,
            path = "$base/git/commits/${GitHubApiSupport.encodeSegment(commitSha)}",
        )
        if (!commitRes.isSuccessful) {
            throw SyncException("http", "GitHub أعاد الخطأ ${commitRes.statusCode}", commitRes.statusCode)
        }
        val treeSha = json.decodeFromString(CommitResponse.serializer(), commitRes.body).tree.sha
        return BranchHead(commitSha = commitSha, treeSha = treeSha)
    }

    private fun buildTreeRequestJson(
        baseTreeSha: String?,
        entries: List<GitFlashCommitEntry>,
    ): String = buildJsonObject {
        if (baseTreeSha != null) put("base_tree", JsonPrimitive(baseTreeSha))
        put(
            "tree",
            buildJsonArray {
                for (entry in entries) {
                    add(
                        buildJsonObject {
                            put("path", JsonPrimitive(entry.path))
                            put("mode", JsonPrimitive("100644"))
                            put("type", JsonPrimitive("blob"))
                            put("sha", entry.sha?.let { JsonPrimitive(it) } ?: JsonNull)
                        },
                    )
                }
            },
        )
    }.toString()

    companion object {
        const val MAX_VIEW_BYTES = 1024 * 1024
        const val MAX_HASH_BYTES = 80 * 1024 * 1024
        private const val MAX_PATH_CHARS = 250
        private const val MAX_COMMIT_ATTEMPTS = 3

        private val REPO_OWNER_RE = Regex("^[\\w.-]{1,100}$")
        private val BRANCH_RE = Regex("^[\\w./-]{1,100}$")
        private val TOKEN_RE = Regex("^[\\w-]{20,255}$")
        private val CTRL_CH_RE = Regex("[\\u0000-\\u001f]")
        private val WHITESPACE_RE = Regex("\\s+")
    }
}
