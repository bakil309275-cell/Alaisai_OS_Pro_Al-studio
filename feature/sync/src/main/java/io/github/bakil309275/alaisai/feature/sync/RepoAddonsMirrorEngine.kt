package io.github.bakil309275.alaisai.feature.sync

import io.github.bakil309275.alaisai.core.security.AlaisaiCryptoEngine

/**
 * Synchronization state per add-on folder under `addons/<name>/` matching `src/repo-addons.js`.
 */
enum class RepoAddonSyncState {
    NEW,
    UPDATE,
    LOCAL_NEWER,
    CONFLICT,
    CURRENT,
    GONE,
}

data class MirrorAddonFile(
    val name: String,
    val content: String,
    val isBinary: Boolean,
) {
    fun toBytes(): ByteArray =
        if (isBinary) AlaisaiCryptoEngine.decodeBase64(content) else content.toByteArray(Charsets.UTF_8)

    fun toBase64(): String =
        if (isBinary) content else AlaisaiCryptoEngine.encodeBase64(content.toByteArray(Charsets.UTF_8))
}

data class MirrorLocalAddon(
    val name: String,
    val source: String,
    val files: List<MirrorAddonFile>,
)

data class RepoAddonScanItem(
    val name: String,
    val state: RepoAddonSyncState,
    val remoteFiles: Map<String, GitTreeBlobEntry>,
    val remoteShaMap: Map<String, String>,
)

data class RepoAddonMirrorResult(
    val skipped: Boolean,
    val wroteCount: Int,
    val removedCount: Int,
    val warnings: List<String>,
    val updatedTrackedShas: Map<String, Map<String, String>>,
    val committed: Boolean = false,
)

/**
 * Bidirectional unencrypted `addons/<name>/` mirror engine matching `src/repo-addons.js`.
 *
 * Security hardening over web baseline:
 * - Requires explicit [GitHubSyncConfig.plainTextAddonsRiskAcknowledged] opt-in BEFORE
 *   publishing unencrypted add-on source code to GitHub.
 * - Rejects `#` inside published add-on folder names.
 * - Enforces strict deletion whitelist ([isDeletableRemotePath]).
 * - Never overwrites add-ons modified remotely on GitHub and never re-uploads remote-deleted add-ons.
 * - Commits all changes atomically with `force = false` via [GitFlashEngine].
 */
class RepoAddonsMirrorEngine(
    private val gitFlash: GitFlashEngine,
) {

    fun publishNameError(name: String): String? =
        if ('#' in name) {
            "لم تُنشر الإضافة «$name»: لا يُسمح بالرمز # في اسم مجلد الإضافة عند المزامنة."
        } else {
            null
        }

    /**
     * Exact parity with `RepoAddons.deletable(path)` whitelist.
     */
    fun isDeletableRemotePath(path: String): Boolean {
        val pkgMatch = CATALOG_PKG_RE.matches(path)
        if (pkgMatch) return true
        val match = DELETABLE_SRC_RE.matchEntire(path) ?: return false
        val name = match.groupValues[2]
        val relFile = match.groupValues[3]
        return isValidAddonName(name) && isValidAddonFilePath(relFile)
    }

    /**
     * Scans remote `addons/<name>/` blobs and classifies each add-on relative to local & tracked SHAs.
     */
    fun classifyRemoteAddons(
        remoteTree: List<GitTreeBlobEntry>,
        localAddons: List<MirrorLocalAddon>,
        trackedShas: Map<String, Map<String, String>>,
    ): List<RepoAddonScanItem> {
        val remoteByAddon = extractAddonsTree(remoteTree)
        val localByName = localAddons.associateBy { it.name }
        val items = mutableListOf<RepoAddonScanItem>()

        for (name in remoteByAddon.keys.sorted()) {
            val files = remoteByAddon.getValue(name)
            if (!files.containsKey("manifest.json")) continue
            val remoteMap = files.mapValues { it.value.sha }
            val local = localByName[name]
            val tracked = trackedShas[name]

            val state = if (local == null) {
                RepoAddonSyncState.NEW
            } else {
                val localMap = computeLocalShaMap(local)
                when {
                    localMap == remoteMap -> RepoAddonSyncState.CURRENT
                    tracked != null && tracked == remoteMap -> RepoAddonSyncState.LOCAL_NEWER
                    tracked != null && tracked == localMap -> RepoAddonSyncState.UPDATE
                    else -> RepoAddonSyncState.CONFLICT
                }
            }
            items.add(
                RepoAddonScanItem(
                    name = name,
                    state = state,
                    remoteFiles = files,
                    remoteShaMap = remoteMap,
                ),
            )
        }

        for (local in localAddons) {
            if (local.source != "catalog" &&
                trackedShas.containsKey(local.name) &&
                !remoteByAddon.containsKey(local.name)
            ) {
                items.add(
                    RepoAddonScanItem(
                        name = local.name,
                        state = RepoAddonSyncState.GONE,
                        remoteFiles = emptyMap(),
                        remoteShaMap = emptyMap(),
                    ),
                )
            }
        }
        return items
    }

    /**
     * Mirrors local non-catalog add-ons into `addons/<name>/` inside a single atomic commit.
     * Refuses execution unless both [GitHubSyncConfig.mirrorAddons] AND
     * [GitHubSyncConfig.plainTextAddonsRiskAcknowledged] are `true`.
     */
    suspend fun mirrorToRemote(
        config: GitHubSyncConfig,
        token: String,
        localAddons: List<MirrorLocalAddon>,
    ): RepoAddonMirrorResult {
        if (!config.mirrorAddons) {
            return RepoAddonMirrorResult(
                skipped = true,
                wroteCount = 0,
                removedCount = 0,
                warnings = emptyList(),
                updatedTrackedShas = config.addonShas,
            )
        }
        if (!config.plainTextAddonsRiskAcknowledged) {
            throw SyncException(
                code = "mirror_warning_not_acknowledged",
                message = "يجب تأكيد التحذير الأمني قبل نشر ملفات الإضافات كنص عادي غير مشفّر",
            )
        }

        val repoRef = GitFlashRepoRef(config.owner, config.repo, config.branch)
        val snapshot = gitFlash.loadTree(repoRef, token)
        val remoteByAddon = extractAddonsTree(snapshot.blobs)
        val tracked = config.addonShas.mapValues { it.value.toMap() }.toMutableMap()
        val localByName = localAddons.associateBy { it.name }

        val puts = mutableListOf<GitFlashCommitEntry>()
        val dels = mutableListOf<GitFlashCommitEntry>()
        val warnings = mutableListOf<String>()
        val pendingTrackedUpdates = mutableListOf<() -> Unit>()

        for (addon in localAddons) {
            if (addon.source == "catalog") continue
            val nameErr = publishNameError(addon.name)
            if (nameErr != null) {
                warnings.add(nameErr)
                continue
            }
            if (!isValidAddonName(addon.name)) {
                warnings.add("تم تخطي إضافة ذات اسم غير صالح: ${addon.name}")
                continue
            }
            val remoteFiles = remoteByAddon[addon.name].orEmpty()
            val remoteMap = remoteFiles.mapValues { it.value.sha }
            val localMap = computeLocalShaMap(addon)
            val prevTracked = tracked[addon.name]

            if (localMap == remoteMap) {
                tracked[addon.name] = remoteMap
                continue
            }
            // Deleted remotely after being tracked: never re-upload automatically.
            if (prevTracked != null && remoteMap.isEmpty()) continue
            // Modified remotely on GitHub: never overwrite automatically.
            if (prevTracked != null && prevTracked != remoteMap) continue

            for (file in addon.files) {
                if (!isValidAddonFilePath(file.name)) {
                    throw SyncException("path", "مسار ملف إضافة غير صالح: ${file.name}")
                }
                if (localMap[file.name] != remoteFiles[file.name]?.sha) {
                    puts.add(
                        GitFlashCommitEntry(
                            path = "$ADDONS_DIR/${addon.name}/${file.name}",
                            base64Content = file.toBase64(),
                        ),
                    )
                }
            }
            for ((relName, blob) in remoteFiles) {
                if (relName !in localMap) {
                    dels.add(GitFlashCommitEntry(path = blob.path, sha = null))
                }
            }
            pendingTrackedUpdates.add { tracked[addon.name] = localMap }
        }

        // Remove remote copies for add-ons deleted locally (only when remote still matches last tracked SHA).
        for ((name, prevTracked) in config.addonShas) {
            if (localByName.containsKey(name)) continue
            val remoteFiles = remoteByAddon[name]
            if (remoteFiles != null && remoteFiles.mapValues { it.value.sha } == prevTracked) {
                for (blob in remoteFiles.values) {
                    dels.add(GitFlashCommitEntry(path = blob.path, sha = null))
                }
            }
            pendingTrackedUpdates.add { tracked.remove(name) }
        }

        for (del in dels) {
            if (!isDeletableRemotePath(del.path)) {
                throw SyncException("path", "مسار غير مسموح بحذفه: ${del.path}")
            }
        }

        val allEntries = puts + dels
        var committed = false
        if (allEntries.isNotEmpty()) {
            val touchedNames = allEntries.map { it.path.split('/')[1] }.distinct()
            val message = if (touchedNames.size > 3) {
                "Alaisai: ${touchedNames.size} إضافات"
            } else {
                "Alaisai: ${touchedNames.joinToString("، ")}"
            }
            committed = gitFlash.commitAtomic(repoRef, token, allEntries, message).committed
        }

        pendingTrackedUpdates.forEach { it() }
        return RepoAddonMirrorResult(
            skipped = false,
            wroteCount = puts.size,
            removedCount = dels.size,
            warnings = warnings,
            updatedTrackedShas = tracked,
            committed = committed,
        )
    }

    fun computeLocalShaMap(addon: MirrorLocalAddon): Map<String, String> =
        addon.files.associate { file -> file.name to GitHubApiSupport.computeGitBlobSha1(file.toBytes()) }

    private fun extractAddonsTree(
        blobs: List<GitTreeBlobEntry>,
    ): Map<String, Map<String, GitTreeBlobEntry>> {
        val out = LinkedHashMap<String, LinkedHashMap<String, GitTreeBlobEntry>>()
        for (blob in blobs) {
            val match = ADDON_BLOB_RE.matchEntire(blob.path) ?: continue
            val name = match.groupValues[1]
            val relFile = match.groupValues[2]
            if (!isValidAddonName(name) || !isValidAddonFilePath(relFile)) continue
            out.getOrPut(name) { LinkedHashMap() }[relFile] = blob
        }
        return out
    }

    private fun isValidAddonName(name: String): Boolean =
        name.length in 1..60 &&
            name == name.trim() &&
            !BAD_NAME_RE.containsMatchIn(name) &&
            !name.startsWith('.') &&
            !name.endsWith('.') &&
            name !in RESERVED_NAMES

    private fun isValidAddonFilePath(path: String): Boolean =
        path.length in 1..200 &&
            !path.startsWith('/') &&
            !path.endsWith('/') &&
            '\\' !in path &&
            !ENCODED_TRAVERSAL_RE.containsMatchIn(path) &&
            path.split('/').let { segs ->
                segs.size <= 8 && segs.all { seg ->
                    seg.length in 1..80 &&
                        seg == seg.trim() &&
                        !BAD_NAME_RE.containsMatchIn(seg) &&
                        seg != "." &&
                        seg != ".."
                }
            }

    companion object {
        const val ADDONS_DIR = "addons"

        private val ADDON_BLOB_RE = Regex("^addons/([^/]+)/(.+)$")
        private val DELETABLE_SRC_RE = Regex("^(addons|catalog/src)/([^/]+)/(.+)$")
        private val CATALOG_PKG_RE = Regex("^catalog/addons/[\\w.-]{1,90}\\.alaisai-addon\\.json$")
        private val BAD_NAME_RE = Regex("[\\u0000-\\u001f\\u007f\\\\/:*?\"<>|]")
        private val ENCODED_TRAVERSAL_RE = Regex("%2e|%2f|%5c", RegexOption.IGNORE_CASE)
        private val RESERVED_NAMES = setOf("__proto__", "constructor", "prototype")
    }
}
