package com.busmovie.app

import com.busmovie.app.core.player.BufferConfigProvider
import com.busmovie.app.core.player.TrackSelectionPolicy
import com.busmovie.app.ui.common.formatDurationMs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BufferAndFormatTest {

    @Test
    fun `low RAM buffer profile enforces 24MB ceiling and shorter buffer window`() {
        val lowRam = BufferConfigProvider.profileFor(isLowRamMode = true, isTvMode = true)
        val normalTv = BufferConfigProvider.profileFor(isLowRamMode = false, isTvMode = true)

        assertEquals(24 * 1024 * 1024, lowRam.targetBufferBytes)
        assertEquals(48 * 1024 * 1024, normalTv.targetBufferBytes)
        assertTrue(lowRam.maxBufferMs < normalTv.maxBufferMs)
    }

    @Test
    fun `formatDurationMs formats zero, minutes, and hours cleanly`() {
        assertEquals("00:00", formatDurationMs(-1000L))
        assertEquals("00:00", formatDurationMs(0L))
        assertEquals("01:05", formatDurationMs(65_000L))
        assertEquals("1:02:03", formatDurationMs(3_723_000L))
    }

    @Test
    fun `single quality stream shows auto and single resolution without 4K`() {
        val options = TrackSelectionPolicy.buildQualityOptionsFromFormats(
            formats = listOf(Triple(720, 2_200_000, true)),
            supportsHardware4k = true
        )
        assertEquals(2, options.size)
        assertTrue(options[0].isAuto)
        assertEquals(720, options[1].height)
        assertFalse(options.any { it.height >= 2160 })
    }
}
