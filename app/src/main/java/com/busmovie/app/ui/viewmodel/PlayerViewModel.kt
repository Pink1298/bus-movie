package com.busmovie.app.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.media3.common.Player
import com.busmovie.app.core.data.local.SubtitleBackgroundOpacity
import com.busmovie.app.core.data.local.SubtitleEdgeStyle
import com.busmovie.app.core.data.local.SubtitleStylePreferences
import com.busmovie.app.core.data.local.SubtitleTextColor
import com.busmovie.app.core.data.local.SubtitleTextSize
import com.busmovie.app.core.data.local.SubtitleVerticalPosition
import com.busmovie.app.core.data.local.UserPreferences
import com.busmovie.app.core.data.local.UserPreferencesRepository
import com.busmovie.app.core.data.repository.MovieRepository
import com.busmovie.app.core.model.EpisodeItem
import com.busmovie.app.core.model.EpisodeServer
import com.busmovie.app.core.model.MovieDetail
import com.busmovie.app.core.model.PlaybackSource
import com.busmovie.app.core.model.WatchProgress
import com.busmovie.app.core.network.VsmovEmbedHtmlParser
import com.busmovie.app.core.network.VsmovEmbedResolver
import com.busmovie.app.core.platform.NetworkHealthLevel
import com.busmovie.app.core.platform.NetworkHealthPolicy
import com.busmovie.app.core.platform.NetworkMonitor
import com.busmovie.app.core.platform.NetworkSpeedFormatter
import com.busmovie.app.core.platform.NetworkState
import com.busmovie.app.core.player.AudioTrackOption
import com.busmovie.app.core.player.BusMoviePlayerManager
import com.busmovie.app.core.player.DeviceDisplayCapabilities
import com.busmovie.app.core.player.NextEpisodePreloadGuard
import com.busmovie.app.core.player.ParsedTrackState
import com.busmovie.app.core.player.PlaybackRetryController
import com.busmovie.app.core.player.PlayerDiagnostics
import com.busmovie.app.core.player.PlayerErrorEvent
import com.busmovie.app.core.player.SubtitleTrackOption
import com.busmovie.app.core.player.TrackSelectionPolicy
import com.busmovie.app.core.player.VideoQualityOption
import com.busmovie.app.ui.player.EmbedPlayerState
import com.busmovie.app.ui.player.EmbedQualityLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

object IntroSkipPolicy {
    fun shouldShowSkipIntro(
        introSkipSeconds: Int,
        introSkippedForEpisode: Boolean,
        canSkipEmbedAd: Boolean,
        hasError: Boolean,
        positionMs: Long,
        durationMs: Long,
        isEmbedSource: Boolean,
        embedIntroButtonVisible: Boolean
    ): Boolean {
        if (introSkipSeconds <= 0 || introSkippedForEpisode || canSkipEmbedAd || hasError) {
            return false
        }
        val introMs = introSkipSeconds * 1000L
        val posInIntro = positionMs in 0L until (introMs - 1_000L)
        val durSupportsIntro = durationMs > (introMs + 5_000L)
        return (posInIntro && durSupportsIntro) || (isEmbedSource && embedIntroButtonVisible && posInIntro)
    }
}

object PlaybackSpeedPolicy {
    val PRESETS: List<Float> = listOf(0.5f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
    const val NORMAL_SPEED: Float = 1.0f
    const val HOLD_BOOST_SPEED: Float = 2.0f

    fun normalize(speed: Float): Float {
        if (!speed.isFinite() || speed <= 0f) return NORMAL_SPEED
        return PRESETS.minByOrNull { kotlin.math.abs(it - speed) } ?: NORMAL_SPEED
    }

    fun formatLabel(speed: Float): String = when (normalize(speed)) {
        0.5f -> "0.5x"
        1.0f -> "1x"
        1.25f -> "1.25x"
        1.5f -> "1.5x"
        1.75f -> "1.75x"
        2.0f -> "2x"
        else -> "${speed}x"
    }

    fun formatOptionLabel(speed: Float): String = when (normalize(speed)) {
        1.0f -> "1x (Bình thường)"
        else -> formatLabel(speed)
    }

    fun effectiveSpeed(baseSpeed: Float, isHoldBoostActive: Boolean): Float =
        if (isHoldBoostActive) HOLD_BOOST_SPEED else normalize(baseSpeed)
}

data class PlayerUiState(
    val isLoadingMovie: Boolean = true,
    val isResolvingStream: Boolean = false,
    val movie: MovieDetail? = null,
    val serverIndex: Int = 0,
    val episodeIndex: Int = 0,
    val currentSource: PlaybackSource = PlaybackSource.Unavailable,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val nextEpisodeCountdownSec: Int? = null,
    val statusBanner: String? = null,
    val fatalError: String? = null,
    val isPreloadAllowed: Boolean = false,
    val embedResumePositionMs: Long = 0L,
    val embedError: String? = null,
    val embedVideoHeight: Int = 0,
    val embedReloadTrigger: Int = 0,
    val networkState: NetworkState = NetworkState(),
    val introSkipSeconds: Int = 65,
    val autoSkipIntro: Boolean = false,
    val introSkippedForCurrentEpisode: Boolean = false,
    val canSkipEmbedAd: Boolean = false,
    val embedAdSkipLabel: String? = null,
    val embedIntroButtonVisible: Boolean = false,
    val liveDownloadBytesPerSec: Long = 0L,
    val bufferedAheadMs: Long = 0L,
    val networkHealth: NetworkHealthLevel = NetworkHealthLevel.GOOD,
    val embedQualities: List<EmbedQualityLevel> = emptyList(),
    val embedCurrentQualityIndex: Int = 0,
    val effectiveEmbedMaxHeight: Int = 0,
    val embedStepDownNonce: Int = 0,
    val playbackSpeed: Float = PlaybackSpeedPolicy.NORMAL_SPEED,
    val isHoldSpeed2x: Boolean = false,
    val subtitleStyle: SubtitleStylePreferences = SubtitleStylePreferences()
) {
    val effectivePlaybackSpeed: Float
        get() = PlaybackSpeedPolicy.effectiveSpeed(playbackSpeed, isHoldSpeed2x)
    val currentServer: EpisodeServer? get() = movie?.servers?.getOrNull(serverIndex)
    val currentEpisode: EpisodeItem? get() = currentServer?.episodes?.getOrNull(episodeIndex)
    val hasNextEpisode: Boolean
        get() = (currentServer?.episodes?.size ?: 0) > episodeIndex + 1
    val hasPreviousEpisode: Boolean
        get() = episodeIndex > 0
    val showSkipIntroButton: Boolean
        get() = IntroSkipPolicy.shouldShowSkipIntro(
            introSkipSeconds = introSkipSeconds,
            introSkippedForEpisode = introSkippedForCurrentEpisode,
            canSkipEmbedAd = canSkipEmbedAd,
            hasError = fatalError != null || embedError != null,
            positionMs = positionMs,
            durationMs = durationMs,
            isEmbedSource = currentSource is PlaybackSource.EmbedOnly,
            embedIntroButtonVisible = embedIntroButtonVisible
        )
}

class PlayerViewModel(
    appContext: Context,
    private val okHttpClient: OkHttpClient,
    private val capabilities: DeviceDisplayCapabilities,
    private val movieSlug: String,
    private val initialServerIndex: Int,
    private val initialEpisodeIndex: Int,
    private val resumeFromSaved: Boolean,
    private val isTvMode: Boolean,
    private val initialPrefs: UserPreferences,
    private val movieRepository: MovieRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val networkMonitor: NetworkMonitor
) : ViewModel() {

    private val appContext: Context = appContext.applicationContext
    private var playerManagerInternal: BusMoviePlayerManager? = null
    private var latestPrefs: UserPreferences = initialPrefs
    private var latestNetState: NetworkState = networkMonitor.networkState.value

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

    private val _uiState = MutableStateFlow(
        PlayerUiState(
            networkState = networkMonitor.networkState.value,
            introSkipSeconds = initialPrefs.introSkipSeconds,
            autoSkipIntro = initialPrefs.autoSkipIntro,
            subtitleStyle = initialPrefs.subtitleStyle,
            effectiveEmbedMaxHeight = TrackSelectionPolicy.effectiveMaxHeightForEmbed(
                capabilities = capabilities,
                capMode = initialPrefs.qualityCapMode,
                isMeteredCellular = networkMonitor.networkState.value.isMeteredCellular,
                limitCellularTo720p = initialPrefs.limitCellularTo720p
            )
        )
    )
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val sessionScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var isReleased = false

    private val retryController = PlaybackRetryController()
    private val embedResolver = VsmovEmbedResolver(okHttpClient)
    private val failedDirectEmbedUrls = mutableSetOf<String>()
    private var resolveJob: Job? = null
    private var retryJob: Job? = null
    private var countdownJob: Job? = null
    private var waitingForReconnectPositionMs: Long? = null
    private var autoPlayNextEnabled: Boolean = initialPrefs.autoPlayNext
    private var isLowRamMode: Boolean = initialPrefs.lowRamBufferMode || capabilities.isLowRamDevice
    private var embedSaveTick: Int = 0
    private var embedEndedHandled: Boolean = false
    private var lastRxBytes: Long = 0L
    private var lastRxSampleMs: Long = 0L
    private var consecutiveBufferingSec: Int = 0
    private var manualEmbedQualityPinned: Boolean = false
    private var lastAutoStepDownMs: Long = 0L
    private var smoothPlaybackSec: Int = 0

    private val exoListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val buffering = playbackState == Player.STATE_BUFFERING
            _uiState.update { it.copy(isBuffering = buffering) }
            if (playbackState == Player.STATE_READY) {
                retryController.reset()
                waitingForReconnectPositionMs = null
                _uiState.update { it.copy(statusBanner = null, fatalError = null) }
                runCatching {
                    val vSize = playerManagerInternal?.exoPlayer?.videoSize
                    val srcType = (_uiState.value.currentSource as? PlaybackSource.DirectStream)?.streamType?.name ?: "UNKNOWN"
                    Log.i(
                        "BusMoviePlayer",
                        "ExoPlayer STATE_READY streamType=$srcType video=${vSize?.width ?: 0}x${vSize?.height ?: 0}"
                    )
                }
            } else if (playbackState == Player.STATE_ENDED) {
                saveProgressNow()
                maybeStartAutoNextCountdown()
            }
        }
    }

    init {
        sessionScope.launch {
            combine(
                preferencesRepository.preferences,
                networkMonitor.networkState
            ) { prefs, netState -> prefs to netState }
                .collect { (prefs, netState) ->
                    latestPrefs = prefs
                    latestNetState = netState
                    autoPlayNextEnabled = prefs.autoPlayNext
                    isLowRamMode = prefs.lowRamBufferMode || capabilities.isLowRamDevice
                    val wasOffline = !_uiState.value.networkState.isConnected
                    val wasMeteredCellular = _uiState.value.networkState.isMeteredCellular

                    playerManagerInternal?.applyAutoQualityPolicy(
                        capMode = prefs.qualityCapMode,
                        isMeteredCellular = netState.isMeteredCellular,
                        limitCellularTo720p = prefs.limitCellularTo720p
                    )
                    val embedMaxHeight = TrackSelectionPolicy.effectiveMaxHeightForEmbed(
                        capabilities = capabilities,
                        capMode = prefs.qualityCapMode,
                        isMeteredCellular = netState.isMeteredCellular,
                        limitCellularTo720p = prefs.limitCellularTo720p
                    )

                    _uiState.update {
                        it.copy(
                            networkState = netState,
                            introSkipSeconds = prefs.introSkipSeconds,
                            autoSkipIntro = prefs.autoSkipIntro,
                            subtitleStyle = prefs.subtitleStyle,
                            effectiveEmbedMaxHeight = embedMaxHeight
                        )
                    }

                    if (netState.isMeteredCellular && prefs.limitCellularTo720p && !wasMeteredCellular &&
                        _uiState.value.currentSource is PlaybackSource.DirectStream
                    ) {
                        _uiState.update {
                            it.copy(statusBanner = "Đang dùng ${netState.transport.label} — giới hạn tối đa 720p để ổn định đường truyền.")
                        }
                    }

                    if (netState.isConnected && wasOffline) {
                        val resumePos = waitingForReconnectPositionMs
                        if (resumePos != null) {
                            waitingForReconnectPositionMs = null
                            _uiState.update { it.copy(statusBanner = "Đã có mạng trở lại (${netState.transport.label}), đang tiếp tục phát...") }
                            playCurrentSelection(startPosMs = resumePos)
                        } else if (_uiState.value.currentSource is PlaybackSource.EmbedOnly && _uiState.value.embedError != null) {
                            _uiState.update { cur ->
                                cur.copy(
                                    embedError = null,
                                    embedResumePositionMs = cur.positionMs,
                                    embedReloadTrigger = cur.embedReloadTrigger + 1,
                                    statusBanner = "Đã có mạng trở lại (${netState.transport.label}), đang nạp lại trình phát..."
                                )
                            }
                        }
                    }
                }
        }

        lastRxBytes = networkMonitor.sampleAppRxBytes()
        lastRxSampleMs = System.currentTimeMillis()
        startPositionPolling()
        loadMovieAndStart()
    }

    private fun getOrCreatePlayerManager(): BusMoviePlayerManager {
        playerManagerInternal?.let { return it }
        val mgr = BusMoviePlayerManager(
            context = appContext,
            okHttpClient = okHttpClient,
            capabilities = capabilities,
            isLowRamMode = isLowRamMode,
            isTvMode = isTvMode
        )
        mgr.setSubtitlesEnabled(latestPrefs.subtitlesEnabled)
        mgr.setPlaybackSpeed(_uiState.value.effectivePlaybackSpeed)
        mgr.applyAutoQualityPolicy(
            capMode = latestPrefs.qualityCapMode,
            isMeteredCellular = latestNetState.isMeteredCellular,
            limitCellularTo720p = latestPrefs.limitCellularTo720p
        )
        mgr.exoPlayer.addListener(exoListener)
        sessionScope.launch {
            mgr.trackState.collect { _trackState.value = it }
        }
        sessionScope.launch {
            mgr.diagnosticsCollector.diagnostics.collect { _diagnostics.value = it }
        }
        sessionScope.launch {
            mgr.lastErrorEvent.collect { err ->
                if (err != null) handlePlayerError(err)
            }
        }
        playerManagerInternal = mgr
        return mgr
    }

    fun getExoPlayerOrNull() = playerManagerInternal?.exoPlayer

    private fun loadMovieAndStart() {
        sessionScope.launch {
            _uiState.update { it.copy(isLoadingMovie = true, fatalError = null) }
            val result = movieRepository.getMovieDetail(movieSlug)
            result.fold(
                onSuccess = { detail ->
                    val saved = if (resumeFromSaved) movieRepository.getWatchProgress(movieSlug) else null
                    val srvIdx = if (saved != null && initialServerIndex == 0 && initialEpisodeIndex == 0) {
                        detail.servers.indexOfFirst { it.serverName == saved.serverName }.takeIf { it >= 0 } ?: 0
                    } else {
                        initialServerIndex.coerceIn(0, (detail.servers.size - 1).coerceAtLeast(0))
                    }
                    val episodes = detail.servers.getOrNull(srvIdx)?.episodes.orEmpty()
                    val epIdx = if (saved != null && initialEpisodeIndex == 0) {
                        episodes.indexOfFirst { it.slug == saved.episodeSlug }.takeIf { it >= 0 } ?: 0
                    } else {
                        initialEpisodeIndex.coerceIn(0, (episodes.size - 1).coerceAtLeast(0))
                    }
                    val startPos = if (resumeFromSaved && saved != null &&
                        episodes.getOrNull(epIdx)?.slug == saved.episodeSlug
                    ) {
                        saved.positionMs
                    } else 0L

                    _uiState.update {
                        it.copy(
                            isLoadingMovie = false,
                            movie = detail,
                            serverIndex = srvIdx,
                            episodeIndex = epIdx
                        )
                    }
                    playCurrentSelection(startPosMs = startPos)
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingMovie = false,
                            fatalError = err.localizedMessage ?: "Không thể tải thông tin phim"
                        )
                    }
                }
            )
        }
    }

    private fun playCurrentSelection(startPosMs: Long) {
        cancelAutoNextCountdown()
        retryJob?.cancel()
        resolveJob?.cancel()
        val state = _uiState.value
        val ep = state.currentEpisode
        val source = ep?.source ?: PlaybackSource.Unavailable
        val introThresholdMs = state.introSkipSeconds * 1000L
        val alreadyPastIntro = state.introSkipSeconds <= 0 ||
            (introThresholdMs > 1_000L && startPosMs >= introThresholdMs - 1_000L)
        _uiState.update {
            it.copy(
                isResolvingStream = false,
                isHoldSpeed2x = false,
                currentSource = source,
                fatalError = null,
                embedError = null,
                embedVideoHeight = 0,
                bufferedAheadMs = 0L,
                embedQualities = emptyList(),
                embedCurrentQualityIndex = 0,
                introSkippedForCurrentEpisode = alreadyPastIntro,
                canSkipEmbedAd = false,
                embedAdSkipLabel = null,
                embedIntroButtonVisible = false
            )
        }
        embedEndedHandled = false
        embedSaveTick = 0
        consecutiveBufferingSec = 0
        manualEmbedQualityPinned = false
        smoothPlaybackSec = 0
        when (source) {
            is PlaybackSource.DirectStream -> {
                startDirectStreamPlayback(source, startPosMs)
            }
            is PlaybackSource.EmbedOnly -> {
                playerManagerInternal?.exoPlayer?.stop()
                if (VsmovEmbedHtmlParser.isSupportedEmbedHost(source.embedUrl) &&
                    source.embedUrl !in failedDirectEmbedUrls
                ) {
                    _uiState.update {
                        it.copy(
                            isResolvingStream = true,
                            currentSource = PlaybackSource.Unavailable,
                            positionMs = startPosMs,
                            durationMs = 0L,
                            isPlaying = false,
                            isBuffering = false
                        )
                    }
                    resolveJob = sessionScope.launch {
                        val resolved = embedResolver.resolveToDirectHls(source.embedUrl)
                        if (resolved != null) {
                            _uiState.update {
                                it.copy(
                                    isResolvingStream = false,
                                    currentSource = resolved,
                                    fatalError = null,
                                    embedError = null
                                )
                            }
                            runCatching {
                                getOrCreatePlayerManager().prepareStream(
                                    resolved,
                                    startPositionMs = startPosMs,
                                    autoPlay = true
                                )
                            }.onFailure {
                                failedDirectEmbedUrls.add(source.embedUrl)
                                switchToEmbedFallback(source.embedUrl, startPosMs, banner = null)
                            }
                        } else {
                            failedDirectEmbedUrls.add(source.embedUrl)
                            switchToEmbedFallback(source.embedUrl, startPosMs, banner = null)
                        }
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isResolvingStream = false,
                            embedResumePositionMs = startPosMs,
                            positionMs = startPosMs,
                            durationMs = 0L,
                            isPlaying = false,
                            isBuffering = false
                        )
                    }
                }
            }
            PlaybackSource.Unavailable -> {
                playerManagerInternal?.exoPlayer?.stop()
            }
        }
    }

    private fun startDirectStreamPlayback(source: PlaybackSource.DirectStream, startPosMs: Long) {
        runCatching {
            getOrCreatePlayerManager().prepareStream(source, startPositionMs = startPosMs, autoPlay = true)
        }.onFailure { err ->
            val fallbackUrl = source.fallbackEmbedUrl
            if (fallbackUrl != null && fallbackUrl !in failedDirectEmbedUrls) {
                failedDirectEmbedUrls.add(fallbackUrl)
                switchToEmbedFallback(fallbackUrl, startPosMs, banner = "Đang chuyển sang trình phát dự phòng...")
            } else {
                _uiState.update {
                    it.copy(
                        isResolvingStream = false,
                        fatalError = "Không thể khởi tạo trình phát video (${err.localizedMessage ?: err.javaClass.simpleName})",
                        statusBanner = null
                    )
                }
            }
        }
    }

    private fun switchToEmbedFallback(embedUrl: String, resumePosMs: Long, banner: String?) {
        playerManagerInternal?.exoPlayer?.stop()
        _uiState.update {
            it.copy(
                isResolvingStream = false,
                currentSource = PlaybackSource.EmbedOnly(embedUrl),
                embedResumePositionMs = resumePosMs,
                positionMs = resumePosMs,
                durationMs = 0L,
                isPlaying = false,
                isBuffering = false,
                fatalError = null,
                embedError = null,
                statusBanner = banner
            )
        }
    }

    private fun handlePlayerError(err: PlayerErrorEvent) {
        val mgr = playerManagerInternal ?: return
        when (err) {
            is PlayerErrorEvent.Decoder4kFailure -> {
                _uiState.update { it.copy(statusBanner = err.message, fatalError = null) }
                val pos = mgr.exoPlayer.currentPosition.coerceAtLeast(0L)
                val source = _uiState.value.currentSource as? PlaybackSource.DirectStream ?: return
                mgr.clearErrorEvent()
                mgr.prepareStream(source, startPositionMs = pos, autoPlay = true)
            }

            is PlayerErrorEvent.RecoverableNetworkOrSource -> {
                mgr.clearErrorEvent()
                val resumePos = mgr.exoPlayer.currentPosition
                    .takeIf { it > 0L } ?: _uiState.value.positionMs

                if (!networkMonitor.isConnected.value) {
                    waitingForReconnectPositionMs = resumePos
                    _uiState.update {
                        it.copy(statusBanner = "Mất kết nối mạng. Tự động phát tiếp tại vị trí đã lưu khi có mạng lại...")
                    }
                    return
                }

                val delayMs = retryController.nextBackoffDelayMs()
                if (delayMs != null) {
                    retryJob?.cancel()
                    retryJob = sessionScope.launch {
                        _uiState.update {
                            it.copy(statusBanner = "Lỗi luồng (${err.errorCodeName}). Thử lại lần ${retryController.attemptsUsed}...")
                        }
                        delay(delayMs)
                        val activeDirect = _uiState.value.currentSource as? PlaybackSource.DirectStream
                        if (activeDirect != null) {
                            startDirectStreamPlayback(activeDirect, resumePos)
                        } else {
                            playCurrentSelection(startPosMs = resumePos)
                        }
                    }
                } else {
                    val fallbackUrl = (_uiState.value.currentSource as? PlaybackSource.DirectStream)?.fallbackEmbedUrl
                    if (fallbackUrl != null && fallbackUrl !in failedDirectEmbedUrls) {
                        failedDirectEmbedUrls.add(fallbackUrl)
                        retryController.reset()
                        switchToEmbedFallback(
                            embedUrl = fallbackUrl,
                            resumePosMs = resumePos,
                            banner = "Đang chuyển sang trình phát dự phòng..."
                        )
                    } else {
                        tryFailoverToBackupServer(resumePos, err.message)
                    }
                }
            }
        }
    }

    private fun tryFailoverToBackupServer(resumePosMs: Long, errorMessage: String) {
        val state = _uiState.value
        val movie = state.movie ?: return
        val currentServer = state.currentServer ?: return
        val currentEp = state.currentEpisode ?: return

        val backup = PlaybackRetryController.findSafeBackupServer(
            servers = movie.servers,
            currentServerIndex = state.serverIndex,
            currentEpisodeSlug = currentEp.slug,
            currentAudioVersion = currentServer.audioVersion
        )

        if (backup != null) {
            retryController.reset()
            _uiState.update {
                it.copy(
                    serverIndex = backup.serverIndex,
                    episodeIndex = backup.episodeIndex,
                    statusBanner = "Đã tự chuyển sang server dự phòng: ${backup.server.serverName}"
                )
            }
            playCurrentSelection(startPosMs = resumePosMs)
        } else {
            waitingForReconnectPositionMs = resumePosMs
            _uiState.update {
                it.copy(
                    fatalError = "$errorMessage\nĐã thử lại nhưng không có server dự phòng cùng tập & phiên bản.",
                    statusBanner = null
                )
            }
        }
    }

    fun retryManual() {
        retryController.reset()
        failedDirectEmbedUrls.clear()
        val pos = playerManagerInternal?.exoPlayer?.currentPosition?.takeIf { it > 0L } ?: _uiState.value.positionMs
        playCurrentSelection(startPosMs = pos)
    }

    fun selectEpisode(episodeIdx: Int) {
        saveProgressNow()
        retryController.reset()
        _uiState.update { it.copy(episodeIndex = episodeIdx) }
        playCurrentSelection(startPosMs = 0L)
    }

    fun selectServer(serverIdx: Int) {
        saveProgressNow()
        retryController.reset()
        val state = _uiState.value
        val movie = state.movie ?: return
        val targetServer = movie.servers.getOrNull(serverIdx) ?: return
        val currentEpSlug = state.currentEpisode?.slug
        val matchingEpIdx = targetServer.episodes.indexOfFirst { it.slug == currentEpSlug }
            .takeIf { it >= 0 } ?: 0
        val keepPos = if (targetServer.audioVersion == state.currentServer?.audioVersion &&
            targetServer.episodes.getOrNull(matchingEpIdx)?.slug == currentEpSlug
        ) {
            if (state.currentSource is PlaybackSource.DirectStream) {
                playerManagerInternal?.exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: state.positionMs.coerceAtLeast(0L)
            } else {
                state.positionMs.coerceAtLeast(0L)
            }
        } else 0L

        _uiState.update { it.copy(serverIndex = serverIdx, episodeIndex = matchingEpIdx) }
        playCurrentSelection(startPosMs = keepPos)
    }

    fun playNextEpisode() {
        val state = _uiState.value
        if (state.hasNextEpisode) {
            selectEpisode(state.episodeIndex + 1)
        }
    }

    fun playPreviousEpisode() {
        val state = _uiState.value
        if (state.hasPreviousEpisode) {
            selectEpisode(state.episodeIndex - 1)
        }
    }

    fun markIntroSkipped(targetMs: Long? = null) {
        _uiState.update { cur ->
            val maxDur = cur.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
            val nextPos = targetMs?.coerceIn(0L, maxDur) ?: cur.positionMs
            cur.copy(
                introSkippedForCurrentEpisode = true,
                embedIntroButtonVisible = false,
                positionMs = maxOf(cur.positionMs, nextPos)
            )
        }
    }

    fun skipIntroDirectStream() {
        val introSec = _uiState.value.introSkipSeconds
        if (introSec <= 0) return
        val targetMs = introSec * 1000L
        val player = playerManagerInternal?.exoPlayer ?: return
        val dur = player.duration.takeIf { it > 0L } ?: _uiState.value.durationMs
        val clampedTarget = if (dur > 5_000L) targetMs.coerceAtMost(dur - 1_000L) else targetMs
        player.seekTo(clampedTarget)
        if (!player.isPlaying) {
            player.play()
        }
        markIntroSkipped(clampedTarget)
    }

    fun togglePlayPause() {
        val player = playerManagerInternal?.exoPlayer ?: return
        if (player.isPlaying) {
            player.pause()
            saveProgressNow()
        } else {
            player.play()
        }
    }

    fun seekBy(deltaMs: Long) {
        val player = playerManagerInternal?.exoPlayer ?: return
        val dur = player.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
        val target = (player.currentPosition + deltaMs).coerceIn(0L, dur)
        player.seekTo(target)
        _uiState.update { it.copy(positionMs = target) }
    }

    fun seekTo(positionMs: Long) {
        val player = playerManagerInternal?.exoPlayer ?: return
        val dur = player.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
        val target = positionMs.coerceIn(0L, dur)
        player.seekTo(target)
        _uiState.update { it.copy(positionMs = target) }
    }

    fun selectQuality(option: VideoQualityOption) {
        playerManagerInternal?.selectQuality(option)
    }

    fun setPlaybackSpeed(speed: Float) {
        val normalized = PlaybackSpeedPolicy.normalize(speed)
        var targetEffective = normalized
        _uiState.update { cur ->
            targetEffective = PlaybackSpeedPolicy.effectiveSpeed(normalized, cur.isHoldSpeed2x)
            cur.copy(playbackSpeed = normalized)
        }
        playerManagerInternal?.setPlaybackSpeed(targetEffective)
    }

    fun setHoldSpeed2x(active: Boolean) {
        var targetEffective = PlaybackSpeedPolicy.NORMAL_SPEED
        _uiState.update { cur ->
            if (cur.isHoldSpeed2x == active) return
            targetEffective = PlaybackSpeedPolicy.effectiveSpeed(cur.playbackSpeed, active)
            cur.copy(isHoldSpeed2x = active)
        }
        playerManagerInternal?.setPlaybackSpeed(targetEffective)
    }

    fun selectAudio(option: AudioTrackOption) {
        playerManagerInternal?.selectAudio(option)
    }

    fun selectSubtitle(option: SubtitleTrackOption) {
        playerManagerInternal?.selectSubtitle(option)
        sessionScope.launch {
            preferencesRepository.setSubtitlesEnabled(!option.isOff)
        }
    }

    fun setSubtitleTextSize(size: SubtitleTextSize) {
        sessionScope.launch { preferencesRepository.setSubtitleTextSize(size) }
    }

    fun setSubtitleTextColor(color: SubtitleTextColor) {
        sessionScope.launch { preferencesRepository.setSubtitleTextColor(color) }
    }

    fun setSubtitleBackgroundOpacity(opacity: SubtitleBackgroundOpacity) {
        sessionScope.launch { preferencesRepository.setSubtitleBackgroundOpacity(opacity) }
    }

    fun setSubtitleEdgeStyle(edgeStyle: SubtitleEdgeStyle) {
        sessionScope.launch { preferencesRepository.setSubtitleEdgeStyle(edgeStyle) }
    }

    fun setSubtitleVerticalPosition(position: SubtitleVerticalPosition) {
        sessionScope.launch { preferencesRepository.setSubtitleVerticalPosition(position) }
    }

    fun resetSubtitleStyle() {
        sessionScope.launch { preferencesRepository.resetSubtitleStyle() }
    }

    fun cancelAutoNextCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        _uiState.update { it.copy(nextEpisodeCountdownSec = null) }
    }

    private fun maybeStartAutoNextCountdown() {
        val state = _uiState.value
        if (!autoPlayNextEnabled || !state.hasNextEpisode) return
        cancelAutoNextCountdown()
        countdownJob = sessionScope.launch {
            for (sec in 8 downTo 1) {
                _uiState.update { it.copy(nextEpisodeCountdownSec = sec) }
                delay(1000L)
            }
            _uiState.update { it.copy(nextEpisodeCountdownSec = null) }
            playNextEpisode()
        }
    }

    fun onEmbedPlaybackState(embedState: EmbedPlayerState) {
        if (_uiState.value.currentSource !is PlaybackSource.EmbedOnly) return
        _uiState.update { cur ->
            val introMs = cur.introSkipSeconds * 1000L
            val reachedPastIntro = cur.introSkippedForCurrentEpisode ||
                (cur.introSkipSeconds > 0 && embedState.positionMs >= (introMs - 500L))
            cur.copy(
                isPlaying = embedState.isPlaying,
                isBuffering = embedState.isBuffering,
                bufferedAheadMs = embedState.bufferedAheadMs,
                positionMs = if (embedState.positionMs > 0L || cur.positionMs == 0L) embedState.positionMs else cur.positionMs,
                durationMs = if (embedState.durationMs > 0L) embedState.durationMs else cur.durationMs,
                embedVideoHeight = if (embedState.videoHeight > 0) embedState.videoHeight else cur.embedVideoHeight,
                canSkipEmbedAd = embedState.canSkipAd,
                embedAdSkipLabel = embedState.adSkipLabel,
                embedIntroButtonVisible = embedState.embedIntroButtonVisible,
                embedQualities = if (embedState.qualityLevels.isNotEmpty()) embedState.qualityLevels else cur.embedQualities,
                embedCurrentQualityIndex = embedState.currentQualityIndex,
                introSkippedForCurrentEpisode = reachedPastIntro
            )
        }
        if (embedState.isPlaying) {
            embedSaveTick++
            if (embedSaveTick % 10 == 0) {
                saveProgressNow()
            }
        }
        if (embedState.ended && !embedEndedHandled) {
            embedEndedHandled = true
            saveProgressNow()
            maybeStartAutoNextCountdown()
        } else if (!embedState.ended) {
            embedEndedHandled = false
        }
    }

    fun onEmbedManualQualitySelected(index: Int) {
        manualEmbedQualityPinned = index > 0
        _uiState.update { it.copy(embedCurrentQualityIndex = index.coerceAtLeast(0)) }
    }

    fun onEmbedError(message: String?) {
        _uiState.update { it.copy(embedError = message) }
    }

    fun updateEmbedOptimisticSeek(deltaMs: Long? = null, absoluteMs: Long? = null, togglePlaying: Boolean = false) {
        _uiState.update { cur ->
            val maxDur = cur.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
            val nextPos = when {
                absoluteMs != null -> absoluteMs.coerceIn(0L, maxDur)
                deltaMs != null -> (cur.positionMs + deltaMs).coerceIn(0L, maxDur)
                else -> cur.positionMs
            }
            cur.copy(
                positionMs = nextPos,
                isPlaying = if (togglePlaying) !cur.isPlaying else cur.isPlaying
            )
        }
    }

    private fun startPositionPolling() {
        sessionScope.launch {
            var tick = 0
            while (isActive) {
                if (_uiState.value.currentSource is PlaybackSource.DirectStream) {
                    val mgr = playerManagerInternal
                    if (mgr != null) {
                        val player = mgr.exoPlayer
                        val pos = player.currentPosition.coerceAtLeast(0L)
                        val dur = player.duration.takeIf { it > 0L } ?: 0L
                        val buffered = (player.bufferedPosition - pos).coerceAtLeast(0L)
                        mgr.diagnosticsCollector.updateBufferedMs(buffered)

                        val remaining = if (dur > 0L) (dur - pos).coerceAtLeast(0L) else Long.MAX_VALUE
                        val preloadAllowed = NextEpisodePreloadGuard.shouldPreloadNextEpisode(
                            isAutoPlayNextEnabled = autoPlayNextEnabled && _uiState.value.hasNextEpisode,
                            remainingMs = remaining,
                            bufferedMs = buffered,
                            isLowRamMode = isLowRamMode,
                            isCurrentlyRebuffering = _uiState.value.isBuffering
                        )

                        _uiState.update { cur ->
                            val introMs = cur.introSkipSeconds * 1000L
                            val pastIntro = cur.introSkippedForCurrentEpisode ||
                                (cur.introSkipSeconds > 0 && pos >= (introMs - 500L))
                            cur.copy(
                                positionMs = pos,
                                durationMs = dur,
                                bufferedAheadMs = buffered,
                                isPreloadAllowed = preloadAllowed,
                                introSkippedForCurrentEpisode = pastIntro
                            )
                        }

                        tick++
                        if (tick % 10 == 0 && player.isPlaying) {
                            saveProgressNow()
                        }
                    }
                }

                val now = System.currentTimeMillis()
                val currentRx = networkMonitor.sampleAppRxBytes()
                val dtMs = (now - lastRxSampleMs).coerceAtLeast(1L)
                val liveBytesPerSec = if (lastRxSampleMs > 0L && currentRx >= lastRxBytes) {
                    ((currentRx - lastRxBytes) * 1000L) / dtMs
                } else 0L
                lastRxBytes = currentRx
                lastRxSampleMs = now

                val curState = _uiState.value
                val activeBuffering = curState.isBuffering
                if (activeBuffering && curState.currentSource != PlaybackSource.Unavailable) {
                    consecutiveBufferingSec++
                    smoothPlaybackSec = 0
                } else if (curState.isPlaying) {
                    consecutiveBufferingSec = 0
                    smoothPlaybackSec++
                } else {
                    consecutiveBufferingSec = 0
                    smoothPlaybackSec = 0
                }

                val health = NetworkHealthPolicy.evaluate(
                    isConnected = curState.networkState.isConnected,
                    isBuffering = activeBuffering,
                    consecutiveBufferingSec = consecutiveBufferingSec,
                    bufferedAheadMs = curState.bufferedAheadMs,
                    liveDownloadBytesPerSec = liveBytesPerSec,
                    reportedDownstreamKbps = curState.networkState.downstreamKbps
                )

                var nextStepDownNonce = curState.embedStepDownNonce
                var nextBanner = curState.statusBanner
                when (curState.currentSource) {
                    is PlaybackSource.EmbedOnly -> {
                        if (consecutiveBufferingSec >= 8 &&
                            !manualEmbedQualityPinned &&
                            now - lastAutoStepDownMs >= 20_000L &&
                            curState.embedQualities.size > 1
                        ) {
                            nextStepDownNonce++
                            lastAutoStepDownMs = now
                            nextBanner = "Mạng chậm (${NetworkSpeedFormatter.formatBytesPerSec(liveBytesPerSec)}) — tự hạ chất lượng để giảm giật lag"
                        } else if (consecutiveBufferingSec >= 10 && nextBanner == null) {
                            nextBanner = "Mạng đang chậm (${NetworkSpeedFormatter.formatBytesPerSec(liveBytesPerSec)}) — đang đệm hoặc bấm Server để đổi nguồn nhanh hơn"
                        }
                    }
                    is PlaybackSource.DirectStream -> {
                        if (consecutiveBufferingSec >= 8 && nextBanner == null) {
                            nextBanner = "Mạng đang chậm (${NetworkSpeedFormatter.formatBytesPerSec(liveBytesPerSec)}) — ABR đang tự điều chỉnh chất lượng..."
                        }
                    }
                    PlaybackSource.Unavailable -> Unit
                }
                if (smoothPlaybackSec >= 3 && (nextBanner?.startsWith("Mạng chậm") == true || nextBanner?.startsWith("Mạng đang chậm") == true)) {
                    nextBanner = null
                }

                _uiState.update { cur ->
                    cur.copy(
                        liveDownloadBytesPerSec = liveBytesPerSec,
                        networkHealth = health,
                        embedStepDownNonce = nextStepDownNonce,
                        statusBanner = nextBanner
                    )
                }

                delay(1000L)
            }
        }
    }

    fun pauseForBackground() {
        if (isReleased) return
        setHoldSpeed2x(false)
        if (playerManagerInternal?.exoPlayer?.isPlaying == true) {
            playerManagerInternal?.exoPlayer?.pause()
        }
        saveProgressNow()
    }

    fun saveProgressNow() {
        val state = _uiState.value
        val movie = state.movie ?: return
        val ep = state.currentEpisode ?: return
        val srv = state.currentServer ?: return

        val (pos, dur) = when (state.currentSource) {
            is PlaybackSource.DirectStream -> {
                val player = playerManagerInternal?.exoPlayer
                if (isReleased || player == null) {
                    state.positionMs.coerceAtLeast(0L) to state.durationMs.coerceAtLeast(0L)
                } else {
                    val p = player.currentPosition.coerceAtLeast(0L)
                    val d = player.duration.takeIf { it > 0L } ?: state.durationMs
                    p to d
                }
            }
            is PlaybackSource.EmbedOnly -> {
                state.positionMs.coerceAtLeast(0L) to state.durationMs.coerceAtLeast(0L)
            }
            PlaybackSource.Unavailable -> return
        }
        if (pos <= 0L && dur <= 0L) return

        val snapshot = WatchProgress(
            movieSlug = movie.slug,
            episodeSlug = ep.slug,
            episodeName = ep.name,
            serverName = srv.serverName,
            movieName = movie.name,
            posterUrl = movie.portraitPosterUrl,
            positionMs = pos,
            durationMs = dur,
            updatedAtMs = System.currentTimeMillis()
        )
        CoroutineScope(Dispatchers.IO).launch {
            withContext(NonCancellable) {
                movieRepository.saveWatchProgress(snapshot)
            }
        }
    }

    fun release() {
        if (isReleased) return
        saveProgressNow()
        isReleased = true
        resolveJob?.cancel()
        retryJob?.cancel()
        countdownJob?.cancel()
        playerManagerInternal?.let { mgr ->
            mgr.exoPlayer.removeListener(exoListener)
            mgr.release()
        }
        playerManagerInternal = null
        sessionScope.cancel()
    }

    override fun onCleared() {
        release()
        super.onCleared()
    }

    class Factory(
        private val appContext: Context,
        private val okHttpClient: OkHttpClient,
        private val capabilities: DeviceDisplayCapabilities,
        private val movieSlug: String,
        private val initialServerIndex: Int,
        private val initialEpisodeIndex: Int,
        private val resumeFromSaved: Boolean,
        private val isTvMode: Boolean,
        private val movieRepository: MovieRepository,
        private val preferencesRepository: UserPreferencesRepository,
        private val networkMonitor: NetworkMonitor
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val prefs = kotlinx.coroutines.runBlocking { preferencesRepository.preferences.first() }
            return PlayerViewModel(
                appContext = appContext,
                okHttpClient = okHttpClient,
                capabilities = capabilities,
                movieSlug = movieSlug,
                initialServerIndex = initialServerIndex,
                initialEpisodeIndex = initialEpisodeIndex,
                resumeFromSaved = resumeFromSaved,
                isTvMode = isTvMode,
                initialPrefs = prefs,
                movieRepository = movieRepository,
                preferencesRepository = preferencesRepository,
                networkMonitor = networkMonitor
            ) as T
        }
    }
}
