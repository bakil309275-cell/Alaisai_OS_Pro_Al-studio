package io.github.bakil309275.alaisai.core.network

import io.github.bakil309275.alaisai.core.network.model.InPlaceRowUpdater
import io.github.bakil309275.alaisai.core.network.model.OfflineAssistantFallback
import io.github.bakil309275.alaisai.core.network.model.ShareAndQrPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatchDParityHelpersTest {

    @Test
    fun shareAndQrPolicy_validatesUrlsAndRejectsDangerousSchemes() {
        assertEquals(
            "https://bakil309275-cell.github.io/Alaisai_OS_Pro/",
            ShareAndQrPolicy.sanitizeShareUrl("  https://bakil309275-cell.github.io/Alaisai_OS_Pro/  "),
        )
        assertNull(ShareAndQrPolicy.sanitizeShareUrl("javascript:alert(1)"))
        assertNull(ShareAndQrPolicy.sanitizeShareUrl("https://user:pass@example.com/a"))
        assertNull(ShareAndQrPolicy.sanitizeShareUrl("https://example.com/\nbad"))

        assertTrue(ShareAndQrPolicy.isSafeQrPayload("https://example.com/channel"))
        assertFalse(ShareAndQrPolicy.isSafeQrPayload("javascript:void(0)"))
        assertFalse(ShareAndQrPolicy.isSafeQrPayload("data:text/html,<script>alert(1)</script>"))
        assertFalse(ShareAndQrPolicy.isSafeQrPayload("file:///etc/passwd"))

        val msg = ShareAndQrPolicy.buildChannelShareMessage("قناة\nالعيسائي", "https://example.com/ch")
        assertNotNull(msg)
        assertEquals("قناة العيسائي\nhttps://example.com/ch", msg)
    }

    @Test
    fun offlineAssistantFallback_returnsHelpfulGuidanceWithoutNetwork() {
        val syncReply = OfflineAssistantFallback.answer("كيف تتم المزامنة مع github؟")
        assertTrue(syncReply.text.contains("المزامنة"))
        assertTrue(syncReply.suggestsRetryWhenOnline)

        val vaultReply = OfflineAssistantFallback.answer("أين ملفات الخزنة؟")
        assertTrue(vaultReply.text.contains("الخزنة"))

        val cachedReply = OfflineAssistantFallback.answer("مرحبا", hasLocalCache = true)
        assertTrue(cachedReply.fromOfflineCache)
    }

    @Test
    fun inPlaceRowUpdater_updatesAndRemovesRowsWithoutReloadingList() {
        data class Row(val id: String, val author: String, val text: String, val banned: Boolean = false)

        val rows = listOf(
            Row("1", "u1", "first"),
            Row("2", "u2", "second"),
            Row("3", "u2", "third"),
        )

        val afterDelete = InPlaceRowUpdater.removeById(rows, "1") { it.id }
        assertEquals(listOf("2", "3"), afterDelete.map { it.id })

        val afterBan = InPlaceRowUpdater.replaceById(rows, "2", { it.id }) { it.copy(banned = true) }
        assertTrue(afterBan.first { it.id == "2" }.banned)
        assertFalse(afterBan.first { it.id == "1" }.banned)

        val afterPurge = InPlaceRowUpdater.removeAuthorItems(rows, "u2") { it.author }
        assertEquals(listOf("1"), afterPurge.map { it.id })
    }
}
