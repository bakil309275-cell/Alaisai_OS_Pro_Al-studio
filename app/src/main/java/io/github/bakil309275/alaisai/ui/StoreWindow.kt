package io.github.bakil309275.alaisai.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bakil309275.alaisai.core.design.component.AlaisaiFieldInput
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPanel
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPillButton
import io.github.bakil309275.alaisai.core.design.component.AlaisaiWindowToolbar
import io.github.bakil309275.alaisai.core.design.theme.LocalAlaisaiGlass
import io.github.bakil309275.alaisai.core.design.util.tr
import io.github.bakil309275.alaisai.core.network.model.CatalogAddonDto
import io.github.bakil309275.alaisai.feature.addons.RepoCatalogPublishHelper

/**
 * Exact native Addons Store matching `src/catalog.js`, `assets/css/app.css` (`.cat-row`),
 * and `catalog/index.json` (all 9 real addons in v2.33.2).
 */
@Composable
fun AddonStoreWindow(
    catalog: List<CatalogAddonDto>,
    installedIds: Set<String>,
    installedVersions: Map<String, String> = emptyMap(),
    loading: Boolean,
    onRefresh: () -> Unit,
    onInstall: (CatalogAddonDto) -> Unit,
    onRemove: (String) -> Unit,
    onClose: () -> Unit,
    onOpenAddon: (CatalogAddonDto) -> Unit = {},
    onImportPackage: ((Uri) -> Unit)? = null,
) {
    val g = LocalAlaisaiGlass.current
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onImportPackage?.invoke(uri)
    }
    var query by remember { mutableStateOf("") }
    val filtered = remember(catalog, query) {
        val q = query.trim()
        if (q.isEmpty()) catalog
        else catalog.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.description.contains(q, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(g.panel),
    ) {
        AlaisaiWindowToolbar(
            title = "🧩 ${tr("متجر الإضافات")}",
            onClose = onClose,
            extraActions = {
                if (onImportPackage != null) {
                    AlaisaiPillButton(
                        text = "+ ${tr("استيراد")}",
                        onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                        enabled = !loading,
                        containerColor = g.accent.copy(alpha = 0.16f),
                        contentColor = g.accent,
                        borderColor = g.accent.copy(alpha = 0.55f),
                    )
                }
                AlaisaiPillButton(
                    text = tr("↻ تحديث"),
                    onClick = onRefresh,
                    enabled = !loading,
                    containerColor = g.glass,
                    contentColor = g.toolbarInk,
                    borderColor = g.border,
                )
            },
        )
        if (loading) {
            LinearProgressIndicator(
                color = g.accent,
                trackColor = g.panel2,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AlaisaiFieldInput(
                value = query,
                onValueChange = { query = it },
                placeholder = tr("ابحث في إضافات العيسائي برو..."),
                leadingContent = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = g.muted,
                        modifier = Modifier.size(18.dp),
                    )
                },
            )
            Text(
                text = "${tr("عدد الإضافات المتاحة:")} ${filtered.size} · ${tr("تُثبّت مباشرة على سطح المكتب المحلي")}",
                style = MaterialTheme.typography.labelSmall,
                color = g.muted,
            )
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(filtered, key = { it.id }) { addon ->
                val isInstalled = addon.id in installedIds
                val installedVer = installedVersions[addon.id].orEmpty()
                val hasUpdate = isInstalled && RepoCatalogPublishHelper.compareSemver(addon.version, installedVer) > 0
                AlaisaiPanel(
                    borderColor = when {
                        hasUpdate -> g.accent.copy(alpha = 0.7f)
                        isInstalled -> g.success.copy(alpha = 0.55f)
                        else -> g.border
                    },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(g.glass)
                                .border(BorderStroke(1.dp, g.glassHeavy), RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(addon.icon.ifBlank { "🧩" }, fontSize = 25.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = addon.name.ifBlank { addon.id },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = g.text,
                            )
                            Text(
                                text = "${tr("الإصدار:")} ${addon.version} · ${addon.author} · ${(addon.size / 1024)} ${tr("ك.ب")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = g.muted,
                            )
                            if (addon.sha256.isNotBlank()) {
                                Text(
                                    text = tr("محزومة · تحقّق SHA-256"),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = g.success,
                                )
                            }
                        }
                    }

                    Text(
                        text = addon.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = g.muted,
                    )

                    // Exact `.cat-row .actions` bottom-aligned row so text never gets squeezed
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (isInstalled) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = g.success.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, g.success.copy(alpha = 0.5f)),
                                modifier = Modifier.weight(1f, fill = false),
                            ) {
                                Text(
                                    text = tr("✓ مثبّت"),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = g.success,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            if (hasUpdate) {
                                AlaisaiPillButton(
                                    text = tr("⬆ تحديث"),
                                    onClick = { onInstall(addon) },
                                    containerColor = g.warn,
                                    contentColor = g.accentInk,
                                    borderColor = g.warn,
                                )
                            }
                            AlaisaiPillButton(
                                text = tr("فتح"),
                                onClick = { onOpenAddon(addon) },
                                containerColor = g.accent,
                                contentColor = g.accentInk,
                                borderColor = g.accent,
                            )
                            AlaisaiPillButton(
                                text = tr("إزالة"),
                                onClick = { onRemove(addon.id) },
                                containerColor = g.dangerBtn,
                                contentColor = g.toolbarInk,
                                borderColor = g.dangerBtn,
                            )
                        } else {
                            AlaisaiPillButton(
                                text = tr("تثبيت"),
                                onClick = { onInstall(addon) },
                                containerColor = g.success,
                                contentColor = g.onSuccess,
                                borderColor = g.success,
                            )
                        }
                    }
                }
            }
        }
    }
}
