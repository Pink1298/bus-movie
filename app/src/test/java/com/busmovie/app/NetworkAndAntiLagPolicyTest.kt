package com.busmovie.app

import com.busmovie.app.core.data.local.QualityCapMode
import com.busmovie.app.core.platform.NetworkHealthLevel
import com.busmovie.app.core.platform.NetworkHealthPolicy
import com.busmovie.app.core.platform.NetworkSpeedFormatter
import com.busmovie.app.core.player.DeviceDisplayCapabilities
import com.busmovie.app.core.player.TrackSelectionPolicy
import com.busmovie.app.ui.player.EmbedUrlPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkAndAntiLagPolicyTest {

    @Test
    fun `NetworkSpeedFormatter formats zero, KB, and MB rates clearly`() {
        assertEquals("0 KB/s", NetworkSpeedFormatter.formatBytesPerSec(-10L))
        assertEquals("0 KB/s", NetworkSpeedFormatter.formatBytesPerSec(0L))
        assertEquals("1 KB/s", NetworkSpeedFormatter.formatBytesPerSec(512L))
        assertEquals("640 KB/s", NetworkSpeedFormatter.formatBytesPerSec(640L * 1024L))
        assertEquals("2.5 MB/s", NetworkSpeedFormatter.formatBytesPerSec((2.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun `NetworkHealthPolicy distinguishes offline, slow, moderate, and good states`() {
        assertEquals(
            NetworkHealthLevel.OFFLINE,
            NetworkHealthPolicy.evaluate(
                isConnected = false,
                isBuffering = false,
                consecutiveBufferingSec = 0,
                bufferedAheadMs = 10_000L,
                liveDownloadBytesPerSec = 0L,
                reportedDownstreamKbps = 0
            )
        )
        assertEquals(
            NetworkHealthLevel.SLOW,
            NetworkHealthPolicy.evaluate(
                isConnected = true,
                isBuffering = true,
                consecutiveBufferingSec = 4,
                bufferedAheadMs = 500L,
                liveDownloadBytesPerSec = 400_000L,
                reportedDownstreamKbps = 10_000
            )
        )
        assertEquals(
            NetworkHealthLevel.SLOW,
            NetworkHealthPolicy.evaluate(
                isConnected = true,
                isBuffering = false,
                consecutiveBufferingSec = 0,
                bufferedAheadMs = 1_500L,
                liveDownloadBytesPerSec = 180_000L,
                reportedDownstreamKbps = 5_000
            )
        )
        assertEquals(
            NetworkHealthLevel.MODERATE,
            NetworkHealthPolicy.evaluate(
                isConnected = true,
                isBuffering = true,
                consecutiveBufferingSec = 1,
                bufferedAheadMs = 4_000L,
                liveDownloadBytesPerSec = 900_000L,
                reportedDownstreamKbps = 8_000
            )
        )
        assertEquals(
            NetworkHealthLevel.GOOD,
            NetworkHealthPolicy.evaluate(
                isConnected = true,
                isBuffering = false,
                consecutiveBufferingSec = 0,
                bufferedAheadMs = 12_000L,
                liveDownloadBytesPerSec = 1_500_000L,
                reportedDownstreamKbps = 25_000
            )
        )
    }

    @Test
    fun `low RAM 720p projector caps auto embed and ExoPlayer resolution to avoid wasted decode`() {
        val projector720pLowRam = DeviceDisplayCapabilities(
            maxHardwareDecodeHeight = 1080,
            supported4kCodecs = emptyList(),
            displayWidth = 1280,
            displayHeight = 720,
            isDisplay4k = false,
            isLowRamDevice = true,
            totalRamMb = 1024
        )
        assertEquals(
            1280 to 720,
            TrackSelectionPolicy.effectiveMaxVideoSize(
                capabilities = projector720pLowRam,
                capMode = QualityCapMode.AUTO_BEST,
                isMeteredCellular = false,
                limitCellularTo720p = true,
                capToNativeDisplayOnLowRam = true
            )
        )
        assertEquals(
            720,
            TrackSelectionPolicy.effectiveMaxHeightForEmbed(
                capabilities = projector720pLowRam,
                capMode = QualityCapMode.AUTO_BEST,
                isMeteredCellular = false,
                limitCellularTo720p = true
            )
        )
        assertEquals(
            480,
            TrackSelectionPolicy.effectiveMaxHeightForEmbed(
                capabilities = projector720pLowRam,
                capMode = QualityCapMode.DATA_SAVER_480P,
                isMeteredCellular = false,
                limitCellularTo720p = false
            )
        )
    }

    @Test
    fun `QualityCapMode DATA_SAVER_480P round trips via key`() {
        assertEquals(QualityCapMode.DATA_SAVER_480P, QualityCapMode.fromKey("480p"))
        assertEquals(480, QualityCapMode.DATA_SAVER_480P.maxHeight)
    }

    @Test
    fun `EmbedUrlPolicy blocks third-party ad and tracker hosts while keeping video CDN and vsmov`() {
        assertTrue(EmbedUrlPolicy.isBlockedTrackerOrAdHost("https://securepubads.g.doubleclick.net/gampad/ads"))
        assertTrue(EmbedUrlPolicy.isBlockedTrackerOrAdHost("https://www.googletagmanager.com/gtag/js"))
        assertTrue(EmbedUrlPolicy.isBlockedTrackerOrAdHost("https://s1.histats.com/js15.js"))
        assertFalse(EmbedUrlPolicy.isBlockedTrackerOrAdHost("https://v8.streamvsmov.com/video/123"))
        assertFalse(EmbedUrlPolicy.isBlockedTrackerOrAdHost("https://vsmov.com/api/phim/abc"))
        assertFalse(EmbedUrlPolicy.isBlockedTrackerOrAdHost("https://cdn-hls.examplecdn.net/seg-1.ts"))
    }
}
