package io.github.bakil309275.alaisai.ui

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.bakil309275.alaisai.core.design.component.AlaisaiDialogFrame
import io.github.bakil309275.alaisai.core.design.component.AlaisaiFieldInput
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPanel
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPillButton
import io.github.bakil309275.alaisai.core.design.theme.LocalAlaisaiGlass
import io.github.bakil309275.alaisai.core.network.SharedOkHttpPool
import io.github.bakil309275.alaisai.core.network.model.PersonalServerEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.util.UUID
import io.github.bakil309275.alaisai.core.design.util.tr

private const val PREF_PERSONAL_SERVERS = "owner_personal_devices"
private const val KEY_LIST = "items_json"

private val SERVER_KINDS = listOf(
    "nas" to "قرص / تخزين شخصي (NAS)",
    "home" to "خادم منزلي / حاسوب",
    "rpi" to "Raspberry Pi",
    "vps" to "خادم سحابي (VPS)",
    "worker" to "Cloudflare Worker آخر",
    "webdav" to "WebDAV",
    "other" to "آخر",
)

private val SERVER_ROLES = listOf(
    "api" to "واجهة المنصة",
    "files" to "مخزن ملفات",
    "backup" to "نسخ احتياطي",
)

private fun validServerUrl(url: String): Boolean {
    val u = url.trim()
    return Regex("^(https://[\\w.-]+|http://(localhost|127\\.0\\.0\\.1))(:\\d+)?(/[\\w./-]*)?$").matches(u)
}

private fun loadServers(context: Context): List<PersonalServerEntry> {
    val raw = context.getSharedPreferences(PREF_PERSONAL_SERVERS, Context.MODE_PRIVATE)
        .getString(KEY_LIST, null) ?: return emptyList()
    return runCatching {
        Json.decodeFromString(ListSerializer(PersonalServerEntry.serializer()), raw)
    }.getOrDefault(emptyList())
}

private fun saveServers(context: Context, list: List<PersonalServerEntry>) {
    val raw = Json.encodeToString(ListSerializer(PersonalServerEntry.serializer()), list)
    context.getSharedPreferences(PREF_PERSONAL_SERVERS, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_LIST, raw)
        .apply()
}

private val sharedProbeClient by lazy {
    SharedOkHttpPool.newCleanBuilder(
        connectTimeoutSeconds = 7L,
        readTimeoutSeconds = 7L,
        writeTimeoutSeconds = 7L,
    ).build()
}

private suspend fun probeServer(entry: PersonalServerEntry): Pair<Boolean, String> =
    withContext(Dispatchers.IO) {
        if (!validServerUrl(entry.url)) return@withContext false to "رابط غير صالح"
        val base = entry.url.trim().trimEnd('/')
        val target = if (entry.role == "api") "$base/v1/health" else base
        val t0 = System.currentTimeMillis()
        runCatching {
            val req = Request.Builder().url(target).get().build()
            sharedProbeClient.newCall(req).execute().use { resp ->
                val ms = System.currentTimeMillis() - t0
                if (entry.role == "api") {
                    val body = resp.body?.byteStream()?.use { stream ->
                        SharedOkHttpPool.readBoundedBytes(stream, 64 * 1024).toString(Charsets.UTF_8)
                    }.orEmpty()
                    if (!resp.isSuccessful || !body.contains("\"ok\":true")) {
                        false to "ليس خادم العيسائي برو"
                    } else {
                        true to "يعمل ${ms}ms"
                    }
                } else {
                    true to "متاح ${ms}ms"
                }
            }
        }.getOrElse {
            false to "لا يمكن الوصول"
        }
    }

/**
 * 1:1 port of `src/devices.js` — Owner Personal Servers manager styled with `core:design` tokens.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PersonalDevicesTabContent() {
    val g = LocalAlaisaiGlass.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var servers by remember { mutableStateOf(loadServers(context)) }
    var results by remember { mutableStateOf<Map<String, Pair<Boolean, String>>>(emptyMap()) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var showAdd by remember { mutableStateOf(false) }

    var newName by remember { mutableStateOf("") }
    var newKind by remember { mutableStateOf("nas") }
    var newRole by remember { mutableStateOf("api") }
    var newUrl by remember { mutableStateOf("") }
    var newNote by remember { mutableStateOf("") }
    var newPrimary by remember { mutableStateOf(false) }

    fun updateAndSave(next: List<PersonalServerEntry>) {
        servers = next
        saveServers(context, next)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(g.panel),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text(
                text = tr("اربط أجهزتك الشخصية (NAS، خادم منزلي، Raspberry Pi، VPS، WebDAV) لتكون بديلاً أو مصدراً مستقلاً للمنصة. استعمل رابط https://."),
                style = MaterialTheme.typography.bodySmall,
                color = g.muted,
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AlaisaiPillButton(
                    text = tr("➕ إضافة جهاز"),
                    onClick = { showAdd = true },
                    containerColor = g.accent,
                    contentColor = g.accentInk,
                    borderColor = g.accent,
                    modifier = Modifier.weight(1f),
                )
                AlaisaiPillButton(
                    text = tr("📡 اختبار الكل"),
                    enabled = servers.isNotEmpty(),
                    onClick = {
                        statusMsg = "جارٍ اختبار الكل..."
                        scope.launch {
                            val next = results.toMutableMap()
                            for (s in servers) {
                                next[s.id] = probeServer(s)
                            }
                            results = next
                            statusMsg = null
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        statusMsg?.let { msg ->
            item {
                Text(msg, style = MaterialTheme.typography.labelSmall, color = g.accent)
            }
        }
        if (servers.isEmpty()) {
            item {
                AlaisaiPanel(backgroundColor = g.glass) {
                    Text(
                        text = tr("لا أجهزة شخصية مضافة بعد. اضغط «إضافة جهاز»."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = g.muted,
                    )
                }
            }
        } else {
            items(servers, key = { it.id }) { s ->
                val res = results[s.id]
                val kindLabel = SERVER_KINDS.firstOrNull { it.first == s.kind }?.second ?: s.kind
                val roleLabel = SERVER_ROLES.firstOrNull { it.first == s.role }?.second ?: s.role
                AlaisaiPanel(
                    borderColor = if (s.primary) g.accent else g.border,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = (if (s.primary) "⭐ " else "") + s.name,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = g.text,
                            )
                            Text(
                                text = "$kindLabel · $roleLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = g.muted,
                            )
                        }
                        Switch(
                            checked = s.enabled,
                            onCheckedChange = { on ->
                                updateAndSave(servers.map { if (it.id == s.id) it.copy(enabled = on) else it })
                            },
                        )
                    }
                    if (s.url.isNotBlank()) {
                        Text(s.url, style = MaterialTheme.typography.bodySmall, color = g.accent)
                    }
                    if (s.note.isNotBlank()) {
                        Text(s.note, style = MaterialTheme.typography.bodySmall, color = g.muted)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        res?.let { (ok, label) ->
                            val badgeColor = if (ok) g.success else g.danger
                            Surface(
                                color = badgeColor.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f)),
                                shape = RoundedCornerShape(999.dp),
                            ) {
                                Text(
                                    text = label,
                                    color = badgeColor,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        } ?: Spacer(Modifier.width(1.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AlaisaiPillButton(
                                text = tr("اختبار"),
                                onClick = {
                                    scope.launch {
                                        val r = probeServer(s)
                                        results = results + (s.id to r)
                                    }
                                },
                            )
                            AlaisaiPillButton(
                                text = tr("🗑 حذف"),
                                onClick = {
                                    updateAndSave(servers.filterNot { it.id == s.id })
                                    results = results - s.id
                                },
                                containerColor = g.dangerBtn,
                                contentColor = g.toolbarInk,
                                borderColor = g.dangerBtn,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        Dialog(
            onDismissRequest = { showAdd = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { showAdd = false }
                    .padding(12.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(
                    modifier = Modifier
                        .clickable(enabled = false) {}
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = tr("إضافة جهاز / خادم شخصي"),
                        style = MaterialTheme.typography.titleLarge,
                        color = g.text,
                    )
                    AlaisaiFieldInput(
                        value = newName,
                        onValueChange = { newName = it },
                        placeholder = tr("اسم الجهاز"),
                    )
                    AlaisaiFieldInput(
                        value = newUrl,
                        onValueChange = { newUrl = it },
                        placeholder = tr("الرابط (https://...)"),
                    )
                    Text(tr("النوع"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SERVER_KINDS.forEach { (k, lbl) ->
                            val sel = newKind == k
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (sel) g.accent else g.glass,
                                border = BorderStroke(1.dp, if (sel) g.accent else g.border),
                                modifier = Modifier.clickable { newKind = k },
                            ) {
                                Text(
                                    text = lbl,
                                    color = if (sel) g.accentInk else g.text,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                    ),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                    Text(tr("الدور"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SERVER_ROLES.forEach { (k, lbl) ->
                            val sel = newRole == k
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (sel) g.accent else g.glass,
                                border = BorderStroke(1.dp, if (sel) g.accent else g.border),
                                modifier = Modifier.clickable { newRole = k },
                            ) {
                                Text(
                                    text = lbl,
                                    color = if (sel) g.accentInk else g.text,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                    ),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                    AlaisaiFieldInput(
                        value = newNote,
                        onValueChange = { newNote = it },
                        placeholder = tr("ملاحظة (اختياري)"),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(tr("أولوية أساسية"), color = g.text, style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = newPrimary, onCheckedChange = { newPrimary = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr("حفظ"),
                            enabled = newName.isNotBlank() && validServerUrl(newUrl),
                            onClick = {
                                val entry = PersonalServerEntry(
                                    id = "d" + UUID.randomUUID().toString().take(8),
                                    name = newName.trim(),
                                    kind = newKind,
                                    role = newRole,
                                    url = newUrl.trim().trimEnd('/'),
                                    primary = newPrimary,
                                    note = newNote.trim(),
                                    enabled = true,
                                )
                                updateAndSave(servers + entry)
                                newName = ""
                                newUrl = ""
                                newNote = ""
                                newPrimary = false
                                showAdd = false
                            },
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = tr("إلغاء"),
                            onClick = { showAdd = false },
                        )
                    }
                }
            }
        }
    }
}
