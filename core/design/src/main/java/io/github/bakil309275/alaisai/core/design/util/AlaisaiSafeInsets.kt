package io.github.bakil309275.alaisai.core.design.util

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection

/**
 * Host Activity system bar insets and DecorView bounds in physical screen pixels.
 *
 * Used by [alaisaiDialogSafePadding] so Dialog windows on Android 7-15 (including OEM ROMs
 * where `DialogProperties(decorFitsSystemWindows = true)` still draws behind the 3-button
 * navigation bar while reporting `0px` for `WindowInsets.navigationBars`) compute the exact
 * physical overlap and finish cleanly above the phone's navigation buttons without double padding.
 */
data class AlaisaiHostBarInsets(
    val statusBarTopPx: Int = 0,
    val navBarBottomPx: Int = 0,
    val navBarLeftPx: Int = 0,
    val navBarRightPx: Int = 0,
    val hostDecorLeftPx: Int = 0,
    val hostDecorTopPx: Int = 0,
    val hostDecorRightPx: Int = 0,
    val hostDecorBottomPx: Int = 0,
)

data class AlaisaiSafePaddingPx(
    val left: Int = 0,
    val top: Int = 0,
    val right: Int = 0,
    val bottom: Int = 0,
)

/**
 * Pure pixel-overlap math (unit-testable on JVM without Android runtime).
 */
object AlaisaiSafeInsetsMath {

    fun computeSafePaddingPx(
        dialogLeftPx: Int,
        dialogTopPx: Int,
        dialogRightPx: Int,
        dialogBottomPx: Int,
        dialogSysLeftPx: Int,
        dialogSysTopPx: Int,
        dialogSysRightPx: Int,
        dialogSysBottomPx: Int,
        imeBottomPx: Int,
        host: AlaisaiHostBarInsets,
        includeStatusBar: Boolean = true,
        includeNavigationBar: Boolean = true,
        includeIme: Boolean = true,
    ): AlaisaiSafePaddingPx {
        val dialogLaidOut = dialogRightPx > dialogLeftPx && dialogBottomPx > dialogTopPx
        val hostVerticalValid = host.hostDecorBottomPx > host.hostDecorTopPx
        val hostHorizontalValid = host.hostDecorRightPx > host.hostDecorLeftPx

        val overlapTop = if (includeStatusBar && dialogLaidOut && hostVerticalValid && host.statusBarTopPx > 0) {
            val safeTopY = host.hostDecorTopPx + host.statusBarTopPx
            (safeTopY - dialogTopPx).coerceIn(0, host.statusBarTopPx)
        } else {
            0
        }

        val overlapBottom = if (includeNavigationBar && dialogLaidOut && hostVerticalValid && host.navBarBottomPx > 0) {
            val safeBottomY = host.hostDecorBottomPx - host.navBarBottomPx
            (dialogBottomPx - safeBottomY).coerceIn(0, host.navBarBottomPx)
        } else {
            0
        }

        val overlapLeft = if (includeNavigationBar && dialogLaidOut && hostHorizontalValid && host.navBarLeftPx > 0) {
            val safeLeftX = host.hostDecorLeftPx + host.navBarLeftPx
            (safeLeftX - dialogLeftPx).coerceIn(0, host.navBarLeftPx)
        } else {
            0
        }

        val overlapRight = if (includeNavigationBar && dialogLaidOut && hostHorizontalValid && host.navBarRightPx > 0) {
            val safeRightX = host.hostDecorRightPx - host.navBarRightPx
            (dialogRightPx - safeRightX).coerceIn(0, host.navBarRightPx)
        } else {
            0
        }

        val safeTop = if (includeStatusBar) maxOf(dialogSysTopPx.coerceAtLeast(0), overlapTop) else 0
        val safeNavBottom = if (includeNavigationBar) maxOf(dialogSysBottomPx.coerceAtLeast(0), overlapBottom) else 0
        val safeImeBottom = if (includeIme) imeBottomPx.coerceAtLeast(0) else 0
        val safeBottom = maxOf(safeNavBottom, safeImeBottom)
        val safeLeft = if (includeNavigationBar) maxOf(dialogSysLeftPx.coerceAtLeast(0), overlapLeft) else 0
        val safeRight = if (includeNavigationBar) maxOf(dialogSysRightPx.coerceAtLeast(0), overlapRight) else 0

        return AlaisaiSafePaddingPx(
            left = safeLeft,
            top = safeTop,
            right = safeRight,
            bottom = safeBottom,
        )
    }
}

val LocalAlaisaiHostBarInsets = compositionLocalOf { AlaisaiHostBarInsets() }

/**
 * Captures the host Activity's true edge-to-edge system bar insets and DecorView bounds once,
 * and exposes them to all descendant Compose windows (including `Dialog` and `ModalBottomSheet`).
 */
@Composable
fun ProvideAlaisaiHostBarInsets(
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val view = LocalView.current
    var hostLeft by remember { mutableIntStateOf(0) }
    var hostTop by remember { mutableIntStateOf(0) }
    var hostRight by remember { mutableIntStateOf(0) }
    var hostBottom by remember { mutableIntStateOf(0) }

    val statusInsets = WindowInsets.statusBars.union(WindowInsets.displayCutout)
    val navInsets = WindowInsets.navigationBars.union(WindowInsets.displayCutout)

    val hostInsets = AlaisaiHostBarInsets(
        statusBarTopPx = statusInsets.getTop(density),
        navBarBottomPx = navInsets.getBottom(density),
        navBarLeftPx = navInsets.getLeft(density, LayoutDirection.Ltr),
        navBarRightPx = navInsets.getRight(density, LayoutDirection.Ltr),
        hostDecorLeftPx = hostLeft,
        hostDecorTopPx = hostTop,
        hostDecorRightPx = hostRight,
        hostDecorBottomPx = hostBottom,
    )

    CompositionLocalProvider(LocalAlaisaiHostBarInsets provides hostInsets) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned {
                    val root = view.rootView ?: view
                    val loc = IntArray(2)
                    root.getLocationOnScreen(loc)
                    val l = loc[0]
                    val t = loc[1]
                    val r = l + root.width
                    val b = t + root.height
                    if (l != hostLeft || t != hostTop || r != hostRight || b != hostBottom) {
                        hostLeft = l
                        hostTop = t
                        hostRight = r
                        hostBottom = b
                    }
                },
            content = content,
        )
    }
}

/**
 * Reliable safe-area padding for Compose `Dialog`, `ModalBottomSheet`, and full-screen overlays.
 * Combines the Dialog's own `WindowInsets` with the exact physical overlap against the host
 * Activity's system bars so buttons and scrollable content always finish cleanly above the
 * phone's 3-button or gesture navigation bar without double padding.
 */
fun Modifier.alaisaiDialogSafePadding(
    includeStatusBar: Boolean = true,
    includeNavigationBar: Boolean = true,
    includeIme: Boolean = true,
): Modifier = composed {
    val density = LocalDensity.current
    val host = LocalAlaisaiHostBarInsets.current
    val view = LocalView.current

    var dialogLeftPx by remember { mutableIntStateOf(0) }
    var dialogTopPx by remember { mutableIntStateOf(0) }
    var dialogRightPx by remember { mutableIntStateOf(0) }
    var dialogBottomPx by remember { mutableIntStateOf(0) }
    var measured by remember { mutableStateOf(false) }

    val statusInsets = WindowInsets.statusBars.union(WindowInsets.displayCutout)
    val navInsets = WindowInsets.navigationBars.union(WindowInsets.displayCutout)

    val safe = AlaisaiSafeInsetsMath.computeSafePaddingPx(
        dialogLeftPx = if (measured) dialogLeftPx else 0,
        dialogTopPx = if (measured) dialogTopPx else 0,
        dialogRightPx = if (measured) dialogRightPx else 0,
        dialogBottomPx = if (measured) dialogBottomPx else 0,
        dialogSysLeftPx = navInsets.getLeft(density, LayoutDirection.Ltr),
        dialogSysTopPx = statusInsets.getTop(density),
        dialogSysRightPx = navInsets.getRight(density, LayoutDirection.Ltr),
        dialogSysBottomPx = navInsets.getBottom(density),
        imeBottomPx = WindowInsets.ime.getBottom(density),
        host = host,
        includeStatusBar = includeStatusBar,
        includeNavigationBar = includeNavigationBar,
        includeIme = includeIme,
    )

    this
        .onGloballyPositioned {
            val loc = IntArray(2)
            view.getLocationOnScreen(loc)
            val l = loc[0]
            val t = loc[1]
            val r = l + view.width
            val b = t + view.height
            if (!measured || l != dialogLeftPx || t != dialogTopPx || r != dialogRightPx || b != dialogBottomPx) {
                dialogLeftPx = l
                dialogTopPx = t
                dialogRightPx = r
                dialogBottomPx = b
                measured = true
            }
        }
        .absolutePadding(
            left = with(density) { safe.left.toDp() },
            top = with(density) { safe.top.toDp() },
            right = with(density) { safe.right.toDp() },
            bottom = with(density) { safe.bottom.toDp() },
        )
}
