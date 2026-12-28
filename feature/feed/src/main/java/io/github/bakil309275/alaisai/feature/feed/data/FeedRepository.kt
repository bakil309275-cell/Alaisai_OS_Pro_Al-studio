package io.github.bakil309275.alaisai.feature.feed.data

import android.content.Context
import androidx.paging.ExperimentalPagingApi
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.bakil309275.alaisai.core.database.AlaisaiDatabase
import io.github.bakil309275.alaisai.core.database.entity.PostEntity
import io.github.bakil309275.alaisai.core.database.entity.PostReactionEntity
import io.github.bakil309275.alaisai.core.media.upload.FileSliceReader
import io.github.bakil309275.alaisai.core.media.upload.FileUploadCheckpointStore
import io.github.bakil309275.alaisai.core.media.upload.ResumableUploadEngine
import io.github.bakil309275.alaisai.core.media.upload.RetrofitChunkedUploadGateway
import io.github.bakil309275.alaisai.core.media.upload.UploadRequest
import io.github.bakil309275.alaisai.core.network.api.AlaisaiApi
import io.github.bakil309275.alaisai.core.network.api.EcoApi
import io.github.bakil309275.alaisai.core.network.model.AdminToggleRequest
import io.github.bakil309275.alaisai.core.network.model.CommentDto
import io.github.bakil309275.alaisai.core.network.model.CommentRequest
import io.github.bakil309275.alaisai.core.network.model.CreatePostRequest
import io.github.bakil309275.alaisai.core.network.model.EcoGiftDto
import io.github.bakil309275.alaisai.core.network.model.EcoGiftRequest
import io.github.bakil309275.alaisai.core.network.model.EcoGiftResponse
import io.github.bakil309275.alaisai.core.network.model.FollowOpRequest
import io.github.bakil309275.alaisai.core.network.model.PostDto
import io.github.bakil309275.alaisai.core.network.model.PostMediaDto
import io.github.bakil309275.alaisai.core.network.model.ReactRequest
import io.github.bakil309275.alaisai.core.network.model.ReactionKind
import io.github.bakil309275.alaisai.core.network.model.ReportRequest
import io.github.bakil309275.alaisai.core.network.model.UploadedFileDto
import io.github.bakil309275.alaisai.core.security.SecureSessionStore
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FeedRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: AlaisaiApi,
    private val ecoApi: EcoApi,
    private val database: AlaisaiDatabase,
    private val sessionStore: SecureSessionStore,
    private val json: Json,
) {
    private val uploadEngine: ResumableUploadEngine by lazy {
        ResumableUploadEngine(
            gateway = RetrofitChunkedUploadGateway(api),
            checkpointStore = FileUploadCheckpointStore(
                directory = File(context.filesDir, "upload_checkpoints"),
                json = json,
            ),
        )
    }
    fun isSignedIn(): Boolean = !sessionStore.getUserToken().isNullOrBlank()

    @OptIn(ExperimentalPagingApi::class)
    fun pagedFeed(
        scope: String = "platform",
        videoOnly: Boolean = false,
    ): Flow<PagingData<PostEntity>> {
        val postDao = database.postDao()
        return Pager(
            config = PagingConfig(
                pageSize = 20,
                prefetchDistance = 4,
                initialLoadSize = 20,
                enablePlaceholders = false,
            ),
            remoteMediator = FeedRemoteMediator(
                scope = scope,
                api = api,
                database = database,
                json = json,
            ),
            pagingSourceFactory = {
                if (videoOnly) postDao.videoOnlyPagingSource(scope)
                else postDao.pagingSource(scope)
            },
        ).flow
    }

    fun observeAllReactions(): Flow<List<PostReactionEntity>> =
        database.postReactionDao().observeAll()

    suspend fun toggleReaction(postId: Int, kind: String = ReactionKind.LIKE): Result<Unit> = runCatching {
        val reactionDao = database.postReactionDao()
        val current = reactionDao.getById(postId) ?: PostReactionEntity(postId = postId)
        val newOn = if (kind == ReactionKind.LIKE) !current.myLike else true

        val optimistic = if (kind == ReactionKind.LIKE) {
            current.copy(
                likeCount = (current.likeCount + if (newOn) 1 else -1).coerceAtLeast(0),
                myLike = newOn,
                updatedAt = System.currentTimeMillis(),
            )
        } else {
            current.copy(updatedAt = System.currentTimeMillis())
        }
        reactionDao.upsert(optimistic)

        try {
            val response = api.react(
                ReactRequest(
                    did = sessionStore.getOrCreateDeviceId(),
                    item = "p$postId",
                    kind = kind,
                    on = newOn,
                ),
            )
            reactionDao.upsert(
                optimistic.copy(
                    likeCount = response.counts[ReactionKind.LIKE] ?: optimistic.likeCount,
                    loveCount = response.counts[ReactionKind.LOVE] ?: optimistic.loveCount,
                    clapCount = response.counts[ReactionKind.CLAP] ?: optimistic.clapCount,
                    wowCount = response.counts[ReactionKind.WOW] ?: optimistic.wowCount,
                    prayCount = response.counts[ReactionKind.PRAY] ?: optimistic.prayCount,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        } catch (t: Throwable) {
            reactionDao.upsert(current)
            throw t
        }
    }

    suspend fun toggleLike(postId: Int): Result<Unit> = toggleReaction(postId, ReactionKind.LIKE)

    suspend fun uploadAttachment(
        file: File,
        fileName: String,
        mimeType: String,
        ownerDeclared: Boolean,
        onProgress: (Float) -> Unit = {},
    ): Result<UploadedFileDto> = runCatching {
        uploadEngine.upload(
            request = UploadRequest(
                localId = "post_${UUID.randomUUID()}",
                fileName = fileName,
                mimeType = mimeType,
                totalSize = file.length(),
                ownerDeclared = ownerDeclared,
            ),
            reader = FileSliceReader(file),
            onProgress = { progress -> onProgress(progress.fraction) },
        )
    }

    suspend fun deleteUploadedDraft(fileId: String) {
        if (fileId.isNotBlank()) {
            runCatching { api.deleteDraftFile(fileId) }
        }
    }

    suspend fun createPost(
        text: String,
        link: String = "",
        scope: String = "platform",
        media: List<PostMediaDto> = emptyList(),
        scopes: List<String> = emptyList(),
    ): Result<Int> = runCatching {
        val cleanText = text.trim()
        require(cleanText.isNotEmpty() || media.isNotEmpty()) { "اكتب نص المنشور أو أرفق ملفاً أولاً" }
        val cleanLink = link.trim().takeIf { it.startsWith("https://") || it.startsWith("http://") }.orEmpty()
        val cleanScope = scope.trim().ifBlank { "platform" }
        val targetScopes = scopes.map { it.trim() }.filter { it.isNotEmpty() }.distinct().ifEmpty { listOf(cleanScope) }
        api.createPost(
            CreatePostRequest(
                text = cleanText,
                link = cleanLink,
                scopes = targetScopes,
                media = media,
            ),
        ).id
    }

    suspend fun toggleFollow(userId: Int, follow: Boolean): Result<Unit> = runCatching {
        require(userId > 0) { "معرّف العضو غير صالح" }
        api.followUser(userId, FollowOpRequest(off = !follow))
        Unit
    }

    suspend fun getAuthorPosts(
        authorId: Int,
        scope: String = "platform",
        before: Int? = null,
    ): Result<List<PostDto>> = runCatching {
        require(authorId > 0) { "معرّف الكاتب غير صالح" }
        val cleanScope = scope.trim().ifBlank { "platform" }
        api.getPosts(
            before = before,
            scope = cleanScope,
            author = authorId,
            limit = 20,
        ).posts
    }

    suspend fun searchPosts(
        query: String,
        scope: String = "platform",
    ): Result<List<PostDto>> = runCatching {
        val cleanQuery = query.trim()
        require(cleanQuery.isNotEmpty()) { "اكتب كلمة بحث أولاً" }
        val cleanScope = scope.trim().ifBlank { "platform" }
        api.getPosts(
            scope = cleanScope,
            query = cleanQuery,
            limit = 20,
        ).posts
    }

    suspend fun getComments(postId: Int): Result<List<CommentDto>> = runCatching {
        api.getComments(postId).comments
    }

    suspend fun sendComment(postId: Int, text: String): Result<Unit> = runCatching {
        val clean = text.trim()
        require(clean.isNotEmpty()) { "اكتب تعليقك أولاً" }
        api.postComment(postId, CommentRequest(text = clean))
        Unit
    }

    suspend fun reportPost(postId: Int, reason: String): Result<Unit> = runCatching {
        api.reportPost(ReportRequest(post = postId, reason = reason.trim().ifBlank { "محتوى غير مناسب" }))
        Unit
    }

    suspend fun deletePost(postId: Int): Result<Unit> = runCatching {
        api.deletePost(postId)
        database.postDao().deleteById(postId)
    }

    // ---------- Eco Gifts (Real Worker routes) ----------

    suspend fun loadGiftCatalog(): Result<List<EcoGiftDto>> = runCatching {
        ecoApi.getConfig().gifts
    }

    suspend fun loadWalletBalance(): Result<Double> = runCatching {
        ecoApi.getMe().bal
    }

    suspend fun sendGift(
        toUserId: Int,
        giftId: String,
        useFree: Boolean = false,
    ): Result<EcoGiftResponse> = runCatching {
        require(toUserId > 0) { "صاحب المنشور غير صالح" }
        require(giftId.isNotBlank()) { "اختر هدية أولاً" }
        ecoApi.sendGift(EcoGiftRequest(to = toUserId, gift = giftId, free = useFree))
    }

    // ---------- Owner Moderation (requires stored Owner key) ----------

    private fun requireOwnerBearer(): String {
        val key = sessionStore.getOwnerKey()?.takeIf { it.isNotBlank() }
            ?: error("صلاحية المالك غير متوفرة")
        return "Bearer $key"
    }

    suspend fun ownerPinPost(postId: Int, unpin: Boolean): Result<Unit> = runCatching {
        api.adminPinPost(requireOwnerBearer(), postId, AdminToggleRequest(off = unpin))
        Unit
    }

    suspend fun ownerHidePost(postId: Int, unhide: Boolean): Result<Unit> = runCatching {
        api.adminHidePost(requireOwnerBearer(), postId, AdminToggleRequest(off = unhide))
        if (!unhide) {
            database.postDao().deleteById(postId)
        }
    }

    suspend fun ownerDeletePost(postId: Int): Result<Unit> = runCatching {
        api.adminDeletePost(requireOwnerBearer(), postId)
        database.postDao().deleteById(postId)
    }

    suspend fun ownerBanUser(userId: Int, unban: Boolean): Result<Unit> = runCatching {
        require(userId > 0) { "معرّف العضو غير صالح" }
        api.adminBanUser(requireOwnerBearer(), userId, AdminToggleRequest(off = unban))
        Unit
    }
}
