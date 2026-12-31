package io.github.bakil309275.alaisai.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.platform.LocalContext
import io.github.bakil309275.alaisai.core.database.entity.DesktopShortcutEntity
import io.github.bakil309275.alaisai.core.database.prefs.UserPreferences
import io.github.bakil309275.alaisai.core.design.component.AlaisaiDialogFrame
import io.github.bakil309275.alaisai.core.design.component.AlaisaiFieldInput
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPanel
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPillButton
import io.github.bakil309275.alaisai.core.design.component.AlaisaiWindowToolbar
import io.github.bakil309275.alaisai.core.design.theme.LocalAlaisaiGlass
import io.github.bakil309275.alaisai.core.design.util.tr
import io.github.bakil309275.alaisai.feature.addons.AddonProfileButtonPolicy
import io.github.bakil309275.alaisai.feature.addons.CustomDesktopAppHelper
import io.github.bakil309275.alaisai.feature.owner.ui.OwnerDashboardScreen
import io.github.bakil309275.alaisai.feature.sync.BackupPayloadKind
import io.github.bakil309275.alaisai.feature.sync.SyncConfigHelper
import io.github.bakil309275.alaisai.feature.wallet.ui.WalletScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AdminTab(val label: String) {
    APPS("التطبيقات"),
    LOGS("السجلات"),
    SYSTEM("النظام"),
    DEVICES("الأجهزة الشخصية"),
    BACKUP("النسخ"),
    SYNC("المزامنة"),
    STORAGE("الملفات والإضافات"),
    WALLET("محفظتي"),
    OWNER("المالك"),
}

/**
 * Exact native Central Admin Control Panel matching `src/admin.js` (`#admin-gate`)
 * and `assets/css/app.css` (`.tabs`, `.panel`, `.admin-row`, `.window-toolbar`).
 */
@Composable
fun AdminControlWindow(
    state: WorkspaceUiState,
    prefs: UserPreferences,
    viewModel: AlaisaiWorkspaceViewModel,
    onClose: () -> Unit,
    onOpenExplorer: () -> Unit = {},
    onOpenGitFlash: () -> Unit = {},
    onOpenStore: () -> Unit = {},
) {
    val g = LocalAlaisaiGlass.current

    if (!state.adminUnlocked) {
        var pw by remember { mutableStateOf("") }
        var confirmPw by remember { mutableStateOf("") }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(g.panel),
        ) {
            AlaisaiWindowToolbar(
                title = tr("🔒 لوحة التحكم المركزية"),
                onClose = onClose,
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiPanel(
                    modifier = Modifier.widthIn(max = 420.dp),
                    contentPadding = 20.dp,
                ) {
                    Text(
                        text = if (state.adminPasswordSet) tr("أدخل كلمة مرور الإدارة المحلية") else tr("إعداد كلمة مرور لوحة الإدارة"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = tr("تُحفظ مشفّرةً على جهازك فقط لحماية الإعدادات والنسخ الاحتياطي."),
                        style = MaterialTheme.typography.bodySmall,
                        color = g.muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    state.adminLockError?.let { err ->
                        AlaisaiPanel(
                            backgroundColor = g.danger.copy(alpha = 0.14f),
                            borderColor = g.danger,
                            contentPadding = 10.dp,
                        ) {
                            Text(err, color = g.danger, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    AlaisaiFieldInput(
                        value = pw,
                        onValueChange = { pw = it },
                        placeholder = tr("كلمة المرور"),
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    if (!state.adminPasswordSet) {
                        AlaisaiFieldInput(
                            value = confirmPw,
                            onValueChange = { confirmPw = it },
                            placeholder = tr("تأكيد كلمة المرور"),
                            visualTransformation = PasswordVisualTransformation(),
                        )
                    }
                    AlaisaiPillButton(
                        text = if (state.adminPasswordSet) tr("فتح لوحة الإدارة") else tr("حفظ وفتح اللوحة"),
                        enabled = if (state.adminPasswordSet) pw.isNotBlank() else pw.length >= 4 && pw == confirmPw,
                        onClick = {
                            if (state.adminPasswordSet) viewModel.unlockAdmin(pw)
                            else viewModel.setupAdminPassword(pw)
                            pw = ""
                            confirmPw = ""
                        },
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        return
    }

    var selectedTabName by rememberSaveable { mutableStateOf(AdminTab.APPS.name) }
    val selectedTab = runCatching { AdminTab.valueOf(selectedTabName) }.getOrDefault(AdminTab.APPS)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showAddApp by rememberSaveable { mutableStateOf(false) }
    var editingApp by remember { mutableStateOf<DesktopShortcutEntity?>(null) }
    var appName by rememberSaveable { mutableStateOf("") }
    var appIcon by rememberSaveable { mutableStateOf("📦") }
    var appType by rememberSaveable { mutableStateOf(CustomDesktopAppHelper.TYPE_HTML) }
    var appUrl by rememberSaveable { mutableStateOf("") }
    var appFormError by remember { mutableStateOf<String?>(null) }
    var publishingAddonId by remember { mutableStateOf<String?>(null) }

    fun openNewAppModal() {
        editingApp = null
        appName = ""
        appIcon = "📦"
        appType = CustomDesktopAppHelper.TYPE_HTML
        appUrl = ""
        appFormError = null
        showAddApp = true
    }

    fun openEditAppModal(shortcut: DesktopShortcutEntity) {
        editingApp = shortcut
        appName = shortcut.name
        appIcon = shortcut.icon.ifBlank { "📦" }
        appType = when (shortcut.kind.lowercase(Locale.US)) {
            CustomDesktopAppHelper.TYPE_URL -> CustomDesktopAppHelper.TYPE_URL
            CustomDesktopAppHelper.TYPE_NOTES, "native_notes" -> CustomDesktopAppHelper.TYPE_NOTES
            else -> CustomDesktopAppHelper.TYPE_HTML
        }
        appUrl = if (shortcut.kind == CustomDesktopAppHelper.TYPE_ADDON) "" else shortcut.target
        appFormError = null
        showAddApp = true
    }

    // Sensitive passphrases/passwords/owner key strictly kept in plain remember.
    var backupPassphrase by remember { mutableStateOf("") }
    var pendingEncryptedImportJson by remember { mutableStateOf<String?>(null) }
    var importPassphrase by remember { mutableStateOf("") }
    var showChangePwDialog by remember { mutableStateOf(false) }
    var curPwInput by remember { mutableStateOf("") }
    var newPwInput by remember { mutableStateOf("") }
    var confirmNewPwInput by remember { mutableStateOf("") }
    var showWhatsNew by rememberSaveable { mutableStateOf(false) }
    var showFactoryResetDialog by remember { mutableStateOf(false) }
    var showAddReportDialog by rememberSaveable { mutableStateOf(false) }
    var reportText by rememberSaveable { mutableStateOf("") }
    var showSyncGuide by rememberSaveable { mutableStateOf(false) }
    var showOwnerVerifyDialog by remember { mutableStateOf(false) }
    var ownerKeyInput by remember { mutableStateOf("") }
    var ownerVerifyBusy by remember { mutableStateOf(false) }
    var ownerVerifyError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(state.hasOwnerKey) {
        if (!state.hasOwnerKey && selectedTab == AdminTab.OWNER) {
            selectedTabName = AdminTab.APPS.name
        }
    }
    BackHandler(enabled = showOwnerVerifyDialog) {
        if (!ownerVerifyBusy) showOwnerVerifyDialog = false
    }

    val importAddonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importAddonPackageFromUri(uri)
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val data = viewModel.exportBackupJson()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use {
                            it.write(data.toByteArray(Charsets.UTF_8))
                        }
                    }
                }.onSuccess {
                    viewModel.showMessage("تم تصدير النسخة الاحتياطية")
                }.onFailure {
                    viewModel.showMessage("تعذّر حفظ ملف النسخة")
                }
            }
        }
    }

    val exportEncryptedLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        if (uri != null) {
            val pw = backupPassphrase
            scope.launch {
                val encryptedResult = viewModel.exportEncryptedBackupJson(pw)
                encryptedResult.onSuccess { data ->
                    runCatching {
                        withContext(Dispatchers.IO) {
                            context.contentResolver.openOutputStream(uri)?.use {
                                it.write(data.toByteArray(Charsets.UTF_8))
                            }
                        }
                    }.onSuccess {
                        viewModel.showMessage("تم تصدير النسخة المشفّرة (alaisai-backup v2)")
                    }.onFailure {
                        viewModel.showMessage("تعذّر حفظ ملف النسخة المشفّرة")
                    }
                }.onFailure { err ->
                    viewModel.showMessage(err.message ?: "تعذّر تشفير النسخة الاحتياطية")
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val raw = runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            val out = ByteArrayOutputStream()
                            val buf = ByteArray(8192)
                            var total = 0
                            while (true) {
                                val read = stream.read(buf)
                                if (read <= 0) break
                                total += read
                                if (total > SyncConfigHelper.MAX_BACKUP_BYTES) {
                                    throw IllegalStateException("too_large")
                                }
                                out.write(buf, 0, read)
                            }
                            out.toByteArray().toString(Charsets.UTF_8)
                        }.orEmpty()
                    }
                }.getOrElse { err ->
                    val msg = if (err.message == "too_large") {
                        "حجم ملف النسخة يتجاوز الحد المسموح (12 م.ب)"
                    } else {
                        "تعذّر قراءة ملف النسخة"
                    }
                    viewModel.showMessage(msg)
                    return@launch
                }
                if (raw.isBlank()) return@launch
                when (viewModel.classifyImportedBackup(raw)) {
                    BackupPayloadKind.ENCRYPTED_V2 -> {
                        if (SyncConfigHelper.isValidPassphraseForSync(backupPassphrase)) {
                            viewModel.importBackupJson(raw, backupPassphrase)
                        } else {
                            importPassphrase = ""
                            pendingEncryptedImportJson = raw
                        }
                    }
                    BackupPayloadKind.PLAIN_SNAPSHOT -> viewModel.importBackupJson(raw)
                    BackupPayloadKind.INVALID -> viewModel.showMessage("ملف النسخة الاحتياطية غير صالح")
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(g.panel),
    ) {
        AlaisaiWindowToolbar(
            title = tr("⚙️ لوحة التحكم المركزية"),
            onClose = onClose,
            extraActions = {
                AlaisaiPillButton(
                    text = "🔒 ${tr("قفل")}",
                    onClick = viewModel::lockAdmin,
                    containerColor = g.glass,
                    contentColor = g.toolbarInk,
                    borderColor = g.border,
                )
            },
        )

        // Exact `.tabs` row with 2dp cyan bottom border matching assets/css/app.css line 97–98
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(g.panel)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AdminTab.entries.forEach { tab ->
                val isOwnerEntry = tab == AdminTab.OWNER
                val active = tab == selectedTab && (!isOwnerEntry || state.hasOwnerKey)
                val tabLabel = if (isOwnerEntry && !state.hasOwnerKey) {
                    tr("🔐 دخول المالك")
                } else {
                    tr(tab.label)
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (active) g.accent else g.glass,
                    border = BorderStroke(
                        1.dp,
                        when {
                            active -> g.accent
                            isOwnerEntry && !state.hasOwnerKey -> g.accent.copy(alpha = 0.45f)
                            else -> g.border
                        },
                    ),
                    modifier = Modifier.clickable {
                        if (isOwnerEntry && !state.hasOwnerKey) {
                            ownerKeyInput = ""
                            ownerVerifyError = null
                            showOwnerVerifyDialog = true
                        } else {
                            selectedTabName = tab.name
                            if (tab == AdminTab.OWNER) viewModel.refreshOwnerStatus()
                        }
                    },
                ) {
                    Text(
                        text = tabLabel,
                        color = when {
                            active -> g.accentInk
                            isOwnerEntry && !state.hasOwnerKey -> g.accent
                            else -> g.text
                        },
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (active || isOwnerEntry) FontWeight.Bold else FontWeight.Medium,
                        ),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }
        HorizontalDivider(color = g.accent, thickness = 2.dp)

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (selectedTab) {
                AdminTab.APPS -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            item {
                                Text(
                                    text = tr("استخدم الأسهم لإعادة الترتيب أو اضغط تعديل."),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = g.muted,
                                    modifier = Modifier.padding(bottom = 2.dp),
                                )
                            }
                            if (state.shortcuts.isEmpty()) {
                                item {
                                    AlaisaiPanel(backgroundColor = g.glass) {
                                        Text(
                                            text = tr("لا توجد تطبيقات مثبتة حالياً — ثبّت إضافاتك من المتجر أو أضف تطبيقاً جديداً."),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = g.muted,
                                        )
                                    }
                                }
                            }
                            items(state.shortcuts, key = { it.id }) { s ->
                                val policyKey = remember(s.id, s.name) { resolveAddonPolicyKey(s.id, s.name) }
                                val isBrowserAddon = policyKey == "browser"
                                val isOfficial = isOfficialAddon(s.id) || isOfficialAddon(s.name)
                                val profileBtnVis = remember(policyKey, isBrowserAddon, isOfficial, state.profileButtonOverrides) {
                                    AddonProfileButtonPolicy.isVisible(
                                        addonKey = policyKey,
                                        isBrowser = isBrowserAddon,
                                        isCustomOrImported = !isOfficial,
                                        ownerOverrides = state.profileButtonOverrides,
                                    )
                                }
                                val canPublish = state.hasOwnerKey &&
                                    (s.kind == CustomDesktopAppHelper.TYPE_ADDON || s.kind == CustomDesktopAppHelper.TYPE_HTML)
                                val isPublishing = publishingAddonId == s.id

                                AlaisaiPanel(contentPadding = 10.dp) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(s.icon.ifBlank { "📦" }, modifier = Modifier.padding(end = 2.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = s.name,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                color = g.text,
                                            )
                                            Text(
                                                text = "${CustomDesktopAppHelper.typeLabel(s.kind)} · v${s.version}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = g.muted,
                                            )
                                        }
                                        AlaisaiPillButton(text = "↑", onClick = { viewModel.moveShortcut(s.id, -1) })
                                        AlaisaiPillButton(text = "↓", onClick = { viewModel.moveShortcut(s.id, 1) })
                                        AlaisaiPillButton(
                                            text = tr("✏️ تعديل"),
                                            onClick = { openEditAppModal(s) },
                                        )
                                        AlaisaiPillButton(
                                            text = "🗑",
                                            onClick = { viewModel.removeShortcut(s.id) },
                                            containerColor = g.dangerBtn,
                                            contentColor = g.toolbarInk,
                                            borderColor = g.dangerBtn,
                                        )
                                    }
                                    if (state.hasOwnerKey) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            AlaisaiPillButton(
                                                text = if (profileBtnVis) tr("👤 الملف: مرئي") else tr("👤 الملف: مخفي"),
                                                onClick = { viewModel.setAddonProfileButtonVisible(policyKey, !profileBtnVis) },
                                                containerColor = if (profileBtnVis) g.success.copy(alpha = 0.16f) else g.glass,
                                                contentColor = if (profileBtnVis) g.success else g.muted,
                                                borderColor = if (profileBtnVis) g.success.copy(alpha = 0.5f) else g.border,
                                                modifier = Modifier.weight(1f),
                                            )
                                            if (canPublish) {
                                                AlaisaiPillButton(
                                                    text = if (isPublishing) tr("جارٍ النشر...") else tr("📤 نشر للمتجر"),
                                                    enabled = !isPublishing,
                                                    onClick = {
                                                        publishingAddonId = s.id
                                                        viewModel.publishAddonToRepository(s) { res ->
                                                            publishingAddonId = null
                                                            viewModel.showMessage(
                                                                res.getOrElse { it.message ?: "فشل النشر إلى المستودع" },
                                                            )
                                                        }
                                                    },
                                                    containerColor = g.accent.copy(alpha = 0.16f),
                                                    contentColor = g.accent,
                                                    borderColor = g.accent.copy(alpha = 0.5f),
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(g.panel)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            AlaisaiPillButton(
                                text = tr("➕ إضافة تطبيق جديد"),
                                onClick = ::openNewAppModal,
                                containerColor = Color(0xFF10B981),
                                contentColor = Color.White,
                                borderColor = Color(0xFF059669),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                AdminTab.LOGS -> {
                    val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
                    var showLogsList by remember { mutableStateOf(false) }
                    BackHandler(enabled = showLogsList) { showLogsList = false }
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AlaisaiPillButton(
                                    text = if (showLogsList) tr("✕ إغلاق السجلات") else "${tr("عرض السجلات")} (${state.logs.size})",
                                    enabled = state.logs.isNotEmpty() || showLogsList,
                                    onClick = { showLogsList = !showLogsList },
                                    containerColor = if (showLogsList) g.glassHeavy else g.accent,
                                    contentColor = if (showLogsList) g.text else g.accentInk,
                                    borderColor = if (showLogsList) g.border else g.accent,
                                    modifier = Modifier.weight(1f),
                                )
                                AlaisaiPillButton(
                                    text = tr("مسح السجل المحلي"),
                                    onClick = viewModel::clearLogs,
                                )
                            }
                        }
                        item {
                            AlaisaiPillButton(
                                text = tr("➕ إضافة بلاغ"),
                                onClick = {
                                    reportText = ""
                                    showAddReportDialog = true
                                },
                                containerColor = g.panel2,
                                contentColor = g.accent,
                                borderColor = g.accent.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (showLogsList && state.logs.isNotEmpty()) {
                            items(state.logs, key = { it.id }) { log ->
                                AlaisaiPanel(contentPadding = 10.dp) {
                                    Text(
                                        text = "${log.source} · ${fmt.format(Date(log.ts))}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when (log.level) {
                                            "ERROR" -> g.danger
                                            "WARN" -> g.warn
                                            else -> g.success
                                        },
                                    )
                                    Text(log.message, style = MaterialTheme.typography.bodySmall, color = g.text)
                                }
                            }
                            item {
                                AlaisaiPillButton(
                                    text = tr("✕ إغلاق السجلات"),
                                    onClick = { showLogsList = false },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }

                AdminTab.SYSTEM -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item {
                            AlaisaiPanel {
                                Text(tr("المظهر"), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = g.text)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    val modes = listOf("SYSTEM" to tr("تلقائي"), "DARK" to tr("داكن"), "LIGHT" to tr("فاتح"))
                                    modes.forEach { (key, label) ->
                                        val active = prefs.themeMode == key
                                        AlaisaiPillButton(
                                            text = label,
                                            onClick = { viewModel.setThemeMode(key) },
                                            containerColor = if (active) g.accent else g.glass,
                                            contentColor = if (active) g.accentInk else g.text,
                                            borderColor = if (active) g.accent else g.border,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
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
                                    Text(tr("تنبيه صوتي للمالك عند النشاط الأمني"), color = g.text, style = MaterialTheme.typography.bodyMedium)
                                    Switch(checked = prefs.ownerAudioAlertsEnabled, onCheckedChange = viewModel::setOwnerAudioAlerts)
                                }
                            }
                        }
                        item {
                            AlaisaiPillButton(
                                text = if (state.diagnosticsLoading) tr("جارٍ الفحص...") else tr("فحص الخادم وقاعدة البيانات"),
                                enabled = !state.diagnosticsLoading,
                                onClick = viewModel::runDeepDiagnostics,
                                containerColor = g.accent,
                                contentColor = g.accentInk,
                                borderColor = g.accent,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (state.diagnosticsText.isNotBlank()) {
                            item {
                                AlaisaiPanel(backgroundColor = g.glass) {
                                    Text(state.diagnosticsText, style = MaterialTheme.typography.bodySmall, color = g.text)
                                }
                            }
                        }
                        item {
                            NativePermissionsStatusPanel()
                        }
                        item {
                            AlaisaiPanel {
                                Text(tr("حول العيسائي برو (النسخة الأصلية)"), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = g.text)
                                Text(tr("الإصدار: 2.33.2-native"), style = MaterialTheme.typography.bodySmall, color = g.accent)
                                Text(
                                    text = tr("تطبيق Android أصلي بالكامل (Kotlin + Jetpack Compose + Hilt + Room + Media3 + FCM)"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = g.muted,
                                )
                                state.audience?.let { aud ->
                                    Text(
                                        text = "${tr("الجمهور الحي:")} ${aud.users} ${tr("حساب")} · ${aud.devices} ${tr("جهاز")} · ${aud.online} ${tr("متصل")}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = g.accent,
                                    )
                                }
                                AlaisaiPillButton(
                                    text = tr("حول التطبيق وما الجديد"),
                                    onClick = { showWhatsNew = true },
                                    containerColor = g.panel2,
                                    contentColor = g.accent,
                                    borderColor = g.accent.copy(alpha = 0.45f),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        item {
                            AlaisaiPanel {
                                Text(tr("الأمان والبيانات"), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = g.text)
                                AlaisaiPillButton(
                                    text = tr("تغيير كلمة المرور"),
                                    onClick = {
                                        curPwInput = ""
                                        newPwInput = ""
                                        confirmNewPwInput = ""
                                        showChangePwDialog = true
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                AlaisaiPillButton(
                                    text = tr("🔄 إعادة ضبط المصنع"),
                                    onClick = { showFactoryResetDialog = true },
                                    containerColor = g.dangerBtn,
                                    contentColor = g.toolbarInk,
                                    borderColor = g.dangerBtn,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }

                AdminTab.DEVICES -> PersonalDevicesTabContent()

                AdminTab.BACKUP -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item {
                            AlaisaiPanel {
                                Text(
                                    text = tr("🔐 نسخة احتياطية مشفّرة (alaisai-backup v2)"),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = g.text,
                                )
                                Text(
                                    text = tr("تشفير محلي PBKDF2-SHA256 (600,000 تكرار) + AES-256-GCM دون تضمين أي أسرار أو كلمات مرور."),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = g.muted,
                                )
                                AlaisaiFieldInput(
                                    value = backupPassphrase,
                                    onValueChange = { backupPassphrase = it },
                                    placeholder = tr("عبارة التشفير (8 أحرف فأكثر)"),
                                    visualTransformation = PasswordVisualTransformation(),
                                )
                                AlaisaiPillButton(
                                    text = if (state.backupBusy) tr("جارٍ المعالجة...") else tr("تصدير نسخة مشفّرة (v2)"),
                                    enabled = !state.backupBusy && SyncConfigHelper.isValidPassphraseForSync(backupPassphrase),
                                    onClick = { exportEncryptedLauncher.launch("alaisai-backup-v2.json") },
                                    containerColor = g.accent,
                                    contentColor = g.accentInk,
                                    borderColor = g.accent,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        item {
                            AlaisaiPanel {
                                Text(
                                    text = tr("تصدير واستعادة نسخة احتياطية محلية تشمل تطبيقات سطح المكتب، الملاحظات، ومصادر التخزين."),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = g.muted,
                                )
                                AlaisaiPillButton(
                                    text = tr("تصدير نسخة غير مشفّرة (JSON)"),
                                    enabled = !state.backupBusy,
                                    onClick = { exportLauncher.launch("alaisai-native-backup.json") },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                AlaisaiPillButton(
                                    text = tr("استعادة نسخة من ملف (مشفّرة أو JSON)"),
                                    enabled = !state.backupBusy,
                                    onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                                    containerColor = g.accent.copy(alpha = 0.2f),
                                    contentColor = g.text,
                                    borderColor = g.accent,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        item {
                            val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
                            AlaisaiPanel {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = tr("🕒 النسخ الدوّارة المحلية (آخر 5)"),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = g.text,
                                    )
                                    AlaisaiPillButton(
                                        text = tr("+ حفظ الآن"),
                                        enabled = !state.backupBusy,
                                        onClick = { viewModel.createRollingBackupNow() },
                                        containerColor = g.accent,
                                        contentColor = g.accentInk,
                                        borderColor = g.accent,
                                    )
                                }
                                Text(
                                    text = tr("تُحفظ تلقائياً قبل أي استعادة وتُفحص ببصمة SHA-256 (لا تتضمن أسراراً)."),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = g.muted,
                                )
                                if (state.rollingBackups.isEmpty()) {
                                    Text(
                                        text = tr("لا توجد نقاط استعادة محلية بعد."),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = g.muted,
                                    )
                                } else {
                                    state.rollingBackups.forEach { entry ->
                                        HorizontalDivider(color = g.border)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${entry.reason} · ${fmt.format(Date(entry.createdAtMs))}",
                                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                                    color = g.text,
                                                )
                                                Text(
                                                    text = "${(entry.sizeBytes / 1024L).coerceAtLeast(1L)} ${tr("ك.ب")} · #${entry.sha256.take(8)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = g.muted,
                                                )
                                            }
                                            AlaisaiPillButton(
                                                text = tr("استعادة"),
                                                enabled = !state.backupBusy,
                                                onClick = { viewModel.restoreRollingBackup(entry.id) },
                                            )
                                            AlaisaiPillButton(
                                                text = "🗑",
                                                enabled = !state.backupBusy,
                                                onClick = { viewModel.deleteRollingBackup(entry.id) },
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

                AdminTab.SYNC -> {
                    var repo by remember(state.syncRepo) { mutableStateOf(state.syncRepo) }
                    var branch by remember(state.syncBranch) { mutableStateOf(state.syncBranch) }
                    var patInput by remember { mutableStateOf("") }
                    var syncPassphrase by remember { mutableStateOf("") }

                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item {
                            AlaisaiPanel(contentPadding = 14.dp) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = tr("🔄 إعدادات المزامنة المشفّرة (GitHub)"),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = g.text,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (state.hasGithubPat) {
                                        Text(
                                            text = tr("محفوظ ومشفّر"),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = g.success,
                                        )
                                    }
                                }
                                Text(
                                    text = tr("جميع إعدادات المزامنة (المستودع والفرع والرمز وعبارة التشفير) في نافذة واحدة. يبقى المستودع فارغاً افتراضياً ولا يرتبط بأي مستودع خارجي."),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = g.muted,
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1.35f)) {
                                        Text(tr("المستودع (owner/repo)"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                                        AlaisaiFieldInput(
                                            value = repo,
                                            onValueChange = { repo = it },
                                            placeholder = "owner/repo",
                                        )
                                    }
                                    Column(modifier = Modifier.weight(0.65f)) {
                                        Text(tr("الفرع"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                                        AlaisaiFieldInput(
                                            value = branch,
                                            onValueChange = { branch = it },
                                            placeholder = "main",
                                        )
                                    }
                                }

                                Text(tr("🔐 رمز الوصول (GitHub PAT)"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                                AlaisaiFieldInput(
                                    value = patInput,
                                    onValueChange = { patInput = it },
                                    placeholder = if (state.hasGithubPat) tr("محفوظ — اتركه فارغاً أو استبدله") else tr("github_pat_... أو ghp_..."),
                                    visualTransformation = PasswordVisualTransformation(),
                                )
                                Text(
                                    text = tr("يُخزّن مشفّراً في مخزن Android Keystore + Tink فقط ولا يُرسل لأي طرف غير api.github.com."),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = g.muted,
                                )

                                Text(tr("عبارة التشفير (8 أحرف فأكثر)"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                                AlaisaiFieldInput(
                                    value = syncPassphrase,
                                    onValueChange = { syncPassphrase = it },
                                    placeholder = tr("عبارة التشفير (تبقى في الذاكرة فقط)"),
                                    visualTransformation = PasswordVisualTransformation(),
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    AlaisaiPillButton(
                                        text = tr("💾 حفظ إعدادات المزامنة"),
                                        enabled = !state.syncBusy,
                                        onClick = {
                                            viewModel.saveSyncSettings(repo, branch)
                                            if (patInput.isNotBlank()) {
                                                viewModel.saveGithubPat(patInput)
                                                patInput = ""
                                            }
                                        },
                                        containerColor = g.accent,
                                        contentColor = g.accentInk,
                                        borderColor = g.accent,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (state.hasGithubPat) {
                                        AlaisaiPillButton(
                                            text = tr("مسح الرمز"),
                                            enabled = !state.syncBusy,
                                            onClick = { viewModel.saveGithubPat("") },
                                            containerColor = g.dangerBtn,
                                            contentColor = g.toolbarInk,
                                            borderColor = g.dangerBtn,
                                        )
                                    }
                                }

                                HorizontalDivider(color = g.border)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    AlaisaiPillButton(
                                        text = tr("اختبار الاتصال"),
                                        enabled = state.hasGithubPat && !state.syncBusy,
                                        onClick = viewModel::testGithubSync,
                                        modifier = Modifier.weight(1f),
                                    )
                                    AlaisaiPillButton(
                                        text = tr("رفع مشفّر"),
                                        enabled = state.hasGithubPat && !state.syncBusy && SyncConfigHelper.isValidPassphraseForSync(syncPassphrase),
                                        onClick = { viewModel.pushEncryptedGithubSync(syncPassphrase) },
                                        containerColor = g.accent,
                                        contentColor = g.accentInk,
                                        borderColor = g.accent,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                AlaisaiPillButton(
                                    text = if (state.syncBusy) tr("جارٍ المزامنة...") else tr("سحب وفك تشفير من GitHub"),
                                    enabled = state.hasGithubPat && !state.syncBusy && SyncConfigHelper.isValidPassphraseForSync(syncPassphrase),
                                    onClick = { viewModel.pullEncryptedGithubSync(syncPassphrase) },
                                    modifier = Modifier.fillMaxWidth(),
                                )

                                if (state.syncStatusText.isNotBlank()) {
                                    Text(
                                        text = state.syncStatusText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (state.syncStatusText.contains("✅")) g.success else if (state.syncStatusText.contains("فشل") || state.syncStatusText.contains("تعارض")) g.danger else g.accent,
                                    )
                                }
                                if (state.syncLastAtText.isNotBlank()) {
                                    Text(
                                        text = "${tr("آخر مزامنة:")} ${state.syncLastAtText}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = g.muted,
                                    )
                                }

                                if (state.pendingSyncConflict) {
                                    Surface(
                                        color = g.danger.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, g.danger),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                text = tr("تم رصد نسخة أحدث على GitHub. هل تريد استبدالها بنسختك الحالية؟"),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = g.text,
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                AlaisaiPillButton(
                                                    text = tr("استبدال بالقوة"),
                                                    enabled = SyncConfigHelper.isValidPassphraseForSync(syncPassphrase) && !state.syncBusy,
                                                    onClick = { viewModel.pushEncryptedGithubSync(syncPassphrase, force = true) },
                                                    containerColor = g.dangerBtn,
                                                    contentColor = g.toolbarInk,
                                                    borderColor = g.dangerBtn,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                AlaisaiPillButton(
                                                    text = tr("إلغاء"),
                                                    onClick = viewModel::dismissPendingRestore,
                                                )
                                            }
                                        }
                                    }
                                }

                                if (state.pendingRestoreJson != null) {
                                    Surface(
                                        color = g.accent.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, g.accent),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                text = tr("النسخة السحابية جاهزة للاستعادة. هل تريد دمج/استعادة التطبيقات والملاحظات ومصادر التخزين؟"),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = g.text,
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                AlaisaiPillButton(
                                                    text = tr("تأكيد الاستعادة"),
                                                    onClick = viewModel::confirmRestorePendingSync,
                                                    containerColor = g.accent,
                                                    contentColor = g.accentInk,
                                                    borderColor = g.accent,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                AlaisaiPillButton(
                                                    text = tr("إلغاء"),
                                                    onClick = viewModel::dismissPendingRestore,
                                                )
                                            }
                                        }
                                    }
                                }

                                HorizontalDivider(color = g.border)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = tr("فحص دوري في الخلفية (WorkManager)"),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = g.text,
                                        )
                                        Text(
                                            text = tr("يفحص توفر النسخة السحابية كل ساعة عند توفر الإنترنت."),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = g.muted,
                                        )
                                    }
                                    Switch(
                                        checked = state.autoSyncEnabled,
                                        onCheckedChange = viewModel::setAutoSyncEnabled,
                                    )
                                }

                                if (state.hasOwnerKey) {
                                    AlaisaiPillButton(
                                        text = tr("⚡ فتح GitFlash (مغلق افتراضياً)"),
                                        onClick = onOpenGitFlash,
                                        containerColor = g.accent,
                                        contentColor = g.accentInk,
                                        borderColor = g.accent,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }

                                AlaisaiPillButton(
                                    text = tr("تحديث القناة والمتجر والخادم الآن"),
                                    onClick = viewModel::refreshAllOnline,
                                    modifier = Modifier.fillMaxWidth(),
                                )

                                HorizontalDivider(color = g.border)

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showSyncGuide = !showSyncGuide },
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = if (showSyncGuide) "▾ ${tr("كيف أُعدّها؟ (دقيقتان)")}" else "▸ ${tr("كيف أُعدّها؟ (دقيقتان)")}",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = g.accent,
                                    )
                                }
                                if (showSyncGuide) {
                                    Text(
                                        text = tr("1. أنشئ مستودع GitHub خاص (owner/repo) ورمز PAT بصلاحية Contents."),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = g.text,
                                    )
                                    Text(
                                        text = tr("2. أدخل اسم المستودع والرمز بالأعلى — يُحفظ الرمز مشفّراً محلياً فقط."),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = g.text,
                                    )
                                    Text(
                                        text = tr("3. اختر عبارة تشفير قوية (8+ أحرف) لرفع واستعادة نسختك المشفّرة."),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = g.text,
                                    )
                                }

                                Surface(
                                    color = g.warn.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, g.warn.copy(alpha = 0.45f)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = tr("ملفات الإضافات داخل addons/ تُنشر كنص عادي غير مشفّر، بينما تبقى ملاحظاتك وبياناتك ومصادرك مشفّرة بالكامل."),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = g.text,
                                        modifier = Modifier.padding(10.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                AdminTab.STORAGE -> {
                    var storageQuery by remember { mutableStateOf("") }
                    var showShortcutsList by remember { mutableStateOf(false) }
                    var showNotesList by remember { mutableStateOf(false) }
                    val cleanQuery = storageQuery.trim()
                    val filteredShortcuts = remember(state.shortcuts, cleanQuery) {
                        if (cleanQuery.isEmpty()) state.shortcuts
                        else state.shortcuts.filter {
                            it.name.contains(cleanQuery, ignoreCase = true) ||
                                it.id.contains(cleanQuery, ignoreCase = true)
                        }
                    }
                    val filteredNotes = remember(state.notes, cleanQuery) {
                        if (cleanQuery.isEmpty()) state.notes
                        else state.notes.filter {
                            it.title.contains(cleanQuery, ignoreCase = true) ||
                                it.body.contains(cleanQuery, ignoreCase = true)
                        }
                    }
                    val shortcutsVisible = showShortcutsList || cleanQuery.isNotEmpty()
                    val notesVisible = showNotesList || cleanQuery.isNotEmpty()
                    BackHandler(enabled = showShortcutsList || showNotesList || storageQuery.isNotEmpty()) {
                        when {
                            storageQuery.isNotEmpty() -> storageQuery = ""
                            showShortcutsList -> showShortcutsList = false
                            showNotesList -> showNotesList = false
                        }
                    }
                    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AlaisaiPanel(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onOpenExplorer() },
                                    contentPadding = 12.dp,
                                ) {
                                    Text("📂 ${tr("ملفات النظام")}", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = g.text)
                                    Text("${state.notes.size + state.logs.size} ${tr("عنصر")}", style = MaterialTheme.typography.labelSmall, color = g.muted)
                                }
                                AlaisaiPanel(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { openNewAppModal() },
                                    contentPadding = 12.dp,
                                ) {
                                    Text("➕ ${tr("إضافة جديدة")}", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = g.text)
                                    Text("${state.shortcuts.size} ${tr("إضافة")}", style = MaterialTheme.typography.labelSmall, color = g.muted)
                                }
                            }
                        }
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AlaisaiPanel(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { importAddonLauncher.launch(arrayOf("application/json", "*/*")) },
                                    contentPadding = 12.dp,
                                ) {
                                    Text("📥 ${tr("استيراد إضافة")}", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = g.text)
                                    Text(".alaisai-addon.json", style = MaterialTheme.typography.labelSmall, color = g.muted)
                                }
                                AlaisaiPanel(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onOpenStore() },
                                    contentPadding = 12.dp,
                                ) {
                                    Text("🛍️ ${tr("متجر الإضافات")}", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = g.text)
                                    Text(tr("تثبيت بنقرة"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                                }
                            }
                        }
                        item {
                            AlaisaiPanel {
                                Text(
                                    text = tr("ملخّص التخزين المحلي (Room)"),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = g.text,
                                )
                                Text(
                                    text = "${tr("الإضافات والاختصارات")}: ${state.shortcuts.size} · ${tr("الملاحظات")}: ${state.notes.size} · ${tr("مصادر التخزين")}: ${state.cloudSources.size} · ${tr("السجلات")}: ${state.logs.size}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = g.muted,
                                )
                                AlaisaiFieldInput(
                                    value = storageQuery,
                                    onValueChange = { storageQuery = it },
                                    placeholder = tr("ابحث في الاختصارات والملاحظات..."),
                                )
                                if (state.hasOwnerKey) {
                                    AlaisaiPillButton(
                                        text = "🗂 ${tr("مستكشف GitFlash")}",
                                        onClick = onOpenGitFlash,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                        if (filteredShortcuts.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "${tr("التطبيقات")} (${filteredShortcuts.size})",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = g.accent,
                                    )
                                    if (cleanQuery.isEmpty()) {
                                        AlaisaiPillButton(
                                            text = if (showShortcutsList) tr("✕ إغلاق") else "${tr("عرض")} (${filteredShortcuts.size})",
                                            onClick = { showShortcutsList = !showShortcutsList },
                                        )
                                    }
                                }
                            }
                            if (shortcutsVisible) {
                                items(filteredShortcuts, key = { "sc_${it.id}" }) { s ->
                                    AlaisaiPanel(contentPadding = 12.dp) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text("${s.icon} ${s.name}", style = MaterialTheme.typography.bodyMedium, color = g.text, modifier = Modifier.weight(1f))
                                            Text("v${s.version}", style = MaterialTheme.typography.labelSmall, color = g.muted)
                                        }
                                    }
                                }
                                if (cleanQuery.isEmpty()) {
                                    item {
                                        AlaisaiPillButton(
                                            text = tr("✕ إغلاق"),
                                            onClick = { showShortcutsList = false },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }
                        }
                        if (filteredNotes.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "${tr("الملاحظات")} (${filteredNotes.size})",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = g.accent,
                                    )
                                    if (cleanQuery.isEmpty()) {
                                        AlaisaiPillButton(
                                            text = if (showNotesList) tr("✕ إغلاق") else "${tr("عرض")} (${filteredNotes.size})",
                                            onClick = { showNotesList = !showNotesList },
                                        )
                                    }
                                }
                            }
                            if (notesVisible) {
                                items(filteredNotes.take(25), key = { "nt_${it.id}" }) { n ->
                                    AlaisaiPanel(contentPadding = 12.dp) {
                                        Text(n.title.ifBlank { tr("ملاحظة") }, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = g.text)
                                        if (n.body.isNotBlank()) {
                                            Text(n.body.take(120), style = MaterialTheme.typography.labelSmall, color = g.muted)
                                        }
                                    }
                                }
                                if (cleanQuery.isEmpty()) {
                                    item {
                                        AlaisaiPillButton(
                                            text = tr("✕ إغلاق"),
                                            onClick = { showNotesList = false },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                AdminTab.WALLET -> WalletScreen()

                AdminTab.OWNER -> if (state.hasOwnerKey) {
                    OwnerDashboardScreen(
                        onOpenGitFlash = onOpenGitFlash,
                        onPublishChannelJson = { json, cb ->
                            viewModel.publishChannelJsonToGitHub(json, cb)
                        },
                        onOwnerStatusChanged = viewModel::refreshOwnerStatus,
                    )
                }
            }
        }
    }

    if (showAddApp) {
        val currentEditing = editingApp
        val isEditingAddon = currentEditing?.kind == CustomDesktopAppHelper.TYPE_ADDON
        Dialog(
            onDismissRequest = { showAddApp = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { showAddApp = false }
                    .padding(12.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = if (currentEditing == null) tr("تطبيق جديد") else tr("تعديل التطبيق"),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                        )
                        appFormError?.let { err ->
                            AlaisaiPanel(
                                backgroundColor = g.danger.copy(alpha = 0.14f),
                                borderColor = g.danger,
                                contentPadding = 10.dp,
                            ) {
                                Text(err, color = g.danger, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Text(tr("الاسم"), style = MaterialTheme.typography.labelMedium, color = g.muted)
                        AlaisaiFieldInput(
                            value = appName,
                            onValueChange = { appName = it; appFormError = null },
                            placeholder = tr("اسم التطبيق"),
                        )
                        Text(tr("الأيقونة (إيموجي)"), style = MaterialTheme.typography.labelMedium, color = g.muted)
                        AlaisaiFieldInput(
                            value = appIcon,
                            onValueChange = { appIcon = it },
                            placeholder = "📦",
                        )
                        if (isEditingAddon) {
                            Text(
                                text = tr("هذه أيقونة إضافة. عدّل ملفاتها من تبويب «الملفات والإضافات»."),
                                style = MaterialTheme.typography.bodySmall,
                                color = g.muted,
                            )
                        } else {
                            Text(tr("النوع"), style = MaterialTheme.typography.labelMedium, color = g.muted)
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                listOf(
                                    CustomDesktopAppHelper.TYPE_HTML to tr("كود HTML/JS"),
                                    CustomDesktopAppHelper.TYPE_URL to tr("موقع"),
                                    CustomDesktopAppHelper.TYPE_NOTES to tr("ملاحظات"),
                                ).forEach { (kindVal, label) ->
                                    val selected = appType == kindVal
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) g.accent else g.glass,
                                        border = BorderStroke(1.dp, if (selected) g.accent else g.border),
                                        modifier = Modifier.clickable { appType = kindVal; appFormError = null },
                                    ) {
                                        Text(
                                            text = label,
                                            color = if (selected) g.accentInk else g.text,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        )
                                    }
                                }
                            }
                            Text(
                                text = tr("المحتوى (كود HTML/JS أو الرابط؛ لا يلزم للملاحظات)"),
                                style = MaterialTheme.typography.labelMedium,
                                color = g.muted,
                            )
                            AlaisaiFieldInput(
                                value = appUrl,
                                onValueChange = { appUrl = it; appFormError = null },
                                placeholder = when (appType) {
                                    CustomDesktopAppHelper.TYPE_URL -> "https://example.com"
                                    CustomDesktopAppHelper.TYPE_NOTES -> tr("لا يلزم محتوى لتطبيق الملاحظات")
                                    else -> "<h1>مرحباً</h1>"
                                },
                                singleLine = false,
                                minLines = 6,
                                enabled = appType != CustomDesktopAppHelper.TYPE_NOTES,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr("إلغاء"),
                            onClick = { showAddApp = false },
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = tr("حفظ"),
                            onClick = {
                                val err = viewModel.addOrUpdateCustomApp(
                                    existingId = currentEditing?.id,
                                    name = appName,
                                    icon = appIcon,
                                    type = if (isEditingAddon) CustomDesktopAppHelper.TYPE_ADDON else appType,
                                    content = appUrl,
                                )
                                if (err != null) {
                                    appFormError = err
                                } else {
                                    showAddApp = false
                                    editingApp = null
                                }
                            },
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }

    if (pendingEncryptedImportJson != null) {
        Dialog(
            onDismissRequest = { pendingEncryptedImportJson = null },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { pendingEncryptedImportJson = null }
                    .padding(12.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                    Text(tr("فك تشفير النسخة الاحتياطية"), style = MaterialTheme.typography.titleLarge, color = g.text)
                    Text(
                        text = tr("هذا الملف مشفّر بصيغة alaisai-backup v2. أدخل عبارة التشفير للمتابعة."),
                        style = MaterialTheme.typography.bodySmall,
                        color = g.muted,
                    )
                    AlaisaiFieldInput(
                        value = importPassphrase,
                        onValueChange = { importPassphrase = it },
                        placeholder = tr("عبارة التشفير (8 أحرف فأكثر)"),
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr("فك واستعادة"),
                            enabled = SyncConfigHelper.isValidPassphraseForSync(importPassphrase),
                            onClick = {
                                val raw = pendingEncryptedImportJson
                                if (raw != null) {
                                    val pw = importPassphrase
                                    pendingEncryptedImportJson = null
                                    importPassphrase = ""
                                    viewModel.importBackupJson(raw, pw)
                                }
                            },
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = tr("إلغاء"),
                            onClick = {
                                pendingEncryptedImportJson = null
                                importPassphrase = ""
                            },
                        )
                    }
                }
            }
        }
    }

    if (showWhatsNew) {
        WhatsNewDialog(onDismiss = { showWhatsNew = false })
    }

    if (showAddReportDialog) {
        Dialog(
            onDismissRequest = { showAddReportDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { showAddReportDialog = false }
                    .padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                    Text(tr("➕ إضافة بلاغ"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
                    AlaisaiFieldInput(
                        value = reportText,
                        onValueChange = { reportText = it },
                        placeholder = tr("اكتب تفاصيل البلاغ أو الملاحظة..."),
                        singleLine = false,
                        minLines = 3,
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AlaisaiPillButton(
                            text = tr("حفظ"),
                            enabled = reportText.isNotBlank(),
                            onClick = {
                                viewModel.logEvent("WARN", "user_report", reportText.trim())
                                showAddReportDialog = false
                                reportText = ""
                            },
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(text = tr("إلغاء"), onClick = { showAddReportDialog = false })
                    }
                }
            }
        }
    }

    if (showChangePwDialog) {
        Dialog(
            onDismissRequest = { showChangePwDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { showChangePwDialog = false }
                    .padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                    Text(tr("تغيير كلمة المرور"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
                    if (state.adminPasswordSet) {
                        AlaisaiFieldInput(
                            value = curPwInput,
                            onValueChange = { curPwInput = it },
                            placeholder = tr("كلمة المرور الحالية"),
                            visualTransformation = PasswordVisualTransformation(),
                        )
                    }
                    AlaisaiFieldInput(
                        value = newPwInput,
                        onValueChange = { newPwInput = it },
                        placeholder = tr("كلمة المرور الجديدة (4+ أحرف)"),
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    AlaisaiFieldInput(
                        value = confirmNewPwInput,
                        onValueChange = { confirmNewPwInput = it },
                        placeholder = tr("تأكيد كلمة المرور"),
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AlaisaiPillButton(
                            text = tr("حفظ"),
                            enabled = newPwInput.length >= 4 && newPwInput == confirmNewPwInput,
                            onClick = {
                                viewModel.changeAdminPassword(curPwInput, newPwInput) { ok ->
                                    if (ok) showChangePwDialog = false
                                }
                            },
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(text = tr("إلغاء"), onClick = { showChangePwDialog = false })
                    }
                }
            }
        }
    }

    if (showFactoryResetDialog) {
        Dialog(
            onDismissRequest = { showFactoryResetDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { showFactoryResetDialog = false }
                    .padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                    Text(tr("🔄 إعادة ضبط المصنع"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.danger)
                    Text(
                        text = tr("سيتم حذف جميع التطبيقات والملاحظات ومصادر التخزين والسجلات المحلية على هذا الجهاز فقط."),
                        style = MaterialTheme.typography.bodySmall,
                        color = g.text,
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AlaisaiPillButton(
                            text = tr("تأكيد الحذف"),
                            onClick = {
                                showFactoryResetDialog = false
                                viewModel.factoryResetLocalData()
                            },
                            containerColor = g.dangerBtn,
                            contentColor = g.toolbarInk,
                            borderColor = g.dangerBtn,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(text = tr("إلغاء"), onClick = { showFactoryResetDialog = false })
                    }
                }
            }
        }
    }

    if (showOwnerVerifyDialog) {
        Dialog(
            onDismissRequest = { if (!ownerVerifyBusy) showOwnerVerifyDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { if (!ownerVerifyBusy) showOwnerVerifyDialog = false }
                    .padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                    Text(
                        text = tr("🔐 دخول المالك"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    Text(
                        text = tr("يتم التحقق من المفتاح مع الخادم مباشرةً قبل فتح أدوات المالك."),
                        style = MaterialTheme.typography.bodySmall,
                        color = g.muted,
                    )
                    ownerVerifyError?.let { err ->
                        AlaisaiPanel(
                            backgroundColor = g.danger.copy(alpha = 0.14f),
                            borderColor = g.danger,
                            contentPadding = 10.dp,
                        ) {
                            Text(err, color = g.danger, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    AlaisaiFieldInput(
                        value = ownerKeyInput,
                        onValueChange = { ownerKeyInput = it },
                        placeholder = tr("أدخل مفتاح المالك"),
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AlaisaiPillButton(
                            text = if (ownerVerifyBusy) tr("جارٍ التحقق...") else tr("تحقق ودخول"),
                            enabled = !ownerVerifyBusy && ownerKeyInput.isNotBlank(),
                            onClick = {
                                val candidate = ownerKeyInput
                                ownerVerifyBusy = true
                                ownerVerifyError = null
                                viewModel.verifyAndSaveOwnerKey(candidate) { res ->
                                    ownerVerifyBusy = false
                                    res.onSuccess {
                                        ownerKeyInput = ""
                                        showOwnerVerifyDialog = false
                                        selectedTabName = AdminTab.OWNER.name
                                    }.onFailure { err ->
                                        ownerVerifyError = err.message ?: "تعذّر التحقق من المفتاح."
                                    }
                                }
                            },
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = tr("إلغاء"),
                            enabled = !ownerVerifyBusy,
                            onClick = { showOwnerVerifyDialog = false },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NativePermissionsStatusPanel() {
    val g = LocalAlaisaiGlass.current
    val context = LocalContext.current
    var tick by remember { mutableStateOf(0) }

    val permsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        tick += 1
    }

    val notifGranted = remember(tick) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }
    val audioGranted = remember(tick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }

    AlaisaiPanel {
        Text(
            text = "🔐 ${tr("صلاحيات النظام (Android)")}",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = g.text,
        )
        Text(
            text = tr("إدارة الأذونات المطلوبة للتنبيهات الفورية والرسائل الصوتية."),
            style = MaterialTheme.typography.bodySmall,
            color = g.muted,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("${tr("الإشعارات")} (POST_NOTIFICATIONS)", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = g.text)
                Text(if (notifGranted) tr("ممنوحة ✅") else tr("غير ممنوحة ⚠️"), style = MaterialTheme.typography.labelSmall, color = if (notifGranted) g.success else g.warn)
            }
            if (!notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                AlaisaiPillButton(
                    text = tr("طلب الصلاحية"),
                    onClick = { permsLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS)) },
                    containerColor = g.accent,
                    contentColor = g.accentInk,
                    borderColor = g.accent,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("${tr("الميكروفون")} (RECORD_AUDIO)", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = g.text)
                Text(if (audioGranted) tr("ممنوحة ✅") else tr("غير ممنوحة ⚠️"), style = MaterialTheme.typography.labelSmall, color = if (audioGranted) g.success else g.warn)
            }
            if (!audioGranted) {
                AlaisaiPillButton(
                    text = tr("طلب الصلاحية"),
                    onClick = { permsLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO)) },
                    containerColor = g.accent,
                    contentColor = g.accentInk,
                    borderColor = g.accent,
                )
            }
        }
        AlaisaiPillButton(
            text = tr("إعدادات التطبيق"),
            onClick = {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                }
                runCatching { context.startActivity(intent) }
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
