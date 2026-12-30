package io.github.bakil309275.alaisai.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bakil309275.alaisai.core.design.component.AlaisaiFieldInput
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPanel
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPillButton
import io.github.bakil309275.alaisai.core.design.theme.LocalAlaisaiGlass
import io.github.bakil309275.alaisai.core.network.model.SafeUrlHelper
import io.github.bakil309275.alaisai.core.security.AlaisaiCryptoEngine
import io.github.bakil309275.alaisai.core.security.BackupEnvelopeV2
import io.github.bakil309275.alaisai.feature.addons.AddonLocalProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import io.github.bakil309275.alaisai.core.design.util.tr

// ─────────────────────────────────────────────────────────────────────────────
// 7: مكتب المحامي (`#1d4a43` / `#5fb3a3` / `#17221f` + bundled library from v2.33.2)
// ─────────────────────────────────────────────────────────────────────────────

@Serializable
private data class LegalPayment(
    val id: String = UUID.randomUUID().toString(),
    val amount: Double,
    val date: String = todayIso(),
    val note: String = "",
)

@Serializable
private data class LegalCase(
    val id: String = UUID.randomUUID().toString(),
    val number: String = "",
    val title: String,
    val client: String,
    val court: String = "",
    val nextHearing: String = "",
    val fee: Double = 0.0,
    val paid: Double = 0.0,
    val payments: List<LegalPayment> = emptyList(),
    val status: String = "جارية",
    val notes: String = "",
) {
    fun effectivePaid(): Double = if (payments.isNotEmpty()) payments.sumOf { it.amount } else paid
}

@Serializable
private data class LegalClient(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val phone: String = "",
    val note: String = "",
)

@Serializable
private data class LawyerState(
    val officeName: String = "مكتب المحامي",
    val lawyerName: String = "",
    val currency: String = "ر.ي",
    val cases: List<LegalCase> = emptyList(),
    val clients: List<LegalClient> = emptyList(),
)

private data class LibraryDoc(
    val id: String,
    val section: String,
    val icon: String,
    val title: String,
    val desc: String,
    val body: String,
)

// Verbatim bundled library documents from `/reference/Alaisai_OS_Pro_v2.33.2/addons/مكتب المحامي/library/`
private val LAWYER_LIBRARY_DOCS = listOf(
    LibraryDoc(
        id = "guide-file",
        section = "منشورات",
        icon = "📰",
        title = "كيف تنظّم ملف القضية",
        desc = "خطوات عملية لترتيب أوراق القضية",
        body = "كيف تنظّم ملف القضية\n\n" +
            "1. افتح ملفاً واحداً لكل قضية، ودوّن رقمها والجهة المختصة من اليوم الأول.\n" +
            "2. سجّل كل جلسة بتاريخها، وبعد انعقادها اكتب ما تقرر فيها وحدّد موعد التالية.\n" +
            "3. اجمع مستندات الموكّل في قائمة، وعلّم ما استلمته وما ينقصك.\n" +
            "4. دوّن الأتعاب المتفق عليها والدفعات أولاً بأول، وأعطِ الموكّل إيصالاً بكل دفعة.\n" +
            "5. بعد كل تواصل مهم مع الموكّل أو المحكمة، أضف ملاحظة قصيرة في سجل القضية.",
    ),
    LibraryDoc(
        id = "form-adjourn",
        section = "نماذج",
        icon = "📝",
        title = "نموذج طلب استمهال",
        desc = "مسودة قابلة للتعديل والمشاركة",
        body = "إلى {المحكمة}\n\n" +
            "الموضوع: طلب استمهال في القضية رقم {الرقم}\n\n" +
            "يتقدّم الموقّع أدناه بصفته وكيلاً عن {الموكل} ({الصفة}) بطلب منحه مهلة لتقديم …………………، وذلك للأسباب الآتية:\n" +
            "…………………\n\n" +
            "لذا يلتمس التفضّل بالموافقة.\n\n" +
            "المحامي: {المحامي}\n" +
            "التاريخ: {التاريخ}",
    ),
    LibraryDoc(
        id = "ref-list",
        section = "كتب ومراجع",
        icon = "📚",
        title = "قائمة المراجع المقترحة",
        desc = "مثال على ملف مرجعي نصي",
        body = "قائمة المراجع المقترحة (مثال)\n\n" +
            "استبدل هذا الملف بكتبك ومراجعك. يقبل المجلد library ملفات PDF والصور والنصوص، ويُعرّفها ملف index.json.",
    ),
)

@Composable
internal fun LawyerOfficeAddonWindow(
    localProfile: AddonLocalProfile = AddonLocalProfile(),
    lockEnabled: Boolean = false,
    onOpenProfileSecurity: () -> Unit = {},
    onToast: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val g = LocalAlaisaiGlass.current
    val accent = Color(0xFF1D4A43)
    val accentLight = Color(0xFF5FB3A3)
    val cardBg = if (g.isDark) Color(0xFF17221F) else Color.White
    val shellBg = if (g.isDark) Color(0xFF0E1513) else Color(0xFFF2F6F5)
    val textMain = if (g.isDark) Color(0xFFEEF4F2) else Color(0xFF162420)
    val textMuted = if (g.isDark) Color(0xFF90ADA6) else Color(0xFF516B64)
    val borderCol = if (g.isDark) Color(0x26FFFFFF) else Color(0x1A000000)

    var state by remember { mutableStateOf(loadAddonData(context, "lawyer_office", LawyerState())) }
    var tab by remember { mutableIntStateOf(0) } // 0 اليوم, 1 القضايا, 2 الموكلون, 3 الأتعاب, 4 المكتبة والأدوات
    var editingCase by remember { mutableStateOf<LegalCase?>(null) }
    var showCaseDialog by remember { mutableStateOf(false) }
    var paymentCase by remember { mutableStateOf<LegalCase?>(null) }
    var showAddClient by remember { mutableStateOf(false) }
    var showOfficeDialog by remember { mutableStateOf(false) }
    var showImportJson by remember { mutableStateOf(false) }
    var viewedDoc by remember { mutableStateOf<LibraryDoc?>(null) }
    var calcAmount by remember { mutableStateOf("") }
    var calcPct by remember { mutableStateOf("10") }
    var dateStart by remember { mutableStateOf(todayIso()) }
    var dateAddAmount by remember { mutableStateOf("30") }
    var dateAddUnit by remember { mutableStateOf("d") } // d | m
    var dateEnd by remember { mutableStateOf("") }

    fun persist(next: LawyerState) {
        state = next
        scope.launch(Dispatchers.IO) { saveAddonData(context, "lawyer_office", next) }
    }

    val cur = state.currency.ifBlank { "ر.ي" }
    val displayOffice = localProfile.displayName.ifBlank { state.officeName }.ifBlank { "مكتب المحامي" }
    val totalFees = state.cases.sumOf { it.fee }
    val totalPaid = state.cases.sumOf { it.effectivePaid() }
    val remain = (totalFees - totalPaid).coerceAtLeast(0.0)
    val upcomingHearings = state.cases.filter { it.nextHearing.isNotBlank() && it.status != "مغلقة" }.sortedBy { it.nextHearing }

    Column(modifier = Modifier.fillMaxSize().background(shellBg)) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.linearGradient(listOf(accent, Color(0xFF0E2622))))
                        .padding(16.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AddonAvatarCircle(
                            name = displayOffice,
                            avatarDataUrl = localProfile.avatarDataUrl,
                            emojiFallback = "⚖️",
                            size = 52.dp,
                            borderColor = accentLight,
                            bgColor = Color.White.copy(alpha = 0.14f),
                            textColor = Color.White,
                            modifier = Modifier.clickable(onClick = onOpenProfileSecurity),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(displayOffice, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = Color.White)
                            val sub = buildString {
                                if (state.lawyerName.isNotBlank()) append(state.lawyerName).append(" · ")
                                append(if (lockEnabled) "🔒 محمي برمز" else "إدارة القضايا والجلسات والموكلين والأتعاب والمكتبة")
                            }
                            Text(sub, style = MaterialTheme.typography.bodySmall, color = accentLight)
                        }
                    }
                }
            }

            when (tab) {
                0 -> {
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectorStatCard(state.cases.size.toString(), "القضايا", accentLight, cardBg, textMain, textMuted, true, Modifier.weight(1f).clickable { tab = 1 })
                            SectorStatCard(state.clients.size.toString(), "الموكلون", accentLight, cardBg, textMain, textMuted, false, Modifier.weight(1f).clickable { tab = 2 })
                            SectorStatCard(upcomingHearings.size.toString(), "جلسات قادمة", accentLight, cardBg, textMain, textMuted, false, Modifier.weight(1f))
                        }
                    }
                    item {
                        Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(cardBg).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(tr("ملخص الأتعاب"), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = textMain)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                LedgerCell("الإجمالي", fmtMoney(totalFees, cur), textMain, textMuted)
                                LedgerCell("المقبوض", fmtMoney(totalPaid, cur), Color(0xFF4ADE80), textMuted)
                                LedgerCell("المتبقي", fmtMoney(remain, cur), if (remain > 0) Color(0xFFFF6B81) else textMain, textMuted)
                            }
                        }
                    }
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AlaisaiPillButton("+ قضية جديدة", { editingCase = null; showCaseDialog = true }, Modifier.weight(1f), accent, Color.White, accentLight)
                            AlaisaiPillButton("+ موكل جديد", { showAddClient = true }, Modifier.weight(1f), cardBg, accentLight, accentLight)
                        }
                    }
                    item { Text(tr("الجلسات القادمة"), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = textMain) }
                    if (upcomingHearings.isEmpty()) {
                        item { Text(tr("لا توجد جلسات مجدولة حالياً."), color = textMuted, style = MaterialTheme.typography.bodySmall) }
                    } else {
                        items(upcomingHearings.take(5), key = { "h_${it.id}" }) { c ->
                            Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(cardBg).border(BorderStroke(1.dp, borderCol), RoundedCornerShape(12.dp)).padding(12.dp)) {
                                Text(c.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = textMain)
                                Text("📅 ${c.nextHearing} · ${c.client}" + (if (c.court.isNotBlank()) " · ${c.court}" else ""), style = MaterialTheme.typography.bodySmall, color = accentLight)
                            }
                        }
                    }
                }

                1 -> {
                    item { AlaisaiPillButton("➕ تسجيل قضية", { editingCase = null; showCaseDialog = true }, Modifier.fillMaxWidth(), accent, Color.White, accentLight) }
                    if (state.cases.isEmpty()) {
                        item { Text(tr("لا توجد قضايا مسجّلة بعد."), color = textMuted) }
                    } else {
                        items(state.cases, key = { it.id }) { c ->
                            val cPaid = c.effectivePaid()
                            val cRem = (c.fee - cPaid).coerceAtLeast(0.0)
                            Column(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(cardBg).border(BorderStroke(1.dp, borderCol), RoundedCornerShape(12.dp)).padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text((if (c.number.isNotBlank()) "[${c.number}] " else "") + c.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = textMain, modifier = Modifier.weight(1f))
                                    Surface(shape = RoundedCornerShape(999.dp), color = accentLight.copy(alpha = 0.2f)) {
                                        Text(c.status, color = accentLight, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                    }
                                }
                                Text("${tr("الموكل:")} ${c.client}" + if (c.court.isNotBlank()) " · ${c.court}" else "", style = MaterialTheme.typography.bodySmall, color = textMuted)
                                if (c.nextHearing.isNotBlank()) Text("${tr("📅 الجلسة القادمة:")} ${c.nextHearing}", style = MaterialTheme.typography.labelSmall, color = accentLight)
                                if (c.notes.isNotBlank()) Text(c.notes, style = MaterialTheme.typography.bodySmall, color = textMuted)
                                Text("${tr("الأتعاب:")} ${fmtMoney(c.fee, "ر.ي")} · ${tr("المقبوض:")} ${fmtMoney(cPaid, "ر.ي")} · ${tr("المتبقي:")} ${fmtMoney(cRem, "ر.ي")}", style = MaterialTheme.typography.labelSmall, color = if (cRem > 0) Color(0xFFFF6B81) else Color(0xFF4ADE80))
                                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Surface(shape = RoundedCornerShape(8.dp), color = accentLight.copy(alpha = 0.16f), border = BorderStroke(1.dp, accentLight.copy(alpha = 0.5f)), modifier = Modifier.clickable { paymentCase = c }) {
                                        Text("${tr("🧾 دفعات")} (${c.payments.size})", color = accentLight, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                    }
                                    Surface(shape = RoundedCornerShape(8.dp), color = Color.Transparent, border = BorderStroke(1.dp, borderCol), modifier = Modifier.clickable { editingCase = c; showCaseDialog = true }) {
                                        Text(tr("تعديل"), color = textMain, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                    }
                                    Surface(shape = RoundedCornerShape(8.dp), color = Color.Transparent, border = BorderStroke(1.dp, borderCol), modifier = Modifier.clickable {
                                        val form = "إلى ${c.court.ifBlank { "{المحكمة}" }}\nالموضوع: طلب استمهال في القضية رقم ${c.number.ifBlank { "{الرقم}" }}\nيتقدّم الموقّع أدناه بصفته وكيلاً عن ${c.client} بطلب منحه مهلة...\nالمحامي: ${state.lawyerName.ifBlank { state.officeName }}\nالتاريخ: ${todayIso()}"
                                        shareAddonText(context, "طلب استمهال - ${c.title}", form)
                                    }) {
                                        Text(tr("📝 استمهال"), color = textMain, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                    }
                                    Text("🗑", modifier = Modifier.clickable { persist(state.copy(cases = state.cases.filterNot { it.id == c.id })) }.padding(horizontal = 4.dp))
                                }
                            }
                        }
                    }
                }

                2 -> {
                    item { AlaisaiPillButton("➕ إضافة موكل", { showAddClient = true }, Modifier.fillMaxWidth(), accent, Color.White, accentLight) }
                    if (state.clients.isEmpty()) {
                        item { Text(tr("لا يوجد موكلون بعد."), color = textMuted) }
                    } else {
                        items(state.clients, key = { it.id }) { cl ->
                            val linked = state.cases.filter { it.client.trim().equals(cl.name.trim(), ignoreCase = true) }
                            Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(cardBg).border(BorderStroke(1.dp, borderCol), RoundedCornerShape(12.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(cl.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = textMain)
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        if (cl.phone.isNotBlank()) {
                                            Text(tr("📞 اتصال"), color = accentLight, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.clickable {
                                                val safePhone = SafeUrlHelper.sanitizeTelNumber(cl.phone)
                                                if (safePhone.isNotBlank()) {
                                                    runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$safePhone"))) }
                                                }
                                            })
                                            Text(tr("واتساب"), color = Color(0xFF4ADE80), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.clickable {
                                                val wa = cl.phone.filter { it.isDigit() }
                                                if (wa.isNotEmpty()) {
                                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$wa"))) }
                                                }
                                            })
                                        }
                                        Text("🗑", modifier = Modifier.clickable { persist(state.copy(clients = state.clients.filterNot { it.id == cl.id })) })
                                    }
                                }
                                Text("${tr("عدد القضايا:")} ${linked.size}" + if (cl.phone.isNotBlank()) " · ${cl.phone}" else "", style = MaterialTheme.typography.bodySmall, color = accentLight)
                                if (cl.note.isNotBlank()) Text(cl.note, style = MaterialTheme.typography.bodySmall, color = textMuted)
                            }
                        }
                    }
                }

                3 -> {
                    // Fees Ledger + Legal Percentage Calculator
                    item {
                        Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(cardBg).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(tr("حاسبة النسبة والأتعاب"), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = textMain)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AlaisaiFieldInput(calcAmount, { calcAmount = it }, "قيمة المطالبة", modifier = Modifier.weight(1f))
                                AlaisaiFieldInput(calcPct, { calcPct = it }, "النسبة %", modifier = Modifier.weight(0.6f))
                            }
                            val amt = calcAmount.toDoubleOrNull() ?: 0.0
                            val pct = calcPct.toDoubleOrNull() ?: 0.0
                            val feeResult = amt * (pct / 100.0)
                            Text("${tr("الأتعاب المحسوبة:")} ${fmtMoney(feeResult, "ر.ي")}", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = accentLight)
                        }
                    }
                    items(state.cases, key = { "fee_${it.id}" }) { c ->
                        val cPaid = c.effectivePaid()
                        val cRem = (c.fee - cPaid).coerceAtLeast(0.0)
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(cardBg).clickable { paymentCase = c }.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(c.client, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = textMain)
                                Text(c.title, style = MaterialTheme.typography.labelSmall, color = textMuted)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(fmtMoney(cPaid, "ر.ي"), color = Color(0xFF4ADE80), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                                Text("${tr("متبقي:")} ${fmtMoney(cRem, "ر.ي")}", color = if (cRem > 0) Color(0xFFFF6B81) else textMuted, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                4 -> {
                    // Bundled Official Library Documents + Office Settings + Date Calculator + Backup
                    item { Text(tr("مكتبة المحامي (النماذج والمراجع)"), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = textMain) }
                    items(LAWYER_LIBRARY_DOCS, key = { it.id }) { doc ->
                        Column(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(cardBg).border(BorderStroke(1.dp, borderCol), RoundedCornerShape(12.dp)).clickable { viewedDoc = doc }.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${doc.icon} ${doc.title}", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = textMain)
                                Text(doc.section, style = MaterialTheme.typography.labelSmall, color = accentLight)
                            }
                            Text(doc.desc, style = MaterialTheme.typography.bodySmall, color = textMuted)
                        }
                    }
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(cardBg).border(BorderStroke(1.dp, borderCol), RoundedCornerShape(14.dp)).padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(tr("🗓 حاسبة المواعيد"), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = textMain)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AlaisaiFieldInput(dateStart, { dateStart = it }, "من تاريخ (YYYY-MM-DD)", modifier = Modifier.weight(1.3f))
                                AlaisaiFieldInput(dateAddAmount, { dateAddAmount = it }, "المدة", modifier = Modifier.weight(0.7f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("d" to tr("أيام"), "m" to tr("أشهر")).forEach { (u, lbl) ->
                                    val sel = dateAddUnit == u
                                    Surface(shape = RoundedCornerShape(999.dp), color = if (sel) accent else shellBg, border = BorderStroke(1.dp, if (sel) accentLight else borderCol), modifier = Modifier.clickable { dateAddUnit = u }) {
                                        Text(lbl, color = if (sel) Color.White else textMain, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                                    }
                                }
                            }
                            AlaisaiFieldInput(dateEnd, { dateEnd = it }, "إلى تاريخ لحساب الفرق (اختياري)")
                            val calcOut = remember(dateStart, dateAddAmount, dateAddUnit, dateEnd) {
                                val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
                                val start = runCatching { sdf.parse(dateStart.trim()) }.getOrNull()
                                if (start == null) {
                                    "أدخل تاريخاً بصيغة YYYY-MM-DD"
                                } else buildString {
                                    val n = dateAddAmount.trim().toIntOrNull() ?: 0
                                    val cal = Calendar.getInstance().apply { time = start }
                                    if (dateAddUnit == "m") cal.add(Calendar.MONTH, n) else cal.add(Calendar.DAY_OF_YEAR, n)
                                    append("بعد $n ${if (dateAddUnit == "m") "شهر" else "يوم"}: ${sdf.format(cal.time)}")
                                    val end = dateEnd.trim().takeIf { it.isNotEmpty() }?.let { runCatching { sdf.parse(it) }.getOrNull() }
                                    if (end != null) {
                                        val days = TimeUnit.MILLISECONDS.toDays(end.time - start.time)
                                        append("\nالفرق: ${kotlin.math.abs(days)} يوماً${if (days < 0) " (قبل)" else ""}")
                                    }
                                }
                            }
                            Text(calcOut, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = accentLight)
                            Text(tr("حساب حسابي فقط — تحقق من مواعيد الطعن والعطلات الرسمية."), style = MaterialTheme.typography.labelSmall, color = textMuted)
                        }
                    }
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(cardBg).border(BorderStroke(1.dp, borderCol), RoundedCornerShape(14.dp)).padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(tr("⚙️ بيانات المكتب والأمان والنسخ الاحتياطي"), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = textMain)
                            Text(
                                "${tr("المكتب:")} $displayOffice · ${tr("المحامي:")} ${state.lawyerName.ifBlank { "—" }} · ${tr("العملة:")} $cur",
                                style = MaterialTheme.typography.bodySmall,
                                color = textMuted,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AlaisaiPillButton(tr("تعديل المكتب"), { showOfficeDialog = true }, Modifier.weight(1f), accent, Color.White, accentLight)
                                AlaisaiPillButton(tr("🖼 الصورة / القفل"), onOpenProfileSecurity, Modifier.weight(1f), cardBg, accentLight, accentLight)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AlaisaiPillButton(tr("💾 تصدير JSON"), { shareAddonText(context, "نسخة مكتب المحامي", addonJson.encodeToString(state)) }, Modifier.weight(1f))
                                AlaisaiPillButton(tr("📥 استيراد JSON"), { showImportJson = true }, Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = g.border)
        Row(modifier = Modifier.fillMaxWidth().background(cardBg)) {
            listOf(
                Triple("🏠", "اليوم", 0),
                Triple("📁", "القضايا", 1),
                Triple("👥", "الموكلون", 2),
                Triple("💰", "الأتعاب", 3),
                Triple("📚", "المكتبة", 4),
            ).forEach { (e, l, i) ->
                val sel = tab == i
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { tab = i }
                        .drawBehind { if (sel) drawRect(accentLight, Offset.Zero, Size(size.width, 3.dp.toPx())) }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(e, fontSize = 15.sp)
                    Text(l, style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal, fontSize = 10.sp), color = if (sel) accentLight else textMuted)
                }
            }
        }
    }

    if (showCaseDialog) {
        val base = editingCase
        var number by remember(base?.id) { mutableStateOf(base?.number.orEmpty()) }
        var title by remember(base?.id) { mutableStateOf(base?.title.orEmpty()) }
        var client by remember(base?.id) { mutableStateOf(base?.client.orEmpty()) }
        var court by remember(base?.id) { mutableStateOf(base?.court.orEmpty()) }
        var hearing by remember(base?.id) { mutableStateOf(base?.nextHearing.orEmpty()) }
        var fee by remember(base?.id) { mutableStateOf(base?.fee?.takeIf { it > 0 }?.toString().orEmpty()) }
        var paid by remember(base?.id) { mutableStateOf(base?.paid?.takeIf { it > 0 }?.toString().orEmpty()) }
        var status by remember(base?.id) { mutableStateOf(base?.status ?: "جارية") }
        var notes by remember(base?.id) { mutableStateOf(base?.notes.orEmpty()) }

        AddonScrollDialog(onDismiss = { showCaseDialog = false; editingCase = null }) {
            Text(if (base != null) tr("تعديل القضية") else tr("قضية جديدة"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
            AlaisaiFieldInput(number, { number = it }, "رقم القضية (اختياري)")
            AlaisaiFieldInput(title, { title = it }, "عنوان القضية")
            AlaisaiFieldInput(client, { client = it }, "اسم الموكل")
            AlaisaiFieldInput(court, { court = it }, "المحكمة / الجهة")
            AlaisaiFieldInput(hearing, { hearing = it }, "موعد الجلسة القادمة (YYYY-MM-DD)")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AlaisaiFieldInput(fee, { fee = it }, "الأتعاب", modifier = Modifier.weight(1f))
                if (base == null || base.payments.isEmpty()) {
                    AlaisaiFieldInput(paid, { paid = it }, "المقبوض", modifier = Modifier.weight(1f))
                }
            }
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("جارية", "مؤجلة", "محكومة", "مغلقة").forEach { st ->
                    val sel = status == st
                    Surface(shape = RoundedCornerShape(999.dp), color = if (sel) accent else g.glass, border = BorderStroke(1.dp, if (sel) accentLight else g.border), modifier = Modifier.clickable { status = st }) {
                        Text(st, color = if (sel) Color.White else g.text, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                    }
                }
            }
            AlaisaiFieldInput(notes, { notes = it }, "ملاحظات / وقائع الجلسات", singleLine = false, minLines = 2)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AlaisaiPillButton(
                    text = tr("حفظ"),
                    enabled = title.isNotBlank() && client.isNotBlank(),
                    onClick = {
                        val initPaid = paid.toDoubleOrNull() ?: 0.0
                        val saved = if (base != null) {
                            base.copy(number = number.trim(), title = title.trim(), client = client.trim(), court = court.trim(), nextHearing = hearing.trim(), fee = fee.toDoubleOrNull() ?: 0.0, paid = if (base.payments.isEmpty()) initPaid else base.paid, status = status, notes = notes.trim())
                        } else {
                            LegalCase(number = number.trim(), title = title.trim(), client = client.trim(), court = court.trim(), nextHearing = hearing.trim(), fee = fee.toDoubleOrNull() ?: 0.0, paid = initPaid, payments = if (initPaid > 0) listOf(LegalPayment(amount = initPaid, note = "دفعة أولى")) else emptyList(), status = status, notes = notes.trim())
                        }
                        val next = if (base != null) state.cases.map { if (it.id == base.id) saved else it } else listOf(saved) + state.cases
                        persist(state.copy(cases = next))
                        showCaseDialog = false
                        editingCase = null
                    },
                    containerColor = accent,
                    contentColor = Color.White,
                    modifier = Modifier.weight(1f),
                )
                AlaisaiPillButton("إلغاء", onClick = { showCaseDialog = false; editingCase = null })
            }
        }
    }

    paymentCase?.let { pc ->
        val fresh = state.cases.firstOrNull { it.id == pc.id } ?: pc
        var amt by remember { mutableStateOf("") }
        var pNote by remember { mutableStateOf("") }
        AddonScrollDialog(onDismiss = { paymentCase = null }) {
            Text("${tr("🧾 إيصالات أتعاب:")} ${fresh.client}", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
            fresh.payments.forEach { p ->
                AlaisaiPanel(contentPadding = 10.dp) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(fmtMoney(p.amount, "ر.ي"), color = g.success, fontWeight = FontWeight.Bold)
                            Text("${p.date}" + if (p.note.isNotBlank()) " · ${p.note}" else "", color = g.muted, style = MaterialTheme.typography.labelSmall)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(tr("📤 إيصال"), color = accentLight, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.clickable {
                                shareAddonText(context, "إيصال أتعاب", "إيصال قبض أتعاب — ${state.officeName}\nالموكل: ${fresh.client}\nالقضية: ${fresh.title}\nالمبلغ: ${fmtMoney(p.amount, "ر.ي")}\nالتاريخ: ${p.date}\n${p.note}")
                            })
                            Text("🗑", modifier = Modifier.clickable {
                                val next = fresh.payments.filterNot { it.id == p.id }
                                persist(state.copy(cases = state.cases.map { if (it.id == fresh.id) it.copy(payments = next, paid = next.sumOf { x -> x.amount }) else it }))
                            })
                        }
                    }
                }
            }
            AlaisaiFieldInput(amt, { amt = it }, "المبلغ")
            AlaisaiFieldInput(pNote, { pNote = it }, "بيان الدفعة")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AlaisaiPillButton(
                    text = tr("تسجيل دفعة"),
                    enabled = (amt.toDoubleOrNull() ?: 0.0) > 0,
                    onClick = {
                        val np = fresh.payments + LegalPayment(amount = amt.toDoubleOrNull() ?: 0.0, note = pNote.trim())
                        persist(state.copy(cases = state.cases.map { if (it.id == fresh.id) it.copy(payments = np, paid = np.sumOf { x -> x.amount }) else it }))
                        amt = ""; pNote = ""
                    },
                    containerColor = accent,
                    contentColor = Color.White,
                    modifier = Modifier.weight(1f),
                )
                AlaisaiPillButton("إغلاق", onClick = { paymentCase = null })
            }
        }
    }

    if (showAddClient) {
        var name by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        AddonScrollDialog(onDismiss = { showAddClient = false }) {
            Text(tr("موكل جديد"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
            AlaisaiFieldInput(name, { name = it }, "الاسم الكامل")
            AlaisaiFieldInput(phone, { phone = it }, "رقم الهاتف")
            AlaisaiFieldInput(note, { note = it }, "ملاحظة")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AlaisaiPillButton("حفظ", enabled = name.isNotBlank(), onClick = {
                    persist(state.copy(clients = listOf(LegalClient(name = name.trim(), phone = phone.trim(), note = note.trim())) + state.clients))
                    showAddClient = false
                }, containerColor = accent, contentColor = Color.White, modifier = Modifier.weight(1f))
                AlaisaiPillButton("إلغاء", onClick = { showAddClient = false })
            }
        }
    }

    viewedDoc?.let { doc ->
        AddonScrollDialog(onDismiss = { viewedDoc = null }) {
            Text("${doc.icon} ${doc.title}", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
            Text(doc.body, style = MaterialTheme.typography.bodySmall, color = g.text)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AlaisaiPillButton("📤 مشاركة", { shareAddonText(context, doc.title, doc.body) }, Modifier.weight(1f), accent, Color.White)
                AlaisaiPillButton("نسخ", { copyAddonText(context, doc.title, doc.body) })
                AlaisaiPillButton("إغلاق", { viewedDoc = null })
            }
        }
    }

    if (showOfficeDialog) {
        var oName by remember { mutableStateOf(state.officeName) }
        var lName by remember { mutableStateOf(state.lawyerName) }
        var oCur by remember { mutableStateOf(state.currency.ifBlank { "ر.ي" }) }
        AddonScrollDialog(onDismiss = { showOfficeDialog = false }) {
            Text(tr("بيانات مكتب المحامي"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
            AlaisaiFieldInput(oName, { oName = it }, tr("اسم المكتب"))
            AlaisaiFieldInput(lName, { lName = it }, tr("اسم المحامي"))
            AlaisaiFieldInput(oCur, { oCur = it }, tr("العملة"))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AlaisaiPillButton(
                    text = tr("حفظ"),
                    onClick = {
                        persist(state.copy(officeName = oName.trim().ifBlank { "مكتب المحامي" }, lawyerName = lName.trim(), currency = oCur.trim().ifBlank { "ر.ي" }))
                        showOfficeDialog = false
                        onToast("تم حفظ بيانات المكتب")
                    },
                    containerColor = accent,
                    contentColor = Color.White,
                    modifier = Modifier.weight(1f),
                )
                AlaisaiPillButton(tr("إلغاء"), { showOfficeDialog = false })
            }
        }
    }

    if (showImportJson) {
        var rawJson by remember { mutableStateOf("") }
        var importErr by remember { mutableStateOf<String?>(null) }
        AddonScrollDialog(onDismiss = { showImportJson = false }) {
            Text(tr("استيراد نسخة مكتب المحامي (JSON)"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
            AlaisaiFieldInput(rawJson, { rawJson = it; importErr = null }, tr("محتوى JSON..."), singleLine = false, minLines = 5)
            importErr?.let { Text(it, color = g.danger, style = MaterialTheme.typography.labelSmall) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AlaisaiPillButton(
                    text = tr("استيراد واستبدال"),
                    enabled = rawJson.isNotBlank(),
                    onClick = {
                        runCatching { addonJson.decodeFromString<LawyerState>(rawJson.trim()) }
                            .onSuccess { restored ->
                                persist(restored)
                                showImportJson = false
                                onToast("تم استيراد بيانات مكتب المحامي")
                            }
                            .onFailure { importErr = "تعذّر قراءة ملف JSON" }
                    },
                    containerColor = accent,
                    contentColor = Color.White,
                    modifier = Modifier.weight(1f),
                )
                AlaisaiPillButton(tr("إلغاء"), { showImportJson = false })
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 8: الخزنة الرقمية (Sections, Entry Types, Reveal/Hide, Edit, AES-256-GCM)
// ─────────────────────────────────────────────────────────────────────────────

@Serializable
private data class VaultSection(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
)

@Serializable
private data class VaultEntry(
    val id: String = UUID.randomUUID().toString(),
    val sectionId: String = "general",
    val kind: String = "حساب", // "رابط" | "حساب" | "كود سرّي" | "ملاحظة"
    val title: String,
    val username: String = "",
    val secret: String = "",
    val url: String = "",
    val note: String = "",
)

@Serializable
private data class VaultPayload(
    val sections: List<VaultSection> = listOf(VaultSection(id = "general", name = "عام")),
    val entries: List<VaultEntry> = emptyList(),
)

@Composable
internal fun DigitalVaultAddonWindow(
    localProfile: AddonLocalProfile = AddonLocalProfile(),
    lockEnabled: Boolean = false,
    onOpenProfileSecurity: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val g = LocalAlaisaiGlass.current
    val vaultBg = if (g.isDark) Color(0xFF121418) else g.panel
    val vaultFile = remember(context) { addonStorageFile(context, "digital_vault_enc_v2") }

    var vaultExists by remember { mutableStateOf(vaultFile.exists()) }
    var unlockedPass by remember { mutableStateOf<String?>(null) }
    var payload by remember { mutableStateOf(VaultPayload()) }
    var selectedSectionId by remember { mutableStateOf("") } // "" = all
    var revealedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pwInput by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var toastMsg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    var editingEntry by remember { mutableStateOf<VaultEntry?>(null) }
    var showEntryDialog by remember { mutableStateOf(false) }
    var showSectionDialog by remember { mutableStateOf(false) }
    var showChangePw by remember { mutableStateOf(false) }

    fun saveEncrypted(pass: String, next: VaultPayload) {
        payload = next
        scope.launch {
            busy = true
            try {
                val env = AlaisaiCryptoEngine.encryptBackup(addonJson.encodeToString(next), pass)
                withContext(Dispatchers.IO) { vaultFile.writeText(addonJson.encodeToString(env), Charsets.UTF_8) }
                vaultExists = true
            } finally {
                busy = false
            }
        }
    }

    if (unlockedPass == null) {
        Box(modifier = Modifier.fillMaxSize().background(vaultBg).padding(20.dp), contentAlignment = Alignment.Center) {
            AlaisaiPanel(contentPadding = 20.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AddonAvatarCircle(
                        name = localProfile.displayName.ifBlank { "الخزنة الرقمية" },
                        avatarDataUrl = localProfile.avatarDataUrl,
                        emojiFallback = "🔐",
                        size = 44.dp,
                        borderColor = g.accent,
                        bgColor = g.accent.copy(alpha = 0.14f),
                        textColor = g.accent,
                        modifier = Modifier.clickable(onClick = onOpenProfileSecurity),
                    )
                    Text(
                        text = localProfile.displayName.ifBlank { tr("الخزنة الرقمية") },
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                }
                Text(
                    text = if (vaultExists) "أدخل كلمة مرور الخزنة لفك تشفير الأقسام والعناصر محلياً (AES-256-GCM)."
                    else "مرحباً بك في الخزنة — أنشئ كلمة مرور قوية لحماية روابطك وحساباتك وأكوادك بتشفير AES-256-GCM.",
                    style = MaterialTheme.typography.bodySmall,
                    color = g.muted,
                )
                AlaisaiFieldInput(pwInput, { pwInput = it; errorMsg = null }, "كلمة مرور الخزنة", visualTransformation = PasswordVisualTransformation())
                errorMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = g.danger) }
                AlaisaiPillButton(
                    text = if (busy) "جارٍ التشفير/الفك..." else if (vaultExists) "فتح الخزنة" else "إنشاء الخزنة",
                    enabled = !busy && pwInput.length >= 6,
                    onClick = {
                        val pass = pwInput
                        scope.launch {
                            busy = true
                            errorMsg = null
                            try {
                                if (vaultExists) {
                                    val raw = withContext(Dispatchers.IO) { vaultFile.readText(Charsets.UTF_8) }
                                    val env = addonJson.decodeFromString<BackupEnvelopeV2>(raw)
                                    val plain = AlaisaiCryptoEngine.decryptBackup(env, pass)
                                    payload = addonJson.decodeFromString<VaultPayload>(plain)
                                    unlockedPass = pass
                                } else {
                                    val issue = AlaisaiCryptoEngine.passwordIssue(pass)
                                    if (issue != null) {
                                        errorMsg = issue
                                    } else {
                                        val welcome = VaultPayload(
                                            sections = listOf(VaultSection(id = "general", name = "عام"), VaultSection(id = "demo", name = "قسم توضيحي")),
                                            entries = listOf(
                                                VaultEntry(sectionId = "demo", kind = "ملاحظة", title = "دليل البداية", note = "يمكنك إنشاء أقسام خاصة وإضافة روابط وحسابات وأكواد سرّية مشفّرة بالكامل على جهازك فقط."),
                                            ),
                                        )
                                        saveEncrypted(pass, welcome)
                                        unlockedPass = pass
                                    }
                                }
                            } catch (_: Throwable) {
                                errorMsg = "كلمة المرور غير صحيحة أو تعذّر فك التشفير."
                            } finally {
                                busy = false
                                pwInput = ""
                            }
                        }
                    },
                    containerColor = g.accent,
                    contentColor = g.accentInk,
                    borderColor = g.accent,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        return
    }

    val pass = unlockedPass ?: return
    val filtered = payload.entries.filter {
        (selectedSectionId.isEmpty() || it.sectionId == selectedSectionId) &&
            (query.isBlank() || it.title.contains(query, ignoreCase = true) || it.username.contains(query, ignoreCase = true) || it.url.contains(query, ignoreCase = true) || it.note.contains(query, ignoreCase = true))
    }

    Column(modifier = Modifier.fillMaxSize().background(vaultBg).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            AddonAvatarCircle(
                name = localProfile.displayName.ifBlank { "الخزنة" },
                avatarDataUrl = localProfile.avatarDataUrl,
                emojiFallback = if (lockEnabled) "🔒" else "👤",
                size = 34.dp,
                borderColor = if (lockEnabled) g.success else g.border,
                bgColor = g.panel2,
                textColor = g.accent,
                modifier = Modifier.clickable(onClick = onOpenProfileSecurity),
            )
            AlaisaiPillButton("➕ عنصر", { editingEntry = null; showEntryDialog = true }, Modifier.weight(1f), g.accent, g.accentInk, g.accent)
            AlaisaiPillButton("📁 قسم", { showSectionDialog = true })
            AlaisaiPillButton("🔑", { showChangePw = true })
            AlaisaiPillButton("🔒", { unlockedPass = null; revealedIds = emptySet() })
        }
        toastMsg?.let {
            Text(it, color = g.success, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
        }
        // Section filter pills
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(shape = RoundedCornerShape(999.dp), color = if (selectedSectionId.isEmpty()) g.accent else g.panel2, border = BorderStroke(1.dp, if (selectedSectionId.isEmpty()) g.accent else g.border), modifier = Modifier.clickable { selectedSectionId = "" }) {
                Text("${tr("الكل")} (${payload.entries.size})", color = if (selectedSectionId.isEmpty()) g.accentInk else g.text, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
            }
            payload.sections.forEach { sec ->
                val sel = selectedSectionId == sec.id
                Surface(shape = RoundedCornerShape(999.dp), color = if (sel) g.accent else g.panel2, border = BorderStroke(1.dp, if (sel) g.accent else g.border), modifier = Modifier.clickable { selectedSectionId = if (sel) "" else sec.id }) {
                    Text(sec.name, color = if (sel) g.accentInk else g.text, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                }
            }
        }
        AlaisaiFieldInput(query, { query = it }, "ابحث في الخزنة...")
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (filtered.isEmpty()) {
                item { AlaisaiPanel { Text(tr("لا توجد عناصر مطابقة في هذا القسم."), color = g.muted, style = MaterialTheme.typography.bodySmall) } }
            } else {
                items(filtered, key = { it.id }) { e ->
                    val isRev = e.id in revealedIds
                    val secName = payload.sections.firstOrNull { it.id == e.sectionId }?.name ?: "عام"
                    AlaisaiPanel {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(e.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = g.text)
                                Text("${e.kind} · $secName", style = MaterialTheme.typography.labelSmall, color = g.accent)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(tr("تعديل"), color = g.muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.clickable { editingEntry = e; showEntryDialog = true })
                                Text("🗑", modifier = Modifier.clickable { saveEncrypted(pass, payload.copy(entries = payload.entries.filterNot { it.id == e.id })) })
                            }
                        }
                        if (e.username.isNotBlank()) Text("${tr("المستخدم:")} ${e.username}", style = MaterialTheme.typography.bodySmall, color = g.muted)
                        if (e.secret.isNotBlank()) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(if (isRev) e.secret else "••••••••••••", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = g.text, modifier = Modifier.weight(1f))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(if (isRev) tr("إخفاء") else tr("إظهار"), color = g.accent, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.clickable {
                                        revealedIds = if (isRev) revealedIds - e.id else revealedIds + e.id
                                    })
                                    Text(tr("نسخ"), color = g.success, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.clickable {
                                        copyAddonText(context, e.title, e.secret)
                                        toastMsg = "تم نسخ «${e.title}»"
                                    })
                                }
                            }
                        }
                        if (e.url.isNotBlank()) {
                            Text(e.url, style = MaterialTheme.typography.labelSmall, color = g.accent, modifier = Modifier.clickable {
                                if (e.url.startsWith("https://")) runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(e.url))) }
                            })
                        }
                        if (e.note.isNotBlank()) Text(e.note, style = MaterialTheme.typography.bodySmall, color = g.muted)
                    }
                }
            }
        }
        AlaisaiPillButton(
            text = tr("📤 تصدير النسخة المشفّرة (JSON)"),
            onClick = {
                scope.launch {
                    val raw = withContext(Dispatchers.IO) { if (vaultFile.exists()) vaultFile.readText(Charsets.UTF_8) else "" }
                    if (raw.isNotBlank()) shareAddonText(context, "نسخة الخزنة الرقمية المشفّرة", raw)
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }

    if (showSectionDialog) {
        var sName by remember { mutableStateOf("") }
        AddonScrollDialog(onDismiss = { showSectionDialog = false }) {
            Text(tr("إدارة الأقسام"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
            payload.sections.forEach { sec ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(sec.name, color = g.text)
                    if (sec.id != "general") {
                        Text(tr("حذف"), color = g.danger, style = MaterialTheme.typography.labelSmall, modifier = Modifier.clickable {
                            saveEncrypted(
                                pass,
                                payload.copy(
                                    sections = payload.sections.filterNot { it.id == sec.id },
                                    entries = payload.entries.map { if (it.sectionId == sec.id) it.copy(sectionId = "general") else it },
                                ),
                            )
                            if (selectedSectionId == sec.id) selectedSectionId = ""
                        })
                    }
                }
            }
            AlaisaiFieldInput(sName, { sName = it }, "اسم قسم جديد")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AlaisaiPillButton("إضافة", enabled = sName.isNotBlank(), onClick = {
                    saveEncrypted(pass, payload.copy(sections = payload.sections + VaultSection(name = sName.trim())))
                    sName = ""; showSectionDialog = false
                }, containerColor = g.accent, contentColor = g.accentInk, modifier = Modifier.weight(1f))
                AlaisaiPillButton("إغلاق", { showSectionDialog = false })
            }
        }
    }

    if (showEntryDialog) {
        val base = editingEntry
        var title by remember(base?.id) { mutableStateOf(base?.title.orEmpty()) }
        var kind by remember(base?.id) { mutableStateOf(base?.kind ?: "حساب") }
        var secId by remember(base?.id) { mutableStateOf(base?.sectionId ?: selectedSectionId.ifBlank { payload.sections.firstOrNull()?.id ?: "general" }) }
        var user by remember(base?.id) { mutableStateOf(base?.username.orEmpty()) }
        var secret by remember(base?.id) { mutableStateOf(base?.secret.orEmpty()) }
        var url by remember(base?.id) { mutableStateOf(base?.url.orEmpty()) }
        var note by remember(base?.id) { mutableStateOf(base?.note.orEmpty()) }

        AddonScrollDialog(onDismiss = { showEntryDialog = false; editingEntry = null }) {
            Text(if (base != null) tr("تعديل العنصر") else tr("عنصر جديد"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("حساب", "رابط", "كود سرّي", "ملاحظة").forEach { k ->
                    val sel = kind == k
                    Surface(shape = RoundedCornerShape(999.dp), color = if (sel) g.accent else g.glass, border = BorderStroke(1.dp, if (sel) g.accent else g.border), modifier = Modifier.clickable { kind = k }) {
                        Text(k, color = if (sel) g.accentInk else g.text, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                payload.sections.forEach { sec ->
                    val sel = secId == sec.id
                    Surface(shape = RoundedCornerShape(999.dp), color = if (sel) g.accent else g.glass, border = BorderStroke(1.dp, if (sel) g.accent else g.border), modifier = Modifier.clickable { secId = sec.id }) {
                        Text(sec.name, color = if (sel) g.accentInk else g.text, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                    }
                }
            }
            AlaisaiFieldInput(title, { title = it }, "العنوان")
            AlaisaiFieldInput(user, { user = it }, "اسم المستخدم / البريد")
            AlaisaiFieldInput(secret, { secret = it }, "كلمة المرور / الكود السرّي", visualTransformation = PasswordVisualTransformation())
            AlaisaiFieldInput(url, { url = it }, "الرابط (https://...)")
            AlaisaiFieldInput(note, { note = it }, "ملاحظة", singleLine = false, minLines = 2)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AlaisaiPillButton(
                    text = tr("تشفير وحفظ"),
                    enabled = title.isNotBlank(),
                    onClick = {
                        val saved = (base ?: VaultEntry(title = title.trim())).copy(sectionId = secId, kind = kind, title = title.trim(), username = user.trim(), secret = secret, url = url.trim(), note = note.trim())
                        val nextEntries = if (base != null) payload.entries.map { if (it.id == base.id) saved else it } else listOf(saved) + payload.entries
                        saveEncrypted(pass, payload.copy(entries = nextEntries))
                        toastMsg = "حُفظ العنصر مشفّراً"
                        showEntryDialog = false; editingEntry = null
                    },
                    containerColor = g.accent,
                    contentColor = g.accentInk,
                    modifier = Modifier.weight(1f),
                )
                AlaisaiPillButton("إلغاء", { showEntryDialog = false; editingEntry = null })
            }
        }
    }

    if (showChangePw) {
        var newPw by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        AddonScrollDialog(onDismiss = { showChangePw = false }) {
            Text(tr("تغيير كلمة مرور الخزنة"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
            AlaisaiFieldInput(newPw, { newPw = it; err = null }, "كلمة المرور الجديدة", visualTransformation = PasswordVisualTransformation())
            err?.let { Text(it, color = g.danger, style = MaterialTheme.typography.labelSmall) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AlaisaiPillButton("تحديث التشفير", enabled = newPw.length >= 6, onClick = {
                    val issue = AlaisaiCryptoEngine.passwordIssue(newPw)
                    if (issue != null) err = issue else {
                        saveEncrypted(newPw, payload)
                        unlockedPass = newPw
                        toastMsg = "تم تغيير كلمة المرور وإعادة التشفير"
                        showChangePw = false
                    }
                }, containerColor = g.accent, contentColor = g.accentInk, modifier = Modifier.weight(1f))
                AlaisaiPillButton("إلغاء", { showChangePw = false })
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 9: المتصفح السريع - بوابة المحترفين (ALL 9 categories & 30 real sites from v2.33.2)
// ─────────────────────────────────────────────────────────────────────────────

@Serializable
private data class PortalSite(
    val id: String = UUID.randomUUID().toString(),
    val category: String,
    val nameAr: String,
    val nameEn: String,
    val url: String,
    val colorHex: String = "#4CC9F0",
)

private fun parseColorSafe(hex: String, fallback: Color): Color = runCatching {
    val clean = hex.trim().removePrefix("#")
    val v = clean.toLong(16)
    when (clean.length) {
        6 -> Color(0xFF000000L or v)
        8 -> Color(v)
        else -> fallback
    }
}.getOrDefault(fallback)

private fun isAllowedPortalUrl(url: String): Boolean {
    val u = url.trim()
    return u.startsWith("https://") || u.startsWith("http://localhost") || u.startsWith("http://127.0.0.1")
}

// Exact 9 categories & 30 real sites from `/reference/Alaisai_OS_Pro_v2.33.2/addons/المتصفح السريع بوابة المحترفين/main.js`
private val DEFAULT_PORTAL_SITES = listOf(
    PortalSite("ai_1", "الذكاء الاصطناعي", "شات جي بي تي", "ChatGPT", "https://chatgpt.com/", "#10A37F"),
    PortalSite("ai_2", "الذكاء الاصطناعي", "جيميني", "Gemini", "https://gemini.google.com/", "#1A73E8"),
    PortalSite("ai_3", "الذكاء الاصطناعي", "ديب سيك", "DeepSeek", "https://www.deepseek.com/", "#2D5BFF"),
    PortalSite("ai_4", "الذكاء الاصطناعي", "كلود", "Claude", "https://claude.ai/", "#D97757"),
    PortalSite("sr_1", "البحث والتخزين", "جوجل", "Google", "https://www.google.com/", "#4285F4"),
    PortalSite("sr_2", "البحث والتخزين", "درايف", "Drive", "https://drive.google.com/", "#34A853"),
    PortalSite("sr_3", "البحث والتخزين", "إيرث", "Earth", "https://earth.google.com/", "#4285F4"),
    PortalSite("wd_1", "تطوير الويب", "في إس كود", "VS Code", "https://code.visualstudio.com/", "#007ACC"),
    PortalSite("wd_2", "تطوير الويب", "ستاك", "Stack", "https://stackoverflow.com/", "#F58025"),
    PortalSite("wd_3", "تطوير الويب", "إم دي إن", "MDN", "https://developer.mozilla.org/", "#8B949E"),
    PortalSite("wd_4", "تطوير الويب", "دبليو 3", "W3S", "https://www.w3schools.com/", "#04AA6D"),
    PortalSite("wd_5", "تطوير الويب", "جيت هاب", "GitHub", "https://github.com/", "#8B949E"),
    PortalSite("ds_1", "التصميم", "فيجما", "Figma", "https://www.figma.com/", "#F24E1E"),
    PortalSite("gm_1", "تطوير الألعاب", "يونيتي", "Unity", "https://unity.com/", "#8B949E"),
    PortalSite("gm_2", "تطوير الألعاب", "أنريل", "Unreal", "https://www.unrealengine.com/", "#8B949E"),
    PortalSite("gm_3", "تطوير الألعاب", "جودو", "Godot", "https://godotengine.org/", "#478CBF"),
    PortalSite("gm_4", "تطوير الألعاب", "بلندر", "Blender", "https://www.blender.org/", "#F5792A"),
    PortalSite("hs_1", "الاستضافة", "نتليفاي", "Netlify", "https://www.netlify.com/", "#00C7B7"),
    PortalSite("hs_2", "الاستضافة", "فيرسل", "Vercel", "https://vercel.com/", "#8B949E"),
    PortalSite("sc_1", "التواصل", "يوتيوب", "YouTube", "https://www.youtube.com/", "#FF0000"),
    PortalSite("sc_2", "التواصل", "فيسبوك", "Facebook", "https://www.facebook.com/", "#1877F2"),
    PortalSite("sc_3", "التواصل", "واتساب", "WhatsApp", "https://web.whatsapp.com/", "#25D366"),
    PortalSite("sc_4", "التواصل", "إنستغرام", "Instagram", "https://www.instagram.com/", "#E4405F"),
    PortalSite("sc_5", "التواصل", "تيك توك", "TikTok", "https://www.tiktok.com/", "#FE2C55"),
    PortalSite("sc_6", "التواصل", "إكس", "X (Twitter)", "https://x.com/", "#8B949E"),
    PortalSite("nw_1", "الأخبار", "بي بي سي", "BBC", "https://www.bbc.com/", "#BB1919"),
    PortalSite("nw_2", "الأخبار", "الجزيرة", "Al Jazeera", "https://www.aljazeera.net/", "#FAB915"),
    PortalSite("lc_1", "مشاريعي المحلية", "لوحة التحكم", "Dashboard", "http://127.0.0.1:8080", "#4CC9F0"),
    PortalSite("lc_2", "مشاريعي المحلية", "الخادم", "Server", "http://localhost:3000", "#F72585"),
    PortalSite("lc_3", "مشاريعي المحلية", "تطبيق Vite", "Vite", "http://localhost:5173", "#7209B7"),
)

@Composable
internal fun FastBrowserAddonWindow(
    localProfile: AddonLocalProfile = AddonLocalProfile(),
    lockEnabled: Boolean = false,
    onOpenProfileSecurity: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val g = LocalAlaisaiGlass.current

    var sites by remember { mutableStateOf(loadAddonData(context, "fast_browser_v2", DEFAULT_PORTAL_SITES)) }
    var search by remember { mutableStateOf("") }
    var catFilter by remember { mutableStateOf("") }
    var showAdd by remember { mutableStateOf(false) }

    fun persist(next: List<PortalSite>) {
        sites = next
        scope.launch(Dispatchers.IO) { saveAddonData(context, "fast_browser_v2", next) }
    }

    val allCats = remember(sites) { sites.map { it.category }.distinct() }
    val filtered = sites.filter {
        (catFilter.isEmpty() || it.category == catFilter) &&
            (search.isBlank() || it.nameAr.contains(search, ignoreCase = true) || it.nameEn.contains(search, ignoreCase = true) || it.category.contains(search, ignoreCase = true))
    }
    val grouped = remember(filtered) { filtered.groupBy { it.category } }

    Column(modifier = Modifier.fillMaxSize().background(g.panel).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            AddonAvatarCircle(
                name = localProfile.displayName.ifBlank { "المتصفح" },
                avatarDataUrl = localProfile.avatarDataUrl,
                emojiFallback = if (lockEnabled) "🔒" else "🌐",
                size = 34.dp,
                borderColor = if (lockEnabled) g.success else g.border,
                bgColor = g.panel2,
                textColor = g.accent,
                modifier = Modifier.clickable(onClick = onOpenProfileSecurity),
            )
            AlaisaiFieldInput(search, { search = it }, "ابحث في 30+ موقع وقسم...", modifier = Modifier.weight(1f))
            AlaisaiPillButton("➕", { showAdd = true }, containerColor = g.accent, contentColor = g.accentInk, borderColor = g.accent)
            AlaisaiPillButton("↺", { persist(DEFAULT_PORTAL_SITES) })
        }
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(shape = RoundedCornerShape(999.dp), color = if (catFilter.isEmpty()) g.accent else g.panel2, border = BorderStroke(1.dp, if (catFilter.isEmpty()) g.accent else g.border), modifier = Modifier.clickable { catFilter = "" }) {
                Text("${tr("الكل")} (${sites.size})", color = if (catFilter.isEmpty()) g.accentInk else g.text, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
            }
            allCats.forEach { cat ->
                val sel = catFilter == cat
                Surface(shape = RoundedCornerShape(999.dp), color = if (sel) g.accent else g.panel2, border = BorderStroke(1.dp, if (sel) g.accent else g.border), modifier = Modifier.clickable { catFilter = if (sel) "" else cat }) {
                    Text(cat, color = if (sel) g.accentInk else g.text, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                }
            }
        }
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            grouped.forEach { (cat, list) ->
                item(key = "cat_$cat") {
                    Text(cat, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = g.accent)
                }
                items(list.chunked(2), key = { row -> row.joinToString("_") { it.id } }) { pair ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { site ->
                            val brandColor = remember(site.colorHex) { parseColorSafe(site.colorHex, g.accent) }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(g.panel2)
                                    .border(BorderStroke(1.dp, brandColor.copy(alpha = 0.45f)), RoundedCornerShape(12.dp))
                                    .clickable {
                                        if (isAllowedPortalUrl(site.url)) {
                                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(site.url))) }
                                        }
                                    }
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier.size(26.dp).clip(CircleShape).background(brandColor.copy(alpha = 0.2f)).border(BorderStroke(1.dp, brandColor), CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(site.nameEn.take(1).uppercase(), color = brandColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Text("🗑", fontSize = 13.sp, modifier = Modifier.clickable { persist(sites.filterNot { it.id == site.id }) })
                                }
                                Text(site.nameAr, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = g.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(site.nameEn, style = MaterialTheme.typography.labelSmall, color = g.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }

    if (showAdd) {
        var nameAr by remember { mutableStateOf("") }
        var nameEn by remember { mutableStateOf("") }
        var cat by remember { mutableStateOf("روابط مخصصة") }
        var url by remember { mutableStateOf("https://") }
        AddonScrollDialog(onDismiss = { showAdd = false }) {
            Text(tr("إضافة موقع للبوابة"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
            AlaisaiFieldInput(nameAr, { nameAr = it }, "الاسم بالعربية")
            AlaisaiFieldInput(nameEn, { nameEn = it }, "الاسم بالإنجليزية")
            AlaisaiFieldInput(cat, { cat = it }, "القسم")
            AlaisaiFieldInput(url, { url = it }, "الرابط (https:// أو localhost)")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AlaisaiPillButton(
                    text = tr("إضافة"),
                    enabled = nameAr.isNotBlank() && isAllowedPortalUrl(url),
                    onClick = {
                        persist(sites + PortalSite(category = cat.trim().ifBlank { "روابط مخصصة" }, nameAr = nameAr.trim(), nameEn = nameEn.trim().ifBlank { nameAr.trim() }, url = url.trim()))
                        showAdd = false
                    },
                    containerColor = g.accent,
                    contentColor = g.accentInk,
                    modifier = Modifier.weight(1f),
                )
                AlaisaiPillButton("إلغاء", { showAdd = false })
            }
        }
    }
}
