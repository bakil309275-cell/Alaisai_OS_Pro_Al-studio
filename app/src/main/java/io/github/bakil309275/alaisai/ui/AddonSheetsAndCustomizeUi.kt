package io.github.bakil309275.alaisai.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.bakil309275.alaisai.core.design.component.AlaisaiDialogFrame
import io.github.bakil309275.alaisai.core.design.component.AlaisaiFieldInput
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPanel
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPillButton
import io.github.bakil309275.alaisai.core.design.theme.LocalAlaisaiGlass
import io.github.bakil309275.alaisai.core.design.util.tr
import io.github.bakil309275.alaisai.feature.addons.AddonCustomField
import io.github.bakil309275.alaisai.feature.addons.AddonCustomSection
import io.github.bakil309275.alaisai.feature.addons.AddonCustomSectionEntry
import io.github.bakil309275.alaisai.feature.addons.AddonSchemaExtensions

internal data class AddonStatementSheet(
    val id: String,
    val title: String,
    val emoji: String,
    val headers: List<String>,
    val columnWidths: List<Dp> = emptyList(),
    val rows: List<List<String>>,
    val totalsRow: List<String>? = null,
    val numericPositiveCols: Set<Int> = emptySet(),
    val numericDangerCols: Set<Int> = emptySet(),
)

/**
 * Full-width scrollable 2D statement table modal with sticky header, sheet tabs,
 * totals footer row, TSV copy, plain-text share, and printable RTL HTML export.
 */
@Composable
internal fun AddonStatementsDialog(
    businessName: String,
    accentColor: Color,
    sheets: List<AddonStatementSheet>,
    initialSheetId: String? = null,
    onExportHtml: (AddonStatementSheet) -> Unit,
    onToast: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    if (sheets.isEmpty()) {
        onDismiss()
        return
    }
    val g = LocalAlaisaiGlass.current
    val context = LocalContext.current
    var activeSheetIdx by remember(initialSheetId, sheets.size) {
        val found = initialSheetId?.let { id -> sheets.indexOfFirst { it.id == id } } ?: -1
        mutableIntStateOf(if (found >= 0) found else 0)
    }
    val sheet = sheets.getOrElse(activeSheetIdx) { sheets.first() }
    val msgCopied = tr("تم نسخ الكشف إلى الحافظة (جاهز للّصق في إكسل أو واتساب)")
    val emptyMsg = tr("لا توجد بيانات مسجّلة في هذا الكشف بعد.")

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
                .padding(horizontal = 8.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            AlaisaiDialogFrame(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 720.dp)
                    .clickable(enabled = false) {},
            ) {
                // Sticky Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tr("📊 الكشوفات والجداول"),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                        )
                        Text(
                            text = "$businessName · ${sheet.rows.size} ${tr("سجل")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = g.muted,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = g.panel2,
                        border = BorderStroke(1.dp, g.border),
                        modifier = Modifier.clickable(onClick = onDismiss),
                    ) {
                        Text(
                            text = "✕",
                            color = g.text,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }

                // Horizontally Scrollable Sheet Tabs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    sheets.forEachIndexed { idx, s ->
                        val selected = idx == activeSheetIdx
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) accentColor else g.panel2,
                            border = BorderStroke(1.dp, if (selected) accentColor else g.border),
                            modifier = Modifier.clickable { activeSheetIdx = idx },
                        ) {
                            Text(
                                text = "${s.emoji} ${s.title}",
                                color = if (selected) Color.White else g.text,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            )
                        }
                    }
                }

                // 2D Scrollable Table Wrapper (horizontal + vertical)
                val hScroll = rememberScrollState()
                val vScroll = rememberScrollState()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(10.dp))
                        .border(BorderStroke(1.dp, g.border), RoundedCornerShape(10.dp))
                        .background(g.panel2),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(hScroll)
                            .verticalScroll(vScroll),
                    ) {
                        // Table Header Row (thead)
                        Row(
                            modifier = Modifier.background(accentColor.copy(alpha = 0.22f)),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            sheet.headers.forEachIndexed { cIdx, head ->
                                val w = sheet.columnWidths.getOrElse(cIdx) {
                                    if (head == "#") 42.dp else 112.dp
                                }
                                Text(
                                    text = head,
                                    color = g.text,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .width(w)
                                        .padding(horizontal = 6.dp, vertical = 9.dp),
                                )
                            }
                        }
                        HorizontalDivider(color = accentColor.copy(alpha = 0.45f))

                        // Table Body Rows (tbody)
                        if (sheet.rows.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .width(sheet.headers.indices.sumOf {
                                        sheet.columnWidths.getOrElse(it) { if (sheet.headers[it] == "#") 42.dp else 112.dp }.value.toInt()
                                    }.coerceAtLeast(260).dp)
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(emptyMsg, color = g.muted, style = MaterialTheme.typography.bodySmall)
                            }
                        } else {
                            sheet.rows.forEachIndexed { rIdx, row ->
                                val rowBg = if (rIdx % 2 == 1) g.panel.copy(alpha = 0.45f) else Color.Transparent
                                Row(
                                    modifier = Modifier.background(rowBg),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    sheet.headers.forEachIndexed { cIdx, head ->
                                        val w = sheet.columnWidths.getOrElse(cIdx) {
                                            if (head == "#") 42.dp else 112.dp
                                        }
                                        val cellVal = row.getOrNull(cIdx).orEmpty()
                                        val cellColor = when {
                                            cIdx in sheet.numericPositiveCols -> g.success
                                            cIdx in sheet.numericDangerCols -> g.danger
                                            else -> g.text
                                        }
                                        Text(
                                            text = cellVal.ifBlank { "—" },
                                            color = cellColor,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontSize = 12.sp,
                                                fontWeight = if (cIdx in sheet.numericPositiveCols || cIdx in sheet.numericDangerCols) FontWeight.Bold else FontWeight.Normal,
                                            ),
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .width(w)
                                                .padding(horizontal = 6.dp, vertical = 8.dp),
                                        )
                                    }
                                }
                                HorizontalDivider(color = g.border.copy(alpha = 0.55f))
                            }
                        }

                        // Totals Footer Row (tfoot)
                        sheet.totalsRow?.let { totals ->
                            Row(
                                modifier = Modifier.background(accentColor.copy(alpha = 0.16f)),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                sheet.headers.forEachIndexed { cIdx, head ->
                                    val w = sheet.columnWidths.getOrElse(cIdx) {
                                        if (head == "#") 42.dp else 112.dp
                                    }
                                    val cellColor = when {
                                        cIdx in sheet.numericPositiveCols -> g.success
                                        cIdx in sheet.numericDangerCols -> g.danger
                                        else -> g.text
                                    }
                                    Text(
                                        text = totals.getOrNull(cIdx).orEmpty(),
                                        color = cellColor,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        modifier = Modifier
                                            .width(w)
                                            .padding(horizontal = 6.dp, vertical = 9.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Sticky Action Footer (Copy TSV, Share, HTML Print Export, Close)
                HorizontalDivider(color = g.border)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AlaisaiPillButton(
                        text = tr("📋 نسخ"),
                        onClick = {
                            val tsv = AddonSchemaExtensions.buildStatementTableTsv(
                                title = "$businessName — ${sheet.title}",
                                headers = sheet.headers,
                                rows = sheet.rows,
                                totalsRow = sheet.totalsRow,
                            )
                            copyAddonText(context, sheet.title, tsv)
                            onToast(msgCopied)
                        },
                        containerColor = accentColor,
                        contentColor = Color.White,
                        borderColor = accentColor,
                    )
                    AlaisaiPillButton(
                        text = tr("📤 مشاركة"),
                        onClick = {
                            val txt = AddonSchemaExtensions.buildStatementShareText(
                                title = sheet.title,
                                businessName = businessName,
                                dateIso = todayIso(),
                                headers = sheet.headers,
                                rows = sheet.rows,
                                totalsRow = sheet.totalsRow,
                            )
                            shareAddonText(context, "${sheet.title} — $businessName", txt)
                        },
                    )
                    AlaisaiPillButton(
                        text = tr("🖨️ طباعة HTML"),
                        onClick = { onExportHtml(sheet) },
                    )
                    AlaisaiPillButton(
                        text = tr("إغلاق"),
                        onClick = onDismiss,
                    )
                }
            }
        }
    }
}

/**
 * Editable dropdown list modal (matching `openListManager` from the reference HTML).
 */
@Composable
internal fun AddonListManagerDialog(
    title: String,
    items: List<String>,
    onAdd: (String) -> Unit,
    onRename: (Int, String) -> Unit,
    onDelete: (Int) -> Unit,
    onResetDefaults: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    var newValue by remember { mutableStateOf("") }
    var editingIndex by remember { mutableStateOf<Int?>(null) }
    var editingText by remember { mutableStateOf("") }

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
                .padding(14.dp),
            contentAlignment = Alignment.Center,
        ) {
            AlaisaiDialogFrame(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 620.dp)
                    .clickable(enabled = false) {},
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "⚙️ ${tr("إدارة")}: $title",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = g.panel2,
                        border = BorderStroke(1.dp, g.border),
                        modifier = Modifier.clickable(onClick = onDismiss),
                    ) {
                        Text("✕", color = g.text, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                    }
                }
                HorizontalDivider(color = g.border)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items.forEachIndexed { idx, value ->
                        val isEditing = editingIndex == idx
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isEditing) g.accent.copy(alpha = 0.14f) else g.panel2)
                                .border(BorderStroke(1.dp, if (isEditing) g.accent else g.border), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (isEditing) {
                                AlaisaiFieldInput(
                                    value = editingText,
                                    onValueChange = { editingText = it },
                                    placeholder = title,
                                    modifier = Modifier.weight(1f),
                                )
                                AlaisaiPillButton(
                                    text = "✓",
                                    enabled = editingText.isNotBlank(),
                                    onClick = {
                                        onRename(idx, editingText)
                                        editingIndex = null
                                        editingText = ""
                                    },
                                    containerColor = g.accent,
                                    contentColor = g.accentInk,
                                    borderColor = g.accent,
                                )
                                AlaisaiPillButton("✕", onClick = { editingIndex = null; editingText = "" })
                            } else {
                                Text(value, color = g.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Text(
                                    text = "✏️",
                                    modifier = Modifier.clickable {
                                        editingIndex = idx
                                        editingText = value
                                    }.padding(horizontal = 4.dp),
                                )
                                if (items.size > 1) {
                                    Text(
                                        text = "🗑",
                                        modifier = Modifier.clickable { onDelete(idx) }.padding(horizontal = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = g.border)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AlaisaiFieldInput(
                        value = newValue,
                        onValueChange = { newValue = it },
                        placeholder = tr("قيمة جديدة"),
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(
                        text = tr("➕ إضافة"),
                        enabled = newValue.isNotBlank(),
                        onClick = {
                            onAdd(newValue)
                            newValue = ""
                        },
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onResetDefaults != null) {
                        AlaisaiPillButton(tr("استعادة الافتراضي"), onClick = onResetDefaults, modifier = Modifier.weight(1f))
                    }
                    AlaisaiPillButton(tr("إغلاق"), onClick = onDismiss, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * Tabbed customization manager modal: Customizable Lists, Dynamic Custom Fields, and Extra Sections/Tabs.
 */
@Composable
internal fun AddonCustomizeDialog(
    accentColor: Color,
    listDefs: List<Triple<String, String, List<String>>>, // (key, title, currentItems)
    moduleDefs: List<Pair<String, String>>, // (moduleId, displayLabel)
    customFields: Map<String, List<AddonCustomField>>,
    customSections: List<AddonCustomSection>,
    onOpenListManager: (String) -> Unit,
    onAddCustomField: (module: String, name: String, type: String) -> Unit,
    onRenameCustomField: (module: String, fieldId: String, newName: String) -> Unit,
    onDeleteCustomField: (module: String, fieldId: String) -> Unit,
    onAddSection: (title: String, emoji: String) -> Unit,
    onRenameSection: (sectionId: String, title: String, emoji: String) -> Unit,
    onDeleteSection: (sectionId: String) -> Unit,
    onOpenSection: (sectionId: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    var activeTab by remember { mutableIntStateOf(0) }
    var newSecTitle by remember { mutableStateOf("") }
    var newSecEmoji by remember { mutableStateOf(AddonSchemaExtensions.SECTION_EMOJIS.first()) }
    var editSecId by remember { mutableStateOf<String?>(null) }

    val tabs = listOf(tr("القوائم المنسدلة"), tr("الحقول المخصصة"), tr("الأقسام والأشرطة"))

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
                .padding(horizontal = 10.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            AlaisaiDialogFrame(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 700.dp)
                    .clickable(enabled = false) {},
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = tr("⚙️ مرونة التوسّع: القوائم والحقول والأقسام"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = g.panel2,
                        border = BorderStroke(1.dp, g.border),
                        modifier = Modifier.clickable(onClick = onDismiss),
                    ) {
                        Text("✕", color = g.text, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                    }
                }

                // Tabs
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    tabs.forEachIndexed { idx, label ->
                        val sel = activeTab == idx
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (sel) accentColor else g.panel2,
                            border = BorderStroke(1.dp, if (sel) accentColor else g.border),
                            modifier = Modifier.clickable { activeTab = idx },
                        ) {
                            Text(
                                text = label,
                                color = if (sel) Color.White else g.text,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
                HorizontalDivider(color = g.border)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    when (activeTab) {
                        0 -> {
                            Text(
                                text = tr("اضغط على أي قائمة لإضافة أو تعديل أو حذف عناصرها فوراً."),
                                style = MaterialTheme.typography.labelSmall,
                                color = g.muted,
                            )
                            listDefs.forEach { (key, title, items) ->
                                AlaisaiPanel(contentPadding = 11.dp) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = g.text)
                                            Text(
                                                text = items.take(5).joinToString(" · ") + if (items.size > 5) " (+${items.size - 5})" else "",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = g.muted,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        AlaisaiPillButton(
                                            text = "⚙️ ${tr("إدارة")}",
                                            onClick = { onOpenListManager(key) },
                                            containerColor = accentColor,
                                            contentColor = Color.White,
                                            borderColor = accentColor,
                                        )
                                    }
                                }
                            }
                        }

                        1 -> {
                            Text(
                                text = tr("أضف حقولاً مخصصة (نص / رقم / تاريخ) وستظهر تلقائياً في نماذج الإدخال وأعمدة الكشوفات."),
                                style = MaterialTheme.typography.labelSmall,
                                color = g.muted,
                            )
                            val allMods = moduleDefs + customSections.map { it.id to "${it.emoji} ${it.title}" }
                            allMods.forEach { (modId, modLabel) ->
                                val modFields = customFields[modId].orEmpty()
                                var newName by remember(modId) { mutableStateOf("") }
                                var newType by remember(modId) { mutableStateOf(AddonCustomField.TYPE_TEXT) }
                                var editingFieldId by remember(modId) { mutableStateOf<String?>(null) }
                                var editingFieldName by remember(modId) { mutableStateOf("") }

                                AlaisaiPanel(contentPadding = 10.dp) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(modLabel, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = accentColor)
                                        if (modFields.isEmpty()) {
                                            Text(tr("لا توجد حقول مخصصة بعد."), style = MaterialTheme.typography.labelSmall, color = g.muted)
                                        } else {
                                            modFields.forEach { f ->
                                                val isEd = editingFieldId == f.id
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(g.panel2)
                                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    if (isEd) {
                                                        AlaisaiFieldInput(editingFieldName, { editingFieldName = it }, tr("اسم الحقل"), modifier = Modifier.weight(1f))
                                                        AlaisaiPillButton("✓", onClick = {
                                                            onRenameCustomField(modId, f.id, editingFieldName)
                                                            editingFieldId = null
                                                        }, enabled = editingFieldName.isNotBlank())
                                                    } else {
                                                        Text(
                                                            text = "${f.name} (${AddonSchemaExtensions.customFieldTypeLabel(f.type)})",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = g.text,
                                                            modifier = Modifier.weight(1f),
                                                        )
                                                        Text("✏️", modifier = Modifier.clickable {
                                                            editingFieldId = f.id
                                                            editingFieldName = f.name
                                                        }.padding(horizontal = 2.dp))
                                                        Text("🗑", modifier = Modifier.clickable {
                                                            onDeleteCustomField(modId, f.id)
                                                        }.padding(horizontal = 2.dp))
                                                    }
                                                }
                                            }
                                        }
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                            AlaisaiFieldInput(newName, { newName = it }, tr("اسم الحقل الجديد"), modifier = Modifier.weight(1f))
                                            AlaisaiPillButton(
                                                text = "➕",
                                                enabled = newName.isNotBlank(),
                                                onClick = {
                                                    onAddCustomField(modId, newName, newType)
                                                    newName = ""
                                                },
                                                containerColor = accentColor,
                                                contentColor = Color.White,
                                                borderColor = accentColor,
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            AddonCustomField.ALL_TYPES.forEach { t ->
                                                val sel = newType == t
                                                Surface(
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = if (sel) accentColor else g.panel2,
                                                    border = BorderStroke(1.dp, if (sel) accentColor else g.border),
                                                    modifier = Modifier.clickable { newType = t },
                                                ) {
                                                    Text(
                                                        text = AddonSchemaExtensions.customFieldTypeLabel(t),
                                                        color = if (sel) Color.White else g.text,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        2 -> {
                            Text(
                                text = tr("أنشئ أقساماً وأشرطة إضافية (مثل: المشتريات، المصروفات، الموردين، فروع...) وتظهر فوراً في شريط التنقل مع كشف مستقل لكل قسم."),
                                style = MaterialTheme.typography.labelSmall,
                                color = g.muted,
                            )
                            customSections.forEach { sec ->
                                AlaisaiPanel(contentPadding = 10.dp) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(sec.emoji, fontSize = 20.sp)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(sec.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = g.text)
                                            Text("${sec.entries.size} ${tr("سجل")}", style = MaterialTheme.typography.labelSmall, color = g.muted)
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = accentColor.copy(alpha = 0.16f),
                                            modifier = Modifier.clickable { onOpenSection(sec.id); onDismiss() },
                                        ) {
                                            Text(tr("فتح"), color = accentColor, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                        }
                                        Text("✏️", modifier = Modifier.clickable {
                                            editSecId = sec.id
                                            newSecTitle = sec.title
                                            newSecEmoji = sec.emoji
                                        }.padding(horizontal = 2.dp))
                                        Text("🗑", modifier = Modifier.clickable { onDeleteSection(sec.id) }.padding(horizontal = 2.dp))
                                    }
                                }
                            }

                            HorizontalDivider(color = g.border)
                            Text(
                                text = if (editSecId != null) tr("تعديل القسم") else tr("➕ إضافة قسم / شريط جديد"),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = g.text,
                            )
                            AlaisaiFieldInput(newSecTitle, { newSecTitle = it }, tr("اسم القسم (مثال: المشتريات / المصروفات)"))
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                AddonSchemaExtensions.SECTION_EMOJIS.forEach { em ->
                                    val sel = newSecEmoji == em
                                    Surface(
                                        shape = RoundedCornerShape(9.dp),
                                        color = if (sel) accentColor.copy(alpha = 0.25f) else g.panel2,
                                        border = BorderStroke(1.dp, if (sel) accentColor else g.border),
                                        modifier = Modifier.clickable { newSecEmoji = em },
                                    ) {
                                        Text(em, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp))
                                    }
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AlaisaiPillButton(
                                    text = if (editSecId != null) tr("حفظ التعديل") else tr("➕ إضافة القسم"),
                                    enabled = newSecTitle.isNotBlank(),
                                    onClick = {
                                        val id = editSecId
                                        if (id != null) onRenameSection(id, newSecTitle, newSecEmoji)
                                        else onAddSection(newSecTitle, newSecEmoji)
                                        editSecId = null
                                        newSecTitle = ""
                                    },
                                    containerColor = accentColor,
                                    contentColor = Color.White,
                                    borderColor = accentColor,
                                    modifier = Modifier.weight(1f),
                                )
                                if (editSecId != null) {
                                    AlaisaiPillButton(tr("إلغاء"), onClick = { editSecId = null; newSecTitle = "" })
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = g.border)
                AlaisaiPillButton(tr("إغلاق"), onClick = onDismiss, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
internal fun AddonDynamicCustomFieldsEditor(
    fields: List<AddonCustomField>,
    values: Map<String, String>,
    onChange: (Map<String, String>) -> Unit,
) {
    if (fields.isEmpty()) return
    val g = LocalAlaisaiGlass.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = tr("حقول مخصصة"),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = g.accent,
        )
        fields.forEach { f ->
            val hintSuffix = when (f.type) {
                AddonCustomField.TYPE_NUMBER -> " (رقم)"
                AddonCustomField.TYPE_DATE -> " (YYYY-MM-DD)"
                else -> ""
            }
            AlaisaiFieldInput(
                value = values[f.id].orEmpty(),
                onValueChange = { nv -> onChange(values + (f.id to nv)) },
                placeholder = f.name + hintSuffix,
            )
        }
    }
}

@Composable
internal fun AddonCustomSectionEntryDialog(
    section: AddonCustomSection,
    currency: String,
    accentColor: Color,
    customFields: List<AddonCustomField>,
    editingEntry: AddonCustomSectionEntry?,
    onSave: (AddonCustomSectionEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    var title by remember(editingEntry?.id) { mutableStateOf(editingEntry?.title.orEmpty()) }
    var subtitle by remember(editingEntry?.id) { mutableStateOf(editingEntry?.subtitle.orEmpty()) }
    var amountText by remember(editingEntry?.id) { mutableStateOf(editingEntry?.amount?.takeIf { it > 0 }?.toString().orEmpty()) }
    var paidText by remember(editingEntry?.id) { mutableStateOf(editingEntry?.paid?.takeIf { it > 0 }?.toString().orEmpty()) }
    var date by remember(editingEntry?.id) { mutableStateOf(editingEntry?.date.orEmpty().ifBlank { todayIso() }) }
    var note by remember(editingEntry?.id) { mutableStateOf(editingEntry?.note.orEmpty()) }
    var cf by remember(editingEntry?.id) { mutableStateOf(editingEntry?.cf.orEmpty()) }

    AddonScrollDialog(onDismiss = onDismiss) {
        Text(
            text = if (editingEntry != null) "${tr("تعديل")}: ${editingEntry.title}" else "${section.emoji} ${tr("إضافة سجل في")} ${section.title}",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = g.text,
        )
        AlaisaiFieldInput(title, { title = it }, tr("البيان / العنوان"))
        AlaisaiFieldInput(subtitle, { subtitle = it }, tr("الجهة / التصنيف الفرعي (اختياري)"))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AlaisaiFieldInput(amountText, { amountText = it }, "${tr("المبلغ")} ($currency)", modifier = Modifier.weight(1f))
            AlaisaiFieldInput(paidText, { paidText = it }, "${tr("المدفوع")} ($currency)", modifier = Modifier.weight(1f))
        }
        AlaisaiFieldInput(date, { date = it }, tr("التاريخ (YYYY-MM-DD)"))
        AlaisaiFieldInput(note, { note = it }, tr("ملاحظات"), singleLine = false, minLines = 2)
        AddonDynamicCustomFieldsEditor(fields = customFields, values = cf, onChange = { cf = it })
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AlaisaiPillButton(
                text = tr("حفظ"),
                enabled = title.isNotBlank(),
                onClick = {
                    val saved = (editingEntry ?: AddonCustomSectionEntry(title = title.trim())).copy(
                        title = title.trim(),
                        subtitle = subtitle.trim(),
                        amount = amountText.toDoubleOrNull() ?: 0.0,
                        paid = paidText.toDoubleOrNull() ?: 0.0,
                        date = date.trim(),
                        note = note.trim(),
                        cf = cf,
                    )
                    onSave(saved)
                },
                containerColor = accentColor,
                contentColor = Color.White,
                borderColor = accentColor,
                modifier = Modifier.weight(1f),
            )
            AlaisaiPillButton(tr("إلغاء"), onClick = onDismiss)
        }
    }
}
