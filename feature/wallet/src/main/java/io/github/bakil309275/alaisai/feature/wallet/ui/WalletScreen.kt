package io.github.bakil309275.alaisai.feature.wallet.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.bakil309275.alaisai.core.design.component.AlaisaiDialogFrame
import io.github.bakil309275.alaisai.core.design.component.AlaisaiFieldInput
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPanel
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPillButton
import io.github.bakil309275.alaisai.core.design.theme.BadgeOfficial
import io.github.bakil309275.alaisai.core.design.theme.LocalAlaisaiGlass
import io.github.bakil309275.alaisai.core.design.util.tr
import io.github.bakil309275.alaisai.core.network.model.AlaisaiErrorFormatter
import io.github.bakil309275.alaisai.core.network.model.EcoAdPackageDto
import io.github.bakil309275.alaisai.core.network.model.EcoRewardedAdDto
import io.github.bakil309275.alaisai.core.network.model.RewardedAdHelper
import io.github.bakil309275.alaisai.core.network.model.WalletVaultCardDto
import io.github.bakil309275.alaisai.feature.wallet.data.WalletRepository
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Native Wallet & Points screen styled with v2.33.2 Alaisai glass tokens.
 * Preserves recharge card redemption, peer transfer + recipient lookup, payout requests,
 * bulk offers, agents directory, and transaction ledger.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WalletScreen(
    modifier: Modifier = Modifier,
    viewModel: WalletViewModel = hiltViewModel(),
) {
    val g = LocalAlaisaiGlass.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // Secrets/card PINs intentionally kept in plain remember (never saved in Bundle/SavedState).
    var pin by remember { mutableStateOf("") }
    var selectedPayMethodId by rememberSaveable { mutableStateOf("") }
    var localCopiedHint by remember { mutableStateOf<String?>(null) }
    var showCardCheckSection by rememberSaveable { mutableStateOf(false) }
    var showTransferSection by rememberSaveable { mutableStateOf(false) }
    var showGiftSection by rememberSaveable { mutableStateOf(false) }
    var showPayoutSection by rememberSaveable { mutableStateOf(false) }
    var showBulkSection by rememberSaveable { mutableStateOf(false) }
    var showAgentsSection by rememberSaveable { mutableStateOf(false) }
    var showLedgerSection by rememberSaveable { mutableStateOf(false) }
    var showAdsSection by rememberSaveable { mutableStateOf(false) }
    var showStoreSection by rememberSaveable { mutableStateOf(false) }
    var checkPinsText by remember { mutableStateOf("") }
    var transferTo by rememberSaveable { mutableStateOf("") }
    var transferAmount by rememberSaveable { mutableStateOf("") }
    var giftTo by rememberSaveable { mutableStateOf("") }
    var selectedGiftId by rememberSaveable { mutableStateOf("") }
    var useFreeGift by rememberSaveable { mutableStateOf(false) }
    var bulkQtyInput by rememberSaveable { mutableStateOf("10") }
    var payoutAmt by rememberSaveable { mutableStateOf("") }
    var payoutMethod by rememberSaveable { mutableStateOf("") }
    var payoutAcct by rememberSaveable { mutableStateOf("") }
    var showAgentForm by rememberSaveable { mutableStateOf(false) }
    var agName by rememberSaveable { mutableStateOf("") }
    var agPhone by rememberSaveable { mutableStateOf("") }
    var agNote by rememberSaveable { mutableStateOf("") }
    val agLevelValues = remember { mutableStateMapOf<Int, String>() }
    var pendingAdPkg by remember { mutableStateOf<EcoAdPackageDto?>(null) }
    var adBusiness by rememberSaveable { mutableStateOf("") }
    var adBody by rememberSaveable { mutableStateOf("") }
    var adRegion by rememberSaveable { mutableStateOf("") }
    var confirmSpend by remember { mutableStateOf<Triple<String, String, Pair<String, Double>>?>(null) }
    var activeRewardedAd by remember { mutableStateOf<EcoRewardedAdDto?>(null) }
    var pendingGiftAfterAd by remember { mutableStateOf<Triple<String, String, Boolean>?>(null) }
    var showMyPurchases by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    BackHandler(enabled = showMyPurchases) {
        showMyPurchases = false
    }

    val platformGateAd = remember(state.config.rewardedAds, state.config.geo) {
        RewardedAdHelper.findEnforcedAdForGate(state.config, "platform")
    }
    val hasMsg = if (state.message != null) 1 else 0
    val hasPlatformGateAd = if (platformGateAd != null) 1 else 0
    val hasErr = if (state.error != null) 1 else 0
    val hasLoading = if (state.loading && state.wallet == null) 1 else 0
    val hasGifts = if (state.config.gifts.isNotEmpty()) 1 else 0
    val hasBulk = if (state.config.bulk.isNotEmpty()) 1 else 0
    // header(1) + msg + platformGateAd + err + loading + balance(1) + quickBar(1) + redeem(1)
    val transferItemIdx = 4 + hasMsg + hasPlatformGateAd + hasErr + hasLoading
    // transfer(1) + gifts + payout(1) + bulk
    val agentsItemIdx = transferItemIdx + 2 + hasGifts + hasBulk

    LaunchedEffect(state.message) {
        if (state.message != null) {
            delay(3_500L)
            viewModel.clearBanner()
        }
    }

    LaunchedEffect(localCopiedHint) {
        if (localCopiedHint != null) {
            delay(2_800L)
            localCopiedHint = null
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .background(g.panel),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.AccountBalanceWallet,
                        contentDescription = null,
                        tint = g.accent,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = tr("المحفظة والنقاط"),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                }
                IconButton(onClick = viewModel::refresh, enabled = !state.loading) {
                    Icon(Icons.Rounded.Refresh, contentDescription = tr("تحديث"), tint = g.accent)
                }
            }
        }

        state.message?.let { msg ->
            item {
                AlaisaiPanel(
                    backgroundColor = g.success.copy(alpha = 0.14f),
                    borderColor = g.success.copy(alpha = 0.4f),
                    contentPadding = 10.dp,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = msg,
                            color = g.success,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = viewModel::clearBanner, modifier = Modifier.size(26.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = tr("إغلاق"), tint = g.success, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        if (platformGateAd != null) {
            item {
                AlaisaiPanel(
                    backgroundColor = g.accent.copy(alpha = 0.12f),
                    borderColor = g.accent.copy(alpha = 0.45f),
                    contentPadding = 10.dp,
                    modifier = Modifier.clickable { activeRewardedAd = platformGateAd },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "🎬 ${platformGateAd.title}",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                color = g.text,
                            )
                            Text(
                                text = tr("إعلان فيديو مميّز على المنصة — اضغط للمشاهدة"),
                                style = MaterialTheme.typography.labelSmall,
                                color = g.muted,
                            )
                        }
                        Text(
                            text = tr("▶ مشاهدة"),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.accent,
                        )
                    }
                }
            }
        }

        state.error?.let { err ->
            item {
                AlaisaiPanel(
                    backgroundColor = g.danger.copy(alpha = 0.14f),
                    borderColor = g.danger.copy(alpha = 0.4f),
                    contentPadding = 10.dp,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = err,
                            color = g.danger,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = viewModel::clearBanner, modifier = Modifier.size(26.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = tr("إغلاق"), tint = g.danger, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        if (state.loading && state.wallet == null) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(color = g.accent)
                }
            }
        }

        // Balance Panel
        item {
            val currentWallet = state.wallet
            val bal = currentWallet?.bal ?: 0.0
            val earn = currentWallet?.earn ?: 0.0
            AlaisaiPanel(
                backgroundColor = g.panel2,
                borderColor = g.accent.copy(alpha = 0.5f),
                contentPadding = 16.dp,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (currentWallet != null) "${tr("رقم المحفظة")}: #${currentWallet.uid}" else "1$ = 100 ${tr("نقطة")}",
                        style = MaterialTheme.typography.labelLarge,
                        color = g.muted,
                    )
                    if (currentWallet != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AlaisaiPillButton(
                                text = tr("📋 نسخ"),
                                onClick = {
                                    clipboard.setText(AnnotatedString("#${currentWallet.uid}"))
                                    localCopiedHint = "✅ تم نسخ رقم المحفظة"
                                },
                                containerColor = g.panel,
                                contentColor = g.text,
                                borderColor = g.border,
                            )
                            AlaisaiPillButton(
                                text = tr("📤 مشاركة"),
                                onClick = {
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, "#${currentWallet.uid}")
                                    }
                                    runCatching {
                                        context.startActivity(Intent.createChooser(share, "مشاركة"))
                                    }
                                },
                                containerColor = g.panel,
                                contentColor = g.accent,
                                borderColor = g.accent.copy(alpha = 0.45f),
                            )
                        }
                    }
                }
                if (localCopiedHint != null) {
                    Text(
                        text = tr(localCopiedHint.orEmpty()),
                        style = MaterialTheme.typography.labelSmall,
                        color = g.success,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "$bal$  (${(bal * 100).roundToInt()} ${tr("نقطة")})",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = g.accent,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "${tr("أرباح المبدع")}: $earn$",
                        style = MaterialTheme.typography.bodyMedium,
                        color = g.text,
                    )
                    Text(
                        text = "${tr("الحدود:")} ${state.config.xferMax}$ / ${state.config.xferDaily}$ ${tr("يومياً")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = g.muted,
                    )
                }
            }
        }

        // Batch #26: Quick-jump bar (My Purchases / Transfer / Agents) matching src/commerce.js:888
        item {
            val availableVaultCount = state.vaultCards.count { it.st == "ok" }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AlaisaiPillButton(
                    text = "🎟 ${tr("مشترياتي")} ($availableVaultCount)",
                    onClick = { showMyPurchases = true },
                    containerColor = g.accent,
                    contentColor = g.accentInk,
                    borderColor = g.accent,
                )
                AlaisaiPillButton(
                    text = "💸 ${tr("تحويل نقاط لصديق")}",
                    onClick = {
                        showTransferSection = true
                        scope.launch { listState.animateScrollToItem(transferItemIdx) }
                    },
                )
                AlaisaiPillButton(
                    text = "🏪 ${tr("الوكلاء ونقاط البيع")}",
                    onClick = {
                        showAgentsSection = true
                        scope.launch { listState.animateScrollToItem(agentsItemIdx) }
                    },
                )
            }
        }

        // Redeem Recharge Card
        item {
            val activePayMethod = state.config.payments.firstOrNull { it.id == selectedPayMethodId }
                ?: state.config.payments.firstOrNull()
            AlaisaiPanel(
                backgroundColor = g.panel2,
                borderColor = g.border,
                contentPadding = 14.dp,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.CardGiftcard,
                        contentDescription = null,
                        tint = g.accent,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = tr("شحن رصيد بكرت (9 أرقام)"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                }
                if (state.config.payments.isNotEmpty()) {
                    WalletDropdownField(
                        label = tr("اختر وسيلة التحويل أو الدفع:"),
                        options = state.config.payments,
                        selected = activePayMethod ?: state.config.payments.first(),
                        optionLabel = { method ->
                            listOfNotNull(
                                method.icon.takeIf { it.isNotBlank() },
                                method.name.ifBlank { method.id },
                            ).joinToString(" ")
                        },
                        onSelect = { selectedPayMethodId = it.id },
                    )
                    if (activePayMethod != null && activePayMethod.account.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = g.panel,
                            border = BorderStroke(1.dp, g.accent.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${activePayMethod.name.ifBlank { activePayMethod.id }}: ${AlaisaiErrorFormatter.isolateLtr(activePayMethod.account)}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                        color = g.text,
                                    )
                                    if (activePayMethod.type.isNotBlank()) {
                                        Text(
                                            text = activePayMethod.type,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = g.muted,
                                        )
                                    }
                                }
                                AlaisaiPillButton(
                                    text = tr("📋 نسخ"),
                                    onClick = {
                                        clipboard.setText(AnnotatedString(activePayMethod.account))
                                        localCopiedHint = "✅ تم نسخ رقم الحساب"
                                    },
                                    containerColor = g.panel2,
                                    contentColor = g.accent,
                                    borderColor = g.accent.copy(alpha = 0.45f),
                                )
                            }
                        }
                    }
                }
                AlaisaiFieldInput(
                    value = pin,
                    onValueChange = { pin = it },
                    placeholder = tr("رقم الكرت (عربي أو إنجليزي)"),
                )
                AlaisaiPillButton(
                    text = tr("شحن الرصيد"),
                    onClick = { viewModel.redeem(pin); pin = "" },
                    enabled = !state.busy && pin.isNotBlank(),
                    containerColor = g.accent,
                    contentColor = g.accentInk,
                    borderColor = g.accent,
                    modifier = Modifier.fillMaxWidth(),
                )
                HorizontalDivider(color = g.border, modifier = Modifier.padding(vertical = 4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = tr("فحص حالة كرت أو عدة كروت"),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(
                        text = if (showCardCheckSection) tr("إخفاء") else tr("عرض"),
                        onClick = { showCardCheckSection = !showCardCheckSection },
                        containerColor = g.panel,
                        contentColor = g.accent,
                        borderColor = g.accent.copy(alpha = 0.45f),
                    )
                }
                if (showCardCheckSection) {
                    AlaisaiFieldInput(
                        value = checkPinsText,
                        onValueChange = { checkPinsText = it },
                        placeholder = tr("أرقام الكروت مفصولة بمسافة أو سطر"),
                        singleLine = false,
                        minLines = 2,
                    )
                    AlaisaiPillButton(
                        text = tr("فحص الحالة"),
                        onClick = { viewModel.checkCards(checkPinsText) },
                        enabled = !state.busy && checkPinsText.isNotBlank(),
                        containerColor = g.panel,
                        contentColor = g.accent,
                        borderColor = g.accent.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (state.cardCheckResults.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            state.cardCheckResults.forEach { card ->
                                val (lbl, col) = when (card.st) {
                                    "ok", "unused" -> tr("صالح للاستخدام") to g.success
                                    "used" -> tr("مستخدم مسبقاً") to g.warn
                                    else -> tr("ملغى أو غير صالح") to g.danger
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(g.panel)
                                        .border(BorderStroke(1.dp, col.copy(alpha = 0.4f)), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(text = card.pin, color = g.text, style = MaterialTheme.typography.labelLarge)
                                    Text(text = lbl, color = col, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Transfer Points (default collapsed)
        item {
            AlaisaiPanel(
                backgroundColor = g.panel2,
                borderColor = g.border,
                contentPadding = 14.dp,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = null,
                            tint = g.accent,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = tr("تحويل نقاط لمحفظة صديق"),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                        )
                    }
                    AlaisaiPillButton(
                        text = if (showTransferSection) tr("إخفاء") else tr("عرض"),
                        onClick = { showTransferSection = !showTransferSection },
                        containerColor = g.panel,
                        contentColor = g.accent,
                        borderColor = g.accent.copy(alpha = 0.45f),
                    )
                }
                if (showTransferSection) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AlaisaiFieldInput(
                            value = transferTo,
                            onValueChange = { transferTo = it },
                            placeholder = tr("رقم المحفظة"),
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = tr("تحقق"),
                            onClick = { viewModel.lookupRecipient(transferTo) },
                            containerColor = g.panel,
                            contentColor = g.accent,
                            borderColor = g.accent.copy(alpha = 0.5f),
                        )
                    }
                    state.lookupName?.let { name ->
                        Text(
                            text = "${tr("المستلم:")} $name",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = g.success,
                        )
                    }
                    AlaisaiFieldInput(
                        value = transferAmount,
                        onValueChange = { transferAmount = it },
                        placeholder = tr("المبلغ بالدولار (مثال: 1.5)"),
                    )
                    AlaisaiPillButton(
                        text = tr("تحويل الآن"),
                        onClick = { viewModel.transfer(transferTo, transferAmount) },
                        enabled = !state.busy,
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // Send Gift Panel (default collapsed + compact dropdown matching reference style)
        if (state.config.gifts.isNotEmpty()) {
            item {
                val activeGift = state.config.gifts.firstOrNull { it.id == selectedGiftId }
                    ?: state.config.gifts.first()
                val activeGiftId = activeGift.id
                val inventoryCount = state.wallet?.inventory
                    ?.firstOrNull { it.gid == activeGiftId }?.n ?: 0
                AlaisaiPanel(
                    backgroundColor = g.panel2,
                    borderColor = g.border,
                    contentPadding = 14.dp,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${tr("إرسال هدية لمحفظة أو مبدع")} (${state.config.gifts.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = if (showGiftSection) tr("إخفاء") else tr("عرض"),
                            onClick = { showGiftSection = !showGiftSection },
                            containerColor = g.panel,
                            contentColor = g.accent,
                            borderColor = g.accent.copy(alpha = 0.45f),
                        )
                    }
                    if (showGiftSection) {
                        AlaisaiFieldInput(
                            value = giftTo,
                            onValueChange = { giftTo = it },
                            placeholder = tr("رقم محفظة المستلم"),
                        )
                        WalletDropdownField(
                            label = tr("الهدية:"),
                            options = state.config.gifts,
                            selected = activeGift,
                            optionLabel = { gift ->
                                "${gift.icon} ${gift.name} (${String.format(java.util.Locale.US, "%.2f", gift.price)}$)"
                            },
                            onSelect = { selectedGiftId = it.id },
                        )
                        if (inventoryCount > 0) {
                            Text(
                                text = if (useFreeGift) "${tr("✓ استخدام هدية مجانية من مخزونك")} ($inventoryCount)" else "${tr("لديك")} $inventoryCount ${tr("هدية مجانية — اضغط لاستخدامها")}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (useFreeGift) g.success else g.warn,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(g.panel)
                                    .clickable { useFreeGift = !useFreeGift }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                        AlaisaiPillButton(
                            text = tr("إرسال الهدية"),
                            onClick = {
                                val useFree = useFreeGift && inventoryCount > 0
                                val giftGateAd = RewardedAdHelper.findEnforcedAdForGate(state.config, "gift")
                                if (giftGateAd != null) {
                                    pendingGiftAfterAd = Triple(giftTo, activeGiftId, useFree)
                                    activeRewardedAd = giftGateAd
                                } else {
                                    viewModel.sendGift(giftTo, activeGiftId, useFree)
                                }
                            },
                            enabled = !state.busy && giftTo.isNotBlank(),
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        // Payout Request (default collapsed for clean navigation)
        item {
            AlaisaiPanel(
                backgroundColor = g.panel2,
                borderColor = g.border,
                contentPadding = 14.dp,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${tr("مستحقاتي كصانع محتوى")} (${state.wallet?.earn ?: 0.0}$)",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(
                        text = if (showPayoutSection) tr("إخفاء") else tr("عرض"),
                        onClick = { showPayoutSection = !showPayoutSection },
                        containerColor = g.panel,
                        contentColor = g.accent,
                        borderColor = g.accent.copy(alpha = 0.45f),
                    )
                }
                if (showPayoutSection) {
                    Text(
                        text = "${tr("طلب سحب أرباح (الحد الأدنى")} ${state.config.minPayout}$)",
                        style = MaterialTheme.typography.labelSmall,
                        color = g.muted,
                    )
                    AlaisaiFieldInput(
                        value = payoutAmt,
                        onValueChange = { payoutAmt = it },
                        placeholder = tr("المبلغ ($)"),
                    )
                    AlaisaiFieldInput(
                        value = payoutMethod,
                        onValueChange = { payoutMethod = it },
                        placeholder = tr("وسيلة الاستلام (مثل: الكريمي)"),
                    )
                    AlaisaiFieldInput(
                        value = payoutAcct,
                        onValueChange = { payoutAcct = it },
                        placeholder = tr("رقم الحساب أو المحفظة"),
                    )
                    AlaisaiPillButton(
                        text = tr("إرسال طلب السحب"),
                        onClick = { viewModel.requestPayout(payoutAmt, payoutMethod, payoutAcct) },
                        enabled = !state.busy,
                        containerColor = g.panel,
                        contentColor = g.text,
                        borderColor = g.border,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // Bulk Offers + Live Bonus Calculator (default collapsed)
        if (state.config.bulk.isNotEmpty()) {
            item {
                val parsedQty = bulkQtyInput.trim().toIntOrNull() ?: 0
                val freeBonus = WalletRepository.calculateBulkBonus(parsedQty, state.config.bulk)
                AlaisaiPanel(
                    backgroundColor = g.panel2,
                    borderColor = g.warn.copy(alpha = 0.45f),
                    contentPadding = 14.dp,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${tr("عروض الكميات وحاسبة البونص")} (${state.config.bulk.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = g.warn,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = if (showBulkSection) tr("إخفاء") else tr("عرض"),
                            onClick = { showBulkSection = !showBulkSection },
                            containerColor = g.panel,
                            contentColor = g.warn,
                            borderColor = g.warn.copy(alpha = 0.45f),
                        )
                    }
                    if (showBulkSection) {
                        state.config.bulk.forEach { offer ->
                            Text(
                                text = "${tr("• اشترِ")} ${offer.min} ${tr("كروت واحصل على")} ${offer.free} ${tr("مجاناً")}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = g.text,
                            )
                        }
                        AlaisaiFieldInput(
                            value = bulkQtyInput,
                            onValueChange = { bulkQtyInput = it },
                            placeholder = tr("أدخل كمية الكروت لحساب المجاني"),
                        )
                        Text(
                            text = if (parsedQty > 0) {
                                "النتيجة: $parsedQty مدفوع + $freeBonus مجاني = ${parsedQty + freeBonus} كرت إجمالي"
                            } else {
                                "أدخل عدداً موجباً لحساب الكروت المجانية"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (freeBonus > 0) g.success else g.muted,
                        )
                    }
                }
            }
        }

        // Hierarchical Agents Directory + My Agent Status / Apply
        val filteredAgents = state.agents.filter { ag ->
            val pathMatches = state.agentFilterPath.withIndex().all { (idx, v) ->
                (ag.lv.getOrNull(idx) ?: "") == v
            }
            val q = state.agentSearchQuery.trim().lowercase()
            val queryMatches = q.isEmpty() ||
                "${ag.name} ${ag.lv.joinToString(" ")} ${ag.note} ${ag.phone}".lowercase().contains(q)
            pathMatches && queryMatches
        }
        val nextLevelIdx = state.agentFilterPath.size
        val nextLevelLabel = state.agentLevels.getOrNull(nextLevelIdx)
        val nextLevelOptions = if (nextLevelLabel != null) {
            filteredAgents.mapNotNull { it.lv.getOrNull(nextLevelIdx)?.takeIf { s -> s.isNotBlank() } }.distinct()
        } else {
            emptyList()
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AlaisaiPanel(
                    backgroundColor = g.panel2,
                    borderColor = g.border,
                    contentPadding = 14.dp,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Rounded.Storefront,
                                contentDescription = null,
                                tint = g.accent,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${tr("الوكلاء ونقاط البيع")} (${filteredAgents.size}/${state.agents.size})",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = g.text,
                            )
                        }
                        AlaisaiPillButton(
                            text = if (showAgentsSection) tr("إخفاء") else tr("عرض"),
                            onClick = { showAgentsSection = !showAgentsSection },
                            containerColor = g.panel,
                            contentColor = g.accent,
                            borderColor = g.accent.copy(alpha = 0.45f),
                        )
                    }
                    if (showAgentsSection) {
                        AlaisaiPillButton(
                            text = if (showAgentForm) tr("إخفاء الطلب") else tr("كن وكيلاً"),
                            onClick = { showAgentForm = !showAgentForm },
                            containerColor = g.panel,
                            contentColor = g.accent,
                            borderColor = g.accent.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                if (showAgentsSection) {

                state.myAgent?.let { mine ->
                    val statusLbl = when (mine.st) {
                        "active" -> tr("معتمد")
                        "off" -> tr("موقوف")
                        else -> tr("قيد المراجعة")
                    }
                    AlaisaiPanel(
                        backgroundColor = g.panel2,
                        borderColor = g.accent.copy(alpha = 0.4f),
                        contentPadding = 10.dp,
                    ) {
                        Text(
                            text = "${tr("حالة طلب الوكالة:")} ${mine.name} — $statusLbl",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = g.accent,
                        )
                    }
                }

                if (showAgentForm) {
                    val lvLabels = state.agentLevels.ifEmpty { listOf(tr("الدولة"), tr("المحافظة"), tr("المديرية")) }
                    AlaisaiPanel(
                        backgroundColor = g.panel2,
                        borderColor = g.accent.copy(alpha = 0.45f),
                        contentPadding = 12.dp,
                    ) {
                        Text(
                            text = tr("تقديم طلب وكالة جديد"),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                        )
                        AlaisaiFieldInput(
                            value = agName,
                            onValueChange = { agName = it },
                            placeholder = tr("اسم الوكيل أو المحل"),
                        )
                        AlaisaiFieldInput(
                            value = agPhone,
                            onValueChange = { agPhone = it },
                            placeholder = tr("رقم الهاتف للتواصل"),
                        )
                        lvLabels.forEachIndexed { idx, label ->
                            AlaisaiFieldInput(
                                value = agLevelValues[idx] ?: "",
                                onValueChange = { agLevelValues[idx] = it },
                                placeholder = label,
                            )
                        }
                        AlaisaiFieldInput(
                            value = agNote,
                            onValueChange = { agNote = it },
                            placeholder = tr("ملاحظات اختيارية (ساعات العمل / العنوان)"),
                        )
                        AlaisaiPillButton(
                            text = tr("إرسال طلب الوكالة"),
                            onClick = {
                                val lvList = lvLabels.indices.map { (agLevelValues[it] ?: "").trim() }
                                viewModel.applyAsAgent(agName, agPhone, lvList, agNote)
                                showAgentForm = false
                            },
                            enabled = !state.busy && agName.isNotBlank() && agPhone.isNotBlank(),
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                AlaisaiFieldInput(
                    value = state.agentSearchQuery,
                    onValueChange = viewModel::setAgentSearchQuery,
                    placeholder = tr("ابحث بالاسم أو المنطقة أو الهاتف..."),
                )

                if (state.agentFilterPath.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        state.agentFilterPath.forEachIndexed { idx, value ->
                            val lvName = state.agentLevels.getOrNull(idx) ?: "مستوى ${idx + 1}"
                            Text(
                                text = "$lvName: $value ✕",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = g.accentInk,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(g.accent)
                                    .clickable { viewModel.truncateAgentPath(idx) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }

                if (nextLevelLabel != null && nextLevelOptions.isNotEmpty()) {
                    Text(
                        text = "${tr("تصفية حسب")} $nextLevelLabel:",
                        style = MaterialTheme.typography.labelSmall,
                        color = g.muted,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        nextLevelOptions.forEach { opt ->
                            val count = filteredAgents.count { it.lv.getOrNull(nextLevelIdx) == opt }
                            Text(
                                text = "$opt ($count)",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = g.text,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(g.panel2)
                                    .border(BorderStroke(1.dp, g.border), RoundedCornerShape(999.dp))
                                    .clickable { viewModel.pickAgentLevel(opt) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
                }
            }
        }

        if (showAgentsSection && filteredAgents.isEmpty()) {
            item {
                Text(
                    text = if (state.agents.isEmpty()) tr("لا يوجد وكلاء معروضون حالياً.") else tr("لا وكلاء مطابقون لهذه التصفية."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = g.muted,
                )
            }
        } else if (showAgentsSection) {
            items(filteredAgents, key = { it.id }) { agent ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(g.panel2)
                        .border(BorderStroke(1.dp, g.border), RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = agent.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                        )
                        if (agent.isVerified) {
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = tr("موثوق"),
                                tint = BadgeOfficial,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = tr("موثوق"),
                                style = MaterialTheme.typography.labelSmall,
                                color = BadgeOfficial,
                            )
                        }
                    }
                    if (agent.lv.isNotEmpty()) {
                        Text(
                            text = agent.lv.filter { it.isNotBlank() }.joinToString(" › "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = g.muted,
                        )
                    }
                    Text(
                        text = "${tr("الهاتف:")} ${agent.phone}" + if (agent.w > 0) " · ${tr("محفظة")} #${agent.w}" else "",
                        style = MaterialTheme.typography.labelLarge,
                        color = g.text,
                    )
                    if (agent.w > 0) {
                        AlaisaiPillButton(
                            text = "${tr("حوّل لهذا الوكيل")} (#${agent.w})",
                            onClick = {
                                transferTo = agent.w.toString()
                                viewModel.lookupRecipient(transferTo)
                            },
                            containerColor = g.panel,
                            contentColor = g.accent,
                            borderColor = g.accent.copy(alpha = 0.45f),
                        )
                    }
                }
            }
        }

        // Ledger (default collapsed)
        val ledger = state.wallet?.ledger.orEmpty()
        if (ledger.isNotEmpty()) {
            item {
                AlaisaiPanel(
                    backgroundColor = g.panel2,
                    borderColor = g.border,
                    contentPadding = 14.dp,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${tr("آخر الحركات المالية")} (${ledger.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = if (showLedgerSection) tr("إخفاء") else tr("عرض"),
                            onClick = { showLedgerSection = !showLedgerSection },
                            containerColor = g.panel,
                            contentColor = g.accent,
                            borderColor = g.accent.copy(alpha = 0.45f),
                        )
                    }
                }
            }
            if (showLedgerSection) {
            items(ledger.take(20), key = { it.id }) { entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(g.panel2)
                        .border(BorderStroke(1.dp, g.border), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = entry.meta.ifBlank { entry.kind },
                            style = MaterialTheme.typography.bodyMedium,
                            color = g.text,
                        )
                        Text(
                            text = entry.kind,
                            style = MaterialTheme.typography.labelSmall,
                            color = g.muted,
                        )
                    }
                    val delta = if (entry.bal != 0.0) entry.bal else entry.earn
                    val prefix = if (delta >= 0) "+" else ""
                    Text(
                        text = "$prefix$delta$",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (delta >= 0) g.success else g.danger,
                    )
                }
            }
            }
        }

        // Real Sponsored Ads & Reward Claims (default collapsed)
        val totalAdsCount = state.config.rewardedAds.size + state.ads.size
        item {
            AlaisaiPanel(
                backgroundColor = g.panel2,
                borderColor = g.border,
                contentPadding = 14.dp,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${tr("الإعلانات الممولة والمكافآت")} ($totalAdsCount)",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(
                        text = if (showAdsSection) tr("إخفاء") else tr("عرض"),
                        onClick = { showAdsSection = !showAdsSection },
                        containerColor = g.panel,
                        contentColor = g.accent,
                        borderColor = g.accent.copy(alpha = 0.45f),
                    )
                }
            }
        }
        if (showAdsSection) {
        if (state.config.rewardedAds.isNotEmpty()) {
            items(state.config.rewardedAds, key = { "rad_${it.id}" }) { rad ->
                val needsVideo = RewardedAdHelper.requiresVideoPlayback(rad)
                val hasValidVideo = !needsVideo || RewardedAdHelper.resolvePlayableVideoUrl(rad) != null
                AlaisaiPanel(
                    backgroundColor = g.panel2,
                    borderColor = if (hasValidVideo) g.accent.copy(alpha = 0.45f) else g.danger.copy(alpha = 0.45f),
                    contentPadding = 12.dp,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = rad.title,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = RewardedAdHelper.rewardSummaryLabel(rad),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.success,
                        )
                    }
                    Text(
                        text = listOfNotNull(
                            rad.sponsor.takeIf { it.isNotBlank() },
                            RewardedAdHelper.mediaSummaryLabel(rad),
                            "${rad.duration}s",
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = g.muted,
                    )
                    if (!hasValidVideo) {
                        Text(
                            text = tr("⚠️ لا يوجد رابط فيديو صالح — لن تُحتسب المكافأة."),
                            style = MaterialTheme.typography.labelSmall,
                            color = g.danger,
                        )
                    }
                    AlaisaiPillButton(
                        text = tr("▶ مشاهدة"),
                        enabled = hasValidVideo,
                        onClick = { activeRewardedAd = rad },
                        containerColor = if (hasValidVideo) g.accent else g.glass,
                        contentColor = if (hasValidVideo) g.accentInk else g.muted,
                        borderColor = if (hasValidVideo) g.accent else g.border,
                    )
                }
            }
        }
        if (state.ads.isEmpty() && state.config.rewardedAds.isEmpty()) {
            item {
                Text(
                    text = tr("لا توجد إعلانات ممولة متاحة حالياً."),
                    style = MaterialTheme.typography.bodySmall,
                    color = g.muted,
                )
            }
        } else if (state.ads.isNotEmpty()) {
            items(state.ads, key = { "ad_${it.id}" }) { ad ->
                AlaisaiPanel(
                    backgroundColor = g.panel2,
                    borderColor = g.border,
                    contentPadding = 12.dp,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = ad.business.ifBlank { tr("إعلان مموّل") },
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                        )
                        if (ad.region.isNotBlank()) {
                            Text(
                                text = ad.region,
                                style = MaterialTheme.typography.labelSmall,
                                color = g.accent,
                            )
                        }
                    }
                    if (ad.text.isNotBlank()) {
                        Text(
                            text = ad.text,
                            style = MaterialTheme.typography.bodySmall,
                            color = g.muted,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${ad.views} ${tr("مشاهدة")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = g.muted,
                        )
                        AlaisaiPillButton(
                            text = if (state.claimingAdId == ad.id) tr("جاري التحميل...") else tr("استلام المكافأة"),
                            enabled = state.claimingAdId == null,
                            onClick = { viewModel.claimAdReward(ad.id) },
                            containerColor = g.accent,
                            contentColor = g.accentInk,
                            borderColor = g.accent,
                        )
                    }
                }
            }
        }

        }

        // Real Eco Spend Storefront (default collapsed)
        val totalStoreCount = state.config.plans.size +
            state.config.channels.size +
            state.config.addons.size +
            state.config.adPackages.size
        if (totalStoreCount > 0) {
            item {
                AlaisaiPanel(
                    backgroundColor = g.panel2,
                    borderColor = g.border,
                    contentPadding = 14.dp,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Rounded.Storefront,
                                contentDescription = null,
                                tint = g.accent,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${tr("المتجر والباقات المدفوعة")} ($totalStoreCount)",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = g.text,
                            )
                        }
                        AlaisaiPillButton(
                            text = if (showStoreSection) tr("إخفاء") else tr("عرض"),
                            onClick = { showStoreSection = !showStoreSection },
                            containerColor = g.panel,
                            contentColor = g.accent,
                            borderColor = g.accent.copy(alpha = 0.45f),
                        )
                    }
                }
            }
            if (showStoreSection) {
            if (state.config.plans.isNotEmpty()) {
                item {
                    Text(tr("باقات الاشتراك"), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = g.accent)
                }
                items(state.config.plans, key = { "plan_${it.id}" }) { plan ->
                    val owned = state.isOwned("plan", plan.id)
                    val busy = state.spendingKey == "plan:${plan.id}"
                    AlaisaiPanel(backgroundColor = g.panel2, borderColor = if (owned) g.success.copy(alpha = 0.5f) else g.border, contentPadding = 12.dp) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(plan.name.ifBlank { plan.id }, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
                                if (plan.features.isNotEmpty()) {
                                    Text(plan.features.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = g.muted)
                                }
                            }
                            Text("${plan.price}$", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = g.accent)
                        }
                        AlaisaiPillButton(
                            text = when {
                                owned -> tr("مملوك بالفعل")
                                busy -> tr("جاري التحميل...")
                                else -> tr("شراء من الرصيد")
                            },
                            enabled = !owned && state.spendingKey == null && state.wallet != null,
                            onClick = { confirmSpend = Triple("plan", plan.id, plan.name.ifBlank { plan.id } to plan.price) },
                            containerColor = if (owned) g.success.copy(alpha = 0.16f) else g.accent,
                            contentColor = if (owned) g.success else g.accentInk,
                            borderColor = if (owned) g.success else g.accent,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            if (state.config.channels.isNotEmpty()) {
                item {
                    Text(tr("القنوات المدفوعة"), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = g.accent)
                }
                items(state.config.channels, key = { "ch_${it.id}" }) { ch ->
                    val owned = state.isOwned("channel", ch.id)
                    val busy = state.spendingKey == "channel:${ch.id}"
                    AlaisaiPanel(backgroundColor = g.panel2, borderColor = if (owned) g.success.copy(alpha = 0.5f) else g.border, contentPadding = 12.dp) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${ch.icon} ${ch.name.ifBlank { ch.id }}".trim(), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
                                if (ch.desc.isNotBlank()) Text(ch.desc, style = MaterialTheme.typography.labelSmall, color = g.muted)
                            }
                            Text("${ch.price}$", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = g.accent)
                        }
                        AlaisaiPillButton(
                            text = when {
                                owned -> tr("مملوك بالفعل")
                                busy -> tr("جاري التحميل...")
                                else -> tr("اشتراك من الرصيد")
                            },
                            enabled = !owned && state.spendingKey == null && state.wallet != null,
                            onClick = { confirmSpend = Triple("channel", ch.id, ch.name.ifBlank { ch.id } to ch.price) },
                            containerColor = if (owned) g.success.copy(alpha = 0.16f) else g.accent,
                            contentColor = if (owned) g.success else g.accentInk,
                            borderColor = if (owned) g.success else g.accent,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            if (state.config.addons.isNotEmpty()) {
                item {
                    Text(tr("الإضافات المدفوعة"), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = g.accent)
                }
                items(state.config.addons, key = { "addon_${it.id}" }) { item ->
                    val owned = state.isOwned("addon", item.id)
                    val busy = state.spendingKey == "addon:${item.id}"
                    AlaisaiPanel(backgroundColor = g.panel2, borderColor = if (owned) g.success.copy(alpha = 0.5f) else g.border, contentPadding = 12.dp) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.name.ifBlank { item.id }, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
                                if (item.desc.isNotBlank()) Text(item.desc, style = MaterialTheme.typography.labelSmall, color = g.muted)
                            }
                            Text("${item.price}$", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = g.accent)
                        }
                        AlaisaiPillButton(
                            text = when {
                                owned -> tr("مملوك بالفعل")
                                busy -> tr("جاري التحميل...")
                                else -> tr("شراء من الرصيد")
                            },
                            enabled = !owned && state.spendingKey == null && state.wallet != null,
                            onClick = { confirmSpend = Triple("addon", item.id, item.name.ifBlank { item.id } to item.price) },
                            containerColor = if (owned) g.success.copy(alpha = 0.16f) else g.accent,
                            contentColor = if (owned) g.success else g.accentInk,
                            borderColor = if (owned) g.success else g.accent,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            if (state.config.adPackages.isNotEmpty()) {
                item {
                    Text(tr("باقات الترويج والإعلانات"), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = g.accent)
                }
                items(state.config.adPackages, key = { "adpkg_${it.id}" }) { pkg ->
                    val busy = state.spendingKey == "ad:${pkg.id}"
                    AlaisaiPanel(backgroundColor = g.panel2, borderColor = g.border, contentPadding = 12.dp) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(pkg.name.ifBlank { pkg.id }, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
                                if (pkg.desc.isNotBlank()) Text(pkg.desc, style = MaterialTheme.typography.labelSmall, color = g.muted)
                            }
                            Text("${pkg.price}$", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = g.accent)
                        }
                        AlaisaiPillButton(
                            text = if (busy) tr("جاري التحميل...") else tr("إطلاق حملة إعلانية"),
                            enabled = state.spendingKey == null && state.wallet != null,
                            onClick = {
                                adBusiness = ""
                                adBody = ""
                                adRegion = ""
                                pendingAdPkg = pkg
                            },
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
    }

    confirmSpend?.let { (kind, id, info) ->
        val (title, price) = info
        Dialog(onDismissRequest = { confirmSpend = null }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { confirmSpend = null }
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame {
                Text(tr("تأكيد الشراء من الرصيد"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
                Text("$title — $price$ (${(price * 100.0).roundToInt()} ${tr("نقطة")})", style = MaterialTheme.typography.bodyMedium, color = g.accent)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    AlaisaiPillButton(
                        text = tr("إلغاء"),
                        onClick = { confirmSpend = null },
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(
                        text = tr("تأكيد الشراء"),
                        onClick = {
                            viewModel.spendItem(kind = kind, itemId = id, itemName = title)
                            confirmSpend = null
                        },
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.weight(1f),
                    )
                }
                }
            }
        }
    }

    pendingAdPkg?.let { pkg ->
        Dialog(onDismissRequest = { pendingAdPkg = null }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { pendingAdPkg = null }
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame {
                Text("${tr("إطلاق حملة إعلانية")}: ${pkg.name.ifBlank { pkg.id }}", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = g.text)
                Text("${pkg.price}$ (${(pkg.price * 100.0).roundToInt()} ${tr("نقطة")})", style = MaterialTheme.typography.labelLarge, color = g.accent)
                AlaisaiFieldInput(value = adBusiness, onValueChange = { adBusiness = it }, placeholder = tr("اسم المتجر أو النشاط"))
                AlaisaiFieldInput(value = adBody, onValueChange = { adBody = it }, placeholder = tr("نص الإعلان"), singleLine = false, minLines = 2)
                AlaisaiFieldInput(value = adRegion, onValueChange = { adRegion = it }, placeholder = tr("المنطقة المستهدفة (اختياري)"))
                Text(
                    text = tr("استهداف جغرافي سريع"),
                    style = MaterialTheme.typography.labelSmall,
                    color = g.muted,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val presetRegions = listOf(
                        "" to tr("عالمي"),
                        "اليمن" to tr("اليمن"),
                        "السعودية" to tr("السعودية"),
                        "الإمارات" to tr("الإمارات"),
                        "مصر" to tr("مصر"),
                        "الأردن" to tr("الأردن"),
                        "الكويت" to tr("الكويت"),
                        "قطر" to tr("قطر"),
                        "عُمان" to tr("عُمان"),
                    )
                    presetRegions.forEach { (value, label) ->
                        val selected = adRegion.trim() == value
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) g.accent else g.glass,
                            border = BorderStroke(1.dp, if (selected) g.accent else g.border),
                            modifier = Modifier.clickable { adRegion = value },
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = if (selected) g.accentInk else g.text,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    AlaisaiPillButton(
                        text = tr("إلغاء"),
                        onClick = { pendingAdPkg = null },
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(
                        text = tr("إرسال الإعلان"),
                        enabled = adBusiness.isNotBlank() && adBody.isNotBlank(),
                        onClick = {
                            viewModel.spendItem(
                                kind = "ad",
                                itemId = pkg.id,
                                itemName = pkg.name.ifBlank { pkg.id },
                                business = adBusiness,
                                text = adBody,
                                region = adRegion.ifBlank { null },
                            )
                            pendingAdPkg = null
                        },
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                        modifier = Modifier.weight(1f),
                    )
                }
                }
            }
        }
    }

    val watchingAd = activeRewardedAd
    if (watchingAd != null) {
        RewardedAdPlayerDialog(
            ad = watchingAd,
            claiming = state.claimingRewardedAdId == watchingAd.id,
            onClaimReward = { onResult ->
                viewModel.claimRewardedAd(watchingAd.id, onResult)
            },
            onCompleted = {
                val pending = pendingGiftAfterAd
                if (pending != null) {
                    pendingGiftAfterAd = null
                    viewModel.sendGift(pending.first, pending.second, pending.third)
                }
            },
            onDismiss = {
                activeRewardedAd = null
                pendingGiftAfterAd = null
            },
        )
    }

    if (showMyPurchases) {
        MyPurchasesDialog(
            cards = state.vaultCards,
            busy = state.vaultBusy,
            autoCharge = state.autoChargeVault,
            onToggleAutoCharge = viewModel::setAutoChargeVault,
            onAddCard = { pinVal, labelVal -> viewModel.addVaultCard(pinVal, labelVal) },
            onRedeemCard = viewModel::redeemVaultCard,
            onRemoveCard = viewModel::removeVaultCard,
            onCheckAll = viewModel::checkVaultCards,
            onCopyText = { textVal, hintMsg ->
                clipboard.setText(AnnotatedString(textVal))
                localCopiedHint = hintMsg
            },
            onShareText = { textVal ->
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, textVal)
                }
                runCatching { context.startActivity(Intent.createChooser(share, "مشاركة")) }
            },
            onDismiss = { showMyPurchases = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MyPurchasesDialog(
    cards: List<WalletVaultCardDto>,
    busy: Boolean,
    autoCharge: Boolean,
    onToggleAutoCharge: (Boolean) -> Unit,
    onAddCard: (pin: String, label: String) -> Unit,
    onRedeemCard: (String) -> Unit,
    onRemoveCard: (String) -> Unit,
    onCheckAll: () -> Unit,
    onCopyText: (String, String) -> Unit,
    onShareText: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    var newPin by remember { mutableStateOf("") }
    var newLabel by remember { mutableStateOf("") }
    val okCards = remember(cards) { cards.filter { it.st == "ok" } }
    val copyAllText = remember(okCards) { okCards.joinToString("\n") { "${it.label} — ${it.pin}" } }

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
                .padding(14.dp),
            contentAlignment = Alignment.Center,
        ) {
            AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                Text(
                    text = "🎟 ${tr("مشترياتي من الكروت")} (${okCards.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = g.text,
                )
                Text(
                    text = tr("الكرت يصلح لأي حساب وأي جهاز ويُستخدم مرة واحدة: اشحن به محفظتك، أو انسخه وشاركه لإهدائه أو بيعه."),
                    style = MaterialTheme.typography.bodySmall,
                    color = g.muted,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AlaisaiPillButton(
                        text = tr("📋 نسخ الكل"),
                        enabled = okCards.isNotEmpty(),
                        onClick = { onCopyText(copyAllText, "✅ تم نسخ الكروت الصالحة") },
                    )
                    AlaisaiPillButton(
                        text = tr("📤 مشاركة الكل"),
                        enabled = okCards.isNotEmpty(),
                        onClick = { onShareText(copyAllText) },
                    )
                    AlaisaiPillButton(
                        text = if (busy) tr("جارٍ التحقق...") else tr("🔄 تحديث الحالة"),
                        enabled = !busy && okCards.isNotEmpty(),
                        onClick = onCheckAll,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = autoCharge, onCheckedChange = onToggleAutoCharge)
                    Text(
                        text = tr("اشحن محفظتي تلقائياً بأي كرت يصلني من المالك"),
                        style = MaterialTheme.typography.bodySmall,
                        color = g.text,
                        modifier = Modifier.weight(1f),
                    )
                }
                AlaisaiPanel(backgroundColor = g.panel, contentPadding = 10.dp) {
                    Text(
                        text = tr("حفظ كرت جديد في مشترياتي"),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = g.accent,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiFieldInput(
                            value = newPin,
                            onValueChange = { newPin = it },
                            placeholder = tr("رقم الكرت (9 أرقام)"),
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiFieldInput(
                            value = newLabel,
                            onValueChange = { newLabel = it },
                            placeholder = tr("وصف (اختياري)"),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    AlaisaiPillButton(
                        text = tr("＋ حفظ الكرت"),
                        enabled = newPin.isNotBlank(),
                        onClick = {
                            onAddCard(newPin, newLabel)
                            newPin = ""
                            newLabel = ""
                        },
                        containerColor = g.panel2,
                        contentColor = g.accent,
                        borderColor = g.accent.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (cards.isEmpty()) {
                        Text(
                            text = tr("لا كروت بعد. تصلك أو تُحفظ هنا الكروت التي تشتريها من المالك أو وكلائه."),
                            style = MaterialTheme.typography.bodySmall,
                            color = g.muted,
                        )
                    } else {
                        cards.forEach { card ->
                            val isOk = card.st == "ok"
                            AlaisaiPanel(
                                backgroundColor = g.panel,
                                borderColor = if (isOk) g.accent.copy(alpha = 0.45f) else g.border,
                                contentPadding = 10.dp,
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (card.amount > 0.0) "${card.label} · ${card.amount}$" else card.label,
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                            color = g.text,
                                        )
                                        Text(
                                            text = AlaisaiErrorFormatter.isolateLtr(card.pin),
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (isOk) g.accent else g.muted,
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (isOk) g.success.copy(alpha = 0.14f) else g.warn.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, if (isOk) g.success else g.warn),
                                    ) {
                                        Text(
                                            text = when (card.st) {
                                                "ok" -> tr("صالح")
                                                "used" -> tr("مستخدم")
                                                else -> tr("غير صالح")
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isOk) g.success else g.warn,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (isOk) {
                                        AlaisaiPillButton(
                                            text = tr("⚡ شحن محفظتي"),
                                            enabled = !busy,
                                            onClick = { onRedeemCard(card.pin) },
                                            containerColor = g.accent,
                                            contentColor = g.accentInk,
                                            borderColor = g.accent,
                                        )
                                        AlaisaiPillButton(
                                            text = tr("📋 نسخ"),
                                            onClick = { onCopyText(card.pin, "✅ تم نسخ رقم الكرت") },
                                        )
                                        AlaisaiPillButton(
                                            text = tr("📤 مشاركة"),
                                            onClick = { onShareText("${card.label} — ${card.pin}") },
                                        )
                                    }
                                    AlaisaiPillButton(
                                        text = tr("🗑 حذف"),
                                        onClick = { onRemoveCard(card.pin) },
                                        containerColor = g.dangerBtn,
                                        contentColor = g.toolbarInk,
                                        borderColor = g.dangerBtn,
                                    )
                                }
                            }
                        }
                    }
                }
                AlaisaiPillButton(
                    text = tr("إغلاق"),
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * Real Media3/ExoPlayer rewarded video ad viewer matching `src/commerce.js:1304-1350`,
 * strengthened so the countdown timer ONLY advances while a valid video stream is actually
 * playing (never while missing, buffering, paused, or errored), and invokes `POST v1/eco/reward`
 * once genuine watch completion is reached.
 */
@Composable
private fun RewardedAdPlayerDialog(
    ad: EcoRewardedAdDto,
    claiming: Boolean,
    onClaimReward: ((Result<String>) -> Unit) -> Unit,
    onCompleted: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    val context = LocalContext.current
    val totalSec = remember(ad.id, ad.duration) {
        RewardedAdHelper.normalizeDurationSeconds(ad.duration)
    }
    val totalMs = totalSec * 1000L
    val requiresVideo = remember(ad.id, ad.mediaMode) {
        RewardedAdHelper.requiresVideoPlayback(ad)
    }
    val playableUrl = remember(ad.id, ad.mediaMode, ad.videoUrl) {
        RewardedAdHelper.resolvePlayableVideoUrl(ad)
    }
    val hasPlayableUrl = playableUrl != null

    var elapsedMs by remember(ad.id) { mutableLongStateOf(0L) }
    var isPlaying by remember(ad.id) { mutableStateOf(false) }
    var isBuffering by remember(ad.id) { mutableStateOf(hasPlayableUrl) }
    var hasError by remember(ad.id) { mutableStateOf(false) }
    var errorDetail by remember(ad.id) { mutableStateOf("") }
    var completed by remember(ad.id) { mutableStateOf(false) }
    var claimStarted by remember(ad.id) { mutableStateOf(false) }
    var claimSuccessText by remember(ad.id) { mutableStateOf<String?>(null) }
    var claimErrorText by remember(ad.id) { mutableStateOf<String?>(null) }

    val exoPlayer = remember(ad.id, playableUrl) {
        if (playableUrl == null) {
            null
        } else {
            ExoPlayer.Builder(context)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                        .setUsage(C.USAGE_MEDIA)
                        .build(),
                    /* handleAudioFocus = */ true,
                )
                .build()
                .apply {
                    repeatMode = Player.REPEAT_MODE_OFF
                    playWhenReady = true
                    setMediaItem(MediaItem.fromUri(playableUrl))
                    prepare()
                }
        }
    }

    DisposableEffect(exoPlayer) {
        if (exoPlayer == null) {
            onDispose {}
        } else {
            val listener = object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    isBuffering = playbackState == Player.STATE_BUFFERING
                    if (playbackState == Player.STATE_READY) {
                        hasError = false
                        errorDetail = ""
                    }
                    // If a real advertiser video finishes naturally after at least 3s of playback,
                    // treat the ad watch as genuinely completed.
                    if (playbackState == Player.STATE_ENDED && !completed && !hasError && elapsedMs >= 3_000L) {
                        elapsedMs = totalMs
                        completed = true
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    hasError = true
                    isPlaying = false
                    isBuffering = false
                    errorDetail = error.localizedMessage ?: "تعذّر تحميل دفق الفيديو"
                }
            }
            exoPlayer.addListener(listener)
            onDispose {
                exoPlayer.removeListener(listener)
                exoPlayer.release()
            }
        }
    }

    LaunchedEffect(ad.id, requiresVideo, hasPlayableUrl, isPlaying, hasError, completed) {
        if (completed) return@LaunchedEffect
        while (!completed) {
            delay(250L)
            val canTick = RewardedAdHelper.canAdvanceRewardTimer(
                requiresVideo = requiresVideo,
                hasPlayableUrl = hasPlayableUrl,
                isPlaying = isPlaying,
                hasError = hasError,
            )
            if (canTick) {
                elapsedMs = (elapsedMs + 250L).coerceAtMost(totalMs)
                if (elapsedMs >= totalMs) {
                    completed = true
                }
            }
        }
    }

    LaunchedEffect(completed, claimStarted) {
        if (completed && !claimStarted) {
            claimStarted = true
            onCompleted()
            onClaimReward { res ->
                res.onSuccess { msg ->
                    claimSuccessText = msg
                    claimErrorText = null
                }.onFailure { err ->
                    claimErrorText = err.message ?: "تعذّر استلام مكافأة الإعلان"
                }
            }
        }
    }

    val progress = (elapsedMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
    val remainingSec = ceil(((totalMs - elapsedMs).coerceAtLeast(0L)) / 1000.0).toInt()
    val statusText = RewardedAdHelper.formatTimerStatus(
        completed = completed,
        remainingSec = remainingSec,
        requiresVideo = requiresVideo,
        hasPlayableUrl = hasPlayableUrl,
        isBuffering = isBuffering,
        isPlaying = isPlaying,
        hasError = hasError,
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
                .padding(14.dp),
            contentAlignment = Alignment.Center,
        ) {
            AlaisaiDialogFrame(modifier = Modifier.clickable(enabled = false) {}) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = tr("🎬 مشاهدة الإعلان"),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = g.text,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = RewardedAdHelper.rewardSummaryLabel(ad),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = g.success,
                        )
                    }
                    Text(
                        text = ad.title,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    if (ad.sponsor.isNotBlank()) {
                        Text(
                            text = ad.sponsor,
                            style = MaterialTheme.typography.bodySmall,
                            color = g.muted,
                        )
                    }

                    // Real Video Player surface (Media3 ExoPlayer) OR honest error/banner card
                    if (requiresVideo) {
                        if (exoPlayer != null && hasPlayableUrl) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.Black),
                                contentAlignment = Alignment.Center,
                            ) {
                                AndroidView(
                                    factory = { ctx ->
                                        PlayerView(ctx).apply {
                                            player = exoPlayer
                                            useController = true
                                        }
                                    },
                                    update = { view ->
                                        if (view.player !== exoPlayer) view.player = exoPlayer
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                )
                                if (isBuffering && !hasError) {
                                    CircularProgressIndicator(
                                        color = g.accent,
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(36.dp),
                                    )
                                }
                                if (hasError) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color.Black.copy(alpha = 0.82f))
                                            .padding(14.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        Text(
                                            text = tr("تعذّر تشغيل الفيديو"),
                                            color = g.danger,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        )
                                        if (errorDetail.isNotBlank()) {
                                            Text(
                                                text = errorDetail.take(120),
                                                color = Color.White.copy(alpha = 0.8f),
                                                style = MaterialTheme.typography.labelSmall,
                                            )
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        AlaisaiPillButton(
                                            text = tr("↻ إعادة المحاولة"),
                                            onClick = {
                                                hasError = false
                                                isBuffering = true
                                                errorDetail = ""
                                                exoPlayer.prepare()
                                                exoPlayer.playWhenReady = true
                                                exoPlayer.play()
                                            },
                                            containerColor = g.accent,
                                            contentColor = g.accentInk,
                                            borderColor = g.accent,
                                        )
                                    }
                                }
                            }
                        } else {
                            AlaisaiPanel(
                                backgroundColor = g.danger.copy(alpha = 0.12f),
                                borderColor = g.danger.copy(alpha = 0.6f),
                                contentPadding = 14.dp,
                            ) {
                                Text(
                                    text = tr("⚠️ لا يمكن تشغيل هذا الإعلان لعدم توفر رابط فيديو HTTPS صالح."),
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    color = g.danger,
                                )
                                if (ad.videoName.isNotBlank()) {
                                    Text(
                                        text = AlaisaiErrorFormatter.isolateLtr(ad.videoName),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = g.muted,
                                    )
                                }
                            }
                        }
                    } else {
                        // Banner card mode (explicitly no video)
                        AlaisaiPanel(
                            backgroundColor = g.accent.copy(alpha = 0.1f),
                            borderColor = g.accent.copy(alpha = 0.45f),
                            contentPadding = 22.dp,
                        ) {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text("📺", fontSize = 44.sp)
                                    Text(
                                        text = ad.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = g.text,
                                    )
                                    if (ad.sponsor.isNotBlank()) {
                                        Text(ad.sponsor, style = MaterialTheme.typography.bodySmall, color = g.muted)
                                    }
                                }
                            }
                        }
                    }

                    LinearProgressIndicator(
                        progress = { progress },
                        color = if (hasError || (requiresVideo && !hasPlayableUrl)) g.danger else if (completed) g.success else g.accent,
                        trackColor = g.border.copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp)),
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = when {
                            completed -> g.success
                            hasError || (requiresVideo && !hasPlayableUrl) -> g.danger
                            isBuffering || (requiresVideo && !isPlaying) -> g.warn
                            else -> g.accent
                        },
                    )
                    if (claiming) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp), color = g.accent)
                            Text(tr("جارٍ تسجيل المكافأة من الخادم..."), style = MaterialTheme.typography.bodySmall, color = g.muted)
                        }
                    }
                    claimSuccessText?.let { okMsg ->
                        AlaisaiPanel(
                            backgroundColor = g.success.copy(alpha = 0.14f),
                            borderColor = g.success.copy(alpha = 0.55f),
                            contentPadding = 10.dp,
                        ) {
                            Text(okMsg, color = g.success, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                    claimErrorText?.let { errMsg ->
                        AlaisaiPanel(
                            backgroundColor = g.warn.copy(alpha = 0.14f),
                            borderColor = g.warn.copy(alpha = 0.55f),
                            contentPadding = 10.dp,
                        ) {
                            Text(errMsg, color = g.warn, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                    AlaisaiPillButton(
                        text = if (completed) tr("تم") else tr("إغلاق"),
                        onClick = onDismiss,
                        containerColor = if (completed) g.accent else g.glass,
                        contentColor = if (completed) g.accentInk else g.text,
                        borderColor = if (completed) g.accent else g.border,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun <T> WalletDropdownField(
    label: String,
    options: List<T>,
    selected: T,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val g = LocalAlaisaiGlass.current
    var expanded by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = g.muted)
        Box(modifier = Modifier.fillMaxWidth()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = g.panel,
                border = BorderStroke(1.dp, if (expanded) g.accent else g.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = true },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = optionLabel(selected),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = g.text,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = g.muted,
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
                options.forEach { option ->
                    val isCurrent = option == selected
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = optionLabel(option),
                                color = if (isCurrent) g.accent else g.text,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                            )
                        },
                        onClick = {
                            onSelect(option)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}
