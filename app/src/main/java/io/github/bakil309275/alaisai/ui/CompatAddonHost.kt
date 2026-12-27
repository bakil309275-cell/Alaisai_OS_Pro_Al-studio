package io.github.bakil309275.alaisai.ui

import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.bakil309275.alaisai.core.database.entity.DesktopShortcutEntity
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPanel
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPillButton
import io.github.bakil309275.alaisai.core.design.theme.LocalAlaisaiGlass
import io.github.bakil309275.alaisai.feature.addons.FileAddonKvStore
import io.github.bakil309275.alaisai.feature.compat.CompatSandboxBundle
import io.github.bakil309275.alaisai.feature.compat.CompatSandboxSession
import io.github.bakil309275.alaisai.feature.compat.CompatSandboxWebViewFactory
import io.github.bakil309275.alaisai.feature.compat.CompatSecurityPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import io.github.bakil309275.alaisai.core.design.util.tr

/**
 * Sandboxed compatibility host embedding `:feature:compat-runtime` (`WebViewAssetLoader` +
 * unique virtual HTTPS origin + CSP + typed `WebMessageListener` bridge + persistent isolated KV).
 *
 * Strictly confined to add-on packages only — core Alaisai OS Pro screens remain 100% native Compose.
 */
@Composable
fun CompatAddonSandboxView(
    addon: DesktopShortcutEntity,
    onLoadBundle: suspend (DesktopShortcutEntity) -> Result<CompatSandboxBundle>,
    onToast: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val g = LocalAlaisaiGlass.current
    val context = LocalContext.current
    var reloadNonce by remember(addon.id) { mutableIntStateOf(0) }
    var loading by remember(addon.id, reloadNonce) { mutableStateOf(true) }
    var loadError by remember(addon.id, reloadNonce) { mutableStateOf<String?>(null) }
    var verifiedBundle by remember(addon.id, reloadNonce) { mutableStateOf<CompatSandboxBundle?>(null) }
    var rendererCrashed by remember(addon.id, reloadNonce) { mutableStateOf(false) }
    var pendingExternalUrl by remember { mutableStateOf<String?>(null) }

    val kvStore = remember(context) {
        FileAddonKvStore(File(context.filesDir, "compat_kv"))
    }

    LaunchedEffect(addon.id, reloadNonce) {
        loading = true
        loadError = null
        rendererCrashed = false
        val result = withContext(Dispatchers.IO) {
            onLoadBundle(addon)
        }
        result.onSuccess { bundle ->
            verifiedBundle = bundle
            loading = false
        }.onFailure { err ->
            verifiedBundle = null
            loadError = when (err.message) {
                "addon-package-not-installed" -> "لا توجد حزمة .alaisai-addon.json مثبّتة لهذه الإضافة بعد."
                "sha256-mismatch" -> "تعذّر التشغيل: بصمة سلامة الحزمة (SHA-256) غير مطابقة."
                else -> "تم إيقاف التشغيل لأسباب أمنية أو تلف في الحزمة (${err.message ?: "غير معروف"})."
            }
            loading = false
        }
    }

    pendingExternalUrl?.let { targetUrl ->
        AlertDialog(
            onDismissRequest = { pendingExternalUrl = null },
            containerColor = g.panel,
            titleContentColor = g.text,
            textContentColor = g.muted,
            title = { Text(tr("فتح رابط خارجي؟"), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(tr("تحاول هذه الإضافة المعزولة فتح رابط خارجي في متصفح النظام:"))
                    Text(
                        text = targetUrl.take(180),
                        style = MaterialTheme.typography.labelSmall,
                        color = g.accent,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingExternalUrl = null
                        if (CompatSecurityPolicy.isSafeExternalLaunchUrl(targetUrl)) {
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            }.onFailure {
                                onToast("لا يوجد تطبيق متاح لفتح هذا الرابط")
                            }
                        } else {
                            onToast("تم حظر الرابط لأسباب أمنية")
                        }
                    },
                ) {
                    Text(tr("فتح في المتصفح"), color = g.accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingExternalUrl = null }) {
                    Text(tr("إلغاء"), color = g.muted)
                }
            },
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(g.panel),
    ) {
        // Compact sandbox indicator bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(g.panel2)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = g.success.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, g.success.copy(alpha = 0.45f)),
            ) {
                Text(
                    text = tr("بيئة توافق معزولة · SHA-256"),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = g.success,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                )
            }
            Text(
                text = tr("دون اتصال · تخزين معزول"),
                style = MaterialTheme.typography.labelSmall,
                color = g.muted,
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            when {
                loading -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(color = g.accent)
                        Text(
                            text = tr("جارٍ التحقق من سلامة الحزمة وتشغيلها..."),
                            style = MaterialTheme.typography.bodySmall,
                            color = g.muted,
                        )
                    }
                }

                rendererCrashed -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AlaisaiPanel(borderColor = g.dangerBtn.copy(alpha = 0.6f)) {
                            Text(
                                text = tr("توقفت بيئة التشغيل المعزولة"),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = g.text,
                            )
                            Text(
                                text = tr("تم عزل الخلل دون التأثير على التطبيق الأساسي. يمكنك إعادة التشغيل الآن."),
                                style = MaterialTheme.typography.bodySmall,
                                color = g.muted,
                            )
                            AlaisaiPillButton(
                                text = tr("إعادة التشغيل"),
                                onClick = { reloadNonce++ },
                                containerColor = g.accent,
                                contentColor = g.accentInk,
                                borderColor = g.accent,
                            )
                        }
                    }
                }

                loadError != null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AlaisaiPanel(borderColor = g.dangerBtn.copy(alpha = 0.55f)) {
                            Text(
                                text = tr("تعذّر تشغيل الإضافة"),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = g.text,
                            )
                            Text(
                                text = loadError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = g.muted,
                                textAlign = TextAlign.Start,
                            )
                            AlaisaiPillButton(
                                text = tr("إعادة المحاولة"),
                                onClick = { reloadNonce++ },
                                containerColor = g.accent,
                                contentColor = g.accentInk,
                                borderColor = g.accent,
                            )
                        }
                    }
                }

                verifiedBundle != null -> {
                    val bundle = verifiedBundle!!
                    val sessionHolder = remember(bundle.addonId, bundle.sha256Seal, reloadNonce) {
                        runCatching {
                            CompatSandboxWebViewFactory.create(
                                context = context,
                                bundle = bundle,
                                kvStore = kvStore,
                                onToast = { msg -> onToast(msg) },
                                onBlockedNavigation = { blockedUrl ->
                                    if (CompatSecurityPolicy.isSafeExternalLaunchUrl(blockedUrl)) {
                                        pendingExternalUrl = blockedUrl
                                    } else {
                                        onToast("تم حظر التنقل غير الآمن داخل الإضافة")
                                    }
                                },
                                onRendererCrashed = { rendererCrashed = true },
                            ).also { session ->
                                session.webView.layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                                session.loadEntry()
                            }
                        }
                    }

                    val session: CompatSandboxSession? = sessionHolder.getOrNull()
                    if (session == null) {
                        val err = sessionHolder.exceptionOrNull()?.message ?: "تعذّر تهيئة بيئة التشغيل"
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            AlaisaiPanel(borderColor = g.dangerBtn.copy(alpha = 0.55f)) {
                                Text(
                                    text = tr("بيئة العرض غير متاحة"),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = g.text,
                                )
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = g.muted,
                                )
                            }
                        }
                    } else {
                        DisposableEffect(session) {
                            onDispose { session.dispose() }
                        }
                        AndroidView(
                            factory = { session.webView },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }
}
