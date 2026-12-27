package io.github.bakil309275.alaisai.core.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM unit tests for [PipGeometryMath] and [GlobalPipController] (CI Suite #28):
 * verifies safe Android System PiP aspect-ratio bounds, 2D free drag clamping,
 * adaptive floating card sizing, and Home-button candidate promotion.
 */
class GlobalPipGeometryAndControllerTest {

    @Test
    fun clampAspectRatioForSystemPip_enforcesAndroidLegalRange() {
        val (wideNum, wideDen) = PipGeometryMath.clampAspectRatioForSystemPip(10f)
        assertTrue(wideNum.toFloat() / wideDen <= PipGeometryMath.MAX_SYSTEM_PIP_RATIO + 0.001f)

        val (tallNum, tallDen) = PipGeometryMath.clampAspectRatioForSystemPip(0.1f)
        assertTrue(tallNum.toFloat() / tallDen >= PipGeometryMath.MIN_SYSTEM_PIP_RATIO - 0.001f)

        val (nanNum, nanDen) = PipGeometryMath.clampAspectRatioForSystemPip(Float.NaN)
        assertEquals(563, nanNum)
        assertEquals(1000, nanDen)

        val (zeroNum, zeroDen) = PipGeometryMath.clampAspectRatioForSystemPip(0f)
        assertEquals(563, zeroNum)
        assertEquals(1000, zeroDen)
    }

    @Test
    fun clampDragOffset_allowsFull2DMovementAndHandlesTinyContainers() {
        val (x1, y1) = PipGeometryMath.clampDragOffset(
            x = -50f,
            y = 9999f,
            containerWidthPx = 1080f,
            containerHeightPx = 2200f,
            pipWidthPx = 400f,
            pipHeightPx = 600f,
            marginPx = 12f,
        )
        assertEquals(12f, x1, 0.01f)
        assertEquals(2200f - 600f - 12f, y1, 0.01f)

        val (xMid, yMid) = PipGeometryMath.clampDragOffset(
            x = 240f,
            y = 510f,
            containerWidthPx = 1080f,
            containerHeightPx = 2200f,
            pipWidthPx = 400f,
            pipHeightPx = 600f,
            marginPx = 12f,
        )
        assertEquals(240f, xMid, 0.01f)
        assertEquals(510f, yMid, 0.01f)

        // Must never throw IllegalArgumentException when container is smaller than card
        val (xTiny, yTiny) = PipGeometryMath.clampDragOffset(
            x = 50f,
            y = 50f,
            containerWidthPx = 100f,
            containerHeightPx = 100f,
            pipWidthPx = 300f,
            pipHeightPx = 400f,
            marginPx = 12f,
        )
        assertEquals(12f, xTiny, 0.01f)
        assertEquals(12f, yTiny, 0.01f)
    }

    @Test
    fun computePipCardSizeDp_adaptsLandscapeAndPortraitSafely() {
        val (landW, landH) = PipGeometryMath.computePipCardSizeDp(16f / 9f)
        assertEquals(216f, landW, 0.01f)
        assertTrue(landH in 120f..260f)

        val (portW, portH) = PipGeometryMath.computePipCardSizeDp(9f / 16f)
        assertEquals(148f, portW, 0.01f)
        assertTrue(portH in 120f..260f)
    }

    @Test
    fun controller_openUpdateClose_andPromoteFullscreenCandidateOnHomePress() {
        val controller = GlobalPipController()
        assertFalse(controller.hasActiveVideoForSystemPip())
        assertNull(controller.promoteCandidateToPipIfNeeded())

        val candidate = GlobalPipSession(
            postId = 42,
            title = "اختبار فيديو",
            videoUri = "https://cdn.example.com/v.mp4",
            startPositionMs = 5_000L,
            aspectRatio = 16f / 9f,
        )
        controller.registerSystemPipCandidate(candidate)
        assertTrue(controller.hasActiveVideoForSystemPip())

        // Home press promotes candidate to active global PiP session seamlessly
        val promoted = controller.promoteCandidateToPipIfNeeded()
        assertNotNull(promoted)
        assertEquals(42, promoted!!.postId)
        assertEquals(42, controller.state.value.session?.postId)
        assertNull(controller.state.value.systemPipCandidate)

        controller.updatePlayback(isPlaying = true, positionMs = 12_500L, aspectRatio = 9f / 16f)
        assertEquals(12_500L, controller.resolveSessionForSystemPip()?.startPositionMs)
        assertEquals(9f / 16f, controller.state.value.session?.aspectRatio ?: 0f, 0.01f)

        controller.setMuted(true)
        assertTrue(controller.state.value.muted)

        controller.close()
        assertNull(controller.state.value.session)
        assertFalse(controller.hasActiveVideoForSystemPip())
    }
}
