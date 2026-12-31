package io.github.bakil309275.alaisai.feature.feed.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import coil3.compose.AsyncImage
import io.github.bakil309275.alaisai.core.design.component.AlaisaiDialogFrame
import io.github.bakil309275.alaisai.core.design.component.AlaisaiFieldInput
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPanel
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPillButton
import io.github.bakil309275.alaisai.core.design.component.AlaisaiStateMessage
import io.github.bakil309275.alaisai.core.design.component.OfflineStatusBanner
import io.github.bakil309275.alaisai.core.design.theme.BadgeOfficial
import io.github.bakil309275.alaisai.core.design.theme.LocalAlaisaiGlass
import io.github.bakil309275.alaisai.core.design.util.tr
import io.github.bakil309275.alaisai.core.media.MediaCachePolicy
import io.github.bakil309275.alaisai.core.media.VideoPlaybackStatus
import io.github.bakil309275.alaisai.core.media.VideoPlayerFactory
import io.github.bakil309275.alaisai.core.network.model.AlaisaiErrorFormatter
import io.github.bakil309275.alaisai.core.network.model.ExternalPageEntry
import io.github.bakil309275.alaisai.core.network.model.PostComposerParityHelper
import io.github.bakil309275.alaisai.core.network.model.ReactionKind
import io.github.bakil309275.alaisai.core.network.model.SafeUrlHelper
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Original Alaisai OS Pro v2.33.2 editorial feed styled with glass design tokens and wired to live Worker routes:
 * - GET /v1/posts (Paging 3 + Room offline cache)
 * - POST /v1/posts (compose)
 * - GET/POST /v1/posts/{id}/comments
 * - POST /v1/react (like/love/clap/wow/pray)
 * - POST /v1/report & DELETE /v1/posts/{id}
 */
@kotlin.OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FeedScreen(
    onEnterPip: () -> Unit,
    modifier: Modifier = Modifier,
    showHeader: Boolean = true,
    scope: String = FeedFilterHelper.DEFAULT_SCOPE,
    currentUserName: String? = null,
    currentUserAvatarUrl: String? = null,
    walletBalance: Double? = null,
    isOwner: Boolean = false,
    onOpenMyProfile: (() -> Unit)? = null,
    onRequestSignIn: (() -> Unit)? = null,
    onWalletBalanceChanged: ((Double) -> Unit)? = null,
    openComposeTrigger: Int = 0,
    onConsumeOpenCompose: (() -> Unit)? = null,
    availableAddons: List<Pair<String, String>> = emptyList(),
    availableGroups: List<Pair<Int, String>> = emptyList(),
    viewModel: FeedViewModel = hiltViewModel(),
) {
    val g = LocalAlaisaiGlass.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val globalPipState by viewModel.globalPipController.state.collectAsStateWithLifecycle()
    val lazyItems = viewModel.pagedPosts.collectAsLazyPagingItems()
    val listState = rememberLazyListState()
    val context = LocalContext.current

    var showComposeDialog by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(openComposeTrigger) {
        if (openComposeTrigger > 0) {
            showComposeDialog = true
            onConsumeOpenCompose?.invoke()
        }
    }
    var composeText by rememberSaveable { mutableStateOf("") }
    var composeLink by rememberSaveable { mutableStateOf("") }
    val composerJson = remember { Json { ignoreUnknownKeys = true } }
    val extPagesPrefs = remember(context) {
        context.getSharedPreferences("alaisai_external_pages", Context.MODE_PRIVATE)
    }
    var externalPages by remember(extPagesPrefs) {
        val raw = extPagesPrefs.getString("pages_json", null)
        val parsed = if (raw.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching { composerJson.decodeFromString<List<ExternalPageEntry>>(raw) }.getOrDefault(emptyList())
        }
        mutableStateOf(parsed)
    }
    val destSetSaver = remember {
        listSaver<Set<String>, String>(
            save = { it.toList() },
            restore = { it.toSet() },
        )
    }
    var selectedDestinations by rememberSaveable(scope, stateSaver = destSetSaver) {
        mutableStateOf(setOf(scope.ifBlank { PostComposerParityHelper.KEY_PLATFORM }))
    }
    var showDestDropdown by remember { mutableStateOf(false) }
    var showExternalPagesPanel by rememberSaveable { mutableStateOf(false) }
    var newPageType by rememberSaveable { mutableStateOf("facebook") }
    var newPageName by rememberSaveable { mutableStateOf("") }
    var newPageUrl by rememberSaveable { mutableStateOf("") }
    var composerNotice by remember { mutableStateOf<String?>(null) }
    var publishedSummary by remember {
        mutableStateOf<Triple<List<String>, List<ExternalPageEntry>, String>?>(null)
    }
    var reportTargetPostId by rememberSaveable { mutableStateOf<Int?>(null) }
    var reportReason by rememberSaveable { mutableStateOf("") }
    var commentDraft by rememberSaveable { mutableStateOf("") }

    fun persistExternalPages(next: List<ExternalPageEntry>) {
        externalPages = next
        runCatching {
            extPagesPrefs.edit().putString("pages_json", composerJson.encodeToString(next)).apply()
        }
    }

    LaunchedEffect(uiState.statusMessage) {
        if (uiState.statusMessage != null) {
            delay(3_800L)
            viewModel.clearStatusMessage()
        }
    }

    LaunchedEffect(composerNotice) {
        if (composerNotice != null) {
            delay(3_500L)
            composerNotice = null
        }
    }

    val multiFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.uploadAttachmentsFromUris(uris)
        }
    }

    val isOfflineError = lazyItems.loadState.refresh is LoadState.Error && lazyItems.itemCount > 0

    val activeMediaIndex by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val visible = layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) -1
            else {
                val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                visible.minByOrNull { kotlin.math.abs((it.offset + it.size / 2) - viewportCenter) }?.index ?: 0
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshSignedIn()
    }
    LaunchedEffect(scope) {
        viewModel.setScope(scope)
    }
    LaunchedEffect(walletBalance) {
        if (walletBalance != null) {
            viewModel.syncWalletBalance(walletBalance)
        }
    }

    val openLink: (String) -> Unit = { url ->
        if (SafeUrlHelper.isSafeWebUrl(url)) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url.trim())))
            }
        }
    }
    val sharePost: (FeedCardUiModel) -> Unit = { post ->
        val shareText = buildString {
            if (post.text.isNotBlank()) append(post.text).append("\n\n")
            append("عبر منصة العيسائي برو")
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        runCatching { context.startActivity(Intent.createChooser(intent, "مشاركة المنشور")) }
    }
    val openAuthor: (FeedCardUiModel) -> Unit = { post ->
        viewModel.openAuthorProfile(
            authorId = post.authorId,
            authorName = post.authorName,
            authorAvatarUrl = post.authorAvatarUrl,
            official = post.official,
        )
    }

    val suppressInlineAutoplay = uiState.fullscreenStartPostId != null || globalPipState.session != null
    val effectiveSignedIn = uiState.isSignedIn || !currentUserName.isNullOrBlank()

    LaunchedEffect(globalPipState.session != null) {
        if (globalPipState.session != null && uiState.fullscreenStartPostId != null) {
            viewModel.closeFullscreen()
        }
    }

    val clientFilteredItems = remember(
        lazyItems.itemSnapshotList.items,
        uiState.selectedCategory,
        uiState.bookmarkedPostIds,
        uiState.followedUserIds,
    ) {
        FeedFilterHelper.filterByCategory(
            items = lazyItems.itemSnapshotList.items,
            category = uiState.selectedCategory,
            bookmarkedIds = uiState.bookmarkedPostIds,
            followedUserIds = uiState.followedUserIds,
        )
    }
    val usesClientCategoryFilter = uiState.selectedCategory == FeedCategoryFilter.OFFICIAL ||
        uiState.selectedCategory == FeedCategoryFilter.IMAGES ||
        uiState.selectedCategory == FeedCategoryFilter.FOLLOWING ||
        uiState.selectedCategory == FeedCategoryFilter.BOOKMARKED

    val allLoadedVideoPosts = remember(
        uiState.searchActive,
        uiState.searchSubmitted,
        uiState.searchResults,
        usesClientCategoryFilter,
        clientFilteredItems,
        lazyItems.itemSnapshotList.items,
    ) {
        val base = when {
            uiState.searchActive && uiState.searchSubmitted -> uiState.searchResults
            usesClientCategoryFilter -> clientFilteredItems
            else -> lazyItems.itemSnapshotList.items
        }
        base.filter { it.videoUri != null }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(g.panel),
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(g.panel)
            .then(if (showHeader) Modifier.statusBarsPadding() else Modifier),
    ) {
        if (showHeader) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(g.toolbarBg)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(if (isOfflineError) g.danger else g.success),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = tr("منصة العيسائي"),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = g.toolbarInk,
                        )
                    }
                    IconButton(onClick = { lazyItems.refresh() }) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = tr("تحديث الموجز"),
                            tint = g.accent,
                        )
                    }
                }
                OfflineStatusBanner(visible = isOfflineError)
            }
            HorizontalDivider(color = g.border)
        }

        // Single-row horizontally scrollable Feed top bar:
        // Profile Avatar -> Composer/Sign-in -> Search -> Video -> Images -> Bookmarked -> All -> Official -> Following
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(g.panel2)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                // 1) Account Avatar button -> opens profile / sign-in
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(g.panel)
                        .border(BorderStroke(1.dp, if (effectiveSignedIn) g.accent.copy(alpha = 0.55f) else g.border), CircleShape)
                        .clickable {
                            val handler = onOpenMyProfile ?: onRequestSignIn
                            handler?.invoke()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        effectiveSignedIn && !currentUserAvatarUrl.isNullOrBlank() -> {
                            AsyncImage(
                                model = currentUserAvatarUrl,
                                contentDescription = currentUserName ?: tr("حسابي"),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().clip(CircleShape),
                            )
                        }
                        effectiveSignedIn && !currentUserName.isNullOrBlank() -> {
                            Text(
                                text = currentUserName.trim().take(1),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = g.accent,
                            )
                        }
                        else -> {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = tr("حسابي"),
                                tint = g.muted,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                // 2) Sign-in / Composer trigger pill
                val composerPrompt = if (effectiveSignedIn) {
                    val displayName = currentUserName?.trim()?.takeIf { it.isNotBlank() } ?: tr("صديقي")
                    tr("بماذا تفكر يا {0}؟", displayName)
                } else {
                    tr("سجّل دخولك لتنشر وتعلّق")
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = g.panel,
                    border = BorderStroke(1.dp, if (effectiveSignedIn) g.accent.copy(alpha = 0.40f) else g.border),
                    modifier = Modifier
                        .widthIn(min = 148.dp, max = 216.dp)
                        .height(36.dp)
                        .clickable {
                            viewModel.refreshSignedIn()
                            if (uiState.isSignedIn || onRequestSignIn == null) {
                                showComposeDialog = true
                            } else {
                                onRequestSignIn()
                            }
                        },
                ) {
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EditNote,
                            contentDescription = null,
                            tint = if (effectiveSignedIn) g.accent else g.muted,
                            modifier = Modifier.size(17.dp),
                        )
                        Text(
                            text = composerPrompt,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = if (effectiveSignedIn) FontWeight.Medium else FontWeight.SemiBold,
                            ),
                            color = if (effectiveSignedIn) g.muted else g.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // 3) Search chip
                FeedChip(
                    label = tr("بحث"),
                    selected = uiState.searchActive,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = if (uiState.searchActive) g.accentInk else g.muted,
                            modifier = Modifier.size(15.dp),
                        )
                    },
                    onClick = { viewModel.setSearchActive(!uiState.searchActive) },
                )

                // 4) Video chip
                FeedChip(
                    label = tr("الفيديو"),
                    selected = uiState.selectedCategory == FeedCategoryFilter.VIDEO,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Videocam,
                            contentDescription = null,
                            tint = if (uiState.selectedCategory == FeedCategoryFilter.VIDEO) g.accentInk else g.muted,
                            modifier = Modifier.size(15.dp),
                        )
                    },
                    onClick = { viewModel.selectCategoryFilter(FeedCategoryFilter.VIDEO) },
                )

                // 5) Images chip
                FeedChip(
                    label = tr("الصور"),
                    selected = uiState.selectedCategory == FeedCategoryFilter.IMAGES,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Image,
                            contentDescription = null,
                            tint = if (uiState.selectedCategory == FeedCategoryFilter.IMAGES) g.accentInk else g.muted,
                            modifier = Modifier.size(15.dp),
                        )
                    },
                    onClick = { viewModel.selectCategoryFilter(FeedCategoryFilter.IMAGES) },
                )

                // 6) Bookmarked chip
                FeedChip(
                    label = if (uiState.bookmarkedPostIds.isNotEmpty()) {
                        "${tr("المحفوظات")} (${uiState.bookmarkedPostIds.size})"
                    } else {
                        tr("المحفوظات")
                    },
                    selected = uiState.selectedCategory == FeedCategoryFilter.BOOKMARKED,
                    leadingIcon = {
                        Icon(
                            imageVector = if (uiState.selectedCategory == FeedCategoryFilter.BOOKMARKED) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = null,
                            tint = if (uiState.selectedCategory == FeedCategoryFilter.BOOKMARKED) g.accentInk else g.muted,
                            modifier = Modifier.size(15.dp),
                        )
                    },
                    onClick = { viewModel.toggleBookmarkedOnly() },
                )

                // Remaining category filters preserved on the same rail
                FeedChip(
                    label = tr("الكل"),
                    selected = uiState.selectedCategory == FeedCategoryFilter.ALL,
                    onClick = { viewModel.selectCategoryFilter(FeedCategoryFilter.ALL) },
                )
                FeedChip(
                    label = tr("الرسمي"),
                    selected = uiState.selectedCategory == FeedCategoryFilter.OFFICIAL,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = null,
                            tint = if (uiState.selectedCategory == FeedCategoryFilter.OFFICIAL) g.accentInk else BadgeOfficial,
                            modifier = Modifier.size(14.dp),
                        )
                    },
                    onClick = { viewModel.selectCategoryFilter(FeedCategoryFilter.OFFICIAL) },
                )
                if (effectiveSignedIn) {
                    FeedChip(
                        label = tr("المتابَعون"),
                        selected = uiState.selectedCategory == FeedCategoryFilter.FOLLOWING,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Group,
                                contentDescription = null,
                                tint = if (uiState.selectedCategory == FeedCategoryFilter.FOLLOWING) g.accentInk else g.muted,
                                modifier = Modifier.size(15.dp),
                            )
                        },
                        onClick = { viewModel.selectCategoryFilter(FeedCategoryFilter.FOLLOWING) },
                    )
                }
            }

            if (uiState.searchActive) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AlaisaiFieldInput(
                        value = uiState.searchQuery,
                        onValueChange = viewModel::onSearchQueryChange,
                        placeholder = tr("ابحث في المنشورات..."),
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(
                        text = if (uiState.searchLoading) "..." else tr("بحث"),
                        enabled = uiState.searchQuery.isNotBlank() && !uiState.searchLoading,
                        onClick = viewModel::submitSearch,
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                    )
                    IconButton(
                        onClick = viewModel::clearSearch,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = tr("إغلاق البحث"),
                            tint = g.muted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (!showHeader) {
                OfflineStatusBanner(visible = isOfflineError)
            }

            uiState.statusMessage?.let { msg ->
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(g.accent.copy(alpha = 0.14f))
                        .border(BorderStroke(1.dp, g.accent.copy(alpha = 0.35f)), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = g.accent,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = viewModel::clearStatusMessage,
                        modifier = Modifier.size(26.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = tr("إغلاق"),
                            tint = g.accent,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = g.border)

        PullToRefreshBox(
            isRefreshing = lazyItems.loadState.refresh is LoadState.Loading && lazyItems.itemCount > 0,
            onRefresh = {
                if (uiState.searchActive && uiState.searchSubmitted) {
                    viewModel.submitSearch()
                } else {
                    lazyItems.refresh()
                }
            },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            when {
                uiState.searchActive && uiState.searchSubmitted -> {
                    when {
                        uiState.searchLoading -> {
                            CircularProgressIndicator(
                                modifier = Modifier.align(Alignment.Center),
                                color = g.accent,
                            )
                        }

                        uiState.searchError != null -> {
                            AlaisaiStateMessage(
                                icon = Icons.Rounded.Search,
                                title = uiState.searchError ?: "تعذر تنفيذ البحث",
                                subtitle = tr("تحقق من اتصال الإنترنت ثم أعد المحاولة."),
                                actionLabel = "إعادة البحث",
                                onAction = viewModel::submitSearch,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }

                        uiState.searchResults.isEmpty() -> {
                            AlaisaiStateMessage(
                                icon = Icons.Rounded.Search,
                                title = tr("لا توجد نتائج مطابقة"),
                                subtitle = tr("جرّب كلمة بحث أخرى أو امسح البحث للعودة إلى الموجز."),
                                actionLabel = "مسح البحث",
                                onAction = viewModel::clearSearch,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }

                        else -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(uiState.searchResults, key = { it.id }) { item ->
                                    val reaction = uiState.reactionsByPostId[item.id]
                                    AlaisaiPostCard(
                                        item = item,
                                        isActiveVideo = false,
                                        muted = uiState.muted,
                                        likeCount = reaction?.totalCount ?: 0,
                                        isLiked = reaction?.myLike == true,
                                        isBookmarked = item.id in uiState.bookmarkedPostIds,
                                        isFollowed = item.authorId in uiState.followedUserIds,
                                        isOwner = isOwner,
                                        onToggleLike = { viewModel.toggleLike(item.id) },
                                        onReactKind = { kind -> viewModel.toggleReaction(item.id, kind) },
                                        onToggleBookmark = { viewModel.toggleBookmark(item.id) },
                                        onToggleFollow = { viewModel.toggleFollow(item.authorId) },
                                        onOpenAuthor = { openAuthor(item) },
                                        onOpenComments = { viewModel.openComments(item.id) },
                                        onOpenGift = { viewModel.openGiftPicker(item) },
                                        onOpenFullscreen = { posMs -> viewModel.openFullscreen(item.id, posMs) },
                                        onOpenInAppPip = { session -> viewModel.openInAppPip(session) },
                                        onReport = { reportTargetPostId = item.id },
                                        onDelete = {
                                            viewModel.deletePost(item.id) {
                                                viewModel.submitSearch()
                                                lazyItems.refresh()
                                            }
                                        },
                                        onOwnerPin = { viewModel.ownerTogglePin(item) { viewModel.submitSearch(); lazyItems.refresh() } },
                                        onOwnerHide = { viewModel.ownerHidePost(item.id) { viewModel.submitSearch(); lazyItems.refresh() } },
                                        onOwnerDelete = { viewModel.ownerDeletePost(item.id) { viewModel.submitSearch(); lazyItems.refresh() } },
                                        onOwnerBan = { viewModel.ownerBanAuthor(item.authorId, item.authorName) { lazyItems.refresh() } },
                                        onToggleMute = viewModel::toggleMute,
                                        onEnterPip = onEnterPip,
                                        onOpenLink = openLink,
                                        onShare = { sharePost(item) },
                                        videoPlayerFactory = viewModel.videoPlayerFactory,
                                    )
                                }
                            }
                        }
                    }
                }

                usesClientCategoryFilter -> {
                    if (clientFilteredItems.isEmpty()) {
                        val (emptyIcon, emptyTitle, emptySub) = when (uiState.selectedCategory) {
                            FeedCategoryFilter.BOOKMARKED -> Triple(
                                Icons.Rounded.BookmarkBorder,
                                "لا توجد منشورات محفوظة",
                                "اضغط على أيقونة الحفظ داخل أي منشور للرجوع إليه لاحقاً.",
                            )
                            FeedCategoryFilter.OFFICIAL -> Triple(
                                Icons.Rounded.Verified,
                                "لا توجد منشورات رسمية محمّلة",
                                "حدّث الموجز لعرض آخر إعلانات العيسائي برو.",
                            )
                            FeedCategoryFilter.IMAGES -> Triple(
                                Icons.Rounded.Image,
                                "لا توجد صور بعد",
                                "اختر «الكل» لعرض جميع المنشورات.",
                            )
                            FeedCategoryFilter.FOLLOWING -> Triple(
                                Icons.Rounded.Group,
                                "لا توجد منشورات من المتابَعين",
                                "تابع الأعضاء لتظهر منشوراتهم هنا.",
                            )
                            else -> Triple(Icons.Rounded.DynamicFeed, "الموجز فارغ حالياً", "")
                        }
                        AlaisaiStateMessage(
                            icon = emptyIcon,
                            title = emptyTitle,
                            subtitle = emptySub,
                            actionLabel = tr("عرض الكل"),
                            onAction = viewModel::selectAllFilter,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(clientFilteredItems, key = { it.id }) { item ->
                                val reaction = uiState.reactionsByPostId[item.id]
                                AlaisaiPostCard(
                                    item = item,
                                    isActiveVideo = false,
                                    muted = uiState.muted,
                                    likeCount = reaction?.totalCount ?: 0,
                                    isLiked = reaction?.myLike == true,
                                    isBookmarked = item.id in uiState.bookmarkedPostIds,
                                    isFollowed = item.authorId in uiState.followedUserIds,
                                    isOwner = isOwner,
                                    onToggleLike = { viewModel.toggleLike(item.id) },
                                    onReactKind = { kind -> viewModel.toggleReaction(item.id, kind) },
                                    onToggleBookmark = { viewModel.toggleBookmark(item.id) },
                                    onToggleFollow = { viewModel.toggleFollow(item.authorId) },
                                    onOpenAuthor = { openAuthor(item) },
                                    onOpenComments = { viewModel.openComments(item.id) },
                                    onOpenGift = { viewModel.openGiftPicker(item) },
                                    onOpenFullscreen = { posMs -> viewModel.openFullscreen(item.id, posMs) },
                                    onOpenInAppPip = { session -> viewModel.openInAppPip(session) },
                                    onReport = { reportTargetPostId = item.id },
                                    onDelete = { viewModel.deletePost(item.id) { lazyItems.refresh() } },
                                    onOwnerPin = { viewModel.ownerTogglePin(item) { lazyItems.refresh() } },
                                    onOwnerHide = { viewModel.ownerHidePost(item.id) { lazyItems.refresh() } },
                                    onOwnerDelete = { viewModel.ownerDeletePost(item.id) { lazyItems.refresh() } },
                                    onOwnerBan = { viewModel.ownerBanAuthor(item.authorId, item.authorName) { lazyItems.refresh() } },
                                    onToggleMute = viewModel::toggleMute,
                                    onEnterPip = onEnterPip,
                                    onOpenLink = openLink,
                                    onShare = { sharePost(item) },
                                    videoPlayerFactory = viewModel.videoPlayerFactory,
                                )
                            }
                        }
                    }
                }

                lazyItems.loadState.refresh is LoadState.Loading && lazyItems.itemCount == 0 -> {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center),
                        color = g.accent,
                    )
                }

                lazyItems.loadState.refresh is LoadState.Error && lazyItems.itemCount == 0 -> {
                    AlaisaiStateMessage(
                        icon = Icons.Rounded.DynamicFeed,
                        title = tr("تعذر تحميل الموجز"),
                        subtitle = tr("تحقق من اتصال الإنترنت ثم أعد المحاولة."),
                        actionLabel = "إعادة المحاولة",
                        onAction = { lazyItems.retry() },
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                lazyItems.itemCount == 0 -> {
                    AlaisaiStateMessage(
                        icon = Icons.Rounded.Videocam,
                        title = if (uiState.videoOnly) "لا توجد مقاطع فيديو بعد" else "الموجز فارغ حالياً",
                        subtitle = if (uiState.videoOnly) {
                            "أوقف التصفية لعرض جميع المنشورات النصية والصور."
                        } else {
                            "اضغط تحديث أو شارك أول منشور لك في منصة العيسائي."
                        },
                        actionLabel = "تحديث",
                        onAction = { lazyItems.refresh() },
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(count = lazyItems.itemCount) { index ->
                            val item = lazyItems[index] ?: return@items
                            val reaction = uiState.reactionsByPostId[item.id]
                            AlaisaiPostCard(
                                item = item,
                                isActiveVideo = !suppressInlineAutoplay && activeMediaIndex == index,
                                muted = uiState.muted,
                                likeCount = reaction?.totalCount ?: 0,
                                isLiked = reaction?.myLike == true,
                                isBookmarked = item.id in uiState.bookmarkedPostIds,
                                isFollowed = item.authorId in uiState.followedUserIds,
                                isOwner = isOwner,
                                onToggleLike = { viewModel.toggleLike(item.id) },
                                onReactKind = { kind -> viewModel.toggleReaction(item.id, kind) },
                                onToggleBookmark = { viewModel.toggleBookmark(item.id) },
                                onToggleFollow = { viewModel.toggleFollow(item.authorId) },
                                onOpenAuthor = { openAuthor(item) },
                                onOpenComments = { viewModel.openComments(item.id) },
                                onOpenGift = { viewModel.openGiftPicker(item) },
                                onOpenFullscreen = { posMs -> viewModel.openFullscreen(item.id, posMs) },
                                onOpenInAppPip = { session -> viewModel.openInAppPip(session) },
                                onReport = { reportTargetPostId = item.id },
                                onDelete = { viewModel.deletePost(item.id) { lazyItems.refresh() } },
                                onOwnerPin = { viewModel.ownerTogglePin(item) { lazyItems.refresh() } },
                                onOwnerHide = { viewModel.ownerHidePost(item.id) { lazyItems.refresh() } },
                                onOwnerDelete = { viewModel.ownerDeletePost(item.id) { lazyItems.refresh() } },
                                onOwnerBan = { viewModel.ownerBanAuthor(item.authorId, item.authorName) { lazyItems.refresh() } },
                                onToggleMute = viewModel::toggleMute,
                                onEnterPip = onEnterPip,
                                onOpenLink = openLink,
                                onShare = { sharePost(item) },
                                videoPlayerFactory = viewModel.videoPlayerFactory,
                            )
                        }

                        if (lazyItems.loadState.append is LoadState.Loading) {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 16.dp),
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(28.dp),
                                        strokeWidth = 2.5.dp,
                                        color = g.accent,
                                    )
                                }
                            }
                        }

                        if (lazyItems.loadState.append is LoadState.Error) {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    AlaisaiPillButton(
                                        text = tr("تعذر تحميل المزيد — إعادة المحاولة"),
                                        onClick = { lazyItems.retry() },
                                        containerColor = g.panel2,
                                        contentColor = g.accent,
                                        borderColor = g.border,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Compose Post Dialog (POST /v1/posts + chunked /v1/files uploads)
    if (showComposeDialog) {
        val busy = uiState.creatingPost || uiState.uploadingAttachment
        val allDestinations = remember(availableAddons, availableGroups, externalPages) {
            PostComposerParityHelper.buildDestinations(
                addons = availableAddons,
                groups = availableGroups,
                externalPages = externalPages,
            )
        }
        val groupOnlyNotice = tr("منشور المجموعة الخاصة لا يُنشر في غيرها")
        val pickDestError = tr("اختر جهة نشر واحدة على الأقل")
        val pageUrlError = tr("رابط الصفحة يبدأ بـ https://")
        val pageLimitError = tr("الحد الأقصى 8 صفحات")
        val pageAddedMsg = tr("أُضيفت الصفحة إلى جهات النشر")
        val validDestKeys = remember(allDestinations) { allDestinations.map { it.key }.toSet() }
        val activeSelected = remember(selectedDestinations, validDestKeys, scope) {
            selectedDestinations.filter { it in validDestKeys }.toSet()
                .ifEmpty { setOf(PostComposerParityHelper.KEY_PLATFORM) }
        }

        Dialog(
            onDismissRequest = {
                when {
                    showDestDropdown -> showDestDropdown = false
                    showExternalPagesPanel -> showExternalPagesPanel = false
                    !busy -> {
                        viewModel.clearPendingAttachments()
                        showComposeDialog = false
                    }
                }
            },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            BackHandler(enabled = showDestDropdown || showExternalPagesPanel || !busy) {
                when {
                    showDestDropdown -> showDestDropdown = false
                    showExternalPagesPanel -> showExternalPagesPanel = false
                    !busy -> {
                        viewModel.clearPendingAttachments()
                        showComposeDialog = false
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable {
                        when {
                            showDestDropdown -> showDestDropdown = false
                            showExternalPagesPanel -> showExternalPagesPanel = false
                            !busy -> {
                                viewModel.clearPendingAttachments()
                                showComposeDialog = false
                            }
                        }
                    }
                    .padding(14.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(
                    modifier = Modifier.clickable(enabled = false) {},
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "✏️ ${tr("منشور جديد")}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = g.text,
                            )
                            IconButton(
                                enabled = !busy,
                                onClick = {
                                    showDestDropdown = false
                                    showExternalPagesPanel = false
                                    viewModel.clearPendingAttachments()
                                    showComposeDialog = false
                                },
                                modifier = Modifier.size(30.dp),
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = tr("إغلاق"), tint = g.muted, modifier = Modifier.size(18.dp))
                            }
                        }

                        composerNotice?.let { cMsg ->
                            AlaisaiPanel(
                                backgroundColor = g.accent.copy(alpha = 0.14f),
                                borderColor = g.accent.copy(alpha = 0.4f),
                                contentPadding = 8.dp,
                            ) {
                                Text(cMsg, style = MaterialTheme.typography.labelSmall, color = g.accent)
                            }
                        }

                        AlaisaiFieldInput(
                            value = composeText,
                            onValueChange = { composeText = it },
                            placeholder = tr("اكتب منشورك…"),
                            singleLine = false,
                            minLines = 3,
                        )
                        AlaisaiFieldInput(
                            value = composeLink,
                            onValueChange = { composeLink = it },
                            placeholder = tr("رابط (اختياري https://)"),
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = !busy) {
                                    viewModel.setVideoOwnerDeclared(!uiState.videoOwnerDeclared)
                                }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = uiState.videoOwnerDeclared,
                                onCheckedChange = { if (!busy) viewModel.setVideoOwnerDeclared(it) },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = g.accent,
                                    checkmarkColor = g.accentInk,
                                    uncheckedColor = g.muted,
                                ),
                            )
                            Text(
                                text = tr("أُقرّ أن أي فيديو مرفق من تصويري أو أملك حقوقه"),
                                style = MaterialTheme.typography.labelSmall,
                                color = g.muted,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        AlaisaiPillButton(
                            text = if (uiState.uploadingAttachment) tr("جارٍ رفع المرفقات...") else tr("📎 إرفاق صور أو فيديو أو ملفات"),
                            enabled = !busy,
                            onClick = {
                                multiFilePickerLauncher.launch(arrayOf("*/*"))
                            },
                            containerColor = g.panel2,
                            contentColor = g.accent,
                            borderColor = g.border,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        if (uiState.uploadingAttachment) {
                            val prog = uiState.uploadProgress
                            if (prog != null) {
                                LinearProgressIndicator(
                                    progress = { prog.coerceIn(0f, 1f) },
                                    color = g.accent,
                                    trackColor = g.border,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(4.dp)),
                                )
                            } else {
                                LinearProgressIndicator(
                                    color = g.accent,
                                    trackColor = g.border,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(4.dp)),
                                )
                            }
                        }

                        uiState.uploadStatusMessage?.let { statusText ->
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelSmall,
                                color = g.accent,
                            )
                        }

                        if (uiState.pendingAttachments.isNotEmpty()) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                uiState.pendingAttachments.forEach { att ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(g.panel2)
                                            .border(BorderStroke(1.dp, g.border), RoundedCornerShape(10.dp))
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.AttachFile,
                                                contentDescription = null,
                                                tint = g.accent,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = AlaisaiErrorFormatter.isolateLtr(att.name),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = g.text,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        IconButton(
                                            enabled = !busy,
                                            onClick = { viewModel.removePendingAttachment(att.fileId) },
                                            modifier = Modifier.size(28.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = tr("إزالة المرفق"),
                                                tint = g.danger,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Multi-destination selector matching `src/community.js` (`📍 أين يُنشر؟ اختر الجهات ▾`)
                        AlaisaiPillButton(
                            text = if (showDestDropdown) {
                                "📍 ${tr("أين يُنشر؟ اختر الجهات")} ▴"
                            } else {
                                "📍 ${tr("أين يُنشر؟ اختر الجهات")} ▾"
                            },
                            enabled = !busy,
                            onClick = {
                                showExternalPagesPanel = false
                                showDestDropdown = !showDestDropdown
                            },
                            containerColor = g.panel2,
                            contentColor = g.text,
                            borderColor = if (showDestDropdown) g.accent else g.border,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        if (showDestDropdown) {
                            AlaisaiPanel(
                                backgroundColor = g.panel2,
                                borderColor = g.accent.copy(alpha = 0.55f),
                                contentPadding = 8.dp,
                            ) {
                                allDestinations.forEach { dest ->
                                    val checked = dest.key in activeSelected
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                val (next, isGroupPicked) = PostComposerParityHelper.toggleDestination(
                                                    activeSelected,
                                                    dest.key,
                                                )
                                                selectedDestinations = next
                                                if (isGroupPicked) {
                                                    composerNotice = groupOnlyNotice
                                                    showDestDropdown = false
                                                }
                                            }
                                            .padding(horizontal = 6.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Checkbox(
                                            checked = checked,
                                            onCheckedChange = {
                                                val (next, isGroupPicked) = PostComposerParityHelper.toggleDestination(
                                                    activeSelected,
                                                    dest.key,
                                                )
                                                selectedDestinations = next
                                                if (isGroupPicked) {
                                                    composerNotice = groupOnlyNotice
                                                    showDestDropdown = false
                                                }
                                            },
                                            colors = CheckboxDefaults.colors(
                                                checkedColor = g.accent,
                                                checkmarkColor = g.accentInk,
                                                uncheckedColor = g.muted,
                                            ),
                                        )
                                        Text(
                                            text = dest.label,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (checked) g.accent else g.text,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                                AlaisaiPillButton(
                                    text = "✕ ${tr("إغلاق القائمة")}",
                                    onClick = { showDestDropdown = false },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            activeSelected.forEach { key ->
                                val opt = allDestinations.firstOrNull { it.key == key } ?: return@forEach
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = g.accent.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, g.accent.copy(alpha = 0.65f)),
                                    modifier = Modifier.clickable {
                                        selectedDestinations = activeSelected - key
                                    },
                                ) {
                                    Text(
                                        text = "✓ ${opt.label}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = g.accent,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }

                        // External pages collapsible panel (`🔗 صفحاتي الخارجية (فيسبوك، واتساب…) ▾`)
                        AlaisaiPillButton(
                            text = if (showExternalPagesPanel) {
                                "🔗 ${tr("صفحاتي الخارجية (فيسبوك، واتساب…)")} ▴"
                            } else {
                                "🔗 ${tr("صفحاتي الخارجية (فيسبوك، واتساب…)")} ▾"
                            },
                            enabled = !busy,
                            onClick = {
                                showDestDropdown = false
                                showExternalPagesPanel = !showExternalPagesPanel
                            },
                            containerColor = g.panel2,
                            contentColor = g.text,
                            borderColor = if (showExternalPagesPanel) g.accent else g.border,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        if (showExternalPagesPanel) {
                            AlaisaiPanel(
                                backgroundColor = g.panel2,
                                borderColor = g.border,
                                contentPadding = 10.dp,
                            ) {
                                if (externalPages.isEmpty()) {
                                    Text(
                                        text = tr("لم تضف صفحات بعد."),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = g.muted,
                                    )
                                } else {
                                    externalPages.forEach { pg ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "🔗 ${pg.name}",
                                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                                    color = g.text,
                                                )
                                                Text(
                                                    text = AlaisaiErrorFormatter.isolateLtr(pg.url.removePrefix("https://").take(38)),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = g.muted,
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    val next = externalPages.filterNot { it.id == pg.id }
                                                    persistExternalPages(next)
                                                    selectedDestinations = selectedDestinations - "${PostComposerParityHelper.PREFIX_PAGE}${pg.id}"
                                                },
                                                modifier = Modifier.size(30.dp),
                                            ) {
                                                Icon(Icons.Rounded.Delete, contentDescription = tr("حذف"), tint = g.danger, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                                HorizontalDivider(color = g.border)
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    PostComposerParityHelper.EXTERNAL_PAGE_TYPES.forEach { (typeKey, label) ->
                                        val isTypeSelected = newPageType == typeKey
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = if (isTypeSelected) g.accent else g.panel,
                                            border = BorderStroke(1.dp, if (isTypeSelected) g.accent else g.border),
                                            modifier = Modifier.clickable { newPageType = typeKey },
                                        ) {
                                            Text(
                                                text = tr(label),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isTypeSelected) g.accentInk else g.text,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            )
                                        }
                                    }
                                }
                                AlaisaiFieldInput(
                                    value = newPageName,
                                    onValueChange = { if (it.length <= PostComposerParityHelper.MAX_PAGE_NAME_LEN) newPageName = it },
                                    placeholder = tr("اسم الصفحة (اختياري)"),
                                )
                                AlaisaiFieldInput(
                                    value = newPageUrl,
                                    onValueChange = { newPageUrl = it },
                                    placeholder = "https://facebook.com/...",
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    AlaisaiPillButton(
                                        text = tr("＋ إضافة إلى الوجهات"),
                                        onClick = {
                                            val cleanUrl = newPageUrl.trim()
                                            when {
                                                !PostComposerParityHelper.isValidHttpsUrl(cleanUrl) -> composerNotice = pageUrlError
                                                externalPages.size >= PostComposerParityHelper.MAX_EXTERNAL_PAGES -> composerNotice = pageLimitError
                                                else -> {
                                                    val entry = ExternalPageEntry(
                                                        id = "g${System.currentTimeMillis().toString(36)}",
                                                        type = newPageType,
                                                        name = newPageName.trim().ifBlank { PostComposerParityHelper.pageTypeLabel(newPageType) },
                                                        url = cleanUrl,
                                                    )
                                                    persistExternalPages(externalPages + entry)
                                                    val (next, _) = PostComposerParityHelper.toggleDestination(
                                                        activeSelected,
                                                        "${PostComposerParityHelper.PREFIX_PAGE}${entry.id}",
                                                    )
                                                    selectedDestinations = next
                                                    newPageName = ""
                                                    newPageUrl = ""
                                                    composerNotice = pageAddedMsg
                                                }
                                            }
                                        },
                                        containerColor = g.accent,
                                        contentColor = g.accentInk,
                                        borderColor = g.accent,
                                        modifier = Modifier.weight(1f),
                                    )
                                    AlaisaiPillButton(
                                        text = "✕ ${tr("إغلاق")}",
                                        onClick = { showExternalPagesPanel = false },
                                    )
                                }
                            }
                        }

                        Text(
                            text = tr("المنصة والإضافات تصلها نسخة واحدة فوراً. الصفحات الخارجية تفتح بعد النشر بزر لكل صفحة مع نسخ النص."),
                            style = MaterialTheme.typography.labelSmall,
                            color = g.muted,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AlaisaiPillButton(
                                text = if (uiState.creatingPost) tr("جارٍ النشر...") else "🚀 ${tr("نشر")}",
                                enabled = (composeText.isNotBlank() || uiState.pendingAttachments.isNotEmpty()) && !busy,
                                onClick = {
                                    val (serverScopes, extPages) = PostComposerParityHelper.splitServerAndExternal(
                                        activeSelected,
                                        externalPages,
                                    )
                                    if (serverScopes.isEmpty() && extPages.isEmpty()) {
                                        composerNotice = pickDestError
                                        return@AlaisaiPillButton
                                    }
                                    val shareTxt = PostComposerParityHelper.buildShareableText(composeText, composeLink)
                                    val destNames = serverScopes.mapNotNull { sk ->
                                        allDestinations.firstOrNull { it.key == sk }?.label
                                    }
                                    if (serverScopes.isNotEmpty()) {
                                        viewModel.createPost(composeText, composeLink, targetScopes = serverScopes) {
                                            composeText = ""
                                            composeLink = ""
                                            showDestDropdown = false
                                            showExternalPagesPanel = false
                                            showComposeDialog = false
                                            if (extPages.isNotEmpty()) {
                                                publishedSummary = Triple(destNames, extPages, shareTxt)
                                            }
                                            lazyItems.refresh()
                                        }
                                    } else {
                                        composeText = ""
                                        composeLink = ""
                                        showDestDropdown = false
                                        showExternalPagesPanel = false
                                        showComposeDialog = false
                                        publishedSummary = Triple(emptyList(), extPages, shareTxt)
                                    }
                                },
                                containerColor = g.accent,
                                contentColor = g.accentInk,
                                borderColor = g.accent,
                                modifier = Modifier.weight(1f),
                            )
                            AlaisaiPillButton(
                                text = tr("إلغاء"),
                                enabled = !busy,
                                onClick = {
                                    showDestDropdown = false
                                    showExternalPagesPanel = false
                                    viewModel.clearPendingAttachments()
                                    showComposeDialog = false
                                },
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
    }

    // Post-publish confirmation dialog with copy-and-open buttons for external pages
    publishedSummary?.let { (destNames, extPages, shareText) ->
        Dialog(
            onDismissRequest = { publishedSummary = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { publishedSummary = null }
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                    Text(
                        text = "✅ ${tr("تم النشر")}",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.success,
                    )
                    if (destNames.isNotEmpty()) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            destNames.forEach { n ->
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = g.accent.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, g.accent.copy(alpha = 0.5f)),
                                ) {
                                    Text(
                                        text = "✓ $n",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = g.accent,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                    if (extPages.isNotEmpty()) {
                        Text(
                            text = tr("يُنسخ النص ثم تُفتح الصفحة، فألصقه وانشر."),
                            style = MaterialTheme.typography.bodySmall,
                            color = g.muted,
                        )
                        extPages.forEach { pg ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "🔗 ${pg.name}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    color = g.text,
                                    modifier = Modifier.weight(1f),
                                )
                                AlaisaiPillButton(
                                    text = tr("📋 انسخ وافتح"),
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("alaisai_post", shareText))
                                        openLink(pg.url)
                                    },
                                    containerColor = g.accent,
                                    contentColor = g.accentInk,
                                    borderColor = g.accent,
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr("📤 مشاركة عبر تطبيقات الجهاز"),
                            onClick = {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                context.startActivity(Intent.createChooser(intent, "مشاركة المنشور"))
                            },
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = tr("عودة للموجز"),
                            onClick = { publishedSummary = null },
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                        )
                    }
                }
            }
        }
    }

    // Report Post Dialog (POST /v1/report)
    reportTargetPostId?.let { targetId ->
        Dialog(
            onDismissRequest = { reportTargetPostId = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { reportTargetPostId = null }
                    .padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame {
                    Text(
                        text = tr("الإبلاغ عن منشور"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    AlaisaiFieldInput(
                        value = reportReason,
                        onValueChange = { reportReason = it },
                        placeholder = tr("سبب الإبلاغ (مثال: محتوى مخالف أو مضلل)"),
                        singleLine = false,
                        minLines = 2,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr("إرسال البلاغ"),
                            onClick = {
                                viewModel.reportPost(targetId, reportReason)
                                reportReason = ""
                                reportTargetPostId = null
                            },
                            containerColor = g.dangerBtn,
                            contentColor = g.text,
                            borderColor = g.danger.copy(alpha = 0.5f),
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = tr("إلغاء"),
                            onClick = { reportTargetPostId = null },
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

    // Comments Modal Bottom Sheet (GET/POST /v1/posts/{id}/comments)
    uiState.activeCommentsPostId?.let { postId ->
        ModalBottomSheet(
            onDismissRequest = viewModel::closeComments,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = g.panel,
            contentColor = g.text,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = tr("التعليقات"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    IconButton(onClick = viewModel::closeComments) {
                        Icon(Icons.Rounded.Close, contentDescription = tr("إغلاق"), tint = g.text)
                    }
                }
                HorizontalDivider(color = g.border)
                Spacer(Modifier.height(10.dp))

                when {
                    uiState.commentsLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp), color = g.accent)
                        }
                    }

                    uiState.comments.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = tr("لا توجد تعليقات بعد — كن أول من يعلّق."),
                                color = g.muted,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(uiState.comments, key = { it.id }) { comment ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(g.panel2)
                                        .border(BorderStroke(1.dp, g.border), RoundedCornerShape(12.dp))
                                        .padding(10.dp),
                                ) {
                                    Text(
                                        text = comment.author.name.ifBlank { "عضو" },
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = g.accent,
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = comment.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = g.text,
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AlaisaiFieldInput(
                        value = commentDraft,
                        onValueChange = { commentDraft = it },
                        placeholder = tr("اكتب تعليقاً..."),
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        color = if (commentDraft.isNotBlank() && !uiState.sendingComment) g.accent else g.panel2,
                        border = BorderStroke(1.dp, if (commentDraft.isNotBlank()) g.accent else g.border),
                        shape = CircleShape,
                        modifier = Modifier
                            .size(40.dp)
                            .clickable(enabled = commentDraft.isNotBlank() && !uiState.sendingComment) {
                                viewModel.sendComment(postId, commentDraft) {
                                    commentDraft = ""
                                }
                            },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = tr("إرسال"),
                                tint = if (commentDraft.isNotBlank() && !uiState.sendingComment) g.accentInk else g.muted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    // Author Profile Modal Bottom Sheet (GET /v1/posts?author={id} & POST /v1/follow/{id})
    uiState.activeAuthorProfile?.let { profile ->
        val isFollowed = profile.authorId in uiState.followedUserIds
        ModalBottomSheet(
            onDismissRequest = viewModel::closeAuthorProfile,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = g.panel,
            contentColor = g.text,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        if (profile.authorAvatarUrl != null) {
                            AsyncImage(
                                model = profile.authorAvatarUrl,
                                contentDescription = profile.authorName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(g.panel2),
                            )
                        } else {
                            Surface(
                                shape = CircleShape,
                                color = g.accent.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, g.accent.copy(alpha = 0.35f)),
                                modifier = Modifier.size(48.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = profile.authorName.take(1),
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                        color = g.accent,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = profile.authorName,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = g.text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (profile.official) {
                                    Spacer(Modifier.width(5.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.Verified,
                                        contentDescription = tr("رسمي"),
                                        tint = BadgeOfficial,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                            Text(
                                text = if (profile.official) "حساب رسمي · العيسائي برو" else "عضو منصة العيسائي",
                                style = MaterialTheme.typography.labelSmall,
                                color = g.muted,
                            )
                        }
                    }

                    IconButton(onClick = viewModel::closeAuthorProfile) {
                        Icon(Icons.Rounded.Close, contentDescription = tr("إغلاق"), tint = g.text)
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AlaisaiPillButton(
                        text = when {
                            profile.followBusy -> "جارٍ التحديث..."
                            isFollowed -> "متابَع ✓"
                            else -> "متابعة"
                        },
                        enabled = !profile.followBusy,
                        onClick = { viewModel.toggleFollow(profile.authorId) },
                        containerColor = if (isFollowed) g.panel2 else g.accent,
                        contentColor = if (isFollowed) g.accent else g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(
                        text = tr("تحديث"),
                        enabled = !profile.loading,
                        onClick = viewModel::refreshAuthorProfile,
                        containerColor = g.panel2,
                        contentColor = g.text,
                        borderColor = g.border,
                    )
                }

                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = g.border)
                Spacer(Modifier.height(10.dp))

                Text(
                    text = "${tr("منشورات")} ${profile.authorName}",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = g.muted,
                )
                Spacer(Modifier.height(8.dp))

                when {
                    profile.loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp), color = g.accent)
                        }
                    }

                    profile.error != null -> {
                        AlaisaiStateMessage(
                            icon = Icons.Rounded.DynamicFeed,
                            title = profile.error ?: "تعذر تحميل المنشورات",
                            subtitle = tr("تحقق من اتصال الإنترنت ثم أعد المحاولة."),
                            actionLabel = "إعادة المحاولة",
                            onAction = viewModel::refreshAuthorProfile,
                        )
                    }

                    profile.posts.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = tr("لا توجد منشورات لهذا العضو في هذا النطاق."),
                                color = g.muted,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 380.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(profile.posts, key = { it.id }) { post ->
                                val isSaved = post.id in uiState.bookmarkedPostIds
                                AlaisaiPanel(
                                    backgroundColor = g.panel2,
                                    borderColor = g.border,
                                    contentPadding = 12.dp,
                                ) {
                                    if (post.text.isNotBlank()) {
                                        Text(
                                            text = post.text,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = g.text,
                                        )
                                    }
                                    post.link?.let { url ->
                                        Text(
                                            text = url,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = g.accent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.clickable { openLink(url) },
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            PostActionPill(
                                                label = post.commentsCount.toString(),
                                                tint = g.muted,
                                                icon = {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Rounded.Comment,
                                                        contentDescription = tr("التعليقات"),
                                                        tint = g.muted,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                },
                                                onClick = { viewModel.openComments(post.id) },
                                            )
                                            PostActionPill(
                                                label = tr("مشاركة"),
                                                tint = g.muted,
                                                icon = {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Share,
                                                        contentDescription = tr("مشاركة"),
                                                        tint = g.muted,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                },
                                                onClick = { sharePost(post) },
                                            )
                                        }
                                        IconButton(
                                            onClick = { viewModel.toggleBookmark(post.id) },
                                            modifier = Modifier.size(32.dp),
                                        ) {
                                            Icon(
                                                imageVector = if (isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                                contentDescription = if (isSaved) tr("إزالة من المحفوظات") else tr("حفظ المنشور"),
                                                tint = if (isSaved) g.accent else g.muted,
                                                modifier = Modifier.size(18.dp),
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

    // Real Gift Picker Dialog (GET v1/eco/config + POST v1/eco/gift)
    uiState.giftTargetPost?.let { target ->
        GiftPickerDialog(
            targetPost = target,
            gifts = uiState.giftCatalog,
            loading = uiState.giftCatalogLoading,
            error = uiState.giftCatalogError,
            sending = uiState.sendingGift,
            walletBalance = uiState.walletBalance ?: walletBalance,
            onRetry = viewModel::loadGiftCatalog,
            onSend = { giftId -> viewModel.sendGift(target, giftId, onWalletBalanceChanged) },
            onDismiss = viewModel::closeGiftPicker,
        )
    }

    // Fullscreen Vertical-Swipe Video Pager
    uiState.fullscreenStartPostId?.let { startId ->
        FullscreenVideoPagerDialog(
            videoPosts = allLoadedVideoPosts,
            startPostId = startId,
            startPositionMs = uiState.fullscreenStartPositionMs,
            muted = uiState.muted,
            isOwner = isOwner,
            reactionsByPostId = uiState.reactionsByPostId,
            videoPlayerFactory = viewModel.videoPlayerFactory,
            onToggleMute = viewModel::toggleMute,
            onToggleLike = viewModel::toggleLike,
            onOpenComments = { postId -> viewModel.openComments(postId) },
            onOpenGift = { post -> viewModel.openGiftPicker(post) },
            onEnterInAppPip = { session -> viewModel.openInAppPip(session) },
            onEnterSystemPip = onEnterPip,
            onOwnerPin = { post -> viewModel.ownerTogglePin(post) { lazyItems.refresh() } },
            onOwnerHide = { postId -> viewModel.ownerHidePost(postId) { lazyItems.refresh() } },
            onOwnerDelete = { postId -> viewModel.ownerDeletePost(postId) { lazyItems.refresh() } },
            onOwnerBan = { post -> viewModel.ownerBanAuthor(post.authorId, post.authorName) { lazyItems.refresh() } },
            onDismiss = viewModel::closeFullscreen,
            bookmarkedPostIds = uiState.bookmarkedPostIds,
            followedUserIds = uiState.followedUserIds,
            onToggleBookmark = { postId -> viewModel.toggleBookmark(postId) },
            onToggleFollow = { post -> viewModel.toggleFollow(post.authorId) },
            onShare = { post -> sharePost(post) },
            onReport = { post -> reportTargetPostId = post.id },
            onActiveVideoChanged = viewModel::registerSystemPipCandidate,
        )
    }
    // Floating draggable PiP is hoisted to MainActivity (GlobalPipOverlay) so it floats above ALL windows & supports Home-button System PiP.
    } // end root Box
}

@Composable
private fun FeedChip(
    label: String,
    selected: Boolean,
    accentBorder: Boolean = false,
    leadingIcon: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) g.accent else g.panel)
            .border(
                BorderStroke(1.dp, if (selected || accentBorder) g.accent else g.border),
                RoundedCornerShape(999.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        leadingIcon?.invoke()
        Text(
            text = label,
            color = when {
                selected -> g.accentInk
                accentBorder -> g.accent
                else -> g.text
            },
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun PostActionPill(
    label: String,
    icon: @Composable () -> Unit,
    tint: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        icon()
        Text(text = label, color = tint, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun AlaisaiPostCard(
    item: FeedCardUiModel,
    isActiveVideo: Boolean,
    muted: Boolean,
    likeCount: Int,
    isLiked: Boolean,
    isBookmarked: Boolean,
    isFollowed: Boolean,
    isOwner: Boolean,
    onToggleLike: () -> Unit,
    onReactKind: (String) -> Unit,
    onToggleBookmark: () -> Unit,
    onToggleFollow: () -> Unit,
    onOpenAuthor: () -> Unit,
    onOpenComments: () -> Unit,
    onOpenGift: () -> Unit,
    onOpenFullscreen: (Long) -> Unit,
    onOpenInAppPip: (VideoPipSession) -> Unit,
    onReport: () -> Unit,
    onDelete: () -> Unit,
    onOwnerPin: () -> Unit,
    onOwnerHide: () -> Unit,
    onOwnerDelete: () -> Unit,
    onOwnerBan: () -> Unit,
    onToggleMute: () -> Unit,
    onEnterPip: () -> Unit,
    onOpenLink: (String) -> Unit,
    onShare: () -> Unit,
    videoPlayerFactory: VideoPlayerFactory,
) {
    val g = LocalAlaisaiGlass.current
    var menuExpanded by remember { mutableStateOf(false) }

    AlaisaiPanel(
        backgroundColor = g.panel2,
        borderColor = if (item.pinned) g.accent.copy(alpha = 0.55f) else g.border,
        contentPadding = 14.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = item.authorId > 0, onClick = onOpenAuthor)
                    .padding(vertical = 2.dp),
            ) {
                if (item.authorAvatarUrl != null) {
                    AsyncImage(
                        model = item.authorAvatarUrl,
                        contentDescription = item.authorName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(g.panel),
                    )
                } else {
                    Surface(
                        shape = CircleShape,
                        color = g.accent.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, g.accent.copy(alpha = 0.35f)),
                        modifier = Modifier.size(42.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = item.authorName.take(1),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = g.accent,
                            )
                        }
                    }
                }

                Spacer(Modifier.width(10.dp))

                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = item.authorName,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (item.official) {
                            Spacer(Modifier.width(5.dp))
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = tr("رسمي"),
                                tint = BadgeOfficial,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    Text(
                        text = if (item.official) "حساب رسمي · العيسائي برو" else "عضو منصة العيسائي",
                        style = MaterialTheme.typography.labelSmall,
                        color = g.muted,
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (item.pinned) {
                    Surface(
                        color = g.accent.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, g.accent.copy(alpha = 0.35f)),
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = null,
                                tint = g.accent,
                                modifier = Modifier.size(12.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = tr("مثبّت"),
                                style = MaterialTheme.typography.labelSmall,
                                color = g.accent,
                            )
                        }
                    }
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = tr("خيارات"),
                            tint = g.muted,
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        modifier = Modifier.background(g.panel),
                    ) {
                        DropdownMenuItem(
                            text = { Text(tr("تفاعل ❤️"), color = g.text) },
                            onClick = { menuExpanded = false; onReactKind(ReactionKind.LOVE) },
                        )
                        DropdownMenuItem(
                            text = { Text(tr("تفاعل 👏"), color = g.text) },
                            onClick = { menuExpanded = false; onReactKind(ReactionKind.CLAP) },
                        )
                        DropdownMenuItem(
                            text = { Text(tr("تفاعل 🤲"), color = g.text) },
                            onClick = { menuExpanded = false; onReactKind(ReactionKind.PRAY) },
                        )
                        if (item.authorId > 0 && !item.mine) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (isFollowed) "إلغاء متابعة ${item.authorName}" else "متابعة ${item.authorName}",
                                        color = g.accent,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isFollowed) Icons.Rounded.Check else Icons.Rounded.PersonAdd,
                                        contentDescription = null,
                                        tint = g.accent,
                                    )
                                },
                                onClick = { menuExpanded = false; onToggleFollow() },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(tr("إبلاغ"), color = g.text) },
                            leadingIcon = { Icon(Icons.Rounded.Flag, contentDescription = null, tint = g.muted) },
                            onClick = { menuExpanded = false; onReport() },
                        )
                        if (item.mine) {
                            DropdownMenuItem(
                                text = { Text(tr("حذف المنشور"), color = g.danger) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Delete, contentDescription = null, tint = g.danger)
                                },
                                onClick = { menuExpanded = false; onDelete() },
                            )
                        }
                        if (isOwner) {
                            HorizontalDivider(color = g.border)
                            DropdownMenuItem(
                                text = { Text(if (item.pinned) tr("إلغاء التثبيت") else tr("تثبيت المنشور"), color = g.accent) },
                                leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null, tint = g.accent) },
                                onClick = { menuExpanded = false; onOwnerPin() },
                            )
                            DropdownMenuItem(
                                text = { Text(tr("إخفاء المنشور"), color = g.warn) },
                                leadingIcon = { Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = g.warn) },
                                onClick = { menuExpanded = false; onOwnerHide() },
                            )
                            if (!item.mine) {
                                DropdownMenuItem(
                                    text = { Text(tr("حذف المنشور"), color = g.danger) },
                                    leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = g.danger) },
                                    onClick = { menuExpanded = false; onOwnerDelete() },
                                )
                            }
                            if (item.authorId > 0) {
                                DropdownMenuItem(
                                    text = { Text(tr("حظر العضو"), color = g.danger) },
                                    leadingIcon = { Icon(Icons.Rounded.Block, contentDescription = null, tint = g.danger) },
                                    onClick = { menuExpanded = false; onOwnerBan() },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (item.text.isNotBlank()) {
            Text(
                text = item.text,
                style = MaterialTheme.typography.bodyLarge,
                color = g.text,
            )
        }

        item.link?.let { url ->
            Surface(
                color = g.panel,
                border = BorderStroke(1.dp, g.border),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenLink(url) },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Link,
                        contentDescription = null,
                        tint = g.accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = url,
                        style = MaterialTheme.typography.labelMedium,
                        color = g.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (item.videoUri != null) {
            val initialCached = remember(item.videoUri) {
                videoPlayerFactory.isVideoCached(item.videoUri)
            }
            var playbackStatus by remember(item.videoUri) {
                mutableStateOf(
                    if (initialCached) VideoPlaybackStatus.CACHED_READY else VideoPlaybackStatus.BUFFERING,
                )
            }
            var playbackErrorText by remember(item.videoUri) { mutableStateOf<String?>(null) }
            var isPlaying by remember(item.videoUri) { mutableStateOf(false) }
            var loopEnabled by remember(item.videoUri) { mutableStateOf(false) }
            var playbackSpeed by remember(item.videoUri) { mutableFloatStateOf(1f) }
            var maxQualityHeightPx by remember(item.videoUri) { mutableStateOf<Int?>(null) }
            var videoAspectRatio by remember(item.videoUri) {
                mutableFloatStateOf(VideoPlayerMath.DEFAULT_FEED_ASPECT_RATIO)
            }
            var positionMs by remember(item.videoUri) { mutableLongStateOf(0L) }
            var durationMs by remember(item.videoUri) { mutableLongStateOf(0L) }
            var isSeeking by remember(item.videoUri) { mutableStateOf(false) }
            var videoMenuExpanded by remember { mutableStateOf(false) }
            var showVideoSettings by remember { mutableStateOf(false) }

            val player = remember(item.videoUri) {
                videoPlayerFactory.createFeedPlayer().apply {
                    setMediaItem(MediaItem.fromUri(item.videoUri))
                    prepare()
                }
            }
            DisposableEffect(player, item.videoUri) {
                val listener = object : Player.Listener {
                    override fun onVideoSizeChanged(videoSize: VideoSize) {
                        videoAspectRatio = VideoPlayerMath.computeVideoAspectRatio(
                            width = videoSize.width,
                            height = videoSize.height,
                            pixelWidthHeightRatio = videoSize.pixelWidthHeightRatio,
                        )
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        when (playbackState) {
                            Player.STATE_BUFFERING -> {
                                playbackErrorText = null
                                playbackStatus = VideoPlaybackStatus.BUFFERING
                            }
                            Player.STATE_READY -> {
                                playbackErrorText = null
                                durationMs = player.duration.coerceAtLeast(0L)
                                val cached = videoPlayerFactory.isVideoCached(item.videoUri)
                                playbackStatus = if (cached) VideoPlaybackStatus.CACHED_READY else VideoPlaybackStatus.READY
                            }
                            Player.STATE_IDLE -> Unit
                            Player.STATE_ENDED -> {
                                isPlaying = false
                            }
                        }
                    }

                    override fun onIsPlayingChanged(playing: Boolean) {
                        isPlaying = playing
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        playbackErrorText = MediaCachePolicy.mapPlaybackErrorMessage(error.errorCode)
                        playbackStatus = VideoPlaybackStatus.ERROR
                    }
                }
                player.addListener(listener)
                onDispose {
                    player.removeListener(listener)
                    player.release()
                }
            }
            LaunchedEffect(isActiveVideo, muted) {
                player.volume = if (muted) 0f else 1f
                player.playWhenReady = isActiveVideo
            }
            LaunchedEffect(loopEnabled) {
                player.repeatMode = if (loopEnabled) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            }
            LaunchedEffect(playbackSpeed) {
                player.setPlaybackSpeed(playbackSpeed)
            }
            LaunchedEffect(maxQualityHeightPx) {
                applyVideoQualityCap(player, maxQualityHeightPx)
            }
            LaunchedEffect(player, isPlaying, isSeeking) {
                while (true) {
                    if (!isSeeking) {
                        positionMs = player.currentPosition.coerceAtLeast(0L)
                        val dur = player.duration
                        if (dur > 0L) durationMs = dur
                    }
                    delay(if (isPlaying) 250L else 700L)
                }
            }

            // Frame matches clip aspect ratio and fills container cleanly without black letterbox bars.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(videoAspectRatio)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF0A0F1D)),
            ) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            this.player = player
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                        }
                    },
                    update = {
                        it.player = player
                        it.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable {
                            if (playbackStatus == VideoPlaybackStatus.ERROR) {
                                playbackErrorText = null
                                playbackStatus = VideoPlaybackStatus.BUFFERING
                                player.prepare()
                                player.playWhenReady = true
                            } else {
                                player.playWhenReady = !player.playWhenReady
                            }
                        },
                )

                // Subtle bottom & end-side scrims for crisp contrast on borderless icons & seek bar
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(116.dp)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xC2000000)))),
                )
                val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(68.dp)
                        .fillMaxHeight()
                        .background(
                            Brush.horizontalGradient(
                                if (isRtl) {
                                    listOf(Color(0x78000000), Color.Transparent)
                                } else {
                                    listOf(Color.Transparent, Color(0x78000000))
                                },
                            ),
                        ),
                )

                if (playbackStatus == VideoPlaybackStatus.CACHED_READY) {
                    Surface(
                        color = g.success.copy(alpha = 0.88f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OfflinePin,
                                contentDescription = null,
                                tint = g.onSuccess,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = tr("جاهز دون اتصال"),
                                style = MaterialTheme.typography.labelSmall,
                                color = g.onSuccess,
                            )
                        }
                    }
                }

                if (playbackStatus == VideoPlaybackStatus.BUFFERING && isActiveVideo) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier
                            .size(34.dp)
                            .align(Alignment.Center),
                    )
                }

                val isPortraitOrSquare = videoAspectRatio < 1.15f
                val qualityLabel = VIDEO_QUALITY_OPTIONS.firstOrNull { it.maxHeightPx == maxQualityHeightPx }
                    ?.let { if (it.maxHeightPx == null) tr(it.labelAr) else it.labelAr }
                    ?: tr("تلقائي")

                // Borderless vertical action rail (no circles, crisp counts directly underneath)
                if (playbackStatus != VideoPlaybackStatus.ERROR) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 5.dp, bottom = 58.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(if (isPortraitOrSquare) 5.dp else 2.dp),
                    ) {
                        VerticalPostAction(
                            label = likeCount.toString(),
                            tint = if (isLiked) Color(0xFFFF4D6D) else Color.White,
                            icon = {
                                Icon(
                                    imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = tr("إعجاب"),
                                    tint = if (isLiked) Color(0xFFFF4D6D) else Color.White,
                                    modifier = Modifier.size(25.dp),
                                )
                            },
                            onClick = onToggleLike,
                        )
                        VerticalPostAction(
                            label = item.commentsCount.toString(),
                            tint = Color.White,
                            icon = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Comment,
                                    contentDescription = tr("التعليقات"),
                                    tint = Color.White,
                                    modifier = Modifier.size(23.dp),
                                )
                            },
                            onClick = onOpenComments,
                        )
                        VerticalPostAction(
                            label = tr("هدية"),
                            tint = Color(0xFFFFD166),
                            icon = { Text("🎁", fontSize = 20.sp) },
                            onClick = onOpenGift,
                        )
                        if (isPortraitOrSquare) {
                            IconButton(
                                onClick = onToggleBookmark,
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                    contentDescription = if (isBookmarked) tr("إزالة من المحفوظات") else tr("حفظ المنشور"),
                                    tint = if (isBookmarked) g.accent else Color.White,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                            IconButton(
                                onClick = onShare,
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = tr("مشاركة"),
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                player.playWhenReady = false
                                onOpenFullscreen(player.currentPosition.coerceAtLeast(0L))
                            },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Fullscreen,
                                contentDescription = tr("ملء الشاشة"),
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        IconButton(
                            onClick = {
                                val pos = player.currentPosition.coerceAtLeast(0L)
                                player.playWhenReady = false
                                onOpenInAppPip(
                                    VideoPipSession(
                                        post = item,
                                        videoUri = item.videoUri,
                                        startPositionMs = pos,
                                        aspectRatio = videoAspectRatio,
                                        playbackSpeed = playbackSpeed,
                                        loopEnabled = loopEnabled,
                                    ),
                                )
                            },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PictureInPictureAlt,
                                contentDescription = tr("صورة داخل صورة"),
                                tint = Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { videoMenuExpanded = true },
                                modifier = Modifier.size(30.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = tr("خيارات"),
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            DropdownMenu(
                                expanded = videoMenuExpanded,
                                onDismissRequest = { videoMenuExpanded = false },
                                modifier = Modifier.background(g.panel),
                            ) {
                                DropdownMenuItem(
                                    text = { Text(tr("سرعة التشغيل: {0}", formatSpeedLabel(playbackSpeed)), color = g.text) },
                                    leadingIcon = { Icon(Icons.Rounded.Speed, contentDescription = null, tint = g.accent) },
                                    onClick = { videoMenuExpanded = false; showVideoSettings = true },
                                )
                                DropdownMenuItem(
                                    text = { Text(tr("الجودة: {0}", qualityLabel), color = g.text) },
                                    leadingIcon = { Icon(Icons.Rounded.HighQuality, contentDescription = null, tint = g.accent) },
                                    onClick = { videoMenuExpanded = false; showVideoSettings = true },
                                )
                                DropdownMenuItem(
                                    text = { Text(tr(if (loopEnabled) "تكرار الفيديو: مفعّل" else "تكرار الفيديو: متوقف"), color = g.text) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Repeat,
                                            contentDescription = null,
                                            tint = if (loopEnabled) g.accent else g.muted,
                                        )
                                    },
                                    onClick = { videoMenuExpanded = false; loopEnabled = !loopEnabled },
                                )
                                if (item.authorId > 0 && !item.mine) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (isFollowed) "إلغاء متابعة ${item.authorName}" else "متابعة ${item.authorName}",
                                                color = g.accent,
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (isFollowed) Icons.Rounded.Check else Icons.Rounded.PersonAdd,
                                                contentDescription = null,
                                                tint = g.accent,
                                            )
                                        },
                                        onClick = { videoMenuExpanded = false; onToggleFollow() },
                                    )
                                }
                                if (!item.mine) {
                                    DropdownMenuItem(
                                        text = { Text(tr("إبلاغ"), color = g.text) },
                                        leadingIcon = { Icon(Icons.Rounded.Flag, contentDescription = null, tint = g.muted) },
                                        onClick = { videoMenuExpanded = false; onReport() },
                                    )
                                }
                                if (isOwner) {
                                    HorizontalDivider(color = g.border)
                                    DropdownMenuItem(
                                        text = { Text(if (item.pinned) tr("إلغاء التثبيت") else tr("تثبيت المنشور"), color = g.accent) },
                                        leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null, tint = g.accent) },
                                        onClick = { videoMenuExpanded = false; onOwnerPin() },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(tr("إخفاء المنشور"), color = g.warn) },
                                        leadingIcon = { Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = g.warn) },
                                        onClick = { videoMenuExpanded = false; onOwnerHide() },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(tr("حذف المنشور"), color = g.danger) },
                                        leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = g.danger) },
                                        onClick = { videoMenuExpanded = false; onOwnerDelete() },
                                    )
                                    if (item.authorId > 0) {
                                        DropdownMenuItem(
                                            text = { Text(tr("حظر العضو"), color = g.danger) },
                                            leadingIcon = { Icon(Icons.Rounded.Block, contentDescription = null, tint = g.danger) },
                                            onClick = { videoMenuExpanded = false; onOwnerBan() },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Sleek RTL-proof LTR timeline bar (`0:05 / 0:20`, slim circular thumb, Play/Pause, Mute, Loop)
                    VideoTimelineBar(
                        positionMs = positionMs,
                        durationMs = durationMs,
                        isPlaying = isPlaying,
                        muted = muted,
                        loopEnabled = loopEnabled,
                        playbackSpeed = playbackSpeed,
                        onSpeedBadgeClick = { showVideoSettings = true },
                        onTogglePlay = { player.playWhenReady = !player.playWhenReady },
                        onSeekPreview = { target ->
                            isSeeking = true
                            positionMs = target
                        },
                        onSeekCommit = { target ->
                            player.seekTo(target)
                            isSeeking = false
                        },
                        onToggleMute = onToggleMute,
                        onToggleLoop = { loopEnabled = !loopEnabled },
                        extraTrailingActions = if (!isPortraitOrSquare) {
                            {
                                IconButton(onClick = onToggleBookmark, modifier = Modifier.size(28.dp)) {
                                    Icon(
                                        imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                        contentDescription = if (isBookmarked) tr("إزالة من المحفوظات") else tr("حفظ المنشور"),
                                        tint = if (isBookmarked) g.accent else Color.White,
                                        modifier = Modifier.size(17.dp),
                                    )
                                }
                                IconButton(onClick = onShare, modifier = Modifier.size(28.dp)) {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = tr("مشاركة"),
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        } else {
                            null
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }

                if (playbackStatus == VideoPlaybackStatus.ERROR) {
                    Surface(
                        color = Color(0xCC0A0F1D),
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable {
                                playbackErrorText = null
                                playbackStatus = VideoPlaybackStatus.BUFFERING
                                player.prepare()
                                player.playWhenReady = true
                            },
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = tr("إعادة المحاولة"),
                                tint = Color.White,
                                modifier = Modifier.size(34.dp),
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = playbackErrorText ?: "تعذّر تشغيل الفيديو — اضغط لإعادة المحاولة",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                            )
                        }
                    }
                }
            }

            if (showVideoSettings) {
                VideoSettingsDialog(
                    playbackSpeed = playbackSpeed,
                    maxQualityHeightPx = maxQualityHeightPx,
                    muted = muted,
                    loopEnabled = loopEnabled,
                    onSelectSpeed = { playbackSpeed = it },
                    onSelectQuality = { maxQualityHeightPx = it },
                    onToggleMute = onToggleMute,
                    onToggleLoop = { loopEnabled = !loopEnabled },
                    onEnterSystemPip = onEnterPip,
                    onDismiss = { showVideoSettings = false },
                )
            }
        } else if (item.imageUrl != null) {
            AsyncImage(
                model = item.imageUrl,
                contentDescription = item.text.take(40),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(g.panel),
            )
        }

        if (item.videoUri == null) {
            HorizontalDivider(color = g.border)
            // Borderless Heart/Comment with counts underneath + Gift directly beside + Share & Bookmark
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VerticalPostAction(
                        label = likeCount.toString(),
                        tint = if (isLiked) g.danger else g.muted,
                        icon = {
                            Icon(
                                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = tr("إعجاب"),
                                tint = if (isLiked) g.danger else g.muted,
                                modifier = Modifier.size(21.dp),
                            )
                        },
                        onClick = onToggleLike,
                    )
                    VerticalPostAction(
                        label = item.commentsCount.toString(),
                        tint = g.muted,
                        icon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Comment,
                                contentDescription = tr("التعليقات"),
                                tint = g.muted,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        onClick = onOpenComments,
                    )
                    VerticalPostAction(
                        label = tr("هدية"),
                        tint = g.accent,
                        icon = { Text("🎁", fontSize = 18.sp) },
                        onClick = onOpenGift,
                    )
                    VerticalPostAction(
                        label = tr("مشاركة"),
                        tint = g.muted,
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = tr("مشاركة"),
                                tint = g.muted,
                                modifier = Modifier.size(19.dp),
                            )
                        },
                        onClick = onShare,
                    )
                }

                IconButton(onClick = onToggleBookmark) {
                    Icon(
                        imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = if (isBookmarked) tr("إزالة من المحفوظات") else tr("حفظ المنشور"),
                        tint = if (isBookmarked) g.accent else g.muted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
