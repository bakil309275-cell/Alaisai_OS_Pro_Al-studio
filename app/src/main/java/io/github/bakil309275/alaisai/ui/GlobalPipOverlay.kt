package io.github.bakil309275.alaisai.ui

import android.net.Uri
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import io.github.bakil309275.alaisai.core.design.theme.LocalAlaisaiGlass
import io.github.bakil309275.alaisai.core.design.util.tr
import io.github.bakil309275.alaisai.core.media.GlobalPipSession
import io.github.bakil309275.alaisai.core.media.PipGeometryMath
import io.github.bakil309275.alaisai.core.media.VideoPlayerFactory
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * App-wide floating video-only Picture-in-Picture overlay mounted at [io.github.bakil309275.alaisai.MainActivity]
 * root so it floats above EVERY window (Desktop, Community, Wallet, Explorer, Owner, GitFlash, CloudHub, Settings).
 *
 * - Normal mode (`isInSystemPip == false`): freely draggable in ANY direction with `-10s`, Play/Pause, `+10s`,
 *   System PiP minimize button, and `✕` to stop & release playback.
 * - Android System PiP mode (`isInSystemPip == true`, triggered by Home circle press or System PiP button):
 *   expands the exact same [Player] instance full-frame with zero UI chrome for a crisp floating phone window.
 */
@OptIn(UnstableApi::class)
@Composable
fun GlobalPipOverlay(
    session: GlobalPipSession,
    muted: Boolean,
    isInSystemPip: Boolean,
    videoPlayerFactory: VideoPlayerFactory,
    onPlaybackChanged: (isPlaying: Boolean, positionMs: Long, aspectRatio: Float) -> Unit,
    onEnterSystemPip: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val g = LocalAlaisaiGlass.current
    val density = LocalDensity.current
    var isPlaying by remember(session.videoUri) { mutableStateOf(true) }
    var aspectRatio by remember(session.videoUri) {
        mutableFloatStateOf(PipGeometryMath.sanitizeAspectRatio(session.aspectRatio))
    }

    val player = remember(session.videoUri) {
        videoPlayerFactory.createFeedPlayer().apply {
            setMediaItem(MediaItem.fromUri(Uri.parse(session.videoUri)))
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
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val ratio = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat()
                    val safeRatio = PipGeometryMath.sanitizeAspectRatio(ratio)
                    aspectRatio = safeRatio
                    onPlaybackChanged(player.isPlaying, player.currentPosition.coerceAtLeast(0L), safeRatio)
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                onPlaybackChanged(playing, player.currentPosition.coerceAtLeast(0L), aspectRatio)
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

    // Periodically sync playback position so Home-button handoff preserves exact timestamp
    LaunchedEffect(player, session.videoUri) {
        while (true) {
            onPlaybackChanged(player.isPlaying, player.currentPosition.coerceAtLeast(0L), aspectRatio)
            delay(500L)
        }
    }

    if (isInSystemPip) {
        // Pure video-only full-frame inside the Android floating phone window
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black),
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
        }
        return
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val (cardW, cardH) = PipGeometryMath.computePipCardSizeDp(aspectRatio)
        val pipWidthDp = cardW.dp
        val pipHeightDp = cardH.dp
        val containerWidthPx = with(density) { maxWidth.toPx() }
        val containerHeightPx = with(density) { maxHeight.toPx() }
        val pipWidthPx = with(density) { pipWidthDp.toPx() }
        val pipHeightPx = with(density) { pipHeightDp.toPx() }
        val marginPx = with(density) { 12.dp.toPx() }
        val bottomReservePx = with(density) { 64.dp.toPx() }

        var offsetX by remember(session.videoUri) {
            val (ix, _) = PipGeometryMath.resolveInitialOffset(
                containerWidthPx = containerWidthPx,
                containerHeightPx = containerHeightPx,
                pipWidthPx = pipWidthPx,
                pipHeightPx = pipHeightPx,
                marginPx = marginPx,
                bottomReservePx = bottomReservePx,
            )
            mutableFloatStateOf(ix)
        }
        var offsetY by remember(session.videoUri) {
            val (_, iy) = PipGeometryMath.resolveInitialOffset(
                containerWidthPx = containerWidthPx,
                containerHeightPx = containerHeightPx,
                pipWidthPx = pipWidthPx,
                pipHeightPx = pipHeightPx,
                marginPx = marginPx,
                bottomReservePx = bottomReservePx,
            )
            mutableFloatStateOf(iy)
        }

        val (clampedX, clampedY) = PipGeometryMath.clampDragOffset(
            x = offsetX,
            y = offsetY,
            containerWidthPx = containerWidthPx,
            containerHeightPx = containerHeightPx,
            pipWidthPx = pipWidthPx,
            pipHeightPx = pipHeightPx,
            marginPx = marginPx,
        )

        Box(
            modifier = Modifier
                .offset { IntOffset(clampedX.roundToInt(), clampedY.roundToInt()) }
                .size(width = pipWidthDp, height = pipHeightDp)
                .shadow(16.dp, RoundedCornerShape(14.dp))
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black)
                .border(BorderStroke(1.2.dp, g.accent.copy(alpha = 0.72f)), RoundedCornerShape(14.dp))
                .pointerInput(containerWidthPx, containerHeightPx, pipWidthPx, pipHeightPx) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val (nx, ny) = PipGeometryMath.clampDragOffset(
                            x = offsetX + dragAmount.x,
                            y = offsetY + dragAmount.y,
                            containerWidthPx = containerWidthPx,
                            containerHeightPx = containerHeightPx,
                            pipWidthPx = pipWidthPx,
                            pipHeightPx = pipHeightPx,
                            marginPx = marginPx,
                        )
                        offsetX = nx
                        offsetY = ny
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

            // Top action buttons: System PiP (float over phone) + Close `✕`
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = Color(0xBB000000),
                    shape = CircleShape,
                    modifier = Modifier
                        .size(28.dp)
                        .clickable { onEnterSystemPip() },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.PictureInPictureAlt,
                            contentDescription = tr("نافذة عائمة على الهاتف"),
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Surface(
                    color = Color(0xBB000000),
                    shape = CircleShape,
                    modifier = Modifier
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
                        val target = (player.currentPosition - 10_000L).coerceAtLeast(0L)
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
                        val dur = player.duration
                        val raw = player.currentPosition + 10_000L
                        val target = if (dur > 0L) raw.coerceAtMost(dur) else raw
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
