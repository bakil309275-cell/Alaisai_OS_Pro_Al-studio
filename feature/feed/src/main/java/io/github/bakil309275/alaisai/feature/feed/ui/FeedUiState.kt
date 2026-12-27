package io.github.bakil309275.alaisai.feature.feed.ui

import android.net.Uri
import io.github.bakil309275.alaisai.core.database.entity.PostEntity
import io.github.bakil309275.alaisai.core.database.entity.PostReactionEntity
import io.github.bakil309275.alaisai.core.media.D1ChunkDataSource
import io.github.bakil309275.alaisai.core.network.ServerEndpoints
import io.github.bakil309275.alaisai.core.network.model.CommentDto
import io.github.bakil309275.alaisai.core.network.model.EcoGiftDto
import io.github.bakil309275.alaisai.core.network.model.PostDto
import io.github.bakil309275.alaisai.core.network.model.PostMediaDto
import kotlinx.serialization.json.Json
import java.util.Locale
import kotlin.math.roundToLong

enum class FeedCategoryFilter {
    ALL,
    OFFICIAL,
    VIDEO,
    IMAGES,
    FOLLOWING,
    BOOKMARKED,
}

data class VideoPipSession(
    val post: FeedCardUiModel,
    val videoUri: Uri,
    val startPositionMs: Long = 0L,
    val aspectRatio: Float = VideoPlayerMath.DEFAULT_FEED_ASPECT_RATIO,
    val playbackSpeed: Float = 1f,
    val loopEnabled: Boolean = false,
)

data class FeedCardUiModel(
    val id: Int,
    val authorId: Int,
    val authorName: String,
    val authorAvatarUrl: String?,
    val official: Boolean,
    val pinned: Boolean,
    val mine: Boolean,
    val text: String,
    val link: String?,
    val commentsCount: Int,
    val videoUri: Uri?,
    val posterUrl: String?,
    val imageUrl: String?,
)

private fun buildFeedCardUiModel(
    id: Int,
    authorId: Int,
    authorName: String,
    authorAvatarVersion: Long,
    official: Boolean,
    pinned: Boolean,
    mine: Boolean,
    text: String,
    link: String?,
    commentsCount: Int,
    mediaItems: List<PostMediaDto>,
): FeedCardUiModel {
    val firstVideo = mediaItems.firstOrNull { it.isVideo }
    val videoUri: Uri? = when {
        firstVideo == null -> null
        firstVideo.t == "vid" && !firstVideo.u.isNullOrBlank() -> Uri.parse(firstVideo.u)
        firstVideo.t == "file" && !firstVideo.id.isNullOrBlank() -> {
            if (firstVideo.mode == "d1") {
                D1ChunkDataSource.buildUri(
                    fileId = firstVideo.id!!,
                    totalSize = firstVideo.size ?: -1L,
                )
            } else {
                Uri.parse(ServerEndpoints.fileStreamUrl(firstVideo.id!!))
            }
        }
        else -> null
    }

    val firstImage = mediaItems.firstOrNull { it.isImage }
    val imageUrl: String? = when {
        firstImage == null -> null
        !firstImage.u.isNullOrBlank() -> firstImage.u
        !firstImage.d.isNullOrBlank() -> firstImage.d
        !firstImage.id.isNullOrBlank() -> ServerEndpoints.fileStreamUrl(firstImage.id!!)
        else -> null
    }

    return FeedCardUiModel(
        id = id,
        authorId = authorId,
        authorName = authorName.ifBlank { "عضو العيسائي" },
        authorAvatarUrl = if (authorAvatarVersion > 0L) {
            ServerEndpoints.avatarUrl(authorId, authorAvatarVersion)
        } else null,
        official = official,
        pinned = pinned,
        mine = mine,
        text = text,
        link = link?.takeIf { it.startsWith("https://") || it.startsWith("http://") },
        commentsCount = commentsCount,
        videoUri = videoUri,
        posterUrl = firstVideo?.poster,
        imageUrl = imageUrl,
    )
}

fun PostEntity.toUiModel(json: Json): FeedCardUiModel {
    val mediaItems: List<PostMediaDto> = runCatching {
        json.decodeFromString<List<PostMediaDto>>(mediaJson)
    }.getOrDefault(emptyList())

    return buildFeedCardUiModel(
        id = id,
        authorId = authorId,
        authorName = authorName,
        authorAvatarVersion = authorAvatarVersion,
        official = official,
        pinned = pin,
        mine = mine,
        text = text,
        link = link,
        commentsCount = commentsCount,
        mediaItems = mediaItems,
    )
}

fun PostDto.toUiModel(): FeedCardUiModel = buildFeedCardUiModel(
    id = id,
    authorId = author.id,
    authorName = author.name,
    authorAvatarVersion = author.av,
    official = official,
    pinned = pin,
    mine = mine,
    text = text,
    link = link,
    commentsCount = comments,
    mediaItems = media,
)

data class AuthorProfileState(
    val authorId: Int,
    val authorName: String,
    val authorAvatarUrl: String?,
    val official: Boolean,
    val loading: Boolean = false,
    val posts: List<FeedCardUiModel> = emptyList(),
    val error: String? = null,
    val followBusy: Boolean = false,
)

data class PendingAttachmentUiModel(
    val fileId: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val mediaDto: PostMediaDto,
) {
    val isVideo: Boolean get() = mimeType.startsWith("video/")
    val isImage: Boolean get() = mimeType.startsWith("image/")
}

data class FeedUiState(
    val scope: String = "platform",
    val selectedCategory: FeedCategoryFilter = FeedCategoryFilter.ALL,
    val videoOnly: Boolean = false,
    val bookmarkedOnly: Boolean = false,
    val muted: Boolean = false,
    val bookmarkedPostIds: Set<Int> = emptySet(),
    val followedUserIds: Set<Int> = emptySet(),
    val reactionsByPostId: Map<Int, PostReactionEntity> = emptyMap(),
    val statusMessage: String? = null,
    val activeCommentsPostId: Int? = null,
    val commentsLoading: Boolean = false,
    val comments: List<CommentDto> = emptyList(),
    val sendingComment: Boolean = false,
    val creatingPost: Boolean = false,
    val uploadingAttachment: Boolean = false,
    val uploadProgress: Float? = null,
    val uploadStatusMessage: String? = null,
    val pendingAttachments: List<PendingAttachmentUiModel> = emptyList(),
    val videoOwnerDeclared: Boolean = false,
    val isSignedIn: Boolean = false,
    val searchActive: Boolean = false,
    val searchQuery: String = "",
    val searchSubmitted: Boolean = false,
    val searchLoading: Boolean = false,
    val searchResults: List<FeedCardUiModel> = emptyList(),
    val searchError: String? = null,
    val activeAuthorProfile: AuthorProfileState? = null,
    // Gift picker (real EcoApi catalog & POST v1/eco/gift)
    val giftTargetPost: FeedCardUiModel? = null,
    val giftCatalog: List<EcoGiftDto> = emptyList(),
    val giftCatalogLoading: Boolean = false,
    val giftCatalogError: String? = null,
    val sendingGift: Boolean = false,
    val walletBalance: Double? = null,
    // Fullscreen vertical-swipe video overlay & in-app draggable PiP
    val fullscreenStartPostId: Int? = null,
    val fullscreenStartPositionMs: Long = 0L,
    val pipSession: VideoPipSession? = null,
)

/**
 * Pure-JVM helpers for community filtering, bookmarks, follow toggles, scope normalization,
 * and search query sanitization. Kept free of Android SDK calls so JVM unit tests cover it directly.
 */
object FeedFilterHelper {
    const val DEFAULT_SCOPE = "platform"
    private const val MAX_SEARCH_LENGTH = 120
    private val WHITESPACE_RE = Regex("\\s+")

    fun normalizeScope(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        return trimmed.ifEmpty { DEFAULT_SCOPE }
    }

    fun sanitizeSearchQuery(raw: String): String =
        raw.trim().replace(WHITESPACE_RE, " ").take(MAX_SEARCH_LENGTH)

    fun toggleIdSet(current: Set<Int>, id: Int): Set<Int> =
        if (id in current) current - id else current + id

    fun filterBookmarked(
        items: List<FeedCardUiModel>,
        bookmarkedIds: Set<Int>,
    ): List<FeedCardUiModel> {
        if (bookmarkedIds.isEmpty()) return emptyList()
        return items.filter { it.id in bookmarkedIds }
    }

    fun filterByCategory(
        items: List<FeedCardUiModel>,
        category: FeedCategoryFilter,
        bookmarkedIds: Set<Int>,
        followedUserIds: Set<Int>,
    ): List<FeedCardUiModel> = when (category) {
        FeedCategoryFilter.ALL -> items
        FeedCategoryFilter.OFFICIAL -> items.filter { it.official }
        FeedCategoryFilter.VIDEO -> items.filter { it.videoUri != null }
        FeedCategoryFilter.IMAGES -> items.filter { it.imageUrl != null && it.videoUri == null }
        FeedCategoryFilter.FOLLOWING -> if (followedUserIds.isEmpty()) emptyList() else items.filter { it.authorId in followedUserIds }
        FeedCategoryFilter.BOOKMARKED -> filterBookmarked(items, bookmarkedIds)
    }
}

/**
 * Pure-JVM math helpers for dynamic video aspect ratios, PiP seek clamping,
 * fullscreen swipe indexing, and points formatting (1 USD = 100 points matching `commerce.js`).
 */
object VideoPlayerMath {
    const val DEFAULT_FEED_ASPECT_RATIO = 4f / 5f
    const val MIN_ASPECT_RATIO = 9f / 16f
    const val MAX_ASPECT_RATIO = 1.91f
    const val SKIP_DELTA_MS = 10_000L

    fun computeVideoAspectRatio(
        width: Int,
        height: Int,
        pixelWidthHeightRatio: Float = 1f,
    ): Float {
        if (width <= 0 || height <= 0) return DEFAULT_FEED_ASPECT_RATIO
        val par = if (pixelWidthHeightRatio > 0f && pixelWidthHeightRatio.isFinite()) pixelWidthHeightRatio else 1f
        val raw = (width.toFloat() * par) / height.toFloat()
        if (!raw.isFinite() || raw <= 0f) return DEFAULT_FEED_ASPECT_RATIO
        return raw.coerceIn(MIN_ASPECT_RATIO, MAX_ASPECT_RATIO)
    }

    fun clampSeekMs(currentMs: Long, deltaMs: Long, durationMs: Long): Long {
        val target = currentMs + deltaMs
        if (durationMs <= 0L) return target.coerceAtLeast(0L)
        return target.coerceIn(0L, durationMs)
    }

    fun stepVideoIndex(currentIndex: Int, delta: Int, count: Int): Int {
        if (count <= 0) return 0
        return (currentIndex + delta).coerceIn(0, count - 1)
    }

    fun dollarsToPoints(usd: Double): Long = (usd.coerceAtLeast(0.0) * 100.0).roundToLong()

    fun formatPoints(usd: Double): String = String.format(Locale.US, "%,d", dollarsToPoints(usd))
}
