package io.github.bakil309275.alaisai.feature.feed.data

import androidx.paging.ExperimentalPagingApi
import androidx.paging.LoadType
import androidx.paging.PagingState
import androidx.paging.RemoteMediator
import androidx.room.withTransaction
import io.github.bakil309275.alaisai.core.database.AlaisaiDatabase
import io.github.bakil309275.alaisai.core.database.entity.FeedRemoteKeyEntity
import io.github.bakil309275.alaisai.core.database.entity.PostEntity
import io.github.bakil309275.alaisai.core.database.entity.PostReactionEntity
import io.github.bakil309275.alaisai.core.network.api.AlaisaiApi
import io.github.bakil309275.alaisai.core.network.model.PostDto
import io.github.bakil309275.alaisai.core.network.model.ReactionKind
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * RemoteMediator synced with Worker `GET /v1/posts` quirks:
 * 1. Pinned posts stay at top (`ORDER BY pin DESC, id DESC`), so `before` cursor MUST come
 *    from the lowest **unpinned** post ID to prevent skipping older unpinned posts.
 * 2. Reaction counts are absent from `/v1/posts`, so we fetch `/v1/stats?ids=p1,p2,...` right after.
 */
@OptIn(ExperimentalPagingApi::class)
class FeedRemoteMediator(
    private val scope: String,
    private val api: AlaisaiApi,
    private val database: AlaisaiDatabase,
    private val json: Json,
) : RemoteMediator<Int, PostEntity>() {

    private val postDao = database.postDao()
    private val keyDao = database.feedRemoteKeyDao()
    private val reactionDao = database.postReactionDao()

    override suspend fun load(
        loadType: LoadType,
        state: PagingState<Int, PostEntity>,
    ): MediatorResult {
        return try {
            val beforeId: Int? = when (loadType) {
                LoadType.REFRESH -> null
                LoadType.PREPEND -> return MediatorResult.Success(endOfPaginationReached = true)
                LoadType.APPEND -> {
                    val remoteKey = keyDao.getKey(scope)
                    if (remoteKey?.endReached == true) {
                        return MediatorResult.Success(endOfPaginationReached = true)
                    }
                    remoteKey?.nextBeforeId ?: return MediatorResult.Success(endOfPaginationReached = true)
                }
            }

            val pageSize = state.config.pageSize.coerceIn(1, 20)
            val response = api.getPosts(
                before = beforeId,
                scope = scope,
                limit = pageSize,
            )
            val posts = response.posts
            val endReached = posts.isEmpty() || posts.size < pageSize

            // CRITICAL: derive cursor from lowest UNPINNED post ID so old pinned posts don't break pagination.
            val lowestUnpinnedId = posts
                .filterNot { it.pin }
                .minOfOrNull { it.id }

            val previousKey = keyDao.getKey(scope)
            val nextBefore = when {
                lowestUnpinnedId != null -> lowestUnpinnedId
                loadType == LoadType.REFRESH -> null
                else -> previousKey?.nextBeforeId
            }

            val now = System.currentTimeMillis()
            val entities = posts.map { it.toEntity(scope, json, now) }

            database.withTransaction {
                if (loadType == LoadType.REFRESH) {
                    postDao.clearScope(scope)
                    keyDao.delete(scope)
                }
                if (entities.isNotEmpty()) {
                    postDao.upsertAll(entities)
                }
                keyDao.upsert(
                    FeedRemoteKeyEntity(
                        scope = scope,
                        nextBeforeId = nextBefore,
                        endReached = endReached,
                        updatedAt = now,
                    ),
                )
            }

            // Secondary call to hydrate reaction counts from `/v1/stats`.
            if (posts.isNotEmpty()) {
                runCatching {
                    val csvIds = posts.take(50).joinToString(",") { "p${it.id}" }
                    val stats = api.getStats(csvIds)
                    val reactions = posts.map { post ->
                        val counts = stats.counts["p${post.id}"].orEmpty()
                        val existing = reactionDao.getById(post.id)
                        PostReactionEntity(
                            postId = post.id,
                            likeCount = counts[ReactionKind.LIKE] ?: 0,
                            loveCount = counts[ReactionKind.LOVE] ?: 0,
                            clapCount = counts[ReactionKind.CLAP] ?: 0,
                            wowCount = counts[ReactionKind.WOW] ?: 0,
                            prayCount = counts[ReactionKind.PRAY] ?: 0,
                            myLike = existing?.myLike ?: false,
                            updatedAt = now,
                        )
                    }
                    reactionDao.upsertAll(reactions)
                }
            }

            MediatorResult.Success(endOfPaginationReached = endReached)
        } catch (t: Throwable) {
            MediatorResult.Error(t)
        }
    }

    private fun PostDto.toEntity(scope: String, json: Json, cachedAt: Long): PostEntity =
        PostEntity(
            id = id,
            scope = scope,
            ts = ts,
            text = text,
            link = link,
            mediaJson = json.encodeToString(media),
            pin = pin,
            official = official,
            authorId = author.id,
            authorName = author.name,
            authorAvatarVersion = author.av,
            authorKind = author.kind,
            scopesJson = json.encodeToString(scopes),
            mine = mine,
            commentsCount = comments,
            hasVideo = media.any { it.isVideo },
            cachedAt = cachedAt,
        )
}
