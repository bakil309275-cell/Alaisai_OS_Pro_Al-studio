package io.github.bakil309275.alaisai.feature.wallet

import io.github.bakil309275.alaisai.core.network.model.EcoBulkOfferDto
import io.github.bakil309275.alaisai.core.network.model.EcoOwnedItemDto
import io.github.bakil309275.alaisai.core.network.model.EcoRewardResponse
import io.github.bakil309275.alaisai.feature.wallet.data.WalletRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WalletRulesTest {

    private val offers = listOf(
        EcoBulkOfferDto(id = "bk2", min = 50, free = 8),
        EcoBulkOfferDto(id = "bk1", min = 10, free = 1),
    )

    @Test
    fun `returns zero for non-positive quantities or empty rules`() {
        assertEquals(0, WalletRepository.calculateBulkBonus(0, offers))
        assertEquals(0, WalletRepository.calculateBulkBonus(-5, offers))
        assertEquals(0, WalletRepository.calculateBulkBonus(100, emptyList()))
    }

    @Test
    fun `returns zero below lowest qualifying minimum`() {
        assertEquals(0, WalletRepository.calculateBulkBonus(9, offers))
    }

    @Test
    fun `picks highest qualifying rule regardless of input order`() {
        assertEquals(1, WalletRepository.calculateBulkBonus(10, offers))
        assertEquals(1, WalletRepository.calculateBulkBonus(49, offers))
        assertEquals(8, WalletRepository.calculateBulkBonus(50, offers))
        assertEquals(8, WalletRepository.calculateBulkBonus(120, offers))
    }

    @Test
    fun `validates positive ad ids strictly`() {
        assertFalse(WalletRepository.isValidAdId(0))
        assertFalse(WalletRepository.isValidAdId(-7))
        assertTrue(WalletRepository.isValidAdId(1))
        assertTrue(WalletRepository.isValidAdId(99))
    }

    @Test
    fun `formats ad reward outcomes accurately`() {
        val cashMsg = WalletRepository.formatRewardOutcome(
            EcoRewardResponse(ok = true, reward = "cash", amount = 0.5),
        )
        assertTrue(cashMsg.contains("0.5$"))

        val giftMsg = WalletRepository.formatRewardOutcome(
            EcoRewardResponse(ok = true, reward = "gift", gift = "وردة"),
        )
        assertTrue(giftMsg.contains("وردة"))

        val noneMsg = WalletRepository.formatRewardOutcome(
            EcoRewardResponse(ok = true, reward = "none"),
        )
        assertTrue(noneMsg.contains("لا توجد مكافأة"))

        val genericMsg = WalletRepository.formatRewardOutcome(
            EcoRewardResponse(ok = true, reward = "recorded"),
        )
        assertTrue(genericMsg.contains("بنجاح"))
    }

    @Test
    fun `validates eco spend requests and ownership rules`() {
        val owned = listOf(EcoOwnedItemDto(kind = "plan", id = "pro"))
        assertTrue(WalletRepository.isOwned(owned, "plan", "pro"))
        assertFalse(WalletRepository.isOwned(owned, "plan", "basic"))

        assertNotNull(WalletRepository.validateSpendRequest("invalid", "x"))
        assertNotNull(WalletRepository.validateSpendRequest("plan", "   "))
        assertNotNull(WalletRepository.validateSpendRequest("plan", "pro", owned = owned))
        assertNull(WalletRepository.validateSpendRequest("plan", "basic", owned = owned))
        assertNull(WalletRepository.validateSpendRequest("channel", "ch1", owned = owned))
        assertNull(WalletRepository.validateSpendRequest("addon", "adn1", owned = owned))

        // Ads require business + text and may be purchased repeatedly
        assertNotNull(WalletRepository.validateSpendRequest("ad", "pkg1", business = "", text = "Hello"))
        assertNotNull(WalletRepository.validateSpendRequest("ad", "pkg1", business = "Shop", text = " "))
        assertNull(
            WalletRepository.validateSpendRequest(
                kind = "ad",
                itemId = "pkg1",
                owned = listOf(EcoOwnedItemDto(kind = "ad", id = "pkg1")),
                business = "متجر النور",
                text = "خصم خاص",
            ),
        )
    }
}
