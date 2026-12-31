package io.github.bakil309275.alaisai.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import io.github.bakil309275.alaisai.core.database.entity.CloudSourceEntity
import io.github.bakil309275.alaisai.core.design.component.AlaisaiDialogFrame
import io.github.bakil309275.alaisai.core.design.component.AlaisaiFieldInput
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPanel
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPillButton
import io.github.bakil309275.alaisai.core.design.component.AlaisaiWindowToolbar
import io.github.bakil309275.alaisai.core.design.theme.LocalAlaisaiGlass
import io.github.bakil309275.alaisai.core.design.util.tr
import io.github.bakil309275.alaisai.core.network.api.CloudSyncFileDto
import io.github.bakil309275.alaisai.core.network.model.ChannelSettingsHelper
import io.github.bakil309275.alaisai.core.network.model.SafeUrlHelper
import io.github.bakil309275.alaisai.feature.sync.cloud.CloudSecurityPolicy
import io.github.bakil309275.alaisai.feature.sync.cloud.CloudStorageItem

/**
 * Native Cloud Storage Hub & real WebDAV/SAF File Browser matching `src/cloud.js` (`#hub-btn`)
 * and `assets/css/app.css`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CloudHubWindow(
    shortcutsCount: Int,
    notesCount: Int,
    hasCloudKey: Boolean,
    cloudStatusText: String,
    cloudFiles: List<CloudSyncFileDto>,
    cloudLoading: Boolean,
    cloudSources: List<CloudSourceEntity>,
    onSaveCloudKey: (String) -> Unit,
    onRefreshCloud: () -> Unit,
    onDeleteCloudFile: (String) -> Unit,
    onAddSource: (name: String, kind: String, url: String, note: String, username: String, password: String) -> Unit,
    onDeleteSource: (Long) -> Unit,
    onClose: () -> Unit,
    onUploadEncryptedSnapshot: (String) -> Unit = {},
    onAddSafFolder: (Uri, String) -> Unit = { _, _ -> },
    browserSource: CloudSourceEntity? = null,
    browserPath: String = "",
    browserItems: List<CloudStorageItem> = emptyList(),
    browserLoading: Boolean = false,
    browserError: String? = null,
    browserNotice: String? = null,
    browserNeedsAuth: Boolean = false,
    getWebDavUsernameHint: (Long) -> String = { "" },
    onOpenBrowser: (CloudSourceEntity) -> Unit = {},
    onCloseBrowser: () -> Unit = {},
    onNavigateBrowser: (String) -> Unit = {},
    onRefreshBrowser: () -> Unit = {},
    onSaveWebDavCreds: (Long, String, String) -> Unit = { _, _, _ -> },
    onCreateBrowserFolder: (String) -> Unit = {},
    onUploadUriToBrowser: (Uri) -> Unit = {},
    onDownloadBrowserFile: (CloudStorageItem, Uri) -> Unit = { _, _ -> },
    onRenameBrowserEntry: (CloudStorageItem, String) -> Unit = { _, _ -> },
    onDeleteBrowserEntry: (CloudStorageItem) -> Unit = {},
    googleDriveConnected: Boolean = false,
    googleDriveClientId: String = "",
    googleDriveBusy: Boolean = false,
    googleDriveError: String? = null,
    onConnectGoogleDrive: (String) -> String? = { null },
    onOpenGoogleDriveBrowser: () -> Unit = {},
    onDisconnectGoogleDrive: () -> Unit = {},
) {
    val g = LocalAlaisaiGlass.current
    val context = LocalContext.current

    // Cloud key, encryption passphrase, and credentials strictly kept in plain remember.
    var keyInput by remember { mutableStateOf("") }
    var gdriveClientIdInput by remember(googleDriveClientId) { mutableStateOf(googleDriveClientId) }
    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var showCloudEncDialog by remember { mutableStateOf(false) }
    var cloudEncPassphrase by remember { mutableStateOf("") }
    val hubPrefs = remember(context) {
        context.getSharedPreferences("alaisai_cloud_hub_prefs", Context.MODE_PRIVATE)
    }
    var defaultWriteKey by remember {
        mutableStateOf(hubPrefs.getString("default_write_source", "local") ?: "local")
    }
    var primaryStorageKey by remember {
        mutableStateOf(hubPrefs.getString("primary_storage_source", if (hasCloudKey) "alaisai_cloud" else "local") ?: "local")
    }
    var showAllFilesDialog by rememberSaveable { mutableStateOf(false) }
    var allFilesQuery by rememberSaveable { mutableStateOf("") }
    var showDefaultWriteDialog by rememberSaveable { mutableStateOf(false) }
    var showPrimaryStorageDialog by rememberSaveable { mutableStateOf(false) }

    var srcName by rememberSaveable { mutableStateOf("") }
    var srcUrl by rememberSaveable { mutableStateOf("") }
    var srcNote by rememberSaveable { mutableStateOf("") }
    var srcUser by remember { mutableStateOf("") }
    var srcPass by remember { mutableStateOf("") }
    var srcKindIdx by rememberSaveable { mutableIntStateOf(0) } // 0 = link, 1 = webdav

    var showNewFolderDialog by rememberSaveable { mutableStateOf(false) }
    var newFolderName by rememberSaveable { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<CloudStorageItem?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<CloudStorageItem?>(null) }
    var pendingDownloadItem by remember { mutableStateOf<CloudStorageItem?>(null) }
    var showManualWebDavAuth by remember(browserSource?.id) { mutableStateOf(false) }
    var davAuthUser by remember(browserSource?.id, browserNeedsAuth, showManualWebDavAuth) {
        mutableStateOf(browserSource?.let { getWebDavUsernameHint(it.id) }.orEmpty())
    }
    var davAuthPass by remember(browserSource?.id, browserNeedsAuth, showManualWebDavAuth) { mutableStateOf("") }

    val safFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, flags)
            }.recoverCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val label = uri.lastPathSegment?.substringAfter(':')?.substringAfterLast('/').orEmpty()
                .ifBlank { "مجلد على الجهاز" }
            onAddSafFolder(uri, label)
        }
    }

    val uploadDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            onUploadUriToBrowser(uri)
        }
    }

    val downloadDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*"),
    ) { targetUri: Uri? ->
        val item = pendingDownloadItem
        pendingDownloadItem = null
        if (targetUri != null && item != null) {
            onDownloadBrowserFile(item, targetUri)
        }
    }

    val activeTitle = if (browserSource != null) {
        val icon = if (browserSource.kind == "saf_folder") "📁" else "☁️"
        "$icon ${browserSource.name}"
    } else {
        tr("💽 مساحات التخزين والسحابة")
    }

    BackHandler(enabled = showAllFilesDialog || showDefaultWriteDialog || showPrimaryStorageDialog || browserSource != null) {
        when {
            showAllFilesDialog -> showAllFilesDialog = false
            showDefaultWriteDialog -> showDefaultWriteDialog = false
            showPrimaryStorageDialog -> showPrimaryStorageDialog = false
            browserSource != null -> onCloseBrowser()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(g.panel),
    ) {
        AlaisaiWindowToolbar(
            title = activeTitle,
            onClose = {
                if (browserSource != null) onCloseBrowser() else onClose()
            },
            extraActions = {
                if (browserSource == null) {
                    AlaisaiPillButton(
                        text = tr("+ إضافة"),
                        onClick = { showAddDialog = true },
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                    )
                } else {
                    AlaisaiPillButton(
                        text = tr("↻ تحديث"),
                        onClick = onRefreshBrowser,
                        enabled = !browserLoading,
                    )
                }
            },
        )
        if (cloudLoading || browserLoading) {
            LinearProgressIndicator(color = g.accent, trackColor = g.panel2, modifier = Modifier.fillMaxWidth())
        }

        if (browserSource != null) {
            CloudSourceFileBrowser(
                source = browserSource,
                currentPath = browserPath,
                items = browserItems,
                loading = browserLoading,
                error = browserError,
                notice = browserNotice,
                onBackToSources = onCloseBrowser,
                onNavigate = onNavigateBrowser,
                onRefresh = onRefreshBrowser,
                onOpenNewFolder = {
                    newFolderName = ""
                    showNewFolderDialog = true
                },
                onPickUpload = { uploadDocumentLauncher.launch(arrayOf("*/*")) },
                onDownload = { item ->
                    pendingDownloadItem = item
                    downloadDocumentLauncher.launch(item.name)
                },
                onRename = { item ->
                    renameTarget = item
                    renameInput = item.name
                },
                onRequestDelete = { item -> deleteTarget = item },
                onReauthWebDav = {
                    showManualWebDavAuth = true
                },
                onRelinkSaf = { safFolderLauncher.launch(null) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    val totalSourcesCount = 1 + (if (hasCloudKey) 1 else 0) + cloudSources.size
                    val usedBytes = remember(cloudFiles) { cloudFiles.sumOf { it.size } }
                    val unknownQuotaCount = cloudSources.size + (if (hasCloudKey) 1 else 0)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = tr("اربط عدداً غير محدود من المصادر لتجتمع في مساحة واحدة: جهازك، العيسائي كلاود، WebDAV، مجلد على القرص، أو مكتبة روابط."),
                            style = MaterialTheme.typography.bodySmall,
                            color = g.muted,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AlaisaiPanel(modifier = Modifier.weight(1f), contentPadding = 10.dp) {
                                Text(
                                    text = totalSourcesCount.toString(),
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = g.accent,
                                )
                                Text(
                                    text = tr("مصدر"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = g.muted,
                                )
                            }
                            AlaisaiPanel(modifier = Modifier.weight(1f), contentPadding = 10.dp) {
                                Text(
                                    text = ChannelSettingsHelper.formatStorageSize(usedBytes),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = g.text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = tr("مستخدَم"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = g.muted,
                                )
                            }
                            AlaisaiPanel(modifier = Modifier.weight(1f), contentPadding = 10.dp) {
                                Text(
                                    text = "700 ${tr("م.ب")}",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = g.text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (unknownQuotaCount > 0) "${tr("السعة المعروفة")} (+$unknownQuotaCount)" else tr("السعة المعروفة"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = g.muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AlaisaiPillButton(
                                text = tr("＋ ربط مصدر"),
                                onClick = { showAddDialog = true },
                                containerColor = g.accent,
                                contentColor = g.accentInk,
                                borderColor = g.accent,
                            )
                            AlaisaiPillButton(
                                text = "🗂 ${tr("كل الملفات")}",
                                onClick = {
                                    allFilesQuery = ""
                                    showAllFilesDialog = true
                                },
                            )
                            AlaisaiPillButton(
                                text = "⚙️ ${tr("الكتابة الافتراضية")}",
                                onClick = { showDefaultWriteDialog = true },
                            )
                            AlaisaiPillButton(
                                text = "🛡 ${tr("التخزين الأساسي")}",
                                onClick = { showPrimaryStorageDialog = true },
                            )
                        }
                    }
                }

                item {
                    AlaisaiPanel {
                        Text(
                            text = tr("📱 هذا الجهاز (التخزين المحلي)"),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                        )
                        Text(
                            text = "التطبيقات المثبتة: $shortcutsCount · الملاحظات المحفوظة: $notesCount · كاش الوسائط حتى 700 ${tr("م.ب")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = g.muted,
                        )
                        AlaisaiPillButton(
                            text = tr("📁 ربط مجلد على الجهاز (SAF)"),
                            onClick = { safFolderLauncher.launch(null) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                item {
                    AlaisaiPanel {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = tr("☁️ العيسائي كلاود"),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = g.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (hasCloudKey) {
                                AlaisaiPillButton(
                                    text = tr("↻ تحديث"),
                                    onClick = onRefreshCloud,
                                    enabled = !cloudLoading,
                                )
                            }
                        }

                        if (!hasCloudKey) {
                            Text(
                                text = tr("أدخل مفتاح العيسائي كلاود (يبدأ بـ alc_) لحفظه مشفّراً على جهازك والوصول إلى /sync."),
                                style = MaterialTheme.typography.bodySmall,
                                color = g.muted,
                            )
                            AlaisaiFieldInput(
                                value = keyInput,
                                onValueChange = { keyInput = it },
                                placeholder = tr("مفتاح السحابة (alc_...)"),
                                visualTransformation = PasswordVisualTransformation(),
                            )
                            AlaisaiPillButton(
                                text = tr("ربط وفحص المفتاح"),
                                enabled = keyInput.isNotBlank(),
                                onClick = {
                                    onSaveCloudKey(keyInput)
                                    keyInput = ""
                                },
                                containerColor = g.accent,
                                contentColor = g.accentInk,
                                borderColor = g.accent,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            if (cloudStatusText.isNotBlank()) {
                                Text(
                                    text = cloudStatusText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (cloudStatusText.contains("✅")) g.success else g.danger,
                                )
                            }
                            if (cloudFiles.isNotEmpty()) {
                                HorizontalDivider(color = g.border)
                                cloudFiles.forEach { file ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                file.key,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = g.text,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                "${file.size / 1024} ${tr("ك.ب")}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = g.muted,
                                            )
                                        }
                                        AlaisaiPillButton(
                                            text = tr("حذف"),
                                            onClick = { onDeleteCloudFile(file.key) },
                                            containerColor = g.dangerBtn,
                                            contentColor = g.toolbarInk,
                                            borderColor = g.dangerBtn,
                                        )
                                    }
                                }
                            }
                            AlaisaiPillButton(
                                text = tr("🔐 رفع نسخة مشفّرة إلى السحابة"),
                                enabled = !cloudLoading,
                                onClick = {
                                    cloudEncPassphrase = ""
                                    showCloudEncDialog = true
                                },
                                containerColor = g.accent,
                                contentColor = g.accentInk,
                                borderColor = g.accent,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            AlaisaiPillButton(
                                text = tr("فصل مفتاح السحابة"),
                                onClick = { onSaveCloudKey("") },
                                containerColor = g.dangerBtn.copy(alpha = 0.25f),
                                contentColor = g.danger,
                                borderColor = g.dangerBtn,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                item {
                    AlaisaiPanel {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = tr("🟢 Google Drive (OAuth 2.0 PKCE)"),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = g.text,
                                modifier = Modifier.weight(1f),
                            )
                            if (googleDriveConnected) {
                                Text(
                                    text = tr("متصل"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = g.success,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        if (!googleDriveError.isNullOrBlank()) {
                            Text(
                                text = googleDriveError,
                                style = MaterialTheme.typography.bodySmall,
                                color = g.danger,
                            )
                        }
                        if (!googleDriveConnected) {
                            Text(
                                text = tr("يستخدم OAuth 2.0 + PKCE (S256) بصلاحية مجلد التطبيق فقط (drive.file) دون تخزين أي client_secret داخل التطبيق."),
                                style = MaterialTheme.typography.bodySmall,
                                color = g.muted,
                            )
                            AlaisaiFieldInput(
                                value = gdriveClientIdInput,
                                onValueChange = { gdriveClientIdInput = it },
                                placeholder = tr("Google OAuth Client ID (*.apps.googleusercontent.com)"),
                            )
                            AlaisaiPillButton(
                                text = if (googleDriveBusy) tr("جارٍ الربط...") else tr("تسجيل الدخول وربط Google Drive"),
                                enabled = gdriveClientIdInput.isNotBlank() && !googleDriveBusy,
                                onClick = {
                                    val authUrl = onConnectGoogleDrive(gdriveClientIdInput)
                                    if (!authUrl.isNullOrBlank() && SafeUrlHelper.isSafeHttpsUrl(authUrl)) {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(authUrl)).apply {
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                },
                                            )
                                        }
                                    }
                                },
                                containerColor = g.accent,
                                contentColor = g.accentInk,
                                borderColor = g.accent,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            Text(
                                text = tr("تم حفظ الجلسة مشفّرةً محلياً مع تجديد تلقائي للرمز عند انتهائه."),
                                style = MaterialTheme.typography.bodySmall,
                                color = g.muted,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AlaisaiPillButton(
                                    text = tr("تصفّح الملفات"),
                                    enabled = !googleDriveBusy,
                                    onClick = onOpenGoogleDriveBrowser,
                                    containerColor = g.accent,
                                    contentColor = g.accentInk,
                                    borderColor = g.accent,
                                    modifier = Modifier.weight(1f),
                                )
                                AlaisaiPillButton(
                                    text = tr("فصل وإلغاء الربط"),
                                    enabled = !googleDriveBusy,
                                    onClick = onDisconnectGoogleDrive,
                                    containerColor = g.dangerBtn.copy(alpha = 0.25f),
                                    contentColor = g.danger,
                                    borderColor = g.dangerBtn,
                                )
                            }
                        }
                    }
                }

                item {
                    Text(
                        text = tr("مكتبة الروابط ومصادر WebDAV"),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                }

                if (cloudSources.isEmpty()) {
                    item {
                        AlaisaiPanel(backgroundColor = g.glass) {
                            Text(
                                text = tr("اضغط «+ إضافة» بالأعلى لإضافة رابط HTTPS أو خادم WebDAV."),
                                style = MaterialTheme.typography.bodySmall,
                                color = g.muted,
                            )
                        }
                    }
                } else {
                    items(cloudSources, key = { it.id }) { src ->
                        val isBrowsable = src.kind == "webdav" || src.kind == "saf_folder" || src.kind == "gdrive"
                        AlaisaiPanel(
                            modifier = Modifier.clickable {
                                if (isBrowsable) {
                                    onOpenBrowser(src)
                                } else if (SafeUrlHelper.isSafeHttpsUrl(src.url)) {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(src.url.trim())))
                                    }
                                }
                            },
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    when (src.kind) {
                                        "webdav" -> "☁️"
                                        "saf_folder" -> "📁"
                                        "gdrive" -> "🟢"
                                        else -> "🔗"
                                    },
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    val isDefaultWrite = defaultWriteKey == "src:${src.id}"
                                    val isPrimary = primaryStorageKey == "src:${src.id}"
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = src.name,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = g.text,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (isDefaultWrite) {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = g.accent.copy(alpha = 0.16f),
                                                border = BorderStroke(1.dp, g.accent.copy(alpha = 0.5f)),
                                            ) {
                                                Text(
                                                    text = tr("الكتابة الافتراضية"),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = g.accent,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                        if (isPrimary) {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = g.success.copy(alpha = 0.16f),
                                                border = BorderStroke(1.dp, g.success.copy(alpha = 0.5f)),
                                            ) {
                                                Text(
                                                    text = tr("أساسي"),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = g.success,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                    }
                                    if (src.url.isNotBlank()) {
                                        Text(
                                            src.url,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = g.accent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (src.note.isNotBlank()) {
                                        Text(
                                            src.note,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = g.muted,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (isBrowsable) {
                                    AlaisaiPillButton(
                                        text = tr("تصفّح الملفات"),
                                        onClick = { onOpenBrowser(src) },
                                        containerColor = g.accent,
                                        contentColor = g.accentInk,
                                        borderColor = g.accent,
                                    )
                                }
                                AlaisaiPillButton(
                                    text = tr("حذف"),
                                    onClick = { onDeleteSource(src.id) },
                                    containerColor = g.dangerBtn,
                                    contentColor = g.toolbarInk,
                                    borderColor = g.dangerBtn,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        Dialog(
            onDismissRequest = { showAddDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { showAddDialog = false }
                    .padding(12.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                    Text(
                        text = tr("إضافة مصدر تخزين أو رابط"),
                        style = MaterialTheme.typography.titleLarge,
                        color = g.text,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(tr("رابط HTTPS"), "WebDAV").forEachIndexed { idx, label ->
                            val selected = srcKindIdx == idx
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) g.accent else g.glass,
                                border = BorderStroke(1.dp, if (selected) g.accent else g.border),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { srcKindIdx = idx },
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        color = if (selected) g.accentInk else g.text,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                    AlaisaiFieldInput(
                        value = srcName,
                        onValueChange = { srcName = it },
                        placeholder = tr("الاسم"),
                    )
                    AlaisaiFieldInput(
                        value = srcUrl,
                        onValueChange = { srcUrl = it },
                        placeholder = if (srcKindIdx == 1) tr("https:// أو محلي http://127.0.0.1:8080") else tr("الرابط (https://...)"),
                    )
                    if (srcKindIdx == 1 && srcUrl.trim().startsWith("http://", ignoreCase = true) &&
                        !io.github.bakil309275.alaisai.feature.sync.cloud.CloudSecurityPolicy.isAndroidOsCleartextAllowed(srcUrl)
                    ) {
                        Text(
                            text = tr("ملاحظة أمان: يسمح النظام بـ HTTP غير المشفّر لـ localhost و 127.0.0.1 فقط؛ لخوادم الشبكة المحلية استخدم HTTPS أو نفقاً محلياً."),
                            style = MaterialTheme.typography.labelSmall,
                            color = g.warn,
                        )
                    }
                    if (srcKindIdx == 1) {
                        AlaisaiFieldInput(
                            value = srcUser,
                            onValueChange = { srcUser = it },
                            placeholder = tr("اسم المستخدم (اختياري)"),
                        )
                        AlaisaiFieldInput(
                            value = srcPass,
                            onValueChange = { srcPass = it },
                            placeholder = tr("كلمة المرور (تُحفظ مشفّرة)"),
                            visualTransformation = PasswordVisualTransformation(),
                        )
                    }
                    AlaisaiFieldInput(
                        value = srcNote,
                        onValueChange = { srcNote = it },
                        placeholder = tr("ملاحظة (اختياري)"),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr("حفظ"),
                            enabled = srcName.isNotBlank() && srcUrl.isNotBlank(),
                            onClick = {
                                onAddSource(
                                    srcName,
                                    if (srcKindIdx == 1) "webdav" else "link",
                                    srcUrl,
                                    srcNote,
                                    if (srcKindIdx == 1) srcUser else "",
                                    if (srcKindIdx == 1) srcPass else "",
                                )
                                srcName = ""
                                srcUrl = ""
                                srcNote = ""
                                srcUser = ""
                                srcPass = ""
                                showAddDialog = false
                            },
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = tr("إلغاء"),
                            onClick = {
                                srcPass = ""
                                showAddDialog = false
                            },
                        )
                    }
                }
            }
        }
    }

    if (showCloudEncDialog) {
        Dialog(
            onDismissRequest = { showCloudEncDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { showCloudEncDialog = false }
                    .padding(12.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                    Text(
                        text = tr("رفع نسخة مشفّرة للسحابة"),
                        style = MaterialTheme.typography.titleLarge,
                        color = g.text,
                    )
                    Text(
                        text = tr("سيتم تشفير بيانات التطبيقات والملاحظات والمصادر محلياً بصيغة alaisai-backup v2 قبل الرفع."),
                        style = MaterialTheme.typography.bodySmall,
                        color = g.muted,
                    )
                    AlaisaiFieldInput(
                        value = cloudEncPassphrase,
                        onValueChange = { cloudEncPassphrase = it },
                        placeholder = tr("عبارة التشفير (8 أحرف فأكثر)"),
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr("تشفير ورفع"),
                            enabled = cloudEncPassphrase.length >= 8,
                            onClick = {
                                val pw = cloudEncPassphrase
                                cloudEncPassphrase = ""
                                showCloudEncDialog = false
                                onUploadEncryptedSnapshot(pw)
                            },
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = tr("إلغاء"),
                            onClick = {
                                cloudEncPassphrase = ""
                                showCloudEncDialog = false
                            },
                        )
                    }
                }
            }
        }
    }

    if (browserSource != null && browserSource.kind == "webdav" && (browserNeedsAuth || showManualWebDavAuth)) {
        Dialog(
            onDismissRequest = {
                showManualWebDavAuth = false
                if (browserNeedsAuth) onCloseBrowser()
            },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(12.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                    Text(
                        text = tr("بيانات الدخول لخادم WebDAV"),
                        style = MaterialTheme.typography.titleLarge,
                        color = g.text,
                    )
                    Text(
                        text = tr("تُحفظ بيانات الدخول مشفّرةً داخل خزنة Android Keystore / Tink على جهازك فقط."),
                        style = MaterialTheme.typography.bodySmall,
                        color = g.muted,
                    )
                    if (!browserError.isNullOrBlank()) {
                        Text(text = browserError, style = MaterialTheme.typography.bodySmall, color = g.danger)
                    }
                    AlaisaiFieldInput(
                        value = davAuthUser,
                        onValueChange = { davAuthUser = it },
                        placeholder = tr("اسم المستخدم"),
                    )
                    AlaisaiFieldInput(
                        value = davAuthPass,
                        onValueChange = { davAuthPass = it },
                        placeholder = tr("كلمة المرور"),
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr("حفظ والاتصال"),
                            enabled = davAuthUser.isNotBlank(),
                            onClick = {
                                val u = davAuthUser
                                val p = davAuthPass
                                davAuthPass = ""
                                showManualWebDavAuth = false
                                onSaveWebDavCreds(browserSource.id, u, p)
                            },
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = tr("إلغاء"),
                            onClick = {
                                davAuthPass = ""
                                val mustClose = browserNeedsAuth
                                showManualWebDavAuth = false
                                if (mustClose) onCloseBrowser()
                            },
                        )
                    }
                }
            }
        }
    }

    if (showNewFolderDialog) {
        Dialog(
            onDismissRequest = { showNewFolderDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { showNewFolderDialog = false }
                    .padding(12.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                    Text(
                        text = tr("إنشاء مجلد جديد"),
                        style = MaterialTheme.typography.titleLarge,
                        color = g.text,
                    )
                    AlaisaiFieldInput(
                        value = newFolderName,
                        onValueChange = { newFolderName = it },
                        placeholder = tr("اسم المجلد"),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr("إنشاء"),
                            enabled = newFolderName.isNotBlank(),
                            onClick = {
                                val name = newFolderName.trim()
                                newFolderName = ""
                                showNewFolderDialog = false
                                onCreateBrowserFolder(name)
                            },
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = tr("إلغاء"),
                            onClick = { showNewFolderDialog = false },
                        )
                    }
                }
            }
        }
    }

    val pendingRename = renameTarget
    if (pendingRename != null) {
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
                    Text(
                        text = tr("إعادة تسمية"),
                        style = MaterialTheme.typography.titleLarge,
                        color = g.text,
                    )
                    AlaisaiFieldInput(
                        value = renameInput,
                        onValueChange = { renameInput = it },
                        placeholder = tr("الاسم الجديد"),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr("حفظ"),
                            enabled = renameInput.isNotBlank() && renameInput.trim() != pendingRename.name,
                            onClick = {
                                val target = pendingRename
                                val next = renameInput.trim()
                                renameTarget = null
                                onRenameBrowserEntry(target, next)
                            },
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = tr("إلغاء"),
                            onClick = { renameTarget = null },
                        )
                    }
                }
            }
        }
    }

    val pendingDelete = deleteTarget
    if (pendingDelete != null) {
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
                    Text(
                        text = tr("تأكيد الحذف"),
                        style = MaterialTheme.typography.titleLarge,
                        color = g.text,
                    )
                    Text(
                        text = pendingDelete.name,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.danger,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr("حذف"),
                            onClick = {
                                val target = pendingDelete
                                deleteTarget = null
                                onDeleteBrowserEntry(target)
                            },
                            containerColor = g.dangerBtn,
                            contentColor = g.toolbarInk,
                            borderColor = g.dangerBtn,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = tr("إلغاء"),
                            onClick = { deleteTarget = null },
                        )
                    }
                }
            }
        }
    }

    if (showAllFilesDialog) {
        val cleanQ = allFilesQuery.trim()
        val matchedCloud = cloudFiles.filter {
            cleanQ.isEmpty() || it.key.contains(cleanQ, ignoreCase = true)
        }
        val browsableSources = cloudSources.filter { it.kind == "webdav" || it.kind == "saf_folder" }
            .filter { cleanQ.isEmpty() || it.name.contains(cleanQ, ignoreCase = true) || it.url.contains(cleanQ, ignoreCase = true) }
        Dialog(
            onDismissRequest = { showAllFilesDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { showAllFilesDialog = false }
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                    Text(
                        text = "🗂 ${tr("كل الملفات")} (${matchedCloud.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    AlaisaiFieldInput(
                        value = allFilesQuery,
                        onValueChange = { allFilesQuery = it },
                        placeholder = tr("🔍 بحث في الملفات والمصادر"),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (matchedCloud.isNotEmpty()) {
                            Text(tr("☁️ العيسائي كلاود"), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = g.accent)
                            matchedCloud.forEach { file ->
                                AlaisaiPanel(backgroundColor = g.panel, contentPadding = 10.dp) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(file.key, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = g.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(ChannelSettingsHelper.formatStorageSize(file.size), style = MaterialTheme.typography.labelSmall, color = g.muted)
                                        }
                                        AlaisaiPillButton(
                                            text = tr("حذف"),
                                            onClick = { onDeleteCloudFile(file.key) },
                                            containerColor = g.dangerBtn,
                                            contentColor = g.toolbarInk,
                                            borderColor = g.dangerBtn,
                                        )
                                    }
                                }
                            }
                        }
                        if (browsableSources.isNotEmpty()) {
                            Text(tr("المصادر القابلة للتصفّح"), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = g.accent)
                            browsableSources.forEach { src ->
                                AlaisaiPanel(
                                    backgroundColor = g.panel,
                                    contentPadding = 10.dp,
                                    modifier = Modifier.clickable {
                                        showAllFilesDialog = false
                                        onOpenBrowser(src)
                                    },
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "${if (src.kind == "saf_folder") "📁" else "☁️"} ${src.name}",
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                            color = g.text,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(tr("تصفّح الملفات"), style = MaterialTheme.typography.labelSmall, color = g.accent)
                                    }
                                }
                            }
                        }
                        if (matchedCloud.isEmpty() && browsableSources.isEmpty()) {
                            Text(tr("لا توجد ملفات أو مصادر مطابقة حالياً."), style = MaterialTheme.typography.bodySmall, color = g.muted)
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (hasCloudKey) {
                            AlaisaiPillButton(
                                text = tr("↻ تحديث"),
                                onClick = onRefreshCloud,
                                enabled = !cloudLoading,
                                containerColor = g.accent,
                                contentColor = g.accentInk,
                                borderColor = g.accent,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        AlaisaiPillButton(
                            text = tr("إغلاق"),
                            onClick = { showAllFilesDialog = false },
                            modifier = if (hasCloudKey) Modifier else Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }

    if (showDefaultWriteDialog || showPrimaryStorageDialog) {
        val isPrimaryModal = showPrimaryStorageDialog
        val activeKey = if (isPrimaryModal) primaryStorageKey else defaultWriteKey
        val options = buildList {
            add("local" to tr("📱 هذا الجهاز (التخزين المحلي)"))
            if (hasCloudKey) add("alaisai_cloud" to tr("☁️ العيسائي كلاود"))
            cloudSources.filter { it.kind == "webdav" || it.kind == "saf_folder" }.forEach { src ->
                val icon = if (src.kind == "saf_folder") "📁" else "☁️"
                add("src:${src.id}" to "$icon ${src.name}")
            }
        }
        Dialog(
            onDismissRequest = {
                showDefaultWriteDialog = false
                showPrimaryStorageDialog = false
            },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable {
                        showDefaultWriteDialog = false
                        showPrimaryStorageDialog = false
                    }
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                    Text(
                        text = if (isPrimaryModal) "🛡 ${tr("التخزين الأساسي")}" else "⚙️ ${tr("الكتابة الافتراضية")}",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    Text(
                        text = if (isPrimaryModal) {
                            tr("اجعل هذا الجهاز أو العيسائي كلاود أو WebDAV أو مجلد SAF مرجعاً أساسياً لنسخك المشفّرة.")
                        } else {
                            tr("اختر الوجهة الافتراضية لحفظ الملفات الجديدة تلقائياً.")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = g.muted,
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        options.forEach { (key, label) ->
                            val selected = activeKey == key
                            AlaisaiPanel(
                                backgroundColor = if (selected) g.accent.copy(alpha = 0.14f) else g.panel,
                                borderColor = if (selected) g.accent else g.border,
                                contentPadding = 10.dp,
                                modifier = Modifier.clickable {
                                    if (isPrimaryModal) {
                                        primaryStorageKey = key
                                        hubPrefs.edit().putString("primary_storage_source", key).apply()
                                    } else {
                                        defaultWriteKey = key
                                        hubPrefs.edit().putString("default_write_source", key).apply()
                                    }
                                },
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(label, style = MaterialTheme.typography.bodySmall.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal), color = g.text)
                                    if (selected) {
                                        Text("✅", color = g.accent)
                                    }
                                }
                            }
                        }
                    }
                    if (isPrimaryModal && activeKey.startsWith("src:")) {
                        val selectedSrcId = activeKey.removePrefix("src:").toLongOrNull()
                        val selectedSrc = cloudSources.firstOrNull {
                            it.id == selectedSrcId && (it.kind == "webdav" || it.kind == "saf_folder")
                        }
                        if (selectedSrc != null) {
                            AlaisaiPillButton(
                                text = "📂 ${tr("تصفّح الملفات")} — ${selectedSrc.name}",
                                onClick = {
                                    showPrimaryStorageDialog = false
                                    onOpenBrowser(selectedSrc)
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    if (isPrimaryModal && hasCloudKey) {
                        AlaisaiPillButton(
                            text = tr("🔐 رفع نسخة مشفّرة الآن"),
                            onClick = {
                                showPrimaryStorageDialog = false
                                cloudEncPassphrase = ""
                                showCloudEncDialog = true
                            },
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    AlaisaiPillButton(
                        text = tr("إغلاق"),
                        onClick = {
                            showDefaultWriteDialog = false
                            showPrimaryStorageDialog = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CloudSourceFileBrowser(
    source: CloudSourceEntity,
    currentPath: String,
    items: List<CloudStorageItem>,
    loading: Boolean,
    error: String?,
    notice: String?,
    onBackToSources: () -> Unit,
    onNavigate: (String) -> Unit,
    onRefresh: () -> Unit,
    onOpenNewFolder: () -> Unit,
    onPickUpload: () -> Unit,
    onDownload: (CloudStorageItem) -> Unit,
    onRename: (CloudStorageItem) -> Unit,
    onRequestDelete: (CloudStorageItem) -> Unit,
    onReauthWebDav: () -> Unit,
    onRelinkSaf: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val g = LocalAlaisaiGlass.current
    val breadcrumbs = remember(currentPath) {
        if (currentPath.isBlank()) emptyList() else currentPath.split('/')
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            AlaisaiPanel(backgroundColor = g.glass) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AlaisaiPillButton(
                        text = tr("← رجوع للمصادر"),
                        onClick = onBackToSources,
                    )
                    if (currentPath.isNotBlank()) {
                        AlaisaiPillButton(
                            text = tr("↑ المجلد الأعلى"),
                            onClick = {
                                val parent = runCatching { CloudSecurityPolicy.parentSubPath(currentPath) }.getOrDefault("")
                                onNavigate(parent)
                            },
                        )
                    }
                    AlaisaiPillButton(
                        text = tr("+ مجلد جديد"),
                        onClick = onOpenNewFolder,
                        enabled = !loading,
                    )
                    AlaisaiPillButton(
                        text = tr("⬆️ رفع ملف"),
                        onClick = onPickUpload,
                        enabled = !loading,
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                    )
                }

                // Breadcrumbs
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (currentPath.isBlank()) g.accent else g.panel2,
                        modifier = Modifier.clickable { onNavigate("") },
                    ) {
                        Text(
                            text = tr("الجذر"),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (currentPath.isBlank()) g.accentInk else g.text,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    breadcrumbs.forEachIndexed { idx, seg ->
                        val targetPath = breadcrumbs.take(idx + 1).joinToString("/")
                        val isLast = idx == breadcrumbs.lastIndex
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isLast) g.accent else g.panel2,
                            modifier = Modifier.clickable { onNavigate(targetPath) },
                        ) {
                            Text(
                                text = seg,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (isLast) g.accentInk else g.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }

        if (!notice.isNullOrBlank()) {
            item {
                AlaisaiPanel(backgroundColor = g.success.copy(alpha = 0.14f)) {
                    Text(
                        text = notice,
                        style = MaterialTheme.typography.bodySmall,
                        color = g.success,
                    )
                }
            }
        }

        if (!error.isNullOrBlank()) {
            item {
                AlaisaiPanel(backgroundColor = g.dangerBtn.copy(alpha = 0.16f)) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = g.danger,
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr("🔄 إعادة المحاولة"),
                            onClick = onRefresh,
                        )
                        if (source.kind == "saf_folder") {
                            AlaisaiPillButton(
                                text = tr("📁 ربط مجلد على الجهاز (SAF)"),
                                onClick = onRelinkSaf,
                            )
                        } else if (source.kind == "webdav") {
                            AlaisaiPillButton(
                                text = tr("بيانات الدخول لخادم WebDAV"),
                                onClick = onReauthWebDav,
                            )
                        }
                    }
                }
            }
        }

        if (items.isEmpty() && !loading && error.isNullOrBlank()) {
            item {
                AlaisaiPanel(backgroundColor = g.glass) {
                    Text(
                        text = tr("المجلد فارغ"),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    Text(
                        text = tr("يمكنك إنشاء مجلد جديد أو رفع ملف من جهازك."),
                        style = MaterialTheme.typography.bodySmall,
                        color = g.muted,
                    )
                }
            }
        } else {
            items(items, key = { it.relativePath + if (it.isDirectory) "/" else "" }) { item ->
                AlaisaiPanel(
                    modifier = Modifier.clickable {
                        if (item.isDirectory) {
                            onNavigate(item.relativePath)
                        }
                    },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(if (item.isDirectory) "📁" else "📄")
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = g.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (item.isDirectory) {
                                    tr("مجلد")
                                } else {
                                    formatBrowserFileSize(item.sizeBytes, tr("ك.ب"), tr("م.ب"))
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = g.muted,
                            )
                        }
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (item.isDirectory) {
                            AlaisaiPillButton(
                                text = tr("فتح"),
                                onClick = { onNavigate(item.relativePath) },
                                containerColor = g.accent,
                                contentColor = g.accentInk,
                                borderColor = g.accent,
                            )
                        } else {
                            AlaisaiPillButton(
                                text = tr("تنزيل"),
                                onClick = { onDownload(item) },
                                containerColor = g.accent,
                                contentColor = g.accentInk,
                                borderColor = g.accent,
                            )
                        }
                        AlaisaiPillButton(
                            text = tr("إعادة تسمية"),
                            onClick = { onRename(item) },
                        )
                        AlaisaiPillButton(
                            text = tr("حذف"),
                            onClick = { onRequestDelete(item) },
                            containerColor = g.dangerBtn,
                            contentColor = g.toolbarInk,
                            borderColor = g.dangerBtn,
                        )
                    }
                }
            }
        }
    }
}

private fun formatBrowserFileSize(bytes: Long, kbLabel: String, mbLabel: String): String {
    if (bytes <= 0L) return "0 $kbLabel"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(java.util.Locale.US, "%.1f %s", kb, kbLabel)
    return String.format(java.util.Locale.US, "%.2f %s", kb / 1024.0, mbLabel)
}
