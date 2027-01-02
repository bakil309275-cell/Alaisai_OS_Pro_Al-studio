package io.github.bakil309275.alaisai.feature.explorer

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import io.github.bakil309275.alaisai.core.design.util.alaisaiDialogSafePadding

/**
 * Pure native RTL Explorer UI matching `/reference/Alaisai_OS_Pro_v2.33.2/src/explorer.js`,
 * `narrow-3-explorer.png`, and `wide-3-explorer.png` using `core:design` tokens.
 */
@Composable
fun ExplorerScreen(
    source: ExplorerRootKind,
    currentDir: String,
    entries: List<ExplorerEntry>,
    query: String,
    sortField: ExplorerSortField,
    sortOrder: ExplorerSortOrder,
    loading: Boolean,
    errorMessage: String?,
    previewTitle: String?,
    previewContent: ExplorerPreviewContent?,
    hasSafFolder: Boolean,
    onSelectSource: (ExplorerRootKind) -> Unit,
    onNavigateDir: (String) -> Unit,
    onQueryChange: (String) -> Unit,
    onSelectSortField: (ExplorerSortField) -> Unit,
    onToggleSortOrder: () -> Unit,
    onOpenEntry: (ExplorerEntry) -> Unit,
    onRequestDelete: (ExplorerEntry) -> Unit,
    onDismissPreview: () -> Unit,
    onPickSafFolder: () -> Unit,
    onVerifyIntegrity: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val g = LocalAlaisaiGlass.current
    var pendingDelete by remember { mutableStateOf<ExplorerEntry?>(null) }

    val crumbs = remember(source, currentDir) {
        ExplorerPathGuard.breadcrumbs(source.labelAr, currentDir)
    }
    val parentDir = remember(currentDir) {
        val clean = currentDir.trim().trim('/')
        if (clean.isEmpty() || !clean.contains('/')) "" else clean.substringBeforeLast('/')
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(g.panel)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Source selector row (matches v2.33.2 tabs/chips style)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ExplorerPillChip(
                text = "🔒 ${ExplorerRootKind.SYSTEM_VAULT.labelAr}",
                selected = source == ExplorerRootKind.SYSTEM_VAULT,
                onClick = { onSelectSource(ExplorerRootKind.SYSTEM_VAULT) },
            )
            ExplorerPillChip(
                text = if (hasSafFolder) "📂 ${ExplorerRootKind.SAF_FOLDER.labelAr}" else tr("📥 ربط مجلد (SAF)"),
                selected = source == ExplorerRootKind.SAF_FOLDER,
                onClick = {
                    if (hasSafFolder) onSelectSource(ExplorerRootKind.SAF_FOLDER) else onPickSafFolder()
                },
            )
            if (source == ExplorerRootKind.SYSTEM_VAULT) {
                ExplorerPillChip(
                    text = tr("🛡 فحص السلامة"),
                    selected = false,
                    onClick = onVerifyIntegrity,
                )
            }
        }

        // Back button + pill breadcrumbs matching `src/explorer.js` `crumbs()`
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AlaisaiPillButton(
                text = tr("⬅ الرجوع"),
                onClick = { onNavigateDir(parentDir) },
                enabled = currentDir.isNotBlank(),
            )
            crumbs.forEachIndexed { idx, crumb ->
                val isLast = idx == crumbs.lastIndex
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isLast) g.accent.copy(alpha = 0.16f) else g.panel2,
                    border = BorderStroke(1.dp, if (isLast) g.accent else g.border),
                    modifier = Modifier.clickable { onNavigateDir(crumb.path) },
                ) {
                    Text(
                        text = crumb.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isLast) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = if (isLast) g.accent else g.text,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
                if (!isLast) {
                    Text("/", color = g.muted, style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        // Search input matching `.field`
        AlaisaiFieldInput(
            value = query,
            onValueChange = onQueryChange,
            placeholder = tr("ابحث بالاسم أو النوع..."),
            leadingContent = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = g.muted,
                    modifier = Modifier.size(18.dp),
                )
            },
        )

        // Sort pills row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ExplorerSortField.entries.forEach { field ->
                ExplorerPillChip(
                    text = field.labelAr,
                    selected = sortField == field,
                    onClick = { onSelectSortField(field) },
                )
            }
            ExplorerPillChip(
                text = if (sortOrder == ExplorerSortOrder.ASC) tr("↑ تصاعدي") else tr("↓ تنازلي"),
                selected = false,
                onClick = onToggleSortOrder,
            )
        }

        errorMessage?.let { err ->
            AlaisaiPanel(
                backgroundColor = g.dangerBtn.copy(alpha = 0.18f),
                borderColor = g.dangerBtn,
                contentPadding = 10.dp,
            ) {
                Text(
                    text = err,
                    color = g.danger,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        // Directory listing inside `--panel-2` rows matching narrow-3-explorer.png
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            when {
                loading -> {
                    CircularProgressIndicator(
                        color = g.accent,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                else -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        if (currentDir.isNotBlank()) {
                            item(key = "__parent__") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(g.panel2)
                                        .border(BorderStroke(1.dp, g.border), RoundedCornerShape(12.dp))
                                        .clickable { onNavigateDir(parentDir) }
                                        .padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text("↩", fontSize = 18.sp, color = g.accent)
                                    Text(
                                        text = tr(".. (المجلد الأب)"),
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                        color = g.text,
                                    )
                                }
                            }
                        }

                        if (entries.isEmpty()) {
                            item(key = "__empty__") {
                                AlaisaiPanel(
                                    backgroundColor = g.glass,
                                    contentPadding = 22.dp,
                                ) {
                                    Text(
                                        text = if (query.isBlank()) tr("📭 المجلد فارغ") else tr("لا توجد ملفات مطابقة للبحث"),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = g.muted,
                                    )
                                    Text(
                                        text = tr("يمكنك ربط مجلد من الجهاز عبر زر «إضافة ملفات أو مجلد» بالأسفل."),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = g.muted,
                                    )
                                }
                            }
                        } else {
                            items(entries, key = { "${it.sourceKind.name}:${it.id}" }) { entry ->
                                ExplorerEntryRow(
                                    entry = entry,
                                    onClick = {
                                        if (entry.isDirectory) onNavigateDir(entry.path) else onOpenEntry(entry)
                                    },
                                    onDelete = { pendingDelete = entry },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom signature cyan button matching `narrow-3-explorer.png` & `src/explorer.js`
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AlaisaiPillButton(
                text = tr("➕ إضافة ملفات أو مجلد"),
                onClick = onPickSafFolder,
                containerColor = g.accent,
                contentColor = g.accentInk,
                borderColor = g.accent,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp),
            )
            Text(
                text = tr("🧩 تعمل جميع الملفات داخل الخزنة المحلية المعزولة أو مجلد SAF الذي تختاره أنت."),
                style = MaterialTheme.typography.labelSmall,
                color = g.muted,
            )
        }
    }

    pendingDelete?.let { target ->
        Dialog(
            onDismissRequest = { pendingDelete = null },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .alaisaiDialogSafePadding()
                    .clickable { pendingDelete = null }
                    .padding(12.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                    Text(
                        text = tr("تأكيد الحذف"),
                        style = MaterialTheme.typography.titleLarge,
                        color = g.text,
                    )
                    Text(
                        text = "${tr("هل تريد حذف")} «${target.name}»؟",
                        style = MaterialTheme.typography.bodyMedium,
                        color = g.muted,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr("🗑 حذف"),
                            onClick = {
                                onRequestDelete(target)
                                pendingDelete = null
                            },
                            containerColor = g.dangerBtn,
                            contentColor = g.toolbarInk,
                            borderColor = g.dangerBtn,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = tr("إلغاء"),
                            onClick = { pendingDelete = null },
                        )
                    }
                }
            }
        }
    }

    if (previewTitle != null && previewContent != null) {
        Dialog(
            onDismissRequest = onDismissPreview,
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .alaisaiDialogSafePadding()
                    .clickable { onDismissPreview() }
                    .padding(12.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                    Text(
                        text = previewTitle,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    when (previewContent) {
                        is ExplorerPreviewContent.Text -> {
                            Column(
                                modifier = Modifier
                                    .heightIn(max = 320.dp)
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(g.field)
                                    .border(BorderStroke(1.dp, g.border), RoundedCornerShape(10.dp))
                                    .padding(10.dp)
                                    .verticalScroll(rememberScrollState()),
                            ) {
                                Text(
                                    text = previewContent.text,
                                    color = g.fieldText,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                )
                                if (previewContent.truncated) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = tr("تم اقتصاص المعاينة حفاظاً على الذاكرة."),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = g.accent,
                                    )
                                }
                            }
                        }

                        is ExplorerPreviewContent.ImageMeta -> {
                            Text(
                                text = "${tr("صورة")} (${previewContent.mimeType}) · ${ExplorerPathGuard.formatSize(previewContent.sizeBytes)}",
                                color = g.muted,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }

                        is ExplorerPreviewContent.MediaMeta -> {
                            Text(
                                text = "${tr("ملف وسائط")} (${previewContent.mimeType}) · ${ExplorerPathGuard.formatSize(previewContent.sizeBytes)}",
                                color = g.muted,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }

                        is ExplorerPreviewContent.Binary -> {
                            Text(
                                text = "${tr("ملف ثنائي")} (${previewContent.mimeType}) · ${ExplorerPathGuard.formatSize(previewContent.sizeBytes)}",
                                color = g.muted,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }

                        is ExplorerPreviewContent.TooLarge -> {
                            Text(
                                text = "${tr("حجم الملف")} (${ExplorerPathGuard.formatSize(previewContent.sizeBytes)}) ${tr("أكبر من حد المعاينة")} (${ExplorerPathGuard.formatSize(previewContent.maxPreviewBytes)}).",
                                color = g.muted,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                    AlaisaiPillButton(
                        text = tr("إغلاق"),
                        onClick = onDismissPreview,
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun ExplorerPillChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (selected) g.accent else g.panel2,
        border = BorderStroke(1.dp, if (selected) g.accent else g.border),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = if (selected) g.accentInk else g.text,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun ExplorerEntryRow(
    entry: ExplorerEntry,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    val emoji = when {
        entry.isDirectory -> "📁"
        entry.mimeType.startsWith("image/") -> "🖼"
        entry.mimeType.startsWith("video/") -> "🎬"
        entry.mimeType.startsWith("audio/") -> "🎧"
        entry.name.endsWith(".json", ignoreCase = true) -> "🧾"
        ExplorerPathGuard.isTextFile(entry.name, entry.mimeType) -> "📄"
        else -> "📦"
    }
    val badgeText = if (entry.isDirectory) {
        "${entry.childCount} عنصر"
    } else {
        ExplorerPathGuard.formatSize(entry.sizeBytes)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(g.panel2)
            .border(BorderStroke(1.dp, g.border), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(text = emoji, fontSize = 22.sp)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.name,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                color = g.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!entry.isDirectory) {
                Text(
                    text = entry.mimeType,
                    style = MaterialTheme.typography.labelSmall,
                    color = g.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = g.glass,
            border = BorderStroke(1.dp, g.border),
        ) {
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall,
                color = g.muted,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = g.dangerBtn,
            modifier = Modifier.clickable(onClick = onDelete),
        ) {
            Text(
                text = "🗑",
                fontSize = 14.sp,
                color = g.toolbarInk,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            )
        }
    }
}

/**
 * Reusable 5-level collapsible hierarchy Composable matching `src/tree.js`.
 */
@Composable
fun CollapsibleTreeView(
    nodes: List<TreeNode>,
    expandedIds: Set<String>,
    selectedId: String?,
    onToggleExpand: (String) -> Unit,
    onSelectNode: (TreeNode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val g = LocalAlaisaiGlass.current
    val rows = remember(nodes, expandedIds) {
        val visible = mutableListOf<FlatTreeRow>()
        fun walk(list: List<TreeNode>, depth: Int, parentId: String?, path: List<String>) {
            list.forEachIndexed { idx, node ->
                val nextPath = path + node.name
                visible.add(FlatTreeRow(node, depth, parentId, idx, nextPath))
                if (node.children.isNotEmpty() && node.id in expandedIds) {
                    walk(node.children, depth + 1, node.id, nextPath)
                }
            }
        }
        walk(nodes, 1, null, emptyList())
        visible
    }

    Column(modifier = modifier.fillMaxWidth()) {
        rows.forEach { row ->
            val hasChildren = row.node.children.isNotEmpty()
            val isExpanded = row.node.id in expandedIds
            val isSelected = row.node.id == selectedId
            Surface(
                color = if (isSelected) g.accent.copy(alpha = 0.16f) else g.panel2,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (isSelected) g.accent else g.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = ((row.depth - 1) * 16).dp, bottom = 4.dp)
                    .clickable { onSelectNode(row.node) },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (hasChildren) {
                        IconButton(
                            onClick = { onToggleExpand(row.node.id) },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                imageVector = if (isExpanded) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronLeft,
                                contentDescription = if (isExpanded) tr("طيّ") else tr("فتح"),
                                tint = g.text,
                            )
                        }
                    } else {
                        Spacer(Modifier.width(28.dp))
                    }
                    Text(
                        text = row.node.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isSelected) g.accent else g.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
