package io.github.bakil309275.alaisai.core.network.model

import kotlinx.serialization.Serializable

@Serializable
data class OkResponse(
    val ok: Boolean = false,
    val error: String? = null,
    val mailed: Boolean? = null,
    val to: String? = null,
    val already: Boolean? = null,
)

@Serializable
data class HealthResponse(
    val ok: Boolean = false,
    val db: Boolean? = null,
    val k: String? = null,
    val m: String? = null,
    val kind: String? = null,
    val msg: String? = null,
    val t: Long? = null,
)

@Serializable
data class HelloRequest(
    val did: String,
    val ver: String? = null,
)

@Serializable
data class HelloResponse(
    val users: Int = 0,
    val online: Int = 0,
    val devices: Int = 0,
)

@Serializable
data class AuthorDto(
    val id: Int = 0,
    val name: String = "",
    val av: Long = 0L,
    val kind: String? = null,
)

@Serializable
data class PostMediaDto(
    val t: String = "",
    val d: String? = null,
    val u: String? = null,
    val id: String? = null,
    val name: String? = null,
    val type: String? = null,
    val size: Long? = null,
    val mode: String? = null,
    val poster: String? = null,
    val ar: Double? = null,
) {
    val isVideo: Boolean
        get() = t == "vid" || (t == "file" && (type?.startsWith("video/") == true))

    val isImage: Boolean
        get() = t == "img" || (t == "file" && (type?.startsWith("image/") == true))
}

@Serializable
data class PostDto(
    val id: Int,
    val ts: Long = 0L,
    val text: String = "",
    val link: String? = null,
    val media: List<PostMediaDto> = emptyList(),
    val pin: Boolean = false,
    val official: Boolean = false,
    val author: AuthorDto = AuthorDto(),
    val scopes: List<String> = emptyList(),
    val mine: Boolean = false,
    val comments: Int = 0,
)

@Serializable
data class PostsResponse(
    val posts: List<PostDto> = emptyList(),
)

@Serializable
data class StatsResponse(
    val counts: Map<String, Map<String, Int>> = emptyMap(),
    val users: Int = 0,
    val online: Int = 0,
    val devices: Int = 0,
)

@Serializable
data class ReactRequest(
    val did: String,
    val item: String,
    val kind: String,
    val on: Boolean,
)

@Serializable
data class ReactResponse(
    val counts: Map<String, Int> = emptyMap(),
)

@Serializable
data class FileMetaDto(
    val id: String,
    val name: String = "",
    val type: String = "application/octet-stream",
    val size: Long = 0L,
    val chunks: Int = 0,
    val mode: String = "d1",
)

@Serializable
data class InitFileUploadRequest(
    val name: String,
    val type: String,
    val size: Long,
    val own: Boolean = false,
)

@Serializable
data class InitFileUploadResponse(
    val ok: Boolean = false,
    val id: String = "",
    val mode: String = "d1",
    val chunk: Int = 262_144,
    val chunks: Int = 0,
    val name: String = "",
    val type: String = "application/octet-stream",
    val size: Long = 0L,
    val error: String? = null,
)

@Serializable
data class UploadChunkResponse(
    val ok: Boolean = false,
    val n: Int = -1,
    val error: String? = null,
)

@Serializable
data class UploadedFileDto(
    val id: String = "",
    val name: String = "",
    val type: String = "application/octet-stream",
    val size: Long = 0L,
    val mode: String = "d1",
)

@Serializable
data class CompleteFileUploadResponse(
    val ok: Boolean = false,
    val file: UploadedFileDto? = null,
    val error: String? = null,
)

@Serializable
data class CommentDto(
    val id: Int,
    val ts: Long = 0L,
    val text: String = "",
    val author: AuthorDto = AuthorDto(),
)

@Serializable
data class CommentsResponse(
    val comments: List<CommentDto> = emptyList(),
)

@Serializable
data class CommentRequest(
    val text: String,
)

@Serializable
data class ReportRequest(
    val post: Int,
    val reason: String,
)

@Serializable
data class UserPrivateDto(
    val id: Int,
    val name: String = "",
    val av: Long = 0L,
    val bio: String = "",
    val email: String? = null,
    val phone: String? = null,
    val showc: Boolean = false,
    val ver: Int = 0,
    val kind: String = "person",
)

@Serializable
data class MeResponse(
    val user: UserPrivateDto,
)

@Serializable
data class ClaudeMessageDto(
    val r: String,
    val t: String,
)

@Serializable
data class ClaudeAskRequest(
    val q: String,
    val h: List<ClaudeMessageDto> = emptyList(),
)

@Serializable
data class ClaudeAskResponse(
    val a: String = "",
    val ai: Boolean? = null,
    val topics: List<String> = emptyList(),
    val gap: Boolean? = null,
    val refused: Boolean? = null,
    val limited: Boolean? = null,
)

/**
 * Known reaction kinds accepted by `POST /v1/react`.
 */
object ReactionKind {
    const val LIKE = "like"
    const val LOVE = "love"
    const val CLAP = "clap"
    const val WOW = "wow"
    const val PRAY = "pray"
}

@Serializable
data class TopReactionItemDto(
    val item: String = "",
    val n: Int = 0,
)

/**
 * Exact `/v1/admin/stats` response extracted from v2.30.0 `worker.js`:
 * - `users`: registered non-banned accounts count (`users` table)
 * - `online`: active devices in the last 10 minutes
 * - `devices`: total devices recorded in `devices` table
 * - plus audience breakdown (`onlineAcct`, `onlineAnon`, `active24`, `active7`, `active7Acct`, `active7Anon`, `accountsActive7`)
 */
@Serializable
data class AdminStatsDto(
    val users: Int = 0,
    val online: Int = 0,
    val devices: Int = 0,
    val onlineAcct: Int = 0,
    val onlineAnon: Int = 0,
    val active24: Int = 0,
    val active7: Int = 0,
    val active7Acct: Int = 0,
    val active7Anon: Int = 0,
    val accountsActive7: Int = 0,
    val reactions: Int = 0,
    val inbox: Int = 0,
    val newByDay: Map<String, Int> = emptyMap(),
    val top: List<TopReactionItemDto> = emptyList(),
)

@Serializable
data class SubAckRequest(
    val id: Int,
    val rk: String,
)

// ----- Auth, Profile, Devices & Activity (verified from worker.js v2.30.0) -----

@Serializable
data class AuthProvidersResponse(
    val email: Boolean = false,
    val sms: Boolean = false,
    val google: Boolean = false,
    val googleClientId: String = "",
)

@Serializable
data class RegisterRequest(
    val ident: String,
    val name: String,
    val password: String,
    val did: String,
    val email: String? = null,
    val phone: String? = null,
)

@Serializable
data class LoginRequest(
    val ident: String,
    val password: String,
    val did: String,
)

@Serializable
data class LoginChallengeProvidersDto(
    val email: Boolean = false,
    val sms: Boolean = false,
    val google: Boolean = false,
    val googleClientId: String = "",
)

@Serializable
data class LoginChallengeDto(
    val id: String = "",
    val cs: String = "",
    val mail: String = "",
    val hasEmail: Boolean = false,
    val emailMask: String = "",
    val hasPhone: Boolean = false,
    val phoneMask: String = "",
    val providers: LoginChallengeProvidersDto = LoginChallengeProvidersDto(),
    val expires: Long = 0L,
    val name: String = "",
    val label: String = "",
)

@Serializable
data class VerifyInfoDto(
    val needed: Boolean = false,
    val mailed: Boolean = false,
    val to: String = "",
)

@Serializable
data class AuthResponse(
    val ok: Boolean = false,
    val st: String = "",
    val method: String = "",
    val ownerReq: Boolean = false,
    val expires: Long = 0L,
    val token: String? = null,
    val user: UserPrivateDto? = null,
    val verify: VerifyInfoDto? = null,
    val challenge: LoginChallengeDto? = null,
    val error: String? = null,
)

@Serializable
data class VerifyEmailRequest(
    val code: String,
)

@Serializable
data class GoogleAuthRequest(
    val idToken: String,
    val did: String,
    val challengeId: String? = null,
    val challengeCs: String? = null,
)

@Serializable
data class GoogleAuthResponse(
    val ok: Boolean = false,
    val token: String? = null,
    val user: UserPrivateDto? = null,
    val unavailable: Boolean? = null,
    val error: String? = null,
)

@Serializable
data class ChallengeSendRequest(
    val id: String,
    val cs: String,
    val method: String,
)

@Serializable
data class ChallengeSendResponse(
    val ok: Boolean = false,
    val method: String = "",
    val masked: String = "",
    val ownerReq: Boolean = false,
    val st: String = "",
    val expires: Long = 0L,
    val unavailable: Boolean = false,
    val msg: String = "",
    val error: String? = null,
)

@Serializable
data class ChallengeVerifyRequest(
    val id: String,
    val cs: String,
    val code: String,
)

/** Sent to `POST v1/auth/verify` without a `code` field so worker.js treats `b.code === undefined`. */
@Serializable
data class ChallengePeekRequest(
    val id: String,
    val cs: String,
    val peek: Boolean = true,
)

/** Sent to `POST v1/auth/verify` after owner/trusted approval to claim the session token. */
@Serializable
data class ChallengeClaimRequest(
    val id: String,
    val cs: String,
)

@Serializable
data class UpdateProfileRequest(
    val name: String? = null,
    val bio: String? = null,
    val email: String? = null,
    val phone: String? = null,
    val kind: String? = null,
    val showc: Boolean? = null,
    val av: String? = null,
)

@Serializable
data class UpdateProfileResponse(
    val ok: Boolean = false,
    val user: UserPrivateDto? = null,
)

@Serializable
data class UserLinkDto(
    val n: String = "",
    val u: String = "",
)

@Serializable
data class PublicProfileResponse(
    val id: Int = 0,
    val name: String = "",
    val av: Long = 0L,
    val bio: String = "",
    val kind: String = "person",
    val links: List<UserLinkDto> = emptyList(),
    val joined: Long = 0L,
    val email: String? = null,
    val phone: String? = null,
    val followers: Int = 0,
    val posts: Int = 0,
    val following: Boolean = false,
    val friend: String = "none",
    val error: String? = null,
)

@Serializable
data class DeleteAccountRequest(
    val password: String,
)

@Serializable
data class TrustedDeviceDto(
    val did: String = "",
    val label: String = "",
    val ts: Long = 0L,
    val last: Long = 0L,
)

@Serializable
data class TrustedDevicesResponse(
    val items: List<TrustedDeviceDto> = emptyList(),
    val cur: String = "",
)

@Serializable
data class ActivityFollowerDto(
    val id: Int = 0,
    val name: String = "",
    val av: Long = 0L,
    val ts: Long = 0L,
)

@Serializable
data class ActivityCommentByDto(
    val id: Int = 0,
    val name: String = "",
)

@Serializable
data class ActivityCommentDto(
    val id: Int = 0,
    val post: Int = 0,
    val text: String = "",
    val ts: Long = 0L,
    val by: ActivityCommentByDto = ActivityCommentByDto(),
)

@Serializable
data class ActivityTopPostDto(
    val id: Int = 0,
    val text: String = "",
    val rx: Int = 0,
    val cm: Int = 0,
)

@Serializable
data class MyActivityResponse(
    val followers: Int = 0,
    val following: Int = 0,
    val friends: Int = 0,
    val posts: Int = 0,
    val reacts: Int = 0,
    val comments: Int = 0,
    val newFollowers: List<ActivityFollowerDto> = emptyList(),
    val recent: List<ActivityCommentDto> = emptyList(),
    val top: List<ActivityTopPostDto> = emptyList(),
)

// ----- Posts Create & Claude Escalate -----

@Serializable
data class CreatePostRequest(
    val text: String,
    val link: String = "",
    val scopes: List<String> = listOf("platform"),
    val media: List<PostMediaDto> = emptyList(),
)

@Serializable
data class CreatePostResponse(
    val ok: Boolean = false,
    val id: Int = 0,
    val scopes: List<String> = emptyList(),
)

@Serializable
data class ClaudeEscalateRequest(
    val text: String,
    val shot: String? = null,
)

// ----- Users, Friends, Presence & Direct Messages -----

@Serializable
data class PublicUserDto(
    val id: Int = 0,
    val name: String = "",
    val av: Long = 0L,
    val kind: String = "person",
    val bio: String = "",
    val friend: String = "none",
    val following: Boolean = false,
)

@Serializable
data class UsersSearchResponse(
    val users: List<PublicUserDto> = emptyList(),
)

@Serializable
data class FriendsResponse(
    val incoming: List<PublicUserDto> = emptyList(),
    val friends: List<PublicUserDto> = emptyList(),
)

@Serializable
data class FriendOpRequest(
    val op: String, // "send" | "accept" | "remove"
)

@Serializable
data class FollowOpRequest(
    val off: Boolean = false,
)

@Serializable
data class PulseRequest(
    val hide: Boolean? = null,
)

@Serializable
data class PulseResponse(
    val hide: Boolean = false,
    val online: List<Int> = emptyList(),
    val seen: Map<String, Long> = emptyMap(),
    val unread: Map<String, Int> = emptyMap(),
)

@Serializable
data class DmFileDto(
    val id: String = "",
    val type: String = "",
    val size: Long = 0L,
    val mode: String = "",
    val dur: Int = 0,
)

@Serializable
data class DmMessageDto(
    val id: Int = 0,
    val from: Int = 0,
    val text: String = "",
    val ts: Long = 0L,
    val f: DmFileDto? = null,
)

@Serializable
data class DmThreadResponse(
    val msgs: List<DmMessageDto> = emptyList(),
    val online: Boolean = false,
    val seen: Long = 0L,
    val typing: Int = 0,
    val readUpTo: Int = 0,
)

@Serializable
data class DmSendRequest(
    val to: Int,
    val text: String,
    val fid: String? = null,
    val dur: Int? = null,
)

@Serializable
data class DmSendResponse(
    val ok: Boolean = false,
    val id: Int = 0,
)

// ----- Groups & Subscriptions -----

@Serializable
data class GroupSummaryDto(
    val id: Int = 0,
    val name: String = "",
    val descr: String = "",
    val members: Int = 0,
    val role: String = "m",
    val owner: Int = 0,
)

@Serializable
data class GroupsResponse(
    val groups: List<GroupSummaryDto> = emptyList(),
    val invites: List<GroupSummaryDto> = emptyList(),
)

@Serializable
data class SubRequestBody(
    val did: String,
    val aid: String,
    val addon: String,
    val plan: String,
    val name: String,
    val phone: String,
    val email: String = "",
    val proof: String = "",
)

@Serializable
data class SubRequestResponse(
    val ok: Boolean = false,
    val id: Int = 0,
    val rk: String = "",
)

@Serializable
data class SubMineResponse(
    val id: Int = 0,
    val status: String = "",
    val code: String = "",
    val note: String = "",
    val addon: String = "",
    val plan: String = "",
    val kind: String = "",
    val item: String = "",
    val qty: Int = 1,
)

// ----- Channel (`control/channel.json`) & Catalog (`catalog/index.json`) -----

@Serializable
data class ChannelContactDto(
    val whatsapp: String = "",
    val telegram: String = "",
    val email: String = "",
    val facebook: String = "",
    val note: String = "",
)

@Serializable
data class ChannelItemDto(
    val id: String = "",
    val kind: String = "post",
    val title: String = "",
    val body: String = "",
    val link: String = "",
    val aud: String = "all",
    val level: String = "info",
    val created: Long = 0L,
    val expires: Long = 0L,
    val pin: Boolean = false,
    val arch: Boolean = false,
)

@Serializable
data class ChannelPlanDto(
    val id: String = "",
    val label: String = "",
    val days: Int = 0,
    val price: String = "",
)

@Serializable
data class ChannelConfigDto(
    val seq: Int = 0,
    val updated: Long = 0L,
    val api: String = "",
    val contact: ChannelContactDto = ChannelContactDto(),
    val items: List<ChannelItemDto> = emptyList(),
    val plans: List<ChannelPlanDto> = emptyList(),
)

@Serializable
data class CatalogAddonDto(
    val id: String,
    val name: String = "",
    val icon: String = "📦",
    val version: String = "1.0.0",
    val description: String = "",
    val author: String = "العيسائي برو",
    val file: String = "",
    val size: Long = 0L,
    val sha256: String = "",
)

@Serializable
data class CatalogIndexDto(
    val version: Int = 1,
    val addons: List<CatalogAddonDto> = emptyList(),
)

// ----- Forgot Password (worker.js v2.30.0 lines 1130-1208) -----

@Serializable
data class ForgotInitRequest(
    val ident: String,
    val did: String,
)

@Serializable
data class ForgotResetProvidersDto(
    val email: Boolean = false,
    val sms: Boolean = false,
)

@Serializable
data class ForgotResetInfoDto(
    val id: String = "",
    val cs: String = "",
    val name: String = "",
    val hasEmail: Boolean = false,
    val emailMask: String = "",
    val hasPhone: Boolean = false,
    val phoneMask: String = "",
    val hasTrusted: Boolean = false,
    val providers: ForgotResetProvidersDto = ForgotResetProvidersDto(),
    val expires: Long = 0L,
)

@Serializable
data class ForgotInitResponse(
    val reset: ForgotResetInfoDto? = null,
    val error: String? = null,
)

@Serializable
data class ForgotSendRequest(
    val id: String,
    val cs: String,
    val method: String, // "email" | "sms" | "trusted" | "owner"
)

@Serializable
data class ForgotSendResponse(
    val ok: Boolean = false,
    val method: String = "",
    val ownerReq: Boolean = false,
    val st: String = "",
    val expires: Long = 0L,
    val unavailable: Boolean = false,
    val msg: String = "",
    val error: String? = null,
)

@Serializable
data class ForgotCheckRequest(
    val id: String,
    val cs: String,
    val checkOnly: Boolean = true,
)

@Serializable
data class ForgotCheckResponse(
    val ok: Boolean = false,
    val st: String = "",
    val method: String = "",
    val ownerReq: Boolean = false,
    val expires: Long = 0L,
    val error: String? = null,
)

@Serializable
data class ForgotResetRequest(
    val id: String,
    val cs: String,
    val code: String = "",
    val newPassword: String,
)

@Serializable
data class ForgotResetResponse(
    val ok: Boolean = false,
    val token: String? = null,
    val user: UserPrivateDto? = null,
    val error: String? = null,
)

// ----- Create Private Group (worker.js v2.30.0 line 1549) -----

@Serializable
data class CreateGroupRequest(
    val name: String,
    val descr: String = "",
)

@Serializable
data class CreateGroupResponse(
    val ok: Boolean = false,
    val id: Int = 0,
)

// ----- Owner Admin Operations (worker.js v2.30.0 lines 1639-1755) -----

@Serializable
data class AdminPostRequest(
    val text: String,
    val link: String = "",
    val pin: Boolean = false,
)

@Serializable
data class AdminGuardItemDto(
    val id: Int = 0,
    val uid: Int = 0,
    val ip: String = "",
    val kind: String = "",
    val cat: String = "",
    val sev: Int = 0,
    val text: String = "",
    val note: String = "",
    val sugg: String = "",
    val st: String = "",
    val ts: Long = 0L,
    val ref: String = "",
    val chal: String = "",
    val hasshot: Int = 0,
    val ubanned: Int = 0,
    val ufrozen: Long = 0L,
    val ipuntil: Long = 0L,
    val uname: String? = null,
)

@Serializable
data class AdminGuardResponse(
    val items: List<AdminGuardItemDto> = emptyList(),
)

@Serializable
data class AdminInboxSummaryDto(
    val subreq: Int = 0,
    val reports: Int = 0,
    val inbox: Int = 0,
    val bugs: Int = 0,
)

@Serializable
data class AdminSubReqItemDto(
    val id: Int = 0,
    val ts: Long = 0L,
    val addon: String = "",
    val plan: String = "",
    val name: String = "",
    val phone: String = "",
    val status: String = "",
    val kind: String = "",
    val itemname: String = "",
)

@Serializable
data class AdminSubReqResponse(
    val items: List<AdminSubReqItemDto> = emptyList(),
)

// ----- Trusted Devices Label/Add (worker.js v2.30.0 line 1244) -----

@Serializable
data class AddTrustedDeviceRequest(
    val did: String,
    val label: String = "",
)

@Serializable
data class AddTrustedDeviceResponse(
    val ok: Boolean = false,
    val items: List<TrustedDeviceDto> = emptyList(),
    val cur: String = "",
)

// ----- Owner Global Search (worker.js v2.30.0 line 1739) -----

@Serializable
data class SearchUserDto(
    val id: Int = 0,
    val ident: String = "",
    val name: String = "",
    val ts: Long = 0L,
    val banned: Int = 0,
)

@Serializable
data class SearchSubDto(
    val id: Int = 0,
    val ts: Long = 0L,
    val addon: String = "",
    val plan: String = "",
    val name: String = "",
    val phone: String = "",
    val email: String = "",
    val status: String = "",
    val code: String = "",
)

@Serializable
data class SearchGuardDto(
    val id: Int = 0,
    val uid: Int = 0,
    val ip: String = "",
    val kind: String = "",
    val cat: String = "",
    val sev: Int = 0,
    val st: String = "",
    val ts: Long = 0L,
    val text: String = "",
)

@Serializable
data class SearchPostDto(
    val id: Int = 0,
    val uid: Int = 0,
    val ts: Long = 0L,
    val hidden: Int = 0,
    val text: String = "",
    val rep: Int = 0,
)

@Serializable
data class SearchGroupDto(
    val id: Int = 0,
    val name: String = "",
    val owner: Int = 0,
)

@Serializable
data class AdminSearchResponse(
    val users: List<SearchUserDto> = emptyList(),
    val subs: List<SearchSubDto> = emptyList(),
    val guard: List<SearchGuardDto> = emptyList(),
    val posts: List<SearchPostDto> = emptyList(),
    val groups: List<SearchGroupDto> = emptyList(),
)

// ----- Guard Actions, Screenshot, Clear & Claude AI (worker.js v2.30.0 lines 1700-1755) -----

@Serializable
data class GuardActionRequest(
    val act: String,
    val days: Int = 7,
)

@Serializable
data class GuardClearRequest(
    val cat: String = "",
)

@Serializable
data class GuardShotResponse(
    val shot: String = "",
)

@Serializable
data class AdminToggleRequest(
    val off: Boolean = false,
)

@Serializable
data class AdminClaudeAiInfoDto(
    val bound: Boolean = false,
    val on: Boolean = false,
)

@Serializable
data class AdminClaudeStatusDto(
    val ai: AdminClaudeAiInfoDto = AdminClaudeAiInfoDto(),
    val mail: Boolean = false,
    val sms: Boolean = false,
    val google: Boolean = false,
    val topics: Int = 0,
    val asked: Int = 0,
    val newFlags: Int = 0,
)

@Serializable
data class AdminClaudeToggleRequest(
    val ai: Boolean,
)

@Serializable
data class AdminSubReqUpdateRequest(
    val status: String = "",
    val code: String = "",
    val note: String = "",
    val del: Boolean = false,
)

// ----- Personal Server Entry (mirrors src/devices.js local list) -----

@Serializable
data class PersonalServerEntry(
    val id: String,
    val name: String,
    val kind: String = "nas",
    val role: String = "api",
    val url: String = "",
    val primary: Boolean = false,
    val note: String = "",
    val enabled: Boolean = true,
)

// ----- Owner Users, R2 Storage & Providers (worker.js v2.33.2) -----

@Serializable
data class AdminUserListItemDto(
    val id: Int,
    val ident: String = "",
    val name: String = "",
    val ts: Long = 0L,
    val banned: Int = 0,
) {
    val isBanned: Boolean get() = banned != 0
}

@Serializable
data class AdminReportCountDto(
    val post: Int = 0,
    val n: Int = 0,
)

@Serializable
data class AdminUsersResponse(
    val users: List<AdminUserListItemDto> = emptyList(),
    val reports: List<AdminReportCountDto> = emptyList(),
)

@Serializable
data class AdminStorageLimitDto(
    val d1: Double = 0.0,
    val r2: Double = 0.0,
)

@Serializable
data class AdminStorageResponse(
    val bound: Boolean = false,
    val on: Boolean = false,
    val limitMB: AdminStorageLimitDto = AdminStorageLimitDto(),
)

@Serializable
data class AdminStorageToggleRequest(
    val on: Boolean,
)

@Serializable
data class AdminProviderEmailDto(
    val on: Boolean = false,
    val mode: String = "",
    val from: String = "",
    val url: String = "",
    val hasKey: Boolean = false,
    val hasAuth: Boolean = false,
    val ready: Boolean = false,
)

@Serializable
data class AdminProviderSmsDto(
    val on: Boolean = false,
    val mode: String = "",
    val accountSid: String = "",
    val from: String = "",
    val url: String = "",
    val hasToken: Boolean = false,
    val hasAuth: Boolean = false,
    val ready: Boolean = false,
)

@Serializable
data class AdminProviderGoogleDto(
    val on: Boolean = false,
    val clientId: String = "",
    val ready: Boolean = false,
)

@Serializable
data class AdminProvidersResponse(
    val email: AdminProviderEmailDto = AdminProviderEmailDto(),
    val sms: AdminProviderSmsDto = AdminProviderSmsDto(),
    val google: AdminProviderGoogleDto = AdminProviderGoogleDto(),
    val envMail: Boolean = false,
)

// ----- Trusted-Device Guard Challenges (worker.js v2.33.2) -----

@Serializable
data class GuardPendingItemDto(
    val id: String,
    val label: String = "",
    val ts: Long = 0L,
    val kind: String = "login",
)

@Serializable
data class GuardPendingResponse(
    val items: List<GuardPendingItemDto> = emptyList(),
)

@Serializable
data class GuardAnswerRequest(
    val id: String,
    val yes: Boolean,
)

@Serializable
data class GuardAnswerResponse(
    val ok: Boolean = false,
    val code: String = "",
)

// ----- Private Group Detail & Operations (worker.js v2.33.2 lines 1560–1588) -----

@Serializable
data class GroupMemberDto(
    val id: Int = 0,
    val name: String = "",
    val av: Long = 0L,
    val role: String = "m",
)

@Serializable
data class GroupPendingInviteDto(
    val id: Int = 0,
    val name: String = "",
)

@Serializable
data class GroupDetailDto(
    val id: Int = 0,
    val name: String = "",
    val descr: String = "",
    val owner: Int = 0,
)

@Serializable
data class GroupDetailResponse(
    val group: GroupDetailDto? = null,
    val invited: Boolean = false,
    val mine: Boolean = false,
    val members: List<GroupMemberDto> = emptyList(),
    val pending: List<GroupPendingInviteDto> = emptyList(),
    val error: String? = null,
)

@Serializable
data class GroupOpRequest(
    val op: String,
    val uid: Int = 0,
)

// ----- Inbox Messages & Contact Form (worker.js v2.33.2 lines 1878–1891) -----

@Serializable
data class InboxSendRequest(
    val did: String,
    val kind: String = "inq",
    val name: String = "",
    val phone: String = "",
    val subject: String = "",
    val text: String,
    val addon: String = "",
)

@Serializable
data class InboxMessageDto(
    val id: Int = 0,
    val ts: Long = 0L,
    val kind: String = "oth",
    val name: String = "",
    val phone: String = "",
    val subject: String = "",
    val text: String = "",
    val addon: String = "",
)

@Serializable
data class InboxListResponse(
    val items: List<InboxMessageDto> = emptyList(),
)
