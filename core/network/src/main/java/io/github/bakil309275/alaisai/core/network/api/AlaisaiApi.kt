package io.github.bakil309275.alaisai.core.network.api

import io.github.bakil309275.alaisai.core.network.model.AddTrustedDeviceRequest
import io.github.bakil309275.alaisai.core.network.model.AddTrustedDeviceResponse
import io.github.bakil309275.alaisai.core.network.model.AdminClaudeStatusDto
import io.github.bakil309275.alaisai.core.network.model.AdminClaudeToggleRequest
import io.github.bakil309275.alaisai.core.network.model.AdminGuardResponse
import io.github.bakil309275.alaisai.core.network.model.AdminInboxSummaryDto
import io.github.bakil309275.alaisai.core.network.model.AdminPostRequest
import io.github.bakil309275.alaisai.core.network.model.AdminProvidersResponse
import io.github.bakil309275.alaisai.core.network.model.AdminSearchResponse
import io.github.bakil309275.alaisai.core.network.model.AdminStatsDto
import io.github.bakil309275.alaisai.core.network.model.AdminStorageResponse
import io.github.bakil309275.alaisai.core.network.model.AdminStorageToggleRequest
import io.github.bakil309275.alaisai.core.network.model.AdminSubReqResponse
import io.github.bakil309275.alaisai.core.network.model.AdminSubReqUpdateRequest
import io.github.bakil309275.alaisai.core.network.model.AdminToggleRequest
import io.github.bakil309275.alaisai.core.network.model.AdminUsersResponse
import io.github.bakil309275.alaisai.core.network.model.CompleteFileUploadResponse
import io.github.bakil309275.alaisai.core.network.model.AuthProvidersResponse
import io.github.bakil309275.alaisai.core.network.model.AuthResponse
import io.github.bakil309275.alaisai.core.network.model.ChallengeClaimRequest
import io.github.bakil309275.alaisai.core.network.model.ChallengePeekRequest
import io.github.bakil309275.alaisai.core.network.model.ChallengeSendRequest
import io.github.bakil309275.alaisai.core.network.model.ChallengeSendResponse
import io.github.bakil309275.alaisai.core.network.model.ChallengeVerifyRequest
import io.github.bakil309275.alaisai.core.network.model.ClaudeAskRequest
import io.github.bakil309275.alaisai.core.network.model.ClaudeAskResponse
import io.github.bakil309275.alaisai.core.network.model.ClaudeEscalateRequest
import io.github.bakil309275.alaisai.core.network.model.CommentRequest
import io.github.bakil309275.alaisai.core.network.model.CommentsResponse
import io.github.bakil309275.alaisai.core.network.model.CreateGroupRequest
import io.github.bakil309275.alaisai.core.network.model.CreateGroupResponse
import io.github.bakil309275.alaisai.core.network.model.CreatePostRequest
import io.github.bakil309275.alaisai.core.network.model.CreatePostResponse
import io.github.bakil309275.alaisai.core.network.model.DeleteAccountRequest
import io.github.bakil309275.alaisai.core.network.model.DmSendRequest
import io.github.bakil309275.alaisai.core.network.model.DmSendResponse
import io.github.bakil309275.alaisai.core.network.model.DmThreadResponse
import io.github.bakil309275.alaisai.core.network.model.FileMetaDto
import io.github.bakil309275.alaisai.core.network.model.FollowOpRequest
import io.github.bakil309275.alaisai.core.network.model.ForgotCheckRequest
import io.github.bakil309275.alaisai.core.network.model.ForgotCheckResponse
import io.github.bakil309275.alaisai.core.network.model.ForgotInitRequest
import io.github.bakil309275.alaisai.core.network.model.ForgotInitResponse
import io.github.bakil309275.alaisai.core.network.model.ForgotResetRequest
import io.github.bakil309275.alaisai.core.network.model.ForgotResetResponse
import io.github.bakil309275.alaisai.core.network.model.ForgotSendRequest
import io.github.bakil309275.alaisai.core.network.model.ForgotSendResponse
import io.github.bakil309275.alaisai.core.network.model.FriendOpRequest
import io.github.bakil309275.alaisai.core.network.model.FriendsResponse
import io.github.bakil309275.alaisai.core.network.model.GroupDetailResponse
import io.github.bakil309275.alaisai.core.network.model.GroupOpRequest
import io.github.bakil309275.alaisai.core.network.model.GroupsResponse
import io.github.bakil309275.alaisai.core.network.model.GuardActionRequest
import io.github.bakil309275.alaisai.core.network.model.GuardAnswerRequest
import io.github.bakil309275.alaisai.core.network.model.GuardAnswerResponse
import io.github.bakil309275.alaisai.core.network.model.GuardClearRequest
import io.github.bakil309275.alaisai.core.network.model.GuardPendingResponse
import io.github.bakil309275.alaisai.core.network.model.GoogleAuthRequest
import io.github.bakil309275.alaisai.core.network.model.GoogleAuthResponse
import io.github.bakil309275.alaisai.core.network.model.GuardShotResponse
import io.github.bakil309275.alaisai.core.network.model.HealthResponse
import io.github.bakil309275.alaisai.core.network.model.HelloRequest
import io.github.bakil309275.alaisai.core.network.model.HelloResponse
import io.github.bakil309275.alaisai.core.network.model.InboxListResponse
import io.github.bakil309275.alaisai.core.network.model.InboxSendRequest
import io.github.bakil309275.alaisai.core.network.model.LoginRequest
import io.github.bakil309275.alaisai.core.network.model.MeResponse
import io.github.bakil309275.alaisai.core.network.model.MyActivityResponse
import io.github.bakil309275.alaisai.core.network.model.OkResponse
import io.github.bakil309275.alaisai.core.network.model.PostsResponse
import io.github.bakil309275.alaisai.core.network.model.PublicProfileResponse
import io.github.bakil309275.alaisai.core.network.model.PulseRequest
import io.github.bakil309275.alaisai.core.network.model.PulseResponse
import io.github.bakil309275.alaisai.core.network.model.ReactRequest
import io.github.bakil309275.alaisai.core.network.model.ReactResponse
import io.github.bakil309275.alaisai.core.network.model.RegisterRequest
import io.github.bakil309275.alaisai.core.network.model.ReportRequest
import io.github.bakil309275.alaisai.core.network.model.StatsResponse
import io.github.bakil309275.alaisai.core.network.model.SubAckRequest
import io.github.bakil309275.alaisai.core.network.model.SubMineResponse
import io.github.bakil309275.alaisai.core.network.model.SubRequestBody
import io.github.bakil309275.alaisai.core.network.model.SubRequestResponse
import io.github.bakil309275.alaisai.core.network.model.TrustedDevicesResponse
import io.github.bakil309275.alaisai.core.network.model.UpdateProfileRequest
import io.github.bakil309275.alaisai.core.network.model.UpdateProfileResponse
import io.github.bakil309275.alaisai.core.network.model.UsersSearchResponse
import io.github.bakil309275.alaisai.core.network.model.InitFileUploadRequest
import io.github.bakil309275.alaisai.core.network.model.InitFileUploadResponse
import io.github.bakil309275.alaisai.core.network.model.UploadChunkResponse
import io.github.bakil309275.alaisai.core.network.model.VerifyEmailRequest
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Retrofit contract bound strictly to verified routes present in `worker.js` v2.30.0.
 */
interface AlaisaiApi {

    @GET("v1/health")
    suspend fun health(@Query("deep") deep: String? = null): HealthResponse

    @POST("v1/hello")
    suspend fun hello(@Body body: HelloRequest): HelloResponse

    // ----- Auth -----

    @GET("v1/auth/providers")
    suspend fun getAuthProviders(): AuthProvidersResponse

    @POST("v1/auth/register")
    suspend fun register(@Body body: RegisterRequest): AuthResponse

    @POST("v1/auth/login")
    suspend fun login(@Body body: LoginRequest): AuthResponse

    @POST("v1/auth/google")
    suspend fun googleAuth(@Body body: GoogleAuthRequest): GoogleAuthResponse

    @POST("v1/auth/verify-email")
    suspend fun verifyEmail(@Body body: VerifyEmailRequest): OkResponse

    @POST("v1/auth/resend-email")
    suspend fun resendEmail(): OkResponse

    @POST("v1/auth/challenge/send")
    suspend fun sendLoginChallenge(@Body body: ChallengeSendRequest): ChallengeSendResponse

    @POST("v1/auth/verify")
    suspend fun verifyLoginChallenge(@Body body: ChallengeVerifyRequest): AuthResponse

    @POST("v1/auth/verify")
    suspend fun peekLoginChallenge(@Body body: ChallengePeekRequest): AuthResponse

    @POST("v1/auth/verify")
    suspend fun claimLoginChallenge(@Body body: ChallengeClaimRequest): AuthResponse

    @POST("v1/auth/forgot/init")
    suspend fun forgotInit(@Body body: ForgotInitRequest): ForgotInitResponse

    @POST("v1/auth/forgot/send")
    suspend fun forgotSend(@Body body: ForgotSendRequest): ForgotSendResponse

    @POST("v1/auth/forgot/reset")
    suspend fun checkForgotReset(@Body body: ForgotCheckRequest): ForgotCheckResponse

    @POST("v1/auth/forgot/reset")
    suspend fun forgotReset(@Body body: ForgotResetRequest): ForgotResetResponse

    // ----- Feed & Posts -----

    @GET("v1/posts")
    suspend fun getPosts(
        @Query("before") before: Int? = null,
        @Query("scope") scope: String = "platform",
        @Query("feed") feed: String? = null,
        @Query("author") author: Int? = null,
        @Query("q") query: String? = null,
        @Query("limit") limit: Int = 20,
    ): PostsResponse

    @POST("v1/posts")
    suspend fun createPost(@Body body: CreatePostRequest): CreatePostResponse

    @DELETE("v1/posts/{id}")
    suspend fun deletePost(@Path("id") postId: Int): OkResponse

    @GET("v1/posts/{id}/comments")
    suspend fun getComments(@Path("id") postId: Int): CommentsResponse

    @POST("v1/posts/{id}/comments")
    suspend fun postComment(
        @Path("id") postId: Int,
        @Body body: CommentRequest,
    ): OkResponse

    @GET("v1/stats")
    suspend fun getStats(@Query("ids") csvIds: String): StatsResponse

    @POST("v1/react")
    suspend fun react(@Body body: ReactRequest): ReactResponse

    @POST("v1/report")
    suspend fun reportPost(@Body body: ReportRequest): OkResponse

    @GET("v1/files/{id}")
    suspend fun getFileMeta(
        @Path("id") fileId: String,
        @Query("meta") meta: String = "1",
    ): FileMetaDto

    @GET("v1/files/{id}/{chunkIndex}")
    suspend fun getFileChunk(
        @Path("id") fileId: String,
        @Path("chunkIndex") chunkIndex: Int,
    ): ResponseBody

    @POST("v1/files")
    suspend fun initFileUpload(@Body body: InitFileUploadRequest): InitFileUploadResponse

    @POST("v1/files/{id}/{chunkIndex}")
    suspend fun uploadFileChunk(
        @Path("id") fileId: String,
        @Path("chunkIndex") chunkIndex: Int,
        @Body body: RequestBody,
    ): UploadChunkResponse

    @POST("v1/files/{id}/done")
    suspend fun finalizeChunkedUpload(@Path("id") fileId: String): CompleteFileUploadResponse

    @POST("v1/files/{id}/up")
    suspend fun uploadR2File(
        @Path("id") fileId: String,
        @Body body: RequestBody,
    ): CompleteFileUploadResponse

    @DELETE("v1/files/{id}")
    suspend fun deleteDraftFile(@Path("id") fileId: String): OkResponse

    // ----- Profile, Devices & Activity -----

    @GET("v1/me")
    suspend fun getMe(): MeResponse

    @POST("v1/me")
    suspend fun updateProfile(@Body body: UpdateProfileRequest): UpdateProfileResponse

    @POST("v1/me/delete")
    suspend fun deleteAccount(@Body body: DeleteAccountRequest): OkResponse

    @GET("v1/me/devices")
    suspend fun getMyDevices(@Query("did") currentDid: String): TrustedDevicesResponse

    @POST("v1/me/devices")
    suspend fun labelCurrentDevice(@Body body: AddTrustedDeviceRequest): AddTrustedDeviceResponse

    @DELETE("v1/me/devices/{did}")
    suspend fun removeDevice(@Path("did") did: String): OkResponse

    @GET("v1/me/activity")
    suspend fun getMyActivity(): MyActivityResponse

    // ----- Users, Friends, Presence & DM -----

    @GET("v1/users")
    suspend fun searchUsers(@Query("q") query: String): UsersSearchResponse

    @GET("v1/u/{id}")
    suspend fun getPublicProfile(@Path("id") userId: Int): PublicProfileResponse

    @POST("v1/follow/{id}")
    suspend fun followUser(
        @Path("id") userId: Int,
        @Body body: FollowOpRequest = FollowOpRequest(),
    ): OkResponse

    @GET("v1/friends")
    suspend fun getFriends(): FriendsResponse

    @POST("v1/friend/{id}")
    suspend fun friendOperation(
        @Path("id") userId: Int,
        @Body body: FriendOpRequest,
    ): OkResponse

    @POST("v1/pulse")
    suspend fun pulse(@Body body: PulseRequest = PulseRequest()): PulseResponse

    @GET("v1/dm")
    suspend fun getDmThread(
        @Query("with") friendId: Int,
        @Query("after") afterId: Int = 0,
        @Query("typing") typing: Int = 0,
    ): DmThreadResponse

    @POST("v1/dm")
    suspend fun sendDm(@Body body: DmSendRequest): DmSendResponse

    @DELETE("v1/dm/{id}")
    suspend fun deleteDm(@Path("id") messageId: Int): OkResponse

    @GET("v1/groups")
    suspend fun getGroups(): GroupsResponse

    @POST("v1/groups")
    suspend fun createGroup(@Body body: CreateGroupRequest): CreateGroupResponse

    @GET("v1/groups/{id}")
    suspend fun getGroupDetail(@Path("id") groupId: Int): GroupDetailResponse

    @POST("v1/groups/{id}")
    suspend fun groupOp(
        @Path("id") groupId: Int,
        @Body body: GroupOpRequest,
    ): OkResponse

    // ----- Contact / Support Inbox -----

    @POST("v1/inbox")
    suspend fun sendInboxMessage(@Body body: InboxSendRequest): OkResponse

    // ----- Claude Assistant -----

    @POST("v1/claude/ask")
    suspend fun askClaude(@Body body: ClaudeAskRequest): ClaudeAskResponse

    @POST("v1/claude/escalate")
    suspend fun escalateClaude(@Body body: ClaudeEscalateRequest): OkResponse

    // ----- Subscriptions -----

    @POST("v1/sub/request")
    suspend fun requestSubscription(@Body body: SubRequestBody): SubRequestResponse

    @GET("v1/sub/mine")
    suspend fun getMySubscription(
        @Query("id") id: Int,
        @Query("rk") rk: String,
    ): SubMineResponse

    @POST("v1/sub/ack")
    suspend fun acknowledgeSubscriptionCards(@Body body: SubAckRequest): OkResponse

    // ----- Owner -----

    @GET("v1/admin/stats")
    suspend fun getAdminStats(
        @Header("Authorization") ownerBearer: String,
    ): AdminStatsDto

    @POST("v1/admin/post")
    suspend fun publishAdminPost(
        @Header("Authorization") ownerBearer: String,
        @Body body: AdminPostRequest,
    ): OkResponse

    @GET("v1/admin/guard")
    suspend fun getAdminGuard(
        @Header("Authorization") ownerBearer: String,
        @Query("cat") cat: String = "",
        @Query("view") view: String = "new",
    ): AdminGuardResponse

    @GET("v1/admin/inbox")
    suspend fun getAdminInboxSummary(
        @Header("Authorization") ownerBearer: String,
    ): AdminInboxSummaryDto

    @GET("v1/inbox")
    suspend fun getInboxMessages(
        @Header("Authorization") ownerBearer: String,
    ): InboxListResponse

    @DELETE("v1/inbox/{id}")
    suspend fun deleteInboxMessage(
        @Header("Authorization") ownerBearer: String,
        @Path("id") id: Int,
    ): OkResponse

    @GET("v1/admin/subreq")
    suspend fun getAdminSubRequests(
        @Header("Authorization") ownerBearer: String,
        @Query("view") view: String = "new",
    ): AdminSubReqResponse

    @POST("v1/admin/subreq/{id}")
    suspend fun updateAdminSubRequest(
        @Header("Authorization") ownerBearer: String,
        @Path("id") id: Int,
        @Body body: AdminSubReqUpdateRequest,
    ): OkResponse

    @GET("v1/admin/search")
    suspend fun adminSearch(
        @Header("Authorization") ownerBearer: String,
        @Query("q") query: String,
    ): AdminSearchResponse

    @POST("v1/admin/guard/{id}")
    suspend fun actOnGuardItem(
        @Header("Authorization") ownerBearer: String,
        @Path("id") id: Int,
        @Body body: GuardActionRequest,
    ): OkResponse

    @POST("v1/admin/guard/clear")
    suspend fun clearArchivedGuard(
        @Header("Authorization") ownerBearer: String,
        @Body body: GuardClearRequest,
    ): OkResponse

    @GET("v1/admin/guard/{id}/shot")
    suspend fun getGuardScreenshot(
        @Header("Authorization") ownerBearer: String,
        @Path("id") id: Int,
    ): GuardShotResponse

    @GET("v1/admin/claude")
    suspend fun getAdminClaudeStatus(
        @Header("Authorization") ownerBearer: String,
    ): AdminClaudeStatusDto

    @POST("v1/admin/claude")
    suspend fun setAdminClaudeAi(
        @Header("Authorization") ownerBearer: String,
        @Body body: AdminClaudeToggleRequest,
    ): AdminClaudeStatusDto

    @POST("v1/admin/ban/{id}")
    suspend fun adminBanUser(
        @Header("Authorization") ownerBearer: String,
        @Path("id") userId: Int,
        @Body body: AdminToggleRequest,
    ): OkResponse

    @POST("v1/admin/deluser/{id}")
    suspend fun adminDeleteUser(
        @Header("Authorization") ownerBearer: String,
        @Path("id") userId: Int,
    ): OkResponse

    @POST("v1/admin/hide/{id}")
    suspend fun adminHidePost(
        @Header("Authorization") ownerBearer: String,
        @Path("id") postId: Int,
        @Body body: AdminToggleRequest,
    ): OkResponse

    @POST("v1/admin/pin/{id}")
    suspend fun adminPinPost(
        @Header("Authorization") ownerBearer: String,
        @Path("id") postId: Int,
        @Body body: AdminToggleRequest,
    ): OkResponse

    @POST("v1/admin/delpost/{id}")
    suspend fun adminDeletePost(
        @Header("Authorization") ownerBearer: String,
        @Path("id") postId: Int,
    ): OkResponse

    @POST("v1/admin/reports/{id}/clear")
    suspend fun adminClearReports(
        @Header("Authorization") ownerBearer: String,
        @Path("id") postId: Int,
    ): OkResponse

    @GET("v1/admin/users")
    suspend fun getAdminUsers(
        @Header("Authorization") ownerBearer: String,
    ): AdminUsersResponse

    @GET("v1/admin/storage")
    suspend fun getAdminStorage(
        @Header("Authorization") ownerBearer: String,
    ): AdminStorageResponse

    @POST("v1/admin/storage")
    suspend fun setAdminStorage(
        @Header("Authorization") ownerBearer: String,
        @Body body: AdminStorageToggleRequest,
    ): AdminStorageResponse

    @GET("v1/admin/providers")
    suspend fun getAdminProviders(
        @Header("Authorization") ownerBearer: String,
    ): AdminProvidersResponse

    @POST("v1/admin/subreq/clear")
    suspend fun clearProcessedSubRequests(
        @Header("Authorization") ownerBearer: String,
    ): OkResponse

    // ----- Trusted-Device Guard Challenges -----

    @GET("v1/guard/pending")
    suspend fun getPendingGuardChallenges(): GuardPendingResponse

    @POST("v1/guard/answer")
    suspend fun answerGuardChallenge(@Body body: GuardAnswerRequest): GuardAnswerResponse
}
