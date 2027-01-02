package io.github.bakil309275.alaisai.core.design

import io.github.bakil309275.alaisai.core.design.util.AlaisaiHostBarInsets
import io.github.bakil309275.alaisai.core.design.util.AlaisaiSafeInsetsMath
import org.junit.Assert.assertEquals
import org.junit.Test

class AlaisaiSafeInsetsTest {

    @Test
    fun dialogOverlappingThreeButtonNavBar_getsExactHostFallbackWhenDialogReportsZero() {
        val host = AlaisaiHostBarInsets(
            statusBarTopPx = 96,
            navBarBottomPx = 144,
            hostDecorLeftPx = 0,
            hostDecorTopPx = 0,
            hostDecorRightPx = 1080,
            hostDecorBottomPx = 2400,
        )
        // Mirrors Huawei/EMUI/Android 10-15 bug: dialog starts under status bar and draws
        // behind the 3-button bar while reporting 0px for WindowInsets.navigationBars.
        val pad = AlaisaiSafeInsetsMath.computeSafePaddingPx(
            dialogLeftPx = 0,
            dialogTopPx = 96,
            dialogRightPx = 1080,
            dialogBottomPx = 2400,
            dialogSysLeftPx = 0,
            dialogSysTopPx = 0,
            dialogSysRightPx = 0,
            dialogSysBottomPx = 0,
            imeBottomPx = 0,
            host = host,
        )
        assertEquals(0, pad.top)
        assertEquals(144, pad.bottom)
        assertEquals(0, pad.left)
        assertEquals(0, pad.right)
    }

    @Test
    fun dialogWithAccurateSystemInsets_doesNotDoublePad() {
        val host = AlaisaiHostBarInsets(
            statusBarTopPx = 96,
            navBarBottomPx = 144,
            hostDecorLeftPx = 0,
            hostDecorTopPx = 0,
            hostDecorRightPx = 1080,
            hostDecorBottomPx = 2400,
        )
        val pad = AlaisaiSafeInsetsMath.computeSafePaddingPx(
            dialogLeftPx = 0,
            dialogTopPx = 0,
            dialogRightPx = 1080,
            dialogBottomPx = 2400,
            dialogSysLeftPx = 0,
            dialogSysTopPx = 96,
            dialogSysRightPx = 0,
            dialogSysBottomPx = 144,
            imeBottomPx = 0,
            host = host,
        )
        assertEquals(96, pad.top)
        assertEquals(144, pad.bottom)
    }

    @Test
    fun dialogAlreadyEndingAboveNavBar_receivesZeroExtraBottomPadding() {
        val host = AlaisaiHostBarInsets(
            statusBarTopPx = 96,
            navBarBottomPx = 144,
            hostDecorLeftPx = 0,
            hostDecorTopPx = 0,
            hostDecorRightPx = 1080,
            hostDecorBottomPx = 2400,
        )
        val pad = AlaisaiSafeInsetsMath.computeSafePaddingPx(
            dialogLeftPx = 0,
            dialogTopPx = 96,
            dialogRightPx = 1080,
            dialogBottomPx = 2256,
            dialogSysLeftPx = 0,
            dialogSysTopPx = 0,
            dialogSysRightPx = 0,
            dialogSysBottomPx = 0,
            imeBottomPx = 0,
            host = host,
        )
        assertEquals(0, pad.top)
        assertEquals(0, pad.bottom)
    }

    @Test
    fun openSoftKeyboardAndLandscapeNavBar_useMaxWithoutDoubleCounting() {
        val host = AlaisaiHostBarInsets(
            statusBarTopPx = 72,
            navBarBottomPx = 0,
            navBarRightPx = 144,
            hostDecorLeftPx = 0,
            hostDecorTopPx = 0,
            hostDecorRightPx = 2400,
            hostDecorBottomPx = 1080,
        )
        val pad = AlaisaiSafeInsetsMath.computeSafePaddingPx(
            dialogLeftPx = 0,
            dialogTopPx = 0,
            dialogRightPx = 2400,
            dialogBottomPx = 1080,
            dialogSysLeftPx = 0,
            dialogSysTopPx = 72,
            dialogSysRightPx = 0,
            dialogSysBottomPx = 144,
            imeBottomPx = 720,
            host = host,
            includeStatusBar = true,
            includeNavigationBar = true,
            includeIme = true,
        )
        assertEquals(72, pad.top)
        assertEquals(144, pad.right)
        assertEquals(720, pad.bottom)
    }
}
