package com.busmovie.app.core.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.upstream.DefaultAllocator

data class BufferProfile(
    val minBufferMs: Int,
    val maxBufferMs: Int,
    val bufferForPlaybackMs: Int,
    val bufferForPlaybackAfterRebufferMs: Int,
    val targetBufferBytes: Int
)

object BufferConfigProvider {
    fun profileFor(isLowRamMode: Boolean, isTvMode: Boolean): BufferProfile {
        return if (isLowRamMode) {
            // Tuned for 1GB-2GB RAM AOSP TV Boxes & projectors: keep RAM ceiling at 24MB while
            // cushioning pre-playback and rebuffer windows against unstable Wi-Fi jitter.
            BufferProfile(
                minBufferMs = 15_000,
                maxBufferMs = 30_000,
                bufferForPlaybackMs = 2_500,
                bufferForPlaybackAfterRebufferMs = 5_000,
                targetBufferBytes = 24 * 1024 * 1024
            )
        } else if (isTvMode) {
            // Balanced 4K/HD TV Box profile: resists transient Wi-Fi dips without OOM.
            BufferProfile(
                minBufferMs = 18_000,
                maxBufferMs = 45_000,
                bufferForPlaybackMs = 2_000,
                bufferForPlaybackAfterRebufferMs = 4_500,
                targetBufferBytes = 48 * 1024 * 1024
            )
        } else {
            // Mobile / tablet profile
            BufferProfile(
                minBufferMs = 15_000,
                maxBufferMs = 35_000,
                bufferForPlaybackMs = 1_500,
                bufferForPlaybackAfterRebufferMs = 3_500,
                targetBufferBytes = C.LENGTH_UNSET
            )
        }
    }

    @OptIn(UnstableApi::class)
    fun buildLoadControl(profile: BufferProfile): LoadControl {
        return DefaultLoadControl.Builder()
            .setAllocator(DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE))
            .setBufferDurationsMs(
                profile.minBufferMs,
                profile.maxBufferMs,
                profile.bufferForPlaybackMs,
                profile.bufferForPlaybackAfterRebufferMs
            )
            .setTargetBufferBytes(profile.targetBufferBytes)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
    }
}

/**
 * Limits prefetching of the next episode so it never competes for bandwidth with the active stream.
 */
object NextEpisodePreloadGuard {
    fun shouldPreloadNextEpisode(
        isAutoPlayNextEnabled: Boolean,
        remainingMs: Long,
        bufferedMs: Long,
        isLowRamMode: Boolean,
        isCurrentlyRebuffering: Boolean
    ): Boolean {
        if (!isAutoPlayNextEnabled) return false
        if (isLowRamMode || isCurrentlyRebuffering) return false
        // Only prefetch metadata/manifest in the final 45s when active buffer is healthy (>= 10s).
        return remainingMs in 1L..45_000L && bufferedMs >= 10_000L
    }
}
