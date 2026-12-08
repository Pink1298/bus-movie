package com.busmovie.app

import com.busmovie.app.core.model.AudioVersion
import com.busmovie.app.core.model.EpisodeItem
import com.busmovie.app.core.model.EpisodeServer
import com.busmovie.app.core.model.PlaybackSource
import com.busmovie.app.core.model.StreamType
import com.busmovie.app.core.player.PlaybackRetryController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackRetryAndFailoverTest {

    @Test
    fun `exponential backoff returns expected delays and stops after maxAttempts`() {
        val controller = PlaybackRetryController(maxAttempts = 3, backoffDelaysMs = listOf(1500L, 3000L, 6000L))
        assertEquals(1500L, controller.nextBackoffDelayMs())
        assertEquals(3000L, controller.nextBackoffDelayMs())
        assertEquals(6000L, controller.nextBackoffDelayMs())
        assertNull(controller.nextBackoffDelayMs())

        controller.reset()
        assertEquals(1500L, controller.nextBackoffDelayMs())
    }

    @Test
    fun `backup server failover only matches same episode slug and same audio version with DirectStream`() {
        val servers = listOf(
            EpisodeServer(
                serverName = "Vietsub #1",
                audioVersion = AudioVersion.VIETSUB,
                episodes = listOf(
                    EpisodeItem("1", "tap-1", "1", PlaybackSource.DirectStream("https://s1/1.m3u8", StreamType.HLS))
                )
            ),
            EpisodeServer(
                serverName = "Thuyết minh #1",
                audioVersion = AudioVersion.THUYET_MINH,
                episodes = listOf(
                    EpisodeItem("1", "tap-1", "1", PlaybackSource.DirectStream("https://s2/1.m3u8", StreamType.HLS))
                )
            ),
            EpisodeServer(
                serverName = "Vietsub #2",
                audioVersion = AudioVersion.VIETSUB,
                episodes = listOf(
                    EpisodeItem("1", "tap-1", "1", PlaybackSource.EmbedOnly("https://embed/1")),
                    EpisodeItem("2", "tap-2", "2", PlaybackSource.DirectStream("https://s3/2.m3u8", StreamType.HLS))
                )
            ),
            EpisodeServer(
                serverName = "Vietsub #3",
                audioVersion = AudioVersion.VIETSUB,
                episodes = listOf(
                    EpisodeItem("1", "tap-1", "1", PlaybackSource.DirectStream("https://s4/1.m3u8", StreamType.HLS))
                )
            )
        )

        val candidate = PlaybackRetryController.findSafeBackupServer(
            servers = servers,
            currentServerIndex = 0,
            currentEpisodeSlug = "tap-1",
            currentAudioVersion = AudioVersion.VIETSUB
        )

        assertNotNull(candidate)
        assertEquals(3, candidate!!.serverIndex)
        assertEquals("https://s4/1.m3u8", candidate.stream.url)
    }
}
