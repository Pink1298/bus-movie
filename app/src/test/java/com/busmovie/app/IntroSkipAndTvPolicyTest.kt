package com.busmovie.app

import com.busmovie.app.core.data.local.IntroSkipPreset
import com.busmovie.app.core.platform.TvModeDetector
import com.busmovie.app.ui.viewmodel.IntroSkipPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IntroSkipAndTvPolicyTest {

    @Test
    fun `intro skip preset resolves valid seconds and falls back to 65s`() {
        assertEquals(IntroSkipPreset.OFF, IntroSkipPreset.fromSeconds(0))
        assertEquals(IntroSkipPreset.SEC_30, IntroSkipPreset.fromSeconds(30))
        assertEquals(IntroSkipPreset.SEC_65, IntroSkipPreset.fromSeconds(65))
        assertEquals(IntroSkipPreset.SEC_90, IntroSkipPreset.fromSeconds(90))
        assertEquals(IntroSkipPreset.SEC_120, IntroSkipPreset.fromSeconds(120))
        assertEquals(IntroSkipPreset.SEC_65, IntroSkipPreset.fromSeconds(999))
    }

    @Test
    fun `intro skip policy shows button within intro window on valid duration`() {
        assertTrue(
            IntroSkipPolicy.shouldShowSkipIntro(
                introSkipSeconds = 65,
                introSkippedForEpisode = false,
                canSkipEmbedAd = false,
                hasError = false,
                positionMs = 12_000L,
                durationMs = 1_500_000L,
                isEmbedSource = true,
                embedIntroButtonVisible = false
            )
        )
    }

    @Test
    fun `intro skip policy hides button when disabled, skipped, ad playing, short video, or past intro`() {
        // Disabled
        assertFalse(
            IntroSkipPolicy.shouldShowSkipIntro(0, false, false, false, 5_000L, 1_500_000L, true, true)
        )
        // Already skipped
        assertFalse(
            IntroSkipPolicy.shouldShowSkipIntro(65, true, false, false, 5_000L, 1_500_000L, true, true)
        )
        // Ad skip active
        assertFalse(
            IntroSkipPolicy.shouldShowSkipIntro(65, false, true, false, 5_000L, 1_500_000L, true, true)
        )
        // Past intro threshold
        assertFalse(
            IntroSkipPolicy.shouldShowSkipIntro(65, false, false, false, 64_500L, 1_500_000L, true, true)
        )
        // Short clip <= intro + 5s without embed button
        assertFalse(
            IntroSkipPolicy.shouldShowSkipIntro(65, false, false, false, 5_000L, 68_000L, true, false)
        )
        // Embed DOM signal active before duration settles
        assertTrue(
            IntroSkipPolicy.shouldShowSkipIntro(65, false, false, false, 5_000L, 0L, true, true)
        )
    }

    @Test
    fun `tv detector classifies certified tv, leanback, and non-touch aosp boxes as tv`() {
        assertTrue(TvModeDetector.isSystemTvDevice(isUiModeTv = true, hasLeanback = false, hasTouchscreen = false))
        assertTrue(TvModeDetector.isSystemTvDevice(isUiModeTv = false, hasLeanback = true, hasTouchscreen = false))
        assertTrue(TvModeDetector.isSystemTvDevice(isUiModeTv = false, hasLeanback = false, hasTouchscreen = false))
        assertFalse(TvModeDetector.isSystemTvDevice(isUiModeTv = false, hasLeanback = false, hasTouchscreen = true))
    }
}
