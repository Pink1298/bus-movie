package com.busmovie.app.core.player

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.analytics.AnalyticsListener
import com.busmovie.app.core.network.UrlSanitizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class PlayerDiagnostics(
    val streamWidth: Int = 0,
    val streamHeight: Int = 0,
    val displayWidth: Int = 0,
    val displayHeight: Int = 0,
    val isDisplay4k: Boolean = false,
    val supportsHardware4kDecode: Boolean = false,
    val supported4kCodecs: List<String> = emptyList(),
    val videoCodec: String = "—",
    val audioCodec: String = "—",
    val videoBitrateKbps: Int = 0,
    val estimatedBandwidthKbps: Long = 0L,
    val ttffMs: Long? = null,
    val rebufferCount: Int = 0,
    val totalRebufferMs: Long = 0L,
    val droppedFrames: Int = 0,
    val bufferedMs: Long = 0L,
    val sanitizedStreamUrl: String = "",
    val lastErrorSummary: String? = null
) {
    val streamResolutionLabel: String
        get() = if (streamWidth > 0 && streamHeight > 0) "${streamWidth}×${streamHeight}" else "—"

    val displayResolutionLabel: String
        get() = if (displayWidth > 0 && displayHeight > 0) "${displayWidth}×${displayHeight}" else "—"
}

@OptIn(UnstableApi::class)
class PlayerDiagnosticsCollector(
    private val capabilities: DeviceDisplayCapabilities
) : AnalyticsListener, Player.Listener {

    private val _diagnostics = MutableStateFlow(
        PlayerDiagnostics(
            displayWidth = capabilities.displayWidth,
            displayHeight = capabilities.displayHeight,
            isDisplay4k = capabilities.isDisplay4k,
            supportsHardware4kDecode = capabilities.supportsHardware4kDecode,
            supported4kCodecs = capabilities.supported4kCodecs
        )
    )
    val diagnostics: StateFlow<PlayerDiagnostics> = _diagnostics.asStateFlow()

    private var prepareStartedAtMs: Long = 0L
    private var firstFrameRecorded: Boolean = false
    private var rebufferStartedAtMs: Long? = null
    private var wasReadyOnce: Boolean = false

    fun onNewStreamPrepared(rawUrl: String) {
        prepareStartedAtMs = SystemClock.elapsedRealtime()
        firstFrameRecorded = false
        rebufferStartedAtMs = null
        wasReadyOnce = false
        _diagnostics.update {
            it.copy(
                streamWidth = 0,
                streamHeight = 0,
                videoCodec = "—",
                audioCodec = "—",
                videoBitrateKbps = 0,
                ttffMs = null,
                rebufferCount = 0,
                totalRebufferMs = 0L,
                droppedFrames = 0,
                bufferedMs = 0L,
                sanitizedStreamUrl = UrlSanitizer.sanitize(rawUrl),
                lastErrorSummary = null
            )
        }
    }

    fun updateBufferedMs(bufferedMs: Long) {
        _diagnostics.update { it.copy(bufferedMs = bufferedMs.coerceAtLeast(0L)) }
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        val now = SystemClock.elapsedRealtime()
        if (playbackState == Player.STATE_READY) {
            wasReadyOnce = true
            val rebStart = rebufferStartedAtMs
            if (rebStart != null) {
                val delta = (now - rebStart).coerceAtLeast(0L)
                rebufferStartedAtMs = null
                _diagnostics.update {
                    it.copy(totalRebufferMs = it.totalRebufferMs + delta)
                }
            }
        } else if (playbackState == Player.STATE_BUFFERING && wasReadyOnce) {
            if (rebufferStartedAtMs == null) {
                rebufferStartedAtMs = now
                _diagnostics.update { it.copy(rebufferCount = it.rebufferCount + 1) }
            }
        }
    }

    override fun onRenderedFirstFrame(
        eventTime: AnalyticsListener.EventTime,
        output: Any,
        renderTimeMs: Long
    ) {
        if (!firstFrameRecorded && prepareStartedAtMs > 0L) {
            firstFrameRecorded = true
            val ttff = (SystemClock.elapsedRealtime() - prepareStartedAtMs).coerceAtLeast(0L)
            _diagnostics.update { it.copy(ttffMs = ttff) }
        }
    }

    override fun onVideoSizeChanged(videoSize: VideoSize) {
        if (videoSize.width > 0 && videoSize.height > 0) {
            _diagnostics.update {
                it.copy(streamWidth = videoSize.width, streamHeight = videoSize.height)
            }
        }
    }

    override fun onVideoInputFormatChanged(
        eventTime: AnalyticsListener.EventTime,
        format: Format,
        decoderReuseEvaluation: DecoderReuseEvaluation?
    ) {
        _diagnostics.update {
            it.copy(
                streamWidth = if (format.width > 0) format.width else it.streamWidth,
                streamHeight = if (format.height > 0) format.height else it.streamHeight,
                videoCodec = format.codecs ?: format.sampleMimeType ?: it.videoCodec,
                videoBitrateKbps = if (format.bitrate > 0) format.bitrate / 1000 else it.videoBitrateKbps
            )
        }
    }

    override fun onAudioInputFormatChanged(
        eventTime: AnalyticsListener.EventTime,
        format: Format,
        decoderReuseEvaluation: DecoderReuseEvaluation?
    ) {
        _diagnostics.update {
            it.copy(audioCodec = format.codecs ?: format.sampleMimeType ?: it.audioCodec)
        }
    }

    override fun onDroppedVideoFrames(
        eventTime: AnalyticsListener.EventTime,
        droppedFrames: Int,
        elapsedMs: Long
    ) {
        _diagnostics.update { it.copy(droppedFrames = it.droppedFrames + droppedFrames) }
    }

    override fun onBandwidthEstimate(
        eventTime: AnalyticsListener.EventTime,
        totalLoadTimeMs: Int,
        totalBytesLoaded: Long,
        bitrateEstimate: Long
    ) {
        if (bitrateEstimate > 0L) {
            _diagnostics.update { it.copy(estimatedBandwidthKbps = bitrateEstimate / 1000L) }
        }
    }

    override fun onPlayerError(error: PlaybackException) {
        _diagnostics.update {
            it.copy(lastErrorSummary = "${error.errorCodeName}: ${error.localizedMessage ?: "Lỗi phát"}")
        }
    }
}
