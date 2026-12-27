package io.github.bakil309275.alaisai.core.media

/**
 * Video quality & data-saving modes synced with `src/vplayer.js` (`tier()`).
 */
enum class VideoQualityMode {
    AUTO,
    DATA_SAVER,
    HIGH,
}

enum class VideoPlaybackStatus {
    IDLE,
    BUFFERING,
    READY,
    CACHED_READY,
    ERROR,
}

data class VideoPlaybackState(
    val status: VideoPlaybackStatus = VideoPlaybackStatus.IDLE,
    val isCachedOffline: Boolean = false,
    val errorMessage: String? = null,
    val bufferedPercent: Int = 0,
    val isMuted: Boolean = false,
    val playbackSpeed: Float = 1.0f,
)

data class MediaCacheEntry(
    val id: String,
    val sizeBytes: Long,
    val lastAccessMs: Long,
    val pinned: Boolean = false,
    val fileName: String = "",
)

data class PrefetchCandidate(
    val id: String,
    val sizeBytes: Long,
    val isR2Stream: Boolean = false,
)

data class PrefetchTierLimits(
    val autoPlayMaxBytes: Long,
    val prefetchEnabled: Boolean,
    val batchSize: Int,
    val concurrency: Int,
    val totalCapBytes: Long,
    val eachMaxBytes: Long,
)

/**
 * Pure-JVM media cache, LRU eviction, pinning, prefetch ordering, and error mapping policy
 * matching `src/vplayer.js` (`FLOOR=50`, `BYTE_CAP=700MB`, `PIN_CAP=300MB`).
 */
object MediaCachePolicy {
    const val MB = 1024L * 1024L
    const val FLOOR_COUNT = 50
    const val MAX_COUNT_DEFAULT = 60
    const val MAX_BYTE_CAP = 700L * MB
    const val PIN_CAP_BYTES = 300L * MB

    val PLAYBACK_SPEEDS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

    fun tierLimits(
        mode: VideoQualityMode,
        requestedBatch: Int = 20,
        isSlowNetwork: Boolean = false,
    ): PrefetchTierLimits {
        val batch = requestedBatch.coerceIn(1, 30)
        return when (mode) {
            VideoQualityMode.DATA_SAVER -> PrefetchTierLimits(
                autoPlayMaxBytes = 0L,
                prefetchEnabled = false,
                batchSize = 0,
                concurrency = 1,
                totalCapBytes = 0L,
                eachMaxBytes = 0L,
            )
            VideoQualityMode.HIGH -> PrefetchTierLimits(
                autoPlayMaxBytes = 25L * MB,
                prefetchEnabled = true,
                batchSize = batch,
                concurrency = 3,
                totalCapBytes = 150L * MB,
                eachMaxBytes = 60L * MB,
            )
            VideoQualityMode.AUTO -> PrefetchTierLimits(
                autoPlayMaxBytes = if (isSlowNetwork) MB else 3L * MB,
                prefetchEnabled = true,
                batchSize = if (isSlowNetwork) minOf(8, batch) else batch,
                concurrency = if (isSlowNetwork) 1 else 2,
                totalCapBytes = if (isSlowNetwork) 20L * MB else 60L * MB,
                eachMaxBytes = if (isSlowNetwork) 3L * MB else 25L * MB,
            )
        }
    }

    /**
     * Selects unpinned oldest-first IDs to evict when cache exceeds [maxCount] or [byteCapBytes],
     * never dropping below [FLOOR_COUNT] unpinned items and never evicting pinned items.
     */
    fun selectEvictions(
        entries: List<MediaCacheEntry>,
        maxCount: Int = MAX_COUNT_DEFAULT,
        byteCapBytes: Long = MAX_BYTE_CAP,
        floorCount: Int = FLOOR_COUNT,
    ): List<String> {
        val targetMaxCount = maxOf(floorCount, maxCount)
        val unpinned = entries
            .filterNot { it.pinned }
            .sortedBy { it.lastAccessMs }
            .toMutableList()
        var count = unpinned.size
        var totalBytes = unpinned.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        val evicted = mutableListOf<String>()

        while (unpinned.isNotEmpty() && (count > targetMaxCount || (totalBytes > byteCapBytes && count > floorCount))) {
            val victim = unpinned.removeAt(0)
            evicted.add(victim.id)
            count--
            totalBytes -= victim.sizeBytes.coerceAtLeast(0L)
        }
        return evicted
    }

    /**
     * Returns `true` if pinning [candidateId] keeps total pinned bytes within [PIN_CAP_BYTES].
     */
    fun canPin(
        entries: List<MediaCacheEntry>,
        candidateId: String,
        candidateSizeBytes: Long,
        pinCapBytes: Long = PIN_CAP_BYTES,
    ): Boolean {
        val otherPinnedBytes = entries
            .filter { it.pinned && it.id != candidateId }
            .sumOf { it.sizeBytes.coerceAtLeast(0L) }
        return otherPinnedBytes + candidateSizeBytes.coerceAtLeast(0L) <= pinCapBytes
    }

    /**
     * Builds the lightest-first bounded prefetch plan matching `Vid.plan()` in `src/vplayer.js`.
     */
    fun computePrefetchPlan(
        candidates: List<PrefetchCandidate>,
        cachedIds: Set<String>,
        busyIds: Set<String> = emptySet(),
        mode: VideoQualityMode = VideoQualityMode.AUTO,
        requestedBatch: Int = 20,
        isSlowNetwork: Boolean = false,
        isOffline: Boolean = false,
    ): List<PrefetchCandidate> {
        if (isOffline) return emptyList()
        val limits = tierLimits(mode, requestedBatch, isSlowNetwork)
        if (!limits.prefetchEnabled || limits.batchSize <= 0) return emptyList()

        val window = candidates
            .take(limits.batchSize)
            .filter {
                it.sizeBytes > 0L &&
                    it.sizeBytes <= limits.eachMaxBytes &&
                    it.id !in cachedIds &&
                    it.id !in busyIds
            }
            .sortedBy { it.sizeBytes }

        var accumulated = 0L
        val selected = mutableListOf<PrefetchCandidate>()
        for (item in window) {
            if (accumulated + item.sizeBytes <= limits.totalCapBytes) {
                selected.add(item)
                accumulated += item.sizeBytes
            }
        }
        return selected
    }

    fun nextPlaybackSpeed(current: Float): Float {
        val idx = PLAYBACK_SPEEDS.indexOfFirst { kotlin.math.abs(it - current) < 0.01f }
        return if (idx < 0) 1.0f else PLAYBACK_SPEEDS[(idx + 1) % PLAYBACK_SPEEDS.size]
    }

    fun mapPlaybackErrorMessage(errorCode: Int): String = when (errorCode) {
        2001, 2002, 2004 -> "تعذّر الاتصال بخادم الفيديو — تحقق من الشبكة"
        2005 -> "الفيديو غير متاح حالياً"
        4001, 4003 -> "تنسيق الفيديو غير مدعوم على هذا الجهاز"
        else -> "تعذّر تشغيل الفيديو — اضغط لإعادة المحاولة"
    }
}
