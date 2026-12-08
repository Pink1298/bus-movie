package com.busmovie.app

import com.busmovie.app.core.data.local.QualityCapMode
import com.busmovie.app.core.player.DeviceDisplayCapabilities
import com.busmovie.app.core.player.NextEpisodePreloadGuard
import com.busmovie.app.core.player.TrackSelectionPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackSelectionAnd4kPolicyTest {

    @Test
    fun `never shows 4K when device does not support hardware 4K decode`() {
        val formats = listOf(
            Triple(2160, 15_000_000, true),
            Triple(1080, 5_000_000, true),
            Triple(720, 2_500_000, true)
        )
        val options = TrackSelectionPolicy.buildQualityOptionsFromFormats(
            formats = formats,
            supportsHardware4k = false
        )
        assertTrue(options.first().isAuto)
        assertFalse(options.any { it.height >= 2160 })
        assertTrue(options.any { it.height == 1080 })
    }

    @Test
    fun `never shows 4K when stream only has 1080p even if device supports 4K`() {
        val formats = listOf(
            Triple(1080, 5_000_000, true),
            Triple(720, 2_500_000, true)
        )
        val options = TrackSelectionPolicy.buildQualityOptionsFromFormats(
            formats = formats,
            supportsHardware4k = true
        )
        assertFalse(options.any { it.height >= 2160 })
    }

    @Test
    fun `shows 4K only when actual 2160p track is present and hardware 4K is supported`() {
        val formats = listOf(
            Triple(2160, 18_000_000, true),
            Triple(1080, 6_000_000, true)
        )
        val options = TrackSelectionPolicy.buildQualityOptionsFromFormats(
            formats = formats,
            supportsHardware4k = true
        )
        assertTrue(options.any { it.height == 2160 })
    }

    @Test
    fun `next episode preload stops when low RAM or rebuffering or buffer unhealthy`() {
        assertFalse(
            NextEpisodePreloadGuard.shouldPreloadNextEpisode(
                isAutoPlayNextEnabled = true,
                remainingMs = 20_000L,
                bufferedMs = 15_000L,
                isLowRamMode = true,
                isCurrentlyRebuffering = false
            )
        )
        assertFalse(
            NextEpisodePreloadGuard.shouldPreloadNextEpisode(
                isAutoPlayNextEnabled = true,
                remainingMs = 20_000L,
                bufferedMs = 4_000L,
                isLowRamMode = false,
                isCurrentlyRebuffering = false
            )
        )
        assertTrue(
            NextEpisodePreloadGuard.shouldPreloadNextEpisode(
                isAutoPlayNextEnabled = true,
                remainingMs = 20_000L,
                bufferedMs = 15_000L,
                isLowRamMode = false,
                isCurrentlyRebuffering = false
            )
        )
    }

    @Test
    fun `effectiveMaxVideoSize enforces device capability, user cap, and metered cellular limit`() {
        val caps4k = DeviceDisplayCapabilities(
            maxHardwareDecodeHeight = 2160,
            supported4kCodecs = listOf("HEVC/H.265"),
            displayWidth = 3840,
            displayHeight = 2160,
            isDisplay4k = true,
            isLowRamDevice = false,
            totalRamMb = 4096
        )
        val caps1080 = caps4k.copy(maxHardwareDecodeHeight = 1080, supported4kCodecs = emptyList())

        assertEquals(
            Int.MAX_VALUE to Int.MAX_VALUE,
            TrackSelectionPolicy.effectiveMaxVideoSize(caps4k, QualityCapMode.AUTO_BEST, isMeteredCellular = false, limitCellularTo720p = true)
        )
        assertEquals(
            1280 to 720,
            TrackSelectionPolicy.effectiveMaxVideoSize(caps4k, QualityCapMode.AUTO_BEST, isMeteredCellular = true, limitCellularTo720p = true)
        )
        assertEquals(
            Int.MAX_VALUE to Int.MAX_VALUE,
            TrackSelectionPolicy.effectiveMaxVideoSize(caps4k, QualityCapMode.AUTO_BEST, isMeteredCellular = true, limitCellularTo720p = false)
        )
        assertEquals(
            1920 to 1080,
            TrackSelectionPolicy.effectiveMaxVideoSize(caps1080, QualityCapMode.AUTO_BEST, isMeteredCellular = false, limitCellularTo720p = true)
        )
        assertEquals(
            1280 to 720,
            TrackSelectionPolicy.effectiveMaxVideoSize(caps4k, QualityCapMode.DATA_SAVER_720P, isMeteredCellular = false, limitCellularTo720p = false)
        )
        assertEquals(
            1920 to 1080,
            TrackSelectionPolicy.effectiveMaxVideoSize(caps4k, QualityCapMode.CAP_1080P, isMeteredCellular = false, limitCellularTo720p = false)
        )
    }
}
