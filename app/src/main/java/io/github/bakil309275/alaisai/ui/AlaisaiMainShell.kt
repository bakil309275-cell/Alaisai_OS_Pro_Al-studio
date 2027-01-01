package io.github.bakil309275.alaisai.ui

import android.app.Activity
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.github.bakil309275.alaisai.core.database.entity.DesktopShortcutEntity
import io.github.bakil309275.alaisai.core.database.prefs.UserPreferences
import io.github.bakil309275.alaisai.core.design.component.AlaisaiBackdrop
import io.github.bakil309275.alaisai.core.design.component.AlaisaiCountBadge
import io.github.bakil309275.alaisai.core.design.component.AlaisaiDialogFrame
import io.github.bakil309275.alaisai.core.design.component.AlaisaiGlassIconBox
import io.github.bakil309275.alaisai.core.design.component.AlaisaiGlassPanel
import io.github.bakil309275.alaisai.core.design.component.AlaisaiGlassSearchField
import io.github.bakil309275.alaisai.core.design.component.AlaisaiStageWindowFrame
import io.github.bakil309275.alaisai.core.design.component.AlaisaiStatusDot
import io.github.bakil309275.alaisai.core.design.component.AlaisaiToastBanner
import io.github.bakil309275.alaisai.core.design.component.AlaisaiToastKind
import io.github.bakil309275.alaisai.core.design.theme.AlaisaiMonoFontFamily
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPillButton
import io.github.bakil309275.alaisai.core.design.theme.LocalAlaisaiGlass
import io.github.bakil309275.alaisai.core.design.util.AlaisaiI18n
import io.github.bakil309275.alaisai.core.design.util.LocalAlaisaiLanguage
import io.github.bakil309275.alaisai.core.network.model.CatalogAddonDto
import io.github.bakil309275.alaisai.core.network.model.SafeUrlHelper
import io.github.bakil309275.alaisai.fcm.DeviceApprovalBus
import io.github.bakil309275.alaisai.fcm.DeviceApprovalEvent
import io.github.bakil309275.alaisai.fcm.OwnerActivityAlert
import io.github.bakil309275.alaisai.fcm.OwnerAlertBus
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

enum class ActiveWindow {
    COMMUNITY,
    CHAT,
    CLAUDE,
    ANNOUNCEMENTS,
    SHARE,
    CLOUD_HUB,
    EXPLORER,
    GITFLASH,
    STORE,
    ADMIN,
    NOTES,
    ADDON,
}

/**
 * Exact native reproduction of Alaisai OS Pro v2.33.2 desktop shell from
 * `/reference/Alaisai_OS_Pro_v2.33.2/index.html`, `assets/css/app.css`, and `src/main.js`.
 *
 * Visual fidelity fixes (Directive #05):
 * - Digital clock matches `new Date().toLocaleTimeString('ar-SA', { hour: '2-digit', minute: '2-digit' })`
 *   using Arabic-Indic digits + `ص`/`م` + 10-second polling interval.
 * - Status bar restores the exact original emoji icons, order, sizing, and responsive non-scrolling
 *   mobile layout (`@media(max-width:520px)` -> `justify-content: space-between`, no horizontal scroll).
 * - Removes invented `v2.30.0` version badge from `#status-bar` and `.start-card`.
 */
@Composable
fun AlaisaiMainShell(
    prefs: UserPreferences,
    onEnterPip: () -> Unit,
    enterVerifiedTrigger: Int = 0,
    onConsumeEnterVerified: () -> Unit = {},
    viewModel: AlaisaiWorkspaceViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val glass = LocalAlaisaiGlass.current

    val windowStackSaver = remember {
        listSaver<SnapshotStateList<ActiveWindow>, String>(
            save = { stack -> stack.map { it.name } },
            restore = { names ->
                mutableStateListOf<ActiveWindow>().apply {
                    names.forEach { raw ->
                        runCatching { ActiveWindow.valueOf(raw) }.getOrNull()?.let(::add)
                    }
                }
            },
        )
    }
    val windowStack = rememberSaveable(saver = windowStackSaver) { mutableStateListOf<ActiveWindow>() }
    val currentWindow = windowStack.lastOrNull()
    var communityTabName by rememberSaveable { mutableStateOf(CommunityTab.FEED.name) }
    val communityTab = runCatching { CommunityTab.valueOf(communityTabName) }.getOrDefault(CommunityTab.FEED)
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var clockText by remember { mutableStateOf(formatAlaisaiClock()) }
    var showExitConfirm by rememberSaveable { mutableStateOf(false) }
    var showWhatsNew by rememberSaveable { mutableStateOf(false) }
    var inspectedAddon by remember { mutableStateOf<DesktopShortcutEntity?>(null) }
    var activeAddonId by rememberSaveable { mutableStateOf<String?>(null) }
    val activeAddon = activeAddonId?.let { id -> state.shortcuts.firstOrNull { it.id == id } }
    var activeOwnerAlert by remember { mutableStateOf<OwnerActivityAlert?>(null) }
    var activeDeviceApproval by remember { mutableStateOf<DeviceApprovalEvent?>(null) }

    fun openWindow(window: ActiveWindow) {
        if (window == ActiveWindow.GITFLASH && !state.hasOwnerKey) {
            return
        }
        windowStack.remove(window)
        windowStack.add(window)
        if (window == ActiveWindow.ADMIN) viewModel.refreshOwnerStatus()
        if (window == ActiveWindow.CLOUD_HUB && state.hasCloudKey) viewModel.refreshCloudFiles()
    }

    fun openAddonWindow(addon: DesktopShortcutEntity) {
        activeAddonId = addon.id
        openWindow(ActiveWindow.ADDON)
    }

    fun closeTopWindow() {
        if (windowStack.isNotEmpty()) {
            val popped = windowStack.removeAt(windowStack.lastIndex)
            if (popped == ActiveWindow.ADDON) activeAddonId = null
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val isCompactPhone = LocalConfiguration.current.screenWidthDp <= 600
    var communitySheetFraction by rememberSaveable { mutableFloatStateOf(0.70f) }
    var welcomeDismissedThisSession by rememberSaveable { mutableStateOf(false) }
    val showWelcomeAddonsPopup = !prefs.welcomeAddonsDismissed &&
        !welcomeDismissedThisSession &&
        state.shortcuts.isEmpty() &&
        currentWindow == null

    // Live digital clock matching `src/main.js` line 301: `tick(); setInterval(tick, 10000);`
    LaunchedEffect(Unit) {
        while (true) {
            clockText = formatAlaisaiClock()
            delay(10_000L)
        }
    }

    // Re-check server connectivity on ON_RESUME & every 30s while foregrounded (matching `src/main.js` netWatch)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.checkHealthAndHello()
                viewModel.refreshPendingChallengeNow()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            delay(1_500L)
            while (true) {
                viewModel.checkHealthAndHello()
                delay(30_000L)
            }
        }
    }

    // One-tap notification entry when owner/trusted device approves login challenge
    LaunchedEffect(enterVerifiedTrigger) {
        if (enterVerifiedTrigger > 0) {
            activeDeviceApproval = null
            communityTabName = CommunityTab.ME.name
            openWindow(ActiveWindow.COMMUNITY)
            viewModel.enterVerifiedChallenge()
            onConsumeEnterVerified()
        }
    }

    // Owner real-time audio & popup alert listener (active strictly when verified owner key exists)
    LaunchedEffect(prefs.ownerAudioAlertsEnabled, state.hasOwnerKey) {
        if (!state.hasOwnerKey) {
            activeOwnerAlert = null
            return@LaunchedEffect
        }
        OwnerAlertBus.alerts.collect { alert ->
            if (!state.hasOwnerKey) return@collect
            activeOwnerAlert = alert
            if (prefs.ownerAudioAlertsEnabled) {
                runCatching {
                    val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
                    try {
                        tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 350)
                        delay(400)
                    } finally {
                        tone.release()
                    }
                }
            }
        }
    }

    // Client real-time listener when owner or trusted device approves a new-device sign-in
    LaunchedEffect(Unit) {
        DeviceApprovalBus.events.collect { event ->
            activeDeviceApproval = event
            runCatching {
                val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90)
                try {
                    tone.startTone(ToneGenerator.TONE_PROP_ACK, 300)
                    delay(350)
                } finally {
                    tone.release()
                }
            }
        }
    }

    // Gradual Back navigation matching src/nav.js and e2e13.py
    BackHandler {
        when (
            BackNavigationPolicy.resolve(
                BackNavSnapshot(
                    showWhatsNew = showWhatsNew,
                    showWelcomeAddonsPopup = showWelcomeAddonsPopup,
                    hasInspectedAddon = inspectedAddon != null,
                    currentWindowId = currentWindow?.name ?: "HOME",
                    hasActiveDmFriend = state.activeDmFriend != null,
                    communityTabId = communityTab.name,
                    windowStackDepth = windowStack.size,
                ),
            )
        ) {
            BackNavAction.DISMISS_WHATS_NEW -> showWhatsNew = false
            BackNavAction.DISMISS_WELCOME_POPUP -> {
                welcomeDismissedThisSession = true
                viewModel.dismissWelcomeAddonsPrompt()
            }
            BackNavAction.CLOSE_ADDON_INSPECTOR -> inspectedAddon = null
            BackNavAction.CLOSE_ACTIVE_DM -> viewModel.closeDm()
            BackNavAction.RESET_COMMUNITY_TAB_TO_FEED -> communityTabName = CommunityTab.FEED.name
            BackNavAction.POP_WINDOW_STACK -> closeTopWindow()
            BackNavAction.SHOW_EXIT_CONFIRM -> showExitConfirm = true
        }
    }

    val filteredShortcuts = remember(state.shortcuts, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) state.shortcuts
        else state.shortcuts.filter {
            it.name.contains(q, ignoreCase = true) || it.description.contains(q, ignoreCase = true)
        }
    }

    val lang = prefs.language
    fun tr(s: String): String = AlaisaiI18n.t(s, lang)
    val newsCount = state.channel.items.size

    CompositionLocalProvider(LocalAlaisaiLanguage provides lang) {
        AlaisaiBackdrop {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                DesktopStatusBar(
                    online = state.online,
                    clockText = clockText,
                    currentWindow = currentWindow,
                    newsCount = newsCount,
                    showSyncBadge = false,
                    showNewsButton = newsCount > 0,
                    showClaudeButton = true,
                    showLangButton = false,
                    tr = ::tr,
                    onRefreshStatus = { viewModel.refreshAllOnline() },
                    onOpenWindow = ::openWindow,
                    onCycleTheme = {
                        val next = when (prefs.themeMode) {
                            "SYSTEM" -> "DARK"
                            "DARK" -> "LIGHT"
                            else -> "SYSTEM"
                        }
                        viewModel.setThemeMode(next)
                    },
                    onToggleLanguage = { viewModel.toggleLanguage() },
                )

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    DesktopHomeContent(
                        shortcuts = filteredShortcuts,
                        catalogSuggestions = state.catalog
                            .filter { c -> state.shortcuts.none { it.id == c.id } }
                            .take(12),
                        searchQuery = searchQuery,
                        onSearchChange = { searchQuery = it },
                        onOpenShortcut = { item ->
                            when {
                                item.kind == "native_notes" || item.kind == "notes" -> openWindow(ActiveWindow.NOTES)
                                item.kind == "url" -> {
                                    val safe = SafeUrlHelper.isSafeHttpsUrl(item.target) ||
                                        io.github.bakil309275.alaisai.feature.addons.QuickBrowserHelper.isAllowedUrl(item.target)
                                    if (safe) {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.target.trim())))
                                        }.onFailure {
                                            viewModel.showMessage("تعذّر فتح الرابط")
                                        }
                                    } else {
                                        viewModel.showMessage("رابط غير صالح")
                                    }
                                }
                                item.kind == "addon" || item.kind == "html" ||
                                    isOfficialAddon(item.id) || isOfficialAddon(item.name) -> openAddonWindow(item)
                                else -> inspectedAddon = item
                            }
                        },
                        onInspectShortcut = { item -> inspectedAddon = item },
                        onQuickInstall = viewModel::installCatalogAddon,
                        onOpenStore = { openWindow(ActiveWindow.STORE) },
                    )

                    if (currentWindow == ActiveWindow.COMMUNITY) {
                        val isDockedToBar = communitySheetFraction >= 0.99f
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(glass.stageScrim)
                                .clickable {
                                    communitySheetFraction = 0.72f
                                    closeTopWindow()
                                },
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            Surface(
                                color = glass.panel,
                                shape = if (isDockedToBar) {
                                    RoundedCornerShape(0.dp)
                                } else {
                                    RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
                                },
                                border = if (isDockedToBar) null else BorderStroke(1.dp, glass.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(communitySheetFraction.coerceIn(0.20f, 1.0f))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) {},
                            ) {
                                CommunityWindow(
                                    state = state,
                                    selectedTab = communityTab,
                                    onSelectTab = { communityTabName = it.name },
                                    onOpenClaude = { openWindow(ActiveWindow.CLAUDE) },
                                    onOpenGitFlash = { openWindow(ActiveWindow.GITFLASH) },
                                    onRefresh = { viewModel.refreshAllOnline() },
                                    onEnterPip = onEnterPip,
                                    viewModel = viewModel,
                                    onClose = {
                                        communitySheetFraction = 0.72f
                                        closeTopWindow()
                                    },
                                    showDragHandle = true,
                                    isExpandedToBar = isDockedToBar,
                                    onToggleExpand = {
                                        communitySheetFraction = if (communitySheetFraction >= 0.99f) 0.72f else 1.0f
                                    },
                                    onDragDeltaFraction = { delta ->
                                        communitySheetFraction = (communitySheetFraction + delta).coerceIn(0.20f, 1.0f)
                                    },
                                    onDragEnd = {
                                        when {
                                            communitySheetFraction < 0.28f -> {
                                                communitySheetFraction = 0.72f
                                                closeTopWindow()
                                            }
                                            communitySheetFraction < 0.52f -> communitySheetFraction = 0.42f
                                            communitySheetFraction < 0.80f -> communitySheetFraction = 0.72f
                                            else -> communitySheetFraction = 1.0f
                                        }
                                    },
                                )
                            }
                        }
                    } else if (currentWindow != null) {
                        AlaisaiStageWindowFrame(modifier = Modifier.fillMaxSize()) {
                            when (currentWindow) {
                                ActiveWindow.COMMUNITY -> Unit

                                ActiveWindow.CHAT -> ChatWindowHost(
                                    state = state,
                                    viewModel = viewModel,
                                    onClose = { closeTopWindow() },
                                )

                                ActiveWindow.CLAUDE -> ClaudeAssistantWindow(
                                    online = state.online,
                                    persona = state.claudePersona,
                                    messages = state.claudeMessages,
                                    busy = state.claudeBusy,
                                    escalateResult = state.claudeEscalateResult,
                                    onAsk = viewModel::askClaude,
                                    onEscalate = viewModel::escalateToOwner,
                                    onClearEscalateResult = viewModel::clearClaudeEscalateResult,
                                    onClose = { closeTopWindow() },
                                )

                                ActiveWindow.ANNOUNCEMENTS -> ChannelAnnouncementsWindow(
                                    channel = state.channel,
                                    loading = state.channelLoading,
                                    onRefresh = viewModel::refreshChannel,
                                    onClose = { closeTopWindow() },
                                )

                                ActiveWindow.SHARE -> ShareAppWindow(
                                    onClose = { closeTopWindow() },
                                    isOwner = state.hasOwnerKey,
                                )

                                ActiveWindow.CLOUD_HUB -> CloudHubWindow(
                                    shortcutsCount = state.shortcuts.size,
                                    notesCount = state.notes.size,
                                    hasCloudKey = state.hasCloudKey,
                                    cloudStatusText = state.cloudStatusText,
                                    cloudFiles = state.cloudFiles,
                                    cloudLoading = state.cloudLoading,
                                    cloudSources = state.cloudSources,
                                    onSaveCloudKey = viewModel::saveCloudKeyAndCheck,
                                    onRefreshCloud = viewModel::refreshCloudFiles,
                                    onDeleteCloudFile = viewModel::deleteCloudFile,
                                    onAddSource = viewModel::addCloudSource,
                                    onDeleteSource = viewModel::deleteCloudSource,
                                    onClose = { closeTopWindow() },
                                    onUploadEncryptedSnapshot = viewModel::uploadEncryptedSnapshotToCloud,
                                    onAddSafFolder = viewModel::addSafFolderSource,
                                    browserSource = state.cloudBrowserSource,
                                    browserPath = state.cloudBrowserPath,
                                    browserItems = state.cloudBrowserItems,
                                    browserLoading = state.cloudBrowserLoading,
                                    browserError = state.cloudBrowserError,
                                    browserNotice = state.cloudBrowserNotice,
                                    browserNeedsAuth = state.cloudBrowserNeedsAuth,
                                    getWebDavUsernameHint = viewModel::getWebDavUsernameHint,
                                    onOpenBrowser = viewModel::openCloudBrowser,
                                    onCloseBrowser = viewModel::closeCloudBrowser,
                                    onNavigateBrowser = viewModel::navigateCloudBrowser,
                                    onRefreshBrowser = { viewModel.refreshCloudBrowser() },
                                    onSaveWebDavCreds = viewModel::saveWebDavCredentialsForBrowser,
                                    onCreateBrowserFolder = viewModel::createCloudBrowserFolder,
                                    onUploadUriToBrowser = viewModel::uploadUriToCloudBrowser,
                                    onDownloadBrowserFile = viewModel::downloadCloudBrowserFileToUri,
                                    onRenameBrowserEntry = viewModel::renameCloudBrowserEntry,
                                    onDeleteBrowserEntry = viewModel::deleteCloudBrowserEntry,
                                    googleDriveConnected = state.googleDriveConnected,
                                    googleDriveClientId = state.googleDriveClientId,
                                    googleDriveBusy = state.googleDriveBusy,
                                    googleDriveError = state.googleDriveError,
                                    onConnectGoogleDrive = viewModel::startGoogleDriveConnect,
                                    onOpenGoogleDriveBrowser = viewModel::openGoogleDriveBrowser,
                                    onDisconnectGoogleDrive = viewModel::disconnectGoogleDrive,
                                )

                                ActiveWindow.EXPLORER -> ExplorerWindowHost(
                                    onClose = { closeTopWindow() },
                                )

                                ActiveWindow.GITFLASH -> if (state.hasOwnerKey) {
                                    GitFlashWindow(
                                        state = state,
                                        viewModel = viewModel,
                                        onClose = { closeTopWindow() },
                                        onOpenSyncSettings = {
                                            openWindow(ActiveWindow.ADMIN)
                                        },
                                    )
                                } else {
                                    LaunchedEffect(Unit) { closeTopWindow() }
                                }

                                ActiveWindow.STORE -> AddonStoreWindow(
                                    catalog = state.catalog,
                                    installedIds = state.shortcuts.map { it.id }.toSet(),
                                    installedVersions = state.shortcuts.associate { it.id to it.version },
                                    loading = state.catalogLoading,
                                    onRefresh = viewModel::refreshCatalog,
                                    onInstall = viewModel::installCatalogAddon,
                                    onRemove = viewModel::removeShortcut,
                                    onClose = { closeTopWindow() },
                                    onOpenAddon = { dto ->
                                        val existing = state.shortcuts.firstOrNull { it.id == dto.id }
                                        val target = existing ?: DesktopShortcutEntity(
                                            id = dto.id,
                                            name = dto.name,
                                            icon = dto.icon,
                                            kind = "addon",
                                            target = dto.file,
                                            version = dto.version,
                                            description = dto.description,
                                            sha256 = dto.sha256,
                                        )
                                        if (existing == null) viewModel.installCatalogAddon(dto)
                                        openAddonWindow(target)
                                    },
                                    onImportPackage = viewModel::importAddonPackageFromUri,
                                )

                                ActiveWindow.ADMIN -> AdminControlWindow(
                                    state = state,
                                    prefs = prefs,
                                    viewModel = viewModel,
                                    onClose = { closeTopWindow() },
                                    onOpenExplorer = { openWindow(ActiveWindow.EXPLORER) },
                                    onOpenGitFlash = { openWindow(ActiveWindow.GITFLASH) },
                                    onOpenStore = { openWindow(ActiveWindow.STORE) },
                                )

                                ActiveWindow.NOTES -> NotesAppWindow(
                                    notes = state.notes,
                                    onSave = viewModel::saveNote,
                                    onTogglePin = viewModel::toggleNotePin,
                                    onDelete = viewModel::deleteNote,
                                    onClose = { closeTopWindow() },
                                )

                                ActiveWindow.ADDON -> {
                                    val addon = activeAddon
                                    if (addon != null) {
                                        OfficialAddonHostWindow(
                                            addon = addon,
                                            onOpenCommunity = {
                                                communityTabName = CommunityTab.FEED.name
                                                openWindow(ActiveWindow.COMMUNITY)
                                            },
                                            onClose = { closeTopWindow() },
                                            onLoadSandboxBundle = viewModel::loadAddonSandboxBundle,
                                            profileButtonOverrides = state.profileButtonOverrides,
                                            onInspectAddon = { inspectedAddon = addon },
                                            onToast = viewModel::showMessage,
                                        )
                                    } else if (activeAddonId == null) {
                                        LaunchedEffect(Unit) { closeTopWindow() }
                                    }
                                }
                            }
                        }
                    }

                    state.toastMessage?.let { msg ->
                        AlaisaiToastBanner(
                            message = msg,
                            kind = classifyToastKind(msg),
                            onDismiss = viewModel::clearToast,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                        )
                    }
                }
            }
        }

        inspectedAddon?.let { addon ->
            Dialog(
                onDismissRequest = { inspectedAddon = null },
                properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(glass.dialogScrim)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .imePadding()
                        .clickable { inspectedAddon = null }
                        .padding(12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AddonInspectorDialogContent(
                        addon = addon,
                        onDismiss = { inspectedAddon = null },
                        onLaunch = {
                            inspectedAddon = null
                            openAddonWindow(addon)
                        },
                        onRemove = {
                            viewModel.removeShortcut(addon.id)
                            inspectedAddon = null
                        },
                        modifier = Modifier.clickable(enabled = false) {},
                    )
                }
            }
        }

        if (showExitConfirm) {
            Dialog(
                onDismissRequest = { showExitConfirm = false },
                properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(glass.dialogScrim)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .imePadding()
                        .clickable { showExitConfirm = false }
                        .padding(12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    ExitConfirmDialogContent(
                        tr = ::tr,
                        onConfirm = {
                            showExitConfirm = false
                            (context as? Activity)?.finish()
                        },
                        onDismiss = { showExitConfirm = false },
                        modifier = Modifier.clickable(enabled = false) {},
                    )
                }
            }
        }

        if (state.hasOwnerKey) activeOwnerAlert?.let { alert ->
            Dialog(
                onDismissRequest = { activeOwnerAlert = null },
                properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(glass.dialogScrim)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .imePadding()
                        .clickable { activeOwnerAlert = null }
                        .padding(12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                        Text(
                            text = "${tr("تنبيه أمان للمالك:")} ${alert.title}",
                            style = MaterialTheme.typography.titleLarge,
                            color = glass.warn,
                        )
                        Text(
                            text = alert.body.ifBlank { tr("تم رصد نشاط غير معتاد أو محاولة تجاوز حد في الخادم.") },
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.muted,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AlaisaiPillButton(
                                text = tr("مراجعة"),
                                onClick = {
                                    activeOwnerAlert = null
                                    communityTabName = CommunityTab.OWNER.name
                                    viewModel.refreshOwnerStatus()
                                    openWindow(ActiveWindow.COMMUNITY)
                                },
                                containerColor = glass.accent,
                                contentColor = glass.accentInk,
                                borderColor = glass.accent,
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = glass.glass,
                                border = BorderStroke(1.dp, glass.border),
                                modifier = Modifier.clickable { activeOwnerAlert = null },
                            ) {
                                Text(
                                    text = tr("إغلاق"),
                                    color = glass.text,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        activeDeviceApproval?.let { approved ->
            Dialog(
                onDismissRequest = { activeDeviceApproval = null },
                properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(glass.dialogScrim)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .imePadding()
                        .clickable { activeDeviceApproval = null }
                        .padding(12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                        Text(
                            text = tr("✅ تم اعتماد جهازك!"),
                            style = MaterialTheme.typography.titleLarge,
                            color = glass.success,
                        )
                        Text(
                            text = approved.body,
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.text,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AlaisaiPillButton(
                                text = tr("🚀 الدخول الآن"),
                                onClick = {
                                    activeDeviceApproval = null
                                    communityTabName = CommunityTab.ME.name
                                    openWindow(ActiveWindow.COMMUNITY)
                                    viewModel.enterVerifiedChallenge()
                                },
                                containerColor = glass.success,
                                contentColor = glass.accentInk,
                                borderColor = glass.success,
                                modifier = Modifier.weight(1f),
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = glass.glass,
                                border = BorderStroke(1.dp, glass.border),
                                modifier = Modifier.clickable { activeDeviceApproval = null },
                            ) {
                                Text(
                                    text = tr("لاحقاً"),
                                    color = glass.text,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        var bootGuardNoticeDismissed by rememberSaveable { mutableStateOf(false) }
        val bootGuardNotice = (context.applicationContext as? io.github.bakil309275.alaisai.AlaisaiApp)
            ?.lastBootGuardRollbackNotice
        if (!bootGuardNotice.isNullOrBlank() && !bootGuardNoticeDismissed) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { bootGuardNoticeDismissed = true },
                containerColor = glass.panel,
                titleContentColor = glass.text,
                textContentColor = glass.muted,
                title = { Text(tr("تم التراجع الآمن"), fontWeight = FontWeight.Bold) },
                text = { Text(tr(bootGuardNotice)) },
                confirmButton = {
                    androidx.compose.material3.TextButton(
                        onClick = { bootGuardNoticeDismissed = true },
                    ) {
                        Text(tr("حسناً"), color = glass.accent, fontWeight = FontWeight.Bold)
                    }
                },
            )
        }
        if (showWhatsNew) {
            WhatsNewDialog(
                onDismiss = { showWhatsNew = false },
                updateCheckBusy = state.updateCheckBusy,
                updateCheckStatus = state.updateCheckStatus,
                onCheckForUpdates = { viewModel.checkForAppUpdates(manual = true) },
            )
        }

        state.pendingUpdateOutcome?.let { updateOutcome ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = viewModel::dismissPendingUpdateConsent,
                containerColor = glass.panel,
                titleContentColor = glass.text,
                textContentColor = glass.muted,
                title = { Text(tr("يتوفر تحديث رسمي"), fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        "${tr("الإصدار الجديد:")} ${updateOutcome.result.version}\n" +
                            tr("لن يتم تنزيل أو تثبيت أي حزمة دون موافقتك. هل تريد فتح صفحة الإصدار الرسمي الموثّق للتحقق والتثبيت عبر نظام Android؟"),
                    )
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(
                        onClick = viewModel::openVerifiedUpdateWithConsent,
                    ) {
                        Text(tr("فتح الإصدار"), color = glass.accent, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(
                        onClick = viewModel::dismissPendingUpdateConsent,
                    ) {
                        Text(tr("لاحقاً"), color = glass.muted)
                    }
                },
            )
        }

        if (showWelcomeAddonsPopup) {
            Dialog(
                onDismissRequest = {
                    welcomeDismissedThisSession = true
                    viewModel.dismissWelcomeAddonsPrompt()
                },
                properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(glass.dialogScrim)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .imePadding()
                        .clickable {
                            welcomeDismissedThisSession = true
                            viewModel.dismissWelcomeAddonsPrompt()
                        }
                        .padding(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                        Text(
                            text = tr("مرحباً بك في العيسائي برو"),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = glass.text,
                        )
                        Text(
                            text = tr("تثبيت الإضافات اختياري — يمكنك استخدام التطبيق مباشرة أو تصفّح المتجر في أي وقت."),
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.muted,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AlaisaiPillButton(
                                text = tr("🛍️ تصفّح متجر الإضافات"),
                                onClick = {
                                    welcomeDismissedThisSession = true
                                    viewModel.dismissWelcomeAddonsPrompt()
                                    openWindow(ActiveWindow.STORE)
                                },
                                containerColor = glass.accent,
                                contentColor = glass.accentInk,
                                borderColor = glass.accent,
                                modifier = Modifier.weight(1f),
                            )
                            AlaisaiPillButton(
                                text = tr("تخطّي الآن"),
                                onClick = {
                                    welcomeDismissedThisSession = true
                                    viewModel.dismissWelcomeAddonsPrompt()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Exact native reconstruction of `#status-bar` from `index.html` (lines 50–69) + `assets/css/app.css`:
 * - `min-height: 48dp`, dark `rgba(0,0,0,.35)` / light `rgba(255,255,255,.60)`, `1dp` bottom border
 * - Brand row: glowing `#sync-indicator` + `AL-AISAI PRO` (text hidden on `<=520dp`)
 * - Centered `#digital-clock` (`monospace`, `17.6sp`, `letter-spacing: 2sp`, hidden on `<=520dp`)
 * - `.bar-actions` with original emoji icons in exact `index.html` order, NO horizontal scroll,
 *   `justify-content: space-between` across available width on narrow phones (`<=520dp`).
 * - `#sync-badge`, `#install-btn`, `#lang-btn` remain hidden by default matching `index.html`.
 */
@Composable
internal fun DesktopStatusBar(
    online: Boolean,
    clockText: String,
    currentWindow: ActiveWindow?,
    newsCount: Int,
    showSyncBadge: Boolean = false,
    showNewsButton: Boolean = newsCount > 0,
    showClaudeButton: Boolean = true,
    showLangButton: Boolean = false,
    tr: (String) -> String = { it },
    onRefreshStatus: () -> Unit = {},
    onOpenWindow: (ActiveWindow) -> Unit = {},
    onCycleTheme: () -> Unit = {},
    onToggleLanguage: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val glass = LocalAlaisaiGlass.current
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val isNarrowPhone = screenWidthDp <= 520
    val glyphSize = if (isNarrowPhone) {
        (screenWidthDp * 0.046f).coerceIn(15.2f, 20f).sp
    } else {
        22.sp
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(glass.statusBarBg),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(
                    horizontal = if (isNarrowPhone) 6.dp else 14.dp,
                    vertical = 4.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (isNarrowPhone) {
                Arrangement.spacedBy(4.dp)
            } else {
                Arrangement.SpaceBetween
            },
        ) {
            // .brand (#sync-indicator + .brand-text)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable(onClick = onRefreshStatus),
            ) {
                AlaisaiStatusDot(online = online, dotSize = 10.dp)
                if (!isNarrowPhone) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "AL-AISAI PRO",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp,
                        ),
                        color = glass.text,
                        maxLines = 1,
                    )
                }
            }

            // #digital-clock (hidden on <=520dp per `@media(max-width:520px){#digital-clock{display:none}}`)
            if (!isNarrowPhone) {
                Text(
                    text = clockText,
                    fontFamily = AlaisaiMonoFontFamily,
                    fontSize = 17.6.sp,
                    letterSpacing = 2.sp,
                    color = glass.text,
                    maxLines = 1,
                )
            }

            // .bar-actions — exact DOM order & symbols from index.html, NO horizontal scroll
            Row(
                modifier = if (isNarrowPhone) Modifier.weight(1f) else Modifier,
                horizontalArrangement = if (isNarrowPhone) {
                    Arrangement.SpaceBetween
                } else {
                    Arrangement.spacedBy(4.dp)
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showSyncBadge) {
                    OriginalEmojiBarButton(
                        symbol = "☁️",
                        contentDescription = tr("المزامنة"),
                        glyphSize = glyphSize,
                        compact = isNarrowPhone,
                        active = false,
                        onClick = onRefreshStatus,
                    )
                }
                OriginalEmojiBarButton(
                    symbol = "💬",
                    contentDescription = tr("منصة العيسائي"),
                    glyphSize = glyphSize,
                    compact = isNarrowPhone,
                    active = currentWindow == ActiveWindow.COMMUNITY,
                    onClick = { onOpenWindow(ActiveWindow.COMMUNITY) },
                )
                if (showClaudeButton) {
                    OriginalEmojiBarButton(
                        symbol = "🤖",
                        contentDescription = tr("كلود"),
                        glyphSize = glyphSize,
                        compact = isNarrowPhone,
                        active = currentWindow == ActiveWindow.CLAUDE,
                        onClick = { onOpenWindow(ActiveWindow.CLAUDE) },
                    )
                }
                if (showNewsButton) {
                    OriginalEmojiBarButton(
                        symbol = "📣",
                        contentDescription = tr("إعلانات"),
                        glyphSize = glyphSize,
                        compact = isNarrowPhone,
                        badgeCount = newsCount,
                        active = currentWindow == ActiveWindow.ANNOUNCEMENTS,
                        onClick = { onOpenWindow(ActiveWindow.ANNOUNCEMENTS) },
                    )
                }
                OriginalEmojiBarButton(
                    symbol = "📤",
                    contentDescription = tr("مشاركة"),
                    glyphSize = glyphSize,
                    compact = isNarrowPhone,
                    active = currentWindow == ActiveWindow.SHARE,
                    onClick = { onOpenWindow(ActiveWindow.SHARE) },
                )
                OriginalEmojiBarButton(
                    symbol = "💽",
                    contentDescription = tr("التخزين"),
                    glyphSize = glyphSize,
                    compact = isNarrowPhone,
                    active = currentWindow == ActiveWindow.CLOUD_HUB,
                    onClick = { onOpenWindow(ActiveWindow.CLOUD_HUB) },
                )
                OriginalEmojiBarButton(
                    symbol = "🧩",
                    contentDescription = tr("المتجر"),
                    glyphSize = glyphSize,
                    compact = isNarrowPhone,
                    active = currentWindow == ActiveWindow.STORE,
                    onClick = { onOpenWindow(ActiveWindow.STORE) },
                )
                if (showLangButton) {
                    OriginalEmojiBarButton(
                        symbol = "🌐",
                        contentDescription = tr("اللغة"),
                        glyphSize = glyphSize,
                        compact = isNarrowPhone,
                        active = false,
                        onClick = onToggleLanguage,
                    )
                }
                OriginalEmojiBarButton(
                    symbol = "🌓",
                    contentDescription = tr("المظهر"),
                    glyphSize = glyphSize,
                    compact = isNarrowPhone,
                    active = false,
                    onClick = onCycleTheme,
                )
                OriginalEmojiBarButton(
                    symbol = "⚙️",
                    contentDescription = tr("الإدارة"),
                    glyphSize = glyphSize,
                    compact = isNarrowPhone,
                    active = currentWindow == ActiveWindow.ADMIN,
                    onClick = { onOpenWindow(ActiveWindow.ADMIN) },
                )
            }
        }
        HorizontalDivider(color = glass.border, thickness = 1.dp)
    }
}

@Composable
private fun OriginalEmojiBarButton(
    symbol: String,
    contentDescription: String,
    glyphSize: androidx.compose.ui.unit.TextUnit,
    compact: Boolean,
    active: Boolean,
    badgeCount: Int = 0,
    onClick: () -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .semantics { this.contentDescription = contentDescription }
            .heightIn(min = 44.dp)
            .widthIn(min = if (compact) 28.dp else 44.dp, max = if (compact) 40.dp else 48.dp)
            .clip(shape)
            .then(
                if (active) {
                    Modifier
                        .background(g.glass)
                        .border(BorderStroke(1.dp, g.border), shape)
                } else {
                    Modifier
                },
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = symbol,
            fontSize = glyphSize,
            lineHeight = glyphSize,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
        if (badgeCount > 0) {
            AlaisaiCountBadge(
                count = badgeCount,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-1).dp, y = 2.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DesktopHomeContent(
    shortcuts: List<DesktopShortcutEntity>,
    catalogSuggestions: List<CatalogAddonDto>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onOpenShortcut: (DesktopShortcutEntity) -> Unit,
    onInspectShortcut: (DesktopShortcutEntity) -> Unit = {},
    onQuickInstall: (CatalogAddonDto) -> Unit,
    onOpenStore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val g = LocalAlaisaiGlass.current
    val lang = LocalAlaisaiLanguage.current
    val isCompact = LocalConfiguration.current.screenWidthDp <= 600
    val gridGap = if (isCompact) 14.dp else 22.dp
    val gridPad = if (isCompact) 16.dp else 24.dp

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Exact centered pill search bar (.search-wrap -> #app-search)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            AlaisaiGlassSearchField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = AlaisaiI18n.t("ابحث عن تطبيق...", lang),
            )
        }

        // Exact glass tile desktop grid (.grid-container -> .app-card -> .icon-box + .app-name)
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 96.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(
                horizontal = gridPad,
                vertical = if (isCompact) 18.dp else 22.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(gridGap),
            verticalArrangement = Arrangement.spacedBy(gridGap),
        ) {
            items(shortcuts, key = { it.id }) { item ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .combinedClickable(
                            onClick = { onOpenShortcut(item) },
                            onLongClick = { onInspectShortcut(item) },
                        )
                        .padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AlaisaiGlassIconBox(size = 68.dp) {
                        Text(
                            text = item.icon.ifBlank { "📦" },
                            fontSize = 32.sp,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.4.sp,
                            fontWeight = FontWeight.Medium,
                            lineHeight = 18.sp,
                        ),
                        color = g.text,
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (shortcuts.isEmpty() && searchQuery.isNotBlank()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        text = AlaisaiI18n.t("لا توجد تطبيقات مطابقة", lang),
                        style = MaterialTheme.typography.bodyMedium,
                        color = g.muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                    )
                }
            }

            // Quiet optional empty-desktop hint (first-launch message is shown as a dismissible popup)
            if (shortcuts.isEmpty() && searchQuery.isBlank()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 36.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            modifier = Modifier
                                .widthIn(max = 360.dp)
                                .fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = AlaisaiI18n.t("لا توجد إضافات مثبّتة — التثبيت اختياري في أي وقت.", lang),
                                style = MaterialTheme.typography.bodySmall,
                                color = g.muted,
                                textAlign = TextAlign.Center,
                            )
                            AlaisaiPillButton(
                                text = AlaisaiI18n.t("🛍️ تصفّح متجر الإضافات", lang),
                                onClick = onOpenStore,
                                containerColor = g.glass,
                                contentColor = g.accent,
                                borderColor = g.accent.copy(alpha = 0.45f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AddonInspectorDialogContent(
    addon: DesktopShortcutEntity,
    onDismiss: () -> Unit,
    onLaunch: (() -> Unit)? = null,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalAlaisaiGlass.current
    val lang = LocalAlaisaiLanguage.current
    AlaisaiDialogFrame(modifier = modifier) {
        Text(
            text = "${addon.icon} ${addon.name}",
            style = MaterialTheme.typography.titleLarge,
            color = glass.text,
        )
        Text(
            text = addon.description,
            style = MaterialTheme.typography.bodyMedium,
            color = glass.muted,
        )
        Text(
            text = "${AlaisaiI18n.t("الإصدار:", lang)} ${addon.version}",
            style = MaterialTheme.typography.labelSmall,
            color = glass.muted,
        )
        if (addon.sha256.isNotBlank()) {
            Text(
                text = "${AlaisaiI18n.t("البصمة SHA-256:", lang)} ${addon.sha256.take(18)}...",
                fontFamily = AlaisaiMonoFontFamily,
                fontSize = 11.sp,
                color = glass.muted,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (onLaunch != null && (addon.kind == "addon" || addon.kind == "html" || isOfficialAddon(addon.id) || isOfficialAddon(addon.name))) {
                AlaisaiPillButton(
                    text = AlaisaiI18n.t("تشغيل", lang),
                    onClick = onLaunch,
                    containerColor = glass.accent,
                    contentColor = glass.accentInk,
                    borderColor = glass.accent,
                )
            }
            AlaisaiPillButton(
                text = AlaisaiI18n.t("حسناً", lang),
                onClick = onDismiss,
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = glass.glass,
                border = BorderStroke(1.dp, glass.border),
                modifier = Modifier.clickable(onClick = onRemove),
            ) {
                Text(
                    text = AlaisaiI18n.t("إزالة", lang),
                    color = glass.danger,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
internal fun ExitConfirmDialogContent(
    tr: (String) -> String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalAlaisaiGlass.current
    AlaisaiDialogFrame(modifier = modifier) {
        Text(
            text = tr("الخروج من العيسائي برو"),
            style = MaterialTheme.typography.titleLarge,
            color = glass.text,
        )
        Text(
            text = tr("هل تريد إغلاق التطبيق الآن؟"),
            style = MaterialTheme.typography.bodyMedium,
            color = glass.muted,
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AlaisaiPillButton(
                text = tr("نعم، خروج"),
                onClick = onConfirm,
                containerColor = glass.dangerBtn,
                contentColor = glass.toolbarInk,
                borderColor = glass.danger.copy(alpha = 0.5f),
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = glass.glass,
                border = BorderStroke(1.dp, glass.border),
                modifier = Modifier.clickable(onClick = onDismiss),
            ) {
                Text(
                    text = tr("لا، أبقَ"),
                    color = glass.text,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }
    }
}

/**
 * Exact equivalent of `new Date().toLocaleTimeString('ar-SA', { hour: '2-digit', minute: '2-digit' })`
 * from `/reference/Alaisai_OS_Pro_v2.33.2/src/main.js` line 300:
 * - Always 12-hour format with leading zero (`hh:mm`)
 * - Always Arabic-Indic digits (`٠١٢٣٤٥٦٧٨٩`)
 * - Always Arabic meridiem marker (`ص` / `م`)
 */
internal fun formatAlaisaiClock(
    epochMillis: Long = System.currentTimeMillis(),
    timeZone: TimeZone = TimeZone.getDefault(),
): String {
    val arSa = Locale("ar", "SA")
    val cal = Calendar.getInstance(timeZone, arSa).apply {
        timeInMillis = epochMillis
    }
    val rawHour = cal.get(Calendar.HOUR)
    val hour12 = if (rawHour == 0) 12 else rawHour
    val minute = cal.get(Calendar.MINUTE)
    val period = if (cal.get(Calendar.AM_PM) == Calendar.AM) "ص" else "م"
    val western = "${hour12.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"
    return "${toArabicIndicDigits(western)} $period"
}

private fun toArabicIndicDigits(input: String): String {
    val sb = StringBuilder(input.length)
    for (ch in input) {
        sb.append(if (ch in '0'..'9') ('\u0660' + (ch - '0')) else ch)
    }
    return sb.toString()
}

private fun classifyToastKind(message: String): AlaisaiToastKind = when {
    message.contains("خطأ") || message.contains("فشل") || message.contains("تعذّر") -> AlaisaiToastKind.ERROR
    message.contains("تحذير") || message.contains("تنبيه") -> AlaisaiToastKind.WARN
    message.contains("تم") || message.contains("نجح") || message.contains("حُفظ") -> AlaisaiToastKind.SUCCESS
    else -> AlaisaiToastKind.INFO
}
