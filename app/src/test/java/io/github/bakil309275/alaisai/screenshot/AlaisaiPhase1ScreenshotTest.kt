package io.github.bakil309275.alaisai.screenshot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.bakil309275.alaisai.core.database.entity.DesktopShortcutEntity
import io.github.bakil309275.alaisai.core.design.component.AlaisaiBackdrop
import io.github.bakil309275.alaisai.core.design.component.AlaisaiStageWindowFrame
import io.github.bakil309275.alaisai.core.design.component.AlaisaiToastBanner
import io.github.bakil309275.alaisai.core.design.component.AlaisaiToastKind
import io.github.bakil309275.alaisai.core.design.component.AlaisaiWindowToolbar
import io.github.bakil309275.alaisai.core.design.theme.AlaisaiTheme
import io.github.bakil309275.alaisai.core.design.theme.LocalAlaisaiGlass
import io.github.bakil309275.alaisai.core.design.theme.ThemeMode
import io.github.bakil309275.alaisai.core.design.util.LocalAlaisaiLanguage
import io.github.bakil309275.alaisai.core.network.model.CatalogAddonDto
import io.github.bakil309275.alaisai.feature.feed.ui.VerticalPostAction
import io.github.bakil309275.alaisai.feature.feed.ui.VideoTimelineBar
import io.github.bakil309275.alaisai.ui.AlaisaiSplashOverlay
import io.github.bakil309275.alaisai.ui.CommunityPlatformHeader
import io.github.bakil309275.alaisai.ui.DesktopHomeContent
import io.github.bakil309275.alaisai.ui.DesktopStatusBar
import io.github.bakil309275.alaisai.ui.ExitConfirmDialogContent
import io.github.bakil309275.alaisai.ui.LegalInfoContent
import io.github.bakil309275.alaisai.ui.LegalTab
import io.github.bakil309275.alaisai.ui.formatAlaisaiClock
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Calendar
import java.util.TimeZone

/**
 * Real native Jetpack Compose screenshot suite using Roborazzi + Robolectric NATIVE graphics mode.
 *
 * Output dimensions match the authoritative screenshots in
 * `/reference/Alaisai_OS_Pro_v2.33.2/assets/screenshots/`:
 * - Mobile (`w360dp-h640dp-xhdpi`) -> `720x1280px` (matches `narrow-*.png`)
 * - Wide (`w1280dp-h720dp-mdpi`)    -> `1280x720px` (matches `wide-*.png`)
 *
 * All data and timestamps are deterministic (zero network calls, zero private user data).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ar-rSA-ldrtl-w360dp-h640dp-xhdpi")
class AlaisaiPhase1ScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val outputDir = "build/outputs/roborazzi"

    private val deterministicClockText: String by lazy {
        val riyadh = TimeZone.getTimeZone("Asia/Riyadh")
        val ts = Calendar.getInstance(riyadh).apply {
            set(2026, Calendar.DECEMBER, 22, 0, 29, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        formatAlaisaiClock(epochMillis = ts, timeZone = riyadh)
    }

    private val sampleShortcuts = listOf(
        DesktopShortcutEntity(id = "agri", name = "الخدمات الزراعية", icon = "🌱", kind = "native", target = "", version = "2.33.2", description = "إدارة المزارع", sha256 = "", sortOrder = 0, installedAt = 0L),
        DesktopShortcutEntity(id = "vault", name = "الخزنة الرقمية", icon = "🔐", kind = "native", target = "", version = "2.33.2", description = "حفظ آمن", sha256 = "", sortOrder = 1, installedAt = 0L),
        DesktopShortcutEntity(id = "travel", name = "السفر والرحلات", icon = "✈️", kind = "native", target = "", version = "2.33.2", description = "حجوزات ورحلات", sha256 = "", sortOrder = 2, installedAt = 0L),
        DesktopShortcutEntity(id = "med", name = "الطب والأدوية", icon = "🩺", kind = "native", target = "", version = "2.33.2", description = "العيادات والأدوية", sha256 = "", sortOrder = 3, installedAt = 0L),
        DesktopShortcutEntity(id = "real", name = "العقارات", icon = "🏠", kind = "native", target = "", version = "2.33.2", description = "إدارة العقار", sha256 = "", sortOrder = 4, installedAt = 0L),
        DesktopShortcutEntity(id = "browser", name = "المتصفح السريع - بوابة المحترفين", icon = "🌐", kind = "native", target = "", version = "2.33.2", description = "تصفح", sha256 = "", sortOrder = 5, installedAt = 0L),
        DesktopShortcutEntity(id = "goods", name = "المنقولات والسلع الثمينة", icon = "💎", kind = "native", target = "", version = "2.33.2", description = "سوق", sha256 = "", sortOrder = 6, installedAt = 0L),
        DesktopShortcutEntity(id = "law", name = "مكتب المحامي", icon = "⚖️", kind = "native", target = "", version = "2.33.2", description = "استشارات", sha256 = "", sortOrder = 7, installedAt = 0L),
    )

    private val sampleCatalog = listOf(
        CatalogAddonDto(id = "med", name = "الطب والأدوية", icon = "🩺", description = "إدارة العيادة والوصفات الطبية", version = "2.33.2"),
        CatalogAddonDto(id = "biz", name = "إدارة الأعمال", icon = "💼", description = "متابعة الفواتير والمبيعات اليومية", version = "2.33.2"),
        CatalogAddonDto(id = "real", name = "العقارات", icon = "🏠", description = "عقود الإيجار والتحصيل", version = "2.33.2"),
    )

    private fun capture(name: String, content: @Composable () -> Unit) {
        composeRule.setContent(content)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = "$outputDir/$name.png")
    }

    @Test
    fun s01_splashDarkMobile() = capture("01_splash_dark_mobile") {
        AlaisaiTheme(themeMode = ThemeMode.DARK, dynamicColor = false, layoutDirection = LayoutDirection.Rtl) {
            AlaisaiSplashOverlay(onFinished = {}, staticFrameForTest = true)
        }
    }

    @Test
    fun s02_desktopDarkMobile_matchingReference7Icons() = capture("02_desktop_dark_mobile") {
        AlaisaiTheme(themeMode = ThemeMode.DARK, dynamicColor = false, layoutDirection = LayoutDirection.Rtl) {
            AlaisaiBackdrop {
                Column(Modifier.fillMaxSize()) {
                    DesktopStatusBar(
                        online = true,
                        clockText = deterministicClockText,
                        currentWindow = null,
                        newsCount = 1,
                        showClaudeButton = false,
                    )
                    DesktopHomeContent(
                        shortcuts = sampleShortcuts,
                        catalogSuggestions = emptyList(),
                        searchQuery = "",
                        onSearchChange = {},
                        onOpenShortcut = {},
                        onQuickInstall = {},
                        onOpenStore = {},
                    )
                }
            }
        }
    }

    @Test
    fun s03_desktopDarkMobile_v2332WithClaude() = capture("03_desktop_dark_mobile_v2332") {
        AlaisaiTheme(themeMode = ThemeMode.DARK, dynamicColor = false, layoutDirection = LayoutDirection.Rtl) {
            AlaisaiBackdrop {
                Column(Modifier.fillMaxSize()) {
                    DesktopStatusBar(
                        online = true,
                        clockText = deterministicClockText,
                        currentWindow = null,
                        newsCount = 1,
                        showClaudeButton = true,
                    )
                    DesktopHomeContent(
                        shortcuts = sampleShortcuts,
                        catalogSuggestions = emptyList(),
                        searchQuery = "",
                        onSearchChange = {},
                        onOpenShortcut = {},
                        onQuickInstall = {},
                        onOpenStore = {},
                    )
                }
            }
        }
    }

    @Test
    @Config(sdk = [35], qualifiers = "ar-rSA-ldrtl-w1280dp-h720dp-mdpi")
    fun s04_desktopDarkWide() = capture("04_desktop_dark_wide") {
        AlaisaiTheme(themeMode = ThemeMode.DARK, dynamicColor = false, layoutDirection = LayoutDirection.Rtl) {
            AlaisaiBackdrop {
                Column(Modifier.fillMaxSize()) {
                    DesktopStatusBar(
                        online = true,
                        clockText = deterministicClockText,
                        currentWindow = null,
                        newsCount = 1,
                        showClaudeButton = false,
                    )
                    DesktopHomeContent(
                        shortcuts = sampleShortcuts,
                        catalogSuggestions = emptyList(),
                        searchQuery = "",
                        onSearchChange = {},
                        onOpenShortcut = {},
                        onQuickInstall = {},
                        onOpenStore = {},
                    )
                }
            }
        }
    }

    @Test
    fun s05_desktopLightMobile() = capture("05_desktop_light_mobile") {
        AlaisaiTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, layoutDirection = LayoutDirection.Rtl) {
            AlaisaiBackdrop {
                Column(Modifier.fillMaxSize()) {
                    DesktopStatusBar(
                        online = true,
                        clockText = deterministicClockText,
                        currentWindow = null,
                        newsCount = 1,
                        showClaudeButton = true,
                    )
                    DesktopHomeContent(
                        shortcuts = sampleShortcuts,
                        catalogSuggestions = emptyList(),
                        searchQuery = "",
                        onSearchChange = {},
                        onOpenShortcut = {},
                        onQuickInstall = {},
                        onOpenStore = {},
                    )
                }
            }
        }
    }

    @Test
    @Config(sdk = [35], qualifiers = "ar-rSA-ldrtl-w1280dp-h720dp-mdpi")
    fun s06_desktopLightWide() = capture("06_desktop_light_wide") {
        AlaisaiTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, layoutDirection = LayoutDirection.Rtl) {
            AlaisaiBackdrop {
                Column(Modifier.fillMaxSize()) {
                    DesktopStatusBar(
                        online = true,
                        clockText = deterministicClockText,
                        currentWindow = null,
                        newsCount = 1,
                        showClaudeButton = true,
                    )
                    DesktopHomeContent(
                        shortcuts = sampleShortcuts,
                        catalogSuggestions = emptyList(),
                        searchQuery = "",
                        onSearchChange = {},
                        onOpenShortcut = {},
                        onQuickInstall = {},
                        onOpenStore = {},
                    )
                }
            }
        }
    }

    @Test
    fun s07_statusBarDarkMobile() = capture("07_status_bar_dark_mobile") {
        AlaisaiTheme(themeMode = ThemeMode.DARK, dynamicColor = false, layoutDirection = LayoutDirection.Rtl) {
            AlaisaiBackdrop {
                Box(Modifier.fillMaxWidth()) {
                    DesktopStatusBar(
                        online = true,
                        clockText = deterministicClockText,
                        currentWindow = null,
                        newsCount = 1,
                        showClaudeButton = true,
                    )
                }
            }
        }
    }

    @Test
    @Config(sdk = [35], qualifiers = "ar-rSA-ldrtl-w1280dp-h720dp-mdpi")
    fun s08_statusBarDarkWide() = capture("08_status_bar_dark_wide") {
        AlaisaiTheme(themeMode = ThemeMode.DARK, dynamicColor = false, layoutDirection = LayoutDirection.Rtl) {
            AlaisaiBackdrop {
                Box(Modifier.fillMaxWidth()) {
                    DesktopStatusBar(
                        online = true,
                        clockText = deterministicClockText,
                        currentWindow = null,
                        newsCount = 1,
                        showClaudeButton = false,
                    )
                }
            }
        }
    }

    @Test
    fun s09_statusBarLightOfflineMobile() = capture("09_status_bar_light_offline_mobile") {
        AlaisaiTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, layoutDirection = LayoutDirection.Rtl) {
            AlaisaiBackdrop {
                Box(Modifier.fillMaxWidth()) {
                    DesktopStatusBar(
                        online = false,
                        clockText = deterministicClockText,
                        currentWindow = null,
                        newsCount = 2,
                        showClaudeButton = true,
                    )
                }
            }
        }
    }

    @Test
    fun s10_searchActiveDarkMobile() = capture("10_search_active_dark_mobile") {
        AlaisaiTheme(themeMode = ThemeMode.DARK, dynamicColor = false, layoutDirection = LayoutDirection.Rtl) {
            AlaisaiBackdrop {
                Column(Modifier.fillMaxSize()) {
                    DesktopStatusBar(
                        online = true,
                        clockText = deterministicClockText,
                        currentWindow = null,
                        newsCount = 1,
                        showClaudeButton = true,
                    )
                    DesktopHomeContent(
                        shortcuts = sampleShortcuts.filter { it.name.contains("الطب") },
                        catalogSuggestions = emptyList(),
                        searchQuery = "الطب",
                        onSearchChange = {},
                        onOpenShortcut = {},
                        onQuickInstall = {},
                        onOpenStore = {},
                    )
                }
            }
        }
    }

    @Test
    fun s11_windowOverlayDarkMobile() = capture("11_window_overlay_dark_mobile") {
        AlaisaiTheme(themeMode = ThemeMode.DARK, dynamicColor = false, layoutDirection = LayoutDirection.Rtl) {
            AlaisaiBackdrop {
                Column(Modifier.fillMaxSize()) {
                    DesktopStatusBar(
                        online = true,
                        clockText = deterministicClockText,
                        currentWindow = null,
                        newsCount = 1,
                        showClaudeButton = true,
                    )
                    AlaisaiStageWindowFrame(modifier = Modifier.weight(1f)) {
                        AlaisaiWindowToolbar(title = "الطب والأدوية", onClose = {})
                        val g = LocalAlaisaiGlass.current
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(g.panel)
                                .padding(20.dp),
                        ) {
                            Text(
                                text = "محتوى النافذة الأصلية (المرحلة 1: التحقق من إطار النافذة وشريط الأدوات فقط)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = g.muted,
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun s12_dialogExitDarkMobile() = capture("12_dialog_exit_dark_mobile") {
        AlaisaiTheme(themeMode = ThemeMode.DARK, dynamicColor = false, layoutDirection = LayoutDirection.Rtl) {
            val g = LocalAlaisaiGlass.current
            AlaisaiBackdrop {
                Box(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize()) {
                        DesktopStatusBar(
                            online = true,
                            clockText = deterministicClockText,
                            currentWindow = null,
                            newsCount = 1,
                            showClaudeButton = true,
                        )
                        DesktopHomeContent(
                            shortcuts = sampleShortcuts,
                            catalogSuggestions = emptyList(),
                            searchQuery = "",
                            onSearchChange = {},
                            onOpenShortcut = {},
                            onQuickInstall = {},
                            onOpenStore = {},
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(g.dialogScrim)
                            .padding(12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        ExitConfirmDialogContent(
                            tr = { it },
                            onConfirm = {},
                            onDismiss = {},
                        )
                    }
                }
            }
        }
    }

    @Test
    fun s13_toastVariantsDarkMobile() = capture("13_toast_variants_dark_mobile") {
        AlaisaiTheme(themeMode = ThemeMode.DARK, dynamicColor = false, layoutDirection = LayoutDirection.Rtl) {
            AlaisaiBackdrop {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Bottom),
                ) {
                    AlaisaiToastBanner("تم حفظ الإعدادات بنجاح", AlaisaiToastKind.SUCCESS, onDismiss = {})
                    AlaisaiToastBanner("المظهر: داكن", AlaisaiToastKind.INFO, onDismiss = {})
                    AlaisaiToastBanner("تنبيه: أنت في وضع عدم الاتصال", AlaisaiToastKind.WARN, onDismiss = {})
                    AlaisaiToastBanner("تعذّر الاتصال بالخادم", AlaisaiToastKind.ERROR, onDismiss = {})
                }
            }
        }
    }

    @Test
    fun s14_starterCardDarkMobile() = capture("14_starter_card_dark_mobile") {
        AlaisaiTheme(themeMode = ThemeMode.DARK, dynamicColor = false, layoutDirection = LayoutDirection.Rtl) {
            AlaisaiBackdrop {
                Column(Modifier.fillMaxSize()) {
                    DesktopStatusBar(
                        online = true,
                        clockText = deterministicClockText,
                        currentWindow = null,
                        newsCount = 0,
                        showClaudeButton = true,
                    )
                    DesktopHomeContent(
                        shortcuts = emptyList(),
                        catalogSuggestions = sampleCatalog,
                        searchQuery = "",
                        onSearchChange = {},
                        onOpenShortcut = {},
                        onQuickInstall = {},
                        onOpenStore = {},
                    )
                }
            }
        }
    }

    @Test
    @Config(sdk = [35], qualifiers = "en-rUS-ldltr-w360dp-h640dp-xhdpi")
    fun s15_desktopEnglishLtrMobile() = capture("15_desktop_english_ltr_mobile") {
        CompositionLocalProvider(LocalAlaisaiLanguage provides "en") {
            AlaisaiTheme(themeMode = ThemeMode.DARK, dynamicColor = false, layoutDirection = LayoutDirection.Ltr) {
                AlaisaiBackdrop {
                    Column(Modifier.fillMaxSize()) {
                        DesktopStatusBar(
                            online = true,
                            clockText = deterministicClockText,
                            currentWindow = null,
                            newsCount = 1,
                            showClaudeButton = true,
                        )
                        DesktopHomeContent(
                            shortcuts = sampleShortcuts,
                            catalogSuggestions = emptyList(),
                            searchQuery = "",
                            onSearchChange = {},
                            onOpenShortcut = {},
                            onQuickInstall = {},
                            onOpenStore = {},
                        )
                    }
                }
            }
        }
    }

    @Test
    fun s16_communityHeaderConnectingDarkMobile() = capture("16_community_header_connecting_dark_mobile") {
        AlaisaiTheme(themeMode = ThemeMode.DARK, dynamicColor = false, layoutDirection = LayoutDirection.Rtl) {
            AlaisaiBackdrop {
                Box(Modifier.fillMaxWidth()) {
                    CommunityPlatformHeader(
                        online = false,
                        connecting = true,
                        walletBalance = 12.50,
                        signedIn = true,
                        onOpenWallet = {},
                        onOpenClaude = {},
                        onRefresh = {},
                        onClose = {},
                    )
                }
            }
        }
    }

    @Test
    fun s17_videoTimelineAndRailDarkMobile() = capture("17_video_timeline_and_rail_dark_mobile") {
        AlaisaiTheme(themeMode = ThemeMode.DARK, dynamicColor = false, layoutDirection = LayoutDirection.Rtl) {
            AlaisaiBackdrop {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp)
                        .height(420.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF1A2A4A), Color(0xFF0E1729)),
                            ),
                        ),
                ) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 6.dp, bottom = 62.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VerticalPostAction(
                            label = "27",
                            tint = Color.White,
                            icon = { Icon(Icons.Rounded.FavoriteBorder, contentDescription = null, tint = Color.White, modifier = Modifier.size(25.dp)) },
                            onClick = {},
                        )
                        VerticalPostAction(
                            label = "0",
                            tint = Color.White,
                            icon = { Icon(Icons.AutoMirrored.Rounded.Comment, contentDescription = null, tint = Color.White, modifier = Modifier.size(23.dp)) },
                            onClick = {},
                        )
                        VerticalPostAction(
                            label = "هدية",
                            tint = Color(0xFFFFD166),
                            icon = { Text("🎁", fontSize = 20.sp) },
                            onClick = {},
                        )
                        Icon(Icons.Rounded.BookmarkBorder, contentDescription = null, tint = Color.White, modifier = Modifier.size(21.dp))
                        Icon(Icons.Rounded.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        Icon(Icons.Rounded.Fullscreen, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                        Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        Icon(Icons.Rounded.MoreVert, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                    VideoTimelineBar(
                        positionMs = 5_000L,
                        durationMs = 20_000L,
                        isPlaying = true,
                        muted = false,
                        loopEnabled = false,
                        onTogglePlay = {},
                        onSeekPreview = {},
                        onSeekCommit = {},
                        onToggleMute = {},
                        onToggleLoop = {},
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }

    @Test
    fun s18_legalPrivacyDarkMobile() = capture("18_legal_privacy_dark_mobile") {
        AlaisaiTheme(themeMode = ThemeMode.DARK, dynamicColor = false, layoutDirection = LayoutDirection.Rtl) {
            LegalInfoContent(
                initialTab = LegalTab.PRIVACY,
                signedIn = false,
                onClose = {},
            )
        }
    }

    @Test
    fun s19_deleteAccountGuideDarkMobile() = capture("19_delete_account_guide_dark_mobile") {
        AlaisaiTheme(themeMode = ThemeMode.DARK, dynamicColor = false, layoutDirection = LayoutDirection.Rtl) {
            LegalInfoContent(
                initialTab = LegalTab.DELETE_ACCOUNT,
                signedIn = true,
                onRequestDeleteAccount = {},
                onContactOwner = {},
                onClose = {},
            )
        }
    }
}
