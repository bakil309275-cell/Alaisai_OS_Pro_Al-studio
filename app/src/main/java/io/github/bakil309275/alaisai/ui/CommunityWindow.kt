package io.github.bakil309275.alaisai.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import io.github.bakil309275.alaisai.core.design.component.AlaisaiDialogFrame
import io.github.bakil309275.alaisai.core.design.component.AlaisaiFieldInput
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPanel
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPillButton
import io.github.bakil309275.alaisai.core.design.theme.LocalAlaisaiGlass
import io.github.bakil309275.alaisai.core.design.util.tr
import io.github.bakil309275.alaisai.core.network.ServerEndpoints
import io.github.bakil309275.alaisai.core.network.model.Batch20ParityHelper
import io.github.bakil309275.alaisai.core.network.model.DeviceVerificationLogic
import io.github.bakil309275.alaisai.core.network.model.GroupDetailResponse
import io.github.bakil309275.alaisai.core.network.model.ProfileParityHelper
import io.github.bakil309275.alaisai.core.network.model.PublicProfileResponse
import io.github.bakil309275.alaisai.core.network.model.PublicUserDto
import io.github.bakil309275.alaisai.feature.feed.ui.FeedScreen
import io.github.bakil309275.alaisai.feature.owner.ui.OwnerDashboardScreen
import io.github.bakil309275.alaisai.feature.wallet.ui.WalletScreen
import kotlinx.coroutines.delay
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToLong

enum class CommunityTab(val label: String) {
    FEED("الموجز"),
    CHANNEL("القناة"),
    CHAT("الأصدقاء"),
    MINE("اشتراكي"),
    ME("حسابي"),
    OWNER("المالك"),
}

/**
 * Native Community Platform window matching `src/community.js` (`#comm-btn`) and `assets/css/app.css`:
 * Exact `.comm-head`, `.comm-chip`, bottom `.comm-nav`, and unified dark/light panel styling across ALL tabs.
 */
@Composable
fun CommunityWindow(
    state: WorkspaceUiState,
    selectedTab: CommunityTab,
    onSelectTab: (CommunityTab) -> Unit,
    onOpenClaude: () -> Unit,
    onOpenGitFlash: () -> Unit = {},
    onRefresh: () -> Unit,
    onEnterPip: () -> Unit,
    viewModel: AlaisaiWorkspaceViewModel,
    onClose: () -> Unit,
    showDragHandle: Boolean = false,
    isExpandedToBar: Boolean = false,
    onToggleExpand: (() -> Unit)? = null,
    onDragDeltaFraction: ((Float) -> Unit)? = null,
    onDragEnd: (() -> Unit)? = null,
) {
    val g = LocalAlaisaiGlass.current
    val density = LocalDensity.current
    val screenHeightPx = with(density) { LocalConfiguration.current.screenHeightDp.dp.toPx() }.coerceAtLeast(1f)
    var feedComposeTrigger by remember { mutableIntStateOf(0) }
    val tabs = remember(state.user != null, state.hasOwnerKey) {
        buildList {
            add(CommunityTab.FEED)
            add(CommunityTab.CHANNEL)
            if (state.user != null) add(CommunityTab.CHAT)
            add(CommunityTab.MINE)
            add(CommunityTab.ME)
            if (state.hasOwnerKey) add(CommunityTab.OWNER)
        }
    }

    val safeTab = if (selectedTab in tabs) selectedTab else CommunityTab.FEED

    LaunchedEffect(state.user?.id) {
        viewModel.refreshWalletBalance()
    }

    LaunchedEffect(safeTab, state.user?.id) {
        if (safeTab == CommunityTab.CHAT && state.user != null) {
            viewModel.refreshFriends()
            while (true) {
                viewModel.pulsePresence()
                delay(25_000L)
            }
        }
    }

    LaunchedEffect(state.activeDmFriend?.id) {
        val friendId = state.activeDmFriend?.id ?: return@LaunchedEffect
        while (true) {
            delay(3_500L)
            viewModel.pollDm(friendId)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(g.panel),
    ) {
        val dragModifier = if (showDragHandle && onDragDeltaFraction != null && onDragEnd != null) {
            Modifier.pointerInput(screenHeightPx) {
                detectVerticalDragGestures(
                    onVerticalDrag = { _, dragAmount ->
                        onDragDeltaFraction(-dragAmount / screenHeightPx)
                    },
                    onDragEnd = { onDragEnd() },
                    onDragCancel = { onDragEnd() },
                )
            }
        } else {
            Modifier
        }

        if (showDragHandle && onDragDeltaFraction != null && onDragEnd != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(g.toolbarBg)
                    .then(dragModifier)
                    .clickable(enabled = onToggleExpand != null) { onToggleExpand?.invoke() }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(if (isExpandedToBar) 56.dp else 44.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (isExpandedToBar) g.accent.copy(alpha = 0.85f) else g.muted.copy(alpha = 0.55f)),
                )
            }
        }
        CommunityPlatformHeader(
            online = state.online,
            connecting = state.connecting,
            walletBalance = state.walletBalance,
            signedIn = state.user != null,
            onOpenWallet = { onSelectTab(CommunityTab.MINE) },
            onOpenClaude = onOpenClaude,
            onRefresh = onRefresh,
            onClose = onClose,
            modifier = dragModifier,
        )
        HorizontalDivider(color = g.border, thickness = 1.dp)

        val currentUser = state.user
        val currentUserAvatarUrl = remember(currentUser?.id, currentUser?.av) {
            if (currentUser != null && currentUser.id > 0 && currentUser.av > 0L) {
                ServerEndpoints.avatarUrl(currentUser.id, currentUser.av)
            } else {
                null
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (safeTab) {
                CommunityTab.FEED -> FeedScreen(
                    onEnterPip = onEnterPip,
                    showHeader = false,
                    currentUserName = currentUser?.name?.takeIf { it.isNotBlank() },
                    currentUserAvatarUrl = currentUserAvatarUrl,
                    walletBalance = state.walletBalance,
                    isOwner = state.hasOwnerKey,
                    onOpenMyProfile = { onSelectTab(CommunityTab.ME) },
                    onRequestSignIn = { onSelectTab(CommunityTab.ME) },
                    onWalletBalanceChanged = viewModel::updateWalletBalance,
                    openComposeTrigger = feedComposeTrigger,
                    onConsumeOpenCompose = { feedComposeTrigger = 0 },
                    availableAddons = state.shortcuts
                        .filter { it.kind == "addon" || it.kind == "native_notes" }
                        .map { it.id to "${it.icon} ${it.name}".trim() },
                    availableGroups = state.groups.map { it.id to it.name },
                )

                CommunityTab.CHANNEL -> ChannelAnnouncementsWindow(
                    channel = state.channel,
                    loading = state.channelLoading,
                    onRefresh = viewModel::refreshChannel,
                    onClose = { onSelectTab(CommunityTab.FEED) },
                    showToolbar = false,
                )

                CommunityTab.CHAT -> FriendsAndChatTab(
                    state = state,
                    viewModel = viewModel,
                )

                CommunityTab.MINE -> SubscriptionAndWalletTab(
                    state = state,
                    viewModel = viewModel,
                )

                CommunityTab.ME -> AccountTab(
                    state = state,
                    viewModel = viewModel,
                    onOpenNewPost = {
                        onSelectTab(CommunityTab.FEED)
                        feedComposeTrigger++
                    },
                    onOpenFriendsTab = { onSelectTab(CommunityTab.CHAT) },
                )

                CommunityTab.OWNER -> if (state.hasOwnerKey) {
                    OwnerDashboardScreen(
                        onOpenGitFlash = onOpenGitFlash,
                        onOwnerStatusChanged = viewModel::refreshOwnerStatus,
                    )
                }
            }
        }

        // Exact `.comm-nav` bottom tab bar matching `assets/css/app.css`
        HorizontalDivider(color = g.border, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(g.panel2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { tab ->
                val isSelected = tab == safeTab
                val emoji = when (tab) {
                    CommunityTab.FEED -> "📰"
                    CommunityTab.CHANNEL -> "📣"
                    CommunityTab.CHAT -> "💬"
                    CommunityTab.MINE -> "💰"
                    CommunityTab.ME -> "👤"
                    CommunityTab.OWNER -> "🛡"
                }
                val accentColor = g.accent
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelectTab(tab) }
                        .drawBehind {
                            if (isSelected) {
                                drawRect(
                                    color = accentColor,
                                    topLeft = Offset.Zero,
                                    size = Size(size.width, 3.dp.toPx()),
                                )
                            }
                        }
                        .padding(vertical = 8.dp, horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(text = emoji, fontSize = 15.sp)
                    Text(
                        text = tr(tab.label),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 10.sp,
                        ),
                        color = if (isSelected) g.accent else g.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Compact, clip-proof Platform header:
 * - Stacked title: `منصة` / `العيسائي`
 * - Stacked status & points pills constrained inside `Modifier.weight(1f)` with single-line ellipsis
 *   so expanding `متصل` -> `جارٍ الاتصال` never pushes or clips action buttons on narrow screens.
 * - Fixed-size Assistant, Refresh, and square high-visibility `✕` close buttons.
 */
@Composable
internal fun CommunityPlatformHeader(
    online: Boolean,
    connecting: Boolean,
    walletBalance: Double?,
    signedIn: Boolean,
    onOpenWallet: () -> Unit,
    onOpenClaude: () -> Unit,
    onRefresh: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val g = LocalAlaisaiGlass.current
    val chipColor = when {
        connecting -> g.warn
        online -> g.success
        else -> g.warn
    }
    val statusText = when {
        connecting -> tr("جارٍ الاتصال")
        online -> tr("متصل")
        else -> tr("غير متصل")
    }
    val pointsText = if (signedIn && walletBalance != null) {
        val pts = (walletBalance.coerceAtLeast(0.0) * 100.0).roundToLong()
        val formatted = String.format(Locale.US, "%,d", pts)
        "💰 $formatted ${tr("نقطة")}"
    } else if (signedIn) {
        "💰 0 ${tr("نقطة")}"
    } else {
        "💰 ${tr("المحفظة")}"
    }

    Surface(color = g.toolbarBg, modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(text = "💬", fontSize = 17.sp)
            Column(
                verticalArrangement = Arrangement.spacedBy((-1).dp),
                horizontalAlignment = Alignment.Start,
            ) {
                Text(
                    text = tr("منصة"),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                    ),
                    color = g.muted,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = tr("العيسائي"),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        lineHeight = 15.sp,
                    ),
                    color = g.toolbarInk,
                    maxLines = 1,
                    softWrap = false,
                )
            }

            // Constrained center column: prevents status text growth from ever clipping the close button.
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                horizontalAlignment = Alignment.Start,
            ) {
                Surface(
                    color = chipColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, chipColor.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(chipColor),
                        )
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                lineHeight = 12.sp,
                            ),
                            color = chipColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            softWrap = false,
                        )
                    }
                }

                Surface(
                    color = g.accent.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, g.accent.copy(alpha = 0.40f)),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.clickable(onClick = onOpenWallet),
                ) {
                    Text(
                        text = pointsText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                        ),
                        color = g.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = g.panel2,
                    border = BorderStroke(1.dp, g.border),
                    modifier = Modifier
                        .size(34.dp)
                        .clickable(onClick = onOpenClaude),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("🤖", fontSize = 15.sp)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = g.panel2,
                    border = BorderStroke(1.dp, g.border),
                    modifier = Modifier
                        .size(34.dp)
                        .clickable(onClick = onRefresh),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("🔄", fontSize = 15.sp)
                    }
                }
                Surface(
                    color = g.dangerBtn,
                    shape = RoundedCornerShape(9.dp),
                    modifier = Modifier
                        .size(36.dp)
                        .clickable(onClick = onClose),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = tr("إغلاق"),
                            tint = g.toolbarInk,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FriendsAndChatTab(
    state: WorkspaceUiState,
    viewModel: AlaisaiWorkspaceViewModel,
) {
    val g = LocalAlaisaiGlass.current
    val activeFriend = state.activeDmFriend
    if (activeFriend != null) {
        var msgDraft by remember { mutableStateOf("") }
        var deleteMsgId by remember { mutableStateOf<Int?>(null) }
        Column(modifier = Modifier.fillMaxSize().background(g.panel)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(g.panel2)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AlaisaiPillButton(text = "⬅", onClick = viewModel::closeDm)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeFriend.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    Text(
                        text = when {
                            state.dmFriendTyping -> "يكتب الآن..."
                            state.dmFriendOnline -> "متصل الآن"
                            else -> "غير متصل"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.dmFriendOnline) g.success else g.muted,
                    )
                }
            }
            HorizontalDivider(color = g.border)
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.dmMessages, key = { it.id }) { m ->
                    val isMine = m.from == state.user?.id
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
                    ) {
                        Surface(
                            color = if (isMine) g.accent else g.panel2,
                            shape = RoundedCornerShape(14.dp),
                            border = if (isMine) null else BorderStroke(1.dp, g.border),
                            modifier = Modifier
                                .widthIn(max = 280.dp)
                                .then(if (isMine) Modifier.clickable { deleteMsgId = m.id } else Modifier),
                        ) {
                            Text(
                                text = m.text.ifBlank { if (m.f != null) "📎 ملف مرفق" else "" },
                                color = if (isMine) g.accentInk else g.text,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                }
            }
            deleteMsgId?.let { idToDelete ->
                Dialog(
                    onDismissRequest = { deleteMsgId = null },
                    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(g.dialogScrim)
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .imePadding()
                            .clickable { deleteMsgId = null }
                            .padding(12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                            Text(tr("حذف الرسالة"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
                            Text(tr("هل تريد حذف هذه الرسالة من المحادثة؟"), style = MaterialTheme.typography.bodyMedium, color = g.muted)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AlaisaiPillButton(
                                    text = tr("🗑 حذف"),
                                    onClick = {
                                        viewModel.deleteDmMessage(idToDelete)
                                        deleteMsgId = null
                                    },
                                    containerColor = g.dangerBtn,
                                    contentColor = g.toolbarInk,
                                    borderColor = g.dangerBtn,
                                    modifier = Modifier.weight(1f),
                                )
                                AlaisaiPillButton(text = tr("إلغاء"), onClick = { deleteMsgId = null })
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = g.border)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(g.panel2)
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AlaisaiFieldInput(
                    value = msgDraft,
                    onValueChange = { msgDraft = it },
                    placeholder = tr("اكتب رسالة..."),
                    modifier = Modifier.weight(1f),
                )
                AlaisaiPillButton(
                    text = tr("إرسال"),
                    enabled = msgDraft.isNotBlank(),
                    onClick = {
                        viewModel.sendDm(msgDraft)
                        msgDraft = ""
                    },
                    containerColor = g.accent,
                    contentColor = g.accentInk,
                    borderColor = g.accent,
                )
            }
        }
        return
    }

    var searchQuery by remember { mutableStateOf("") }
    var showCreateGroup by remember { mutableStateOf(false) }
    var groupName by remember { mutableStateOf("") }
    var groupDescr by remember { mutableStateOf("") }
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(g.panel),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            AlaisaiPanel {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tr("إخفاء حالة الاتصال"), style = MaterialTheme.typography.bodyMedium, color = g.text)
                    Switch(
                        checked = state.hideOnlineStatus,
                        onCheckedChange = { viewModel.pulsePresence(hide = it) },
                    )
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                AlaisaiFieldInput(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = tr("ابحث عن عضو بالاسم..."),
                    modifier = Modifier.weight(1f),
                )
                AlaisaiPillButton(
                    text = tr("بحث"),
                    onClick = { viewModel.searchUsers(searchQuery) },
                    containerColor = g.accent,
                    contentColor = g.accentInk,
                    borderColor = g.accent,
                )
            }
        }
        if (state.searchResults.isNotEmpty()) {
            item { Text(tr("نتائج البحث"), style = MaterialTheme.typography.labelLarge, color = g.accent) }
            items(state.searchResults, key = { "sr_${it.id}" }) { u ->
                AlaisaiPanel {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(u.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = g.text)
                            if (u.bio.isNotBlank()) Text(u.bio, style = MaterialTheme.typography.bodySmall, color = g.muted)
                        }
                        if (u.friend == "none") {
                            AlaisaiPillButton(
                                text = tr("➕ إضافة"),
                                onClick = { viewModel.friendOperation(u.id, "send") },
                                containerColor = g.accent,
                                contentColor = g.accentInk,
                                borderColor = g.accent,
                            )
                        } else {
                            Text(u.friend, style = MaterialTheme.typography.labelSmall, color = g.muted)
                        }
                    }
                }
            }
        }
        if (state.incomingFriends.isNotEmpty()) {
            item { Text("${tr("طلبات صداقة واردة")} (${state.incomingFriends.size})", style = MaterialTheme.typography.labelLarge, color = g.warn) }
            items(state.incomingFriends, key = { "in_${it.id}" }) { u ->
                AlaisaiPanel(borderColor = g.warn.copy(alpha = 0.5f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(u.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = g.text, modifier = Modifier.weight(1f))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AlaisaiPillButton(
                                text = tr("قبول"),
                                onClick = { viewModel.friendOperation(u.id, "accept") },
                                containerColor = g.success,
                                contentColor = g.onSuccess,
                                borderColor = g.success,
                            )
                            AlaisaiPillButton(
                                text = tr("رفض"),
                                onClick = { viewModel.friendOperation(u.id, "remove") },
                                containerColor = g.dangerBtn,
                                contentColor = g.toolbarInk,
                                borderColor = g.dangerBtn,
                            )
                        }
                    }
                }
            }
        }
        item {
            Text("${tr("الأصدقاء")} (${state.friends.size})", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = g.text)
        }
        if (state.friends.isEmpty()) {
            item {
                AlaisaiPanel(backgroundColor = g.glass) {
                    Text(
                        text = tr("لا يوجد أصدقاء بعد — استخدم البحث أعلاه لإرسال طلب صداقة."),
                        style = MaterialTheme.typography.bodySmall,
                        color = g.muted,
                    )
                }
            }
        } else {
            items(state.friends, key = { "fr_${it.id}" }) { f ->
                val online = f.id in state.onlineFriendIds
                val unread = state.unreadByFriend[f.id] ?: 0
                AlaisaiPanel(
                    modifier = Modifier.clickable { viewModel.openDm(f) },
                    borderColor = if (online) g.success.copy(alpha = 0.5f) else g.border,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(if (online) g.success else g.muted.copy(alpha = 0.5f)),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(f.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = g.text)
                                Text(
                                    text = if (online) "متصل الآن" else "اضغط لفتح المحادثة",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (online) g.success else g.muted,
                                )
                            }
                        }
                        if (unread > 0) {
                            Surface(color = g.accent, shape = CircleShape) {
                                Text(
                                    text = unread.toString(),
                                    color = g.accentInk,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(6.dp))
            HorizontalDivider(color = g.border)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${tr("👥 المجموعات الخاصة")} (${state.groups.size})", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = g.text)
                AlaisaiPillButton(
                    text = tr("➕ إنشاء مجموعة"),
                    onClick = { showCreateGroup = true },
                    containerColor = g.accent,
                    contentColor = g.accentInk,
                    borderColor = g.accent,
                )
            }
        }
        if (state.groupInvites.isNotEmpty()) {
            item { Text("${tr("دعوات مجموعات")} (${state.groupInvites.size})", style = MaterialTheme.typography.labelLarge, color = g.warn) }
            items(state.groupInvites, key = { "ginv_${it.id}" }) { inv ->
                AlaisaiPanel(borderColor = g.warn.copy(alpha = 0.5f)) {
                    Text(inv.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = g.text)
                    if (inv.descr.isNotBlank()) Text(inv.descr, style = MaterialTheme.typography.bodySmall, color = g.muted)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AlaisaiPillButton(
                            text = tr("✅ قبول"),
                            onClick = { viewModel.performGroupOp(inv.id, "accept") },
                            containerColor = g.success,
                            contentColor = g.accentInk,
                            borderColor = g.success,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = tr("✖ رفض"),
                            onClick = { viewModel.performGroupOp(inv.id, "decline") },
                            containerColor = g.dangerBtn.copy(alpha = 0.22f),
                            contentColor = g.danger,
                            borderColor = g.dangerBtn,
                        )
                    }
                }
            }
        }
        if (state.groups.isEmpty()) {
            item {
                AlaisaiPanel(backgroundColor = g.glass) {
                    Text(
                        text = tr("لا توجد مجموعات خاصة بعد — اضغط «إنشاء مجموعة» لإنشاء مجموعتك."),
                        style = MaterialTheme.typography.bodySmall,
                        color = g.muted,
                    )
                }
            }
        } else {
            items(state.groups, key = { "grp_${it.id}" }) { grp ->
                AlaisaiPanel(
                    modifier = Modifier.clickable { viewModel.openGroupDetail(grp.id) },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("🔒 ${grp.name}", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = g.text)
                            if (grp.descr.isNotBlank()) Text(grp.descr, style = MaterialTheme.typography.bodySmall, color = g.muted)
                        }
                        Text("${grp.members} ${tr("أعضاء")}", style = MaterialTheme.typography.labelSmall, color = g.accent)
                    }
                }
            }
        }
    }

    if (state.groupDetailLoading || state.selectedGroupDetail != null || state.groupDetailError != null) {
        GroupDetailDialog(
            loading = state.groupDetailLoading,
            detail = state.selectedGroupDetail,
            error = state.groupDetailError,
            myUserId = state.user?.id ?: 0,
            friends = state.friends,
            onDismiss = viewModel::closeGroupDetail,
            onInvite = { gid, uid -> viewModel.performGroupOp(gid, "invite", uid) },
            onKick = { gid, uid -> viewModel.performGroupOp(gid, "kick", uid) },
            onLeave = { gid -> viewModel.performGroupOp(gid, "leave") },
            onDelete = { gid -> viewModel.performGroupOp(gid, "delete") },
            onAccept = { gid -> viewModel.performGroupOp(gid, "accept") },
            onDecline = { gid -> viewModel.performGroupOp(gid, "decline") },
        )
    }

    if (showCreateGroup) {
        Dialog(
            onDismissRequest = { showCreateGroup = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { showCreateGroup = false }
                    .padding(12.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                    Text(tr("إنشاء مجموعة خاصة"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
                    AlaisaiFieldInput(value = groupName, onValueChange = { groupName = it }, placeholder = tr("اسم المجموعة"))
                    AlaisaiFieldInput(value = groupDescr, onValueChange = { groupDescr = it }, placeholder = tr("وصف مختصر (اختياري)"), singleLine = false, minLines = 2)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AlaisaiPillButton(
                            text = tr("إنشاء"),
                            enabled = groupName.trim().length >= 2,
                            onClick = {
                                viewModel.createGroup(groupName, groupDescr)
                                groupName = ""
                                groupDescr = ""
                                showCreateGroup = false
                            },
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(text = tr("إلغاء"), onClick = { showCreateGroup = false })
                    }
                }
            }
        }
    }
}

@Composable
private fun SubscriptionAndWalletTab(
    state: WorkspaceUiState,
    viewModel: AlaisaiWorkspaceViewModel,
) {
    val g = LocalAlaisaiGlass.current
    var mode by remember { mutableIntStateOf(0) } // 0 = المحفظة, 1 = طلب اشتراك
    var subName by remember { mutableStateOf(state.user?.name.orEmpty()) }
    var subPhone by remember { mutableStateOf(state.user?.phone.orEmpty()) }
    var subAddon by remember { mutableStateOf("العيسائي برو") }
    var subPlan by remember { mutableStateOf(state.channel.plans.firstOrNull()?.id ?: "month") }
    var subProof by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().background(g.panel)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("💰 المحفظة والنقاط", "📋 طلب اشتراك").forEachIndexed { idx, label ->
                val selected = mode == idx
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (selected) g.accent else g.panel2,
                    border = BorderStroke(1.dp, if (selected) g.accent else g.border),
                    modifier = Modifier.weight(1f).clickable { mode = idx },
                ) {
                    Box(modifier = Modifier.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            color = if (selected) g.accentInk else g.text,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                }
            }
        }
        if (mode == 0) {
            WalletScreen()
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                state.subNotice?.let { notice ->
                    item {
                        AlaisaiPanel(backgroundColor = g.accent.copy(alpha = 0.14f), borderColor = g.accent) {
                            Text(notice, color = g.accent, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                state.mySubStatus?.takeIf { it.id > 0 }?.let { sub ->
                    item {
                        val clipboard = LocalClipboardManager.current
                        AlaisaiPanel(backgroundColor = g.panel2, borderColor = g.accent.copy(alpha = 0.55f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${tr("حالة طلب الاشتراك")} #${sub.id}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = g.text,
                                )
                                Text(
                                    text = sub.status.ifBlank { tr("قيد المراجعة") },
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = g.accent,
                                )
                            }
                            if (sub.addon.isNotBlank() || sub.plan.isNotBlank()) {
                                Text(
                                    text = listOf(sub.addon, sub.plan).filter { it.isNotBlank() }.joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = g.muted,
                                )
                            }
                            if (sub.note.isNotBlank()) {
                                Text(sub.note, style = MaterialTheme.typography.bodySmall, color = g.text)
                            }
                            if (sub.code.isNotBlank()) {
                                AlaisaiPanel(backgroundColor = g.panel, borderColor = g.border, contentPadding = 10.dp) {
                                    Text(sub.code, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = g.accent)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AlaisaiPillButton(
                                    text = tr("تحديث الحالة"),
                                    onClick = viewModel::refreshMySubscription,
                                    modifier = Modifier.weight(1f),
                                )
                                if (sub.code.isNotBlank()) {
                                    AlaisaiPillButton(
                                        text = tr("نسخ الرمز"),
                                        onClick = { clipboard.setText(AnnotatedString(sub.code)) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                            if (sub.code.isNotBlank() && !state.lastSubRequestKey.isNullOrBlank()) {
                                AlaisaiPillButton(
                                    text = tr("تأكيد استلام الكروت"),
                                    onClick = viewModel::acknowledgeSubscriptionCards,
                                    containerColor = g.success,
                                    contentColor = g.onSuccess,
                                    borderColor = g.success,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
                item {
                    AlaisaiPanel {
                        AlaisaiFieldInput(value = subAddon, onValueChange = { subAddon = it }, placeholder = tr("الإضافة / الخدمة"))
                        AlaisaiFieldInput(value = subPlan, onValueChange = { subPlan = it }, placeholder = tr("معرّف الباقة (week/month/quarter/year)"))
                        AlaisaiFieldInput(value = subName, onValueChange = { subName = it }, placeholder = tr("الاسم الكامل"))
                        AlaisaiFieldInput(value = subPhone, onValueChange = { subPhone = it }, placeholder = tr("رقم الهاتف"))
                        AlaisaiFieldInput(value = subProof, onValueChange = { subProof = it }, placeholder = tr("بيانات الحوالة أو ملاحظة الدفع"), singleLine = false, minLines = 2)
                        AlaisaiPillButton(
                            text = tr("إرسال طلب الاشتراك"),
                            enabled = subName.isNotBlank() && subPhone.isNotBlank(),
                            onClick = { viewModel.submitSubscriptionRequest(subPlan, subAddon, subName, subPhone, subProof) },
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountTab(
    state: WorkspaceUiState,
    viewModel: AlaisaiWorkspaceViewModel,
    onOpenNewPost: () -> Unit = {},
    onOpenFriendsTab: () -> Unit = {},
) {
    val g = LocalAlaisaiGlass.current
    val user = state.user
    var authMode by remember { mutableIntStateOf(0) } // 0 login, 1 register
    var showForgot by remember { mutableStateOf(false) }
    var legalDialogTab by remember { mutableStateOf<LegalTab?>(null) }
    var ident by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var newPw by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var codeInput by remember { mutableStateOf("") }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var deletePw by remember { mutableStateOf("") }

    LaunchedEffect(state.authNotice) {
        if (state.authNotice != null) {
            delay(3_500L)
            viewModel.clearAuthNotice()
        }
    }

    if (user == null) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().background(g.panel),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            state.authNotice?.let { msg ->
                item {
                    AlaisaiPanel(backgroundColor = g.success.copy(alpha = 0.14f), borderColor = g.success) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(msg, color = g.success, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            IconButton(onClick = viewModel::clearAuthNotice, modifier = Modifier.size(26.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = tr("إغلاق"), tint = g.success, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
            state.authError?.let { err ->
                item {
                    AlaisaiPanel(backgroundColor = g.dangerBtn.copy(alpha = 0.18f), borderColor = g.dangerBtn) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(err, color = g.danger, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            IconButton(onClick = viewModel::clearAuthError, modifier = Modifier.size(26.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = tr("إغلاق"), tint = g.danger, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            if (state.pendingChallenge != null) {
                val ch = state.pendingChallenge
                val chState = state.challengeState
                val st = chState?.st ?: DeviceVerificationLogic.STATUS_PENDING
                val ownerReq = chState?.ownerReq == true
                val activeMethod = chState?.method.orEmpty()
                val expMs = chState?.expires?.takeIf { it > 0L } ?: ch.expires
                val expText = if (expMs > 0L) {
                    runCatching {
                        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(expMs))
                    }.getOrDefault("")
                } else ""
                item {
                    AlaisaiPanel(contentPadding = 16.dp) {
                        Text(
                            text = tr("🔒 التحقق من دخول جهاز جديد"),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                        )
                        Text(
                            text = "${tr("مرحباً")} ${ch.name} — ${tr("تحاول الدخول من")} ${ch.label.ifBlank { tr("جهاز جديد") }}. ${tr("اختر إحدى وسائل التحقق الأربع التالية:")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = g.muted,
                        )

                        // Live challenge status card matching community.js:577-583
                        when {
                            st == DeviceVerificationLogic.STATUS_OK -> {
                                AlaisaiPanel(
                                    backgroundColor = g.success.copy(alpha = 0.16f),
                                    borderColor = g.success,
                                    contentPadding = 12.dp,
                                ) {
                                    Text(
                                        text = tr("🔔 تم اعتماد جهازك من المالك، يمكنك الدخول الآن"),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = g.success,
                                    )
                                    Text(
                                        text = tr("تم التحقق والموافقة على هذا الجهاز. اضغط للدخول مباشرة دون إعادة التحقق."),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = g.text,
                                    )
                                    AlaisaiPillButton(
                                        text = tr("🚀 الدخول الآن"),
                                        onClick = { viewModel.enterVerifiedChallenge() },
                                        enabled = !state.authBusy,
                                        containerColor = g.success,
                                        contentColor = g.accentInk,
                                        borderColor = g.success,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                            st == DeviceVerificationLogic.STATUS_NO -> {
                                AlaisaiPanel(
                                    backgroundColor = g.dangerBtn.copy(alpha = 0.18f),
                                    borderColor = g.dangerBtn,
                                    contentPadding = 12.dp,
                                ) {
                                    Text(
                                        text = tr("⛔ تم رفض محاولة الدخول"),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = g.danger,
                                    )
                                    Text(
                                        text = tr("رُفض هذا الجهاز من صاحب الحساب أو المالك."),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = g.muted,
                                    )
                                }
                            }
                            ownerReq -> {
                                AlaisaiPanel(
                                    backgroundColor = g.accent.copy(alpha = 0.14f),
                                    borderColor = g.accent,
                                    contentPadding = 12.dp,
                                ) {
                                    Text(
                                        text = tr("⏳ طلبك تحت المراجعة من المالك"),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = g.accent,
                                    )
                                    Text(
                                        text = "${tr("تظل حالة الطلب محفوظة حتى لو أغلقت النافذة وعدت إليها")}${if (expText.isNotBlank()) " ($expText)" else ""}. ${tr("سيصلك إشعار مباشر فور اعتماد المالك.")}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = g.text,
                                    )
                                    AlaisaiPillButton(
                                        text = tr("🔄 التحقق من حالة الطلب الآن"),
                                        onClick = { viewModel.refreshPendingChallengeNow() },
                                        enabled = !state.authBusy,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }

                        // 4 Verification Method Cards (SMS, Email, Trusted Device, Ask Owner)
                        VerifyMethodCard(
                            title = tr("📱 أ) رسالة نصية (SMS)"),
                            subtitle = if (ch.hasPhone) {
                                "${ch.phoneMask} · ${if (ch.providers.sms) tr("متاحة (رمز 6 أرقام)") else tr("غير مفعلة حالياً")}"
                            } else {
                                "${tr("لا هاتف مسجل")} · ${if (ch.providers.sms) tr("متاحة") else tr("غير مفعلة حالياً")}"
                            },
                            selected = activeMethod == DeviceVerificationLogic.METHOD_SMS,
                            enabled = !state.authBusy && st != DeviceVerificationLogic.STATUS_OK,
                            onClick = { viewModel.sendChallengeCode(DeviceVerificationLogic.METHOD_SMS) },
                        )
                        VerifyMethodCard(
                            title = tr("📧 ب) البريد الإلكتروني"),
                            subtitle = if (ch.hasEmail) {
                                "${ch.emailMask} · ${if (ch.providers.email) tr("متاحة (رمز 6 أرقام)") else tr("غير مفعلة حالياً")}"
                            } else {
                                "${tr("لا بريد مسجل")} · ${if (ch.providers.email) tr("متاحة") else tr("غير مفعلة حالياً")}"
                            },
                            selected = activeMethod == DeviceVerificationLogic.METHOD_EMAIL,
                            enabled = !state.authBusy && st != DeviceVerificationLogic.STATUS_OK,
                            onClick = { viewModel.sendChallengeCode(DeviceVerificationLogic.METHOD_EMAIL) },
                        )
                        VerifyMethodCard(
                            title = tr("🛡 ج) الجهاز المعتمد (العيسائي برو)"),
                            subtitle = tr("إشعار فوري «هل أنت من يحاول الدخول؟» + رمز"),
                            selected = activeMethod == DeviceVerificationLogic.METHOD_TRUSTED,
                            enabled = !state.authBusy && st != DeviceVerificationLogic.STATUS_OK,
                            onClick = { viewModel.sendChallengeCode(DeviceVerificationLogic.METHOD_TRUSTED) },
                        )
                        VerifyMethodCard(
                            title = tr("👤 د) الاستعانة بالمالك (طلب اعتماد)"),
                            subtitle = if (ownerReq) tr("قيد المراجعة (صالح 24 ساعة)") else tr("متابعة حية حتى اعتماد المالك"),
                            selected = activeMethod == DeviceVerificationLogic.METHOD_OWNER || ownerReq,
                            enabled = !state.authBusy && st != DeviceVerificationLogic.STATUS_OK,
                            onClick = { viewModel.sendChallengeCode(DeviceVerificationLogic.METHOD_OWNER) },
                        )

                        HorizontalDivider(color = g.border)
                        AlaisaiFieldInput(
                            value = codeInput,
                            onValueChange = { codeInput = it.filter(Char::isDigit).take(6) },
                            placeholder = tr("رمز التحقق (6 أرقام)"),
                        )
                        Text(
                            text = if (st == DeviceVerificationLogic.STATUS_OK) {
                                tr("✅ جهازك معتمد الآن — اضغط «الدخول الآن».")
                            } else {
                                tr("⏳ بانتظار إدخال الرمز أو موافقة الجهاز المعتمد / المالك…")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (st == DeviceVerificationLogic.STATUS_OK) g.success else g.muted,
                        )
                        if (st != DeviceVerificationLogic.STATUS_OK) {
                            AlaisaiPillButton(
                                text = tr("✅ تحقق ودخول بالرمز"),
                                onClick = { viewModel.verifyChallengeCode(codeInput) },
                                enabled = !state.authBusy && codeInput.length == 6,
                                containerColor = g.accent,
                                contentColor = g.accentInk,
                                borderColor = g.accent,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        AlaisaiPillButton(
                            text = tr("إلغاء الطلب"),
                            onClick = {
                                codeInput = ""
                                viewModel.cancelPendingChallenge()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            } else if (showForgot || state.forgotReset != null) {
                val fr = state.forgotReset
                item {
                    AlaisaiPanel(contentPadding = 16.dp) {
                        Text(tr("استعادة كلمة المرور"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
                        state.forgotMsg?.let { msg ->
                            Text(msg, color = g.success, style = MaterialTheme.typography.bodySmall)
                        }
                        state.forgotWarn?.let { warn ->
                            Text(warn, color = g.warn, style = MaterialTheme.typography.bodySmall)
                        }
                        if (fr == null) {
                            AlaisaiFieldInput(value = ident, onValueChange = { ident = it }, placeholder = tr("اسم المستخدم أو البريد أو الهاتف"))
                            AlaisaiPillButton(
                                text = if (state.authBusy) tr("جارٍ البحث...") else tr("بدء الاستعادة"),
                                enabled = !state.authBusy && ident.isNotBlank(),
                                onClick = { viewModel.startForgotPassword(ident) },
                                containerColor = g.accent,
                                contentColor = g.accentInk,
                                borderColor = g.accent,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            Text("${tr("الحساب:")} ${fr.name}", style = MaterialTheme.typography.bodyMedium, color = g.text)
                            if (state.forgotSt == "ok") {
                                AlaisaiPanel(
                                    backgroundColor = g.success.copy(alpha = 0.16f),
                                    borderColor = g.success,
                                    contentPadding = 12.dp,
                                ) {
                                    Text(
                                        text = tr("✅ تم اعتماد استعادة كلمة المرور"),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = g.success,
                                    )
                                    Text(
                                        text = tr("أدخل كلمة المرور الجديدة في الأسفل لإتمام الاستعادة والدخول مباشرة."),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = g.text,
                                    )
                                }
                            } else if (state.forgotOwnerReq) {
                                AlaisaiPanel(
                                    backgroundColor = g.accent.copy(alpha = 0.14f),
                                    borderColor = g.accent,
                                    contentPadding = 12.dp,
                                ) {
                                    Text(
                                        text = tr("⏳ طلب الاستعادة تحت المراجعة من المالك (صالح 24 ساعة)"),
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                        color = g.accent,
                                    )
                                }
                            }
                            if (fr.hasEmail && fr.providers.email) {
                                AlaisaiPillButton("${tr("إرسال رمز للبريد")} (${fr.emailMask})", { viewModel.sendForgotCode("email") }, Modifier.fillMaxWidth(), enabled = !state.authBusy)
                            }
                            if (fr.hasPhone && fr.providers.sms) {
                                AlaisaiPillButton("${tr("إرسال رمز SMS")} (${fr.phoneMask})", { viewModel.sendForgotCode("sms") }, Modifier.fillMaxWidth(), enabled = !state.authBusy)
                            }
                            if (fr.hasTrusted) {
                                AlaisaiPillButton(tr("إشعار لجهازي الموثوق"), { viewModel.sendForgotCode("trusted") }, Modifier.fillMaxWidth(), enabled = !state.authBusy)
                            }
                            AlaisaiPillButton(tr("👤 الاستعانة بالمالك (طلب اعتماد)"), { viewModel.sendForgotCode("owner") }, Modifier.fillMaxWidth(), enabled = !state.authBusy)
                            HorizontalDivider(color = g.border)
                            if (state.forgotSt != "ok") {
                                AlaisaiFieldInput(
                                    value = codeInput,
                                    onValueChange = { codeInput = it.filter(Char::isDigit).take(6) },
                                    placeholder = tr("رمز الاستعادة"),
                                )
                            }
                            AlaisaiFieldInput(
                                value = newPw,
                                onValueChange = { newPw = it },
                                placeholder = tr("كلمة المرور الجديدة (8+ أحرف)"),
                                visualTransformation = PasswordVisualTransformation(),
                            )
                            AlaisaiPillButton(
                                text = tr("تغيير كلمة المرور والدخول"),
                                enabled = !state.authBusy && (state.forgotSt == "ok" || codeInput.length == 6) && newPw.length >= 8,
                                onClick = { viewModel.completeForgotReset(codeInput, newPw) },
                                containerColor = g.accent,
                                contentColor = g.accentInk,
                                borderColor = g.accent,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        AlaisaiPillButton(
                            text = tr("العودة إلى تسجيل الدخول"),
                            onClick = {
                                showForgot = false
                                viewModel.cancelForgot()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            } else {
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("تسجيل الدخول", "إنشاء حساب").forEachIndexed { idx, label ->
                            val selected = authMode == idx
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) g.accent else g.panel2,
                                border = BorderStroke(1.dp, if (selected) g.accent else g.border),
                                modifier = Modifier.weight(1f).clickable { authMode = idx },
                            ) {
                                Box(modifier = Modifier.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                                    Text(label, color = if (selected) g.accentInk else g.text, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
                item {
                    AlaisaiPanel(contentPadding = 16.dp) {
                        AlaisaiFieldInput(value = ident, onValueChange = { ident = it }, placeholder = tr("اسم المستخدم أو البريد"))
                        if (authMode == 1) {
                            AlaisaiFieldInput(value = name, onValueChange = { name = it }, placeholder = tr("الاسم المعروض"))
                        }
                        AlaisaiFieldInput(
                            value = pw,
                            onValueChange = { pw = it },
                            placeholder = tr("كلمة المرور"),
                            visualTransformation = PasswordVisualTransformation(),
                        )
                        if (authMode == 1) {
                            AlaisaiFieldInput(value = email, onValueChange = { email = it }, placeholder = tr("البريد الإلكتروني (اختياري)"))
                            AlaisaiFieldInput(value = phone, onValueChange = { phone = it }, placeholder = tr("رقم الهاتف (اختياري)"))
                        }
                        AlaisaiPillButton(
                            text = if (state.authBusy) "جارٍ التنفيذ..." else if (authMode == 0) "دخول" else "إنشاء الحساب",
                            enabled = !state.authBusy,
                            onClick = {
                                if (authMode == 0) viewModel.login(ident, pw)
                                else viewModel.register(ident, name, pw, email, phone)
                            },
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (authMode == 0) {
                            AlaisaiPillButton(
                                text = tr("نسيت كلمة المرور؟"),
                                onClick = { showForgot = true },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        HorizontalDivider(color = g.border)
                        if (state.authProviders.google) {
                            var showGoogleTokenBox by rememberSaveable { mutableStateOf(false) }
                            var googleIdTokenInput by remember { mutableStateOf("") }
                            AlaisaiPillButton(
                                text = tr("الدخول عبر Google"),
                                enabled = !state.authBusy,
                                onClick = { showGoogleTokenBox = !showGoogleTokenBox },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (showGoogleTokenBox) {
                                Text(
                                    text = tr("أدخل رمز Google ID Token للتحقق الآمن عبر الخادم (POST v1/auth/google)."),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = g.muted,
                                )
                                AlaisaiFieldInput(
                                    value = googleIdTokenInput,
                                    onValueChange = { googleIdTokenInput = it },
                                    placeholder = tr("Google ID Token"),
                                    visualTransformation = PasswordVisualTransformation(),
                                )
                                AlaisaiPillButton(
                                    text = if (state.authBusy) tr("جارٍ التحقق...") else tr("تأكيد الدخول عبر Google"),
                                    enabled = !state.authBusy && googleIdTokenInput.trim().length >= 20,
                                    onClick = {
                                        val tok = googleIdTokenInput
                                        googleIdTokenInput = ""
                                        showGoogleTokenBox = false
                                        viewModel.signInWithGoogle(tok)
                                    },
                                    containerColor = g.accent,
                                    contentColor = g.accentInk,
                                    borderColor = g.accent,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        } else {
                            Text(
                                text = tr("الدخول عبر Google غير مفعّل حالياً في إعدادات الخادم."),
                                style = MaterialTheme.typography.labelSmall,
                                color = g.muted,
                            )
                        }
                        HorizontalDivider(color = g.border)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            AlaisaiPillButton(
                                text = tr("الخصوصية"),
                                onClick = { legalDialogTab = LegalTab.PRIVACY },
                            )
                            AlaisaiPillButton(
                                text = tr("الشروط"),
                                onClick = { legalDialogTab = LegalTab.TERMS },
                            )
                            AlaisaiPillButton(
                                text = tr("حذف الحساب"),
                                onClick = { legalDialogTab = LegalTab.DELETE_ACCOUNT },
                            )
                        }
                    }
                }
            }
        }
        val activeLegalOut = legalDialogTab
        if (activeLegalOut != null) {
            LegalInfoDialog(
                initialTab = activeLegalOut,
                signedIn = false,
                onDismiss = { legalDialogTab = null },
            )
        }
        return
    }

    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var showEditDialog by remember { mutableStateOf(false) }
    var showContactDialog by remember { mutableStateOf(false) }
    var showRenameDevice by remember { mutableStateOf(false) }
    var signedInLegalTab by remember { mutableStateOf<LegalTab?>(null) }
    var devLabel by remember { mutableStateOf("") }
    var searchInput by remember(user.id) { mutableStateOf(state.userSearchQuery) }

    LaunchedEffect(user.id) {
        viewModel.loadMyDevices()
        viewModel.loadMyActivity()
        viewModel.refreshPendingGuardChallenges()
        viewModel.refreshFriends()
        viewModel.loadGroups()
    }

    LaunchedEffect(searchInput) {
        val trimmed = searchInput.trim()
        if (trimmed.length < 2) {
            if (state.userSearchQuery.isNotBlank() || state.searchResults.isNotEmpty()) {
                viewModel.searchUsers(searchInput)
            }
            return@LaunchedEffect
        }
        delay(350L)
        viewModel.searchUsers(trimmed)
    }

    val userAvatarUrl = remember(user.id, user.av) {
        if (user.id > 0 && user.av > 0L) ServerEndpoints.avatarUrl(user.id, user.av) else null
    }
    val contactText = remember(user.email, user.phone) {
        ProfileParityHelper.contactSummary(user.email, user.phone)
    }
    val showEmailVerify = ProfileParityHelper.shouldShowEmailVerifyBanner(user, state.emailVerifyNeeded)

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(g.panel),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        state.authNotice?.let { msg ->
            item {
                AlaisaiPanel(backgroundColor = g.success.copy(alpha = 0.14f), borderColor = g.success) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(msg, color = g.success, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        IconButton(onClick = viewModel::clearAuthNotice, modifier = Modifier.size(26.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = tr("إغلاق"), tint = g.success, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
        state.authError?.let { err ->
            item {
                AlaisaiPanel(backgroundColor = g.dangerBtn.copy(alpha = 0.18f), borderColor = g.dangerBtn) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(err, color = g.danger, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        IconButton(onClick = viewModel::clearAuthError, modifier = Modifier.size(26.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = tr("إغلاق"), tint = g.danger, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // 1. Profile Hero Card (matches reference Screenshot 1)
        item {
            AlaisaiPanel(contentPadding = 16.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    ProfileAvatarCircle(
                        name = user.name,
                        avatarUrl = userAvatarUrl,
                        size = 72.dp,
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = user.name,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = g.text,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = g.panel2,
                            border = BorderStroke(1.dp, g.border),
                        ) {
                            Text(
                                text = tr(ProfileParityHelper.accountKindShortLabel(user.kind)),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = g.accent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                if (user.bio.isNotBlank()) {
                    Text(
                        text = user.bio,
                        style = MaterialTheme.typography.bodyMedium,
                        color = g.text.copy(alpha = 0.9f),
                    )
                }
                if (contactText.isNotBlank()) {
                    Text(
                        text = "📧 $contactText",
                        style = MaterialTheme.typography.bodySmall,
                        color = g.muted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                AlaisaiPillButton(
                    text = tr("✏️ منشور جديد"),
                    onClick = onOpenNewPost,
                    containerColor = g.accent,
                    contentColor = g.accentInk,
                    borderColor = g.accent,
                    modifier = Modifier.fillMaxWidth(),
                )
                AlaisaiPillButton(
                    text = tr("⚙️ تعديل الملف والأمان"),
                    onClick = { showEditDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AlaisaiPillButton(
                        text = tr("👁 صفحتي العامة"),
                        onClick = { viewModel.openPublicProfile(user.id) },
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(
                        text = tr("خروج"),
                        onClick = viewModel::logout,
                        containerColor = g.dangerBtn.copy(alpha = 0.22f),
                        contentColor = g.danger,
                        borderColor = g.dangerBtn,
                    )
                }
                AlaisaiPillButton(
                    text = tr("✉️ تواصل مع المالك / بلاغ"),
                    onClick = {
                        viewModel.clearContactMessage()
                        showContactDialog = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // Pending Trusted-Device Guard Challenges (shown prominently when active)
        if (state.pendingGuardChallenges.isNotEmpty() || state.guardAnswerCode != null) {
            item {
                AlaisaiPanel(
                    backgroundColor = g.warn.copy(alpha = 0.12f),
                    borderColor = g.warn,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "🛡️ ${tr("طلبات دخول الأجهزة الموثوقة")} (${state.pendingGuardChallenges.size})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = tr("تحديث"),
                            onClick = viewModel::refreshPendingGuardChallenges,
                            enabled = !state.guardAnswerBusy,
                        )
                    }
                    state.guardAnswerCode?.let { code ->
                        AlaisaiPanel(backgroundColor = g.success.copy(alpha = 0.14f), borderColor = g.success, contentPadding = 10.dp) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${tr("رمز التأكيد:")} $code",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = g.success,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    AlaisaiPillButton(
                                        text = tr("نسخ الرمز"),
                                        onClick = {
                                            clipboard.setText(AnnotatedString(code))
                                            viewModel.showMessage("تم نسخ رمز التأكيد")
                                        },
                                        containerColor = g.success,
                                        contentColor = g.onSuccess,
                                        borderColor = g.success,
                                    )
                                    AlaisaiPillButton(
                                        text = tr("إخفاء"),
                                        onClick = viewModel::clearGuardAnswerCode,
                                    )
                                }
                            }
                        }
                    }
                    state.pendingGuardChallenges.forEach { ch ->
                        val kindLabel = if (ch.kind == "pwreset") tr("استعادة كلمة مرور") else tr("دخول من جهاز جديد")
                        AlaisaiPanel(backgroundColor = g.panel, borderColor = g.border, contentPadding = 10.dp) {
                            Text(
                                text = "$kindLabel · ${ch.label.ifBlank { ch.id.take(8) }}",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                color = g.text,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AlaisaiPillButton(
                                    text = tr("نعم، هذا أنا"),
                                    onClick = { viewModel.answerGuardChallenge(ch.id, approve = true) },
                                    enabled = !state.guardAnswerBusy,
                                    containerColor = g.success,
                                    contentColor = g.onSuccess,
                                    borderColor = g.success,
                                    modifier = Modifier.weight(1f),
                                )
                                AlaisaiPillButton(
                                    text = tr("لا، ليس أنا"),
                                    onClick = { viewModel.answerGuardChallenge(ch.id, approve = false) },
                                    enabled = !state.guardAnswerBusy,
                                    containerColor = g.dangerBtn,
                                    contentColor = g.toolbarInk,
                                    borderColor = g.dangerBtn,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Trusted Devices Card (matches reference Screenshot 2 & community.js:784–789)
        item {
            AlaisaiPanel {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = tr("📱 أجهزتي المعتمدة والموثوقة"),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(
                        text = tr("تحديث"),
                        onClick = {
                            viewModel.loadMyDevices()
                            viewModel.refreshPendingGuardChallenges()
                        },
                    )
                }
                Text(
                    text = tr("الأجهزة المرتبطة بحسابك لتسجيل الدخول المباشر واستلام إشعارات التحقق الفوري. يمكنك إضافة/تسمية أو إزالة أي جهاز من هنا دون تعديل الكود."),
                    style = MaterialTheme.typography.bodySmall,
                    color = g.muted,
                )
                if (state.trustedDevices.isEmpty()) {
                    Text(
                        text = tr("جارٍ تحميل الأجهزة المعتمدة أو لم يُربط جهاز إضافي بعد."),
                        style = MaterialTheme.typography.labelSmall,
                        color = g.muted,
                    )
                } else {
                    state.trustedDevices.forEach { d ->
                        val isCur = ProfileParityHelper.isCurrentDevice(d.did, state.currentDeviceId)
                        val canRem = ProfileParityHelper.canRemoveDevice(d.did, state.currentDeviceId, state.trustedDevices.size)
                        val lastDate = ProfileParityHelper.formatArabicDate(d.last)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = g.panel2,
                            border = BorderStroke(1.dp, if (isCur) g.accent.copy(alpha = 0.55f) else g.border),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = d.label.ifBlank { tr("جهاز") },
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = g.text,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (isCur) {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = g.accent.copy(alpha = 0.16f),
                                                border = BorderStroke(1.dp, g.accent.copy(alpha = 0.5f)),
                                            ) {
                                                Text(
                                                    text = tr("هذا الجهاز"),
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = g.accent,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
                                                )
                                            }
                                        }
                                    }
                                    if (lastDate.isNotBlank()) {
                                        Text(
                                            text = "${tr("آخر استخدام")} $lastDate",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = g.muted,
                                        )
                                    }
                                }
                                if (canRem) {
                                    AlaisaiPillButton(
                                        text = tr("إزالة"),
                                        onClick = { viewModel.removeDevice(d.did) },
                                        containerColor = g.dangerBtn,
                                        contentColor = g.toolbarInk,
                                        borderColor = g.dangerBtn,
                                    )
                                }
                            }
                        }
                    }
                }
                if (showRenameDevice) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiFieldInput(
                            value = devLabel,
                            onValueChange = { if (it.length <= 40) devLabel = it },
                            placeholder = tr("اسم هذا الجهاز (مثال: هاتفي)"),
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = tr("حفظ"),
                            onClick = {
                                viewModel.labelCurrentDevice(devLabel)
                                devLabel = ""
                                showRenameDevice = false
                            },
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                        )
                    }
                }
                AlaisaiPillButton(
                    text = tr("➕ ربط / تسمية هذا الجهاز"),
                    onClick = { showRenameDevice = !showRenameDevice },
                    containerColor = g.accent,
                    contentColor = g.accentInk,
                    borderColor = g.accent,
                    modifier = Modifier.fillMaxWidth(),
                )
                AlaisaiPillButton(
                    text = tr("📧 الهاتف والبريد للتحقق"),
                    onClick = { showEditDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // 3. Email Verification Card (matches reference Screenshot 2 & community.js:911–918)
        if (showEmailVerify) {
            item {
                AlaisaiPanel(borderColor = g.warn.copy(alpha = 0.65f)) {
                    Text(
                        text = tr("✉️ أكّد بريدك الإلكتروني"),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    val targetEmail = user.email?.takeIf { it.isNotBlank() } ?: ""
                    Text(
                        text = if (targetEmail.isNotBlank()) {
                            "${tr("أرسلنا رمزاً من 6 أرقام إلى بريدك")} ($targetEmail). ${tr("أدخله لتأكيد حسابك. إن لم يصل فتفقّد البريد المزعج أو اطلب إعادة الإرسال.")}"
                        } else {
                            tr("أدخل الرمز المكوّن من 6 أرقام لتأكيد بريدك الإلكتروني أو اطلب إعادة الإرسال.")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = g.muted,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            AlaisaiFieldInput(
                                value = codeInput,
                                onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) codeInput = it },
                                placeholder = "••••••",
                                modifier = Modifier.weight(1f),
                            )
                        }
                        AlaisaiPillButton(
                            text = tr("تأكيد"),
                            onClick = {
                                viewModel.verifyEmailCode(codeInput)
                                codeInput = ""
                            },
                            enabled = !state.authBusy,
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                        )
                        AlaisaiPillButton(
                            text = tr("🔁 إعادة الإرسال"),
                            onClick = viewModel::resendEmailCode,
                            enabled = !state.authBusy,
                        )
                    }
                }
            }
        }

        // 4. My Activity 3x2 Stat Grid & Highlights (matches reference Screenshot 3 & community.js:935–943)
        item {
            val act = state.myActivity
            AlaisaiPanel {
                Text(
                    text = tr("📊 نشاطي"),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = g.text,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActivityStatCard(count = act?.followers ?: 0, label = tr("متابِع"), modifier = Modifier.weight(1f))
                    ActivityStatCard(count = act?.following ?: 0, label = tr("أتابعهم"), modifier = Modifier.weight(1f))
                    ActivityStatCard(count = act?.friends ?: 0, label = tr("أصدقاء"), modifier = Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActivityStatCard(count = act?.posts ?: 0, label = tr("منشور"), modifier = Modifier.weight(1f))
                    ActivityStatCard(count = act?.reacts ?: 0, label = tr("تفاعل"), modifier = Modifier.weight(1f))
                    ActivityStatCard(count = act?.comments ?: 0, label = tr("تعليق"), modifier = Modifier.weight(1f))
                }
                if (act != null && act.newFollowers.isNotEmpty()) {
                    HorizontalDivider(color = g.border, thickness = 1.dp)
                    Text(
                        text = tr("أحدث المتابعين"),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    act.newFollowers.take(5).forEach { fl ->
                        val avUrl = if (fl.id > 0 && fl.av > 0L) ServerEndpoints.avatarUrl(fl.id, fl.av) else null
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { viewModel.openPublicProfile(fl.id) }
                                .padding(vertical = 4.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ProfileAvatarCircle(name = fl.name, avatarUrl = avUrl, size = 32.dp)
                            Text(
                                text = fl.name,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = g.text,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = ProfileParityHelper.formatTimeAgoArabic(fl.ts),
                                style = MaterialTheme.typography.labelSmall,
                                color = g.muted,
                            )
                        }
                    }
                }
                if (act != null && act.recent.isNotEmpty()) {
                    HorizontalDivider(color = g.border, thickness = 1.dp)
                    Text(
                        text = tr("أحدث التعليقات على منشوراتي"),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    act.recent.take(5).forEach { cm ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { if (cm.by.id > 0) viewModel.openPublicProfile(cm.by.id) }
                                .padding(vertical = 3.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text(
                                text = "${cm.by.name}: ${cm.text}",
                                style = MaterialTheme.typography.bodySmall,
                                color = g.text,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = ProfileParityHelper.formatTimeAgoArabic(cm.ts),
                                style = MaterialTheme.typography.labelSmall,
                                color = g.muted,
                            )
                        }
                    }
                }
                if (act != null && act.top.isNotEmpty()) {
                    HorizontalDivider(color = g.border, thickness = 1.dp)
                    Text(
                        text = tr("الأكثر تفاعلاً"),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    act.top.take(5).forEach { top ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = top.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = g.text,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "❤ ${top.rx} • 💬 ${top.cm}",
                                style = MaterialTheme.typography.labelSmall,
                                color = g.muted,
                            )
                        }
                    }
                }
            }
        }

        // 5. Search People by Name (matches reference Screenshot 3 & community.js:920–933)
        item {
            AlaisaiPanel {
                Text(
                    text = tr("🔍 ابحث عن شخص بالاسم"),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = g.text,
                )
                AlaisaiFieldInput(
                    value = searchInput,
                    onValueChange = { searchInput = it },
                    placeholder = tr("اكتب حرفين على الأقل من الاسم…"),
                )
                val searchErr = state.userSearchError
                when {
                    state.userSearchBusy -> Text(
                        text = tr("⏳ جارٍ البحث…"),
                        style = MaterialTheme.typography.bodySmall,
                        color = g.muted,
                    )
                    searchErr != null -> Text(
                        text = tr(searchErr),
                        style = MaterialTheme.typography.bodySmall,
                        color = g.danger,
                    )
                    searchInput.trim().length >= 2 && state.searchResults.isEmpty() -> Text(
                        text = tr("لا نتائج بهذا الاسم"),
                        style = MaterialTheme.typography.bodySmall,
                        color = g.muted,
                    )
                    state.searchResults.isNotEmpty() -> {
                        state.searchResults.forEach { u ->
                            val uAv = if (u.id > 0 && u.av > 0L) ServerEndpoints.avatarUrl(u.id, u.av) else null
                            val fBadge = ProfileParityHelper.friendBadgeLabel(u.friend)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = g.panel2,
                                border = BorderStroke(1.dp, g.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.openPublicProfile(u.id) },
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    ProfileAvatarCircle(name = u.name, avatarUrl = uAv, size = 36.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = u.name,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                            color = g.text,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (u.bio.isNotBlank()) {
                                            Text(
                                                text = u.bio,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = g.muted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    if (fBadge.isNotBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = g.accent.copy(alpha = 0.14f),
                                        ) {
                                            Text(
                                                text = tr(fBadge),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = g.accent,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    } else if (u.following) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = g.success.copy(alpha = 0.14f),
                                        ) {
                                            Text(
                                                text = tr("✔ تتابعه"),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = g.success,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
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

        // 6. Friends Summary Card (matches reference Screenshot 3)
        item {
            AlaisaiPanel {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${tr("🤝 الأصدقاء")} (${state.friends.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    if (state.friends.isNotEmpty()) {
                        AlaisaiPillButton(text = tr("عرض الكل"), onClick = onOpenFriendsTab)
                    }
                }
                if (state.friends.isEmpty()) {
                    Text(
                        text = tr("لا أصدقاء بعد. افتح صفحة أي حساب من المنشورات وأرسل له طلباً."),
                        style = MaterialTheme.typography.bodySmall,
                        color = g.muted,
                    )
                } else {
                    state.friends.take(5).forEach { fr ->
                        val fAv = if (fr.id > 0 && fr.av > 0L) ServerEndpoints.avatarUrl(fr.id, fr.av) else null
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { viewModel.openPublicProfile(fr.id) }
                                .padding(vertical = 4.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ProfileAvatarCircle(name = fr.name, avatarUrl = fAv, size = 34.dp)
                            Text(
                                text = fr.name,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = g.text,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            AlaisaiPillButton(text = tr("صفحة"), onClick = { viewModel.openPublicProfile(fr.id) })
                        }
                    }
                }
            }
        }

        // 7. Private Groups Summary Card (matches reference Screenshot 3)
        item {
            AlaisaiPanel {
                Text(
                    text = "${tr("🔒 المجموعات الخاصة")} (${state.groups.size})",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = g.text,
                )
                Text(
                    text = tr("أنشئ مجموعة مغلقة لأصدقائك أو فريقك أو عملائك، لا يراها غيرهم."),
                    style = MaterialTheme.typography.bodySmall,
                    color = g.muted,
                )
                state.groups.take(4).forEach { grp ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { viewModel.openGroupDetail(grp.id) }
                            .padding(vertical = 4.dp, horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "🔒 ${grp.name}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = g.text,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${grp.members} ${tr("أعضاء")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = g.muted,
                        )
                    }
                }
                AlaisaiPillButton(
                    text = tr("➕ مجموعة جديدة"),
                    onClick = onOpenFriendsTab,
                    containerColor = g.accent,
                    contentColor = g.accentInk,
                    borderColor = g.accent,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // 8. Legal: Privacy Policy, Terms & Delete Account (Google Play v2.33.0 parity)
        item {
            AlaisaiPanel {
                Text(
                    text = tr("🔒 الخصوصية والشروط وحذف الحساب"),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = g.text,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AlaisaiPillButton(
                        text = tr("الخصوصية"),
                        onClick = { signedInLegalTab = LegalTab.PRIVACY },
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(
                        text = tr("الشروط"),
                        onClick = { signedInLegalTab = LegalTab.TERMS },
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(
                        text = tr("حذف الحساب"),
                        onClick = { signedInLegalTab = LegalTab.DELETE_ACCOUNT },
                        containerColor = g.dangerBtn.copy(alpha = 0.16f),
                        contentColor = g.danger,
                        borderColor = g.dangerBtn.copy(alpha = 0.6f),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    val activeLegalIn = signedInLegalTab
    if (activeLegalIn != null) {
        LegalInfoDialog(
            initialTab = activeLegalIn,
            signedIn = true,
            onRequestDeleteAccount = {
                signedInLegalTab = null
                showDeleteDialog = true
            },
            onContactOwner = {
                signedInLegalTab = null
                viewModel.clearContactMessage()
                showContactDialog = true
            },
            onDismiss = { signedInLegalTab = null },
        )
    }

    if (showContactDialog) {
        ContactOwnerDialog(
            initialName = user.name,
            initialPhone = user.phone.orEmpty(),
            busy = state.contactBusy,
            message = state.contactMessage,
            onDismiss = { showContactDialog = false },
            onSend = { kind, name, phone, subject, text ->
                viewModel.sendSupportMessage(kind, name, phone, subject, text)
            },
        )
    }

    if (state.groupDetailLoading || state.selectedGroupDetail != null || state.groupDetailError != null) {
        GroupDetailDialog(
            loading = state.groupDetailLoading,
            detail = state.selectedGroupDetail,
            error = state.groupDetailError,
            myUserId = user.id,
            friends = state.friends,
            onDismiss = viewModel::closeGroupDetail,
            onInvite = { gid, uid -> viewModel.performGroupOp(gid, "invite", uid) },
            onKick = { gid, uid -> viewModel.performGroupOp(gid, "kick", uid) },
            onLeave = { gid -> viewModel.performGroupOp(gid, "leave") },
            onDelete = { gid -> viewModel.performGroupOp(gid, "delete") },
            onAccept = { gid -> viewModel.performGroupOp(gid, "accept") },
            onDecline = { gid -> viewModel.performGroupOp(gid, "decline") },
        )
    }

    // Edit Profile & Security Dialog (matches community.js:833–855)
    if (showEditDialog) {
        EditProfileDialog(
            user = user,
            busy = state.authBusy,
            initialAvatarUrl = userAvatarUrl,
            onSave = { nameVal, bioVal, phoneVal, emailVal, kindVal, showcVal, avDataUrl ->
                viewModel.updateProfile(nameVal, bioVal, phoneVal, emailVal, kindVal, showcVal, avDataUrl)
                showEditDialog = false
            },
            onRequestDeleteAccount = {
                showEditDialog = false
                showDeleteDialog = true
            },
            onDismiss = { showEditDialog = false },
        )
    }

    // Public Profile Dialog (GET v1/u/{id})
    if (state.publicProfileLoading || state.publicProfile != null || state.publicProfileError != null) {
        PublicProfileDialog(
            loading = state.publicProfileLoading,
            profile = state.publicProfile,
            error = state.publicProfileError,
            myUserId = user.id,
            onFollowToggle = { id, off -> viewModel.followPublicProfile(id, off) },
            onFriendOp = { id, op -> viewModel.friendFromProfile(id, op) },
            onDismiss = viewModel::closePublicProfile,
        )
    }

    if (showDeleteDialog) {
        Dialog(
            onDismissRequest = { showDeleteDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { showDeleteDialog = false }
                    .padding(12.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                    Text(tr("حذف الحساب نهائياً"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.danger)
                    Text(
                        text = tr("يحذف حسابك نهائياً مع منشوراتك وتعليقاتك وملفاتك ومجموعاتك وصداقاتك ومحفظتك ورصيدك ومشترياتك وإشعاراتك من الخادم. لا يمكن التراجع ولا يُسترد الرصيد."),
                        style = MaterialTheme.typography.bodySmall,
                        color = g.muted,
                    )
                    AlaisaiFieldInput(
                        value = deletePw,
                        onValueChange = { deletePw = it },
                        placeholder = tr("أدخل كلمة المرور للتأكيد"),
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AlaisaiPillButton(
                            text = tr("حذف نهائياً"),
                            onClick = {
                                viewModel.deleteAccount(deletePw)
                                deletePw = ""
                                showDeleteDialog = false
                            },
                            containerColor = g.dangerBtn,
                            contentColor = g.toolbarInk,
                            borderColor = g.dangerBtn,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(text = tr("إلغاء"), onClick = { showDeleteDialog = false })
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileAvatarCircle(
    name: String,
    avatarUrl: String?,
    size: Dp,
    previewBitmap: Bitmap? = null,
) {
    val g = LocalAlaisaiGlass.current
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(g.accent),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = ProfileParityHelper.avatarInitial(name),
            color = g.accentInk,
            fontWeight = FontWeight.ExtraBold,
            fontSize = (size.value * 0.42f).sp,
            textAlign = TextAlign.Center,
        )
        when {
            previewBitmap != null -> Image(
                bitmap = previewBitmap.asImageBitmap(),
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            !avatarUrl.isNullOrBlank() -> AsyncImage(
                model = avatarUrl,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun ActivityStatCard(
    count: Int,
    label: String,
    modifier: Modifier = Modifier,
) {
    val g = LocalAlaisaiGlass.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = g.panel2,
        border = BorderStroke(1.dp, g.border),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = g.text,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = g.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditProfileDialog(
    user: io.github.bakil309275.alaisai.core.network.model.UserPrivateDto,
    busy: Boolean,
    initialAvatarUrl: String?,
    onSave: (name: String, bio: String, phone: String, email: String, kind: String, showc: Boolean, avDataUrl: String?) -> Unit,
    onRequestDeleteAccount: () -> Unit,
    onDismiss: () -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    val context = LocalContext.current
    var editName by remember(user.id) { mutableStateOf(user.name) }
    var editKind by remember(user.id) { mutableStateOf(user.kind.ifBlank { ProfileParityHelper.KIND_PERSON }) }
    var editEmail by remember(user.id) { mutableStateOf(user.email.orEmpty()) }
    var editPhone by remember(user.id) { mutableStateOf(user.phone.orEmpty()) }
    var editShowC by remember(user.id) { mutableStateOf(user.showc) }
    var editBio by remember(user.id) { mutableStateOf(user.bio) }
    var pendingAvDataUrl by remember(user.id) { mutableStateOf<String?>(null) }
    var previewBitmap by remember(user.id) { mutableStateOf<Bitmap?>(null) }
    var removeAvatar by remember(user.id) { mutableStateOf(false) }
    var avError by remember { mutableStateOf<String?>(null) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        avError = null
        val encoded = encodeSquareAvatarDataUrl(context, uri)
        if (encoded != null) {
            pendingAvDataUrl = encoded.first
            previewBitmap = encoded.second
            removeAvatar = false
        } else {
            avError = "تعذّرت معالجة الصورة"
        }
    }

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
                .padding(12.dp),
            contentAlignment = Alignment.Center,
        ) {
            AlaisaiDialogFrame(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = false) {},
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = tr("⚙️ تعديل الملف الشخصي"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ProfileAvatarCircle(
                            name = editName,
                            avatarUrl = if (removeAvatar) null else initialAvatarUrl,
                            size = 64.dp,
                            previewBitmap = if (removeAvatar) null else previewBitmap,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                AlaisaiPillButton(
                                    text = tr("🖼 اختيار صورة"),
                                    onClick = { imagePicker.launch("image/*") },
                                )
                                AlaisaiPillButton(
                                    text = tr("إزالة الصورة"),
                                    onClick = {
                                        removeAvatar = true
                                        previewBitmap = null
                                        pendingAvDataUrl = ""
                                    },
                                )
                            }
                            Text(
                                text = tr("دائرة الحساب تعرض صورتك، وبدونها أول حرف من اسمك."),
                                style = MaterialTheme.typography.labelSmall,
                                color = g.muted,
                            )
                        }
                    }
                    avError?.let { msg ->
                        Text(tr(msg), style = MaterialTheme.typography.labelSmall, color = g.danger)
                    }
                    AlaisaiFieldInput(
                        value = editName,
                        onValueChange = { if (it.length <= ProfileParityHelper.MAX_NAME_LEN) editName = it },
                        placeholder = tr("الاسم الظاهر"),
                    )
                    Text(
                        text = tr("نوع الحساب"),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ProfileParityHelper.ALL_ACCOUNT_KINDS.forEach { k ->
                            val selected = editKind == k
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) g.accent else g.panel2,
                                border = BorderStroke(1.dp, if (selected) g.accent else g.border),
                                modifier = Modifier.clickable { editKind = k },
                            ) {
                                Text(
                                    text = tr(ProfileParityHelper.accountKindShortLabel(k)),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (selected) g.accentInk else g.text,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        AlaisaiFieldInput(
                            value = editEmail,
                            onValueChange = { if (it.length <= ProfileParityHelper.MAX_EMAIL_LEN) editEmail = it },
                            placeholder = tr("البريد الإلكتروني"),
                        )
                        AlaisaiFieldInput(
                            value = editPhone,
                            onValueChange = { if (it.length <= ProfileParityHelper.MAX_PHONE_LEN) editPhone = it },
                            placeholder = tr("رقم الهاتف"),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = tr("إظهار البريد والهاتف في صفحتي العامة (للعملاء)"),
                            style = MaterialTheme.typography.bodySmall,
                            color = g.text,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(checked = editShowC, onCheckedChange = { editShowC = it })
                    }
                    AlaisaiFieldInput(
                        value = editBio,
                        onValueChange = { if (it.length <= ProfileParityHelper.MAX_BIO_LEN) editBio = it },
                        placeholder = tr("عرّف الناس بك أو بنشاطك ومنتجاتك وخدماتك"),
                        singleLine = false,
                        minLines = 3,
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AlaisaiPillButton(
                            text = tr("💾 حفظ"),
                            onClick = { onSave(editName, editBio, editPhone, editEmail, editKind, editShowC, pendingAvDataUrl) },
                            enabled = !busy && editName.trim().length >= 2,
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(text = tr("إلغاء"), onClick = onDismiss)
                    }
                    HorizontalDivider(color = g.dangerBtn.copy(alpha = 0.5f), thickness = 1.dp)
                    AlaisaiPanel(borderColor = g.dangerBtn.copy(alpha = 0.7f), contentPadding = 10.dp) {
                        Text(
                            text = tr("🗑 حذف الحساب"),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.danger,
                        )
                        Text(
                            text = tr("يحذف حسابك نهائياً مع منشوراتك وتعليقاتك وملفاتك ومجموعاتك وصداقاتك ومحفظتك ورصيدك ومشترياتك وإشعاراتك من الخادم. لا يمكن التراجع ولا يُسترد الرصيد."),
                            style = MaterialTheme.typography.labelSmall,
                            color = g.muted,
                        )
                        AlaisaiPillButton(
                            text = tr("🗑 حذف حسابي نهائياً"),
                            onClick = onRequestDeleteAccount,
                            containerColor = g.dangerBtn.copy(alpha = 0.22f),
                            contentColor = g.danger,
                            borderColor = g.dangerBtn,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PublicProfileDialog(
    loading: Boolean,
    profile: PublicProfileResponse?,
    error: String?,
    myUserId: Int,
    onFollowToggle: (userId: Int, off: Boolean) -> Unit,
    onFriendOp: (userId: Int, op: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val g = LocalAlaisaiGlass.current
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
                .padding(14.dp),
            contentAlignment = Alignment.Center,
        ) {
            AlaisaiDialogFrame(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = false) {},
            ) {
                when {
                    loading -> Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = g.accent)
                    }
                    error != null -> {
                        Text(tr(error), color = g.danger, style = MaterialTheme.typography.bodyMedium)
                        AlaisaiPillButton(text = tr("إغلاق"), onClick = onDismiss, modifier = Modifier.fillMaxWidth())
                    }
                    profile != null -> {
                        val avUrl = if (profile.id > 0 && profile.av > 0L) ServerEndpoints.avatarUrl(profile.id, profile.av) else null
                        val joinedText = ProfileParityHelper.formatArabicDate(profile.joined)
                        val contact = ProfileParityHelper.contactSummary(profile.email, profile.phone)
                        Column(
                            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            ProfileAvatarCircle(name = profile.name, avatarUrl = avUrl, size = 76.dp)
                            Text(
                                text = profile.name,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                                color = g.text,
                            )
                            Text(
                                text = tr(ProfileParityHelper.accountKindLabel(profile.kind)),
                                style = MaterialTheme.typography.labelMedium,
                                color = g.accent,
                            )
                            if (profile.bio.isNotBlank()) {
                                Text(
                                    text = profile.bio,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = g.text,
                                    textAlign = TextAlign.Center,
                                )
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ActivityStatCard(count = profile.followers, label = tr("متابِع"), modifier = Modifier.weight(1f))
                                ActivityStatCard(count = profile.posts, label = tr("منشور"), modifier = Modifier.weight(1f))
                            }
                            if (contact.isNotBlank()) {
                                Text("📧 $contact", style = MaterialTheme.typography.bodySmall, color = g.muted)
                            }
                            if (joinedText.isNotBlank()) {
                                Text("${tr("عضو منذ")} $joinedText", style = MaterialTheme.typography.labelSmall, color = g.muted)
                            }
                            if (profile.links.isNotEmpty()) {
                                AlaisaiPanel(contentPadding = 10.dp) {
                                    profile.links.forEach { lk ->
                                        Text(
                                            text = "🔗 ${lk.n.ifBlank { lk.u }}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = g.accent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            if (profile.id != myUserId) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AlaisaiPillButton(
                                        text = if (profile.following) tr("إلغاء المتابعة") else tr("➕ متابعة"),
                                        onClick = { onFollowToggle(profile.id, profile.following) },
                                        containerColor = if (profile.following) g.panel2 else g.accent,
                                        contentColor = if (profile.following) g.text else g.accentInk,
                                        borderColor = if (profile.following) g.border else g.accent,
                                        modifier = Modifier.weight(1f),
                                    )
                                    when (profile.friend) {
                                        "friends" -> AlaisaiPillButton(
                                            text = tr("إزالة الصديق"),
                                            onClick = { onFriendOp(profile.id, "remove") },
                                            modifier = Modifier.weight(1f),
                                        )
                                        "incoming" -> AlaisaiPillButton(
                                            text = tr("قبول الصداقة"),
                                            onClick = { onFriendOp(profile.id, "accept") },
                                            containerColor = g.success,
                                            contentColor = g.onSuccess,
                                            borderColor = g.success,
                                            modifier = Modifier.weight(1f),
                                        )
                                        "sent" -> AlaisaiPillButton(
                                            text = tr("⏳ طلب مُرسَل"),
                                            onClick = {},
                                            enabled = false,
                                            modifier = Modifier.weight(1f),
                                        )
                                        else -> AlaisaiPillButton(
                                            text = tr("طلب صداقة"),
                                            onClick = { onFriendOp(profile.id, "send") },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                            AlaisaiPillButton(text = tr("إغلاق"), onClick = onDismiss, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
    }
}

private fun encodeSquareAvatarDataUrl(context: android.content.Context, uri: Uri): Pair<String, Bitmap>? {
    return runCatching {
        val src = SafeImageDecoder.decodeSampledBitmapFromUri(
            context = context,
            uri = uri,
            maxTargetPx = ProfileParityHelper.TARGET_AVATAR_PX,
        ) ?: return null
        var cropped: Bitmap? = null
        var scaled: Bitmap? = null
        try {
            val side = min(src.width, src.height)
            val x = (src.width - side) / 2
            val y = (src.height - side) / 2
            val croppedBmp = Bitmap.createBitmap(src, x, y, side, side)
            cropped = croppedBmp
            val target = min(ProfileParityHelper.TARGET_AVATAR_PX, side)
            val scaledBmp = if (croppedBmp.width == target && croppedBmp.height == target) {
                croppedBmp
            } else {
                Bitmap.createScaledBitmap(croppedBmp, target, target, true)
            }
            scaled = scaledBmp
            val qualities = listOf(82, 70, 55, 40, 30)
            for (q in qualities) {
                val out = ByteArrayOutputStream()
                scaledBmp.compress(Bitmap.CompressFormat.JPEG, q, out)
                val bytes = out.toByteArray()
                val dataUrl = "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
                if (dataUrl.length <= ProfileParityHelper.TARGET_AVATAR_LIMIT_BYTES) {
                    scaled = null // ownership transfers to caller
                    return Pair(dataUrl, scaledBmp)
                }
            }
            null
        } finally {
            if (scaled != null && scaled !== cropped && scaled !== src && !scaled.isRecycled) {
                scaled.recycle()
            }
            if (cropped != null && cropped !== src && !cropped.isRecycled) {
                cropped.recycle()
            }
            if (!src.isRecycled) {
                src.recycle()
            }
        }
    }.getOrNull()
}

@Composable
private fun VerifyMethodCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) g.accent.copy(alpha = 0.16f) else g.panel2,
        border = BorderStroke(1.dp, if (selected) g.accent else g.border),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = if (selected) g.accent else g.text,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = g.muted,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupDetailDialog(
    loading: Boolean,
    detail: GroupDetailResponse?,
    error: String?,
    myUserId: Int,
    friends: List<PublicUserDto>,
    onDismiss: () -> Unit,
    onInvite: (groupId: Int, friendUid: Int) -> Unit,
    onKick: (groupId: Int, memberUid: Int) -> Unit,
    onLeave: (groupId: Int) -> Unit,
    onDelete: (groupId: Int) -> Unit,
    onAccept: (groupId: Int) -> Unit,
    onDecline: (groupId: Int) -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    var confirmDelete by remember(detail?.group?.id) { mutableStateOf(false) }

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
                .padding(14.dp),
            contentAlignment = Alignment.Center,
        ) {
            AlaisaiDialogFrame(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = false) {}
                    .verticalScroll(rememberScrollState()),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = tr("🔒 تفاصيل المجموعة"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    AlaisaiPillButton(text = tr("إغلاق"), onClick = onDismiss)
                }

                val detailGroup = detail?.group
                when {
                    loading -> Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = g.accent, modifier = Modifier.size(28.dp))
                    }
                    error != null -> Text(text = tr(error), style = MaterialTheme.typography.bodySmall, color = g.danger)
                    detail != null && detailGroup != null -> {
                        val grp = detailGroup
                        val memberIds = detail.members.map { it.id }.toSet()
                        val pendingIds = detail.pending.map { it.id }.toSet()
                        val invitableFriends = friends.filter {
                            Batch20ParityHelper.canInviteFriendToGroup(it.id, memberIds, pendingIds, detail.mine)
                        }

                        Text(
                            text = grp.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                        )
                        if (grp.descr.isNotBlank()) {
                            Text(text = grp.descr, style = MaterialTheme.typography.bodySmall, color = g.muted)
                        }

                        if (detail.invited) {
                            Text(
                                text = tr("تمت دعوتك للانضمام إلى هذه المجموعة الخاصة."),
                                style = MaterialTheme.typography.bodySmall,
                                color = g.warn,
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AlaisaiPillButton(
                                    text = tr("✅ قبول"),
                                    onClick = { onAccept(grp.id) },
                                    containerColor = g.success,
                                    contentColor = g.accentInk,
                                    borderColor = g.success,
                                    modifier = Modifier.weight(1f),
                                )
                                AlaisaiPillButton(
                                    text = tr("✖ رفض"),
                                    onClick = { onDecline(grp.id) },
                                    containerColor = g.dangerBtn.copy(alpha = 0.22f),
                                    contentColor = g.danger,
                                    borderColor = g.dangerBtn,
                                )
                            }
                        } else {
                            HorizontalDivider(color = g.border)
                            Text(
                                text = "${tr("الأعضاء")} (${detail.members.size})",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = g.text,
                            )
                            detail.members.forEach { m ->
                                val avUrl = if (m.id > 0 && m.av > 0L) ServerEndpoints.avatarUrl(m.id, m.av) else null
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    ProfileAvatarCircle(name = m.name, avatarUrl = avUrl, size = 34.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = m.name,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = g.text,
                                        )
                                        if (m.role == "o" || m.id == grp.owner) {
                                            Text(text = tr("مالك المجموعة"), style = MaterialTheme.typography.labelSmall, color = g.accent)
                                        }
                                    }
                                    if (detail.mine && m.id != myUserId) {
                                        AlaisaiPillButton(
                                            text = tr("إزالة"),
                                            onClick = { onKick(grp.id, m.id) },
                                            containerColor = g.dangerBtn.copy(alpha = 0.2f),
                                            contentColor = g.danger,
                                            borderColor = g.dangerBtn,
                                        )
                                    }
                                }
                            }

                            if (detail.mine && detail.pending.isNotEmpty()) {
                                HorizontalDivider(color = g.border)
                                Text(
                                    text = "${tr("دعوات معلّقة")} (${detail.pending.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = g.warn,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    detail.pending.forEach { p ->
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = g.panel2,
                                            border = BorderStroke(1.dp, g.border),
                                        ) {
                                            Text(
                                                text = "⏳ ${p.name}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = g.muted,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            if (detail.mine) {
                                HorizontalDivider(color = g.border)
                                Text(
                                    text = tr("➕ دعوة صديق للمجموعة"),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = g.text,
                                )
                                if (invitableFriends.isEmpty()) {
                                    Text(
                                        text = tr("لا يوجد أصدقاء إضافيون متاحون للدعوة حالياً."),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = g.muted,
                                    )
                                } else {
                                    invitableFriends.take(12).forEach { fr ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = fr.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = g.text,
                                                modifier = Modifier.weight(1f),
                                            )
                                            AlaisaiPillButton(
                                                text = tr("دعوة"),
                                                onClick = { onInvite(grp.id, fr.id) },
                                                containerColor = g.accent,
                                                contentColor = g.accentInk,
                                                borderColor = g.accent,
                                            )
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(color = g.border)
                            if (detail.mine) {
                                if (!confirmDelete) {
                                    AlaisaiPillButton(
                                        text = tr("🗑 حذف المجموعة"),
                                        onClick = { confirmDelete = true },
                                        containerColor = g.dangerBtn.copy(alpha = 0.22f),
                                        contentColor = g.danger,
                                        borderColor = g.dangerBtn,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                } else {
                                    Text(
                                        text = tr("سيتم حذف المجموعة وجميع منشوراتها نهائياً."),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = g.danger,
                                    )
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        AlaisaiPillButton(
                                            text = tr("تأكيد الحذف"),
                                            onClick = { onDelete(grp.id) },
                                            containerColor = g.danger,
                                            contentColor = g.accentInk,
                                            borderColor = g.danger,
                                            modifier = Modifier.weight(1f),
                                        )
                                        AlaisaiPillButton(
                                            text = tr("إلغاء"),
                                            onClick = { confirmDelete = false },
                                        )
                                    }
                                }
                            } else {
                                AlaisaiPillButton(
                                    text = tr("مغادرة المجموعة"),
                                    onClick = { onLeave(grp.id) },
                                    containerColor = g.dangerBtn.copy(alpha = 0.22f),
                                    contentColor = g.danger,
                                    borderColor = g.dangerBtn,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContactOwnerDialog(
    initialName: String,
    initialPhone: String,
    busy: Boolean,
    message: String?,
    onDismiss: () -> Unit,
    onSend: (kind: String, name: String, phone: String, subject: String, text: String) -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var kind by remember { mutableStateOf("inq") }
    var name by remember(initialName) { mutableStateOf(initialName) }
    var phone by remember(initialPhone) { mutableStateOf(initialPhone) }
    var subject by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var attachedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var localHint by remember { mutableStateOf<String?>(null) }

    val attachLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            attachedUris = (attachedUris + uris).distinct().take(10)
        }
    }

    LaunchedEffect(localHint) {
        if (localHint != null) {
            kotlinx.coroutines.delay(3_000L)
            localHint = null
        }
    }

    fun buildFormattedBody(): String {
        val parts = mutableListOf<String>()
        if (subject.isNotBlank()) parts += subject.trim()
        if (name.isNotBlank()) parts += name.trim()
        if (phone.isNotBlank()) parts += phone.trim()
        if (text.isNotBlank()) parts += text.trim()
        return parts.joinToString("\n\n")
    }

    fun displayFileName(uri: Uri): String {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment.orEmpty().ifBlank { "file" }
    }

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
                .padding(14.dp),
            contentAlignment = Alignment.Center,
        ) {
            AlaisaiDialogFrame(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = false) {}
                    .verticalScroll(rememberScrollState()),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = tr("✉️ تواصل مع المالك / بلاغ"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = tr("إغلاق"),
                            tint = g.muted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Text(
                    text = tr("تصل الرسائل المباشرة فوراً إلى صندوق الوارد الخاص بالمالك، ويمكنك إرفاق ملفات أو مشاركتها خارجياً."),
                    style = MaterialTheme.typography.labelSmall,
                    color = g.muted,
                )
                Text(
                    text = tr("نوع الرسالة"),
                    style = MaterialTheme.typography.labelSmall,
                    color = g.muted,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Batch20ParityHelper.MSG_KINDS.forEach { k ->
                        val active = kind == k
                        AlaisaiPillButton(
                            text = tr(Batch20ParityHelper.inboxKindLabel(k)),
                            onClick = { kind = k },
                            containerColor = if (active) g.accent else g.panel2,
                            contentColor = if (active) g.accentInk else g.text,
                            borderColor = if (active) g.accent else g.border,
                        )
                    }
                }
                AlaisaiFieldInput(
                    value = name,
                    onValueChange = { if (it.length <= Batch20ParityHelper.MAX_INBOX_NAME_LEN) name = it },
                    placeholder = tr("الاسم (اختياري)"),
                )
                AlaisaiFieldInput(
                    value = phone,
                    onValueChange = { if (it.length <= Batch20ParityHelper.MAX_INBOX_PHONE_LEN) phone = it },
                    placeholder = tr("رقم الهاتف (اختياري)"),
                )
                AlaisaiFieldInput(
                    value = subject,
                    onValueChange = { if (it.length <= Batch20ParityHelper.MAX_INBOX_SUBJECT_LEN) subject = it },
                    placeholder = tr("الموضوع (اختياري)"),
                )
                AlaisaiFieldInput(
                    value = text,
                    onValueChange = { if (it.length <= Batch20ParityHelper.MAX_INBOX_TEXT_LEN) text = it },
                    placeholder = tr("اكتب رسالتك أو تفاصيل البلاغ هنا…"),
                    singleLine = false,
                    minLines = 3,
                )
                AlaisaiPillButton(
                    text = if (attachedUris.isEmpty()) {
                        tr("📎 إرفاق ملفات أو صور من مدير الملفات")
                    } else {
                        "${tr("📎 المرفقات المضافة")}: ${attachedUris.size}"
                    },
                    onClick = { attachLauncher.launch(arrayOf("*/*")) },
                    containerColor = g.panel2,
                    contentColor = g.text,
                    borderColor = g.border,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (attachedUris.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        attachedUris.forEach { uri ->
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = g.panel2,
                                border = BorderStroke(1.dp, g.border),
                                modifier = Modifier.clickable {
                                    attachedUris = attachedUris.filterNot { it == uri }
                                },
                            ) {
                                Text(
                                    text = "${displayFileName(uri)} ✕",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = g.text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }
                if (localHint != null) {
                    Text(
                        text = tr(localHint.orEmpty()),
                        style = MaterialTheme.typography.bodySmall,
                        color = g.success,
                    )
                }
                if (message != null) {
                    Text(
                        text = tr(message),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (message.startsWith("✅")) g.success else g.danger,
                    )
                }
                AlaisaiPillButton(
                    text = tr("✉️ إرسال مباشر للمالك"),
                    enabled = !busy && Batch20ParityHelper.isValidInboxText(text),
                    onClick = { onSend(kind, name, phone, subject, text) },
                    containerColor = g.accent,
                    contentColor = g.accentInk,
                    borderColor = g.accent,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AlaisaiPillButton(
                        text = tr("📤 مشاركة مع الملفات"),
                        enabled = Batch20ParityHelper.isValidInboxText(text) || attachedUris.isNotEmpty(),
                        onClick = {
                            val body = buildFormattedBody()
                            val shareIntent = if (attachedUris.size > 1) {
                                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                                    type = "*/*"
                                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(attachedUris))
                                    putExtra(Intent.EXTRA_TEXT, body)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                            } else if (attachedUris.size == 1) {
                                val single = attachedUris.first()
                                Intent(Intent.ACTION_SEND).apply {
                                    type = context.contentResolver.getType(single) ?: "*/*"
                                    putExtra(Intent.EXTRA_STREAM, single)
                                    putExtra(Intent.EXTRA_TEXT, body)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                            } else {
                                Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, body)
                                }
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(shareIntent, "مشاركة"))
                            }
                        },
                    )
                    AlaisaiPillButton(
                        text = tr("📋 نسخ"),
                        enabled = buildFormattedBody().isNotBlank(),
                        onClick = {
                            clipboard.setText(AnnotatedString(buildFormattedBody()))
                            localHint = "✅ تم النسخ إلى الحافظة"
                        },
                    )
                    AlaisaiPillButton(text = tr("إغلاق"), onClick = onDismiss)
                }
            }
        }
    }
}

