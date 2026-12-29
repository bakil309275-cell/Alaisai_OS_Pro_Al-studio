package io.github.bakil309275.alaisai.core.network

import io.github.bakil309275.alaisai.core.network.model.OwnerSearchHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnerSearchHelperTest {

    @Test
    fun normalizeArabic_stripsDiacriticsAndUnifiesLetters() {
        assertEquals("اداره القناه", OwnerSearchHelper.normalizeArabic("إِدَارَةُ الْقَنَاة"))
        assertEquals("الي ويام مومن", OwnerSearchHelper.normalizeArabic("إلى وئام مؤمن"))
        assertEquals("اعلانات الفيديو", OwnerSearchHelper.normalizeArabic("إعلاناتُ الفيديو"))
    }

    @Test
    fun filterQuickSections_matchesMultiTokenNormalizedQueries() {
        val subs = OwnerSearchHelper.filterQuickSections("اشتراك اثبات دفع")
        assertTrue(subs.any { it.id == OwnerSearchHelper.SEC_SUBS })

        val channel = OwnerSearchHelper.filterQuickSections("اسعار القناه")
        assertTrue(channel.any { it.id == OwnerSearchHelper.SEC_CHANNEL })

        val ads = OwnerSearchHelper.filterQuickSections("اعلانات فيديو")
        assertTrue(ads.any { it.id == OwnerSearchHelper.SEC_ADS })

        val alerts = OwnerSearchHelper.filterQuickSections("تجاوز حد")
        assertTrue(alerts.any { it.id == OwnerSearchHelper.SEC_ALERTS })

        val allWithoutGitFlash = OwnerSearchHelper.filterQuickSections("", includeGitFlash = false)
        assertFalse(allWithoutGitFlash.any { it.id == OwnerSearchHelper.SEC_GITFLASH })

        val none = OwnerSearchHelper.filterQuickSections("كلمه_غير_موجوده_اطلاقا")
        assertTrue(none.isEmpty())
    }
}
