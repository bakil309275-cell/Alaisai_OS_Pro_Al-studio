package io.github.bakil309275.alaisai.ui

import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.bakil309275.alaisai.core.design.component.AlaisaiDialogFrame
import io.github.bakil309275.alaisai.core.design.component.AlaisaiFieldInput
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPanel
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPillButton
import io.github.bakil309275.alaisai.core.design.component.AlaisaiWindowToolbar
import io.github.bakil309275.alaisai.core.design.theme.AlaisaiMonoFontFamily
import io.github.bakil309275.alaisai.core.design.theme.LocalAlaisaiGlass
import io.github.bakil309275.alaisai.core.design.util.tr
import io.github.bakil309275.alaisai.core.network.model.AlaisaiErrorFormatter
import io.github.bakil309275.alaisai.core.network.model.SafeUrlHelper
import io.github.bakil309275.alaisai.feature.addons.AddonPackageDto
import io.github.bakil309275.alaisai.feature.addons.AddonPackageFileDto
import io.github.bakil309275.alaisai.feature.addons.AddonPackageValidator
import io.github.bakil309275.alaisai.feature.addons.AddonStoreSaveResult
import io.github.bakil309275.alaisai.feature.sync.GitFlashBlobPreview
import io.github.bakil309275.alaisai.feature.sync.GitFlashCommitEntry
import io.github.bakil309275.alaisai.feature.sync.GitFlashComparison
import io.github.bakil309275.alaisai.feature.sync.GitFlashEngine
import io.github.bakil309275.alaisai.feature.sync.GitFlashLocalFile
import io.github.bakil309275.alaisai.feature.sync.GitFlashRepoRef
import io.github.bakil309275.alaisai.feature.sync.GitFlashTreeHelper
import io.github.bakil309275.alaisai.feature.sync.GitHubSyncConfig
import io.github.bakil309275.alaisai.feature.sync.GitTreeBlobEntry
import io.github.bakil309275.alaisai.feature.sync.MirrorLocalAddon
import io.github.bakil309275.alaisai.feature.sync.OkHttpGitHubHttpTransport
import io.github.bakil309275.alaisai.feature.sync.RepoAddonScanItem
import io.github.bakil309275.alaisai.feature.sync.RepoAddonSyncState
import io.github.bakil309275.alaisai.feature.sync.RepoAddonsMirrorEngine
import io.github.bakil309275.alaisai.feature.sync.SyncConfigHelper
import io.github.bakil309275.alaisai.feature.sync.UploadProgressCheckpoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

private enum class GitFlashDest(val label: String) {
    GITHUB("🐙 GitHub"),
    CLOUD("☁️ العيسائي كلاود (مباشر)"),
    CLOUDS("🌐 السحابات (Google Drive / WebDAV / مجلد)"),
}

private data class PendingGithubSync(
    val allEntries: List<GitFlashPickedFile>,
    val skippedFromCheckpoint: Int,
    val comparison: GitFlashComparison,
    val rootPrefix: String,
)

/**
 * Unified single-screen GitFlash Sync window (closed behind one button by default).
 *
 * Parity & enhancements beyond `index_12ad83c0.html`:
 * - Destination dropdown (`GitHub` / `العيسائي كلاود (مباشر)`).
 * - Inline GitHub connection panel (Owner, Repo, Branch, encrypted PAT, Connect, Create Repo).
 * - Incremental **chunked commits** (`chunkSize` = 1..30, default `15`) so every batch is safely
 *   committed on GitHub right after uploading — never losing an entire upload on interruption.
 * - Persistent **UploadProgressStore** checkpoints for BOTH GitHub and Alaisai Cloud so re-selecting
 *   the same folder resumes automatically without re-uploading committed/saved files.
 * - Diff preview modal, multi-file & recursive folder pickers, batch selection/delete, ZIP download,
 *   dark monospace live log console, and collapsible `addons/` mirror with plaintext risk gate.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GitFlashWindow(
    state: WorkspaceUiState,
    viewModel: AlaisaiWorkspaceViewModel,
    onClose: () -> Unit,
    onOpenSyncSettings: () -> Unit = {},
) {
    val g = LocalAlaisaiGlass.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val progressStore = remember { viewModel.getUploadProgressStore() }
    val transport = remember { OkHttpGitHubHttpTransport() }
    val gitFlash = remember(transport) { GitFlashEngine(transport) }
    val mirrorEngine = remember(gitFlash) { RepoAddonsMirrorEngine(gitFlash) }
    val json = remember { Json { ignoreUnknownKeys = true; encodeDefaults = true } }
    val cancelFlag = remember { AtomicBoolean(false) }

    val initialParsed = remember(state.syncRepo) { SyncConfigHelper.parseOwnerRepo(state.syncRepo) }
    var ownerInput by rememberSaveable(state.syncRepo) { mutableStateOf(initialParsed?.first.orEmpty()) }
    var repoInput by rememberSaveable(state.syncRepo) { mutableStateOf(initialParsed?.second.orEmpty()) }
    var branchInput by rememberSaveable(state.syncBranch) { mutableStateOf(state.syncBranch.ifBlank { "main" }) }
    // PAT intentionally kept in plain remember (never persisted in SavedState/Bundle).
    var tokenInput by remember { mutableStateOf("") }
    var connectedRef by remember { mutableStateOf<GitFlashRepoRef?>(null) }

    val effectiveRef: GitFlashRepoRef? = connectedRef ?: remember(state.syncRepo, state.syncBranch) {
        SyncConfigHelper.parseOwnerRepo(state.syncRepo)?.let { (o, r) ->
            GitFlashRepoRef(owner = o, repo = r, branch = state.syncBranch.ifBlank { "main" })
        }
    }

    var activeDestName by rememberSaveable { mutableStateOf(GitFlashDest.GITHUB.name) }
    val activeDest = runCatching { GitFlashDest.valueOf(activeDestName) }.getOrDefault(GitFlashDest.GITHUB)
    var destMenuExpanded by remember { mutableStateOf(false) }
    var showAddonsSection by rememberSaveable { mutableStateOf(false) }

    var rootPath by rememberSaveable { mutableStateOf("") }
    var chunkSize by rememberSaveable { mutableIntStateOf(GitFlashEngine.DEFAULT_CONCURRENCY) }
    var chunkInput by rememberSaveable { mutableStateOf(GitFlashEngine.DEFAULT_CONCURRENCY.toString()) }
    var stripRoot by rememberSaveable { mutableStateOf(true) }
    var uploadCommitMsg by rememberSaveable { mutableStateOf("رفع عبر GitFlash") }

    var loading by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var uploading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var progressLabel by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var checkpoint by remember { mutableStateOf<UploadProgressCheckpoint?>(null) }
    val logs = remember { mutableStateListOf<GitFlashLogLine>() }

    var blobs by remember { mutableStateOf<List<GitTreeBlobEntry>>(emptyList()) }
    var truncated by remember { mutableStateOf(false) }
    var currentDir by rememberSaveable { mutableStateOf("") }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showFlatTree by rememberSaveable { mutableStateOf(false) }
    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }

    // File editor / preview & CRUD dialog states
    var openedBlob by remember { mutableStateOf<GitTreeBlobEntry?>(null) }
    var openedText by remember { mutableStateOf("") }
    var openedBinarySize by remember { mutableStateOf<Int?>(null) }
    var editCommitMessage by remember { mutableStateOf("تعديل عبر GitFlash") }
    var showNewFileDialog by remember { mutableStateOf(false) }
    var newFilePath by remember { mutableStateOf("") }
    var newFileContent by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<GitTreeBlobEntry?>(null) }
    var renameNewPath by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<GitTreeBlobEntry?>(null) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }
    var pendingSync by remember { mutableStateOf<PendingGithubSync?>(null) }
    var mirrorDeleteExtra by remember { mutableStateOf(false) }

    // RepoAddons Mirror state
    var localAddons by remember { mutableStateOf<List<MirrorLocalAddon>>(emptyList()) }
    var scanItems by remember { mutableStateOf<List<RepoAddonScanItem>>(emptyList()) }
    var plainTextRiskAccepted by remember { mutableStateOf(false) }

    fun appendLog(level: String, msg: String) {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        logs.add(GitFlashLogLine(time = ts, level = level, message = msg))
        if (logs.size > 140) logs.removeAt(0)
    }

    fun targetLabelFor(ref: GitFlashRepoRef?): String =
        if (ref == null) "" else "${ref.owner}/${ref.repo}@${ref.branch}"

    fun refreshCheckpoint(ref: GitFlashRepoRef? = effectiveRef, root: String = rootPath) {
        val label = targetLabelFor(ref)
        checkpoint = if (label.isNotBlank()) {
            progressStore.findForTarget(UploadProgressCheckpoint.DEST_GITHUB, label, root)
        } else {
            null
        }
    }

    fun activeToken(): String? = tokenInput.trim().takeIf { it.isNotBlank() } ?: viewModel.getGithubPatForSession()

    fun recomputeAddonScan(tree: List<GitTreeBlobEntry>, locals: List<MirrorLocalAddon>) {
        val tracked = viewModel.loadAddonShas()
        scanItems = mirrorEngine.classifyRemoteAddons(
            remoteTree = tree,
            localAddons = locals,
            trackedShas = tracked,
        )
    }

    suspend fun refreshTree(overrideRef: GitFlashRepoRef? = effectiveRef, overrideToken: String? = null) {
        val ref = overrideRef
        val token = overrideToken ?: activeToken()
        if (ref == null || token.isNullOrBlank()) {
            errorText = "أدخل المالك والمستودع والفرع ورمز GitHub PAT ثم اضغط «اتصال»."
            return
        }
        loading = true
        errorText = null
        try {
            val (snap, locals) = withContext(Dispatchers.IO) {
                val s = gitFlash.loadTree(ref, token)
                val l = viewModel.loadLocalAddonsForMirror()
                s to l
            }
            blobs = snap.blobs
            truncated = snap.truncated
            localAddons = locals
            selectedPaths = emptySet()
            recomputeAddonScan(snap.blobs, locals)
            statusText = "تم تحميل ${snap.blobs.size} ملفاً من ${ref.owner}/${ref.repo}@${ref.branch}" +
                if (snap.truncated) " (الشجرة مقتطعة)" else ""
            appendLog("info", "📂 ${snap.blobs.size} ملف في ${ref.owner}/${ref.repo}@${ref.branch}")
            refreshCheckpoint(ref, rootPath)
        } catch (t: Throwable) {
            errorText = AlaisaiErrorFormatter.formatThrowable(t, "تعذّر جلب شجرة المستودع")
            appendLog("err", "❌ ${errorText.orEmpty()}")
        } finally {
            loading = false
        }
    }

    suspend fun connectGithub() {
        val o = ownerInput.trim()
        val r = repoInput.trim()
        val b = branchInput.trim().ifBlank { "main" }
        val tok = activeToken().orEmpty()
        val ref = GitFlashRepoRef(owner = o, repo = r, branch = b)
        val validation = gitFlash.validateRepoConnection(ref, tok)
        if (validation != null) {
            errorText = validation
            appendLog("err", "❌ $validation")
            return
        }
        busy = true
        errorText = null
        appendLog("info", "🔗 الاتصال بـ $o/$r...")
        try {
            withContext(Dispatchers.IO) { gitFlash.checkRepo(ref, tok) }
            viewModel.saveSyncSettings("$o/$r", b)
            if (tokenInput.isNotBlank()) {
                viewModel.saveGithubPat(tokenInput.trim())
                tokenInput = ""
            }
            connectedRef = ref
            statusText = "✅ متصل بـ $o/$r@$b"
            appendLog("ok", statusText)
            refreshTree(ref, tok)
        } catch (t: Throwable) {
            errorText = AlaisaiErrorFormatter.formatThrowable(t, "تعذّر الاتصال بالمستودع")
            appendLog("err", "❌ ${errorText.orEmpty()}")
        } finally {
            busy = false
        }
    }

    suspend fun createGithubRepo() {
        val o = ownerInput.trim()
        val r = repoInput.trim()
        val b = branchInput.trim().ifBlank { "main" }
        val tok = activeToken().orEmpty()
        if (r.isBlank() || tok.isBlank()) {
            errorText = "أدخل اسم المستودع الجديد ورمز GitHub PAT أولاً."
            return
        }
        busy = true
        errorText = null
        appendLog("info", "➕ إنشاء المستودع الخاص $r...")
        try {
            withContext(Dispatchers.IO) { gitFlash.createRepo(r, tok, privateRepo = true) }
            if (tokenInput.isNotBlank()) {
                viewModel.saveGithubPat(tokenInput.trim())
                tokenInput = ""
            }
            if (o.isNotBlank()) {
                val ref = GitFlashRepoRef(owner = o, repo = r, branch = b)
                viewModel.saveSyncSettings("$o/$r", b)
                connectedRef = ref
                appendLog("ok", "✅ تم إنشاء المستودع $o/$r")
                refreshTree(ref, tok)
            } else {
                appendLog("ok", "✅ تم إنشاء المستودع $r — أدخل اسم المالك للاتصال به.")
                statusText = "✅ تم إنشاء المستودع $r"
            }
        } catch (t: Throwable) {
            errorText = AlaisaiErrorFormatter.formatThrowable(t, "تعذّر إنشاء المستودع")
            appendLog("err", "❌ ${errorText.orEmpty()}")
        } finally {
            busy = false
        }
    }

    suspend fun executeAtomicCommit(entries: List<GitFlashCommitEntry>, message: String, successNote: String) {
        val ref = effectiveRef
        val token = activeToken()
        if (ref == null || token.isNullOrBlank()) {
            errorText = "رمز GitHub PAT أو المستودع غير مهيّأ."
            return
        }
        busy = true
        errorText = null
        try {
            val res = withContext(Dispatchers.IO) {
                gitFlash.commitAtomic(ref, token, entries, message.ifBlank { "رفع عبر GitFlash" })
            }
            val skippedNote = if (res.skippedGithubPaths.isNotEmpty()) {
                " · تم تخطي .github/ (${res.skippedGithubPaths.size}) لعدم توفر صلاحية workflow"
            } else {
                ""
            }
            statusText = if (res.committed) {
                "$successNote${res.commitSha?.take(7)?.let { " ($it)" }.orEmpty()}$skippedNote"
            } else {
                "لا توجد فروق جديدة للحفظ$skippedNote"
            }
            appendLog(if (res.committed) "ok" else "info", "✅ $statusText")
            if (res.committed) {
                refreshTree(ref, token)
            }
        } catch (t: Throwable) {
            errorText = AlaisaiErrorFormatter.formatThrowable(t, "تعذّر تنفيذ commit الذرّي")
            appendLog("err", "❌ ${errorText.orEmpty()}")
        } finally {
            busy = false
        }
    }

    suspend fun executeChunkedUpload(
        ref: GitFlashRepoRef,
        token: String,
        toSend: List<GitFlashPickedFile>,
        extraToDelete: List<String>,
        cleanRoot: String,
    ) {
        val targetLabel = targetLabelFor(ref)
        val safeChunk = chunkSize.coerceIn(GitFlashEngine.MIN_CONCURRENCY, GitFlashEngine.MAX_CONCURRENCY)
        val entries = buildList<GitFlashCommitEntry> {
            toSend.forEach { file ->
                add(
                    GitFlashCommitEntry(
                        path = file.relativePath,
                        base64Content = Base64.encodeToString(file.bytes, Base64.NO_WRAP),
                    ),
                )
            }
            extraToDelete.forEach { delPath ->
                add(GitFlashCommitEntry(path = delPath, sha = null))
            }
        }
        if (entries.isEmpty()) {
            appendLog("info", "ℹ️ لا توجد ملفات جديدة للرفع.")
            return
        }
        val existingCompleted = checkpoint?.completedCount ?: 0
        val overallTotal = existingCompleted + toSend.size

        cancelFlag.set(false)
        busy = true
        uploading = true
        progress = 0.02f
        progressLabel = "0 / ${entries.size}"
        errorText = null
        appendLog("info", "📦 بدء رفع ${entries.size} عنصر إلى $targetLabel (تثبيت كل $safeChunk ملف)...")
        try {
            val res = withContext(Dispatchers.IO) {
                gitFlash.commitInChunks(
                    ref = ref,
                    token = token,
                    entries = entries,
                    message = uploadCommitMsg.ifBlank { "رفع عبر GitFlash" },
                    chunkSize = safeChunk,
                    isCancelled = { cancelFlag.get() },
                    onProgress = { doneFiles, totalFiles, chunkNo, totalChunks ->
                        progress = if (totalFiles > 0) doneFiles.toFloat() / totalFiles else 1f
                        progressLabel = "$doneFiles / $totalFiles (دفعة $chunkNo/$totalChunks)"
                    },
                    onChunkPathsCommitted = { chunkNo, totalChunks, paths, sha ->
                        if (paths.isNotEmpty()) {
                            progressStore.recordBatchSaved(
                                dest = UploadProgressCheckpoint.DEST_GITHUB,
                                targetLabel = targetLabel,
                                rootPath = cleanRoot,
                                chunkSize = safeChunk,
                                totalFiles = overallTotal,
                                newlySavedPaths = paths,
                                lastChunk = chunkNo,
                                totalChunks = totalChunks,
                                lastCommitSha = sha,
                            )
                            refreshCheckpoint(ref, cleanRoot)
                        }
                        val shaTag = sha?.take(7)?.let { " · $it" }.orEmpty()
                        appendLog("ok", "✅ تم تثبيت الدفعة $chunkNo/$totalChunks (${paths.size} ملف)$shaTag")
                    },
                )
            }
            if (res.skippedGithubPaths.isNotEmpty()) {
                appendLog("warn", "⚠️ تم تخطي ${res.skippedGithubPaths.size} ملف داخل .github/ لعدم توفر صلاحية workflow")
            }
            when {
                res.cancelled -> {
                    progressStore.markStatus(
                        dest = UploadProgressCheckpoint.DEST_GITHUB,
                        targetLabel = targetLabel,
                        rootPath = cleanRoot,
                        status = UploadProgressCheckpoint.STATUS_PAUSED,
                        errorMessage = "تم الإيقاف يدوياً بعد تثبيت ${res.committedFiles}/${res.totalFiles}",
                        totalFiles = overallTotal,
                        chunkSize = safeChunk,
                    )
                    refreshCheckpoint(ref, cleanRoot)
                    statusText = "⏹ تم الإيقاف — تم تثبيت ${res.committedFiles} ملف (${res.committedChunks}/${res.totalChunks} دفعة) بأمان."
                    appendLog("warn", statusText)
                }
                res.failedAtChunk != null -> {
                    progressStore.markStatus(
                        dest = UploadProgressCheckpoint.DEST_GITHUB,
                        targetLabel = targetLabel,
                        rootPath = cleanRoot,
                        status = UploadProgressCheckpoint.STATUS_FAILED,
                        errorMessage = res.errorMessage,
                        totalFiles = overallTotal,
                        chunkSize = safeChunk,
                    )
                    refreshCheckpoint(ref, cleanRoot)
                    errorText = "توقف الرفع عند الدفعة ${res.failedAtChunk}/${res.totalChunks} — تم تثبيت ${res.committedFiles} ملف سابقاً على GitHub بأمان!"
                    appendLog("err", "❌ ${errorText.orEmpty()} (${res.errorMessage.orEmpty()})")
                }
                else -> {
                    progressStore.clearForTarget(UploadProgressCheckpoint.DEST_GITHUB, targetLabel, cleanRoot)
                    refreshCheckpoint(ref, cleanRoot)
                    statusText = "🎉 اكتمل الرفع وتثبيت ${res.committedFiles} عنصر في ${res.committedChunks} دفعة!"
                    appendLog("ok", statusText)
                }
            }
            if (res.committedFiles > 0) {
                refreshTree(ref, token)
            }
        } catch (t: Throwable) {
            errorText = AlaisaiErrorFormatter.formatThrowable(t, "تعذّر تنفيذ الرفع المتدرّج")
            appendLog("err", "❌ ${errorText.orEmpty()}")
        } finally {
            busy = false
            uploading = false
            progress = 0f
            progressLabel = ""
        }
    }

    suspend fun prepareGithubUpload(picked: List<GitFlashPickedFile>) {
        val ref = effectiveRef
        val token = activeToken()
        if (ref == null || token.isNullOrBlank()) {
            errorText = "اتصل بمستودع GitHub أولاً."
            return
        }
        if (picked.isEmpty()) {
            appendLog("warn", "⚠️ لم يُعثر على ملفات صالحة للرفع")
            return
        }
        busy = true
        errorText = null
        try {
            val cleanRoot = rootPath.trim().replace('\\', '/').trim('/')
            val label = targetLabelFor(ref)
            val savedCp = progressStore.findForTarget(UploadProgressCheckpoint.DEST_GITHUB, label, cleanRoot)
            val completedSet = savedCp?.completedPaths.orEmpty()
            val normalized = picked.mapNotNull { file ->
                val full = GitFlashDocumentHelper.applyRootPrefix(cleanRoot, file.relativePath)
                if (!gitFlash.isValidRepoPath(full)) null
                else GitFlashPickedFile(relativePath = full, bytes = file.bytes)
            }
            val remaining = normalized.filter { it.relativePath !in completedSet }
            val skippedByCp = normalized.size - remaining.size
            if (skippedByCp > 0) {
                appendLog("info", "♻️ تم تخطي $skippedByCp ملف مثبت مسبقاً من سجل التقدم")
            }
            if (remaining.isEmpty()) {
                progressStore.clearForTarget(UploadProgressCheckpoint.DEST_GITHUB, label, cleanRoot)
                refreshCheckpoint(ref, cleanRoot)
                statusText = "✅ جميع الملفات المحددة مثبّتة مسبقاً على GitHub."
                appendLog("ok", statusText)
                return
            }
            val remoteSnap = withContext(Dispatchers.IO) { gitFlash.loadTree(ref, token) }
            blobs = remoteSnap.blobs
            truncated = remoteSnap.truncated
            val cmp = withContext(Dispatchers.IO) {
                gitFlash.compare(
                    localFiles = remaining.map { GitFlashLocalFile(it.relativePath, it.bytes) },
                    remoteTree = remoteSnap.blobs,
                    rootPrefix = "",
                )
            }
            appendLog(
                "info",
                "📊 جديد ${cmp.newFiles.size} · مختلف ${cmp.changedFiles.size} · مطابق ${cmp.sameFiles.size} · زائد ${cmp.extraRemoteFiles.size}",
            )
            val allBrandNew = cmp.sameFiles.isEmpty() && cmp.changedFiles.isEmpty() && cmp.extraRemoteFiles.isEmpty()
            if (cmp.newFiles.isEmpty() && cmp.changedFiles.isEmpty() && cmp.extraRemoteFiles.isEmpty()) {
                progressStore.clearForTarget(UploadProgressCheckpoint.DEST_GITHUB, label, cleanRoot)
                refreshCheckpoint(ref, cleanRoot)
                statusText = "✅ المستودع مطابق تماماً للملفات المحددة."
                appendLog("ok", statusText)
            } else if (allBrandNew && skippedByCp == 0) {
                executeChunkedUpload(ref, token, remaining, emptyList(), cleanRoot)
            } else {
                mirrorDeleteExtra = false
                pendingSync = PendingGithubSync(
                    allEntries = remaining,
                    skippedFromCheckpoint = skippedByCp,
                    comparison = cmp,
                    rootPrefix = cleanRoot,
                )
            }
        } catch (t: Throwable) {
            errorText = AlaisaiErrorFormatter.formatThrowable(t, "تعذّر مقارنة الملفات")
            appendLog("err", "❌ ${errorText.orEmpty()}")
        } finally {
            busy = false
        }
    }

    fun openBlobForPreview(blob: GitTreeBlobEntry) {
        val ref = effectiveRef ?: return
        val token = activeToken() ?: return
        openedBlob = blob
        openedText = ""
        openedBinarySize = null
        editCommitMessage = "تعديل ${blob.path}"
        if (!GitFlashTreeHelper.isEditableTextPath(blob.path)) {
            openedBinarySize = (blob.sizeBytes ?: 0L).toInt()
            return
        }
        scope.launch {
            busy = true
            try {
                val preview = withContext(Dispatchers.IO) {
                    gitFlash.readBlobForPreview(ref, token, blob.sha)
                }
                when (preview) {
                    is GitFlashBlobPreview.Text -> {
                        openedText = preview.content
                        openedBinarySize = null
                    }
                    is GitFlashBlobPreview.BinaryOrTooLarge -> {
                        openedBinarySize = preview.sizeBytes
                    }
                }
            } catch (t: Throwable) {
                errorText = AlaisaiErrorFormatter.formatThrowable(t, "تعذّر قراءة محتوى الملف")
                openedBlob = null
            } finally {
                busy = false
            }
        }
    }

    fun downloadRemoteAddon(item: RepoAddonScanItem) {
        val ref = effectiveRef ?: return
        val token = activeToken() ?: return
        scope.launch {
            busy = true
            errorText = null
            try {
                val result = withContext(Dispatchers.IO) {
                    val files = ArrayList<AddonPackageFileDto>(item.remoteFiles.size)
                    for ((relName, blob) in item.remoteFiles) {
                        if (!AddonPackageValidator.isValidFilePath(relName)) {
                            throw SecurityException("مسار ملف غير صالح داخل الإضافة: $relName")
                        }
                        val preview = gitFlash.readBlobForPreview(
                            ref = ref,
                            token = token,
                            blobSha = blob.sha,
                            maxViewBytes = AddonPackageValidator.MAX_FILE_CHARS,
                        )
                        if (preview is GitFlashBlobPreview.Text) {
                            files.add(AddonPackageFileDto(name = relName, content = preview.content, bin = false))
                        } else {
                            throw SecurityException("تنزيل الملفات الثنائية الضخمة غير مدعوم مباشرةً عبر هذا المسار: $relName")
                        }
                    }
                    val dto = AddonPackageDto(
                        format = AddonPackageValidator.FORMAT,
                        version = AddonPackageValidator.SUPPORTED_VERSION,
                        id = item.name,
                        files = files,
                    )
                    val rawJson = json.encodeToString(dto)
                    viewModel.installVerifiedAddonJson(rawJson, source = "repo")
                }
                when (result) {
                    is AddonStoreSaveResult.Saved -> {
                        val updatedShas = viewModel.loadAddonShas().toMutableMap()
                        updatedShas[item.name] = item.remoteShaMap
                        viewModel.saveAddonShas(updatedShas)
                        val refreshedLocals = withContext(Dispatchers.IO) { viewModel.loadLocalAddonsForMirror() }
                        localAddons = refreshedLocals
                        recomputeAddonScan(blobs, refreshedLocals)
                        statusText = "تم تنزيل والتحقق من إضافة «${result.pkg.manifest.name}» وحفظها محلياً."
                        appendLog("ok", statusText)
                    }
                    is AddonStoreSaveResult.Rejected -> {
                        errorText = result.messageAr
                    }
                }
            } catch (t: Throwable) {
                errorText = AlaisaiErrorFormatter.formatThrowable(t, "تعذّر تنزيل الإضافة من المستودع")
            } finally {
                busy = false
            }
        }
    }

    val uploadFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty() && !busy) {
            scope.launch {
                val picked = withContext(Dispatchers.IO) {
                    GitFlashDocumentHelper.readMultipleDocuments(context, uris)
                }
                prepareGithubUpload(picked)
            }
        }
    }

    val uploadFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri: Uri? ->
        if (treeUri != null && !busy) {
            scope.launch {
                val picked = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.takePersistableUriPermission(
                            treeUri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION,
                        )
                    }
                    GitFlashDocumentHelper.readDocumentTree(context, treeUri, stripRoot)
                }
                prepareGithubUpload(picked)
            }
        }
    }

    LaunchedEffect(statusText) {
        if (statusText.isNotBlank()) {
            delay(5_000L)
            statusText = ""
        }
    }

    LaunchedEffect(effectiveRef, state.hasGithubPat) {
        refreshCheckpoint(effectiveRef, rootPath)
        if (effectiveRef != null && state.hasGithubPat && blobs.isEmpty() && !loading) {
            refreshTree(effectiveRef)
        }
    }

    LaunchedEffect(rootPath) {
        refreshCheckpoint(effectiveRef, rootPath)
    }

    val visibleChildren = remember(blobs, currentDir) {
        GitFlashTreeHelper.listChildrenAt(blobs, currentDir)
    }
    val searchResults = remember(blobs, searchQuery) {
        GitFlashTreeHelper.searchBlobs(blobs, searchQuery)
    }
    val breadcrumbs = remember(currentDir) {
        GitFlashTreeHelper.breadcrumbs(currentDir)
    }

    BackHandler(enabled = currentDir.isNotEmpty() || searchQuery.isNotEmpty() || activeDest != GitFlashDest.GITHUB) {
        when {
            searchQuery.isNotEmpty() -> searchQuery = ""
            currentDir.isNotEmpty() -> currentDir = GitFlashTreeHelper.parentDirectory(currentDir)
            activeDest != GitFlashDest.GITHUB -> activeDestName = GitFlashDest.GITHUB.name
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(g.panel),
    ) {
        AlaisaiWindowToolbar(
            title = "⚡ ${tr("GitFlash Sync")}",
            onClose = onClose,
        )

        // Subtitle + Destination Dropdown (matches attached screenshot)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = tr("مزامنة فورية وتثبيت تدريجي وحفظ التقدم"),
                style = MaterialTheme.typography.labelSmall,
                color = g.muted,
            )
            Box(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = g.glass,
                    border = BorderStroke(1.dp, g.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { destMenuExpanded = true },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${tr("الوجهة:")} ${tr(activeDest.label)}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                        )
                        Text(
                            text = "▾",
                            color = g.accent,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                DropdownMenu(
                    expanded = destMenuExpanded,
                    onDismissRequest = { destMenuExpanded = false },
                ) {
                    GitFlashDest.entries.forEach { dest ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (dest == activeDest) "● ${tr(dest.label)}" else "○ ${tr(dest.label)}",
                                    fontWeight = if (dest == activeDest) FontWeight.Bold else FontWeight.Normal,
                                )
                            },
                            onClick = {
                                activeDestName = dest.name
                                destMenuExpanded = false
                            },
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = g.border)

        if (activeDest == GitFlashDest.CLOUD) {
            GitFlashCloudPanel(
                viewModel = viewModel,
                modifier = Modifier.weight(1f),
            )
        } else if (activeDest == GitFlashDest.CLOUDS) {
            GitFlashCloudsPanel(
                viewModel = viewModel,
                modifier = Modifier.weight(1f),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Saved Progress Checkpoint Banner
                checkpoint?.let { cp ->
                    item {
                        GitFlashCheckpointBanner(
                            checkpoint = cp,
                            onClear = {
                                progressStore.clear(cp.id)
                                checkpoint = null
                                appendLog("info", "🗑 تم مسح سجل التقدم المحفوظ")
                            },
                        )
                    }
                }

                // Status / Error Banner
                if (errorText != null || statusText.isNotBlank()) {
                    item {
                        val isErr = errorText != null
                        Surface(
                            color = if (isErr) g.danger.copy(alpha = 0.14f) else g.success.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, if (isErr) g.danger else g.success),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = errorText ?: statusText,
                                style = MaterialTheme.typography.bodySmall,
                                color = g.text,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }

                // 1. GitHub Connection Card
                item {
                    AlaisaiPanel(contentPadding = 12.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = tr("🐙 اتصال GitHub"),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = g.text,
                            )
                            Text(
                                text = if (effectiveRef != null && state.hasGithubPat) tr("محفوظ ومشفّر") else tr("غير متصل"),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (effectiveRef != null && state.hasGithubPat) g.success else g.muted,
                            )
                        }
                        Text(
                            text = tr("المضيف: api.github.com (HTTPS مشفّر)"),
                            style = MaterialTheme.typography.labelSmall,
                            color = g.muted,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tr("المستخدم / المالك"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                                AlaisaiFieldInput(
                                    value = ownerInput,
                                    onValueChange = { ownerInput = it },
                                    placeholder = "username",
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tr("اسم المستودع"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                                AlaisaiFieldInput(
                                    value = repoInput,
                                    onValueChange = { repoInput = it },
                                    placeholder = "repo-name",
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(modifier = Modifier.weight(0.8f)) {
                                Text(tr("الفرع"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                                AlaisaiFieldInput(
                                    value = branchInput,
                                    onValueChange = { branchInput = it },
                                    placeholder = "main",
                                )
                            }
                            Column(modifier = Modifier.weight(1.2f)) {
                                Text(tr("الرمز (Token)"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                                AlaisaiFieldInput(
                                    value = tokenInput,
                                    onValueChange = { tokenInput = it },
                                    placeholder = if (state.hasGithubPat) tr("محفوظ — اتركه فارغاً أو استبدله") else "ghp_...",
                                    visualTransformation = PasswordVisualTransformation(),
                                )
                            }
                        }
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AlaisaiPillButton(
                                text = if (busy && !uploading) tr("جارٍ الاتصال…") else tr("🔗 اتصال"),
                                enabled = !busy && !loading,
                                onClick = { scope.launch { connectGithub() } },
                                containerColor = g.accent,
                                contentColor = g.accentInk,
                                borderColor = g.accent,
                            )
                            AlaisaiPillButton(
                                text = tr("➕ إنشاء مستودع"),
                                enabled = !busy && !loading,
                                onClick = { scope.launch { createGithubRepo() } },
                            )
                            AlaisaiPillButton(
                                text = tr("إعدادات المزامنة"),
                                enabled = !busy,
                                onClick = onOpenSyncSettings,
                            )
                        }
                    }
                }

                // Clouds (Google Drive / WebDAV / SAF) are now directly selectable in the top destination menu.

                // 3. Upload & Incremental Commit Card
                item {
                    AlaisaiPanel(contentPadding = 12.dp) {
                        Text(
                            text = tr("⬆ رفع مع تثبيت تدريجي وحفظ التقدم"),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(modifier = Modifier.weight(1.2f)) {
                                Text(tr("مسار الجذر (اختياري)"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                                AlaisaiFieldInput(
                                    value = rootPath,
                                    onValueChange = { rootPath = it },
                                    placeholder = "src/components",
                                )
                            }
                            Column(modifier = Modifier.weight(0.8f)) {
                                Text(tr("عدد الملفات المتزامنة"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                                AlaisaiFieldInput(
                                    value = chunkInput,
                                    onValueChange = { raw ->
                                        val digits = raw.filter { it.isDigit() }.take(2)
                                        chunkInput = digits
                                        digits.toIntOrNull()?.let { n ->
                                            chunkSize = n.coerceIn(GitFlashEngine.MIN_CONCURRENCY, GitFlashEngine.MAX_CONCURRENCY)
                                        }
                                    },
                                    placeholder = "15",
                                )
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            listOf(10, 15, 20, 30).forEach { preset ->
                                val selected = chunkSize == preset
                                AlaisaiPillButton(
                                    text = "$preset",
                                    onClick = {
                                        chunkSize = preset
                                        chunkInput = preset.toString()
                                    },
                                    containerColor = if (selected) g.accent else g.glass,
                                    contentColor = if (selected) g.accentInk else g.text,
                                    borderColor = if (selected) g.accent else g.border,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { stripRoot = !stripRoot },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = stripRoot, onCheckedChange = { stripRoot = it })
                            Text(
                                text = tr("تجاهل اسم المجلد الرئيسي عند الرفع"),
                                style = MaterialTheme.typography.bodySmall,
                                color = g.text,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Text(tr("رسالة الـ commit"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                        AlaisaiFieldInput(
                            value = uploadCommitMsg,
                            onValueChange = { uploadCommitMsg = it },
                            placeholder = tr("رفع عبر GitFlash"),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AlaisaiPillButton(
                                text = tr("📄 ملفات"),
                                enabled = !busy && !loading && effectiveRef != null && state.hasGithubPat,
                                onClick = { uploadFilesLauncher.launch(arrayOf("*/*")) },
                                containerColor = g.accent,
                                contentColor = g.accentInk,
                                borderColor = g.accent,
                                modifier = Modifier.weight(1f),
                            )
                            AlaisaiPillButton(
                                text = tr("📁 مجلد"),
                                enabled = !busy && !loading && effectiveRef != null && state.hasGithubPat,
                                onClick = { uploadFolderLauncher.launch(null) },
                                containerColor = g.accent,
                                contentColor = g.accentInk,
                                borderColor = g.accent,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Text(
                            text = "${tr("يُثبّت الرفع على GitHub تلقائياً كل")} $chunkSize ${tr("ملف ويُحفظ التقدم على الجهاز لاستكمال أي دفعات متبقية.")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = g.muted,
                        )
                        if (uploading) {
                            LinearProgressIndicator(
                                progress = { progress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                                color = g.accent,
                            )
                            if (progressLabel.isNotBlank()) {
                                Text(
                                    text = progressLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = AlaisaiMonoFontFamily),
                                    color = g.muted,
                                )
                            }
                            AlaisaiPillButton(
                                text = tr("⏹ إيقاف بعد الدفعة الحالية"),
                                onClick = { cancelFlag.set(true) },
                                containerColor = g.dangerBtn,
                                contentColor = g.toolbarInk,
                                borderColor = g.dangerBtn,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                // Scrollable Operations Log + Progress Bar (placed BEFORE Repository Tree / Project Files)
                item {
                    GitFlashLogConsole(
                        logs = logs,
                        onClear = { logs.clear() },
                        uploading = uploading,
                        progress = progress,
                        progressLabel = progressLabel,
                        onCancel = { cancelFlag.set(true) },
                    )
                }

                // 4. Repository Tree Card
                item {
                    AlaisaiPanel(contentPadding = 12.dp) {
                        Text(
                            text = "${tr("📂 هيكل مستودع GitHub")} (${blobs.size})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            AlaisaiPillButton(
                                text = if (loading) tr("جاري التحميل...") else tr("↻ تحديث"),
                                enabled = !loading && !busy && effectiveRef != null,
                                onClick = { scope.launch { refreshTree() } },
                            )
                            AlaisaiPillButton(
                                text = if (showFlatTree) tr("طيّ الكل") else tr("فتح الكل"),
                                enabled = blobs.isNotEmpty(),
                                onClick = { showFlatTree = !showFlatTree },
                            )
                            AlaisaiPillButton(
                                text = tr("⬇ تحميل ZIP"),
                                enabled = effectiveRef != null,
                                onClick = {
                                    val r = effectiveRef ?: return@AlaisaiPillButton
                                    val url = "https://github.com/${r.owner}/${r.repo}/archive/refs/heads/${r.branch}.zip"
                                    if (SafeUrlHelper.isSafeHttpsUrl(url)) {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                        }
                                    }
                                },
                            )
                            AlaisaiPillButton(
                                text = tr("+ ملف"),
                                enabled = !busy && effectiveRef != null && state.hasGithubPat,
                                onClick = {
                                    newFilePath = if (currentDir.isEmpty()) "" else "$currentDir/"
                                    newFileContent = ""
                                    showNewFileDialog = true
                                },
                                containerColor = g.accent,
                                contentColor = g.accentInk,
                                borderColor = g.accent,
                            )
                            AlaisaiPillButton(
                                text = tr("☑ تحديد الكل"),
                                enabled = blobs.isNotEmpty(),
                                onClick = {
                                    selectedPaths = if (searchQuery.isNotBlank()) {
                                        searchResults.map { it.path }.toSet()
                                    } else {
                                        blobs.map { it.path }.toSet()
                                    }
                                },
                            )
                            AlaisaiPillButton(
                                text = tr("☐ مسح التحديد"),
                                enabled = selectedPaths.isNotEmpty(),
                                onClick = { selectedPaths = emptySet() },
                            )
                            if (selectedPaths.isNotEmpty()) {
                                AlaisaiPillButton(
                                    text = "${tr("🗑 حذف المحدد")} (${selectedPaths.size})",
                                    enabled = !busy,
                                    onClick = { showBatchDeleteConfirm = true },
                                    containerColor = g.dangerBtn,
                                    contentColor = g.toolbarInk,
                                    borderColor = g.dangerBtn,
                                )
                            }
                        }

                        AlaisaiFieldInput(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = tr("ابحث عن مسار ملف داخل المستودع..."),
                        )

                        if (searchQuery.isBlank() && !showFlatTree) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                items(breadcrumbs) { (label, dirPath) ->
                                    Surface(
                                        color = if (dirPath == currentDir) g.glassHeavy else g.glass,
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, g.border),
                                        modifier = Modifier.clickable { currentDir = dirPath },
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = g.text,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        )
                                    }
                                }
                            }
                            if (currentDir.isNotEmpty()) {
                                AlaisaiPillButton(
                                    text = tr("⬆ رجوع للمجلد الأعلى"),
                                    onClick = { currentDir = GitFlashTreeHelper.parentDirectory(currentDir) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }

                        if (truncated) {
                            Text(
                                text = tr("تنبيه: المستودع كبير جداً؛ قد تكون بعض المسارات مقتطعة من واجهة GitHub."),
                                style = MaterialTheme.typography.labelSmall,
                                color = g.warn,
                            )
                        }

                        val displayedBlobs = when {
                            searchQuery.isNotBlank() -> searchResults
                            showFlatTree -> blobs.take(150)
                            else -> emptyList()
                        }

                        if (searchQuery.isNotBlank() || showFlatTree) {
                            if (displayedBlobs.isEmpty()) {
                                Text(
                                    text = tr("لا توجد ملفات مطابقة للبحث"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = g.muted,
                                    modifier = Modifier.padding(8.dp),
                                )
                            } else {
                                displayedBlobs.forEach { blob ->
                                    val isChecked = blob.path in selectedPaths
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Checkbox(
                                            checked = isChecked,
                                            onCheckedChange = { checked ->
                                                selectedPaths = if (checked) selectedPaths + blob.path else selectedPaths - blob.path
                                            },
                                        )
                                        Text(
                                            text = "📄 ${blob.path}",
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = AlaisaiMonoFontFamily),
                                            color = g.text,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable { openBlobForPreview(blob) },
                                        )
                                        Text(
                                            text = GitFlashTreeHelper.formatSize(blob.sizeBytes),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = g.muted,
                                        )
                                        AlaisaiPillButton(
                                            text = "👁",
                                            onClick = { openBlobForPreview(blob) },
                                        )
                                        AlaisaiPillButton(
                                            text = "🗑",
                                            enabled = !busy,
                                            onClick = { deleteTarget = blob },
                                            containerColor = g.dangerBtn.copy(alpha = 0.2f),
                                            contentColor = g.danger,
                                            borderColor = g.dangerBtn.copy(alpha = 0.6f),
                                        )
                                    }
                                }
                            }
                        } else if (visibleChildren.isEmpty() && !loading) {
                            Text(
                                text = tr("المجلد فارغ أو اتصل بالمستودع أولاً."),
                                style = MaterialTheme.typography.bodySmall,
                                color = g.muted,
                                modifier = Modifier.padding(8.dp),
                            )
                        } else {
                            visibleChildren.forEach { child ->
                                val folderDesc = if (child.isDirectory) {
                                    GitFlashTreeHelper.descendantPathsUnder(blobs, child.fullPath)
                                } else {
                                    emptySet()
                                }
                                val selectedInFolder = if (child.isDirectory) folderDesc.count { it in selectedPaths } else 0
                                val isChecked = if (child.isDirectory) {
                                    folderDesc.isNotEmpty() && selectedInFolder == folderDesc.size
                                } else {
                                    child.fullPath in selectedPaths
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            selectedPaths = if (child.isDirectory) {
                                                GitFlashTreeHelper.toggleFolderSelection(selectedPaths, blobs, child.fullPath)
                                            } else {
                                                if (checked) selectedPaths + child.fullPath else selectedPaths - child.fullPath
                                            }
                                        },
                                    )
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable {
                                                if (child.isDirectory) {
                                                    currentDir = child.fullPath
                                                } else {
                                                    openBlobForPreview(
                                                        GitTreeBlobEntry(
                                                            path = child.fullPath,
                                                            sha = child.sha,
                                                            sizeBytes = child.sizeBytes,
                                                        ),
                                                    )
                                                }
                                            }
                                            .padding(vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = if (child.isDirectory) "📁 ${child.name}" else "📄 ${child.name}",
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = if (child.isDirectory) FontWeight.Bold else FontWeight.Normal,
                                            ),
                                            color = g.text,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = if (child.isDirectory) {
                                                if (selectedInFolder > 0) "$selectedInFolder/${child.childCount}" else "${child.childCount} عنصر"
                                            } else {
                                                GitFlashTreeHelper.formatSize(child.sizeBytes)
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (child.isDirectory && selectedInFolder > 0) g.accent else g.muted,
                                        )
                                    }
                                    if (!child.isDirectory) {
                                        val entry = GitTreeBlobEntry(child.fullPath, child.sha, child.sizeBytes)
                                        AlaisaiPillButton(
                                            text = "✏️",
                                            enabled = !busy,
                                            onClick = {
                                                renameTarget = entry
                                                renameNewPath = entry.path
                                            },
                                        )
                                        AlaisaiPillButton(
                                            text = "🗑",
                                            enabled = !busy,
                                            onClick = { deleteTarget = entry },
                                            containerColor = g.dangerBtn.copy(alpha = 0.2f),
                                            contentColor = g.danger,
                                            borderColor = g.dangerBtn.copy(alpha = 0.6f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 5. Collapsible RepoAddons Mirror Section (closed by default)
                item {
                    AlaisaiPanel(contentPadding = 12.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showAddonsSection = !showAddonsSection },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (showAddonsSection) "▾ ${tr("🧩 مرآة الإضافات (addons/)")}" else "▸ ${tr("🧩 مرآة الإضافات (addons/)")}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = g.accent,
                            )
                            Text(
                                text = if (showAddonsSection) tr("إخفاء") else tr("عرض"),
                                style = MaterialTheme.typography.labelSmall,
                                color = g.muted,
                            )
                        }
                        if (showAddonsSection) {
                            Surface(
                                color = g.warn.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, g.warn),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = tr("⚠️ تحذير أمني قبل نشر مجلد addons/"),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = g.text,
                                    )
                                    Text(
                                        text = tr("على عكس النسخة الاحتياطية المشفّرة (alaisai-backup v2)، تُرفع ملفات الإضافات في مجلد addons/<name>/ كنص عادي غير مشفّر على GitHub. لا تنشر إضافات تحتوي أسراراً أو مفاتيح."),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = g.text,
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { plainTextRiskAccepted = !plainTextRiskAccepted },
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Checkbox(
                                            checked = plainTextRiskAccepted,
                                            onCheckedChange = { plainTextRiskAccepted = it },
                                        )
                                        Text(
                                            text = tr("أدرك ذلك وأوافق على النشر غير المشفّر داخل addons/"),
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                            color = g.text,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        AlaisaiPillButton(
                                            text = if (busy) tr("جاري التنفيذ...") else tr("📤 نشر الإضافات المحلية"),
                                            enabled = plainTextRiskAccepted && !busy && !loading && effectiveRef != null,
                                            onClick = {
                                                val ref = effectiveRef ?: return@AlaisaiPillButton
                                                val token = activeToken()
                                                if (token.isNullOrBlank()) {
                                                    errorText = "رمز PAT غير متوفر."
                                                } else {
                                                    scope.launch {
                                                        busy = true
                                                        errorText = null
                                                        try {
                                                            val cfg = GitHubSyncConfig(
                                                                owner = ref.owner,
                                                                repo = ref.repo,
                                                                branch = ref.branch,
                                                                mirrorAddons = true,
                                                                plainTextAddonsRiskAcknowledged = plainTextRiskAccepted,
                                                                addonShas = viewModel.loadAddonShas(),
                                                            )
                                                            val res = withContext(Dispatchers.IO) {
                                                                val locals = viewModel.loadLocalAddonsForMirror()
                                                                mirrorEngine.mirrorToRemote(cfg, token, locals)
                                                            }
                                                            viewModel.saveAddonShas(res.updatedTrackedShas)
                                                            val warnNote = if (res.warnings.isNotEmpty()) {
                                                                " · تحذيرات: ${res.warnings.joinToString(" / ")}"
                                                            } else {
                                                                ""
                                                            }
                                                            statusText = if (res.committed) {
                                                                "تمت المزامنة: رفع ${res.wroteCount}، حذف ${res.removedCount}$warnNote"
                                                            } else {
                                                                "كل الإضافات المحلية مطابقة للمستودع$warnNote"
                                                            }
                                                            appendLog("ok", statusText)
                                                            refreshTree(ref, token)
                                                        } catch (t: Throwable) {
                                                            errorText = AlaisaiErrorFormatter.formatThrowable(t, "فشلت مزامنة addons/")
                                                        } finally {
                                                            busy = false
                                                        }
                                                    }
                                                }
                                            },
                                            containerColor = g.accent,
                                            contentColor = g.accentInk,
                                            borderColor = g.accent,
                                            modifier = Modifier.weight(1f),
                                        )
                                        AlaisaiPillButton(
                                            text = tr("↻ فحص"),
                                            enabled = !busy && !loading && effectiveRef != null,
                                            onClick = { scope.launch { refreshTree() } },
                                        )
                                    }
                                    Text(
                                        text = "${tr("الإضافات المحلية المحفوظة:")} ${localAddons.size} · ${tr("الإضافات المكتشفة بالمستودع:")} ${scanItems.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = g.muted,
                                    )
                                }
                            }
                            if (scanItems.isEmpty()) {
                                Text(
                                    text = tr("لا توجد إضافات داخل مجلد addons/ في هذا المستودع حتى الآن."),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = g.muted,
                                )
                            } else {
                                scanItems.forEach { item ->
                                    val badgeColor = when (item.state) {
                                        RepoAddonSyncState.CURRENT -> g.success
                                        RepoAddonSyncState.NEW, RepoAddonSyncState.UPDATE -> g.accent
                                        RepoAddonSyncState.LOCAL_NEWER -> g.warn
                                        RepoAddonSyncState.CONFLICT, RepoAddonSyncState.GONE -> g.danger
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "🧩 ${item.name}",
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                                color = g.text,
                                            )
                                            Text(
                                                text = "${GitFlashTreeHelper.syncStateLabelAr(item.state)} · ${item.remoteFiles.size} ${tr("ملف")}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = badgeColor,
                                            )
                                        }
                                        if (item.state == RepoAddonSyncState.NEW || item.state == RepoAddonSyncState.UPDATE) {
                                            AlaisaiPillButton(
                                                text = tr("تنزيل وتحقق"),
                                                enabled = !busy,
                                                onClick = { downloadRemoteAddon(item) },
                                                containerColor = g.accent,
                                                contentColor = g.accentInk,
                                                borderColor = g.accent,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Preview / Edit Dialog
    val activeBlob = openedBlob
    if (activeBlob != null) {
        Dialog(
            onDismissRequest = { openedBlob = null },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { openedBlob = null }
                    .padding(12.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                    Text(
                        text = activeBlob.path,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFamily = AlaisaiMonoFontFamily,
                        ),
                        color = g.text,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (openedBinarySize != null) {
                        Text(
                            text = "${tr("ملف ثنائي أو يتجاوز حد العرض المباشر (1 م.ب) — الحجم:")} ${GitFlashTreeHelper.formatSize(openedBinarySize!!.toLong())}",
                            style = MaterialTheme.typography.bodySmall,
                            color = g.muted,
                        )
                    } else {
                        AlaisaiFieldInput(
                            value = openedText,
                            onValueChange = { openedText = it },
                            placeholder = if (busy) tr("جاري تحميل المحتوى...") else tr("محتوى الملف"),
                            singleLine = false,
                            minLines = 8,
                            modifier = Modifier.heightIn(max = 260.dp),
                        )
                        AlaisaiFieldInput(
                            value = editCommitMessage,
                            onValueChange = { editCommitMessage = it },
                            placeholder = tr("رسالة الـ commit"),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (openedBinarySize == null) {
                            AlaisaiPillButton(
                                text = tr("حفظ (Commit)"),
                                enabled = !busy,
                                onClick = {
                                    runCatching {
                                        GitFlashTreeHelper.buildSingleTextUpsertCommit(gitFlash, activeBlob.path, openedText)
                                    }.onSuccess { entry ->
                                        openedBlob = null
                                        scope.launch {
                                            executeAtomicCommit(listOf(entry), editCommitMessage, "تم حفظ التعديل ذرّياً")
                                        }
                                    }.onFailure { err ->
                                        errorText = AlaisaiErrorFormatter.formatThrowable(err)
                                    }
                                },
                                containerColor = g.accent,
                                contentColor = g.accentInk,
                                borderColor = g.accent,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        AlaisaiPillButton(
                            text = tr("إعادة تسمية"),
                            enabled = !busy,
                            onClick = {
                                renameTarget = activeBlob
                                renameNewPath = activeBlob.path
                                openedBlob = null
                            },
                        )
                        AlaisaiPillButton(
                            text = tr("حذف"),
                            enabled = !busy,
                            onClick = {
                                deleteTarget = activeBlob
                                openedBlob = null
                            },
                            containerColor = g.dangerBtn,
                            contentColor = g.toolbarInk,
                            borderColor = g.dangerBtn,
                        )
                    }
                    AlaisaiPillButton(
                        text = tr("إغلاق"),
                        onClick = { openedBlob = null },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }

    // Create New File Dialog
    if (showNewFileDialog) {
        Dialog(
            onDismissRequest = { showNewFileDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { showNewFileDialog = false }
                    .padding(12.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                    Text(tr("إنشاء ملف جديد في المستودع"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
                    AlaisaiFieldInput(
                        value = newFilePath,
                        onValueChange = { newFilePath = it },
                        placeholder = tr("مثال: docs/notes.md"),
                    )
                    AlaisaiFieldInput(
                        value = newFileContent,
                        onValueChange = { newFileContent = it },
                        placeholder = tr("محتوى الملف النصي..."),
                        singleLine = false,
                        minLines = 5,
                        modifier = Modifier.heightIn(max = 200.dp),
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr("رفع وإنشاء"),
                            enabled = newFilePath.isNotBlank() && !busy,
                            onClick = {
                                runCatching {
                                    GitFlashTreeHelper.buildSingleTextUpsertCommit(gitFlash, newFilePath, newFileContent)
                                }.onSuccess { entry ->
                                    val pathCopy = entry.path
                                    showNewFileDialog = false
                                    scope.launch {
                                        executeAtomicCommit(listOf(entry), "Alaisai: إضافة $pathCopy", "تم إنشاء $pathCopy ذرّياً")
                                    }
                                }.onFailure { err ->
                                    errorText = AlaisaiErrorFormatter.formatThrowable(err)
                                }
                            },
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(text = tr("إلغاء"), onClick = { showNewFileDialog = false })
                    }
                }
            }
        }
    }

    // Rename / Move Dialog
    val rTarget = renameTarget
    if (rTarget != null) {
        Dialog(
            onDismissRequest = { renameTarget = null },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { renameTarget = null }
                    .padding(12.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                    Text(tr("إعادة تسمية / نقل الملف"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
                    AlaisaiFieldInput(
                        value = renameNewPath,
                        onValueChange = { renameNewPath = it },
                        placeholder = tr("المسار الجديد داخل المستودع"),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr("نقل ذرّي"),
                            enabled = renameNewPath.isNotBlank() && renameNewPath.trim() != rTarget.path && !busy,
                            onClick = {
                                runCatching {
                                    GitFlashTreeHelper.buildRenameCommit(gitFlash, rTarget.path, renameNewPath, rTarget.sha)
                                }.onSuccess { entries ->
                                    val oldP = rTarget.path
                                    val newP = renameNewPath.trim()
                                    renameTarget = null
                                    scope.launch {
                                        executeAtomicCommit(entries, "Alaisai: نقل $oldP إلى $newP", "تم نقل الملف ذرّياً")
                                    }
                                }.onFailure { err ->
                                    errorText = AlaisaiErrorFormatter.formatThrowable(err)
                                }
                            },
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(text = tr("إلغاء"), onClick = { renameTarget = null })
                    }
                }
            }
        }
    }

    // Delete Single File Confirmation Dialog
    val dTarget = deleteTarget
    if (dTarget != null) {
        Dialog(
            onDismissRequest = { deleteTarget = null },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { deleteTarget = null }
                    .padding(12.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                    Text(tr("تأكيد حذف الملف من المستودع"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.danger)
                    Text(
                        text = "${tr("سيُحذف المسار التالي في commit ذرّي واحد (دون force-push):")}\n${dTarget.path}",
                        style = MaterialTheme.typography.bodySmall,
                        color = g.text,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr("تأكيد الحذف"),
                            enabled = !busy,
                            onClick = {
                                runCatching {
                                    GitFlashTreeHelper.buildDeleteCommit(gitFlash, dTarget.path)
                                }.onSuccess { entry ->
                                    deleteTarget = null
                                    scope.launch {
                                        executeAtomicCommit(listOf(entry), "Alaisai: حذف ${entry.path}", "تم حذف الملف ذرّياً")
                                    }
                                }.onFailure { err ->
                                    errorText = AlaisaiErrorFormatter.formatThrowable(err)
                                }
                            },
                            containerColor = g.dangerBtn,
                            contentColor = g.toolbarInk,
                            borderColor = g.dangerBtn,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(text = tr("إلغاء"), onClick = { deleteTarget = null })
                    }
                }
            }
        }
    }

    // Batch Delete Confirmation Dialog
    if (showBatchDeleteConfirm && selectedPaths.isNotEmpty()) {
        Dialog(
            onDismissRequest = { showBatchDeleteConfirm = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { showBatchDeleteConfirm = false }
                    .padding(12.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                    Text(
                        text = "${tr("تأكيد حذف المحدد")} (${selectedPaths.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.danger,
                    )
                    Text(
                        text = tr("سيُحذف كل ملف محدد في commit ذرّي واحد (دون force-push)."),
                        style = MaterialTheme.typography.bodySmall,
                        color = g.text,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr("تأكيد الحذف"),
                            enabled = !busy,
                            onClick = {
                                val entries = selectedPaths.map { p -> GitFlashCommitEntry(path = p, sha = null) }
                                showBatchDeleteConfirm = false
                                scope.launch {
                                    executeAtomicCommit(entries, "Alaisai: حذف ${entries.size} ملف", "تم حذف ${entries.size} ملف ذرّياً")
                                }
                            },
                            containerColor = g.dangerBtn,
                            contentColor = g.toolbarInk,
                            borderColor = g.dangerBtn,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(text = tr("إلغاء"), onClick = { showBatchDeleteConfirm = false })
                    }
                }
            }
        }
    }

    // Diff / Sync Preview Dialog
    val syncState = pendingSync
    val syncRef = effectiveRef
    if (syncState != null && syncRef != null) {
        val deltaPaths = remember(syncState) {
            (syncState.comparison.newFiles + syncState.comparison.changedFiles).map { it.relativePath }.toSet()
        }
        Dialog(
            onDismissRequest = { pendingSync = null },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { pendingSync = null }
                    .padding(12.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                    Text(
                        text = tr("🔍 نتيجة المطابقة مع الوجهة"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    Text(
                        text = "${tr("جديد")}: ${syncState.comparison.newFiles.size} • ${tr("مختلف")}: ${syncState.comparison.changedFiles.size} • ${tr("مطابق")}: ${syncState.comparison.sameFiles.size} • ${tr("زائد")}: ${syncState.comparison.extraRemoteFiles.size}",
                        style = MaterialTheme.typography.bodySmall,
                        color = g.text,
                    )
                    if (syncState.skippedFromCheckpoint > 0) {
                        Text(
                            text = "${tr("♻️ مستثنى تلقائياً من سجل التقدم المحفوظ:")} ${syncState.skippedFromCheckpoint}",
                            style = MaterialTheme.typography.labelSmall,
                            color = g.accent,
                        )
                    }
                    if (syncState.comparison.extraRemoteFiles.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { mirrorDeleteExtra = !mirrorDeleteExtra },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = mirrorDeleteExtra, onCheckedChange = { mirrorDeleteExtra = it })
                            Text(
                                text = tr("حذف الزائد من الوجهة لتصبح مطابقة للمجلد تماماً"),
                                style = MaterialTheme.typography.bodySmall,
                                color = g.text,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiPillButton(
                            text = "${tr("رفع الجديد والمختلف")} (${deltaPaths.size})",
                            enabled = !busy && (deltaPaths.isNotEmpty() || (mirrorDeleteExtra && syncState.comparison.extraRemoteFiles.isNotEmpty())),
                            onClick = {
                                val tok = activeToken() ?: return@AlaisaiPillButton
                                val toSend = syncState.allEntries.filter { it.relativePath in deltaPaths }
                                val toDel = if (mirrorDeleteExtra) syncState.comparison.extraRemoteFiles.map { it.path } else emptyList()
                                val cleanRoot = syncState.rootPrefix
                                pendingSync = null
                                scope.launch {
                                    executeChunkedUpload(syncRef, tok, toSend, toDel, cleanRoot)
                                }
                            },
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = "${tr("رفع الكل")} (${syncState.allEntries.size})",
                            enabled = !busy,
                            onClick = {
                                val tok = activeToken() ?: return@AlaisaiPillButton
                                val toSend = syncState.allEntries
                                val toDel = if (mirrorDeleteExtra) syncState.comparison.extraRemoteFiles.map { it.path } else emptyList()
                                val cleanRoot = syncState.rootPrefix
                                pendingSync = null
                                scope.launch {
                                    executeChunkedUpload(syncRef, tok, toSend, toDel, cleanRoot)
                                }
                            },
                        )
                    }
                    AlaisaiPillButton(
                        text = tr("إلغاء"),
                        onClick = { pendingSync = null },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
