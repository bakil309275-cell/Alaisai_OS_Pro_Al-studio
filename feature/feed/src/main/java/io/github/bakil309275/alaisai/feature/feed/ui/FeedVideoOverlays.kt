package io.github.bakil309275.alaisai.feature.feed.ui

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import io.github.bakil309275.alaisai.core.design.component.AlaisaiDialogFrame
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPillButton
import io.github.bakil309275.alaisai.core.design.theme.LocalAlaisaiGlass
import io.github.bakil309275.alaisai.core.design.util.tr
import io.github.bakil309275.alaisai.core.media.MediaCachePolicy
import io.github.bakil309275.alaisai.core.media.VideoPlayerFactory
import io.github.bakil309275.alaisai.core.network.model.EcoGiftDto
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt
import io.github.bakil309275.alaisai.core.design.util.alaisaiDialogSafePadding

internal val VIDEO_SPEED_OPTIONS: List<Float> = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

/** Quality cap ceiling in pixels (null = Auto / original adaptive track). */
internal data class VideoQualityOption(val labelAr: String, val maxHeightPx: Int?)

internal val VIDEO_QUALITY_OPTIONS: List<VideoQualityOption> = listOf(
    VideoQualityOption("تلقائي", null),
    VideoQualityOption("720p", 720),
    VideoQualityOption("480p", 480),
    VideoQualityOption("360p", 360),
)

internal fun applyVideoQualityCap(player: Player, maxHeightPx: Int?) {
    val builder = player.trackSelectionParameters.buildUpon()
    if (maxHeightPx == null) {
        builder.clearVideoSizeConstraints()
    } else {
        builder.setMaxVideoSize(Int.MAX_VALUE, maxHeightPx)
    }
    player.trackSelectionParameters = builder.build()
}

internal fun formatSpeedLabel(speed: Float): String =
    "${speed}x".replace(".0x", "x")

fun formatVideoTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", mins, secs)
}

/**
 * Borderless vertical post action: crisp icon with numeric count/label directly underneath (NO circle).
 */
@Composable
fun VerticalPostAction(
    label: String,
    tint: Color,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 5.dp, vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        icon()
        Text(
            text = label,
            color = tint,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/**
 * Sleek, RTL-proof video timeline bar.
 * Always forces `LayoutDirection.Ltr` so scrubbing moves left -> right and timestamps always
 * read `0:05 / 0:20` (never bidi-reversed to `0:20 / 0:05` in Arabic RTL).
 * Uses a custom slim `Canvas` track + circular dot thumb instead of Material 3's thick vertical-bar Slider.
 */
@Composable
fun VideoTimelineBar(
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    muted: Boolean,
    loopEnabled: Boolean,
    onTogglePlay: () -> Unit,
    onSeekPreview: (Long) -> Unit,
    onSeekCommit: (Long) -> Unit,
    onToggleMute: () -> Unit,
    onToggleLoop: () -> Unit,
    modifier: Modifier = Modifier,
    playbackSpeed: Float = 1f,
    onSpeedBadgeClick: (() -> Unit)? = null,
    extraTrailingActions: (@Composable () -> Unit)? = null,
) {
    val g = LocalAlaisaiGlass.current
    var trackWidthPx by remember { mutableFloatStateOf(1f) }
    var dragging by remember { mutableStateOf(false) }

    val safeDuration = durationMs.coerceAtLeast(0L)
    val safePosition = positionMs.coerceIn(0L, if (safeDuration > 0L) safeDuration else positionMs.coerceAtLeast(0L))
    val fraction = if (safeDuration > 0L) (safePosition.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f) else 0f

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (safeDuration > 0L) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                        .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                        .pointerInput(safeDuration) {
                            detectTapGestures { offset ->
                                val frac = (offset.x / trackWidthPx).coerceIn(0f, 1f)
                                val target = (frac * safeDuration).toLong()
                                onSeekPreview(target)
                                onSeekCommit(target)
                            }
                        }
                        .pointerInput(safeDuration) {
                            var dragTargetMs = safePosition
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    dragging = true
                                    val frac = (offset.x / trackWidthPx).coerceIn(0f, 1f)
                                    dragTargetMs = (frac * safeDuration).toLong()
                                    onSeekPreview(dragTargetMs)
                                },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    val frac = (change.position.x / trackWidthPx).coerceIn(0f, 1f)
                                    dragTargetMs = (frac * safeDuration).toLong()
                                    onSeekPreview(dragTargetMs)
                                },
                                onDragEnd = {
                                    dragging = false
                                    onSeekCommit(dragTargetMs)
                                },
                                onDragCancel = {
                                    dragging = false
                                    onSeekCommit(dragTargetMs)
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(18.dp),
                    ) {
                        val centerY = size.height / 2f
                        val thumbRadius = if (dragging) 7.dp.toPx() else 5.dp.toPx()
                        val trackStroke = if (dragging) 4.dp.toPx() else 3.dp.toPx()
                        val startX = thumbRadius
                        val endX = (size.width - thumbRadius).coerceAtLeast(startX)
                        val activeX = startX + (endX - startX) * fraction

                        drawLine(
                            color = Color.White.copy(alpha = 0.34f),
                            start = Offset(startX, centerY),
                            end = Offset(endX, centerY),
                            strokeWidth = trackStroke,
                            cap = StrokeCap.Round,
                        )
                        if (activeX > startX) {
                            drawLine(
                                color = g.accent,
                                start = Offset(startX, centerY),
                                end = Offset(activeX, centerY),
                                strokeWidth = trackStroke,
                                cap = StrokeCap.Round,
                            )
                        }
                        drawCircle(
                            color = g.accent.copy(alpha = 0.32f),
                            radius = thumbRadius + 3.dp.toPx(),
                            center = Offset(activeX, centerY),
                        )
                        drawCircle(
                            color = Color.White,
                            radius = thumbRadius,
                            center = Offset(activeX, centerY),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = onTogglePlay,
                        modifier = Modifier.size(30.dp),
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) tr("إيقاف مؤقت") else tr("تشغيل"),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Text(
                        text = "${formatVideoTime(safePosition)} / ${formatVideoTime(safeDuration)}",
                        color = Color.White.copy(alpha = 0.94f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                    )
                    if (playbackSpeed != 1f && onSpeedBadgeClick != null) {
                        Surface(
                            color = g.accent.copy(alpha = 0.24f),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .padding(start = 4.dp)
                                .clickable(onClick = onSpeedBadgeClick),
                        ) {
                            Text(
                                text = formatSpeedLabel(playbackSpeed),
                                color = g.accent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (extraTrailingActions != null) {
                        extraTrailingActions()
                    }
                    IconButton(
                        onClick = onToggleMute,
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            imageVector = if (muted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                            contentDescription = if (muted) tr("تشغيل الصوت") else tr("كتم الصوت"),
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = onToggleLoop,
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Repeat,
                            contentDescription = tr("تكرار الفيديو"),
                            tint = if (loopEnabled) g.accent else Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Real gift picker dialog backed strictly by `GET v1/eco/config` and `POST v1/eco/gift`.
 * Zero fake/mock gift rows.
 */
@Composable
internal fun GiftPickerDialog(
    targetPost: FeedCardUiModel,
    gifts: List<EcoGiftDto>,
    loading: Boolean,
    error: String?,
    sending: Boolean,
    walletBalance: Double?,
    onRetry: () -> Unit,
    onSend: (giftId: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    var selectedGiftId by remember(gifts) { mutableStateOf(gifts.firstOrNull()?.id.orEmpty()) }
    val selectedGift = gifts.firstOrNull { it.id == selectedGiftId }

    Dialog(
        onDismissRequest = { if (!sending) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(g.dialogScrim)
                .alaisaiDialogSafePadding()
                .clickable { if (!sending) onDismiss() }
                .padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "🎁 ${tr("إرسال هدية")}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                        )
                        Text(
                            text = tr("اختر هدية لدعم {0}", targetPost.authorName),
                            style = MaterialTheme.typography.bodySmall,
                            color = g.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onDismiss, enabled = !sending) {
                        Icon(Icons.Rounded.Close, contentDescription = tr("إغلاق"), tint = g.text)
                    }
                }

                walletBalance?.let { bal ->
                    Surface(
                        color = g.accent.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, g.accent.copy(alpha = 0.35f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = tr("رصيدك المتاح"),
                                style = MaterialTheme.typography.labelMedium,
                                color = g.muted,
                            )
                            Text(
                                text = "${VideoPlayerMath.formatPoints(bal)} ${tr("نقطة")} (${String.format(Locale.US, "%.2f$", bal)})",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = g.accent,
                            )
                        }
                    }
                }

                when {
                    loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = g.accent, modifier = Modifier.size(30.dp))
                        }
                    }

                    error != null -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = tr("تعذّر تحميل الهدايا"),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = g.danger,
                            )
                            Text(
                                text = error,
                                style = MaterialTheme.typography.bodySmall,
                                color = g.muted,
                            )
                            AlaisaiPillButton(
                                text = tr("إعادة المحاولة"),
                                onClick = onRetry,
                                containerColor = g.accent,
                                contentColor = g.accentInk,
                                borderColor = g.accent,
                            )
                        }
                    }

                    gifts.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(100.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = tr("لا توجد هدايا متاحة حالياً"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = g.muted,
                            )
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(vertical = 2.dp),
                        ) {
                            items(gifts, key = { it.id }) { gift ->
                                val isSelected = gift.id == selectedGiftId
                                Surface(
                                    color = if (isSelected) g.accent.copy(alpha = 0.16f) else g.panel2,
                                    border = BorderStroke(1.dp, if (isSelected) g.accent else g.border),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !sending) { selectedGiftId = gift.id },
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text(
                                                text = gift.icon.ifBlank { "🎁" },
                                                fontSize = 22.sp,
                                            )
                                            Column {
                                                Text(
                                                    text = gift.name.ifBlank { gift.id },
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                                    color = g.text,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = "${VideoPlayerMath.formatPoints(gift.price)} ${tr("نقطة")}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = g.muted,
                                                )
                                            }
                                        }
                                        Text(
                                            text = String.format(Locale.US, "%.2f$", gift.price),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                                            color = if (isSelected) g.accent else g.text,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AlaisaiPillButton(
                        text = if (sending) tr("جاري التحميل...") else tr("إرسال الهدية الآن"),
                        enabled = !sending && !loading && selectedGift != null,
                        onClick = { selectedGift?.let { onSend(it.id) } },
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(
                        text = tr("إلغاء"),
                        enabled = !sending,
                        onClick = onDismiss,
                        containerColor = g.panel2,
                        contentColor = g.text,
                        borderColor = g.border,
                    )
                }
            }
        }
    }
}

/**
 * Video settings dialog invoked from the `⋮` overflow menu: playback speed, quality cap, mute, loop, and optional system PiP.
 */
@Composable
internal fun VideoSettingsDialog(
    playbackSpeed: Float,
    maxQualityHeightPx: Int?,
    muted: Boolean,
    loopEnabled: Boolean,
    onSelectSpeed: (Float) -> Unit,
    onSelectQuality: (Int?) -> Unit,
    onToggleMute: () -> Unit,
    onToggleLoop: () -> Unit,
    onEnterSystemPip: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(g.dialogScrim)
                .alaisaiDialogSafePadding()
                .clickable(onClick = onDismiss)
                .padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = tr("إعدادات الفيديو"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = tr("إغلاق"), tint = g.text)
                    }
                }

                // Speed selector
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Speed, contentDescription = null, tint = g.accent, modifier = Modifier.size(18.dp))
                    Text(tr("سرعة التشغيل"), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = g.text)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    VIDEO_SPEED_OPTIONS.forEach { spd ->
                        val active = kotlin.math.abs(spd - playbackSpeed) < 0.01f
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) g.accent else g.panel2,
                            border = BorderStroke(1.dp, if (active) g.accent else g.border),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onSelectSpeed(spd) },
                        ) {
                            Box(modifier = Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    text = formatSpeedLabel(spd),
                                    color = if (active) g.accentInk else g.text,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                // Quality cap selector (applies TrackSelectionParameters.setMaxVideoSize)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.HighQuality, contentDescription = null, tint = g.accent, modifier = Modifier.size(18.dp))
                    Text(tr("الجودة"), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = g.text)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    VIDEO_QUALITY_OPTIONS.forEach { opt ->
                        val active = opt.maxHeightPx == maxQualityHeightPx
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) g.accent else g.panel2,
                            border = BorderStroke(1.dp, if (active) g.accent else g.border),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onSelectQuality(opt.maxHeightPx) },
                        ) {
                            Box(modifier = Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    text = tr(opt.labelAr),
                                    color = if (active) g.accentInk else g.text,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = g.border)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AlaisaiPillButton(
                        text = if (muted) tr("تشغيل الصوت") else tr("كتم الصوت"),
                        onClick = onToggleMute,
                        containerColor = if (muted) g.panel2 else g.accent.copy(alpha = 0.16f),
                        contentColor = if (muted) g.text else g.accent,
                        borderColor = if (muted) g.border else g.accent,
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(
                        text = tr("تكرار الفيديو"),
                        onClick = onToggleLoop,
                        containerColor = if (loopEnabled) g.accent.copy(alpha = 0.16f) else g.panel2,
                        contentColor = if (loopEnabled) g.accent else g.text,
                        borderColor = if (loopEnabled) g.accent else g.border,
                        modifier = Modifier.weight(1f),
                    )
                }

                if (onEnterSystemPip != null) {
                    AlaisaiPillButton(
                        text = tr("نافذة مصغّرة للنظام"),
                        onClick = {
                            onDismiss()
                            onEnterSystemPip()
                        },
                        containerColor = g.panel2,
                        contentColor = g.muted,
                        borderColor = g.border,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/**
 * Fullscreen vertical-swipe video pager (`ملء الشاشة`):
 * Swipe up for next video, swipe down for previous video.
 * Includes borderless Heart+count, Comment+count, Gift, PiP, and `⋮` menu (video settings + owner commands).
 */
@OptIn(UnstableApi::class)
@Composable
internal fun FullscreenVideoPagerDialog(
    videoPosts: List<FeedCardUiModel>,
    startPostId: Int,
    startPositionMs: Long,
    muted: Boolean,
    isOwner: Boolean,
    reactionsByPostId: Map<Int, io.github.bakil309275.alaisai.core.database.entity.PostReactionEntity>,
    videoPlayerFactory: VideoPlayerFactory,
    onToggleMute: () -> Unit,
    onToggleLike: (Int) -> Unit,
    onOpenComments: (Int) -> Unit,
    onOpenGift: (FeedCardUiModel) -> Unit,
    onEnterInAppPip: (VideoPipSession) -> Unit,
    onEnterSystemPip: () -> Unit,
    onOwnerPin: (FeedCardUiModel) -> Unit,
    onOwnerHide: (Int) -> Unit,
    onOwnerDelete: (Int) -> Unit,
    onOwnerBan: (FeedCardUiModel) -> Unit,
    onDismiss: () -> Unit,
    bookmarkedPostIds: Set<Int> = emptySet(),
    followedUserIds: Set<Int> = emptySet(),
    onToggleBookmark: (Int) -> Unit = {},
    onToggleFollow: (FeedCardUiModel) -> Unit = {},
    onShare: (FeedCardUiModel) -> Unit = {},
    onReport: (FeedCardUiModel) -> Unit = {},
    onActiveVideoChanged: (VideoPipSession?) -> Unit = {},
) {
    if (videoPosts.isEmpty()) {
        onDismiss()
        return
    }
    val initialIndex = remember(videoPosts, startPostId) {
        videoPosts.indexOfFirst { it.id == startPostId }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(initialPage = initialIndex, pageCount = { videoPosts.size })

    DisposableEffect(Unit) {
        onDispose { onActiveVideoChanged(null) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            VerticalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val post = videoPosts[page]
                val videoUri = post.videoUri ?: return@VerticalPager
                val isCurrent = pagerState.currentPage == page
                val reaction = reactionsByPostId[post.id]
                val isLiked = reaction?.myLike == true
                val likeCount = reaction?.totalCount ?: 0

                FullscreenVideoPage(
                    post = post,
                    videoUri = videoUri,
                    isActive = isCurrent,
                    initialPositionMs = if (page == initialIndex) startPositionMs else 0L,
                    pageNumber = page + 1,
                    totalPages = videoPosts.size,
                    muted = muted,
                    isLiked = isLiked,
                    likeCount = likeCount,
                    isBookmarked = post.id in bookmarkedPostIds,
                    isFollowed = post.authorId in followedUserIds,
                    isOwner = isOwner,
                    videoPlayerFactory = videoPlayerFactory,
                    onToggleMute = onToggleMute,
                    onToggleLike = { onToggleLike(post.id) },
                    onOpenComments = { onOpenComments(post.id) },
                    onOpenGift = { onOpenGift(post) },
                    onToggleBookmark = { onToggleBookmark(post.id) },
                    onToggleFollow = { onToggleFollow(post) },
                    onShare = { onShare(post) },
                    onReport = { onReport(post) },
                    onEnterInAppPip = onEnterInAppPip,
                    onEnterSystemPip = onEnterSystemPip,
                    onOwnerPin = { onOwnerPin(post) },
                    onOwnerHide = { onOwnerHide(post.id) },
                    onOwnerDelete = { onOwnerDelete(post.id) },
                    onOwnerBan = { onOwnerBan(post) },
                    onActiveVideoChanged = onActiveVideoChanged,
                    onClose = onDismiss,
                )
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun FullscreenVideoPage(
    post: FeedCardUiModel,
    videoUri: android.net.Uri,
    isActive: Boolean,
    initialPositionMs: Long,
    pageNumber: Int,
    totalPages: Int,
    muted: Boolean,
    isLiked: Boolean,
    likeCount: Int,
    isBookmarked: Boolean,
    isFollowed: Boolean,
    isOwner: Boolean,
    videoPlayerFactory: VideoPlayerFactory,
    onToggleMute: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenComments: () -> Unit,
    onOpenGift: () -> Unit,
    onToggleBookmark: () -> Unit,
    onToggleFollow: () -> Unit,
    onShare: () -> Unit,
    onReport: () -> Unit,
    onEnterInAppPip: (VideoPipSession) -> Unit,
    onEnterSystemPip: () -> Unit,
    onOwnerPin: () -> Unit,
    onOwnerHide: () -> Unit,
    onOwnerDelete: () -> Unit,
    onOwnerBan: () -> Unit,
    onActiveVideoChanged: (VideoPipSession?) -> Unit,
    onClose: () -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    var isPlaying by remember(videoUri) { mutableStateOf(false) }
    var aspectRatio by remember(videoUri) { mutableFloatStateOf(VideoPlayerMath.DEFAULT_FEED_ASPECT_RATIO) }
    var playbackSpeed by remember(videoUri) { mutableFloatStateOf(1f) }
    var maxQualityHeightPx by remember(videoUri) { mutableStateOf<Int?>(null) }
    var loopEnabled by remember(videoUri) { mutableStateOf(true) }
    var positionMs by remember(videoUri) { mutableLongStateOf(initialPositionMs) }
    var durationMs by remember(videoUri) { mutableLongStateOf(0L) }
    var isSeeking by remember(videoUri) { mutableStateOf(false) }
    var errorText by remember(videoUri) { mutableStateOf<String?>(null) }
    var menuExpanded by remember { mutableStateOf(false) }
    var showVideoSettings by remember { mutableStateOf(false) }

    val player = remember(videoUri) {
        videoPlayerFactory.createFeedPlayer().apply {
            setMediaItem(MediaItem.fromUri(videoUri))
            if (initialPositionMs > 0L) seekTo(initialPositionMs)
            prepare()
        }
    }

    DisposableEffect(player, videoUri) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                aspectRatio = VideoPlayerMath.computeVideoAspectRatio(
                    width = videoSize.width,
                    height = videoSize.height,
                    pixelWidthHeightRatio = videoSize.pixelWidthHeightRatio,
                )
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    errorText = null
                    durationMs = player.duration.coerceAtLeast(0L)
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                errorText = MediaCachePolicy.mapPlaybackErrorMessage(error.errorCode)
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(isActive, muted) {
        player.volume = if (muted) 0f else 1f
        player.playWhenReady = isActive
    }
    LaunchedEffect(playbackSpeed) { player.setPlaybackSpeed(playbackSpeed) }
    LaunchedEffect(loopEnabled) {
        player.repeatMode = if (loopEnabled) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }
    LaunchedEffect(maxQualityHeightPx) { applyVideoQualityCap(player, maxQualityHeightPx) }
    LaunchedEffect(player, isPlaying, isSeeking, isActive) {
        while (isActive) {
            if (!isSeeking) {
                positionMs = player.currentPosition.coerceAtLeast(0L)
                val dur = player.duration
                if (dur > 0L) durationMs = dur
                onActiveVideoChanged(
                    VideoPipSession(
                        post = post,
                        videoUri = videoUri,
                        startPositionMs = positionMs,
                        aspectRatio = aspectRatio,
                        playbackSpeed = playbackSpeed,
                        loopEnabled = loopEnabled,
                    ),
                )
            }
            delay(if (isPlaying) 250L else 600L)
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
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
            update = { it.player = player },
            modifier = Modifier
                .fillMaxSize()
                .clickable { player.playWhenReady = !player.playWhenReady },
        )

        // Subtle top/bottom gradient scrims for icon contrast
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .align(Alignment.TopCenter)
                .background(Brush.verticalGradient(listOf(Color(0x99000000), Color.Transparent))),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
                .align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xBB000000)))),
        )

        // Top bar: Close, author, page count
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .alaisaiDialogSafePadding(includeNavigationBar = false, includeIme = false)
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Surface(
                color = Color(0x66000000),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .size(38.dp)
                    .clickable(onClick = onClose),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = tr("إغلاق الفيديو"),
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Text(
                text = post.authorName,
                color = Color.White,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
            )
            Text(
                text = "$pageNumber / $totalPages",
                color = Color.White.copy(alpha = 0.85f),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0x55000000))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }

        // Borderless vertical action rail (Heart+count, Comment+count, Gift, Bookmark, Share, PiP, `⋮`)
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .alaisaiDialogSafePadding(includeStatusBar = false, includeIme = false)
                .padding(end = 10.dp, bottom = 84.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            VerticalPostAction(
                label = likeCount.toString(),
                tint = if (isLiked) Color(0xFFFF4D6D) else Color.White,
                icon = {
                    Icon(
                        imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = tr("إعجاب"),
                        tint = if (isLiked) Color(0xFFFF4D6D) else Color.White,
                        modifier = Modifier.size(28.dp),
                    )
                },
                onClick = onToggleLike,
            )
            VerticalPostAction(
                label = post.commentsCount.toString(),
                tint = Color.White,
                icon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Comment,
                        contentDescription = tr("التعليقات"),
                        tint = Color.White,
                        modifier = Modifier.size(26.dp),
                    )
                },
                onClick = onOpenComments,
            )
            VerticalPostAction(
                label = tr("هدية"),
                tint = Color(0xFFFFD166),
                icon = { Text("🎁", fontSize = 23.sp) },
                onClick = onOpenGift,
            )
            IconButton(
                onClick = onToggleBookmark,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    contentDescription = if (isBookmarked) tr("إزالة من المحفوظات") else tr("حفظ المنشور"),
                    tint = if (isBookmarked) g.accent else Color.White,
                    modifier = Modifier.size(24.dp),
                )
            }
            IconButton(
                onClick = onShare,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = tr("مشاركة"),
                    tint = Color.White,
                    modifier = Modifier.size(23.dp),
                )
            }
            VerticalPostAction(
                label = "PiP",
                tint = Color.White,
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.PictureInPictureAlt,
                        contentDescription = tr("صورة داخل صورة"),
                        tint = Color.White,
                        modifier = Modifier.size(23.dp),
                    )
                },
                onClick = {
                    onEnterInAppPip(
                        VideoPipSession(
                            post = post,
                            videoUri = videoUri,
                            startPositionMs = player.currentPosition.coerceAtLeast(0L),
                            aspectRatio = aspectRatio,
                            playbackSpeed = playbackSpeed,
                            loopEnabled = loopEnabled,
                        ),
                    )
                },
            )
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = tr("خيارات"),
                        tint = Color.White,
                        modifier = Modifier.size(26.dp),
                    )
                }
                val qualityLabel = VIDEO_QUALITY_OPTIONS.firstOrNull { it.maxHeightPx == maxQualityHeightPx }
                    ?.let { if (it.maxHeightPx == null) tr(it.labelAr) else it.labelAr }
                    ?: tr("تلقائي")
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    modifier = Modifier.background(g.panel),
                ) {
                    DropdownMenuItem(
                        text = { Text(tr("سرعة التشغيل: {0}", formatSpeedLabel(playbackSpeed)), color = g.text) },
                        leadingIcon = { Icon(Icons.Rounded.Speed, contentDescription = null, tint = g.accent) },
                        onClick = { menuExpanded = false; showVideoSettings = true },
                    )
                    DropdownMenuItem(
                        text = { Text(tr("الجودة: {0}", qualityLabel), color = g.text) },
                        leadingIcon = { Icon(Icons.Rounded.HighQuality, contentDescription = null, tint = g.accent) },
                        onClick = { menuExpanded = false; showVideoSettings = true },
                    )
                    DropdownMenuItem(
                        text = { Text(tr(if (loopEnabled) "تكرار الفيديو: مفعّل" else "تكرار الفيديو: متوقف"), color = g.text) },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Repeat,
                                contentDescription = null,
                                tint = if (loopEnabled) g.accent else g.muted,
                            )
                        },
                        onClick = { menuExpanded = false; loopEnabled = !loopEnabled },
                    )
                    if (post.authorId > 0 && !post.mine) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (isFollowed) "إلغاء متابعة ${post.authorName}" else "متابعة ${post.authorName}",
                                    color = g.accent,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    if (isFollowed) Icons.Rounded.Check else Icons.Rounded.PersonAdd,
                                    contentDescription = null,
                                    tint = g.accent,
                                )
                            },
                            onClick = { menuExpanded = false; onToggleFollow() },
                        )
                    }
                    if (!post.mine) {
                        DropdownMenuItem(
                            text = { Text(tr("إبلاغ"), color = g.text) },
                            leadingIcon = { Icon(Icons.Rounded.Flag, contentDescription = null, tint = g.muted) },
                            onClick = { menuExpanded = false; onReport() },
                        )
                    }
                    if (isOwner) {
                        HorizontalDivider(color = g.border)
                        DropdownMenuItem(
                            text = { Text(if (post.pinned) tr("إلغاء التثبيت") else tr("تثبيت المنشور"), color = g.accent) },
                            leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null, tint = g.accent) },
                            onClick = { menuExpanded = false; onOwnerPin() },
                        )
                        DropdownMenuItem(
                            text = { Text(tr("إخفاء المنشور"), color = g.warn) },
                            leadingIcon = { Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = g.warn) },
                            onClick = { menuExpanded = false; onOwnerHide() },
                        )
                        DropdownMenuItem(
                            text = { Text(tr("حذف المنشور"), color = g.danger) },
                            leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = g.danger) },
                            onClick = { menuExpanded = false; onOwnerDelete() },
                        )
                        if (post.authorId > 0) {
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

        // Bottom caption + swipe hint + RTL-proof LTR timeline bar
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .alaisaiDialogSafePadding(includeStatusBar = false, includeIme = false)
                .padding(horizontal = 14.dp, vertical = 14.dp),
        ) {
            if (post.text.isNotBlank()) {
                Text(
                    text = post.text,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 68.dp),
                )
            }
            if (totalPages > 1) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "↑ ${tr("اسحب للأعلى للتالي")}",
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 11.sp,
                )
            }
            Spacer(Modifier.height(4.dp))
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
            )
        }

        if (errorText != null) {
            Surface(
                color = Color(0xCC000000),
                modifier = Modifier
                    .fillMaxSize()
                    .clickable {
                        errorText = null
                        player.prepare()
                        player.playWhenReady = true
                    },
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp))
                    Spacer(Modifier.height(8.dp))
                    Text(errorText ?: "", color = Color.White, style = MaterialTheme.typography.bodySmall)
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
            onEnterSystemPip = onEnterSystemPip,
            onDismiss = { showVideoSettings = false },
        )
    }
}

/**
 * Draggable in-app Picture-in-Picture floating overlay (`صورة داخل صورة`):
 * Displays the video ONLY with compact controls: Play/Pause, Rewind `-10s`, Forward `+10s`,
 * and `✕` which stops playback, releases ExoPlayer, and closes the floating window.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun InAppPipFloatingOverlay(
    session: VideoPipSession,
    muted: Boolean,
    videoPlayerFactory: VideoPlayerFactory,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val g = LocalAlaisaiGlass.current
    val density = LocalDensity.current
    var isPlaying by remember(session.videoUri) { mutableStateOf(true) }
    var aspectRatio by remember(session.videoUri) { mutableFloatStateOf(session.aspectRatio) }

    val player = remember(session.videoUri) {
        videoPlayerFactory.createFeedPlayer().apply {
            setMediaItem(MediaItem.fromUri(session.videoUri))
            if (session.startPositionMs > 0L) seekTo(session.startPositionMs)
            setPlaybackSpeed(session.playbackSpeed)
            repeatMode = if (session.loopEnabled) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            volume = if (muted) 0f else 1f
            playWhenReady = true
            prepare()
        }
    }

    DisposableEffect(player, session.videoUri) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                aspectRatio = VideoPlayerMath.computeVideoAspectRatio(
                    width = videoSize.width,
                    height = videoSize.height,
                    pixelWidthHeightRatio = videoSize.pixelWidthHeightRatio,
                )
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        player.addListener(listener)
        onDispose {
            player.playWhenReady = false
            player.stop()
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(muted) {
        player.volume = if (muted) 0f else 1f
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val pipWidthDp = if (aspectRatio >= 1f) 216.dp else 148.dp
        val pipHeightDp = (pipWidthDp / aspectRatio).coerceIn(120.dp, 260.dp)
        val pipWidthPx = with(density) { pipWidthDp.toPx() }
        val pipHeightPx = with(density) { pipHeightDp.toPx() }
        val maxXPx = (with(density) { maxWidth.toPx() } - pipWidthPx - 12f).coerceAtLeast(0f)
        val maxYPx = (with(density) { maxHeight.toPx() } - pipHeightPx - 12f).coerceAtLeast(0f)

        var offsetX by remember(maxXPx) { mutableFloatStateOf(maxXPx) }
        var offsetY by remember(maxYPx) { mutableFloatStateOf(maxYPx) }

        val clampedX = offsetX.coerceIn(12f, maxXPx.coerceAtLeast(12f))
        val clampedY = offsetY.coerceIn(12f, maxYPx.coerceAtLeast(12f))

        Box(
            modifier = Modifier
                .offset { IntOffset(clampedX.roundToInt(), clampedY.roundToInt()) }
                .size(width = pipWidthDp, height = pipHeightDp)
                .shadow(14.dp, RoundedCornerShape(14.dp))
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black)
                .border(BorderStroke(1.dp, g.accent.copy(alpha = 0.65f)), RoundedCornerShape(14.dp))
                .pointerInput(maxXPx, maxYPx) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        offsetX = (offsetX + dragAmount.x).coerceIn(12f, maxXPx.coerceAtLeast(12f))
                        offsetY = (offsetY + dragAmount.y).coerceIn(12f, maxYPx.coerceAtLeast(12f))
                    }
                },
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
                update = { it.player = player },
                modifier = Modifier.fillMaxSize(),
            )

            // Close `✕` stops playback and dismisses the floating window immediately
            Surface(
                color = Color(0xBB000000),
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(28.dp)
                    .clickable {
                        player.playWhenReady = false
                        player.stop()
                        onClose()
                    },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = tr("إغلاق الفيديو"),
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // Bottom video-only controls: -10s, Play/Pause, +10s
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color(0xAA000000))
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = {
                        val target = VideoPlayerMath.clampSeekMs(
                            currentMs = player.currentPosition,
                            deltaMs = -VideoPlayerMath.SKIP_DELTA_MS,
                            durationMs = player.duration,
                        )
                        player.seekTo(target)
                    },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Replay10,
                        contentDescription = tr("رجوع 10 ثوانٍ"),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = { player.playWhenReady = !player.playWhenReady },
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) tr("إيقاف مؤقت") else tr("تشغيل"),
                        tint = Color.White,
                        modifier = Modifier.size(24.dp),
                    )
                }
                IconButton(
                    onClick = {
                        val target = VideoPlayerMath.clampSeekMs(
                            currentMs = player.currentPosition,
                            deltaMs = VideoPlayerMath.SKIP_DELTA_MS,
                            durationMs = player.duration,
                        )
                        player.seekTo(target)
                    },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Forward10,
                        contentDescription = tr("تقديم 10 ثوانٍ"),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
