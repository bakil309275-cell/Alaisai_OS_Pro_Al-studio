package io.github.bakil309275.alaisai.feature.wallet.data

import io.github.bakil309275.alaisai.core.network.api.EcoApi
import io.github.bakil309275.alaisai.core.network.model.EcoAdsResponse
import io.github.bakil309275.alaisai.core.network.model.EcoAgentApplyRequest
import io.github.bakil309275.alaisai.core.network.model.EcoAgentApplyResponse
import io.github.bakil309275.alaisai.core.network.model.EcoAgentMineResponse
import io.github.bakil309275.alaisai.core.network.model.EcoAgentsResponse
import io.github.bakil309275.alaisai.core.network.model.EcoBulkOfferDto
import io.github.bakil309275.alaisai.core.network.model.EcoCardsCheckRequest
import io.github.bakil309275.alaisai.core.network.model.EcoCardsCheckResponse
import io.github.bakil309275.alaisai.core.network.model.EcoConfigDto
import io.github.bakil309275.alaisai.core.network.model.EcoGiftRequest
import io.github.bakil309275.alaisai.core.network.model.EcoGiftResponse
import io.github.bakil309275.alaisai.core.network.model.EcoLookupResponse
import io.github.bakil309275.alaisai.core.network.model.EcoMeResponse
import io.github.bakil309275.alaisai.core.network.model.EcoOwnedItemDto
import io.github.bakil309275.alaisai.core.network.model.EcoPayoutRequest
import io.github.bakil309275.alaisai.core.network.model.EcoPayoutResponse
import io.github.bakil309275.alaisai.core.network.model.EcoRedeemRequest
import io.github.bakil309275.alaisai.core.network.model.EcoRedeemResponse
import io.github.bakil309275.alaisai.core.network.model.EcoRewardRequest
import io.github.bakil309275.alaisai.core.network.model.EcoRewardResponse
import io.github.bakil309275.alaisai.core.network.model.EcoSpendRequest
import io.github.bakil309275.alaisai.core.network.model.EcoSpendResponse
import io.github.bakil309275.alaisai.core.network.model.EcoTransferRequest
import io.github.bakil309275.alaisai.core.network.model.EcoTransferResponse
import io.github.bakil309275.alaisai.core.network.model.RewardedAdHelper
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository wired strictly to verified `eco.js` v2.30.0 endpoints.
 * Conversion rule enforced by server/UI: 1$ = 100 points.
 */
@Singleton
class WalletRepository @Inject constructor(
    private val ecoApi: EcoApi,
) {
    suspend fun loadConfig(): Result<EcoConfigDto> = runCatching { ecoApi.getConfig() }

    suspend fun loadAgents(): Result<EcoAgentsResponse> = runCatching { ecoApi.getAgents() }

    suspend fun loadAds(): Result<EcoAdsResponse> = runCatching { ecoApi.getAds() }

    suspend fun claimAdReward(adId: Int): Result<EcoRewardResponse> = runCatching {
        require(isValidAdId(adId)) { "معرّف الإعلان غير صالح" }
        ecoApi.claimReward(EcoRewardRequest(ad = adId.toString()))
    }

    suspend fun claimRewardedAd(adId: String): Result<EcoRewardResponse> = runCatching {
        val clean = adId.trim()
        require(RewardedAdHelper.isValidAdId(clean)) { "معرّف الإعلان غير صالح" }
        ecoApi.claimReward(EcoRewardRequest(ad = clean))
    }

    suspend fun spend(
        kind: String,
        itemId: String,
        owned: List<EcoOwnedItemDto> = emptyList(),
        note: String? = null,
        business: String? = null,
        text: String? = null,
        region: String? = null,
    ): Result<EcoSpendResponse> = runCatching {
        val validationError = validateSpendRequest(
            kind = kind,
            itemId = itemId,
            owned = owned,
            business = business,
            text = text,
        )
        require(validationError == null) { validationError ?: "طلب شراء غير صالح" }
        ecoApi.spend(
            EcoSpendRequest(
                kind = kind.trim(),
                id = itemId.trim(),
                note = note?.trim()?.takeIf { it.isNotEmpty() },
                business = business?.trim()?.takeIf { it.isNotEmpty() },
                text = text?.trim()?.takeIf { it.isNotEmpty() },
                region = region?.trim()?.takeIf { it.isNotEmpty() },
            ),
        )
    }

    suspend fun loadMyWallet(): Result<EcoMeResponse> = runCatching { ecoApi.getMe() }

    suspend fun redeemCard(rawPin: String): Result<EcoRedeemResponse> = runCatching {
        val normalized = normalizeDigits(rawPin).replace("\\s+".toRegex(), "")
        ecoApi.redeemCard(EcoRedeemRequest(pin = normalized))
    }

    suspend fun lookupWallet(walletId: Int): Result<EcoLookupResponse> = runCatching {
        ecoApi.lookupWallet(walletId)
    }

    suspend fun transferPoints(toWalletId: Int, amountUsd: Double): Result<EcoTransferResponse> =
        runCatching {
            ecoApi.transfer(EcoTransferRequest(to = toWalletId, amount = amountUsd))
        }

    suspend fun requestPayout(
        amountUsd: Double,
        method: String,
        account: String,
    ): Result<EcoPayoutResponse> = runCatching {
        ecoApi.requestPayout(
            EcoPayoutRequest(amt = amountUsd, method = method.trim(), acct = account.trim()),
        )
    }

    suspend fun checkCards(rawPins: List<String>): Result<EcoCardsCheckResponse> = runCatching {
        val normalized = rawPins
            .map { normalizeDigits(it).replace("\\s+".toRegex(), "") }
            .filter { it.matches(Regex("^\\d{9}$")) }
            .distinct()
            .take(30)
        require(normalized.isNotEmpty()) { "أدخل رمز كرت واحد على الأقل مكوّن من 9 أرقام" }
        ecoApi.checkCards(EcoCardsCheckRequest(pins = normalized))
    }

    suspend fun sendGift(
        toWalletId: Int,
        giftId: String,
        useFreeInventory: Boolean = false,
    ): Result<EcoGiftResponse> = runCatching {
        ecoApi.sendGift(EcoGiftRequest(to = toWalletId, gift = giftId, free = useFreeInventory))
    }

    suspend fun loadMyAgentStatus(): Result<EcoAgentMineResponse> = runCatching {
        ecoApi.getMyAgentStatus()
    }

    suspend fun applyAsAgent(
        name: String,
        phone: String,
        levels: List<String>,
        note: String,
    ): Result<EcoAgentApplyResponse> = runCatching {
        ecoApi.applyAsAgent(
            EcoAgentApplyRequest(
                name = name.trim(),
                phone = phone.trim(),
                lv = levels,
                note = note.trim(),
            ),
        )
    }

    private fun normalizeDigits(input: String): String = buildString(input.length) {
        for (ch in input) {
            when (ch) {
                in '\u0660'..'\u0669' -> append((ch - '\u0660'))
                in '\u06F0'..'\u06F9' -> append((ch - '\u06F0'))
                else -> append(ch)
            }
        }
    }

    companion object {
        /**
         * Highest qualifying bulk rule where rule.min <= qty (exact parity with commerce.js bulkFree).
         */
        fun calculateBulkBonus(qty: Int, offers: List<EcoBulkOfferDto>): Int {
            if (qty <= 0 || offers.isEmpty()) return 0
            return offers
                .filter { it.min in 1..qty }
                .maxByOrNull { it.min }
                ?.free ?: 0
        }

        fun isValidAdId(adId: Int): Boolean = adId > 0

        fun formatRewardOutcome(res: EcoRewardResponse): String {
            val amt = res.amount
            return when {
                amt != null && amt > 0.0 -> "تم إضافة مكافأة ${amt}$ إلى رصيدك ✅"
                !res.gift.isNullOrBlank() -> "تم استلام هدية مجانية (${res.gift}) 🎁"
                res.reward == "none" -> "لا توجد مكافأة إضافية لهذا الإعلان حالياً"
                else -> "تم تسجيل مشاهدة الإعلان بنجاح"
            }
        }

        private val VALID_SPEND_KINDS = setOf("plan", "channel", "addon", "ad")

        fun isOwned(owned: List<EcoOwnedItemDto>, kind: String, itemId: String): Boolean =
            owned.any { it.kind == kind && it.id == itemId }

        fun validateSpendRequest(
            kind: String,
            itemId: String,
            owned: List<EcoOwnedItemDto> = emptyList(),
            business: String? = null,
            text: String? = null,
        ): String? {
            val k = kind.trim()
            val id = itemId.trim()
            if (k !in VALID_SPEND_KINDS) return "نوع العنصر غير مدعوم"
            if (id.isEmpty()) return "معرّف العنصر مطلوب"
            if (k != "ad" && isOwned(owned, k, id)) return "هذا العنصر مملوك بالفعل"
            if (k == "ad") {
                if (business.isNullOrBlank()) return "أدخل اسم المتجر أو النشاط"
                if (text.isNullOrBlank()) return "أدخل نص الإعلان"
            }
            return null
        }
    }
}
