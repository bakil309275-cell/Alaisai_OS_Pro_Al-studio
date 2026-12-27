package io.github.bakil309275.alaisai.core.media

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/**
 * Pure-JVM session descriptor for app-wide floating Picture-in-Picture and Android System PiP.
 * Uses [String] URI so controller logic and geometry math stay fully testable without Android stubs.
 */
data class GlobalPipSession(
    val postId: Int,
    val title: String,
    val videoUri: String,
    val startPositionMs: Long = 0L,
    val aspectRatio: Float = 9f / 16f,
    val playbackSpeed: Float = 1f,
    val loopEnabled: Boolean = false,
)

data class GlobalPipState(
    val session: GlobalPipSession? = null,
    val muted: Boolean = false,
    val isPlaying: Boolean = true,
    val lastPositionMs: Long = 0L,
    val systemPipCandidate: GlobalPipSession? = null,
)

/**
 * Pure-JVM math helpers for free 2D in-app dragging and safe Android System PiP aspect ratios.
 */
object PipGeometryMath {
    const val MIN_SYSTEM_PIP_RATIO = 1f / 2.39f
    const val MAX_SYSTEM_PIP_RATIO = 2.39f
    const val DEFAULT_ASPECT_RATIO = 9f / 16f
    private const val RATIONAL_SCALE = 1000

    fun sanitizeAspectRatio(aspectRatio: Float): Float {
        if (!aspectRatio.isFinite() || aspectRatio <= 0f) return DEFAULT_ASPECT_RATIO
        return aspectRatio.coerceIn(0.35f, 3.0f)
    }

    /**
     * Converts any video aspect ratio into a safe integer `(numerator, denominator)` pair guaranteed
     * to satisfy Android's `PictureInPictureParams.Builder.setAspectRatio` bounds (`1/2.39 .. 2.39`).
     */
    fun clampAspectRatioForSystemPip(aspectRatio: Float): Pair<Int, Int> {
        val safe = if (!aspectRatio.isFinite() || aspectRatio <= 0f) {
            DEFAULT_ASPECT_RATIO
        } else {
            aspectRatio.coerceIn(MIN_SYSTEM_PIP_RATIO, MAX_SYSTEM_PIP_RATIO)
        }
        val num = (safe * RATIONAL_SCALE).roundToInt().coerceIn(419, 2390)
        return num to RATIONAL_SCALE
    }

    /**
     * Adaptive floating card dimensions in `dp` preserving the video's natural orientation.
     */
    fun computePipCardSizeDp(aspectRatio: Float): Pair<Float, Float> {
        val safe = sanitizeAspectRatio(aspectRatio)
        val widthDp = if (safe >= 1f) 216f else 148f
        val heightDp = (widthDp / safe).coerceIn(120f, 260f)
        return widthDp to heightDp
    }

    /**
     * Clamps a 2D drag offset safely in all directions inside the container viewport.
     * Never throws even if the container is temporarily smaller than the floating PiP card.
     */
    fun clampDragOffset(
        x: Float,
        y: Float,
        containerWidthPx: Float,
        containerHeightPx: Float,
        pipWidthPx: Float,
        pipHeightPx: Float,
        marginPx: Float = 12f,
    ): Pair<Float, Float> {
        val safeMargin = marginPx.coerceAtLeast(0f)
        val maxX = (containerWidthPx - pipWidthPx - safeMargin).coerceAtLeast(safeMargin)
        val maxY = (containerHeightPx - pipHeightPx - safeMargin).coerceAtLeast(safeMargin)
        val clampedX = if (x.isFinite()) x.coerceIn(safeMargin, maxX) else safeMargin
        val clampedY = if (y.isFinite()) y.coerceIn(safeMargin, maxY) else safeMargin
        return clampedX to clampedY
    }

    /**
     * Places a newly opened floating PiP card near the bottom edge above optional taskbar/system insets.
     */
    fun resolveInitialOffset(
        containerWidthPx: Float,
        containerHeightPx: Float,
        pipWidthPx: Float,
        pipHeightPx: Float,
        marginPx: Float = 12f,
        bottomReservePx: Float = 0f,
    ): Pair<Float, Float> {
        val targetX = containerWidthPx - pipWidthPx - marginPx
        val targetY = containerHeightPx - pipHeightPx - marginPx - bottomReservePx.coerceAtLeast(0f)
        return clampDragOffset(
            x = targetX,
            y = targetY,
            containerWidthPx = containerWidthPx,
            containerHeightPx = containerHeightPx,
            pipWidthPx = pipWidthPx,
            pipHeightPx = pipHeightPx,
            marginPx = marginPx,
        )
    }
}

/**
 * App-wide singleton controller keeping the active floating video PiP alive above every window
 * (Desktop, Community, Explorer, Wallet, Owner, GitFlash, CloudHub, Store, Notes, Chat, Settings)
 * and providing seamless handoff into Android System PiP when leaving via the Home button.
 */
@Singleton
class GlobalPipController @Inject constructor() {

    private val _state = MutableStateFlow(GlobalPipState())
    val state: StateFlow<GlobalPipState> = _state.asStateFlow()

    fun open(session: GlobalPipSession, muted: Boolean) {
        val safeSession = session.copy(
            startPositionMs = session.startPositionMs.coerceAtLeast(0L),
            aspectRatio = PipGeometryMath.sanitizeAspectRatio(session.aspectRatio),
            playbackSpeed = session.playbackSpeed.coerceIn(0.5f, 2.0f),
        )
        _state.update {
            it.copy(
                session = safeSession,
                muted = muted,
                isPlaying = true,
                lastPositionMs = safeSession.startPositionMs,
                systemPipCandidate = null,
            )
        }
    }

    fun close() {
        _state.update {
            it.copy(
                session = null,
                isPlaying = false,
                lastPositionMs = 0L,
            )
        }
    }

    fun setMuted(muted: Boolean) {
        _state.update { it.copy(muted = muted) }
    }

    fun updatePlayback(isPlaying: Boolean, positionMs: Long, aspectRatio: Float) {
        _state.update { current ->
            val active = current.session ?: return@update current
            current.copy(
                isPlaying = isPlaying,
                lastPositionMs = positionMs.coerceAtLeast(0L),
                session = active.copy(aspectRatio = PipGeometryMath.sanitizeAspectRatio(aspectRatio)),
            )
        }
    }

    fun registerSystemPipCandidate(session: GlobalPipSession?) {
        val safe = session?.copy(
            startPositionMs = session.startPositionMs.coerceAtLeast(0L),
            aspectRatio = PipGeometryMath.sanitizeAspectRatio(session.aspectRatio),
            playbackSpeed = session.playbackSpeed.coerceIn(0.5f, 2.0f),
        )
        _state.update { it.copy(systemPipCandidate = safe) }
    }

    fun resolveSessionForSystemPip(): GlobalPipSession? {
        val s = _state.value
        val active = s.session
        if (active != null) {
            return active.copy(startPositionMs = maxOf(active.startPositionMs, s.lastPositionMs))
        }
        return s.systemPipCandidate
    }

    fun hasActiveVideoForSystemPip(): Boolean = resolveSessionForSystemPip() != null

    /**
     * Called from `MainActivity.onUserLeaveHint()` (Home circle press) or explicit System PiP trigger:
     * ensures the floating video overlay hosts the exact active video session seamlessly.
     */
    fun promoteCandidateToPipIfNeeded(): GlobalPipSession? {
        val current = _state.value
        if (current.session != null) {
            return current.session.copy(startPositionMs = maxOf(current.session.startPositionMs, current.lastPositionMs))
        }
        val candidate = current.systemPipCandidate ?: return null
        _state.update {
            it.copy(
                session = candidate,
                isPlaying = true,
                lastPositionMs = candidate.startPositionMs,
                systemPipCandidate = null,
            )
        }
        return candidate
    }
}
