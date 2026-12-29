package io.github.bakil309275.alaisai.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.bakil309275.alaisai.core.design.component.AlaisaiFieldInput
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPanel
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPillButton
import io.github.bakil309275.alaisai.core.design.component.AlaisaiWindowToolbar
import io.github.bakil309275.alaisai.core.design.theme.LocalAlaisaiGlass
import io.github.bakil309275.alaisai.core.design.util.tr
import io.github.bakil309275.alaisai.core.design.util.QrCodeCanvas
import io.github.bakil309275.alaisai.core.design.util.QrCodeGenerator
import io.github.bakil309275.alaisai.core.network.api.RemoteJsonClient
import io.github.bakil309275.alaisai.core.network.model.ChannelConfigDto
import io.github.bakil309275.alaisai.core.network.model.SafeUrlHelper
import java.io.File
import java.io.FileOutputStream

@Composable
fun ChannelAnnouncementsWindow(
    channel: ChannelConfigDto,
    loading: Boolean,
    onRefresh: () -> Unit,
    onClose: () -> Unit,
    showToolbar: Boolean = true,
) {
    val g = LocalAlaisaiGlass.current
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(g.panel),
    ) {
        if (showToolbar) {
            AlaisaiWindowToolbar(
                title = "📣 ${tr("الإعلانات والمنشورات")}",
                onClose = onClose,
                extraActions = {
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
        }
        if (loading) {
            LinearProgressIndicator(color = g.accent, trackColor = g.panel2, modifier = Modifier.fillMaxWidth())
        }
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (channel.items.isEmpty()) {
                item {
                    AlaisaiPanel(backgroundColor = g.glass) {
                        Text(
                            text = tr("لا توجد إعلانات رسمية حالياً."),
                            style = MaterialTheme.typography.bodyMedium,
                            color = g.muted,
                        )
                    }
                }
            } else {
                items(channel.items, key = { it.id.ifBlank { it.title } }) { entry ->
                    AlaisaiPanel(
                        borderColor = if (entry.pin) g.accent else g.border,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = entry.title.ifBlank { "إعلان رسمي" },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = g.text,
                                modifier = Modifier.weight(1f),
                            )
                            if (entry.pin) {
                                Text(tr("📌 مثبّت"), style = MaterialTheme.typography.labelSmall, color = g.accent)
                            }
                        }
                        Text(
                            text = entry.body,
                            style = MaterialTheme.typography.bodyMedium,
                            color = g.text,
                        )
                        if (SafeUrlHelper.isSafeHttpsUrl(entry.link)) {
                            Surface(
                                color = g.glass,
                                border = BorderStroke(1.dp, g.border),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(entry.link.trim())))
                                        }
                                    },
                            ) {
                                Text(
                                    text = "🔗 ${entry.link}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = g.accent,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (channel.plans.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = tr("باقات العيسائي برو"),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                }
                items(channel.plans, key = { it.id }) { plan ->
                    AlaisaiPanel(contentPadding = 12.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = plan.label,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = g.text,
                            )
                            Text(
                                text = if (plan.price == "؟") "تواصل معنا" else "${plan.price} نقطة",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = g.accent,
                            )
                        }
                    }
                }
            }

            val c = channel.contact
            if (listOf(c.whatsapp, c.telegram, c.email, c.facebook, c.note).any { it.isNotBlank() }) {
                item {
                    AlaisaiPanel(backgroundColor = g.glass) {
                        Text(
                            text = tr("قنوات التواصل الرسمية"),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                        )
                        if (c.whatsapp.isNotBlank()) Text("${tr("واتساب:")} ${c.whatsapp}", style = MaterialTheme.typography.bodySmall, color = g.muted)
                        if (c.telegram.isNotBlank()) Text("${tr("تيليجرام:")} ${c.telegram}", style = MaterialTheme.typography.bodySmall, color = g.muted)
                        if (c.email.isNotBlank()) Text("${tr("البريد:")} ${c.email}", style = MaterialTheme.typography.bodySmall, color = g.muted)
                        if (c.facebook.isNotBlank()) Text("${tr("فيسبوك:")} ${c.facebook}", style = MaterialTheme.typography.bodySmall, color = g.muted)
                        if (c.note.isNotBlank()) Text(c.note, style = MaterialTheme.typography.bodySmall, color = g.muted)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShareAppWindow(
    onClose: () -> Unit,
    isOwner: Boolean = false,
) {
    val g = LocalAlaisaiGlass.current
    val context = LocalContext.current
    val url = RemoteJsonClient.PUBLIC_APP_URL
    var message by remember {
        mutableStateOf(
            "🌟 جرّب «العيسائي برو»: سطح مكتب تطبيقات يعمل بلا إنترنت على جوالك وحاسوبك.\n" +
                "• ملاحظات وتطبيقاتك في مكان واحد\n" +
                "• إضافات جاهزة للأطباء والمحامين والعقارات والسفر والخدمات الزراعية والتجارة\n" +
                "• تخزين يربط جهازك بدرايف وغيره، ومزامنة مشفّرة\n" +
                "مجاني، وبياناتك تبقى عندك 👇\n$url",
        )
    }
    var feedback by remember { mutableStateOf<String?>(null) }

    fun copy(text: String, okMsg: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Alaisai Pro", text))
        feedback = okMsg
    }

    fun openExternal(uriString: String) {
        if (!SafeUrlHelper.isSafeExternalShareUrl(uriString)) {
            feedback = "تم حظر الرابط لأسباب أمنية"
            return
        }
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uriString.trim())))
        }.onFailure {
            feedback = "تعذّر فتح التطبيق الخارجي"
        }
    }

    fun saveQrPng() {
        runCatching {
            val bmp = QrCodeGenerator.toBitmap(url, scale = 10, margin = 3)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "alaisai-pro-qr.png")
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/AlaisaiPro")
                }
                val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("insert failed")
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
            } else {
                val outFile = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "alaisai-pro-qr.png")
                FileOutputStream(outFile).use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
            }
            feedback = "تم حفظ رمز QR بنجاح ✅"
        }.onFailure {
            feedback = "تعذّر حفظ رمز QR"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(g.panel),
    ) {
        AlaisaiWindowToolbar(
            title = "📤 ${tr("شارك العيسائي برو")}",
            onClose = onClose,
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AlaisaiPanel {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White)
                            .padding(8.dp),
                    ) {
                        QrCodeCanvas(
                            content = url,
                            size = 188.dp,
                        )
                    }
                    Text(
                        text = tr("امسح الرمز بكاميرا الجوال لفتح التطبيق وتثبيته"),
                        style = MaterialTheme.typography.bodySmall,
                        color = g.muted,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = url,
                        style = MaterialTheme.typography.labelSmall,
                        color = g.accent,
                    )
                }
            }

            AlaisaiFieldInput(
                value = message,
                onValueChange = { message = it },
                placeholder = tr("رسالة المشاركة..."),
                singleLine = false,
                minLines = 4,
            )

            feedback?.let { msg ->
                AlaisaiPanel(
                    backgroundColor = g.accent.copy(alpha = 0.14f),
                    borderColor = g.accent,
                    contentPadding = 10.dp,
                ) {
                    Text(
                        text = msg,
                        color = g.accent,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            val encodedMsg = Uri.encode(message)
            val encodedUrl = Uri.encode(url)
            val encodedNoUrl = Uri.encode(message.replace(url, "").trim())

            AlaisaiPillButton(
                text = tr("📤 مشاركة"),
                onClick = {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, message)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "مشاركة العيسائي برو"))
                },
                containerColor = g.accent,
                contentColor = g.accentInk,
                borderColor = g.accent,
                modifier = Modifier.fillMaxWidth(),
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AlaisaiPillButton(text = tr("واتساب"), onClick = { openExternal("https://wa.me/?text=$encodedMsg") })
                AlaisaiPillButton(text = tr("تيليجرام"), onClick = { openExternal("https://t.me/share/url?url=$encodedUrl&text=$encodedNoUrl") })
                AlaisaiPillButton(text = tr("فيسبوك"), onClick = { openExternal("https://www.facebook.com/sharer/sharer.php?u=$encodedUrl") })
                AlaisaiPillButton(text = "X", onClick = { openExternal("https://twitter.com/intent/tweet?text=$encodedMsg") })
                AlaisaiPillButton(text = tr("بريد"), onClick = { openExternal("mailto:?subject=${Uri.encode("العيسائي برو")}&body=$encodedMsg") })
                AlaisaiPillButton(text = "📋 ${tr("نسخ الرسالة")}", onClick = { copy(message, "تم نسخ الرسالة ✅") })
                AlaisaiPillButton(text = "🔗 ${tr("نسخ الرابط")}", onClick = { copy(url, "تم نسخ الرابط ✅") })
                AlaisaiPillButton(text = "💾 ${tr("حفظ QR")}", onClick = ::saveQrPng)
            }

            if (isOwner) {
                AlaisaiPillButton(
                    text = tr("فتح صفحة المستودع الرسمي"),
                    onClick = { openExternal(RemoteJsonClient.PUBLIC_REPO_URL) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * Legacy compatibility wrapper delegating directly to [AlaisaiWindowToolbar] so every window
 * shares the exact `#111118` header bar and red `#B3134F` close button.
 */
@Composable
fun AlaisaiWindowHeader(
    title: String,
    @Suppress("UNUSED_PARAMETER") icon: ImageVector,
    onClose: () -> Unit,
    extraActions: @Composable () -> Unit = {},
) {
    AlaisaiWindowToolbar(
        title = title,
        onClose = onClose,
        extraActions = extraActions,
    )
}
