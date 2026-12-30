package io.github.bakil309275.alaisai.core.network.model

import kotlinx.serialization.Serializable

@Serializable
data class EcoGiftDto(
    val id: String,
    val icon: String = "",
    val name: String = "",
    val price: Double = 0.0,
)

@Serializable
data class EcoPackageDto(
    val id: String,
    val name: String = "",
    val price: Double = 0.0,
    val size: String = "",
    val duration: String = "",
)

@Serializable
data class EcoPaymentMethodDto(
    val id: String,
    val icon: String = "",
    val name: String = "",
    val type: String = "",
    val account: String = "",
)

@Serializable
data class EcoPlanDto(
    val id: String,
    val name: String = "",
    val price: Double = 0.0,
    val badge: String = "",
    val tone: String = "",
    val features: List<String> = emptyList(),
)

@Serializable
data class EcoChannelDto(
    val id: String,
    val icon: String = "",
    val name: String = "",
    val price: Double = 0.0,
    val unit: String = "",
    val desc: String = "",
    val owner: Int = 0,
)

@Serializable
data class EcoAddonItemDto(
    val id: String,
    val name: String = "",
    val price: Double = 0.0,
    val desc: String = "",
    val dev: Int = 0,
)

@Serializable
data class EcoAdPackageDto(
    val id: String,
    val name: String = "",
    val price: Double = 0.0,
    val desc: String = "",
)

@Serializable
data class EcoBulkOfferDto(
    val id: String,
    val min: Int = 0,
    val free: Int = 0,
)

@Serializable
data class EcoRewardedAdDto(
    val id: String,
    val title: String = "",
    val sponsor: String = "",
    val mediaMode: String = "banner",
    val videoUrl: String = "",
    val videoName: String = "",
    val duration: Int = 5,
    val rewardType: String = "gift",
    val giftId: String = "",
    val amount: Double = 0.0,
    val rewardLabel: String = "",
)

@Serializable
data class EcoGeoTargetDto(
    val id: String,
    val name: String = "",
    val type: String = "منصة عامة",
    val note: String = "",
)

@Serializable
data class EcoConfigDto(
    val commissionPct: Int = 25,
    val addonCommissionPct: Int = 20,
    val minPayout: Double = 5.0,
    val gifts: List<EcoGiftDto> = emptyList(),
    val packages: List<EcoPackageDto> = emptyList(),
    val payments: List<EcoPaymentMethodDto> = emptyList(),
    val plans: List<EcoPlanDto> = emptyList(),
    val channels: List<EcoChannelDto> = emptyList(),
    val addons: List<EcoAddonItemDto> = emptyList(),
    val adPackages: List<EcoAdPackageDto> = emptyList(),
    val geo: List<EcoGeoTargetDto> = emptyList(),
    val agentLevels: List<String> = emptyList(),
    val bulk: List<EcoBulkOfferDto> = emptyList(),
    val rewardedAds: List<EcoRewardedAdDto> = emptyList(),
    val xferMax: Double = 100.0,
    val xferDaily: Double = 200.0,
)

@Serializable
data class EcoAgentPublicDto(
    val id: Int,
    val name: String = "",
    val phone: String = "",
    val note: String = "",
    val lv: List<String> = emptyList(),
    val w: Int = 0,
    val vf: Int = 0,
) {
    val isVerified: Boolean get() = vf == 1
}

@Serializable
data class EcoAgentsResponse(
    val levels: List<String> = emptyList(),
    val items: List<EcoAgentPublicDto> = emptyList(),
)

@Serializable
data class EcoAgentMineDto(
    val id: Int,
    val name: String = "",
    val phone: String = "",
    val lv: List<String> = emptyList(),
    val note: String = "",
    val st: String = "pending",
)

@Serializable
data class EcoAgentMineResponse(
    val agent: EcoAgentMineDto? = null,
)

@Serializable
data class EcoAgentApplyRequest(
    val name: String,
    val phone: String,
    val lv: List<String> = emptyList(),
    val note: String = "",
)

@Serializable
data class EcoAgentApplyResponse(
    val ok: Boolean = false,
    val st: String = "pending",
)

@Serializable
data class EcoAdDto(
    val id: Int,
    val business: String = "",
    val text: String = "",
    val region: String = "",
    val views: Int = 0,
)

@Serializable
data class EcoAdsResponse(
    val items: List<EcoAdDto> = emptyList(),
)

@Serializable
data class EcoLedgerItemDto(
    val id: Int = 0,
    val ts: Long = 0L,
    val uid: Int? = null,
    val kind: String = "",
    val bal: Double = 0.0,
    val earn: Double = 0.0,
    val ref: String? = null,
    val meta: String = "",
    val name: String? = null,
)

@Serializable
data class EcoPayoutItemDto(
    val id: Int,
    val uid: Int? = null,
    val amt: Double = 0.0,
    val method: String = "",
    val acct: String = "",
    val st: String = "pending",
    val note: String = "",
    val ts: Long = 0L,
    val ts2: Long = 0L,
    val name: String? = null,
)

@Serializable
data class EcoInventoryItemDto(
    val gid: String,
    val n: Int = 0,
)

@Serializable
data class EcoOwnedItemDto(
    val kind: String,
    val id: String,
)

@Serializable
data class EcoMeResponse(
    val uid: Int = 0,
    val bal: Double = 0.0,
    val earn: Double = 0.0,
    val ledger: List<EcoLedgerItemDto> = emptyList(),
    val payouts: List<EcoPayoutItemDto> = emptyList(),
    val inventory: List<EcoInventoryItemDto> = emptyList(),
    val owned: List<EcoOwnedItemDto> = emptyList(),
)

@Serializable
data class EcoRedeemRequest(
    val pin: String,
)

@Serializable
data class EcoRedeemResponse(
    val ok: Boolean = false,
    val amount: Double = 0.0,
    val label: String = "",
    val bal: Double = 0.0,
)

@Serializable
data class EcoCardsCheckRequest(
    val pins: List<String>,
)

@Serializable
data class EcoCardCheckItemDto(
    val pin: String,
    val st: String,
)

@Serializable
data class EcoCardsCheckResponse(
    val cards: List<EcoCardCheckItemDto> = emptyList(),
)

@Serializable
data class EcoLookupResponse(
    val id: Int,
    val name: String = "",
)

@Serializable
data class EcoTransferRequest(
    val to: Int,
    val amount: Double,
)

@Serializable
data class EcoTransferResponse(
    val ok: Boolean = false,
    val to: String = "",
    val amount: Double = 0.0,
    val bal: Double = 0.0,
)

@Serializable
data class EcoGiftRequest(
    val to: Int,
    val gift: String,
    val free: Boolean = false,
)

@Serializable
data class EcoGiftResponse(
    val ok: Boolean = false,
    val gift: EcoGiftDto? = null,
    val platCut: Double? = null,
    val creatorCut: Double? = null,
    val bal: Double? = null,
)

@Serializable
data class EcoSpendRequest(
    val kind: String,
    val id: String,
    val note: String? = null,
    val business: String? = null,
    val text: String? = null,
    val region: String? = null,
)

@Serializable
data class EcoSpendResponse(
    val ok: Boolean = false,
    val bal: Double = 0.0,
)

@Serializable
data class EcoRewardRequest(
    val ad: String,
)

@Serializable
data class EcoRewardResponse(
    val ok: Boolean = false,
    val reward: String = "none",
    val gift: String? = null,
    val amount: Double? = null,
    val bal: Double? = null,
)

@Serializable
data class EcoPayoutRequest(
    val amt: Double,
    val method: String,
    val acct: String,
)

@Serializable
data class EcoPayoutResponse(
    val ok: Boolean = false,
    val earn: Double = 0.0,
)

@Serializable
data class EcoOwnerCardsSummaryDto(
    val total: Int = 0,
    val used: Int = 0,
    val unusedValue: Double = 0.0,
)

@Serializable
data class EcoOwnerPayoutsSummaryDto(
    val pending: Int = 0,
    val pendingAmt: Double = 0.0,
    val paidAmt: Double = 0.0,
)

@Serializable
data class EcoOwnerSummaryResponse(
    val usersBal: Double = 0.0,
    val creatorsEarn: Double = 0.0,
    val platformProfit: Double = 0.0,
    val devPool: Double = 0.0,
    val cards: EcoOwnerCardsSummaryDto = EcoOwnerCardsSummaryDto(),
    val payouts: EcoOwnerPayoutsSummaryDto = EcoOwnerPayoutsSummaryDto(),
)

@Serializable
data class EcoAuditItemDto(
    val id: Int,
    val ts: Long = 0L,
    val kind: String = "",
    val who: String = "",
    val detail: String = "",
)

@Serializable
data class EcoAuditResponse(
    val items: List<EcoAuditItemDto> = emptyList(),
    val alerts: Int = 0,
)

@Serializable
data class EcoBackupMetaDto(
    val id: Int,
    val ts: Long = 0L,
    val kind: String = "",
    val size: Long = 0L,
)

@Serializable
data class EcoBackupsResponse(
    val items: List<EcoBackupMetaDto> = emptyList(),
)

@Serializable
data class PushTokenRequest(
    val token: String,
    val did: String = "",
)

@Serializable
data class EcoPushStatusResponse(
    val configured: Boolean = false,
    val owner: Int = 0,
    val users: Int = 0,
)

@Serializable
data class EcoOwnerCardItemDto(
    val ref: String = "",
    val hint: String = "",
    val pkgname: String = "",
    val price: Double = 0.0,
    val used_by: Int? = null,
    val revoked: Int = 0,
) {
    val isUsed: Boolean get() = used_by != null && used_by > 0
    val isRevoked: Boolean get() = revoked != 0
}

@Serializable
data class EcoOwnerCardsResponse(
    val items: List<EcoOwnerCardItemDto> = emptyList(),
)

@Serializable
data class EcoGeneratedCardDto(
    val pkgName: String = "",
    val price: Double = 0.0,
    val pin: String = "",
    val ref: String = "",
)

@Serializable
data class EcoCardsGenerateRequest(
    val pkg: String,
    val qty: Int,
)

@Serializable
data class EcoCardsGenerateResponse(
    val ok: Boolean = false,
    val batch: String = "",
    val cards: List<EcoGeneratedCardDto> = emptyList(),
)

@Serializable
data class EcoOwnerPayoutsResponse(
    val items: List<EcoPayoutItemDto> = emptyList(),
)

@Serializable
data class EcoPayoutActionRequest(
    val action: String,
    val note: String? = null,
)

@Serializable
data class EcoAdjustRequest(
    val uid: Int,
    val amt: Double,
    val to: String,
    val note: String,
)

@Serializable
data class EcoSimpleOkResponse(
    val ok: Boolean = false,
)

@Serializable
data class EcoConfigUpdateRequest(
    val commissionPct: Int,
    val addonCommissionPct: Int,
    val minPayout: Int,
    val xferMax: Int,
    val xferDaily: Int,
    val rewardedAds: List<EcoRewardedAdDto>? = null,
    val geo: List<EcoGeoTargetDto>? = null,
)

@Serializable
data class EcoOwnerAgentDto(
    val id: Int,
    val uid: Int = 0,
    val name: String = "",
    val phone: String = "",
    /** Stored and returned from D1 SQLite as a JSON-encoded array string (e.g. `"[0,1]"`). */
    val lv: String = "[]",
    val note: String = "",
    val st: String = "pending",
    val ts: Long = 0L,
    val vf: Int = 0,
) {
    val isVerified: Boolean get() = vf == 1
    val parsedLevelIndices: List<Int>
        get() = Regex("\\d+").findAll(lv).mapNotNull { it.value.toIntOrNull() }.distinct().toList()
}

@Serializable
data class EcoOwnerAgentsResponse(
    val items: List<EcoOwnerAgentDto> = emptyList(),
)

@Serializable
data class EcoOwnerAgentUpsertRequest(
    val id: Int? = null,
    val uid: Int = 0,
    val name: String,
    val phone: String,
    val lv: List<Int> = emptyList(),
    val note: String = "",
    val st: String = "active",
)

@Serializable
data class EcoOwnerAgentActionRequest(
    val st: String? = null,
    val vf: Boolean? = null,
    val del: Boolean? = null,
)

@Serializable
data class EcoOwnerLedgerResponse(
    val items: List<EcoLedgerItemDto> = emptyList(),
)

@Serializable
data class EcoSearchUserDto(
    val id: Int,
    val name: String = "",
    val ident: String = "",
    val bal: Double = 0.0,
    val earn: Double = 0.0,
)

@Serializable
data class EcoSearchCardDto(
    val ref: String = "",
    val batch: String = "",
    val pkgname: String = "",
    val price: Double = 0.0,
    val hint: String = "",
    val used_by: Int? = null,
    val used_at: Long? = null,
    val revoked: Int = 0,
) {
    val isUsed: Boolean get() = used_by != null && used_by > 0
    val isRevoked: Boolean get() = revoked != 0
}

@Serializable
data class EcoSearchPayoutDto(
    val id: Int,
    val uid: Int = 0,
    val amt: Double = 0.0,
    val method: String = "",
    val acct: String = "",
    val st: String = "pending",
    val ts: Long = 0L,
    val name: String? = null,
)

@Serializable
data class EcoOwnerSearchResponse(
    val users: List<EcoSearchUserDto> = emptyList(),
    val cards: List<EcoSearchCardDto> = emptyList(),
    val payouts: List<EcoSearchPayoutDto> = emptyList(),
    val ledger: List<EcoLedgerItemDto> = emptyList(),
)

// ----- Test Devices (eco.js v2.33.0 lines 216–226) -----

@Serializable
data class EcoTestDevStatusResponse(
    val count: Int = 0,
    val auto: Int = 0,
)

@Serializable
data class EcoTestDevBulkRequest(
    val bulk: String,
)

@Serializable
data class EcoTestDevMarkRequest(
    val did: String,
    val test: Boolean,
)

@Serializable
data class EcoTestDevActionResponse(
    val ok: Boolean = false,
    val added: Int = 0,
    val removed: Int = 0,
    val test: Boolean = false,
    val error: String? = null,
)

/**
 * Pure JVM validation & clamping rules mirroring `ecoSanitize` and agent/search guards in `eco.js`.
 */
object EcoContractRules {
    val ALLOWED_AGENT_STATUSES: Set<String> = setOf("active", "pending", "off")
    private val HEX_16_RE = Regex("^[0-9a-f]{16}$")

    fun clampCommissionPct(value: Int): Int = value.coerceIn(0, 90)
    fun clampTransferLimit(value: Int): Int = value.coerceIn(1, 100_000)
    fun clampMinPayout(value: Int): Int = value.coerceIn(1, 1_000)

    fun sanitizeConfigUpdate(
        commissionPct: Int,
        addonCommissionPct: Int,
        minPayout: Int,
        xferMax: Int,
        xferDaily: Int,
    ): EcoConfigUpdateRequest = EcoConfigUpdateRequest(
        commissionPct = clampCommissionPct(commissionPct),
        addonCommissionPct = clampCommissionPct(addonCommissionPct),
        minPayout = clampMinPayout(minPayout),
        xferMax = clampTransferLimit(xferMax),
        xferDaily = clampTransferLimit(xferDaily),
    )

    fun normalizeAgentStatus(status: String): String =
        if (status in ALLOWED_AGENT_STATUSES) status else "active"

    fun isValidGuardChallengeId(id: String): Boolean = HEX_16_RE.matches(id.trim())

    fun parseAgentLevels(raw: String, maxLevels: Int = 6): List<Int> {
        val cap = maxLevels.coerceAtLeast(1)
        return Regex("\\d+").findAll(raw)
            .mapNotNull { it.value.toIntOrNull() }
            .filter { it in 0 until cap }
            .distinct()
            .toList()
    }
}


