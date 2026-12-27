package io.github.bakil309275.alaisai.core.network

import io.github.bakil309275.alaisai.core.network.model.ProfileParityHelper
import io.github.bakil309275.alaisai.core.network.model.UserPrivateDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileParityHelperTest {

    @Test
    fun accountKinds_coverAllFourReferenceValues() {
        assertEquals(listOf("person", "business", "company", "pro"), ProfileParityHelper.ALL_ACCOUNT_KINDS)
        assertTrue(ProfileParityHelper.accountKindLabel("business").contains("تاجر"))
        assertTrue(ProfileParityHelper.accountKindLabel("company").contains("شركة"))
        assertTrue(ProfileParityHelper.accountKindLabel("pro").contains("مختص"))
        assertTrue(ProfileParityHelper.accountKindLabel("unknown").contains("شخصي"))
        assertEquals("👤 شخصي", ProfileParityHelper.accountKindShortLabel("person"))
    }

    @Test
    fun emailVerifyBanner_showsWhenUnverifiedWithEmailOrExplicitlyNeeded() {
        val unverifiedWithEmail = UserPrivateDto(id = 1, name = "A", email = "a@b.com", ver = 0)
        val unverifiedNoEmail = UserPrivateDto(id = 2, name = "B", email = null, ver = 0)
        val verified = UserPrivateDto(id = 3, name = "C", email = "c@d.com", ver = 1)

        assertTrue(ProfileParityHelper.shouldShowEmailVerifyBanner(unverifiedWithEmail, false))
        assertFalse(ProfileParityHelper.shouldShowEmailVerifyBanner(unverifiedNoEmail, false))
        assertTrue(ProfileParityHelper.shouldShowEmailVerifyBanner(unverifiedNoEmail, true))
        assertFalse(ProfileParityHelper.shouldShowEmailVerifyBanner(verified, false))
    }

    @Test
    fun deviceRemovalRules_protectCurrentAndLastDevice() {
        assertTrue(ProfileParityHelper.isCurrentDevice("dev1", "dev1"))
        assertFalse(ProfileParityHelper.isCurrentDevice("dev2", "dev1"))
        assertFalse(ProfileParityHelper.canRemoveDevice("dev1", "dev1", 3))
        assertFalse(ProfileParityHelper.canRemoveDevice("dev2", "dev1", 1))
        assertTrue(ProfileParityHelper.canRemoveDevice("dev2", "dev1", 2))
    }

    @Test
    fun sixDigitCodeValidation_andContactSummary() {
        assertTrue(ProfileParityHelper.isValidSixDigitCode("123456"))
        assertTrue(ProfileParityHelper.isValidSixDigitCode(" 000999 "))
        assertFalse(ProfileParityHelper.isValidSixDigitCode("12345"))
        assertFalse(ProfileParityHelper.isValidSixDigitCode("12a456"))
        assertEquals("a@b.com · 734454642", ProfileParityHelper.contactSummary("a@b.com", "734454642"))
        assertEquals("a@b.com", ProfileParityHelper.contactSummary("a@b.com", "  "))
        assertEquals("", ProfileParityHelper.contactSummary(null, ""))
    }

    @Test
    fun friendBadges_andRelativeTime_matchReference() {
        assertEquals("🤝 صديق", ProfileParityHelper.friendBadgeLabel("friends"))
        assertEquals("⏳ طلب مُرسَل", ProfileParityHelper.friendBadgeLabel("sent"))
        assertEquals("📩 أرسل لك طلباً", ProfileParityHelper.friendBadgeLabel("incoming"))
        assertEquals("", ProfileParityHelper.friendBadgeLabel("none"))
        assertEquals("؟", ProfileParityHelper.avatarInitial("   "))
        assertEquals("ا", ProfileParityHelper.avatarInitial("العيسائي"))

        val now = 1_000_000_000L
        assertEquals("الآن", ProfileParityHelper.formatTimeAgoArabic(now - 5_000L, now))
        assertEquals("5 د", ProfileParityHelper.formatTimeAgoArabic(now - 5 * 60_000L, now))
        assertEquals("2 س", ProfileParityHelper.formatTimeAgoArabic(now - 2 * 3_600_000L, now))
        assertEquals("3 يوم", ProfileParityHelper.formatTimeAgoArabic(now - 3 * 86_400_000L, now))
    }
}
