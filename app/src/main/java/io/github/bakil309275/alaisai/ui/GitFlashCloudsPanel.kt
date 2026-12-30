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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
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
import io.github.bakil309275.alaisai.core.design.theme.AlaisaiMonoFontFamily
import io.github.bakil309275.alaisai.core.design.theme.LocalAlaisaiGlass
import io.github.bakil309275.alaisai.core.design.util.tr
import io.github.bakil309275.alaisai.feature.sync.GitFlashTreeHelper
import io.github.bakil309275.alaisai.feature.sync.UploadProgressCheckpoint
import io.github.bakil309275.alaisai.feature.sync.cloud.AndroidSafDocumentFileSystem
import io.github.bakil309275.alaisai.feature.sync.cloud.BrowsableCloudProvider
import io.github.bakil309275.alaisai.feature.sync.cloud.CloudSecurityPolicy
import io.github.bakil309275.alaisai.feature.sync.cloud.CloudStorageItem
import io.github.bakil309275.alaisai.feature.sync.cloud.DirectCloudFileEntry
import io.github.bakil309275.alaisai.feature.sync.cloud.DirectGoogleDriveClient
import io.github.bakil309275.alaisai.feature.sync.cloud.OkHttpCloudHttpTransport
import io.github.bakil309275.alaisai.feature.sync.cloud.SafFolderCloudProvider
import io.github.bakil309275.alaisai.feature.sync.cloud.WebDavCloudProvider
import io.github.bakil309275.alaisai.feature.sync.cloud.WebDavConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

private enum class CloudSubProvider(val label: String) {
    GDRIVE("Google Drive"),
    WEBDAV("WebDAV"),
    SAF("مجلد على الجهاز"),
}

/**
 * Unified Clouds destination panel inside [GitFlashWindow] supporting:
 * - Google Drive (folder URL/ID, Access Token or OAuth 2.0 Refresh Token runtime credentials)
 * - WebDAV (HTTPS or LAN HTTP, Basic Auth credentials, remote folder)
 * - Device Folder (Android SAF persistent tree)
 *
 * Includes folder+file checkbox selection, recursive folder uploads with durable
 * [UploadProgressCheckpoint] tracking, and a scrollable Operations Log with progress bar
 * ordered BEFORE the project files section.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GitFlashCloudsPanel(
    viewModel: AlaisaiWorkspaceViewModel,
    modifier: Modifier = Modifier,
) {
    val g = LocalAlaisaiGlass.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val progressStore = remember { viewModel.getUploadProgressStore() }
    val transport = remember {
        OkHttpCloudHttpTransport(connectTimeoutSeconds = 20L, readTimeoutSeconds = 60L, writeTimeoutSeconds = 60L)
    }
    val driveClient = remember(transport) { DirectGoogleDriveClient(transport) }
    val cancelFlag = remember { AtomicBoolean(false) }

    var provider by remember { mutableStateOf(CloudSubProvider.GDRIVE) }

    // Google Drive state (runtime session-only credentials — never hardcoded or logged)
    var showOAuthSection by remember { mutableStateOf(false) }
    var driveClientId by remember { mutableStateOf("") }
    var driveClientSecret by remember { mutableStateOf("") }
    var driveRefreshToken by remember { mutableStateOf("") }
    var driveAccessToken by remember { mutableStateOf("") }
    var driveFolderUrl by remember { mutableStateOf("") }
    var driveCreateFolderName by remember { mutableStateOf(CloudSecurityPolicy.GDRIVE_FOLDER) }
    var driveConnectedToken by remember { mutableStateOf("") }
    var driveRootFolderId by remember { mutableStateOf("") }
    var driveCurrentFolderId by remember { mutableStateOf("") }
    var driveFolderStack by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var driveEmail by remember { mutableStateOf("") }
    var driveConnectedName by remember { mutableStateOf("") }

    // WebDAV state
    var davUrl by remember { mutableStateOf("") }
    var davUser by remember { mutableStateOf("") }
    var davPass by remember { mutableStateOf("") }
    var davFolder by remember { mutableStateOf(CloudSecurityPolicy.DEFAULT_FOLDER) }
    var activeDavProvider by remember { mutableStateOf<WebDavCloudProvider?>(null) }
    var davSubPath by remember { mutableStateOf("") }

    // SAF state
    var safTreeUri by remember { mutableStateOf<Uri?>(null) }
    var safLabel by remember { mutableStateOf("") }
    var activeSafProvider by remember { mutableStateOf<SafFolderCloudProvider?>(null) }
    var safSubPath by remember { mutableStateOf("") }

    // Shared upload / browsing state
    var rootSubPath by remember { mutableStateOf("") }
    var stripRoot by remember { mutableStateOf(true) }
    var chunkSize by remember { mutableIntStateOf(10) }
    var chunkInput by remember { mutableStateOf("10") }
    var fileQuery by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<CloudStorageItem>>(emptyList()) }
    var selectedRefs by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }

    var busy by remember { mutableStateOf(false) }
    var uploading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var progressLabel by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var checkpoint by remember { mutableStateOf<UploadProgressCheckpoint?>(null) }
    val logs = remember { mutableStateListOf<GitFlashLogLine>() }

    fun appendLog(level: String, msg: String) {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        logs.add(GitFlashLogLine(time = ts, level = level, message = msg))
        if (logs.size > 160) logs.removeAt(0)
    }

    fun isConnected(): Boolean = when (provider) {
        CloudSubProvider.GDRIVE -> driveConnectedToken.isNotBlank()
        CloudSubProvider.WEBDAV -> activeDavProvider != null
        CloudSubProvider.SAF -> activeSafProvider != null
    }

    fun currentDestKey(): String = when (provider) {
        CloudSubProvider.GDRIVE -> UploadProgressCheckpoint.DEST_GDRIVE
        CloudSubProvider.WEBDAV -> UploadProgressCheckpoint.DEST_WEBDAV
        CloudSubProvider.SAF -> UploadProgressCheckpoint.DEST_SAF
    }

    fun currentTargetLabel(): String = when (provider) {
        CloudSubProvider.GDRIVE -> driveCurrentFolderId.ifBlank { driveRootFolderId }.ifBlank { "root" }
        CloudSubProvider.WEBDAV -> davUrl.trim().trimEnd('/') + "/" + davFolder.trim()
        CloudSubProvider.SAF -> safLabel.ifBlank { safTreeUri?.lastPathSegment.orEmpty() }
    }

    fun refreshCheckpoint() {
        val label = currentTargetLabel()
        checkpoint = if (isConnected() && label.isNotBlank()) {
            progressStore.findForTarget(currentDestKey(), label, rootSubPath)
        } else {
            null
        }
    }

    suspend fun loadCurrentItems() {
        if (!isConnected()) return
        busy = true
        errorText = null
        try {
            val loaded = withContext(Dispatchers.IO) {
                when (provider) {
                    CloudSubProvider.GDRIVE -> driveClient.listFolder(driveConnectedToken, driveCurrentFolderId)
                    CloudSubProvider.WEBDAV -> activeDavProvider?.listPath(davSubPath).orEmpty()
                    CloudSubProvider.SAF -> activeSafProvider?.listPath(safSubPath).orEmpty()
                }
            }
            items = loaded
            selectedRefs = emptySet()
            appendLog("info", "📂 ${loaded.size} عنصر")
        } catch (t: Throwable) {
            errorText = t.message ?: "تعذّر جلب محتويات السحابة"
            appendLog("err", "❌ ${errorText.orEmpty()}")
        } finally {
            busy = false
        }
    }

    suspend fun connectGoogleDrive() {
        busy = true
        errorText = null
        try {
            val tokenToUse = withContext(Dispatchers.IO) {
                if (driveAccessToken.trim().isNotBlank()) {
                    driveAccessToken.trim()
                } else {
                    driveClient.exchangeRefreshToken(
                        clientId = driveClientId,
                        clientSecret = driveClientSecret,
                        refreshToken = driveRefreshToken,
                    )
                }
            }
            appendLog("info", "🔗 الاتصال بـ Google Drive...")
            val info = withContext(Dispatchers.IO) {
                driveClient.verifyConnection(
                    accessToken = tokenToUse,
                    folderUrlOrId = driveFolderUrl,
                    createFolderIfName = if (driveFolderUrl.isBlank()) driveCreateFolderName else "",
                )
            }
            driveConnectedToken = tokenToUse
            driveEmail = info.email
            driveRootFolderId = info.targetFolderId
            driveCurrentFolderId = info.targetFolderId
            driveConnectedName = info.targetFolderName.ifBlank { "My Drive" }
            driveFolderStack = if (info.targetFolderId.isNotBlank()) {
                listOf(driveConnectedName to info.targetFolderId)
            } else {
                listOf("My Drive" to "")
            }
            statusText = buildString {
                append("✅ Google Drive")
                if (info.email.isNotBlank()) append(" · ${info.email}")
                if (driveConnectedName.isNotBlank()) append(" · $driveConnectedName")
            }
            appendLog("ok", statusText)
            refreshCheckpoint()
            loadCurrentItems()
        } catch (t: Throwable) {
            errorText = t.message ?: "تعذّر الاتصال بـ Google Drive"
            appendLog("err", "❌ ${errorText.orEmpty()}")
        } finally {
            busy = false
        }
    }

    suspend fun connectWebDav() {
        val cleanUrl = davUrl.trim()
        if (cleanUrl.isBlank() || davUser.trim().isBlank()) {
            errorText = "أدخل رابط WebDAV واسم المستخدم."
            return
        }
        busy = true
        errorText = null
        appendLog("info", "🔗 الاتصال بـ WebDAV...")
        try {
            val prov = WebDavCloudProvider(
                config = WebDavConfig(
                    sourceId = "gitflash_webdav",
                    sourceName = "WebDAV",
                    serverUrl = cleanUrl,
                    username = davUser.trim(),
                    folderName = davFolder.trim().ifBlank { CloudSecurityPolicy.DEFAULT_FOLDER },
                ),
                password = davPass,
                transport = transport,
            )
            val listed = withContext(Dispatchers.IO) { prov.listPath("") }
            activeDavProvider = prov
            davSubPath = ""
            items = listed
            selectedRefs = emptySet()
            statusText = "✅ WebDAV متصل (${listed.size} عنصر)"
            appendLog("ok", statusText)
            refreshCheckpoint()
        } catch (t: Throwable) {
            errorText = t.message ?: "تعذّر الاتصال بخادم WebDAV"
            appendLog("err", "❌ ${errorText.orEmpty()}")
        } finally {
            busy = false
        }
    }

    suspend fun uploadToBrowsableProvider(
        browsable: BrowsableCloudProvider,
        baseSubPath: String,
        destKey: String,
        targetLabel: String,
        entries: List<DirectCloudFileEntry>,
    ) {
        val cleanRoot = listOf(baseSubPath, rootSubPath)
            .map { it.trim().replace('\\', '/').trim('/') }
            .filter { it.isNotEmpty() }
            .joinToString("/")
        val savedCp = progressStore.findForTarget(destKey, targetLabel, rootSubPath)
        val alreadyDone = savedCp?.completedPaths.orEmpty()
        val remaining = entries.filter { it.relativePath !in alreadyDone }
        val skipped = entries.size - remaining.size
        if (skipped > 0) {
            appendLog("info", "♻️ تم تخطي $skipped ملف مرفوع مسبقاً من سجل التقدم")
        }
        if (remaining.isEmpty()) {
            progressStore.clearForTarget(destKey, targetLabel, rootSubPath)
            refreshCheckpoint()
            statusText = "✅ جميع الملفات المحددة مرفوعة مسبقاً."
            appendLog("ok", statusText)
            return
        }

        val safeChunk = chunkSize.coerceIn(1, 30)
        val chunks = remaining.chunked(safeChunk)
        val totalOverall = alreadyDone.size + remaining.size
        cancelFlag.set(false)
        busy = true
        uploading = true
        progress = 0.02f
        progressLabel = "0 / ${remaining.size}"
        errorText = null
        val createdDirs = HashSet<String>()
        var doneCount = 0
        var completedChunks = 0
        var failedChunk: Int? = null
        var failMsg: String? = null
        var wasCancelled = false

        appendLog("info", "📦 بدء رفع ${remaining.size} ملف إلى $targetLabel (دفعات من $safeChunk)...")
        try {
            for ((idx, batch) in chunks.withIndex()) {
                val chunkNo = idx + 1
                if (cancelFlag.get()) {
                    wasCancelled = true
                    break
                }
                val batchSaved = ArrayList<String>(batch.size)
                for (entry in batch) {
                    if (cancelFlag.get()) {
                        wasCancelled = true
                        break
                    }
                    val fullRel = if (cleanRoot.isEmpty()) entry.relativePath else "$cleanRoot/${entry.relativePath}"
                    val parts = fullRel.split('/').filter { it.isNotEmpty() && it != "." && it != ".." }
                    if (parts.isEmpty()) continue
                    val dirParts = parts.dropLast(1)
                    val fileName = parts.last()
                    try {
                        withContext(Dispatchers.IO) {
                            var acc = ""
                            for (seg in dirParts) {
                                val next = if (acc.isEmpty()) seg else "$acc/$seg"
                                if (next !in createdDirs) {
                                    runCatching { browsable.createDirectory(acc, seg) }
                                    createdDirs.add(next)
                                }
                                acc = next
                            }
                            browsable.putAt(acc, fileName, entry.bytes, entry.contentType)
                        }
                        batchSaved.add(entry.relativePath)
                        doneCount++
                        progress = doneCount.toFloat() / remaining.size
                        progressLabel = "$doneCount / ${remaining.size} (دفعة $chunkNo/${chunks.size})"
                    } catch (e: Exception) {
                        failedChunk = chunkNo
                        failMsg = e.message ?: "فشل الرفع في الدفعة $chunkNo"
                        break
                    }
                }
                if (batchSaved.isNotEmpty()) {
                    progressStore.recordBatchSaved(
                        dest = destKey,
                        targetLabel = targetLabel,
                        rootPath = rootSubPath,
                        chunkSize = safeChunk,
                        totalFiles = totalOverall,
                        newlySavedPaths = batchSaved,
                        lastChunk = chunkNo,
                        totalChunks = chunks.size,
                    )
                    refreshCheckpoint()
                    completedChunks++
                    appendLog("ok", "✅ تم حفظ الدفعة $chunkNo/${chunks.size} (${batchSaved.size} ملف)")
                }
                if (wasCancelled || failedChunk != null) break
            }

            when {
                wasCancelled -> {
                    progressStore.markStatus(destKey, targetLabel, rootSubPath, UploadProgressCheckpoint.STATUS_PAUSED, "تم الإيقاف يدوياً", totalOverall, safeChunk)
                    refreshCheckpoint()
                    statusText = "⏹ تم الإيقاف — تم حفظ $doneCount ملف بأمان."
                    appendLog("warn", statusText)
                }
                failedChunk != null -> {
                    progressStore.markStatus(destKey, targetLabel, rootSubPath, UploadProgressCheckpoint.STATUS_FAILED, failMsg, totalOverall, safeChunk)
                    refreshCheckpoint()
                    errorText = "توقف الرفع عند الدفعة $failedChunk/${chunks.size} — تم حفظ $doneCount ملف."
                    appendLog("err", "❌ ${errorText.orEmpty()} (${failMsg.orEmpty()})")
                }
                else -> {
                    progressStore.clearForTarget(destKey, targetLabel, rootSubPath)
                    refreshCheckpoint()
                    statusText = "🎉 اكتمل الرفع: $doneCount ملف في $completedChunks دفعة"
                    appendLog("ok", statusText)
                }
            }
            loadCurrentItems()
        } finally {
            busy = false
            uploading = false
            progress = 0f
            progressLabel = ""
        }
    }

    suspend fun uploadPickedEntries(picked: List<GitFlashPickedFile>) {
        if (!isConnected()) {
            errorText = "اتصل بالسحابة أولاً."
            return
        }
        if (picked.isEmpty()) {
            appendLog("warn", "⚠️ لم يُعثر على ملفات صالحة للرفع")
            return
        }
        val cleanRoot = rootSubPath.trim().replace('\\', '/').trim('/')
        val entries = picked.map { file ->
            val rel = if (cleanRoot.isEmpty()) file.relativePath else "$cleanRoot/${file.relativePath}"
            DirectCloudFileEntry(
                relativePath = rel,
                bytes = file.bytes,
                contentType = DirectGoogleDriveClient.guessMimeType(file.relativePath),
            )
        }
        when (provider) {
            CloudSubProvider.GDRIVE -> {
                val destKey = UploadProgressCheckpoint.DEST_GDRIVE
                val targetLabel = currentTargetLabel()
                val savedCp = progressStore.findForTarget(destKey, targetLabel, rootSubPath)
                val alreadyDone = savedCp?.completedPaths.orEmpty()
                val remaining = entries.filter { it.relativePath !in alreadyDone }
                val skipped = entries.size - remaining.size
                if (skipped > 0) {
                    appendLog("info", "♻️ تم تخطي $skipped ملف مرفوع مسبقاً من سجل التقدم")
                }
                if (remaining.isEmpty()) {
                    progressStore.clearForTarget(destKey, targetLabel, rootSubPath)
                    refreshCheckpoint()
                    statusText = "✅ جميع الملفات المحددة مرفوعة مسبقاً."
                    appendLog("ok", statusText)
                    return
                }
                val safeChunk = chunkSize.coerceIn(1, 30)
                val totalOverall = alreadyDone.size + remaining.size
                cancelFlag.set(false)
                busy = true
                uploading = true
                progress = 0.02f
                progressLabel = "0 / ${remaining.size}"
                errorText = null
                appendLog("info", "📦 بدء رفع ${remaining.size} ملف إلى Google Drive (دفعات من $safeChunk)...")
                try {
                    val res = withContext(Dispatchers.IO) {
                        driveClient.uploadFilesInChunks(
                            accessToken = driveConnectedToken,
                            targetFolderId = driveCurrentFolderId,
                            files = remaining,
                            chunkSize = safeChunk,
                            isCancelled = { cancelFlag.get() },
                            onProgress = { done, total, chunkNo, totalChunks ->
                                progress = if (total > 0) done.toFloat() / total else 1f
                                progressLabel = "$done / $total (دفعة $chunkNo/$totalChunks)"
                            },
                            onBatchSaved = { chunkNo, totalChunks, paths ->
                                progressStore.recordBatchSaved(
                                    dest = destKey,
                                    targetLabel = targetLabel,
                                    rootPath = rootSubPath,
                                    chunkSize = safeChunk,
                                    totalFiles = totalOverall,
                                    newlySavedPaths = paths,
                                    lastChunk = chunkNo,
                                    totalChunks = totalChunks,
                                )
                                refreshCheckpoint()
                                appendLog("ok", "✅ تم رفع الدفعة $chunkNo/$totalChunks (${paths.size} ملف)")
                            },
                        )
                    }
                    when {
                        res.cancelled -> {
                            progressStore.markStatus(destKey, targetLabel, rootSubPath, UploadProgressCheckpoint.STATUS_PAUSED, "تم الإيقاف يدوياً", totalOverall, safeChunk)
                            refreshCheckpoint()
                            statusText = "⏹ تم الإيقاف — تم رفع ${res.savedCount} ملف بأمان."
                            appendLog("warn", statusText)
                        }
                        res.failedAtChunk != null -> {
                            progressStore.markStatus(destKey, targetLabel, rootSubPath, UploadProgressCheckpoint.STATUS_FAILED, res.errorMessage, totalOverall, safeChunk)
                            refreshCheckpoint()
                            errorText = "توقف الرفع عند الدفعة ${res.failedAtChunk}/${res.totalChunks} — تم رفع ${res.savedCount} ملف."
                            appendLog("err", "❌ ${errorText.orEmpty()} (${res.errorMessage.orEmpty()})")
                        }
                        else -> {
                            progressStore.clearForTarget(destKey, targetLabel, rootSubPath)
                            refreshCheckpoint()
                            statusText = "🎉 اكتمل الرفع إلى Google Drive: ${res.savedCount} ملف"
                            appendLog("ok", statusText)
                        }
                    }
                    loadCurrentItems()
                } catch (t: Throwable) {
                    errorText = t.message ?: "تعذّر الرفع إلى Google Drive"
                    appendLog("err", "❌ ${errorText.orEmpty()}")
                } finally {
                    busy = false
                    uploading = false
                    progress = 0f
                    progressLabel = ""
                }
            }
            CloudSubProvider.WEBDAV -> {
                val p = activeDavProvider ?: return
                uploadToBrowsableProvider(p, davSubPath, UploadProgressCheckpoint.DEST_WEBDAV, currentTargetLabel(), entries)
            }
            CloudSubProvider.SAF -> {
                val p = activeSafProvider ?: return
                uploadToBrowsableProvider(p, safSubPath, UploadProgressCheckpoint.DEST_SAF, currentTargetLabel(), entries)
            }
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
                uploadPickedEntries(picked)
            }
        }
    }

    val pickUploadFolderLauncher = rememberLauncherForActivityResult(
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
                uploadPickedEntries(picked)
            }
        }
    }

    val pickSafDestLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri: Uri? ->
        if (treeUri != null) {
            runCatching {
                SafFolderCloudProvider.persistTreePermission(context, treeUri)
            }.recoverCatching {
                context.contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val label = treeUri.lastPathSegment?.substringAfter(':')?.substringAfterLast('/').orEmpty()
                .ifBlank { "مجلد على الجهاز" }
            safTreeUri = treeUri
            safLabel = label
            safSubPath = ""
            val prov = SafFolderCloudProvider(
                sourceId = "gitflash_saf",
                sourceName = label,
                fileSystem = AndroidSafDocumentFileSystem(context, treeUri),
            )
            activeSafProvider = prov
            scope.launch {
                statusText = "✅ $label"
                appendLog("ok", "📁 تم ربط المجلد: $label")
                refreshCheckpoint()
                loadCurrentItems()
            }
        }
    }

    LaunchedEffect(provider, rootSubPath, driveCurrentFolderId, davSubPath, safSubPath) {
        refreshCheckpoint()
    }

    val filteredItems = remember(items, fileQuery) {
        val q = fileQuery.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) items else items.filter { it.name.lowercase(Locale.ROOT).contains(q) }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 28.dp),
    ) {
        // Provider Selector Row
        item {
            AlaisaiPanel(contentPadding = 10.dp) {
                Text(
                    text = tr("اختر السحابة:"),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = g.muted,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CloudSubProvider.entries.forEach { p ->
                        val selected = p == provider
                        AlaisaiPillButton(
                            text = tr(p.label),
                            onClick = {
                                if (provider != p) {
                                    provider = p
                                    errorText = null
                                    statusText = ""
                                    selectedRefs = emptySet()
                                    items = emptyList()
                                    if (isConnected()) {
                                        scope.launch { loadCurrentItems() }
                                    }
                                }
                            },
                            containerColor = if (selected) g.accent else g.glass,
                            contentColor = if (selected) g.accentInk else g.text,
                            borderColor = if (selected) g.accent else g.border,
                        )
                    }
                }
            }
        }

        // Saved Checkpoint Banner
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

        // 1. Provider Connection Card
        item {
            AlaisaiPanel(contentPadding = 12.dp) {
                when (provider) {
                    CloudSubProvider.GDRIVE -> {
                        Text(
                            text = tr("☁️ اتصال Google Drive"),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                        )
                        if (driveConnectedToken.isBlank()) {
                            // Collapsible OAuth 2.0 Refresh Token (runtime user input only)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = g.glass,
                                border = BorderStroke(1.dp, g.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showOAuthSection = !showOAuthSection },
                            ) {
                                Text(
                                    text = (if (showOAuthSection) "▾ " else "▸ ") + tr("⚙️ الاتصال الدائم (OAuth 2.0 Refresh Token)"),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = g.accent,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                )
                            }
                            if (showOAuthSection) {
                                AlaisaiFieldInput(
                                    value = driveClientId,
                                    onValueChange = { driveClientId = it },
                                    placeholder = "Client ID (...apps.googleusercontent.com)",
                                )
                                AlaisaiFieldInput(
                                    value = driveClientSecret,
                                    onValueChange = { driveClientSecret = it },
                                    placeholder = "Client Secret",
                                    visualTransformation = PasswordVisualTransformation(),
                                )
                                AlaisaiFieldInput(
                                    value = driveRefreshToken,
                                    onValueChange = { driveRefreshToken = it },
                                    placeholder = "Refresh Token (1//...)",
                                    visualTransformation = PasswordVisualTransformation(),
                                )
                            }
                            Text(
                                text = tr("أو التوكن المؤقت (Access Token)"),
                                style = MaterialTheme.typography.labelSmall,
                                color = g.muted,
                            )
                            AlaisaiFieldInput(
                                value = driveAccessToken,
                                onValueChange = { driveAccessToken = it },
                                placeholder = "ya29.a0...",
                                visualTransformation = PasswordVisualTransformation(),
                            )
                            Text(
                                text = tr("رابط أو معرّف مجلد Google Drive (اختياري)"),
                                style = MaterialTheme.typography.labelSmall,
                                color = g.muted,
                            )
                            AlaisaiFieldInput(
                                value = driveFolderUrl,
                                onValueChange = { driveFolderUrl = it },
                                placeholder = "https://drive.google.com/drive/folders/...",
                            )
                            if (driveFolderUrl.isBlank()) {
                                Text(
                                    text = tr("اسم مجلد جديد عند عدم إدخال رابط (اختياري)"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = g.muted,
                                )
                                AlaisaiFieldInput(
                                    value = driveCreateFolderName,
                                    onValueChange = { driveCreateFolderName = it },
                                    placeholder = CloudSecurityPolicy.GDRIVE_FOLDER,
                                )
                            }
                            Text(
                                text = tr("تُستخدم بيانات الدخول في الجلسة الحالية فقط ولا تُحفظ أو تُضمَّن في النسخ الاحتياطية."),
                                style = MaterialTheme.typography.labelSmall,
                                color = g.muted,
                            )
                            AlaisaiPillButton(
                                text = if (busy) tr("جارٍ الاتصال…") else tr("🔗 اتصال"),
                                enabled = !busy,
                                onClick = { scope.launch { connectGoogleDrive() } },
                                containerColor = g.accent,
                                contentColor = g.accentInk,
                                borderColor = g.accent,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            Text(
                                text = buildString {
                                    append("✅ Google Drive")
                                    if (driveEmail.isNotBlank()) append(" · $driveEmail")
                                    if (driveConnectedName.isNotBlank()) append(" · $driveConnectedName")
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = g.success,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AlaisaiPillButton(
                                    text = tr("↻ تحديث"),
                                    enabled = !busy,
                                    onClick = { scope.launch { loadCurrentItems() } },
                                    modifier = Modifier.weight(1f),
                                )
                                AlaisaiPillButton(
                                    text = tr("قطع الاتصال"),
                                    enabled = !busy,
                                    onClick = {
                                        driveConnectedToken = ""
                                        driveRootFolderId = ""
                                        driveCurrentFolderId = ""
                                        driveFolderStack = emptyList()
                                        driveEmail = ""
                                        driveConnectedName = ""
                                        items = emptyList()
                                        selectedRefs = emptySet()
                                        checkpoint = null
                                        statusText = ""
                                        errorText = null
                                    },
                                )
                            }
                        }
                    }

                    CloudSubProvider.WEBDAV -> {
                        Text(
                            text = tr("🌐 اتصال WebDAV"),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                        )
                        if (activeDavProvider == null) {
                            AlaisaiFieldInput(
                                value = davUrl,
                                onValueChange = { davUrl = it },
                                placeholder = "https://cloud.example.com/remote.php/dav/files/user",
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AlaisaiFieldInput(
                                    value = davUser,
                                    onValueChange = { davUser = it },
                                    placeholder = tr("اسم المستخدم"),
                                    modifier = Modifier.weight(1f),
                                )
                                AlaisaiFieldInput(
                                    value = davPass,
                                    onValueChange = { davPass = it },
                                    placeholder = tr("كلمة المرور"),
                                    visualTransformation = PasswordVisualTransformation(),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            AlaisaiFieldInput(
                                value = davFolder,
                                onValueChange = { davFolder = it },
                                placeholder = tr("اسم المجلد الهدف"),
                            )
                            AlaisaiPillButton(
                                text = if (busy) tr("جارٍ الاتصال…") else tr("🔗 اتصال"),
                                enabled = !busy,
                                onClick = { scope.launch { connectWebDav() } },
                                containerColor = g.accent,
                                contentColor = g.accentInk,
                                borderColor = g.accent,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            Text(
                                text = "✅ WebDAV · ${davUrl.trim()} / $davFolder",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = g.success,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AlaisaiPillButton(
                                    text = tr("↻ تحديث"),
                                    enabled = !busy,
                                    onClick = { scope.launch { loadCurrentItems() } },
                                    modifier = Modifier.weight(1f),
                                )
                                AlaisaiPillButton(
                                    text = tr("قطع الاتصال"),
                                    enabled = !busy,
                                    onClick = {
                                        activeDavProvider = null
                                        davSubPath = ""
                                        items = emptyList()
                                        selectedRefs = emptySet()
                                        checkpoint = null
                                        statusText = ""
                                    },
                                )
                            }
                        }
                    }

                    CloudSubProvider.SAF -> {
                        Text(
                            text = tr("📁 مجلد على الجهاز (SAF)"),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                        )
                        if (activeSafProvider == null) {
                            Text(
                                text = tr("اختر مجلداً على جهازك (أو مجلد سحابة مربوط عبر تطبيق Google Drive في Android) للرفع والتصفح المباشر."),
                                style = MaterialTheme.typography.bodySmall,
                                color = g.muted,
                            )
                            AlaisaiPillButton(
                                text = tr("📁 اختيار مجلد الوجهة"),
                                enabled = !busy,
                                onClick = { pickSafDestLauncher.launch(null) },
                                containerColor = g.accent,
                                contentColor = g.accentInk,
                                borderColor = g.accent,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            Text(
                                text = "✅ $safLabel",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = g.success,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AlaisaiPillButton(
                                    text = tr("تغيير المجلد"),
                                    enabled = !busy,
                                    onClick = { pickSafDestLauncher.launch(null) },
                                    modifier = Modifier.weight(1f),
                                )
                                AlaisaiPillButton(
                                    text = tr("قطع الاتصال"),
                                    enabled = !busy,
                                    onClick = {
                                        activeSafProvider = null
                                        safTreeUri = null
                                        safLabel = ""
                                        safSubPath = ""
                                        items = emptyList()
                                        selectedRefs = emptySet()
                                        checkpoint = null
                                        statusText = ""
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Upload Card (shown when connected)
        if (isConnected()) {
            item {
                AlaisaiPanel(contentPadding = 12.dp) {
                    Text(
                        text = tr("⬆ رفع ملفات أو مجلدات مع حفظ التقدم"),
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
                                value = rootSubPath,
                                onValueChange = { rootSubPath = it },
                                placeholder = "backups/project",
                            )
                        }
                        Column(modifier = Modifier.weight(0.8f)) {
                            Text(tr("حجم الدفعة"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                            AlaisaiFieldInput(
                                value = chunkInput,
                                onValueChange = { raw ->
                                    val digits = raw.filter { it.isDigit() }.take(2)
                                    chunkInput = digits
                                    digits.toIntOrNull()?.let { n ->
                                        chunkSize = n.coerceIn(1, 30)
                                    }
                                },
                                placeholder = "10",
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
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr("📄 ملفات"),
                            enabled = !busy,
                            onClick = { pickFilesLauncher.launch(arrayOf("*/*")) },
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = tr("📁 مجلد"),
                            enabled = !busy,
                            onClick = { pickUploadFolderLauncher.launch(null) },
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // 3. Scrollable Operations Log + Progress Bar (placed BEFORE project files)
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

        // 4. Project Files & Folder Selection Card
        if (isConnected()) {
            item {
                AlaisaiPanel(contentPadding = 12.dp) {
                    Text(
                        text = "${tr("📂 ملفات المشروع")} (${items.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    // Breadcrumbs
                    when (provider) {
                        CloudSubProvider.GDRIVE -> if (driveFolderStack.size > 1) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                items(driveFolderStack.indices.toList()) { idx ->
                                    val (label, fId) = driveFolderStack[idx]
                                    Surface(
                                        color = if (idx == driveFolderStack.lastIndex) g.glassHeavy else g.glass,
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, g.border),
                                        modifier = Modifier.clickable(enabled = !busy) {
                                            driveFolderStack = driveFolderStack.take(idx + 1)
                                            driveCurrentFolderId = fId
                                            scope.launch { loadCurrentItems() }
                                        },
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
                        }
                        CloudSubProvider.WEBDAV, CloudSubProvider.SAF -> {
                            val curSub = if (provider == CloudSubProvider.WEBDAV) davSubPath else safSubPath
                            val crumbs = remember(curSub) { GitFlashTreeHelper.breadcrumbs(curSub) }
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                items(crumbs) { (label, dirPath) ->
                                    Surface(
                                        color = if (dirPath == curSub) g.glassHeavy else g.glass,
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, g.border),
                                        modifier = Modifier.clickable(enabled = !busy) {
                                            if (provider == CloudSubProvider.WEBDAV) davSubPath = dirPath else safSubPath = dirPath
                                            scope.launch { loadCurrentItems() }
                                        },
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
                        }
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr("↻ تحديث"),
                            enabled = !busy,
                            onClick = { scope.launch { loadCurrentItems() } },
                        )
                        AlaisaiPillButton(
                            text = tr("☑ تحديد الكل"),
                            enabled = filteredItems.isNotEmpty(),
                            onClick = { selectedRefs = filteredItems.map { it.ref }.toSet() },
                        )
                        AlaisaiPillButton(
                            text = tr("☐ مسح التحديد"),
                            enabled = selectedRefs.isNotEmpty(),
                            onClick = { selectedRefs = emptySet() },
                        )
                        if (selectedRefs.isNotEmpty()) {
                            AlaisaiPillButton(
                                text = "${tr("🗑 حذف المحدد")} (${selectedRefs.size})",
                                enabled = !busy,
                                onClick = { showBatchDeleteConfirm = true },
                                containerColor = g.dangerBtn,
                                contentColor = g.toolbarInk,
                                borderColor = g.dangerBtn,
                            )
                        }
                    }

                    AlaisaiFieldInput(
                        value = fileQuery,
                        onValueChange = { fileQuery = it },
                        placeholder = tr("ابحث في ملفات المشروع…"),
                    )

                    if (filteredItems.isEmpty()) {
                        Text(
                            text = tr("المجلد فارغ أو لا توجد ملفات مطابقة."),
                            style = MaterialTheme.typography.bodySmall,
                            color = g.muted,
                        )
                    } else {
                        filteredItems.take(150).forEach { item ->
                            val checked = item.ref in selectedRefs
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { isOn ->
                                        selectedRefs = if (isOn) selectedRefs + item.ref else selectedRefs - item.ref
                                    },
                                )
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable(enabled = item.isDirectory && !busy) {
                                            when (provider) {
                                                CloudSubProvider.GDRIVE -> {
                                                    driveFolderStack = driveFolderStack + (item.name to item.ref)
                                                    driveCurrentFolderId = item.ref
                                                }
                                                CloudSubProvider.WEBDAV -> davSubPath = item.relativePath
                                                CloudSubProvider.SAF -> safSubPath = item.relativePath
                                            }
                                            scope.launch { loadCurrentItems() }
                                        }
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = if (item.isDirectory) "📁 ${item.name}" else "📄 ${item.name}",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = if (item.isDirectory) FontWeight.Bold else FontWeight.Normal,
                                        ),
                                        color = g.text,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = if (item.isDirectory) tr("مجلد") else GitFlashTreeHelper.formatSize(item.sizeBytes),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = AlaisaiMonoFontFamily),
                                        color = g.muted,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBatchDeleteConfirm && selectedRefs.isNotEmpty()) {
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
                        text = "${tr("تأكيد حذف المحدد")} (${selectedRefs.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.danger,
                    )
                    Text(
                        text = tr("سيُحذف كل عنصر محدد (بما في ذلك المجلدات المحددة) من الوجهة السحابية."),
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
                                val targets = items.filter { it.ref in selectedRefs }
                                showBatchDeleteConfirm = false
                                scope.launch {
                                    busy = true
                                    errorText = null
                                    var deleted = 0
                                    try {
                                        withContext(Dispatchers.IO) {
                                            for (t in targets) {
                                                when (provider) {
                                                    CloudSubProvider.GDRIVE -> driveClient.deleteItem(driveConnectedToken, t.ref)
                                                    CloudSubProvider.WEBDAV -> {
                                                        val parent = CloudSecurityPolicy.parentSubPath(t.relativePath)
                                                        activeDavProvider?.deleteAt(parent, t.name)
                                                    }
                                                    CloudSubProvider.SAF -> {
                                                        val parent = CloudSecurityPolicy.parentSubPath(t.relativePath)
                                                        activeSafProvider?.deleteAt(parent, t.name)
                                                    }
                                                }
                                                deleted++
                                            }
                                        }
                                        appendLog("ok", "🗑 حُذف $deleted عنصر بنجاح")
                                        loadCurrentItems()
                                    } catch (e: Exception) {
                                        errorText = e.message ?: "تعذّر حذف بعض العناصر"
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
}
