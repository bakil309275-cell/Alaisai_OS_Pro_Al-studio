package io.github.bakil309275.alaisai.feature.wallet.ui

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.bakil309275.alaisai.core.network.model.AlaisaiErrorFormatter
import io.github.bakil309275.alaisai.core.network.model.ChannelSettingsHelper
import io.github.bakil309275.alaisai.core.network.model.EcoAdDto
import io.github.bakil309275.alaisai.core.network.model.EcoAgentMineDto
import io.github.bakil309275.alaisai.core.network.model.EcoAgentPublicDto
import io.github.bakil309275.alaisai.core.network.model.EcoCardCheckItemDto
import io.github.bakil309275.alaisai.core.network.model.EcoConfigDto
import io.github.bakil309275.alaisai.core.network.model.EcoMeResponse
import io.github.bakil309275.alaisai.core.network.model.RewardedAdHelper
import io.github.bakil309275.alaisai.core.network.model.WalletVaultCardDto
import io.github.bakil309275.alaisai.core.security.SecureSessionStore
import io.github.bakil309275.alaisai.feature.wallet.data.WalletRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class WalletUiState(
    val loading: Boolean = false,
    val busy: Boolean = false,
    val config: EcoConfigDto = EcoConfigDto(),
    val wallet: EcoMeResponse? = null,
    val ads: List<EcoAdDto> = emptyList(),
    val claimingAdId: Int? = null,
    val claimingRewardedAdId: String? = null,
    val agents: List<EcoAgentPublicDto> = emptyList(),
    val agentLevels: List<String> = emptyList(),
    val agentFilterPath: List<String> = emptyList(),
    val agentSearchQuery: String = "",
    val myAgent: EcoAgentMineDto? = null,
    val cardCheckResults: List<EcoCardCheckItemDto> = emptyList(),
    val vaultCards: List<WalletVaultCardDto> = emptyList(),
    val vaultBusy: Boolean = false,
    val autoChargeVault: Boolean = false,
    val lookupName: String? = null,
    val spendingKey: String? = null,
    val error: String? = null,
    val message: String? = null,
) {
    fun isOwned(kind: String, itemId: String): Boolean =
        WalletRepository.isOwned(wallet?.owned.orEmpty(), kind, itemId)
}

@HiltViewModel
class WalletViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: WalletRepository,
    private val sessionStore: SecureSessionStore,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private suspend fun loadEncryptedVault(): Pair<List<WalletVaultCardDto>, Boolean> {
        sessionStore.awaitHydrated()
        return withContext(Dispatchers.IO) {
            // One-time migration from legacy plaintext SharedPreferences to Tink-encrypted SecureSessionStore.
            val legacy = context.getSharedPreferences(LEGACY_VAULT_PREFS, Context.MODE_PRIVATE)
            val legacyCardsRaw = legacy.getString("cards_json", null)
            val hasLegacyAuto = legacy.contains("auto_charge")
            if (!legacyCardsRaw.isNullOrBlank() || hasLegacyAuto) {
                var migratedCardsOk = true
                var migratedAutoOk = true
                val currentSecure = sessionStore.getWalletVaultCardsJson()
                if (currentSecure.isBlank() && !legacyCardsRaw.isNullOrBlank()) {
                    migratedCardsOk = sessionStore.setWalletVaultCardsJsonAndPersist(legacyCardsRaw)
                }
                if (hasLegacyAuto) {
                    migratedAutoOk = sessionStore.setWalletAutoChargeAndPersist(
                        legacy.getBoolean("auto_charge", false),
                    )
                }
                // Only wipe legacy plaintext prefs AFTER encrypted persistence is confirmed.
                if (migratedCardsOk && migratedAutoOk) {
                    legacy.edit().clear().commit()
                    runCatching { context.deleteSharedPreferences(LEGACY_VAULT_PREFS) }
                }
            }
            val cards = ChannelSettingsHelper.decodeVaultCards(sessionStore.getWalletVaultCardsJson())
            val autoCharge = sessionStore.getWalletAutoCharge()
            cards to autoCharge
        }
    }

    private fun saveVault(cards: List<WalletVaultCardDto>, autoCharge: Boolean = _uiState.value.autoChargeVault) {
        val capped = cards.take(ChannelSettingsHelper.MAX_VAULT_CARDS)
        _uiState.update { it.copy(vaultCards = capped, autoChargeVault = autoCharge) }
        viewModelScope.launch {
            val cardsSaved = sessionStore.setWalletVaultCardsJsonAndPersist(
                ChannelSettingsHelper.encodeVaultCards(capped),
            )
            val autoSaved = sessionStore.setWalletAutoChargeAndPersist(autoCharge)
            if (!cardsSaved || !autoSaved) {
                _uiState.update {
                    it.copy(error = "تم تحديث الخزنة في الذاكرة مؤقتاً — تعذّر الحفظ المشفّر على الجهاز حالياً.")
                }
            }
        }
    }

    private val _uiState = MutableStateFlow(
        WalletUiState(
            agentFilterPath = savedStateHandle.get<ArrayList<String>>(KEY_AGENT_FILTER_PATH)?.toList().orEmpty(),
            agentSearchQuery = savedStateHandle.get<String>(KEY_AGENT_SEARCH_QUERY).orEmpty(),
        ),
    )
    val uiState: StateFlow<WalletUiState> = _uiState.asStateFlow()

    companion object {
        private const val LEGACY_VAULT_PREFS = "alaisai_wallet_vault"
        private const val KEY_AGENT_FILTER_PATH = "wallet_agent_filter_path"
        private const val KEY_AGENT_SEARCH_QUERY = "wallet_agent_search_query"
    }

    init {
        viewModelScope.launch {
            val (cards, autoCharge) = loadEncryptedVault()
            _uiState.update { it.copy(vaultCards = cards, autoChargeVault = autoCharge) }
            refresh()
        }
    }

    private var refreshJob: Job? = null
    private var walletRefreshJob: Job? = null
    private var myAgentRefreshJob: Job? = null

    fun refresh() {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            sessionStore.awaitHydrated()
            _uiState.update { it.copy(loading = true, error = null) }
            val cfgDeferred = async { repository.loadConfig() }
            val agentsDeferred = async { repository.loadAgents() }
            val adsDeferred = async { repository.loadAds() }
            val meDeferred = async { repository.loadMyWallet() }
            val myAgentDeferred = async { repository.loadMyAgentStatus() }

            val cfg = cfgDeferred.await().getOrNull()
            val agentsRes = agentsDeferred.await().getOrNull()
            val adsRes = adsDeferred.await().getOrNull()
            val meResult = meDeferred.await()
            val myAgentRes = myAgentDeferred.await().getOrNull()

            _uiState.update { state ->
                state.copy(
                    loading = false,
                    config = cfg ?: state.config,
                    ads = adsRes?.items ?: state.ads,
                    agents = agentsRes?.items.orEmpty(),
                    agentLevels = agentsRes?.levels?.takeIf { it.isNotEmpty() }
                        ?: cfg?.agentLevels
                        ?: state.agentLevels,
                    myAgent = myAgentRes?.agent ?: state.myAgent,
                    wallet = meResult.getOrNull() ?: state.wallet,
                    error = meResult.exceptionOrNull()?.let {
                        "سجّل الدخول لعرض رصيد محفظتك والتحويلات."
                    },
                )
            }
        }
    }

    /** Refreshes only the user's wallet balance/owned items after a balance-changing action (1 request). */
    fun refreshWalletOnly() {
        if (walletRefreshJob?.isActive == true) return
        walletRefreshJob = viewModelScope.launch {
            sessionStore.awaitHydrated()
            repository.loadMyWallet().onSuccess { me ->
                _uiState.update { it.copy(wallet = me) }
            }
        }
    }

    /** Refreshes only the user's agent application status (1 request). */
    fun refreshMyAgentOnly() {
        if (myAgentRefreshJob?.isActive == true) return
        myAgentRefreshJob = viewModelScope.launch {
            sessionStore.awaitHydrated()
            repository.loadMyAgentStatus().onSuccess { res ->
                _uiState.update { it.copy(myAgent = res.agent) }
            }
        }
    }

    fun redeem(pin: String) {
        if (pin.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, message = null, error = null) }
            repository.redeemCard(pin)
                .onSuccess { res ->
                    _uiState.update {
                        it.copy(
                            busy = false,
                            message = "تم شحن ${res.amount}$ (${(res.amount * 100).toInt()} نقطة) — ${res.label}",
                        )
                    }
                    refreshWalletOnly()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(busy = false, error = AlaisaiErrorFormatter.formatThrowable(err, "تعذّر شحن الكرت"))
                    }
                }
        }
    }

    fun lookupRecipient(rawId: String) {
        val id = rawId.trim().toIntOrNull() ?: return
        viewModelScope.launch {
            repository.lookupWallet(id)
                .onSuccess { res ->
                    _uiState.update { it.copy(lookupName = "${res.name} (#${res.id})", error = null) }
                }
                .onFailure {
                    _uiState.update { it.copy(lookupName = null, error = "لا توجد محفظة بهذا الرقم") }
                }
        }
    }

    fun transfer(rawToId: String, rawAmountUsd: String) {
        val toId = rawToId.trim().toIntOrNull()
        val amt = rawAmountUsd.trim().toDoubleOrNull()
        val cfg = _uiState.value.config
        if (toId == null || toId <= 0 || amt == null || amt < 0.1) {
            _uiState.update { it.copy(error = "أدخل رقم محفظة ومبلغاً صالحاً (0.10$ فأكثر)") }
            return
        }
        if (amt > cfg.xferMax) {
            _uiState.update { it.copy(error = "الحد الأقصى للعملية الواحدة ${cfg.xferMax}$") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, message = null, error = null) }
            repository.transferPoints(toId, amt)
                .onSuccess { res ->
                    _uiState.update {
                        it.copy(
                            busy = false,
                            lookupName = null,
                            message = "تم تحويل ${res.amount}$ إلى ${res.to}",
                        )
                    }
                    refreshWalletOnly()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(busy = false, error = AlaisaiErrorFormatter.formatThrowable(err, "تعذّر إتمام التحويل"))
                    }
                }
        }
    }

    fun requestPayout(rawAmount: String, method: String, account: String) {
        val amt = rawAmount.trim().toDoubleOrNull()
        val min = _uiState.value.config.minPayout
        if (amt == null || amt < min || method.isBlank() || account.trim().length < 4) {
            _uiState.update { it.copy(error = "أقل مبلغ للسحب $min$ مع وسيلة وحساب استلام") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, message = null, error = null) }
            repository.requestPayout(amt, method, account)
                .onSuccess {
                    _uiState.update { it.copy(busy = false, message = "تم إرسال طلب السحب للمالك") }
                    refreshWalletOnly()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(busy = false, error = AlaisaiErrorFormatter.formatThrowable(err, "تعذّر إرسال طلب السحب"))
                    }
                }
        }
    }

    fun checkCards(rawPinsText: String) {
        val tokens = rawPinsText.split(Regex("[\\s,;\\n]+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) {
            _uiState.update { it.copy(error = "أدخل رقم كرت مكوّن من 9 أرقام للفحص") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, message = null, error = null) }
            repository.checkCards(tokens)
                .onSuccess { res ->
                    _uiState.update {
                        it.copy(
                            busy = false,
                            cardCheckResults = res.cards,
                            message = "تم فحص ${res.cards.size} كرت",
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(busy = false, error = AlaisaiErrorFormatter.formatThrowable(err, "تعذّر فحص الكروت"))
                    }
                }
        }
    }

    fun sendGift(rawToId: String, giftId: String, useFreeInventory: Boolean = false) {
        val toId = rawToId.trim().toIntOrNull()
        if (toId == null || toId <= 0 || giftId.isBlank()) {
            _uiState.update { it.copy(error = "أدخل رقم محفظة المستلم واختر هدية") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, message = null, error = null) }
            repository.sendGift(toId, giftId, useFreeInventory)
                .onSuccess { res ->
                    val label = res.gift?.let { "${it.icon} ${it.name}" } ?: giftId
                    _uiState.update {
                        it.copy(busy = false, message = "تم إرسال الهدية ($label) إلى #$toId 🎁")
                    }
                    refreshWalletOnly()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(busy = false, error = AlaisaiErrorFormatter.formatThrowable(err, "تعذّر إرسال الهدية"))
                    }
                }
        }
    }

    fun applyAsAgent(name: String, phone: String, levels: List<String>, note: String) {
        if (name.trim().length < 2 || phone.trim().length < 6) {
            _uiState.update { it.copy(error = "أدخل اسم الوكيل ورقم هاتف صحيحاً") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, message = null, error = null) }
            repository.applyAsAgent(name, phone, levels, note)
                .onSuccess {
                    _uiState.update {
                        it.copy(busy = false, message = "تم إرسال طلب الوكالة للمالك وهو قيد المراجعة")
                    }
                    refreshMyAgentOnly()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(busy = false, error = AlaisaiErrorFormatter.formatThrowable(err, "تعذّر إرسال طلب الوكالة"))
                    }
                }
        }
    }

    fun pickAgentLevel(value: String) {
        val next = _uiState.value.agentFilterPath + value
        savedStateHandle[KEY_AGENT_FILTER_PATH] = ArrayList(next)
        _uiState.update { it.copy(agentFilterPath = next) }
    }

    fun truncateAgentPath(toIndex: Int) {
        val next = _uiState.value.agentFilterPath.take(toIndex.coerceAtLeast(0))
        savedStateHandle[KEY_AGENT_FILTER_PATH] = ArrayList(next)
        _uiState.update { it.copy(agentFilterPath = next) }
    }

    fun setAgentSearchQuery(query: String) {
        savedStateHandle[KEY_AGENT_SEARCH_QUERY] = query
        _uiState.update { it.copy(agentSearchQuery = query) }
    }

    fun claimAdReward(adId: Int) {
        if (!WalletRepository.isValidAdId(adId) || _uiState.value.claimingAdId != null) return
        viewModelScope.launch {
            _uiState.update { it.copy(claimingAdId = adId, message = null, error = null) }
            repository.claimAdReward(adId)
                .onSuccess { res ->
                    _uiState.update {
                        it.copy(
                            claimingAdId = null,
                            message = WalletRepository.formatRewardOutcome(res),
                        )
                    }
                    refreshWalletOnly()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(claimingAdId = null, error = AlaisaiErrorFormatter.formatThrowable(err, "تعذّر استلام مكافأة الإعلان"))
                    }
                }
        }
    }

    fun claimRewardedAd(adId: String, onDone: (Result<String>) -> Unit = {}) {
        val clean = adId.trim()
        if (!RewardedAdHelper.isValidAdId(clean) || _uiState.value.claimingRewardedAdId != null) return
        viewModelScope.launch {
            _uiState.update { it.copy(claimingRewardedAdId = clean, message = null, error = null) }
            val result = repository.claimRewardedAd(clean)
            result.onSuccess { res ->
                val msg = WalletRepository.formatRewardOutcome(res)
                _uiState.update { it.copy(claimingRewardedAdId = null, message = msg) }
                refreshWalletOnly()
                onDone(Result.success(msg))
            }.onFailure { err ->
                val msg = AlaisaiErrorFormatter.formatThrowable(err, "تعذّر استلام مكافأة الإعلان")
                _uiState.update { it.copy(claimingRewardedAdId = null, error = msg) }
                onDone(Result.failure(IllegalStateException(msg)))
            }
        }
    }

    fun spendItem(
        kind: String,
        itemId: String,
        itemName: String,
        note: String? = null,
        business: String? = null,
        text: String? = null,
        region: String? = null,
    ) {
        if (_uiState.value.spendingKey != null) return
        val key = "$kind:$itemId"
        val owned = _uiState.value.wallet?.owned.orEmpty()
        viewModelScope.launch {
            _uiState.update { it.copy(spendingKey = key, message = null, error = null) }
            repository.spend(
                kind = kind,
                itemId = itemId,
                owned = owned,
                note = note,
                business = business,
                text = text,
                region = region,
            )
                .onSuccess { res ->
                    val successMsg = if (kind == "ad") {
                        "تم إرسال إعلانك المموّل بنجاح! الرصيد الجديد: ${res.bal}$ ✅"
                    } else {
                        "تم شراء «$itemName» بنجاح! الرصيد الجديد: ${res.bal}$ ✅"
                    }
                    _uiState.update { it.copy(spendingKey = null, message = successMsg) }
                    refreshWalletOnly()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            spendingKey = null,
                            error = AlaisaiErrorFormatter.formatThrowable(err, "تعذّر إتمام عملية الشراء"),
                        )
                    }
                }
        }
    }

    fun addVaultCard(rawPin: String, label: String = "كرت شحن", amount: Double = 0.0) {
        val pin = ChannelSettingsHelper.normalizeCardPin(rawPin)
        if (pin == null) {
            _uiState.update { it.copy(error = "أدخل رقم كرت صالح مكوّن من 9 أرقام") }
            return
        }
        val current = _uiState.value.vaultCards
        if (current.any { it.pin == pin }) {
            _uiState.update { it.copy(message = "هذا الكرت محفوظ مسبقاً في مشترياتك") }
            return
        }
        val entry = WalletVaultCardDto(
            pin = pin,
            label = label.trim().ifBlank { "كرت شحن" },
            amount = amount.coerceAtLeast(0.0),
            ts = System.currentTimeMillis(),
            st = "ok",
        )
        saveVault(listOf(entry) + current)
        _uiState.update { it.copy(message = "تم حفظ الكرت في مشترياتك ✅", error = null) }
    }

    fun removeVaultCard(pin: String) {
        saveVault(_uiState.value.vaultCards.filterNot { it.pin == pin })
    }

    fun setAutoChargeVault(enabled: Boolean) {
        saveVault(_uiState.value.vaultCards, autoCharge = enabled)
        _uiState.update {
            it.copy(
                message = if (enabled) "سيُشحن رصيدك تلقائياً بأي كرت يصلك" else "ستصلك الكروت لتقرر بنفسك",
            )
        }
    }

    fun checkVaultCards() {
        val activePins = _uiState.value.vaultCards
            .filter { it.st == "ok" }
            .map { it.pin }
            .take(30)
        if (activePins.isEmpty()) {
            _uiState.update { it.copy(message = "لا كروت صالحة للتحقق حالياً") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(vaultBusy = true, error = null) }
            repository.checkCards(activePins)
                .onSuccess { res ->
                    val statusMap = res.cards.associate { it.pin to it.st }
                    var changed = 0
                    val updated = _uiState.value.vaultCards.map { card ->
                        val nextSt = statusMap[card.pin]
                        if (nextSt != null && nextSt != "ok" && card.st == "ok") {
                            changed++
                            card.copy(st = nextSt)
                        } else {
                            card
                        }
                    }
                    saveVault(updated)
                    _uiState.update {
                        it.copy(
                            vaultBusy = false,
                            message = if (changed > 0) "تغيّرت حالة $changed كرت" else "كل كروتك الصالحة ما زالت جاهزة للاستخدام ✅",
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(vaultBusy = false, error = AlaisaiErrorFormatter.formatThrowable(err, "تعذّر تحديث حالة الكروت"))
                    }
                }
        }
    }

    fun redeemVaultCard(pin: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(vaultBusy = true, message = null, error = null) }
            repository.redeemCard(pin)
                .onSuccess { res ->
                    val updated = _uiState.value.vaultCards.map {
                        if (it.pin == pin) it.copy(st = "used", amount = if (res.amount > 0.0) res.amount else it.amount) else it
                    }
                    saveVault(updated)
                    _uiState.update {
                        it.copy(
                            vaultBusy = false,
                            message = "✅ أُضيف ${res.amount}$ إلى محفظتك",
                        )
                    }
                    refreshWalletOnly()
                }
                .onFailure { err ->
                    val formatted = AlaisaiErrorFormatter.formatThrowable(err, "تعذّر شحن الكرت")
                    if (formatted.contains("مستخدم")) {
                        saveVault(_uiState.value.vaultCards.map { if (it.pin == pin) it.copy(st = "used") else it })
                    }
                    _uiState.update { it.copy(vaultBusy = false, error = formatted) }
                }
        }
    }

    fun clearBanner() {
        _uiState.update { it.copy(message = null, error = null) }
    }
}
