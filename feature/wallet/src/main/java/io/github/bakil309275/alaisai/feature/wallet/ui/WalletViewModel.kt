package io.github.bakil309275.alaisai.feature.wallet.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.bakil309275.alaisai.core.network.model.AlaisaiErrorFormatter
import io.github.bakil309275.alaisai.core.network.model.EcoAdDto
import io.github.bakil309275.alaisai.core.network.model.EcoAgentMineDto
import io.github.bakil309275.alaisai.core.network.model.EcoAgentPublicDto
import io.github.bakil309275.alaisai.core.network.model.EcoCardCheckItemDto
import io.github.bakil309275.alaisai.core.network.model.EcoConfigDto
import io.github.bakil309275.alaisai.core.network.model.EcoMeResponse
import io.github.bakil309275.alaisai.feature.wallet.data.WalletRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class WalletUiState(
    val loading: Boolean = false,
    val busy: Boolean = false,
    val config: EcoConfigDto = EcoConfigDto(),
    val wallet: EcoMeResponse? = null,
    val ads: List<EcoAdDto> = emptyList(),
    val claimingAdId: Int? = null,
    val agents: List<EcoAgentPublicDto> = emptyList(),
    val agentLevels: List<String> = emptyList(),
    val agentFilterPath: List<String> = emptyList(),
    val agentSearchQuery: String = "",
    val myAgent: EcoAgentMineDto? = null,
    val cardCheckResults: List<EcoCardCheckItemDto> = emptyList(),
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
    private val repository: WalletRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(WalletUiState())
    val uiState: StateFlow<WalletUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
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
                    refresh()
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
                    refresh()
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
                    refresh()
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
                    refresh()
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
                    refresh()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(busy = false, error = AlaisaiErrorFormatter.formatThrowable(err, "تعذّر إرسال طلب الوكالة"))
                    }
                }
        }
    }

    fun pickAgentLevel(value: String) {
        _uiState.update { it.copy(agentFilterPath = it.agentFilterPath + value) }
    }

    fun truncateAgentPath(toIndex: Int) {
        _uiState.update {
            it.copy(agentFilterPath = it.agentFilterPath.take(toIndex.coerceAtLeast(0)))
        }
    }

    fun setAgentSearchQuery(query: String) {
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
                    refresh()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(claimingAdId = null, error = AlaisaiErrorFormatter.formatThrowable(err, "تعذّر استلام مكافأة الإعلان"))
                    }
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
                    refresh()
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

    fun clearBanner() {
        _uiState.update { it.copy(message = null, error = null) }
    }
}
