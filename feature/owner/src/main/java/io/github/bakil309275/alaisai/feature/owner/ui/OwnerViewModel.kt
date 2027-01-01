package io.github.bakil309275.alaisai.feature.owner.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.bakil309275.alaisai.core.network.ServerEndpoints
import io.github.bakil309275.alaisai.core.network.api.AlaisaiApi
import io.github.bakil309275.alaisai.core.network.api.EcoApi
import io.github.bakil309275.alaisai.core.network.api.RemoteJsonClient
import io.github.bakil309275.alaisai.core.network.fcm.FcmTokenRegistrar
import io.github.bakil309275.alaisai.core.network.model.AdminClaudeStatusDto
import io.github.bakil309275.alaisai.core.network.model.AdminClaudeToggleRequest
import io.github.bakil309275.alaisai.core.network.model.AdminGuardItemDto
import io.github.bakil309275.alaisai.core.network.model.AdminInboxSummaryDto
import io.github.bakil309275.alaisai.core.network.model.AdminPostRequest
import io.github.bakil309275.alaisai.core.network.model.AdminProvidersResponse
import io.github.bakil309275.alaisai.core.network.model.AdminReportCountDto
import io.github.bakil309275.alaisai.core.network.model.AdminSearchResponse
import io.github.bakil309275.alaisai.core.network.model.AdminStatsDto
import io.github.bakil309275.alaisai.core.network.model.AdminStorageResponse
import io.github.bakil309275.alaisai.core.network.model.AdminStorageToggleRequest
import io.github.bakil309275.alaisai.core.network.model.AdminSubReqItemDto
import io.github.bakil309275.alaisai.core.network.model.AdminSubReqUpdateRequest
import io.github.bakil309275.alaisai.core.network.model.AdminToggleRequest
import io.github.bakil309275.alaisai.core.network.model.AdminUserListItemDto
import io.github.bakil309275.alaisai.core.network.model.EcoAdjustRequest
import io.github.bakil309275.alaisai.core.network.model.EcoAuditItemDto
import io.github.bakil309275.alaisai.core.network.model.EcoBackupMetaDto
import io.github.bakil309275.alaisai.core.network.model.EcoCardsGenerateRequest
import io.github.bakil309275.alaisai.core.network.model.EcoConfigDto
import io.github.bakil309275.alaisai.core.network.model.EcoContractRules
import io.github.bakil309275.alaisai.core.network.model.EcoGeneratedCardDto
import io.github.bakil309275.alaisai.core.network.model.EcoGeoTargetDto
import io.github.bakil309275.alaisai.core.network.model.EcoLedgerItemDto
import io.github.bakil309275.alaisai.core.network.model.EcoOwnerAgentActionRequest
import io.github.bakil309275.alaisai.core.network.model.EcoOwnerAgentDto
import io.github.bakil309275.alaisai.core.network.model.EcoOwnerAgentUpsertRequest
import io.github.bakil309275.alaisai.core.network.model.EcoOwnerCardItemDto
import io.github.bakil309275.alaisai.core.network.model.EcoOwnerSearchResponse
import io.github.bakil309275.alaisai.core.network.model.EcoOwnerSummaryResponse
import io.github.bakil309275.alaisai.core.network.model.EcoPayoutActionRequest
import io.github.bakil309275.alaisai.core.network.model.EcoPayoutItemDto
import io.github.bakil309275.alaisai.core.network.model.EcoPushStatusResponse
import io.github.bakil309275.alaisai.core.network.model.EcoRewardedAdDto
import io.github.bakil309275.alaisai.core.network.model.Batch20ParityHelper
import io.github.bakil309275.alaisai.core.network.model.ChannelAddonPolicyDto
import io.github.bakil309275.alaisai.core.network.model.ChannelContactDto
import io.github.bakil309275.alaisai.core.network.model.ChannelDraftDto
import io.github.bakil309275.alaisai.core.network.model.ChannelItemDto
import io.github.bakil309275.alaisai.core.network.model.ChannelPlanDto
import io.github.bakil309275.alaisai.core.network.model.ChannelRetainDto
import io.github.bakil309275.alaisai.core.network.model.ChannelSettingsHelper
import io.github.bakil309275.alaisai.core.network.model.EcoTestDevBulkRequest
import io.github.bakil309275.alaisai.core.network.model.EcoTestDevMarkRequest
import io.github.bakil309275.alaisai.core.network.model.EcoTestDevStatusResponse
import io.github.bakil309275.alaisai.core.network.model.GuardActionRequest
import io.github.bakil309275.alaisai.core.network.model.GuardClearRequest
import io.github.bakil309275.alaisai.core.network.model.InboxMessageDto
import io.github.bakil309275.alaisai.core.network.model.InitFileUploadRequest
import io.github.bakil309275.alaisai.core.network.model.OwnerAccessHelper
import io.github.bakil309275.alaisai.core.network.model.RewardedAdHelper
import io.github.bakil309275.alaisai.core.security.SecureSessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody
import okio.BufferedSink
import javax.inject.Inject

data class OwnerUiState(
    val hasOwnerKey: Boolean = false,
    val loading: Boolean = false,
    val stats: AdminStatsDto? = null,
    val ecoSummary: EcoOwnerSummaryResponse? = null,
    val pushStatus: EcoPushStatusResponse? = null,
    val inboxSummary: AdminInboxSummaryDto? = null,
    val inboxMessages: List<InboxMessageDto> = emptyList(),
    val testDevStatus: EcoTestDevStatusResponse? = null,
    val testDevBusy: Boolean = false,
    val guardItems: List<AdminGuardItemDto> = emptyList(),
    val guardView: String = "new",
    val guardCat: String = "",
    val guardScreenshotDataUrl: String? = null,
    val subRequests: List<AdminSubReqItemDto> = emptyList(),
    val claudeStatus: AdminClaudeStatusDto? = null,
    val searchResults: AdminSearchResponse? = null,
    val searchLoading: Boolean = false,
    val alerts: List<EcoAuditItemDto> = emptyList(),
    val alertCount: Int = 0,
    val dismissedAlertIds: Set<Int> = emptySet(),
    val ecoConfig: EcoConfigDto = EcoConfigDto(),
    val ownerCards: List<EcoOwnerCardItemDto> = emptyList(),
    val freshCards: List<EcoGeneratedCardDto> = emptyList(),
    val ownerPayouts: List<EcoPayoutItemDto> = emptyList(),
    val ownerAgents: List<EcoOwnerAgentDto> = emptyList(),
    val ownerLedger: List<EcoLedgerItemDto> = emptyList(),
    val ledgerUidFilter: String = "",
    val ecoSearchResults: EcoOwnerSearchResponse? = null,
    val ecoSearchLoading: Boolean = false,
    val adminUsers: List<AdminUserListItemDto> = emptyList(),
    val adminReports: List<AdminReportCountDto> = emptyList(),
    val adminStorage: AdminStorageResponse? = null,
    val adminProviders: AdminProvidersResponse? = null,
    val ownerBackups: List<EcoBackupMetaDto> = emptyList(),
    val channelDraft: ChannelDraftDto = ChannelDraftDto(),
    val channelSyncBusy: Boolean = false,
    val financeBusy: Boolean = false,
    val publishing: Boolean = false,
    val notice: String? = null,
    val error: String? = null,
)

@HiltViewModel
class OwnerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: AlaisaiApi,
    private val ecoApi: EcoApi,
    private val remoteJsonClient: RemoteJsonClient,
    private val fcmTokenRegistrar: FcmTokenRegistrar,
    private val sessionStore: SecureSessionStore,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val draftPrefs by lazy {
        context.getSharedPreferences("alaisai_owner_channel_draft", Context.MODE_PRIVATE)
    }

    private fun loadPersistedDraft(): ChannelDraftDto {
        val raw = draftPrefs.getString("draft_json", "").orEmpty()
        return ChannelSettingsHelper.parseDraftJson(raw) ?: ChannelDraftDto(
            plans = listOf(
                ChannelPlanDto(id = "d30", label = "شهر", days = 30, price = ""),
                ChannelPlanDto(id = "d365", label = "سنة", days = 365, price = ""),
            ),
            retain = ChannelRetainDto(
                archiveDays = ChannelSettingsHelper.DEFAULT_ARCHIVE_DAYS,
                deleteDays = ChannelSettingsHelper.DEFAULT_DELETE_DAYS,
            ),
        )
    }

    private fun persistDraft(next: ChannelDraftDto, noticeMsg: String) {
        val stamped = next.copy(updated = System.currentTimeMillis())
        draftPrefs.edit().putString("draft_json", ChannelSettingsHelper.exportDraftJson(stamped, pretty = false)).apply()
        _uiState.update { it.copy(channelDraft = stamped, notice = noticeMsg, error = null) }
    }

    private fun loadDismissedAlertIds(): Set<Int> =
        draftPrefs.getStringSet("dismissed_audit_ids", emptySet())
            ?.mapNotNull { it.toIntOrNull() }
            ?.toSet()
            .orEmpty()

    private fun saveDismissedAlertIds(ids: Set<Int>) {
        draftPrefs.edit().putStringSet("dismissed_audit_ids", ids.map { it.toString() }.toSet()).apply()
    }

    fun dismissAlert(alertId: Int) {
        dismissAlerts(setOf(alertId))
    }

    fun dismissAlerts(alertIds: Set<Int>) {
        if (alertIds.isEmpty()) return
        val updated = _uiState.value.dismissedAlertIds + alertIds
        saveDismissedAlertIds(updated)
        _uiState.update {
            it.copy(
                dismissedAlertIds = updated,
                notice = "تم إخفاء ${alertIds.size} تنبيه من العرض محلياً (لحذفه نهائياً من الخادم يلزم دعم DELETE في eco.js).",
                error = null,
            )
        }
    }

    fun restoreDismissedAlerts() {
        saveDismissedAlertIds(emptySet())
        _uiState.update {
            it.copy(
                dismissedAlertIds = emptySet(),
                notice = "تمت استعادة جميع التنبيهات المخفية للعرض",
                error = null,
            )
        }
    }

    private val _uiState = MutableStateFlow(
        OwnerUiState(
            hasOwnerKey = false,
            guardView = savedStateHandle.get<String>(KEY_GUARD_VIEW) ?: "new",
            guardCat = savedStateHandle.get<String>(KEY_GUARD_CAT).orEmpty(),
            ledgerUidFilter = savedStateHandle.get<String>(KEY_LEDGER_UID_FILTER).orEmpty(),
            channelDraft = loadPersistedDraft(),
            dismissedAlertIds = loadDismissedAlertIds(),
        ),
    )
    val uiState: StateFlow<OwnerUiState> = _uiState.asStateFlow()

    companion object {
        private const val KEY_GUARD_VIEW = "owner_guard_view"
        private const val KEY_GUARD_CAT = "owner_guard_cat"
        private const val KEY_LEDGER_UID_FILTER = "owner_ledger_uid_filter"
    }

    init {
        viewModelScope.launch {
            sessionStore.awaitHydrated()
            val hasKey = !sessionStore.getOwnerKey().isNullOrBlank()
            _uiState.update { it.copy(hasOwnerKey = hasKey) }
            if (hasKey) {
                refresh()
            }
        }
    }

    fun syncOwnerKeyFromStore() {
        viewModelScope.launch {
            sessionStore.awaitHydrated()
            val hasKey = !sessionStore.getOwnerKey().isNullOrBlank()
            val prev = _uiState.value.hasOwnerKey
            if (hasKey != prev) {
                if (hasKey) {
                    _uiState.update { it.copy(hasOwnerKey = true, error = null) }
                    refresh()
                } else {
                    _uiState.update { OwnerUiState(hasOwnerKey = false) }
                }
            }
        }
    }

    fun saveOwnerKey(key: String) {
        val clean = OwnerAccessHelper.normalizeOwnerKey(key)
        if (!OwnerAccessHelper.isOwnerKeyLengthValid(clean)) {
            _uiState.update { it.copy(error = "مفتاح المالك يجب أن لا يقل عن 16 حرفاً") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null, notice = null) }
            val verifyRes = runCatching { api.getAdminStats("Bearer $clean") }
            verifyRes.onSuccess { stats ->
                val persisted = sessionStore.setOwnerKeyAndPersist(clean)
                _uiState.update {
                    it.copy(
                        hasOwnerKey = true,
                        loading = false,
                        stats = stats,
                        error = if (persisted) null else "تم التحقق مؤقتاً لكن تعذّر الحفظ المشفّر لمفتاح المالك على الجهاز.",
                        notice = if (persisted) "تم التحقق من صلاحيات المالك بنجاح ✅" else null,
                    )
                }
                launch {
                    fcmTokenRegistrar.registerOwnerToken(clean)
                }
                refresh()
            }.onFailure { err ->
                val unauthorized = err is retrofit2.HttpException &&
                    OwnerAccessHelper.isOwnerUnauthorizedHttp(err.code())
                _uiState.update {
                    it.copy(
                        hasOwnerKey = false,
                        loading = false,
                        error = if (unauthorized) {
                            "مفتاح المالك غير صحيح أو غير مصرّح به."
                        } else {
                            "تعذّر التحقق من مفتاح المالك مع الخادم — تحقّق من الاتصال والمفتاح."
                        },
                    )
                }
            }
        }
    }

    fun clearOwnerKey() {
        viewModelScope.launch {
            sessionStore.setOwnerKeyAndPersist(null)
            _uiState.update { OwnerUiState(hasOwnerKey = false) }
        }
    }

    fun clearNotice() {
        _uiState.update { it.copy(notice = null) }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    fun publishOfficialPost(text: String, link: String, pin: Boolean, onSuccess: () -> Unit) {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return
        val cleanLink = link.trim().takeIf { it.startsWith("https://") || it.startsWith("http://") }.orEmpty()
        viewModelScope.launch {
            _uiState.update { it.copy(publishing = true, notice = null, error = null) }
            runCatching {
                api.publishAdminPost("Bearer $ownerKey", AdminPostRequest(text = cleanText, link = cleanLink, pin = pin))
            }.onSuccess {
                _uiState.update { it.copy(publishing = false, notice = "تم نشر المنشور الرسمي بنجاح ✅") }
                onSuccess()
            }.onFailure {
                _uiState.update { it.copy(publishing = false, error = "تعذّر نشر المنشور الرسمي") }
            }
        }
    }

    private var refreshJob: Job? = null
    private var guardRefreshJob: Job? = null
    private var subReqRefreshJob: Job? = null
    private var cardsRefreshJob: Job? = null
    private var ledgerRefreshJob: Job? = null
    private var payoutsRefreshJob: Job? = null
    private var agentsRefreshJob: Job? = null

    fun refresh() {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        if (refreshJob?.isActive == true) return
        val bearer = "Bearer $ownerKey"
        refreshJob = viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }

            val statsDef = async { runCatching { api.getAdminStats(bearer) } }
            val summaryDef = async { runCatching { ecoApi.getOwnerSummary(bearer) } }
            val auditDef = async { runCatching { ecoApi.getOwnerAudit(bearer, kind = "alert", limit = 40) } }
            val pushDef = async {
                runCatching {
                    fcmTokenRegistrar.fetchStatus(ownerKey).getOrElse {
                        ecoApi.getOwnerPushStatus(bearer)
                    }
                }
            }
            val inboxDef = async { runCatching { api.getAdminInboxSummary(bearer) } }
            val inboxListDef = async { runCatching { api.getInboxMessages(bearer) } }
            val testDevDef = async { runCatching { ecoApi.getOwnerTestDev(bearer) } }
            val guardDef = async {
                runCatching {
                    api.getAdminGuard(
                        bearer,
                        cat = _uiState.value.guardCat,
                        view = _uiState.value.guardView,
                    )
                }
            }
            val subReqDef = async { runCatching { api.getAdminSubRequests(bearer) } }
            val claudeDef = async { runCatching { api.getAdminClaudeStatus(bearer) } }
            val ecoCfgDef = async { runCatching { ecoApi.getConfig() } }
            val cardsDef = async { runCatching { ecoApi.getOwnerCards(bearer) } }
            val payoutsDef = async { runCatching { ecoApi.getOwnerPayouts(bearer, status = "pending") } }
            val agentsDef = async { runCatching { ecoApi.getOwnerAgents(bearer) } }
            val ledgerUid = _uiState.value.ledgerUidFilter.trim().toIntOrNull()
            val ledgerDef = async { runCatching { ecoApi.getOwnerLedger(bearer, uid = ledgerUid) } }
            val usersDef = async { runCatching { api.getAdminUsers(bearer) } }
            val storageDef = async { runCatching { api.getAdminStorage(bearer) } }
            val providersDef = async { runCatching { api.getAdminProviders(bearer) } }
            val backupsDef = async { runCatching { ecoApi.getOwnerBackups(bearer) } }

            val statsRes = statsDef.await()
            val statsErr = statsRes.exceptionOrNull()
            val statsUnauthorized = statsErr is retrofit2.HttpException &&
                OwnerAccessHelper.isOwnerUnauthorizedHttp(statsErr.code())
            if (statsUnauthorized) {
                sessionStore.setOwnerKeyAndPersist(null)
                _uiState.update {
                    OwnerUiState(
                        hasOwnerKey = false,
                        error = "تم رفض مفتاح المالك من الخادم — يرجى إعادة التحقق.",
                    )
                }
                return@launch
            }
            val summaryRes = summaryDef.await()
            val auditRes = auditDef.await()
            val pushRes = pushDef.await()
            val inboxRes = inboxDef.await()
            val inboxListRes = inboxListDef.await()
            val testDevRes = testDevDef.await()
            val guardRes = guardDef.await()
            val subReqRes = subReqDef.await()
            val claudeRes = claudeDef.await()
            val ecoCfgRes = ecoCfgDef.await()
            val cardsRes = cardsDef.await()
            val payoutsRes = payoutsDef.await()
            val agentsRes = agentsDef.await()
            val ledgerRes = ledgerDef.await()
            val usersRes = usersDef.await()
            val storageRes = storageDef.await()
            val providersRes = providersDef.await()
            val backupsRes = backupsDef.await()

            _uiState.update { state ->
                state.copy(
                    loading = false,
                    stats = statsRes.getOrNull() ?: state.stats,
                    ecoSummary = summaryRes.getOrNull() ?: state.ecoSummary,
                    alerts = auditRes.getOrNull()?.items ?: state.alerts,
                    alertCount = auditRes.getOrNull()?.alerts ?: state.alertCount,
                    pushStatus = pushRes.getOrNull() ?: state.pushStatus,
                    inboxSummary = inboxRes.getOrNull() ?: state.inboxSummary,
                    inboxMessages = inboxListRes.getOrNull()?.items ?: state.inboxMessages,
                    testDevStatus = testDevRes.getOrNull() ?: state.testDevStatus,
                    guardItems = guardRes.getOrNull()?.items ?: state.guardItems,
                    subRequests = subReqRes.getOrNull()?.items ?: state.subRequests,
                    claudeStatus = claudeRes.getOrNull() ?: state.claudeStatus,
                    ecoConfig = ecoCfgRes.getOrNull() ?: state.ecoConfig,
                    ownerCards = cardsRes.getOrNull()?.items ?: state.ownerCards,
                    ownerPayouts = payoutsRes.getOrNull()?.items ?: state.ownerPayouts,
                    ownerAgents = agentsRes.getOrNull()?.items ?: state.ownerAgents,
                    ownerLedger = ledgerRes.getOrNull()?.items ?: state.ownerLedger,
                    adminUsers = usersRes.getOrNull()?.users ?: state.adminUsers,
                    adminReports = usersRes.getOrNull()?.reports ?: state.adminReports,
                    adminStorage = storageRes.getOrNull() ?: state.adminStorage,
                    adminProviders = providersRes.getOrNull() ?: state.adminProviders,
                    ownerBackups = backupsRes.getOrNull()?.items ?: state.ownerBackups,
                    error = if (statsRes.isFailure && summaryRes.isFailure) {
                        "تعذّر جلب إحصائيات المالك — تأكد من صلاحية المفتاح والاتصال."
                    } else null,
                )
            }
        }
    }

    /** Refreshes only the Guard moderation list matching current filter (1 request). */
    fun refreshGuardOnly() {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        if (guardRefreshJob?.isActive == true) return
        val bearer = "Bearer $ownerKey"
        guardRefreshJob = viewModelScope.launch {
            runCatching {
                api.getAdminGuard(bearer, cat = _uiState.value.guardCat, view = _uiState.value.guardView)
            }.onSuccess { res ->
                _uiState.update { it.copy(guardItems = res.items) }
            }
        }
    }

    /** Refreshes only subscription requests (1 request). */
    fun refreshSubRequestsOnly() {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        if (subReqRefreshJob?.isActive == true) return
        val bearer = "Bearer $ownerKey"
        subReqRefreshJob = viewModelScope.launch {
            runCatching { api.getAdminSubRequests(bearer) }.onSuccess { res ->
                _uiState.update { it.copy(subRequests = res.items) }
            }
        }
    }

    /** Refreshes only cards list and financial summary (2 requests). */
    fun refreshCardsAndSummary() {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        if (cardsRefreshJob?.isActive == true) return
        val bearer = "Bearer $ownerKey"
        cardsRefreshJob = viewModelScope.launch {
            val cardsDef = async { runCatching { ecoApi.getOwnerCards(bearer) } }
            val summaryDef = async { runCatching { ecoApi.getOwnerSummary(bearer) } }
            val cards = cardsDef.await().getOrNull()
            val summary = summaryDef.await().getOrNull()
            _uiState.update { state ->
                state.copy(
                    ownerCards = cards?.items ?: state.ownerCards,
                    ecoSummary = summary ?: state.ecoSummary,
                )
            }
        }
    }

    /** Refreshes only ledger entries and financial summary (2 requests). */
    fun refreshLedgerAndSummary() {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        if (ledgerRefreshJob?.isActive == true) return
        val bearer = "Bearer $ownerKey"
        val ledgerUid = _uiState.value.ledgerUidFilter.trim().toIntOrNull()
        ledgerRefreshJob = viewModelScope.launch {
            val ledgerDef = async { runCatching { ecoApi.getOwnerLedger(bearer, uid = ledgerUid) } }
            val summaryDef = async { runCatching { ecoApi.getOwnerSummary(bearer) } }
            val ledger = ledgerDef.await().getOrNull()
            val summary = summaryDef.await().getOrNull()
            _uiState.update { state ->
                state.copy(
                    ownerLedger = ledger?.items ?: state.ownerLedger,
                    ecoSummary = summary ?: state.ecoSummary,
                )
            }
        }
    }

    /** Refreshes only pending payouts and financial summary (2 requests). */
    fun refreshPayoutsAndSummary() {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        if (payoutsRefreshJob?.isActive == true) return
        val bearer = "Bearer $ownerKey"
        payoutsRefreshJob = viewModelScope.launch {
            val payoutsDef = async { runCatching { ecoApi.getOwnerPayouts(bearer, status = "pending") } }
            val summaryDef = async { runCatching { ecoApi.getOwnerSummary(bearer) } }
            val payouts = payoutsDef.await().getOrNull()
            val summary = summaryDef.await().getOrNull()
            _uiState.update { state ->
                state.copy(
                    ownerPayouts = payouts?.items ?: state.ownerPayouts,
                    ecoSummary = summary ?: state.ecoSummary,
                )
            }
        }
    }

    /** Refreshes only the owner agents list (1 request). */
    fun refreshAgentsOnly() {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        if (agentsRefreshJob?.isActive == true) return
        val bearer = "Bearer $ownerKey"
        agentsRefreshJob = viewModelScope.launch {
            runCatching { ecoApi.getOwnerAgents(bearer) }.onSuccess { res ->
                _uiState.update { it.copy(ownerAgents = res.items) }
            }
        }
    }

    fun setGuardFilter(cat: String = _uiState.value.guardCat, view: String = _uiState.value.guardView) {
        savedStateHandle[KEY_GUARD_CAT] = cat
        savedStateHandle[KEY_GUARD_VIEW] = view
        _uiState.update { it.copy(guardCat = cat, guardView = view) }
        refreshGuardOnly()
    }

    fun actOnGuard(id: Int, action: String, days: Int = 7) {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            runCatching {
                api.actOnGuardItem("Bearer $ownerKey", id, GuardActionRequest(act = action, days = days))
            }.onSuccess {
                _uiState.update { it.copy(notice = "تم تنفيذ الإجراء ($action) ✅") }
                refreshGuardOnly()
            }.onFailure {
                _uiState.update { it.copy(error = "تعذّر تنفيذ إجراء الحارس") }
            }
        }
    }

    fun showNotice(message: String) {
        _uiState.update { it.copy(notice = message, error = null) }
    }

    fun batchActOnGuard(ids: Collection<Int>, action: String, days: Int = 7) {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        val targets = ids.filter { it > 0 }.distinct()
        if (targets.isEmpty()) return
        viewModelScope.launch {
            var ok = 0
            var fail = 0
            targets.forEach { id ->
                val res = runCatching {
                    api.actOnGuardItem("Bearer $ownerKey", id, GuardActionRequest(act = action, days = days))
                }
                if (res.isSuccess) ok++ else fail++
            }
            val msg = if (fail == 0) {
                "تم تنفيذ الإجراء ($action) على $ok عنصر ✅"
            } else {
                "تم تنفيذ الإجراء على $ok عنصر وتعذّر على $fail"
            }
            _uiState.update {
                it.copy(
                    notice = if (ok > 0) msg else null,
                    error = if (ok == 0) msg else null,
                )
            }
            refreshGuardOnly()
        }
    }

    fun clearArchivedGuard() {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            runCatching {
                api.clearArchivedGuard("Bearer $ownerKey", GuardClearRequest(cat = _uiState.value.guardCat))
            }.onSuccess {
                _uiState.update { it.copy(notice = "تم تفريغ المؤرشف ✅") }
                refreshGuardOnly()
            }.onFailure {
                _uiState.update { it.copy(error = "تعذّر تفريغ المؤرشف") }
            }
        }
    }

    fun loadGuardScreenshot(id: Int) {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            runCatching {
                api.getGuardScreenshot("Bearer $ownerKey", id)
            }.onSuccess { res ->
                if (res.shot.isNotBlank()) {
                    _uiState.update { it.copy(guardScreenshotDataUrl = res.shot) }
                } else {
                    _uiState.update { it.copy(notice = "لا توجد لقطة شاشة مرفقة بهذا البلاغ") }
                }
            }.onFailure {
                _uiState.update { it.copy(error = "تعذّر تحميل لقطة الشاشة") }
            }
        }
    }

    fun clearGuardScreenshot() {
        _uiState.update { it.copy(guardScreenshotDataUrl = null) }
    }

    fun toggleClaudeAi(enabled: Boolean) {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            runCatching {
                api.setAdminClaudeAi("Bearer $ownerKey", AdminClaudeToggleRequest(ai = enabled))
            }.onSuccess { status ->
                _uiState.update { it.copy(claudeStatus = status, notice = if (enabled) "تم تفعيل AI لكلود" else "تم إيقاف AI لكلود") }
            }.onFailure {
                _uiState.update { it.copy(error = "تعذّر تغيير حالة AI — تأكد من ربط Workers AI في Cloudflare") }
            }
        }
    }

    fun updateSubRequest(id: Int, status: String = "", code: String = "", note: String = "", delete: Boolean = false) {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            runCatching {
                api.updateAdminSubRequest(
                    "Bearer $ownerKey",
                    id,
                    AdminSubReqUpdateRequest(status = status, code = code, note = note, del = delete),
                )
            }.onSuccess {
                _uiState.update { it.copy(notice = "تم تحديث الطلب #$id ✅") }
                refreshSubRequestsOnly()
            }.onFailure {
                _uiState.update { it.copy(error = "تعذّر تحديث طلب الاشتراك #$id") }
            }
        }
    }

    fun batchDeleteSubRequests(ids: Collection<Int>) {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        val targets = ids.filter { it > 0 }.distinct()
        if (targets.isEmpty()) return
        viewModelScope.launch {
            var ok = 0
            var fail = 0
            targets.forEach { id ->
                val res = runCatching {
                    api.updateAdminSubRequest(
                        "Bearer $ownerKey",
                        id,
                        AdminSubReqUpdateRequest(del = true),
                    )
                }
                if (res.isSuccess) ok++ else fail++
            }
            val msg = if (fail == 0) {
                "تم حذف $ok طلب اشتراك ✅"
            } else {
                "تم حذف $ok طلب وتعذّر حذف $fail"
            }
            _uiState.update {
                it.copy(
                    notice = if (ok > 0) msg else null,
                    error = if (ok == 0) msg else null,
                )
            }
            refreshSubRequestsOnly()
        }
    }

    fun runGlobalSearch(query: String) {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        val q = query.trim()
        if (q.isEmpty()) {
            _uiState.update { it.copy(searchResults = null, searchLoading = false) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(searchLoading = true) }
            runCatching {
                api.adminSearch("Bearer $ownerKey", q)
            }.onSuccess { res ->
                _uiState.update { it.copy(searchResults = res, searchLoading = false) }
            }.onFailure {
                _uiState.update { it.copy(searchLoading = false, error = "تعذّر البحث في الخادم") }
            }
        }
    }

    fun clearSearch() {
        _uiState.update { it.copy(searchResults = null, searchLoading = false) }
    }

    fun banUser(userId: Int, unban: Boolean, onDone: () -> Unit = {}) {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            runCatching {
                api.adminBanUser("Bearer $ownerKey", userId, AdminToggleRequest(off = unban))
            }.onSuccess {
                _uiState.update { it.copy(notice = if (unban) "تم رفع الحظر" else "تم حظر الحساب") }
                onDone()
            }.onFailure {
                _uiState.update { it.copy(error = "تعذّر تغيير حالة الحظر") }
            }
        }
    }

    fun deleteUser(userId: Int, onDone: () -> Unit = {}) {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            runCatching {
                api.adminDeleteUser("Bearer $ownerKey", userId)
            }.onSuccess {
                _uiState.update { it.copy(notice = "تم حذف الحساب #$userId") }
                onDone()
            }.onFailure {
                _uiState.update { it.copy(error = "تعذّر حذف الحساب") }
            }
        }
    }

    fun hidePost(postId: Int, unhide: Boolean = false, onDone: () -> Unit = {}) {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            runCatching {
                api.adminHidePost("Bearer $ownerKey", postId, AdminToggleRequest(off = unhide))
            }.onSuccess {
                _uiState.update { it.copy(notice = if (unhide) "تم إظهار المنشور" else "تم إخفاء المنشور") }
                onDone()
            }.onFailure {
                _uiState.update { it.copy(error = "تعذّر تعديل ظهور المنشور") }
            }
        }
    }

    fun deletePost(postId: Int, onDone: () -> Unit = {}) {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            runCatching {
                api.adminDeletePost("Bearer $ownerKey", postId)
            }.onSuccess {
                _uiState.update { it.copy(notice = "تم حذف المنشور #$postId") }
                onDone()
            }.onFailure {
                _uiState.update { it.copy(error = "تعذّر حذف المنشور") }
            }
        }
    }

    fun generateCardBatch(pkgId: String, rawQty: String) {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        val qty = rawQty.trim().toIntOrNull() ?: 0
        if (pkgId.isBlank() || qty !in 1..100) {
            _uiState.update { it.copy(error = "اختر باقة وحدد عدداً بين 1 و 100 كرت") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(financeBusy = true, error = null, notice = null) }
            runCatching {
                ecoApi.generateCards("Bearer $ownerKey", EcoCardsGenerateRequest(pkg = pkgId, qty = qty))
            }.onSuccess { res ->
                _uiState.update {
                    it.copy(
                        financeBusy = false,
                        freshCards = res.cards + it.freshCards,
                        notice = "تم إنتاج ${res.cards.size} كرت — أرقامها تظهر الآن فقط، انسخها أو شاركها فوراً.",
                    )
                }
                refreshCardsAndSummary()
            }.onFailure {
                _uiState.update { it.copy(financeBusy = false, error = "تعذّر إنتاج دفعة الكروت") }
            }
        }
    }

    fun clearFreshCards() {
        _uiState.update { it.copy(freshCards = emptyList()) }
    }

    fun revokeCard(ref: String) {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        if (ref.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(financeBusy = true, error = null, notice = null) }
            runCatching {
                ecoApi.revokeCard("Bearer $ownerKey", ref)
            }.onSuccess {
                _uiState.update { state ->
                    state.copy(
                        financeBusy = false,
                        freshCards = state.freshCards.filterNot { it.ref == ref },
                        notice = "تم إلغاء الكرت ($ref) نهائياً",
                    )
                }
                refreshCardsAndSummary()
            }.onFailure {
                _uiState.update { it.copy(financeBusy = false, error = "تعذّر إلغاء الكرت") }
            }
        }
    }

    fun adjustWallet(rawUid: String, rawAmt: String, target: String, note: String) {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        val uid = rawUid.trim().toIntOrNull()
        val amt = rawAmt.trim().toDoubleOrNull()
        val cleanNote = note.trim()
        val cleanTarget = if (target == "earn") "earn" else "bal"
        if (uid == null || uid <= 0 || amt == null || amt == 0.0 || cleanNote.isEmpty()) {
            _uiState.update { it.copy(error = "أدخل رقم المستخدم والمبلغ (موجب أو سالب) وسبب التسوية") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(financeBusy = true, error = null, notice = null) }
            runCatching {
                ecoApi.adjustWallet(
                    "Bearer $ownerKey",
                    EcoAdjustRequest(uid = uid, amt = amt, to = cleanTarget, note = cleanNote),
                )
            }.onSuccess {
                _uiState.update {
                    it.copy(financeBusy = false, notice = "تمت تسوية المحفظة #$uid بمبلغ $amt$ ✅")
                }
                refreshLedgerAndSummary()
            }.onFailure {
                _uiState.update { it.copy(financeBusy = false, error = "تعذّر تنفيذ التسوية المالية") }
            }
        }
    }

    fun actOnPayout(payoutId: Int, action: String, note: String? = null) {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        val cleanAction = if (action == "paid") "paid" else "reject"
        viewModelScope.launch {
            _uiState.update { it.copy(financeBusy = true, error = null, notice = null) }
            runCatching {
                ecoApi.actOnPayout(
                    "Bearer $ownerKey",
                    payoutId,
                    EcoPayoutActionRequest(action = cleanAction, note = note?.trim()?.takeIf { it.isNotEmpty() }),
                )
            }.onSuccess {
                val msg = if (cleanAction == "paid") {
                    "تم تسجيل طلب السحب #$payoutId كمدفوع ✅"
                } else {
                    "تم رفض طلب السحب #$payoutId وإعادة المبلغ لمستحقات المستخدم"
                }
                _uiState.update { it.copy(financeBusy = false, notice = msg) }
                refreshPayoutsAndSummary()
            }.onFailure {
                _uiState.update { it.copy(financeBusy = false, error = "تعذّر تحديث طلب السحب #$payoutId") }
            }
        }
    }

    fun exportEcoLedger(onReady: (String) -> Unit) {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(financeBusy = true, error = null) }
            runCatching {
                ecoApi.exportOwnerLedger("Bearer $ownerKey").string()
            }.onSuccess { json ->
                _uiState.update {
                    it.copy(financeBusy = false, notice = "تم تجهيز النسخة الاحتياطية للحسابات")
                }
                onReady(json)
            }.onFailure {
                _uiState.update { it.copy(financeBusy = false, error = "تعذّر تصدير النسخة الاحتياطية المالية") }
            }
        }
    }

    fun updateEcoConfig(
        rawCommissionPct: String,
        rawAddonCommissionPct: String,
        rawMinPayout: String,
        rawXferMax: String,
        rawXferDaily: String,
    ) {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        val cur = _uiState.value.ecoConfig
        val req = EcoContractRules.sanitizeConfigUpdate(
            commissionPct = rawCommissionPct.trim().toIntOrNull() ?: cur.commissionPct,
            addonCommissionPct = rawAddonCommissionPct.trim().toIntOrNull() ?: cur.addonCommissionPct,
            minPayout = rawMinPayout.trim().toIntOrNull() ?: cur.minPayout.toInt(),
            xferMax = rawXferMax.trim().toIntOrNull() ?: cur.xferMax.toInt(),
            xferDaily = rawXferDaily.trim().toIntOrNull() ?: cur.xferDaily.toInt(),
        ).copy(
            rewardedAds = cur.rewardedAds.takeIf { it.isNotEmpty() },
            geo = cur.geo.takeIf { it.isNotEmpty() },
        )
        viewModelScope.launch {
            _uiState.update { it.copy(financeBusy = true, error = null, notice = null) }
            runCatching {
                ecoApi.updateOwnerConfig("Bearer $ownerKey", req)
            }.onSuccess { updated ->
                _uiState.update {
                    it.copy(
                        financeBusy = false,
                        ecoConfig = updated,
                        notice = "تم حفظ إعدادات الاقتصاد والعمولات بنجاح ✅",
                    )
                }
            }.onFailure {
                _uiState.update { it.copy(financeBusy = false, error = "تعذّر حفظ إعدادات الاقتصاد") }
            }
        }
    }

    fun saveRewardedAd(
        ad: EcoRewardedAdDto,
        targetId: String = "",
        gateType: String = "optional",
        onDone: () -> Unit = {},
    ) {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        val sanitized = RewardedAdHelper.sanitizeRewardedAd(ad)
        if (sanitized == null) {
            _uiState.update { it.copy(error = "أدخل عنواناً صالحاً لإعلان الفيديو") }
            return
        }
        if (!RewardedAdHelper.hasValidRewardConfig(sanitized)) {
            _uiState.update {
                it.copy(
                    error = if (sanitized.rewardType == "gift") {
                        "اختر هدية صالحة أو أدخل معرّف الهدية قبل النشر"
                    } else {
                        "أدخل قيمة مكافأة صالحة لا تقل عن 0.05$"
                    },
                )
            }
            return
        }
        val cur = _uiState.value.ecoConfig
        val existingIdx = cur.rewardedAds.indexOfFirst { it.id == sanitized.id }
        val updatedAds = if (existingIdx >= 0) {
            cur.rewardedAds.toMutableList().apply { set(existingIdx, sanitized) }
        } else {
            listOf(sanitized) + cur.rewardedAds
        }
        val cleanAds = RewardedAdHelper.sanitizeRewardedAdsList(updatedAds)

        // Update geo target binding cleanly inside eco.geo note (persists verbatim on unmodified Worker eco.js:58)
        val cleanGate = RewardedAdHelper.normalizeGateType(gateType)
        val cleanTargetId = targetId.trim()
        val updatedGeo = RewardedAdHelper.sanitizeGeoList(
            cur.geo.map { g ->
                val meta = RewardedAdHelper.parseAdTargetMeta(g.note)
                when {
                    cleanTargetId.isNotEmpty() && g.id == cleanTargetId && cleanGate != "optional" ->
                        g.copy(note = RewardedAdHelper.encodeAdTargetMeta(meta.plainNote, sanitized.id, cleanGate))
                    meta.adId == sanitized.id ->
                        g.copy(note = meta.plainNote)
                    else -> g
                }
            },
        )
        val req = EcoContractRules.sanitizeConfigUpdate(
            commissionPct = cur.commissionPct,
            addonCommissionPct = cur.addonCommissionPct,
            minPayout = cur.minPayout.toInt(),
            xferMax = cur.xferMax.toInt(),
            xferDaily = cur.xferDaily.toInt(),
        ).copy(
            rewardedAds = cleanAds,
            geo = updatedGeo,
        )
        viewModelScope.launch {
            _uiState.update { it.copy(financeBusy = true, error = null, notice = null) }
            runCatching {
                ecoApi.updateOwnerConfig("Bearer $ownerKey", req)
            }.onSuccess { updated ->
                _uiState.update {
                    it.copy(
                        financeBusy = false,
                        ecoConfig = updated,
                        notice = if (existingIdx >= 0) {
                            "✅ تم تحديث ونشر الإعلان للخادم والعملاء"
                        } else {
                            "✅ تم حفظ ونشر الإعلان للخادم والعملاء"
                        },
                    )
                }
                onDone()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        financeBusy = false,
                        error = "تعذّر نشر الإعلان على الخادم: ${err.message ?: "تحقق من الاتصال ومفتاح المالك"}",
                    )
                }
            }
        }
    }

    fun saveGeoTarget(target: EcoGeoTargetDto, onDone: () -> Unit = {}) {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        val sanitized = RewardedAdHelper.sanitizeGeoTarget(target)
        if (sanitized == null) {
            _uiState.update { it.copy(error = "أدخل اسم الجهة المستهدفة") }
            return
        }
        val cur = _uiState.value.ecoConfig
        val existingIdx = cur.geo.indexOfFirst { it.id == sanitized.id }
        val updatedGeo = if (existingIdx >= 0) {
            cur.geo.toMutableList().apply { set(existingIdx, sanitized) }
        } else {
            cur.geo + sanitized
        }
        val cleanGeo = RewardedAdHelper.sanitizeGeoList(updatedGeo)
        val req = EcoContractRules.sanitizeConfigUpdate(
            commissionPct = cur.commissionPct,
            addonCommissionPct = cur.addonCommissionPct,
            minPayout = cur.minPayout.toInt(),
            xferMax = cur.xferMax.toInt(),
            xferDaily = cur.xferDaily.toInt(),
        ).copy(
            rewardedAds = cur.rewardedAds.takeIf { it.isNotEmpty() },
            geo = cleanGeo,
        )
        viewModelScope.launch {
            _uiState.update { it.copy(financeBusy = true, error = null, notice = null) }
            runCatching {
                ecoApi.updateOwnerConfig("Bearer $ownerKey", req)
            }.onSuccess { updated ->
                _uiState.update {
                    it.copy(
                        financeBusy = false,
                        ecoConfig = updated,
                        notice = if (existingIdx >= 0) "✅ تم تحديث جهة الاستهداف على الخادم" else "✅ تمت إضافة جهة الاستهداف للخادم",
                    )
                }
                onDone()
            }.onFailure {
                _uiState.update { it.copy(financeBusy = false, error = "تعذّر حفظ جهة الاستهداف على الخادم") }
            }
        }
    }

    fun deleteGeoTarget(targetId: String) {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        val cleanId = targetId.trim()
        if (!RewardedAdHelper.isValidAdId(cleanId)) return
        val cur = _uiState.value.ecoConfig
        val cleanGeo = RewardedAdHelper.sanitizeGeoList(cur.geo.filterNot { it.id == cleanId })
        val req = EcoContractRules.sanitizeConfigUpdate(
            commissionPct = cur.commissionPct,
            addonCommissionPct = cur.addonCommissionPct,
            minPayout = cur.minPayout.toInt(),
            xferMax = cur.xferMax.toInt(),
            xferDaily = cur.xferDaily.toInt(),
        ).copy(
            rewardedAds = cur.rewardedAds.takeIf { it.isNotEmpty() },
            geo = cleanGeo,
        )
        viewModelScope.launch {
            _uiState.update { it.copy(financeBusy = true, error = null, notice = null) }
            runCatching {
                ecoApi.updateOwnerConfig("Bearer $ownerKey", req)
            }.onSuccess { updated ->
                _uiState.update {
                    it.copy(
                        financeBusy = false,
                        ecoConfig = updated,
                        notice = "تم حذف جهة الاستهداف",
                    )
                }
            }.onFailure {
                _uiState.update { it.copy(financeBusy = false, error = "تعذّر حذف جهة الاستهداف") }
            }
        }
    }

    /**
     * Streams a picked video file to `/v1/files` (`POST` init -> R2 `POST /v1/files/{id}/up`)
     * without loading the full video into memory. Requires a signed-in community token and
     * active R2 storage on the Worker so every user can stream the resulting HTTPS URL.
     */
    fun uploadRewardedAdVideo(
        uri: Uri,
        fileName: String,
        mimeType: String,
        onProgress: (Int) -> Unit = {},
        onResult: (Result<String>) -> Unit,
    ) {
        if (sessionStore.getUserToken().isNullOrBlank()) {
            onResult(
                Result.failure(
                    IllegalStateException("سجّل الدخول إلى حسابك في المجتمع أولاً لرفع الفيديو إلى الخادم، أو الصق رابط HTTPS مباشر."),
                ),
            )
            return
        }
        viewModelScope.launch {
            val outcome = runCatching {
                val (size, resolvedMime) = withContext(Dispatchers.IO) {
                    val mime = mimeType.trim().lowercase().takeIf { it.startsWith("video/") }
                        ?: context.contentResolver.getType(uri)?.trim()?.lowercase()?.takeIf { it.startsWith("video/") }
                        ?: "video/mp4"
                    var detectedSize = runCatching {
                        context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
                    }.getOrDefault(-1L)
                    if (detectedSize <= 0L) {
                        detectedSize = runCatching {
                            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                                if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else -1L
                            } ?: -1L
                        }.getOrDefault(-1L)
                    }
                    detectedSize to mime
                }
                if (size <= 0L) {
                    throw IllegalStateException("تعذّر قراءة حجم ملف الفيديو المختار.")
                }
                if (size > 60L * 1024L * 1024L) {
                    throw IllegalStateException("حجم الفيديو يتجاوز 60 ميجابايت — استخدم ملفاً أصغر أو رابط HTTPS مباشر.")
                }
                val cleanName = fileName.trim().ifBlank { "ad-video.mp4" }.take(RewardedAdHelper.MAX_VIDEO_NAME_LEN)
                onProgress(5)
                val initRes = api.initFileUpload(
                    InitFileUploadRequest(
                        name = cleanName,
                        type = resolvedMime,
                        size = size,
                        own = true,
                    ),
                )
                if (!initRes.ok || initRes.id.isBlank()) {
                    throw IllegalStateException(initRes.error?.takeIf { it.isNotBlank() } ?: "تعذّر تهيئة رفع الفيديو على الخادم.")
                }
                if (initRes.mode != "r2") {
                    runCatching { api.deleteDraftFile(initRes.id) }
                    throw IllegalStateException(
                        "تخزين R2 غير مفعّل على الخادم حالياً لبث الفيديو لكل المستخدمين — فعّل R2 من لوحة التخزين أو استخدم رابط فيديو HTTPS.",
                    )
                }
                val mediaType: MediaType? = resolvedMime.toMediaTypeOrNull()
                val streamBody = object : RequestBody() {
                    override fun contentType(): MediaType? = mediaType
                    override fun contentLength(): Long = size
                    override fun writeTo(sink: BufferedSink) {
                        val input = context.contentResolver.openInputStream(uri)
                            ?: throw IllegalStateException("تعذّر فتح ملف الفيديو للقراءة.")
                        input.use { stream ->
                            val buf = ByteArray(16 * 1024)
                            var sent = 0L
                            var lastPct = 5
                            while (true) {
                                val read = stream.read(buf)
                                if (read <= 0) break
                                sink.write(buf, 0, read)
                                sent += read
                                val pct = (5 + ((sent * 90L) / size)).toInt().coerceIn(5, 95)
                                if (pct >= lastPct + 3 || pct == 95) {
                                    lastPct = pct
                                    viewModelScope.launch(Dispatchers.Main.immediate) { onProgress(pct) }
                                }
                            }
                        }
                    }
                }
                val doneRes = withContext(Dispatchers.IO) {
                    api.uploadR2File(fileId = initRes.id, body = streamBody)
                }
                if (!doneRes.ok) {
                    throw IllegalStateException(doneRes.error?.takeIf { it.isNotBlank() } ?: "لم يكتمل رفع الفيديو على الخادم.")
                }
                onProgress(100)
                ServerEndpoints.fileStreamUrl(initRes.id)
            }
            outcome.onSuccess { url ->
                onResult(Result.success(url))
            }.onFailure { err ->
                val friendly = when {
                    err is retrofit2.HttpException && err.code() == 401 ->
                        "سجّل الدخول إلى حسابك في المجتمع أولاً لرفع الفيديو إلى الخادم."
                    err is retrofit2.HttpException && err.code() == 413 ->
                        "حجم الفيديو يتجاوز الحد المسموح على الخادم."
                    err is retrofit2.HttpException && err.code() == 422 ->
                        "رُفض الفيديو لاحتوائه على اسم أو بصمة منصة أخرى."
                    err is retrofit2.HttpException && err.code() == 429 ->
                        "تم تجاوز حد رفع الملفات في الساعة — حاول لاحقاً."
                    !err.message.isNullOrBlank() -> err.message!!
                    else -> "تعذّر رفع الفيديو إلى الخادم."
                }
                onResult(Result.failure(IllegalStateException(friendly)))
            }
        }
    }

    fun deleteRewardedAd(adId: String) {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        val cleanId = adId.trim()
        if (!RewardedAdHelper.isValidAdId(cleanId)) return
        val cur = _uiState.value.ecoConfig
        val updatedList = RewardedAdHelper.sanitizeRewardedAdsList(cur.rewardedAds.filterNot { it.id == cleanId })
        val cleanGeo = cur.geo.map { g ->
            val meta = RewardedAdHelper.parseAdTargetMeta(g.note)
            if (meta.adId == cleanId) g.copy(note = meta.plainNote) else g
        }
        val req = EcoContractRules.sanitizeConfigUpdate(
            commissionPct = cur.commissionPct,
            addonCommissionPct = cur.addonCommissionPct,
            minPayout = cur.minPayout.toInt(),
            xferMax = cur.xferMax.toInt(),
            xferDaily = cur.xferDaily.toInt(),
        ).copy(
            rewardedAds = updatedList,
            geo = cleanGeo.takeIf { it.isNotEmpty() },
        )
        viewModelScope.launch {
            _uiState.update { it.copy(financeBusy = true, error = null, notice = null) }
            runCatching {
                ecoApi.updateOwnerConfig("Bearer $ownerKey", req)
            }.onSuccess { updated ->
                _uiState.update {
                    it.copy(
                        financeBusy = false,
                        ecoConfig = updated,
                        notice = "تم حذف إعلان الفيديو",
                    )
                }
            }.onFailure {
                _uiState.update { it.copy(financeBusy = false, error = "تعذّر حذف إعلان الفيديو") }
            }
        }
    }

    fun upsertOwnerAgent(
        name: String,
        phone: String,
        rawUid: String = "",
        note: String = "",
        status: String = "active",
        onDone: () -> Unit = {},
    ) {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        val cleanName = name.trim()
        val cleanPhone = phone.trim()
        if (cleanName.isEmpty() || cleanPhone.isEmpty()) {
            _uiState.update { it.copy(error = "اسم الوكيل ورقم الهاتف مطلوبان") }
            return
        }
        val uid = rawUid.trim().toIntOrNull()?.coerceAtLeast(0) ?: 0
        viewModelScope.launch {
            _uiState.update { it.copy(financeBusy = true, error = null, notice = null) }
            runCatching {
                ecoApi.upsertOwnerAgent(
                    "Bearer $ownerKey",
                    EcoOwnerAgentUpsertRequest(
                        uid = uid,
                        name = cleanName.take(80),
                        phone = cleanPhone.take(25),
                        note = note.trim().take(200),
                        st = EcoContractRules.normalizeAgentStatus(status),
                    ),
                )
            }.onSuccess {
                _uiState.update { it.copy(financeBusy = false, notice = "تم حفظ بيانات الوكيل ✅") }
                onDone()
                refreshAgentsOnly()
            }.onFailure {
                _uiState.update { it.copy(financeBusy = false, error = "تعذّر حفظ بيانات الوكيل") }
            }
        }
    }

    fun actOnOwnerAgent(id: Int, st: String? = null, vf: Boolean? = null, del: Boolean? = null) {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(financeBusy = true, error = null, notice = null) }
            runCatching {
                ecoApi.actOnOwnerAgent(
                    "Bearer $ownerKey",
                    id,
                    EcoOwnerAgentActionRequest(st = st, vf = vf, del = del),
                )
            }.onSuccess {
                val msg = when {
                    del == true -> "تم حذف الوكيل #$id"
                    vf == true -> "تم توثيق الوكيل #$id ✅"
                    vf == false -> "تم إلغاء توثيق الوكيل #$id"
                    st == "active" -> "تم تفعيل الوكيل #$id ✅"
                    st == "off" -> "تم إيقاف الوكيل #$id"
                    else -> "تم تحديث حالة الوكيل #$id"
                }
                _uiState.update { it.copy(financeBusy = false, notice = msg) }
                refreshAgentsOnly()
            }.onFailure {
                _uiState.update { it.copy(financeBusy = false, error = "تعذّر تحديث حالة الوكيل #$id") }
            }
        }
    }

    fun loadOwnerLedger(rawUid: String) {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        val clean = rawUid.trim()
        val uid = clean.toIntOrNull()
        savedStateHandle[KEY_LEDGER_UID_FILTER] = clean
        _uiState.update { it.copy(ledgerUidFilter = clean) }
        viewModelScope.launch {
            runCatching {
                ecoApi.getOwnerLedger("Bearer $ownerKey", uid = uid)
            }.onSuccess { res ->
                _uiState.update { it.copy(ownerLedger = res.items) }
            }.onFailure {
                _uiState.update { it.copy(error = "تعذّر تحميل سجل الحركات المالية") }
            }
        }
    }

    fun searchOwnerEco(query: String) {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        val clean = query.trim()
        if (clean.length < 2) {
            _uiState.update { it.copy(ecoSearchResults = null, ecoSearchLoading = false) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(ecoSearchLoading = true) }
            runCatching {
                ecoApi.searchOwnerEco("Bearer $ownerKey", clean)
            }.onSuccess { res ->
                _uiState.update { it.copy(ecoSearchResults = res, ecoSearchLoading = false) }
            }.onFailure {
                _uiState.update { it.copy(ecoSearchLoading = false, error = "تعذّر البحث في السجل المالي") }
            }
        }
    }

    fun clearEcoSearch() {
        _uiState.update { it.copy(ecoSearchResults = null, ecoSearchLoading = false) }
    }

    fun clearProcessedSubRequests() {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            runCatching {
                api.clearProcessedSubRequests("Bearer $ownerKey")
            }.onSuccess {
                _uiState.update { it.copy(notice = "تم تنظيف طلبات الاشتراك المعالجة ✅") }
                refreshSubRequestsOnly()
            }.onFailure {
                _uiState.update { it.copy(error = "تعذّر تنظيف الطلبات المعالجة") }
            }
        }
    }

    fun loadAdminUsers() {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            runCatching {
                api.getAdminUsers("Bearer $ownerKey")
            }.onSuccess { res ->
                _uiState.update { it.copy(adminUsers = res.users, adminReports = res.reports) }
            }.onFailure {
                _uiState.update { it.copy(error = "تعذّر جلب قائمة المستخدمين") }
            }
        }
    }

    fun toggleR2Storage(enabled: Boolean) {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            runCatching {
                api.setAdminStorage("Bearer $ownerKey", AdminStorageToggleRequest(on = enabled))
            }.onSuccess { st ->
                _uiState.update {
                    it.copy(
                        adminStorage = st,
                        notice = if (st.on) "تم تفعيل تخزين R2 للملفات الكبيرة ✅" else "تم إيقاف تخزين R2 والاعتماد على D1",
                    )
                }
            }.onFailure {
                _uiState.update { it.copy(error = "تعذّر تبديل R2 — تأكد من ربط حاوية FILES في Cloudflare") }
            }
        }
    }

    fun clearPostReports(postId: Int) {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        if (postId <= 0) return
        viewModelScope.launch {
            runCatching {
                api.adminClearReports("Bearer $ownerKey", postId)
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        adminReports = it.adminReports.filterNot { r -> r.post == postId },
                        notice = "تم مسح بلاغات المنشور #$postId ✅",
                    )
                }
            }.onFailure {
                _uiState.update { it.copy(error = "تعذّر مسح بلاغات المنشور #$postId") }
            }
        }
    }

    fun loadOwnerBackups() {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            runCatching {
                ecoApi.getOwnerBackups("Bearer $ownerKey")
            }.onSuccess { res ->
                _uiState.update { it.copy(ownerBackups = res.items) }
            }.onFailure {
                _uiState.update { it.copy(error = "تعذّر جلب قائمة النسخ الاحتياطية على الخادم") }
            }
        }
    }

    fun deleteInboxMessage(id: Int) {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        if (id <= 0) return
        viewModelScope.launch {
            runCatching { api.deleteInboxMessage("Bearer $ownerKey", id) }
                .onSuccess {
                    _uiState.update { state ->
                        val updated = state.inboxMessages.filterNot { it.id == id }
                        state.copy(
                            inboxMessages = updated,
                            notice = "تم حذف الرسالة #$id ✅",
                        )
                    }
                }
                .onFailure {
                    _uiState.update { it.copy(error = "تعذّر حذف الرسالة #$id") }
                }
        }
    }

    fun markTestDevicesBulk(bulk: String) {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        val bearer = "Bearer $ownerKey"
        viewModelScope.launch {
            _uiState.update { it.copy(testDevBusy = true, error = null) }
            runCatching { ecoApi.postOwnerTestDevBulk(bearer, EcoTestDevBulkRequest(bulk = bulk)) }
                .onSuccess { res ->
                    val refreshed = runCatching { ecoApi.getOwnerTestDev(bearer) }.getOrNull()
                    val msg = if (bulk == "oneshot") {
                        "تم وسم ${res.added} جهاز اختبار ذي جلسة واحدة ✅"
                    } else {
                        "تم مسح وسم ${res.removed} جهاز اختبار تلقائي ✅"
                    }
                    _uiState.update {
                        it.copy(
                            testDevBusy = false,
                            testDevStatus = refreshed ?: it.testDevStatus,
                            notice = msg,
                        )
                    }
                }
                .onFailure {
                    _uiState.update { it.copy(testDevBusy = false, error = "تعذّر تحديث أجهزة الاختبار") }
                }
        }
    }

    fun markTestDevice(did: String, isTest: Boolean) {
        val ownerKey = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() } ?: return
        val clean = did.trim()
        if (!Batch20ParityHelper.isValidDeviceId(clean)) {
            _uiState.update { it.copy(error = "معرّف الجهاز غير صالح (16..64 حرفاً/رقماً)") }
            return
        }
        val bearer = "Bearer $ownerKey"
        viewModelScope.launch {
            _uiState.update { it.copy(testDevBusy = true, error = null) }
            runCatching { ecoApi.postOwnerTestDevMark(bearer, EcoTestDevMarkRequest(did = clean, test = isTest)) }
                .onSuccess {
                    val refreshed = runCatching { ecoApi.getOwnerTestDev(bearer) }.getOrNull()
                    _uiState.update {
                        it.copy(
                            testDevBusy = false,
                            testDevStatus = refreshed ?: it.testDevStatus,
                            notice = if (isTest) "تم وسم الجهاز كاختبار ✅" else "تمت إزالة وسم الاختبار عن الجهاز ✅",
                        )
                    }
                }
                .onFailure {
                    _uiState.update { it.copy(testDevBusy = false, error = "تعذّر وسم الجهاز") }
                }
        }
    }

    fun saveAddonPolicy(
        addonId: String,
        state: String,
        msg: String,
        requireAccount: Boolean,
        requireSub: Boolean,
    ) {
        val cleanId = addonId.trim()
        if (cleanId.isEmpty()) {
            _uiState.update { it.copy(error = "أدخل معرّف الإضافة أو * للجميع") }
            return
        }
        val current = _uiState.value.channelDraft
        val existingPlans = current.addons[cleanId]?.plans.orEmpty()
        val updatedPolicy = ChannelAddonPolicyDto(
            state = ChannelSettingsHelper.normalizePolicyState(state),
            msg = msg.trim(),
            account = requireAccount,
            sub = requireSub,
            plans = existingPlans,
        )
        persistDraft(
            current.copy(addons = current.addons + (cleanId to updatedPolicy)),
            "تم حفظ سياسة الإضافة «$cleanId» في المسودة ✅",
        )
    }

    fun deleteAddonPolicy(addonId: String) {
        val current = _uiState.value.channelDraft
        if (!current.addons.containsKey(addonId)) return
        persistDraft(
            current.copy(addons = current.addons - addonId),
            "تمت إزالة سياسة «$addonId» من المسودة ✅",
        )
    }

    fun saveChannelPlans(plans: List<ChannelPlanDto>) {
        if (plans.isEmpty()) {
            _uiState.update { it.copy(error = "أبقِ مدة اشتراك واحدة على الأقل") }
            return
        }
        for (p in plans) {
            val err = ChannelSettingsHelper.validatePlan(p.label, p.days)
            if (err != null) {
                _uiState.update { it.copy(error = err) }
                return
            }
        }
        val cleaned = plans.take(ChannelSettingsHelper.MAX_PLANS).map {
            it.copy(label = it.label.trim().take(30), price = it.price.trim().take(40))
        }
        persistDraft(
            _uiState.value.channelDraft.copy(plans = cleaned),
            "تم حفظ خطط الاشتراك (${cleaned.size}) في المسودة ✅",
        )
    }

    fun saveChannelContact(contact: ChannelContactDto) {
        val cleaned = contact.copy(
            whatsapp = contact.whatsapp.trim().take(24),
            telegram = contact.telegram.trim().take(40),
            email = contact.email.trim().take(80),
            facebook = contact.facebook.trim().take(80),
            note = contact.note.trim().take(200),
        )
        persistDraft(
            _uiState.value.channelDraft.copy(contact = cleaned),
            "تم حفظ قنوات التواصل العامة في المسودة ✅",
        )
    }

    fun saveChannelRetain(archiveDays: Int, deleteDays: Int): Boolean {
        val err = ChannelSettingsHelper.validateRetain(archiveDays, deleteDays)
        if (err != null) {
            _uiState.update { it.copy(error = err) }
            return false
        }
        persistDraft(
            _uiState.value.channelDraft.copy(retain = ChannelRetainDto(archiveDays, deleteDays)),
            "تم حفظ مدد الأرشفة والحذف ($archiveDays / $deleteDays يوماً) ✅",
        )
        return true
    }

    fun saveChannelPayMethodsText(raw: String) {
        val parsed = ChannelSettingsHelper.parsePayMethodsText(raw)
        persistDraft(
            _uiState.value.channelDraft.copy(pay = parsed),
            "تم حفظ طرق الدفع (${parsed.size}) في المسودة ✅",
        )
    }

    fun saveChannelExternalChannelsText(raw: String) {
        val parsed = ChannelSettingsHelper.parseExternalChannelsText(raw)
        persistDraft(
            _uiState.value.channelDraft.copy(channels = parsed),
            "تم حفظ قنوات النشر الأخرى (${parsed.size}) في المسودة ✅",
        )
    }

    fun addChannelItem(
        kind: String,
        level: String,
        title: String,
        body: String,
        link: String,
        aud: String,
        pin: Boolean,
    ): Boolean {
        val cleanTitle = title.trim().take(120)
        val cleanBody = body.trim().take(2000)
        if (cleanTitle.isEmpty()) {
            _uiState.update { it.copy(error = "اكتب عنوان الإعلان أو المنشور") }
            return false
        }
        val cleanLink = link.trim().take(400)
        if (cleanLink.isNotEmpty() && !cleanLink.startsWith("https://")) {
            _uiState.update { it.copy(error = "الرابط يجب أن يبدأ بـ https://") }
            return false
        }
        val now = System.currentTimeMillis()
        val item = ChannelItemDto(
            id = ChannelSettingsHelper.newChannelItemId(now),
            kind = if (kind == "alert") "alert" else "post",
            level = when (level) {
                "warn", "danger" -> level
                else -> "info"
            },
            title = cleanTitle,
            body = cleanBody,
            link = cleanLink,
            aud = aud.trim().ifBlank { "all" },
            created = now,
            pin = pin,
            arch = false,
        )
        val current = _uiState.value.channelDraft
        persistDraft(
            current.copy(items = listOf(item) + current.items),
            "تمت إضافة «$cleanTitle» إلى مسودة القناة ✅",
        )
        return true
    }

    fun deleteChannelItem(id: String) {
        val current = _uiState.value.channelDraft
        val next = current.items.filterNot { it.id == id }
        if (next.size == current.items.size) return
        persistDraft(
            current.copy(items = next),
            "تم حذف المنشور من المسودة ✅",
        )
    }

    fun pruneChannelDraftNow() {
        val res = ChannelSettingsHelper.pruneDraft(_uiState.value.channelDraft)
        if (res.archivedCount == 0 && res.deletedCount == 0) {
            _uiState.update { it.copy(notice = "لا توجد منشورات تحتاج أرشفة أو حذفاً حالياً", error = null) }
            return
        }
        persistDraft(
            res.draft,
            "تم تنظيف القناة: أُرشف ${res.archivedCount} وحُذف ${res.deletedCount} ✅",
        )
    }

    fun fetchLiveChannelDraft() {
        viewModelScope.launch {
            _uiState.update { it.copy(channelSyncBusy = true, error = null) }
            runCatching {
                remoteJsonClient.fetchText(RemoteJsonClient.CHANNEL_URL)
            }.onSuccess { raw ->
                val parsed = ChannelSettingsHelper.parseDraftJson(raw)
                if (parsed == null) {
                    _uiState.update {
                        it.copy(
                            channelSyncBusy = false,
                            error = "ملف channel.json المنشور غير صالح أو تعذّرت قراءته",
                        )
                    }
                } else {
                    draftPrefs.edit()
                        .putString("draft_json", ChannelSettingsHelper.exportDraftJson(parsed, pretty = false))
                        .apply()
                    _uiState.update {
                        it.copy(
                            channelSyncBusy = false,
                            channelDraft = parsed,
                            notice = "تم جلب القناة الحية (seq ${parsed.seq} · ${parsed.items.size} منشور) ✅",
                        )
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        channelSyncBusy = false,
                        error = "تعذّر جلب القناة الحية: ${err.message ?: "تحقق من الاتصال"}",
                    )
                }
            }
        }
    }

    fun setChannelSyncBusy(busy: Boolean) {
        _uiState.update { it.copy(channelSyncBusy = busy) }
    }

    fun notifyChannelPublishResult(result: Result<String>) {
        result.onSuccess { msg ->
            _uiState.update { it.copy(channelSyncBusy = false, notice = msg, error = null) }
        }.onFailure { err ->
            _uiState.update {
                it.copy(
                    channelSyncBusy = false,
                    error = err.message ?: "تعذّر نشر channel.json إلى GitHub",
                )
            }
        }
    }

    fun exportChannelDraftJson(): String =
        ChannelSettingsHelper.exportDraftJson(_uiState.value.channelDraft, pretty = true)
}

