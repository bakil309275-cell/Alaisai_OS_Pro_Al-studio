package io.github.bakil309275.alaisai.feature.owner.ui

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.bakil309275.alaisai.core.design.component.AlaisaiDialogFrame
import io.github.bakil309275.alaisai.core.design.component.AlaisaiFieldInput
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPanel
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPillButton
import io.github.bakil309275.alaisai.core.design.theme.LocalAlaisaiGlass
import io.github.bakil309275.alaisai.core.design.util.tr
import io.github.bakil309275.alaisai.core.network.model.AlaisaiErrorFormatter
import io.github.bakil309275.alaisai.core.network.model.Batch20ParityHelper
import io.github.bakil309275.alaisai.core.network.model.ChannelAddonPolicyDto
import io.github.bakil309275.alaisai.core.network.model.ChannelContactDto
import io.github.bakil309275.alaisai.core.network.model.ChannelPlanDto
import io.github.bakil309275.alaisai.core.network.model.ChannelSettingsHelper
import io.github.bakil309275.alaisai.core.network.model.EcoGeoTargetDto
import io.github.bakil309275.alaisai.core.network.model.EcoGiftDto
import io.github.bakil309275.alaisai.core.network.model.EcoRewardedAdDto
import io.github.bakil309275.alaisai.core.network.model.OwnerSearchHelper
import io.github.bakil309275.alaisai.core.network.model.RewardedAdHelper
import io.github.bakil309275.alaisai.feature.owner.print.A4CardPdfPrinter

private enum class OwnerSectionTab(val label: String) {
    OVERVIEW("نظرة عامة"),
    ADS_GEO("الإعلانات والاستهداف"),
    CARDS_FINANCE("الكروت والمالية"),
    AGENTS_CHANNEL("الوكلاء والقناة"),
    INBOX_GUARD("الوارد والبلاغات"),
    SECURITY_AUDIT("الحماية والتدقيق"),
    USERS("المستخدمون"),
}

/**
 * Native Owner Dashboard screen styled with v2.33.2 Alaisai glass tokens.
 * Preserves live stats, eco summary, FCM status, inbox, official post publisher,
 * Claude AI toggle, subscription requests, Guard inbox, security alerts, and global search.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun OwnerDashboardScreen(
    modifier: Modifier = Modifier,
    onOpenGitFlash: (() -> Unit)? = null,
    onPublishChannelJson: ((String, (Result<String>) -> Unit) -> Unit)? = null,
    onOwnerStatusChanged: (() -> Unit)? = null,
    viewModel: OwnerViewModel = hiltViewModel(),
) {
    val g = LocalAlaisaiGlass.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Owner key is strictly kept in plain remember (never persisted in SavedState/Bundle).
    var keyInput by remember { mutableStateOf("") }
    var postText by rememberSaveable { mutableStateOf("") }
    var postLink by rememberSaveable { mutableStateOf("") }
    var postPin by rememberSaveable { mutableStateOf(true) }
    var showSearch by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedPkgId by rememberSaveable { mutableStateOf("") }
    var batchQty by rememberSaveable { mutableStateOf("5") }
    var showCardsList by rememberSaveable { mutableStateOf(false) }
    var adjUid by rememberSaveable { mutableStateOf("") }
    var adjAmt by rememberSaveable { mutableStateOf("") }
    var adjTarget by rememberSaveable { mutableStateOf("bal") }
    var adjNote by rememberSaveable { mutableStateOf("") }
    var rejectPayoutId by rememberSaveable { mutableStateOf<Int?>(null) }
    var rejectNote by rememberSaveable { mutableStateOf("") }
    var showAddAgentDialog by rememberSaveable { mutableStateOf(false) }
    var agentName by rememberSaveable { mutableStateOf("") }
    var agentPhone by rememberSaveable { mutableStateOf("") }
    var agentUid by rememberSaveable { mutableStateOf("") }
    var agentNote by rememberSaveable { mutableStateOf("") }
    var showEcoSearch by rememberSaveable { mutableStateOf(false) }
    var ecoSearchQuery by rememberSaveable { mutableStateOf("") }
    var ledgerUidInput by rememberSaveable { mutableStateOf("") }
    var showAdminUsers by rememberSaveable { mutableStateOf(false) }
    var showEcoLedger by rememberSaveable { mutableStateOf(false) }
    var showAllInbox by rememberSaveable { mutableStateOf(false) }
    var showPayoutsList by rememberSaveable { mutableStateOf(false) }
    var showAgentsList by rememberSaveable { mutableStateOf(false) }
    var testDevDid by rememberSaveable { mutableStateOf("") }
    var cfgCommission by remember(state.ecoConfig.commissionPct) { mutableStateOf(state.ecoConfig.commissionPct.toString()) }
    var cfgAddonCommission by remember(state.ecoConfig.addonCommissionPct) { mutableStateOf(state.ecoConfig.addonCommissionPct.toString()) }
    var cfgMinPayout by remember(state.ecoConfig.minPayout) { mutableStateOf(state.ecoConfig.minPayout.toInt().toString()) }
    var cfgXferMax by remember(state.ecoConfig.xferMax) { mutableStateOf(state.ecoConfig.xferMax.toInt().toString()) }
    var cfgXferDaily by remember(state.ecoConfig.xferDaily) { mutableStateOf(state.ecoConfig.xferDaily.toInt().toString()) }
    var editingRewardedAd by remember { mutableStateOf<EcoRewardedAdDto?>(null) }
    var showRewardedAdDialog by remember { mutableStateOf(false) }
    var editingGeoTarget by remember { mutableStateOf<EcoGeoTargetDto?>(null) }
    var showGeoTargetDialog by remember { mutableStateOf(false) }
    var selectedTabName by rememberSaveable { mutableStateOf(OwnerSectionTab.OVERVIEW.name) }
    val selectedTab = runCatching { OwnerSectionTab.valueOf(selectedTabName) }.getOrDefault(OwnerSectionTab.OVERVIEW)
    var showPrintPreview by rememberSaveable { mutableStateOf(false) }
    var previewCols by rememberSaveable { mutableIntStateOf(3) }
    var showChannelAdvanced by rememberSaveable { mutableStateOf(false) }
    var editingPolicyId by rememberSaveable { mutableStateOf<String?>(null) }
    var showPlansDialog by rememberSaveable { mutableStateOf(false) }
    var showContactDialog by rememberSaveable { mutableStateOf(false) }
    var showRetainDialog by rememberSaveable { mutableStateOf(false) }
    var showPayMethodsDialog by rememberSaveable { mutableStateOf(false) }
    var showExtChannelsDialog by rememberSaveable { mutableStateOf(false) }
    var showAddChannelItemDialog by rememberSaveable { mutableStateOf(false) }
    var showSubRequestsList by rememberSaveable { mutableStateOf(false) }
    var showGuardList by rememberSaveable { mutableStateOf(false) }
    var showAlertsList by rememberSaveable { mutableStateOf(false) }
    var showReportsList by rememberSaveable { mutableStateOf(false) }
    var showBackupsList by rememberSaveable { mutableStateOf(false) }
    var selectedSubIds by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var selectedGuardIds by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var selectedAlertIds by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var selectedBackupIds by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var confirmPrompt by remember { mutableStateOf<OwnerConfirmPrompt?>(null) }

    var prevOwnerKey by remember { mutableStateOf(state.hasOwnerKey) }
    LaunchedEffect(Unit) {
        viewModel.syncOwnerKeyFromStore()
    }
    LaunchedEffect(state.hasOwnerKey) {
        if (state.hasOwnerKey != prevOwnerKey) {
            prevOwnerKey = state.hasOwnerKey
            onOwnerStatusChanged?.invoke()
        }
    }

    LaunchedEffect(state.notice) {
        if (state.notice != null) {
            delay(3_500L)
            viewModel.clearNotice()
        }
    }

    val anySelectionActive = selectedSubIds.isNotEmpty() || selectedGuardIds.isNotEmpty() ||
        selectedAlertIds.isNotEmpty() || selectedBackupIds.isNotEmpty()
    val anyOverlayOrListOpen = confirmPrompt != null || anySelectionActive || showSearch || rejectPayoutId != null || showAddAgentDialog ||
        showEcoSearch || showRewardedAdDialog || showGeoTargetDialog || showPrintPreview || editingPolicyId != null ||
        showPlansDialog || showContactDialog || showRetainDialog || showPayMethodsDialog ||
        showExtChannelsDialog || showAddChannelItemDialog || showCardsList || showAdminUsers ||
        showEcoLedger || showAllInbox || showPayoutsList || showAgentsList ||
        showSubRequestsList || showGuardList || showAlertsList || showReportsList || showBackupsList
    BackHandler(enabled = anyOverlayOrListOpen) {
        when {
            confirmPrompt != null -> confirmPrompt = null
            selectedSubIds.isNotEmpty() -> selectedSubIds = emptySet()
            selectedGuardIds.isNotEmpty() -> selectedGuardIds = emptySet()
            selectedAlertIds.isNotEmpty() -> selectedAlertIds = emptySet()
            selectedBackupIds.isNotEmpty() -> selectedBackupIds = emptySet()
            showPrintPreview -> showPrintPreview = false
            editingPolicyId != null -> editingPolicyId = null
            showPlansDialog -> showPlansDialog = false
            showContactDialog -> showContactDialog = false
            showRetainDialog -> showRetainDialog = false
            showPayMethodsDialog -> showPayMethodsDialog = false
            showExtChannelsDialog -> showExtChannelsDialog = false
            showAddChannelItemDialog -> showAddChannelItemDialog = false
            showGeoTargetDialog -> {
                showGeoTargetDialog = false
                editingGeoTarget = null
            }
            showRewardedAdDialog -> {
                showRewardedAdDialog = false
                editingRewardedAd = null
            }
            showSearch -> {
                showSearch = false
                viewModel.clearSearch()
            }
            showEcoSearch -> {
                showEcoSearch = false
                viewModel.clearEcoSearch()
            }
            rejectPayoutId != null -> rejectPayoutId = null
            showAddAgentDialog -> showAddAgentDialog = false
            showSubRequestsList -> showSubRequestsList = false
            showGuardList -> showGuardList = false
            showAlertsList -> showAlertsList = false
            showReportsList -> showReportsList = false
            showBackupsList -> showBackupsList = false
            showCardsList -> showCardsList = false
            showAdminUsers -> showAdminUsers = false
            showEcoLedger -> showEcoLedger = false
            showAllInbox -> showAllInbox = false
            showPayoutsList -> showPayoutsList = false
            showAgentsList -> showAgentsList = false
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(g.panel),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.AdminPanelSettings,
                        contentDescription = null,
                        tint = g.accent,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${tr("لوحة المالك")} (v2.33.2)",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                }
                if (state.hasOwnerKey) {
                    Row {
                        IconButton(onClick = { showSearch = true }) {
                            Icon(Icons.Rounded.Search, contentDescription = tr("بحث شامل"), tint = g.accent)
                        }
                        IconButton(onClick = viewModel::refresh, enabled = !state.loading) {
                            Icon(Icons.Rounded.Refresh, contentDescription = tr("تحديث"), tint = g.accent)
                        }
                        IconButton(onClick = viewModel::clearOwnerKey) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = tr("إزالة المفتاح"), tint = g.danger)
                        }
                    }
                }
            }
        }

        state.notice?.let { msg ->
            item {
                AlaisaiPanel(
                    backgroundColor = g.success.copy(alpha = 0.14f),
                    borderColor = g.success.copy(alpha = 0.4f),
                    contentPadding = 10.dp,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = g.success,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = viewModel::clearNotice, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = tr("إغلاق"), tint = g.success, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        state.error?.let { err ->
            item {
                AlaisaiPanel(
                    backgroundColor = g.danger.copy(alpha = 0.14f),
                    borderColor = g.danger.copy(alpha = 0.4f),
                    contentPadding = 10.dp,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodyMedium,
                            color = g.danger,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = viewModel::clearError, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = tr("إغلاق"), tint = g.danger, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        if (state.hasOwnerKey && onOpenGitFlash != null) {
            item {
                AlaisaiPillButton(
                    text = "⚡ ${tr("فتح GitFlash (للمالك فقط)")}",
                    onClick = onOpenGitFlash,
                    containerColor = g.panel2,
                    contentColor = g.accent,
                    borderColor = g.accent.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (!state.hasOwnerKey) {
            item {
                AlaisaiPanel(
                    backgroundColor = g.panel2,
                    borderColor = g.accent.copy(alpha = 0.45f),
                    contentPadding = 16.dp,
                ) {
                    Text(
                        text = tr("إدخال مفتاح المالك (يُحفظ مشفّراً)"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    AlaisaiFieldInput(
                        value = keyInput,
                        onValueChange = { keyInput = it },
                        placeholder = "OWNER_KEY",
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    AlaisaiPillButton(
                        text = if (state.loading) tr("جارٍ التحقق...") else tr("دخول إلى لوحة المالك"),
                        enabled = !state.loading,
                        onClick = { viewModel.saveOwnerKey(keyInput); keyInput = "" },
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            return@LazyColumn
        }

        if (state.loading && state.stats == null) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(color = g.accent)
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OwnerSectionTab.entries.forEach { tab ->
                    val active = selectedTab == tab
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) g.accent else g.panel2,
                        border = BorderStroke(1.dp, if (active) g.accent else g.border),
                        modifier = Modifier.clickable {
                            selectedTabName = tab.name
                            if (tab == OwnerSectionTab.USERS && state.adminUsers.isEmpty()) {
                                viewModel.loadAdminUsers()
                            } else if (tab == OwnerSectionTab.SECURITY_AUDIT && state.ownerBackups.isEmpty()) {
                                viewModel.loadOwnerBackups()
                            }
                        },
                    ) {
                        Text(
                            text = tr(tab.label),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = if (active) g.accentInk else g.text,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }

        if (selectedTab == OwnerSectionTab.OVERVIEW) {
        // Separated Audience Stats: Users / Devices / Online (from /v1/admin/stats)
        state.stats?.let { stats ->
            item {
                Text(
                    text = tr("إحصائيات الجمهور الحقيقية"),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = g.text,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatKpiCard(
                        title = tr("الحسابات المسجلة"),
                        value = stats.users.toString(),
                        icon = Icons.Rounded.Group,
                        accent = g.accent,
                        modifier = Modifier.weight(1f),
                    )
                    StatKpiCard(
                        title = tr("إجمالي الأجهزة"),
                        value = stats.devices.toString(),
                        icon = Icons.Rounded.Devices,
                        accent = g.warn,
                        modifier = Modifier.weight(1f),
                    )
                    StatKpiCard(
                        title = tr("متصلون الآن"),
                        value = stats.online.toString(),
                        icon = Icons.Rounded.Wifi,
                        accent = g.success,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            item {
                AlaisaiPanel(
                    backgroundColor = g.panel2,
                    borderColor = g.border,
                    contentPadding = 14.dp,
                ) {
                    Text(
                        text = tr("تفصيل النشاط (آخر 10 دقائق / 24 ساعة / 7 أيام)"),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    Text("• ${tr("متصلون بحساب:")} ${stats.onlineAcct}  ·  ${tr("زوار دون حساب:")} ${stats.onlineAnon}", style = MaterialTheme.typography.bodySmall, color = g.muted)
                    Text("• ${tr("أجهزة نشطة (24 ساعة):")} ${stats.active24}", style = MaterialTheme.typography.bodySmall, color = g.muted)
                    Text("• ${tr("أجهزة نشطة (7 أيام):")} ${stats.active7} (${tr("بحساب:")} ${stats.active7Acct} · ${tr("زوار:")} ${stats.active7Anon})", style = MaterialTheme.typography.bodySmall, color = g.muted)
                    Text("• ${tr("حسابات نشطة (7 أيام):")} ${stats.accountsActive7}", style = MaterialTheme.typography.bodySmall, color = g.muted)
                    Text("• ${tr("التفاعلات:")} ${stats.reactions}  ·  ${tr("رسائل الوارد:")} ${stats.inbox}", style = MaterialTheme.typography.bodySmall, color = g.muted)
                }
            }
        }

        // Eco Summary
        state.ecoSummary?.let { eco ->
            item {
                AlaisaiPanel(
                    backgroundColor = g.panel2,
                    borderColor = g.border,
                    contentPadding = 14.dp,
                ) {
                    Text(
                        text = tr("ملخص المحافظ والمالية"),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    Text("• ${tr("أرصدة المستخدمين:")} ${eco.usersBal}$  ·  ${tr("أرباح المبدعين:")} ${eco.creatorsEarn}$", style = MaterialTheme.typography.bodySmall, color = g.muted)
                    Text("• ${tr("أرباح المنصة:")} ${eco.platformProfit}$  ·  ${tr("حصة المطورين:")} ${eco.devPool}$", style = MaterialTheme.typography.bodySmall, color = g.muted)
                    Text("• ${tr("الكروت:")} ${eco.cards.used}/${eco.cards.total} ${tr("مستخدم")} (${tr("غير مباع:")} ${eco.cards.unusedValue}$)", style = MaterialTheme.typography.bodySmall, color = g.muted)
                    Text("• ${tr("طلبات السحب المعلقة:")} ${eco.payouts.pending} (${eco.payouts.pendingAmt}$)", style = MaterialTheme.typography.bodySmall, color = g.muted)
                    AlaisaiPillButton(
                        text = tr("تصدير النسخة الاحتياطية للحسابات (JSON)"),
                        enabled = !state.financeBusy,
                        onClick = {
                            viewModel.exportEcoLedger { jsonText ->
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/json"
                                    putExtra(Intent.EXTRA_SUBJECT, "Alaisai Eco Backup JSON")
                                    putExtra(Intent.EXTRA_TEXT, jsonText)
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(share, "تصدير سجل المحافظ"))
                                }
                            }
                        },
                        containerColor = g.panel,
                        contentColor = g.accent,
                        borderColor = g.accent.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        } // end OVERVIEW (stats + ecoSummary)

        if (selectedTab == OwnerSectionTab.CARDS_FINANCE) {
        // Owner Recharge Cards Generator & Revoke (commerce.js /v1/eco/owner/cards)
        item {
            val packages = state.ecoConfig.packages
            val activePkg = selectedPkgId.ifBlank { packages.firstOrNull()?.id.orEmpty() }
            AlaisaiPanel(
                backgroundColor = g.panel2,
                borderColor = g.border,
                contentPadding = 14.dp,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.ConfirmationNumber, contentDescription = null, tint = g.accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = tr("إنتاج وإدارة كروت الشحن"),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                        )
                    }
                    OwnerActionChip(if (showCardsList) tr("✕ إغلاق") else "${tr("عرض")} (${state.ownerCards.size})", g.accent) {
                        showCardsList = !showCardsList
                    }
                }
                if (packages.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        packages.forEach { pkg ->
                            OwnerFilterPill(
                                label = "${pkg.name} (${pkg.price}$)",
                                selected = pkg.id == activePkg,
                            ) { selectedPkgId = pkg.id }
                        }
                    }
                }
                AlaisaiFieldInput(
                    value = batchQty,
                    onValueChange = { batchQty = it },
                    placeholder = tr("العدد (1 إلى 100 كرت)"),
                )
                AlaisaiPillButton(
                    text = if (state.financeBusy) tr("جارٍ التنفيذ...") else tr("إنتاج دفعة كروت"),
                    enabled = !state.financeBusy && activePkg.isNotBlank(),
                    onClick = { viewModel.generateCardBatch(activePkg, batchQty) },
                    containerColor = g.accent,
                    contentColor = g.accentInk,
                    borderColor = g.accent,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (state.freshCards.isNotEmpty()) {
                    AlaisaiPanel(
                        backgroundColor = g.warn.copy(alpha = 0.12f),
                        borderColor = g.warn.copy(alpha = 0.45f),
                        contentPadding = 10.dp,
                    ) {
                        Text(
                            text = tr("أرقام الكروت المنتَجة الآن (تظهر مرة واحدة فقط):"),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = g.warn,
                        )
                        state.freshCards.forEach { card ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${card.pkgName} | ${card.pin} | ${card.ref}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = g.text,
                                    modifier = Modifier.weight(1f),
                                )
                                OwnerActionChip(tr("إلغاء"), g.danger) { viewModel.revokeCard(card.ref) }
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            OwnerActionChip(tr("معاينة الطباعة (A4)"), g.accent) {
                                showPrintPreview = true
                            }
                            OwnerActionChip(tr("طباعة A4"), g.success) {
                                A4CardPdfPrinter.printBatch(context, state.freshCards)
                            }
                            OwnerActionChip(tr("مشاركة / نسخ الكل"), g.accent) {
                                val text = state.freshCards.joinToString("\n") { v ->
                                    "${v.pkgName} (${v.price}$) | ${v.pin} | ${v.ref}"
                                }
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, text)
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(share, "مشاركة أرقام الكروت"))
                                }
                            }
                            OwnerActionChip(tr("إخفاء الأرقام"), g.muted) { viewModel.clearFreshCards() }
                        }
                    }
                }
                if (showCardsList && state.ownerCards.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.ownerCards.take(30).forEach { card ->
                            val statusText = when {
                                card.isRevoked -> tr("ملغى")
                                card.isUsed -> "مستخدم (#${card.used_by})"
                                else -> tr("متاح")
                            }
                            val statusTint = when {
                                card.isRevoked -> g.danger
                                card.isUsed -> g.muted
                                else -> g.success
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(g.panel)
                                    .border(BorderStroke(1.dp, g.border), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${card.pkgname} (${card.price}$) · ••••••${card.hint}", style = MaterialTheme.typography.labelLarge, color = g.text)
                                    Text("${card.ref} · $statusText", style = MaterialTheme.typography.labelSmall, color = statusTint)
                                }
                                if (!card.isUsed && !card.isRevoked && card.ref.isNotBlank()) {
                                    OwnerActionChip(tr("إلغاء"), g.danger) { viewModel.revokeCard(card.ref) }
                                }
                            }
                        }
                        OwnerActionChip(tr("✕ إغلاق"), g.muted) { showCardsList = false }
                    }
                }
            }
        }

        // Manual Wallet Adjustment (POST /v1/eco/owner/adjust)
        item {
            AlaisaiPanel(
                backgroundColor = g.panel2,
                borderColor = g.border,
                contentPadding = 14.dp,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AccountBalance, contentDescription = null, tint = g.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = tr("تسوية مالية يدوية لحساب مستخدم"),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OwnerFilterPill(tr("رصيد الشحن (bal)"), adjTarget == "bal") { adjTarget = "bal" }
                    OwnerFilterPill(tr("أرباح المبدع (earn)"), adjTarget == "earn") { adjTarget = "earn" }
                }
                AlaisaiFieldInput(value = adjUid, onValueChange = { adjUid = it }, placeholder = tr("رقم المستخدم (UID)"))
                AlaisaiFieldInput(value = adjAmt, onValueChange = { adjAmt = it }, placeholder = tr("المبلغ ($) — موجب يضيف، سالب يخصم"))
                AlaisaiFieldInput(value = adjNote, onValueChange = { adjNote = it }, placeholder = tr("سبب التسوية (يُوثّق في السجل)"))
                AlaisaiPillButton(
                    text = tr("تنفيذ التسوية"),
                    enabled = !state.financeBusy && adjUid.isNotBlank() && adjAmt.isNotBlank() && adjNote.isNotBlank(),
                    onClick = {
                        viewModel.adjustWallet(adjUid, adjAmt, adjTarget, adjNote)
                        adjAmt = ""
                        adjNote = ""
                    },
                    containerColor = g.panel,
                    contentColor = g.accent,
                    borderColor = g.accent.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // Pending Creator Payouts (GET/POST /v1/eco/owner/payouts) — collapsed by default
        if (state.ownerPayouts.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${tr("طلبات سحب الأرباح المعلّقة")} (${state.ownerPayouts.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                        modifier = Modifier.weight(1f),
                    )
                    OwnerActionChip(
                        label = if (showPayoutsList) "✕ ${tr("إغلاق")}" else "${tr("عرض")} (${state.ownerPayouts.size})",
                        tint = if (showPayoutsList) g.danger else g.accent,
                    ) { showPayoutsList = !showPayoutsList }
                }
            }
            if (showPayoutsList) {
                items(state.ownerPayouts, key = { "payout_${it.id}" }) { po ->
                    AlaisaiPanel(
                        backgroundColor = g.warn.copy(alpha = 0.11f),
                        borderColor = g.warn.copy(alpha = 0.45f),
                        contentPadding = 12.dp,
                    ) {
                        Text(
                            text = "#${po.id} · ${po.name ?: "مستخدم #${po.uid}"} — ${po.amt}$",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                        )
                        Text(
                            text = "${po.method} · ${po.acct}",
                            style = MaterialTheme.typography.bodySmall,
                            color = g.muted,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OwnerActionChip(tr("تأكيد الدفع"), g.success) { viewModel.actOnPayout(po.id, "paid") }
                            OwnerActionChip(tr("رفض وإرجاع"), g.danger) {
                                rejectPayoutId = po.id
                                rejectNote = ""
                            }
                        }
                    }
                }
            }
        }
        } // end CARDS_FINANCE (cards + adjust + payouts)

        if (selectedTab == OwnerSectionTab.OVERVIEW) {
        // FCM Push Status (from GET /v1/eco/owner/push-status; note: src/push.js not bundled in reference repo)
        state.pushStatus?.let { push ->
            item {
                AlaisaiPanel(
                    backgroundColor = g.panel2,
                    borderColor = if (push.configured) g.success.copy(alpha = 0.4f) else g.warn.copy(alpha = 0.45f),
                    contentPadding = 14.dp,
                ) {
                    Text(
                        text = tr("حالة إشعارات Firebase (FCM)"),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    Text(
                        text = if (push.configured) tr("• الخادم مهيّأ وجاهز للإرسال") else tr("• FCM_SERVICE_ACCOUNT غير مضبوط على Cloudflare"),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (push.configured) g.success else g.warn,
                    )
                    Text(
                        text = "${tr("• أجهزة المالك المسجّلة:")} ${push.owner}  ·  ${tr("أجهزة المستخدمين:")} ${push.users}",
                        style = MaterialTheme.typography.bodySmall,
                        color = g.muted,
                    )
                }
            }
        }
        } // end OVERVIEW (pushStatus)

        if (selectedTab == OwnerSectionTab.INBOX_GUARD) {
        // Inbox & Pending Requests Summary (GET /v1/admin/inbox)
        state.inboxSummary?.let { inbox ->
            item {
                AlaisaiPanel(
                    backgroundColor = g.panel2,
                    borderColor = g.border,
                    contentPadding = 14.dp,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Inbox, contentDescription = null, tint = g.accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = tr("الوارد والطلبات الجديدة"),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("${tr("الاشتراكات:")} ${inbox.subreq}", style = MaterialTheme.typography.bodySmall, color = g.muted)
                        Text("${tr("البلاغات:")} ${inbox.reports}", style = MaterialTheme.typography.bodySmall, color = g.muted)
                        Text("${tr("الرسائل:")} ${inbox.inbox}", style = MaterialTheme.typography.bodySmall, color = g.muted)
                        Text("${tr("الأعطال:")} ${inbox.bugs}", style = MaterialTheme.typography.bodySmall, color = g.muted)
                    }
                    if (state.inboxMessages.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${tr("الرسائل")} (${state.inboxMessages.size})",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = g.text,
                            )
                            OwnerActionChip(
                                label = if (showAllInbox) "✕ ${tr("إغلاق")}" else "${tr("عرض")} (${state.inboxMessages.size})",
                                tint = if (showAllInbox) g.danger else g.accent,
                            ) { showAllInbox = !showAllInbox }
                        }
                        if (showAllInbox) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                state.inboxMessages.forEach { msg ->
                                    AlaisaiPanel(
                                        backgroundColor = g.panel,
                                        borderColor = g.border,
                                        contentPadding = 10.dp,
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = "${tr(Batch20ParityHelper.inboxKindLabel(msg.kind))} · #${msg.id}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = g.accent,
                                            )
                                            OwnerActionChip(tr("حذف"), g.danger) {
                                                confirmPrompt = OwnerConfirmPrompt(
                                                    message = "حذف رسالة صندوق الوارد؟",
                                                    confirmLabel = "حذف",
                                                    onConfirm = { viewModel.deleteInboxMessage(msg.id) },
                                                )
                                            }
                                        }
                                        if (msg.subject.isNotBlank()) {
                                            Text(
                                                text = msg.subject,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = g.text,
                                            )
                                        }
                                        val meta = listOfNotNull(
                                            msg.name.takeIf { it.isNotBlank() },
                                            msg.phone.takeIf { it.isNotBlank() },
                                        ).joinToString(" · ")
                                        if (meta.isNotBlank()) {
                                            Text(text = meta, style = MaterialTheme.typography.labelSmall, color = g.muted)
                                        }
                                        Text(text = msg.text, style = MaterialTheme.typography.bodySmall, color = g.text)
                                    }
                                }
                                OwnerActionChip(
                                    label = "✕ ${tr("إغلاق الرسائل")}",
                                    tint = g.danger,
                                ) { showAllInbox = false }
                            }
                        }
                    }
                }
            }
        }
        } // end INBOX_GUARD (inboxSummary)

        if (selectedTab == OwnerSectionTab.AGENTS_CHANNEL) {
        // Publish Official Post (POST /v1/admin/post)
        item {
            AlaisaiPanel(
                backgroundColor = g.panel2,
                borderColor = g.border,
                contentPadding = 14.dp,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Campaign, contentDescription = null, tint = g.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = tr("نشر منشور رسمي في الموجز"),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                }
                AlaisaiFieldInput(
                    value = postText,
                    onValueChange = { postText = it },
                    placeholder = tr("نص المنشور الرسمي"),
                    singleLine = false,
                    minLines = 2,
                )
                AlaisaiFieldInput(
                    value = postLink,
                    onValueChange = { postLink = it },
                    placeholder = tr("رابط اختياري (https://...)"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tr("تثبيت المنشور في الأعلى"), style = MaterialTheme.typography.bodyMedium, color = g.text)
                    Switch(
                        checked = postPin,
                        onCheckedChange = { postPin = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = g.accentInk,
                            checkedTrackColor = g.accent,
                            uncheckedTrackColor = g.panel,
                            uncheckedBorderColor = g.border,
                        ),
                    )
                }
                AlaisaiPillButton(
                    text = if (state.publishing) tr("جارٍ النشر...") else tr("نشر المنشور الرسمي"),
                    enabled = !state.publishing && postText.isNotBlank(),
                    onClick = {
                        viewModel.publishOfficialPost(postText, postLink, postPin) {
                            postText = ""
                            postLink = ""
                        }
                    },
                    containerColor = g.accent,
                    contentColor = g.accentInk,
                    borderColor = g.accent,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // Claude AI Status Toggle (/v1/admin/claude)
        state.claudeStatus?.let { cl ->
            item {
                AlaisaiPanel(
                    backgroundColor = g.panel2,
                    borderColor = g.border,
                    contentPadding = 14.dp,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("مساعد كلود (Workers AI)"),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = g.text,
                            )
                            Text(
                                text = "${tr("مواضيع:")} ${cl.topics} · ${tr("أسئلة اليوم:")} ${cl.asked} · ${tr("رصد جديد:")} ${cl.newFlags}",
                                style = MaterialTheme.typography.labelSmall,
                                color = g.muted,
                            )
                        }
                        Switch(
                            checked = cl.ai.on,
                            enabled = cl.ai.bound,
                            onCheckedChange = viewModel::toggleClaudeAi,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = g.accentInk,
                                checkedTrackColor = g.accent,
                                uncheckedTrackColor = g.panel,
                                uncheckedBorderColor = g.border,
                            ),
                        )
                    }
                }
            }
        }
        } // end AGENTS_CHANNEL (post + claude)

        if (selectedTab == OwnerSectionTab.INBOX_GUARD) {
        // Pending Subscription Requests (GET/POST /v1/admin/subreq + POST /v1/admin/subreq/clear) — collapsed by default + long-press multi-select
        if (state.subRequests.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${tr("طلبات الاشتراك المعلّقة")} (${state.subRequests.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                            modifier = Modifier.weight(1f),
                        )
                        OwnerActionChip(
                            label = if (showSubRequestsList) "✕ ${tr("إغلاق")}" else "${tr("عرض")} (${state.subRequests.size})",
                            tint = if (showSubRequestsList) g.danger else g.accent,
                        ) {
                            showSubRequestsList = !showSubRequestsList
                            if (!showSubRequestsList) selectedSubIds = emptySet()
                        }
                    }
                    if (showSubRequestsList) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = tr("اضغط مطوّلاً على أي عنصر للتحديد المتعدد."),
                                style = MaterialTheme.typography.labelSmall,
                                color = g.muted,
                                modifier = Modifier.weight(1f),
                            )
                            OwnerActionChip(tr("تنظيف المعالَجة"), g.warn) { viewModel.clearProcessedSubRequests() }
                        }
                        if (selectedSubIds.isNotEmpty()) {
                            val selectedSubs = state.subRequests.filter { it.id in selectedSubIds }
                            val subText = selectedSubs.joinToString("\n") { r ->
                                "#${r.id} · ${r.name} (${r.phone}) · ${r.addon.ifBlank { r.itemname }} · ${r.plan.ifBlank { r.kind }} · ${r.status}"
                            }
                            OwnerSelectionBar(
                                selectedCount = selectedSubIds.size,
                                totalCount = state.subRequests.size,
                                onSelectAll = { selectedSubIds = state.subRequests.map { it.id }.toSet() },
                                onClear = { selectedSubIds = emptySet() },
                                onCopy = {
                                    clipboard.setText(AnnotatedString(subText))
                                    viewModel.showNotice("تم نسخ ${selectedSubs.size} عنصر")
                                },
                                onShare = {
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, subText)
                                    }
                                    runCatching { context.startActivity(Intent.createChooser(share, "مشاركة طلبات الاشتراك")) }
                                },
                                primaryActionLabel = tr("حذف المحدد"),
                                primaryActionTint = g.danger,
                                onPrimaryAction = {
                                    val ids = selectedSubIds.toList()
                                    selectedSubIds = emptySet()
                                    viewModel.batchDeleteSubRequests(ids)
                                },
                            )
                        }
                    }
                }
            }
            if (showSubRequestsList) {
                items(state.subRequests, key = { "sub_${it.id}" }) { req ->
                    val isSelected = req.id in selectedSubIds
                    val toggleSelect = {
                        selectedSubIds = if (isSelected) selectedSubIds - req.id else selectedSubIds + req.id
                    }
                    AlaisaiPanel(
                        backgroundColor = if (isSelected) g.accent.copy(alpha = 0.14f) else g.warn.copy(alpha = 0.11f),
                        borderColor = if (isSelected) g.accent else g.warn.copy(alpha = 0.45f),
                        contentPadding = 12.dp,
                        modifier = Modifier.combinedClickable(
                            onClick = { if (selectedSubIds.isNotEmpty()) toggleSelect() },
                            onLongClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                toggleSelect()
                            },
                        ),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "#${req.id} · ${req.name} (${req.phone})",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = g.text,
                                modifier = Modifier.weight(1f),
                            )
                            if (selectedSubIds.isNotEmpty()) {
                                Text(
                                    text = if (isSelected) "☑" else "☐",
                                    color = if (isSelected) g.accent else g.muted,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        Text(
                            text = "${req.addon.ifBlank { req.itemname }} · ${req.plan.ifBlank { req.kind }} · ${req.status}",
                            style = MaterialTheme.typography.bodySmall,
                            color = g.muted,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            OwnerActionChip(tr("اعتماد"), g.success) { viewModel.updateSubRequest(req.id, status = "approved") }
                            OwnerActionChip(tr("رفض"), g.warn) { viewModel.updateSubRequest(req.id, status = "rejected") }
                            OwnerActionChip(tr("حذف"), g.danger) { viewModel.updateSubRequest(req.id, delete = true) }
                        }
                    }
                }
                item {
                    OwnerActionChip(label = "✕ ${tr("إغلاق")}", tint = g.danger) {
                        showSubRequestsList = false
                        selectedSubIds = emptySet()
                    }
                }
            }
        }

        // Guard Alerts / Escalated Support Requests (GET/POST /v1/admin/guard) — collapsed by default + long-press multi-select
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ReportProblem,
                            contentDescription = null,
                            tint = if (state.guardItems.isNotEmpty()) g.warn else g.success,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${tr("صندوق الحارس والدعم")} (${state.guardItems.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                        )
                    }
                    OwnerActionChip(
                        label = if (showGuardList) "✕ ${tr("إغلاق")}" else "${tr("عرض")} (${state.guardItems.size})",
                        tint = if (showGuardList) g.danger else g.accent,
                    ) {
                        showGuardList = !showGuardList
                        if (!showGuardList) selectedGuardIds = emptySet()
                    }
                }
                if (showGuardList) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OwnerFilterPill(tr("جديد"), state.guardView == "new") {
                            selectedGuardIds = emptySet()
                            viewModel.setGuardFilter(view = "new")
                        }
                        OwnerFilterPill(tr("المؤرشف"), state.guardView == "archived") {
                            selectedGuardIds = emptySet()
                            viewModel.setGuardFilter(view = "archived")
                        }
                        listOf("" to tr("الكل"), "help" to tr("مساعدة"), "claude" to tr("كلود"), "dev" to tr("أجهزة"), "atk" to tr("هجمات")).forEach { (k, lbl) ->
                            OwnerFilterPill(lbl, state.guardCat == k) {
                                selectedGuardIds = emptySet()
                                viewModel.setGuardFilter(cat = k)
                            }
                        }
                        if (state.guardView == "archived" && state.guardItems.isNotEmpty()) {
                            OwnerActionChip(tr("تفريغ"), g.danger) { viewModel.clearArchivedGuard() }
                        }
                    }
                    if (state.guardItems.isNotEmpty()) {
                        Text(
                            text = tr("اضغط مطوّلاً على أي عنصر للتحديد المتعدد."),
                            style = MaterialTheme.typography.labelSmall,
                            color = g.muted,
                        )
                    }
                    if (selectedGuardIds.isNotEmpty()) {
                        val selectedGuards = state.guardItems.filter { it.id in selectedGuardIds }
                        val guardText = selectedGuards.joinToString("\n") { gi ->
                            "#${gi.id} · ${gi.uname ?: "مستخدم #${gi.uid}"} · ${gi.cat.ifBlank { gi.kind }} (خطورة ${gi.sev}) · ${gi.text.ifBlank { gi.note }}" +
                                if (gi.ip.isNotBlank()) " · IP: ${gi.ip}" else ""
                        }
                        val archiveAction = if (state.guardView == "new") "archive" else "restore"
                        val archiveLabel = if (state.guardView == "new") tr("أرشفة المحدد") else tr("استرجاع المحدد")
                        OwnerSelectionBar(
                            selectedCount = selectedGuardIds.size,
                            totalCount = state.guardItems.size,
                            onSelectAll = { selectedGuardIds = state.guardItems.map { it.id }.toSet() },
                            onClear = { selectedGuardIds = emptySet() },
                            onCopy = {
                                clipboard.setText(AnnotatedString(guardText))
                                viewModel.showNotice("تم نسخ ${selectedGuards.size} عنصر")
                            },
                            onShare = {
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, guardText)
                                }
                                runCatching { context.startActivity(Intent.createChooser(share, "مشاركة بلاغات الحارس")) }
                            },
                            secondaryActionLabel = archiveLabel,
                            secondaryActionTint = g.accent,
                            onSecondaryAction = {
                                val ids = selectedGuardIds.toList()
                                selectedGuardIds = emptySet()
                                viewModel.batchActOnGuard(ids, archiveAction)
                            },
                            primaryActionLabel = tr("حذف المحدد"),
                            primaryActionTint = g.danger,
                            onPrimaryAction = {
                                val ids = selectedGuardIds.toList()
                                selectedGuardIds = emptySet()
                                viewModel.batchActOnGuard(ids, "delete")
                            },
                        )
                    }
                }
            }
        }

        if (showGuardList) {
            if (state.guardItems.isEmpty()) {
                item {
                    Text(
                        text = tr("لا توجد بلاغات أو طلبات دعم في هذا القسم."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = g.muted,
                    )
                }
            } else {
                items(state.guardItems, key = { "guard_${it.id}" }) { guard ->
                    val isArchived = state.guardView == "archived" || guard.st == "done" || guard.st == "dismissed"
                    val isNewDevice = guard.kind == "newdevice" || guard.kind == "newdev"
                    val isPwReset = guard.kind == "pwreset"
                    val canApprove = !isArchived && (isNewDevice || isPwReset) &&
                        (guard.chal.isBlank() || guard.chal == "pending")
                    val isSelected = guard.id in selectedGuardIds
                    val toggleSelect = {
                        selectedGuardIds = if (isSelected) selectedGuardIds - guard.id else selectedGuardIds + guard.id
                    }
                    val borderTint = when {
                        isSelected -> g.accent
                        canApprove -> g.accent.copy(alpha = 0.7f)
                        guard.sev >= 2 -> g.danger.copy(alpha = 0.6f)
                        else -> g.border
                    }
                    AlaisaiPanel(
                        backgroundColor = if (isSelected) g.accent.copy(alpha = 0.14f) else g.panel2,
                        borderColor = borderTint,
                        contentPadding = 12.dp,
                        modifier = Modifier.combinedClickable(
                            onClick = { if (selectedGuardIds.isNotEmpty()) toggleSelect() },
                            onLongClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                toggleSelect()
                            },
                        ),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${guard.uname ?: "مستخدم #${guard.uid}"} · ${guard.cat.ifBlank { guard.kind }} (خطورة ${guard.sev})",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = g.text,
                                modifier = Modifier.weight(1f),
                            )
                            if (selectedGuardIds.isNotEmpty()) {
                                Text(
                                    text = if (isSelected) "☑" else "☐",
                                    color = if (isSelected) g.accent else g.muted,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        if (isNewDevice || isPwReset) {
                            val chalLabel = when (guard.chal) {
                                "ok" -> tr("✅ تم الاعتماد")
                                "no" -> tr("⛔ مرفوض")
                                "done" -> tr("✓ تم الدخول والاستخدام")
                                else -> tr("⏳ بانتظار اعتماد المالك")
                            }
                            val chalColor = when (guard.chal) {
                                "ok", "done" -> g.success
                                "no" -> g.danger
                                else -> g.warn
                            }
                            Text(
                                text = chalLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = chalColor,
                            )
                        }
                        if (guard.text.isNotBlank()) {
                            Text(
                                text = guard.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = g.text,
                            )
                        }
                        if (guard.note.isNotBlank()) {
                            Text(
                                text = guard.note,
                                style = MaterialTheme.typography.bodySmall,
                                color = g.muted,
                            )
                        }
                        if (guard.ip.isNotBlank()) {
                            Text(
                                text = "IP: ${guard.ip}",
                                style = MaterialTheme.typography.labelSmall,
                                color = g.muted,
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (canApprove) {
                                val approveLabel = if (isPwReset) tr("✅ اعتماد الاستعادة") else tr("✅ اعتماد الجهاز")
                                OwnerActionChip(approveLabel, g.success) { viewModel.actOnGuard(guard.id, "approve") }
                                OwnerActionChip(tr("✖ رفض"), g.danger) { viewModel.actOnGuard(guard.id, "deny") }
                            }
                            if (state.guardView == "new") {
                                OwnerActionChip(tr("أرشفة"), g.accent) { viewModel.actOnGuard(guard.id, "archive") }
                            } else {
                                OwnerActionChip(tr("استرجاع"), g.accent) { viewModel.actOnGuard(guard.id, "restore") }
                            }
                            if (guard.uid > 0 && guard.kind != "support") {
                                if (guard.ufrozen > System.currentTimeMillis()) {
                                    OwnerActionChip(tr("فك التجميد"), g.success) { viewModel.actOnGuard(guard.id, "unfreeze") }
                                } else {
                                    OwnerActionChip(tr("تجميد 7 أيام"), g.warn) { viewModel.actOnGuard(guard.id, "freeze", days = 7) }
                                }
                                if (guard.ubanned == 1) {
                                    OwnerActionChip(tr("رفع الحظر"), g.success) { viewModel.actOnGuard(guard.id, "unban") }
                                } else {
                                    OwnerActionChip(tr("حظر"), g.danger) { viewModel.actOnGuard(guard.id, "ban") }
                                }
                            }
                            if (guard.ip.isNotBlank() && guard.kind != "support") {
                                if (guard.ipuntil > System.currentTimeMillis()) {
                                    OwnerActionChip(tr("فك حظر العنوان"), g.success) { viewModel.actOnGuard(guard.id, "unblockip") }
                                } else {
                                    OwnerActionChip(tr("حظر العنوان"), g.warn) { viewModel.actOnGuard(guard.id, "blockip") }
                                }
                            }
                            if (guard.hasshot > 0) {
                                OwnerActionChip(tr("🖼 اللقطة"), g.accent) { viewModel.loadGuardScreenshot(guard.id) }
                            }
                            OwnerActionChip(tr("حذف"), g.danger) { viewModel.actOnGuard(guard.id, "delete") }
                        }
                    }
                }
            }
            item {
                OwnerActionChip(label = "✕ ${tr("إغلاق")}", tint = g.danger) {
                    showGuardList = false
                    selectedGuardIds = emptySet()
                }
            }
        }

        } // end INBOX_GUARD (subRequests + guard)

        if (selectedTab == OwnerSectionTab.SECURITY_AUDIT) {
        // Security / Rate-Limit Alerts from eco_audit — local dismiss/clear/restore (Worker eco.js has no DELETE endpoint)
        val visibleAlerts = state.alerts.filterNot { it.id in state.dismissedAlertIds }
        val hiddenAlertsCount = state.alerts.size - visibleAlerts.size
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = if (visibleAlerts.isNotEmpty()) g.danger else g.success,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${tr("تنبيهات الأمان وتجاوز الحد")} (${visibleAlerts.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                        )
                    }
                    OwnerActionChip(
                        label = if (showAlertsList) "✕ ${tr("إغلاق")}" else "${tr("عرض")} (${visibleAlerts.size})",
                        tint = if (showAlertsList) g.danger else g.accent,
                    ) {
                        showAlertsList = !showAlertsList
                        if (!showAlertsList) selectedAlertIds = emptySet()
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (visibleAlerts.isNotEmpty()) {
                        OwnerActionChip(tr("🧹 مسح المعروض"), g.danger) {
                            confirmPrompt = OwnerConfirmPrompt(
                                message = "إخفاء جميع التنبيهات المعروضة (${visibleAlerts.size}) من القائمة محلياً؟",
                                confirmLabel = "مسح المعروض",
                                onConfirm = {
                                    viewModel.dismissAlerts(visibleAlerts.map { it.id }.toSet())
                                    selectedAlertIds = emptySet()
                                },
                            )
                        }
                    }
                    if (hiddenAlertsCount > 0) {
                        OwnerActionChip("${tr("↩ إظهار المخفية")} ($hiddenAlertsCount)", g.accent) {
                            viewModel.restoreDismissedAlerts()
                        }
                    }
                }
                if (showAlertsList && visibleAlerts.isNotEmpty()) {
                    Text(
                        text = tr("الإخفاء محلي في التطبيق لأن الخادم (eco.js) لا يدعم DELETE لسجل التدقيق حالياً — اضغط مطوّلاً للتحديد المتعدد."),
                        style = MaterialTheme.typography.labelSmall,
                        color = g.muted,
                    )
                    if (selectedAlertIds.isNotEmpty()) {
                        val selectedAlerts = visibleAlerts.filter { it.id in selectedAlertIds }
                        val alertText = selectedAlerts.joinToString("\n") { a -> "#${a.id} · ${a.who} — ${a.detail}" }
                        val hideLabel = tr("🗑 إخفاء المحدد")
                        OwnerSelectionBar(
                            selectedCount = selectedAlertIds.size,
                            totalCount = visibleAlerts.size,
                            onSelectAll = { selectedAlertIds = visibleAlerts.map { it.id }.toSet() },
                            onClear = { selectedAlertIds = emptySet() },
                            onCopy = {
                                clipboard.setText(AnnotatedString(alertText))
                                viewModel.showNotice("تم نسخ ${selectedAlerts.size} عنصر")
                            },
                            onShare = {
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, alertText)
                                }
                                runCatching { context.startActivity(Intent.createChooser(share, "مشاركة تنبيهات الأمان")) }
                            },
                            primaryActionLabel = hideLabel,
                            primaryActionTint = g.danger,
                            onPrimaryAction = {
                                viewModel.dismissAlerts(selectedAlertIds)
                                selectedAlertIds = emptySet()
                            },
                        )
                    }
                }
            }
        }

        if (showAlertsList) {
            if (visibleAlerts.isEmpty()) {
                item {
                    Text(
                        text = tr("لا توجد تنبيهات نشاط غير معتاد معروضة حالياً."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = g.muted,
                    )
                }
            } else {
                items(visibleAlerts, key = { "alert_${it.id}" }) { alert ->
                    val isSelected = alert.id in selectedAlertIds
                    val toggleSelect = {
                        selectedAlertIds = if (isSelected) selectedAlertIds - alert.id else selectedAlertIds + alert.id
                    }
                    AlaisaiPanel(
                        backgroundColor = if (isSelected) g.accent.copy(alpha = 0.14f) else g.danger.copy(alpha = 0.11f),
                        borderColor = if (isSelected) g.accent else g.danger.copy(alpha = 0.45f),
                        contentPadding = 12.dp,
                        modifier = Modifier.combinedClickable(
                            onClick = { if (selectedAlertIds.isNotEmpty()) toggleSelect() },
                            onLongClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                toggleSelect()
                            },
                        ),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = alert.who,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = g.text,
                                modifier = Modifier.weight(1f),
                            )
                            if (selectedAlertIds.isNotEmpty()) {
                                Text(
                                    text = if (isSelected) "☑" else "☐",
                                    color = if (isSelected) g.accent else g.muted,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            } else {
                                OwnerActionChip(tr("🗑 إخفاء"), g.danger) {
                                    viewModel.dismissAlert(alert.id)
                                }
                            }
                        }
                        Text(
                            text = alert.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = g.muted,
                        )
                    }
                }
            }
            item {
                OwnerActionChip(label = "✕ ${tr("إغلاق")}", tint = g.danger) {
                    showAlertsList = false
                    selectedAlertIds = emptySet()
                }
            }
        }

        // Batch 20: Test Devices Manager (GET/POST /v1/eco/owner/testdev — v2.33.0)
        if (state.hasOwnerKey) {
            item {
                val td = state.testDevStatus
                AlaisaiPanel(
                    backgroundColor = g.panel2,
                    borderColor = g.border,
                    contentPadding = 14.dp,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Devices, contentDescription = null, tint = g.accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = tr("🧪 أجهزة الاختبار (مستثناة من الإحصاءات)"),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                        )
                    }
                    Text(
                        text = "${tr("الموسومة حالياً:")} ${td?.count ?: 0}  ·  ${tr("التلقائية:")} ${td?.auto ?: 0}",
                        style = MaterialTheme.typography.bodySmall,
                        color = g.muted,
                    )
                    AlaisaiFieldInput(
                        value = testDevDid,
                        onValueChange = { testDevDid = it },
                        placeholder = tr("معرّف الجهاز (did — 16..64 حرفاً)"),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OwnerActionChip(tr("وسم كاختبار"), g.warn) {
                            viewModel.markTestDevice(testDevDid, isTest = true)
                            testDevDid = ""
                        }
                        OwnerActionChip(tr("إزالة الوسم"), g.success) {
                            viewModel.markTestDevice(testDevDid, isTest = false)
                            testDevDid = ""
                        }
                        OwnerActionChip(tr("وسم الجلسة الواحدة"), g.accent) {
                            viewModel.markTestDevicesBulk("oneshot")
                        }
                        OwnerActionChip(tr("مسح الوسم التلقائي"), g.danger) {
                            viewModel.markTestDevicesBulk("clear")
                        }
                    }
                }
            }
            }
        } // end SECURITY_AUDIT (alerts + testdev)

        // Batch 8: Eco Config Editor (POST /v1/eco/owner/config)
        if (state.hasOwnerKey) {
            if (selectedTab == OwnerSectionTab.CARDS_FINANCE) {
            item {
                AlaisaiPanel(
                    backgroundColor = g.panel2,
                    borderColor = g.border,
                    contentPadding = 14.dp,
                ) {
                    Text(
                        text = tr("إعدادات الاقتصاد والعمولات"),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tr("عمولة المنصة % (0..90)"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                            AlaisaiFieldInput(value = cfgCommission, onValueChange = { cfgCommission = it }, placeholder = "25")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tr("عمولة الإضافات % (0..90)"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                            AlaisaiFieldInput(value = cfgAddonCommission, onValueChange = { cfgAddonCommission = it }, placeholder = "20")
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tr("أدنى سحب $"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                            AlaisaiFieldInput(value = cfgMinPayout, onValueChange = { cfgMinPayout = it }, placeholder = "5")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tr("حد التحويل $"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                            AlaisaiFieldInput(value = cfgXferMax, onValueChange = { cfgXferMax = it }, placeholder = "100")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tr("اليومي $"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                            AlaisaiFieldInput(value = cfgXferDaily, onValueChange = { cfgXferDaily = it }, placeholder = "200")
                        }
                    }
                    AlaisaiPillButton(
                        text = if (state.financeBusy) tr("جارٍ الحفظ...") else tr("حفظ إعدادات الاقتصاد"),
                        enabled = !state.financeBusy,
                        onClick = {
                            viewModel.updateEcoConfig(
                                rawCommissionPct = cfgCommission,
                                rawAddonCommissionPct = cfgAddonCommission,
                                rawMinPayout = cfgMinPayout,
                                rawXferMax = cfgXferMax,
                                rawXferDaily = cfgXferDaily,
                            )
                        },
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            } // end CARDS_FINANCE (ecoConfig)

            if (selectedTab == OwnerSectionTab.ADS_GEO) {
            // Batch 22: Rewarded Video Ads (upload / url / banner + gift / balance) + Geo Targets binding
            item {
                AlaisaiPanel(
                    backgroundColor = g.panel2,
                    borderColor = g.border,
                    contentPadding = 14.dp,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${tr("🎬 إعلانات الفيديو والمكافآت")} (${state.ecoConfig.rewardedAds.size})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                            modifier = Modifier.weight(1f),
                        )
                        OwnerActionChip(tr("➕ إضافة إعلان / فيديو"), g.accent) {
                            editingRewardedAd = null
                            showRewardedAdDialog = true
                        }
                    }
                    Text(
                        text = tr("اربط كل إعلان بجهة استهداف ومكان فرض معاينة الفيديو ثم اضغط 🚀 حفظ ونشر ليصل للخادم والعملاء."),
                        style = MaterialTheme.typography.labelSmall,
                        color = g.muted,
                    )
                    if (state.ecoConfig.rewardedAds.isEmpty()) {
                        Text(
                            text = tr("لا توجد إعلانات فيديو مضافة بعد."),
                            style = MaterialTheme.typography.bodySmall,
                            color = g.muted,
                        )
                    } else {
                        state.ecoConfig.rewardedAds.forEach { ad ->
                            val binding = RewardedAdHelper.findAdBinding(state.ecoConfig.geo, ad.id)
                            AlaisaiPanel(
                                backgroundColor = g.panel,
                                borderColor = g.border,
                                contentPadding = 10.dp,
                            ) {
                                Text(
                                    text = ad.title,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    color = g.text,
                                )
                                val safeMedia = if (ad.videoName.isNotBlank()) {
                                    "🎥 ${AlaisaiErrorFormatter.isolateLtr(ad.videoName.trim())}"
                                } else {
                                    RewardedAdHelper.mediaSummaryLabel(ad)
                                }
                                Text(
                                    text = listOfNotNull(
                                        ad.sponsor.takeIf { it.isNotBlank() },
                                        safeMedia,
                                        AlaisaiErrorFormatter.isolateLtr("${ad.duration}s"),
                                        RewardedAdHelper.rewardSummaryLabel(ad),
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = g.muted,
                                )
                                if (binding != null) {
                                    Text(
                                        text = "🎯 ${binding.first.name} · ${tr(RewardedAdHelper.gateTypeLabel(binding.second.gateType))}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = g.accent,
                                    )
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    OwnerActionChip(tr("تعديل ونشر"), g.accent) {
                                        editingRewardedAd = ad
                                        showRewardedAdDialog = true
                                    }
                                    OwnerActionChip(tr("حذف"), g.danger) {
                                        confirmPrompt = OwnerConfirmPrompt(
                                            message = "حذف هذا الإعلان؟",
                                            confirmLabel = "حذف",
                                            onConfirm = { viewModel.deleteRewardedAd(ad.id) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Batch #34: Geo Targets & Enforced Video Preview Gates (stored in eco.geo verbatim by worker eco.js:58)
            item {
                AlaisaiPanel(
                    backgroundColor = g.panel2,
                    borderColor = g.border,
                    contentPadding = 14.dp,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${tr("🎯 جهات الاستهداف الجغرافي والرقمي")} (${state.ecoConfig.geo.size})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                            modifier = Modifier.weight(1f),
                        )
                        OwnerActionChip(tr("➕ إضافة جهة"), g.accent) {
                            editingGeoTarget = null
                            showGeoTargetDialog = true
                        }
                    }
                    Text(
                        text = tr("حدّد الدولة أو المحافظة أو الإضافة أو القناة لفرض معاينة فيديو إعلاني عليها."),
                        style = MaterialTheme.typography.labelSmall,
                        color = g.muted,
                    )
                    if (state.ecoConfig.geo.isEmpty()) {
                        Text(
                            text = tr("لا توجد جهات استهداف مضافة بعد."),
                            style = MaterialTheme.typography.bodySmall,
                            color = g.muted,
                        )
                    } else {
                        state.ecoConfig.geo.forEach { target ->
                            val meta = RewardedAdHelper.parseAdTargetMeta(target.note)
                            val linkedAd = meta.adId.takeIf { it.isNotEmpty() }
                                ?.let { id -> state.ecoConfig.rewardedAds.firstOrNull { it.id == id } }
                            AlaisaiPanel(
                                backgroundColor = g.panel,
                                borderColor = g.border,
                                contentPadding = 10.dp,
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = target.name,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                        color = g.text,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = target.type,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = g.accent,
                                    )
                                }
                                if (meta.plainNote.isNotBlank()) {
                                    Text(
                                        text = meta.plainNote,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = g.muted,
                                    )
                                }
                                if (linkedAd != null) {
                                    Text(
                                        text = "🎬 ${linkedAd.title} · ${tr(RewardedAdHelper.gateTypeLabel(meta.gateType))}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = g.success,
                                    )
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    OwnerActionChip(tr("تعديل"), g.accent) {
                                        editingGeoTarget = target
                                        showGeoTargetDialog = true
                                    }
                                    OwnerActionChip(tr("حذف"), g.danger) {
                                        confirmPrompt = OwnerConfirmPrompt(
                                            message = "حذف جهة الاستهداف هذه؟",
                                            confirmLabel = "حذف",
                                            onConfirm = { viewModel.deleteGeoTarget(target.id) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            } // end ADS_GEO

            if (selectedTab == OwnerSectionTab.AGENTS_CHANNEL) {
            // Batch 8: Agents Management (GET/POST /v1/eco/owner/agents + POST /v1/eco/owner/agents/{id})
            item {
                AlaisaiPanel(
                    backgroundColor = g.panel2,
                    borderColor = g.border,
                    contentPadding = 14.dp,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${tr("إدارة الوكلاء")} (${state.ownerAgents.size})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OwnerActionChip(tr("+ إضافة وكيل"), g.accent) { showAddAgentDialog = true }
                            if (state.ownerAgents.isNotEmpty()) {
                                OwnerActionChip(
                                    label = if (showAgentsList) "✕ ${tr("إغلاق")}" else "${tr("عرض")} (${state.ownerAgents.size})",
                                    tint = if (showAgentsList) g.danger else g.muted,
                                ) { showAgentsList = !showAgentsList }
                            }
                        }
                    }
                    if (state.ownerAgents.isEmpty()) {
                        Text(
                            text = tr("لا يوجد وكلاء مسجّلون حالياً."),
                            style = MaterialTheme.typography.bodySmall,
                            color = g.muted,
                        )
                    } else if (showAgentsList) {
                        state.ownerAgents.take(20).forEach { agent ->
                            AlaisaiPanel(
                                backgroundColor = g.panel,
                                borderColor = if (agent.st == "pending") g.warn.copy(alpha = 0.55f) else g.border,
                                contentPadding = 10.dp,
                            ) {
                                Text(
                                    text = "${agent.name}${if (agent.isVerified) " ✅" else ""} · ${agent.st} (#${agent.id})",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    color = g.text,
                                )
                                Text(
                                    text = "${agent.phone}${if (agent.note.isNotBlank()) " · ${agent.note}" else ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = g.muted,
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (agent.st != "active") {
                                        OwnerActionChip(tr("تفعيل"), g.success) { viewModel.actOnOwnerAgent(agent.id, st = "active") }
                                    } else {
                                        OwnerActionChip(tr("إيقاف"), g.warn) { viewModel.actOnOwnerAgent(agent.id, st = "off") }
                                    }
                                    OwnerActionChip(
                                        label = if (agent.isVerified) tr("إلغاء التوثيق") else tr("توثيق"),
                                        tint = g.accent,
                                    ) { viewModel.actOnOwnerAgent(agent.id, vf = !agent.isVerified) }
                                    OwnerActionChip(tr("حذف"), g.danger) { viewModel.actOnOwnerAgent(agent.id, del = true) }
                                }
                            }
                        }
                        OwnerActionChip(label = "✕ ${tr("إغلاق")}", tint = g.danger) { showAgentsList = false }
                    }
                }
            }
            } // end AGENTS_CHANNEL (agents)

            if (selectedTab == OwnerSectionTab.CARDS_FINANCE) {
            // Batch 8: Financial Ledger & Eco Search (GET /v1/eco/owner/ledger + GET /v1/eco/owner/search)
            item {
                AlaisaiPanel(
                    backgroundColor = g.panel2,
                    borderColor = g.border,
                    contentPadding = 14.dp,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${tr("سجل الحركات المالي")} (${state.ownerLedger.size})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OwnerActionChip(tr("بحث مالي"), g.accent) { showEcoSearch = true }
                            OwnerActionChip(if (showEcoLedger) tr("إخفاء") else tr("عرض"), g.muted) { showEcoLedger = !showEcoLedger }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AlaisaiFieldInput(
                            value = ledgerUidInput,
                            onValueChange = { ledgerUidInput = it },
                            placeholder = tr("تصفية برقم المستخدم (UID)"),
                            modifier = Modifier.weight(1f),
                        )
                        OwnerActionChip(tr("تصفية"), g.accent) {
                            viewModel.loadOwnerLedger(ledgerUidInput)
                            showEcoLedger = true
                        }
                    }
                    if (showEcoLedger) {
                        if (state.ownerLedger.isEmpty()) {
                            Text(tr("لا توجد حركات مالية مطابقة."), style = MaterialTheme.typography.bodySmall, color = g.muted)
                        } else {
                            state.ownerLedger.take(25).forEach { entry ->
                                Text(
                                    text = "#${entry.id} · ${entry.kind} · uid:${entry.uid ?: 0} · ${tr("رصيد:")}${entry.bal}$ · ${tr("أرباح:")}${entry.earn}$${if (entry.meta.isNotBlank()) " · ${entry.meta}" else ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = g.text,
                                )
                            }
                        }
                    }
                }
            }
            } // end CARDS_FINANCE (ledger)

            if (selectedTab == OwnerSectionTab.SECURITY_AUDIT) {
            // Batch 8: R2 Storage Toggle & Read-Only Providers Status (GET/POST /v1/admin/storage + GET /v1/admin/providers)
            item {
                AlaisaiPanel(
                    backgroundColor = g.panel2,
                    borderColor = g.border,
                    contentPadding = 14.dp,
                ) {
                    Text(
                        text = tr("التخزين السحابي ومزودو التحقق"),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    state.adminStorage?.let { st ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (st.bound) "حاوية R2 مرتبطة (${st.limitMB.r2.toInt()} MB)" else "حاوية R2 غير مرتبطة (D1 فقط: ${st.limitMB.d1.toInt()} MB)",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = g.text,
                                )
                                Text(
                                    text = if (st.on) tr("مفعّل حالياً") else tr("متوقف"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (st.on) g.success else g.muted,
                                )
                            }
                            Switch(
                                checked = st.on,
                                enabled = st.bound,
                                onCheckedChange = viewModel::toggleR2Storage,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = g.accentInk,
                                    checkedTrackColor = g.accent,
                                    uncheckedTrackColor = g.panel,
                                    uncheckedBorderColor = g.border,
                                ),
                            )
                        }
                    }
                    state.adminProviders?.let { pv ->
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            OwnerActionChip(
                                label = "${tr("البريد:")} ${if (pv.email.ready || pv.envMail) tr("جاهز") else tr("غير مهيأ")}",
                                tint = if (pv.email.ready || pv.envMail) g.success else g.muted,
                            ) {}
                            OwnerActionChip(
                                label = "SMS: ${if (pv.sms.ready) tr("جاهز") else tr("غير مهيأ")}",
                                tint = if (pv.sms.ready) g.success else g.muted,
                            ) {}
                            OwnerActionChip(
                                label = "Google: ${if (pv.google.ready) tr("جاهز") else tr("غير مهيأ")}",
                                tint = if (pv.google.ready) g.success else g.muted,
                            ) {}
                        }
                    }
                }
            }
            } // end SECURITY_AUDIT (storage)

            if (selectedTab == OwnerSectionTab.USERS) {
            // Batch 8: Admin Users Directory (GET /v1/admin/users)
            item {
                AlaisaiPanel(
                    backgroundColor = g.panel2,
                    borderColor = g.border,
                    contentPadding = 14.dp,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${tr("إدارة المستخدمين")} (${state.adminUsers.size})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OwnerActionChip(tr("تحديث"), g.accent) { viewModel.loadAdminUsers() }
                            OwnerActionChip(
                                label = if (showAdminUsers) "✕ ${tr("إغلاق")}" else "${tr("عرض")} (${state.adminUsers.size})",
                                tint = if (showAdminUsers) g.danger else g.muted,
                            ) { showAdminUsers = !showAdminUsers }
                        }
                    }
                    if (state.adminReports.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${tr("منشورات عليها بلاغات")} (${state.adminReports.size})",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = g.warn,
                                )
                                OwnerActionChip(
                                    label = if (showReportsList) "✕ ${tr("إغلاق")}" else "${tr("عرض")} (${state.adminReports.size})",
                                    tint = if (showReportsList) g.danger else g.warn,
                                ) { showReportsList = !showReportsList }
                            }
                            if (showReportsList) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    state.adminReports.forEach { r ->
                                        OwnerActionChip(
                                            label = "#${r.post} (${r.n}) · ${tr("مسح البلاغات")}",
                                            tint = g.warn,
                                        ) { viewModel.clearPostReports(r.post) }
                                    }
                                }
                                OwnerActionChip(label = "✕ ${tr("إغلاق")}", tint = g.danger) { showReportsList = false }
                            }
                        }
                    }
                    if (showAdminUsers) {
                        state.adminUsers.take(30).forEach { u ->
                            AlaisaiPanel(
                                backgroundColor = g.panel,
                                borderColor = if (u.isBanned) g.danger.copy(alpha = 0.5f) else g.border,
                                contentPadding = 10.dp,
                            ) {
                                Text(
                                    text = "${u.name} (#${u.id})${if (u.isBanned) " [${tr("محظور")}]" else ""}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    color = g.text,
                                )
                                Text(u.ident, style = MaterialTheme.typography.labelSmall, color = g.muted)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OwnerActionChip(
                                        label = if (u.isBanned) tr("رفع الحظر") else tr("حظر"),
                                        tint = if (u.isBanned) g.success else g.warn,
                                    ) {
                                        if (u.isBanned) {
                                            viewModel.banUser(u.id, unban = true) { viewModel.loadAdminUsers() }
                                        } else {
                                            confirmPrompt = OwnerConfirmPrompt(
                                                message = "حظر هذا الحساب؟",
                                                confirmLabel = "حظر",
                                                onConfirm = { viewModel.banUser(u.id, unban = false) { viewModel.loadAdminUsers() } },
                                            )
                                        }
                                    }
                                    OwnerActionChip(tr("حذف"), g.danger) {
                                        confirmPrompt = OwnerConfirmPrompt(
                                            message = "حذف هذا الحساب نهائياً مع كل بياناته؟",
                                            confirmLabel = "حذف",
                                            onConfirm = { viewModel.deleteUser(u.id) { viewModel.loadAdminUsers() } },
                                        )
                                    }
                                }
                            }
                        }
                        if (state.adminUsers.isNotEmpty()) {
                            OwnerActionChip(label = "✕ ${tr("إغلاق القائمة")}", tint = g.danger) { showAdminUsers = false }
                        }
                    }
                }
            }
            } // end USERS (adminUsers)

            if (selectedTab == OwnerSectionTab.SECURITY_AUDIT) {
            // Batch 12: Real Server Backups (GET /v1/eco/owner/backups) — collapsed by default + long-press multi-select (auto-pruned to latest 7, no delete API)
            item {
                AlaisaiPanel(
                    backgroundColor = g.panel2,
                    borderColor = g.border,
                    contentPadding = 14.dp,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${tr("النسخ الاحتياطية على الخادم")} (${state.ownerBackups.size})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                            modifier = Modifier.weight(1f),
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OwnerActionChip(tr("تحديث"), g.accent) { viewModel.loadOwnerBackups() }
                            OwnerActionChip(
                                label = if (showBackupsList) "✕ ${tr("إغلاق")}" else "${tr("عرض")} (${state.ownerBackups.size})",
                                tint = if (showBackupsList) g.danger else g.accent,
                            ) {
                                showBackupsList = !showBackupsList
                                if (!showBackupsList) selectedBackupIds = emptySet()
                            }
                        }
                    }
                    if (showBackupsList) {
                        if (state.ownerBackups.isEmpty()) {
                            Text(
                                text = tr("لا توجد نسخ احتياطية مسجّلة على الخادم حالياً."),
                                style = MaterialTheme.typography.bodySmall,
                                color = g.muted,
                            )
                        } else {
                            Text(
                                text = tr("يحتفظ الخادم تلقائياً بآخر 7 نسخ (لا يتوفر حذف يدوي) — اضغط مطوّلاً للنسخ أو المشاركة."),
                                style = MaterialTheme.typography.labelSmall,
                                color = g.muted,
                            )
                            if (selectedBackupIds.isNotEmpty()) {
                                val selectedBackups = state.ownerBackups.filter { it.id in selectedBackupIds }
                                val bkText = selectedBackups.joinToString("\n") { bk ->
                                    val kb = (bk.size / 1024L).coerceAtLeast(1L)
                                    val stamp = if (bk.ts > 0L) {
                                        val millis = if (bk.ts < 10_000_000_000L) bk.ts * 1000L else bk.ts
                                        java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
                                            .format(java.util.Date(millis))
                                    } else {
                                        ""
                                    }
                                    "#${bk.id} · ${bk.kind.ifBlank { "backup" }} · ${kb}KB${if (stamp.isNotBlank()) " · $stamp" else ""}"
                                }
                                OwnerSelectionBar(
                                    selectedCount = selectedBackupIds.size,
                                    totalCount = state.ownerBackups.size,
                                    onSelectAll = { selectedBackupIds = state.ownerBackups.map { it.id }.toSet() },
                                    onClear = { selectedBackupIds = emptySet() },
                                    onCopy = {
                                        clipboard.setText(AnnotatedString(bkText))
                                        viewModel.showNotice("تم نسخ ${selectedBackups.size} عنصر")
                                    },
                                    onShare = {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, bkText)
                                        }
                                        runCatching { context.startActivity(Intent.createChooser(share, "مشاركة بيانات النسخ الاحتياطية")) }
                                    },
                                )
                            }
                            state.ownerBackups.forEach { bk ->
                                val kb = (bk.size / 1024L).coerceAtLeast(1L)
                                val isSelected = bk.id in selectedBackupIds
                                val toggleSelect = {
                                    selectedBackupIds = if (isSelected) selectedBackupIds - bk.id else selectedBackupIds + bk.id
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isSelected) g.accent.copy(alpha = 0.14f) else g.panel)
                                        .border(
                                            BorderStroke(1.dp, if (isSelected) g.accent else g.border),
                                            RoundedCornerShape(10.dp),
                                        )
                                        .combinedClickable(
                                            onClick = { if (selectedBackupIds.isNotEmpty()) toggleSelect() },
                                            onLongClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                toggleSelect()
                                            },
                                        )
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "#${bk.id} · ${bk.kind.ifBlank { tr("نسخة احتياطية") }}",
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = g.text,
                                        )
                                        if (bk.ts > 0L) {
                                            val millis = if (bk.ts < 10_000_000_000L) bk.ts * 1000L else bk.ts
                                            val stamp = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
                                                .format(java.util.Date(millis))
                                            Text(stamp, style = MaterialTheme.typography.labelSmall, color = g.muted)
                                        }
                                    }
                                    if (selectedBackupIds.isNotEmpty()) {
                                        Text(
                                            text = if (isSelected) "☑" else "☐",
                                            color = if (isSelected) g.accent else g.muted,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(end = 8.dp),
                                        )
                                    }
                                    Text(
                                        text = "$kb ${tr("ك.ب")}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = g.accent,
                                    )
                                }
                            }
                        }
                        OwnerActionChip(label = "✕ ${tr("إغلاق")}", tint = g.danger) {
                            showBackupsList = false
                            selectedBackupIds = emptySet()
                        }
                    }
                }
            }
            } // end SECURITY_AUDIT (backups)
        }

        if (selectedTab == OwnerSectionTab.AGENTS_CHANNEL) {
        // Batch #26: Advanced Channel Settings (Addon policies, Plans editor, Public contact, Auto-archive/cleanup 60/240)
        item {
            val draft = state.channelDraft
            AlaisaiPanel(
                backgroundColor = g.panel2,
                borderColor = g.accent.copy(alpha = 0.4f),
                contentPadding = 14.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showChannelAdvanced = !showChannelAdvanced },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (showChannelAdvanced) "▾ ${tr("⚙️ إعدادات القناة المتقدمة")}" else "▸ ${tr("⚙️ إعدادات القناة المتقدمة")}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    Text(
                        text = if (showChannelAdvanced) tr("إخفاء") else tr("عرض"),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.accent,
                    )
                }
                if (showChannelAdvanced) {
                    Text(
                        text = tr("مسودة channel.json محلياً: سياسات الإضافات، المدد والأسعار، قنوات التواصل العامة، ومدد الأرشفة والحذف."),
                        style = MaterialTheme.typography.bodySmall,
                        color = g.muted,
                    )

                    // 1) Addon Policies
                    Text(
                        text = tr("سياسات الإضافات"),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = g.accent,
                    )
                    val policyKeys = remember(draft.addons) {
                        (listOf(ChannelSettingsHelper.ALL_ADDONS_KEY) + draft.addons.keys.filter { it != ChannelSettingsHelper.ALL_ADDONS_KEY }).distinct()
                    }
                    policyKeys.forEach { id ->
                        val pol = draft.addons[id]
                        val label = if (id == ChannelSettingsHelper.ALL_ADDONS_KEY) tr("كل الإضافات (افتراضي)") else id
                        val badge = if (pol == null) tr("بلا سياسة") else tr(ChannelSettingsHelper.policyStateLabel(pol.state))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(g.panel)
                                .border(BorderStroke(1.dp, g.border), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(label, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = g.text)
                                Text(
                                    text = buildString {
                                        append(badge)
                                        if (pol?.account == true) append(" · حساب")
                                        if (pol?.sub == true) append(" · اشتراك")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when (pol?.state) {
                                        "off" -> g.danger
                                        "warn" -> g.warn
                                        "on" -> g.success
                                        else -> g.muted
                                    },
                                )
                            }
                            OwnerActionChip(tr("✏️ ضبط"), g.accent) { editingPolicyId = id }
                            if (pol != null) {
                                OwnerActionChip(tr("🗑"), g.danger) { viewModel.deleteAddonPolicy(id) }
                            }
                        }
                    }
                    AlaisaiPillButton(
                        text = tr("＋ سياسة لإضافة"),
                        onClick = { editingPolicyId = "" },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // 2) Subscription Plans Editor
                    Text(
                        text = tr("خطط الاشتراك (المدد والأسعار)"),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = g.accent,
                    )
                    if (draft.plans.isEmpty()) {
                        Text(tr("لا توجد خطط مضافة بعد."), style = MaterialTheme.typography.bodySmall, color = g.muted)
                    } else {
                        draft.plans.forEach { pl ->
                            Text(
                                text = "• ${ChannelSettingsHelper.formatPlanSummary(pl)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = g.text,
                            )
                        }
                    }
                    AlaisaiPillButton(
                        text = tr("✏️ المدد والأسعار"),
                        onClick = { showPlansDialog = true },
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // 3) Public Contact Channels
                    Text(
                        text = tr("قنوات التواصل العامة"),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = g.accent,
                    )
                    val c = draft.contact
                    Text(
                        text = "${tr("واتساب")}: ${c.whatsapp.ifBlank { "—" }} · ${tr("تيليجرام")}: ${c.telegram.ifBlank { "—" }}\n${tr("البريد")}: ${c.email.ifBlank { "—" }} · ${tr("فيسبوك")}: ${c.facebook.ifBlank { "—" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = g.muted,
                    )
                    AlaisaiPillButton(
                        text = tr("✏️ تعديل قنوات التواصل"),
                        onClick = { showContactDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // 4) Payment Methods & External Publish Channels (control.js:812-819)
                    Text(
                        text = tr("طرق الدفع وقنوات النشر الأخرى"),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = g.accent,
                    )
                    Text(
                        text = "${tr("طرق الدفع")}: ${draft.pay.size} · ${tr("قنوات النشر الأخرى")}: ${draft.channels.size}",
                        style = MaterialTheme.typography.bodySmall,
                        color = g.muted,
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AlaisaiPillButton(
                            text = tr("🏦 طرق الدفع"),
                            onClick = { showPayMethodsDialog = true },
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = tr("🔗 قنوات النشر"),
                            onClick = { showExtChannelsDialog = true },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // 5) Channel Announcements / Items CRUD
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${tr("منشورات القناة")} (${draft.items.size})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.accent,
                        )
                        OwnerActionChip(tr("＋ منشور"), g.accent) { showAddChannelItemDialog = true }
                    }
                    if (draft.items.isNotEmpty()) {
                        draft.items.take(8).forEach { chItem ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(g.panel)
                                    .border(BorderStroke(1.dp, g.border), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${if (chItem.pin) "📌 " else ""}${chItem.title.ifBlank { tr("منشور") }}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                        color = g.text,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = if (chItem.arch) tr("مؤرشف") else "${chItem.kind} · ${chItem.level}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (chItem.arch) g.warn else g.muted,
                                    )
                                }
                                OwnerActionChip("🗑", g.danger) { viewModel.deleteChannelItem(chItem.id) }
                            }
                        }
                    }

                    // 6) Auto-Archive / Cleanup (60 / 240 days) + Live Sync & GitHub Publish
                    Text(
                        text = tr("الأرشفة والتنظيف التلقائي"),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = g.accent,
                    )
                    Text(
                        text = "${tr("الأرشفة بعد")} ${draft.retain.archiveDays} ${tr("يوماً")} · ${tr("الحذف النهائي بعد")} ${draft.retain.deleteDays} ${tr("يوماً")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = g.text,
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr("⚙️ مدد الأرشفة والحذف"),
                            onClick = { showRetainDialog = true },
                        )
                        AlaisaiPillButton(
                            text = tr("🧹 نظّف الآن"),
                            onClick = viewModel::pruneChannelDraftNow,
                        )
                        AlaisaiPillButton(
                            text = if (state.channelSyncBusy) tr("جارٍ التنفيذ...") else tr("⬇️ جلب القناة الحية"),
                            enabled = !state.channelSyncBusy,
                            onClick = viewModel::fetchLiveChannelDraft,
                        )
                        if (onPublishChannelJson != null) {
                            AlaisaiPillButton(
                                text = if (state.channelSyncBusy) tr("جارٍ النشر...") else tr("🚀 نشر إلى GitHub"),
                                enabled = !state.channelSyncBusy,
                                onClick = {
                                    viewModel.setChannelSyncBusy(true)
                                    val json = viewModel.exportChannelDraftJson()
                                    onPublishChannelJson(json) { res ->
                                        viewModel.notifyChannelPublishResult(res)
                                    }
                                },
                                containerColor = g.accent,
                                contentColor = g.accentInk,
                                borderColor = g.accent,
                            )
                        }
                        AlaisaiPillButton(
                            text = tr("📋 نسخ channel.json"),
                            onClick = {
                                val json = viewModel.exportChannelDraftJson()
                                clipboard.setText(AnnotatedString(json))
                            },
                        )
                        AlaisaiPillButton(
                            text = tr("📤 مشاركة"),
                            onClick = {
                                val json = viewModel.exportChannelDraftJson()
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, json)
                                }
                                runCatching { context.startActivity(Intent.createChooser(share, "channel.json")) }
                            },
                        )
                    }
                }
            }
        }
        } // end AGENTS_CHANNEL (channel advanced)
    }

    // Owner Global Search Dialog (1:1 port of src/ownersearch.js -> /v1/admin/search)
    if (showSearch) {
        Dialog(
            onDismissRequest = {
                showSearch = false
                viewModel.clearSearch()
            },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable {
                        showSearch = false
                        viewModel.clearSearch()
                    }
                    .padding(18.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame {
                    Text(
                        text = tr("بحث شامل للمالك"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiFieldInput(
                            value = searchQuery,
                            onValueChange = {
                                searchQuery = it
                                viewModel.runGlobalSearch(it)
                            },
                            placeholder = tr("اسم، بريد، رقم، طلب، بلاغ، منشور..."),
                        )
                        val quickSections = remember(searchQuery, onOpenGitFlash) {
                            OwnerSearchHelper.filterQuickSections(
                                query = searchQuery,
                                includeGitFlash = onOpenGitFlash != null,
                            )
                        }
                        if (quickSections.isNotEmpty()) {
                            Text(
                                text = "⚡ ${tr("أزرار وأقسام")}",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = g.accent,
                            )
                            quickSections.forEach { sec ->
                                AlaisaiPanel(
                                    backgroundColor = g.panel2,
                                    borderColor = g.border,
                                    contentPadding = 10.dp,
                                    modifier = Modifier.clickable {
                                        showSearch = false
                                        viewModel.clearSearch()
                                        when (sec.id) {
                                            OwnerSearchHelper.SEC_GUARD -> {
                                                selectedTabName = OwnerSectionTab.INBOX_GUARD.name
                                                showGuardList = true
                                            }
                                            OwnerSearchHelper.SEC_SUBS -> {
                                                selectedTabName = OwnerSectionTab.INBOX_GUARD.name
                                                showSubRequestsList = true
                                            }
                                            OwnerSearchHelper.SEC_CHANNEL -> {
                                                selectedTabName = OwnerSectionTab.AGENTS_CHANNEL.name
                                                showChannelAdvanced = true
                                            }
                                            OwnerSearchHelper.SEC_USERS -> {
                                                selectedTabName = OwnerSectionTab.USERS.name
                                                showAdminUsers = true
                                                viewModel.loadAdminUsers()
                                            }
                                            OwnerSearchHelper.SEC_REPORTS -> {
                                                selectedTabName = OwnerSectionTab.INBOX_GUARD.name
                                                showReportsList = true
                                            }
                                            OwnerSearchHelper.SEC_INBOX -> {
                                                selectedTabName = OwnerSectionTab.INBOX_GUARD.name
                                                showAllInbox = true
                                            }
                                            OwnerSearchHelper.SEC_ADS -> {
                                                selectedTabName = OwnerSectionTab.ADS_GEO.name
                                                editingRewardedAd = null
                                                showRewardedAdDialog = true
                                            }
                                            OwnerSearchHelper.SEC_CARDS -> {
                                                selectedTabName = OwnerSectionTab.CARDS_FINANCE.name
                                                showCardsList = true
                                            }
                                            OwnerSearchHelper.SEC_PAYOUTS -> {
                                                selectedTabName = OwnerSectionTab.CARDS_FINANCE.name
                                                showPayoutsList = true
                                            }
                                            OwnerSearchHelper.SEC_AGENTS -> {
                                                selectedTabName = OwnerSectionTab.AGENTS_CHANNEL.name
                                                showAgentsList = true
                                            }
                                            OwnerSearchHelper.SEC_ALERTS -> {
                                                selectedTabName = OwnerSectionTab.SECURITY_AUDIT.name
                                                showAlertsList = true
                                            }
                                            OwnerSearchHelper.SEC_BACKUPS -> {
                                                selectedTabName = OwnerSectionTab.SECURITY_AUDIT.name
                                                showBackupsList = true
                                                viewModel.loadOwnerBackups()
                                            }
                                            OwnerSearchHelper.SEC_GITFLASH -> onOpenGitFlash?.invoke()
                                            else -> {}
                                        }
                                    },
                                ) {
                                    Text(
                                        text = "${sec.icon} ${tr(sec.titleAr)}",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = g.text,
                                    )
                                }
                            }
                        }
                        if (state.searchLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), color = g.accent)
                        }
                        state.searchResults?.let { res ->
                            if (res.users.isNotEmpty()) {
                                Text("${tr("الحسابات")} (${res.users.size})", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = g.accent)
                                res.users.forEach { u ->
                                    AlaisaiPanel(backgroundColor = g.panel2, borderColor = g.border, contentPadding = 10.dp) {
                                        Text("${u.name} (#${u.id}) ${if (u.banned != 0) tr("[محظور]") else ""}", fontWeight = FontWeight.Bold, color = g.text)
                                        Text(u.ident, style = MaterialTheme.typography.labelSmall, color = g.muted)
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            OwnerActionChip(
                                                label = if (u.banned != 0) tr("رفع الحظر") else tr("حظر"),
                                                tint = if (u.banned != 0) g.success else g.warn,
                                            ) {
                                                if (u.banned != 0) {
                                                    viewModel.banUser(u.id, unban = true) { viewModel.runGlobalSearch(searchQuery) }
                                                } else {
                                                    confirmPrompt = OwnerConfirmPrompt(
                                                        message = "حظر هذا الحساب؟",
                                                        confirmLabel = "حظر",
                                                        onConfirm = { viewModel.banUser(u.id, unban = false) { viewModel.runGlobalSearch(searchQuery) } },
                                                    )
                                                }
                                            }
                                            OwnerActionChip(tr("حذف"), g.danger) {
                                                confirmPrompt = OwnerConfirmPrompt(
                                                    message = "حذف هذا الحساب نهائياً مع كل بياناته؟",
                                                    confirmLabel = "حذف",
                                                    onConfirm = { viewModel.deleteUser(u.id) { viewModel.runGlobalSearch(searchQuery) } },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (res.subs.isNotEmpty()) {
                                Text("${tr("طلبات الاشتراك")} (${res.subs.size})", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = g.accent)
                                res.subs.forEach { s ->
                                    AlaisaiPanel(backgroundColor = g.panel2, borderColor = g.border, contentPadding = 10.dp) {
                                        Text("#${s.id} ${s.name} · ${s.status}", fontWeight = FontWeight.Bold, color = g.text)
                                        Text("${s.addon} · ${s.plan} · ${s.phone}", style = MaterialTheme.typography.labelSmall, color = g.muted)
                                    }
                                }
                            }
                            if (res.guard.isNotEmpty()) {
                                Text("${tr("رسائل الحارس")} (${res.guard.size})", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = g.accent)
                                res.guard.forEach { gr ->
                                    AlaisaiPanel(backgroundColor = g.panel2, borderColor = g.border, contentPadding = 10.dp) {
                                        Text("#${gr.id} ${gr.kind} (${gr.st})", fontWeight = FontWeight.Bold, color = g.text)
                                        Text(gr.text, style = MaterialTheme.typography.labelSmall, color = g.muted)
                                    }
                                }
                            }
                            if (res.posts.isNotEmpty()) {
                                Text("${tr("المنشورات العامة")} (${res.posts.size})", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = g.accent)
                                res.posts.forEach { p ->
                                    AlaisaiPanel(backgroundColor = g.panel2, borderColor = g.border, contentPadding = 10.dp) {
                                        Text("#${p.id} ${if (p.hidden != 0) tr("[مخفي]") else ""} ${if (p.rep > 0) "${tr("بلاغات:")} ${p.rep}" else ""}", fontWeight = FontWeight.Bold, color = g.text)
                                        Text(p.text, style = MaterialTheme.typography.labelSmall, color = g.muted)
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            OwnerActionChip(if (p.hidden != 0) tr("إظهار") else tr("إخفاء"), g.accent) {
                                                if (p.hidden != 0) {
                                                    viewModel.hidePost(p.id, unhide = true) { viewModel.runGlobalSearch(searchQuery) }
                                                } else {
                                                    confirmPrompt = OwnerConfirmPrompt(
                                                        message = "إخفاء هذا المنشور؟",
                                                        confirmLabel = "إخفاء",
                                                        onConfirm = { viewModel.hidePost(p.id, unhide = false) { viewModel.runGlobalSearch(searchQuery) } },
                                                    )
                                                }
                                            }
                                            OwnerActionChip(tr("حذف"), g.danger) {
                                                confirmPrompt = OwnerConfirmPrompt(
                                                    message = "حذف هذا المنشور نهائياً مع ملفاته وتعليقاته؟",
                                                    confirmLabel = "حذف",
                                                    onConfirm = { viewModel.deletePost(p.id) { viewModel.runGlobalSearch(searchQuery) } },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (res.groups.isNotEmpty()) {
                                Text("${tr("المجموعات")} (${res.groups.size})", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = g.accent)
                                res.groups.forEach { grp ->
                                    Text("• ${grp.name} (#${grp.id})", style = MaterialTheme.typography.bodySmall, color = g.text)
                                }
                            }
                            if (res.users.isEmpty() && res.subs.isEmpty() && res.guard.isEmpty() && res.posts.isEmpty() && res.groups.isEmpty()) {
                                Text(tr("لا توجد نتائج مطابقة."), style = MaterialTheme.typography.bodySmall, color = g.muted)
                            }
                        }
                    }
                    AlaisaiPillButton(
                        text = tr("إغلاق"),
                        onClick = {
                            showSearch = false
                            viewModel.clearSearch()
                        },
                        containerColor = g.panel2,
                        contentColor = g.text,
                        borderColor = g.border,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }

    confirmPrompt?.let { prompt ->
        Dialog(
            onDismissRequest = { confirmPrompt = null },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { confirmPrompt = null }
                    .padding(18.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame {
                    Text(
                        text = tr(prompt.message),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr(prompt.confirmLabel),
                            onClick = {
                                confirmPrompt = null
                                prompt.onConfirm()
                            },
                            containerColor = g.danger,
                            contentColor = Color.White,
                            borderColor = g.danger,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = tr("إلغاء"),
                            onClick = { confirmPrompt = null },
                            containerColor = g.panel2,
                            contentColor = g.text,
                            borderColor = g.border,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }

    // Reject Payout Note Dialog
    rejectPayoutId?.let { targetId ->
        Dialog(
            onDismissRequest = { rejectPayoutId = null },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { rejectPayoutId = null }
                    .padding(18.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame {
                    Text(
                        text = "${tr("رفض طلب السحب")} #$targetId",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    AlaisaiFieldInput(
                        value = rejectNote,
                        onValueChange = { rejectNote = it },
                        placeholder = tr("سبب الرفض (يراه صاحب الطلب)"),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr("إلغاء"),
                            onClick = { rejectPayoutId = null },
                            containerColor = g.panel2,
                            contentColor = g.text,
                            borderColor = g.border,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = tr("رفض وإرجاع المبلغ"),
                            onClick = {
                                viewModel.actOnPayout(targetId, "reject", rejectNote)
                                rejectPayoutId = null
                            },
                            enabled = rejectNote.isNotBlank(),
                            containerColor = g.dangerBtn,
                            contentColor = Color.White,
                            borderColor = g.danger,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }

    // Add Agent Dialog (POST /v1/eco/owner/agents)
    if (showAddAgentDialog) {
        Dialog(
            onDismissRequest = { showAddAgentDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { showAddAgentDialog = false }
                    .padding(18.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame {
                    Text(
                        text = tr("إضافة وكيل معتمد"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    AlaisaiFieldInput(value = agentName, onValueChange = { agentName = it }, placeholder = tr("اسم الوكيل"))
                    AlaisaiFieldInput(value = agentPhone, onValueChange = { agentPhone = it }, placeholder = tr("رقم الهاتف"))
                    AlaisaiFieldInput(value = agentUid, onValueChange = { agentUid = it }, placeholder = tr("رقم الحساب (UID اختياري)"))
                    AlaisaiFieldInput(value = agentNote, onValueChange = { agentNote = it }, placeholder = tr("ملاحظة / مدينة (اختياري)"))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AlaisaiPillButton(
                            text = tr("إلغاء"),
                            onClick = { showAddAgentDialog = false },
                            containerColor = g.panel2,
                            contentColor = g.text,
                            borderColor = g.border,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = tr("حفظ الوكيل"),
                            onClick = {
                                viewModel.upsertOwnerAgent(
                                    name = agentName,
                                    phone = agentPhone,
                                    rawUid = agentUid,
                                    note = agentNote,
                                    status = "active",
                                    onDone = {
                                        agentName = ""
                                        agentPhone = ""
                                        agentUid = ""
                                        agentNote = ""
                                        showAddAgentDialog = false
                                    },
                                )
                            },
                            enabled = agentName.isNotBlank() && agentPhone.isNotBlank(),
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

    // Eco Financial Search Dialog (GET /v1/eco/owner/search)
    if (showEcoSearch) {
        Dialog(
            onDismissRequest = {
                showEcoSearch = false
                viewModel.clearEcoSearch()
            },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable {
                        showEcoSearch = false
                        viewModel.clearEcoSearch()
                    }
                    .padding(18.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame {
                    Text(
                        text = tr("بحث مالي شامل"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiFieldInput(
                            value = ecoSearchQuery,
                            onValueChange = {
                                ecoSearchQuery = it
                                viewModel.searchOwnerEco(it)
                            },
                            placeholder = tr("معرّف، اسم، مرجع كرت، رقم سحب..."),
                        )
                        if (state.ecoSearchLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), color = g.accent)
                        }
                        state.ecoSearchResults?.let { res ->
                            if (res.users.isNotEmpty()) {
                                Text("${tr("محافظ")} (${res.users.size})", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = g.accent)
                                res.users.forEach { u ->
                                    Text("• #${u.id} ${u.name} · ${tr("رصيد")} ${u.bal}$ · ${tr("أرباح:")} ${u.earn}$", style = MaterialTheme.typography.labelSmall, color = g.text)
                                }
                            }
                            if (res.cards.isNotEmpty()) {
                                Text("${tr("كروت")} (${res.cards.size})", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = g.accent)
                                res.cards.forEach { c ->
                                    Text("• ${c.ref} (${c.pkgname}) ${c.price}$ ${if (c.isRevoked) tr("[ملغى]") else if (c.isUsed) tr("[مستخدم]") else tr("[متاح]")}", style = MaterialTheme.typography.labelSmall, color = g.text)
                                }
                            }
                            if (res.payouts.isNotEmpty()) {
                                Text("${tr("سحوبات")} (${res.payouts.size})", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = g.accent)
                                res.payouts.forEach { p ->
                                    Text("• #${p.id} ${p.amt}$ · ${p.method} · ${p.st}", style = MaterialTheme.typography.labelSmall, color = g.text)
                                }
                            }
                            if (res.ledger.isNotEmpty()) {
                                Text("${tr("حركات")} (${res.ledger.size})", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = g.accent)
                                res.ledger.forEach { l ->
                                    Text("• #${l.id} ${l.kind} · uid:${l.uid ?: 0} · ${l.bal}$", style = MaterialTheme.typography.labelSmall, color = g.text)
                                }
                            }
                            if (res.users.isEmpty() && res.cards.isEmpty() && res.payouts.isEmpty() && res.ledger.isEmpty()) {
                                Text(tr("لا توجد نتائج مالية مطابقة."), style = MaterialTheme.typography.bodySmall, color = g.muted)
                            }
                        }
                    }
                    AlaisaiPillButton(
                        text = tr("إغلاق"),
                        onClick = {
                            showEcoSearch = false
                            viewModel.clearEcoSearch()
                        },
                        containerColor = g.panel2,
                        contentColor = g.text,
                        borderColor = g.border,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }

    if (showRewardedAdDialog) {
        RewardedAdEditorDialog(
            initial = editingRewardedAd,
            availableGifts = state.ecoConfig.gifts,
            geoTargets = state.ecoConfig.geo,
            busy = state.financeBusy,
            onUploadVideo = { uri, name, mime, onProgress, onResult ->
                viewModel.uploadRewardedAdVideo(
                    uri = uri,
                    fileName = name,
                    mimeType = mime,
                    onProgress = onProgress,
                    onResult = onResult,
                )
            },
            onDismiss = {
                showRewardedAdDialog = false
                editingRewardedAd = null
            },
            onSave = { draft, targetId, gateType ->
                viewModel.saveRewardedAd(
                    ad = draft,
                    targetId = targetId,
                    gateType = gateType,
                ) {
                    showRewardedAdDialog = false
                    editingRewardedAd = null
                }
            },
        )
    }

    if (showGeoTargetDialog) {
        GeoTargetEditorDialog(
            initial = editingGeoTarget,
            busy = state.financeBusy,
            onDismiss = {
                showGeoTargetDialog = false
                editingGeoTarget = null
            },
            onSave = { target ->
                viewModel.saveGeoTarget(target) {
                    showGeoTargetDialog = false
                    editingGeoTarget = null
                }
            },
        )
    }

    if (showPrintPreview && state.freshCards.isNotEmpty()) {
        val cols = previewCols.coerceIn(1, 4)
        val rows = state.freshCards.chunked(cols)
        val pagesCount = ((state.freshCards.size + 23) / 24).coerceAtLeast(1)
        Dialog(
            onDismissRequest = { showPrintPreview = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { showPrintPreview = false }
                    .padding(14.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = false) {},
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = tr("معاينة الطباعة (A4)"),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                            modifier = Modifier.weight(1f),
                        )
                        OwnerActionChip(tr("✕ إغلاق"), g.muted) { showPrintPreview = false }
                    }
                    Text(
                        text = "${state.freshCards.size} ${tr("كرت")} · $pagesCount ${tr("صفحة")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = g.muted,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${tr("الرصات")}:",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                        )
                        (1..4).forEach { colOption ->
                            OwnerFilterPill(
                                label = colOption.toString(),
                                selected = cols == colOption,
                                onClick = { previewCols = colOption },
                            )
                        }
                    }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(rows.size) { rowIdx ->
                            val rowCards = rows[rowIdx]
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                rowCards.forEach { card ->
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(g.panel)
                                            .border(BorderStroke(1.dp, g.border), RoundedCornerShape(8.dp))
                                            .padding(6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = card.pkgName.ifBlank { tr("كرت") },
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = g.accent,
                                            maxLines = 1,
                                        )
                                        Text(
                                            text = card.pin,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = g.text,
                                            maxLines = 1,
                                        )
                                        Text(
                                            text = "${card.price}$ · ${card.ref}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = g.muted,
                                            maxLines = 1,
                                        )
                                    }
                                }
                                repeat(cols - rowCards.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr("طباعة A4"),
                            onClick = {
                                A4CardPdfPrinter.printBatch(context, state.freshCards)
                            },
                            containerColor = g.success,
                            contentColor = g.accentInk,
                            borderColor = g.success,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = tr("إغلاق"),
                            onClick = { showPrintPreview = false },
                        )
                    }
                }
            }
        }
    }

    editingPolicyId?.let { targetId ->
        AddonPolicyEditorDialog(
            initialId = targetId,
            initialPolicy = state.channelDraft.addons[targetId],
            onDismiss = { editingPolicyId = null },
            onSave = { id, st, msg, reqAcc, reqSub ->
                viewModel.saveAddonPolicy(id, st, msg, reqAcc, reqSub)
                editingPolicyId = null
            },
        )
    }

    if (showPlansDialog) {
        ChannelPlansEditorDialog(
            initialPlans = state.channelDraft.plans,
            onDismiss = { showPlansDialog = false },
            onSave = { updated ->
                viewModel.saveChannelPlans(updated)
                showPlansDialog = false
            },
        )
    }

    if (showContactDialog) {
        ChannelContactEditorDialog(
            initial = state.channelDraft.contact,
            onDismiss = { showContactDialog = false },
            onSave = { updated ->
                viewModel.saveChannelContact(updated)
                showContactDialog = false
            },
        )
    }

    if (showRetainDialog) {
        ChannelRetainEditorDialog(
            archiveDaysInitial = state.channelDraft.retain.archiveDays,
            deleteDaysInitial = state.channelDraft.retain.deleteDays,
            onDismiss = { showRetainDialog = false },
            onSave = { archDays, delDays ->
                if (viewModel.saveChannelRetain(archDays, delDays)) {
                    showRetainDialog = false
                }
            },
        )
    }

    if (showPayMethodsDialog) {
        ChannelLinesEditorDialog(
            title = tr("طرق الدفع"),
            hint = tr("سطر لكل طريقة بالشكل: الاسم|رقم الحساب أو التفاصيل (حتى 10 طرق)"),
            initialText = ChannelSettingsHelper.formatPayMethodsText(state.channelDraft.pay),
            placeholder = tr("بنك الكريمي|رقم الحساب 123456"),
            onDismiss = { showPayMethodsDialog = false },
            onSave = { raw ->
                viewModel.saveChannelPayMethodsText(raw)
                showPayMethodsDialog = false
            },
        )
    }

    if (showExtChannelsDialog) {
        ChannelLinesEditorDialog(
            title = tr("قنوات النشر الأخرى"),
            hint = tr("سطر لكل قناة بالشكل: الاسم|رابط https:// (حتى 6 قنوات)"),
            initialText = ChannelSettingsHelper.formatExternalChannelsText(state.channelDraft.channels),
            placeholder = tr("واتساب|https://whatsapp.com/channel/..."),
            onDismiss = { showExtChannelsDialog = false },
            onSave = { raw ->
                viewModel.saveChannelExternalChannelsText(raw)
                showExtChannelsDialog = false
            },
        )
    }

    if (showAddChannelItemDialog) {
        AddChannelItemDialog(
            onDismiss = { showAddChannelItemDialog = false },
            onAdd = { kind, level, title, body, link, aud, pin ->
                if (viewModel.addChannelItem(kind, level, title, body, link, aud, pin)) {
                    showAddChannelItemDialog = false
                }
            },
        )
    }
}

@Composable
private fun OwnerFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    Text(
        text = label,
        color = if (selected) g.accentInk else g.text,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) g.accent else g.panel2)
            .border(BorderStroke(1.dp, if (selected) g.accent else g.border), RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

@Composable
private fun OwnerActionChip(
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        color = tint,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(tint.copy(alpha = 0.12f))
            .border(BorderStroke(1.dp, tint.copy(alpha = 0.4f)), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
    )
}

@Composable
private fun StatKpiCard(
    title: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val g = LocalAlaisaiGlass.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(g.panel2)
            .border(BorderStroke(1.dp, accent.copy(alpha = 0.4f)), RoundedCornerShape(16.dp))
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(6.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = accent,
        )
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = g.muted,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OwnerSelectionBar(
    selectedCount: Int,
    totalCount: Int,
    onSelectAll: () -> Unit,
    onClear: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    primaryActionLabel: String? = null,
    primaryActionTint: Color = Color.Unspecified,
    onPrimaryAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    secondaryActionTint: Color = Color.Unspecified,
    onSecondaryAction: (() -> Unit)? = null,
) {
    val g = LocalAlaisaiGlass.current
    AlaisaiPanel(
        backgroundColor = g.accent.copy(alpha = 0.12f),
        borderColor = g.accent.copy(alpha = 0.55f),
        contentPadding = 10.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${tr("محدد:")} $selectedCount / $totalCount",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = g.accent,
            )
            OwnerActionChip(tr("إلغاء"), g.muted, onClick = onClear)
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (selectedCount < totalCount) {
                OwnerActionChip(tr("تحديد الكل"), g.accent, onClick = onSelectAll)
            }
            OwnerActionChip(tr("📋 نسخ"), g.accent, onClick = onCopy)
            OwnerActionChip(tr("📤 مشاركة"), g.accent, onClick = onShare)
            if (secondaryActionLabel != null && onSecondaryAction != null) {
                OwnerActionChip(
                    secondaryActionLabel,
                    if (secondaryActionTint == Color.Unspecified) g.accent else secondaryActionTint,
                    onClick = onSecondaryAction,
                )
            }
            if (primaryActionLabel != null && onPrimaryAction != null) {
                OwnerActionChip(
                    primaryActionLabel,
                    if (primaryActionTint == Color.Unspecified) g.danger else primaryActionTint,
                    onClick = onPrimaryAction,
                )
            }
        }
    }
}

@Composable
private fun <T> OwnerDropdownField(
    label: String,
    selectedText: String,
    options: List<Pair<T, String>>,
    enabled: Boolean = true,
    onSelect: (T) -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    var expanded by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (label.isNotBlank()) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = g.muted)
        }
        Box(modifier = Modifier.fillMaxWidth()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = g.glass,
                border = BorderStroke(1.dp, if (expanded) g.accent else g.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = enabled) { expanded = true },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = selectedText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (enabled) g.text else g.muted,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = if (expanded) g.accent else g.muted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier
                    .background(g.panel2)
                    .heightIn(max = 280.dp),
            ) {
                options.forEach { (value, text) ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (text == selectedText) g.accent else g.text,
                                fontWeight = if (text == selectedText) FontWeight.Bold else FontWeight.Normal,
                            )
                        },
                        onClick = {
                            expanded = false
                            onSelect(value)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun RewardedAdEditorDialog(
    initial: EcoRewardedAdDto?,
    availableGifts: List<EcoGiftDto>,
    geoTargets: List<EcoGeoTargetDto>,
    busy: Boolean,
    onUploadVideo: (
        uri: Uri,
        fileName: String,
        mimeType: String,
        onProgress: (Int) -> Unit,
        onResult: (Result<String>) -> Unit,
    ) -> Unit,
    onDismiss: () -> Unit,
    onSave: (EcoRewardedAdDto, targetId: String, gateType: String) -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    val context = LocalContext.current
    val initialBinding = remember(initial?.id, geoTargets) {
        initial?.id?.let { RewardedAdHelper.findAdBinding(geoTargets, it) }
    }
    var title by remember(initial?.id) { mutableStateOf(initial?.title.orEmpty()) }
    var sponsor by remember(initial?.id) { mutableStateOf(initial?.sponsor.orEmpty()) }
    var selectedTargetId by remember(initial?.id) { mutableStateOf(initialBinding?.first?.id.orEmpty()) }
    var selectedGateType by remember(initial?.id) { mutableStateOf(initialBinding?.second?.gateType ?: "optional") }
    var mediaMode by remember(initial?.id) {
        mutableStateOf(
            if (initial == null) "upload"
            else RewardedAdHelper.normalizeMediaMode(initial.mediaMode),
        )
    }
    var videoUrl by remember(initial?.id) { mutableStateOf(initial?.videoUrl.orEmpty()) }
    var videoName by remember(initial?.id) { mutableStateOf(initial?.videoName.orEmpty()) }
    var pickedVideoUri by remember(initial?.id) { mutableStateOf<Uri?>(null) }
    var pickedVideoMime by remember(initial?.id) { mutableStateOf("video/mp4") }
    var pickedVideoSizeText by remember(initial?.id) { mutableStateOf("") }
    var ownsVideoRights by remember(initial?.id) { mutableStateOf(false) }
    var uploadingVideo by remember(initial?.id) { mutableStateOf(false) }
    var uploadProgress by remember(initial?.id) { mutableIntStateOf(0) }
    var uploadError by remember(initial?.id) { mutableStateOf<String?>(null) }
    var uploadDoneUrl by remember(initial?.id) { mutableStateOf(initial?.videoUrl.orEmpty().takeIf { RewardedAdHelper.isValidVideoUrl(it) }.orEmpty()) }
    var durationText by remember(initial?.id) {
        mutableStateOf((initial?.duration ?: RewardedAdHelper.DEFAULT_DURATION_SEC).toString())
    }
    var rewardType by remember(initial?.id) {
        mutableStateOf(RewardedAdHelper.normalizeRewardType(initial?.rewardType.orEmpty()))
    }
    var giftId by remember(initial?.id, availableGifts) {
        mutableStateOf(
            initial?.giftId?.takeIf { it.isNotBlank() }
                ?: availableGifts.firstOrNull()?.id.orEmpty(),
        )
    }
    var amountText by remember(initial?.id) {
        mutableStateOf(if ((initial?.amount ?: 0.0) > 0.0) initial?.amount.toString() else "0.25")
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri: Uri? ->
        if (uri != null) {
            var resolvedSize = -1L
            val resolvedName = runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            resolvedSize = cursor.getLong(sizeIdx)
                        }
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) cursor.getString(nameIdx) else null
                    } else null
                }
            }.getOrNull().orEmpty().ifBlank { uri.lastPathSegment.orEmpty().ifBlank { "video.mp4" } }
            val resolvedMime = context.contentResolver.getType(uri)?.trim()?.lowercase().orEmpty()
                .ifBlank { "video/mp4" }
            pickedVideoUri = uri
            pickedVideoMime = resolvedMime
            pickedVideoSizeText = if (resolvedSize > 0L) {
                "%.1f MB".format(java.util.Locale.US, resolvedSize / (1024.0 * 1024.0))
            } else ""
            videoName = resolvedName.take(RewardedAdHelper.MAX_VIDEO_NAME_LEN)
            mediaMode = "upload"
            uploadError = null
            uploadDoneUrl = ""
            videoUrl = ""
        }
    }

    val mediaModeOptions = listOf(
        "upload" to tr("🎥 رفع فيديو من الجهاز"),
        "url" to tr("🔗 رابط فيديو"),
        "banner" to tr("🖼️ بطاقة إعلان"),
    )
    val rewardTypeOptions = listOf(
        "gift" to tr("هدية مجانية"),
        "balance" to tr("رصيد للمحفظة"),
    )
    val giftOptions = remember(availableGifts) {
        availableGifts.map { gift ->
            val priceStr = "%.2f".format(java.util.Locale.US, gift.price)
            val display = listOfNotNull(
                gift.icon.takeIf { it.isNotBlank() },
                gift.name.ifBlank { gift.id },
                "(${priceStr}$)",
            ).joinToString(" ")
            gift.id to display
        }
    }
    val selectedGiftLabel = giftOptions.firstOrNull { it.first == giftId }?.second
        ?: tr("اختر هدية من المتجر")

    val requiresVideoUrl = mediaMode == "url" || mediaMode == "upload"
    val urlInvalid = requiresVideoUrl && videoUrl.isNotBlank() && !RewardedAdHelper.isValidVideoUrl(videoUrl)
    val videoUrlMissing = requiresVideoUrl && videoUrl.isBlank()
    val giftMissing = rewardType == "gift" && giftId.isBlank()
    val amountInvalid = rewardType == "balance" && (amountText.trim().toDoubleOrNull() ?: 0.0) < RewardedAdHelper.MIN_AMOUNT
    val isBusy = busy || uploadingVideo

    fun buildRewardLabel(): String = if (rewardType == "gift") {
        val gItem = availableGifts.firstOrNull { it.id == giftId }
        if (gItem != null) {
            val priceStr = "%.2f".format(java.util.Locale.US, gItem.price)
            "هدية ${gItem.icon} ${gItem.name} (${priceStr}$)".trim()
        } else {
            "هدية مجانية"
        }
    } else {
        val amt = (amountText.trim().toDoubleOrNull() ?: 0.0).coerceAtLeast(RewardedAdHelper.MIN_AMOUNT)
        val pts = Math.round(amt * 100.0)
        "رصيد ${"%.2f".format(java.util.Locale.US, amt)}$ ($pts نقطة)"
    }

    val noTargetText = tr("بدون تحديد")
    val targetOptions = remember(geoTargets, noTargetText) {
        listOf("" to noTargetText) + geoTargets.map { t -> t.id to "${t.name} (${t.type})" }
    }
    val selectedTargetLabel = targetOptions.firstOrNull { it.first == selectedTargetId }?.second ?: noTargetText
    val gateOptions = RewardedAdHelper.GATE_TYPES.map { (k, lbl) -> k to tr(lbl) }
    val selectedGateLabel = gateOptions.firstOrNull { it.first == selectedGateType }?.second ?: tr("اختياري (مكافأة فقط)")

    Dialog(
        onDismissRequest = { if (!uploadingVideo) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(g.dialogScrim)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .clickable(enabled = !uploadingVideo, onClick = onDismiss)
                .padding(horizontal = 14.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                // Pinned Header
                Text(
                    text = if (initial == null) tr("➕ إضافة إعلان / فيديو") else tr("✏️ تعديل إعلان / فيديو"),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = g.text,
                )

                // Scrollable Form Body (keeps footer buttons permanently above Android navigation bar)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(tr("العنوان:"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                        AlaisaiFieldInput(value = title, onValueChange = { title = it }, placeholder = tr("عنوان الإعلان"))
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(tr("المعلن:"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                        AlaisaiFieldInput(value = sponsor, onValueChange = { sponsor = it }, placeholder = tr("اسم الراعي (اختياري)"))
                    }

                    OwnerDropdownField(
                        label = tr("نوع المحتوى:"),
                        selectedText = mediaModeOptions.firstOrNull { it.first == mediaMode }?.second ?: tr("🖼️ بطاقة إعلان"),
                        options = mediaModeOptions,
                        enabled = !isBusy,
                        onSelect = { next ->
                            mediaMode = next
                            uploadError = null
                        },
                    )

                    when (mediaMode) {
                        "upload" -> {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(tr("ملف الفيديو:"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = g.glass,
                                    border = BorderStroke(1.dp, g.border),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        AlaisaiPillButton(
                                            text = tr("اختيار ملفّ"),
                                            enabled = !isBusy,
                                            onClick = { videoPicker.launch("video/*") },
                                            containerColor = g.panel2,
                                            contentColor = g.text,
                                            borderColor = g.border,
                                        )
                                        Text(
                                            text = if (videoName.isNotBlank()) {
                                                listOf(
                                                    "✅ $videoName",
                                                    pickedVideoSizeText.takeIf { it.isNotBlank() }?.let { "($it)" }.orEmpty(),
                                                ).filter { it.isNotBlank() }.joinToString(" ")
                                            } else {
                                                tr("لم يتم اختيار أي ملفّ")
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (videoName.isNotBlank()) g.success else g.muted,
                                            maxLines = 2,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }

                                if (pickedVideoUri != null && uploadDoneUrl.isBlank()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(enabled = !isBusy) { ownsVideoRights = !ownsVideoRights },
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Checkbox(
                                            checked = ownsVideoRights,
                                            onCheckedChange = { if (!isBusy) ownsVideoRights = it },
                                            colors = CheckboxDefaults.colors(
                                                checkedColor = g.accent,
                                                checkmarkColor = g.accentInk,
                                            ),
                                        )
                                        Text(
                                            text = tr("أقرّ بأنني أملك حقوق استخدام هذا الفيديو"),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = g.text,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    AlaisaiPillButton(
                                        text = if (uploadingVideo) "${tr("جارٍ رفع الفيديو...")} ${uploadProgress}%" else tr("⬆️ رفع الفيديو إلى الخادم"),
                                        enabled = !isBusy && ownsVideoRights,
                                        onClick = {
                                            val targetUri = pickedVideoUri ?: return@AlaisaiPillButton
                                            uploadingVideo = true
                                            uploadProgress = 0
                                            uploadError = null
                                            onUploadVideo(
                                                targetUri,
                                                videoName,
                                                pickedVideoMime,
                                                { pct -> uploadProgress = pct },
                                                { res ->
                                                    uploadingVideo = false
                                                    res.onSuccess { uploadedUrl ->
                                                        uploadDoneUrl = uploadedUrl
                                                        videoUrl = uploadedUrl
                                                    }.onFailure { err ->
                                                        uploadError = err.message ?: "تعذّر رفع الفيديو إلى الخادم."
                                                    }
                                                },
                                            )
                                        },
                                        containerColor = g.panel2,
                                        contentColor = g.accent,
                                        borderColor = g.accent.copy(alpha = 0.6f),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }

                                uploadError?.let { err ->
                                    Text(text = err, style = MaterialTheme.typography.labelSmall, color = g.danger)
                                }
                                if (uploadDoneUrl.isNotBlank()) {
                                    Text(
                                        text = tr("✅ تم تجهيز رابط البث بنجاح"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = g.success,
                                    )
                                }

                                Text(tr("رابط الفيديو (https://):"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                                AlaisaiFieldInput(
                                    value = videoUrl,
                                    onValueChange = { videoUrl = it; uploadDoneUrl = it.trim().takeIf { u -> RewardedAdHelper.isValidVideoUrl(u) }.orEmpty() },
                                    placeholder = "https://...",
                                )
                                if (videoUrlMissing && pickedVideoUri == null) {
                                    Text(
                                        text = tr("ارفع الفيديو إلى الخادم (يتطلب R2 وتسجيل الدخول) أو الصق رابط HTTPS مباشر."),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = g.warn,
                                    )
                                } else if (urlInvalid) {
                                    Text(
                                        text = tr("يجب أن يبدأ رابط الفيديو بـ https://"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = g.danger,
                                    )
                                }
                            }
                        }
                        "url" -> {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(tr("رابط الفيديو (https://):"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                                AlaisaiFieldInput(
                                    value = videoUrl,
                                    onValueChange = { videoUrl = it },
                                    placeholder = "https://example.com/ad.mp4",
                                )
                                if (videoUrlMissing) {
                                    Text(
                                        text = tr("أضف رابط فيديو HTTPS قابل للتشغيل أو اختر بطاقة إعلان."),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = g.warn,
                                    )
                                } else if (urlInvalid) {
                                    Text(
                                        text = tr("يجب أن يبدأ رابط الفيديو بـ https://"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = g.danger,
                                    )
                                }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(tr("المدة (بالثواني 3 - 120):"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                        AlaisaiFieldInput(
                            value = durationText,
                            onValueChange = { durationText = it.filter(Char::isDigit).take(3) },
                            placeholder = "5",
                        )
                    }

                    OwnerDropdownField(
                        label = tr("نوع المكافأة:"),
                        selectedText = rewardTypeOptions.firstOrNull { it.first == rewardType }?.second ?: tr("هدية مجانية"),
                        options = rewardTypeOptions,
                        enabled = !isBusy,
                        onSelect = { rewardType = it },
                    )

                    if (rewardType == "gift") {
                        if (giftOptions.isNotEmpty()) {
                            OwnerDropdownField(
                                label = tr("الهدية:"),
                                selectedText = selectedGiftLabel,
                                options = giftOptions,
                                enabled = !isBusy,
                                onSelect = { giftId = it },
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(tr("معرّف الهدية:"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                                AlaisaiFieldInput(
                                    value = giftId,
                                    onValueChange = { giftId = it },
                                    placeholder = "g-1",
                                )
                                Text(
                                    text = tr("اختر هدية من المتجر أو أدخل معرّفها حتى لا تفشل المكافأة على الخادم."),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = g.warn,
                                )
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(tr("قيمة الرصيد ($):"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                            AlaisaiFieldInput(
                                value = amountText,
                                onValueChange = { amountText = it },
                                placeholder = "0.25",
                            )
                        }
                    }
                    OwnerDropdownField(
                        label = tr("الجهة المستهدفة:"),
                        selectedText = selectedTargetLabel,
                        options = targetOptions,
                        enabled = !isBusy,
                        onSelect = { selectedTargetId = it },
                    )

                    OwnerDropdownField(
                        label = tr("مكان فرض معاينة الفيديو:"),
                        selectedText = selectedGateLabel,
                        options = gateOptions,
                        enabled = !isBusy,
                        onSelect = { selectedGateType = it },
                    )

                    val readyToPublish = !isBusy && title.isNotBlank() && !urlInvalid && !videoUrlMissing && !giftMissing && !amountInvalid
                    if (readyToPublish) {
                        Text(
                            text = tr("✅ جاهز للنشر إلى الخادم والعملاء"),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.success,
                        )
                    }
                }

                // Pinned Footer (always visible above Android phone navigation buttons)
                HorizontalDivider(color = g.border)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    AlaisaiPillButton(
                        text = if (busy) tr("جارٍ النشر...") else tr("🚀 حفظ ونشر"),
                        enabled = !isBusy && title.isNotBlank() && !urlInvalid && !videoUrlMissing && !giftMissing && !amountInvalid,
                        onClick = {
                            val dur = RewardedAdHelper.normalizeDurationSeconds(
                                durationText.toIntOrNull() ?: RewardedAdHelper.DEFAULT_DURATION_SEC,
                            )
                            val amt = amountText.trim().toDoubleOrNull() ?: 0.0
                            onSave(
                                EcoRewardedAdDto(
                                    id = initial?.id ?: RewardedAdHelper.generateAdId(),
                                    title = title.trim(),
                                    sponsor = sponsor.trim(),
                                    mediaMode = mediaMode,
                                    videoUrl = videoUrl.trim(),
                                    videoName = videoName.trim(),
                                    duration = dur,
                                    rewardType = rewardType,
                                    giftId = giftId.trim(),
                                    amount = amt,
                                    rewardLabel = buildRewardLabel(),
                                ),
                                selectedTargetId,
                                selectedGateType,
                            )
                        },
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(
                        text = tr("إلغاء"),
                        enabled = !uploadingVideo,
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun GeoTargetEditorDialog(
    initial: EcoGeoTargetDto?,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (EcoGeoTargetDto) -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    val initialMeta = remember(initial?.id, initial?.note) {
        RewardedAdHelper.parseAdTargetMeta(initial?.note.orEmpty())
    }
    var name by remember(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var targetType by remember(initial?.id) {
        mutableStateOf(initial?.type?.takeIf { it.isNotBlank() } ?: RewardedAdHelper.TARGET_TYPES.first())
    }
    var plainNote by remember(initial?.id) { mutableStateOf(initialMeta.plainNote) }
    val typeOptions = RewardedAdHelper.TARGET_TYPES.map { t -> t to tr(t) }
    val selectedTypeLabel = typeOptions.firstOrNull { it.first == targetType }?.second ?: targetType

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
                .padding(horizontal = 14.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                Text(
                    text = if (initial == null) tr("➕ إضافة جهة استهداف") else tr("✏️ تعديل جهة استهداف"),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = g.text,
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(tr("الجهة / المنطقة / المنصة / الإضافة"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                        AlaisaiFieldInput(
                            value = name,
                            onValueChange = { name = it },
                            placeholder = tr("مثال: كل المستخدمين / محافظة / قناة"),
                        )
                    }
                    OwnerDropdownField(
                        label = tr("التصنيف"),
                        selectedText = selectedTypeLabel,
                        options = typeOptions,
                        enabled = !busy,
                        onSelect = { targetType = it },
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(tr("ملاحظات"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                        AlaisaiFieldInput(
                            value = plainNote,
                            onValueChange = { plainNote = it },
                            placeholder = tr("ملاحظة اختيارية"),
                        )
                    }
                }
                HorizontalDivider(color = g.border)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    AlaisaiPillButton(
                        text = if (busy) tr("جارٍ الحفظ...") else tr("💾 حفظ"),
                        enabled = !busy && name.isNotBlank(),
                        onClick = {
                            val mergedNote = if (initialMeta.adId.isNotEmpty()) {
                                RewardedAdHelper.encodeAdTargetMeta(plainNote, initialMeta.adId, initialMeta.gateType)
                            } else {
                                plainNote.trim()
                            }
                            onSave(
                                EcoGeoTargetDto(
                                    id = initial?.id ?: RewardedAdHelper.generateGeoId(),
                                    name = name.trim(),
                                    type = targetType,
                                    note = mergedNote,
                                ),
                            )
                        },
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(
                        text = tr("إلغاء"),
                        enabled = !busy,
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddonPolicyEditorDialog(
    initialId: String,
    initialPolicy: ChannelAddonPolicyDto?,
    onDismiss: () -> Unit,
    onSave: (id: String, state: String, msg: String, account: Boolean, sub: Boolean) -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    var addonId by remember(initialId) { mutableStateOf(initialId) }
    var policyState by remember(initialId) { mutableStateOf(initialPolicy?.state ?: "on") }
    var msg by remember(initialId) { mutableStateOf(initialPolicy?.msg.orEmpty()) }
    var reqAccount by remember(initialId) { mutableStateOf(initialPolicy?.account ?: false) }
    var reqSub by remember(initialId) { mutableStateOf(initialPolicy?.sub ?: false) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(g.dialogScrim)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .clickable(onClick = onDismiss)
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                Text(tr("سياسة الإضافة"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
                AlaisaiFieldInput(
                    value = addonId,
                    onValueChange = { addonId = it },
                    placeholder = tr("معرّف الإضافة أو * للجميع"),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OwnerFilterPill(tr("متاحة"), policyState == "on") { policyState = "on" }
                    OwnerFilterPill(tr("تنبيه"), policyState == "warn") { policyState = "warn" }
                    OwnerFilterPill(tr("موقوفة"), policyState == "off") { policyState = "off" }
                }
                AlaisaiFieldInput(
                    value = msg,
                    onValueChange = { msg = it },
                    placeholder = tr("الرسالة للمستخدم (اختياري)"),
                    singleLine = false,
                    minLines = 2,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("فرض تسجيل حساب"), color = g.text, style = MaterialTheme.typography.bodySmall)
                    Switch(checked = reqAccount, onCheckedChange = { reqAccount = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("فرض اشتراك"), color = g.text, style = MaterialTheme.typography.bodySmall)
                    Switch(checked = reqSub, onCheckedChange = { reqSub = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AlaisaiPillButton(
                        text = tr("حفظ"),
                        enabled = addonId.isNotBlank(),
                        onClick = { onSave(addonId, policyState, msg, reqAccount, reqSub) },
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(text = tr("إلغاء"), onClick = onDismiss)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChannelPlansEditorDialog(
    initialPlans: List<ChannelPlanDto>,
    onDismiss: () -> Unit,
    onSave: (List<ChannelPlanDto>) -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    var rows by remember(initialPlans) { mutableStateOf(initialPlans) }
    var newLabel by remember { mutableStateOf("") }
    var newDays by remember { mutableStateOf("30") }
    var newPrice by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(g.dialogScrim)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .clickable(onClick = onDismiss)
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                Text(tr("✏️ المدد والأسعار"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rows.forEachIndexed { idx, pl ->
                        AlaisaiPanel(backgroundColor = g.panel, contentPadding = 10.dp) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = ChannelSettingsHelper.formatPlanSummary(pl),
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    color = g.text,
                                    modifier = Modifier.weight(1f),
                                )
                                OwnerActionChip(tr("🗑"), g.danger) {
                                    rows = rows.filterIndexed { i, _ -> i != idx }
                                }
                            }
                        }
                    }
                    Text(tr("إضافة مدة جاهزة:"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ChannelSettingsHelper.PRESET_PLANS.forEach { (presetLabel, presetDays) ->
                            OwnerFilterPill(label = "+ $presetLabel", selected = false) {
                                if (rows.size < ChannelSettingsHelper.MAX_PLANS) {
                                    rows = rows + ChannelPlanDto(
                                        id = "d$presetDays-${System.currentTimeMillis() % 10000}",
                                        label = presetLabel,
                                        days = presetDays,
                                        price = "",
                                    )
                                }
                            }
                        }
                    }
                    AlaisaiFieldInput(value = newLabel, onValueChange = { newLabel = it }, placeholder = tr("اسم المدة (مثل: شهر)"))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AlaisaiFieldInput(
                            value = newDays,
                            onValueChange = { newDays = it.filter(Char::isDigit).take(5) },
                            placeholder = tr("الأيام (0 = دائم)"),
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiFieldInput(
                            value = newPrice,
                            onValueChange = { newPrice = it },
                            placeholder = tr("السعر (اختياري)"),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    AlaisaiPillButton(
                        text = tr("＋ إضافة المدة للقائمة"),
                        enabled = newLabel.isNotBlank() && rows.size < ChannelSettingsHelper.MAX_PLANS,
                        onClick = {
                            val d = newDays.toIntOrNull() ?: 30
                            rows = rows + ChannelPlanDto(
                                id = "d$d-${System.currentTimeMillis() % 10000}",
                                label = newLabel.trim(),
                                days = d,
                                price = newPrice.trim(),
                            )
                            newLabel = ""
                            newPrice = ""
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AlaisaiPillButton(
                        text = tr("حفظ"),
                        enabled = rows.isNotEmpty(),
                        onClick = { onSave(rows) },
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(text = tr("إلغاء"), onClick = onDismiss)
                }
            }
        }
    }
}

@Composable
private fun ChannelContactEditorDialog(
    initial: ChannelContactDto,
    onDismiss: () -> Unit,
    onSave: (ChannelContactDto) -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    var wa by remember(initial) { mutableStateOf(initial.whatsapp) }
    var tg by remember(initial) { mutableStateOf(initial.telegram) }
    var email by remember(initial) { mutableStateOf(initial.email) }
    var fb by remember(initial) { mutableStateOf(initial.facebook) }
    var note by remember(initial) { mutableStateOf(initial.note) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(g.dialogScrim)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .clickable(onClick = onDismiss)
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                Text(tr("قنوات التواصل العامة"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
                AlaisaiFieldInput(value = wa, onValueChange = { wa = it }, placeholder = tr("واتساب (رقم دولي بلا +)"))
                AlaisaiFieldInput(value = tg, onValueChange = { tg = it }, placeholder = tr("تيليجرام (اسم المستخدم)"))
                AlaisaiFieldInput(value = email, onValueChange = { email = it }, placeholder = tr("البريد"))
                AlaisaiFieldInput(value = fb, onValueChange = { fb = it }, placeholder = tr("فيسبوك (اسم الصفحة)"))
                AlaisaiFieldInput(value = note, onValueChange = { note = it }, placeholder = tr("ملاحظة تظهر للمستخدمين"))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AlaisaiPillButton(
                        text = tr("حفظ"),
                        onClick = { onSave(ChannelContactDto(wa, tg, email, fb, note)) },
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(text = tr("إلغاء"), onClick = onDismiss)
                }
            }
        }
    }
}

@Composable
private fun ChannelRetainEditorDialog(
    archiveDaysInitial: Int,
    deleteDaysInitial: Int,
    onDismiss: () -> Unit,
    onSave: (archiveDays: Int, deleteDays: Int) -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    var archText by remember(archiveDaysInitial) { mutableStateOf(archiveDaysInitial.toString()) }
    var delText by remember(deleteDaysInitial) { mutableStateOf(deleteDaysInitial.toString()) }
    val archVal = archText.toIntOrNull() ?: 0
    val delVal = delText.toIntOrNull() ?: 0
    val validationErr = ChannelSettingsHelper.validateRetain(archVal, delVal)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(g.dialogScrim)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .clickable(onClick = onDismiss)
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                Text(tr("مدد الأرشفة والتنظيف"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
                AlaisaiFieldInput(
                    value = archText,
                    onValueChange = { archText = it.filter(Char::isDigit).take(4) },
                    placeholder = tr("الأرشفة بعد (أيام — الافتراضي 60)"),
                )
                AlaisaiFieldInput(
                    value = delText,
                    onValueChange = { delText = it.filter(Char::isDigit).take(4) },
                    placeholder = tr("الحذف النهائي بعد (أيام — الافتراضي 240)"),
                )
                if (validationErr != null) {
                    Text(validationErr, style = MaterialTheme.typography.labelSmall, color = g.danger)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AlaisaiPillButton(
                        text = tr("حفظ"),
                        enabled = validationErr == null,
                        onClick = { onSave(archVal, delVal) },
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(text = tr("إلغاء"), onClick = onDismiss)
                }
            }
        }
    }
}

@Composable
private fun ChannelLinesEditorDialog(
    title: String,
    hint: String,
    initialText: String,
    placeholder: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    var text by remember(initialText) { mutableStateOf(initialText) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(g.dialogScrim)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .clickable(onClick = onDismiss)
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
                Text(hint, style = MaterialTheme.typography.bodySmall, color = g.muted)
                AlaisaiFieldInput(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = placeholder,
                    singleLine = false,
                    minLines = 5,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AlaisaiPillButton(
                        text = tr("حفظ"),
                        onClick = { onSave(text) },
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(text = tr("إلغاء"), onClick = onDismiss)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddChannelItemDialog(
    onDismiss: () -> Unit,
    onAdd: (kind: String, level: String, title: String, body: String, link: String, aud: String, pin: Boolean) -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    var kind by remember { mutableStateOf("post") }
    var level by remember { mutableStateOf("info") }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var link by remember { mutableStateOf("") }
    var aud by remember { mutableStateOf("all") }
    var pin by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(g.dialogScrim)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .clickable(onClick = onDismiss)
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                Text(tr("إضافة منشور أو إعلان للقناة"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("post" to tr("منشور"), "alert" to tr("تنبيه")).forEach { (k, lbl) ->
                        val active = kind == k
                        AlaisaiPillButton(
                            text = lbl,
                            onClick = { kind = k },
                            containerColor = if (active) g.accent else g.panel,
                            contentColor = if (active) g.accentInk else g.text,
                            borderColor = if (active) g.accent else g.border,
                        )
                    }
                    listOf("info" to tr("عادي"), "warn" to tr("تحذير"), "danger" to tr("هام")).forEach { (lv, lbl) ->
                        val active = level == lv
                        AlaisaiPillButton(
                            text = lbl,
                            onClick = { level = lv },
                            containerColor = if (active) g.accent.copy(alpha = 0.25f) else g.panel,
                            contentColor = if (active) g.accent else g.text,
                            borderColor = if (active) g.accent else g.border,
                        )
                    }
                }
                AlaisaiFieldInput(value = title, onValueChange = { title = it }, placeholder = tr("عنوان الإعلان"))
                AlaisaiFieldInput(
                    value = body,
                    onValueChange = { body = it },
                    placeholder = tr("نص المنشور (اختياري)"),
                    singleLine = false,
                    minLines = 3,
                )
                AlaisaiFieldInput(value = link, onValueChange = { link = it }, placeholder = tr("رابط https:// (اختياري)"))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(tr("تثبيت في أعلى القناة"), style = MaterialTheme.typography.bodySmall, color = g.text)
                    Switch(checked = pin, onCheckedChange = { pin = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AlaisaiPillButton(
                        text = tr("إضافة للمسودة"),
                        enabled = title.isNotBlank(),
                        onClick = { onAdd(kind, level, title, body, link, aud, pin) },
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(text = tr("إلغاء"), onClick = onDismiss)
                }
            }
        }
    }
}

private data class OwnerConfirmPrompt(
    val message: String,
    val confirmLabel: String,
    val onConfirm: () -> Unit,
)
