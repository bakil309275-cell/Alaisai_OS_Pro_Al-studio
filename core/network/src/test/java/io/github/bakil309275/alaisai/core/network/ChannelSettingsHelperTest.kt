package io.github.bakil309275.alaisai.core.network

import io.github.bakil309275.alaisai.core.network.model.ChannelAddonPolicyDto
import io.github.bakil309275.alaisai.core.network.model.ChannelContactDto
import io.github.bakil309275.alaisai.core.network.model.ChannelDraftDto
import io.github.bakil309275.alaisai.core.network.model.ChannelExternalLinkDto
import io.github.bakil309275.alaisai.core.network.model.ChannelItemDto
import io.github.bakil309275.alaisai.core.network.model.ChannelPayMethodDto
import io.github.bakil309275.alaisai.core.network.model.ChannelPlanDto
import io.github.bakil309275.alaisai.core.network.model.ChannelRetainDto
import io.github.bakil309275.alaisai.core.network.model.ChannelSettingsHelper
import io.github.bakil309275.alaisai.core.network.model.WalletVaultCardDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChannelSettingsHelperTest {

    @Test
    fun retainValidation_enforcesDeleteGreaterThanArchive() {
        assertNull(ChannelSettingsHelper.validateRetain(60, 240))
        assertNotNull(ChannelSettingsHelper.validateRetain(0, 240))
        assertNotNull(ChannelSettingsHelper.validateRetain(90, 90))
        assertNotNull(ChannelSettingsHelper.validateRetain(120, 60))
    }

    @Test
    fun planValidation_andFormatting_workForLifetimeAndTimedPlans() {
        assertNull(ChannelSettingsHelper.validatePlan("شهر", 30))
        assertNull(ChannelSettingsHelper.validatePlan("مدى الحياة", 0))
        assertNotNull(ChannelSettingsHelper.validatePlan("   ", 30))
        assertNotNull(ChannelSettingsHelper.validatePlan("سنة", -1))
        assertEquals(
            "شهر (30 يوم) — 5 دولار",
            ChannelSettingsHelper.formatPlanSummary(ChannelPlanDto(id = "m1", label = "شهر", days = 30, price = "5 دولار")),
        )
        assertEquals(
            "مدى الحياة (دائم)",
            ChannelSettingsHelper.formatPlanSummary(ChannelPlanDto(id = "life", label = "مدى الحياة", days = 0, price = "")),
        )
    }

    @Test
    fun policyStateNormalization_andRoundTripJson_preserveAllFields() {
        assertEquals("on", ChannelSettingsHelper.normalizePolicyState("ON"))
        assertEquals("warn", ChannelSettingsHelper.normalizePolicyState("warn"))
        assertEquals("off", ChannelSettingsHelper.normalizePolicyState("OFF"))
        assertEquals("on", ChannelSettingsHelper.normalizePolicyState("unknown"))
        assertEquals("متاحة", ChannelSettingsHelper.policyStateLabel("on"))
        assertEquals("تنبيه", ChannelSettingsHelper.policyStateLabel("warn"))
        assertEquals("موقوفة", ChannelSettingsHelper.policyStateLabel("off"))

        val draft = ChannelDraftDto(
            addons = mapOf("*" to ChannelAddonPolicyDto(state = "warn", msg = "صيانة خفيفة", account = true, sub = false)),
            plans = listOf(ChannelPlanDto(id = "d30", label = "شهر", days = 30, price = "3000 ريال")),
            contact = ChannelContactDto(whatsapp = "967700000000", telegram = "alaisai", email = "hi@example.com"),
            retain = ChannelRetainDto(archiveDays = 60, deleteDays = 240),
        )
        val encoded = ChannelSettingsHelper.exportDraftJson(draft, pretty = true)
        val decoded = ChannelSettingsHelper.parseDraftJson(encoded)
        assertNotNull(decoded)
        assertEquals("warn", decoded?.addons?.get("*")?.state)
        assertEquals(true, decoded?.addons?.get("*")?.account)
        assertEquals("967700000000", decoded?.contact?.whatsapp)
        assertEquals(60, decoded?.retain?.archiveDays)
        assertEquals(240, decoded?.retain?.deleteDays)
    }

    @Test
    fun vaultPinNormalization_andEncoding_handleArabicDigitsAndCap() {
        assertEquals("123456789", ChannelSettingsHelper.normalizeCardPin("١٢٣-٤٥٦-٧٨٩"))
        assertEquals("987654321", ChannelSettingsHelper.normalizeCardPin("987 654 321"))
        assertNull(ChannelSettingsHelper.normalizeCardPin("12345"))

        val list = listOf(WalletVaultCardDto(pin = "123456789", label = "كرت 5$", amount = 5.0, ts = 100L, st = "ok"))
        val decoded = ChannelSettingsHelper.decodeVaultCards(ChannelSettingsHelper.encodeVaultCards(list))
        assertEquals(1, decoded.size)
        assertEquals("123456789", decoded[0].pin)
        assertEquals(5.0, decoded[0].amount, 0.001)
    }

    @Test
    fun storageSizeFormatting_matchesExpectedUnits() {
        assertTrue(ChannelSettingsHelper.formatStorageSize(512L).endsWith("ب"))
        assertEquals("4 ك.ب", ChannelSettingsHelper.formatStorageSize(4096L))
        assertEquals("2.5 م.ب", ChannelSettingsHelper.formatStorageSize((2.5 * 1024 * 1024).toLong()))
        assertEquals("1.00 غ.ب", ChannelSettingsHelper.formatStorageSize(1024L * 1024L * 1024L))
    }

    @Test
    fun payMethods_andExternalChannels_enforceLimitsAndHttpsOnly() {
        val payRaw = (1..12).joinToString("\n") { "بنك $it|حساب $it" } + "\nسطر خاطئ بلا فاصل"
        val parsedPay = ChannelSettingsHelper.parsePayMethodsText(payRaw)
        assertEquals(ChannelSettingsHelper.MAX_PAY_METHODS, parsedPay.size)
        assertEquals("بنك 1", parsedPay.first().name)
        assertEquals("بنك 1|حساب 1\nبنك 2|حساب 2", ChannelSettingsHelper.formatPayMethodsText(parsedPay.take(2)))

        val chRaw = """
            واتساب|https://whatsapp.com/channel/alaisai
            غير آمن|http://insecure.example.com
            تيليجرام|https://t.me/alaisai_pro
            رابط مكسور|https://bad link
            قناة 3|https://example.com/3
            قناة 4|https://example.com/4
            قناة 5|https://example.com/5
            قناة 6|https://example.com/6
            قناة 7|https://example.com/7
        """.trimIndent()
        val parsedCh = ChannelSettingsHelper.parseExternalChannelsText(chRaw)
        assertEquals(ChannelSettingsHelper.MAX_EXTERNAL_CHANNELS, parsedCh.size)
        assertTrue(parsedCh.all { it.url.startsWith("https://") })
        assertEquals(
            "واتساب|https://whatsapp.com/channel/alaisai",
            ChannelSettingsHelper.formatExternalChannelsText(listOf(ChannelExternalLinkDto("واتساب", "https://whatsapp.com/channel/alaisai"))),
        )
        assertEquals(
            "بنك الكريمي|123456",
            ChannelSettingsHelper.formatPayMethodsText(listOf(ChannelPayMethodDto("بنك الكريمي", "123456"))),
        )
    }

    @Test
    fun pruneDraft_matchesControlJsArchiveAndDeleteRules() {
        val now = 300L * ChannelSettingsHelper.DAY_MS
        val draft = ChannelDraftDto(
            retain = ChannelRetainDto(archiveDays = 60, deleteDays = 240),
            items = listOf(
                ChannelItemDto(id = "fresh", title = "حديث", body = "محتوى", created = now - 10L * ChannelSettingsHelper.DAY_MS),
                ChannelItemDto(id = "archMe", title = "قديم للأرشفة", body = "سيُفرغ", created = now - 90L * ChannelSettingsHelper.DAY_MS),
                ChannelItemDto(id = "alreadyArch", title = "مؤرشف مسبقاً", body = "", created = now - 100L * ChannelSettingsHelper.DAY_MS, arch = true),
                ChannelItemDto(id = "tooOld", title = "أقدم من 240", body = "حذف", created = now - 250L * ChannelSettingsHelper.DAY_MS),
                ChannelItemDto(id = "expired", title = "منتهي", body = "حذف", created = now - 2L * ChannelSettingsHelper.DAY_MS, expires = now - 1000L),
            ),
        )
        val res = ChannelSettingsHelper.pruneDraft(draft, now)
        assertEquals(2, res.deletedCount)
        assertEquals(1, res.archivedCount)
        assertEquals(listOf("fresh", "archMe", "alreadyArch"), res.draft.items.map { it.id })
        val archItem = res.draft.items.first { it.id == "archMe" }
        assertTrue(archItem.arch)
        assertEquals("", archItem.body)
        assertEquals("محتوى", res.draft.items.first { it.id == "fresh" }.body)
    }

    @Test
    fun parseDraftJson_acceptsLiveChannelJsonWithUnknownKeys() {
        val live = """
            {"format":"alaisai-channel","version":1,"seq":42,"updated":1700000000,"api":"https://example.workers.dev","pub":{"kty":"EC"},"revoked":["r1"],"retain":{"archiveDays":45,"deleteDays":180},"pay":[{"name":"الكريمي","details":"111"}],"channels":[{"name":"تيليجرام","url":"https://t.me/test"}],"items":[{"id":"i1","title":"إعلان","arch":true}]}
        """.trimIndent()
        val parsed = ChannelSettingsHelper.parseDraftJson(live)
        assertNotNull(parsed)
        assertEquals(42, parsed?.seq)
        assertEquals(45, parsed?.retain?.archiveDays)
        assertEquals(180, parsed?.retain?.deleteDays)
        assertEquals(listOf("r1"), parsed?.revoked)
        assertEquals("الكريمي", parsed?.pay?.firstOrNull()?.name)
        assertEquals("تيليجرام", parsed?.channels?.firstOrNull()?.name)
        assertTrue(parsed?.items?.firstOrNull()?.arch == true)
    }
}
