package io.github.bakil309275.alaisai.feature.feed.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedFilterHelperTest {

    private fun sampleCard(
        id: Int,
        authorId: Int = 10 + id,
        official: Boolean = false,
        imageUrl: String? = null,
        text: String = "منشور $id",
    ) = FeedCardUiModel(
        id = id,
        authorId = authorId,
        authorName = "عضو $id",
        authorAvatarUrl = null,
        official = official,
        pinned = false,
        mine = false,
        text = text,
        link = null,
        commentsCount = 0,
        videoUri = null,
        posterUrl = null,
        imageUrl = imageUrl,
    )

    @Test
    fun normalizeScope_defaultsBlankToPlatformAndPreservesAddonScope() {
        assertEquals("platform", FeedFilterHelper.normalizeScope(null))
        assertEquals("platform", FeedFilterHelper.normalizeScope(""))
        assertEquals("platform", FeedFilterHelper.normalizeScope("   "))
        assertEquals("addon:calc", FeedFilterHelper.normalizeScope("  addon:calc "))
    }

    @Test
    fun sanitizeSearchQuery_trimsCollapsesWhitespaceAndCapsLength() {
        assertEquals("مرحبا بالعالم", FeedFilterHelper.sanitizeSearchQuery("  مرحبا   بالعالم\t\n "))
        val longInput = "أ".repeat(200)
        assertEquals(120, FeedFilterHelper.sanitizeSearchQuery(longInput).length)
        assertEquals("", FeedFilterHelper.sanitizeSearchQuery("   "))
    }

    @Test
    fun toggleIdSet_addsAndRemovesImmutably() {
        val initial = setOf(1, 3)
        val added = FeedFilterHelper.toggleIdSet(initial, 5)
        assertEquals(setOf(1, 3, 5), added)
        assertEquals(setOf(1, 3), initial)

        val removed = FeedFilterHelper.toggleIdSet(added, 3)
        assertEquals(setOf(1, 5), removed)
    }

    @Test
    fun filterBookmarked_returnsOnlySavedPostsInOrder() {
        val posts = listOf(sampleCard(1), sampleCard(2), sampleCard(3), sampleCard(4))
        assertTrue(FeedFilterHelper.filterBookmarked(posts, emptySet()).isEmpty())

        val filtered = FeedFilterHelper.filterBookmarked(posts, setOf(2, 4, 99))
        assertEquals(listOf(2, 4), filtered.map { it.id })
    }

    @Test
    fun filterByCategory_filtersAllOfficialImagesFollowingBookmarkedAndVideo() {
        val posts = listOf(
            sampleCard(id = 1, authorId = 100, official = true, imageUrl = null),
            sampleCard(id = 2, authorId = 200, official = false, imageUrl = "https://example.com/a.jpg"),
            sampleCard(id = 3, authorId = 300, official = true, imageUrl = "https://example.com/b.jpg"),
            sampleCard(id = 4, authorId = 200, official = false, imageUrl = null),
        )

        assertEquals(
            listOf(1, 2, 3, 4),
            FeedFilterHelper.filterByCategory(posts, FeedCategoryFilter.ALL, emptySet(), emptySet()).map { it.id },
        )
        assertEquals(
            listOf(1, 3),
            FeedFilterHelper.filterByCategory(posts, FeedCategoryFilter.OFFICIAL, emptySet(), emptySet()).map { it.id },
        )
        assertEquals(
            listOf(2, 3),
            FeedFilterHelper.filterByCategory(posts, FeedCategoryFilter.IMAGES, emptySet(), emptySet()).map { it.id },
        )
        assertTrue(
            FeedFilterHelper.filterByCategory(posts, FeedCategoryFilter.FOLLOWING, emptySet(), emptySet()).isEmpty(),
        )
        assertEquals(
            listOf(2, 4),
            FeedFilterHelper.filterByCategory(posts, FeedCategoryFilter.FOLLOWING, emptySet(), setOf(200)).map { it.id },
        )
        assertEquals(
            listOf(3, 4),
            FeedFilterHelper.filterByCategory(posts, FeedCategoryFilter.BOOKMARKED, setOf(3, 4), emptySet()).map { it.id },
        )
        assertTrue(
            FeedFilterHelper.filterByCategory(posts, FeedCategoryFilter.VIDEO, emptySet(), emptySet()).isEmpty(),
        )
    }

    @Test
    fun videoPlayerMath_aspectRatioMatchesClipAndClampsSafely() {
        val eps = 0.001f
        assertEquals(9f / 16f, VideoPlayerMath.computeVideoAspectRatio(1080, 1920), eps)
        assertEquals(1f, VideoPlayerMath.computeVideoAspectRatio(1080, 1080), eps)
        assertEquals(16f / 9f, VideoPlayerMath.computeVideoAspectRatio(1920, 1080), eps)
        assertEquals(VideoPlayerMath.MAX_ASPECT_RATIO, VideoPlayerMath.computeVideoAspectRatio(3840, 1000), eps)
        assertEquals(VideoPlayerMath.MIN_ASPECT_RATIO, VideoPlayerMath.computeVideoAspectRatio(400, 1600), eps)
        assertEquals(1.5f, VideoPlayerMath.computeVideoAspectRatio(720, 720, pixelWidthHeightRatio = 1.5f), eps)
        assertEquals(VideoPlayerMath.DEFAULT_FEED_ASPECT_RATIO, VideoPlayerMath.computeVideoAspectRatio(0, 1080), eps)
        assertEquals(VideoPlayerMath.DEFAULT_FEED_ASPECT_RATIO, VideoPlayerMath.computeVideoAspectRatio(1080, -5), eps)
        assertEquals(1f, VideoPlayerMath.computeVideoAspectRatio(1080, 1080, pixelWidthHeightRatio = Float.NaN), eps)
        assertEquals(1f, VideoPlayerMath.computeVideoAspectRatio(1080, 1080, pixelWidthHeightRatio = Float.POSITIVE_INFINITY), eps)
    }

    @Test
    fun videoPlayerMath_clampSeekMs_handlesTenSecondSkipAndBoundaries() {
        assertEquals(0L, VideoPlayerMath.clampSeekMs(4_000L, -VideoPlayerMath.SKIP_DELTA_MS, 60_000L))
        assertEquals(15_000L, VideoPlayerMath.clampSeekMs(25_000L, -VideoPlayerMath.SKIP_DELTA_MS, 60_000L))
        assertEquals(60_000L, VideoPlayerMath.clampSeekMs(55_000L, VideoPlayerMath.SKIP_DELTA_MS, 60_000L))
        assertEquals(20_000L, VideoPlayerMath.clampSeekMs(10_000L, VideoPlayerMath.SKIP_DELTA_MS, 60_000L))
        assertEquals(0L, VideoPlayerMath.clampSeekMs(3_000L, -VideoPlayerMath.SKIP_DELTA_MS, 0L))
        assertEquals(13_000L, VideoPlayerMath.clampSeekMs(3_000L, VideoPlayerMath.SKIP_DELTA_MS, -1L))
    }

    @Test
    fun videoPlayerMath_stepVideoIndexAndPointsFormatting() {
        assertEquals(0, VideoPlayerMath.stepVideoIndex(0, -1, 5))
        assertEquals(2, VideoPlayerMath.stepVideoIndex(1, 1, 5))
        assertEquals(4, VideoPlayerMath.stepVideoIndex(4, 1, 5))
        assertEquals(0, VideoPlayerMath.stepVideoIndex(2, 1, 0))

        assertEquals(0L, VideoPlayerMath.dollarsToPoints(-5.0))
        assertEquals(0L, VideoPlayerMath.dollarsToPoints(0.0))
        assertEquals(1250L, VideoPlayerMath.dollarsToPoints(12.50))
        assertEquals("1,250", VideoPlayerMath.formatPoints(12.50))
        assertEquals("100,050", VideoPlayerMath.formatPoints(1000.5))
    }
}
