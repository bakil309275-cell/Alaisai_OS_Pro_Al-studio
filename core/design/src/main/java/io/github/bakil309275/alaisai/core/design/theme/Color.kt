package io.github.bakil309275.alaisai.core.design.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// -----------------------------------------------------------------------------
// Exact Alaisai OS Pro v2.33.2 tokens from `assets/css/app.css` (:root dark)
// -----------------------------------------------------------------------------
val AlaisaiDarkBgStart = Color(0xFF1A1A2E)   // --bg-main stop 1
val AlaisaiDarkBgMid = Color(0xFF16213E)     // --bg-main stop 2
val AlaisaiDarkBgEnd = Color(0xFF0F3460)     // --bg-main stop 3

val AlaisaiDarkBackground = AlaisaiDarkBgStart
val AlaisaiDarkSurface = Color(0xFF1E1E26)          // --panel
val AlaisaiDarkSurfaceVariant = Color(0xFF2A2A32)   // --panel-2
val AlaisaiDarkSurfaceHigh = Color(0xFF2A2A32)      // --panel-2
val AlaisaiDarkField = Color(0xFF14141C)            // --field
val AlaisaiDarkFieldText = Color(0xFFF4F4F8)        // --field-text
val AlaisaiDarkPrimary = Color(0xFF4CC9F0)          // --accent
val AlaisaiDarkOnPrimary = Color(0xFF04202A)        // --accent-ink
val AlaisaiDarkSecondary = Color(0xFF4CC9F0)        // accent-aligned secondary
val AlaisaiDarkOnBackground = Color(0xFFFFFFFF)     // --text
val AlaisaiDarkOnSurfaceVariant = Color(0xC2FFFFFF) // --muted: rgba(255,255,255,.76)
val AlaisaiDarkOutline = Color(0x24FFFFFF)          // --border: rgba(255,255,255,.14)
val AlaisaiDarkGlass = Color(0x1AFFFFFF)            // --glass: rgba(255,255,255,.10)
val AlaisaiDarkGlassHeavy = Color(0x33FFFFFF)       // --glass-heavy: rgba(255,255,255,.20)
val AlaisaiDarkStatusBarBg = Color(0x59000000)      // #status-bar: rgba(0,0,0,.35)
val AlaisaiDarkSuccess = Color(0xFF4ADE80)          // --success
val AlaisaiDarkOnSuccess = Color(0xFF04200F)        // .btn-success ink
val AlaisaiDarkDanger = Color(0xFFFF5C9A)           // --danger
val AlaisaiDarkWarn = Color(0xFFFBBF24)             // --warn
val AlaisaiDarkOfflineDot = Color(0xFFFF7EB6)       // #sync-indicator.offline
val AlaisaiDarkShadow = Color(0x59000000)           // rgba(0,0,0,.35)

// -----------------------------------------------------------------------------
// Exact Alaisai OS Pro v2.33.2 tokens from `assets/css/app.css` (light theme)
// -----------------------------------------------------------------------------
val AlaisaiLightBgStart = Color(0xFFE6F0FF)  // --bg-main stop 1
val AlaisaiLightBgMid = Color(0xFFF3EAFF)    // --bg-main stop 2
val AlaisaiLightBgEnd = Color(0xFFE3F6FF)    // --bg-main stop 3

val AlaisaiLightBackground = AlaisaiLightBgStart
val AlaisaiLightSurface = Color(0xFFFFFFFF)         // --panel
val AlaisaiLightSurfaceVariant = Color(0xFFF1F3F8)  // --panel-2
val AlaisaiLightField = Color(0xFFFFFFFF)           // --field
val AlaisaiLightFieldText = Color(0xFF1B1F2A)       // --field-text
val AlaisaiLightPrimary = Color(0xFF0A6F9C)         // --accent
val AlaisaiLightOnPrimary = Color(0xFFFFFFFF)       // --accent-ink
val AlaisaiLightSecondary = Color(0xFF0A6F9C)       // accent-aligned secondary
val AlaisaiLightOnBackground = Color(0xFF1B1F2A)    // --text
val AlaisaiLightOnSurfaceVariant = Color(0xBD1B1F2A)// --muted: rgba(27,31,42,.74)
val AlaisaiLightOutline = Color(0x24000000)         // --border: rgba(0,0,0,.14)
val AlaisaiLightGlass = Color(0xB3FFFFFF)           // --glass: rgba(255,255,255,.70)
val AlaisaiLightGlassHeavy = Color(0xF2FFFFFF)      // --glass-heavy: rgba(255,255,255,.95)
val AlaisaiLightStatusBarBg = Color(0x99FFFFFF)     // #status-bar: rgba(255,255,255,.60)
val AlaisaiLightSuccess = Color(0xFF166534)         // --success
val AlaisaiLightOnSuccess = Color(0xFFFFFFFF)       // .btn-success ink
val AlaisaiLightDanger = Color(0xFFB3134F)          // --danger
val AlaisaiLightWarn = Color(0xFF92400E)            // --warn
val AlaisaiLightOfflineDot = Color(0xFFB0185C)      // html[data-theme=light] #sync-indicator.offline
val AlaisaiLightShadow = Color(0x26141E3C)          // rgba(20,30,60,.15)

// -----------------------------------------------------------------------------
// Shared chrome, splash, overlay & semantic tokens from `index.html` + `app.css`
// -----------------------------------------------------------------------------
val AlaisaiSplashBackground = Color(0xFF0B1124)     // #splash background
val AlaisaiWindowToolbarBg = Color(0xFF111118)      // .window-toolbar & .toast
val AlaisaiWindowToolbarInk = Color(0xFFFFFFFF)
val AlaisaiDangerBtn = Color(0xFFB3134F)            // --danger-btn & .close-btn
val AlaisaiNewsBadgeRed = Color(0xFFB3261E)         // #news-btn .news-n
val AlaisaiStageScrim = Color(0xBF000000)           // #stage-overlay: rgba(0,0,0,.75)
val AlaisaiDialogScrim = Color(0x99000000)          // .dialog-overlay: rgba(0,0,0,.60)
val AlaisaiTileShadow = Color(0x33000000)           // .icon-box shadow: rgba(0,0,0,.20)

val FeedCanvasBlack = Color(0xFF05070E)
val FeedOverlayText = Color(0xFFFFFFFF)
val FeedOverlayMuted = Color(0xFFD5E1F2)

// Existing exported semantic names retained for full cross-module compatibility
val StatusDanger = AlaisaiDarkDanger
val StatusWarning = AlaisaiDarkWarn
val StatusSuccess = AlaisaiDarkSuccess
val BadgeOfficial = AlaisaiDarkPrimary

/**
 * Exact glassmorphism, gradient, and chrome palette matching CSS custom properties
 * in `/reference/Alaisai_OS_Pro_v2.33.2/assets/css/app.css`.
 */
@Immutable
data class AlaisaiGlassPalette(
    val isDark: Boolean,
    val bgStart: Color,
    val bgMid: Color,
    val bgEnd: Color,
    val glass: Color,
    val glassHeavy: Color,
    val border: Color,
    val panel: Color,
    val panel2: Color,
    val field: Color,
    val fieldText: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val accentInk: Color,
    val success: Color,
    val onSuccess: Color,
    val danger: Color,
    val dangerBtn: Color,
    val warn: Color,
    val statusBarBg: Color,
    val onlineDot: Color,
    val offlineDot: Color,
    val offlineGlow: Boolean,
    val shadowColor: Color,
    val shadowElevation: Dp,
    val toolbarBg: Color = AlaisaiWindowToolbarBg,
    val toolbarInk: Color = AlaisaiWindowToolbarInk,
    val stageScrim: Color = AlaisaiStageScrim,
    val dialogScrim: Color = AlaisaiDialogScrim,
    val newsBadgeRed: Color = AlaisaiNewsBadgeRed,
) {
    /** Approximates CSS `linear-gradient(135deg, start, mid, end)` across full canvas bounds. */
    fun backgroundGradientStops(): List<Color> = listOf(bgStart, bgMid, bgEnd)

    fun linearBackgroundBrush(): Brush = Brush.linearGradient(colors = backgroundGradientStops())
}

val AlaisaiDarkGlassPalette = AlaisaiGlassPalette(
    isDark = true,
    bgStart = AlaisaiDarkBgStart,
    bgMid = AlaisaiDarkBgMid,
    bgEnd = AlaisaiDarkBgEnd,
    glass = AlaisaiDarkGlass,
    glassHeavy = AlaisaiDarkGlassHeavy,
    border = AlaisaiDarkOutline,
    panel = AlaisaiDarkSurface,
    panel2 = AlaisaiDarkSurfaceVariant,
    field = AlaisaiDarkField,
    fieldText = AlaisaiDarkFieldText,
    text = AlaisaiDarkOnBackground,
    muted = AlaisaiDarkOnSurfaceVariant,
    accent = AlaisaiDarkPrimary,
    accentInk = AlaisaiDarkOnPrimary,
    success = AlaisaiDarkSuccess,
    onSuccess = AlaisaiDarkOnSuccess,
    danger = AlaisaiDarkDanger,
    dangerBtn = AlaisaiDangerBtn,
    warn = AlaisaiDarkWarn,
    statusBarBg = AlaisaiDarkStatusBarBg,
    onlineDot = AlaisaiDarkSuccess,
    offlineDot = AlaisaiDarkOfflineDot,
    offlineGlow = true,
    shadowColor = AlaisaiDarkShadow,
    shadowElevation = 10.dp,
)

val AlaisaiLightGlassPalette = AlaisaiGlassPalette(
    isDark = false,
    bgStart = AlaisaiLightBgStart,
    bgMid = AlaisaiLightBgMid,
    bgEnd = AlaisaiLightBgEnd,
    glass = AlaisaiLightGlass,
    glassHeavy = AlaisaiLightGlassHeavy,
    border = AlaisaiLightOutline,
    panel = AlaisaiLightSurface,
    panel2 = AlaisaiLightSurfaceVariant,
    field = AlaisaiLightField,
    fieldText = AlaisaiLightFieldText,
    text = AlaisaiLightOnBackground,
    muted = AlaisaiLightOnSurfaceVariant,
    accent = AlaisaiLightPrimary,
    accentInk = AlaisaiLightOnPrimary,
    success = AlaisaiLightSuccess,
    onSuccess = AlaisaiLightOnSuccess,
    danger = AlaisaiLightDanger,
    dangerBtn = AlaisaiDangerBtn,
    warn = AlaisaiLightWarn,
    statusBarBg = AlaisaiLightStatusBarBg,
    onlineDot = AlaisaiLightSuccess,
    offlineDot = AlaisaiLightOfflineDot,
    offlineGlow = false,
    shadowColor = AlaisaiLightShadow,
    shadowElevation = 6.dp,
)

val LocalAlaisaiGlass = staticCompositionLocalOf { AlaisaiDarkGlassPalette }
