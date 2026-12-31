package io.github.bakil309275.alaisai.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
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
import io.github.bakil309275.alaisai.feature.addons.AddonContactEntry
import io.github.bakil309275.alaisai.feature.addons.AddonLocalProfile
import io.github.bakil309275.alaisai.feature.addons.AddonProfileLockStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Encodes a picked image URI into a bounded JPEG data URL safe for local add-on storage.
 * Matches `reference/.../addons/<sector>/js/engine.js`:
 * - Avatar: square crop, max 256px, <= 90,000 chars (~65 KB)
 * - Splash: aspect-preserving resize, max 900px, <= 140,000 chars (~100 KB)
 */
internal fun encodeAddonImageDataUrl(
    context: Context,
    uri: Uri,
    squareCrop: Boolean,
    maxPx: Int,
    maxChars: Int,
): String? = runCatching {
    val src = SafeImageDecoder.decodeSampledBitmapFromUri(
        context = context,
        uri = uri,
        maxTargetPx = maxPx,
    ) ?: return null
    var cropped: Bitmap? = null
    var prepared: Bitmap? = null
    try {
        prepared = if (squareCrop) {
            val side = min(src.width, src.height)
            val x = (src.width - side) / 2
            val y = (src.height - side) / 2
            cropped = Bitmap.createBitmap(src, x, y, side, side)
            val target = min(maxPx, side)
            if (cropped.width == target && cropped.height == target) cropped
            else Bitmap.createScaledBitmap(cropped, target, target, true)
        } else {
            val largest = maxOf(src.width, src.height)
            if (largest <= maxPx) src
            else {
                val scale = maxPx.toFloat() / largest.toFloat()
                val w = (src.width * scale).roundToInt().coerceAtLeast(1)
                val h = (src.height * scale).roundToInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(src, w, h, true)
            }
        }
        val qualities = listOf(84, 72, 60, 48, 36, 26)
        for (q in qualities) {
            val out = ByteArrayOutputStream()
            prepared.compress(Bitmap.CompressFormat.JPEG, q, out)
            val dataUrl = "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            if (dataUrl.length <= maxChars) return dataUrl
        }
        null
    } finally {
        if (prepared != null && prepared !== cropped && prepared !== src && !prepared.isRecycled) {
            prepared.recycle()
        }
        if (cropped != null && cropped !== src && !cropped.isRecycled) {
            cropped.recycle()
        }
        if (!src.isRecycled) {
            src.recycle()
        }
    }
}.getOrNull()

internal fun decodeAddonDataUrlBitmap(dataUrl: String, maxTargetPx: Int = 900): Bitmap? {
    if (dataUrl.isBlank() || !AddonProfileLockStore.isValidSplashDataUrl(dataUrl)) return null
    val comma = dataUrl.indexOf(',')
    if (comma <= 0 || comma >= dataUrl.length - 1) return null
    return runCatching {
        val bytes = Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = SafeImageDecoder.computeInSampleSize(bounds.outWidth, bounds.outHeight, maxTargetPx)
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }.getOrNull()
}

@Composable
internal fun AddonAvatarCircle(
    name: String,
    avatarDataUrl: String,
    emojiFallback: String,
    size: Dp,
    borderColor: Color,
    bgColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier,
) {
    val bmp = remember(avatarDataUrl) { decodeAddonDataUrlBitmap(avatarDataUrl) }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bgColor)
            .border(BorderStroke(1.5.dp, borderColor), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            val initial = if (name.isNotBlank()) AddonProfileLockStore.avatarInitial(name, emojiFallback) else emojiFallback
            Text(
                text = initial,
                color = textColor,
                fontSize = (size.value * 0.42f).sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/**
 * Full-screen add-on PIN/password lock gate matching `addons/<sector>/js/main.js` (`showLock`).
 */
@Composable
internal fun AddonLockGateOverlay(
    addonName: String,
    avatarDataUrl: String,
    emojiFallback: String,
    remainingLockSeconds: Long,
    busy: Boolean,
    errorMessage: String?,
    onUnlock: (String) -> Unit,
    onClose: () -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    var pinInput by remember { mutableStateOf("") }
    var countdown by remember(remainingLockSeconds) { mutableStateOf(remainingLockSeconds) }

    LaunchedEffect(remainingLockSeconds) {
        countdown = remainingLockSeconds
        while (countdown > 0L) {
            delay(1000L)
            countdown = (countdown - 1L).coerceAtLeast(0L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(g.panel)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        AlaisaiPanel(
            contentPadding = 22.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AddonAvatarCircle(
                    name = addonName,
                    avatarDataUrl = avatarDataUrl,
                    emojiFallback = emojiFallback,
                    size = 84.dp,
                    borderColor = g.accent,
                    bgColor = g.accent.copy(alpha = 0.14f),
                    textColor = g.accent,
                )
                Text(
                    text = addonName,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = g.text,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = tr("هذه الإضافة محمية برمز / كلمة مرور محلية."),
                    style = MaterialTheme.typography.bodySmall,
                    color = g.muted,
                    textAlign = TextAlign.Center,
                )
                AlaisaiFieldInput(
                    value = pinInput,
                    onValueChange = { pinInput = it },
                    placeholder = tr("أدخل رمز الفتح"),
                    visualTransformation = PasswordVisualTransformation(),
                )
                if (countdown > 0L) {
                    Text(
                        text = "${tr("محاولات كثيرة. انتظر")} ${countdown}s",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = g.danger,
                    )
                } else if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = g.danger,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AlaisaiPillButton(
                        text = if (busy) tr("جارٍ التحقق...") else tr("🔓 فتح"),
                        enabled = !busy && countdown <= 0L && pinInput.isNotEmpty(),
                        onClick = {
                            val entered = pinInput
                            pinInput = ""
                            onUnlock(entered)
                        },
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(
                        text = tr("إغلاق"),
                        onClick = onClose,
                    )
                }
            }
        }
    }
}

/**
 * Dismissible welcome splash overlay matching `addons/<sector>/js/engine.js` (`showSplash`).
 */
@Composable
internal fun AddonSplashOverlay(
    splashDataUrl: String,
    onDismiss: () -> Unit,
) {
    val bmp = remember(splashDataUrl) { decodeAddonDataUrlBitmap(splashDataUrl) }
    LaunchedEffect(splashDataUrl) {
        delay(2800L)
        onDismiss()
    }
    if (bmp == null) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.94f))
            .clickable(onClick = onDismiss),
    ) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().padding(16.dp),
        )
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color.Black.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(16.dp)
                .clickable(onClick = onDismiss),
        ) {
            Text(
                text = tr("تخطي"),
                color = Color.White,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            )
        }
    }
}

/**
 * Unified Profile, Avatar, Contacts, Welcome Splash & PIN Lock dialog usable from EVERY add-on.
 */
@Composable
internal fun AddonProfileSecurityDialog(
    addonKey: String,
    defaultName: String,
    emojiFallback: String,
    initialProfile: AddonLocalProfile,
    lockEnabled: Boolean,
    store: AddonProfileLockStore,
    onProfileSaved: (AddonLocalProfile) -> Unit,
    onLockChanged: (Boolean) -> Unit,
    onLockNow: () -> Unit,
    onPreviewSplash: (String) -> Unit,
    onToast: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var displayName by remember(addonKey) { mutableStateOf(initialProfile.displayName) }
    var tagline by remember(addonKey) { mutableStateOf(initialProfile.tagline) }
    var bio by remember(addonKey) { mutableStateOf(initialProfile.bio) }
    var avatarDataUrl by remember(addonKey) { mutableStateOf(initialProfile.avatarDataUrl) }
    var splashDataUrl by remember(addonKey) { mutableStateOf(initialProfile.splashDataUrl) }
    var splashEnabled by remember(addonKey) { mutableStateOf(initialProfile.splashEnabled) }
    var splashMode by remember(addonKey) { mutableStateOf(initialProfile.splashMode) }
    var splashSeen by remember(addonKey) { mutableStateOf(initialProfile.splashSeen) }
    var phones by remember(addonKey) { mutableStateOf(initialProfile.phones) }
    var emails by remember(addonKey) { mutableStateOf(initialProfile.emails) }
    var banks by remember(addonKey) { mutableStateOf(initialProfile.banks) }
    var links by remember(addonKey) { mutableStateOf(initialProfile.links) }
    var country by remember(addonKey) { mutableStateOf(initialProfile.country) }
    var governorate by remember(addonKey) { mutableStateOf(initialProfile.governorate) }
    var district by remember(addonKey) { mutableStateOf(initialProfile.district) }
    var neighborhood by remember(addonKey) { mutableStateOf(initialProfile.neighborhood) }
    var street by remember(addonKey) { mutableStateOf(initialProfile.street) }
    var mapUrl by remember(addonKey) { mutableStateOf(initialProfile.mapUrl) }

    // Lifted pending contact drafts so typing + pressing Save never drops an entry silently.
    var phoneDraftVal by remember(addonKey) { mutableStateOf("") }
    var phoneDraftLbl by remember(addonKey) { mutableStateOf("") }
    var emailDraftVal by remember(addonKey) { mutableStateOf("") }
    var emailDraftLbl by remember(addonKey) { mutableStateOf("") }
    var bankDraftVal by remember(addonKey) { mutableStateOf("") }
    var bankDraftLbl by remember(addonKey) { mutableStateOf("") }
    var linkDraftVal by remember(addonKey) { mutableStateOf("") }
    var linkDraftLbl by remember(addonKey) { mutableStateOf("") }

    // 0: عام والترحيب, 1: التواصل والعنوان, 2: الأمان والقفل, 3: المشاركة
    var activeTab by remember(addonKey) { mutableIntStateOf(0) }
    var pinNew by remember { mutableStateOf("") }
    var pinConfirm by remember { mutableStateOf("") }
    var pinStatus by remember { mutableStateOf<String?>(null) }
    var pinBusy by remember { mutableStateOf(false) }
    var imgBusy by remember { mutableStateOf(false) }
    var saveBusy by remember { mutableStateOf(false) }
    var saveFeedback by remember { mutableStateOf<String?>(null) }

    val splashPreviewBmp = remember(splashDataUrl) { decodeAddonDataUrlBitmap(splashDataUrl) }

    val msgAvatarPicked = tr("تم اختيار الصورة — اضغط حفظ الإعدادات")
    val msgAvatarError = tr("تعذّرت معالجة الصورة أو حجمها كبير جداً")
    val msgSplashPicked = tr("تم اختيار الصورة الترحيبية — اضغط حفظ الإعدادات")
    val msgSplashError = tr("تعذّرت معالجة الصورة الترحيبية")
    val msgSaveOk = tr("تم حفظ إعدادات الملف الشخصي بنجاح")
    val msgSaveErr = tr("تعذّر حفظ إعدادات الملف الشخصي")
    val msgCopiedCard = tr("تم نسخ بطاقة التواصل")
    val msgSplashReset = tr("ستظهر الصورة الترحيبية في المرة القادمة")

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            imgBusy = true
            val encoded = withContext(Dispatchers.IO) {
                encodeAddonImageDataUrl(
                    context = context,
                    uri = uri,
                    squareCrop = true,
                    maxPx = AddonProfileLockStore.MAX_AVATAR_PX,
                    maxChars = AddonProfileLockStore.MAX_AVATAR_DATA_URL_CHARS,
                )
            }
            imgBusy = false
            if (encoded != null) {
                avatarDataUrl = encoded
                saveFeedback = null
                onToast(msgAvatarPicked)
            } else {
                onToast(msgAvatarError)
            }
        }
    }

    val splashPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            imgBusy = true
            val encoded = withContext(Dispatchers.IO) {
                encodeAddonImageDataUrl(
                    context = context,
                    uri = uri,
                    squareCrop = false,
                    maxPx = AddonProfileLockStore.MAX_SPLASH_PX,
                    maxChars = AddonProfileLockStore.MAX_SPLASH_DATA_URL_CHARS,
                )
            }
            imgBusy = false
            if (encoded != null) {
                splashDataUrl = encoded
                splashEnabled = true
                splashSeen = false
                saveFeedback = null
                onToast(msgSplashPicked)
            } else {
                onToast(msgSplashError)
            }
        }
    }

    fun appendDraftIfPresent(
        list: List<AddonContactEntry>,
        value: String,
        label: String,
    ): List<AddonContactEntry> {
        val v = value.trim()
        if (v.isEmpty()) return list
        if (list.any { it.value.equals(v, ignoreCase = true) }) return list
        return list + AddonContactEntry(value = v, label = label.trim())
    }

    fun currentDraft(): AddonLocalProfile {
        val nextPhones = appendDraftIfPresent(phones, phoneDraftVal, phoneDraftLbl)
        val nextEmails = appendDraftIfPresent(emails, emailDraftVal, emailDraftLbl)
        val nextBanks = appendDraftIfPresent(banks, bankDraftVal, bankDraftLbl)
        val nextLinks = appendDraftIfPresent(links, linkDraftVal, linkDraftLbl)
        return initialProfile.copy(
            displayName = displayName,
            tagline = tagline,
            bio = bio,
            avatarDataUrl = avatarDataUrl,
            splashDataUrl = splashDataUrl,
            splashEnabled = splashEnabled,
            splashMode = splashMode,
            splashSeen = splashSeen,
            phones = nextPhones,
            emails = nextEmails,
            banks = nextBanks,
            links = nextLinks,
            country = country,
            governorate = governorate,
            district = district,
            neighborhood = neighborhood,
            street = street,
            mapUrl = mapUrl,
        )
    }

    val contactCount = phones.size + emails.size + banks.size + links.size +
        (if (phoneDraftVal.isNotBlank()) 1 else 0) +
        (if (emailDraftVal.isNotBlank()) 1 else 0) +
        (if (bankDraftVal.isNotBlank()) 1 else 0) +
        (if (linkDraftVal.isNotBlank()) 1 else 0)

    val tabs = listOf(
        tr("عام والترحيب"),
        if (contactCount > 0) "${tr("التواصل والعنوان")} ($contactCount)" else tr("التواصل والعنوان"),
        if (lockEnabled) "${tr("الأمان")} 🔒" else tr("الأمان والقفل"),
        tr("المشاركة"),
    )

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
                // Sticky Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = tr("👤 الملف الشخصي وحماية الإضافة"),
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
                        Text(
                            text = "✕",
                            color = g.text,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }

                // Fixed Scrollable Tab Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    tabs.forEachIndexed { idx, label ->
                        val selected = activeTab == idx
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) g.accent else g.panel2,
                            border = BorderStroke(1.dp, if (selected) g.accent else g.border),
                            modifier = Modifier.clickable { activeTab = idx },
                        ) {
                            Text(
                                text = label,
                                color = if (selected) g.accentInk else g.text,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
                HorizontalDivider(color = g.border)

                // Scrollable Body Only (Header + Tabs + Save/Cancel Footer STAY FIXED & CLICKABLE!)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    when (activeTab) {
                        0 -> {
                            // Avatar & Identity
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                AddonAvatarCircle(
                                    name = displayName.ifBlank { defaultName },
                                    avatarDataUrl = avatarDataUrl,
                                    emojiFallback = emojiFallback,
                                    size = 64.dp,
                                    borderColor = g.accent,
                                    bgColor = g.accent.copy(alpha = 0.14f),
                                    textColor = g.accent,
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        AlaisaiPillButton(
                                            text = if (imgBusy) tr("جارٍ...") else tr("🖼 اختيار صورة"),
                                            enabled = !imgBusy,
                                            onClick = { avatarPicker.launch("image/*") },
                                        )
                                        if (avatarDataUrl.isNotBlank()) {
                                            AlaisaiPillButton(
                                                text = tr("إزالة الصورة"),
                                                onClick = { avatarDataUrl = "" },
                                            )
                                        }
                                    }
                                    Text(
                                        text = tr("تظهر في رأس الإضافة وشاشة القفل والبطاقة."),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = g.muted,
                                    )
                                }
                            }

                            AlaisaiFieldInput(displayName, { displayName = it }, tr("الاسم الظاهر داخل الإضافة"))
                            AlaisaiFieldInput(tagline, { tagline = it }, tr("الوصف المختصر / الصفة (اختياري)"))
                            AlaisaiFieldInput(bio, { bio = it }, tr("نبذة أو سيرة (اختياري)"), singleLine = false, minLines = 2)

                            // Welcome Splash — Always Expanded Inside Tab 0 with Inline Preview!
                            HorizontalDivider(color = g.border)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tr("🌄 الصورة الترحيبية عند الفتح"),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = g.text,
                                    )
                                    Text(
                                        text = if (splashEnabled && splashDataUrl.isNotBlank()) tr("مفعّلة وجاهزة للعرض") else tr("اختيارية — تظهر عند فتح الإضافة"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (splashEnabled && splashDataUrl.isNotBlank()) g.success else g.muted,
                                    )
                                }
                                Switch(checked = splashEnabled, onCheckedChange = { splashEnabled = it })
                            }

                            if (splashPreviewBmp != null) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(150.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.Black.copy(alpha = 0.85f))
                                        .border(BorderStroke(1.dp, g.accent.copy(alpha = 0.5f)), RoundedCornerShape(12.dp))
                                        .clickable { onPreviewSplash(splashDataUrl) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Image(
                                        bitmap = splashPreviewBmp.asImageBitmap(),
                                        contentDescription = null,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize().padding(6.dp),
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color.Black.copy(alpha = 0.6f),
                                        modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
                                    ) {
                                        Text(
                                            text = tr("اضغط للمعاينة بملء الشاشة"),
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            } else {
                                AlaisaiPanel(contentPadding = 12.dp) {
                                    Text(
                                        text = tr("لم يتم اختيار صورة ترحيبية بعد. اضغط «اختيار الصورة» أدناه لإضافة شعار أو إعلان ترحيبي."),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = g.muted,
                                    )
                                }
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(
                                    AddonLocalProfile.SPLASH_MODE_FIRST to tr("عند الفتح الأول فقط"),
                                    AddonLocalProfile.SPLASH_MODE_EVERY to tr("كل مرة تُفتح الإضافة"),
                                ).forEach { (mode, label) ->
                                    val sel = splashMode == mode
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (sel) g.accent else g.panel2,
                                        border = BorderStroke(1.dp, if (sel) g.accent else g.border),
                                        modifier = Modifier.weight(1f).clickable {
                                            splashMode = mode
                                            if (mode == AddonLocalProfile.SPLASH_MODE_FIRST) splashSeen = false
                                        },
                                    ) {
                                        Text(
                                            text = label,
                                            color = if (sel) g.accentInk else g.text,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                                        )
                                    }
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                AlaisaiPillButton(
                                    text = if (splashDataUrl.isBlank()) tr("اختيار الصورة الترحيبية") else tr("تغيير الصورة"),
                                    onClick = { splashPicker.launch("image/*") },
                                    modifier = Modifier.weight(1f),
                                    enabled = !imgBusy,
                                    containerColor = g.accent,
                                    contentColor = g.accentInk,
                                    borderColor = g.accent,
                                )
                                if (splashDataUrl.isNotBlank()) {
                                    AlaisaiPillButton(tr("معاينة"), { onPreviewSplash(splashDataUrl) })
                                    AlaisaiPillButton(
                                        text = tr("إزالة"),
                                        onClick = {
                                            splashDataUrl = ""
                                            splashEnabled = false
                                            splashSeen = false
                                        },
                                    )
                                }
                            }
                            if (splashDataUrl.isNotBlank() && splashMode == AddonLocalProfile.SPLASH_MODE_FIRST && splashSeen) {
                                AlaisaiPillButton(
                                    text = tr("🔄 إعادة إظهار الصورة عند الفتح القادم"),
                                    onClick = {
                                        splashSeen = false
                                        onToast(msgSplashReset)
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }

                        1 -> {
                            // Contacts & Address — Always visible, editable, and auto-flushed on Save!
                            Text(
                                text = tr("يمكنك إضافة عدة أرقام وحسابات وروابط، أو تعديلها وحذفها. أي نص تكتبه في الحقول أدناه سيُحفظ تلقائياً عند الضغط على «حفظ الإعدادات»."),
                                style = MaterialTheme.typography.labelSmall,
                                color = g.muted,
                            )
                            AddonContactGroupEditor(
                                title = tr("📞 أرقام الهاتف / واتساب"),
                                valueHint = tr("رقم الهاتف"),
                                entries = phones,
                                draftValue = phoneDraftVal,
                                draftLabel = phoneDraftLbl,
                                onDraftValueChange = { phoneDraftVal = it },
                                onDraftLabelChange = { phoneDraftLbl = it },
                                onChange = { phones = it },
                            )
                            HorizontalDivider(color = g.border)
                            AddonContactGroupEditor(
                                title = tr("✉️ البريد الإلكتروني"),
                                valueHint = tr("البريد"),
                                entries = emails,
                                draftValue = emailDraftVal,
                                draftLabel = emailDraftLbl,
                                onDraftValueChange = { emailDraftVal = it },
                                onDraftLabelChange = { emailDraftLbl = it },
                                onChange = { emails = it },
                            )
                            HorizontalDivider(color = g.border)
                            AddonContactGroupEditor(
                                title = tr("🏦 الحسابات البنكية والمحافظ"),
                                valueHint = tr("رقم الحساب أو IBAN"),
                                entries = banks,
                                draftValue = bankDraftVal,
                                draftLabel = bankDraftLbl,
                                onDraftValueChange = { bankDraftVal = it },
                                onDraftLabelChange = { bankDraftLbl = it },
                                onChange = { banks = it },
                            )
                            HorizontalDivider(color = g.border)
                            AddonContactGroupEditor(
                                title = tr("🔗 روابط التواصل والموقع"),
                                valueHint = tr("الرابط"),
                                entries = links,
                                draftValue = linkDraftVal,
                                draftLabel = linkDraftLbl,
                                onDraftValueChange = { linkDraftVal = it },
                                onDraftLabelChange = { linkDraftLbl = it },
                                onChange = { links = it },
                            )
                            HorizontalDivider(color = g.border)
                            Text(
                                text = tr("📍 العنوان والخريطة"),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = g.text,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AlaisaiFieldInput(country, { country = it }, tr("الدولة"), modifier = Modifier.weight(1f))
                                AlaisaiFieldInput(governorate, { governorate = it }, tr("المحافظة"), modifier = Modifier.weight(1f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AlaisaiFieldInput(district, { district = it }, tr("المديرية"), modifier = Modifier.weight(1f))
                                AlaisaiFieldInput(neighborhood, { neighborhood = it }, tr("العزلة أو الحي"), modifier = Modifier.weight(1f))
                            }
                            AlaisaiFieldInput(street, { street = it }, tr("الشارع"))
                            AlaisaiFieldInput(mapUrl, { mapUrl = it }, tr("رابط الموقع (Google Maps)"))
                        }

                        2 -> {
                            // Security & PIN Lock
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = tr("🔒 قفل الإضافة برمز / كلمة مرور"),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = g.text,
                                )
                                Text(
                                    text = if (lockEnabled) tr("مفعّل") else tr("غير مفعّل"),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (lockEnabled) g.success else g.muted,
                                )
                            }
                            AlaisaiFieldInput(
                                value = pinNew,
                                onValueChange = { pinNew = it; pinStatus = null },
                                placeholder = if (lockEnabled) tr("الرمز الجديد (4 أحرف على الأقل)") else tr("تعيين رمز (4 أحرف على الأقل)"),
                                visualTransformation = PasswordVisualTransformation(),
                            )
                            AlaisaiFieldInput(
                                value = pinConfirm,
                                onValueChange = { pinConfirm = it; pinStatus = null },
                                placeholder = tr("تأكيد الرمز"),
                                visualTransformation = PasswordVisualTransformation(),
                            )
                            pinStatus?.let { msg ->
                                Text(msg, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = g.accent)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AlaisaiPillButton(
                                    text = if (pinBusy) tr("جارٍ...") else if (lockEnabled) tr("تغيير الرمز") else tr("تفعيل القفل"),
                                    enabled = !pinBusy && pinNew.isNotEmpty(),
                                    onClick = {
                                        scope.launch {
                                            pinBusy = true
                                            val err = withContext(Dispatchers.IO) {
                                                store.setPin(addonKey, pinNew, pinConfirm)
                                            }
                                            pinBusy = false
                                            if (err == null) {
                                                pinNew = ""
                                                pinConfirm = ""
                                                pinStatus = "تم تفعيل القفل وحفظه مشفّراً بنجاح"
                                                onLockChanged(true)
                                                onToast("فُعّل قفل الإضافة")
                                            } else {
                                                pinStatus = err
                                            }
                                        }
                                    },
                                    containerColor = g.accent,
                                    contentColor = g.accentInk,
                                    borderColor = g.accent,
                                    modifier = Modifier.weight(1f),
                                )
                                if (lockEnabled) {
                                    AlaisaiPillButton(
                                        text = tr("إلغاء القفل"),
                                        onClick = {
                                            scope.launch {
                                                withContext(Dispatchers.IO) { store.clearLock(addonKey) }
                                                pinStatus = "أُلغي قفل الإضافة"
                                                onLockChanged(false)
                                                onToast("أُلغي قفل الإضافة")
                                            }
                                        },
                                        containerColor = g.dangerBtn,
                                        contentColor = Color.White,
                                        borderColor = g.dangerBtn,
                                    )
                                }
                            }
                            if (lockEnabled) {
                                AlaisaiPillButton(
                                    text = tr("🔒 قفل الإضافة الآن"),
                                    onClick = {
                                        onDismiss()
                                        onLockNow()
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            Text(
                                text = tr("القفل يحجب الشاشة عن غيرك على جهازك ولا يشفّر البيانات."),
                                style = MaterialTheme.typography.labelSmall,
                                color = g.muted,
                            )
                        }

                        3 -> {
                            // Live Business Card Preview & Share
                            val cardText = currentDraft().buildBusinessCardText(defaultName, tagline)
                            Text(
                                text = tr("معاينة بطاقة التواصل الجاهزة للمشاركة"),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = g.text,
                            )
                            AlaisaiPanel(contentPadding = 12.dp) {
                                Text(
                                    text = cardText.ifBlank { tr("أضف اسم النشاط أو بيانات التواصل لعرض البطاقة هنا.") },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = g.text,
                                )
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AlaisaiPillButton(
                                    text = tr("📤 مشاركة بطاقتي"),
                                    onClick = { shareAddonText(context, defaultName, cardText) },
                                    containerColor = g.accent,
                                    contentColor = g.accentInk,
                                    borderColor = g.accent,
                                    modifier = Modifier.weight(1f),
                                )
                                AlaisaiPillButton(
                                    text = tr("📋 نسخ"),
                                    onClick = {
                                        copyAddonText(context, defaultName, cardText)
                                        onToast(msgCopiedCard)
                                    },
                                )
                            }
                        }
                    }
                }

                // Sticky Always-Visible Footer (Save Settings + Cancel)
                HorizontalDivider(color = g.border)
                saveFeedback?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = g.danger,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AlaisaiPillButton(
                        text = if (saveBusy) tr("جارٍ الحفظ...") else tr("💾 حفظ الإعدادات"),
                        enabled = !saveBusy && !imgBusy,
                        onClick = {
                            val draft = currentDraft()
                            phones = draft.phones
                            emails = draft.emails
                            banks = draft.banks
                            links = draft.links
                            phoneDraftVal = ""; phoneDraftLbl = ""
                            emailDraftVal = ""; emailDraftLbl = ""
                            bankDraftVal = ""; bankDraftLbl = ""
                            linkDraftVal = ""; linkDraftLbl = ""
                            saveBusy = true
                            saveFeedback = null
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) { store.saveProfile(addonKey, draft) }
                                saveBusy = false
                                if (ok) {
                                    onProfileSaved(draft)
                                    onToast(msgSaveOk)
                                    onDismiss()
                                } else {
                                    saveFeedback = msgSaveErr
                                    onToast(msgSaveErr)
                                }
                            }
                        },
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(tr("إلغاء"), onClick = onDismiss)
                }
            }
        }
    }
}

@Composable
private fun AddonContactGroupEditor(
    title: String,
    valueHint: String,
    entries: List<AddonContactEntry>,
    draftValue: String,
    draftLabel: String,
    onDraftValueChange: (String) -> Unit,
    onDraftLabelChange: (String) -> Unit,
    onChange: (List<AddonContactEntry>) -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    var editingIndex by remember { mutableStateOf<Int?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = if (entries.isNotEmpty()) "$title (${entries.size})" else title,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = g.accent,
        )
        entries.forEachIndexed { idx, entry ->
            val isEditing = editingIndex == idx
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isEditing) g.accent.copy(alpha = 0.14f) else g.panel2)
                    .border(
                        BorderStroke(1.dp, if (isEditing) g.accent else Color.Transparent),
                        RoundedCornerShape(8.dp),
                    )
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(entry.value, style = MaterialTheme.typography.bodySmall, color = g.text)
                    if (entry.label.isNotBlank()) {
                        Text(entry.label, style = MaterialTheme.typography.labelSmall, color = g.muted)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "✏️",
                        modifier = Modifier.clickable {
                            editingIndex = idx
                            onDraftValueChange(entry.value)
                            onDraftLabelChange(entry.label)
                        }.padding(horizontal = 2.dp),
                    )
                    Text(
                        text = "🗑",
                        modifier = Modifier.clickable {
                            if (editingIndex == idx) {
                                editingIndex = null
                                onDraftValueChange("")
                                onDraftLabelChange("")
                            }
                            onChange(entries.filterIndexed { i, _ -> i != idx })
                        }.padding(horizontal = 2.dp),
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            AlaisaiFieldInput(draftValue, onDraftValueChange, valueHint, modifier = Modifier.weight(1.3f))
            AlaisaiFieldInput(draftLabel, onDraftLabelChange, tr("وصف"), modifier = Modifier.weight(0.9f))
            AlaisaiPillButton(
                text = if (editingIndex != null) "✓" else "+",
                enabled = draftValue.isNotBlank(),
                onClick = {
                    val v = draftValue.trim()
                    val l = draftLabel.trim()
                    val idx = editingIndex
                    if (idx != null && idx in entries.indices) {
                        onChange(entries.mapIndexed { i, item -> if (i == idx) AddonContactEntry(v, l) else item })
                    } else {
                        onChange(entries + AddonContactEntry(v, l))
                    }
                    editingIndex = null
                    onDraftValueChange("")
                    onDraftLabelChange("")
                },
                containerColor = g.accent,
                contentColor = g.accentInk,
                borderColor = g.accent,
            )
            if (editingIndex != null) {
                AlaisaiPillButton(
                    text = "✕",
                    onClick = {
                        editingIndex = null
                        onDraftValueChange("")
                        onDraftLabelChange("")
                    },
                )
            }
        }
    }
}

internal fun buildHtmlCatalogDocument(
    title: String,
    tagline: String,
    avatarDataUrl: String,
    bio: String,
    phone: String,
    mapUrl: String,
    address: String,
    sectionTitle: String,
    items: List<Triple<String, String, String>>, // (name, price, note)
    accentHex: String,
): String {
    val esc = AddonProfileLockStore.Companion::safeHtmlEscape
    val avatarHtml = if (avatarDataUrl.isNotBlank() && AddonProfileLockStore.isValidAvatarDataUrl(avatarDataUrl)) {
        "<img alt=\"\" src=\"${esc(avatarDataUrl)}\">"
    } else ""
    val waDigits = phone.filter { it.isDigit() }
    val btns = buildString {
        if (phone.isNotBlank()) {
            append("<a href=\"tel:${esc(phone.filter { it.isDigit() || it == '+' })}\">اتصال</a>")
            if (waDigits.isNotEmpty()) append("<a href=\"https://wa.me/${esc(waDigits)}\">واتساب</a>")
        }
        if (mapUrl.startsWith("https://", true) || mapUrl.startsWith("http://", true)) {
            append("<a href=\"${esc(mapUrl)}\">الموقع</a>")
        }
    }
    val cards = items.joinToString("\n") { (name, price, note) ->
        "<article class=\"c\"><h3>${esc(name)}</h3>" +
            (if (price.isNotBlank()) "<p class=\"pr\">${esc(price)}</p>" else "") +
            (if (note.isNotBlank()) "<p>${esc(note).replace("\n", "<br>")}</p>" else "") +
            "</article>"
    }
    return "<!doctype html><html lang=\"ar\" dir=\"rtl\"><head><meta charset=\"utf-8\">" +
        "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">" +
        "<title>${esc(title)}</title>" +
        "<style>*{box-sizing:border-box}body{margin:0;font-family:Tajawal,system-ui,sans-serif;background:#f3f4f2;color:#1a1d1c;line-height:1.7}" +
        "header{background:${esc(accentHex)};color:#fff;padding:28px 18px;text-align:center}" +
        "header img{width:84px;height:84px;border-radius:50%;object-fit:cover;border:3px solid #fff8;margin:0 auto 8px;display:block}" +
        "h1{margin:0;font-size:24px}main{max-width:960px;margin:0 auto;padding:16px}" +
        "h2{margin:24px 0 10px;border-inline-start:5px solid ${esc(accentHex)};padding-inline-start:10px}" +
        ".g{display:grid;grid-template-columns:repeat(auto-fill,minmax(220px,1fr));gap:12px}" +
        ".c{background:#fff;border-radius:12px;padding:12px;box-shadow:0 1px 3px #0002}" +
        ".c h3{margin:0 0 4px}.pr{margin:0;color:${esc(accentHex)};font-weight:700}" +
        ".btns{display:flex;gap:8px;justify-content:center;margin-top:12px;flex-wrap:wrap}" +
        ".btns a{background:#fff;color:${esc(accentHex)};padding:8px 18px;border-radius:99px;text-decoration:none;font-weight:700}" +
        "footer{text-align:center;padding:24px;color:#666;font-size:13px}</style></head>" +
        "<body><header>$avatarHtml<h1>${esc(title)}</h1>" +
        (if (tagline.isNotBlank()) "<div>${esc(tagline)}</div>" else "") +
        (if (bio.isNotBlank()) "<p>${esc(bio)}</p>" else "") +
        (if (btns.isNotEmpty()) "<div class=\"btns\">$btns</div>" else "") +
        "</header><main><section><h2>${esc(sectionTitle)}</h2><div class=\"g\">$cards</div></section></main>" +
        "<footer>${esc(address)}<br>أُنشئ بواسطة العيسائي برو</footer></body></html>"
}
