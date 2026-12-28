package io.github.bakil309275.alaisai.ui

import android.net.Uri
import android.provider.OpenableColumns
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
import io.github.bakil309275.alaisai.feature.addons.AddonPackageDto
import io.github.bakil309275.alaisai.feature.addons.AddonPackageFileDto
import io.github.bakil309275.alaisai.feature.addons.AddonPackageValidator
import io.github.bakil309275.alaisai.feature.addons.AddonStoreSaveResult
import io.github.bakil309275.alaisai.feature.sync.GitFlashBlobPreview
import io.github.bakil309275.alaisai.feature.sync.GitFlashCommitEntry
import io.github.bakil309275.alaisai.feature.sync.GitFlashEngine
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private enum class GitFlashDest(val label: String) {
    GITHUB("⚡ GitHub"),
    CLOUD("☁️ سحابة العيسائي"),
}

private enum class GitFlashTab(val label: String) {
    FILES("📁 مستودع GitFlash"),
    ADDONS("🧩 مرآة الإضافات (addons/)"),
}

/**
 * Native Arabic RTL GitFlash repository manager + RepoAddons plaintext mirror screen.
 *
 * Parity with `src/gitflash.js` and `src/repo-addons.js`:
 * - Atomic Git Data API commits (`force = false`) via [GitFlashEngine] + [OkHttpGitHubHttpTransport].
 * - PAT read strictly in-memory from Keystore/Tink via [AlaisaiWorkspaceViewModel.getGithubPatForSession].
 * - Folder-by-folder browsing, path search, 1 MB UTF-8 preview/editor, create/rename/delete commits.
 * - RepoAddons scan across all 6 states with mandatory **unchecked-by-default** plaintext risk gate.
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
    val transport = remember { OkHttpGitHubHttpTransport() }
    val gitFlash = remember(transport) { GitFlashEngine(transport) }
    val mirrorEngine = remember(gitFlash) { RepoAddonsMirrorEngine(gitFlash) }
    val json = remember { Json { ignoreUnknownKeys = true; encodeDefaults = true } }

    val parsedRepo = remember(state.syncRepo) { SyncConfigHelper.parseOwnerRepo(state.syncRepo) }
    val repoRef = remember(parsedRepo, state.syncBranch) {
        parsedRepo?.let { (owner, repo) ->
            GitFlashRepoRef(owner = owner, repo = repo, branch = state.syncBranch.ifBlank { "main" })
        }
    }

    var activeDest by remember { mutableStateOf(GitFlashDest.GITHUB) }
    var activeTab by remember { mutableStateOf(GitFlashTab.FILES) }
    var loading by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    var blobs by remember { mutableStateOf<List<GitTreeBlobEntry>>(emptyList()) }
    var truncated by remember { mutableStateOf(false) }
    var currentDir by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var showFlatTree by remember { mutableStateOf(false) }

    // File editor / preview dialog state
    var openedBlob by remember { mutableStateOf<GitTreeBlobEntry?>(null) }
    var openedText by remember { mutableStateOf("") }
    var openedBinarySize by remember { mutableStateOf<Int?>(null) }
    var commitMessage by remember { mutableStateOf("Alaisai: تحديث ملف عبر GitFlash") }
    var showNewFileDialog by remember { mutableStateOf(false) }
    var newFilePath by remember { mutableStateOf("") }
    var newFileContent by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<GitTreeBlobEntry?>(null) }
    var renameNewPath by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<GitTreeBlobEntry?>(null) }

    // RepoAddons Mirror state
    var localAddons by remember { mutableStateOf<List<MirrorLocalAddon>>(emptyList()) }
    var scanItems by remember { mutableStateOf<List<RepoAddonScanItem>>(emptyList()) }
    var plainTextRiskAccepted by remember { mutableStateOf(false) }

    fun recomputeAddonScan(tree: List<GitTreeBlobEntry>, locals: List<MirrorLocalAddon>) {
        val tracked = viewModel.loadAddonShas()
        scanItems = mirrorEngine.classifyRemoteAddons(
            remoteTree = tree,
            localAddons = locals,
            trackedShas = tracked,
        )
    }

    suspend fun refreshTree() {
        val ref = repoRef
        val token = viewModel.getGithubPatForSession()
        if (ref == null || token.isNullOrBlank()) {
            errorText = "اضبط اسم المستودع (owner/repo) ورمز GitHub PAT أولاً من تبويب المزامنة."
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
            recomputeAddonScan(snap.blobs, locals)
            statusText = "تم تحميل ${snap.blobs.size} ملفاً من ${ref.owner}/${ref.repo}@${ref.branch}" +
                if (snap.truncated) " (الشجرة مقتطعة)" else ""
        } catch (t: Throwable) {
            errorText = AlaisaiErrorFormatter.formatThrowable(t, "تعذّر جلب شجرة المستودع")
        } finally {
            loading = false
        }
    }

    suspend fun executeAtomicCommit(entries: List<GitFlashCommitEntry>, message: String, successNote: String) {
        val ref = repoRef
        val token = viewModel.getGithubPatForSession()
        if (ref == null || token.isNullOrBlank()) {
            errorText = "رمز GitHub PAT أو المستودع غير مهيّأ."
            return
        }
        busy = true
        errorText = null
        try {
            val res = withContext(Dispatchers.IO) {
                gitFlash.commitAtomic(ref, token, entries, message.ifBlank { "Alaisai: تحديث عبر GitFlash" })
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
            if (res.committed) {
                refreshTree()
            }
        } catch (t: Throwable) {
            errorText = AlaisaiErrorFormatter.formatThrowable(t, "تعذّر تنفيذ commit الذرّي")
        } finally {
            busy = false
        }
    }

    fun openBlobForPreview(blob: GitTreeBlobEntry) {
        val ref = repoRef ?: return
        val token = viewModel.getGithubPatForSession() ?: return
        openedBlob = blob
        openedText = ""
        openedBinarySize = null
        commitMessage = "Alaisai: تعديل ${blob.path}"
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
        val ref = repoRef ?: return
        val token = viewModel.getGithubPatForSession() ?: return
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
        if (uris.isNotEmpty() && repoRef != null && !busy) {
            scope.launch {
                busy = true
                errorText = null
                try {
                    val entries = withContext(Dispatchers.IO) {
                        val built = ArrayList<GitFlashCommitEntry>(uris.size)
                        for (uri in uris) {
                            val name = runCatching {
                                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                                    if (c.moveToFirst()) c.getString(0) else null
                                }
                            }.getOrNull()?.takeIf { it.isNotBlank() }
                                ?: uri.lastPathSegment.orEmpty().substringAfterLast('/').ifBlank { "file" }
                            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: continue
                            val targetPath = if (currentDir.isBlank()) name else "$currentDir/$name"
                            val cleanPath = targetPath.trim()
                            if (!gitFlash.isValidRepoPath(cleanPath)) {
                                throw IllegalArgumentException("مسار الملف غير صالح: $cleanPath")
                            }
                            built.add(
                                GitFlashCommitEntry(
                                    path = cleanPath,
                                    base64Content = Base64.encodeToString(rawBytes, Base64.NO_WRAP),
                                ),
                            )
                        }
                        built
                    }
                    if (entries.isNotEmpty()) {
                        executeAtomicCommit(
                            entries = entries,
                            message = "Alaisai: رفع ${entries.size} ملف عبر GitFlash",
                            successNote = "تم رفع ${entries.size} ملف ذرّياً",
                        )
                    } else {
                        errorText = "تعذّرت قراءة الملفات المحددة."
                    }
                } catch (t: Throwable) {
                    errorText = AlaisaiErrorFormatter.formatThrowable(t, "تعذّر رفع الملفات")
                } finally {
                    busy = false
                }
            }
        }
    }

    LaunchedEffect(statusText) {
        if (statusText.isNotBlank()) {
            delay(4_000L)
            statusText = ""
        }
    }

    LaunchedEffect(repoRef, state.hasGithubPat) {
        if (repoRef != null && state.hasGithubPat) {
            refreshTree()
        }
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

    BackHandler(enabled = currentDir.isNotEmpty() || searchQuery.isNotEmpty() || activeDest == GitFlashDest.CLOUD) {
        when {
            searchQuery.isNotEmpty() -> searchQuery = ""
            currentDir.isNotEmpty() -> currentDir = GitFlashTreeHelper.parentDirectory(currentDir)
            activeDest == GitFlashDest.CLOUD -> activeDest = GitFlashDest.GITHUB
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(g.panel),
    ) {
        AlaisaiWindowToolbar(
            title = "🗂 ${tr("مستكشف GitFlash")}",
            onClose = onClose,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GitFlashDest.entries.forEach { dest ->
                val selected = dest == activeDest
                AlaisaiPillButton(
                    text = tr(dest.label),
                    onClick = { activeDest = dest },
                    containerColor = if (selected) g.accent else g.glass,
                    contentColor = if (selected) g.accentInk else g.text,
                    borderColor = if (selected) g.accent else g.border,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        HorizontalDivider(color = g.border)

        if (activeDest == GitFlashDest.CLOUD) {
            GitFlashCloudPanel(
                viewModel = viewModel,
                modifier = Modifier.weight(1f),
            )
        } else if (repoRef == null || !state.hasGithubPat) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiPanel(contentPadding = 18.dp) {
                    Text(
                        text = tr("مزامنة GitHub غير مهيّأة بعد"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    Text(
                        text = tr("يلزم حفظ اسم المستودع (owner/repo) ورمز الوصول الشخصي (PAT) مشفّراً في لوحة الإدارة > المزامنة قبل إدارة الملفات عبر GitFlash."),
                        style = MaterialTheme.typography.bodySmall,
                        color = g.muted,
                    )
                    AlaisaiPillButton(
                        text = tr("فتح إعدادات المزامنة"),
                        onClick = onOpenSyncSettings,
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(GitFlashTab.entries) { tab ->
                    val selected = tab == activeTab
                    Surface(
                        color = if (selected) g.accent else g.glass,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (selected) g.accent else g.border),
                        modifier = Modifier.clickable { activeTab = tab },
                    ) {
                        Text(
                            text = tr(tab.label),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (selected) g.accentInk else g.text,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }
            HorizontalDivider(color = g.border)

            // Status / Error banner
            if (errorText != null || statusText.isNotBlank()) {
                val isErr = errorText != null
                Surface(
                    color = if (isErr) g.danger.copy(alpha = 0.14f) else g.success.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, if (isErr) g.danger else g.success),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = errorText ?: statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = g.text,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }

            when (activeTab) {
                GitFlashTab.FILES -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            AlaisaiPillButton(
                                text = if (loading) tr("جاري التحميل...") else tr("↻ تحديث"),
                                enabled = !loading && !busy,
                                onClick = { scope.launch { refreshTree() } },
                            )
                            AlaisaiPillButton(
                                text = if (showFlatTree) tr("طيّ الكل") else tr("فتح الكل"),
                                enabled = blobs.isNotEmpty(),
                                onClick = { showFlatTree = !showFlatTree },
                            )
                            AlaisaiPillButton(
                                text = tr("+ ملف"),
                                enabled = !busy,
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
                                text = tr("+ رفع ملفات"),
                                enabled = !busy && !loading,
                                onClick = { uploadFilesLauncher.launch(arrayOf("*/*")) },
                                containerColor = g.panel2,
                                contentColor = g.accent,
                                borderColor = g.accent.copy(alpha = 0.5f),
                            )
                        }

                        AlaisaiFieldInput(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = tr("ابحث عن مسار ملف داخل المستودع..."),
                        )

                        if (searchQuery.isBlank()) {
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

                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            contentPadding = PaddingValues(bottom = 16.dp),
                        ) {
                            if (searchQuery.isNotBlank()) {
                                if (searchResults.isEmpty()) {
                                    item {
                                        Text(
                                            text = tr("لا توجد ملفات مطابقة للبحث"),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = g.muted,
                                            modifier = Modifier.padding(16.dp),
                                        )
                                    }
                                } else {
                                    items(searchResults, key = { it.path }) { blob ->
                                        AlaisaiPanel(
                                            contentPadding = 12.dp,
                                            modifier = Modifier.clickable { openBlobForPreview(blob) },
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = "📄 ${blob.path}",
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontFamily = AlaisaiMonoFontFamily,
                                                    ),
                                                    color = g.text,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                Text(
                                                    text = GitFlashTreeHelper.formatSize(blob.sizeBytes),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = g.muted,
                                                )
                                            }
                                        }
                                    }
                                }
                            } else if (showFlatTree && blobs.isNotEmpty()) {
                                items(blobs, key = { "flat_${it.path}" }) { blob ->
                                    AlaisaiPanel(
                                        contentPadding = 12.dp,
                                        modifier = Modifier.clickable { openBlobForPreview(blob) },
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = "📄 ${blob.path}",
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontFamily = AlaisaiMonoFontFamily,
                                                ),
                                                color = g.text,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Text(
                                                text = GitFlashTreeHelper.formatSize(blob.sizeBytes),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = g.muted,
                                            )
                                        }
                                    }
                                }
                            } else if (visibleChildren.isEmpty() && !loading) {
                                item {
                                    Text(
                                        text = tr("المجلد فارغ أو لم يُحمَّل بعد."),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = g.muted,
                                        modifier = Modifier.padding(16.dp),
                                    )
                                }
                            } else {
                                items(visibleChildren, key = { it.fullPath }) { child ->
                                    AlaisaiPanel(
                                        contentPadding = 12.dp,
                                        modifier = Modifier.clickable {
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
                                        },
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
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
                                                    "${child.childCount} عنصر"
                                                } else {
                                                    GitFlashTreeHelper.formatSize(child.sizeBytes)
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = g.muted,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                GitFlashTab.ADDONS -> {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        item {
                            AlaisaiPanel(
                                backgroundColor = g.warn.copy(alpha = 0.14f),
                                borderColor = g.warn,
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
                                        enabled = plainTextRiskAccepted && !busy && !loading,
                                        onClick = {
                                            val token = viewModel.getGithubPatForSession()
                                            if (token.isNullOrBlank()) {
                                                errorText = "رمز PAT غير متوفر."
                                            } else {
                                                scope.launch {
                                                    busy = true
                                                    errorText = null
                                                    try {
                                                        val cfg = GitHubSyncConfig(
                                                            owner = repoRef.owner,
                                                            repo = repoRef.repo,
                                                            branch = repoRef.branch,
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
                                                        refreshTree()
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
                                        enabled = !busy && !loading,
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
                            item {
                                AlaisaiPanel {
                                    Text(
                                        text = tr("لا توجد إضافات داخل مجلد addons/ في هذا المستودع حتى الآن."),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = g.muted,
                                    )
                                }
                            }
                        } else {
                            items(scanItems, key = { it.name }) { item ->
                                val badgeColor = when (item.state) {
                                    RepoAddonSyncState.CURRENT -> g.success
                                    RepoAddonSyncState.NEW, RepoAddonSyncState.UPDATE -> g.accent
                                    RepoAddonSyncState.LOCAL_NEWER -> g.warn
                                    RepoAddonSyncState.CONFLICT, RepoAddonSyncState.GONE -> g.danger
                                }
                                AlaisaiPanel(contentPadding = 12.dp) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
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
            properties = DialogProperties(usePlatformDefaultWidth = false),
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
                            value = commitMessage,
                            onValueChange = { commitMessage = it },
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
                                            executeAtomicCommit(listOf(entry), commitMessage, "تم حفظ التعديل ذرّياً")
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
            properties = DialogProperties(usePlatformDefaultWidth = false),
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
            properties = DialogProperties(usePlatformDefaultWidth = false),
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

    // Delete Confirmation Dialog
    val dTarget = deleteTarget
    if (dTarget != null) {
        Dialog(
            onDismissRequest = { deleteTarget = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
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
}
