package io.github.bakil309275.alaisai.core.network.model

import kotlin.math.roundToLong

/**
 * Pure JVM validation and display helpers for Rewarded Video Ads.
 *
 * Parity with `reference/Alaisai_OS_Pro_v2.33.2/src/commerce.js` (lines 120, 300–301, 668–703, 1308–1408)
 * and `tools/worker/eco.js` (lines 60, 62, 73).
 */
object RewardedAdHelper {
    val MEDIA_MODES: List<String> = listOf("upload", "url", "banner")
    val REWARD_TYPES: List<String> = listOf("gift", "balance")

    const val MIN_DURATION_SEC = 3
    const val MAX_DURATION_SEC = 120
    const val DEFAULT_DURATION_SEC = 5
    const val MIN_AMOUNT = 0.05
    const val MAX_AMOUNT = 100_000.0
    const val MAX_TITLE_LEN = 100
    const val MAX_SPONSOR_LEN = 80
    const val MAX_VIDEO_NAME_LEN = 120
    const val MAX_ADS_COUNT = 60

    private val AD_ID_RE = Regex("""^[\w-]{1,40}$""")
    private val HTTPS_VIDEO_RE = Regex("""^https://[^\s"'<>]{4,500}$""", RegexOption.IGNORE_CASE)

    fun isValidAdId(id: String): Boolean = AD_ID_RE.matches(id.trim())

    fun isValidVideoUrl(url: String): Boolean {
        val clean = url.trim()
        return clean.isNotEmpty() && HTTPS_VIDEO_RE.matches(clean)
    }

    fun normalizeMediaMode(mode: String): String {
        val clean = mode.trim().lowercase()
        return if (clean in MEDIA_MODES) clean else "banner"
    }

    fun normalizeRewardType(type: String): String {
        val clean = type.trim().lowercase()
        return if (clean in REWARD_TYPES) clean else "gift"
    }

    fun normalizeDurationSeconds(raw: Int): Int =
        raw.coerceIn(MIN_DURATION_SEC, MAX_DURATION_SEC)

    fun normalizeAmount(raw: Double): Double {
        if (raw.isNaN() || raw.isInfinite()) return 0.0
        val clamped = raw.coerceIn(0.0, MAX_AMOUNT)
        return (clamped * 100.0).roundToLong() / 100.0
    }

    fun generateAdId(nowMs: Long = System.currentTimeMillis()): String =
        "rad-${(nowMs % 10_000_000_000L).toString(36)}"

    /**
     * Exact parity with `ecoSanitize` in `tools/worker/eco.js` lines 60–75.
     */
    fun sanitizeRewardedAd(ad: EcoRewardedAdDto): EcoRewardedAdDto? {
        val id = ad.id.trim()
        if (!isValidAdId(id)) return null
        val title = ad.title.trim().take(MAX_TITLE_LEN)
        if (title.isEmpty()) return null
        val mode = normalizeMediaMode(ad.mediaMode)
        val cleanUrl = if (mode == "url" || mode == "upload") {
            ad.videoUrl.trim().takeIf { isValidVideoUrl(it) }.orEmpty()
        } else {
            ""
        }
        val cleanName = if (mode == "upload") ad.videoName.trim().take(MAX_VIDEO_NAME_LEN) else ""
        val rType = normalizeRewardType(ad.rewardType)
        val amount = if (rType == "balance") normalizeAmount(ad.amount).coerceAtLeast(MIN_AMOUNT) else 0.0
        val giftId = if (rType == "gift") ad.giftId.trim().take(40) else ""
        val label = ad.rewardLabel.trim().take(80).ifBlank {
            if (rType == "balance") "${"%.2f".format(java.util.Locale.US, amount)}$" else "هدية مجانية"
        }
        return EcoRewardedAdDto(
            id = id,
            title = title,
            sponsor = ad.sponsor.trim().take(MAX_SPONSOR_LEN),
            mediaMode = mode,
            videoUrl = cleanUrl,
            videoName = cleanName,
            duration = normalizeDurationSeconds(ad.duration),
            rewardType = rType,
            giftId = giftId,
            amount = amount,
            rewardLabel = label,
        )
    }

    fun sanitizeRewardedAdsList(list: List<EcoRewardedAdDto>): List<EcoRewardedAdDto> =
        list.mapNotNull(::sanitizeRewardedAd).take(MAX_ADS_COUNT)

    fun mediaSummaryLabel(ad: EcoRewardedAdDto): String = when (normalizeMediaMode(ad.mediaMode)) {
        "upload" -> "🎥 " + ad.videoName.trim().ifBlank { "فيديو" }
        "url" -> if (isValidVideoUrl(ad.videoUrl)) "🔗 رابط فيديو" else "🖼️ بطاقة إعلان"
        else -> "🖼️ بطاقة إعلان"
    }

    fun rewardSummaryLabel(ad: EcoRewardedAdDto): String {
        if (ad.rewardLabel.isNotBlank()) return ad.rewardLabel.trim()
        return if (normalizeRewardType(ad.rewardType) == "balance") {
            "${"%.2f".format(java.util.Locale.US, normalizeAmount(ad.amount))}$"
        } else {
            "هدية مجانية"
        }
    }

    /** True when the ad requires a real video stream (`url` or `upload` mode). */
    fun requiresVideoPlayback(ad: EcoRewardedAdDto): Boolean =
        normalizeMediaMode(ad.mediaMode) != "banner"

    /** Returns the validated HTTPS video stream URL for video ads, or `null` when missing/invalid/banner. */
    fun resolvePlayableVideoUrl(ad: EcoRewardedAdDto): String? {
        if (!requiresVideoPlayback(ad)) return null
        val clean = ad.videoUrl.trim()
        return if (isValidVideoUrl(clean)) clean else null
    }

    /**
     * Strict anti-fraud gate: a video ad timer may ONLY advance while a valid video stream
     * is actually playing with zero playback errors (never while missing, buffering, or paused).
     */
    fun canAdvanceRewardTimer(
        requiresVideo: Boolean,
        hasPlayableUrl: Boolean,
        isPlaying: Boolean,
        hasError: Boolean,
    ): Boolean {
        if (hasError) return false
        if (requiresVideo) return hasPlayableUrl && isPlaying
        return true
    }

    /** Returns `true` when the reward config matches `eco.js` rules (gift needs non-blank giftId, balance needs >= MIN_AMOUNT). */
    fun hasValidRewardConfig(ad: EcoRewardedAdDto): Boolean = when (normalizeRewardType(ad.rewardType)) {
        "gift" -> ad.giftId.trim().isNotEmpty()
        "balance" -> normalizeAmount(ad.amount) >= MIN_AMOUNT
        else -> false
    }

    /**
     * Returns an honest Arabic status label for the rewarded ad player modal.
     */
    fun formatTimerStatus(
        completed: Boolean,
        remainingSec: Int,
        requiresVideo: Boolean,
        hasPlayableUrl: Boolean,
        isBuffering: Boolean,
        isPlaying: Boolean,
        hasError: Boolean,
    ): String = when {
        completed -> "🎉 اكتملت المشاهدة"
        requiresVideo && !hasPlayableUrl -> "لا يوجد رابط فيديو صالح لهذا الإعلان — لن تُحتسب المكافأة حتى يُضاف فيديو."
        hasError -> "تعذّر تشغيل فيديو الإعلان — لن تُحتسب المكافأة حتى يُشاهد الفيديو."
        requiresVideo && isBuffering -> "جارٍ تحميل الفيديو... (الوقت متوقف مؤقتاً)"
        requiresVideo && !isPlaying -> "الفيديو متوقف مؤقتاً — اضغط تشغيل للمتابعة"
        else -> "الوقت المتبقي: ${AlaisaiErrorFormatter.isolateLtr("${remainingSec.coerceAtLeast(0)}s")}"
    }
}
