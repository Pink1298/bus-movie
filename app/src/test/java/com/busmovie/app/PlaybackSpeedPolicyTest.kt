package com.busmovie.app

import com.busmovie.app.ui.viewmodel.PlaybackSpeedPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackSpeedPolicyTest {

    @Test
    fun `presets contain exact supported playback speeds`() {
        assertEquals(
            listOf(0.5f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f),
            PlaybackSpeedPolicy.PRESETS
        )
    }

    @Test
    fun `normalize snaps invalid or near values to nearest supported preset`() {
        assertEquals(1.0f, PlaybackSpeedPolicy.normalize(-1f), 0.001f)
        assertEquals(1.0f, PlaybackSpeedPolicy.normalize(Float.NaN), 0.001f)
        assertEquals(0.5f, PlaybackSpeedPolicy.normalize(0.5f), 0.001f)
        assertEquals(1.25f, PlaybackSpeedPolicy.normalize(1.26f), 0.001f)
        assertEquals(1.75f, PlaybackSpeedPolicy.normalize(1.75f), 0.001f)
        assertEquals(2.0f, PlaybackSpeedPolicy.normalize(2.0f), 0.001f)
    }

    @Test
    fun `effectiveSpeed overrides to 2x while hold boost is active and restores base speed on release`() {
        assertEquals(2.0f, PlaybackSpeedPolicy.effectiveSpeed(baseSpeed = 1.0f, isHoldBoostActive = true), 0.001f)
        assertEquals(1.0f, PlaybackSpeedPolicy.effectiveSpeed(baseSpeed = 1.0f, isHoldBoostActive = false), 0.001f)

        assertEquals(2.0f, PlaybackSpeedPolicy.effectiveSpeed(baseSpeed = 0.5f, isHoldBoostActive = true), 0.001f)
        assertEquals(0.5f, PlaybackSpeedPolicy.effectiveSpeed(baseSpeed = 0.5f, isHoldBoostActive = false), 0.001f)

        assertEquals(2.0f, PlaybackSpeedPolicy.effectiveSpeed(baseSpeed = 1.5f, isHoldBoostActive = true), 0.001f)
        assertEquals(1.5f, PlaybackSpeedPolicy.effectiveSpeed(baseSpeed = 1.5f, isHoldBoostActive = false), 0.001f)
    }

    @Test
    fun `formatLabel and formatOptionLabel format presets cleanly`() {
        assertEquals("0.5x", PlaybackSpeedPolicy.formatLabel(0.5f))
        assertEquals("1x", PlaybackSpeedPolicy.formatLabel(1.0f))
        assertEquals("1.25x", PlaybackSpeedPolicy.formatLabel(1.25f))
        assertEquals("1.5x", PlaybackSpeedPolicy.formatLabel(1.5f))
        assertEquals("1.75x", PlaybackSpeedPolicy.formatLabel(1.75f))
        assertEquals("2x", PlaybackSpeedPolicy.formatLabel(2.0f))
        assertEquals("1x (Bình thường)", PlaybackSpeedPolicy.formatOptionLabel(1.0f))
        assertEquals("1.75x", PlaybackSpeedPolicy.formatOptionLabel(1.75f))
    }
}
