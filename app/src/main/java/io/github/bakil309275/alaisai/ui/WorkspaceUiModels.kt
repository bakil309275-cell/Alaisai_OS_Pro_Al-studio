package io.github.bakil309275.alaisai.ui

import io.github.bakil309275.alaisai.core.database.entity.CloudSourceEntity
import io.github.bakil309275.alaisai.core.database.entity.DesktopShortcutEntity
import io.github.bakil309275.alaisai.core.database.entity.LocalLogEntity
import io.github.bakil309275.alaisai.core.database.entity.NoteItemEntity
import io.github.bakil309275.alaisai.core.network.api.CloudSyncFileDto
import io.github.bakil309275.alaisai.core.network.model.AuthProvidersResponse
import io.github.bakil309275.alaisai.core.network.model.CatalogAddonDto
import io.github.bakil309275.alaisai.core.network.model.ChannelConfigDto
import io.github.bakil309275.alaisai.core.network.model.DmMessageDto
import io.github.bakil309275.alaisai.core.network.model.ForgotResetInfoDto
import io.github.bakil309275.alaisai.core.network.model.PersistedChallengeState
import io.github.bakil309275.alaisai.core.network.model.GroupDetailResponse
import io.github.bakil309275.alaisai.core.network.model.GroupSummaryDto
import io.github.bakil309275.alaisai.core.network.model.GuardPendingItemDto
import io.github.bakil309275.alaisai.core.network.model.HelloResponse
import io.github.bakil309275.alaisai.core.network.model.LoginChallengeDto
import io.github.bakil309275.alaisai.core.network.model.MyActivityResponse
import io.github.bakil309275.alaisai.core.network.model.PublicProfileResponse
import io.github.bakil309275.alaisai.core.network.model.PublicUserDto
import io.github.bakil309275.alaisai.core.network.model.SubMineResponse
import io.github.bakil309275.alaisai.core.network.model.TrustedDeviceDto
import io.github.bakil309275.alaisai.core.network.model.UserPrivateDto
import io.github.bakil309275.alaisai.feature.sync.RollingBackupEntry
import io.github.bakil309275.alaisai.feature.sync.cloud.CloudStorageItem
import io.github.bakil309275.alaisai.core.security.update.UpdateCheckOutcome
import kotlinx.serialization.Serializable

// Extracted from AlaisaiWorkspaceViewModel.kt (Batch E) for maintainability — zero behavior change.

@Serializable
data class ClaudePersonaDto(
    val name: String = "كلود",
    val title: String = "مساعد العيسائي برو",
    val greet: String = "مرحباً {name} 👋 بماذا تود أن أساعدك في العيسائي برو؟",
    val greetAnon: String = "مرحباً بك 👋 أنا كلود، مساعد العيسائي برو. بماذا تود أن أساعدك؟",
    val chips: List<String> = listOf(
        "كيف أنشئ حساباً؟",
        "كيف أنشر منشوراً؟",
        "كيف أرفع فيديو؟",
        "كيف أطلب اشتراكاً؟",
        "كيف أحذف حسابي؟",
        "دخلت من جهاز جديد",
    ),
)

@Serializable
data class ClaudeKbEntry(
    val id: String = "",
    val t: String = "",
    val kw: List<String> = emptyList(),
    val x: String = "",
)

@Serializable
data class ClaudeKbFile(
    val v: Int = 1,
    val items: List<ClaudeKbEntry> = emptyList(),
)

@Serializable
data class LocalBackupSnapshot(
    val version: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val shortcuts: List<BackupShortcutItem> = emptyList(),
    val notes: List<BackupNoteItem> = emptyList(),
    val cloudSources: List<BackupCloudSourceItem> = emptyList(),
)

@Serializable
data class BackupShortcutItem(
    val id: String,
    val name: String,
    val icon: String,
    val kind: String,
    val target: String = "",
    val version: String = "1.0.0",
    val description: String = "",
    val sha256: String = "",
    val sortOrder: Int = 0,
)

@Serializable
data class BackupNoteItem(
    val title: String,
    val body: String,
    val pinned: Boolean = false,
)

@Serializable
data class BackupCloudSourceItem(
    val name: String,
    val kind: String,
    val url: String = "",
    val note: String = "",
)

data class ClaudeChatEntry(
    val fromUser: Boolean,
    val text: String,
    val isGap: Boolean = false,
    val isRefused: Boolean = false,
)

data class WorkspaceUiState(
    // Server & live connection status
    val online: Boolean = false,
    val connecting: Boolean = true,
    val serverHealthText: String = "جارٍ التحقق...",
    val audience: HelloResponse? = null,
    val diagnosticsText: String = "",
    val diagnosticsLoading: Boolean = false,

    // Desktop & Store
    val shortcuts: List<DesktopShortcutEntity> = emptyList(),
    val catalog: List<CatalogAddonDto> = emptyList(),
    val catalogLoading: Boolean = false,
    val channel: ChannelConfigDto = ChannelConfigDto(),
    val channelLoading: Boolean = false,

    // Notes
    val notes: List<NoteItemEntity> = emptyList(),

    // Local logs
    val logs: List<LocalLogEntity> = emptyList(),

    // Cloud Hub
    val cloudSources: List<CloudSourceEntity> = emptyList(),
    val hasCloudKey: Boolean = false,
    val cloudStatusText: String = "",
    val cloudFiles: List<CloudSyncFileDto> = emptyList(),
    val cloudLoading: Boolean = false,
    val cloudBrowserSource: CloudSourceEntity? = null,
    val cloudBrowserPath: String = "",
    val cloudBrowserItems: List<CloudStorageItem> = emptyList(),
    val cloudBrowserLoading: Boolean = false,
    val cloudBrowserError: String? = null,
    val cloudBrowserNotice: String? = null,
    val cloudBrowserNeedsAuth: Boolean = false,
    val googleDriveConnected: Boolean = false,
    val googleDriveClientId: String = "",
    val googleDriveBusy: Boolean = false,
    val googleDriveError: String? = null,
    val updateCheckBusy: Boolean = false,
    val updateCheckStatus: String? = null,
    val pendingUpdateOutcome: UpdateCheckOutcome? = null,

    // Claude Assistant
    val claudePersona: ClaudePersonaDto = ClaudePersonaDto(),
    val claudeMessages: List<ClaudeChatEntry> = emptyList(),
    val claudeBusy: Boolean = false,
    val claudeEscalateResult: String? = null,

    // Auth / Account
    val user: UserPrivateDto? = null,
    val walletBalance: Double? = null,
    val hasOwnerKey: Boolean = false,
    val authProviders: AuthProvidersResponse = AuthProvidersResponse(),
    val authBusy: Boolean = false,
    val authError: String? = null,
    val authNotice: String? = null,
    val pendingChallenge: LoginChallengeDto? = null,
    val challengeState: PersistedChallengeState? = null,
    val forgotReset: ForgotResetInfoDto? = null,
    val forgotMsg: String? = null,
    val forgotWarn: String? = null,
    val forgotSt: String = "pending",
    val forgotMethod: String = "",
    val forgotOwnerReq: Boolean = false,
    val forgotExpires: Long = 0L,
    val emailVerifyNeeded: Boolean = false,
    val trustedDevices: List<TrustedDeviceDto> = emptyList(),
    val currentDeviceId: String = "",
    val myActivity: MyActivityResponse? = null,
    val publicProfile: PublicProfileResponse? = null,
    val publicProfileLoading: Boolean = false,
    val publicProfileError: String? = null,
    val mySubStatus: SubMineResponse? = null,
    val lastSubRequestKey: String? = null,
    val subNotice: String? = null,
    val pendingGuardChallenges: List<GuardPendingItemDto> = emptyList(),
    val guardAnswerCode: String? = null,
    val guardAnswerBusy: Boolean = false,

    // Friends, Groups & DM Chat
    val friends: List<PublicUserDto> = emptyList(),
    val incomingFriends: List<PublicUserDto> = emptyList(),
    val groups: List<GroupSummaryDto> = emptyList(),
    val groupInvites: List<GroupSummaryDto> = emptyList(),
    val selectedGroupDetail: GroupDetailResponse? = null,
    val groupDetailLoading: Boolean = false,
    val groupDetailError: String? = null,
    val contactBusy: Boolean = false,
    val contactMessage: String? = null,
    val searchResults: List<PublicUserDto> = emptyList(),
    val userSearchQuery: String = "",
    val userSearchBusy: Boolean = false,
    val userSearchError: String? = null,
    val onlineFriendIds: Set<Int> = emptySet(),
    val unreadByFriend: Map<Int, Int> = emptyMap(),
    val hideOnlineStatus: Boolean = false,
    val activeDmFriend: PublicUserDto? = null,
    val dmMessages: List<DmMessageDto> = emptyList(),
    val dmFriendOnline: Boolean = false,
    val dmFriendTyping: Boolean = false,
    val dmBusy: Boolean = false,
    val voiceUploading: Boolean = false,
    val chatError: String? = null,

    // Admin local gate & Language
    val language: String = "ar",
    val adminUnlocked: Boolean = false,
    val adminPasswordSet: Boolean = false,
    val adminLockError: String? = null,
    val syncRepo: String = "",
    val syncBranch: String = "main",
    val hasGithubPat: Boolean = false,
    val syncBusy: Boolean = false,
    val syncStatusText: String = "",
    val syncLastAtText: String = "",
    val autoSyncEnabled: Boolean = false,
    val pendingSyncConflict: Boolean = false,
    val pendingRestoreJson: String? = null,
    val backupBusy: Boolean = false,
    val rollingBackups: List<RollingBackupEntry> = emptyList(),

    // Owner per-addon Profile & Lock button visibility overrides
    val profileButtonOverrides: Map<String, Boolean> = emptyMap(),

    // Global toast banner
    val toastMessage: String? = null,
)

