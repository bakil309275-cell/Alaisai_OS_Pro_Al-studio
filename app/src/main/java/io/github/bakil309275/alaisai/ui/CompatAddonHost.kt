package io.github.bakil309275.alaisai.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.print.PrintAttributes
import android.print.PrintManager
import android.util.Base64
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.core.content.FileProvider
import io.github.bakil309275.alaisai.core.database.entity.DesktopShortcutEntity
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPanel
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPillButton
import io.github.bakil309275.alaisai.core.design.theme.LocalAlaisaiGlass
import io.github.bakil309275.alaisai.core.design.util.tr
import io.github.bakil309275.alaisai.core.security.AlaisaiCryptoEngine
import io.github.bakil309275.alaisai.feature.addons.FileAddonKvStore
import io.github.bakil309275.alaisai.feature.compat.CompatBridgeProtocol
import io.github.bakil309275.alaisai.feature.compat.CompatHostActionHandler
import io.github.bakil309275.alaisai.feature.compat.CompatPrintRequest
import io.github.bakil309275.alaisai.feature.compat.CompatSandboxBundle
import io.github.bakil309275.alaisai.feature.compat.CompatSandboxSession
import io.github.bakil309275.alaisai.feature.compat.CompatSandboxWebViewFactory
import io.github.bakil309275.alaisai.feature.compat.CompatSecurityPolicy
import io.github.bakil309275.alaisai.feature.compat.CompatShareRequest
import io.github.bakil309275.alaisai.feature.compat.CompatVaultPort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * Isolated per-add-on vault storage backing permission-gated `Alaisai.vault.*`.
 * Strictly confines every file inside `filesDir/compat_vault/<sha256(ns)>/` with zero access
 * to app credentials, tokens, or other add-on namespaces.
 */
private class ScopedCompatVaultPort(
    rootDir: File,
) : CompatVaultPort {
    private val kv = FileAddonKvStore(rootDir)

    override suspend fun listKeys(namespace: String): List<String> {
        requireAddonNamespace(namespace)
        return kv.keys(namespace)
    }

    override suspend fun getText(namespace: String, key: String): String? {
        requireAddonNamespace(namespace)
        return kv.get(namespace, key)
    }

    override suspend fun putText(namespace: String, key: String, name: String, value: String): Boolean {
        requireAddonNamespace(namespace)
        if (value.toByteArray(Charsets.UTF_8).size > CompatBridgeProtocol.MAX_VAULT_TEXT_BYTES) return false
        kv.set(namespace, key, value)
        return true
    }

    override suspend fun delete(namespace: String, key: String): Boolean {
        requireAddonNamespace(namespace)
        kv.remove(namespace, key)
        return true
    }

    private fun requireAddonNamespace(ns: String) {
        require(ns.startsWith("addon:") && ns.length > 6 && !ns.contains("..")) {
            "vault-namespace-denied"
        }
    }
}

/**
 * Sandboxed compatibility host embedding `:feature:compat-runtime` (`WebViewAssetLoader` +
 * unique virtual HTTPS origin + CSP + typed `WebMessageListener` bridge + persistent isolated KV).
 *
 * Strictly confined to add-on packages only — core Alaisai OS Pro screens remain 100% native Compose.
 * Capability-gated `print` and `share` requests always require explicit user confirmation.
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
    var pendingPrint by remember { mutableStateOf<CompatPrintRequest?>(null) }
    var pendingShare by remember { mutableStateOf<CompatShareRequest?>(null) }

    val kvStore = remember(context) {
        FileAddonKvStore(File(context.filesDir, "compat_kv"))
    }
    val vaultPort = remember(context) {
        ScopedCompatVaultPort(File(context.filesDir, "compat_vault"))
    }
    val hostActionHandler = remember {
        object : CompatHostActionHandler {
            override fun requestPrint(request: CompatPrintRequest) {
                pendingPrint = request
            }

            override fun requestShare(request: CompatShareRequest) {
                pendingShare = request
            }
        }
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

    pendingPrint?.let { req ->
        AlertDialog(
            onDismissRequest = { pendingPrint = null },
            containerColor = g.panel,
            titleContentColor = g.text,
            textContentColor = g.muted,
            title = { Text(tr("تأكيد الطباعة"), fontWeight = FontWeight.Bold) },
            text = {
                Text("${tr("تطلب الإضافة طباعة المستند:")} ${req.title}")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingPrint = null
                        launchSafePrintJob(context, req, onToast)
                    },
                ) {
                    Text(tr("طباعة"), color = g.accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPrint = null }) {
                    Text(tr("إلغاء"), color = g.muted)
                }
            },
        )
    }

    pendingShare?.let { req ->
        AlertDialog(
            onDismissRequest = { pendingShare = null },
            containerColor = g.panel,
            titleContentColor = g.text,
            textContentColor = g.muted,
            title = { Text(tr("تأكيد المشاركة"), fontWeight = FontWeight.Bold) },
            text = {
                val summary = if (!req.fileName.isNullOrBlank()) {
                    "${tr("ملف:")} ${req.fileName} (${req.mimeType})"
                } else {
                    req.text.take(140)
                }
                Text("${tr("تطلب الإضافة مشاركة المحتوى التالي عبر النظام:")}\n$summary")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingShare = null
                        launchSafeShareIntent(context, req, onToast)
                    },
                ) {
                    Text(tr("مشاركة"), color = g.accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingShare = null }) {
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
                                hostActionHandler = hostActionHandler,
                                vaultPort = vaultPort,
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

/**
 * Renders sanitized text/HTML in a locked-down print-only [WebView] (JS/file/network disabled)
 * and forwards it to Android's system [PrintManager].
 */
private fun launchSafePrintJob(
    context: Context,
    request: CompatPrintRequest,
    onToast: (String) -> Unit,
) {
    runCatching {
        val printWebView = WebView(context).apply {
            settings.javaScriptEnabled = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.blockNetworkLoads = true
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, req: WebResourceRequest?): Boolean = true

                override fun onPageFinished(view: WebView?, url: String?) {
                    val printManager = context.getSystemService(PrintManager::class.java) ?: return
                    val adapter = createPrintDocumentAdapter(request.title)
                    printManager.print(request.title, adapter, PrintAttributes.Builder().build())
                }
            }
        }
        if (request.isHtml) {
            val safeBody = "<html><head><meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; style-src 'unsafe-inline'\"></head><body>${request.content}</body></html>"
            printWebView.loadDataWithBaseURL(null, safeBody, "text/html", "UTF-8", null)
        } else {
            val escaped = android.text.TextUtils.htmlEncode(request.content)
            val html = "<html><body><pre style=\"white-space:pre-wrap;font-family:sans-serif\">$escaped</pre></body></html>"
            printWebView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
        }
    }.onFailure {
        onToast("تعذّر بدء الطباعة على هذا الجهاز")
    }
}

/**
 * Shares validated text or a sanitized cached file strictly via [FileProvider] (`compat_share/`).
 * Never exposes `file://` URIs, app-private directories, or secrets.
 */
private fun launchSafeShareIntent(
    context: Context,
    request: CompatShareRequest,
    onToast: (String) -> Unit,
) {
    runCatching {
        val b64 = request.base64Bytes
        val safeName = request.fileName?.let { CompatBridgeProtocol.sanitizeShareFileName(it) }
        if (!b64.isNullOrBlank() && safeName != null) {
            require(CompatBridgeProtocol.isAllowedShareMime(request.mimeType)) { "unsupported-mime-type" }
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            require(bytes.size <= CompatBridgeProtocol.MAX_SHARE_FILE_BYTES) { "file-too-large" }

            val shareDir = File(context.cacheDir, "compat_share").apply { mkdirs() }
            // Keep temp share cache tidy using deterministic hash prefix + sanitized name.
            val digest = AlaisaiCryptoEngine.toHex(
                MessageDigest.getInstance("SHA-256").digest(bytes),
            ).take(12)
            val target = File(shareDir, "${digest}_$safeName").canonicalFile
            val rootPrefix = shareDir.canonicalFile.path + File.separator
            require(target.path.startsWith(rootPrefix)) { "share-path-blocked" }
            target.writeBytes(bytes)

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                target,
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = request.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                if (request.text.isNotBlank()) putExtra(Intent.EXTRA_TEXT, request.text)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, request.title))
        } else {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TITLE, request.title)
                putExtra(Intent.EXTRA_TEXT, request.text)
            }
            context.startActivity(Intent.createChooser(intent, request.title))
        }
    }.onFailure {
        onToast("تعذّرت مشاركة المحتوى")
    }
}
