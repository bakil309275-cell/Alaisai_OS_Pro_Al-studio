package io.github.bakil309275.alaisai.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.bakil309275.alaisai.core.design.util.tr
import io.github.bakil309275.alaisai.feature.addons.QuickBrowserCategory
import io.github.bakil309275.alaisai.feature.addons.QuickBrowserHelper
import io.github.bakil309275.alaisai.feature.addons.QuickBrowserSite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private val QbBackdrop = Color(0xFF0F0F1A)
private val QbGradStart = Color(0xFF1A1A2E)
private val QbGradEnd = Color(0xFF16213E)
private val QbCyan = Color(0xFF4CC9F0)
private val QbPink = Color(0xFFF72585)
private val QbMuted = Color(0xFF94A3B8)
private val QbModalBg = Color(0xFF1E1E2F)
private val QbDanger = Color(0xFFFF6B6B)
private val QbWarnBg = Color(0x1AEAB308)
private val QbWarnBorder = Color(0x4DEAB308)
private val QbWarnText = Color(0xFFFDE047)
private val QbGreenStart = Color(0xFF10B981)
private val QbGreenEnd = Color(0xFF059669)

private val QbColorSwatches = listOf(
    "#4cc9f0", "#10a37f", "#1a73e8", "#2D5BFF", "#d97757",
    "#34A853", "#F58025", "#F24E1E", "#E4405F", "#FF0000",
    "#7209b7", "#f72585", "#FAB915", "#00C7B7", "#181717", "#ffffff",
)

private fun parseQbColor(hex: String, fallback: Color = QbCyan): Color = runCatching {
    val clean = hex.trim().removePrefix("#")
    val v = clean.toLong(16)
    when (clean.length) {
        6 -> Color(0xFF000000L or v)
        8 -> Color(v)
        else -> fallback
    }
}.getOrDefault(fallback)

private fun quickBrowserBadgeText(site: QuickBrowserSite): String = when (site.iconKey.lowercase(Locale.US)) {
    "chatgpt" -> "AI"
    "gemini" -> "✦"
    "deepseek" -> "DS"
    "claude" -> "✳"
    "google" -> "G"
    "drive" -> "▲"
    "earth" -> "🌍"
    "vscode" -> "</>"
    "stack" -> "SO"
    "mdn" -> "M"
    "w3s" -> "W3"
    "github" -> "GH"
    "figma" -> "Fg"
    "unity" -> "U"
    "unreal" -> "UE"
    "godot" -> "Gd"
    "blender" -> "Bl"
    "netlify" -> "N"
    "vercel" -> "▲"
    "youtube" -> "▶"
    "facebook" -> "f"
    "whatsapp" -> "W"
    "instagram" -> "IG"
    "tiktok" -> "♪"
    "x" -> "𝕏"
    "bbc" -> "BBC"
    "aljazeera" -> "AJ"
    "dashboard" -> "⊞"
    "server" -> "⛁"
    "vite" -> "⚡"
    else -> site.nameEn.trim().take(2).uppercase(Locale.US).ifEmpty { "🌐" }
}

/**
 * Exact native parity port of `reference/Alaisai_OS_Pro_v2.33.2/addons/المتصفح السريع بوابة المحترفين/`
 * (`index.html` + `main.js`): 9 categories, 30 developer/designer sites, 3-column colored grid,
 * search, full category management, shortcut CRUD with custom icon picker, local server warning,
 * HTML export/share, and persistent storage (`quickBrowserData_v7`).
 */
@Composable
internal fun QuickBrowserAddonWindow(
    onToast: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var categories by remember {
        mutableStateOf(loadAddonData(context, QuickBrowserHelper.STORAGE_KEY, QuickBrowserHelper.DEFAULT_CATEGORIES))
    }
    var search by remember { mutableStateOf("") }
    var showCategoryManager by remember { mutableStateOf(false) }
    var managedCategoryId by remember { mutableStateOf<String?>(null) }

    // Inline category add / rename dialog (never uses window.prompt)
    var showCategoryInputDialog by remember { mutableStateOf(false) }
    var editingCategoryIndex by remember { mutableStateOf<Int?>(null) }
    var categoryNameDraft by remember { mutableStateOf("") }

    // Add / Edit shortcut dialog
    var showShortcutDialog by remember { mutableStateOf(false) }
    var shortcutCategoryId by remember { mutableStateOf<String?>(null) }
    var editingSiteIndex by remember { mutableStateOf<Int?>(null) }
    var draftUrl by remember { mutableStateOf("https://") }
    var draftNameEn by remember { mutableStateOf("") }
    var draftNameAr by remember { mutableStateOf("") }
    var draftColor by remember { mutableStateOf("#4cc9f0") }
    var draftIconDataUrl by remember { mutableStateOf("") }
    var draftIconKey by remember { mutableStateOf("") }
    var draftError by remember { mutableStateOf<String?>(null) }

    // Confirm delete dialog
    var confirmDeleteCatIndex by remember { mutableStateOf<Int?>(null) }
    var confirmDeleteSite by remember { mutableStateOf<Pair<String, Int>?>(null) }

    val iconPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val encoded = withContext(Dispatchers.IO) {
                    encodeAddonImageDataUrl(
                        context = context,
                        uri = uri,
                        squareCrop = true,
                        maxPx = 128,
                        maxChars = 48_000,
                    )
                }
                if (encoded != null) {
                    draftIconDataUrl = encoded
                } else {
                    onToast("تعذّر قراءة الصورة المحددة")
                }
            }
        }
    }

    fun persist(next: List<QuickBrowserCategory>) {
        categories = next
        scope.launch(Dispatchers.IO) { saveAddonData(context, QuickBrowserHelper.STORAGE_KEY, next) }
    }

    val filtered = remember(categories, search) { QuickBrowserHelper.filterCategories(categories, search) }
    val visibleSiteCount = remember(filtered) { filtered.sumOf { it.sites.size } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(QbBackdrop)
            .padding(10.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 650.dp)
                .fillMaxSize()
                .shadow(16.dp, RoundedCornerShape(25.dp))
                .clip(RoundedCornerShape(25.dp))
                .background(Brush.linearGradient(listOf(QbGradStart, QbGradEnd)))
                .padding(horizontal = 18.dp, vertical = 18.dp),
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(45.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(Brush.linearGradient(listOf(QbCyan, QbPink))),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("🌐", fontSize = 23.sp)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("المتصفح السريع"),
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = tr("بوابة أدوات المطورين والمصممين"),
                        color = QbMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.1f))
                        .border(BorderStroke(1.dp, QbCyan), CircleShape)
                        .clickable { showCategoryManager = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("⚙️", fontSize = 18.sp)
                }
            }

            // Search box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.30f))
                    .border(
                        BorderStroke(
                            1.dp,
                            if (search.isNotEmpty()) QbCyan else Color.White.copy(alpha = 0.12f),
                        ),
                        RoundedCornerShape(10.dp),
                    )
                    .padding(horizontal = 14.dp, vertical = 11.dp),
            ) {
                if (search.isEmpty()) {
                    Text(
                        text = tr("🔍 ابحث عن أداة أو موقع..."),
                        color = QbMuted,
                        fontSize = 14.sp,
                    )
                }
                BasicTextField(
                    value = search,
                    onValueChange = { search = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                    cursorBrush = SolidColor(QbCyan),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // Scrollable categories & 3-column colored grid
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (filtered.isEmpty()) {
                    item(key = "qb_empty") {
                        Text(
                            text = tr("لا توجد نتائج مطابقة"),
                            color = QbMuted,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                        )
                    }
                }
                filtered.forEach { cat ->
                    item(key = "qb_hdr_${cat.id}") {
                        Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(width = 4.dp, height = 14.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(QbCyan),
                                    )
                                    Text(
                                        text = cat.category,
                                        color = QbCyan,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = "⋮",
                                    color = QbMuted,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { managedCategoryId = cat.id }
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                            HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
                        }
                    }

                    val rows = cat.sites.chunked(3)
                    itemsIndexed(
                        items = rows,
                        key = { rIdx, _ -> "qb_row_${cat.id}_$rIdx" },
                    ) { _, rowSites ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowSites.forEach { site ->
                                val tileBg = remember(site.color) { parseQbColor(site.color) }
                                val tileFg = remember(site.color) {
                                    if (QuickBrowserHelper.isLightTileColor(site.color)) Color.Black else Color.White
                                }
                                val customBmp = remember(site.iconDataUrl) {
                                    decodeAddonDataUrlBitmap(site.iconDataUrl)
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 82.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(tileBg)
                                        .border(
                                            BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                                            RoundedCornerShape(10.dp),
                                        )
                                        .clickable {
                                            if (QuickBrowserHelper.isAllowedUrl(site.url)) {
                                                runCatching {
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(site.url)))
                                                }.onFailure {
                                                    onToast("تعذّر فتح الرابط")
                                                }
                                            } else {
                                                onToast("رابط غير مدعوم")
                                            }
                                        }
                                        .padding(horizontal = 4.dp, vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
                                ) {
                                    if (customBmp != null) {
                                        Image(
                                            bitmap = customBmp.asImageBitmap(),
                                            contentDescription = site.nameEn,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.size(24.dp).clip(RoundedCornerShape(4.dp)),
                                        )
                                    } else {
                                        Text(
                                            text = quickBrowserBadgeText(site),
                                            color = tileFg,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                        )
                                    }
                                    Text(
                                        text = site.nameEn,
                                        color = tileFg,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                    Text(
                                        text = site.nameAr,
                                        color = tileFg.copy(alpha = 0.90f),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                            repeat(3 - rowSites.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }

                    if (cat.id == "local") {
                        item(key = "qb_local_warn") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(QbWarnBg)
                                    .border(BorderStroke(1.dp, QbWarnBorder), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = tr("⚠️ تعمل فقط إذا كان الخادم المحلي قيد التشغيل."),
                                    color = QbWarnText,
                                    fontSize = 11.sp,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }

            // Footer bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.30f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tr("⚡ سرعة فائقة"), color = QbMuted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("●", color = QbMuted, fontSize = 12.sp)
                    Text("$visibleSiteCount", color = QbCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(tr("موقعاً"), color = QbMuted, fontSize = 12.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("📁", fontSize = 12.sp)
                    Text("${categories.size}", color = QbCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(tr("أقسام"), color = QbMuted, fontSize = 12.sp)
                }
            }
        }
    }

    // ─── Modal 1: Category Manager (⚙️) ─────────────────────────────────────────
    if (showCategoryManager) {
        QbModalDialog(
            title = tr("إدارة الأقسام"),
            onDismiss = { showCategoryManager = false },
        ) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                categories.forEachIndexed { idx, cat ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(cat.category, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${cat.sites.size} ${tr("اختصار")}", color = QbMuted, fontSize = 11.sp)
                        }
                        QbMiniIconBtn("⬆️", enabled = idx > 0) {
                            persist(QuickBrowserHelper.moveCategory(categories, idx, -1))
                        }
                        QbMiniIconBtn("⬇️", enabled = idx < categories.lastIndex) {
                            persist(QuickBrowserHelper.moveCategory(categories, idx, 1))
                        }
                        QbMiniIconBtn("✏️") {
                            editingCategoryIndex = idx
                            categoryNameDraft = cat.category
                            showCategoryInputDialog = true
                        }
                        QbMiniIconBtn("🗑️", danger = true) {
                            confirmDeleteCatIndex = idx
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(QbCyan)
                    .clickable {
                        editingCategoryIndex = null
                        categoryNameDraft = ""
                        showCategoryInputDialog = true
                    }
                    .padding(vertical = 11.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(tr("➕ إضافة قسم جديد"), color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }

    // ─── Modal 2: Shortcuts Manager inside a Category (⋮) ──────────────────────
    val activeManagedCat = managedCategoryId?.let { id -> categories.firstOrNull { it.id == id } }
    if (activeManagedCat != null) {
        QbModalDialog(
            title = "${tr("إدارة")}: ${activeManagedCat.category}",
            onDismiss = { managedCategoryId = null },
        ) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (activeManagedCat.sites.isEmpty()) {
                    Text(
                        text = tr("لا توجد اختصارات في هذا القسم بعد."),
                        color = QbMuted,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                    )
                }
                activeManagedCat.sites.forEachIndexed { idx, site ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(site.nameAr, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(site.nameEn, color = QbMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        QbMiniIconBtn("⬆️", enabled = idx > 0) {
                            persist(QuickBrowserHelper.moveSite(categories, activeManagedCat.id, idx, -1))
                        }
                        QbMiniIconBtn("⬇️", enabled = idx < activeManagedCat.sites.lastIndex) {
                            persist(QuickBrowserHelper.moveSite(categories, activeManagedCat.id, idx, 1))
                        }
                        QbMiniIconBtn("✏️") {
                            shortcutCategoryId = activeManagedCat.id
                            editingSiteIndex = idx
                            draftUrl = site.url
                            draftNameEn = site.nameEn
                            draftNameAr = site.nameAr
                            draftColor = site.color
                            draftIconDataUrl = site.iconDataUrl
                            draftIconKey = site.iconKey
                            draftError = null
                            showShortcutDialog = true
                        }
                        QbMiniIconBtn("🗑️", danger = true) {
                            confirmDeleteSite = activeManagedCat.id to idx
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(QbCyan)
                        .clickable {
                            shortcutCategoryId = activeManagedCat.id
                            editingSiteIndex = null
                            draftUrl = "https://"
                            draftNameEn = ""
                            draftNameAr = ""
                            draftColor = "#4cc9f0"
                            draftIconDataUrl = ""
                            draftIconKey = ""
                            draftError = null
                            showShortcutDialog = true
                        }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(tr("➕ إضافة اختصار جديد"), color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Brush.linearGradient(listOf(QbGreenStart, QbGreenEnd)))
                        .clickable {
                            val html = QuickBrowserHelper.buildExportHtml(categories)
                            shareAddonText(context, "المتصفح السريع.html", html)
                        }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(tr("📄 حفظ / مشاركة الكود"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }
    }

    // ─── Modal 3: Add / Edit Shortcut ──────────────────────────────────────────
    if (showShortcutDialog && shortcutCategoryId != null) {
        val catId = shortcutCategoryId!!
        QbModalDialog(
            title = if (editingSiteIndex == null) tr("إضافة اختصار") else tr("تعديل الاختصار"),
            onDismiss = { showShortcutDialog = false },
        ) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                draftError?.let { err ->
                    Text(err, color = QbDanger, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                QbInputLabel(tr("الرابط (إجباري)"))
                QbTextInput(value = draftUrl, onValueChange = { draftUrl = it; draftError = null }, placeholder = "https://example.com", ltr = true)

                QbInputLabel("${tr("الاسم بالإنجليزية")} (${tr("اختياري")})")
                QbTextInput(value = draftNameEn, onValueChange = { draftNameEn = it }, placeholder = "YouTube", ltr = true)

                QbInputLabel("${tr("الاسم بالعربية")} (${tr("اختياري")})")
                QbTextInput(value = draftNameAr, onValueChange = { draftNameAr = it }, placeholder = tr("مثال: يوتيوب"))

                QbInputLabel("${tr("لون الخلفية")} (${tr("اختياري")})")
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    QbColorSwatches.forEach { hex ->
                        val swColor = parseQbColor(hex)
                        val selected = draftColor.equals(hex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(swColor)
                                .border(
                                    BorderStroke(if (selected) 2.5.dp else 1.dp, if (selected) Color.White else Color.White.copy(alpha = 0.25f)),
                                    CircleShape,
                                )
                                .clickable { draftColor = hex },
                        )
                    }
                }
                QbTextInput(value = draftColor, onValueChange = { draftColor = it }, placeholder = "#4cc9f0", ltr = true)

                QbInputLabel("${tr("رفع أيقونة مخصصة")} (${tr("اختياري")})")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val previewBmp = remember(draftIconDataUrl) { decodeAddonDataUrlBitmap(draftIconDataUrl) }
                    if (previewBmp != null) {
                        Image(
                            bitmap = previewBmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(34.dp).clip(RoundedCornerShape(6.dp)),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.1f))
                            .clickable { iconPickerLauncher.launch("image/*") }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(tr("🖼️ اختيار صورة"), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    if (draftIconDataUrl.isNotEmpty()) {
                        QbMiniIconBtn("🗑️", danger = true) { draftIconDataUrl = "" }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.1f))
                        .clickable { showShortcutDialog = false }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(tr("إلغاء"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(QbCyan)
                        .clickable {
                            val cleanUrl = draftUrl.trim()
                            if (!QuickBrowserHelper.isAllowedUrl(cleanUrl)) {
                                draftError = "أدخل رابط https:// أو localhost صالحاً"
                                return@clickable
                            }
                            val finalEn = draftNameEn.trim().ifEmpty { QuickBrowserHelper.inferEnglishNameFromUrl(cleanUrl) }
                            val finalAr = draftNameAr.trim().ifEmpty { finalEn }
                            val cleanHex = draftColor.trim().takeIf { Regex("^#[0-9a-fA-F]{6}$").matches(it) } ?: "#4cc9f0"
                            val site = QuickBrowserSite(
                                nameEn = finalEn,
                                nameAr = finalAr,
                                url = cleanUrl,
                                color = cleanHex,
                                iconKey = draftIconKey,
                                iconDataUrl = draftIconDataUrl,
                            )
                            persist(QuickBrowserHelper.upsertSite(categories, catId, editingSiteIndex, site))
                            showShortcutDialog = false
                            onToast("تم حفظ الاختصار ✅")
                        }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(tr("حفظ الاختصار"), color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }
    }

    // ─── Modal 4: Add / Rename Category ────────────────────────────────────────
    if (showCategoryInputDialog) {
        QbModalDialog(
            title = if (editingCategoryIndex == null) tr("إضافة قسم جديد") else tr("تعديل اسم القسم"),
            onDismiss = { showCategoryInputDialog = false },
        ) {
            QbInputLabel(tr("اسم القسم"))
            Spacer(Modifier.height(6.dp))
            QbTextInput(value = categoryNameDraft, onValueChange = { categoryNameDraft = it }, placeholder = tr("مثال: أدوات المطورين"))
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.1f))
                        .clickable { showCategoryInputDialog = false }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(tr("إلغاء"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(QbCyan)
                        .clickable {
                            val clean = categoryNameDraft.trim()
                            if (clean.isEmpty()) return@clickable
                            val idx = editingCategoryIndex
                            if (idx == null) {
                                persist(QuickBrowserHelper.addCategory(categories, clean, "cat_${System.currentTimeMillis()}"))
                            } else {
                                persist(QuickBrowserHelper.renameCategory(categories, idx, clean))
                            }
                            showCategoryInputDialog = false
                        }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(tr("حفظ"), color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }
    }

    // ─── Modal 5: Delete Category Confirm ──────────────────────────────────────
    confirmDeleteCatIndex?.let { idx ->
        val catName = categories.getOrNull(idx)?.category.orEmpty()
        QbModalDialog(
            title = tr("حذف القسم"),
            onDismiss = { confirmDeleteCatIndex = null },
        ) {
            Text(
                text = "${tr("هل تريد حذف القسم")} «$catName» ${tr("وجميع اختصاراته؟")}",
                color = Color.White,
                fontSize = 13.sp,
            )
            Spacer(Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.1f))
                        .clickable { confirmDeleteCatIndex = null }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(tr("إلغاء"), color = Color.White, fontWeight = FontWeight.Bold) }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(QbDanger)
                        .clickable {
                            persist(QuickBrowserHelper.deleteCategory(categories, idx))
                            confirmDeleteCatIndex = null
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(tr("حذف"), color = Color.White, fontWeight = FontWeight.Bold) }
            }
        }
    }

    // ─── Modal 6: Delete Shortcut Confirm ──────────────────────────────────────
    confirmDeleteSite?.let { (catId, sIdx) ->
        QbModalDialog(
            title = tr("حذف الاختصار"),
            onDismiss = { confirmDeleteSite = null },
        ) {
            Text(tr("هل تريد حذف هذا الاختصار؟"), color = Color.White, fontSize = 13.sp)
            Spacer(Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.1f))
                        .clickable { confirmDeleteSite = null }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(tr("إلغاء"), color = Color.White, fontWeight = FontWeight.Bold) }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(QbDanger)
                        .clickable {
                            persist(QuickBrowserHelper.deleteSite(categories, catId, sIdx))
                            confirmDeleteSite = null
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(tr("حذف"), color = Color.White, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun QbModalDialog(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.85f))
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .clickable(onClick = onDismiss)
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(15.dp))
                    .background(QbModalBg)
                    .border(BorderStroke(1.dp, QbCyan), RoundedCornerShape(15.dp))
                    .clickable(enabled = false) {}
                    .padding(18.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(title, color = QbCyan, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(
                        text = "✖",
                        color = Color.White,
                        fontSize = 16.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
                Spacer(Modifier.height(12.dp))
                content()
            }
        }
    }
}

@Composable
private fun QbMiniIconBtn(
    label: String,
    enabled: Boolean = true,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color.White.copy(alpha = if (enabled) 0.10f else 0.04f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = when {
                !enabled -> QbMuted.copy(alpha = 0.35f)
                danger -> QbDanger
                else -> Color.White
            },
        )
    }
}

@Composable
private fun QbInputLabel(text: String) {
    Text(text = text, color = QbMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
}

@Composable
private fun QbTextInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    ltr: Boolean = false,
) {
    androidx.compose.runtime.CompositionLocalProvider(
        LocalLayoutDirection provides if (ltr) LayoutDirection.Ltr else LocalLayoutDirection.current,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.30f))
                .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)), RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            if (value.isEmpty()) {
                Text(placeholder, color = QbMuted.copy(alpha = 0.7f), fontSize = 13.sp)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 13.sp),
                cursorBrush = SolidColor(QbCyan),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
