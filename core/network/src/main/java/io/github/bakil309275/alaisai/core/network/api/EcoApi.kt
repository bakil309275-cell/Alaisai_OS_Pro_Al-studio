package io.github.bakil309275.alaisai.core.network.api

import io.github.bakil309275.alaisai.core.network.model.EcoAdjustRequest
import io.github.bakil309275.alaisai.core.network.model.EcoAdsResponse
import io.github.bakil309275.alaisai.core.network.model.EcoAgentApplyRequest
import io.github.bakil309275.alaisai.core.network.model.EcoAgentApplyResponse
import io.github.bakil309275.alaisai.core.network.model.EcoAgentMineResponse
import io.github.bakil309275.alaisai.core.network.model.EcoAgentsResponse
import io.github.bakil309275.alaisai.core.network.model.EcoAuditResponse
import io.github.bakil309275.alaisai.core.network.model.EcoBackupsResponse
import io.github.bakil309275.alaisai.core.network.model.EcoCardsCheckRequest
import io.github.bakil309275.alaisai.core.network.model.EcoCardsCheckResponse
import io.github.bakil309275.alaisai.core.network.model.EcoCardsGenerateRequest
import io.github.bakil309275.alaisai.core.network.model.EcoCardsGenerateResponse
import io.github.bakil309275.alaisai.core.network.model.EcoConfigDto
import io.github.bakil309275.alaisai.core.network.model.EcoConfigUpdateRequest
import io.github.bakil309275.alaisai.core.network.model.EcoGiftRequest
import io.github.bakil309275.alaisai.core.network.model.EcoGiftResponse
import io.github.bakil309275.alaisai.core.network.model.EcoLookupResponse
import io.github.bakil309275.alaisai.core.network.model.EcoMeResponse
import io.github.bakil309275.alaisai.core.network.model.EcoOwnerAgentActionRequest
import io.github.bakil309275.alaisai.core.network.model.EcoOwnerAgentUpsertRequest
import io.github.bakil309275.alaisai.core.network.model.EcoOwnerAgentsResponse
import io.github.bakil309275.alaisai.core.network.model.EcoOwnerCardsResponse
import io.github.bakil309275.alaisai.core.network.model.EcoOwnerLedgerResponse
import io.github.bakil309275.alaisai.core.network.model.EcoOwnerPayoutsResponse
import io.github.bakil309275.alaisai.core.network.model.EcoOwnerSearchResponse
import io.github.bakil309275.alaisai.core.network.model.EcoOwnerSummaryResponse
import io.github.bakil309275.alaisai.core.network.model.EcoPayoutActionRequest
import io.github.bakil309275.alaisai.core.network.model.EcoPayoutRequest
import io.github.bakil309275.alaisai.core.network.model.EcoPayoutResponse
import io.github.bakil309275.alaisai.core.network.model.EcoPushStatusResponse
import io.github.bakil309275.alaisai.core.network.model.EcoRedeemRequest
import io.github.bakil309275.alaisai.core.network.model.EcoRedeemResponse
import io.github.bakil309275.alaisai.core.network.model.EcoRewardRequest
import io.github.bakil309275.alaisai.core.network.model.EcoRewardResponse
import io.github.bakil309275.alaisai.core.network.model.EcoSimpleOkResponse
import io.github.bakil309275.alaisai.core.network.model.EcoSpendRequest
import io.github.bakil309275.alaisai.core.network.model.EcoSpendResponse
import io.github.bakil309275.alaisai.core.network.model.EcoTestDevActionResponse
import io.github.bakil309275.alaisai.core.network.model.EcoTestDevBulkRequest
import io.github.bakil309275.alaisai.core.network.model.EcoTestDevMarkRequest
import io.github.bakil309275.alaisai.core.network.model.EcoTestDevStatusResponse
import io.github.bakil309275.alaisai.core.network.model.EcoTransferRequest
import io.github.bakil309275.alaisai.core.network.model.EcoTransferResponse
import okhttp3.ResponseBody
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Retrofit contract bound strictly to verified routes in `eco.js` (v2.30.0).
 * Zero invented endpoints.
 */
interface EcoApi {

    // ---------- Public ----------
    @GET("v1/eco/config")
    suspend fun getConfig(): EcoConfigDto

    @GET("v1/eco/agents")
    suspend fun getAgents(): EcoAgentsResponse

    @GET("v1/eco/ads")
    suspend fun getAds(): EcoAdsResponse

    // ---------- User ----------
    @GET("v1/eco/me")
    suspend fun getMe(): EcoMeResponse

    @POST("v1/eco/redeem")
    suspend fun redeemCard(@Body body: EcoRedeemRequest): EcoRedeemResponse

    @POST("v1/eco/cards/check")
    suspend fun checkCards(@Body body: EcoCardsCheckRequest): EcoCardsCheckResponse

    @GET("v1/eco/lookup")
    suspend fun lookupWallet(@Query("id") walletId: Int): EcoLookupResponse

    @POST("v1/eco/transfer")
    suspend fun transfer(@Body body: EcoTransferRequest): EcoTransferResponse

    @POST("v1/eco/gift")
    suspend fun sendGift(@Body body: EcoGiftRequest): EcoGiftResponse

    @POST("v1/eco/spend")
    suspend fun spend(@Body body: EcoSpendRequest): EcoSpendResponse

    @POST("v1/eco/reward")
    suspend fun claimReward(@Body body: EcoRewardRequest): EcoRewardResponse

    @POST("v1/eco/payout")
    suspend fun requestPayout(@Body body: EcoPayoutRequest): EcoPayoutResponse

    @GET("v1/eco/agent/mine")
    suspend fun getMyAgentStatus(): EcoAgentMineResponse

    @POST("v1/eco/agent/apply")
    suspend fun applyAsAgent(@Body body: EcoAgentApplyRequest): EcoAgentApplyResponse

    // ---------- Owner ----------
    @GET("v1/eco/owner/summary")
    suspend fun getOwnerSummary(@Header("Authorization") ownerBearer: String): EcoOwnerSummaryResponse

    @GET("v1/eco/owner/audit")
    suspend fun getOwnerAudit(
        @Header("Authorization") ownerBearer: String,
        @Query("kind") kind: String? = null,
        @Query("limit") limit: Int = 60,
    ): EcoAuditResponse

    @GET("v1/eco/owner/push-status")
    suspend fun getOwnerPushStatus(@Header("Authorization") ownerBearer: String): EcoPushStatusResponse

    @GET("v1/eco/owner/backups")
    suspend fun getOwnerBackups(@Header("Authorization") ownerBearer: String): EcoBackupsResponse

    @GET("v1/eco/owner/cards")
    suspend fun getOwnerCards(@Header("Authorization") ownerBearer: String): EcoOwnerCardsResponse

    @POST("v1/eco/owner/cards")
    suspend fun generateCards(
        @Header("Authorization") ownerBearer: String,
        @Body body: EcoCardsGenerateRequest,
    ): EcoCardsGenerateResponse

    @POST("v1/eco/owner/cards/{ref}/revoke")
    suspend fun revokeCard(
        @Header("Authorization") ownerBearer: String,
        @Path("ref") ref: String,
        @Body body: Map<String, String> = emptyMap(),
    ): EcoSimpleOkResponse

    @GET("v1/eco/owner/payouts")
    suspend fun getOwnerPayouts(
        @Header("Authorization") ownerBearer: String,
        @Query("st") status: String = "pending",
    ): EcoOwnerPayoutsResponse

    @POST("v1/eco/owner/payouts/{id}")
    suspend fun actOnPayout(
        @Header("Authorization") ownerBearer: String,
        @Path("id") id: Int,
        @Body body: EcoPayoutActionRequest,
    ): EcoSimpleOkResponse

    @POST("v1/eco/owner/adjust")
    suspend fun adjustWallet(
        @Header("Authorization") ownerBearer: String,
        @Body body: EcoAdjustRequest,
    ): EcoSimpleOkResponse

    @GET("v1/eco/owner/export")
    suspend fun exportOwnerLedger(@Header("Authorization") ownerBearer: String): ResponseBody

    @POST("v1/eco/owner/config")
    suspend fun updateOwnerConfig(
        @Header("Authorization") ownerBearer: String,
        @Body body: EcoConfigUpdateRequest,
    ): EcoConfigDto

    @GET("v1/eco/owner/agents")
    suspend fun getOwnerAgents(@Header("Authorization") ownerBearer: String): EcoOwnerAgentsResponse

    @POST("v1/eco/owner/agents")
    suspend fun upsertOwnerAgent(
        @Header("Authorization") ownerBearer: String,
        @Body body: EcoOwnerAgentUpsertRequest,
    ): EcoSimpleOkResponse

    @POST("v1/eco/owner/agents/{id}")
    suspend fun actOnOwnerAgent(
        @Header("Authorization") ownerBearer: String,
        @Path("id") id: Int,
        @Body body: EcoOwnerAgentActionRequest,
    ): EcoSimpleOkResponse

    @GET("v1/eco/owner/ledger")
    suspend fun getOwnerLedger(
        @Header("Authorization") ownerBearer: String,
        @Query("uid") uid: Int? = null,
    ): EcoOwnerLedgerResponse

    @GET("v1/eco/owner/search")
    suspend fun searchOwnerEco(
        @Header("Authorization") ownerBearer: String,
        @Query("q") query: String,
    ): EcoOwnerSearchResponse

    @GET("v1/eco/owner/testdev")
    suspend fun getOwnerTestDev(
        @Header("Authorization") ownerBearer: String,
    ): EcoTestDevStatusResponse

    @POST("v1/eco/owner/testdev")
    suspend fun postOwnerTestDevBulk(
        @Header("Authorization") ownerBearer: String,
        @Body body: EcoTestDevBulkRequest,
    ): EcoTestDevActionResponse

    @POST("v1/eco/owner/testdev")
    suspend fun postOwnerTestDevMark(
        @Header("Authorization") ownerBearer: String,
        @Body body: EcoTestDevMarkRequest,
    ): EcoTestDevActionResponse
}
