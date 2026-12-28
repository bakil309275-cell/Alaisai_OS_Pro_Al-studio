package io.github.bakil309275.alaisai.ui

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
) {
    val g = LocalAlaisaiGlass.current
    val context = LocalContext.current

    var keyInput by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var showCloudEncDialog by remember { mutableStateOf(false) }
    var cloudEncPassphrase by remember { mutableStateOf("") }

    var srcName by remember { mutableStateOf("") }
    var srcUrl by remember { mutableStateOf("") }
    var srcNote by remember { mutableStateOf("") }
    var srcUser by remember { mutableStateOf("") }
    var srcPass by remember { mutableStateOf("") }
    var srcKindIdx by remember { mutableIntStateOf(0) } // 0 = link, 1 = webdav

    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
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

    BackHandler(enabled = browserSource != null) {
        onCloseBrowser()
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
                        val isBrowsable = src.kind == "webdav" || src.kind == "saf_folder"
                        AlaisaiPanel(
                            modifier = Modifier.clickable {
                                if (isBrowsable) {
                                    onOpenBrowser(src)
                                } else if (src.url.startsWith("https://")) {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(src.url)))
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
                                        else -> "🔗"
                                    },
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = src.name,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = g.text,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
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
                        placeholder = if (srcKindIdx == 1) tr("https:// أو محلي http://192.168.x.x") else tr("الرابط (https://...)"),
                    )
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
