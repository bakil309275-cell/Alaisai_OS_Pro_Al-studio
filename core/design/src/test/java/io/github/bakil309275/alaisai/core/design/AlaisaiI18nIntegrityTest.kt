package io.github.bakil309275.alaisai.core.design

import io.github.bakil309275.alaisai.core.design.util.AlaisaiI18n
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlaisaiI18nIntegrityTest {

    @Test
    fun englishDictionary_hasBroadCoverageAndNoBlankKeysOrValues() {
        val dict = AlaisaiI18n.englishDictionary()
        assertTrue("Expected at least 1,500 translation keys", dict.size >= 1500)
        for ((ar, en) in dict) {
            assertTrue("Blank Arabic key detected", ar.isNotBlank())
            assertTrue("Blank English value for key: $ar", en.isNotBlank())
        }
    }

    @Test
    fun translate_fallsBackToArabicForUnknownKeysAndTranslatesKnownKeys() {
        assertEquals("Alaisai Pro", AlaisaiI18n.t("العيسائي برو", "en"))
        assertEquals("العيسائي برو", AlaisaiI18n.t("العيسائي برو", "ar"))
        assertEquals("نص عربي غير مترجم", AlaisaiI18n.t("نص عربي غير مترجم", "en"))
    }
}
