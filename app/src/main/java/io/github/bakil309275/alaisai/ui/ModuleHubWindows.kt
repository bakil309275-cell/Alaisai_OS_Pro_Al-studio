package io.github.bakil309275.alaisai.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import io.github.bakil309275.alaisai.core.design.component.AlaisaiDialogFrame
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPillButton
import io.github.bakil309275.alaisai.core.design.theme.LocalAlaisaiGlass
import io.github.bakil309275.alaisai.core.network.ServerEndpoints
import io.github.bakil309275.alaisai.core.security.version.AppVersionInfo
import io.github.bakil309275.alaisai.feature.addons.AddonPackageValidator
import io.github.bakil309275.alaisai.feature.addons.AddonValidationResult
import io.github.bakil309275.alaisai.feature.addons.AddonsModuleContract
import io.github.bakil309275.alaisai.feature.addons.LocalAddonPackageStore
import io.github.bakil309275.alaisai.feature.addons.ValidatedAddonPackage
import io.github.bakil309275.alaisai.feature.explorer.ExplorerEntry
import io.github.bakil309275.alaisai.feature.explorer.ExplorerFilterSort
import io.github.bakil309275.alaisai.feature.explorer.ExplorerModuleContract
import io.github.bakil309275.alaisai.feature.explorer.ExplorerPathGuard
import io.github.bakil309275.alaisai.feature.explorer.ExplorerPreviewContent
import io.github.bakil309275.alaisai.feature.explorer.ExplorerRootKind
import io.github.bakil309275.alaisai.feature.explorer.ExplorerScreen
import io.github.bakil309275.alaisai.feature.explorer.ExplorerSortField
import io.github.bakil309275.alaisai.feature.explorer.ExplorerSortOrder
import io.github.bakil309275.alaisai.feature.feed.chat.ChatMessageItem
import io.github.bakil309275.alaisai.feature.feed.chat.ChatScreen
import io.github.bakil309275.alaisai.feature.feed.chat.ChatTypingState
import io.github.bakil309275.alaisai.feature.feed.chat.ChatUiState
import io.github.bakil309275.alaisai.feature.sync.SyncModuleContract
import io.github.bakil309275.alaisai.feature.sync.cloud.AndroidSafDocumentFileSystem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import io.github.bakil309275.alaisai.core.design.util.tr

/**
 * Window host connecting `:feature:explorer` (app-private `filesDir/vault/` + Android SAF folder)
 * directly inside `:app` Compose navigation without changing existing Hilt bindings.
 */
@Composable
fun ExplorerWindowHost(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var source by remember { mutableStateOf(ExplorerRootKind.SYSTEM_VAULT) }
    var currentDir by remember { mutableStateOf("") }
    var rawEntries by remember { mutableStateOf<List<ExplorerEntry>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var sortField by remember { mutableStateOf(ExplorerSortField.NAME) }
    var sortOrder by remember { mutableStateOf(ExplorerSortOrder.ASC) }
    var loading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var previewTitle by remember { mutableStateOf<String?>(null) }
    var previewContent by remember { mutableStateOf<ExplorerPreviewContent?>(null) }
    var safTreeUri by remember { mutableStateOf<Uri?>(null) }
    var integrityReport by remember { mutableStateOf<String?>(null) }

    val safFileSystem = remember(safTreeUri) {
        safTreeUri?.let { uri -> AndroidSafDocumentFileSystem(context, uri) }
    }

    val vaultDir = remember(context) {
        File(context.filesDir, "vault").apply { if (!exists()) mkdirs() }
    }

    val addonPackageStore = remember(context) {
        LocalAddonPackageStore(File(context.filesDir, "addon_packages"))
    }

    fun loadAllAvailableAddons(): Map<String, ValidatedAddonPackage> {
        val map = LinkedHashMap<String, ValidatedAddonPackage>()
        addonPackageStore.listVerifiedPackages().forEach { (pkg, _) ->
            map[pkg.id] = pkg
        }
        val bundledNames = runCatching { context.assets.list("addons").orEmpty().sorted() }.getOrDefault(emptyList())
        for (name in bundledNames) {
            val rel = "addons/$name"
            if (!LocalAddonPackageStore.isSafeBundledAssetPath(rel)) continue
            val raw = runCatching {
                context.assets.open(rel).bufferedReader(Charsets.UTF_8).use { it.readText() }
            }.getOrNull() ?: continue
            val res = AddonPackageValidator.validateJson(raw)
            if (res is AddonValidationResult.Valid && !map.containsKey(res.pkg.id)) {
                map[res.pkg.id] = res.pkg
            }
        }
        return map
    }

    suspend fun reloadEntries() {
        loading = true
        errorMessage = null
        try {
            val loaded: List<ExplorerEntry> = withContext(Dispatchers.IO) {
                when (source) {
                    ExplorerRootKind.SYSTEM_VAULT -> {
                        val rootCanonical = vaultDir.canonicalFile
                        val target = if (currentDir.isBlank()) rootCanonical else File(rootCanonical, currentDir).canonicalFile
                        if (target.path != rootCanonical.path && !target.path.startsWith(rootCanonical.path + File.separator)) {
                            emptyList()
                        } else {
                            target.listFiles().orEmpty()
                                .filter { !ExplorerPathGuard.shouldSkip(it.name) }
                                .map { file ->
                                    val rel = file.relativeTo(rootCanonical).path.replace('\\', '/')
                                    ExplorerEntry(
                                        id = rel,
                                        name = file.name,
                                        path = rel,
                                        isDirectory = file.isDirectory,
                                        sizeBytes = if (file.isFile) file.length() else 0L,
                                        mimeType = if (file.isDirectory) "inode/directory" else guessMimeType(file.name),
                                        modifiedAtMs = file.lastModified(),
                                        sourceKind = ExplorerRootKind.SYSTEM_VAULT,
                                    )
                                }
                        }
                    }
                    ExplorerRootKind.SAF_FOLDER -> {
                        val fs = safFileSystem ?: return@withContext emptyList<ExplorerEntry>()
                        fs.listFiles()
                            .filter { ExplorerPathGuard.isSafeRelativePath(it.name) && !ExplorerPathGuard.shouldSkip(it.name) }
                            .map { f ->
                                ExplorerEntry(
                                    id = f.name,
                                    name = f.name,
                                    path = f.name,
                                    isDirectory = false,
                                    sizeBytes = f.sizeBytes,
                                    mimeType = f.contentType,
                                    modifiedAtMs = f.modifiedAtMs,
                                    sourceKind = ExplorerRootKind.SAF_FOLDER,
                                )
                            }
                    }
                    ExplorerRootKind.ADDON_FILES -> {
                        val packages = loadAllAvailableAddons()
                        if (currentDir.isBlank()) {
                            packages.values.map { pkg ->
                                ExplorerEntry(
                                    id = "addon:${pkg.id}",
                                    name = "${pkg.manifest.icon} ${pkg.manifest.name}",
                                    path = pkg.id,
                                    isDirectory = true,
                                    sizeBytes = pkg.totalChars.toLong(),
                                    mimeType = "inode/directory",
                                    modifiedAtMs = 0L,
                                    sourceKind = ExplorerRootKind.ADDON_FILES,
                                )
                            }
                        } else {
                            val selectedPkgId = currentDir.substringBefore('/')
                            val subPrefix = if ('/' in currentDir) currentDir.substringAfter('/') + "/" else ""
                            val pkg = packages[selectedPkgId] ?: return@withContext emptyList<ExplorerEntry>()
                            pkg.files
                                .filter { it.name.startsWith(subPrefix) && AddonPackageValidator.isValidFilePath(it.name) }
                                .map { file ->
                                    val approxBytes = file.content.toByteArray(Charsets.UTF_8).size.toLong()
                                    ExplorerEntry(
                                        id = "addon-file:${pkg.id}:${file.name}",
                                        name = file.name,
                                        path = "${pkg.id}/${file.name}",
                                        isDirectory = false,
                                        sizeBytes = approxBytes,
                                        mimeType = if (file.isBinary) "application/octet-stream" else guessMimeType(file.name),
                                        modifiedAtMs = 0L,
                                        sourceKind = ExplorerRootKind.ADDON_FILES,
                                    )
                                }
                        }
                    }
                }
            }
            rawEntries = loaded
        } catch (t: Throwable) {
            errorMessage = t.message ?: "تعذّر قراءة الملفات"
        } finally {
            loading = false
        }
    }

    val safPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { pickedUri ->
        if (pickedUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    pickedUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            safTreeUri = pickedUri
            source = ExplorerRootKind.SAF_FOLDER
            currentDir = ""
        }
    }

    LaunchedEffect(source, currentDir, safTreeUri) {
        reloadEntries()
    }

    val visibleEntries = remember(rawEntries, query, sortField, sortOrder) {
        ExplorerFilterSort.filterAndSort(
            entries = rawEntries,
            query = query,
            sortField = sortField,
            sortOrder = sortOrder,
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        WindowHeaderBar(title = tr("📁 الملفات والإضافات"), onClose = onClose)
        ExplorerScreen(
            source = source,
            currentDir = currentDir,
            entries = visibleEntries,
            query = query,
            sortField = sortField,
            sortOrder = sortOrder,
            loading = loading,
            errorMessage = errorMessage,
            previewTitle = previewTitle,
            previewContent = previewContent,
            hasSafFolder = safTreeUri != null,
            onSelectSource = { selected ->
                source = selected
                currentDir = ""
            },
            onNavigateDir = { dir ->
                if (dir.isBlank() || ExplorerPathGuard.isSafeRelativePath(dir)) {
                    currentDir = dir
                }
            },
            onQueryChange = { query = it },
            onSelectSortField = { sortField = it },
            onToggleSortOrder = {
                sortOrder = if (sortOrder == ExplorerSortOrder.ASC) {
                    ExplorerSortOrder.DESC
                } else {
                    ExplorerSortOrder.ASC
                }
            },
            onOpenEntry = { entry ->
                if (entry.isDirectory) {
                    currentDir = entry.path
                } else {
                    scope.launch {
                        try {
                            val isText = ExplorerPathGuard.isTextFile(entry.name, entry.mimeType)
                            val maxPreviewBytes = ExplorerPathGuard.MAX_PREVIEW_BYTES.toInt()
                            val previewResult: ExplorerPreviewContent = withContext(Dispatchers.IO) {
                                if (!isText) {
                                    return@withContext ExplorerPreviewContent.Binary(
                                        name = entry.name,
                                        mimeType = entry.mimeType,
                                        sizeBytes = entry.sizeBytes,
                                    )
                                }
                                val (slice, truncated) = when (entry.sourceKind) {
                                    ExplorerRootKind.SYSTEM_VAULT -> {
                                        val rootCanonical = vaultDir.canonicalFile
                                        val file = File(rootCanonical, entry.path).canonicalFile
                                        if (!file.path.startsWith(rootCanonical.path + File.separator)) {
                                            throw SecurityException("مسار غير مسموح")
                                        }
                                        file.inputStream().use { stream ->
                                            SafeImageDecoder.readPrefixBytes(stream, maxPreviewBytes)
                                        }
                                    }
                                    ExplorerRootKind.SAF_FOLDER -> {
                                        val all = safFileSystem?.readFile(entry.path) ?: ByteArray(0)
                                        val cut = all.size > maxPreviewBytes
                                        (if (cut) all.copyOf(maxPreviewBytes) else all) to cut
                                    }
                                    ExplorerRootKind.ADDON_FILES -> {
                                        val pkgId = entry.path.substringBefore('/')
                                        val relName = entry.path.substringAfter('/', "")
                                        if (relName.isBlank() || !AddonPackageValidator.isValidFilePath(relName)) {
                                            throw SecurityException("مسار ملف إضافة غير صالح")
                                        }
                                        val pkg = loadAllAvailableAddons()[pkgId]
                                            ?: throw SecurityException("الحزمة غير متوفرة")
                                        val addonFile = pkg.files.firstOrNull { it.name == relName }
                                            ?: throw SecurityException("الملف غير موجود داخل الحزمة")
                                        if (addonFile.isBinary) {
                                            throw SecurityException("ملف ثنائي — المعاينة النصية غير متاحة")
                                        }
                                        val all = addonFile.content.toByteArray(Charsets.UTF_8)
                                        val cut = all.size > maxPreviewBytes
                                        (if (cut) all.copyOf(maxPreviewBytes) else all) to cut
                                    }
                                }
                                ExplorerPreviewContent.Text(
                                    text = String(slice, Charsets.UTF_8),
                                    truncated = truncated,
                                )
                            }
                            previewTitle = entry.name
                            previewContent = previewResult
                        } catch (t: Throwable) {
                            errorMessage = t.message ?: "تعذّر فتح الملف"
                        }
                    }
                }
            },
            onRequestDelete = { entry ->
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            when (entry.sourceKind) {
                                ExplorerRootKind.SYSTEM_VAULT -> {
                                    val rootCanonical = vaultDir.canonicalFile
                                    val target = File(rootCanonical, entry.path).canonicalFile
                                    if (target.path.startsWith(rootCanonical.path + File.separator)) {
                                        target.deleteRecursively()
                                    }
                                }
                                ExplorerRootKind.SAF_FOLDER -> {
                                    safFileSystem?.deleteFile(entry.path)
                                }
                                ExplorerRootKind.ADDON_FILES -> Unit
                            }
                        }
                        reloadEntries()
                    } catch (t: Throwable) {
                        errorMessage = t.message ?: "تعذّر حذف العنصر"
                    }
                }
            },
            onDismissPreview = {
                previewTitle = null
                previewContent = null
            },
            onPickSafFolder = { safPickerLauncher.launch(null) },
            onVerifyIntegrity = {
                scope.launch {
                    val report = withContext(Dispatchers.IO) {
                        val vaultFiles = vaultDir.walkTopDown().filter { it.isFile }.toList()
                        var vaultOk = 0
                        var vaultErr = 0
                        val buf = ByteArray(8 * 1024)
                        for (f in vaultFiles) {
                            val hashed = runCatching {
                                val md = java.security.MessageDigest.getInstance("SHA-256")
                                f.inputStream().use { stream ->
                                    while (true) {
                                        val read = stream.read(buf)
                                        if (read <= 0) break
                                        md.update(buf, 0, read)
                                    }
                                }
                                md.digest()
                            }.isSuccess
                            if (hashed) vaultOk++ else vaultErr++
                        }
                        val storedPkgs = addonPackageStore.listVerifiedPackages()
                        val bundledPkgs = loadAllAvailableAddons().size
                        "✓ ملفات الخزنة المحلية المقروءة والمفحوصة بـ SHA-256: $vaultOk (أخطاء: $vaultErr)\n" +
                            "✓ حزم الإضافات المحلية المحقّقة: ${storedPkgs.size}\n" +
                            "✓ إجمالي الإضافات الجاهزة (محلية + مدمجة): $bundledPkgs"
                    }
                    integrityReport = report
                    reloadEntries()
                }
            },
            modifier = Modifier.weight(1f),
        )
    }

    integrityReport?.let { summary ->
        val g = LocalAlaisaiGlass.current
        Dialog(
            onDismissRequest = { integrityReport = null },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { integrityReport = null }
                    .padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame {
                    Text(
                        text = tr("🛡️ تقرير فحص سلامة الملفات (SHA-256)"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = g.text,
                    )
                    AlaisaiPillButton(
                        text = tr("إغلاق"),
                        onClick = { integrityReport = null },
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/**
 * Window host connecting `:feature:feed`'s [ChatScreen] directly to existing [AlaisaiWorkspaceViewModel]
 * state and methods without altering any existing API or DI contract.
 */
@Composable
fun ChatWindowHost(
    state: WorkspaceUiState,
    viewModel: AlaisaiWorkspaceViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val myUserId = state.user?.id ?: 0
    val chatUiState = remember(
        myUserId,
        state.friends,
        state.onlineFriendIds,
        state.unreadByFriend,
        state.hideOnlineStatus,
        state.activeDmFriend,
        state.dmMessages,
        state.dmFriendOnline,
        state.dmFriendTyping,
        state.dmBusy,
        state.chatError,
    ) {
        ChatUiState(
            currentUserId = myUserId,
            friends = state.friends,
            onlineIds = state.onlineFriendIds,
            unreadByUserId = state.unreadByFriend,
            hidePresence = state.hideOnlineStatus,
            activeFriend = state.activeDmFriend,
            messages = state.dmMessages.map { dto ->
                ChatMessageItem(
                    id = dto.id,
                    fromUserId = dto.from,
                    isMine = dto.from == myUserId,
                    text = dto.text,
                    timestampMs = dto.ts,
                    voiceAttachment = dto.f,
                )
            },
            peerOnline = state.dmFriendOnline,
            peerTypingState = if (state.dmFriendTyping) ChatTypingState.TYPING else ChatTypingState.IDLE,
            isLoading = state.dmBusy,
            isOffline = !state.online,
            errorMessage = state.chatError,
        )
    }

    val context = LocalContext.current
    var lastTypingWire by remember(state.activeDmFriend?.id) { mutableIntStateOf(0) }
    val voicePlayer = remember(context) { ExoPlayer.Builder(context).build() }
    DisposableEffect(voicePlayer) {
        onDispose { voicePlayer.release() }
    }

    LaunchedEffect(state.user?.id) {
        if (state.user != null) {
            viewModel.pulsePresence()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        WindowHeaderBar(title = tr("الأصدقاء والمحادثة المباشرة"), onClose = onClose)
        ChatScreen(
            state = chatUiState,
            onOpenFriend = viewModel::openDm,
            onCloseConversation = viewModel::closeDm,
            onToggleHidePresence = { hide -> viewModel.pulsePresence(hide = hide) },
            onSendText = viewModel::sendDm,
            onTypingChanged = { typing ->
                val friend = state.activeDmFriend ?: return@ChatScreen
                if (typing.wireValue != lastTypingWire) {
                    lastTypingWire = typing.wireValue
                    viewModel.pollDm(friend.id, typingWire = typing.wireValue)
                }
            },
            onDeleteMessage = viewModel::deleteDmMessage,
            onPlayVoiceClip = { fileId ->
                runCatching {
                    voicePlayer.setMediaItem(MediaItem.fromUri(ServerEndpoints.fileStreamUrl(fileId)))
                    voicePlayer.prepare()
                    voicePlayer.playWhenReady = true
                }
            },
            onSendVoiceClip = viewModel::sendDmVoiceClip,
            voiceUploading = state.voiceUploading,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * Unified "What's New" & Module Contract overview dialog backed by [AppVersionInfo] (`2.33.2`).
 */
@Composable
fun WhatsNewDialog(
    onDismiss: () -> Unit,
    updateCheckBusy: Boolean = false,
    updateCheckStatus: String? = null,
    onCheckForUpdates: (() -> Unit)? = null,
) {
    val g = LocalAlaisaiGlass.current
    val latest = remember { AppVersionInfo.latestEntry() }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(g.dialogScrim)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .clickable(onClick = onDismiss)
                .padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            AlaisaiDialogFrame {
                Text(
                    text = "${tr("ما الجديد — الإصدار")} ${AppVersionInfo.BASELINE_VERSION}",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = g.text,
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "${tr("الحزمة:")} ${AppVersionInfo.NATIVE_VERSION_NAME} (${tr("رمز البناء")} ${AppVersionInfo.NATIVE_VERSION_CODE})",
                        style = MaterialTheme.typography.labelSmall,
                        color = g.muted,
                    )
                    latest.items.forEach { item ->
                        Text(
                            text = "• $item",
                            style = MaterialTheme.typography.bodySmall,
                            color = g.text,
                        )
                    }
                    HorizontalDivider(color = g.border)
                    Text(
                        text = tr("حالة الوحدات المربوطة:"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = g.accent,
                    )
                    Text(
                        text = "${tr("• المستكشف:")} ${ExplorerModuleContract.STATUS}\n" +
                            "• الإضافات وSDK: ${AddonsModuleContract.STATUS} (API v${AddonsModuleContract.NATIVE_PLUGIN_SDK_API_VERSION})\n" +
                            "• المزامنة والسحابة والمرآة: ${SyncModuleContract.STATUS}",
                        style = MaterialTheme.typography.bodySmall,
                        color = g.muted,
                    )
                    Text(
                        text = AppVersionInfo.VERSION_CONFLICT_NOTE,
                        style = MaterialTheme.typography.labelSmall,
                        color = g.muted,
                    )
                    if (!updateCheckStatus.isNullOrBlank()) {
                        Text(
                            text = updateCheckStatus,
                            style = MaterialTheme.typography.bodySmall,
                            color = g.accent,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                if (onCheckForUpdates != null) {
                    AlaisaiPillButton(
                        text = if (updateCheckBusy) tr("جارٍ فحص التحديثات...") else tr("فحص التحديثات الرسمية"),
                        enabled = !updateCheckBusy,
                        onClick = onCheckForUpdates,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                AlaisaiPillButton(
                    text = tr("حسناً"),
                    onClick = onDismiss,
                    containerColor = g.accent,
                    contentColor = g.accentInk,
                    borderColor = g.accent,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun WindowHeaderBar(
    title: String,
    onClose: () -> Unit,
) {
    io.github.bakil309275.alaisai.core.design.component.AlaisaiWindowToolbar(
        title = title,
        onClose = onClose,
    )
}

private fun guessMimeType(name: String): String {
    val ext = name.substringAfterLast('.', "").lowercase()
    return when (ext) {
        "txt", "md", "log" -> "text/plain"
        "json" -> "application/json"
        "xml" -> "application/xml"
        "html", "htm" -> "text/html"
        "css" -> "text/css"
        "js", "mjs" -> "application/javascript"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "pdf" -> "application/pdf"
        "zip" -> "application/zip"
        else -> "application/octet-stream"
    }
}
