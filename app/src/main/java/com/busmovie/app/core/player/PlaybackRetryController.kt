package com.busmovie.app.core.player

import com.busmovie.app.core.model.AudioVersion
import com.busmovie.app.core.model.EpisodeItem
import com.busmovie.app.core.model.EpisodeServer
import com.busmovie.app.core.model.PlaybackSource

data class BackupServerCandidate(
    val serverIndex: Int,
    val episodeIndex: Int,
    val server: EpisodeServer,
    val episode: EpisodeItem,
    val stream: PlaybackSource.DirectStream
)

class PlaybackRetryController(
    private val maxAttempts: Int = 3,
    private val backoffDelaysMs: List<Long> = listOf(1500L, 3000L, 6000L)
) {
    var attemptsUsed: Int = 0
        private set

    fun reset() {
        attemptsUsed = 0
    }

    fun nextBackoffDelayMs(): Long? {
        if (attemptsUsed >= maxAttempts) return null
        val delay = backoffDelaysMs.getOrElse(attemptsUsed) { backoffDelaysMs.last() }
        attemptsUsed++
        return delay
    }

    companion object {
        /**
         * Selects a backup server ONLY when it represents the exact same episode slug AND the same
         * AudioVersion (e.g., Vietsub #1 -> Vietsub #2), and provides a verified DirectStream.
         */
        fun findSafeBackupServer(
            servers: List<EpisodeServer>,
            currentServerIndex: Int,
            currentEpisodeSlug: String,
            currentAudioVersion: AudioVersion
        ): BackupServerCandidate? {
            val normalizedTargetSlug = currentEpisodeSlug.trim().lowercase()
            servers.forEachIndexed { srvIdx, server ->
                if (srvIdx == currentServerIndex) return@forEachIndexed
                if (server.audioVersion != currentAudioVersion) return@forEachIndexed

                server.episodes.forEachIndexed { epIdx, ep ->
                    if (ep.slug.trim().lowercase() == normalizedTargetSlug &&
                        ep.source is PlaybackSource.DirectStream
                    ) {
                        return BackupServerCandidate(
                            serverIndex = srvIdx,
                            episodeIndex = epIdx,
                            server = server,
                            episode = ep,
                            stream = ep.source
                        )
                    }
                }
            }
            return null
        }
    }
}
