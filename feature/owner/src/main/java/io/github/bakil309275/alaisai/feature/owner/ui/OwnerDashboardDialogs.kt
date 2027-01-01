package io.github.bakil309275.alaisai.feature.owner.ui

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.vector.ImageVector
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
import io.github.bakil309275.alaisai.core.design.util.tr
import io.github.bakil309275.alaisai.core.network.model.ChannelAddonPolicyDto
import io.github.bakil309275.alaisai.core.network.model.ChannelContactDto
import io.github.bakil309275.alaisai.core.network.model.ChannelPlanDto
import io.github.bakil309275.alaisai.core.network.model.ChannelSettingsHelper
import io.github.bakil309275.alaisai.core.network.model.EcoGeoTargetDto
import io.github.bakil309275.alaisai.core.network.model.EcoGiftDto
import io.github.bakil309275.alaisai.core.network.model.EcoRewardedAdDto
import io.github.bakil309275.alaisai.core.network.model.RewardedAdHelper

// Extracted from OwnerDashboardScreen.kt (Batch E) for maintainability — zero behavior change.

@Composable
internal fun StatKpiCard(
    title: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val g = LocalAlaisaiGlass.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(g.panel2)
            .border(BorderStroke(1.dp, accent.copy(alpha = 0.4f)), RoundedCornerShape(16.dp))
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(6.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = accent,
        )
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = g.muted,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OwnerSelectionBar(
    selectedCount: Int,
    totalCount: Int,
    onSelectAll: () -> Unit,
    onClear: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    primaryActionLabel: String? = null,
    primaryActionTint: Color = Color.Unspecified,
    onPrimaryAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    secondaryActionTint: Color = Color.Unspecified,
    onSecondaryAction: (() -> Unit)? = null,
) {
    val g = LocalAlaisaiGlass.current
    AlaisaiPanel(
        backgroundColor = g.accent.copy(alpha = 0.12f),
        borderColor = g.accent.copy(alpha = 0.55f),
        contentPadding = 10.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${tr("محدد:")} $selectedCount / $totalCount",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = g.accent,
            )
            OwnerActionChip(tr("إلغاء"), g.muted, onClick = onClear)
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (selectedCount < totalCount) {
                OwnerActionChip(tr("تحديد الكل"), g.accent, onClick = onSelectAll)
            }
            OwnerActionChip(tr("📋 نسخ"), g.accent, onClick = onCopy)
            OwnerActionChip(tr("📤 مشاركة"), g.accent, onClick = onShare)
            if (secondaryActionLabel != null && onSecondaryAction != null) {
                OwnerActionChip(
                    secondaryActionLabel,
                    if (secondaryActionTint == Color.Unspecified) g.accent else secondaryActionTint,
                    onClick = onSecondaryAction,
                )
            }
            if (primaryActionLabel != null && onPrimaryAction != null) {
                OwnerActionChip(
                    primaryActionLabel,
                    if (primaryActionTint == Color.Unspecified) g.danger else primaryActionTint,
                    onClick = onPrimaryAction,
                )
            }
        }
    }
}

@Composable
internal fun <T> OwnerDropdownField(
    label: String,
    selectedText: String,
    options: List<Pair<T, String>>,
    enabled: Boolean = true,
    onSelect: (T) -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    var expanded by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (label.isNotBlank()) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = g.muted)
        }
        Box(modifier = Modifier.fillMaxWidth()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = g.glass,
                border = BorderStroke(1.dp, if (expanded) g.accent else g.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = enabled) { expanded = true },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = selectedText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (enabled) g.text else g.muted,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = if (expanded) g.accent else g.muted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier
                    .background(g.panel2)
                    .heightIn(max = 280.dp),
            ) {
                options.forEach { (value, text) ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (text == selectedText) g.accent else g.text,
                                fontWeight = if (text == selectedText) FontWeight.Bold else FontWeight.Normal,
                            )
                        },
                        onClick = {
                            expanded = false
                            onSelect(value)
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun RewardedAdEditorDialog(
    initial: EcoRewardedAdDto?,
    availableGifts: List<EcoGiftDto>,
    geoTargets: List<EcoGeoTargetDto>,
    busy: Boolean,
    onUploadVideo: (
        uri: Uri,
        fileName: String,
        mimeType: String,
        onProgress: (Int) -> Unit,
        onResult: (Result<String>) -> Unit,
    ) -> Unit,
    onDismiss: () -> Unit,
    onSave: (EcoRewardedAdDto, targetId: String, gateType: String) -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    val context = LocalContext.current
    val initialBinding = remember(initial?.id, geoTargets) {
        initial?.id?.let { RewardedAdHelper.findAdBinding(geoTargets, it) }
    }
    var title by remember(initial?.id) { mutableStateOf(initial?.title.orEmpty()) }
    var sponsor by remember(initial?.id) { mutableStateOf(initial?.sponsor.orEmpty()) }
    var selectedTargetId by remember(initial?.id) { mutableStateOf(initialBinding?.first?.id.orEmpty()) }
    var selectedGateType by remember(initial?.id) { mutableStateOf(initialBinding?.second?.gateType ?: "optional") }
    var mediaMode by remember(initial?.id) {
        mutableStateOf(
            if (initial == null) "upload"
            else RewardedAdHelper.normalizeMediaMode(initial.mediaMode),
        )
    }
    var videoUrl by remember(initial?.id) { mutableStateOf(initial?.videoUrl.orEmpty()) }
    var videoName by remember(initial?.id) { mutableStateOf(initial?.videoName.orEmpty()) }
    var pickedVideoUri by remember(initial?.id) { mutableStateOf<Uri?>(null) }
    var pickedVideoMime by remember(initial?.id) { mutableStateOf("video/mp4") }
    var pickedVideoSizeText by remember(initial?.id) { mutableStateOf("") }
    var ownsVideoRights by remember(initial?.id) { mutableStateOf(false) }
    var uploadingVideo by remember(initial?.id) { mutableStateOf(false) }
    var uploadProgress by remember(initial?.id) { mutableIntStateOf(0) }
    var uploadError by remember(initial?.id) { mutableStateOf<String?>(null) }
    var uploadDoneUrl by remember(initial?.id) { mutableStateOf(initial?.videoUrl.orEmpty().takeIf { RewardedAdHelper.isValidVideoUrl(it) }.orEmpty()) }
    var durationText by remember(initial?.id) {
        mutableStateOf((initial?.duration ?: RewardedAdHelper.DEFAULT_DURATION_SEC).toString())
    }
    var rewardType by remember(initial?.id) {
        mutableStateOf(RewardedAdHelper.normalizeRewardType(initial?.rewardType.orEmpty()))
    }
    var giftId by remember(initial?.id, availableGifts) {
        mutableStateOf(
            initial?.giftId?.takeIf { it.isNotBlank() }
                ?: availableGifts.firstOrNull()?.id.orEmpty(),
        )
    }
    var amountText by remember(initial?.id) {
        mutableStateOf(if ((initial?.amount ?: 0.0) > 0.0) initial?.amount.toString() else "0.25")
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri: Uri? ->
        if (uri != null) {
            var resolvedSize = -1L
            val resolvedName = runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            resolvedSize = cursor.getLong(sizeIdx)
                        }
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) cursor.getString(nameIdx) else null
                    } else null
                }
            }.getOrNull().orEmpty().ifBlank { uri.lastPathSegment.orEmpty().ifBlank { "video.mp4" } }
            val resolvedMime = context.contentResolver.getType(uri)?.trim()?.lowercase().orEmpty()
                .ifBlank { "video/mp4" }
            pickedVideoUri = uri
            pickedVideoMime = resolvedMime
            pickedVideoSizeText = if (resolvedSize > 0L) {
                "%.1f MB".format(java.util.Locale.US, resolvedSize / (1024.0 * 1024.0))
            } else ""
            videoName = resolvedName.take(RewardedAdHelper.MAX_VIDEO_NAME_LEN)
            mediaMode = "upload"
            uploadError = null
            uploadDoneUrl = ""
            videoUrl = ""
        }
    }

    val mediaModeOptions = listOf(
        "upload" to tr("🎥 رفع فيديو من الجهاز"),
        "url" to tr("🔗 رابط فيديو"),
        "banner" to tr("🖼️ بطاقة إعلان"),
    )
    val rewardTypeOptions = listOf(
        "gift" to tr("هدية مجانية"),
        "balance" to tr("رصيد للمحفظة"),
    )
    val giftOptions = remember(availableGifts) {
        availableGifts.map { gift ->
            val priceStr = "%.2f".format(java.util.Locale.US, gift.price)
            val display = listOfNotNull(
                gift.icon.takeIf { it.isNotBlank() },
                gift.name.ifBlank { gift.id },
                "(${priceStr}$)",
            ).joinToString(" ")
            gift.id to display
        }
    }
    val selectedGiftLabel = giftOptions.firstOrNull { it.first == giftId }?.second
        ?: tr("اختر هدية من المتجر")

    val requiresVideoUrl = mediaMode == "url" || mediaMode == "upload"
    val urlInvalid = requiresVideoUrl && videoUrl.isNotBlank() && !RewardedAdHelper.isValidVideoUrl(videoUrl)
    val videoUrlMissing = requiresVideoUrl && videoUrl.isBlank()
    val giftMissing = rewardType == "gift" && giftId.isBlank()
    val amountInvalid = rewardType == "balance" && (amountText.trim().toDoubleOrNull() ?: 0.0) < RewardedAdHelper.MIN_AMOUNT
    val isBusy = busy || uploadingVideo

    fun buildRewardLabel(): String = if (rewardType == "gift") {
        val gItem = availableGifts.firstOrNull { it.id == giftId }
        if (gItem != null) {
            val priceStr = "%.2f".format(java.util.Locale.US, gItem.price)
            "هدية ${gItem.icon} ${gItem.name} (${priceStr}$)".trim()
        } else {
            "هدية مجانية"
        }
    } else {
        val amt = (amountText.trim().toDoubleOrNull() ?: 0.0).coerceAtLeast(RewardedAdHelper.MIN_AMOUNT)
        val pts = Math.round(amt * 100.0)
        "رصيد ${"%.2f".format(java.util.Locale.US, amt)}$ ($pts نقطة)"
    }

    val noTargetText = tr("بدون تحديد")
    val targetOptions = remember(geoTargets, noTargetText) {
        listOf("" to noTargetText) + geoTargets.map { t -> t.id to "${t.name} (${t.type})" }
    }
    val selectedTargetLabel = targetOptions.firstOrNull { it.first == selectedTargetId }?.second ?: noTargetText
    val gateOptions = RewardedAdHelper.GATE_TYPES.map { (k, lbl) -> k to tr(lbl) }
    val selectedGateLabel = gateOptions.firstOrNull { it.first == selectedGateType }?.second ?: tr("اختياري (مكافأة فقط)")

    Dialog(
        onDismissRequest = { if (!uploadingVideo) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(g.dialogScrim)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .clickable(enabled = !uploadingVideo, onClick = onDismiss)
                .padding(horizontal = 14.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                // Pinned Header
                Text(
                    text = if (initial == null) tr("➕ إضافة إعلان / فيديو") else tr("✏️ تعديل إعلان / فيديو"),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = g.text,
                )

                // Scrollable Form Body (keeps footer buttons permanently above Android navigation bar)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(tr("العنوان:"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                        AlaisaiFieldInput(value = title, onValueChange = { title = it }, placeholder = tr("عنوان الإعلان"))
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(tr("المعلن:"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                        AlaisaiFieldInput(value = sponsor, onValueChange = { sponsor = it }, placeholder = tr("اسم الراعي (اختياري)"))
                    }

                    OwnerDropdownField(
                        label = tr("نوع المحتوى:"),
                        selectedText = mediaModeOptions.firstOrNull { it.first == mediaMode }?.second ?: tr("🖼️ بطاقة إعلان"),
                        options = mediaModeOptions,
                        enabled = !isBusy,
                        onSelect = { next ->
                            mediaMode = next
                            uploadError = null
                        },
                    )

                    when (mediaMode) {
                        "upload" -> {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(tr("ملف الفيديو:"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = g.glass,
                                    border = BorderStroke(1.dp, g.border),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        AlaisaiPillButton(
                                            text = tr("اختيار ملفّ"),
                                            enabled = !isBusy,
                                            onClick = { videoPicker.launch("video/*") },
                                            containerColor = g.panel2,
                                            contentColor = g.text,
                                            borderColor = g.border,
                                        )
                                        Text(
                                            text = if (videoName.isNotBlank()) {
                                                listOf(
                                                    "✅ $videoName",
                                                    pickedVideoSizeText.takeIf { it.isNotBlank() }?.let { "($it)" }.orEmpty(),
                                                ).filter { it.isNotBlank() }.joinToString(" ")
                                            } else {
                                                tr("لم يتم اختيار أي ملفّ")
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (videoName.isNotBlank()) g.success else g.muted,
                                            maxLines = 2,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }

                                if (pickedVideoUri != null && uploadDoneUrl.isBlank()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(enabled = !isBusy) { ownsVideoRights = !ownsVideoRights },
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Checkbox(
                                            checked = ownsVideoRights,
                                            onCheckedChange = { if (!isBusy) ownsVideoRights = it },
                                            colors = CheckboxDefaults.colors(
                                                checkedColor = g.accent,
                                                checkmarkColor = g.accentInk,
                                            ),
                                        )
                                        Text(
                                            text = tr("أقرّ بأنني أملك حقوق استخدام هذا الفيديو"),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = g.text,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    AlaisaiPillButton(
                                        text = if (uploadingVideo) "${tr("جارٍ رفع الفيديو...")} ${uploadProgress}%" else tr("⬆️ رفع الفيديو إلى الخادم"),
                                        enabled = !isBusy && ownsVideoRights,
                                        onClick = {
                                            val targetUri = pickedVideoUri ?: return@AlaisaiPillButton
                                            uploadingVideo = true
                                            uploadProgress = 0
                                            uploadError = null
                                            onUploadVideo(
                                                targetUri,
                                                videoName,
                                                pickedVideoMime,
                                                { pct -> uploadProgress = pct },
                                                { res ->
                                                    uploadingVideo = false
                                                    res.onSuccess { uploadedUrl ->
                                                        uploadDoneUrl = uploadedUrl
                                                        videoUrl = uploadedUrl
                                                    }.onFailure { err ->
                                                        uploadError = err.message ?: "تعذّر رفع الفيديو إلى الخادم."
                                                    }
                                                },
                                            )
                                        },
                                        containerColor = g.panel2,
                                        contentColor = g.accent,
                                        borderColor = g.accent.copy(alpha = 0.6f),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }

                                uploadError?.let { err ->
                                    Text(text = err, style = MaterialTheme.typography.labelSmall, color = g.danger)
                                }
                                if (uploadDoneUrl.isNotBlank()) {
                                    Text(
                                        text = tr("✅ تم تجهيز رابط البث بنجاح"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = g.success,
                                    )
                                }

                                Text(tr("رابط الفيديو (https://):"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                                AlaisaiFieldInput(
                                    value = videoUrl,
                                    onValueChange = { videoUrl = it; uploadDoneUrl = it.trim().takeIf { u -> RewardedAdHelper.isValidVideoUrl(u) }.orEmpty() },
                                    placeholder = "https://...",
                                )
                                if (videoUrlMissing && pickedVideoUri == null) {
                                    Text(
                                        text = tr("ارفع الفيديو إلى الخادم (يتطلب R2 وتسجيل الدخول) أو الصق رابط HTTPS مباشر."),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = g.warn,
                                    )
                                } else if (urlInvalid) {
                                    Text(
                                        text = tr("يجب أن يبدأ رابط الفيديو بـ https://"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = g.danger,
                                    )
                                }
                            }
                        }
                        "url" -> {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(tr("رابط الفيديو (https://):"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                                AlaisaiFieldInput(
                                    value = videoUrl,
                                    onValueChange = { videoUrl = it },
                                    placeholder = "https://example.com/ad.mp4",
                                )
                                if (videoUrlMissing) {
                                    Text(
                                        text = tr("أضف رابط فيديو HTTPS قابل للتشغيل أو اختر بطاقة إعلان."),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = g.warn,
                                    )
                                } else if (urlInvalid) {
                                    Text(
                                        text = tr("يجب أن يبدأ رابط الفيديو بـ https://"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = g.danger,
                                    )
                                }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(tr("المدة (بالثواني 3 - 120):"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                        AlaisaiFieldInput(
                            value = durationText,
                            onValueChange = { durationText = it.filter(Char::isDigit).take(3) },
                            placeholder = "5",
                        )
                    }

                    OwnerDropdownField(
                        label = tr("نوع المكافأة:"),
                        selectedText = rewardTypeOptions.firstOrNull { it.first == rewardType }?.second ?: tr("هدية مجانية"),
                        options = rewardTypeOptions,
                        enabled = !isBusy,
                        onSelect = { rewardType = it },
                    )

                    if (rewardType == "gift") {
                        if (giftOptions.isNotEmpty()) {
                            OwnerDropdownField(
                                label = tr("الهدية:"),
                                selectedText = selectedGiftLabel,
                                options = giftOptions,
                                enabled = !isBusy,
                                onSelect = { giftId = it },
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(tr("معرّف الهدية:"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                                AlaisaiFieldInput(
                                    value = giftId,
                                    onValueChange = { giftId = it },
                                    placeholder = "g-1",
                                )
                                Text(
                                    text = tr("اختر هدية من المتجر أو أدخل معرّفها حتى لا تفشل المكافأة على الخادم."),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = g.warn,
                                )
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(tr("قيمة الرصيد ($):"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                            AlaisaiFieldInput(
                                value = amountText,
                                onValueChange = { amountText = it },
                                placeholder = "0.25",
                            )
                        }
                    }
                    OwnerDropdownField(
                        label = tr("الجهة المستهدفة:"),
                        selectedText = selectedTargetLabel,
                        options = targetOptions,
                        enabled = !isBusy,
                        onSelect = { selectedTargetId = it },
                    )

                    OwnerDropdownField(
                        label = tr("مكان فرض معاينة الفيديو:"),
                        selectedText = selectedGateLabel,
                        options = gateOptions,
                        enabled = !isBusy,
                        onSelect = { selectedGateType = it },
                    )

                    val readyToPublish = !isBusy && title.isNotBlank() && !urlInvalid && !videoUrlMissing && !giftMissing && !amountInvalid
                    if (readyToPublish) {
                        Text(
                            text = tr("✅ جاهز للنشر إلى الخادم والعملاء"),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.success,
                        )
                    }
                }

                // Pinned Footer (always visible above Android phone navigation buttons)
                HorizontalDivider(color = g.border)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    AlaisaiPillButton(
                        text = if (busy) tr("جارٍ النشر...") else tr("🚀 حفظ ونشر"),
                        enabled = !isBusy && title.isNotBlank() && !urlInvalid && !videoUrlMissing && !giftMissing && !amountInvalid,
                        onClick = {
                            val dur = RewardedAdHelper.normalizeDurationSeconds(
                                durationText.toIntOrNull() ?: RewardedAdHelper.DEFAULT_DURATION_SEC,
                            )
                            val amt = amountText.trim().toDoubleOrNull() ?: 0.0
                            onSave(
                                EcoRewardedAdDto(
                                    id = initial?.id ?: RewardedAdHelper.generateAdId(),
                                    title = title.trim(),
                                    sponsor = sponsor.trim(),
                                    mediaMode = mediaMode,
                                    videoUrl = videoUrl.trim(),
                                    videoName = videoName.trim(),
                                    duration = dur,
                                    rewardType = rewardType,
                                    giftId = giftId.trim(),
                                    amount = amt,
                                    rewardLabel = buildRewardLabel(),
                                ),
                                selectedTargetId,
                                selectedGateType,
                            )
                        },
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(
                        text = tr("إلغاء"),
                        enabled = !uploadingVideo,
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
internal fun GeoTargetEditorDialog(
    initial: EcoGeoTargetDto?,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (EcoGeoTargetDto) -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    val initialMeta = remember(initial?.id, initial?.note) {
        RewardedAdHelper.parseAdTargetMeta(initial?.note.orEmpty())
    }
    var name by remember(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var targetType by remember(initial?.id) {
        mutableStateOf(initial?.type?.takeIf { it.isNotBlank() } ?: RewardedAdHelper.TARGET_TYPES.first())
    }
    var plainNote by remember(initial?.id) { mutableStateOf(initialMeta.plainNote) }
    val typeOptions = RewardedAdHelper.TARGET_TYPES.map { t -> t to tr(t) }
    val selectedTypeLabel = typeOptions.firstOrNull { it.first == targetType }?.second ?: targetType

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
                .padding(horizontal = 14.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                Text(
                    text = if (initial == null) tr("➕ إضافة جهة استهداف") else tr("✏️ تعديل جهة استهداف"),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = g.text,
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(tr("الجهة / المنطقة / المنصة / الإضافة"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                        AlaisaiFieldInput(
                            value = name,
                            onValueChange = { name = it },
                            placeholder = tr("مثال: كل المستخدمين / محافظة / قناة"),
                        )
                    }
                    OwnerDropdownField(
                        label = tr("التصنيف"),
                        selectedText = selectedTypeLabel,
                        options = typeOptions,
                        enabled = !busy,
                        onSelect = { targetType = it },
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(tr("ملاحظات"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                        AlaisaiFieldInput(
                            value = plainNote,
                            onValueChange = { plainNote = it },
                            placeholder = tr("ملاحظة اختيارية"),
                        )
                    }
                }
                HorizontalDivider(color = g.border)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    AlaisaiPillButton(
                        text = if (busy) tr("جارٍ الحفظ...") else tr("💾 حفظ"),
                        enabled = !busy && name.isNotBlank(),
                        onClick = {
                            val mergedNote = if (initialMeta.adId.isNotEmpty()) {
                                RewardedAdHelper.encodeAdTargetMeta(plainNote, initialMeta.adId, initialMeta.gateType)
                            } else {
                                plainNote.trim()
                            }
                            onSave(
                                EcoGeoTargetDto(
                                    id = initial?.id ?: RewardedAdHelper.generateGeoId(),
                                    name = name.trim(),
                                    type = targetType,
                                    note = mergedNote,
                                ),
                            )
                        },
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(
                        text = tr("إلغاء"),
                        enabled = !busy,
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AddonPolicyEditorDialog(
    initialId: String,
    initialPolicy: ChannelAddonPolicyDto?,
    onDismiss: () -> Unit,
    onSave: (id: String, state: String, msg: String, account: Boolean, sub: Boolean) -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    var addonId by remember(initialId) { mutableStateOf(initialId) }
    var policyState by remember(initialId) { mutableStateOf(initialPolicy?.state ?: "on") }
    var msg by remember(initialId) { mutableStateOf(initialPolicy?.msg.orEmpty()) }
    var reqAccount by remember(initialId) { mutableStateOf(initialPolicy?.account ?: false) }
    var reqSub by remember(initialId) { mutableStateOf(initialPolicy?.sub ?: false) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(g.dialogScrim)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .clickable(onClick = onDismiss)
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                Text(tr("سياسة الإضافة"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
                AlaisaiFieldInput(
                    value = addonId,
                    onValueChange = { addonId = it },
                    placeholder = tr("معرّف الإضافة أو * للجميع"),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OwnerFilterPill(tr("متاحة"), policyState == "on") { policyState = "on" }
                    OwnerFilterPill(tr("تنبيه"), policyState == "warn") { policyState = "warn" }
                    OwnerFilterPill(tr("موقوفة"), policyState == "off") { policyState = "off" }
                }
                AlaisaiFieldInput(
                    value = msg,
                    onValueChange = { msg = it },
                    placeholder = tr("الرسالة للمستخدم (اختياري)"),
                    singleLine = false,
                    minLines = 2,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("فرض تسجيل حساب"), color = g.text, style = MaterialTheme.typography.bodySmall)
                    Switch(checked = reqAccount, onCheckedChange = { reqAccount = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("فرض اشتراك"), color = g.text, style = MaterialTheme.typography.bodySmall)
                    Switch(checked = reqSub, onCheckedChange = { reqSub = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AlaisaiPillButton(
                        text = tr("حفظ"),
                        enabled = addonId.isNotBlank(),
                        onClick = { onSave(addonId, policyState, msg, reqAccount, reqSub) },
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(text = tr("إلغاء"), onClick = onDismiss)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChannelPlansEditorDialog(
    initialPlans: List<ChannelPlanDto>,
    onDismiss: () -> Unit,
    onSave: (List<ChannelPlanDto>) -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    var rows by remember(initialPlans) { mutableStateOf(initialPlans) }
    var newLabel by remember { mutableStateOf("") }
    var newDays by remember { mutableStateOf("30") }
    var newPrice by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(g.dialogScrim)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .clickable(onClick = onDismiss)
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                Text(tr("✏️ المدد والأسعار"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rows.forEachIndexed { idx, pl ->
                        AlaisaiPanel(backgroundColor = g.panel, contentPadding = 10.dp) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = ChannelSettingsHelper.formatPlanSummary(pl),
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    color = g.text,
                                    modifier = Modifier.weight(1f),
                                )
                                OwnerActionChip(tr("🗑"), g.danger) {
                                    rows = rows.filterIndexed { i, _ -> i != idx }
                                }
                            }
                        }
                    }
                    Text(tr("إضافة مدة جاهزة:"), style = MaterialTheme.typography.labelSmall, color = g.muted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ChannelSettingsHelper.PRESET_PLANS.forEach { (presetLabel, presetDays) ->
                            OwnerFilterPill(label = "+ $presetLabel", selected = false) {
                                if (rows.size < ChannelSettingsHelper.MAX_PLANS) {
                                    rows = rows + ChannelPlanDto(
                                        id = "d$presetDays-${System.currentTimeMillis() % 10000}",
                                        label = presetLabel,
                                        days = presetDays,
                                        price = "",
                                    )
                                }
                            }
                        }
                    }
                    AlaisaiFieldInput(value = newLabel, onValueChange = { newLabel = it }, placeholder = tr("اسم المدة (مثل: شهر)"))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AlaisaiFieldInput(
                            value = newDays,
                            onValueChange = { newDays = it.filter(Char::isDigit).take(5) },
                            placeholder = tr("الأيام (0 = دائم)"),
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiFieldInput(
                            value = newPrice,
                            onValueChange = { newPrice = it },
                            placeholder = tr("السعر (اختياري)"),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    AlaisaiPillButton(
                        text = tr("＋ إضافة المدة للقائمة"),
                        enabled = newLabel.isNotBlank() && rows.size < ChannelSettingsHelper.MAX_PLANS,
                        onClick = {
                            val d = newDays.toIntOrNull() ?: 30
                            rows = rows + ChannelPlanDto(
                                id = "d$d-${System.currentTimeMillis() % 10000}",
                                label = newLabel.trim(),
                                days = d,
                                price = newPrice.trim(),
                            )
                            newLabel = ""
                            newPrice = ""
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AlaisaiPillButton(
                        text = tr("حفظ"),
                        enabled = rows.isNotEmpty(),
                        onClick = { onSave(rows) },
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(text = tr("إلغاء"), onClick = onDismiss)
                }
            }
        }
    }
}

@Composable
internal fun ChannelContactEditorDialog(
    initial: ChannelContactDto,
    onDismiss: () -> Unit,
    onSave: (ChannelContactDto) -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    var wa by remember(initial) { mutableStateOf(initial.whatsapp) }
    var tg by remember(initial) { mutableStateOf(initial.telegram) }
    var email by remember(initial) { mutableStateOf(initial.email) }
    var fb by remember(initial) { mutableStateOf(initial.facebook) }
    var note by remember(initial) { mutableStateOf(initial.note) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(g.dialogScrim)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .clickable(onClick = onDismiss)
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                Text(tr("قنوات التواصل العامة"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
                AlaisaiFieldInput(value = wa, onValueChange = { wa = it }, placeholder = tr("واتساب (رقم دولي بلا +)"))
                AlaisaiFieldInput(value = tg, onValueChange = { tg = it }, placeholder = tr("تيليجرام (اسم المستخدم)"))
                AlaisaiFieldInput(value = email, onValueChange = { email = it }, placeholder = tr("البريد"))
                AlaisaiFieldInput(value = fb, onValueChange = { fb = it }, placeholder = tr("فيسبوك (اسم الصفحة)"))
                AlaisaiFieldInput(value = note, onValueChange = { note = it }, placeholder = tr("ملاحظة تظهر للمستخدمين"))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AlaisaiPillButton(
                        text = tr("حفظ"),
                        onClick = { onSave(ChannelContactDto(wa, tg, email, fb, note)) },
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(text = tr("إلغاء"), onClick = onDismiss)
                }
            }
        }
    }
}

@Composable
internal fun ChannelRetainEditorDialog(
    archiveDaysInitial: Int,
    deleteDaysInitial: Int,
    onDismiss: () -> Unit,
    onSave: (archiveDays: Int, deleteDays: Int) -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    var archText by remember(archiveDaysInitial) { mutableStateOf(archiveDaysInitial.toString()) }
    var delText by remember(deleteDaysInitial) { mutableStateOf(deleteDaysInitial.toString()) }
    val archVal = archText.toIntOrNull() ?: 0
    val delVal = delText.toIntOrNull() ?: 0
    val validationErr = ChannelSettingsHelper.validateRetain(archVal, delVal)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(g.dialogScrim)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .clickable(onClick = onDismiss)
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                Text(tr("مدد الأرشفة والتنظيف"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
                AlaisaiFieldInput(
                    value = archText,
                    onValueChange = { archText = it.filter(Char::isDigit).take(4) },
                    placeholder = tr("الأرشفة بعد (أيام — الافتراضي 60)"),
                )
                AlaisaiFieldInput(
                    value = delText,
                    onValueChange = { delText = it.filter(Char::isDigit).take(4) },
                    placeholder = tr("الحذف النهائي بعد (أيام — الافتراضي 240)"),
                )
                if (validationErr != null) {
                    Text(validationErr, style = MaterialTheme.typography.labelSmall, color = g.danger)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AlaisaiPillButton(
                        text = tr("حفظ"),
                        enabled = validationErr == null,
                        onClick = { onSave(archVal, delVal) },
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(text = tr("إلغاء"), onClick = onDismiss)
                }
            }
        }
    }
}

@Composable
internal fun ChannelLinesEditorDialog(
    title: String,
    hint: String,
    initialText: String,
    placeholder: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    var text by remember(initialText) { mutableStateOf(initialText) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(g.dialogScrim)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .clickable(onClick = onDismiss)
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
                Text(hint, style = MaterialTheme.typography.bodySmall, color = g.muted)
                AlaisaiFieldInput(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = placeholder,
                    singleLine = false,
                    minLines = 5,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AlaisaiPillButton(
                        text = tr("حفظ"),
                        onClick = { onSave(text) },
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(text = tr("إلغاء"), onClick = onDismiss)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AddChannelItemDialog(
    onDismiss: () -> Unit,
    onAdd: (kind: String, level: String, title: String, body: String, link: String, aud: String, pin: Boolean) -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    var kind by remember { mutableStateOf("post") }
    var level by remember { mutableStateOf("info") }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var link by remember { mutableStateOf("") }
    var aud by remember { mutableStateOf("all") }
    var pin by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(g.dialogScrim)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .clickable(onClick = onDismiss)
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                Text(tr("إضافة منشور أو إعلان للقناة"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("post" to tr("منشور"), "alert" to tr("تنبيه")).forEach { (k, lbl) ->
                        val active = kind == k
                        AlaisaiPillButton(
                            text = lbl,
                            onClick = { kind = k },
                            containerColor = if (active) g.accent else g.panel,
                            contentColor = if (active) g.accentInk else g.text,
                            borderColor = if (active) g.accent else g.border,
                        )
                    }
                    listOf("info" to tr("عادي"), "warn" to tr("تحذير"), "danger" to tr("هام")).forEach { (lv, lbl) ->
                        val active = level == lv
                        AlaisaiPillButton(
                            text = lbl,
                            onClick = { level = lv },
                            containerColor = if (active) g.accent.copy(alpha = 0.25f) else g.panel,
                            contentColor = if (active) g.accent else g.text,
                            borderColor = if (active) g.accent else g.border,
                        )
                    }
                }
                AlaisaiFieldInput(value = title, onValueChange = { title = it }, placeholder = tr("عنوان الإعلان"))
                AlaisaiFieldInput(
                    value = body,
                    onValueChange = { body = it },
                    placeholder = tr("نص المنشور (اختياري)"),
                    singleLine = false,
                    minLines = 3,
                )
                AlaisaiFieldInput(value = link, onValueChange = { link = it }, placeholder = tr("رابط https:// (اختياري)"))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(tr("تثبيت في أعلى القناة"), style = MaterialTheme.typography.bodySmall, color = g.text)
                    Switch(checked = pin, onCheckedChange = { pin = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AlaisaiPillButton(
                        text = tr("إضافة للمسودة"),
                        enabled = title.isNotBlank(),
                        onClick = { onAdd(kind, level, title, body, link, aud, pin) },
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(text = tr("إلغاء"), onClick = onDismiss)
                }
            }
        }
    }
}

internal data class OwnerConfirmPrompt(
    val message: String,
    val confirmLabel: String,
    val onConfirm: () -> Unit,
)
