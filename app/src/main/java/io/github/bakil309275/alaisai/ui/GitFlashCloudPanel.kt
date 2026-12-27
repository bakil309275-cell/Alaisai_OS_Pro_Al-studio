package io.github.bakil309275.alaisai.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.bakil309275.alaisai.core.design.component.AlaisaiDialogFrame
import io.github.bakil309275.alaisai.core.design.component.AlaisaiFieldInput
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPanel
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPillButton
import io.github.bakil309275.alaisai.core.design.theme.AlaisaiMonoFontFamily
import io.github.bakil309275.alaisai.core.design.theme.LocalAlaisaiGlass
import io.github.bakil309275.alaisai.core.design.util.tr
import io.github.bakil309275.alaisai.feature.sync.cloud.AlaisaiCloudGitFlashEngine
import io.github.bakil309275.alaisai.feature.sync.cloud.CloudGitFlashConfig
import io.github.bakil309275.alaisai.feature.sync.cloud.CloudLocalFileEntry
import io.github.bakil309275.alaisai.feature.sync.cloud.CloudManifestDiff
import io.github.bakil309275.alaisai.feature.sync.cloud.CloudManifestFile
import io.github.bakil309275.alaisai.feature.sync.cloud.CloudProjectSummary
import io.github.bakil309275.alaisai.feature.sync.cloud.CloudUploadFileEntry
import io.github.bakil309275.alaisai.feature.sync.cloud.OkHttpCloudHttpTransport
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Native Arabic RTL Alaisai Cloud backend panel inside [GitFlashWindow].
 *
 * Parity with `reference/Alaisai_OS_Pro_v2.33.2/src/gitflash.js` (lines 25–164 & 253–270):
 * - Encrypted `alc_...` key stored via Android Keystore / Google Tink (`SecureSessionStore`).
 * - Project listing, search, selection, and creation.
 * - Manifest tree browser with path search and hash-diff check before upload.
 * - Single-file upload/create, delete, parallel upload with cancel, publish + broken-ref check, and ZIP download link.
 */
@Composable
fun GitFlashCloudPanel(
    viewModel: AlaisaiWorkspaceViewModel,
    modifier: Modifier = Modifier,
) {
    val g = LocalAlaisaiGlass.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val transport = remember { OkHttpCloudHttpTransport(connectTimeoutSeconds = 20L, readTimeoutSeconds = 60L, writeTimeoutSeconds = 60L) }
    val engine = remember(transport) { AlaisaiCloudGitFlashEngine(transport) }
    val cancelFlag = remember { AtomicBoolean(false) }

    var cloudUrl by remember { mutableStateOf(AlaisaiCloudGitFlashEngine.DEFAULT_CLOUD_URL) }
    var cloudKey by remember { mutableStateOf("") }
    var connectedConfig by remember { mutableStateOf<CloudGitFlashConfig?>(null) }
    var accountEmail by remember { mutableStateOf("") }
    var projects by remember { mutableStateOf<List<CloudProjectSummary>>(emptyList()) }
    var projectQuery by remember { mutableStateOf("") }
    var selectedProject by remember { mutableStateOf<CloudProjectSummary?>(null) }
    var manifest by remember { mutableStateOf<List<CloudManifestFile>>(emptyList()) }
    var fileQuery by remember { mutableStateOf("") }
    var concurrency by remember { mutableIntStateOf(AlaisaiCloudGitFlashEngine.DEFAULT_CONCURRENCY) }
    var publishAfterUpload by remember { mutableStateOf(false) }

    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var statusText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var downloadLinkText by remember { mutableStateOf<String?>(null) }
    val logs = remember { mutableStateListOf<String>() }

    var showCreateProjectDialog by remember { mutableStateOf(false) }
    var newProjectName by remember { mutableStateOf("") }
    var showUploadFileDialog by remember { mutableStateOf(false) }
    var uploadPath by remember { mutableStateOf("") }
    var uploadContent by remember { mutableStateOf("") }
    var pendingDiff by remember { mutableStateOf<CloudManifestDiff?>(null) }
    var pendingUploadBytes by remember { mutableStateOf<ByteArray?>(null) }

    fun appendLog(prefix: String, msg: String) {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        logs.add("$ts  $prefix $msg")
        if (logs.size > 60) logs.removeAt(0)
    }

    suspend fun loadProjectManifest(cfg: CloudGitFlashConfig, project: CloudProjectSummary) {
        busy = true
        errorText = null
        try {
            val files = engine.getManifest(cfg, project.id)
            manifest = files
            statusText = "${project.name} · ${files.size}"
            appendLog("📂", "${project.name} (${files.size})")
        } catch (err: Exception) {
            errorText = err.message ?: "تعذّر تحميل ملفات المشروع"
            appendLog("❌", errorText.orEmpty())
        } finally {
            busy = false
        }
    }

    suspend fun connect(url: String, key: String) {
        val err = AlaisaiCloudGitFlashEngine.validateCloudConfig(url, key)
        if (err != null) {
            errorText = err
            return
        }
        val cfg = CloudGitFlashConfig(
            url = url.trim().trimEnd('/'),
            key = key.trim(),
            concurrency = concurrency,
            publishAfterUpload = publishAfterUpload,
        )
        busy = true
        errorText = null
        try {
            val me = engine.checkAccount(cfg)
            val list = engine.listProjects(cfg)
            viewModel.saveCloudKeyForSession(cfg.key)
            connectedConfig = cfg
            accountEmail = me.email
            projects = list
            statusText = if (me.email.isNotBlank()) "✅ ${me.email}" else "✅ متصل"
            appendLog("✅", "تم الاتصال بسحابة العيسائي (${list.size})")
            val first = selectedProject?.let { cur -> list.firstOrNull { it.id == cur.id } } ?: list.firstOrNull()
            selectedProject = first
            if (first != null) {
                loadProjectManifest(cfg, first)
            }
        } catch (e: Exception) {
            errorText = e.message ?: "تعذّر الاتصال بسحابة العيسائي"
            appendLog("❌", errorText.orEmpty())
        } finally {
            busy = false
        }
    }

    LaunchedEffect(Unit) {
        val savedKey = viewModel.getCloudKeyForSession().orEmpty()
        if (savedKey.isNotBlank()) {
            cloudKey = savedKey
        }
    }

    val filteredProjects = remember(projects, projectQuery) {
        AlaisaiCloudGitFlashEngine.filterProjects(projects, projectQuery)
    }
    val filteredManifest = remember(manifest, fileQuery) {
        val q = fileQuery.trim().lowercase()
        if (q.isEmpty()) manifest else manifest.filter { it.path.lowercase().contains(q) }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        if (errorText != null || statusText.isNotBlank()) {
            item {
                val isErr = errorText != null
                Surface(
                    color = if (isErr) g.danger.copy(alpha = 0.14f) else g.success.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, if (isErr) g.danger else g.success),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = errorText ?: statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = g.text,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }

        if (busy) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = g.accent,
                    )
                    AlaisaiPillButton(
                        text = tr("⏹ إيقاف الرفع"),
                        onClick = { cancelFlag.set(true) },
                        containerColor = g.dangerBtn,
                        contentColor = g.toolbarInk,
                        borderColor = g.dangerBtn,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // 1. Connection Card
        item {
            AlaisaiPanel(contentPadding = 12.dp) {
                Text(
                    text = tr("☁️ اتصال سحابة العيسائي"),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = g.text,
                )
                val activeCfg = connectedConfig
                if (activeCfg == null) {
                    AlaisaiFieldInput(
                        value = cloudUrl,
                        onValueChange = { cloudUrl = it },
                        placeholder = AlaisaiCloudGitFlashEngine.DEFAULT_CLOUD_URL,
                    )
                    AlaisaiFieldInput(
                        value = cloudKey,
                        onValueChange = { cloudKey = it },
                        placeholder = tr("مفتاح سحابة العيسائي (alc_…)"),
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    Text(
                        text = tr("يُحفظ المفتاح مشفّراً على جهازك فقط ولا يدخل النسخ الاحتياطية."),
                        style = MaterialTheme.typography.labelSmall,
                        color = g.muted,
                    )
                    AlaisaiPillButton(
                        text = if (busy) tr("جارٍ الاتصال…") else tr("🔗 اتصال وتحميل المشاريع"),
                        enabled = !busy,
                        onClick = { scope.launch { connect(cloudUrl, cloudKey) } },
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Text(
                        text = if (accountEmail.isNotBlank()) "✅ $accountEmail" else "✅ ${activeCfg.url}",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = g.success,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Checkbox(
                            checked = publishAfterUpload,
                            onCheckedChange = { publishAfterUpload = it },
                        )
                        Text(
                            text = tr("نشر تلقائي وفحص المراجع بعد الرفع"),
                            style = MaterialTheme.typography.bodySmall,
                            color = g.text,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr("↻ تحديث المشاريع"),
                            enabled = !busy,
                            onClick = { scope.launch { connect(activeCfg.url, activeCfg.key) } },
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = tr("قطع الاتصال"),
                            enabled = !busy,
                            onClick = {
                                connectedConfig = null
                                projects = emptyList()
                                selectedProject = null
                                manifest = emptyList()
                                statusText = ""
                                errorText = null
                                downloadLinkText = null
                            },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "${tr("التوازي")}: $concurrency",
                            style = MaterialTheme.typography.labelSmall,
                            color = g.muted,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = "4",
                            onClick = { concurrency = 4 },
                            containerColor = if (concurrency == 4) g.accent else g.glass,
                            contentColor = if (concurrency == 4) g.accentInk else g.text,
                        )
                        AlaisaiPillButton(
                            text = "8",
                            onClick = { concurrency = 8 },
                            containerColor = if (concurrency == 8) g.accent else g.glass,
                            contentColor = if (concurrency == 8) g.accentInk else g.text,
                        )
                        AlaisaiPillButton(
                            text = "16",
                            onClick = { concurrency = 16 },
                            containerColor = if (concurrency == 16) g.accent else g.glass,
                            contentColor = if (concurrency == 16) g.accentInk else g.text,
                        )
                    }
                }
            }
        }

        val activeCfg = connectedConfig
        if (activeCfg != null) {
            // 2. Projects Card (list, search, create)
            item {
                AlaisaiPanel(contentPadding = 12.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "${tr("📂 المشاريع السحابية")} (${projects.size})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = tr("➕ إنشاء مشروع"),
                            enabled = !busy,
                            onClick = {
                                newProjectName = ""
                                showCreateProjectDialog = true
                            },
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                        )
                    }
                    AlaisaiFieldInput(
                        value = projectQuery,
                        onValueChange = { projectQuery = it },
                        placeholder = tr("ابحث في المشاريع…"),
                    )
                    if (filteredProjects.isEmpty()) {
                        Text(
                            text = tr("لا توجد مشاريع مطابقة."),
                            style = MaterialTheme.typography.bodySmall,
                            color = g.muted,
                        )
                    } else {
                        filteredProjects.forEach { proj ->
                            val isSelected = selectedProject?.id == proj.id
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) g.accent.copy(alpha = 0.16f) else g.glass,
                                border = BorderStroke(1.dp, if (isSelected) g.accent else g.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !busy) {
                                        selectedProject = proj
                                        downloadLinkText = null
                                        scope.launch { loadProjectManifest(activeCfg, proj) }
                                    },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = proj.name,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                            color = g.text,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = listOfNotNull(
                                                proj.slug.takeIf { it.isNotBlank() },
                                                proj.status.takeIf { it.isNotBlank() },
                                            ).joinToString(" · "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = g.muted,
                                            maxLines = 1,
                                        )
                                    }
                                    if (isSelected) {
                                        Text("✓", color = g.accent, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Selected Project Actions & Manifest
            val curProj = selectedProject
            if (curProj != null) {
                item {
                    AlaisaiPanel(contentPadding = 12.dp) {
                        Text(
                            text = "${tr("⚡ عمليات المشروع")}: ${curProj.name}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AlaisaiPillButton(
                                text = tr("⬆ رفع ملف"),
                                enabled = !busy,
                                onClick = {
                                    uploadPath = ""
                                    uploadContent = ""
                                    showUploadFileDialog = true
                                },
                                containerColor = g.accent,
                                contentColor = g.accentInk,
                                borderColor = g.accent,
                                modifier = Modifier.weight(1f),
                            )
                            AlaisaiPillButton(
                                text = tr("🚀 نشر وفحص"),
                                enabled = !busy,
                                onClick = {
                                    scope.launch {
                                        busy = true
                                        errorText = null
                                        try {
                                            val pub = engine.publishProject(activeCfg, curProj.id, curProj.slug)
                                            statusText = "🌐 ${pub.url}"
                                            appendLog("🚀", pub.url)
                                            if (pub.missingAfterCheck.isEmpty()) {
                                                appendLog("✅", "كل الملفات المرجعية موجودة")
                                            } else {
                                                appendLog("⚠️", "ملفات ناقصة: ${pub.missingAfterCheck.size}")
                                            }
                                        } catch (err: Exception) {
                                            errorText = err.message ?: "فشل النشر"
                                            appendLog("❌", errorText.orEmpty())
                                        } finally {
                                            busy = false
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AlaisaiPillButton(
                                text = tr("⬇ رابط ZIP"),
                                enabled = !busy,
                                onClick = {
                                    scope.launch {
                                        busy = true
                                        errorText = null
                                        try {
                                            val dl = engine.createDownloadLink(activeCfg, curProj.id)
                                            downloadLinkText = dl.downloadUrl
                                            clipboard.setText(AnnotatedString(dl.downloadUrl))
                                            statusText = "⬇ ${dl.name} (${dl.fileCount})"
                                            appendLog("⬇", "تم نسخ رابط التنزيل: ${dl.name}")
                                        } catch (err: Exception) {
                                            errorText = err.message ?: "تعذّر إنشاء رابط ZIP"
                                            appendLog("❌", errorText.orEmpty())
                                        } finally {
                                            busy = false
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                            AlaisaiPillButton(
                                text = tr("↻ تحديث الملفات"),
                                enabled = !busy,
                                onClick = { scope.launch { loadProjectManifest(activeCfg, curProj) } },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        val dlUrl = downloadLinkText
                        if (!dlUrl.isNullOrBlank()) {
                            Text(
                                text = dlUrl,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = AlaisaiMonoFontFamily),
                                color = g.accent,
                            )
                        }
                        HorizontalDivider(color = g.border)
                        AlaisaiFieldInput(
                            value = fileQuery,
                            onValueChange = { fileQuery = it },
                            placeholder = tr("ابحث في ملفات المشروع…"),
                        )
                        if (filteredManifest.isEmpty()) {
                            Text(
                                text = tr("المشروع فارغ أو لا توجد ملفات مطابقة."),
                                style = MaterialTheme.typography.bodySmall,
                                color = g.muted,
                            )
                        } else {
                            filteredManifest.take(60).forEach { file ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = file.path,
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = AlaisaiMonoFontFamily),
                                            color = g.text,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (file.sha.isNotBlank()) {
                                            Text(
                                                text = file.sha.take(10),
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = AlaisaiMonoFontFamily),
                                                color = g.muted,
                                            )
                                        }
                                    }
                                    AlaisaiPillButton(
                                        text = tr("حذف"),
                                        enabled = !busy,
                                        onClick = {
                                            scope.launch {
                                                busy = true
                                                errorText = null
                                                try {
                                                    engine.deleteMany(activeCfg, curProj.id, listOf(file.path))
                                                    appendLog("🗑", file.path)
                                                    loadProjectManifest(activeCfg, curProj)
                                                } catch (err: Exception) {
                                                    errorText = err.message ?: "تعذّر الحذف"
                                                    appendLog("❌", errorText.orEmpty())
                                                } finally {
                                                    busy = false
                                                }
                                            }
                                        },
                                        containerColor = g.dangerBtn.copy(alpha = 0.2f),
                                        contentColor = g.danger,
                                        borderColor = g.dangerBtn.copy(alpha = 0.6f),
                                    )
                                }
                            }
                            if (filteredManifest.size > 60) {
                                Text(
                                    text = "+ ${filteredManifest.size - 60}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = g.muted,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Activity Log
        if (logs.isNotEmpty()) {
            item {
                AlaisaiPanel(contentPadding = 10.dp) {
                    Text(
                        text = tr("سجل العمليات"),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 160.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        logs.takeLast(12).forEach { line ->
                            Text(
                                text = line,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = AlaisaiMonoFontFamily),
                                color = g.muted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }

    // Create Project Dialog
    val createCfg = connectedConfig
    if (showCreateProjectDialog && createCfg != null) {
        val activeCfg = createCfg
        Dialog(
            onDismissRequest = { showCreateProjectDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .clickable { showCreateProjectDialog = false }
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                    Text(
                        text = tr("➕ إنشاء مشروع سحابي جديد"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    AlaisaiFieldInput(
                        value = newProjectName,
                        onValueChange = { newProjectName = it },
                        placeholder = tr("اسم المشروع"),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr("إنشاء"),
                            enabled = !busy && newProjectName.trim().isNotEmpty(),
                            onClick = {
                                val targetName = newProjectName.trim()
                                showCreateProjectDialog = false
                                scope.launch {
                                    busy = true
                                    errorText = null
                                    try {
                                        val created = engine.createProject(activeCfg, targetName)
                                        projects = (projects + created).distinctBy { it.id }
                                        selectedProject = created
                                        appendLog("🆕", created.name)
                                        loadProjectManifest(activeCfg, created)
                                    } catch (err: Exception) {
                                        errorText = err.message ?: "تعذّر إنشاء المشروع"
                                        appendLog("❌", errorText.orEmpty())
                                    } finally {
                                        busy = false
                                    }
                                }
                            },
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(text = tr("إلغاء"), onClick = { showCreateProjectDialog = false })
                    }
                }
            }
        }
    }

    // Upload File Dialog with Hash Diff check
    val uploadCfg = connectedConfig
    val uploadProj = selectedProject
    if (showUploadFileDialog && uploadCfg != null && uploadProj != null) {
        Dialog(
            onDismissRequest = { showUploadFileDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .clickable { showUploadFileDialog = false }
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                    Text(
                        text = tr("⬆ رفع ملف مع مطابقة البصمة"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    AlaisaiFieldInput(
                        value = uploadPath,
                        onValueChange = { uploadPath = it },
                        placeholder = "index.html",
                    )
                    AlaisaiFieldInput(
                        value = uploadContent,
                        onValueChange = { uploadContent = it },
                        placeholder = tr("محتوى الملف النصي…"),
                        singleLine = false,
                        minLines = 5,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr("فحص ورفع"),
                            enabled = !busy && AlaisaiCloudGitFlashEngine.isValidCloudPath(uploadPath.trim()),
                            onClick = {
                                val cleanPath = uploadPath.trim()
                                val rawBytes = uploadContent.toByteArray(Charsets.UTF_8)
                                val diff = AlaisaiCloudGitFlashEngine.compareManifest(
                                    localFiles = listOf(CloudLocalFileEntry(cleanPath, rawBytes)),
                                    remoteFiles = manifest,
                                )
                                pendingUploadBytes = rawBytes
                                pendingDiff = diff
                                showUploadFileDialog = false
                            },
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(text = tr("إلغاء"), onClick = { showUploadFileDialog = false })
                    }
                }
            }
        }
    }

    // Hash-Diff Confirmation Dialog
    val diffState = pendingDiff
    val bytesState = pendingUploadBytes
    val diffCfg = connectedConfig
    val diffProj = selectedProject
    if (diffState != null && bytesState != null && diffCfg != null && diffProj != null) {
        val activeCfg = diffCfg
        val curProj = diffProj
        val targetPath = uploadPath.trim()
        Dialog(
            onDismissRequest = { pendingDiff = null; pendingUploadBytes = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .clickable { pendingDiff = null; pendingUploadBytes = null }
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                    Text(
                        text = tr("🔍 نتيجة مطابقة البصمة (SHA-1)"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    Text(
                        text = "${tr("جديد")}: ${diffState.newFiles.size} • ${tr("مختلف")}: ${diffState.changedFiles.size} • ${tr("مطابق")}: ${diffState.sameFiles.size}",
                        style = MaterialTheme.typography.bodySmall,
                        color = g.text,
                    )
                    val stoppedLabel = tr("تم الإيقاف")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr("متابعة الرفع"),
                            enabled = !busy,
                            onClick = {
                                pendingDiff = null
                                pendingUploadBytes = null
                                cancelFlag.set(false)
                                progress = 0f
                                scope.launch {
                                    busy = true
                                    errorText = null
                                    try {
                                        val res = engine.uploadFilesParallel(
                                            cfg = activeCfg,
                                            projectId = curProj.id,
                                            files = listOf(
                                                CloudUploadFileEntry(
                                                    path = targetPath,
                                                    contentBase64 = AlaisaiCloudGitFlashEngine.encodeBase64(bytesState),
                                                    rawSizeBytes = bytesState.size.toLong(),
                                                ),
                                            ),
                                            concurrency = concurrency,
                                            isCancelled = cancelFlag,
                                            onProgress = { d, total ->
                                                progress = if (total > 0) d.toFloat() / total else 1f
                                            },
                                        )
                                        if (res.cancelled) {
                                            statusText = stoppedLabel
                                            appendLog("⏹", "تم إيقاف الرفع")
                                        } else {
                                            statusText = "✅ ${res.savedCount}"
                                            appendLog("✅", "تم رفع $targetPath")
                                            if (publishAfterUpload && res.savedCount > 0) {
                                                val pub = engine.publishProject(activeCfg, curProj.id, curProj.slug)
                                                appendLog("🚀", pub.url)
                                            }
                                            loadProjectManifest(activeCfg, curProj)
                                        }
                                    } catch (err: Exception) {
                                        errorText = err.message ?: "تعذّر الرفع"
                                        appendLog("❌", errorText.orEmpty())
                                    } finally {
                                        busy = false
                                        progress = 0f
                                    }
                                }
                            },
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = tr("إلغاء"),
                            onClick = { pendingDiff = null; pendingUploadBytes = null },
                        )
                    }
                }
            }
        }
    }
}
