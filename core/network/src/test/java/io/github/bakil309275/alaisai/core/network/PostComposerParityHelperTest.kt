package io.github.bakil309275.alaisai.core.network

import io.github.bakil309275.alaisai.core.network.model.ExternalPageEntry
import io.github.bakil309275.alaisai.core.network.model.PostComposerParityHelper
import io.github.bakil309275.alaisai.core.network.model.PostDestinationOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PostComposerParityHelperTest {

    @Test
    fun validatesHttpsUrlsStrictly() {
        assertTrue(PostComposerParityHelper.isValidHttpsUrl("https://facebook.com/my-page"))
        assertFalse(PostComposerParityHelper.isValidHttpsUrl("http://facebook.com/my-page"))
        assertFalse(PostComposerParityHelper.isValidHttpsUrl("https://bad url with spaces.com"))
        assertFalse(PostComposerParityHelper.isValidHttpsUrl("https://a"))
    }

    @Test
    fun buildsDestinationsAndCapsExternalPagesAtEight() {
        val pages = (1..10).map { i ->
            ExternalPageEntry(id = "p$i", type = "facebook", name = "صفحة $i", url = "https://fb.com/p$i")
        }
        val built = PostComposerParityHelper.buildDestinations(
            addons = listOf("biz" to "إدارة الأعمال", "biz" to "مكرر"),
            groups = listOf(7 to "فريقي", 0 to "غير صالح"),
            externalPages = pages,
        )
        assertEquals(1 + 1 + 1 + PostComposerParityHelper.MAX_EXTERNAL_PAGES, built.size)
        assertEquals(PostDestinationOption.Kind.PLATFORM, built.first().kind)
        assertEquals("addon:biz", built[1].key)
        assertEquals("group:7", built[2].key)
        assertEquals("page:p1", built[3].key)
        assertEquals("page:p8", built.last().key)
    }

    @Test
    fun privateGroupSelectionIsMutuallyExclusive() {
        val start = setOf("platform", "addon:biz", "page:p1")
        val (withGroup, exclusive) = PostComposerParityHelper.toggleDestination(start, "group:5")
        assertTrue(exclusive)
        assertEquals(setOf("group:5"), withGroup)

        val (backToPlatform, exclusive2) = PostComposerParityHelper.toggleDestination(withGroup, "platform")
        assertFalse(exclusive2)
        assertEquals(setOf("platform"), backToPlatform)

        val (withSecondGroup, exclusive3) = PostComposerParityHelper.toggleDestination(setOf("group:5"), "group:9")
        assertTrue(exclusive3)
        assertEquals(setOf("group:9"), withSecondGroup)

        val (deselected, exclusive4) = PostComposerParityHelper.toggleDestination(setOf("group:9"), "group:9")
        assertFalse(exclusive4)
        assertTrue(deselected.isEmpty())
    }

    @Test
    fun splitsServerScopesAndExternalPagesAndBuildsShareText() {
        val p1 = ExternalPageEntry(id = "p1", type = "whatsapp", name = "واتساب", url = "https://wa.me/967700000000")
        val p2 = ExternalPageEntry(id = "p2", type = "telegram", name = "تلغرام", url = "https://t.me/channel")
        val (scopes, pages) = PostComposerParityHelper.splitServerAndExternal(
            selectedKeys = setOf("platform", "addon:biz", "page:p1"),
            externalPages = listOf(p1, p2),
        )
        assertEquals(listOf("platform", "addon:biz"), scopes)
        assertEquals(listOf(p1), pages)
        assertEquals(
            "مرحباً بالجميع\nhttps://example.com/post",
            PostComposerParityHelper.buildShareableText("  مرحباً بالجميع  ", "https://example.com/post"),
        )
        assertEquals(
            "مرحباً",
            PostComposerParityHelper.buildShareableText("مرحباً", "http://insecure.example.com"),
        )
    }
}
