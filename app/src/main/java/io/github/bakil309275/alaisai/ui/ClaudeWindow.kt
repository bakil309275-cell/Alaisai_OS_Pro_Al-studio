package io.github.bakil309275.alaisai.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.bakil309275.alaisai.core.design.component.AlaisaiDialogFrame
import io.github.bakil309275.alaisai.core.design.component.AlaisaiFieldInput
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPillButton
import io.github.bakil309275.alaisai.core.design.component.AlaisaiWindowToolbar
import io.github.bakil309275.alaisai.core.design.theme.LocalAlaisaiGlass
import io.github.bakil309275.alaisai.core.design.util.tr
import java.io.ByteArrayOutputStream

/**
 * Native Claude Assistant window matching `claude/ui.js` & `assets/css/app.css`:
 * - `#111118` toolbar with red `#B3134F` close button and `👤 للمالك` action
 * - Exact persona greeting & quick chips from `claude/persona.json`
 * - Calls `POST /v1/claude/ask` and `POST /v1/claude/escalate` with optional screenshot.
 */
@Composable
fun ClaudeAssistantWindow(
    online: Boolean,
    persona: ClaudePersonaDto,
    messages: List<ClaudeChatEntry>,
    busy: Boolean,
    escalateResult: String?,
    onAsk: (String) -> Unit,
    onEscalate: (String, String?) -> Unit,
    onClearEscalateResult: () -> Unit,
    onClose: () -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    val context = LocalContext.current
    val listState = rememberLazyListState()
    var input by remember { mutableStateOf("") }
    var showEscalateDialog by remember { mutableStateOf(false) }
    var escalateText by remember { mutableStateOf("") }
    var attachedShotDataUrl by remember { mutableStateOf<String?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            attachedShotDataUrl = runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val bitmap = BitmapFactory.decodeStream(stream) ?: return@use null
                    val maxDim = 900f
                    val scale = minOf(1f, maxDim / maxOf(bitmap.width, bitmap.height).toFloat())
                    val scaled = if (scale < 1f) {
                        Bitmap.createScaledBitmap(
                            bitmap,
                            (bitmap.width * scale).toInt().coerceAtLeast(1),
                            (bitmap.height * scale).toInt().coerceAtLeast(1),
                            true,
                        )
                    } else bitmap
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 70, out)
                    val encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                    "data:image/jpeg;base64,$encoded"
                }
            }.getOrNull()
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(g.panel),
    ) {
        AlaisaiWindowToolbar(
            title = "🤖 ${persona.name} — ${persona.title}",
            onClose = onClose,
            extraActions = {
                AlaisaiPillButton(
                    text = tr("👤 للمالك"),
                    onClick = { showEscalateDialog = true },
                    containerColor = g.glass,
                    contentColor = g.toolbarInk,
                    borderColor = g.border,
                )
            },
        )

        if (!online) {
            Surface(
                color = g.warn.copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = tr("أنت غير متصل حالياً — قد لا يتمكن كلود من الإجابة حتى يعود الاتصال."),
                    style = MaterialTheme.typography.bodySmall,
                    color = g.warn,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }

        escalateResult?.let { msg ->
            Surface(
                color = g.success.copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = g.success, modifier = Modifier.weight(1f))
                    Text(
                        text = tr("حسناً"),
                        color = g.accent,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clickable(onClick = onClearEscalateResult)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(messages) { entry ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (entry.fromUser) Arrangement.End else Arrangement.Start,
                ) {
                    Surface(
                        color = when {
                            entry.fromUser -> g.accent
                            entry.isRefused -> g.danger.copy(alpha = 0.14f)
                            else -> g.panel2
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = if (entry.fromUser) null else BorderStroke(1.dp, g.border),
                        modifier = Modifier.widthIn(max = 310.dp),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = entry.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (entry.fromUser) g.accentInk else g.text,
                            )
                            if (entry.isGap) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = tr("👤 تحويل السؤال للمالك"),
                                    color = g.accent,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clickable { showEscalateDialog = true }
                                        .padding(vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (busy) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = g.accent,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(tr("جارٍ التفكير..."), style = MaterialTheme.typography.bodySmall, color = g.muted)
                    }
                }
            }
        }

        // Exact pill quick chips from claude/persona.json
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            persona.chips.forEach { chip ->
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = g.glass,
                    border = BorderStroke(1.dp, g.border),
                    modifier = Modifier.clickable(enabled = !busy) { onAsk(chip) },
                ) {
                    Text(
                        text = chip,
                        style = MaterialTheme.typography.labelMedium,
                        color = g.text,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }

        HorizontalDivider(color = g.border)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(g.panel2)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AlaisaiFieldInput(
                value = input,
                onValueChange = { input = it },
                placeholder = tr("اكتب سؤالك عن استخدام العيسائي برو..."),
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (input.isNotBlank() && !busy) g.accent else g.glass)
                    .border(BorderStroke(1.dp, g.border), RoundedCornerShape(10.dp))
                    .clickable(enabled = input.isNotBlank() && !busy) {
                        val q = input
                        input = ""
                        onAsk(q)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = tr("إرسال"),
                    tint = if (input.isNotBlank() && !busy) g.accentInk else g.muted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }

    if (showEscalateDialog) {
        Dialog(
            onDismissRequest = { showEscalateDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { showEscalateDialog = false }
                    .padding(12.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                    Text(
                        text = tr("تحويل سؤال للمالك"),
                        style = MaterialTheme.typography.titleLarge,
                        color = g.text,
                    )
                    AlaisaiFieldInput(
                        value = escalateText,
                        onValueChange = { escalateText = it },
                        placeholder = tr("صف المشكلة أو سؤالك..."),
                        singleLine = false,
                        minLines = 3,
                    )
                    AlaisaiPillButton(
                        text = if (attachedShotDataUrl != null) tr("✅ تم إرفاق لقطة شاشة") else tr("🖼️ إرفاق لقطة شاشة (اختياري)"),
                        onClick = {
                            imagePicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr("إرسال للمالك"),
                            enabled = escalateText.isNotBlank(),
                            onClick = {
                                onEscalate(escalateText, attachedShotDataUrl)
                                escalateText = ""
                                attachedShotDataUrl = null
                                showEscalateDialog = false
                            },
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = tr("إلغاء"),
                            onClick = { showEscalateDialog = false },
                        )
                    }
                }
            }
        }
    }
}
