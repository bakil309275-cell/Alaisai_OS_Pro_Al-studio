package io.github.bakil309275.alaisai.core.network

import io.github.bakil309275.alaisai.core.network.model.EcoConfigDto
import io.github.bakil309275.alaisai.core.network.model.EcoGeoTargetDto
import io.github.bakil309275.alaisai.core.network.model.EcoRewardedAdDto
import io.github.bakil309275.alaisai.core.network.model.RewardedAdHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RewardedAdHelperTest {

    @Test
    fun id_and_videoUrl_validation_matchEcoJs() {
        assertTrue(RewardedAdHelper.isValidAdId("rad-101_a"))
        assertFalse(RewardedAdHelper.isValidAdId(""))
        assertFalse(RewardedAdHelper.isValidAdId("bad id!"))
        assertFalse(RewardedAdHelper.isValidAdId("x".repeat(41)))

        assertTrue(RewardedAdHelper.isValidVideoUrl("https://cdn.example.com/ad.mp4"))
        assertFalse(RewardedAdHelper.isValidVideoUrl("http://insecure.example.com/ad.mp4"))
        assertFalse(RewardedAdHelper.isValidVideoUrl("javascript:alert(1)"))
        assertFalse(RewardedAdHelper.isValidVideoUrl(""))
    }

    @Test
    fun sanitizeRewardedAd_clampsDurationAndDropsInvalidUrls() {
        val raw = EcoRewardedAdDto(
            id = "rad-1",
            title = "  عرض الصيف  ",
            sponsor = "  متجر النور ",
            mediaMode = "url",
            videoUrl = "http://not-https.example.com/v.mp4",
            videoName = "should-clear.mp4",
            duration = 999,
            rewardType = "balance",
            amount = 1.236,
        )
        val clean = RewardedAdHelper.sanitizeRewardedAd(raw)
        assertNotNull(clean)
        assertEquals("عرض الصيف", clean?.title)
        assertEquals("متجر النور", clean?.sponsor)
        assertEquals("", clean?.videoUrl)
        assertEquals("", clean?.videoName)
        assertEquals(120, clean?.duration)
        assertEquals(1.24, clean?.amount ?: 0.0, 0.001)
        assertEquals("1.24$", clean?.rewardLabel)

        assertNull(RewardedAdHelper.sanitizeRewardedAd(raw.copy(id = "bad id")))
        assertNull(RewardedAdHelper.sanitizeRewardedAd(raw.copy(title = "   ")))
    }

    @Test
    fun sanitizeRewardedAd_uploadMode_preservesVideoNameAndSummary() {
        val ad = EcoRewardedAdDto(
            id = "rad-up",
            title = "فيديو ترويجي",
            mediaMode = "upload",
            videoName = "promo.mp4",
            videoUrl = "https://cdn.example.com/promo.mp4",
            duration = 1,
            rewardType = "gift",
            giftId = "g-1",
        )
        val clean = requireNotNull(RewardedAdHelper.sanitizeRewardedAd(ad))
        assertEquals(3, clean.duration)
        assertEquals("promo.mp4", clean.videoName)
        assertEquals("🎥 promo.mp4", RewardedAdHelper.mediaSummaryLabel(clean))
        assertEquals("هدية مجانية", RewardedAdHelper.rewardSummaryLabel(clean))

        val urlAd = ad.copy(mediaMode = "url", videoUrl = "https://cdn.example.com/a.mp4")
        assertEquals("🔗 رابط فيديو", RewardedAdHelper.mediaSummaryLabel(urlAd))

        val bannerAd = ad.copy(mediaMode = "banner")
        assertEquals("🖼️ بطاقة إعلان", RewardedAdHelper.mediaSummaryLabel(bannerAd))
    }

    @Test
    fun sanitizeRewardedAdsList_filtersInvalidAndCapsAt60() {
        val list = (1..65).map { idx ->
            EcoRewardedAdDto(id = "rad-$idx", title = "إعلان $idx")
        } + EcoRewardedAdDto(id = "invalid!", title = "drop")
        val sanitized = RewardedAdHelper.sanitizeRewardedAdsList(list)
        assertEquals(60, sanitized.size)
    }

    @Test
    fun videoPlaybackGating_blocksTimerUnlessVideoActuallyPlays() {
        val banner = EcoRewardedAdDto(id = "rad-b", title = "بانر", mediaMode = "banner", duration = 5)
        val brokenUrl = EcoRewardedAdDto(id = "rad-x", title = "رابط مفقود", mediaMode = "upload", videoUrl = "", videoName = "a.mp4")
        val validUrl = EcoRewardedAdDto(id = "rad-v", title = "فيديو", mediaMode = "url", videoUrl = "https://cdn.example.com/ad.mp4")

        assertFalse(RewardedAdHelper.requiresVideoPlayback(banner))
        assertNull(RewardedAdHelper.resolvePlayableVideoUrl(banner))
        assertTrue(RewardedAdHelper.canAdvanceRewardTimer(requiresVideo = false, hasPlayableUrl = false, isPlaying = false, hasError = false))

        assertTrue(RewardedAdHelper.requiresVideoPlayback(brokenUrl))
        assertNull(RewardedAdHelper.resolvePlayableVideoUrl(brokenUrl))
        assertFalse(RewardedAdHelper.canAdvanceRewardTimer(requiresVideo = true, hasPlayableUrl = false, isPlaying = true, hasError = false))

        assertEquals("https://cdn.example.com/ad.mp4", RewardedAdHelper.resolvePlayableVideoUrl(validUrl))
        assertFalse(RewardedAdHelper.canAdvanceRewardTimer(requiresVideo = true, hasPlayableUrl = true, isPlaying = false, hasError = false))
        assertFalse(RewardedAdHelper.canAdvanceRewardTimer(requiresVideo = true, hasPlayableUrl = true, isPlaying = true, hasError = true))
        assertTrue(RewardedAdHelper.canAdvanceRewardTimer(requiresVideo = true, hasPlayableUrl = true, isPlaying = true, hasError = false))

        assertTrue(
            RewardedAdHelper.formatTimerStatus(false, 5, true, false, false, false, false)
                .contains("لن تُحتسب المكافأة"),
        )
        assertTrue(
            RewardedAdHelper.formatTimerStatus(false, 5, true, true, false, false, true)
                .contains("تعذّر تشغيل"),
        )
        assertTrue(
            RewardedAdHelper.formatTimerStatus(false, 5, true, true, true, false, false)
                .contains("جارٍ تحميل الفيديو"),
        )
        assertTrue(
            RewardedAdHelper.formatTimerStatus(true, 0, true, true, false, false, false)
                .contains("اكتملت المشاهدة"),
        )
    }

    @Test
    fun hasValidRewardConfig_enforcesGiftIdAndMinimumBalance() {
        assertFalse(
            RewardedAdHelper.hasValidRewardConfig(
                EcoRewardedAdDto(id = "rad-g0", title = "هدية بلا معرّف", rewardType = "gift", giftId = "   "),
            ),
        )
        assertTrue(
            RewardedAdHelper.hasValidRewardConfig(
                EcoRewardedAdDto(id = "rad-g1", title = "هدية متجر", rewardType = "gift", giftId = "gift_rose"),
            ),
        )
        assertFalse(
            RewardedAdHelper.hasValidRewardConfig(
                EcoRewardedAdDto(id = "rad-b0", title = "رصيد أقل من الحد", rewardType = "balance", amount = 0.04),
            ),
        )
        assertTrue(
            RewardedAdHelper.hasValidRewardConfig(
                EcoRewardedAdDto(id = "rad-b1", title = "رصيد صالح", rewardType = "balance", amount = 0.05),
            ),
        )
    }

    @Test
    fun geoTargetMeta_roundTripsAndFindsEnforcedAdForGate() {
        val encoded = RewardedAdHelper.encodeAdTargetMeta("ملاحظة مخصصة", "rad-g1", "gift")
        val parsed = RewardedAdHelper.parseAdTargetMeta(encoded)
        assertEquals("ملاحظة مخصصة", parsed.plainNote)
        assertEquals("rad-g1", parsed.adId)
        assertEquals("gift", parsed.gateType)
        assertEquals("ملاحظة مخصصة", RewardedAdHelper.stripAdMetaFromNote(encoded))

        val unplayable = EcoRewardedAdDto(
            id = "rad-bad",
            title = "بلا رابط",
            mediaMode = "upload",
            videoUrl = "",
        )
        val playable = EcoRewardedAdDto(
            id = "rad-g1",
            title = "إعلان الهدايا",
            mediaMode = "url",
            videoUrl = "https://cdn.example.com/gift.mp4",
            rewardType = "gift",
            giftId = "g-1",
        )
        val config = EcoConfigDto(
            rewardedAds = listOf(unplayable, playable),
            geo = listOf(
                EcoGeoTargetDto(
                    id = "geo-1",
                    name = "إرسال الهدايا",
                    type = "مكافأة",
                    note = RewardedAdHelper.encodeAdTargetMeta("", "rad-bad", "gift"),
                ),
                EcoGeoTargetDto(
                    id = "geo-2",
                    name = "كل المستخدمين",
                    type = "منصة عامة",
                    note = encoded,
                ),
            ),
        )
        assertEquals("rad-g1", RewardedAdHelper.findEnforcedAdForGate(config, "gift")?.id)
        assertNull(RewardedAdHelper.findEnforcedAdForGate(config, "publish"))
        assertNull(RewardedAdHelper.findEnforcedAdForGate(config, "optional"))
        assertEquals("geo-2", RewardedAdHelper.findAdBinding(config.geo, "rad-g1")?.first?.id)
    }
}
