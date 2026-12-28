package io.github.bakil309275.alaisai.feature.feed.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.map
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.bakil309275.alaisai.core.database.prefs.UserPreferencesDataStore
import io.github.bakil309275.alaisai.core.media.GlobalPipController
import io.github.bakil309275.alaisai.core.media.GlobalPipSession
import io.github.bakil309275.alaisai.core.media.VideoPlayerFactory
import io.github.bakil309275.alaisai.core.media.upload.UploadChunkPlanner
import io.github.bakil309275.alaisai.core.media.upload.toPostMediaDto
import io.github.bakil309275.alaisai.core.network.model.AlaisaiErrorFormatter
import io.github.bakil309275.alaisai.feature.feed.data.FeedRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class FeedViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val feedRepository: FeedRepository,
    private val preferencesDataStore: UserPreferencesDataStore,
    val videoPlayerFactory: VideoPlayerFactory,
    val globalPipController: GlobalPipController,
    private val json: Json,
) : ViewModel() {

    private val scopeFlow = MutableStateFlow(FeedFilterHelper.DEFAULT_SCOPE)

    private val _uiState = MutableStateFlow(FeedUiState())
    val uiState: StateFlow<FeedUiState> = _uiState.asStateFlow()

    val pagedPosts: Flow<PagingData<FeedCardUiModel>> =
        combine(
            scopeFlow,
            preferencesDataStore.preferencesFlow
                .map { it.videoOnlyFeed }
                .distinctUntilChanged(),
        ) { scope, videoOnly -> scope to videoOnly }
            .distinctUntilChanged()
            .flatMapLatest { (scope, videoOnly) ->
                feedRepository.pagedFeed(scope = scope, videoOnly = videoOnly)
            }
            .map { pagingData -> pagingData.map { it.toUiModel(json) } }
            .cachedIn(viewModelScope)

    init {
        viewModelScope.launch {
            preferencesDataStore.preferencesFlow.collect { prefs ->
                _uiState.update {
                    it.copy(
                        videoOnly = prefs.videoOnlyFeed,
                        muted = prefs.mutedByDefault,
                        bookmarkedPostIds = prefs.bookmarkedPostIds,
                        followedUserIds = prefs.followedUserIds,
                        isSignedIn = feedRepository.isSignedIn(),
                    )
                }
            }
        }
        viewModelScope.launch {
            feedRepository.observeAllReactions().collect { reactions ->
                _uiState.update {
                    it.copy(reactionsByPostId = reactions.associateBy { r -> r.postId })
                }
            }
        }
    }

    fun setScope(rawScope: String) {
        val normalized = FeedFilterHelper.normalizeScope(rawScope)
        if (scopeFlow.value != normalized) {
            scopeFlow.value = normalized
            _uiState.update {
                it.copy(
                    scope = normalized,
                    searchResults = emptyList(),
                    searchSubmitted = false,
                    searchError = null,
                    activeAuthorProfile = null,
                )
            }
        }
    }

    fun refreshSignedIn() {
        _uiState.update { it.copy(isSignedIn = feedRepository.isSignedIn()) }
    }

    fun selectAllFilter() = selectCategoryFilter(FeedCategoryFilter.ALL)

    fun selectVideoFilter() = selectCategoryFilter(FeedCategoryFilter.VIDEO)

    fun toggleBookmarkedOnly() {
        val next = if (_uiState.value.selectedCategory == FeedCategoryFilter.BOOKMARKED) {
            FeedCategoryFilter.ALL
        } else {
            FeedCategoryFilter.BOOKMARKED
        }
        selectCategoryFilter(next)
    }

    fun selectCategoryFilter(category: FeedCategoryFilter) {
        val needVideoOnly = category == FeedCategoryFilter.VIDEO
        _uiState.update {
            it.copy(
                selectedCategory = category,
                bookmarkedOnly = category == FeedCategoryFilter.BOOKMARKED,
            )
        }
        if (_uiState.value.videoOnly != needVideoOnly) {
            viewModelScope.launch { preferencesDataStore.setVideoOnlyFeed(needVideoOnly) }
        }
    }

    fun toggleVideoOnly() {
        val next = !_uiState.value.videoOnly
        selectCategoryFilter(if (next) FeedCategoryFilter.VIDEO else FeedCategoryFilter.ALL)
    }

    fun toggleBookmark(postId: Int) {
        viewModelScope.launch {
            val saved = preferencesDataStore.toggleBookmarkedPost(postId)
            _uiState.update {
                it.copy(
                    statusMessage = if (saved) "تم حفظ المنشور في المحفوظات" else "تمت إزالة المنشور من المحفوظات",
                )
            }
        }
    }

    fun toggleFollow(userId: Int) {
        if (userId <= 0) return
        if (!feedRepository.isSignedIn()) {
            _uiState.update { it.copy(statusMessage = "سجّل الدخول من تبويب «حسابي» لمتابعة الأعضاء") }
            return
        }
        val currentlyFollowed = userId in _uiState.value.followedUserIds
        val targetFollow = !currentlyFollowed
        _uiState.update { state ->
            state.copy(
                activeAuthorProfile = state.activeAuthorProfile?.let { profile ->
                    if (profile.authorId == userId) profile.copy(followBusy = true) else profile
                },
            )
        }
        viewModelScope.launch {
            feedRepository.toggleFollow(userId, targetFollow)
                .onSuccess {
                    preferencesDataStore.setFollowedUser(userId, targetFollow)
                    _uiState.update { state ->
                        state.copy(
                            statusMessage = if (targetFollow) "تمت متابعة العضو" else "تم إلغاء المتابعة",
                            activeAuthorProfile = state.activeAuthorProfile?.let { profile ->
                                if (profile.authorId == userId) profile.copy(followBusy = false) else profile
                            },
                        )
                    }
                }
                .onFailure {
                    _uiState.update { state ->
                        state.copy(
                            statusMessage = "تعذر تحديث حالة المتابعة — تحقق من الاتصال",
                            activeAuthorProfile = state.activeAuthorProfile?.let { profile ->
                                if (profile.authorId == userId) profile.copy(followBusy = false) else profile
                            },
                        )
                    }
                }
        }
    }

    fun setSearchActive(active: Boolean) {
        _uiState.update {
            if (active) {
                it.copy(searchActive = true)
            } else {
                it.copy(
                    searchActive = false,
                    searchQuery = "",
                    searchSubmitted = false,
                    searchLoading = false,
                    searchResults = emptyList(),
                    searchError = null,
                )
            }
        }
    }

    fun onSearchQueryChange(query: String) {
        val clipped = query.take(120)
        _uiState.update {
            it.copy(
                searchQuery = clipped,
                searchSubmitted = if (clipped.isBlank()) false else it.searchSubmitted,
                searchResults = if (clipped.isBlank()) emptyList() else it.searchResults,
                searchError = null,
            )
        }
    }

    fun submitSearch() {
        val query = FeedFilterHelper.sanitizeSearchQuery(_uiState.value.searchQuery)
        if (query.isEmpty()) {
            _uiState.update { it.copy(searchError = "اكتب كلمة بحث أولاً") }
            return
        }
        _uiState.update {
            it.copy(
                searchActive = true,
                searchQuery = query,
                searchSubmitted = true,
                searchLoading = true,
                searchError = null,
            )
        }
        viewModelScope.launch {
            feedRepository.searchPosts(query = query, scope = scopeFlow.value)
                .onSuccess { posts ->
                    _uiState.update {
                        it.copy(
                            searchLoading = false,
                            searchResults = posts.map { dto -> dto.toUiModel() },
                        )
                    }
                }
                .onFailure {
                    _uiState.update {
                        it.copy(
                            searchLoading = false,
                            searchError = "تعذر تنفيذ البحث — تحقق من الاتصال",
                        )
                    }
                }
        }
    }

    fun clearSearch() = setSearchActive(false)

    fun openAuthorProfile(
        authorId: Int,
        authorName: String,
        authorAvatarUrl: String?,
        official: Boolean,
    ) {
        if (authorId <= 0) return
        _uiState.update {
            it.copy(
                activeAuthorProfile = AuthorProfileState(
                    authorId = authorId,
                    authorName = authorName,
                    authorAvatarUrl = authorAvatarUrl,
                    official = official,
                    loading = true,
                ),
            )
        }
        loadAuthorPosts(authorId)
    }

    fun refreshAuthorProfile() {
        val current = _uiState.value.activeAuthorProfile ?: return
        _uiState.update {
            it.copy(activeAuthorProfile = current.copy(loading = true, error = null))
        }
        loadAuthorPosts(current.authorId)
    }

    private fun loadAuthorPosts(authorId: Int) {
        viewModelScope.launch {
            feedRepository.getAuthorPosts(authorId = authorId, scope = scopeFlow.value)
                .onSuccess { posts ->
                    _uiState.update { state ->
                        val profile = state.activeAuthorProfile
                        if (profile?.authorId == authorId) {
                            state.copy(
                                activeAuthorProfile = profile.copy(
                                    loading = false,
                                    posts = posts.map { dto -> dto.toUiModel() },
                                    error = null,
                                ),
                            )
                        } else {
                            state
                        }
                    }
                }
                .onFailure {
                    _uiState.update { state ->
                        val profile = state.activeAuthorProfile
                        if (profile?.authorId == authorId) {
                            state.copy(
                                activeAuthorProfile = profile.copy(
                                    loading = false,
                                    error = "تعذر تحميل منشورات هذا العضو",
                                ),
                            )
                        } else {
                            state
                        }
                    }
                }
        }
    }

    fun closeAuthorProfile() {
        _uiState.update { it.copy(activeAuthorProfile = null) }
    }

    fun toggleMute() {
        val nextMuted = !_uiState.value.muted
        globalPipController.setMuted(nextMuted)
        viewModelScope.launch {
            preferencesDataStore.setMutedByDefault(nextMuted)
        }
    }

    fun toggleLike(postId: Int) = toggleReaction(postId, "like")

    fun toggleReaction(postId: Int, kind: String) {
        viewModelScope.launch {
            feedRepository.toggleReaction(postId, kind).onFailure {
                _uiState.update { state ->
                    state.copy(statusMessage = "تعذر إرسال التفاعل — تحقق من الاتصال")
                }
            }
        }
    }

    fun openComments(postId: Int) {
        _uiState.update { it.copy(activeCommentsPostId = postId, commentsLoading = true, comments = emptyList()) }
        viewModelScope.launch {
            feedRepository.getComments(postId)
                .onSuccess { list ->
                    _uiState.update { it.copy(commentsLoading = false, comments = list) }
                }
                .onFailure {
                    _uiState.update {
                        it.copy(commentsLoading = false, statusMessage = "تعذر تحميل التعليقات")
                    }
                }
        }
    }

    fun closeComments() {
        _uiState.update { it.copy(activeCommentsPostId = null, comments = emptyList()) }
    }

    fun sendComment(postId: Int, text: String, onSuccess: () -> Unit = {}) {
        if (!feedRepository.isSignedIn()) {
            _uiState.update { it.copy(statusMessage = "سجّل الدخول من تبويب «حسابي» للتعليق") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(sendingComment = true) }
            feedRepository.sendComment(postId, text)
                .onSuccess {
                    onSuccess()
                    val refreshed = feedRepository.getComments(postId).getOrNull()
                    _uiState.update {
                        it.copy(
                            sendingComment = false,
                            comments = refreshed ?: it.comments,
                            statusMessage = "تم نشر تعليقك",
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            sendingComment = false,
                            statusMessage = AlaisaiErrorFormatter.formatThrowable(err, "تعذر إرسال التعليق"),
                        )
                    }
                }
        }
    }

    fun setVideoOwnerDeclared(declared: Boolean) {
        _uiState.update { it.copy(videoOwnerDeclared = declared) }
    }

    fun uploadAttachmentsFromUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        if (!feedRepository.isSignedIn()) {
            _uiState.update { it.copy(statusMessage = "سجّل الدخول من تبويب «حسابي» لرفع الملفات") }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    uploadingAttachment = true,
                    uploadProgress = 0f,
                    uploadStatusMessage = "جارٍ تجهيز الملفات للرفع...",
                )
            }
            var uploadedCount = 0
            for ((index, uri) in uris.withIndex()) {
                val meta = resolveUriMetadata(uri)
                val safeName = UploadChunkPlanner.sanitizeFileName(meta.first)
                val mimeType = UploadChunkPlanner.normalizeMimeType(meta.second)
                if (mimeType.startsWith("video/") && !_uiState.value.videoOwnerDeclared) {
                    _uiState.update {
                        it.copy(
                            uploadStatusMessage = "فعّل إقرار ملكية الفيديو قبل رفع «$safeName»",
                            statusMessage = "يلزم الإقرار بأن الفيديو من تصويرك أو تملك حقوقه",
                        )
                    }
                    continue
                }
                val tempFile = copyUriToTempFile(uri, safeName)
                if (tempFile == null || tempFile.length() <= 0L) {
                    _uiState.update {
                        it.copy(uploadStatusMessage = "تعذر قراءة الملف «$safeName»")
                    }
                    tempFile?.delete()
                    continue
                }
                try {
                    _uiState.update {
                        it.copy(
                            uploadProgress = 0f,
                            uploadStatusMessage = "جارٍ رفع (${index + 1}/${uris.size}): $safeName",
                        )
                    }
                    feedRepository.uploadAttachment(
                        file = tempFile,
                        fileName = safeName,
                        mimeType = mimeType,
                        ownerDeclared = _uiState.value.videoOwnerDeclared,
                        onProgress = { frac ->
                            _uiState.update { state -> state.copy(uploadProgress = frac) }
                        },
                    ).onSuccess { dto ->
                        uploadedCount += 1
                        val attachment = PendingAttachmentUiModel(
                            fileId = dto.id,
                            name = dto.name.ifBlank { safeName },
                            mimeType = dto.type.ifBlank { mimeType },
                            sizeBytes = if (dto.size > 0L) dto.size else tempFile.length(),
                            mediaDto = dto.toPostMediaDto(),
                        )
                        _uiState.update { state ->
                            state.copy(
                                pendingAttachments = state.pendingAttachments + attachment,
                            )
                        }
                    }.onFailure { err ->
                        _uiState.update { state ->
                            state.copy(
                                uploadStatusMessage = AlaisaiErrorFormatter.formatThrowable(err, "تعذر رفع «$safeName»"),
                            )
                        }
                    }
                } finally {
                    tempFile.delete()
                }
            }
            _uiState.update {
                it.copy(
                    uploadingAttachment = false,
                    uploadProgress = null,
                    uploadStatusMessage = if (uploadedCount > 0) "تم رفع $uploadedCount ملف بنجاح" else it.uploadStatusMessage,
                )
            }
        }
    }

    fun removePendingAttachment(fileId: String) {
        _uiState.update { state ->
            state.copy(pendingAttachments = state.pendingAttachments.filterNot { it.fileId == fileId })
        }
        viewModelScope.launch {
            feedRepository.deleteUploadedDraft(fileId)
        }
    }

    fun clearPendingAttachments() {
        val current = _uiState.value.pendingAttachments
        _uiState.update {
            it.copy(
                pendingAttachments = emptyList(),
                uploadProgress = null,
                uploadStatusMessage = null,
                videoOwnerDeclared = false,
            )
        }
        if (current.isNotEmpty()) {
            viewModelScope.launch {
                current.forEach { feedRepository.deleteUploadedDraft(it.fileId) }
            }
        }
    }

    private suspend fun resolveUriMetadata(uri: Uri): Pair<String, String> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri).orEmpty().ifBlank { "application/octet-stream" }
        var name = "attachment"
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val col = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (col >= 0 && !cursor.isNull(col)) {
                        name = cursor.getString(col).orEmpty().ifBlank { name }
                    }
                }
            }
        }
        name to mime
    }

    private suspend fun copyUriToTempFile(uri: Uri, safeName: String): File? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "feed_uploads").apply { mkdirs() }
            val out = File(dir, "${System.currentTimeMillis()}_$safeName")
            context.contentResolver.openInputStream(uri)?.use { input ->
                out.outputStream().use { output -> input.copyTo(output) }
            } ?: return@runCatching null
            out
        }.getOrNull()
    }

    fun createPost(
        text: String,
        link: String,
        targetScopes: List<String> = emptyList(),
        onSuccess: () -> Unit,
    ) {
        if (!feedRepository.isSignedIn()) {
            _uiState.update { it.copy(statusMessage = "سجّل الدخول من تبويب «حسابي» للنشر") }
            return
        }
        if (_uiState.value.uploadingAttachment) {
            _uiState.update { it.copy(statusMessage = "انتظر اكتمال رفع المرفقات أولاً") }
            return
        }
        val mediaDtos = _uiState.value.pendingAttachments.map { it.mediaDto }
        viewModelScope.launch {
            _uiState.update { it.copy(creatingPost = true) }
            feedRepository.createPost(
                text = text,
                link = link,
                scope = scopeFlow.value,
                media = mediaDtos,
                scopes = targetScopes,
            )
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            creatingPost = false,
                            pendingAttachments = emptyList(),
                            uploadProgress = null,
                            uploadStatusMessage = null,
                            videoOwnerDeclared = false,
                            statusMessage = "تم نشر منشورك بنجاح",
                        )
                    }
                    onSuccess()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            creatingPost = false,
                            statusMessage = io.github.bakil309275.alaisai.core.network.model.AlaisaiErrorFormatter.formatThrowable(err),
                        )
                    }
                }
        }
    }

    fun reportPost(postId: Int, reason: String) {
        if (!feedRepository.isSignedIn()) {
            _uiState.update { it.copy(statusMessage = "سجّل الدخول للإبلاغ عن منشور") }
            return
        }
        viewModelScope.launch {
            feedRepository.reportPost(postId, reason)
                .onSuccess { _uiState.update { it.copy(statusMessage = "تم إرسال البلاغ للإدارة") } }
                .onFailure { _uiState.update { it.copy(statusMessage = "تعذر إرسال البلاغ") } }
        }
    }

    fun deletePost(postId: Int, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            feedRepository.deletePost(postId)
                .onSuccess {
                    _uiState.update { it.copy(statusMessage = "تم حذف المنشور") }
                    onDeleted()
                }
                .onFailure { _uiState.update { it.copy(statusMessage = "تعذر حذف المنشور") } }
        }
    }

    // ---------- Gift Picker (Real EcoApi) ----------

    fun syncWalletBalance(balance: Double?) {
        _uiState.update { it.copy(walletBalance = balance) }
    }

    fun openGiftPicker(post: FeedCardUiModel) {
        if (!feedRepository.isSignedIn()) {
            _uiState.update { it.copy(statusMessage = "سجّل الدخول من تبويب «حسابي» لإرسال هدية") }
            return
        }
        if (post.authorId <= 0) {
            _uiState.update { it.copy(statusMessage = "صاحب المنشور غير صالح") }
            return
        }
        if (post.mine) {
            _uiState.update { it.copy(statusMessage = "لا يمكنك إرسال هدية إلى نفسك") }
            return
        }
        _uiState.update { it.copy(giftTargetPost = post, giftCatalogError = null) }
        loadGiftCatalog()
    }

    fun closeGiftPicker() {
        if (!_uiState.value.sendingGift) {
            _uiState.update { it.copy(giftTargetPost = null, giftCatalogError = null) }
        }
    }

    fun loadGiftCatalog() {
        viewModelScope.launch {
            _uiState.update { it.copy(giftCatalogLoading = true, giftCatalogError = null) }
            val giftsRes = feedRepository.loadGiftCatalog()
            val balRes = if (feedRepository.isSignedIn()) feedRepository.loadWalletBalance() else null
            giftsRes
                .onSuccess { gifts ->
                    _uiState.update {
                        it.copy(
                            giftCatalogLoading = false,
                            giftCatalog = gifts,
                            giftCatalogError = null,
                            walletBalance = balRes?.getOrNull() ?: it.walletBalance,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            giftCatalogLoading = false,
                            giftCatalogError = AlaisaiErrorFormatter.formatThrowable(err, "تعذّر تحميل الهدايا"),
                        )
                    }
                }
        }
    }

    fun sendGift(
        post: FeedCardUiModel,
        giftId: String,
        onBalanceUpdated: ((Double) -> Unit)? = null,
    ) {
        if (!feedRepository.isSignedIn()) {
            _uiState.update { it.copy(statusMessage = "سجّل الدخول من تبويب «حسابي» لإرسال هدية") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(sendingGift = true) }
            feedRepository.sendGift(toUserId = post.authorId, giftId = giftId)
                .onSuccess { res ->
                    val label = res.gift?.let { "${it.icon} ${it.name}" } ?: giftId
                    val newBal = res.bal
                    if (newBal != null) {
                        onBalanceUpdated?.invoke(newBal)
                    }
                    _uiState.update {
                        it.copy(
                            sendingGift = false,
                            giftTargetPost = null,
                            walletBalance = newBal ?: it.walletBalance,
                            statusMessage = "تم إرسال هدية ($label) إلى ${post.authorName} 🎁",
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            sendingGift = false,
                            statusMessage = AlaisaiErrorFormatter.formatThrowable(err, "تعذّر إرسال الهدية — تحقق من الرصيد والاتصال"),
                        )
                    }
                }
        }
    }

    // ---------- Fullscreen Vertical-Swipe & In-App PiP ----------

    fun openFullscreen(postId: Int, startPositionMs: Long = 0L) {
        globalPipController.close()
        _uiState.update {
            it.copy(
                pipSession = null,
                fullscreenStartPostId = postId,
                fullscreenStartPositionMs = startPositionMs.coerceAtLeast(0L),
            )
        }
    }

    fun closeFullscreen() {
        globalPipController.registerSystemPipCandidate(null)
        _uiState.update { it.copy(fullscreenStartPostId = null, fullscreenStartPositionMs = 0L) }
    }

    fun openInAppPip(session: VideoPipSession) {
        _uiState.update {
            it.copy(
                fullscreenStartPostId = null,
                pipSession = session,
            )
        }
        globalPipController.open(
            session = GlobalPipSession(
                postId = session.post.id,
                title = session.post.authorName,
                videoUri = session.videoUri.toString(),
                startPositionMs = session.startPositionMs,
                aspectRatio = session.aspectRatio,
                playbackSpeed = session.playbackSpeed,
                loopEnabled = session.loopEnabled,
            ),
            muted = _uiState.value.muted,
        )
    }

    fun registerSystemPipCandidate(session: VideoPipSession?) {
        globalPipController.registerSystemPipCandidate(
            session?.let {
                GlobalPipSession(
                    postId = it.post.id,
                    title = it.post.authorName,
                    videoUri = it.videoUri.toString(),
                    startPositionMs = it.startPositionMs,
                    aspectRatio = it.aspectRatio,
                    playbackSpeed = it.playbackSpeed,
                    loopEnabled = it.loopEnabled,
                )
            },
        )
    }

    fun closeInAppPip() {
        globalPipController.close()
        _uiState.update { it.copy(pipSession = null) }
    }

    // ---------- Owner Moderation ----------

    fun ownerTogglePin(post: FeedCardUiModel, onDone: () -> Unit = {}) {
        val unpin = post.pinned
        viewModelScope.launch {
            feedRepository.ownerPinPost(post.id, unpin = unpin)
                .onSuccess {
                    _uiState.update {
                        it.copy(statusMessage = if (unpin) "تم إلغاء تثبيت المنشور" else "تم تثبيت المنشور")
                    }
                    onDone()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(statusMessage = AlaisaiErrorFormatter.formatThrowable(err, "تعذر تنفيذ أمر التثبيت")) }
                }
        }
    }

    fun ownerHidePost(postId: Int, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            feedRepository.ownerHidePost(postId, unhide = false)
                .onSuccess {
                    _uiState.update { it.copy(statusMessage = "تم إخفاء المنشور") }
                    onDone()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(statusMessage = AlaisaiErrorFormatter.formatThrowable(err, "تعذر إخفاء المنشور")) }
                }
        }
    }

    fun ownerDeletePost(postId: Int, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            feedRepository.ownerDeletePost(postId)
                .onSuccess {
                    _uiState.update { it.copy(statusMessage = "تم حذف المنشور نهائياً") }
                    onDone()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(statusMessage = AlaisaiErrorFormatter.formatThrowable(err, "تعذر حذف المنشور")) }
                }
        }
    }

    fun ownerBanAuthor(authorId: Int, authorName: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            feedRepository.ownerBanUser(authorId, unban = false)
                .onSuccess {
                    _uiState.update { it.copy(statusMessage = "تم حظر العضو $authorName") }
                    onDone()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(statusMessage = AlaisaiErrorFormatter.formatThrowable(err, "تعذر حظر العضو")) }
                }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }
}
