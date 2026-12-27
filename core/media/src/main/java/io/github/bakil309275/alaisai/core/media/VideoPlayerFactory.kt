package io.github.bakil309275.alaisai.core.media

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Factory for low-latency ExoPlayer instances tuned for the Alaisai OS Pro feed and backed by [MediaCacheProvider].
 */
@OptIn(UnstableApi::class)
@Singleton
class VideoPlayerFactory @Inject constructor(
    @ApplicationContext private val context: Context,
    private val cacheProvider: MediaCacheProvider,
) {
    fun createFeedPlayer(): ExoPlayer {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 2_000,
                /* maxBufferMs = */ 15_000,
                /* bufferForPlaybackMs = */ 500,
                /* bufferForPlaybackAfterRebufferMs = */ 1_000,
            )
            .build()

        val mediaSourceFactory = DefaultMediaSourceFactory(cacheProvider.cachedDataSourceFactory)

        return ExoPlayer.Builder(context)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_ONE
                playWhenReady = false
            }
    }

    fun isVideoCached(uri: Uri, minBytes: Long = 64L * 1024L): Boolean =
        cacheProvider.isCached(uri, minBytes)

    fun cacheSpaceBytes(): Long = cacheProvider.cacheSpaceBytes()
}
