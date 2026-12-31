package io.github.bakil309275.alaisai.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.bakil309275.alaisai.core.database.entity.DesktopShortcutEntity
import io.github.bakil309275.alaisai.core.design.component.AlaisaiDialogFrame
import io.github.bakil309275.alaisai.core.design.component.AlaisaiFieldInput
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPanel
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPillButton
import io.github.bakil309275.alaisai.core.design.component.AlaisaiWindowToolbar
import io.github.bakil309275.alaisai.core.design.theme.LocalAlaisaiGlass
import io.github.bakil309275.alaisai.core.network.model.SafeUrlHelper
import io.github.bakil309275.alaisai.feature.addons.AddonCustomField
import io.github.bakil309275.alaisai.feature.addons.AddonCustomSection
import io.github.bakil309275.alaisai.feature.addons.AddonCustomSectionEntry
import io.github.bakil309275.alaisai.feature.addons.AddonLocalProfile
import io.github.bakil309275.alaisai.feature.addons.AddonPinVerifyOutcome
import io.github.bakil309275.alaisai.feature.addons.AddonProfileButtonPolicy
import io.github.bakil309275.alaisai.feature.addons.AddonProfileLockStore
import io.github.bakil309275.alaisai.feature.addons.AddonSchemaExtensions
import io.github.bakil309275.alaisai.feature.compat.CompatSandboxBundle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import io.github.bakil309275.alaisai.core.design.util.tr

// ─────────────────────────────────────────────────────────────────────────────
// Registry, Storage & Shared Helpers for all 9 Official v2.33.2 Native Addons
// ─────────────────────────────────────────────────────────────────────────────

private enum class OfficialAddonKind {
    SECTOR_BIZ,
    SECTOR_AGRI,
    SECTOR_TRIP,
    SECTOR_MED,
    SECTOR_ESTATE,
    SECTOR_GOODS,
    LAWYER,
    VAULT,
    BROWSER,
}

private fun resolveOfficialAddon(idOrName: String): OfficialAddonKind? {
    val norm = idOrName.trim()
    return when {
        norm.contains("إدارة الأعمال") || norm.equals("biz", ignoreCase = true) -> OfficialAddonKind.SECTOR_BIZ
        norm.contains("الخدمات الزراعية") || norm.equals("agri", ignoreCase = true) -> OfficialAddonKind.SECTOR_AGRI
        norm.contains("السفر والرحلات") || norm.equals("trip", ignoreCase = true) -> OfficialAddonKind.SECTOR_TRIP
        norm.contains("الطب والأدوية") || norm.equals("med", ignoreCase = true) -> OfficialAddonKind.SECTOR_MED
        norm.contains("العقارات") || norm.equals("estate", ignoreCase = true) -> OfficialAddonKind.SECTOR_ESTATE
        norm.contains("المنقولات") || norm.contains("السلع الثمينة") || norm.equals("goods", ignoreCase = true) -> OfficialAddonKind.SECTOR_GOODS
        norm.contains("المحامي") || norm.equals("lawyer", ignoreCase = true) -> OfficialAddonKind.LAWYER
        norm.contains("الخزنة الرقمية") || norm.equals("vault", ignoreCase = true) -> OfficialAddonKind.VAULT
        norm.contains("المتصفح السريع") || norm.contains("بوابة المحترفين") || norm.equals("browser", ignoreCase = true) -> OfficialAddonKind.BROWSER
        else -> null
    }
}

internal fun isOfficialAddon(idOrName: String): Boolean = resolveOfficialAddon(idOrName) != null

internal fun resolveAddonPolicyKey(id: String, name: String): String {
    val kind = resolveOfficialAddon(id) ?: resolveOfficialAddon(name)
    return AddonProfileButtonPolicy.normalizeKey(kind?.name?.lowercase(Locale.US) ?: id)
}

internal val addonJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

internal fun addonStorageFile(context: Context, key: String): File {
    val dir = File(context.filesDir, "addon_data").apply { if (!exists()) mkdirs() }
    val safeKey = key.replace(Regex("[^a-zA-Z0-9_-]"), "_")
    return File(dir, "$safeKey.json")
}

internal inline fun <reified T> loadAddonData(context: Context, key: String, fallback: T): T =
    runCatching {
        val file = addonStorageFile(context, key)
        if (!file.exists()) fallback
        else addonJson.decodeFromString<T>(file.readText(Charsets.UTF_8))
    }.getOrDefault(fallback)

internal inline fun <reified T> saveAddonData(context: Context, key: String, value: T) {
    runCatching {
        val file = addonStorageFile(context, key)
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(addonJson.encodeToString(value), Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.writeText(addonJson.encodeToString(value), Charsets.UTF_8)
            tmp.delete()
        }
    }
}

internal fun shareAddonText(context: Context, title: String, body: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }
}

internal fun copyAddonText(context: Context, label: String, text: String) {
    runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }
}

internal fun todayIso(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

internal fun currentMonthPrefix(): String = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())

internal fun fmtMoney(amount: Double, currency: String): String {
    val clean = if (amount % 1.0 == 0.0) amount.toLong().toString() else String.format(Locale.US, "%.2f", amount)
    return "$clean $currency"
}

private fun isExpiryWarning(isoDate: String): Boolean {
    val clean = isoDate.trim()
    if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(clean)) return false
    return runCatching {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val exp = sdf.parse(clean)?.time ?: return false
        val diffDays = (exp - System.currentTimeMillis()) / 86_400_000L
        diffDays <= 30L
    }.getOrDefault(false)
}

@Composable
internal fun AddonScrollDialog(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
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
                .padding(12.dp),
            contentAlignment = Alignment.Center,
        ) {
            AlaisaiDialogFrame(
                modifier = Modifier
                    .clickable(enabled = false) {}
                    .heightIn(max = 640.dp)
                    .verticalScroll(rememberScrollState()),
                content = content,
            )
        }
    }
}

@Composable
internal fun SectorStatCard(
    value: String,
    label: String,
    accent: Color,
    cardBg: Color,
    textMain: Color,
    textMuted: Color,
    highlighted: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(cardBg)
            .border(
                BorderStroke(if (highlighted) 1.5.dp else 1.dp, if (highlighted) accent else Color.White.copy(alpha = 0.08f)),
                RoundedCornerShape(14.dp),
            )
            .padding(horizontal = 8.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = if (highlighted) accent else textMain,
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun LedgerCell(
    label: String,
    value: String,
    valueColor: Color,
    mutedColor: Color,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = mutedColor)
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = valueColor)
    }
}

/**
 * Host window matching `index.html` line 84:
 * `#111118` toolbar with addon icon + title, cyan `💬 مجتمع الإضافة` pill button, and red `✖ إغلاق`.
 */
@Composable
fun OfficialAddonHostWindow(
    addon: DesktopShortcutEntity,
    onOpenCommunity: () -> Unit,
    onClose: () -> Unit,
    onLoadSandboxBundle: (suspend (DesktopShortcutEntity) -> Result<CompatSandboxBundle>)? = null,
    profileButtonOverrides: Map<String, Boolean> = emptyMap(),
    onInspectAddon: (() -> Unit)? = null,
    onToast: (String) -> Unit = {},
) {
    val g = LocalAlaisaiGlass.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val kind = remember(addon.id, addon.name) {
        resolveOfficialAddon(addon.id) ?: resolveOfficialAddon(addon.name)
    }
    val addonKey = remember(kind, addon.id) {
        AddonProfileButtonPolicy.normalizeKey(kind?.name?.lowercase(Locale.US) ?: addon.id)
    }
    val profileBtnEnabled = remember(addonKey, kind, profileButtonOverrides) {
        AddonProfileButtonPolicy.isVisible(
            addonKey = addonKey,
            isBrowser = kind == OfficialAddonKind.BROWSER,
            isCustomOrImported = kind == null,
            ownerOverrides = profileButtonOverrides,
        )
    }
    val store = remember(context) { AddonProfileLockStore(context.filesDir) }

    var localProfile by remember(addonKey) { mutableStateOf(store.loadProfile(addonKey)) }
    var lockEnabled by remember(addonKey) { mutableStateOf(store.isLockEnabled(addonKey)) }
    var unlocked by remember(addonKey) { mutableStateOf(!store.isLockEnabled(addonKey)) }
    var remainingLockSec by remember(addonKey) { mutableStateOf(store.remainingLockSeconds(addonKey)) }
    var unlockBusy by remember(addonKey) { mutableStateOf(false) }
    var unlockError by remember(addonKey) { mutableStateOf<String?>(null) }

    var showProfileDialog by remember(addonKey) { mutableStateOf(false) }
    var activeSplashUrl by remember(addonKey) { mutableStateOf<String?>(null) }

    LaunchedEffect(addonKey, unlocked) {
        if (unlocked && AddonProfileLockStore.shouldShowSplashOnOpen(localProfile)) {
            activeSplashUrl = localProfile.splashDataUrl
            if (localProfile.splashMode == AddonLocalProfile.SPLASH_MODE_FIRST) {
                localProfile = withContext(Dispatchers.IO) { store.markSplashSeen(addonKey) }
            }
        }
    }

    val headerTitle = localProfile.displayName.ifBlank { addon.name }
    val emojiFallback = addon.icon.ifBlank { "🧩" }

    if (lockEnabled && !unlocked) {
        AddonLockGateOverlay(
            addonName = headerTitle,
            avatarDataUrl = localProfile.avatarDataUrl,
            emojiFallback = emojiFallback,
            remainingLockSeconds = remainingLockSec,
            busy = unlockBusy,
            errorMessage = unlockError,
            onUnlock = { enteredPin ->
                scope.launch {
                    unlockBusy = true
                    unlockError = null
                    val outcome = withContext(Dispatchers.IO) { store.verifyPin(addonKey, enteredPin) }
                    unlockBusy = false
                    when (outcome) {
                        AddonPinVerifyOutcome.Unlocked,
                        AddonPinVerifyOutcome.NotLocked,
                        -> {
                            unlocked = true
                            remainingLockSec = 0L
                        }
                        is AddonPinVerifyOutcome.LockedOut -> {
                            remainingLockSec = outcome.remainingLockSeconds
                            unlockError = "محاولات كثيرة. انتظر قليلاً."
                        }
                        is AddonPinVerifyOutcome.WrongPin -> {
                            remainingLockSec = outcome.remainingLockSeconds
                            unlockError = "كلمة المرور أو الرمز غير صحيح"
                        }
                    }
                }
            },
            onClose = onClose,
        )
        return
    }

    Box(modifier = Modifier.fillMaxSize().background(g.panel)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(g.panel),
        ) {
            AlaisaiWindowToolbar(
                title = "$emojiFallback $headerTitle",
                onClose = onClose,
                extraActions = {
                    if (kind == null && onInspectAddon != null) {
                        AlaisaiPillButton(
                            text = "ℹ️",
                            onClick = onInspectAddon,
                            containerColor = g.glass,
                            contentColor = g.toolbarInk,
                            borderColor = g.border,
                        )
                    }
                    if (profileBtnEnabled) {
                        AddonAvatarCircle(
                            name = headerTitle,
                            avatarDataUrl = localProfile.avatarDataUrl,
                            emojiFallback = if (lockEnabled) "🔒" else "👤",
                            size = 30.dp,
                            borderColor = if (lockEnabled) g.success else g.border,
                            bgColor = if (lockEnabled) g.success.copy(alpha = 0.16f) else g.glass,
                            textColor = if (lockEnabled) g.success else g.toolbarInk,
                            modifier = Modifier.clickable { showProfileDialog = true },
                        )
                    }
                    AlaisaiPillButton(
                        text = tr("💬 مجتمع الإضافة"),
                        onClick = onOpenCommunity,
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                    )
                },
            )

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (kind == null && onLoadSandboxBundle != null) {
                    CompatAddonSandboxView(
                        addon = addon,
                        onLoadBundle = onLoadSandboxBundle,
                        onToast = onToast,
                    )
                } else {
                    when (kind) {
                        OfficialAddonKind.SECTOR_BIZ -> SectorAddonWindow(
                            cfg = SECTOR_CONFIGS.getValue("biz"),
                            localProfile = localProfile,
                            lockEnabled = lockEnabled,
                            showProfileButton = profileBtnEnabled,
                            onOpenProfileSecurity = { showProfileDialog = true },
                            onToast = onToast,
                        )
                        OfficialAddonKind.SECTOR_AGRI -> SectorAddonWindow(
                            cfg = SECTOR_CONFIGS.getValue("agri"),
                            localProfile = localProfile,
                            lockEnabled = lockEnabled,
                            showProfileButton = profileBtnEnabled,
                            onOpenProfileSecurity = { showProfileDialog = true },
                            onToast = onToast,
                        )
                        OfficialAddonKind.SECTOR_TRIP -> SectorAddonWindow(
                            cfg = SECTOR_CONFIGS.getValue("trip"),
                            localProfile = localProfile,
                            lockEnabled = lockEnabled,
                            showProfileButton = profileBtnEnabled,
                            onOpenProfileSecurity = { showProfileDialog = true },
                            onToast = onToast,
                        )
                        OfficialAddonKind.SECTOR_MED -> SectorAddonWindow(
                            cfg = SECTOR_CONFIGS.getValue("med"),
                            localProfile = localProfile,
                            lockEnabled = lockEnabled,
                            showProfileButton = profileBtnEnabled,
                            onOpenProfileSecurity = { showProfileDialog = true },
                            onToast = onToast,
                        )
                        OfficialAddonKind.SECTOR_ESTATE -> SectorAddonWindow(
                            cfg = SECTOR_CONFIGS.getValue("estate"),
                            localProfile = localProfile,
                            lockEnabled = lockEnabled,
                            showProfileButton = profileBtnEnabled,
                            onOpenProfileSecurity = { showProfileDialog = true },
                            onToast = onToast,
                        )
                        OfficialAddonKind.SECTOR_GOODS -> SectorAddonWindow(
                            cfg = SECTOR_CONFIGS.getValue("goods"),
                            localProfile = localProfile,
                            lockEnabled = lockEnabled,
                            showProfileButton = profileBtnEnabled,
                            onOpenProfileSecurity = { showProfileDialog = true },
                            onToast = onToast,
                        )
                        OfficialAddonKind.LAWYER -> LawyerOfficeAddonWindow(
                            localProfile = localProfile,
                            lockEnabled = lockEnabled,
                            showProfileButton = profileBtnEnabled,
                            onOpenProfileSecurity = { showProfileDialog = true },
                            onToast = onToast,
                        )
                        OfficialAddonKind.VAULT -> DigitalVaultAddonWindow(
                            localProfile = localProfile,
                            lockEnabled = lockEnabled,
                            showProfileButton = profileBtnEnabled,
                            onOpenProfileSecurity = { showProfileDialog = true },
                        )
                        OfficialAddonKind.BROWSER -> QuickBrowserAddonWindow(onToast = onToast)
                        null -> {
                            Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                                AlaisaiPanel {
                                    Text(
                                        text = headerTitle,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = g.text,
                                    )
                                    Text(
                                        text = addon.description.ifBlank { tr("إضافة مثبّتة محلياً.") },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = g.muted,
                                    )
                                    if (profileBtnEnabled) {
                                        AlaisaiPillButton(
                                            text = tr("👤 الملف الشخصي وقفل الإضافة"),
                                            onClick = { showProfileDialog = true },
                                            containerColor = g.accent,
                                            contentColor = g.accentInk,
                                            borderColor = g.accent,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        activeSplashUrl?.let { splash ->
            AddonSplashOverlay(
                splashDataUrl = splash,
                onDismiss = { activeSplashUrl = null },
            )
        }
    }

    if (showProfileDialog) {
        AddonProfileSecurityDialog(
            addonKey = addonKey,
            defaultName = addon.name,
            emojiFallback = emojiFallback,
            initialProfile = localProfile,
            lockEnabled = lockEnabled,
            store = store,
            onProfileSaved = { updated -> localProfile = updated },
            onLockChanged = { enabled ->
                lockEnabled = enabled
                if (!enabled) unlocked = true
            },
            onLockNow = {
                if (lockEnabled) {
                    unlocked = false
                    unlockError = null
                    remainingLockSec = store.remainingLockSeconds(addonKey)
                }
            },
            onPreviewSplash = { url -> activeSplashUrl = url },
            onToast = onToast,
            onDismiss = { showProfileDialog = false },
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 1..6: Full Shared-Engine Sector Addons (exact v2.33.2 cfg.js + engine.js)
// ─────────────────────────────────────────────────────────────────────────────

private data class SectorConfig(
    val id: String,
    val emoji: String,
    val defaultName: String,
    val kinds: List<String>,
    val accent: Color,
    val accent2: Color,
    val accent3: Color,
    val railDark: Color,
    val cardDark: Color,
    val bookingTab: String,
    val upcomingTitle: String,
    val list1Title: String,
    val list1Cats: List<String>,
    val list2Title: String,
    val list2Cats: List<String>,
    val statuses: List<String>,
    val hasStock: Boolean = true,
    val hasExpiry: Boolean = false,
)

private val SECTOR_CONFIGS: Map<String, SectorConfig> = mapOf(
    "biz" to SectorConfig(
        id = "biz",
        emoji = "🧾",
        defaultName = "إدارة الأعمال",
        kinds = listOf("ورشة", "مصنع", "محل تجاري", "مكتب خدمات", "مقاول", "مورّد", "نشاط آخر"),
        accent = Color(0xFF8A5A12),
        accent2 = Color(0xFFF0C57A),
        accent3 = Color(0xFF5FB0A0),
        railDark = Color(0xFF1A140A),
        cardDark = Color(0xFF33250F),
        bookingTab = "الأعمال والطلبات",
        upcomingTitle = "أعمال قادمة التسليم",
        list1Title = "الأصناف والخدمات",
        list1Cats = listOf("منتج", "قطعة غيار", "مادة خام", "خدمة", "عمل يدوي", "أخرى"),
        list2Title = "المشتريات والمصروفات",
        list2Cats = listOf("مواد خام", "بضاعة", "صيانة", "رواتب", "إيجار وفواتير", "أخرى"),
        statuses = listOf("جديد", "قيد التنفيذ", "مكتمل", "ملغي"),
        hasStock = true,
        hasExpiry = true,
    ),
    "agri" to SectorConfig(
        id = "agri",
        emoji = "🌱",
        defaultName = "الخدمات الزراعية",
        kinds = listOf("متجر أسمدة ومبيدات", "مورّد زراعي", "مزرعة", "مهندس زراعي", "شركة زراعية"),
        accent = Color(0xFF4D6B21),
        accent2 = Color(0xFFB4D77A),
        accent3 = Color(0xFFE8C46A),
        railDark = Color(0xFF131A0C),
        cardDark = Color(0xFF243516),
        bookingTab = "الطلبات",
        upcomingTitle = "طلبات قادمة التسليم",
        list1Title = "الأسمدة والمبيدات والمنتجات",
        list1Cats = listOf("سماد", "مبيد", "بذور", "معدة ري", "شتلات", "أخرى"),
        list2Title = "الإرشادات الزراعية",
        list2Cats = listOf("تسميد", "مكافحة آفات", "ري", "زراعة موسمية"),
        statuses = listOf("جديد", "قيد التجهيز", "مسلّم", "ملغي"),
        hasStock = true,
        hasExpiry = true,
    ),
    "trip" to SectorConfig(
        id = "trip",
        emoji = "✈️",
        defaultName = "السفر والرحلات",
        kinds = listOf("مكتب سفر وسياحة", "حملة حج وعمرة", "وكالة سياحة", "مرشد سياحي"),
        accent = Color(0xFF1C5FA6),
        accent2 = Color(0xFF8FC3F5),
        accent3 = Color(0xFFFFC857),
        railDark = Color(0xFF0B1624),
        cardDark = Color(0xFF14304F),
        bookingTab = "الحجوزات",
        upcomingTitle = "رحلات ومواعيد قادمة",
        list1Title = "الرحلات والباقات",
        list1Cats = listOf("عمرة", "حج", "سياحة داخلية", "سياحة خارجية", "تذاكر طيران"),
        list2Title = "خدمات إضافية",
        list2Cats = listOf("تأشيرة", "فندق", "نقل", "تأمين سفر"),
        statuses = listOf("جديد", "مؤكد", "مكتمل", "ملغي"),
        hasStock = false,
        hasExpiry = false,
    ),
    "med" to SectorConfig(
        id = "med",
        emoji = "🩺",
        defaultName = "الطب والأدوية",
        kinds = listOf("طبيب", "مستشفى", "صيدلية", "ممرض", "مورّد أدوية", "شركة أدوية", "مركز طبي"),
        accent = Color(0xFF0D6E6E),
        accent2 = Color(0xFF6FD0C8),
        accent3 = Color(0xFFFF9D8A),
        railDark = Color(0xFF0A1A1A),
        cardDark = Color(0xFF123433),
        bookingTab = "المواعيد",
        upcomingTitle = "المواعيد القادمة",
        list1Title = "الأدوية والمعدات",
        list1Cats = listOf("دواء", "مستلزم طبي", "مكمل غذائي", "جهاز طبي", "أخرى"),
        list2Title = "الخدمات",
        list2Cats = listOf("معاينة", "فحص", "ضماد", "استشارة"),
        statuses = listOf("جديد", "مؤكد", "مكتمل", "ملغي"),
        hasStock = true,
        hasExpiry = true,
    ),
    "estate" to SectorConfig(
        id = "estate",
        emoji = "🏠",
        defaultName = "العقارات",
        kinds = listOf("مكتب عقارات", "وسيط عقاري", "مالك", "مطوّر عقاري", "شركة"),
        accent = Color(0xFF34507A),
        accent2 = Color(0xFFA3BFF0),
        accent3 = Color(0xFFD9B36A),
        railDark = Color(0xFF0E1522),
        cardDark = Color(0xFF1B2B46),
        bookingTab = "المعاينات والصفقات",
        upcomingTitle = "معاينات قادمة",
        list1Title = "العقارات",
        list1Cats = listOf("أرض", "منزل", "شقة", "محل تجاري", "فيلا", "عمارة", "مزرعة"),
        list2Title = "الخدمات العقارية",
        list2Cats = listOf("تقييم", "وساطة", "إدارة أملاك", "توثيق"),
        statuses = listOf("جديد", "مؤكد", "تمت الصفقة", "ملغي"),
        hasStock = false,
        hasExpiry = false,
    ),
    "goods" to SectorConfig(
        id = "goods",
        emoji = "💎",
        defaultName = "المنقولات والسلع الثمينة",
        kinds = listOf("معرض سيارات", "تاجر مجوهرات", "تاجر سلع", "وسيط"),
        accent = Color(0xFF7D2233),
        accent2 = Color(0xFFE8A0AD),
        accent3 = Color(0xFFE0B865),
        railDark = Color(0xFF1A0D11),
        cardDark = Color(0xFF3A1721),
        bookingTab = "الطلبات",
        upcomingTitle = "تسليمات قادمة",
        list1Title = "السلع المعروضة",
        list1Cats = listOf("سيارة", "مجوهرات", "ساعة", "معدّة", "إلكترونيات", "أخرى"),
        list2Title = "عروض الأسعار",
        list2Cats = listOf("عرض بيع", "عرض شراء", "تقسيط"),
        statuses = listOf("جديد", "مؤكد", "مباع", "ملغي"),
        hasStock = true,
        hasExpiry = false,
    ),
)

@Serializable
private data class SectorPayment(
    val id: String = UUID.randomUUID().toString(),
    val amount: Double,
    val date: String = todayIso(),
    val method: String = "نقداً",
    val note: String = "",
)

@Serializable
private data class SectorItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val cat: String = "",
    val unit: String = "",
    val cost: Double = 0.0,
    val price: Double = 0.0,
    val stock: Int = 1,
    val minStock: Int = 2,
    val expiry: String = "",
    val listKind: Int = 1, // 1 = list1, 2 = list2
    val note: String = "",
    val cf: Map<String, String> = emptyMap(),
)

@Serializable
private data class SectorBooking(
    val id: String = UUID.randomUUID().toString(),
    val client: String,
    val phone: String = "",
    val title: String,
    val dueDate: String = "",
    val agreed: Double = 0.0,
    val paid: Double = 0.0,
    val payments: List<SectorPayment> = emptyList(),
    val status: String = "جديد",
    val note: String = "",
    val cf: Map<String, String> = emptyMap(),
) {
    fun effectivePaid(): Double =
        if (payments.isNotEmpty()) payments.sumOf { it.amount } else paid
}

@Serializable
private data class SectorInquiry(
    val id: String = UUID.randomUUID().toString(),
    val sender: String,
    val text: String,
    val isOffer: Boolean = false,
    val read: Boolean = false,
    val date: String = todayIso(),
)

@Serializable
private data class SectorProfile(
    val businessName: String = "",
    val kind: String = "",
    val license: String = "",
    val phone: String = "",
    val address: String = "",
    val currency: String = "ر.ي",
)

@Serializable
private data class SectorState(
    val profile: SectorProfile = SectorProfile(),
    val items: List<SectorItem> = emptyList(),
    val bookings: List<SectorBooking> = emptyList(),
    val inquiries: List<SectorInquiry> = emptyList(),
    val customLists: Map<String, List<String>> = emptyMap(),
    val customFields: Map<String, List<AddonCustomField>> = emptyMap(),
    val customSections: List<AddonCustomSection> = emptyList(),
)

private data class CustomerSummary(
    val name: String,
    val phone: String,
    val count: Int,
    val agreed: Double,
    val paid: Double,
) {
    val remain: Double get() = (agreed - paid).coerceAtLeast(0.0)
}

@Composable
private fun SectorAddonWindow(
    cfg: SectorConfig,
    localProfile: AddonLocalProfile = AddonLocalProfile(),
    lockEnabled: Boolean = false,
    showProfileButton: Boolean = true,
    onOpenProfileSecurity: () -> Unit = {},
    onToast: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val storageKey = "sector_${cfg.id}"
    val exportCatalogLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/html"),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val accentHex = String.format(
                        Locale.US,
                        "#%06X",
                        0xFFFFFF and cfg.accent.toArgb(),
                    )
                    val curData = loadAddonData(context, storageKey, SectorState())
                    val doc = buildHtmlCatalogDocument(
                        title = localProfile.displayName.ifBlank { curData.profile.businessName }.ifBlank { cfg.defaultName },
                        tagline = localProfile.tagline.ifBlank { curData.profile.kind }.ifBlank { cfg.kinds.firstOrNull().orEmpty() },
                        avatarDataUrl = localProfile.avatarDataUrl,
                        bio = localProfile.bio,
                        phone = localProfile.phones.firstOrNull()?.value ?: curData.profile.phone,
                        mapUrl = localProfile.safeMapUrl().orEmpty(),
                        address = localProfile.formatAddress().ifBlank { curData.profile.address },
                        sectionTitle = cfg.list1Title,
                        items = curData.items.filter { it.listKind == 1 }.map {
                            Triple(it.name, fmtMoney(it.price, curData.profile.currency), it.note)
                        },
                        accentHex = accentHex,
                    )
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(doc.toByteArray(Charsets.UTF_8))
                    }
                }.isSuccess
            }
            onToast(if (saved) "تم حفظ ملف الكتالوج HTML بنجاح" else "تعذّر حفظ ملف الكتالوج")
        }
    }

    var data by remember(cfg.id) {
        mutableStateOf(
            loadAddonData(
                context,
                storageKey,
                SectorState(
                    profile = SectorProfile(
                        businessName = cfg.defaultName,
                        kind = cfg.kinds.firstOrNull().orEmpty(),
                        currency = "ر.ي",
                    ),
                ),
            ),
        )
    }
    // 0 Home, 1 Catalog, 2 Bookings, 3 Customers, 4 Offers/Msg, 5 Profile
    var activeTab by remember(cfg.id) { mutableIntStateOf(0) }
    var search by remember(cfg.id) { mutableStateOf("") }
    var showSearch by remember(cfg.id) { mutableStateOf(false) }
    var catalogListFilter by remember(cfg.id) { mutableIntStateOf(0) } // 0 all, 1 list1, 2 list2
    var catalogCatFilter by remember(cfg.id) { mutableStateOf("") }
    var bookingStatusFilter by remember(cfg.id) { mutableStateOf("") }

    var editingItem by remember { mutableStateOf<SectorItem?>(null) }
    var showItemDialog by remember { mutableStateOf(false) }
    var addItemKind by remember { mutableIntStateOf(1) }

    var editingBooking by remember { mutableStateOf<SectorBooking?>(null) }
    var showBookingDialog by remember { mutableStateOf(false) }
    var paymentTargetBooking by remember { mutableStateOf<SectorBooking?>(null) }
    var showAddInquiry by remember { mutableStateOf(false) }
    var showImportJson by remember { mutableStateOf(false) }

    // Scrollable statements, customizable lists, dynamic fields & custom sections state
    var showStatementsDialog by remember { mutableStateOf(false) }
    var statementsInitialId by remember { mutableStateOf<String?>(null) }
    var showCustomizeDialog by remember { mutableStateOf(false) }
    var activeListManagerKey by remember { mutableStateOf<String?>(null) }
    var pendingHtmlExportSheet by remember { mutableStateOf<AddonStatementSheet?>(null) }
    var editingSectionEntryTarget by remember { mutableStateOf<Pair<AddonCustomSection, AddonCustomSectionEntry?>?>(null) }

    val msgStmtSavedOk = tr("تم حفظ كشف HTML جاهز للطباعة")
    val msgStmtSavedErr = tr("تعذّر حفظ ملف الكشف")
    val exportStatementLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/html"),
    ) { uri: Uri? ->
        val sheet = pendingHtmlExportSheet
        pendingHtmlExportSheet = null
        if (uri == null || sheet == null) return@rememberLauncherForActivityResult
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val accentHex = String.format(Locale.US, "#%06X", 0xFFFFFF and cfg.accent.toArgb())
                    val doc = AddonSchemaExtensions.buildStatementHtmlDocument(
                        title = sheet.title,
                        businessName = localProfile.displayName.ifBlank { data.profile.businessName }.ifBlank { cfg.defaultName },
                        dateIso = todayIso(),
                        headers = sheet.headers,
                        rows = sheet.rows,
                        totalsRow = sheet.totalsRow,
                        accentHex = accentHex,
                    )
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(doc.toByteArray(Charsets.UTF_8))
                    }
                }.isSuccess
            }
            onToast(if (saved) msgStmtSavedOk else msgStmtSavedErr)
        }
    }

    fun persist(updated: SectorState) {
        data = updated
        scope.launch(Dispatchers.IO) { saveAddonData(context, storageKey, updated) }
    }

    // Effective customizable dropdown lists
    val effList1Cats = remember(data.customLists, cfg.list1Cats) {
        AddonSchemaExtensions.effectiveList(data.customLists, AddonSchemaExtensions.KEY_LIST1_CATS, cfg.list1Cats)
    }
    val effList2Cats = remember(data.customLists, cfg.list2Cats) {
        AddonSchemaExtensions.effectiveList(data.customLists, AddonSchemaExtensions.KEY_LIST2_CATS, cfg.list2Cats)
    }
    val effStatuses = remember(data.customLists, cfg.statuses) {
        AddonSchemaExtensions.effectiveList(data.customLists, AddonSchemaExtensions.KEY_STATUSES, cfg.statuses)
    }
    val effPaymentMethods = remember(data.customLists) {
        AddonSchemaExtensions.effectiveList(
            data.customLists,
            AddonSchemaExtensions.KEY_PAYMENT_METHODS,
            AddonSchemaExtensions.DEFAULT_PAYMENT_METHODS,
        )
    }
    val effUnits = remember(data.customLists) {
        AddonSchemaExtensions.effectiveList(
            data.customLists,
            AddonSchemaExtensions.KEY_UNITS,
            AddonSchemaExtensions.DEFAULT_UNITS,
        )
    }
    val itemCustomFields = data.customFields[AddonSchemaExtensions.MODULE_ITEMS].orEmpty()
    val bookingCustomFields = data.customFields[AddonSchemaExtensions.MODULE_BOOKINGS].orEmpty()

    val isWide = LocalConfiguration.current.screenWidthDp >= 600
    val g = LocalAlaisaiGlass.current
    val shellBg = if (g.isDark) Color(0xFF0F1216) else Color(0xFFF3F5F8)
    val cardBg = if (g.isDark) Color(0xFF1A1F26) else Color(0xFFFFFFFF)
    val textMain = if (g.isDark) Color(0xFFEFF3F7) else Color(0xFF17202A)
    val textMuted = if (g.isDark) Color(0xFF9AA7B5) else Color(0xFF5D6B7A)
    val borderCol = if (g.isDark) Color(0x26FFFFFF) else Color(0x1A000000)

    val navItems = remember(cfg.bookingTab, data.customSections) {
        buildList {
            add(Triple("🏠", "الرئيسية", 0))
            add(Triple("📦", "الكتالوج", 1))
            add(Triple("📋", cfg.bookingTab, 2))
            add(Triple("👥", "العملاء", 3))
            add(Triple("💬", "العروض", 4))
            data.customSections.forEachIndexed { idx, sec ->
                add(Triple(sec.emoji, sec.title, 100 + idx))
            }
            add(Triple("👤", "ملفي", 5))
        }
    }

    val validBookings = data.bookings.filter { it.status != "ملغي" }
    val totalAgreed = validBookings.sumOf { it.agreed }
    val totalPaid = validBookings.sumOf { it.effectivePaid() }
    val totalRemain = (totalAgreed - totalPaid).coerceAtLeast(0.0)
    val monthKey = remember { currentMonthPrefix() }
    val monthCollected = remember(data.bookings, monthKey) {
        validBookings.sumOf { b ->
            if (b.payments.isNotEmpty()) b.payments.filter { it.date.startsWith(monthKey) }.sumOf { it.amount }
            else 0.0
        }
    }
    val lowStockCount = if (cfg.hasStock) data.items.count { it.listKind == 1 && it.stock <= it.minStock } else 0
    val expiringCount = if (cfg.hasExpiry) data.items.count { it.expiry.isNotBlank() && isExpiryWarning(it.expiry) } else 0
    val unreadInq = data.inquiries.count { !it.read }
    val activeBookings = data.bookings.filter { it.status != "ملغي" && it.status != effStatuses.getOrNull(2) }
    val displayBizName = localProfile.displayName.ifBlank { data.profile.businessName }.ifBlank { cfg.defaultName }
    val displayKind = localProfile.tagline.ifBlank { data.profile.kind }.ifBlank { cfg.kinds.firstOrNull().orEmpty() }
    val primaryPhone = localProfile.phones.firstOrNull()?.value?.ifBlank { data.profile.phone } ?: data.profile.phone
    val displayAddress = localProfile.formatAddress().ifBlank { data.profile.address }
    val storageBytes = remember(data) { addonStorageFile(context, storageKey).length() }

    val customers = remember(data.bookings) {
        validBookings
            .groupBy { it.client.trim().lowercase(Locale.ROOT) }
            .values
            .map { grp ->
                val first = grp.first()
                CustomerSummary(
                    name = first.client.trim(),
                    phone = grp.firstOrNull { it.phone.isNotBlank() }?.phone.orEmpty(),
                    count = grp.size,
                    agreed = grp.sumOf { it.agreed },
                    paid = grp.sumOf { it.effectivePaid() },
                )
            }
            .sortedByDescending { it.remain }
    }

    fun buildCatalogShareText(): String = buildString {
        appendLine("${cfg.emoji} كتالوج: $displayBizName")
        if (data.profile.phone.isNotBlank()) appendLine("الهاتف: ${data.profile.phone}")
        appendLine("────────────────")
        data.items.filter { it.listKind == 1 }.forEachIndexed { idx, it ->
            appendLine("${idx + 1}. ${it.name}" + (if (it.cat.isNotBlank()) " [${it.cat}]" else "") + " — ${fmtMoney(it.price, data.profile.currency)}")
            if (it.note.isNotBlank()) appendLine("   ${it.note}")
        }
    }

    val contentBlock: @Composable (Modifier) -> Unit = { mod ->
        Column(modifier = mod.background(shellBg)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(cardBg)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AddonAvatarCircle(
                    name = displayBizName,
                    avatarDataUrl = localProfile.avatarDataUrl,
                    emojiFallback = cfg.emoji,
                    size = 40.dp,
                    borderColor = cfg.accent2.copy(alpha = 0.6f),
                    bgColor = cfg.accent.copy(alpha = 0.2f),
                    textColor = cfg.accent2,
                    modifier = if (showProfileButton) Modifier.clickable(onClick = onOpenProfileSecurity) else Modifier,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayBizName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = textMain,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = displayKind,
                        style = MaterialTheme.typography.labelSmall,
                        color = textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = shellBg,
                    border = BorderStroke(1.dp, borderCol),
                    modifier = Modifier.clickable {
                        statementsInitialId = null
                        showStatementsDialog = true
                    },
                ) {
                    Text("📊", fontSize = 15.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp))
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = shellBg,
                    border = BorderStroke(1.dp, borderCol),
                    modifier = Modifier.clickable { showCustomizeDialog = true },
                ) {
                    Text("⚙️", fontSize = 15.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp))
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = shellBg,
                    border = BorderStroke(1.dp, borderCol),
                    modifier = Modifier.clickable { shareAddonText(context, "كتالوج $displayBizName", buildCatalogShareText()) },
                ) {
                    Text("📤", fontSize = 15.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp))
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = shellBg,
                    border = BorderStroke(1.dp, borderCol),
                    modifier = Modifier.clickable { showSearch = !showSearch },
                ) {
                    Text("🔍", fontSize = 15.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp))
                }
            }
            if (showSearch) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(cardBg)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    AlaisaiFieldInput(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = "${tr("ابحث في")} $displayBizName...",
                    )
                }
            }
            HorizontalDivider(color = borderCol, thickness = 1.dp)

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (activeTab) {
                    0 -> {
                        // Hero Card
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Brush.linearGradient(listOf(cfg.cardDark, cfg.railDark, cfg.accent.copy(alpha = 0.72f))))
                                    .border(BorderStroke(1.dp, cfg.accent2.copy(alpha = 0.35f)), RoundedCornerShape(18.dp))
                                    .padding(18.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    AddonAvatarCircle(
                                        name = displayBizName,
                                        avatarDataUrl = localProfile.avatarDataUrl,
                                        emojiFallback = cfg.emoji,
                                        size = 60.dp,
                                        borderColor = cfg.accent2,
                                        bgColor = Color.White.copy(alpha = 0.14f),
                                        textColor = Color.White,
                                        modifier = if (showProfileButton) Modifier.clickable(onClick = onOpenProfileSecurity) else Modifier,
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(displayBizName, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = Color.White)
                                        Text(displayKind, style = MaterialTheme.typography.bodySmall, color = cfg.accent2)
                                        val meta = listOf(primaryPhone, displayAddress).filter { it.isNotBlank() }.joinToString(" · ")
                                        if (meta.isNotBlank()) Text(meta, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                                        val mapUrl = localProfile.safeMapUrl()
                                        if (primaryPhone.isNotBlank() || mapUrl != null) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                if (primaryPhone.isNotBlank()) {
                                                    Surface(
                                                        shape = RoundedCornerShape(999.dp),
                                                        color = Color.White.copy(alpha = 0.16f),
                                                        modifier = Modifier.clickable {
                                                            val safe = SafeUrlHelper.sanitizeTelNumber(primaryPhone)
                                                            if (safe.isNotBlank()) runCatching {
                                                                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$safe")))
                                                            }
                                                        },
                                                    ) { Text(tr("📞 اتصال"), color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) }
                                                    Surface(
                                                        shape = RoundedCornerShape(999.dp),
                                                        color = Color.White.copy(alpha = 0.16f),
                                                        modifier = Modifier.clickable {
                                                            val wa = primaryPhone.filter { it.isDigit() }
                                                            if (wa.isNotEmpty()) runCatching {
                                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$wa")))
                                                            }
                                                        },
                                                    ) { Text(tr("💬 واتساب"), color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) }
                                                }
                                                if (mapUrl != null) {
                                                    Surface(
                                                        shape = RoundedCornerShape(999.dp),
                                                        color = Color.White.copy(alpha = 0.16f),
                                                        modifier = Modifier.clickable {
                                                            runCatching {
                                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(mapUrl)))
                                                            }
                                                        },
                                                    ) { Text(tr("📍 الموقع"), color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 3-column stat grid
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SectorStatCard(data.items.count { it.listKind == 1 }.toString(), cfg.list1Title, cfg.accent2, cardBg, textMain, textMuted, false, Modifier.weight(1f).clickable { catalogListFilter = 1; activeTab = 1 })
                                SectorStatCard(customers.size.toString(), "العملاء", cfg.accent2, cardBg, textMain, textMuted, false, Modifier.weight(1f).clickable { activeTab = 3 })
                                SectorStatCard(data.bookings.size.toString(), cfg.bookingTab, cfg.accent2, cardBg, textMain, textMuted, true, Modifier.weight(1f).clickable { activeTab = 2 })
                            }
                        }

                        // Financial Ledger with Monthly Collected KPI
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(cardBg)
                                    .border(BorderStroke(1.dp, borderCol), RoundedCornerShape(14.dp))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(tr("الملخص المالي"), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = textMain)
                                    Text(
                                        text = "${tr("المحصّل هذا الشهر:")} ${fmtMoney(monthCollected, data.profile.currency)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = cfg.accent3,
                                    )
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    LedgerCell("المتفق عليه", fmtMoney(totalAgreed, data.profile.currency), textMain, textMuted)
                                    LedgerCell("المدفوع", fmtMoney(totalPaid, data.profile.currency), Color(0xFF4ADE80), textMuted)
                                    LedgerCell("المتبقي", fmtMoney(totalRemain, data.profile.currency), if (totalRemain > 0) Color(0xFFFF6B81) else textMain, textMuted)
                                }
                                if (cfg.hasStock && data.items.isNotEmpty()) {
                                    val costVal = data.items.sumOf { (it.cost * it.stock).coerceAtLeast(0.0) }
                                    val saleVal = data.items.sumOf { (it.price * it.stock).coerceAtLeast(0.0) }
                                    val profitVal = (saleVal - costVal)
                                    HorizontalDivider(color = borderCol)
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        LedgerCell("تكلفة المخزون", fmtMoney(costVal, data.profile.currency), textMain, textMuted)
                                        LedgerCell("قيمة البيع", fmtMoney(saleVal, data.profile.currency), cfg.accent2, textMuted)
                                        LedgerCell("الربح المتوقع", fmtMoney(profitVal, data.profile.currency), if (profitVal >= 0) Color(0xFF4ADE80) else Color(0xFFFF6B81), textMuted)
                                    }
                                }
                                HorizontalDivider(color = borderCol)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "${tr("صافي التحصيل:")} ${fmtMoney(totalPaid, data.profile.currency)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = textMuted,
                                    )
                                    Text(
                                        text = tr("📤 مشاركة التقرير المالي"),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = cfg.accent2,
                                        modifier = Modifier.clickable {
                                            val report = buildString {
                                                appendLine("*$displayBizName*")
                                                appendLine("التقرير المالي — ${todayIso()}")
                                                appendLine("إجمالي المتفق عليه: ${fmtMoney(totalAgreed, data.profile.currency)}")
                                                appendLine("المقبوض من العملاء: ${fmtMoney(totalPaid, data.profile.currency)}")
                                                appendLine("المتبقي عند العملاء: ${fmtMoney(totalRemain, data.profile.currency)}")
                                                appendLine("المحصّل هذا الشهر: ${fmtMoney(monthCollected, data.profile.currency)}")
                                            }
                                            shareAddonText(context, "التقرير المالي — $displayBizName", report)
                                        },
                                    )
                                }
                            }
                        }

                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AlaisaiPillButton(
                                        text = tr("+ صنف جديد"),
                                        onClick = { addItemKind = 1; editingItem = null; showItemDialog = true },
                                        containerColor = cfg.accent,
                                        contentColor = Color.White,
                                        borderColor = cfg.accent2.copy(alpha = 0.5f),
                                        modifier = Modifier.weight(1f),
                                    )
                                    AlaisaiPillButton(
                                        text = "+ ${cfg.bookingTab}",
                                        onClick = { editingBooking = null; showBookingDialog = true },
                                        containerColor = cardBg,
                                        contentColor = cfg.accent2,
                                        borderColor = cfg.accent2.copy(alpha = 0.6f),
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AlaisaiPillButton(
                                        text = tr("📊 الكشوفات والجداول"),
                                        onClick = { statementsInitialId = null; showStatementsDialog = true },
                                        containerColor = cardBg,
                                        contentColor = textMain,
                                        borderColor = borderCol,
                                        modifier = Modifier.weight(1f),
                                    )
                                    AlaisaiPillButton(
                                        text = tr("⚙️ القوائم والأقسام"),
                                        onClick = { showCustomizeDialog = true },
                                        containerColor = cardBg,
                                        contentColor = cfg.accent2,
                                        borderColor = borderCol,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }

                        item { Text(tr("اقتراحات المساعد"), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = textMain) }
                        val tips = buildList {
                            if (expiringCount > 0) add("تنبيه صلاحية: يوجد $expiringCount صنف/أصناف تنتهي خلال 30 يوماً أو منتهية.")
                            if (lowStockCount > 0) add("تنبيه نفاد: يوجد $lowStockCount صنف/أصناف وصلت للحد الأدنى للمخزون.")
                            if (totalRemain > 0) add("متابعة تحصيل: لديك مبالغ متبقية بإجمالي ${fmtMoney(totalRemain, data.profile.currency)} لدى ${customers.count { it.remain > 0 }} عميل.")
                            if (unreadInq > 0) add("رسائل جديدة: لديك $unreadInq استفسار/عرض غير مقروء.")
                            if (data.items.isEmpty()) add("ابدأ بإضافة أول عنصر في «${cfg.list1Title}» ليظهر كتالوجك جاهزاً للمشاركة.")
                            if (data.bookings.isEmpty()) add("سجّل أول طلب في «${cfg.bookingTab}» لتفعيل الدفعات والسندات وكشوف الحساب.")
                        }
                        items(tips) { tip ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(cardBg)
                                    .drawBehind {
                                        drawRect(color = cfg.accent2, topLeft = Offset(size.width - 4.dp.toPx(), 0f), size = Size(4.dp.toPx(), size.height))
                                    }
                                    .padding(start = 12.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
                            ) {
                                Text(tip, style = MaterialTheme.typography.bodySmall, color = textMain)
                            }
                        }

                        item { Text(cfg.upcomingTitle, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = textMain) }
                        if (activeBookings.isEmpty()) {
                            item { Text(tr("لا توجد مواعيد أو طلبات قادمة حالياً."), style = MaterialTheme.typography.bodySmall, color = textMuted) }
                        } else {
                            items(activeBookings.take(5), key = { it.id }) { b ->
                                SectorBookingRow(
                                    booking = b,
                                    currency = data.profile.currency,
                                    accent2 = cfg.accent2,
                                    cardBg = cardBg,
                                    textMain = textMain,
                                    textMuted = textMuted,
                                    borderCol = borderCol,
                                    statuses = effStatuses,
                                    customFields = bookingCustomFields,
                                    onStatusChange = { ns ->
                                        persist(data.copy(bookings = data.bookings.map { if (it.id == b.id) it.copy(status = ns) else it }))
                                    },
                                    onEdit = { editingBooking = b; showBookingDialog = true },
                                    onManagePayments = { paymentTargetBooking = b },
                                    onShare = {
                                        val txt = buildString {
                                            appendLine("$displayBizName — ${cfg.bookingTab}")
                                            appendLine("العميل: ${b.client} ${if (b.phone.isNotBlank()) "(${b.phone})" else ""}")
                                            appendLine("التفاصيل: ${b.title}")
                                            appendLine("الحالة: ${b.status}")
                                            appendLine("المتفق عليه: ${fmtMoney(b.agreed, data.profile.currency)}")
                                            appendLine("المدفوع: ${fmtMoney(b.effectivePaid(), data.profile.currency)}")
                                            appendLine("المتبقي: ${fmtMoney((b.agreed - b.effectivePaid()).coerceAtLeast(0.0), data.profile.currency)}")
                                        }
                                        shareAddonText(context, "تفاصيل طلب ${b.client}", txt)
                                    },
                                    onDelete = { persist(data.copy(bookings = data.bookings.filterNot { it.id == b.id })) },
                                )
                            }
                        }
                    }

                    1 -> {
                        // Catalog Tab (List 1 + List 2 + Category Filters + Edit + Stock + Expiry)
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AlaisaiPillButton(
                                    text = "+ ${cfg.list1Title}",
                                    onClick = { addItemKind = 1; editingItem = null; showItemDialog = true },
                                    containerColor = cfg.accent,
                                    contentColor = Color.White,
                                    borderColor = cfg.accent2.copy(alpha = 0.5f),
                                    modifier = Modifier.weight(1f),
                                )
                                AlaisaiPillButton(
                                    text = "+ ${cfg.list2Title}",
                                    onClick = { addItemKind = 2; editingItem = null; showItemDialog = true },
                                    containerColor = cardBg,
                                    contentColor = cfg.accent2,
                                    borderColor = cfg.accent2.copy(alpha = 0.6f),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        item {
                            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(0 to "الكل", 1 to cfg.list1Title, 2 to cfg.list2Title).forEach { (k, lbl) ->
                                    val sel = catalogListFilter == k
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (sel) cfg.accent else cardBg,
                                        border = BorderStroke(1.dp, if (sel) cfg.accent2 else borderCol),
                                        modifier = Modifier.clickable { catalogListFilter = k; catalogCatFilter = "" },
                                    ) { Text(lbl, color = if (sel) Color.White else textMuted, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)) }
                                }
                            }
                        }
                        val availCats = when (catalogListFilter) {
                            1 -> effList1Cats
                            2 -> effList2Cats
                            else -> (effList1Cats + effList2Cats).distinct()
                        }
                        item {
                            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (catalogCatFilter.isEmpty()) cfg.accent2.copy(alpha = 0.22f) else Color.Transparent,
                                    border = BorderStroke(1.dp, if (catalogCatFilter.isEmpty()) cfg.accent2 else borderCol),
                                    modifier = Modifier.clickable { catalogCatFilter = "" },
                                ) { Text(tr("كل التصنيفات"), color = if (catalogCatFilter.isEmpty()) cfg.accent2 else textMuted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)) }
                                availCats.forEach { cat ->
                                    val sel = catalogCatFilter == cat
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (sel) cfg.accent2.copy(alpha = 0.22f) else Color.Transparent,
                                        border = BorderStroke(1.dp, if (sel) cfg.accent2 else borderCol),
                                        modifier = Modifier.clickable { catalogCatFilter = if (sel) "" else cat },
                                    ) { Text(cat, color = if (sel) cfg.accent2 else textMuted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)) }
                                }
                            }
                        }
                        val filteredItems = data.items.filter {
                            (catalogListFilter == 0 || it.listKind == catalogListFilter) &&
                                (catalogCatFilter.isEmpty() || it.cat == catalogCatFilter) &&
                                (search.isBlank() || it.name.contains(search, ignoreCase = true) || it.note.contains(search, ignoreCase = true) || it.cat.contains(search, ignoreCase = true))
                        }
                        if (filteredItems.isEmpty()) {
                            item { AlaisaiPanel(backgroundColor = cardBg, borderColor = borderCol) { Text(tr("لا توجد عناصر مطابقة."), color = textMuted, style = MaterialTheme.typography.bodyMedium) } }
                        } else {
                            items(filteredItems, key = { it.id }) { item ->
                                val isLow = cfg.hasStock && item.listKind == 1 && item.stock <= item.minStock
                                val isExp = cfg.hasExpiry && item.expiry.isNotBlank() && isExpiryWarning(item.expiry)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(cardBg)
                                        .border(BorderStroke(1.dp, if (isLow || isExp) Color(0xFFFF6B81) else borderCol), RoundedCornerShape(12.dp))
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = textMain)
                                            Text(
                                                listOf(if (item.listKind == 1) cfg.list1Title else cfg.list2Title, item.cat, item.unit)
                                                    .filter { it.isNotBlank() }
                                                    .joinToString(" · "),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = cfg.accent2,
                                            )
                                        }
                                        Text(fmtMoney(item.price, data.profile.currency), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = cfg.accent3)
                                    }
                                    if (isExp) {
                                        Text("${tr("⏳ تنبيه صلاحية:")} ${item.expiry}", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = Color(0xFFFF6B81))
                                    } else if (item.expiry.isNotBlank()) {
                                        Text("${tr("تاريخ الانتهاء:")} ${item.expiry}", style = MaterialTheme.typography.labelSmall, color = textMuted)
                                    }
                                    if (item.note.isNotBlank()) Text(item.note, style = MaterialTheme.typography.bodySmall, color = textMuted)
                                    val cfSummary = itemCustomFields.mapNotNull { f ->
                                        val v = item.cf[f.id]?.trim().orEmpty()
                                        if (v.isEmpty()) null else "${f.name}: $v"
                                    }
                                    if (cfSummary.isNotEmpty()) {
                                        Text(
                                            text = cfSummary.joinToString(" · "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = cfg.accent2,
                                        )
                                    }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        if (cfg.hasStock && item.listKind == 1) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(if (isLow) "${tr("⚠️ المخزون:")} ${item.stock}" else "${tr("المخزون:")} ${item.stock}", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = if (isLow) Color(0xFFFF6B81) else textMuted)
                                                Surface(shape = RoundedCornerShape(6.dp), color = shellBg, modifier = Modifier.clickable { persist(data.copy(items = data.items.map { if (it.id == item.id) it.copy(stock = (it.stock - 1).coerceAtLeast(0)) else it })) }) { Text("−", color = textMain, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)) }
                                                Surface(shape = RoundedCornerShape(6.dp), color = shellBg, modifier = Modifier.clickable { persist(data.copy(items = data.items.map { if (it.id == item.id) it.copy(stock = it.stock + 1) else it })) }) { Text("+", color = textMain, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)) }
                                            }
                                        } else {
                                            Spacer(Modifier.width(1.dp))
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Surface(shape = RoundedCornerShape(8.dp), color = shellBg, border = BorderStroke(1.dp, borderCol), modifier = Modifier.clickable { editingItem = item; addItemKind = item.listKind; showItemDialog = true }) {
                                                Text(tr("تعديل"), color = cfg.accent2, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                                            }
                                            Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFB3134F), modifier = Modifier.clickable { persist(data.copy(items = data.items.filterNot { it.id == item.id })) }) {
                                                Text(tr("حذف"), color = Color.White, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        // Bookings Tab with Status Filter + Payments + Edit + Share
                        item {
                            AlaisaiPillButton(
                                text = "${tr("➕ إضافة جديد")} (${cfg.bookingTab})",
                                onClick = { editingBooking = null; showBookingDialog = true },
                                containerColor = cfg.accent,
                                contentColor = Color.White,
                                borderColor = cfg.accent2.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        item {
                            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                (listOf("") + effStatuses).forEach { st ->
                                    val lbl = if (st.isEmpty()) "الكل" else st
                                    val sel = bookingStatusFilter == st
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (sel) cfg.accent else cardBg,
                                        border = BorderStroke(1.dp, if (sel) cfg.accent2 else borderCol),
                                        modifier = Modifier.clickable { bookingStatusFilter = st },
                                    ) { Text(lbl, color = if (sel) Color.White else textMuted, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)) }
                                }
                            }
                        }
                        val filteredBookings = data.bookings.filter {
                            (bookingStatusFilter.isEmpty() || it.status == bookingStatusFilter) &&
                                (search.isBlank() || it.client.contains(search, ignoreCase = true) || it.title.contains(search, ignoreCase = true) || it.phone.contains(search, ignoreCase = true))
                        }
                        if (filteredBookings.isEmpty()) {
                            item { AlaisaiPanel(backgroundColor = cardBg, borderColor = borderCol) { Text(tr("لا توجد سجلات مطابقة."), color = textMuted, style = MaterialTheme.typography.bodyMedium) } }
                        } else {
                            items(filteredBookings, key = { it.id }) { b ->
                                SectorBookingRow(
                                    booking = b,
                                    currency = data.profile.currency,
                                    accent2 = cfg.accent2,
                                    cardBg = cardBg,
                                    textMain = textMain,
                                    textMuted = textMuted,
                                    borderCol = borderCol,
                                    statuses = effStatuses,
                                    customFields = bookingCustomFields,
                                    onStatusChange = { ns -> persist(data.copy(bookings = data.bookings.map { if (it.id == b.id) it.copy(status = ns) else it })) },
                                    onEdit = { editingBooking = b; showBookingDialog = true },
                                    onManagePayments = { paymentTargetBooking = b },
                                    onShare = {
                                        val txt = buildString {
                                            appendLine("$displayBizName — ${cfg.bookingTab}")
                                            appendLine("العميل: ${b.client} ${if (b.phone.isNotBlank()) "(${b.phone})" else ""}")
                                            appendLine("التفاصيل: ${b.title}")
                                            appendLine("الحالة: ${b.status}")
                                            appendLine("المتفق عليه: ${fmtMoney(b.agreed, data.profile.currency)}")
                                            appendLine("المدفوع: ${fmtMoney(b.effectivePaid(), data.profile.currency)}")
                                            appendLine("المتبقي: ${fmtMoney((b.agreed - b.effectivePaid()).coerceAtLeast(0.0), data.profile.currency)}")
                                        }
                                        shareAddonText(context, "تفاصيل طلب ${b.client}", txt)
                                    },
                                    onDelete = { persist(data.copy(bookings = data.bookings.filterNot { it.id == b.id })) },
                                )
                            }
                        }
                    }

                    3 -> {
                        // Customers Registry & Account Statements (`سجل العملاء وكشف الحساب`)
                        item {
                            Text("${tr("سجل العملاء الموحّد")} (${customers.size})", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = textMain)
                        }
                        if (customers.isEmpty()) {
                            item {
                                AlaisaiPanel(backgroundColor = cardBg, borderColor = borderCol) {
                                    Text("${tr("يُبنى سجل العملاء تلقائياً بمجرد تسجيل طلبات في")} «${cfg.bookingTab}».", color = textMuted, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        } else {
                            items(customers, key = { it.name }) { c ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(cardBg)
                                        .border(BorderStroke(1.dp, if (c.remain > 0) Color(0xFFFF6B81).copy(alpha = 0.55f) else borderCol), RoundedCornerShape(12.dp))
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(c.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = textMain)
                                            Text("${c.count} ${tr("طلبات")}" + if (c.phone.isNotBlank()) " · ${c.phone}" else "", style = MaterialTheme.typography.labelSmall, color = textMuted)
                                        }
                                        AlaisaiPillButton(
                                            text = tr("📤 كشف حساب"),
                                            onClick = {
                                                val stmt = buildString {
                                                    appendLine("كشف حساب عميل — $displayBizName")
                                                    appendLine("العميل: ${c.name}")
                                                    if (c.phone.isNotBlank()) appendLine("الهاتف: ${c.phone}")
                                                    appendLine("التاريخ: ${todayIso()}")
                                                    appendLine("────────────────")
                                                    validBookings.filter { it.client.trim().equals(c.name, ignoreCase = true) }.forEach { b ->
                                                        appendLine("• ${b.title} | المتفق: ${fmtMoney(b.agreed, data.profile.currency)} | المدفوع: ${fmtMoney(b.effectivePaid(), data.profile.currency)}")
                                                    }
                                                    appendLine("────────────────")
                                                    appendLine("الإجمالي: ${fmtMoney(c.agreed, data.profile.currency)}")
                                                    appendLine("المدفوع: ${fmtMoney(c.paid, data.profile.currency)}")
                                                    appendLine("المتبقي: ${fmtMoney(c.remain, data.profile.currency)}")
                                                }
                                                shareAddonText(context, "كشف حساب ${c.name}", stmt)
                                            },
                                            containerColor = cfg.accent,
                                            contentColor = Color.White,
                                            borderColor = cfg.accent2.copy(alpha = 0.5f),
                                        )
                                    }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        LedgerCell("الإجمالي", fmtMoney(c.agreed, data.profile.currency), textMain, textMuted)
                                        LedgerCell("المدفوع", fmtMoney(c.paid, data.profile.currency), Color(0xFF4ADE80), textMuted)
                                        LedgerCell("المتبقي", fmtMoney(c.remain, data.profile.currency), if (c.remain > 0) Color(0xFFFF6B81) else textMain, textMuted)
                                    }
                                }
                            }
                        }
                    }

                    4 -> {
                        // Offers & Inquiries
                        item {
                            AlaisaiPillButton(
                                text = tr("➕ تسجيل عرض أو رسالة"),
                                onClick = { showAddInquiry = true },
                                containerColor = cfg.accent,
                                contentColor = Color.White,
                                borderColor = cfg.accent2.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (data.inquiries.isEmpty()) {
                            item { AlaisaiPanel(backgroundColor = cardBg, borderColor = borderCol) { Text(tr("لا توجد عروض أو رسائل مسجّلة حالياً."), color = textMuted, style = MaterialTheme.typography.bodyMedium) } }
                        } else {
                            items(data.inquiries, key = { it.id }) { inq ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(cardBg)
                                        .border(BorderStroke(1.dp, if (!inq.read) cfg.accent2 else borderCol), RoundedCornerShape(12.dp))
                                        .clickable { persist(data.copy(inquiries = data.inquiries.map { if (it.id == inq.id) it.copy(read = true) else it })) }
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text((if (inq.isOffer) "🏷 " else "💬 ") + inq.sender, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = textMain)
                                        Text("🗑", modifier = Modifier.clickable { persist(data.copy(inquiries = data.inquiries.filterNot { it.id == inq.id })) })
                                    }
                                    Text(inq.text, style = MaterialTheme.typography.bodySmall, color = textMuted)
                                    Text(inq.date, style = MaterialTheme.typography.labelSmall, color = cfg.accent2)
                                }
                            }
                        }
                    }

                    5 -> {
                        // Profile + Activity Kinds + Currency + JSON Export Backup
                        item {
                            var pName by remember(data.profile.businessName) { mutableStateOf(data.profile.businessName) }
                            var pKind by remember(data.profile.kind) { mutableStateOf(data.profile.kind) }
                            var pLic by remember(data.profile.license) { mutableStateOf(data.profile.license) }
                            var pPhone by remember(data.profile.phone) { mutableStateOf(data.profile.phone) }
                            var pAddr by remember(data.profile.address) { mutableStateOf(data.profile.address) }
                            var pCurr by remember(data.profile.currency) { mutableStateOf(data.profile.currency) }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(cardBg)
                                    .border(BorderStroke(1.dp, borderCol), RoundedCornerShape(14.dp))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    AddonAvatarCircle(
                                        name = displayBizName,
                                        avatarDataUrl = localProfile.avatarDataUrl,
                                        emojiFallback = cfg.emoji,
                                        size = 64.dp,
                                        borderColor = cfg.accent2,
                                        bgColor = cfg.accent.copy(alpha = 0.22f),
                                        textColor = cfg.accent2,
                                        modifier = if (showProfileButton) Modifier.clickable(onClick = onOpenProfileSecurity) else Modifier,
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(displayBizName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = textMain)
                                        Text(
                                            text = if (lockEnabled) tr("🔒 الإضافة محمية برمز / كلمة مرور") else tr("🔓 الإضافة بدون رمز قفل"),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (lockEnabled) Color(0xFF4ADE80) else textMuted,
                                        )
                                        if (showProfileButton) {
                                            AlaisaiPillButton(
                                                text = tr("🖼 الصورة / القفل / بيانات التواصل"),
                                                onClick = onOpenProfileSecurity,
                                                containerColor = cfg.accent,
                                                contentColor = Color.White,
                                                borderColor = cfg.accent2.copy(alpha = 0.55f),
                                            )
                                        }
                                    }
                                }
                                HorizontalDivider(color = borderCol)
                                Text(tr("ملف النشاط التجاري"), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = textMain)
                                AlaisaiFieldInput(value = pName, onValueChange = { pName = it }, placeholder = tr("اسم النشاط"))
                                Text(tr("نوع النشاط"), style = MaterialTheme.typography.labelSmall, color = textMuted)
                                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    cfg.kinds.forEach { k ->
                                        val sel = pKind == k
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = if (sel) cfg.accent else shellBg,
                                            border = BorderStroke(1.dp, if (sel) cfg.accent2 else borderCol),
                                            modifier = Modifier.clickable { pKind = k },
                                        ) { Text(k, color = if (sel) Color.White else textMain, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)) }
                                    }
                                }
                                AlaisaiFieldInput(value = pLic, onValueChange = { pLic = it }, placeholder = tr("رقم السجل / الترخيص (اختياري)"))
                                AlaisaiFieldInput(value = pPhone, onValueChange = { pPhone = it }, placeholder = tr("رقم الهاتف"))
                                AlaisaiFieldInput(value = pAddr, onValueChange = { pAddr = it }, placeholder = tr("العنوان"))
                                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("ر.ي", "ر.س", "$", "د.إ", "€").forEach { cur ->
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = if (pCurr == cur) cfg.accent else shellBg,
                                            border = BorderStroke(1.dp, if (pCurr == cur) cfg.accent2 else borderCol),
                                            modifier = Modifier.clickable { pCurr = cur },
                                        ) { Text(cur, color = if (pCurr == cur) Color.White else textMain, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) }
                                    }
                                }
                                AlaisaiPillButton(
                                    text = tr("حفظ البيانات"),
                                    onClick = { persist(data.copy(profile = SectorProfile(pName, pKind, pLic, pPhone, pAddr, pCurr))) },
                                    containerColor = cfg.accent,
                                    contentColor = Color.White,
                                    borderColor = cfg.accent2.copy(alpha = 0.5f),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                HorizontalDivider(color = borderCol)
                                AlaisaiPillButton(
                                    text = tr("🌐 كتالوج HTML"),
                                    onClick = { exportCatalogLauncher.launch("${displayBizName}-catalog.html") },
                                    containerColor = cfg.accent,
                                    contentColor = Color.White,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AlaisaiPillButton(
                                        text = tr("📤 مشاركة الكتالوج"),
                                        onClick = { shareAddonText(context, "كتالوج $displayBizName", buildCatalogShareText()) },
                                        modifier = Modifier.weight(1f),
                                    )
                                    AlaisaiPillButton(
                                        text = tr("💾 تصدير JSON"),
                                        onClick = { shareAddonText(context, "نسخة ${cfg.defaultName}", addonJson.encodeToString(data)) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                AlaisaiPillButton(
                                    text = tr("📥 استيراد نسخة JSON"),
                                    onClick = { showImportJson = true },
                                    containerColor = shellBg,
                                    contentColor = textMain,
                                    borderColor = borderCol,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Text(
                                    text = "${tr("التخزين بلا حد من الإضافة؛ الحد سعة جهازك فقط.")} (${AddonProfileLockStore.formatStorageSize(storageBytes)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = textMuted,
                                )
                            }
                        }
                    }

                    else -> {
                        // Dynamic User-Created Sections / Extra Tabs (`>= 100`)
                        val secIdx = activeTab - 100
                        val section = data.customSections.getOrNull(secIdx)
                        if (section != null) {
                            val secFields = data.customFields[section.id].orEmpty()
                            val secTotal = section.entries.sumOf { it.amount }
                            val secPaid = section.entries.sumOf { it.paid }
                            val secRemain = (secTotal - secPaid).coerceAtLeast(0.0)
                            item {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(cardBg)
                                        .border(BorderStroke(1.dp, borderCol), RoundedCornerShape(14.dp))
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text("${section.emoji} ${section.title}", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = textMain)
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        LedgerCell("الإجمالي", fmtMoney(secTotal, data.profile.currency), textMain, textMuted)
                                        LedgerCell("المدفوع", fmtMoney(secPaid, data.profile.currency), Color(0xFF4ADE80), textMuted)
                                        LedgerCell("المتبقي", fmtMoney(secRemain, data.profile.currency), if (secRemain > 0) Color(0xFFFF6B81) else textMain, textMuted)
                                    }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        AlaisaiPillButton(
                                            text = tr("➕ إضافة سجل"),
                                            onClick = { editingSectionEntryTarget = section to null },
                                            containerColor = cfg.accent,
                                            contentColor = Color.White,
                                            borderColor = cfg.accent2.copy(alpha = 0.5f),
                                            modifier = Modifier.weight(1f),
                                        )
                                        AlaisaiPillButton(
                                            text = tr("📊 عرض الكشف"),
                                            onClick = {
                                                statementsInitialId = "sec_${section.id}"
                                                showStatementsDialog = true
                                            },
                                        )
                                    }
                                }
                            }
                            val filteredEntries = section.entries.filter {
                                search.isBlank() || it.title.contains(search, ignoreCase = true) ||
                                    it.subtitle.contains(search, ignoreCase = true) || it.note.contains(search, ignoreCase = true)
                            }
                            if (filteredEntries.isEmpty()) {
                                item {
                                    AlaisaiPanel(backgroundColor = cardBg, borderColor = borderCol) {
                                        Text(tr("لا توجد سجلات في هذا القسم بعد — اضغط «إضافة سجل» للبدء."), color = textMuted, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            } else {
                                items(filteredEntries, key = { it.id }) { entry ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(cardBg)
                                            .border(BorderStroke(1.dp, borderCol), RoundedCornerShape(12.dp))
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(entry.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = textMain)
                                                val meta = listOf(entry.subtitle, entry.date).filter { it.isNotBlank() }.joinToString(" · ")
                                                if (meta.isNotBlank()) Text(meta, style = MaterialTheme.typography.labelSmall, color = cfg.accent2)
                                            }
                                            if (entry.amount > 0) {
                                                Column(horizontalAlignment = Alignment.End) {
                                                    Text(fmtMoney(entry.amount, data.profile.currency), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = textMain)
                                                    if (entry.remain > 0) Text("${tr("متبقي:")} ${fmtMoney(entry.remain, data.profile.currency)}", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFF6B81))
                                                }
                                            }
                                        }
                                        if (entry.note.isNotBlank()) Text(entry.note, style = MaterialTheme.typography.bodySmall, color = textMuted)
                                        val entryCfSummary = secFields.mapNotNull { f ->
                                            val v = entry.cf[f.id]?.trim().orEmpty()
                                            if (v.isEmpty()) null else "${f.name}: $v"
                                        }
                                        if (entryCfSummary.isNotEmpty()) {
                                            Text(entryCfSummary.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = cfg.accent2)
                                        }
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Surface(shape = RoundedCornerShape(8.dp), color = shellBg, border = BorderStroke(1.dp, borderCol), modifier = Modifier.clickable { editingSectionEntryTarget = section to entry }) {
                                                Text(tr("تعديل"), color = cfg.accent2, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                                            }
                                            Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFB3134F), modifier = Modifier.clickable {
                                                persist(data.copy(customSections = AddonSchemaExtensions.removeSectionEntry(data.customSections, section.id, entry.id)))
                                            }) {
                                                Text(tr("حذف"), color = Color.White, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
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
    }

    if (isWide) {
        Row(modifier = Modifier.fillMaxSize().background(shellBg)) {
            Column(
                modifier = Modifier.width(205.dp).fillMaxHeight().background(cfg.railDark).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                    AddonAvatarCircle(
                        name = displayBizName,
                        avatarDataUrl = localProfile.avatarDataUrl,
                        emojiFallback = cfg.emoji,
                        size = 42.dp,
                        borderColor = cfg.accent2,
                        bgColor = cfg.accent.copy(alpha = 0.25f),
                        textColor = cfg.accent2,
                        modifier = if (showProfileButton) Modifier.clickable(onClick = onOpenProfileSecurity) else Modifier,
                    )
                    Text(displayBizName, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                navItems.forEach { (emoji, label, idx) ->
                    val selected = activeTab == idx
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) cfg.accent.copy(alpha = 0.35f) else Color.Transparent)
                            .border(BorderStroke(1.dp, if (selected) cfg.accent2.copy(alpha = 0.55f) else Color.Transparent), RoundedCornerShape(10.dp))
                            .clickable { activeTab = idx }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(emoji, fontSize = 16.sp)
                        Text(label, color = if (selected) cfg.accent2 else Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            contentBlock(Modifier.weight(1f).fillMaxHeight())
        }
    } else {
        Column(modifier = Modifier.fillMaxSize().background(shellBg)) {
            contentBlock(Modifier.weight(1f).fillMaxWidth())
            HorizontalDivider(color = borderCol, thickness = 1.dp)
            if (navItems.size > 6) {
                Row(
                    modifier = Modifier.fillMaxWidth().background(cardBg).horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    navItems.forEach { (emoji, label, idx) ->
                        val selected = activeTab == idx
                        Column(
                            modifier = Modifier
                                .width(72.dp)
                                .clickable { activeTab = idx }
                                .drawBehind {
                                    if (selected) drawRect(color = cfg.accent2, topLeft = Offset.Zero, size = Size(size.width, 3.dp.toPx()))
                                }
                                .padding(vertical = 8.dp, horizontal = 3.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(emoji, fontSize = 14.sp)
                            Text(label, color = if (selected) cfg.accent2 else textMuted, style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, fontSize = 9.5.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            } else {
                Row(modifier = Modifier.fillMaxWidth().background(cardBg), verticalAlignment = Alignment.CenterVertically) {
                    navItems.forEach { (emoji, label, idx) ->
                        val selected = activeTab == idx
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { activeTab = idx }
                                .drawBehind {
                                    if (selected) drawRect(color = cfg.accent2, topLeft = Offset.Zero, size = Size(size.width, 3.dp.toPx()))
                                }
                                .padding(vertical = 8.dp, horizontal = 1.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(emoji, fontSize = 14.sp)
                            Text(label, color = if (selected) cfg.accent2 else textMuted, style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, fontSize = 9.5.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }

    if (showItemDialog) {
        val base = editingItem
        val listKey = if (addItemKind == 1) AddonSchemaExtensions.KEY_LIST1_CATS else AddonSchemaExtensions.KEY_LIST2_CATS
        val cats = if (addItemKind == 1) effList1Cats else effList2Cats
        var name by remember(base?.id) { mutableStateOf(base?.name.orEmpty()) }
        var cat by remember(base?.id) { mutableStateOf(base?.cat.orEmpty().ifBlank { cats.firstOrNull().orEmpty() }) }
        var unit by remember(base?.id) { mutableStateOf(base?.unit.orEmpty()) }
        var costText by remember(base?.id) { mutableStateOf(base?.cost?.takeIf { it > 0 }?.toString().orEmpty()) }
        var priceText by remember(base?.id) { mutableStateOf(base?.price?.takeIf { it > 0 }?.toString().orEmpty()) }
        var stockText by remember(base?.id) { mutableStateOf((base?.stock ?: 5).toString()) }
        var minText by remember(base?.id) { mutableStateOf((base?.minStock ?: 2).toString()) }
        var expiry by remember(base?.id) { mutableStateOf(base?.expiry.orEmpty()) }
        var note by remember(base?.id) { mutableStateOf(base?.note.orEmpty()) }
        var itemCf by remember(base?.id) { mutableStateOf(base?.cf.orEmpty()) }

        AddonScrollDialog(onDismiss = { showItemDialog = false }) {
            Text(
                text = if (base != null) "تعديل ${base.name}" else if (addItemKind == 1) "إضافة إلى ${cfg.list1Title}" else "إضافة إلى ${cfg.list2Title}",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = g.text,
            )
            AlaisaiFieldInput(name, { name = it }, "الاسم")
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(tr("التصنيف"), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = g.muted)
                Surface(shape = RoundedCornerShape(7.dp), color = g.panel2, border = BorderStroke(1.dp, g.border), modifier = Modifier.clickable { activeListManagerKey = listKey }) {
                    Text("⚙️ ${tr("إدارة")}", color = g.accent, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                }
            }
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                cats.forEach { c ->
                    val sel = cat == c
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (sel) cfg.accent else g.glass,
                        border = BorderStroke(1.dp, if (sel) cfg.accent2 else g.border),
                        modifier = Modifier.clickable { cat = c },
                    ) { Text(c, color = if (sel) Color.White else g.text, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)) }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(tr("الوحدة"), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = g.muted)
                Surface(shape = RoundedCornerShape(7.dp), color = g.panel2, border = BorderStroke(1.dp, g.border), modifier = Modifier.clickable { activeListManagerKey = AddonSchemaExtensions.KEY_UNITS }) {
                    Text("⚙️ ${tr("إدارة")}", color = g.accent, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                }
            }
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                effUnits.forEach { u ->
                    val sel = unit == u
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (sel) cfg.accent else g.glass,
                        border = BorderStroke(1.dp, if (sel) cfg.accent2 else g.border),
                        modifier = Modifier.clickable { unit = u },
                    ) { Text(u, color = if (sel) Color.White else g.text, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) }
                }
            }
            AlaisaiFieldInput(unit, { unit = it }, "الوحدة (قطعة / علبة / خدمة...)")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AlaisaiFieldInput(costText, { costText = it }, "التكلفة", modifier = Modifier.weight(1f))
                AlaisaiFieldInput(priceText, { priceText = it }, "السعر (${data.profile.currency})", modifier = Modifier.weight(1f))
            }
            if (cfg.hasStock && addItemKind == 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AlaisaiFieldInput(stockText, { stockText = it }, "المخزون", modifier = Modifier.weight(1f))
                    AlaisaiFieldInput(minText, { minText = it }, "حد النفاد", modifier = Modifier.weight(1f))
                }
            }
            if (cfg.hasExpiry && addItemKind == 1) {
                AlaisaiFieldInput(expiry, { expiry = it }, "تاريخ الانتهاء (YYYY-MM-DD)")
            }
            AlaisaiFieldInput(note, { note = it }, "وصف / ملاحظات", singleLine = false, minLines = 2)
            AddonDynamicCustomFieldsEditor(fields = itemCustomFields, values = itemCf, onChange = { itemCf = it })
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AlaisaiPillButton(
                    text = tr("حفظ"),
                    enabled = name.isNotBlank(),
                    onClick = {
                        val saved = (base ?: SectorItem(name = name.trim(), listKind = addItemKind)).copy(
                            name = name.trim(),
                            cat = cat,
                            unit = unit.trim(),
                            cost = costText.toDoubleOrNull() ?: 0.0,
                            price = priceText.toDoubleOrNull() ?: 0.0,
                            stock = stockText.toIntOrNull() ?: 1,
                            minStock = minText.toIntOrNull() ?: 2,
                            expiry = expiry.trim(),
                            listKind = addItemKind,
                            note = note.trim(),
                            cf = itemCf,
                        )
                        val next = if (base != null) data.items.map { if (it.id == base.id) saved else it } else listOf(saved) + data.items
                        persist(data.copy(items = next))
                        showItemDialog = false
                        editingItem = null
                    },
                    containerColor = cfg.accent,
                    contentColor = Color.White,
                    modifier = Modifier.weight(1f),
                )
                AlaisaiPillButton("إلغاء", onClick = { showItemDialog = false; editingItem = null })
            }
        }
    }

    if (showBookingDialog) {
        val base = editingBooking
        var client by remember(base?.id) { mutableStateOf(base?.client.orEmpty()) }
        var phone by remember(base?.id) { mutableStateOf(base?.phone.orEmpty()) }
        var title by remember(base?.id) { mutableStateOf(base?.title.orEmpty()) }
        var due by remember(base?.id) { mutableStateOf(base?.dueDate.orEmpty()) }
        var agreedText by remember(base?.id) { mutableStateOf(base?.agreed?.takeIf { it > 0 }?.toString().orEmpty()) }
        var initPaidText by remember(base?.id) { mutableStateOf(base?.paid?.takeIf { it > 0 }?.toString().orEmpty()) }
        var status by remember(base?.id) { mutableStateOf(base?.status.orEmpty().ifBlank { effStatuses.firstOrNull() ?: "جديد" }) }
        var note by remember(base?.id) { mutableStateOf(base?.note.orEmpty()) }
        var bCf by remember(base?.id) { mutableStateOf(base?.cf.orEmpty()) }

        AddonScrollDialog(onDismiss = { showBookingDialog = false }) {
            Text(
                text = if (base != null) "تعديل طلب ${base.client}" else "إضافة ${cfg.bookingTab}",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = g.text,
            )
            AlaisaiFieldInput(client, { client = it }, "اسم العميل")
            AlaisaiFieldInput(phone, { phone = it }, "رقم الهاتف (اختياري)")
            AlaisaiFieldInput(title, { title = it }, "التفاصيل / الخدمة")
            AlaisaiFieldInput(due, { due = it }, "التاريخ / الموعد (YYYY-MM-DD)")
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(tr("الحالة"), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = g.muted)
                Surface(shape = RoundedCornerShape(7.dp), color = g.panel2, border = BorderStroke(1.dp, g.border), modifier = Modifier.clickable { activeListManagerKey = AddonSchemaExtensions.KEY_STATUSES }) {
                    Text("⚙️ ${tr("إدارة")}", color = g.accent, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                }
            }
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                effStatuses.forEach { st ->
                    val sel = status == st
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (sel) cfg.accent else g.glass,
                        border = BorderStroke(1.dp, if (sel) cfg.accent2 else g.border),
                        modifier = Modifier.clickable { status = st },
                    ) { Text(st, color = if (sel) Color.White else g.text, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)) }
                }
            }
            AlaisaiFieldInput(agreedText, { agreedText = it }, "المتفق عليه (${data.profile.currency})")
            if (base == null || base.payments.isEmpty()) {
                AlaisaiFieldInput(initPaidText, { initPaidText = it }, "دفعة أولى (${data.profile.currency})")
            }
            AlaisaiFieldInput(note, { note = it }, "ملاحظات", singleLine = false, minLines = 2)
            AddonDynamicCustomFieldsEditor(fields = bookingCustomFields, values = bCf, onChange = { bCf = it })
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AlaisaiPillButton(
                    text = tr("حفظ"),
                    enabled = client.isNotBlank() && title.isNotBlank(),
                    onClick = {
                        val initPaid = initPaidText.toDoubleOrNull() ?: 0.0
                        val saved = if (base != null) {
                            base.copy(
                                client = client.trim(),
                                phone = phone.trim(),
                                title = title.trim(),
                                dueDate = due.trim(),
                                agreed = agreedText.toDoubleOrNull() ?: 0.0,
                                paid = if (base.payments.isEmpty()) initPaid else base.paid,
                                status = status,
                                note = note.trim(),
                                cf = bCf,
                            )
                        } else {
                            SectorBooking(
                                client = client.trim(),
                                phone = phone.trim(),
                                title = title.trim(),
                                dueDate = due.trim(),
                                agreed = agreedText.toDoubleOrNull() ?: 0.0,
                                paid = initPaid,
                                payments = if (initPaid > 0) listOf(SectorPayment(amount = initPaid, note = "دفعة أولى")) else emptyList(),
                                status = status,
                                note = note.trim(),
                                cf = bCf,
                            )
                        }
                        val next = if (base != null) data.bookings.map { if (it.id == base.id) saved else it } else listOf(saved) + data.bookings
                        persist(data.copy(bookings = next))
                        showBookingDialog = false
                        editingBooking = null
                    },
                    containerColor = cfg.accent,
                    contentColor = Color.White,
                    modifier = Modifier.weight(1f),
                )
                AlaisaiPillButton("إلغاء", onClick = { showBookingDialog = false; editingBooking = null })
            }
        }
    }

    paymentTargetBooking?.let { currentTarget ->
        val fresh = data.bookings.firstOrNull { it.id == currentTarget.id } ?: currentTarget
        var amtText by remember { mutableStateOf("") }
        var method by remember { mutableStateOf("نقداً") }
        var pNote by remember { mutableStateOf("") }

        AddonScrollDialog(onDismiss = { paymentTargetBooking = null }) {
            Text("${tr("🧾 دفعات وسندات:")} ${fresh.client}", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
            Text(
                "المتفق: ${fmtMoney(fresh.agreed, data.profile.currency)} · المدفوع: ${fmtMoney(fresh.effectivePaid(), data.profile.currency)} · المتبقي: ${fmtMoney((fresh.agreed - fresh.effectivePaid()).coerceAtLeast(0.0), data.profile.currency)}",
                style = MaterialTheme.typography.labelSmall,
                color = g.accent,
            )
            fresh.payments.forEach { p ->
                AlaisaiPanel(contentPadding = 10.dp) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${fmtMoney(p.amount, data.profile.currency)} (${p.method})", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = g.success)
                            Text("${p.date}" + if (p.note.isNotBlank()) " · ${p.note}" else "", style = MaterialTheme.typography.labelSmall, color = g.muted)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "📤 سند",
                                color = g.accent,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                modifier = Modifier.clickable {
                                    val receipt = buildString {
                                        appendLine("سند قبض — $displayBizName")
                                        appendLine("التاريخ: ${p.date}")
                                        appendLine("استلمنا من: ${fresh.client}")
                                        appendLine("مبلغاً وقدره: ${fmtMoney(p.amount, data.profile.currency)}")
                                        appendLine("طريقة الدفع: ${p.method}")
                                        appendLine("وذلك مقابل: ${fresh.title}")
                                        if (p.note.isNotBlank()) appendLine("ملاحظة: ${p.note}")
                                    }
                                    shareAddonText(context, "سند قبض ${fresh.client}", receipt)
                                },
                            )
                            Text(
                                "🗑",
                                modifier = Modifier.clickable {
                                    val nextPayments = fresh.payments.filterNot { it.id == p.id }
                                    persist(data.copy(bookings = data.bookings.map { if (it.id == fresh.id) it.copy(payments = nextPayments, paid = nextPayments.sumOf { x -> x.amount }) else it }))
                                },
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = g.border)
            AlaisaiFieldInput(amtText, { amtText = it }, "مبلغ الدفعة (${data.profile.currency})")
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(tr("طريقة الدفع"), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = g.muted)
                Surface(shape = RoundedCornerShape(7.dp), color = g.panel2, border = BorderStroke(1.dp, g.border), modifier = Modifier.clickable { activeListManagerKey = AddonSchemaExtensions.KEY_PAYMENT_METHODS }) {
                    Text("⚙️ ${tr("إدارة")}", color = g.accent, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                }
            }
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                effPaymentMethods.forEach { m ->
                    val sel = method == m
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (sel) cfg.accent else g.glass,
                        border = BorderStroke(1.dp, if (sel) cfg.accent2 else g.border),
                        modifier = Modifier.clickable { method = m },
                    ) { Text(m, color = if (sel) Color.White else g.text, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)) }
                }
            }
            AlaisaiFieldInput(pNote, { pNote = it }, "ملاحظة / رقم حوالة (اختياري)")
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AlaisaiPillButton(
                    text = tr("تسجيل الدفعة"),
                    enabled = (amtText.toDoubleOrNull() ?: 0.0) > 0,
                    onClick = {
                        val amt = amtText.toDoubleOrNull() ?: 0.0
                        val np = SectorPayment(amount = amt, method = method, note = pNote.trim())
                        val nextPayments = fresh.payments + np
                        persist(data.copy(bookings = data.bookings.map { if (it.id == fresh.id) it.copy(payments = nextPayments, paid = nextPayments.sumOf { x -> x.amount }) else it }))
                        amtText = ""
                        pNote = ""
                    },
                    containerColor = cfg.accent,
                    contentColor = Color.White,
                    modifier = Modifier.weight(1f),
                )
                AlaisaiPillButton("إغلاق", onClick = { paymentTargetBooking = null })
            }
        }
    }

    if (showAddInquiry) {
        var sender by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        var isOffer by remember { mutableStateOf(false) }
        AddonScrollDialog(onDismiss = { showAddInquiry = false }) {
            Text(tr("إضافة عرض أو رسالة"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AlaisaiPillButton("💬 رسالة", { isOffer = false }, Modifier.weight(1f), if (!isOffer) cfg.accent else g.glass, if (!isOffer) Color.White else g.text)
                AlaisaiPillButton("🏷 عرض", { isOffer = true }, Modifier.weight(1f), if (isOffer) cfg.accent else g.glass, if (isOffer) Color.White else g.text)
            }
            AlaisaiFieldInput(sender, { sender = it }, "المرسل / عنوان العرض")
            AlaisaiFieldInput(body, { body = it }, "المحتوى", singleLine = false, minLines = 2)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AlaisaiPillButton(
                    text = tr("حفظ"),
                    enabled = sender.isNotBlank() && body.isNotBlank(),
                    onClick = {
                        persist(data.copy(inquiries = listOf(SectorInquiry(sender = sender.trim(), text = body.trim(), isOffer = isOffer)) + data.inquiries))
                        showAddInquiry = false
                    },
                    containerColor = cfg.accent,
                    contentColor = Color.White,
                    modifier = Modifier.weight(1f),
                )
                AlaisaiPillButton("إلغاء", onClick = { showAddInquiry = false })
            }
        }
    }

    if (showImportJson) {
        var rawJson by remember { mutableStateOf("") }
        var importError by remember { mutableStateOf<String?>(null) }
        AddonScrollDialog(onDismiss = { showImportJson = false }) {
            Text("${tr("استيراد نسخة JSON")} (${cfg.defaultName})", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
            Text(tr("الصق نص النسخة الاحتياطية المصدّرة مسبقاً لاستعادة الكتالوج والطلبات والملف الشخصي."), style = MaterialTheme.typography.bodySmall, color = g.muted)
            AlaisaiFieldInput(rawJson, { rawJson = it; importError = null }, "محتوى JSON...", singleLine = false, minLines = 5)
            importError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = g.danger) }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AlaisaiPillButton(
                    text = tr("استيراد واستبدال"),
                    enabled = rawJson.isNotBlank(),
                    onClick = {
                        val parsed = runCatching { addonJson.decodeFromString<SectorState>(rawJson.trim()) }
                        parsed.onSuccess { restored ->
                            persist(restored)
                            showImportJson = false
                        }.onFailure {
                            importError = "تعذّر قراءة ملف JSON — تأكد أنه نسخة صادرة من هذه الإضافة."
                        }
                    },
                    containerColor = cfg.accent,
                    contentColor = Color.White,
                    modifier = Modifier.weight(1f),
                )
                AlaisaiPillButton("إلغاء", onClick = { showImportJson = false })
            }
        }
    }

    if (showStatementsDialog) {
        val cur = data.profile.currency
        val itemHeaders = listOf("#", "الاسم", "القائمة", "التصنيف", "الوحدة", "التكلفة", "السعر") +
            (if (cfg.hasStock) listOf("المخزون") else emptyList()) +
            itemCustomFields.map { it.name } + listOf("ملاحظات")
        val itemRows = data.items.mapIndexed { idx, it ->
            listOf(
                (idx + 1).toString(),
                it.name,
                if (it.listKind == 1) cfg.list1Title else cfg.list2Title,
                it.cat,
                it.unit,
                fmtMoney(it.cost, cur),
                fmtMoney(it.price, cur),
            ) + (if (cfg.hasStock) listOf(it.stock.toString()) else emptyList()) +
                itemCustomFields.map { f -> it.cf[f.id].orEmpty() } + listOf(it.note)
        }
        val itemTotals = listOf(
            "",
            "الإجمالي",
            "${data.items.size} عنصر",
            "",
            "",
            fmtMoney(data.items.sumOf { it.cost }, cur),
            fmtMoney(data.items.sumOf { it.price }, cur),
        ) + (if (cfg.hasStock) listOf(data.items.sumOf { it.stock }.toString()) else emptyList()) +
            itemCustomFields.map { "" } + listOf("")

        val bookingHeaders = listOf("#", "العميل", "الهاتف", "التفاصيل", "التاريخ", "الحالة", "المتفق", "المدفوع", "المتبقي") +
            bookingCustomFields.map { it.name } + listOf("ملاحظات")
        val bookingRows = data.bookings.mapIndexed { idx, b ->
            val p = b.effectivePaid()
            val r = (b.agreed - p).coerceAtLeast(0.0)
            listOf(
                (idx + 1).toString(),
                b.client,
                b.phone,
                b.title,
                b.dueDate,
                b.status,
                fmtMoney(b.agreed, cur),
                fmtMoney(p, cur),
                fmtMoney(r, cur),
            ) + bookingCustomFields.map { f -> b.cf[f.id].orEmpty() } + listOf(b.note)
        }
        val bookingTotals = listOf(
            "",
            "الإجمالي",
            "",
            "${data.bookings.size} طلب",
            "",
            "",
            fmtMoney(totalAgreed, cur),
            fmtMoney(totalPaid, cur),
            fmtMoney(totalRemain, cur),
        ) + bookingCustomFields.map { "" } + listOf("")

        val custHeaders = listOf("#", "العميل", "الهاتف", "الطلبات", "المتفق عليه", "المدفوع", "المتبقي")
        val custRows = customers.mapIndexed { idx, c ->
            listOf(
                (idx + 1).toString(),
                c.name,
                c.phone,
                c.count.toString(),
                fmtMoney(c.agreed, cur),
                fmtMoney(c.paid, cur),
                fmtMoney(c.remain, cur),
            )
        }
        val custTotals = listOf(
            "",
            "الإجمالي",
            "",
            customers.sumOf { it.count }.toString(),
            fmtMoney(customers.sumOf { it.agreed }, cur),
            fmtMoney(customers.sumOf { it.paid }, cur),
            fmtMoney(customers.sumOf { it.remain }, cur),
        )

        val summaryRows = buildList {
            add(listOf("1", "عدد الأصناف والخدمات", data.items.size.toString()))
            add(listOf("2", "عدد العملاء المسجّلين", customers.size.toString()))
            add(listOf("3", "عدد ${cfg.bookingTab}", data.bookings.size.toString()))
            add(listOf("4", "إجمالي المتفق عليه", fmtMoney(totalAgreed, cur)))
            add(listOf("5", "إجمالي المقبوض من العملاء", fmtMoney(totalPaid, cur)))
            add(listOf("6", "إجمالي المتبقي عند العملاء", fmtMoney(totalRemain, cur)))
            add(listOf("7", "المحصّل هذا الشهر", fmtMoney(monthCollected, cur)))
            data.customSections.forEachIndexed { idx, sec ->
                add(listOf((8 + idx).toString(), "${sec.emoji} ${sec.title} (${sec.entries.size})", fmtMoney(sec.entries.sumOf { it.amount }, cur)))
            }
        }

        val customSheets = data.customSections.map { sec ->
            val secFields = data.customFields[sec.id].orEmpty()
            val secHeaders = listOf("#", "البيان", "الجهة/التصنيف", "التاريخ", "المبلغ", "المدفوع", "المتبقي") +
                secFields.map { it.name } + listOf("ملاحظات")
            val secRows = sec.entries.mapIndexed { idx, e ->
                listOf(
                    (idx + 1).toString(),
                    e.title,
                    e.subtitle,
                    e.date,
                    fmtMoney(e.amount, cur),
                    fmtMoney(e.paid, cur),
                    fmtMoney(e.remain, cur),
                ) + secFields.map { f -> e.cf[f.id].orEmpty() } + listOf(e.note)
            }
            val totAmt = sec.entries.sumOf { it.amount }
            val totPd = sec.entries.sumOf { it.paid }
            val totRem = (totAmt - totPd).coerceAtLeast(0.0)
            val secTotals = listOf("", "الإجمالي", "${sec.entries.size} سجل", "", fmtMoney(totAmt, cur), fmtMoney(totPd, cur), fmtMoney(totRem, cur)) +
                secFields.map { "" } + listOf("")
            AddonStatementSheet(
                id = "sec_${sec.id}",
                title = sec.title,
                emoji = sec.emoji,
                headers = secHeaders,
                rows = secRows,
                totalsRow = secTotals,
                numericPositiveCols = setOf(5),
                numericDangerCols = setOf(6),
            )
        }

        val allSheets = listOf(
            AddonStatementSheet(
                id = "items",
                title = "كشف الأصناف",
                emoji = "📦",
                headers = itemHeaders,
                rows = itemRows,
                totalsRow = itemTotals,
                numericPositiveCols = setOf(6),
            ),
            AddonStatementSheet(
                id = "bookings",
                title = "كشف ${cfg.bookingTab}",
                emoji = "📋",
                headers = bookingHeaders,
                rows = bookingRows,
                totalsRow = bookingTotals,
                numericPositiveCols = setOf(7),
                numericDangerCols = setOf(8),
            ),
            AddonStatementSheet(
                id = "customers",
                title = "كشف العملاء",
                emoji = "👥",
                headers = custHeaders,
                rows = custRows,
                totalsRow = custTotals,
                numericPositiveCols = setOf(5),
                numericDangerCols = setOf(6),
            ),
            AddonStatementSheet(
                id = "summary",
                title = "التقرير العام",
                emoji = "📊",
                headers = listOf("#", "البند", "القيمة"),
                columnWidths = listOf(42.dp, 200.dp, 130.dp),
                rows = summaryRows,
            ),
        ) + customSheets

        AddonStatementsDialog(
            businessName = displayBizName,
            accentColor = cfg.accent,
            sheets = allSheets,
            initialSheetId = statementsInitialId,
            onExportHtml = { sheet ->
                pendingHtmlExportSheet = sheet
                exportStatementLauncher.launch("${displayBizName}-${sheet.id}.html")
            },
            onToast = onToast,
            onDismiss = { showStatementsDialog = false },
        )
    }

    if (showCustomizeDialog) {
        val listDefs = listOf(
            Triple(AddonSchemaExtensions.KEY_LIST1_CATS, "تصنيفات ${cfg.list1Title}", effList1Cats),
            Triple(AddonSchemaExtensions.KEY_LIST2_CATS, "تصنيفات ${cfg.list2Title}", effList2Cats),
            Triple(AddonSchemaExtensions.KEY_STATUSES, "حالات ${cfg.bookingTab}", effStatuses),
            Triple(AddonSchemaExtensions.KEY_PAYMENT_METHODS, "طرق الدفع", effPaymentMethods),
            Triple(AddonSchemaExtensions.KEY_UNITS, "وحدات القياس", effUnits),
        )
        val modDefs = listOf(
            AddonSchemaExtensions.MODULE_ITEMS to "📦 الأصناف والكتالوج",
            AddonSchemaExtensions.MODULE_BOOKINGS to "📋 ${cfg.bookingTab}",
        )
        AddonCustomizeDialog(
            accentColor = cfg.accent,
            listDefs = listDefs,
            moduleDefs = modDefs,
            customFields = data.customFields,
            customSections = data.customSections,
            onOpenListManager = { key -> activeListManagerKey = key },
            onAddCustomField = { mod, name, type ->
                persist(data.copy(customFields = AddonSchemaExtensions.addCustomField(data.customFields, mod, name, type)))
            },
            onRenameCustomField = { mod, fieldId, newName ->
                persist(data.copy(customFields = AddonSchemaExtensions.renameCustomField(data.customFields, mod, fieldId, newName)))
            },
            onDeleteCustomField = { mod, fieldId ->
                persist(data.copy(customFields = AddonSchemaExtensions.removeCustomField(data.customFields, mod, fieldId)))
            },
            onAddSection = { title, emoji ->
                persist(data.copy(customSections = AddonSchemaExtensions.addCustomSection(data.customSections, title, emoji)))
            },
            onRenameSection = { id, title, emoji ->
                persist(data.copy(customSections = AddonSchemaExtensions.renameCustomSection(data.customSections, id, title, emoji)))
            },
            onDeleteSection = { id ->
                val nextSecs = AddonSchemaExtensions.removeCustomSection(data.customSections, id)
                if (activeTab >= 100) activeTab = 0
                persist(data.copy(customSections = nextSecs))
            },
            onOpenSection = { id ->
                val idx = data.customSections.indexOfFirst { it.id == id }
                if (idx >= 0) activeTab = 100 + idx
            },
            onDismiss = { showCustomizeDialog = false },
        )
    }

    activeListManagerKey?.let { key ->
        val (title, defaults) = when (key) {
            AddonSchemaExtensions.KEY_LIST1_CATS -> "تصنيفات ${cfg.list1Title}" to cfg.list1Cats
            AddonSchemaExtensions.KEY_LIST2_CATS -> "تصنيفات ${cfg.list2Title}" to cfg.list2Cats
            AddonSchemaExtensions.KEY_STATUSES -> "حالات ${cfg.bookingTab}" to cfg.statuses
            AddonSchemaExtensions.KEY_PAYMENT_METHODS -> "طرق الدفع" to AddonSchemaExtensions.DEFAULT_PAYMENT_METHODS
            else -> "وحدات القياس" to AddonSchemaExtensions.DEFAULT_UNITS
        }
        val items = AddonSchemaExtensions.effectiveList(data.customLists, key, defaults)
        AddonListManagerDialog(
            title = title,
            items = items,
            onAdd = { v -> persist(data.copy(customLists = AddonSchemaExtensions.addListItem(data.customLists, key, defaults, v))) },
            onRename = { idx, v -> persist(data.copy(customLists = AddonSchemaExtensions.renameListItem(data.customLists, key, defaults, idx, v))) },
            onDelete = { idx -> persist(data.copy(customLists = AddonSchemaExtensions.removeListItem(data.customLists, key, defaults, idx))) },
            onResetDefaults = { persist(data.copy(customLists = data.customLists - key)) },
            onDismiss = { activeListManagerKey = null },
        )
    }

    editingSectionEntryTarget?.let { (sec, entry) ->
        val freshSec = data.customSections.firstOrNull { it.id == sec.id } ?: sec
        AddonCustomSectionEntryDialog(
            section = freshSec,
            currency = data.profile.currency,
            accentColor = cfg.accent,
            customFields = data.customFields[freshSec.id].orEmpty(),
            editingEntry = entry,
            onSave = { saved ->
                persist(data.copy(customSections = AddonSchemaExtensions.upsertSectionEntry(data.customSections, freshSec.id, saved)))
                editingSectionEntryTarget = null
            },
            onDismiss = { editingSectionEntryTarget = null },
        )
    }
}

@Composable
private fun SectorBookingRow(
    booking: SectorBooking,
    currency: String,
    accent2: Color,
    cardBg: Color,
    textMain: Color,
    textMuted: Color,
    borderCol: Color,
    statuses: List<String>,
    customFields: List<AddonCustomField> = emptyList(),
    onStatusChange: (String) -> Unit,
    onEdit: () -> Unit,
    onManagePayments: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val paidVal = booking.effectivePaid()
    val remain = (booking.agreed - paidVal).coerceAtLeast(0.0)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(cardBg)
            .border(BorderStroke(1.dp, borderCol), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(booking.client, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = textMain)
                Text(booking.title, style = MaterialTheme.typography.bodySmall, color = textMuted)
                if (booking.dueDate.isNotBlank()) Text("📅 ${booking.dueDate}", style = MaterialTheme.typography.labelSmall, color = accent2)
                val cfLine = customFields.mapNotNull { f ->
                    val v = booking.cf[f.id]?.trim().orEmpty()
                    if (v.isEmpty()) null else "${f.name}: $v"
                }.joinToString(" · ")
                if (cfLine.isNotBlank()) Text(cfLine, style = MaterialTheme.typography.labelSmall, color = accent2)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(fmtMoney(booking.agreed, currency), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = textMain)
                if (remain > 0) Text("${tr("متبقي:")} ${fmtMoney(remain, currency)}", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFF6B81))
                else Text(tr("مدفوع بالكامل"), style = MaterialTheme.typography.labelSmall, color = Color(0xFF4ADE80))
            }
        }
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            statuses.forEach { st ->
                val active = booking.status == st
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (active) accent2.copy(alpha = 0.22f) else Color.Transparent,
                    border = BorderStroke(1.dp, if (active) accent2 else borderCol),
                    modifier = Modifier.clickable { onStatusChange(st) },
                ) { Text(st, color = if (active) accent2 else textMuted, style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (active) FontWeight.Bold else FontWeight.Normal), modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)) }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(8.dp), color = accent2.copy(alpha = 0.16f), border = BorderStroke(1.dp, accent2.copy(alpha = 0.5f)), modifier = Modifier.clickable(onClick = onManagePayments)) {
                Text("${tr("🧾 الدفعات")} (${booking.payments.size})", color = accent2, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
            }
            Surface(shape = RoundedCornerShape(8.dp), color = Color.Transparent, border = BorderStroke(1.dp, borderCol), modifier = Modifier.clickable(onClick = onEdit)) {
                Text(tr("تعديل"), color = textMain, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
            }
            Surface(shape = RoundedCornerShape(8.dp), color = Color.Transparent, border = BorderStroke(1.dp, borderCol), modifier = Modifier.clickable(onClick = onShare)) {
                Text(tr("📤 مشاركة"), color = textMain, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
            }
            Spacer(Modifier.weight(1f))
            Text("🗑", modifier = Modifier.clickable(onClick = onDelete).padding(horizontal = 4.dp))
        }
    }
}
