package io.github.bakil309275.alaisai.ui

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.bakil309275.alaisai.core.design.component.AlaisaiDialogFrame
import io.github.bakil309275.alaisai.core.design.component.AlaisaiFieldInput
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPanel
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPillButton
import io.github.bakil309275.alaisai.core.design.theme.AlaisaiMonoFontFamily
import io.github.bakil309275.alaisai.core.design.theme.LocalAlaisaiGlass
import io.github.bakil309275.alaisai.core.design.util.tr
import io.github.bakil309275.alaisai.core.network.model.SafeUrlHelper
import io.github.bakil309275.alaisai.feature.sync.GitFlashTreeHelper
import io.github.bakil309275.alaisai.feature.sync.GitTreeBlobEntry
import io.github.bakil309275.alaisai.feature.sync.UploadProgressCheckpoint
import io.github.bakil309275.alaisai.feature.sync.cloud.AlaisaiCloudGitFlashEngine
import io.github.bakil309275.alaisai.feature.sync.cloud.CloudGitFlashConfig
import io.github.bakil309275.alaisai.feature.sync.cloud.CloudLocalFileEntry
import io.github.bakil309275.alaisai.feature.sync.cloud.CloudManifestDiff
import io.github.bakil309275.alaisai.feature.sync.cloud.CloudManifestFile
import io.github.bakil309275.alaisai.feature.sync.cloud.CloudProjectSummary
import io.github.bakil309275.alaisai.feature.sync.cloud.CloudUploadFileEntry
import io.github.bakil309275.alaisai.feature.sync.cloud.OkHttpCloudHttpTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

internal data class GitFlashLogLine(
    val time: String,
    val level: String, // "ok" | "warn" | "err" | "info"
    val message: String,
)

private data class PendingCloudSync(
    val allEntries: List<GitFlashPickedFile>,
    val skippedFromCheckpoint: Int,
    val diff: CloudManifestDiff,
    val rootPrefix: String,
)

/**
 * Shared scrollable dark monospace LTR log console with integrated upload progress bar.
 */
@Composable
internal fun GitFlashLogConsole(
    logs: List<GitFlashLogLine>,
    onClear: () -> Unit,
    uploading: Boolean = false,
    progress: Float = 0f,
    progressLabel: String = "",
    onCancel: (() -> Unit)? = null,
) {
    val g = LocalAlaisaiGlass.current
    if (logs.isEmpty() && !uploading) return
    val scrollState = rememberScrollState()
    LaunchedEffect(logs.size) {
        if (logs.isNotEmpty()) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }
    AlaisaiPanel(
        backgroundColor = Color(0xFF010409),
        borderColor = g.border,
        contentPadding = 10.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${tr("سجل العمليات")}${if (logs.isNotEmpty()) " (${logs.size})" else ""}",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = Color(0xFFE6EDF3),
            )
            if (logs.isNotEmpty()) {
                AlaisaiPillButton(
                    text = tr("مسح السجل"),
                    onClick = onClear,
                )
            }
        }
        if (uploading || progress > 0f) {
            val pct = (progress.coerceIn(0f, 1f) * 100f).toInt()
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = g.accent,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (progressLabel.isNotBlank()) "$progressLabel · $pct%" else "$pct%",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = AlaisaiMonoFontFamily),
                    color = Color(0xFF79C0FF),
                    modifier = Modifier.weight(1f),
                )
                if (uploading && onCancel != null) {
                    AlaisaiPillButton(
                        text = tr("⏹ إيقاف"),
                        onClick = onCancel,
                        containerColor = g.dangerBtn,
                        contentColor = g.toolbarInk,
                        borderColor = g.dangerBtn,
                    )
                }
            }
        }
        if (logs.isNotEmpty()) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp, max = 210.dp)
                        .verticalScroll(scrollState),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    logs.forEach { line ->
                        val color = when (line.level) {
                            "ok" -> Color(0xFF2EA043)
                            "warn" -> Color(0xFFE3B341)
                            "err" -> Color(0xFFF85149)
                            else -> Color(0xFF79C0FF)
                        }
                        Text(
                            text = "[${line.time}] ${line.message}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = AlaisaiMonoFontFamily),
                            color = color,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Shared saved-checkpoint banner for resumable chunked uploads on both GitHub and Alaisai Cloud.
 */
@Composable
internal fun GitFlashCheckpointBanner(
    checkpoint: UploadProgressCheckpoint,
    onClear: () -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    val pct = if (checkpoint.totalFiles > 0) {
        ((checkpoint.completedCount * 100f) / checkpoint.totalFiles).toInt().coerceIn(0, 100)
    } else {
        0
    }
    AlaisaiPanel(
        backgroundColor = g.accent.copy(alpha = 0.12f),
        borderColor = g.accent.copy(alpha = 0.7f),
        contentPadding = 12.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${tr("💾 تم حفظ التقدم:")} ${checkpoint.completedCount}/${checkpoint.totalFiles} ($pct%)",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = g.text,
                modifier = Modifier.weight(1f),
            )
            AlaisaiPillButton(
                text = tr("مسح التقدم"),
                onClick = onClear,
            )
        }
        val details = buildString {
            append(checkpoint.targetLabel)
            if (checkpoint.rootPath.isNotBlank()) append(" · /${checkpoint.rootPath}")
            if (checkpoint.totalChunks > 0) append(" · ${checkpoint.lastChunk}/${checkpoint.totalChunks}")
            checkpoint.lastCommitSha?.take(7)?.let { append(" · $it") }
        }
        Text(
            text = details,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = AlaisaiMonoFontFamily),
            color = g.muted,
        )
        Text(
            text = tr("أعد اختيار نفس المجلد أو الملفات لاستكمال ما تبقى تلقائياً دون إعادة رفع الملفات المحفوظة."),
            style = MaterialTheme.typography.labelSmall,
            color = g.text,
        )
        if (!checkpoint.errorMessage.isNullOrBlank()) {
            Text(
                text = checkpoint.errorMessage.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = g.warn,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Native Arabic RTL Alaisai Cloud backend panel inside [GitFlashWindow] with chunked batch upload,
 * persistent progress checkpoints (`UploadProgressStore`), diff preview, and batch delete.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GitFlashCloudPanel(
    viewModel: AlaisaiWorkspaceViewModel,
    modifier: Modifier = Modifier,
) {
    val g = LocalAlaisaiGlass.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val progressStore = remember { viewModel.getUploadProgressStore() }
    val transport = remember {
        OkHttpCloudHttpTransport(connectTimeoutSeconds = 20L, readTimeoutSeconds = 60L, writeTimeoutSeconds = 60L)
    }
    val engine = remember(transport) { AlaisaiCloudGitFlashEngine(transport) }
    val cancelFlag = remember { AtomicBoolean(false) }

    var cloudUrl by remember { mutableStateOf(AlaisaiCloudGitFlashEngine.DEFAULT_CLOUD_URL) }
    var cloudKey by remember { mutableStateOf("") }
    var connectedConfig by remember { mutableStateOf<CloudGitFlashConfig?>(null) }
    var accountEmail by remember { mutableStateOf("") }
    var projects by remember { mutableStateOf<List<CloudProjectSummary>>(emptyList()) }
    var projectQuery by remember { mutableStateOf("") }
    var selectedProject by remember { mutableStateOf<CloudProjectSummary?>(null) }
    var manifest by remember { mutableStateOf<List<CloudManifestFile>>(emptyList()) }
    var fileQuery by remember { mutableStateOf("") }
    var rootPath by remember { mutableStateOf("") }
    var stripRoot by remember { mutableStateOf(true) }
    var chunkSize by remember { mutableIntStateOf(AlaisaiCloudGitFlashEngine.DEFAULT_CHUNK_SIZE) }
    var chunkInput by remember { mutableStateOf(AlaisaiCloudGitFlashEngine.DEFAULT_CHUNK_SIZE.toString()) }
    var publishAfterUpload by remember { mutableStateOf(true) }
    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var currentDir by remember { mutableStateOf("") }
    var showFlatTree by remember { mutableStateOf(false) }

    var busy by remember { mutableStateOf(false) }
    var uploading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var progressLabel by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var downloadLinkText by remember { mutableStateOf<String?>(null) }
    var checkpoint by remember { mutableStateOf<UploadProgressCheckpoint?>(null) }
    val logs = remember { mutableStateListOf<GitFlashLogLine>() }

    var showCreateProjectDialog by remember { mutableStateOf(false) }
    var newProjectName by remember { mutableStateOf("") }
    var showUploadFileDialog by remember { mutableStateOf(false) }
    var uploadPath by remember { mutableStateOf("") }
    var uploadContent by remember { mutableStateOf("") }
    var pendingSync by remember { mutableStateOf<PendingCloudSync?>(null) }
    var mirrorDeleteExtra by remember { mutableStateOf(false) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }

    fun appendLog(level: String, msg: String) {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        logs.add(GitFlashLogLine(time = ts, level = level, message = msg))
        if (logs.size > 120) logs.removeAt(0)
    }

    fun targetLabelFor(proj: CloudProjectSummary?): String = proj?.slug?.ifBlank { proj.name }.orEmpty()

    fun refreshCheckpoint(proj: CloudProjectSummary? = selectedProject, root: String = rootPath) {
        val label = targetLabelFor(proj)
        checkpoint = if (label.isNotBlank()) {
            progressStore.findForTarget(UploadProgressCheckpoint.DEST_CLOUD, label, root)
        } else {
            null
        }
    }

    suspend fun loadProjectManifest(cfg: CloudGitFlashConfig, project: CloudProjectSummary) {
        busy = true
        errorText = null
        try {
            val files = engine.getManifest(cfg, project.id)
            manifest = files
            selectedPaths = emptySet()
            currentDir = ""
            statusText = "${project.name} · ${files.size} ملف"
            appendLog("info", "📂 ${project.name} (${files.size} ملف)")
            refreshCheckpoint(project, rootPath)
        } catch (err: Exception) {
            errorText = err.message ?: "تعذّر تحميل ملفات المشروع"
            appendLog("err", "❌ ${errorText.orEmpty()}")
        } finally {
            busy = false
        }
    }

    suspend fun connect(url: String, key: String) {
        val err = AlaisaiCloudGitFlashEngine.validateCloudConfig(url, key)
        if (err != null) {
            errorText = err
            return
        }
        val cfg = CloudGitFlashConfig(
            url = url.trim().trimEnd('/'),
            key = key.trim(),
            concurrency = chunkSize,
            publishAfterUpload = publishAfterUpload,
        )
        busy = true
        errorText = null
        try {
            val me = engine.checkAccount(cfg)
            val list = engine.listProjects(cfg)
            viewModel.saveCloudKeyForSession(cfg.key)
            connectedConfig = cfg
            accountEmail = me.email
            projects = list
            statusText = if (me.email.isNotBlank()) "✅ ${me.email}" else "✅ متصل"
            appendLog("ok", "✅ متصل بسحابة العيسائي (${list.size} مشروع)")
            val first = selectedProject?.let { cur -> list.firstOrNull { it.id == cur.id } } ?: list.firstOrNull()
            selectedProject = first
            if (first != null) {
                loadProjectManifest(cfg, first)
            }
        } catch (e: Exception) {
            errorText = e.message ?: "تعذّر الاتصال بسحابة العيسائي"
            appendLog("err", "❌ ${errorText.orEmpty()}")
        } finally {
            busy = false
        }
    }

    suspend fun executeCloudChunkedUpload(
        cfg: CloudGitFlashConfig,
        project: CloudProjectSummary,
        entries: List<GitFlashPickedFile>,
        extraToDelete: List<String>,
        targetRoot: String,
    ) {
        val targetLabel = targetLabelFor(project)
        val uploadEntries = entries.map { picked ->
            CloudUploadFileEntry(
                path = picked.relativePath,
                contentBase64 = AlaisaiCloudGitFlashEngine.encodeBase64(picked.bytes),
                rawSizeBytes = picked.bytes.size.toLong(),
            )
        }
        val existingCompleted = checkpoint?.completedCount ?: 0
        val overallTotal = existingCompleted + uploadEntries.size
        val safeChunk = chunkSize.coerceIn(1, AlaisaiCloudGitFlashEngine.MAX_CHUNK_SIZE)
        cancelFlag.set(false)
        busy = true
        uploading = true
        progress = 0.02f
        progressLabel = "0 / ${uploadEntries.size}"
        errorText = null
        try {
            appendLog("info", "📦 بدء رفع ${uploadEntries.size} ملف إلى ${project.name} (دفعات من $safeChunk)...")
            val res = engine.uploadFilesInChunks(
                cfg = cfg,
                projectId = project.id,
                files = uploadEntries,
                chunkSize = safeChunk,
                isCancelled = cancelFlag,
                onProgress = { done, total, chunkNo, totalChunks ->
                    progress = if (total > 0) done.toFloat() / total else 1f
                    progressLabel = "$done / $total (دفعة $chunkNo/$totalChunks)"
                },
                onBatchSaved = { chunkNo, totalChunks, savedPaths, skippedItems ->
                    if (savedPaths.isNotEmpty()) {
                        progressStore.recordBatchSaved(
                            dest = UploadProgressCheckpoint.DEST_CLOUD,
                            targetLabel = targetLabel,
                            rootPath = targetRoot,
                            chunkSize = safeChunk,
                            totalFiles = overallTotal,
                            newlySavedPaths = savedPaths,
                            lastChunk = chunkNo,
                            totalChunks = totalChunks,
                        )
                        refreshCheckpoint(project, targetRoot)
                    }
                    appendLog("ok", "✅ تم حفظ الدفعة $chunkNo/$totalChunks (${savedPaths.size} ملف)")
                    if (skippedItems.isNotEmpty()) {
                        appendLog("warn", "⚠️ تم تخطي ${skippedItems.size} ملف في الدفعة $chunkNo")
                    }
                },
            )
            when {
                res.cancelled -> {
                    progressStore.markStatus(
                        dest = UploadProgressCheckpoint.DEST_CLOUD,
                        targetLabel = targetLabel,
                        rootPath = targetRoot,
                        status = UploadProgressCheckpoint.STATUS_PAUSED,
                        errorMessage = "تم الإيقاف يدوياً عند ${res.savedCount}/${uploadEntries.size}",
                        totalFiles = overallTotal,
                        chunkSize = safeChunk,
                    )
                    refreshCheckpoint(project, targetRoot)
                    statusText = "⏹ تم الإيقاف — تم حفظ ${res.savedCount} ملف ويمكنك الاستئناف لاحقاً."
                    appendLog("warn", statusText)
                }
                res.failedAtChunk != null -> {
                    progressStore.markStatus(
                        dest = UploadProgressCheckpoint.DEST_CLOUD,
                        targetLabel = targetLabel,
                        rootPath = targetRoot,
                        status = UploadProgressCheckpoint.STATUS_FAILED,
                        errorMessage = res.errorMessage,
                        totalFiles = overallTotal,
                        chunkSize = safeChunk,
                    )
                    refreshCheckpoint(project, targetRoot)
                    errorText = "توقف الرفع عند الدفعة ${res.failedAtChunk}/${res.totalChunks} — تم حفظ ${res.savedCount} ملف بأمان."
                    appendLog("err", "❌ ${errorText.orEmpty()} (${res.errorMessage.orEmpty()})")
                }
                else -> {
                    if (res.skipped.isEmpty()) {
                        progressStore.clearForTarget(UploadProgressCheckpoint.DEST_CLOUD, targetLabel, targetRoot)
                        refreshCheckpoint(project, targetRoot)
                    }
                    if (extraToDelete.isNotEmpty()) {
                        val delCount = engine.deleteMany(cfg, project.id, extraToDelete, cancelFlag)
                        appendLog("ok", "🗑 حُذف $delCount ملف زائد من المشروع")
                    }
                    if (publishAfterUpload && (res.savedCount > 0 || extraToDelete.isNotEmpty())) {
                        appendLog("info", "🚀 نشر المشروع وفحص المراجع...")
                        runCatching { engine.publishProject(cfg, project.id, project.slug) }
                            .onSuccess { pub ->
                                appendLog("ok", "🌐 الرابط: ${pub.url}")
                                if (pub.missingAfterCheck.isEmpty()) {
                                    appendLog("ok", "🩺 الفحص: سليم")
                                } else {
                                    appendLog("warn", "🩺 مراجع ناقصة: ${pub.missingAfterCheck.size}")
                                }
                            }
                            .onFailure { err ->
                                appendLog("warn", "⚠️ تعذّر النشر: ${err.message.orEmpty()}")
                            }
                    }
                    statusText = "✅ اكتمل الرفع: ${res.savedCount} ملف في ${res.completedChunks} دفعة"
                    appendLog("ok", "🎉 $statusText")
                }
            }
            loadProjectManifest(cfg, project)
        } catch (err: Exception) {
            errorText = err.message ?: "تعذّر الرفع إلى سحابة العيسائي"
            appendLog("err", "❌ ${errorText.orEmpty()}")
        } finally {
            busy = false
            uploading = false
            progress = 0f
            progressLabel = ""
        }
    }

    suspend fun preparePickedFiles(picked: List<GitFlashPickedFile>) {
        val cfg = connectedConfig
        val proj = selectedProject
        if (cfg == null || proj == null) {
            errorText = "اتصل بالسحابة واختر مشروعاً أولاً."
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
            val label = targetLabelFor(proj)
            val savedCp = progressStore.findForTarget(UploadProgressCheckpoint.DEST_CLOUD, label, cleanRoot)
            val completedSet = savedCp?.completedPaths.orEmpty()
            val withFullPaths = picked.mapNotNull { file ->
                val full = GitFlashDocumentHelper.applyRootPrefix(cleanRoot, file.relativePath)
                if (!AlaisaiCloudGitFlashEngine.isValidCloudPath(full)) null
                else GitFlashPickedFile(relativePath = full, bytes = file.bytes)
            }
            val remaining = withFullPaths.filter { it.relativePath !in completedSet }
            val skippedByCp = withFullPaths.size - remaining.size
            if (skippedByCp > 0) {
                appendLog("info", "♻️ تم تخطي $skippedByCp ملف محفوظ مسبقاً من سجل التقدم")
            }
            if (remaining.isEmpty()) {
                progressStore.clearForTarget(UploadProgressCheckpoint.DEST_CLOUD, label, cleanRoot)
                refreshCheckpoint(proj, cleanRoot)
                statusText = "✅ جميع الملفات المحددة مرفوعة مسبقاً ومحفوظة."
                appendLog("ok", statusText)
                return
            }
            val remote = withContext(Dispatchers.IO) { engine.getManifest(cfg, proj.id) }
            manifest = remote
            val diff = withContext(Dispatchers.IO) {
                AlaisaiCloudGitFlashEngine.compareManifest(
                    localFiles = remaining.map { CloudLocalFileEntry(it.relativePath, it.bytes) },
                    remoteFiles = remote,
                    rootPrefix = "",
                )
            }
            appendLog(
                "info",
                "📊 جديد ${diff.newFiles.size} · مختلف ${diff.changedFiles.size} · مطابق ${diff.sameFiles.size} · زائد ${diff.extraFiles.size}",
            )
            val allBrandNew = diff.sameFiles.isEmpty() && diff.changedFiles.isEmpty() && diff.extraFiles.isEmpty()
            if (diff.newFiles.isEmpty() && diff.changedFiles.isEmpty() && diff.extraFiles.isEmpty()) {
                progressStore.clearForTarget(UploadProgressCheckpoint.DEST_CLOUD, label, cleanRoot)
                refreshCheckpoint(proj, cleanRoot)
                statusText = "✅ المشروع مطابق تماماً للملفات المحددة."
                appendLog("ok", statusText)
            } else if (allBrandNew && skippedByCp == 0) {
                executeCloudChunkedUpload(cfg, proj, remaining, emptyList(), cleanRoot)
            } else {
                mirrorDeleteExtra = false
                pendingSync = PendingCloudSync(
                    allEntries = remaining,
                    skippedFromCheckpoint = skippedByCp,
                    diff = diff,
                    rootPrefix = cleanRoot,
                )
            }
        } catch (err: Exception) {
            errorText = err.message ?: "تعذّر مقارنة الملفات"
            appendLog("err", "❌ ${errorText.orEmpty()}")
        } finally {
            busy = false
        }
    }

    val pickFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty() && !busy) {
            scope.launch {
                val picked = withContext(Dispatchers.IO) {
                    GitFlashDocumentHelper.readMultipleDocuments(context, uris)
                }
                preparePickedFiles(picked)
            }
        }
    }

    val pickFolderLauncher = rememberLauncherForActivityResult(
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
                preparePickedFiles(picked)
            }
        }
    }

    LaunchedEffect(Unit) {
        val savedKey = viewModel.getCloudKeyForSession().orEmpty()
        if (savedKey.isNotBlank()) {
            cloudKey = savedKey
        }
    }

    LaunchedEffect(rootPath, selectedProject?.id) {
        refreshCheckpoint(selectedProject, rootPath)
    }

    val filteredProjects = remember(projects, projectQuery) {
        AlaisaiCloudGitFlashEngine.filterProjects(projects, projectQuery)
    }
    val filteredManifest = remember(manifest, fileQuery) {
        val q = fileQuery.trim().lowercase()
        if (q.isEmpty()) manifest else manifest.filter { it.path.lowercase().contains(q) }
    }
    val manifestBlobs = remember(manifest) {
        manifest.map { GitTreeBlobEntry(path = it.path, sha = it.sha, sizeBytes = null) }
    }
    val visibleChildren = remember(manifestBlobs, currentDir) {
        GitFlashTreeHelper.listChildrenAt(manifestBlobs, currentDir)
    }
    val breadcrumbs = remember(currentDir) {
        GitFlashTreeHelper.breadcrumbs(currentDir)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 28.dp),
    ) {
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

        if (uploading) {
            item {
                AlaisaiPanel(contentPadding = 10.dp) {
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

        // 1. Connection Card
        item {
            AlaisaiPanel(contentPadding = 12.dp) {
                Text(
                    text = tr("☁️ اتصال العيسائي كلاود (مباشر)"),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = g.text,
                )
                val activeCfg = connectedConfig
                if (activeCfg == null) {
                    AlaisaiFieldInput(
                        value = cloudUrl,
                        onValueChange = { cloudUrl = it },
                        placeholder = AlaisaiCloudGitFlashEngine.DEFAULT_CLOUD_URL,
                    )
                    AlaisaiFieldInput(
                        value = cloudKey,
                        onValueChange = { cloudKey = it },
                        placeholder = tr("مفتاح الدفع (alc_…)"),
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    Text(
                        text = tr("يُحفظ المفتاح مشفّراً على جهازك فقط ولا يدخل النسخ الاحتياطية."),
                        style = MaterialTheme.typography.labelSmall,
                        color = g.muted,
                    )
                    AlaisaiPillButton(
                        text = if (busy) tr("جارٍ الاتصال…") else tr("🔗 اتصال وتحميل المشاريع"),
                        enabled = !busy,
                        onClick = { scope.launch { connect(cloudUrl, cloudKey) } },
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Text(
                        text = if (accountEmail.isNotBlank()) "✅ $accountEmail" else "✅ ${activeCfg.url}",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = g.success,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr("↻ مشاريعي"),
                            enabled = !busy,
                            onClick = { scope.launch { connect(activeCfg.url, activeCfg.key) } },
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = tr("قطع الاتصال"),
                            enabled = !busy,
                            onClick = {
                                connectedConfig = null
                                projects = emptyList()
                                selectedProject = null
                                manifest = emptyList()
                                selectedPaths = emptySet()
                                statusText = ""
                                errorText = null
                                downloadLinkText = null
                                checkpoint = null
                            },
                        )
                    }
                }
            }
        }

        val activeCfg = connectedConfig
        if (activeCfg != null) {
            // 2. Projects Card
            item {
                AlaisaiPanel(contentPadding = 12.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "${tr("📂 المشاريع السحابية")} (${projects.size})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = tr("➕ إنشاء مشروع"),
                            enabled = !busy,
                            onClick = {
                                newProjectName = ""
                                showCreateProjectDialog = true
                            },
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                        )
                    }
                    AlaisaiFieldInput(
                        value = projectQuery,
                        onValueChange = { projectQuery = it },
                        placeholder = tr("ابحث في المشاريع…"),
                    )
                    if (filteredProjects.isEmpty()) {
                        Text(
                            text = tr("لا توجد مشاريع مطابقة."),
                            style = MaterialTheme.typography.bodySmall,
                            color = g.muted,
                        )
                    } else {
                        filteredProjects.forEach { proj ->
                            val isSelected = selectedProject?.id == proj.id
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) g.accent.copy(alpha = 0.16f) else g.glass,
                                border = BorderStroke(1.dp, if (isSelected) g.accent else g.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !busy) {
                                        selectedProject = proj
                                        downloadLinkText = null
                                        scope.launch { loadProjectManifest(activeCfg, proj) }
                                    },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = proj.name,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                            color = g.text,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = listOfNotNull(
                                                proj.slug.takeIf { it.isNotBlank() },
                                                proj.status.takeIf { it.isNotBlank() },
                                            ).joinToString(" · "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = g.muted,
                                            maxLines = 1,
                                        )
                                    }
                                    if (isSelected) {
                                        Text("✓", color = g.accent, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Upload & Chunked Progress Card
            val curProj = selectedProject
            if (curProj != null) {
                item {
                    AlaisaiPanel(contentPadding = 12.dp) {
                        Text(
                            text = "${tr("⬆ رفع بالدفعات مع حفظ التقدم")}: ${curProj.name}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tr("مسار الجذر (اختياري)"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                                AlaisaiFieldInput(
                                    value = rootPath,
                                    onValueChange = { rootPath = it },
                                    placeholder = "src/components",
                                )
                            }
                            Column(modifier = Modifier.weight(0.75f)) {
                                Text(tr("حجم الدفعة"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                                AlaisaiFieldInput(
                                    value = chunkInput,
                                    onValueChange = { raw ->
                                        val digits = raw.filter { it.isDigit() }.take(2)
                                        chunkInput = digits
                                        digits.toIntOrNull()?.let { n ->
                                            chunkSize = n.coerceIn(1, AlaisaiCloudGitFlashEngine.MAX_CHUNK_SIZE)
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
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { publishAfterUpload = !publishAfterUpload },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = publishAfterUpload, onCheckedChange = { publishAfterUpload = it })
                            Text(
                                text = tr("نشر الموقع تلقائياً وفحص المراجع بعد الرفع"),
                                style = MaterialTheme.typography.bodySmall,
                                color = g.text,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AlaisaiPillButton(
                                text = tr("📄 ملفات"),
                                enabled = !busy,
                                onClick = { pickFilesLauncher.launch(arrayOf("*/*")) },
                                containerColor = g.accent,
                                contentColor = g.accentInk,
                                borderColor = g.accent,
                            )
                            AlaisaiPillButton(
                                text = tr("📁 مجلد"),
                                enabled = !busy,
                                onClick = { pickFolderLauncher.launch(null) },
                                containerColor = g.accent,
                                contentColor = g.accentInk,
                                borderColor = g.accent,
                            )
                            AlaisaiPillButton(
                                text = tr("+ ملف نصي"),
                                enabled = !busy,
                                onClick = {
                                    uploadPath = ""
                                    uploadContent = ""
                                    showUploadFileDialog = true
                                },
                            )
                        }
                        Text(
                            text = tr("يُحفظ التقدم تلقائياً بعد كل دفعة بحيث تبقى الملفات المرفوعة محفوظة عند انقطاع الشبكة."),
                            style = MaterialTheme.typography.labelSmall,
                            color = g.muted,
                        )
                    }
                }

                // Scrollable Operations Log + Progress Bar (placed BEFORE Project Files)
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

                // 4. Project Actions & Manifest Tree Card
                item {
                    AlaisaiPanel(contentPadding = 12.dp) {
                        Text(
                            text = "${tr("📂 ملفات المشروع")} (${manifest.size})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            AlaisaiPillButton(
                                text = tr("↻ تحديث"),
                                enabled = !busy,
                                onClick = { scope.launch { loadProjectManifest(activeCfg, curProj) } },
                            )
                            AlaisaiPillButton(
                                text = tr("🚀 نشر"),
                                enabled = !busy,
                                onClick = {
                                    scope.launch {
                                        busy = true
                                        errorText = null
                                        try {
                                            val pub = engine.publishProject(activeCfg, curProj.id, curProj.slug)
                                            statusText = "🌐 ${pub.url}"
                                            appendLog("ok", "🚀 ${pub.url}")
                                            if (pub.missingAfterCheck.isEmpty()) {
                                                appendLog("ok", "🩺 الفحص: كل الملفات المرجعية موجودة")
                                            } else {
                                                appendLog("warn", "🩺 مراجع ناقصة: ${pub.missingAfterCheck.size}")
                                            }
                                        } catch (err: Exception) {
                                            errorText = err.message ?: "فشل النشر"
                                            appendLog("err", "❌ ${errorText.orEmpty()}")
                                        } finally {
                                            busy = false
                                        }
                                    }
                                },
                            )
                            AlaisaiPillButton(
                                text = tr("🩺 فحص الموقع"),
                                enabled = !busy,
                                onClick = {
                                    scope.launch {
                                        busy = true
                                        errorText = null
                                        try {
                                            val missing = engine.checkProject(activeCfg, curProj.id)
                                            if (missing.isEmpty()) {
                                                statusText = "🩺 الفحص سليم: لا توجد ملفات ناقصة."
                                                appendLog("ok", statusText)
                                            } else {
                                                statusText = "🩺 توجد ${missing.size} مراجع ناقصة."
                                                appendLog("warn", statusText)
                                                missing.take(10).forEach { m ->
                                                    appendLog("warn", "   ${m.path} ← ${m.from}")
                                                }
                                            }
                                        } catch (err: Exception) {
                                            errorText = err.message ?: "تعذّر الفحص"
                                            appendLog("err", "❌ ${errorText.orEmpty()}")
                                        } finally {
                                            busy = false
                                        }
                                    }
                                },
                            )
                            AlaisaiPillButton(
                                text = tr("⬇ تنزيل ZIP"),
                                enabled = !busy,
                                onClick = {
                                    scope.launch {
                                        busy = true
                                        errorText = null
                                        try {
                                            val dl = engine.createDownloadLink(activeCfg, curProj.id)
                                            downloadLinkText = dl.downloadUrl
                                            clipboard.setText(AnnotatedString(dl.downloadUrl))
                                            statusText = "⬇ ${dl.name} (${dl.fileCount})"
                                            appendLog("ok", "⬇ تم نسخ رابط التنزيل: ${dl.name}")
                                            if (SafeUrlHelper.isSafeHttpsUrl(dl.downloadUrl)) {
                                                runCatching {
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(dl.downloadUrl)))
                                                }
                                            }
                                        } catch (err: Exception) {
                                            errorText = err.message ?: "تعذّر إنشاء رابط ZIP"
                                            appendLog("err", "❌ ${errorText.orEmpty()}")
                                        } finally {
                                            busy = false
                                        }
                                    }
                                },
                            )
                            AlaisaiPillButton(
                                text = if (showFlatTree) tr("طيّ الكل") else tr("فتح الكل"),
                                enabled = manifest.isNotEmpty(),
                                onClick = { showFlatTree = !showFlatTree },
                            )
                            AlaisaiPillButton(
                                text = tr("☑ تحديد الكل"),
                                enabled = manifest.isNotEmpty(),
                                onClick = {
                                    selectedPaths = if (fileQuery.isNotBlank()) {
                                        filteredManifest.map { it.path }.toSet()
                                    } else {
                                        manifest.map { it.path }.toSet()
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
                        val dlUrl = downloadLinkText
                        if (!dlUrl.isNullOrBlank()) {
                            Text(
                                text = dlUrl,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = AlaisaiMonoFontFamily),
                                color = g.accent,
                            )
                        }
                        HorizontalDivider(color = g.border)
                        AlaisaiFieldInput(
                            value = fileQuery,
                            onValueChange = { fileQuery = it },
                            placeholder = tr("ابحث في ملفات المشروع…"),
                        )
                        if (fileQuery.isBlank() && !showFlatTree && manifest.isNotEmpty()) {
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
                        if (fileQuery.isNotBlank() || showFlatTree) {
                            if (filteredManifest.isEmpty()) {
                                Text(
                                    text = tr("المشروع فارغ أو لا توجد ملفات مطابقة."),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = g.muted,
                                )
                            } else {
                                filteredManifest.take(120).forEach { file ->
                                    val isChecked = file.path in selectedPaths
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Checkbox(
                                            checked = isChecked,
                                            onCheckedChange = { checked ->
                                                selectedPaths = if (checked) selectedPaths + file.path else selectedPaths - file.path
                                            },
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "📄 ${file.path}",
                                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = AlaisaiMonoFontFamily),
                                                color = g.text,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (file.sha.isNotBlank()) {
                                                Text(
                                                    text = file.sha.take(10),
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = AlaisaiMonoFontFamily),
                                                    color = g.muted,
                                                )
                                            }
                                        }
                                        AlaisaiPillButton(
                                            text = tr("حذف"),
                                            enabled = !busy,
                                            onClick = {
                                                scope.launch {
                                                    busy = true
                                                    errorText = null
                                                    try {
                                                        engine.deleteMany(activeCfg, curProj.id, listOf(file.path))
                                                        appendLog("ok", "🗑 حُذف ${file.path}")
                                                        loadProjectManifest(activeCfg, curProj)
                                                    } catch (err: Exception) {
                                                        errorText = err.message ?: "تعذّر الحذف"
                                                        appendLog("err", "❌ ${errorText.orEmpty()}")
                                                    } finally {
                                                        busy = false
                                                    }
                                                }
                                            },
                                            containerColor = g.dangerBtn.copy(alpha = 0.2f),
                                            contentColor = g.danger,
                                            borderColor = g.dangerBtn.copy(alpha = 0.6f),
                                        )
                                    }
                                }
                                if (filteredManifest.size > 120) {
                                    Text(
                                        text = "+ ${filteredManifest.size - 120}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = g.muted,
                                    )
                                }
                            }
                        } else if (visibleChildren.isEmpty()) {
                            Text(
                                text = tr("المشروع فارغ أو لا توجد ملفات مطابقة."),
                                style = MaterialTheme.typography.bodySmall,
                                color = g.muted,
                            )
                        } else {
                            visibleChildren.forEach { child ->
                                val folderDesc = if (child.isDirectory) {
                                    GitFlashTreeHelper.descendantPathsUnder(manifestBlobs, child.fullPath)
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
                                                GitFlashTreeHelper.toggleFolderSelection(selectedPaths, manifestBlobs, child.fullPath)
                                            } else {
                                                if (checked) selectedPaths + child.fullPath else selectedPaths - child.fullPath
                                            }
                                        },
                                    )
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable(enabled = child.isDirectory) {
                                                currentDir = child.fullPath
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
                                                child.sha.take(8)
                                            },
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = AlaisaiMonoFontFamily),
                                            color = if (child.isDirectory && selectedInFolder > 0) g.accent else g.muted,
                                        )
                                    }
                                    if (!child.isDirectory) {
                                        AlaisaiPillButton(
                                            text = tr("حذف"),
                                            enabled = !busy,
                                            onClick = {
                                                scope.launch {
                                                    busy = true
                                                    errorText = null
                                                    try {
                                                        engine.deleteMany(activeCfg, curProj.id, listOf(child.fullPath))
                                                        appendLog("ok", "🗑 حُذف ${child.fullPath}")
                                                        loadProjectManifest(activeCfg, curProj)
                                                    } catch (err: Exception) {
                                                        errorText = err.message ?: "تعذّر الحذف"
                                                        appendLog("err", "❌ ${errorText.orEmpty()}")
                                                    } finally {
                                                        busy = false
                                                    }
                                                }
                                            },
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
            }
        }
    }

    // Create Project Dialog
    val createCfg = connectedConfig
    if (showCreateProjectDialog && createCfg != null) {
        Dialog(
            onDismissRequest = { showCreateProjectDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { showCreateProjectDialog = false }
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                    Text(
                        text = tr("➕ إنشاء مشروع سحابي جديد"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    AlaisaiFieldInput(
                        value = newProjectName,
                        onValueChange = { newProjectName = it },
                        placeholder = tr("اسم المشروع"),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr("إنشاء"),
                            enabled = !busy && newProjectName.trim().isNotEmpty(),
                            onClick = {
                                val targetName = newProjectName.trim()
                                showCreateProjectDialog = false
                                scope.launch {
                                    busy = true
                                    errorText = null
                                    try {
                                        val created = engine.createProject(createCfg, targetName)
                                        projects = (projects + created).distinctBy { it.id }
                                        selectedProject = created
                                        appendLog("ok", "🆕 ${created.name}")
                                        loadProjectManifest(createCfg, created)
                                    } catch (err: Exception) {
                                        errorText = err.message ?: "تعذّر إنشاء المشروع"
                                        appendLog("err", "❌ ${errorText.orEmpty()}")
                                    } finally {
                                        busy = false
                                    }
                                }
                            },
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(text = tr("إلغاء"), onClick = { showCreateProjectDialog = false })
                    }
                }
            }
        }
    }

    // Create Single Text File Dialog
    val uploadCfg = connectedConfig
    val uploadProj = selectedProject
    if (showUploadFileDialog && uploadCfg != null && uploadProj != null) {
        Dialog(
            onDismissRequest = { showUploadFileDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { showUploadFileDialog = false }
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                    Text(
                        text = tr("⬆ رفع ملف مع مطابقة البصمة"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    AlaisaiFieldInput(
                        value = uploadPath,
                        onValueChange = { uploadPath = it },
                        placeholder = "index.html",
                    )
                    AlaisaiFieldInput(
                        value = uploadContent,
                        onValueChange = { uploadContent = it },
                        placeholder = tr("محتوى الملف النصي…"),
                        singleLine = false,
                        minLines = 5,
                        modifier = Modifier.heightIn(max = 220.dp),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr("فحص ورفع"),
                            enabled = !busy && AlaisaiCloudGitFlashEngine.isValidCloudPath(uploadPath.trim()),
                            onClick = {
                                val cleanPath = uploadPath.trim()
                                val rawBytes = uploadContent.toByteArray(Charsets.UTF_8)
                                showUploadFileDialog = false
                                scope.launch {
                                    preparePickedFiles(listOf(GitFlashPickedFile(cleanPath, rawBytes)))
                                }
                            },
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(text = tr("إلغاء"), onClick = { showUploadFileDialog = false })
                    }
                }
            }
        }
    }

    // Batch Delete Confirm Dialog
    val delCfg = connectedConfig
    val delProj = selectedProject
    if (showBatchDeleteConfirm && delCfg != null && delProj != null && selectedPaths.isNotEmpty()) {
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
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                    Text(
                        text = "${tr("تأكيد حذف المحدد")} (${selectedPaths.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.danger,
                    )
                    Text(
                        text = tr("سيُحذف كل عنصر محدد من مشروع العيسائي كلاود. أعد النشر ليظهر التغيير للعامة."),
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
                                val paths = selectedPaths.toList()
                                showBatchDeleteConfirm = false
                                scope.launch {
                                    busy = true
                                    errorText = null
                                    try {
                                        val count = engine.deleteMany(delCfg, delProj.id, paths)
                                        appendLog("ok", "🗑 حُذف $count عنصر من المشروع")
                                        loadProjectManifest(delCfg, delProj)
                                    } catch (err: Exception) {
                                        errorText = err.message ?: "تعذّر الحذف"
                                        appendLog("err", "❌ ${errorText.orEmpty()}")
                                    } finally {
                                        busy = false
                                    }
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
    val syncCfg = connectedConfig
    val syncProj = selectedProject
    if (syncState != null && syncCfg != null && syncProj != null) {
        val deltaPaths = remember(syncState) {
            (syncState.diff.newFiles + syncState.diff.changedFiles).map { it.path }.toSet()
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
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                    Text(
                        text = tr("🔍 نتيجة المطابقة مع العيسائي كلاود"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    Text(
                        text = "${tr("جديد")}: ${syncState.diff.newFiles.size} • ${tr("مختلف")}: ${syncState.diff.changedFiles.size} • ${tr("مطابق")}: ${syncState.diff.sameFiles.size} • ${tr("زائد")}: ${syncState.diff.extraFiles.size}",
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
                    if (syncState.diff.extraFiles.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { mirrorDeleteExtra = !mirrorDeleteExtra },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = mirrorDeleteExtra, onCheckedChange = { mirrorDeleteExtra = it })
                            Text(
                                text = tr("حذف الملفات الزائدة من المشروع ليصبح مطابقاً تماماً"),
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
                            enabled = !busy && (deltaPaths.isNotEmpty() || (mirrorDeleteExtra && syncState.diff.extraFiles.isNotEmpty())),
                            onClick = {
                                val toSend = syncState.allEntries.filter { it.relativePath in deltaPaths }
                                val toDel = if (mirrorDeleteExtra) syncState.diff.extraFiles.map { it.path } else emptyList()
                                val targetRoot = syncState.rootPrefix
                                pendingSync = null
                                scope.launch {
                                    executeCloudChunkedUpload(syncCfg, syncProj, toSend, toDel, targetRoot)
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
                                val toSend = syncState.allEntries
                                val toDel = if (mirrorDeleteExtra) syncState.diff.extraFiles.map { it.path } else emptyList()
                                val targetRoot = syncState.rootPrefix
                                pendingSync = null
                                scope.launch {
                                    executeCloudChunkedUpload(syncCfg, syncProj, toSend, toDel, targetRoot)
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
