package io.github.bakil309275.alaisai.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.bakil309275.alaisai.core.database.dao.AddonPackageMetaDao
import io.github.bakil309275.alaisai.core.database.dao.CloudSourceDao
import io.github.bakil309275.alaisai.core.database.dao.DesktopDao
import io.github.bakil309275.alaisai.core.database.dao.LocalLogDao
import io.github.bakil309275.alaisai.core.database.dao.NoteDao
import io.github.bakil309275.alaisai.core.database.entity.AddonPackageMetaEntity
import io.github.bakil309275.alaisai.core.database.entity.CloudSourceEntity
import io.github.bakil309275.alaisai.core.database.entity.DesktopShortcutEntity
import io.github.bakil309275.alaisai.core.database.entity.LocalLogEntity
import io.github.bakil309275.alaisai.core.database.entity.NoteItemEntity
import io.github.bakil309275.alaisai.core.database.prefs.UserPreferencesDataStore
import io.github.bakil309275.alaisai.feature.addons.AddonPackageValidator
import io.github.bakil309275.alaisai.feature.addons.AddonProfileButtonPolicy
import io.github.bakil309275.alaisai.feature.addons.AddonStoreSaveResult
import io.github.bakil309275.alaisai.feature.addons.CustomDesktopAppHelper
import io.github.bakil309275.alaisai.feature.addons.FileAddonKvStore
import io.github.bakil309275.alaisai.feature.addons.LocalAddonPackageStore
import io.github.bakil309275.alaisai.feature.addons.QuickBrowserHelper
import io.github.bakil309275.alaisai.feature.addons.RepoCatalogPublishHelper
import io.github.bakil309275.alaisai.feature.addons.ValidatedAddonSandboxLauncher
import io.github.bakil309275.alaisai.feature.compat.CompatSandboxBundle
import io.github.bakil309275.alaisai.core.media.upload.FileSliceReader
import io.github.bakil309275.alaisai.core.media.upload.FileUploadCheckpointStore
import io.github.bakil309275.alaisai.core.media.upload.ResumableUploadEngine
import io.github.bakil309275.alaisai.core.media.upload.RetrofitChunkedUploadGateway
import io.github.bakil309275.alaisai.core.media.upload.UploadRequest
import io.github.bakil309275.alaisai.core.network.api.AlaisaiApi
import io.github.bakil309275.alaisai.core.network.api.AlaisaiCloudApi
import io.github.bakil309275.alaisai.core.network.api.CloudSyncFileDto
import io.github.bakil309275.alaisai.core.network.api.EcoApi
import io.github.bakil309275.alaisai.core.network.api.RemoteJsonClient
import io.github.bakil309275.alaisai.core.network.fcm.FcmTokenRegistrar
import io.github.bakil309275.alaisai.core.network.model.AddTrustedDeviceRequest
import io.github.bakil309275.alaisai.core.network.model.AuthProvidersResponse
import io.github.bakil309275.alaisai.core.network.model.CatalogAddonDto
import io.github.bakil309275.alaisai.core.network.model.CatalogIndexDto
import io.github.bakil309275.alaisai.core.network.model.ChallengeClaimRequest
import io.github.bakil309275.alaisai.core.network.model.ChallengePeekRequest
import io.github.bakil309275.alaisai.core.network.model.ChallengeSendRequest
import io.github.bakil309275.alaisai.core.network.model.ChallengeVerifyRequest
import io.github.bakil309275.alaisai.core.network.model.ChannelConfigDto
import io.github.bakil309275.alaisai.core.network.model.ClaudeAskRequest
import io.github.bakil309275.alaisai.core.network.model.ClaudeEscalateRequest
import io.github.bakil309275.alaisai.core.network.model.ClaudeMessageDto
import io.github.bakil309275.alaisai.core.network.model.CreateGroupRequest
import io.github.bakil309275.alaisai.core.network.model.DeleteAccountRequest
import io.github.bakil309275.alaisai.core.network.model.DeviceVerificationLogic
import io.github.bakil309275.alaisai.core.network.model.DmMessageDto
import io.github.bakil309275.alaisai.core.network.model.DmSendRequest
import io.github.bakil309275.alaisai.core.network.model.ForgotCheckRequest
import io.github.bakil309275.alaisai.core.network.model.ForgotInitRequest
import io.github.bakil309275.alaisai.core.network.model.ForgotResetInfoDto
import io.github.bakil309275.alaisai.core.network.model.ForgotResetRequest
import io.github.bakil309275.alaisai.core.network.model.ForgotSendRequest
import io.github.bakil309275.alaisai.core.network.model.Batch20ParityHelper
import io.github.bakil309275.alaisai.core.network.model.EcoContractRules
import io.github.bakil309275.alaisai.core.network.model.PersistedChallengeState
import io.github.bakil309275.alaisai.core.network.model.FollowOpRequest
import io.github.bakil309275.alaisai.core.network.model.FriendOpRequest
import io.github.bakil309275.alaisai.core.network.model.GroupDetailResponse
import io.github.bakil309275.alaisai.core.network.model.GroupOpRequest
import io.github.bakil309275.alaisai.core.network.model.GroupSummaryDto
import io.github.bakil309275.alaisai.core.network.model.GuardAnswerRequest
import io.github.bakil309275.alaisai.core.network.model.GuardPendingItemDto
import io.github.bakil309275.alaisai.core.network.model.HelloRequest
import io.github.bakil309275.alaisai.core.network.model.HelloResponse
import io.github.bakil309275.alaisai.core.network.model.InboxSendRequest
import io.github.bakil309275.alaisai.core.network.model.LoginChallengeDto
import io.github.bakil309275.alaisai.core.network.model.LoginRequest
import io.github.bakil309275.alaisai.core.network.model.MyActivityResponse
import io.github.bakil309275.alaisai.core.network.model.PublicProfileResponse
import io.github.bakil309275.alaisai.core.network.model.PublicUserDto
import io.github.bakil309275.alaisai.core.network.model.PulseRequest
import io.github.bakil309275.alaisai.core.network.model.RegisterRequest
import io.github.bakil309275.alaisai.core.network.model.SubAckRequest
import io.github.bakil309275.alaisai.core.network.model.SubMineResponse
import io.github.bakil309275.alaisai.core.network.model.SubRequestBody
import io.github.bakil309275.alaisai.core.network.model.TrustedDeviceDto
import io.github.bakil309275.alaisai.core.network.model.UpdateProfileRequest
import io.github.bakil309275.alaisai.core.network.model.UserPrivateDto
import io.github.bakil309275.alaisai.core.network.model.AlaisaiErrorFormatter
import io.github.bakil309275.alaisai.core.network.model.OwnerAccessHelper
import io.github.bakil309275.alaisai.core.network.model.VerifyEmailRequest
import io.github.bakil309275.alaisai.core.security.AlaisaiCryptoEngine
import io.github.bakil309275.alaisai.core.security.BackupEnvelopeV2
import io.github.bakil309275.alaisai.core.security.SecureSessionStore
import io.github.bakil309275.alaisai.feature.sync.BackupPayloadKind
import io.github.bakil309275.alaisai.feature.sync.EncryptedGitHubSyncEngine
import io.github.bakil309275.alaisai.feature.sync.GitFlashCommitEntry
import io.github.bakil309275.alaisai.feature.sync.GitFlashEngine
import io.github.bakil309275.alaisai.feature.sync.GitFlashRepoRef
import io.github.bakil309275.alaisai.feature.sync.GitHubApiSupport
import io.github.bakil309275.alaisai.feature.sync.GitHubSyncConfig
import io.github.bakil309275.alaisai.feature.sync.LocalSyncMeta
import io.github.bakil309275.alaisai.feature.sync.MirrorAddonFile
import io.github.bakil309275.alaisai.feature.sync.MirrorLocalAddon
import io.github.bakil309275.alaisai.feature.sync.OkHttpGitHubHttpTransport
import io.github.bakil309275.alaisai.feature.sync.RollingBackupEntry
import io.github.bakil309275.alaisai.feature.sync.RollingBackupSaveResult
import io.github.bakil309275.alaisai.feature.sync.RollingBackupStore
import io.github.bakil309275.alaisai.feature.sync.SyncConfigHelper
import io.github.bakil309275.alaisai.feature.sync.SyncException
import io.github.bakil309275.alaisai.feature.sync.SyncPushOutcome
import io.github.bakil309275.alaisai.feature.sync.cloud.AlaisaiCloudProvider
import io.github.bakil309275.alaisai.feature.sync.cloud.AndroidSafDocumentFileSystem
import io.github.bakil309275.alaisai.feature.sync.cloud.BrowsableCloudProvider
import io.github.bakil309275.alaisai.feature.sync.cloud.CloudSecurityPolicy
import io.github.bakil309275.alaisai.feature.sync.cloud.CloudStorageItem
import io.github.bakil309275.alaisai.AlaisaiApp
import io.github.bakil309275.alaisai.core.network.model.GoogleAuthContractHelper
import io.github.bakil309275.alaisai.core.security.update.NativeUpdateState
import io.github.bakil309275.alaisai.core.security.update.UpdateCheckOutcome
import io.github.bakil309275.alaisai.feature.sync.cloud.GoogleDriveCloudProvider
import io.github.bakil309275.alaisai.feature.sync.cloud.GoogleDrivePkceAuth
import io.github.bakil309275.alaisai.feature.sync.cloud.GoogleDrivePkceSession
import io.github.bakil309275.alaisai.feature.sync.cloud.GoogleDriveTokenProvider
import io.github.bakil309275.alaisai.feature.sync.cloud.GoogleDriveTokenState
import io.github.bakil309275.alaisai.feature.sync.cloud.OkHttpCloudHttpTransport
import io.github.bakil309275.alaisai.feature.sync.cloud.RetrofitAlaisaiCloudTransport
import io.github.bakil309275.alaisai.feature.sync.cloud.SafFolderCloudProvider
import io.github.bakil309275.alaisai.feature.sync.cloud.WebDavCloudProvider
import io.github.bakil309275.alaisai.feature.sync.cloud.WebDavConfig
import io.github.bakil309275.alaisai.feature.sync.work.WorkManagerSyncScheduler
import io.github.bakil309275.alaisai.fcm.AlaisaiFirebaseMessagingService
import io.github.bakil309275.alaisai.fcm.DeviceApprovalBus
import io.github.bakil309275.alaisai.fcm.DeviceApprovalEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import android.util.Base64
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.inject.Inject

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

@HiltViewModel
class AlaisaiWorkspaceViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: AlaisaiApi,
    private val ecoApi: EcoApi,
    private val cloudApi: AlaisaiCloudApi,
    private val remoteJsonClient: RemoteJsonClient,
    private val fcmTokenRegistrar: FcmTokenRegistrar,
    private val sessionStore: SecureSessionStore,
    private val preferencesDataStore: UserPreferencesDataStore,
    private val desktopDao: DesktopDao,
    private val noteDao: NoteDao,
    private val logDao: LocalLogDao,
    private val cloudSourceDao: CloudSourceDao,
    private val addonPackageMetaDao: AddonPackageMetaDao,
    private val json: Json,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val localAddonPackageStore by lazy {
        LocalAddonPackageStore(File(context.filesDir, "addon_packages"))
    }
    private val fileAddonKvStore by lazy {
        FileAddonKvStore(File(context.filesDir, "compat_kv"))
    }
    private val syncMetaFile by lazy {
        File(context.filesDir, "sync_state.json")
    }
    private val _uploadProgressStore by lazy {
        io.github.bakil309275.alaisai.feature.sync.UploadProgressStore(File(context.filesDir, "upload_progress.json"))
    }
    private val githubSyncEngine by lazy {
        EncryptedGitHubSyncEngine(OkHttpGitHubHttpTransport())
    }
    private val syncScheduler by lazy {
        WorkManagerSyncScheduler(context)
    }
    private val rollingBackupStore by lazy {
        RollingBackupStore(File(context.filesDir, "rolling_backups"))
    }
    private val cloudHttpTransport by lazy {
        OkHttpCloudHttpTransport()
    }

    private fun formatSyncTime(ms: Long): String {
        if (ms <= 0L) return ""
        return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(ms))
    }

    private val initialSyncMeta = SyncConfigHelper.loadSyncMeta(File(context.filesDir, "sync_state.json"))

    private val _uiState = MutableStateFlow(
        WorkspaceUiState(
            autoSyncEnabled = initialSyncMeta.autoSyncEnabled,
            syncLastAtText = formatSyncTime(initialSyncMeta.lastSyncMs),
            cloudBrowserPath = savedStateHandle.get<String>(KEY_CLOUD_BROWSER_PATH).orEmpty(),
            profileButtonOverrides = AddonProfileButtonPolicy.loadOverrides(context.filesDir),
        ),
    )
    val uiState: StateFlow<WorkspaceUiState> = _uiState.asStateFlow()

    companion object {
        private const val KEY_CLOUD_BROWSER_PATH = "workspace_cloud_browser_path"
        private const val KEY_CLOUD_BROWSER_SOURCE_ID = "workspace_cloud_browser_source_id"
    }

    private val connectivityManager: ConnectivityManager? =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            checkHealthAndHello()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            val hasInternet = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            if (hasInternet && !_uiState.value.online && !_uiState.value.connecting) {
                checkHealthAndHello()
            }
        }

        override fun onLost(network: Network) {
            if (!hasActiveNetwork()) {
                _uiState.update {
                    it.copy(
                        online = false,
                        connecting = false,
                        serverHealthText = "غير متصل — الوضع المحلي نشط",
                    )
                }
            } else {
                checkHealthAndHello()
            }
        }
    }

    private var challengePollJob: Job? = null
    private var forgotPollJob: Job? = null

    init {
        loadBundledAssets()
        observeRoom()
        runCatching { connectivityManager?.registerDefaultNetworkCallback(networkCallback) }
        refreshRollingBackups()
        viewModelScope.launch {
            sessionStore.awaitHydrated()
            _uiState.update {
                it.copy(
                    hasOwnerKey = !sessionStore.getOwnerKey().isNullOrBlank(),
                    hasCloudKey = !sessionStore.getCloudKey().isNullOrBlank(),
                    googleDriveConnected = loadGoogleDriveTokens()?.isConnected == true,
                    googleDriveClientId = loadGoogleDriveTokens()?.clientId.orEmpty(),
                    adminPasswordSet = sessionStore.isAdminPasswordSet(),
                    adminUnlocked = sessionStore.isAdminSessionActive(),
                    syncRepo = sessionStore.getSyncRepo(),
                    syncBranch = sessionStore.getSyncBranch(),
                    hasGithubPat = !sessionStore.getGithubPat().isNullOrBlank(),
                )
            }
            restoreCachedUser()
            restorePendingChallenge()
            restoreCloudBrowserFromSavedState()
            refreshAllOnline()
        }
        viewModelScope.launch {
            OAuthRedirectBus.redirects.collect { callbackUri ->
                handleGoogleDriveOAuthRedirect(callbackUri)
            }
        }
    }

    private suspend fun restoreCloudBrowserFromSavedState() {
        val savedSourceId = savedStateHandle.get<Long>(KEY_CLOUD_BROWSER_SOURCE_ID) ?: return
        val savedPath = savedStateHandle.get<String>(KEY_CLOUD_BROWSER_PATH).orEmpty()
        val matched = cloudSourceDao.getAll().firstOrNull { it.id == savedSourceId } ?: return
        refreshCloudBrowser(source = matched, subPath = savedPath)
    }

    private fun hasActiveNetwork(): Boolean {
        val cm = connectivityManager ?: return true
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    override fun onCleared() {
        challengePollJob?.cancel()
        forgotPollJob?.cancel()
        runCatching { connectivityManager?.unregisterNetworkCallback(networkCallback) }
        super.onCleared()
    }

    private var claudeKbEntries: List<ClaudeKbEntry> = emptyList()

    private fun loadBundledAssets() {
        viewModelScope.launch {
            val catalog = withContext(Dispatchers.IO) {
                runCatching {
                    val txt = context.assets.open("catalog_index.json").bufferedReader().use { it.readText() }
                    json.decodeFromString<CatalogIndexDto>(txt).addons
                }.getOrDefault(emptyList())
            }
            val channel = withContext(Dispatchers.IO) {
                runCatching {
                    val txt = context.assets.open("channel_default.json").bufferedReader().use { it.readText() }
                    json.decodeFromString<ChannelConfigDto>(txt)
                }.getOrDefault(ChannelConfigDto())
            }
            val persona = withContext(Dispatchers.IO) {
                runCatching {
                    val txt = context.assets.open("claude_persona.json").bufferedReader().use { it.readText() }
                    json.decodeFromString<ClaudePersonaDto>(txt)
                }.getOrDefault(ClaudePersonaDto())
            }
            val kb = withContext(Dispatchers.IO) {
                runCatching {
                    val txt = context.assets.open("claude_kb.json").bufferedReader().use { it.readText() }
                    json.decodeFromString<ClaudeKbFile>(txt).items
                }.getOrDefault(emptyList())
            }
            claudeKbEntries = kb
            _uiState.update { state ->
                val greet = if (state.user != null) {
                    persona.greet.replace("{name}", state.user.name.ifBlank { "صديقي" })
                } else {
                    persona.greetAnon
                }
                state.copy(
                    catalog = state.catalog.ifEmpty { catalog },
                    channel = if (state.channel.items.isEmpty()) channel else state.channel,
                    claudePersona = persona,
                    claudeMessages = state.claudeMessages.ifEmpty { listOf(ClaudeChatEntry(fromUser = false, text = greet)) },
                )
            }
        }
    }

    private fun observeRoom() {
        viewModelScope.launch {
            desktopDao.observeAll().collect { items ->
                _uiState.update { it.copy(shortcuts = items) }
            }
        }
        viewModelScope.launch {
            noteDao.observeAll().collect { items ->
                _uiState.update { it.copy(notes = items) }
            }
        }
        viewModelScope.launch {
            logDao.observeAll().collect { items ->
                _uiState.update { it.copy(logs = items) }
            }
        }
        viewModelScope.launch {
            cloudSourceDao.observeAll().collect { items ->
                _uiState.update { it.copy(cloudSources = items) }
            }
        }
        viewModelScope.launch {
            preferencesDataStore.preferencesFlow.collect { prefs ->
                _uiState.update {
                    it.copy(
                        hideOnlineStatus = prefs.hideOnlineStatus,
                        language = prefs.language,
                    )
                }
            }
        }
        // Desktop starts clean (matching `src/main.js` renderStart()): users install real addons
        // in 1 tap from the welcome `.start-card` or the Addons Store.
    }

    private fun restoreCachedUser() {
        val raw = sessionStore.getCachedUserJson() ?: return
        runCatching { json.decodeFromString<UserPrivateDto>(raw) }
            .onSuccess { user -> _uiState.update { it.copy(user = user) } }
    }

    private fun saveUser(user: UserPrivateDto?) {
        sessionStore.setCachedUserJson(user?.let { json.encodeToString(it) })
        _uiState.update {
            it.copy(
                user = user,
                hasOwnerKey = !sessionStore.getOwnerKey().isNullOrBlank(),
            )
        }
    }

    fun logEvent(level: String, source: String, message: String) {
        viewModelScope.launch {
            logDao.insert(LocalLogEntity(level = level, source = source, message = message.take(400)))
        }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun clearAuthNotice() {
        _uiState.update { it.copy(authNotice = null) }
    }

    fun clearAuthError() {
        _uiState.update { it.copy(authError = null) }
    }

    fun showMessage(msg: String) {
        toast(msg.take(240))
    }

    private fun toast(msg: String) {
        _uiState.update { it.copy(toastMessage = msg) }
    }

    fun refreshOwnerStatus() {
        _uiState.update { it.copy(hasOwnerKey = !sessionStore.getOwnerKey().isNullOrBlank()) }
    }

    /**
     * Verifies the provided owner key against `/v1/admin/stats` before persisting it
     * or enabling any owner-only UI surface.
     */
    fun verifyAndSaveOwnerKey(rawKey: String, onResult: (Result<Unit>) -> Unit) {
        val clean = OwnerAccessHelper.normalizeOwnerKey(rawKey)
        if (!OwnerAccessHelper.isOwnerKeyLengthValid(clean)) {
            onResult(Result.failure(IllegalArgumentException("مفتاح المالك يجب أن لا يقل عن 16 حرفاً")))
            return
        }
        viewModelScope.launch {
            runCatching {
                api.getAdminStats("Bearer $clean")
            }.onSuccess {
                val persisted = sessionStore.setOwnerKeyAndPersist(clean)
                _uiState.update { it.copy(hasOwnerKey = true) }
                launch { fcmTokenRegistrar.registerOwnerToken(clean) }
                toast(
                    if (persisted) {
                        "تم التحقق من صلاحيات المالك بنجاح ✅"
                    } else {
                        "تم التحقق مؤقتاً — تعذّر الحفظ المشفّر لمفتاح المالك حالياً"
                    },
                )
                onResult(Result.success(Unit))
            }.onFailure { err ->
                val unauthorized = err is retrofit2.HttpException &&
                    OwnerAccessHelper.isOwnerUnauthorizedHttp(err.code())
                val msg = if (unauthorized) {
                    "مفتاح المالك غير صحيح أو غير مصرّح به."
                } else {
                    "تعذّر التحقق من مفتاح المالك مع الخادم — تحقّق من الاتصال والمفتاح."
                }
                onResult(Result.failure(IllegalStateException(msg)))
            }
        }
    }

    fun refreshAllOnline() {
        checkHealthAndHello()
        refreshChannel()
        refreshCatalog()
        fetchProviders()
        if (!sessionStore.getUserToken().isNullOrBlank()) {
            refreshMe()
            refreshWalletBalance()
            refreshFriends()
            loadGroups()
            refreshPendingGuardChallenges()
        }
    }

    fun refreshWalletBalance() {
        if (sessionStore.getUserToken().isNullOrBlank()) {
            _uiState.update { it.copy(walletBalance = null) }
            return
        }
        viewModelScope.launch {
            runCatching { ecoApi.getMe().bal }
                .onSuccess { bal -> _uiState.update { it.copy(walletBalance = bal) } }
        }
    }

    fun updateWalletBalance(newBalance: Double) {
        _uiState.update { it.copy(walletBalance = newBalance.coerceAtLeast(0.0)) }
    }

    fun checkHealthAndHello() {
        viewModelScope.launch {
            _uiState.update { it.copy(connecting = true) }
            val healthResult = runCatching { api.health() }
            healthResult.onSuccess { health ->
                val ok = health.ok
                _uiState.update {
                    it.copy(
                        online = ok,
                        connecting = false,
                        serverHealthText = if (ok) "متصل بخادم العيسائي برو" else "الخادم متوقف مؤقتاً",
                    )
                }
                if (ok) {
                    runCatching {
                        api.hello(
                            HelloRequest(did = sessionStore.getOrCreateDeviceId(), ver = "2.33.2-native"),
                        )
                    }.onSuccess { hello ->
                        _uiState.update { it.copy(audience = hello) }
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        online = false,
                        connecting = false,
                        serverHealthText = "غير متصل — الوضع المحلي نشط",
                    )
                }
                logEvent("WARN", "net", "تعذّر الوصول للخادم: ${err.message ?: "offline"}")
            }
        }
    }

    fun runDeepDiagnostics() {
        viewModelScope.launch {
            _uiState.update { it.copy(diagnosticsLoading = true) }
            runCatching {
                val deep = api.health(deep = "1")
                val hello = runCatching {
                    api.hello(HelloRequest(did = sessionStore.getOrCreateDeviceId(), ver = "2.33.2-native"))
                }.getOrNull()
                buildString {
                    appendLine("حالة الخادم: ${if (deep.ok) "سليم ✅" else "مشكلة ⚠️"}")
                    deep.db?.let { appendLine("قاعدة البيانات: ${if (it) "سليمة ✅" else "غير متاحة ⚠️"}") }
                    (deep.k ?: deep.kind)?.let { appendLine("التصنيف: $it") }
                    (deep.msg ?: deep.m)?.let { appendLine("التفاصيل: $it") }
                    if (hello != null) {
                        appendLine("المستخدمون المسجّلون: ${hello.users}")
                        appendLine("الأجهزة المسجّلة: ${hello.devices}")
                        appendLine("المتصلون حالياً: ${hello.online}")
                    }
                }
            }.onSuccess { report ->
                _uiState.update { it.copy(diagnosticsLoading = false, diagnosticsText = report, online = true) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        diagnosticsLoading = false,
                        diagnosticsText = "تعذّر إتمام الفحص: ${err.message ?: "لا يوجد اتصال"}",
                    )
                }
            }
        }
    }

    fun refreshChannel() {
        viewModelScope.launch {
            _uiState.update { it.copy(channelLoading = true) }
            runCatching {
                val raw = remoteJsonClient.fetchText(RemoteJsonClient.CHANNEL_URL)
                json.decodeFromString<ChannelConfigDto>(raw)
            }.onSuccess { cfg ->
                _uiState.update { it.copy(channel = cfg, channelLoading = false) }
            }.onFailure {
                _uiState.update { it.copy(channelLoading = false) }
            }
        }
    }

    fun refreshCatalog() {
        viewModelScope.launch {
            _uiState.update { it.copy(catalogLoading = true) }
            val merged = withContext(Dispatchers.IO) {
                val byId = LinkedHashMap<String, CatalogAddonDto>()
                val primaryRaw = runCatching { remoteJsonClient.fetchText(RemoteJsonClient.CATALOG_URL) }.getOrNull()
                if (!primaryRaw.isNullOrBlank()) {
                    runCatching { json.decodeFromString<CatalogIndexDto>(primaryRaw).addons }
                        .getOrDefault(emptyList())
                        .forEach { byId[it.id] = it }
                }
                val parsedRepo = SyncConfigHelper.parseOwnerRepo(sessionStore.getSyncRepo())
                if (parsedRepo != null) {
                    val (owner, repo) = parsedRepo
                    val branch = sessionStore.getSyncBranch().ifBlank { "main" }
                    val repoRawUrl = "https://raw.githubusercontent.com/$owner/$repo/$branch/catalog/index.json"
                    val repoRaw = runCatching { remoteJsonClient.fetchText(repoRawUrl) }.getOrNull()
                    if (!repoRaw.isNullOrBlank()) {
                        runCatching { json.decodeFromString<CatalogIndexDto>(repoRaw).addons }
                            .getOrDefault(emptyList())
                            .forEach { dto ->
                                val existing = byId[dto.id]
                                if (existing == null || RepoCatalogPublishHelper.compareSemver(dto.version, existing.version) >= 0) {
                                    byId[dto.id] = dto
                                }
                            }
                    }
                }
                byId.values.toList()
            }
            if (merged.isNotEmpty()) {
                val installed = _uiState.value.shortcuts.associateBy { it.id }
                val updatesCount = merged.count { dto ->
                    val inst = installed[dto.id]
                    inst != null && RepoCatalogPublishHelper.compareSemver(dto.version, inst.version) > 0
                }
                _uiState.update { it.copy(catalog = merged, catalogLoading = false) }
                if (updatesCount > 0) {
                    toast("يتوفر تحديث لـ $updatesCount إضافة في المتجر ⬆")
                }
            } else {
                _uiState.update { it.copy(catalogLoading = false) }
            }
        }
    }

    // ----- Desktop & Addon Store -----

    private fun resolveRemoteAddonUrls(relFile: String): List<String> {
        val clean = relFile.trim().removePrefix("/")
        if (clean.contains("..") || clean.contains('\\') || !clean.startsWith("addons/")) return emptyList()
        val urls = mutableListOf<String>()
        val parsedRepo = SyncConfigHelper.parseOwnerRepo(sessionStore.getSyncRepo())
        if (parsedRepo != null) {
            val (owner, repo) = parsedRepo
            val branch = sessionStore.getSyncBranch().ifBlank { "main" }
            urls.add("https://raw.githubusercontent.com/$owner/$repo/$branch/catalog/$clean")
        }
        urls.add("https://bakil309275-cell.github.io/Alaisai_OS_Pro/catalog/$clean")
        return urls.distinct()
    }

    fun installCatalogAddon(addon: CatalogAddonDto) {
        viewModelScope.launch {
            val savedResult = withContext(Dispatchers.IO) {
                val bundledAttempt = if (LocalAddonPackageStore.isSafeBundledAssetPath(addon.file)) {
                    runCatching {
                        val bytes = context.assets.open(addon.file).use { input ->
                            readStreamWithLimit(input, MAX_ADDON_IMPORT_BYTES)
                        }
                        val rawJson = bytes.toString(Charsets.UTF_8)
                        localAddonPackageStore.saveValidated(
                            rawJson = rawJson,
                            expectedSha256 = addon.sha256,
                            rawBytesForHash = bytes,
                        )
                    }.getOrNull()
                } else {
                    null
                }
                if (bundledAttempt is AddonStoreSaveResult.Saved || bundledAttempt is AddonStoreSaveResult.Rejected) {
                    return@withContext bundledAttempt
                }
                // Remote fetch fallback for newly published owner add-ons or store updates
                for (url in resolveRemoteAddonUrls(addon.file)) {
                    val fetchedRaw = runCatching { remoteJsonClient.fetchText(url) }.getOrNull() ?: continue
                    val bytes = fetchedRaw.toByteArray(Charsets.UTF_8)
                    val res = localAddonPackageStore.saveValidated(
                        rawJson = fetchedRaw,
                        expectedSha256 = addon.sha256,
                        rawBytesForHash = bytes,
                    )
                    if (res is AddonStoreSaveResult.Saved || res is AddonStoreSaveResult.Rejected) {
                        return@withContext res
                    }
                }
                null
            }

            if (savedResult is AddonStoreSaveResult.Rejected) {
                logEvent("WARN", "store", "رُفضت إضافة ${addon.name}: ${savedResult.reasonCode}")
                toast(savedResult.messageAr)
                return@launch
            }

            val savedPkg = (savedResult as? AddonStoreSaveResult.Saved)?.pkg
            val fileSha = (savedResult as? AddonStoreSaveResult.Saved)?.fileSha256 ?: addon.sha256
            val storageRelPath = (savedResult as? AddonStoreSaveResult.Saved)?.storageRelPath.orEmpty()
            val existingShortcut = _uiState.value.shortcuts.firstOrNull { it.id == (savedPkg?.id ?: addon.id) }
            val nextOrder = existingShortcut?.sortOrder ?: ((_uiState.value.shortcuts.maxOfOrNull { it.sortOrder } ?: 0) + 1)
            val finalId = savedPkg?.id ?: addon.id
            val finalName = savedPkg?.manifest?.name?.ifBlank { addon.name } ?: addon.name.ifBlank { addon.id }
            val finalIcon = savedPkg?.manifest?.icon?.ifBlank { addon.icon } ?: addon.icon.ifBlank { "🧩" }
            val finalVer = savedPkg?.manifest?.version?.ifBlank { addon.version } ?: addon.version
            val finalDesc = savedPkg?.manifest?.description?.ifBlank { addon.description } ?: addon.description

            if (savedPkg != null) {
                addonPackageMetaDao.upsert(
                    AddonPackageMetaEntity(
                        addonId = savedPkg.id,
                        name = finalName,
                        icon = finalIcon,
                        version = finalVer,
                        description = finalDesc,
                        author = savedPkg.manifest.author.ifBlank { addon.author },
                        source = "catalog",
                        fileCount = savedPkg.files.size,
                        totalChars = savedPkg.totalChars,
                        sha256 = fileSha,
                        storageDirRelPath = storageRelPath,
                    ),
                )
            }

            desktopDao.upsert(
                DesktopShortcutEntity(
                    id = finalId,
                    name = finalName,
                    icon = finalIcon,
                    kind = "addon",
                    target = if (savedPkg != null) storageRelPath else addon.file,
                    version = finalVer,
                    description = finalDesc,
                    sha256 = fileSha,
                    sortOrder = nextOrder,
                ),
            )
            logEvent("INFO", "store", "تم تثبيت/تحديث إضافة (تحقّق SHA-256): $finalName v$finalVer")
            toast(
                when {
                    savedPkg != null && existingShortcut != null -> "تم تحديث «$finalName» إلى v$finalVer ✅"
                    savedPkg != null -> "تم التحقق وتثبيت «$finalName» على سطح المكتب"
                    else -> "تمت إضافة «$finalName» إلى سطح المكتب"
                },
            )
        }
    }

    fun setAddonProfileButtonVisible(addonKey: String, enabled: Boolean) {
        val next = AddonProfileButtonPolicy.withOverride(_uiState.value.profileButtonOverrides, addonKey, enabled)
        _uiState.update { it.copy(profileButtonOverrides = next) }
        viewModelScope.launch(Dispatchers.IO) {
            AddonProfileButtonPolicy.saveOverrides(context.filesDir, next)
        }
        toast(if (enabled) "تم إظهار زر الملف الشخصي لهذه الإضافة" else "تم إخفاء زر الملف الشخصي لهذه الإضافة")
    }

    fun addOrUpdateCustomApp(
        existingId: String?,
        name: String,
        icon: String,
        type: String,
        content: String,
    ): String? {
        val existing = existingId?.let { id -> _uiState.value.shortcuts.firstOrNull { it.id == id } }
        val isExistingAddon = existing?.kind == CustomDesktopAppHelper.TYPE_ADDON
        val err = CustomDesktopAppHelper.validate(
            name = name,
            type = type,
            content = content,
            isExistingAddon = isExistingAddon,
        )
        if (err != null) return err

        val cleanName = name.trim().take(CustomDesktopAppHelper.MAX_NAME_LEN)
        val cleanIcon = icon.trim().take(CustomDesktopAppHelper.MAX_ICON_LEN).ifEmpty { "📦" }
        val normalizedType = type.trim().lowercase(Locale.US)
        val cleanTarget = when {
            isExistingAddon -> existing!!.target
            normalizedType == CustomDesktopAppHelper.TYPE_URL -> CustomDesktopAppHelper.normalizeUrl(content).orEmpty()
            normalizedType == CustomDesktopAppHelper.TYPE_NOTES -> ""
            else -> content
        }
        viewModelScope.launch {
            if (existing != null) {
                desktopDao.upsert(
                    existing.copy(
                        name = cleanName,
                        icon = cleanIcon,
                        kind = if (isExistingAddon) existing.kind else normalizedType,
                        target = cleanTarget,
                    ),
                )
                toast("تم تحديث «$cleanName» ✅")
            } else {
                val nextOrder = (_uiState.value.shortcuts.maxOfOrNull { it.sortOrder } ?: 0) + 1
                val newId = "app_${System.currentTimeMillis()}"
                desktopDao.upsert(
                    DesktopShortcutEntity(
                        id = newId,
                        name = cleanName,
                        icon = cleanIcon,
                        kind = normalizedType,
                        target = cleanTarget,
                        version = "1.0.0",
                        description = CustomDesktopAppHelper.typeLabel(normalizedType),
                        sortOrder = nextOrder,
                    ),
                )
                toast("تمت إضافة «$cleanName» ✅")
            }
        }
        return null
    }

    fun importAddonPackageFromUri(uri: Uri) {
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val input = context.contentResolver.openInputStream(uri)
                        ?: return@runCatching AddonStoreSaveResult.Rejected(
                            reasonCode = "stream-unavailable",
                            messageAr = "تعذّر قراءة الملف المحدد",
                        )
                    val bytes = input.use { readStreamWithLimit(it, MAX_ADDON_IMPORT_BYTES) }
                    val rawJson = bytes.toString(Charsets.UTF_8)
                    localAddonPackageStore.saveValidated(
                        rawJson = rawJson,
                        expectedSha256 = null,
                        rawBytesForHash = bytes,
                    )
                }.getOrElse { err ->
                    AddonStoreSaveResult.Rejected(
                        reasonCode = err.message ?: "import-failed",
                        messageAr = if (err.message == "addon-file-too-large") {
                            "حجم الملف يتجاوز الحد الأقصى الآمن للحزم"
                        } else {
                            "تعذّر استيراد الحزمة المحددة"
                        },
                    )
                }
            }

            when (outcome) {
                is AddonStoreSaveResult.Rejected -> {
                    logEvent("WARN", "store", "فشل استيراد حزمة: ${outcome.reasonCode}")
                    toast(outcome.messageAr)
                }

                is AddonStoreSaveResult.Saved -> {
                    val pkg = outcome.pkg
                    val nextOrder = (_uiState.value.shortcuts.maxOfOrNull { it.sortOrder } ?: 0) + 1
                    addonPackageMetaDao.upsert(
                        AddonPackageMetaEntity(
                            addonId = pkg.id,
                            name = pkg.manifest.name,
                            icon = pkg.manifest.icon,
                            version = pkg.manifest.version,
                            description = pkg.manifest.description,
                            author = pkg.manifest.author,
                            source = "import",
                            fileCount = pkg.files.size,
                            totalChars = pkg.totalChars,
                            sha256 = outcome.fileSha256,
                            storageDirRelPath = outcome.storageRelPath,
                        ),
                    )
                    desktopDao.upsert(
                        DesktopShortcutEntity(
                            id = pkg.id,
                            name = pkg.manifest.name,
                            icon = pkg.manifest.icon,
                            kind = "addon",
                            target = outcome.storageRelPath,
                            version = pkg.manifest.version,
                            description = pkg.manifest.description,
                            sha256 = outcome.fileSha256,
                            sortOrder = nextOrder,
                        ),
                    )
                    logEvent("INFO", "store", "تم استيراد والتحقق من حزمة: ${pkg.manifest.name}")
                    toast("تم استيراد والتحقق من «${pkg.manifest.name}» بنجاح")
                }
            }
        }
    }

    suspend fun loadAddonSandboxBundle(addon: DesktopShortcutEntity): Result<CompatSandboxBundle> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (addon.kind == CustomDesktopAppHelper.TYPE_HTML) {
                    val pkgJson = CustomDesktopAppHelper.buildHtmlAddonPackageJson(
                        id = addon.id,
                        name = addon.name,
                        icon = addon.icon,
                        htmlContent = addon.target,
                        version = addon.version,
                        description = addon.description,
                    )
                    return@runCatching ValidatedAddonSandboxLauncher.fromRawJson(pkgJson)
                }
                if (localAddonPackageStore.exists(addon.id)) {
                    return@runCatching localAddonPackageStore.loadVerifiedBundle(addon.id)
                }
                val assetRelPath = when {
                    LocalAddonPackageStore.isSafeBundledAssetPath(addon.target) -> addon.target
                    else -> _uiState.value.catalog
                        .firstOrNull { it.id == addon.id || it.name == addon.name }
                        ?.file
                        ?.takeIf { LocalAddonPackageStore.isSafeBundledAssetPath(it) }
                } ?: throw SecurityException("addon-package-not-installed")

                val expectedSha = addon.sha256.ifBlank {
                    _uiState.value.catalog
                        .firstOrNull { it.id == addon.id || it.name == addon.name }
                        ?.sha256
                        .orEmpty()
                }
                val rawBytesAndJson: Pair<ByteArray, String> = runCatching {
                    val bytes = context.assets.open(assetRelPath).use { input ->
                        readStreamWithLimit(input, MAX_ADDON_IMPORT_BYTES)
                    }
                    bytes to bytes.toString(Charsets.UTF_8)
                }.getOrElse {
                    var fetched: Pair<ByteArray, String>? = null
                    for (url in resolveRemoteAddonUrls(assetRelPath)) {
                        val txt = runCatching { remoteJsonClient.fetchText(url) }.getOrNull() ?: continue
                        fetched = txt.toByteArray(Charsets.UTF_8) to txt
                        break
                    }
                    fetched ?: throw SecurityException("addon-package-not-installed")
                }
                when (
                    val saved = localAddonPackageStore.saveValidated(
                        rawJson = rawBytesAndJson.second,
                        expectedSha256 = expectedSha,
                        rawBytesForHash = rawBytesAndJson.first,
                    )
                ) {
                    is AddonStoreSaveResult.Rejected -> throw SecurityException(saved.reasonCode)
                    is AddonStoreSaveResult.Saved -> {
                        addonPackageMetaDao.upsert(
                            AddonPackageMetaEntity(
                                addonId = saved.pkg.id,
                                name = saved.pkg.manifest.name,
                                icon = saved.pkg.manifest.icon,
                                version = saved.pkg.manifest.version,
                                description = saved.pkg.manifest.description,
                                author = saved.pkg.manifest.author,
                                source = "catalog",
                                fileCount = saved.pkg.files.size,
                                totalChars = saved.pkg.totalChars,
                                sha256 = saved.fileSha256,
                                storageDirRelPath = saved.storageRelPath,
                            ),
                        )
                        localAddonPackageStore.loadVerifiedBundle(saved.pkg.id)
                    }
                }
            }
        }

    fun removeShortcut(id: String) {
        viewModelScope.launch {
            desktopDao.deleteById(id)
            withContext(Dispatchers.IO) {
                runCatching { localAddonPackageStore.remove(id) }
                runCatching { fileAddonKvStore.clear("addon:$id") }
                runCatching { addonPackageMetaDao.deleteById(id) }
            }
            logEvent("INFO", "desktop", "تمت إزالة الاختصار وبياناته المعزولة: $id")
            toast("تم الحذف من سطح المكتب")
        }
    }

    private fun readStreamWithLimit(
        input: java.io.InputStream,
        maxBytes: Int,
        tooLargeException: () -> Throwable = { SecurityException("addon-file-too-large") },
    ): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw tooLargeException()
            }
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private companion object {
        const val MAX_ADDON_IMPORT_BYTES = AddonPackageValidator.MAX_RAW_JSON_CHARS
        const val MAX_BROWSER_FILE_BYTES = 50 * 1024 * 1024
    }

    fun addCustomShortcut(name: String, icon: String, targetUrl: String) {
        val cleanName = name.trim()
        val cleanUrl = targetUrl.trim()
        if (cleanName.isEmpty()) return
        if (cleanUrl.isNotEmpty() && !cleanUrl.startsWith("https://")) {
            toast("الروابط الخارجية يجب أن تبدأ بـ https://")
            return
        }
        viewModelScope.launch {
            val nextOrder = (_uiState.value.shortcuts.maxOfOrNull { it.sortOrder } ?: 0) + 1
            desktopDao.upsert(
                DesktopShortcutEntity(
                    id = "custom_${System.currentTimeMillis()}",
                    name = cleanName,
                    icon = icon.trim().ifBlank { "🌐" },
                    kind = "url",
                    target = cleanUrl,
                    version = "1.0",
                    description = "اختصار مخصّص",
                    sortOrder = nextOrder,
                ),
            )
            toast("تمت إضافة «$cleanName»")
        }
    }

    fun moveShortcut(id: String, direction: Int) {
        viewModelScope.launch {
            val list = desktopDao.getAll().toMutableList()
            val index = list.indexOfFirst { it.id == id }
            val target = index + direction
            if (index < 0 || target !in list.indices) return@launch
            val item = list.removeAt(index)
            list.add(target, item)
            val updated = list.mapIndexed { idx, entry -> entry.copy(sortOrder = idx) }
            desktopDao.upsertAll(updated)
        }
    }

    // ----- Native Notes App -----

    fun saveNote(id: Long = 0L, title: String, body: String, pinned: Boolean = false) {
        if (title.isBlank() && body.isBlank()) return
        viewModelScope.launch {
            noteDao.upsert(
                NoteItemEntity(
                    id = id,
                    title = title.trim().ifBlank { "ملاحظة بدون عنوان" },
                    body = body.trim(),
                    pinned = pinned,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
            toast("تم حفظ الملاحظة")
        }
    }

    fun toggleNotePin(note: NoteItemEntity) {
        viewModelScope.launch {
            noteDao.upsert(note.copy(pinned = !note.pinned, updatedAt = System.currentTimeMillis()))
        }
    }

    fun deleteNote(id: Long) {
        viewModelScope.launch {
            noteDao.deleteById(id)
            toast("تم حذف الملاحظة")
        }
    }

    // ----- Claude Assistant -----

    fun askClaude(question: String) {
        val clean = question.trim()
        if (clean.isEmpty()) return
        val history = _uiState.value.claudeMessages.takeLast(4).map {
            ClaudeMessageDto(r = if (it.fromUser) "u" else "a", t = it.text.take(400))
        }
        _uiState.update {
            it.copy(
                claudeBusy = true,
                claudeMessages = it.claudeMessages + ClaudeChatEntry(fromUser = true, text = clean),
            )
        }
        viewModelScope.launch {
            runCatching {
                api.askClaude(ClaudeAskRequest(q = clean, h = history))
            }.onSuccess { res ->
                _uiState.update {
                    it.copy(
                        claudeBusy = false,
                        claudeMessages = it.claudeMessages + ClaudeChatEntry(
                            fromUser = false,
                            text = res.a.ifBlank { "لم يصل جواب من المساعد." },
                            isGap = res.gap == true,
                            isRefused = res.refused == true,
                        ),
                    )
                }
            }.onFailure {
                val localMatch = findOfflineClaudeAnswer(clean, claudeKbEntries)
                _uiState.update {
                    it.copy(
                        claudeBusy = false,
                        claudeMessages = it.claudeMessages + if (localMatch != null) {
                            ClaudeChatEntry(
                                fromUser = false,
                                text = "${localMatch.t}\n\n${localMatch.x}\n\n(إجابة من دليل المساعد المحلي دون إنترنت)",
                            )
                        } else {
                            ClaudeChatEntry(
                                fromUser = false,
                                text = "تعذّر الاتصال بكلود الآن ولم أجد مطابقة مباشرة في الدليل المحلي — تحقق من الإنترنت وحاول مجدداً أو وجّه السؤال للمالك.",
                                isGap = true,
                            )
                        },
                    )
                }
            }
        }
    }

    private fun normalizeArabicForSearch(raw: String): String =
        raw.lowercase()
            .replace(Regex("[\\u064B-\\u065F\\u0670\\u0640]"), "")
            .replace(Regex("[أإآٱ]"), "ا")
            .replace('ة', 'ه')
            .replace('ى', 'ي')
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun findOfflineClaudeAnswer(question: String, entries: List<ClaudeKbEntry>): ClaudeKbEntry? {
        if (entries.isEmpty()) return null
        val normQ = normalizeArabicForSearch(question)
        if (normQ.isBlank()) return null
        val tokens = normQ.split(' ').filter { it.length >= 2 }
        var best: ClaudeKbEntry? = null
        var bestScore = 0
        for (entry in entries) {
            var score = 0
            val normTitle = normalizeArabicForSearch(entry.t)
            val normBody = normalizeArabicForSearch(entry.x)
            for (kw in entry.kw) {
                val nkw = normalizeArabicForSearch(kw)
                if (nkw.isNotEmpty() && normQ.contains(nkw)) {
                    score += if (' ' in nkw) 6 else 4
                }
            }
            for (tok in tokens) {
                if (tok in normTitle) score += 2
                else if (tok in normBody) score += 1
            }
            if (score > bestScore) {
                bestScore = score
                best = entry
            }
        }
        return if (bestScore >= 3) best else null
    }

    fun escalateToOwner(text: String, screenshotDataUrl: String? = null) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                api.escalateClaude(ClaudeEscalateRequest(text = clean, shot = screenshotDataUrl))
            }.onSuccess {
                _uiState.update { it.copy(claudeEscalateResult = "تم تحويل رسالتك إلى المالك بنجاح ✅") }
                toast("تم تحويل الطلب للمالك")
            }.onFailure {
                _uiState.update { it.copy(claudeEscalateResult = "تعذّر إرسال الطلب الآن — حاول لاحقاً.") }
            }
        }
    }

    fun clearClaudeEscalateResult() {
        _uiState.update { it.copy(claudeEscalateResult = null) }
    }

    // ----- Auth & Account -----

    private fun fetchProviders() {
        viewModelScope.launch {
            runCatching { api.getAuthProviders() }
                .onSuccess { p -> _uiState.update { it.copy(authProviders = p) } }
        }
    }

    fun login(ident: String, password: String) {
        val cleanIdent = ident.trim().lowercase()
        if (cleanIdent.isBlank() || password.isBlank()) {
            _uiState.update { it.copy(authError = "أدخل المعرّف وكلمة المرور") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(authBusy = true, authError = null, authNotice = null) }
            runCatching {
                api.login(
                    LoginRequest(
                        ident = cleanIdent,
                        password = password,
                        did = sessionStore.getOrCreateDeviceId(),
                    ),
                )
            }.onSuccess { res ->
                val token = res.token
                val user = res.user
                val ch = res.challenge
                when {
                    token != null && user != null -> {
                        sessionStore.setUserTokenAndPersist(token)
                        saveUser(user)
                        persistChallengeState(null)
                        _uiState.update {
                            it.copy(
                                authBusy = false,
                                pendingChallenge = null,
                                challengeState = null,
                                authNotice = "تم تسجيل الدخول بنجاح",
                            )
                        }
                        fcmTokenRegistrar.syncPendingTokenIfAny()
                        refreshFriends()
                        loadGroups()
                        loadMyDevices()
                        loadMyActivity()
                        refreshPendingGuardChallenges()
                    }
                    ch != null -> {
                        val persisted = PersistedChallengeState(
                            challenge = ch,
                            method = if (ch.hasEmail && ch.providers.email) DeviceVerificationLogic.METHOD_EMAIL else "",
                            st = DeviceVerificationLogic.STATUS_PENDING,
                            ownerReq = false,
                            expires = ch.expires,
                        )
                        persistChallengeState(persisted)
                        _uiState.update {
                            it.copy(
                                authBusy = false,
                                pendingChallenge = ch,
                                challengeState = persisted,
                                authNotice = "تم رصد جهاز جديد — اختر وسيلة التحقق أو استعن بالمالك للمتابعة.",
                            )
                        }
                        startChallengePolling()
                    }
                    else -> {
                        _uiState.update { it.copy(authBusy = false, authError = res.error ?: "بيانات الدخول غير صحيحة") }
                    }
                }
            }.onFailure { err ->
                _uiState.update { it.copy(authBusy = false, authError = parseApiError(err)) }
            }
        }
    }

    /**
     * Signs in or links a trusted-device challenge via `POST v1/auth/google`
     * matching `tools/worker/worker.js:1096-1133`.
     */
    fun signInWithGoogle(
        idToken: String,
        challengeId: String? = null,
        challengeCs: String? = null,
    ) {
        val validated = GoogleAuthContractHelper.buildValidatedRequest(
            idToken = idToken,
            did = sessionStore.getOrCreateDeviceId(),
            challengeId = challengeId,
            challengeCs = challengeCs,
        )
        if (validated is GoogleAuthContractHelper.ValidationResult.Invalid) {
            _uiState.update { it.copy(authError = validated.errorMessage, authNotice = null) }
            return
        }
        val req = (validated as GoogleAuthContractHelper.ValidationResult.Valid).request
        viewModelScope.launch {
            _uiState.update { it.copy(authBusy = true, authError = null, authNotice = null) }
            try {
                val res = api.googleAuth(req)
                when (val outcome = GoogleAuthContractHelper.classifyResponse(res)) {
                    is GoogleAuthContractHelper.Outcome.Authenticated -> {
                        sessionStore.setUserTokenAndPersist(outcome.token)
                        saveUser(outcome.user)
                        persistChallengeState(null)
                        _uiState.update {
                            it.copy(
                                authBusy = false,
                                pendingChallenge = null,
                                challengeState = null,
                                authNotice = "تم تسجيل الدخول عبر Google بنجاح",
                            )
                        }
                        fcmTokenRegistrar.syncPendingTokenIfAny()
                        refreshFriends()
                        loadGroups()
                        loadMyDevices()
                        loadMyActivity()
                        refreshPendingGuardChallenges()
                    }
                    is GoogleAuthContractHelper.Outcome.Unavailable -> {
                        _uiState.update { it.copy(authBusy = false, authError = outcome.message) }
                    }
                    is GoogleAuthContractHelper.Outcome.Failed -> {
                        _uiState.update { it.copy(authBusy = false, authError = outcome.message) }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: retrofit2.HttpException) {
                val mapped = GoogleAuthContractHelper.mapHttpError(err.code(), parseApiError(err))
                val message = when (mapped) {
                    is GoogleAuthContractHelper.Outcome.Unavailable -> mapped.message
                    is GoogleAuthContractHelper.Outcome.Failed -> mapped.message
                    is GoogleAuthContractHelper.Outcome.Authenticated -> "تم تسجيل الدخول"
                }
                _uiState.update { it.copy(authBusy = false, authError = message) }
            } catch (err: Throwable) {
                _uiState.update { it.copy(authBusy = false, authError = parseApiError(err)) }
            }
        }
    }

    fun checkForAppUpdates(manual: Boolean = true) {
        val app = context.applicationContext as? AlaisaiApp ?: return
        if (_uiState.value.updateCheckBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(updateCheckBusy = true, updateCheckStatus = null) }
            val outcome = runCatching { app.updateCoordinator.checkForUpdates(manual = manual) }
                .getOrNull()
            if (outcome == null) {
                _uiState.update {
                    it.copy(
                        updateCheckBusy = false,
                        updateCheckStatus = "تعذّر فحص التحديثات حالياً.",
                    )
                }
                return@launch
            }
            val msg = when (outcome.result.state) {
                NativeUpdateState.UPDATE_AVAILABLE ->
                    "يتوفر إصدار جديد: ${outcome.result.version}"
                NativeUpdateState.CURRENT ->
                    "أنت تستخدم أحدث إصدار (${outcome.result.version.ifBlank { "الحالي" }})."
                NativeUpdateState.OFFLINE ->
                    "لا يوجد اتصال بالإنترنت لفحص التحديثات."
                NativeUpdateState.COOLDOWN ->
                    "تم الفحص مؤخراً — حاول مجدداً بعد قليل."
                NativeUpdateState.ROLLBACK_TRIGGERED ->
                    "تم التراجع الآمن إلى النسخة الأساسية."
                NativeUpdateState.UPDATED ->
                    "تم تحديث التطبيق بنجاح."
                NativeUpdateState.ERROR ->
                    "تعذّر التحقق من التحديث (${outcome.result.reason})."
            }
            _uiState.update {
                it.copy(
                    updateCheckBusy = false,
                    updateCheckStatus = msg,
                    pendingUpdateOutcome = if (outcome.requiresUserConsent) outcome else null,
                )
            }
        }
    }

    fun dismissPendingUpdateConsent() {
        _uiState.update { it.copy(pendingUpdateOutcome = null) }
    }

    fun openVerifiedUpdateWithConsent() {
        val app = context.applicationContext as? AlaisaiApp ?: return
        val url = _uiState.value.pendingUpdateOutcome?.releaseUrl ?: return
        val opened = app.updateCoordinator.openVerifiedReleaseWithConsent(url)
        _uiState.update { it.copy(pendingUpdateOutcome = null) }
        toast(if (opened) "تم فتح صفحة الإصدار الرسمي الموثّق" else "تم حظر الرابط غير الموثوق")
    }

    fun register(ident: String, name: String, password: String, email: String, phone: String) {
        if (ident.trim().length < 3 || name.trim().length < 2 || password.length < 8) {
            _uiState.update { it.copy(authError = "الاسم حرفان فأكثر وكلمة المرور 8 أحرف على الأقل") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(authBusy = true, authError = null, authNotice = null) }
            runCatching {
                api.register(
                    RegisterRequest(
                        ident = ident.trim().lowercase(),
                        name = name.trim(),
                        password = password,
                        did = sessionStore.getOrCreateDeviceId(),
                        email = email.trim().ifBlank { null },
                        phone = phone.trim().ifBlank { null },
                    ),
                )
            }.onSuccess { res ->
                val token = res.token
                val user = res.user
                val verify = res.verify
                if (token != null && user != null) {
                    sessionStore.setUserTokenAndPersist(token)
                    saveUser(user)
                    _uiState.update {
                        it.copy(
                            authBusy = false,
                            emailVerifyNeeded = verify?.needed == true,
                            authNotice = when {
                                verify?.needed == true && verify.mailed ->
                                    "تم إنشاء الحساب — أُرسل رمز تأكيد إلى ${AlaisaiErrorFormatter.isolateLtr(verify.to)}"
                                verify?.needed == true ->
                                    "تم إنشاء الحساب بنجاح."
                                else -> "تم إنشاء حسابك بنجاح 🎉"
                            },
                            authError = if (verify?.needed == true && !verify.mailed) {
                                "تعذّر إرسال رمز التأكيد عبر البريد حالياً. يرجى المحاولة لاحقاً أو التواصل مع الدعم."
                            } else null,
                        )
                    }
                    fcmTokenRegistrar.syncPendingTokenIfAny()
                } else {
                    _uiState.update { it.copy(authBusy = false, authError = res.error ?: "تعذّر إنشاء الحساب") }
                }
            }.onFailure { err ->
                _uiState.update { it.copy(authBusy = false, authError = parseApiError(err)) }
            }
        }
    }

    private fun persistChallengeState(next: PersistedChallengeState?) {
        if (next == null) {
            challengePollJob?.cancel()
            challengePollJob = null
            sessionStore.setPendingChallengeJson(null)
        } else {
            sessionStore.setPendingChallengeJson(json.encodeToString(next))
        }
    }

    private fun restorePendingChallenge() {
        if (!sessionStore.getUserToken().isNullOrBlank()) {
            persistChallengeState(null)
            return
        }
        val raw = sessionStore.getPendingChallengeJson() ?: return
        val restored = runCatching { json.decodeFromString<PersistedChallengeState>(raw) }.getOrNull() ?: return
        val expires = restored.expires.takeIf { it > 0L } ?: restored.challenge.expires
        if (DeviceVerificationLogic.isExpired(expires, System.currentTimeMillis())) {
            persistChallengeState(null)
            return
        }
        _uiState.update {
            it.copy(
                pendingChallenge = restored.challenge,
                challengeState = restored,
            )
        }
        if (restored.st == DeviceVerificationLogic.STATUS_PENDING) {
            startChallengePolling()
        }
    }

    private fun startChallengePolling() {
        challengePollJob?.cancel()
        val initial = _uiState.value.challengeState ?: return
        if (!DeviceVerificationLogic.shouldPoll(initial, System.currentTimeMillis())) return
        challengePollJob = viewModelScope.launch {
            while (true) {
                val cur = _uiState.value.challengeState ?: break
                if (!DeviceVerificationLogic.shouldPoll(cur, System.currentTimeMillis())) break
                delay(3_500L)
                val latest = _uiState.value.challengeState ?: break
                if (latest.challenge.id != cur.challenge.id || latest.st != DeviceVerificationLogic.STATUS_PENDING) break
                val stop = checkChallengeOnceInternal(latest, emitOnApprove = true)
                if (stop) break
            }
        }
    }

    fun refreshPendingChallengeNow() {
        val cur = _uiState.value.challengeState ?: return
        if (cur.st != DeviceVerificationLogic.STATUS_PENDING) return
        viewModelScope.launch {
            checkChallengeOnceInternal(cur, emitOnApprove = true)
        }
    }

    private suspend fun checkChallengeOnceInternal(
        current: PersistedChallengeState,
        emitOnApprove: Boolean,
    ): Boolean {
        return runCatching {
            api.peekLoginChallenge(ChallengePeekRequest(id = current.challenge.id, cs = current.challenge.cs, peek = true))
        }.fold(
            onSuccess = { res ->
                val updated = DeviceVerificationLogic.applyPeekResponse(current, res)
                if (updated != current) {
                    persistChallengeState(updated)
                    _uiState.update {
                        it.copy(
                            pendingChallenge = updated.challenge,
                            challengeState = updated,
                        )
                    }
                }
                when (updated.st) {
                    DeviceVerificationLogic.STATUS_OK -> {
                        if (emitOnApprove && current.st != DeviceVerificationLogic.STATUS_OK) {
                            val title = "🔔 إشعار الإدارة"
                            val body = DeviceVerificationLogic.approvalNotificationBody(
                                ownerReq = updated.ownerReq,
                                deviceLabel = updated.challenge.label,
                            )
                            _uiState.update { it.copy(authNotice = body, authError = null) }
                            DeviceApprovalBus.emit(
                                DeviceApprovalEvent(
                                    title = title,
                                    body = body,
                                    ownerReq = updated.ownerReq,
                                ),
                            )
                            AlaisaiFirebaseMessagingService.showDeviceApprovedNotification(
                                context = context,
                                title = title,
                                body = body,
                            )
                        }
                        true
                    }
                    DeviceVerificationLogic.STATUS_NO -> {
                        _uiState.update {
                            it.copy(
                                authError = "تم رفض محاولة الدخول لهذا الجهاز من صاحب الحساب أو المالك.",
                                authNotice = null,
                            )
                        }
                        true
                    }
                    else -> false
                }
            },
            onFailure = { err ->
                if (err is retrofit2.HttpException) {
                    when (err.code()) {
                        403 -> {
                            val rejected = current.copy(st = DeviceVerificationLogic.STATUS_NO)
                            persistChallengeState(rejected)
                            _uiState.update {
                                it.copy(
                                    challengeState = rejected,
                                    authError = "تم رفض محاولة الدخول لهذا الجهاز.",
                                )
                            }
                            return true
                        }
                        410 -> {
                            persistChallengeState(null)
                            _uiState.update {
                                it.copy(
                                    pendingChallenge = null,
                                    challengeState = null,
                                    authError = "انتهت مهلة التحقق، أعد تسجيل الدخول.",
                                )
                            }
                            return true
                        }
                    }
                }
                false
            },
        )
    }

    fun sendChallengeCode(method: String) {
        val cur = _uiState.value.challengeState
            ?: _uiState.value.pendingChallenge?.let { PersistedChallengeState(challenge = it, expires = it.expires) }
            ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(authBusy = true, authError = null, authNotice = null) }
            runCatching { api.sendLoginChallenge(ChallengeSendRequest(cur.challenge.id, cur.challenge.cs, method)) }
                .onSuccess { res ->
                    val updated = DeviceVerificationLogic.applySendResponse(cur, method, res)
                    persistChallengeState(updated)
                    _uiState.update {
                        it.copy(
                            authBusy = false,
                            pendingChallenge = updated.challenge,
                            challengeState = updated,
                            authNotice = updated.infoMsg,
                            authError = updated.warnMsg,
                        )
                    }
                    if (updated.st == DeviceVerificationLogic.STATUS_PENDING) {
                        startChallengePolling()
                    }
                }
                .onFailure { err ->
                    val bodyErr = (err as? retrofit2.HttpException)?.let { http ->
                        runCatching {
                            val raw = http.response()?.errorBody()?.string().orEmpty()
                            json.decodeFromString<io.github.bakil309275.alaisai.core.network.model.ChallengeSendResponse>(raw)
                        }.getOrNull()
                    }
                    if (bodyErr != null && bodyErr.unavailable) {
                        val updated = DeviceVerificationLogic.applySendResponse(cur, method, bodyErr)
                        persistChallengeState(updated)
                        _uiState.update {
                            it.copy(
                                authBusy = false,
                                challengeState = updated,
                                authError = updated.warnMsg,
                            )
                        }
                    } else {
                        _uiState.update { it.copy(authBusy = false, authError = parseApiError(err)) }
                    }
                }
        }
    }

    fun enterVerifiedChallenge() {
        val cur = _uiState.value.challengeState ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(authBusy = true, authError = null) }
            runCatching {
                api.claimLoginChallenge(ChallengeClaimRequest(cur.challenge.id, cur.challenge.cs))
            }.onSuccess { res ->
                val token = res.token
                val user = res.user
                when {
                    token != null && user != null -> {
                        sessionStore.setUserTokenAndPersist(token)
                        saveUser(user)
                        persistChallengeState(null)
                        _uiState.update {
                            it.copy(
                                authBusy = false,
                                pendingChallenge = null,
                                challengeState = null,
                                authNotice = "تم تأكيد الجهاز والدخول بنجاح ✅",
                            )
                        }
                        fcmTokenRegistrar.syncPendingTokenIfAny()
                        refreshFriends()
                        loadGroups()
                        loadMyDevices()
                        loadMyActivity()
                        refreshPendingGuardChallenges()
                    }
                    res.st == DeviceVerificationLogic.STATUS_PENDING -> {
                        _uiState.update {
                            it.copy(
                                authBusy = false,
                                authNotice = "لا يزال الطلب قيد انتظار موافقة المالك أو الجهاز المعتمد.",
                            )
                        }
                        startChallengePolling()
                    }
                    else -> {
                        _uiState.update { it.copy(authBusy = false, authError = res.error ?: "تعذّر إتمام الدخول، أعد المحاولة") }
                    }
                }
            }.onFailure { err ->
                if (err is retrofit2.HttpException && (err.code() == 410 || err.code() == 403)) {
                    persistChallengeState(null)
                    _uiState.update {
                        it.copy(
                            authBusy = false,
                            pendingChallenge = null,
                            challengeState = null,
                            authError = parseApiError(err),
                        )
                    }
                } else {
                    _uiState.update { it.copy(authBusy = false, authError = parseApiError(err)) }
                }
            }
        }
    }

    fun cancelPendingChallenge() {
        persistChallengeState(null)
        _uiState.update {
            it.copy(
                pendingChallenge = null,
                challengeState = null,
                authError = null,
                authNotice = null,
            )
        }
    }

    fun verifyChallengeCode(code: String) {
        val ch = _uiState.value.pendingChallenge ?: return
        if (!DeviceVerificationLogic.isValidSixDigitCode(code)) {
            _uiState.update { it.copy(authError = "اكتب الرمز المكوّن من 6 أرقام") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(authBusy = true, authError = null) }
            runCatching { api.verifyLoginChallenge(ChallengeVerifyRequest(ch.id, ch.cs, code.trim())) }
                .onSuccess { res ->
                    val token = res.token
                    val user = res.user
                    if (token != null && user != null) {
                        sessionStore.setUserTokenAndPersist(token)
                        saveUser(user)
                        persistChallengeState(null)
                        _uiState.update {
                            it.copy(
                                authBusy = false,
                                pendingChallenge = null,
                                challengeState = null,
                                authNotice = "تم تأكيد الجهاز والدخول بنجاح",
                            )
                        }
                        fcmTokenRegistrar.syncPendingTokenIfAny()
                        refreshFriends()
                        loadGroups()
                        loadMyDevices()
                        loadMyActivity()
                        refreshPendingGuardChallenges()
                    } else {
                        _uiState.update { it.copy(authBusy = false, authError = res.error ?: "الرمز غير صحيح") }
                    }
                }
                .onFailure { err ->
                    if (err is retrofit2.HttpException && err.code() in listOf(403, 410, 429)) {
                        persistChallengeState(null)
                        _uiState.update {
                            it.copy(
                                authBusy = false,
                                pendingChallenge = null,
                                challengeState = null,
                                authError = parseApiError(err),
                            )
                        }
                    } else {
                        _uiState.update { it.copy(authBusy = false, authError = parseApiError(err)) }
                    }
                }
        }
    }

    fun verifyEmailCode(code: String) {
        val clean = code.trim()
        if (clean.length != 6 || clean.any { it !in '0'..'9' }) {
            _uiState.update { it.copy(authError = "أدخل الرمز المكوّن من 6 أرقام") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(authBusy = true, authError = null) }
            runCatching { api.verifyEmail(VerifyEmailRequest(clean)) }
                .onSuccess {
                    _uiState.value.user?.let { u -> saveUser(u.copy(ver = 1)) }
                    _uiState.update { it.copy(authBusy = false, emailVerifyNeeded = false, authNotice = "تم تأكيد بريدك الإلكتروني ✅") }
                    refreshMe()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(authBusy = false, authError = parseApiError(err)) }
                }
        }
    }

    fun resendEmailCode() {
        viewModelScope.launch {
            _uiState.update { it.copy(authBusy = true, authError = null, authNotice = null) }
            runCatching { api.resendEmail() }
                .onSuccess { res ->
                    if (res.already == true) {
                        _uiState.value.user?.let { u -> saveUser(u.copy(ver = 1)) }
                        _uiState.update {
                            it.copy(
                                authBusy = false,
                                emailVerifyNeeded = false,
                                authNotice = "بريدك الإلكتروني مؤكَّد بالفعل ✅",
                            )
                        }
                    } else if (res.mailed == false) {
                        _uiState.update {
                            it.copy(
                                authBusy = false,
                                authError = "تعذّر إرسال رسالة التحقق حالياً. يرجى المحاولة لاحقاً أو التواصل مع الدعم.",
                            )
                        }
                    } else {
                        val dest = res.to?.takeIf { it.isNotBlank() }
                            ?.let { " (${AlaisaiErrorFormatter.isolateLtr(it)})" }
                            .orEmpty()
                        _uiState.update {
                            it.copy(
                                authBusy = false,
                                authNotice = "تم إرسال رمز التحقق إلى بريدك$dest ✅",
                            )
                        }
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(authBusy = false, authError = parseApiError(err)) }
                }
        }
    }

    fun startForgotPassword(ident: String) {
        val clean = ident.trim().lowercase()
        if (clean.isBlank()) {
            _uiState.update { it.copy(authError = "أدخل اسم المستخدم أو البريد أو الهاتف") }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    authBusy = true,
                    authError = null,
                    authNotice = null,
                    forgotMsg = null,
                    forgotWarn = null,
                )
            }
            runCatching {
                api.forgotInit(ForgotInitRequest(ident = clean, did = sessionStore.getOrCreateDeviceId()))
            }.onSuccess { res ->
                val reset = res.reset
                if (reset != null) {
                    _uiState.update {
                        it.copy(
                            authBusy = false,
                            forgotReset = reset,
                            forgotSt = "pending",
                            forgotMethod = "",
                            forgotOwnerReq = false,
                            forgotExpires = reset.expires,
                            forgotWarn = null,
                            forgotMsg = "اختر طريقة استلام رمز استعادة كلمة المرور.",
                        )
                    }
                } else {
                    _uiState.update { it.copy(authBusy = false, authError = res.error ?: "لم يُعثر على الحساب") }
                }
            }.onFailure { err ->
                _uiState.update { it.copy(authBusy = false, authError = parseApiError(err)) }
            }
        }
    }

    private fun startForgotPolling() {
        forgotPollJob?.cancel()
        val initial = _uiState.value.forgotReset ?: return
        forgotPollJob = viewModelScope.launch {
            while (true) {
                val cur = _uiState.value.forgotReset ?: break
                if (cur.id != initial.id || _uiState.value.forgotSt != "pending") break
                delay(3_500L)
                runCatching {
                    api.checkForgotReset(ForgotCheckRequest(id = cur.id, cs = cur.cs, checkOnly = true))
                }.onSuccess { res ->
                    when (res.st) {
                        "ok" -> {
                            _uiState.update {
                                it.copy(
                                    forgotSt = "ok",
                                    forgotOwnerReq = it.forgotOwnerReq || res.ownerReq,
                                    forgotExpires = if (res.expires > 0L) res.expires else it.forgotExpires,
                                    forgotMsg = "✅ تم اعتماد استعادة كلمة المرور — أدخل كلمة المرور الجديدة الآن.",
                                    forgotWarn = null,
                                )
                            }
                            return@launch
                        }
                        "no" -> {
                            _uiState.update {
                                it.copy(
                                    forgotSt = "no",
                                    forgotWarn = "⛔ رُفض طلب استعادة كلمة المرور.",
                                )
                            }
                            return@launch
                        }
                    }
                }.onFailure { err ->
                    if (err is retrofit2.HttpException && err.code() in listOf(403, 410)) {
                        _uiState.update {
                            it.copy(
                                forgotSt = if (err.code() == 403) "no" else "pending",
                                forgotReset = if (err.code() == 410) null else it.forgotReset,
                                authError = parseApiError(err),
                            )
                        }
                        return@launch
                    }
                }
            }
        }
    }

    fun sendForgotCode(method: String) {
        val reset = _uiState.value.forgotReset ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(authBusy = true, authError = null, forgotWarn = null) }
            runCatching {
                api.forgotSend(ForgotSendRequest(id = reset.id, cs = reset.cs, method = method))
            }.onSuccess { res ->
                if (res.unavailable) {
                    _uiState.update {
                        it.copy(
                            authBusy = false,
                            forgotMethod = method,
                            forgotWarn = res.error ?: "هذه الوسيلة غير متاحة حالياً، جرّب وسيلة أخرى.",
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            authBusy = false,
                            forgotMethod = method,
                            forgotOwnerReq = it.forgotOwnerReq || res.ownerReq || method == "owner",
                            forgotExpires = if (res.expires > 0L) res.expires else it.forgotExpires,
                            forgotMsg = res.msg.ifBlank { "تم إرسال طلب الاستعادة بنجاح" },
                            forgotWarn = null,
                        )
                    }
                    if (method == "owner" || method == "trusted") {
                        startForgotPolling()
                    }
                }
            }.onFailure { err ->
                _uiState.update { it.copy(authBusy = false, authError = parseApiError(err)) }
            }
        }
    }

    fun completeForgotReset(code: String, newPassword: String) {
        val reset = _uiState.value.forgotReset ?: return
        if (newPassword.length < 8) {
            _uiState.update { it.copy(authError = "كلمة المرور الجديدة 8 أحرف على الأقل") }
            return
        }
        val approved = _uiState.value.forgotSt == "ok"
        if (!approved && !DeviceVerificationLogic.isValidSixDigitCode(code)) {
            _uiState.update { it.copy(authError = "أدخل رمز التحقق المكوّن من 6 أرقام أو انتظر اعتماد المالك / الجهاز الموثوق") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(authBusy = true, authError = null) }
            runCatching {
                api.forgotReset(
                    ForgotResetRequest(
                        id = reset.id,
                        cs = reset.cs,
                        code = if (approved) "" else code.trim(),
                        newPassword = newPassword,
                    ),
                )
            }.onSuccess { res ->
                val token = res.token
                val user = res.user
                if (res.ok && token != null && user != null) {
                    forgotPollJob?.cancel()
                    persistChallengeState(null)
                    sessionStore.setUserTokenAndPersist(token)
                    saveUser(user)
                    _uiState.update {
                        it.copy(
                            authBusy = false,
                            pendingChallenge = null,
                            challengeState = null,
                            forgotReset = null,
                            forgotMsg = null,
                            forgotWarn = null,
                            forgotSt = "pending",
                            forgotOwnerReq = false,
                            forgotExpires = 0L,
                            authNotice = "تم تعيين كلمة المرور الجديدة والدخول بنجاح ✅",
                        )
                    }
                    fcmTokenRegistrar.syncPendingTokenIfAny()
                    refreshFriends()
                    loadGroups()
                    loadMyDevices()
                    loadMyActivity()
                } else {
                    _uiState.update { it.copy(authBusy = false, authError = res.error ?: "الرمز غير صحيح أو انتهت صلاحيته") }
                }
            }.onFailure { err ->
                _uiState.update { it.copy(authBusy = false, authError = parseApiError(err)) }
            }
        }
    }

    fun cancelForgot() {
        forgotPollJob?.cancel()
        _uiState.update {
            it.copy(
                forgotReset = null,
                forgotMsg = null,
                forgotWarn = null,
                forgotSt = "pending",
                forgotMethod = "",
                forgotOwnerReq = false,
                forgotExpires = 0L,
                authError = null,
            )
        }
    }

    fun refreshMe() {
        viewModelScope.launch {
            runCatching { api.getMe() }
                .onSuccess { res -> saveUser(res.user) }
                .onFailure { err ->
                    if (err is retrofit2.HttpException && err.code() == 401) {
                        sessionStore.clearUserSessionAndPersist()
                        saveUser(null)
                    }
                }
        }
    }

    fun updateProfile(
        name: String,
        bio: String,
        phone: String,
        email: String,
        kind: String,
        showc: Boolean,
        avDataUrl: String? = null,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(authBusy = true, authError = null, authNotice = null) }
            runCatching {
                api.updateProfile(
                    UpdateProfileRequest(
                        name = name.trim(),
                        bio = bio.trim(),
                        phone = phone.trim(),
                        email = email.trim(),
                        kind = kind,
                        showc = showc,
                        av = avDataUrl,
                    ),
                )
            }.onSuccess { res ->
                res.user?.let { saveUser(it) }
                _uiState.update { it.copy(authBusy = false, authNotice = "تم حفظ الملف الشخصي ✅") }
            }.onFailure { err ->
                _uiState.update { it.copy(authBusy = false, authError = parseApiError(err)) }
            }
        }
    }

    fun deleteAccount(password: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(authBusy = true, authError = null) }
            runCatching { api.deleteAccount(DeleteAccountRequest(password)) }
                .onSuccess {
                    sessionStore.clearUserSessionAndPersist()
                    saveUser(null)
                    _uiState.update { it.copy(authBusy = false, authNotice = "تم حذف الحساب") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(authBusy = false, authError = parseApiError(err)) }
                }
        }
    }

    fun logout() {
        challengePollJob?.cancel()
        challengePollJob = null
        forgotPollJob?.cancel()
        forgotPollJob = null
        persistChallengeState(null)
        viewModelScope.launch { sessionStore.clearUserSessionAndPersist() }
        saveUser(null)
        _uiState.update {
            it.copy(
                pendingChallenge = null,
                challengeState = null,
                forgotReset = null,
                forgotMsg = null,
                forgotMethod = "",
                forgotSt = "pending",
                forgotOwnerReq = false,
                forgotExpires = 0L,
                forgotWarn = null,
                emailVerifyNeeded = false,
                friends = emptyList(),
                incomingFriends = emptyList(),
                groups = emptyList(),
                groupInvites = emptyList(),
                selectedGroupDetail = null,
                groupDetailLoading = false,
                groupDetailError = null,
                searchResults = emptyList(),
                userSearchQuery = "",
                userSearchBusy = false,
                userSearchError = null,
                activeDmFriend = null,
                dmMessages = emptyList(),
                trustedDevices = emptyList(),
                currentDeviceId = "",
                myActivity = null,
                publicProfile = null,
                publicProfileLoading = false,
                publicProfileError = null,
                walletBalance = null,
                authNotice = "تم تسجيل الخروج",
            )
        }
    }

    fun loadMyDevices() {
        val localDid = sessionStore.getOrCreateDeviceId()
        _uiState.update { it.copy(currentDeviceId = localDid) }
        viewModelScope.launch {
            runCatching { api.getMyDevices(localDid) }
                .onSuccess { res ->
                    _uiState.update {
                        it.copy(
                            trustedDevices = res.items,
                            currentDeviceId = res.cur.ifBlank { localDid },
                        )
                    }
                }
        }
    }

    fun labelCurrentDevice(label: String) {
        val clean = label.trim().take(40)
        viewModelScope.launch {
            runCatching {
                api.labelCurrentDevice(
                    AddTrustedDeviceRequest(
                        did = sessionStore.getOrCreateDeviceId(),
                        label = clean,
                    ),
                )
            }.onSuccess { res ->
                _uiState.update { it.copy(trustedDevices = res.items, authNotice = "تم تحديث اسم هذا الجهاز ✅") }
            }.onFailure { err ->
                toast(parseApiError(err))
            }
        }
    }

    fun removeDevice(did: String) {
        viewModelScope.launch {
            runCatching { api.removeDevice(did) }
                .onSuccess {
                    toast("تمت إزالة الجهاز")
                    loadMyDevices()
                }
                .onFailure { err -> toast(parseApiError(err)) }
        }
    }

    fun loadMyActivity() {
        viewModelScope.launch {
            runCatching { api.getMyActivity() }
                .onSuccess { res -> _uiState.update { it.copy(myActivity = res) } }
        }
    }

    fun openPublicProfile(userId: Int) {
        if (userId <= 0) return
        _uiState.update {
            it.copy(
                publicProfile = null,
                publicProfileLoading = true,
                publicProfileError = null,
            )
        }
        viewModelScope.launch {
            runCatching { api.getPublicProfile(userId) }
                .onSuccess { prof ->
                    _uiState.update {
                        it.copy(
                            publicProfile = prof,
                            publicProfileLoading = false,
                            publicProfileError = if (prof.id <= 0) prof.error ?: "تعذّر تحميل الصفحة" else null,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            publicProfileLoading = false,
                            publicProfileError = parseApiError(err),
                        )
                    }
                }
        }
    }

    fun closePublicProfile() {
        _uiState.update {
            it.copy(
                publicProfile = null,
                publicProfileLoading = false,
                publicProfileError = null,
            )
        }
    }

    fun followPublicProfile(userId: Int, off: Boolean) {
        viewModelScope.launch {
            runCatching { api.followUser(userId, FollowOpRequest(off = off)) }
                .onSuccess {
                    openPublicProfile(userId)
                    loadMyActivity()
                }
                .onFailure { err -> toast(parseApiError(err)) }
        }
    }

    fun friendFromProfile(userId: Int, op: String) {
        viewModelScope.launch {
            runCatching { api.friendOperation(userId, FriendOpRequest(op = op)) }
                .onSuccess {
                    openPublicProfile(userId)
                    refreshFriends()
                    loadMyActivity()
                    toast(
                        when (op) {
                            "accept" -> "تم قبول طلب الصداقة"
                            "remove" -> "تمت إزالة الصديق"
                            else -> "تم إرسال طلب الصداقة"
                        },
                    )
                }
                .onFailure { err -> toast(parseApiError(err)) }
        }
    }

    fun submitSubscriptionRequest(planId: String, addon: String, name: String, phone: String, proof: String) {
        viewModelScope.launch {
            runCatching {
                api.requestSubscription(
                    SubRequestBody(
                        did = sessionStore.getOrCreateDeviceId(),
                        aid = "alaisai_pro_main",
                        addon = addon.ifBlank { "العيسائي برو" },
                        plan = planId,
                        name = name.trim(),
                        phone = phone.trim(),
                        proof = proof.trim(),
                    ),
                )
            }.onSuccess { res ->
                val status = runCatching { api.getMySubscription(res.id, res.rk) }.getOrNull()
                _uiState.update {
                    it.copy(
                        mySubStatus = status,
                        lastSubRequestKey = res.rk,
                        subNotice = "تم إرسال طلب الاشتراك رقم #${res.id} للمراجعة ✅",
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(subNotice = parseApiError(err)) }
            }
        }
    }

    fun refreshMySubscription() {
        val id = _uiState.value.mySubStatus?.id ?: return
        val rk = _uiState.value.lastSubRequestKey?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            runCatching { api.getMySubscription(id, rk) }
                .onSuccess { status ->
                    _uiState.update { it.copy(mySubStatus = status) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(subNotice = parseApiError(err)) }
                }
        }
    }

    fun acknowledgeSubscriptionCards() {
        val id = _uiState.value.mySubStatus?.id ?: return
        val rk = _uiState.value.lastSubRequestKey?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            runCatching { api.acknowledgeSubscriptionCards(SubAckRequest(id = id, rk = rk)) }
                .onSuccess {
                    _uiState.update { it.copy(subNotice = "تم تأكيد استلام الكروت بنجاح ✅") }
                    refreshMySubscription()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(subNotice = parseApiError(err)) }
                }
        }
    }

    // ----- Friends & DM Chat -----

    fun refreshFriends() {
        if (sessionStore.getUserToken().isNullOrBlank()) return
        viewModelScope.launch {
            runCatching { api.getFriends() }
                .onSuccess { res ->
                    _uiState.update {
                        it.copy(friends = res.friends, incomingFriends = res.incoming, chatError = null)
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(chatError = parseApiError(err)) }
                }
        }
        loadGroups()
    }

    fun loadGroups() {
        if (sessionStore.getUserToken().isNullOrBlank()) return
        viewModelScope.launch {
            runCatching { api.getGroups() }
                .onSuccess { res ->
                    _uiState.update { it.copy(groups = res.groups, groupInvites = res.invites) }
                }
        }
    }

    fun createGroup(name: String, descr: String) {
        val cleanName = name.trim()
        if (!Batch20ParityHelper.isValidGroupName(cleanName)) {
            toast("اسم المجموعة بين حرفين و40 حرفاً")
            return
        }
        viewModelScope.launch {
            runCatching {
                api.createGroup(
                    CreateGroupRequest(
                        name = cleanName,
                        descr = descr.trim().take(Batch20ParityHelper.MAX_GROUP_DESCR_LEN),
                    ),
                )
            }
                .onSuccess { res ->
                    if (res.ok) {
                        toast("تم إنشاء المجموعة «$cleanName» ✅")
                        loadGroups()
                    }
                }
                .onFailure { err -> toast(parseApiError(err)) }
        }
    }

    fun openGroupDetail(groupId: Int) {
        if (groupId <= 0 || sessionStore.getUserToken().isNullOrBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(groupDetailLoading = true, groupDetailError = null, selectedGroupDetail = null) }
            runCatching { api.getGroupDetail(groupId) }
                .onSuccess { res ->
                    if (res.error != null) {
                        _uiState.update { it.copy(groupDetailLoading = false, groupDetailError = res.error) }
                    } else {
                        _uiState.update { it.copy(groupDetailLoading = false, selectedGroupDetail = res, groupDetailError = null) }
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(groupDetailLoading = false, groupDetailError = parseApiError(err)) }
                }
        }
    }

    fun closeGroupDetail() {
        _uiState.update { it.copy(selectedGroupDetail = null, groupDetailLoading = false, groupDetailError = null) }
    }

    fun performGroupOp(groupId: Int, op: String, targetUid: Int = 0) {
        if (groupId <= 0 || sessionStore.getUserToken().isNullOrBlank()) return
        viewModelScope.launch {
            runCatching { api.groupOp(groupId, GroupOpRequest(op = op, uid = targetUid)) }
                .onSuccess { res ->
                    if (!res.ok) {
                        toast(res.error ?: "تعذّر تنفيذ عملية المجموعة")
                        return@onSuccess
                    }
                    when (op) {
                        "accept" -> {
                            toast("تم قبول دعوة المجموعة ✅")
                            loadGroups()
                            openGroupDetail(groupId)
                        }
                        "decline" -> {
                            toast("تم رفض الدعوة")
                            loadGroups()
                            closeGroupDetail()
                        }
                        "leave" -> {
                            toast("غادرت المجموعة")
                            loadGroups()
                            closeGroupDetail()
                        }
                        "delete" -> {
                            toast("تم حذف المجموعة ومنشوراتها")
                            loadGroups()
                            closeGroupDetail()
                        }
                        "invite" -> {
                            toast("تم إرسال الدعوة إلى صديقك ✅")
                            openGroupDetail(groupId)
                        }
                        "kick" -> {
                            toast("تمت إزالة العضو من المجموعة")
                            loadGroups()
                            openGroupDetail(groupId)
                        }
                        else -> loadGroups()
                    }
                }
                .onFailure { err -> toast(parseApiError(err)) }
        }
    }

    fun sendSupportMessage(
        kind: String,
        name: String,
        phone: String,
        subject: String,
        text: String,
        addon: String = "",
    ) {
        val cleanText = text.trim()
        if (!Batch20ParityHelper.isValidInboxText(cleanText)) {
            _uiState.update { it.copy(contactMessage = "يرجى كتابة نص الرسالة") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(contactBusy = true, contactMessage = null) }
            runCatching {
                api.sendInboxMessage(
                    InboxSendRequest(
                        did = sessionStore.getOrCreateDeviceId(),
                        kind = Batch20ParityHelper.normalizeInboxKind(kind),
                        name = name.trim().take(Batch20ParityHelper.MAX_INBOX_NAME_LEN),
                        phone = phone.trim().take(Batch20ParityHelper.MAX_INBOX_PHONE_LEN),
                        subject = subject.trim().take(Batch20ParityHelper.MAX_INBOX_SUBJECT_LEN),
                        text = cleanText.take(Batch20ParityHelper.MAX_INBOX_TEXT_LEN),
                        addon = addon.trim().take(80),
                    ),
                )
            }
                .onSuccess { res ->
                    if (res.ok) {
                        _uiState.update { it.copy(contactBusy = false, contactMessage = "✅ تم إرسال رسالتك إلى المالك بنجاح") }
                        toast("تم إرسال رسالتك إلى المالك ✅")
                    } else {
                        _uiState.update { it.copy(contactBusy = false, contactMessage = res.error ?: "تعذّر الإرسال") }
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(contactBusy = false, contactMessage = parseApiError(err)) }
                }
        }
    }

    fun clearContactMessage() {
        _uiState.update { it.copy(contactMessage = null) }
    }

    fun pulsePresence(hide: Boolean? = null) {
        if (sessionStore.getUserToken().isNullOrBlank()) return
        viewModelScope.launch {
            if (hide != null) {
                preferencesDataStore.setHideOnlineStatus(hide)
            }
            runCatching { api.pulse(PulseRequest(hide = hide)) }
                .onSuccess { res ->
                    _uiState.update {
                        it.copy(
                            onlineFriendIds = res.online.toSet(),
                            unreadByFriend = res.unread.mapNotNull { (k, v) -> k.toIntOrNull()?.let { id -> id to v } }.toMap(),
                            hideOnlineStatus = res.hide,
                        )
                    }
                }
        }
    }

    fun searchUsers(query: String) {
        val clean = query.trim()
        _uiState.update { it.copy(userSearchQuery = query, userSearchError = null) }
        if (clean.length < 2) {
            _uiState.update { it.copy(searchResults = emptyList(), userSearchBusy = false) }
            return
        }
        _uiState.update { it.copy(userSearchBusy = true) }
        viewModelScope.launch {
            runCatching { api.searchUsers(clean) }
                .onSuccess { res ->
                    if (_uiState.value.userSearchQuery.trim() == clean) {
                        _uiState.update { it.copy(searchResults = res.users, userSearchBusy = false, userSearchError = null) }
                    }
                }
                .onFailure { err ->
                    if (_uiState.value.userSearchQuery.trim() == clean) {
                        _uiState.update { it.copy(userSearchBusy = false, userSearchError = "تعذّر البحث (تحقق من الاتصال)") }
                    }
                }
        }
    }

    fun friendOperation(userId: Int, op: String) {
        viewModelScope.launch {
            runCatching { api.friendOperation(userId, FriendOpRequest(op = op)) }
                .onSuccess {
                    refreshFriends()
                    toast(
                        when (op) {
                            "accept" -> "تم قبول طلب الصداقة"
                            "remove" -> "تمت إزالة الصديق"
                            else -> "تم إرسال طلب الصداقة"
                        },
                    )
                }
                .onFailure { err -> toast(parseApiError(err)) }
        }
    }

    fun openDm(friend: PublicUserDto) {
        _uiState.update { it.copy(activeDmFriend = friend, dmMessages = emptyList(), dmBusy = true) }
        pollDm(friend.id, afterId = 0)
    }

    fun closeDm() {
        _uiState.update { it.copy(activeDmFriend = null, dmMessages = emptyList()) }
    }

    fun pollDm(
        friendId: Int,
        afterId: Int = _uiState.value.dmMessages.lastOrNull()?.id ?: 0,
        typingWire: Int = 0,
    ) {
        viewModelScope.launch {
            runCatching { api.getDmThread(friendId = friendId, afterId = afterId, typing = typingWire) }
                .onSuccess { res ->
                    _uiState.update { state ->
                        if (state.activeDmFriend?.id != friendId) return@update state
                        val merged = if (afterId == 0) res.msgs
                        else (state.dmMessages + res.msgs).distinctBy { it.id }
                        state.copy(
                            dmMessages = merged,
                            dmFriendOnline = res.online,
                            dmFriendTyping = res.typing > 0,
                            dmBusy = false,
                        )
                    }
                }
                .onFailure {
                    _uiState.update { it.copy(dmBusy = false) }
                }
        }
    }

    fun sendDm(text: String) {
        val friend = _uiState.value.activeDmFriend ?: return
        val clean = text.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            runCatching { api.sendDm(DmSendRequest(to = friend.id, text = clean)) }
                .onSuccess {
                    pollDm(friend.id)
                }
                .onFailure { err -> toast(parseApiError(err)) }
        }
    }

    fun sendDmVoiceClip(audioFile: File, durationSeconds: Int) {
        val friend = _uiState.value.activeDmFriend ?: run {
            audioFile.delete()
            return
        }
        val sizeBytes = audioFile.length()
        if (sizeBytes <= 0L || sizeBytes > 4L * 1024L * 1024L) {
            audioFile.delete()
            toast("حجم المقطع الصوتي يجب ألا يتجاوز 4 ميغابايت")
            return
        }
        val safeDuration = durationSeconds.coerceIn(1, 120)
        viewModelScope.launch {
            _uiState.update { it.copy(voiceUploading = true) }
            try {
                val engine = ResumableUploadEngine(
                    gateway = RetrofitChunkedUploadGateway(api),
                    checkpointStore = FileUploadCheckpointStore(
                        directory = File(context.filesDir, "upload_checkpoints"),
                        json = json,
                    ),
                )
                val uploaded = engine.upload(
                    request = UploadRequest(
                        localId = "dm_voice_${UUID.randomUUID()}",
                        fileName = audioFile.name.ifBlank { "voice.m4a" },
                        mimeType = "audio/mp4",
                        totalSize = sizeBytes,
                        ownerDeclared = true,
                    ),
                    reader = FileSliceReader(audioFile),
                )
                val res = api.sendDm(
                    DmSendRequest(
                        to = friend.id,
                        text = "",
                        fid = uploaded.id,
                        dur = safeDuration,
                    ),
                )
                if (res.ok) {
                    pollDm(friend.id)
                } else {
                    toast("تعذر إرسال المقطع الصوتي")
                }
            } catch (t: Throwable) {
                toast(parseApiError(t))
            } finally {
                audioFile.delete()
                _uiState.update { it.copy(voiceUploading = false) }
            }
        }
    }

    fun deleteDmMessage(messageId: Int) {
        viewModelScope.launch {
            runCatching { api.deleteDm(messageId) }
                .onSuccess {
                    _uiState.update { state ->
                        state.copy(dmMessages = state.dmMessages.filterNot { it.id == messageId })
                    }
                    toast("تم حذف الرسالة")
                }
                .onFailure { err -> toast(parseApiError(err)) }
        }
    }

    // ----- Cloud Storage Hub -----

    fun saveCloudKeyAndCheck(rawKey: String) {
        val clean = rawKey.trim()
        viewModelScope.launch {
            if (clean.isEmpty()) {
                sessionStore.setCloudKeyAndPersist(null)
                _uiState.update { it.copy(hasCloudKey = false, cloudFiles = emptyList(), cloudStatusText = "") }
                return@launch
            }
            val persisted = sessionStore.setCloudKeyAndPersist(clean)
            _uiState.update { it.copy(hasCloudKey = true) }
            if (!persisted) {
                toast("تم حفظ المفتاح في الجلسة مؤقتاً — تعذّر الحفظ المشفّر على الجهاز")
            }
            refreshCloudFiles()
        }
    }

    fun refreshCloudFiles() {
        val key = sessionStore.getCloudKey()?.takeIf { it.isNotBlank() } ?: return
        val bearer = "Bearer $key"
        viewModelScope.launch {
            _uiState.update { it.copy(cloudLoading = true, cloudStatusText = "") }
            runCatching {
                val meRaw = cloudApi.checkAccount(bearer).string()
                val lsRaw = cloudApi.listSync(bearer).string()
                Pair(meRaw, lsRaw)
            }.onSuccess { (_, lsRaw) ->
                val files = runCatching {
                    val elem = json.parseToJsonElement(lsRaw).jsonObject
                    val arr = elem["items"]?.jsonArray ?: elem["files"]?.jsonArray ?: elem["objects"]?.jsonArray
                    arr?.mapNotNull { entry ->
                        val obj = entry.jsonObject
                        val k = obj["key"]?.jsonPrimitive?.content ?: return@mapNotNull null
                        val s = obj["size"]?.jsonPrimitive?.longOrNull ?: 0L
                        val u = obj["updated"]?.jsonPrimitive?.content
                        CloudSyncFileDto(key = k, size = s, updated = u)
                    }.orEmpty()
                }.getOrDefault(emptyList())
                _uiState.update {
                    it.copy(
                        cloudLoading = false,
                        cloudFiles = files,
                        cloudStatusText = "متصل بالعيسائي كلاود ✅ (${files.size} ملف)",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        cloudLoading = false,
                        cloudStatusText = "تعذّر التحقق من المفتاح: ${parseApiError(err)}",
                    )
                }
            }
        }
    }

    fun deleteCloudFile(key: String) {
        val token = sessionStore.getCloudKey()?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            runCatching { cloudApi.deleteSync("Bearer $token", key) }
                .onSuccess {
                    toast("تم حذف الملف من السحابة")
                    refreshCloudFiles()
                }
                .onFailure { err -> toast(parseApiError(err)) }
        }
    }

    fun uploadEncryptedSnapshotToCloud(passphrase: String) {
        val key = sessionStore.getCloudKey()?.takeIf { it.isNotBlank() }
        if (key == null) {
            toast("اربط مفتاح العيسائي كلاود أولاً")
            return
        }
        if (!SyncConfigHelper.isValidPassphraseForSync(passphrase)) {
            toast("عبارة التشفير يجب ألا تقل عن 8 أحرف")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(cloudLoading = true, cloudStatusText = "") }
            runCatching {
                val snapshotJson = exportBackupJson()
                val provider = AlaisaiCloudProvider(
                    sourceId = "acloud-primary",
                    apiKey = key,
                    transport = RetrofitAlaisaiCloudTransport(cloudApi),
                    json = json,
                )
                provider.putEncrypted(
                    name = SyncConfigHelper.CLOUD_PRIMARY_ENCRYPTED_KEY,
                    plaintext = snapshotJson,
                    passphrase = passphrase,
                )
            }.onSuccess { result ->
                toast("تم رفع النسخة المشفّرة إلى العيسائي كلاود (${result.sizeBytes / 1024} ك.ب)")
                logEvent("INFO", "cloud", "رفع نسخة مشفّرة v2 إلى العيسائي كلاود")
                refreshCloudFiles()
            }.onFailure { err ->
                val msg = if (err is SyncException) err.message else parseApiError(err)
                _uiState.update { it.copy(cloudLoading = false, cloudStatusText = "فشل الرفع المشفّر: $msg") }
                toast(msg)
            }
        }
    }

    fun addCloudSource(
        name: String,
        kind: String,
        url: String,
        note: String,
        username: String = "",
        password: String = "",
    ) {
        val cleanName = name.trim()
        val cleanUrl = url.trim()
        val cleanKind = kind.trim().lowercase().ifEmpty { "link" }
        if (cleanName.isEmpty()) return
        if (!SyncConfigHelper.isSafeCloudSourceUrl(cleanKind, cleanUrl)) {
            val msg = if (cleanKind == "webdav") {
                "استخدم https:// لخادم WebDAV (أو http:// لعنوان شبكة محلية فقط دون بيانات دخول بالرابط)"
            } else if (cleanKind == "saf_folder") {
                "مسار مجلد الجهاز غير صالح"
            } else {
                "يُشترط رابط https:// صالح دون بيانات دخول مضمّنة"
            }
            toast(msg)
            return
        }
        viewModelScope.launch {
            val rowId = cloudSourceDao.upsert(
                CloudSourceEntity(name = cleanName, kind = cleanKind, url = cleanUrl, note = note.trim()),
            )
            if (cleanKind == "webdav" && username.isNotBlank()) {
                sessionStore.saveWebDavCredentialsAndPersist("dav_$rowId", username.trim(), password)
            }
            toast("تمت إضافة المصدر «$cleanName»")
        }
    }

    fun addSafFolderSource(uri: Uri, displayName: String) {
        val cleanUri = uri.toString().trim()
        if (!SyncConfigHelper.isSafeCloudSourceUrl("saf_folder", cleanUri)) {
            toast("تعذّر التحقق من صلاحية مجلد الجهاز")
            return
        }
        val cleanName = displayName.trim().ifBlank { "مجلد على الجهاز" }
        viewModelScope.launch {
            cloudSourceDao.upsert(
                CloudSourceEntity(
                    name = cleanName,
                    kind = "saf_folder",
                    url = cleanUri,
                    note = "وصول محلي آمن عبر SAF",
                ),
            )
            toast("تم ربط المجلد «$cleanName»")
            logEvent("INFO", "cloud", "ربط مجلد محلي عبر SAF")
        }
    }

    fun deleteCloudSource(id: Long) {
        viewModelScope.launch {
            cloudSourceDao.deleteById(id)
            sessionStore.removeWebDavCredentialsAndPersist("dav_$id")
            if (_uiState.value.cloudBrowserSource?.id == id) {
                closeCloudBrowser()
            }
        }
    }

    private val googleDrivePkceAuth by lazy { GoogleDrivePkceAuth(cloudHttpTransport) }

    @Volatile
    private var pendingDrivePkceSession: GoogleDrivePkceSession? = null

    private fun loadGoogleDriveTokens(): GoogleDriveTokenState? {
        val raw = sessionStore.getGoogleDriveTokensJson()?.takeIf { it.isNotBlank() } ?: return null
        return runCatching {
            json.decodeFromString(GoogleDriveTokenState.serializer(), raw)
        }.getOrNull()
    }

    private suspend fun saveGoogleDriveTokens(state: GoogleDriveTokenState?) {
        if (state == null) {
            sessionStore.clearGoogleDriveTokensAndPersist()
        } else {
            sessionStore.setGoogleDriveTokensJsonAndPersist(json.encodeToString(state))
        }
    }

    private val googleDriveTokenProvider = object : GoogleDriveTokenProvider {
        override suspend fun getAccessToken(clientId: String, scope: String, interactive: Boolean): String {
            val current = loadGoogleDriveTokens()
                ?: throw SyncException("auth", "اربط حساب Google Drive أولاً", 401)
            if (current.clientId != clientId) {
                throw SyncException("auth", "تغيّر Client ID — أعد ربط Google Drive", 401)
            }
            val now = System.currentTimeMillis()
            if (!current.isAccessTokenExpired(now)) {
                return current.accessToken
            }
            if (current.refreshToken.isBlank()) {
                throw SyncException("auth", "انتهت جلسة Google Drive، أعد تسجيل الدخول", 401)
            }
            val refreshed = googleDrivePkceAuth.refreshAccessToken(current)
            saveGoogleDriveTokens(refreshed)
            return refreshed.accessToken
        }

        override suspend fun invalidateToken(clientId: String) {
            val current = loadGoogleDriveTokens() ?: return
            if (current.clientId == clientId) {
                saveGoogleDriveTokens(current.copy(accessToken = "", expiresAtMs = 0L))
            }
        }
    }

    fun startGoogleDriveConnect(clientId: String): String? {
        return try {
            val session = googleDrivePkceAuth.createAuthorizationRequest(clientId = clientId)
            pendingDrivePkceSession = session
            _uiState.update { it.copy(googleDriveError = null, googleDriveClientId = session.clientId) }
            session.authorizationUrl
        } catch (e: SyncException) {
            _uiState.update { it.copy(googleDriveError = e.message) }
            toast(e.message)
            null
        }
    }

    fun handleGoogleDriveOAuthRedirect(callbackUri: String) {
        val session = pendingDrivePkceSession ?: return
        pendingDrivePkceSession = null
        viewModelScope.launch {
            _uiState.update { it.copy(googleDriveBusy = true, googleDriveError = null) }
            try {
                val authCode = googleDrivePkceAuth.extractAndValidateAuthCode(callbackUri, session)
                val tokens = googleDrivePkceAuth.exchangeAuthCode(session, authCode)
                saveGoogleDriveTokens(tokens)
                val existing = cloudSourceDao.getAll().firstOrNull { it.kind == "gdrive" }
                if (existing == null) {
                    cloudSourceDao.upsert(
                        CloudSourceEntity(
                            name = "Google Drive",
                            kind = "gdrive",
                            url = GoogleDriveCloudProvider.DRIVE_API_BASE,
                            note = "مربوط عبر OAuth 2.0 PKCE (drive.file)",
                        ),
                    )
                }
                _uiState.update {
                    it.copy(
                        googleDriveConnected = true,
                        googleDriveClientId = tokens.clientId,
                        googleDriveBusy = false,
                        googleDriveError = null,
                    )
                }
                toast("تم ربط Google Drive بأمان")
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: SyncException) {
                _uiState.update { it.copy(googleDriveBusy = false, googleDriveError = e.message) }
                toast(e.message)
            } catch (_: Throwable) {
                _uiState.update {
                    it.copy(
                        googleDriveBusy = false,
                        googleDriveError = "تعذّر إكمال ربط Google Drive",
                    )
                }
            }
        }
    }

    fun openGoogleDriveBrowser() {
        viewModelScope.launch {
            val tokens = loadGoogleDriveTokens()
            if (tokens == null || !tokens.isConnected) {
                toast("اربط حساب Google Drive أولاً")
                return@launch
            }
            val existing = cloudSourceDao.getAll().firstOrNull { it.kind == "gdrive" }
            val source = if (existing != null) {
                existing
            } else {
                val id = cloudSourceDao.upsert(
                    CloudSourceEntity(
                        name = "Google Drive",
                        kind = "gdrive",
                        url = GoogleDriveCloudProvider.DRIVE_API_BASE,
                        note = "مربوط عبر OAuth 2.0 PKCE (drive.file)",
                    ),
                )
                CloudSourceEntity(
                    id = id,
                    name = "Google Drive",
                    kind = "gdrive",
                    url = GoogleDriveCloudProvider.DRIVE_API_BASE,
                    note = "مربوط عبر OAuth 2.0 PKCE (drive.file)",
                )
            }
            openCloudBrowser(source)
        }
    }

    fun disconnectGoogleDrive() {
        viewModelScope.launch {
            _uiState.update { it.copy(googleDriveBusy = true, googleDriveError = null) }
            val current = loadGoogleDriveTokens()
            withContext(Dispatchers.IO) {
                if (!current?.refreshToken.isNullOrBlank()) {
                    googleDrivePkceAuth.revokeToken(current!!.refreshToken)
                } else if (!current?.accessToken.isNullOrBlank()) {
                    googleDrivePkceAuth.revokeToken(current!!.accessToken)
                }
            }
            saveGoogleDriveTokens(null)
            pendingDrivePkceSession = null
            val gdriveSources = cloudSourceDao.getAll().filter { it.kind == "gdrive" }
            gdriveSources.forEach { cloudSourceDao.deleteById(it.id) }
            if (_uiState.value.cloudBrowserSource?.kind == "gdrive") {
                closeCloudBrowser()
            }
            _uiState.update {
                it.copy(
                    googleDriveConnected = false,
                    googleDriveBusy = false,
                    googleDriveError = null,
                )
            }
            toast("تم فصل Google Drive وإلغاء الجلسة")
        }
    }

    private fun resolveBrowsableProvider(source: CloudSourceEntity): BrowsableCloudProvider {
        return when (source.kind.trim().lowercase()) {
            "saf_folder" -> SafFolderCloudProvider(
                sourceId = "saf_${source.id}",
                sourceName = source.name,
                fileSystem = AndroidSafDocumentFileSystem(
                    context = context,
                    treeUri = Uri.parse(source.url),
                ),
            )
            "webdav" -> {
                val creds = sessionStore.getWebDavCredentials("dav_${source.id}")
                    ?: throw SyncException("auth", "أدخل بيانات الدخول لخادم WebDAV", 401)
                WebDavCloudProvider(
                    config = WebDavConfig(
                        sourceId = "dav_${source.id}",
                        sourceName = source.name,
                        serverUrl = source.url,
                        username = creds.username,
                    ),
                    password = creds.password,
                    transport = cloudHttpTransport,
                )
            }
            "gdrive" -> {
                val tokens = loadGoogleDriveTokens()
                    ?: throw SyncException("auth", "اربط حساب Google Drive أولاً", 401)
                GoogleDriveCloudProvider(
                    sourceId = "gd_${source.id}",
                    sourceName = source.name.ifBlank { "Google Drive" },
                    clientId = tokens.clientId,
                    tokenProvider = googleDriveTokenProvider,
                    transport = cloudHttpTransport,
                )
            }
            else -> throw SyncException("unsupported", "هذا المصدر لا يدعم تصفح الملفات")
        }
    }

    fun openCloudBrowser(source: CloudSourceEntity) {
        _uiState.update {
            it.copy(
                cloudBrowserSource = source,
                cloudBrowserPath = "",
                cloudBrowserItems = emptyList(),
                cloudBrowserError = null,
                cloudBrowserNotice = null,
                cloudBrowserNeedsAuth = false,
            )
        }
        refreshCloudBrowser(source = source, subPath = "")
    }

    fun closeCloudBrowser() {
        savedStateHandle.remove<Long>(KEY_CLOUD_BROWSER_SOURCE_ID)
        savedStateHandle.remove<String>(KEY_CLOUD_BROWSER_PATH)
        _uiState.update {
            it.copy(
                cloudBrowserSource = null,
                cloudBrowserPath = "",
                cloudBrowserItems = emptyList(),
                cloudBrowserLoading = false,
                cloudBrowserError = null,
                cloudBrowserNotice = null,
                cloudBrowserNeedsAuth = false,
            )
        }
    }

    fun navigateCloudBrowser(subPath: String) {
        val source = _uiState.value.cloudBrowserSource ?: return
        val clean = runCatching { CloudSecurityPolicy.normalizeSubPath(subPath) }.getOrDefault("")
        refreshCloudBrowser(source = source, subPath = clean)
    }

    fun refreshCloudBrowser(
        source: CloudSourceEntity? = _uiState.value.cloudBrowserSource,
        subPath: String = _uiState.value.cloudBrowserPath,
    ) {
        if (source == null) return
        viewModelScope.launch {
            savedStateHandle[KEY_CLOUD_BROWSER_SOURCE_ID] = source.id
            savedStateHandle[KEY_CLOUD_BROWSER_PATH] = subPath
            _uiState.update {
                it.copy(
                    cloudBrowserSource = source,
                    cloudBrowserPath = subPath,
                    cloudBrowserLoading = true,
                    cloudBrowserError = null,
                    cloudBrowserNeedsAuth = false,
                )
            }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val provider = resolveBrowsableProvider(source)
                    provider.listPath(subPath)
                }
            }
            result.onSuccess { items ->
                _uiState.update {
                    it.copy(
                        cloudBrowserLoading = false,
                        cloudBrowserItems = items,
                        cloudBrowserError = null,
                        cloudBrowserNeedsAuth = false,
                    )
                }
            }.onFailure { err ->
                val syncErr = err as? SyncException
                val needsAuth = syncErr?.code == "auth" && source.kind == "webdav"
                val message = syncErr?.message ?: "تعذّر تصفح المجلد"
                _uiState.update {
                    it.copy(
                        cloudBrowserLoading = false,
                        cloudBrowserItems = emptyList(),
                        cloudBrowserError = message,
                        cloudBrowserNeedsAuth = needsAuth,
                    )
                }
            }
        }
    }

    fun saveWebDavCredentialsForBrowser(sourceId: Long, username: String, password: String) {
        val cleanUser = username.trim()
        if (cleanUser.isEmpty()) {
            _uiState.update { it.copy(cloudBrowserError = "أدخل اسم المستخدم") }
            return
        }
        viewModelScope.launch {
            sessionStore.saveWebDavCredentialsAndPersist("dav_$sourceId", cleanUser, password)
            _uiState.update { it.copy(cloudBrowserNeedsAuth = false, cloudBrowserError = null) }
            val active = _uiState.value.cloudBrowserSource
            if (active != null && active.id == sourceId) {
                refreshCloudBrowser(source = active, subPath = _uiState.value.cloudBrowserPath)
            }
            toast("تم حفظ بيانات WebDAV مشفّرةً")
        }
    }

    fun createCloudBrowserFolder(folderName: String) {
        val source = _uiState.value.cloudBrowserSource ?: return
        val path = _uiState.value.cloudBrowserPath
        val cleanName = folderName.trim()
        if (cleanName.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(cloudBrowserLoading = true, cloudBrowserError = null, cloudBrowserNotice = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val provider = resolveBrowsableProvider(source)
                    provider.createDirectory(path, cleanName)
                }
            }
            result.onSuccess {
                _uiState.update { it.copy(cloudBrowserNotice = "تم إنشاء المجلد «$cleanName»") }
                refreshCloudBrowser(source = source, subPath = path)
            }.onFailure { err ->
                val syncErr = err as? SyncException
                _uiState.update {
                    it.copy(
                        cloudBrowserLoading = false,
                        cloudBrowserError = syncErr?.message ?: "تعذّر إنشاء المجلد",
                        cloudBrowserNeedsAuth = syncErr?.code == "auth" && source.kind == "webdav",
                    )
                }
            }
        }
    }

    fun uploadUriToCloudBrowser(uri: Uri) {
        val source = _uiState.value.cloudBrowserSource ?: return
        val path = _uiState.value.cloudBrowserPath
        viewModelScope.launch {
            _uiState.update { it.copy(cloudBrowserLoading = true, cloudBrowserError = null, cloudBrowserNotice = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = context.contentResolver
                    val displayName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    }?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment?.substringAfterLast('/').orEmpty().ifBlank { "file.bin" }
                    val mime = resolver.getType(uri) ?: "application/octet-stream"
                    val stream = resolver.openInputStream(uri)
                        ?: throw SyncException("saf_read_failed", "تعذّرت قراءة الملف المختار")
                    val bytes = stream.use { input ->
                        readStreamWithLimit(input, MAX_BROWSER_FILE_BYTES) {
                            SyncException("file_too_large", "حجم الملف يتجاوز الحد الآمن للرفع (50 م.ب)")
                        }
                    }
                    val provider = resolveBrowsableProvider(source)
                    provider.putAt(path, displayName, bytes, mime)
                    displayName
                }
            }
            result.onSuccess { name ->
                _uiState.update { it.copy(cloudBrowserNotice = "تم رفع «$name» بنجاح") }
                refreshCloudBrowser(source = source, subPath = path)
            }.onFailure { err ->
                val syncErr = err as? SyncException
                _uiState.update {
                    it.copy(
                        cloudBrowserLoading = false,
                        cloudBrowserError = syncErr?.message ?: "فشل رفع الملف",
                        cloudBrowserNeedsAuth = syncErr?.code == "auth" && source.kind == "webdav",
                    )
                }
            }
        }
    }

    fun downloadCloudBrowserFileToUri(item: CloudStorageItem, targetUri: Uri) {
        val source = _uiState.value.cloudBrowserSource ?: return
        val path = _uiState.value.cloudBrowserPath
        viewModelScope.launch {
            _uiState.update { it.copy(cloudBrowserLoading = true, cloudBrowserError = null, cloudBrowserNotice = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val provider = resolveBrowsableProvider(source)
                    val bytes = provider.getAt(path, item.name)
                    val out = context.contentResolver.openOutputStream(targetUri, "wt")
                        ?: throw SyncException("saf_write_failed", "تعذّر حفظ الملف في الموقع المختار")
                    out.use { it.write(bytes) }
                }
            }
            result.onSuccess {
                _uiState.update {
                    it.copy(
                        cloudBrowserLoading = false,
                        cloudBrowserNotice = "تم تنزيل «${item.name}» بنجاح",
                    )
                }
            }.onFailure { err ->
                val syncErr = err as? SyncException
                _uiState.update {
                    it.copy(
                        cloudBrowserLoading = false,
                        cloudBrowserError = syncErr?.message ?: "تعذّر تنزيل الملف",
                        cloudBrowserNeedsAuth = syncErr?.code == "auth" && source.kind == "webdav",
                    )
                }
            }
        }
    }

    fun renameCloudBrowserEntry(item: CloudStorageItem, newName: String) {
        val source = _uiState.value.cloudBrowserSource ?: return
        val path = _uiState.value.cloudBrowserPath
        val cleanNew = newName.trim()
        if (cleanNew.isEmpty() || cleanNew == item.name) return
        viewModelScope.launch {
            _uiState.update { it.copy(cloudBrowserLoading = true, cloudBrowserError = null, cloudBrowserNotice = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val provider = resolveBrowsableProvider(source)
                    provider.renameAt(path, item.name, cleanNew)
                }
            }
            result.onSuccess {
                _uiState.update { it.copy(cloudBrowserNotice = "تمت إعادة التسمية إلى «$cleanNew»") }
                refreshCloudBrowser(source = source, subPath = path)
            }.onFailure { err ->
                val syncErr = err as? SyncException
                _uiState.update {
                    it.copy(
                        cloudBrowserLoading = false,
                        cloudBrowserError = syncErr?.message ?: "تعذّرت إعادة التسمية",
                        cloudBrowserNeedsAuth = syncErr?.code == "auth" && source.kind == "webdav",
                    )
                }
            }
        }
    }

    fun deleteCloudBrowserEntry(item: CloudStorageItem) {
        val source = _uiState.value.cloudBrowserSource ?: return
        val path = _uiState.value.cloudBrowserPath
        viewModelScope.launch {
            _uiState.update { it.copy(cloudBrowserLoading = true, cloudBrowserError = null, cloudBrowserNotice = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val provider = resolveBrowsableProvider(source)
                    provider.deleteAt(path, item.name)
                }
            }
            result.onSuccess {
                _uiState.update { it.copy(cloudBrowserNotice = "تم حذف «${item.name}»") }
                refreshCloudBrowser(source = source, subPath = path)
            }.onFailure { err ->
                val syncErr = err as? SyncException
                _uiState.update {
                    it.copy(
                        cloudBrowserLoading = false,
                        cloudBrowserError = syncErr?.message ?: "فشل الحذف",
                        cloudBrowserNeedsAuth = syncErr?.code == "auth" && source.kind == "webdav",
                    )
                }
            }
        }
    }

    fun getWebDavUsernameHint(sourceId: Long): String =
        sessionStore.getWebDavCredentials("dav_$sourceId")?.username.orEmpty()

    // ----- Admin Control Panel -----

    fun unlockAdmin(password: String) {
        val lockMs = sessionStore.getAdminLockRemainingMs()
        if (lockMs > 0L) {
            val sec = (lockMs / 1000L).coerceAtLeast(1L)
            _uiState.update { it.copy(adminLockError = "الحساب مقفل مؤقتاً (${sec}ث) بسبب محاولات خاطئة") }
            return
        }
        viewModelScope.launch {
            if (sessionStore.verifyAdminPasswordAsync(password)) {
                _uiState.update { it.copy(adminUnlocked = true, adminLockError = null) }
                logEvent("INFO", "admin", "تم فتح لوحة الإدارة")
            } else {
                _uiState.update { it.copy(adminLockError = "كلمة المرور غير صحيحة") }
                logEvent("WARN", "admin", "محاولة فاشلة لفتح لوحة الإدارة")
            }
        }
    }

    fun setupAdminPassword(password: String) {
        if (password.length < 4) {
            _uiState.update { it.copy(adminLockError = "كلمة المرور 4 أحرف/أرقام على الأقل") }
            return
        }
        viewModelScope.launch {
            sessionStore.setAdminPasswordAsync(password)
            _uiState.update { it.copy(adminPasswordSet = true, adminUnlocked = true, adminLockError = null) }
            logEvent("INFO", "admin", "تم إعداد كلمة مرور الإدارة المحلية")
        }
    }

    fun lockAdmin() {
        sessionStore.clearAdminSession()
        _uiState.update { it.copy(adminUnlocked = false) }
    }

    fun changeAdminPassword(currentPassword: String, newPassword: String, onDone: (Boolean) -> Unit = {}) {
        if (newPassword.length < 4) {
            toast("كلمة المرور الجديدة 4 أحرف/أرقام على الأقل")
            onDone(false)
            return
        }
        viewModelScope.launch {
            if (_uiState.value.adminPasswordSet && !sessionStore.verifyAdminPasswordAsync(currentPassword)) {
                toast("كلمة المرور الحالية غير صحيحة")
                logEvent("WARN", "admin", "فشل تغيير كلمة مرور لوحة الإدارة")
                onDone(false)
                return@launch
            }
            sessionStore.setAdminPasswordAsync(newPassword)
            _uiState.update { it.copy(adminPasswordSet = true, adminLockError = null) }
            logEvent("INFO", "admin", "تم تغيير كلمة مرور لوحة الإدارة")
            toast("تم تحديث كلمة المرور بنجاح")
            onDone(true)
        }
    }

    fun factoryResetLocalData() {
        viewModelScope.launch {
            val snapShortcuts = _uiState.value.shortcuts
            val snapNotes = _uiState.value.notes
            val snapSources = _uiState.value.cloudSources
            withContext(Dispatchers.IO) {
                snapShortcuts.forEach { desktopDao.deleteById(it.id) }
                snapNotes.forEach { noteDao.deleteById(it.id) }
                snapSources.forEach { cloudSourceDao.deleteById(it.id) }
                logDao.clearAll()
            }
            sessionStore.clearAdminSession()
            _uiState.update { it.copy(adminUnlocked = false, adminLockError = null) }
            toast("تمت إعادة ضبط البيانات المحلية بنجاح")
        }
    }

    fun setLanguage(lang: String) {
        val normalized = if (lang == "en") "en" else "ar"
        viewModelScope.launch { preferencesDataStore.setLanguage(normalized) }
    }

    fun dismissWelcomeAddonsPrompt() {
        viewModelScope.launch { preferencesDataStore.setWelcomeAddonsDismissed(true) }
    }

    fun toggleLanguage() {
        val next = if (_uiState.value.language == "en") "ar" else "en"
        setLanguage(next)
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch { preferencesDataStore.setThemeMode(mode) }
    }

    fun setDynamicColors(enabled: Boolean) {
        viewModelScope.launch { preferencesDataStore.setDynamicColors(enabled) }
    }

    fun setOwnerAudioAlerts(enabled: Boolean) {
        viewModelScope.launch { preferencesDataStore.setOwnerAudioAlerts(enabled) }
    }

    fun saveSyncSettings(repo: String, branch: String) {
        val cleanRepo = repo.trim()
        if (cleanRepo.isNotEmpty() && SyncConfigHelper.parseOwnerRepo(cleanRepo) == null) {
            toast("صيغة المستودع غير صالحة (المتوقع owner/repo)")
            return
        }
        val cleanBranch = branch.trim().ifBlank { "main" }
        if (!EncryptedGitHubSyncEngine.BRANCH_RE.matches(cleanBranch) || ".." in cleanBranch) {
            toast("اسم الفرع غير صالح")
            return
        }
        viewModelScope.launch {
            sessionStore.setSyncRepoAndPersist(cleanRepo)
            sessionStore.setSyncBranchAndPersist(cleanBranch)
            _uiState.update {
                it.copy(
                    syncRepo = sessionStore.getSyncRepo(),
                    syncBranch = sessionStore.getSyncBranch(),
                    syncStatusText = if (cleanRepo.isEmpty()) "تم مسح المستودع" else "تم حفظ إعدادات المستودع",
                )
            }
            toast(if (cleanRepo.isEmpty()) "تم مسح إعدادات المستودع" else "تم حفظ إعدادات المزامنة")
        }
    }

    fun saveGithubPat(rawPat: String) {
        val clean = rawPat.trim()
        if (clean.isEmpty()) {
            viewModelScope.launch {
                sessionStore.setGithubPatAndPersist(null)
                _uiState.update { it.copy(hasGithubPat = false, syncStatusText = "تم مسح رمز GitHub") }
                toast("تم مسح رمز GitHub")
            }
            return
        }
        if (!EncryptedGitHubSyncEngine.TOKEN_RE.matches(clean)) {
            toast("صيغة رمز GitHub غير صحيحة")
            return
        }
        viewModelScope.launch {
            val persisted = sessionStore.setGithubPatAndPersist(clean)
            _uiState.update {
                it.copy(
                    hasGithubPat = true,
                    syncStatusText = if (persisted) {
                        "تم حفظ الرمز مشفّراً على الجهاز"
                    } else {
                        "تم حفظ الرمز في الجلسة مؤقتاً — تعذّر التثبيت المشفّر حالياً"
                    },
                )
            }
            toast(if (persisted) "تم حفظ رمز GitHub بأمان" else "تعذّر حفظ رمز GitHub على القرص حالياً")
        }
    }

    private fun buildSyncConfig(): GitHubSyncConfig? {
        val parsed = SyncConfigHelper.parseOwnerRepo(sessionStore.getSyncRepo()) ?: return null
        val meta = SyncConfigHelper.loadSyncMeta(syncMetaFile)
        return GitHubSyncConfig(
            owner = parsed.first,
            repo = parsed.second,
            branch = sessionStore.getSyncBranch(),
            path = SyncConfigHelper.DEFAULT_SYNC_FILE_PATH,
            autoSync = meta.autoSyncEnabled,
            lastSha = meta.lastSha,
            lastSyncMs = meta.lastSyncMs,
            lastFingerprint = meta.lastFingerprint,
        )
    }

    fun testGithubSync() {
        val pat = sessionStore.getGithubPat()?.takeIf { it.isNotBlank() }
        if (pat == null) {
            toast("أدخل رمز GitHub (PAT) أولاً")
            return
        }
        val config = buildSyncConfig()
        if (config == null) {
            toast("تحقق من صيغة المستودع (owner/repo)")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(syncBusy = true, syncStatusText = "جارٍ فحص المستودع والفرع...") }
            runCatching { githubSyncEngine.testConnection(config, pat) }
                .onSuccess { res ->
                    val warn = if (res.warnings.isNotEmpty()) " — تنبيه: ${res.warnings.joinToString(" ")}" else ""
                    val visibility = if (res.isPrivate) "خاص" else "عام"
                    _uiState.update {
                        it.copy(
                            syncBusy = false,
                            syncStatusText = "الاتصال ناجح ✅ (${res.fullName} · $visibility)$warn",
                        )
                    }
                    logEvent("INFO", "sync", "نجاح اختبار اتصال GitHub")
                }
                .onFailure { err ->
                    val msg = if (err is SyncException) err.message else parseApiError(err)
                    _uiState.update { it.copy(syncBusy = false, syncStatusText = "فشل الاتصال: $msg") }
                    toast(msg)
                }
        }
    }

    fun pushEncryptedGithubSync(passphrase: String, force: Boolean = false) {
        val pat = sessionStore.getGithubPat()?.takeIf { it.isNotBlank() }
        if (pat == null) {
            toast("أدخل رمز GitHub (PAT) أولاً")
            return
        }
        if (!SyncConfigHelper.isValidPassphraseForSync(passphrase)) {
            toast("عبارة التشفير يجب ألا تقل عن 8 أحرف")
            return
        }
        val config = buildSyncConfig()
        if (config == null) {
            toast("تحقق من صيغة المستودع (owner/repo)")
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    syncBusy = true,
                    pendingSyncConflict = false,
                    syncStatusText = "جارٍ التشفير (PBKDF2 600k + AES-GCM) والرفع...",
                )
            }
            runCatching {
                val payload = exportBackupJson()
                githubSyncEngine.push(
                    config = config,
                    token = pat,
                    passphrase = passphrase,
                    payloadJson = payload,
                    payloadDataJsonForFingerprint = payload,
                    force = force,
                )
            }.onSuccess { outcome ->
                when (outcome) {
                    is SyncPushOutcome.Pushed -> {
                        val updated = outcome.updatedConfig
                        SyncConfigHelper.saveSyncMeta(
                            syncMetaFile,
                            LocalSyncMeta(
                                lastSha = updated.lastSha,
                                lastSyncMs = updated.lastSyncMs,
                                lastFingerprint = updated.lastFingerprint,
                                autoSyncEnabled = updated.autoSync,
                            ),
                        )
                        _uiState.update {
                            it.copy(
                                syncBusy = false,
                                pendingSyncConflict = false,
                                syncLastAtText = formatSyncTime(updated.lastSyncMs),
                                syncStatusText = "تم رفع النسخة المشفّرة بنجاح ✅",
                            )
                        }
                        toast("تم رفع النسخة المشفّرة إلى GitHub")
                        logEvent("INFO", "sync", "رفع نسخة مشفّرة v2 إلى GitHub")
                    }
                    is SyncPushOutcome.Conflict -> {
                        _uiState.update {
                            it.copy(
                                syncBusy = false,
                                pendingSyncConflict = true,
                                syncStatusText = "تعارض: توجد نسخة أحدث في المستودع. اسحبها أولاً أو أكّد الاستبدال.",
                            )
                        }
                    }
                }
            }.onFailure { err ->
                val msg = if (err is SyncException) err.message else parseApiError(err)
                _uiState.update { it.copy(syncBusy = false, syncStatusText = "فشل الرفع: $msg") }
                toast(msg)
            }
        }
    }

    fun pullEncryptedGithubSync(passphrase: String) {
        val pat = sessionStore.getGithubPat()?.takeIf { it.isNotBlank() }
        if (pat == null) {
            toast("أدخل رمز GitHub (PAT) أولاً")
            return
        }
        if (!SyncConfigHelper.isValidPassphraseForSync(passphrase)) {
            toast("عبارة التشفير يجب ألا تقل عن 8 أحرف")
            return
        }
        val config = buildSyncConfig()
        if (config == null) {
            toast("تحقق من صيغة المستودع (owner/repo)")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(syncBusy = true, syncStatusText = "جارٍ السحب وفك التشفير...") }
            runCatching {
                githubSyncEngine.fetchAndDecryptRemote(config, pat, passphrase)
            }.onSuccess { preview ->
                val existingMeta = SyncConfigHelper.loadSyncMeta(syncMetaFile)
                SyncConfigHelper.saveSyncMeta(
                    syncMetaFile,
                    existingMeta.copy(
                        lastSha = preview.remoteSha,
                        lastSyncMs = System.currentTimeMillis(),
                    ),
                )
                _uiState.update {
                    it.copy(
                        syncBusy = false,
                        pendingRestoreJson = preview.decryptedPayloadJson,
                        syncLastAtText = formatSyncTime(System.currentTimeMillis()),
                        syncStatusText = "تم فك تشفير النسخة السحابية (${preview.document.updatedAt}) — أكّد الاستعادة.",
                    )
                }
            }.onFailure { err ->
                val msg = if (err is SyncException) err.message else parseApiError(err)
                _uiState.update { it.copy(syncBusy = false, syncStatusText = "فشل السحب: $msg") }
                toast(msg)
            }
        }
    }

    fun confirmRestorePendingSync() {
        val pending = _uiState.value.pendingRestoreJson ?: return
        _uiState.update { it.copy(pendingRestoreJson = null, pendingSyncConflict = false) }
        importBackupJson(pending)
    }

    fun dismissPendingRestore() {
        _uiState.update { it.copy(pendingRestoreJson = null, pendingSyncConflict = false) }
    }

    fun setAutoSyncEnabled(enabled: Boolean) {
        val meta = SyncConfigHelper.loadSyncMeta(syncMetaFile)
        SyncConfigHelper.saveSyncMeta(syncMetaFile, meta.copy(autoSyncEnabled = enabled))
        if (enabled) {
            syncScheduler.schedulePeriodicSync()
            _uiState.update {
                it.copy(
                    autoSyncEnabled = true,
                    syncStatusText = "المزامنة الخلفية مفعّلة (فحص دوري آمن دون تخزين عبارة التشفير)",
                )
            }
            toast("تم تفعيل الفحص الدوري للمزامنة")
        } else {
            syncScheduler.cancelAllSync()
            _uiState.update {
                it.copy(
                    autoSyncEnabled = false,
                    syncStatusText = "المزامنة الخلفية متوقفة",
                )
            }
            toast("تم إيقاف المزامنة الخلفية")
        }
    }

    fun clearLogs() {
        viewModelScope.launch {
            logDao.clearAll()
            toast("تم مسح السجل")
        }
    }

    suspend fun exportBackupJson(): String {
        val shortcuts = desktopDao.getAll().map {
            BackupShortcutItem(it.id, it.name, it.icon, it.kind, it.target, it.version, it.description, it.sha256, it.sortOrder)
        }
        val notes = noteDao.getAll().map { BackupNoteItem(it.title, it.body, it.pinned) }
        val sources = cloudSourceDao.getAll().map { BackupCloudSourceItem(it.name, it.kind, it.url, it.note) }
        return json.encodeToString(LocalBackupSnapshot(shortcuts = shortcuts, notes = notes, cloudSources = sources))
    }

    suspend fun exportEncryptedBackupJson(passphrase: String): Result<String> {
        if (!SyncConfigHelper.isValidPassphraseForSync(passphrase)) {
            return Result.failure(IllegalArgumentException("عبارة التشفير يجب ألا تقل عن 8 أحرف"))
        }
        _uiState.update { it.copy(backupBusy = true) }
        return try {
            val plaintext = exportBackupJson()
            val envelope = AlaisaiCryptoEngine.encryptBackup(
                plaintext = plaintext,
                passphrase = passphrase,
            )
            Result.success(json.encodeToString(envelope))
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            _uiState.update { it.copy(backupBusy = false) }
        }
    }

    fun classifyImportedBackup(raw: String): BackupPayloadKind =
        SyncConfigHelper.classifyBackupPayload(raw)

    fun importBackupJson(raw: String, passphrase: String? = null, saveSafetySnapshot: Boolean = true) {
        if (raw.toByteArray(Charsets.UTF_8).size > SyncConfigHelper.MAX_BACKUP_BYTES) {
            toast("حجم ملف النسخة يتجاوز الحد المسموح (12 م.ب)")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(backupBusy = true) }
            try {
                val payloadJson = when (SyncConfigHelper.classifyBackupPayload(raw)) {
                    BackupPayloadKind.ENCRYPTED_V2 -> {
                        val pw = passphrase.orEmpty()
                        if (!SyncConfigHelper.isValidPassphraseForSync(pw)) {
                            toast("أدخل عبارة التشفير (8 أحرف فأكثر) لفك النسخة المشفّرة")
                            return@launch
                        }
                        val envelope = json.decodeFromString(BackupEnvelopeV2.serializer(), raw)
                        AlaisaiCryptoEngine.decryptBackup(envelope, pw)
                    }
                    BackupPayloadKind.PLAIN_SNAPSHOT -> raw
                    BackupPayloadKind.INVALID -> {
                        toast("ملف النسخة الاحتياطية غير صالح")
                        return@launch
                    }
                }
                val snap = json.decodeFromString<LocalBackupSnapshot>(payloadJson)
                // Save an automatic rolling safety snapshot before overwriting local records.
                if (saveSafetySnapshot) {
                    val currentRaw = runCatching { exportBackupJson() }.getOrNull()
                    if (!currentRaw.isNullOrBlank()) {
                        withContext(Dispatchers.IO) {
                            rollingBackupStore.saveSnapshot(currentRaw, reason = "قبل الاستعادة")
                        }
                    }
                }
                desktopDao.upsertAll(
                    snap.shortcuts.map {
                        DesktopShortcutEntity(it.id, it.name, it.icon, it.kind, it.target, it.version, it.description, it.sha256, it.sortOrder)
                    },
                )
                snap.notes.forEach {
                    noteDao.upsert(NoteItemEntity(title = it.title, body = it.body, pinned = it.pinned))
                }
                snap.cloudSources.forEach {
                    cloudSourceDao.upsert(CloudSourceEntity(name = it.name, kind = it.kind, url = it.url, note = it.note))
                }
                refreshRollingBackups()
                toast("تمت استعادة ${snap.shortcuts.size} تطبيق و${snap.notes.size} ملاحظة")
                logEvent("INFO", "backup", "استعادة نسخة احتياطية محلية")
            } catch (_: Throwable) {
                toast("تعذّر فك التشفير أو ملف النسخة غير صالح")
            } finally {
                _uiState.update { it.copy(backupBusy = false) }
            }
        }
    }

    fun refreshRollingBackups() {
        viewModelScope.launch(Dispatchers.IO) {
            val list = rollingBackupStore.listSnapshots()
            _uiState.update { it.copy(rollingBackups = list) }
        }
    }

    fun createRollingBackupNow(reason: String = "يدوية") {
        viewModelScope.launch {
            _uiState.update { it.copy(backupBusy = true) }
            try {
                val raw = exportBackupJson()
                val res = withContext(Dispatchers.IO) {
                    rollingBackupStore.saveSnapshot(raw, reason = reason)
                }
                when (res) {
                    is RollingBackupSaveResult.Saved -> {
                        toast("تم حفظ نقطة استعادة محلية")
                        logEvent("INFO", "backup", "إنشاء نسخة احتياطية دوّارة محلية")
                    }
                    is RollingBackupSaveResult.SkippedDuplicate -> {
                        toast("النسخة الحالية مطابقة لآخر نقطة استعادة محفوظة")
                    }
                    is RollingBackupSaveResult.Rejected -> toast(res.reason)
                }
                refreshRollingBackups()
            } catch (_: Throwable) {
                toast("تعذّر إنشاء نقطة الاستعادة المحلية")
            } finally {
                _uiState.update { it.copy(backupBusy = false) }
            }
        }
    }

    fun restoreRollingBackup(id: String) {
        viewModelScope.launch {
            val raw = withContext(Dispatchers.IO) { rollingBackupStore.readSnapshot(id) }
            if (raw.isNullOrBlank()) {
                toast("تعذّر التحقق من سلامة نقطة الاستعادة أو أنها تالفة")
                refreshRollingBackups()
                return@launch
            }
            importBackupJson(raw = raw, saveSafetySnapshot = false)
        }
    }

    fun deleteRollingBackup(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = rollingBackupStore.deleteSnapshot(id)
            refreshRollingBackups()
            if (ok) toast("تم حذف نقطة الاستعادة")
        }
    }

    /**
     * Reads GitHub PAT strictly on demand from Keystore/Tink (never cached inside Compose state).
     */
    fun getGithubPatForSession(): String? = sessionStore.getGithubPat()

    /**
     * Reads/writes Alaisai Cloud key (`alc_...`) on demand from Keystore/Tink for GitFlash Cloud mode.
     */
    fun getCloudKeyForSession(): String? = sessionStore.getCloudKey()

    fun saveCloudKeyForSession(key: String?) {
        val clean = key?.trim()?.takeIf { it.isNotBlank() }
        viewModelScope.launch {
            sessionStore.setCloudKeyAndPersist(clean)
            _uiState.update { it.copy(hasCloudKey = !clean.isNullOrBlank()) }
        }
    }

    /**
     * Persistent non-secret checkpoint store for resumable chunked uploads (GitHub & Alaisai Cloud).
     */
    fun getUploadProgressStore(): io.github.bakil309275.alaisai.feature.sync.UploadProgressStore = _uploadProgressStore

    /**
     * Publishes `control/channel.json` directly to the configured GitHub repository
     * using the encrypted PAT stored in Keystore/Tink (never leaks secrets in logs or errors).
     */
    fun publishChannelJsonToGitHub(
        channelJson: String,
        onResult: (Result<String>) -> Unit,
    ) {
        val pat = sessionStore.getGithubPat()?.takeIf { it.isNotBlank() }
        if (pat == null) {
            onResult(Result.failure(IllegalStateException("أدخل رمز GitHub (PAT) في تبويب المزامنة أولاً")))
            return
        }
        val parsedRepo = SyncConfigHelper.parseOwnerRepo(sessionStore.getSyncRepo())
        if (parsedRepo == null) {
            onResult(Result.failure(IllegalStateException("تحقق من صيغة المستودع (owner/repo) في تبويب المزامنة")))
            return
        }
        val branch = sessionStore.getSyncBranch().ifBlank { "main" }
        val (owner, repo) = parsedRepo
        val targetPath = "control/channel.json"
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val transport = OkHttpGitHubHttpTransport()
                    val apiPath = "${GitHubApiSupport.repoBasePath(owner, repo)}/contents/${GitHubApiSupport.encodePath(targetPath)}"
                    val getRes = GitHubApiSupport.callGitHub(
                        transport = transport,
                        token = pat,
                        path = "$apiPath?ref=${GitHubApiSupport.encodeSegment(branch)}",
                        method = "GET",
                    )
                    val existingSha = if (getRes.statusCode == 200) {
                        runCatching {
                            json.parseToJsonElement(getRes.body).jsonObject["sha"]?.jsonPrimitive?.content
                        }.getOrNull()
                    } else if (getRes.statusCode == 404) {
                        null
                    } else {
                        throw SyncException("http_${getRes.statusCode}", "تعذّر فحص ملف القناة الحالي (HTTP ${getRes.statusCode})", getRes.statusCode)
                    }
                    val contentB64 = Base64.encodeToString(channelJson.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                    val putPayload = buildJsonObject {
                        put("message", "chore(channel): update control/channel.json from native app")
                        put("content", contentB64)
                        put("branch", branch)
                        if (!existingSha.isNullOrBlank()) {
                            put("sha", existingSha)
                        }
                    }.toString()
                    val putRes = GitHubApiSupport.callGitHub(
                        transport = transport,
                        token = pat,
                        path = apiPath,
                        method = "PUT",
                        body = putPayload,
                    )
                    if (!putRes.isSuccessful) {
                        throw SyncException("http_${putRes.statusCode}", "فشل نشر channel.json (HTTP ${putRes.statusCode})", putRes.statusCode)
                    }
                    "تم نشر control/channel.json إلى $owner/$repo ($branch) ✅"
                }
            }
            result.onSuccess {
                logEvent("INFO", "channel", "نشر control/channel.json إلى GitHub")
            }.onFailure { err ->
                logEvent("ERROR", "channel", "فشل نشر channel.json: ${err.message ?: "خطأ"}")
            }
            onResult(result)
        }
    }

    /**
     * Publishes an imported `addon` or created `html` desktop app to the configured GitHub repository
     * in a single atomic commit (`force = false`):
     * - `addons/<id>/<file>` (readable source folder)
     * - `catalog/addons/p-<sha12>.alaisai-addon.json` (Store bundle)
     * - `catalog/index.json` (merged with exact SHA-256 so all clients receive it & updates)
     */
    fun publishAddonToRepository(
        shortcut: DesktopShortcutEntity,
        onResult: (Result<String>) -> Unit,
    ) {
        if (!_uiState.value.hasOwnerKey) {
            onResult(Result.failure(IllegalStateException("يتطلب النشر للمتجر دخول المالك أولاً")))
            return
        }
        val pat = sessionStore.getGithubPat()?.takeIf { it.isNotBlank() }
        if (pat == null) {
            onResult(Result.failure(IllegalStateException("أدخل رمز GitHub (PAT) في تبويب المزامنة أولاً")))
            return
        }
        val parsedRepo = SyncConfigHelper.parseOwnerRepo(sessionStore.getSyncRepo())
        if (parsedRepo == null) {
            onResult(Result.failure(IllegalStateException("تحقق من صيغة المستودع (owner/repo) في تبويب المزامنة")))
            return
        }
        val branch = sessionStore.getSyncBranch().ifBlank { "main" }
        val (owner, repo) = parsedRepo

        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val pkg = when (shortcut.kind.lowercase(Locale.US)) {
                        CustomDesktopAppHelper.TYPE_HTML -> {
                            val pkgJson = CustomDesktopAppHelper.buildHtmlAddonPackageJson(
                                id = shortcut.id,
                                name = shortcut.name,
                                icon = shortcut.icon,
                                htmlContent = shortcut.target,
                                version = shortcut.version,
                                description = shortcut.description,
                            )
                            val valRes = AddonPackageValidator.validateJson(pkgJson)
                            (valRes as? io.github.bakil309275.alaisai.feature.addons.AddonValidationResult.Valid)?.pkg
                                ?: error("فشل التحقق من حزمة HTML قبل النشر")
                        }
                        CustomDesktopAppHelper.TYPE_ADDON -> {
                            localAddonPackageStore.loadValidatedPackage(shortcut.id)
                                ?: error("تعذّر العثور على ملفات الإضافة محلياً. أعد استيرادها ثم انشرها.")
                        }
                        else -> error("يمكن نشر الإضافات وتطبيقات HTML/JS فقط")
                    }

                    val transport = OkHttpGitHubHttpTransport()
                    val catApiPath = "${GitHubApiSupport.repoBasePath(owner, repo)}/contents/${GitHubApiSupport.encodePath(RepoCatalogPublishHelper.CATALOG_INDEX_PATH)}"
                    val getRes = GitHubApiSupport.callGitHub(
                        transport = transport,
                        token = pat,
                        path = "$catApiPath?ref=${GitHubApiSupport.encodeSegment(branch)}",
                        method = "GET",
                    )
                    val existingCatalogJson = if (getRes.statusCode == 200) {
                        runCatching {
                            val b64 = json.parseToJsonElement(getRes.body).jsonObject["content"]?.jsonPrimitive?.content.orEmpty()
                                .replace("\n", "").replace("\r", "")
                            String(Base64.decode(b64, Base64.DEFAULT), Charsets.UTF_8)
                        }.getOrNull()
                    } else if (getRes.statusCode == 404) {
                        null
                    } else {
                        throw SyncException("http_${getRes.statusCode}", "تعذّر قراءة catalog/index.json (HTTP ${getRes.statusCode})", getRes.statusCode)
                    }

                    val (entry, publishFiles) = RepoCatalogPublishHelper.buildPublishPlan(
                        pkg = pkg,
                        existingCatalogIndexJson = existingCatalogJson,
                    )
                    val commitEntries = publishFiles.map { pf ->
                        GitFlashCommitEntry(
                            path = pf.repoPath,
                            base64Content = Base64.encodeToString(pf.contentBytes, Base64.NO_WRAP),
                        )
                    }
                    val engine = GitFlashEngine(transport)
                    val commitRes = engine.commitAtomic(
                        ref = GitFlashRepoRef(owner = owner, repo = repo, branch = branch),
                        token = pat,
                        entries = commitEntries,
                        message = "feat(addons): publish ${entry.id} v${entry.version} to addons/ and catalog/",
                    )
                    if (commitRes.committed) {
                        "تم نشر «${entry.name}» v${entry.version} إلى addons/ والمتجر في $owner/$repo ✅"
                    } else {
                        "«${entry.name}» v${entry.version} محدّث بالفعل في المستودع"
                    }
                }
            }
            result.onSuccess { msg ->
                logEvent("INFO", "addons-publish", msg)
                refreshCatalog()
            }.onFailure { err ->
                logEvent("ERROR", "addons-publish", "فشل نشر إضافة: ${err.message ?: "خطأ"}")
            }
            onResult(result)
        }
    }

    fun loadAddonShas(): Map<String, Map<String, String>> =
        SyncConfigHelper.loadSyncMeta(syncMetaFile).addonShas

    fun saveAddonShas(updated: Map<String, Map<String, String>>) {
        val current = SyncConfigHelper.loadSyncMeta(syncMetaFile)
        SyncConfigHelper.saveSyncMeta(syncMetaFile, current.copy(addonShas = updated))
    }

    /**
     * Loads locally installed (non-catalog) verified add-on packages for [RepoAddonsMirrorEngine].
     */
    fun loadLocalAddonsForMirror(): List<MirrorLocalAddon> =
        localAddonPackageStore.listVerifiedPackages().map { (pkg, _) ->
            MirrorLocalAddon(
                name = pkg.id,
                source = "local",
                files = pkg.files.map { f ->
                    MirrorAddonFile(name = f.name, content = f.content, isBinary = f.isBinary)
                },
            )
        }

    /**
     * Validates and persists a downloaded remote `.alaisai-addon.json` package and updates Room.
     */
    suspend fun installVerifiedAddonJson(rawJson: String, source: String = "repo"): AddonStoreSaveResult {
        val bytes = rawJson.toByteArray(Charsets.UTF_8)
        val outcome = localAddonPackageStore.saveValidated(
            rawJson = rawJson,
            expectedSha256 = null,
            rawBytesForHash = bytes,
        )
        if (outcome is AddonStoreSaveResult.Saved) {
            val pkg = outcome.pkg
            val nextOrder = (_uiState.value.shortcuts.maxOfOrNull { it.sortOrder } ?: 0) + 1
            addonPackageMetaDao.upsert(
                AddonPackageMetaEntity(
                    addonId = pkg.id,
                    name = pkg.manifest.name,
                    icon = pkg.manifest.icon,
                    version = pkg.manifest.version,
                    description = pkg.manifest.description,
                    author = pkg.manifest.author,
                    source = source,
                    fileCount = pkg.files.size,
                    totalChars = pkg.totalChars,
                    sha256 = outcome.fileSha256,
                    storageDirRelPath = outcome.storageRelPath,
                ),
            )
            desktopDao.upsert(
                DesktopShortcutEntity(
                    id = pkg.id,
                    name = pkg.manifest.name,
                    icon = pkg.manifest.icon,
                    kind = "addon",
                    target = outcome.storageRelPath,
                    version = pkg.manifest.version,
                    description = pkg.manifest.description,
                    sha256 = outcome.fileSha256,
                    sortOrder = nextOrder,
                ),
            )
            logEvent("INFO", "repo-addons", "تم تنزيل والتحقق من إضافة: ${pkg.manifest.name}")
        }
        return outcome
    }

    /**
     * Fetches pending login / password-reset challenges awaiting trusted-device approval (`GET /v1/guard/pending`).
     */
    fun refreshPendingGuardChallenges() {
        if (sessionStore.getUserToken().isNullOrBlank()) return
        viewModelScope.launch {
            runCatching { api.getPendingGuardChallenges() }
                .onSuccess { res ->
                    _uiState.update { it.copy(pendingGuardChallenges = res.items) }
                }
        }
    }

    /**
     * Approves or denies a pending trusted-device challenge (`POST /v1/guard/answer`).
     * Validates the 16-hex challenge ID before dispatching.
     */
    fun answerGuardChallenge(id: String, approve: Boolean) {
        if (!EcoContractRules.isValidGuardChallengeId(id)) {
            _uiState.update { it.copy(authError = "معرّف طلب التأكيد غير صالح") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(guardAnswerBusy = true, authError = null) }
            runCatching {
                api.answerGuardChallenge(GuardAnswerRequest(id = id, yes = approve))
            }.onSuccess { res ->
                val code = res.code.takeIf { it.isNotBlank() && approve }
                _uiState.update { state ->
                    state.copy(
                        guardAnswerBusy = false,
                        pendingGuardChallenges = state.pendingGuardChallenges.filterNot { it.id == id },
                        guardAnswerCode = code ?: state.guardAnswerCode,
                        authNotice = if (approve) {
                            if (code != null) "تمت الموافقة — رمز التحقق: $code"
                            else "تمت الموافقة على الطلب الأمني ✅"
                        } else {
                            "تم رفض الطلب وحظر الجهاز المشتبه به 🛡️"
                        },
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(guardAnswerBusy = false, authError = parseApiError(err)) }
            }
        }
    }

    fun clearGuardAnswerCode() {
        _uiState.update { it.copy(guardAnswerCode = null) }
    }

    private fun parseApiError(t: Throwable): String {
        if (t is retrofit2.HttpException) {
            val raw = runCatching { t.response()?.errorBody()?.string() }.getOrNull().orEmpty()
            val extracted = runCatching {
                json.parseToJsonElement(raw).jsonObject["error"]?.jsonPrimitive?.content
            }.getOrNull()
            if (!extracted.isNullOrBlank()) return extracted
            return "خطأ من الخادم (${t.code()})"
        }
        return AlaisaiErrorFormatter.formatThrowable(t)
    }
}
