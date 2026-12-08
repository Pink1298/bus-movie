package com.busmovie.app.core.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import com.busmovie.app.core.data.local.QualityCapMode
import com.busmovie.app.core.model.PlaybackSource
import com.busmovie.app.core.model.StreamType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient

sealed interface PlayerErrorEvent {
    data class Decoder4kFailure(val message: String) : PlayerErrorEvent
    data class RecoverableNetworkOrSource(val message: String, val errorCodeName: String) : PlayerErrorEvent
}

@OptIn(UnstableApi::class)
class BusMoviePlayerManager(
    context: Context,
    okHttpClient: OkHttpClient,
    val capabilities: DeviceDisplayCapabilities,
    isLowRamMode: Boolean,
    isTvMode: Boolean
) {
    private val appContext = context.applicationContext
    private val adaptiveTrackFactory = AdaptiveTrackSelection.Factory(
        /* minDurationForQualityIncreaseMs = */ 8_000,
        /* maxDurationForQualityDecreaseMs = */ 15_000,
        /* minDurationToRetainAfterDiscardMs = */ 15_000,
        /* bandwidthFraction = */ 0.72f
    )
    val trackSelector = DefaultTrackSelector(appContext, adaptiveTrackFactory)
    val bandwidthMeter: DefaultBandwidthMeter = DefaultBandwidthMeter.Builder(appContext)
        .setResetOnNetworkTypeChange(true)
        .build()
    val diagnosticsCollector = PlayerDiagnosticsCollector(capabilities)

    val exoPlayer: ExoPlayer

    private val _trackState = MutableStateFlow(
        ParsedTrackState(
            qualities = listOf(
                VideoQualityOption(
                    id = TrackSelectionPolicy.AUTO_QUALITY_ID,
                    label = "Tự động (ABR)",
                    height = 0,
                    bitrateBps = 0,
                    isAuto = true
                )
            ),
            selectedQualityId = TrackSelectionPolicy.AUTO_QUALITY_ID,
            audioTracks = emptyList(),
            subtitleTracks = emptyList(),
            hasVerified4kTrack = false
        )
    )
    val trackState: StateFlow<ParsedTrackState> = _trackState.asStateFlow()

    private val _lastErrorEvent = MutableStateFlow<PlayerErrorEvent?>(null)
    val lastErrorEvent: StateFlow<PlayerErrorEvent?> = _lastErrorEvent.asStateFlow()

    private var activeQualityId: String = TrackSelectionPolicy.AUTO_QUALITY_ID
    private var subtitlesEnabled: Boolean = true
    private var currentAutoMaxVideoSize: Pair<Int, Int> =
        if (capabilities.supportsHardware4kDecode) Int.MAX_VALUE to Int.MAX_VALUE else 1920 to 1080

    init {
        val paramsBuilder = trackSelector.buildUponParameters()
            .setAllowVideoMixedMimeTypeAdaptiveness(true)
            .setAllowAudioMixedMimeTypeAdaptiveness(true)
            .setExceedRendererCapabilitiesIfNecessary(false)
        if (!capabilities.supportsHardware4kDecode) {
            paramsBuilder.setMaxVideoSize(1920, 1080)
        }
        trackSelector.setParameters(paramsBuilder.build())

        val okHttpFactory = OkHttpDataSource.Factory(okHttpClient)
            .setTransferListener(bandwidthMeter)
        val mediaSourceFactory = DefaultMediaSourceFactory(okHttpFactory)
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(3))
        val renderersFactory = DefaultRenderersFactory(appContext)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
            .setEnableDecoderFallback(true)

        val bufferProfile = BufferConfigProvider.profileFor(isLowRamMode, isTvMode)
        val loadControl = BufferConfigProvider.buildLoadControl(bufferProfile)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        exoPlayer = ExoPlayer.Builder(appContext, renderersFactory)
            .setTrackSelector(trackSelector)
            .setBandwidthMeter(bandwidthMeter)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        exoPlayer.addAnalyticsListener(diagnosticsCollector)
        exoPlayer.addListener(diagnosticsCollector)
        exoPlayer.addListener(object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) {
                _trackState.value = TrackSelectionHelper.parseTracks(
                    tracks = tracks,
                    capabilities = capabilities,
                    activeQualityId = activeQualityId,
                    subtitlesEnabled = subtitlesEnabled
                )
            }

            override fun onPlayerError(error: PlaybackException) {
                val isDecoderFailure = error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES

                val currentHeight = diagnosticsCollector.diagnostics.value.streamHeight
                if (isDecoderFailure && (currentHeight >= 2160 || activeQualityId == "h_2160")) {
                    TrackSelectionHelper.downgradeFrom4kTo1080p(trackSelector)
                    activeQualityId = TrackSelectionPolicy.AUTO_QUALITY_ID
                    _lastErrorEvent.value = PlayerErrorEvent.Decoder4kFailure(
                        "Thiết bị không đáp ứng giải mã 4K, đã tự hạ xuống tối đa 1080p."
                    )
                } else {
                    _lastErrorEvent.value = PlayerErrorEvent.RecoverableNetworkOrSource(
                        message = error.localizedMessage ?: "Lỗi phát video (${error.errorCodeName})",
                        errorCodeName = error.errorCodeName
                    )
                }
            }
        })
    }

    fun prepareStream(
        source: PlaybackSource.DirectStream,
        startPositionMs: Long = 0L,
        autoPlay: Boolean = true
    ) {
        _lastErrorEvent.value = null
        activeQualityId = TrackSelectionPolicy.AUTO_QUALITY_ID
        val mimeType = when (source.streamType) {
            StreamType.HLS -> MimeTypes.APPLICATION_M3U8
            StreamType.DASH -> MimeTypes.APPLICATION_MPD
            StreamType.MP4 -> MimeTypes.VIDEO_MP4
        }
        val mediaItem = MediaItem.Builder()
            .setUri(Uri.parse(source.url))
            .setMimeType(mimeType)
            .build()

        diagnosticsCollector.onNewStreamPrepared(source.url)
        exoPlayer.setMediaItem(mediaItem, startPositionMs.coerceAtLeast(0L))
        exoPlayer.playWhenReady = autoPlay
        exoPlayer.prepare()
    }

    fun applyAutoQualityPolicy(
        capMode: QualityCapMode,
        isMeteredCellular: Boolean,
        limitCellularTo720p: Boolean
    ) {
        val nextMax = TrackSelectionPolicy.effectiveMaxVideoSize(
            capabilities = capabilities,
            capMode = capMode,
            isMeteredCellular = isMeteredCellular,
            limitCellularTo720p = limitCellularTo720p
        )
        currentAutoMaxVideoSize = nextMax
        if (activeQualityId == TrackSelectionPolicy.AUTO_QUALITY_ID) {
            val builder = trackSelector.buildUponParameters()
                .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            if (nextMax.first == Int.MAX_VALUE && nextMax.second == Int.MAX_VALUE) {
                builder.clearVideoSizeConstraints()
            } else {
                builder.setMaxVideoSize(nextMax.first, nextMax.second)
            }
            trackSelector.setParameters(builder.build())
        }
    }

    fun selectQuality(option: VideoQualityOption) {
        activeQualityId = option.id
        TrackSelectionHelper.applyQuality(
            trackSelector = trackSelector,
            tracks = exoPlayer.currentTracks,
            option = option,
            capabilities = capabilities,
            autoMaxVideoSize = currentAutoMaxVideoSize
        )
        _trackState.value = TrackSelectionHelper.parseTracks(
            tracks = exoPlayer.currentTracks,
            capabilities = capabilities,
            activeQualityId = activeQualityId,
            subtitlesEnabled = subtitlesEnabled
        )
    }

    fun selectAudio(option: AudioTrackOption) {
        TrackSelectionHelper.applyAudioTrack(
            trackSelector = trackSelector,
            tracks = exoPlayer.currentTracks,
            option = option
        )
    }

    fun selectSubtitle(option: SubtitleTrackOption) {
        subtitlesEnabled = !option.isOff
        TrackSelectionHelper.applySubtitleTrack(
            trackSelector = trackSelector,
            tracks = exoPlayer.currentTracks,
            option = option
        )
        _trackState.value = TrackSelectionHelper.parseTracks(
            tracks = exoPlayer.currentTracks,
            capabilities = capabilities,
            activeQualityId = activeQualityId,
            subtitlesEnabled = subtitlesEnabled
        )
    }

    fun setSubtitlesEnabled(enabled: Boolean) {
        subtitlesEnabled = enabled
        val params = trackSelector.buildUponParameters()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !enabled)
            .build()
        trackSelector.setParameters(params)
    }

    fun clearErrorEvent() {
        _lastErrorEvent.value = null
    }

    fun release() {
        exoPlayer.release()
    }
}
