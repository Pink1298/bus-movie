package com.busmovie.app.ui.player

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Build
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import coil.imageLoader
import com.busmovie.app.MainActivity
import com.busmovie.app.core.data.local.SubtitleBackgroundOpacity
import com.busmovie.app.core.data.local.SubtitleEdgeStyle
import com.busmovie.app.core.data.local.SubtitleStylePreferences
import com.busmovie.app.core.data.local.SubtitleTextColor
import com.busmovie.app.core.data.local.SubtitleTextSize
import com.busmovie.app.core.data.local.SubtitleVerticalPosition
import com.busmovie.app.core.model.PlaybackSource
import com.busmovie.app.core.platform.NetworkHealthLevel
import com.busmovie.app.core.platform.NetworkSpeedFormatter
import com.busmovie.app.ui.common.SubtitlePreviewBox
import com.busmovie.app.ui.common.formatDurationMs
import com.busmovie.app.ui.theme.BusMovieBrushes
import com.busmovie.app.ui.theme.BusMovieColors
import com.busmovie.app.ui.viewmodel.PlaybackSpeedPolicy
import com.busmovie.app.ui.viewmodel.PlayerViewModel
import kotlinx.coroutines.delay

private enum class PlayerModal {
    EPISODES, SERVERS, QUALITY, SPEED, AUDIO, SUBTITLES, SUBTITLE_STYLE
}

@Composable
fun PlayerScreen(
    viewModel: PlayerViewModel,
    isTvMode: Boolean,
    isInPipMode: Boolean,
    onPipAllowedChanged: (Boolean) -> Unit,
    onEnterPipRequested: () -> Unit,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val tracks by viewModel.trackState.collectAsState()
    val diagnostics by viewModel.diagnostics.collectAsState()

    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current

    var controlsVisible by remember { mutableStateOf(true) }
    var activeModal by remember { mutableStateOf<PlayerModal?>(null) }
    var interactionNonce by remember { mutableIntStateOf(0) }
    var embedReloadNonce by remember { mutableIntStateOf(0) }
    var webTouchPassthrough by remember { mutableStateOf(false) }
    var seekAccumMs by remember { mutableLongStateOf(0L) }
    var feedbackBannerText by remember { mutableStateOf<String?>(null) }
    var feedbackNonce by remember { mutableIntStateOf(0) }

    val embedController = remember { EmbedWebController() }
    val rootFocusRequester = remember { FocusRequester() }
    val playPauseFocusRequester = remember { FocusRequester() }
    val skipButtonFocusRequester = remember { FocusRequester() }
    val embedErrorRetryFocusRequester = remember { FocusRequester() }
    val fatalErrorRetryFocusRequester = remember { FocusRequester() }
    val nextEpisodeFocusRequester = remember { FocusRequester() }

    val isPlayableSource = state.currentSource is PlaybackSource.DirectStream ||
        state.currentSource is PlaybackSource.EmbedOnly
    val isDirectStream = state.currentSource is PlaybackSource.DirectStream

    fun showActionFeedback(message: String, resetSeekAccum: Boolean = true) {
        if (resetSeekAccum) seekAccumMs = 0L
        feedbackBannerText = message
        feedbackNonce++
    }

    fun dispatchTogglePlayPause() {
        if (state.currentSource is PlaybackSource.EmbedOnly) {
            embedController.togglePlayPause()
            viewModel.updateEmbedOptimisticSeek(togglePlaying = true)
        } else {
            viewModel.togglePlayPause()
        }
    }

    fun dispatchSeekBy(deltaMs: Long, showHudFeedback: Boolean = false) {
        if (state.currentSource is PlaybackSource.EmbedOnly) {
            embedController.seekBy((deltaMs / 1000L).toInt())
            viewModel.updateEmbedOptimisticSeek(deltaMs = deltaMs)
        } else {
            viewModel.seekBy(deltaMs)
        }
        if (showHudFeedback) {
            seekAccumMs += deltaMs
            val sec = seekAccumMs / 1000L
            val label = if (sec >= 0) "+${sec}s »" else "« ${sec}s"
            feedbackBannerText = "Tua $label"
            feedbackNonce++
        }
    }

    fun dispatchSeekTo(posMs: Long) {
        if (state.currentSource is PlaybackSource.EmbedOnly) {
            embedController.seekTo(posMs / 1000.0)
            viewModel.updateEmbedOptimisticSeek(absoluteMs = posMs)
        } else {
            viewModel.seekTo(posMs)
        }
    }

    fun dispatchSkipIntro(auto: Boolean = false) {
        val targetSec = state.introSkipSeconds
        if (targetSec <= 0) return
        if (state.currentSource is PlaybackSource.EmbedOnly) {
            embedController.skipIntro(targetSec)
            viewModel.markIntroSkipped(targetSec * 1000L)
        } else {
            viewModel.skipIntroDirectStream()
        }
        val prefix = if (auto) "Tự động bỏ qua giới thiệu" else "Đã bỏ qua giới thiệu"
        showActionFeedback("$prefix → ${formatDurationMs(targetSec * 1000L)}")
    }

    fun dispatchSkipAd() {
        if (state.currentSource is PlaybackSource.EmbedOnly) {
            embedController.skipAd()
            showActionFeedback("Đã bỏ qua quảng cáo")
        }
    }

    val canUsePip = !isTvMode &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
        isDirectStream

    LaunchedEffect(canUsePip, state.isPlaying) {
        onPipAllowedChanged(canUsePip && state.isPlaying)
    }

    // Reclaim poster bitmap RAM before WebView renderer and video hardware decoder allocate buffers.
    LaunchedEffect(Unit) {
        runCatching { context.imageLoader.memoryCache?.clear() }
    }

    // Mobile: enter landscape fullscreen while on player, restore on exit.
    DisposableEffect(isTvMode) {
        if (!isTvMode && activity != null) {
            val prev = activity.requestedOrientation
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            onDispose {
                activity.requestedOrientation = prev
            }
        } else {
            onDispose {}
        }
    }

    // Hide system bars for true fullscreen player experience + keep screen on for TV Box, restore on exit.
    DisposableEffect(activity) {
        val window = activity?.window
        if (window != null) {
            runCatching {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            }
            onDispose {
                runCatching {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    WindowCompat.getInsetsController(window, window.decorView)
                        .show(WindowInsetsCompat.Type.systemBars())
                }
            }
        } else {
            onDispose {}
        }
    }

    // Save progress and pause background playback cleanly when leaving the app (unless in PiP).
    DisposableEffect(lifecycleOwner, isInPipMode) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    viewModel.saveProgressNow()
                    if (!isInPipMode && state.currentSource is PlaybackSource.EmbedOnly) {
                        embedController.onHostPause()
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    viewModel.saveProgressNow()
                    if (!isInPipMode) {
                        viewModel.pauseForBackground()
                        embedController.pause()
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (state.currentSource is PlaybackSource.EmbedOnly) {
                        embedController.onHostResume()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Auto-hide controls while playing if no modal is open.
    LaunchedEffect(controlsVisible, state.isPlaying, activeModal, interactionNonce, isTvMode) {
        if (controlsVisible && state.isPlaying && activeModal == null && !isInPipMode) {
            delay(if (isTvMode) 5500L else 4500L)
            controlsVisible = false
        }
    }

    // Auto-clear transient remote seek/skip feedback HUD.
    LaunchedEffect(feedbackNonce) {
        if (feedbackNonce > 0) {
            delay(1800L)
            feedbackBannerText = null
            seekAccumMs = 0L
        }
    }

    // Optional hands-free intro skip when enabled in Settings.
    LaunchedEffect(state.autoSkipIntro, state.showSkipIntroButton, state.positionMs, state.episodeIndex, state.serverIndex) {
        if (state.autoSkipIntro && state.showSkipIntroButton && state.positionMs >= 1_500L && !isInPipMode) {
            dispatchSkipIntro(auto = true)
        }
    }

    // TV Back button hierarchy: modal -> controls -> exit player.
    BackHandler {
        when {
            activeModal != null -> activeModal = null
            controlsVisible && isPlayableSource -> controlsVisible = false
            else -> {
                viewModel.saveProgressNow()
                onBack()
            }
        }
    }

    LaunchedEffect(controlsVisible) {
        if (controlsVisible) {
            webTouchPassthrough = false
        }
    }

    LaunchedEffect(state.serverIndex, state.episodeIndex) {
        webTouchPassthrough = false
    }

    // Sync playback speed to embed JS player when speed or hold-2x changes
    LaunchedEffect(state.effectivePlaybackSpeed, state.currentSource) {
        if (state.currentSource is PlaybackSource.EmbedOnly) {
            embedController.setPlaybackSpeed(state.effectivePlaybackSpeed)
        }
    }

    // Ensure hold-2x boost resets if screen disposes or modal opens
    DisposableEffect(Unit) {
        onDispose { viewModel.setHoldSpeed2x(false) }
    }
    LaunchedEffect(activeModal) {
        if (activeModal != null) {
            viewModel.setHoldSpeed2x(false)
        }
    }

    val showFloatingSkip = !controlsVisible &&
        !isInPipMode &&
        isPlayableSource &&
        activeModal == null &&
        state.fatalError == null &&
        state.embedError == null &&
        (state.canSkipEmbedAd || state.showSkipIntroButton)

    LaunchedEffect(controlsVisible, activeModal, showFloatingSkip, isTvMode) {
        if (activeModal != null) return@LaunchedEffect
        if (controlsVisible && isTvMode) {
            runCatching { playPauseFocusRequester.requestFocus() }
        } else if (!controlsVisible) {
            delay(120L)
            if (isTvMode && showFloatingSkip) {
                runCatching { skipButtonFocusRequester.requestFocus() }
            } else {
                runCatching { rootFocusRequester.requestFocus() }
            }
        }
    }

    val latestKeyHandler by rememberUpdatedState<(KeyEvent) -> Boolean> { native ->
        if (native.action != KeyEvent.ACTION_DOWN) {
            false
        } else {
            val modalOpen = activeModal != null
            when (native.keyCode) {
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                    dispatchTogglePlayPause()
                    webTouchPassthrough = false
                    controlsVisible = true
                    interactionNonce++
                    true
                }
                KeyEvent.KEYCODE_MEDIA_PLAY -> {
                    if (!state.isPlaying) dispatchTogglePlayPause()
                    webTouchPassthrough = false
                    controlsVisible = true
                    interactionNonce++
                    true
                }
                KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                    if (state.isPlaying) dispatchTogglePlayPause()
                    webTouchPassthrough = false
                    controlsVisible = true
                    interactionNonce++
                    true
                }
                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                    dispatchSeekBy(30_000L, true)
                    interactionNonce++
                    true
                }
                KeyEvent.KEYCODE_MEDIA_REWIND -> {
                    dispatchSeekBy(-30_000L, true)
                    interactionNonce++
                    true
                }
                KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_CHANNEL_UP -> {
                    if (!modalOpen && state.hasNextEpisode) {
                        viewModel.playNextEpisode()
                        showActionFeedback("Chuyển tập tiếp theo", true)
                        interactionNonce++
                        true
                    } else false
                }
                KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                    if (!modalOpen && state.hasPreviousEpisode) {
                        viewModel.playPreviousEpisode()
                        showActionFeedback("Chuyển tập trước", true)
                        interactionNonce++
                        true
                    } else false
                }
                KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_INFO -> {
                    if (!modalOpen) {
                        webTouchPassthrough = false
                        controlsVisible = !controlsVisible
                        interactionNonce++
                        true
                    } else false
                }
                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    if (!controlsVisible && !modalOpen) {
                        dispatchSeekBy(10_000L, true)
                        interactionNonce++
                        true
                    } else false
                }
                KeyEvent.KEYCODE_DPAD_LEFT -> {
                    if (!controlsVisible && !modalOpen) {
                        dispatchSeekBy(-10_000L, true)
                        interactionNonce++
                        true
                    } else false
                }
                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_ENTER -> {
                    if (!controlsVisible && !modalOpen) {
                        when {
                            state.canSkipEmbedAd -> dispatchSkipAd()
                            state.showSkipIntroButton -> dispatchSkipIntro(false)
                            else -> {
                                webTouchPassthrough = false
                                controlsVisible = true
                            }
                        }
                        interactionNonce++
                        true
                    } else false
                }
                KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_DPAD_DOWN -> {
                    if (!controlsVisible && !modalOpen) {
                        webTouchPassthrough = false
                        controlsVisible = true
                        interactionNonce++
                        true
                    } else false
                }
                else -> false
            }
        }
    }

    // Activity-level remote key hook ensures D-pad/OK/Menu/Media/CH keys always work cleanly on TV Box
    // even when WebView or overlay transitions temporarily detach Compose focus.
    DisposableEffect(activity) {
        val mainActivity = activity as? MainActivity
        mainActivity?.setPlayerKeyHandler { latestKeyHandler(it) }
        onDispose {
            mainActivity?.setPlayerKeyHandler(null)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocusRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                val native = keyEvent.nativeKeyEvent
                if (native.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                interactionNonce++

                when (native.keyCode) {
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                        dispatchTogglePlayPause()
                        controlsVisible = true
                        true
                    }
                    KeyEvent.KEYCODE_MEDIA_PLAY -> {
                        if (!state.isPlaying) dispatchTogglePlayPause()
                        controlsVisible = true
                        true
                    }
                    KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                        if (state.isPlaying) dispatchTogglePlayPause()
                        controlsVisible = true
                        true
                    }
                    KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                        dispatchSeekBy(30_000L, showHudFeedback = true)
                        true
                    }
                    KeyEvent.KEYCODE_MEDIA_REWIND -> {
                        dispatchSeekBy(-30_000L, showHudFeedback = true)
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (!controlsVisible && activeModal == null) {
                            dispatchSeekBy(10_000L, showHudFeedback = true)
                            true
                        } else false
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (!controlsVisible && activeModal == null) {
                            dispatchSeekBy(-10_000L, showHudFeedback = true)
                            true
                        } else false
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        if (!controlsVisible && activeModal == null) {
                            when {
                                state.canSkipEmbedAd -> dispatchSkipAd()
                                state.showSkipIntroButton -> dispatchSkipIntro()
                                else -> controlsVisible = true
                            }
                            true
                        } else false
                    }
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (!controlsVisible && activeModal == null) {
                            controlsVisible = true
                            true
                        } else false
                    }
                    else -> false
                }
            }
    ) {
        when (val source = state.currentSource) {
            is PlaybackSource.DirectStream -> {
                val exo = viewModel.getExoPlayerOrNull()
                val subtitleStyle = state.subtitleStyle
                if (exo != null) {
                    AndroidView(
                        factory = { ctx ->
                            createConfiguredPlayerView(ctx, exo, subtitleStyle)
                        },
                        update = { pv ->
                            if (pv.player !== exo) {
                                pv.player = exo
                            }
                            applySubtitleStyle(pv, subtitleStyle)
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            is PlaybackSource.EmbedOnly -> {
                LaunchedEffect(state.embedStepDownNonce) {
                    if (state.embedStepDownNonce > 0) {
                        embedController.stepDownQuality()
                    }
                }

                EmbedWebPlayer(
                    embedUrl = source.embedUrl,
                    reloadNonce = embedReloadNonce + state.embedReloadTrigger,
                    resumePositionMs = state.embedResumePositionMs,
                    controller = embedController,
                    maxQualityHeight = state.effectiveEmbedMaxHeight,
                    onStateUpdate = { embedState ->
                        viewModel.onEmbedPlaybackState(embedState)
                    },
                    onError = { errMsg ->
                        viewModel.onEmbedError(errMsg)
                    }
                )

                state.embedError?.let { err ->
                    LaunchedEffect(err, isTvMode) {
                        if (isTvMode) runCatching { embedErrorRetryFocusRequester.requestFocus() }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.82f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Text(
                                "Không thể tải nguồn phát ($err). Vui lòng thử lại hoặc đổi server.",
                                color = BusMovieColors.TextPrimary,
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = {
                                        viewModel.onEmbedError(null)
                                        embedReloadNonce++
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = BusMovieColors.Primary,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier.focusRequester(embedErrorRetryFocusRequester)
                                ) { Text("Thử tải lại") }
                                OutlinedButton(
                                    onClick = {
                                        val launched = runCatching {
                                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(source.embedUrl))
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            context.startActivity(intent)
                                        }.isSuccess
                                        if (!launched) {
                                            showActionFeedback("Thiết bị chưa cài trình duyệt web")
                                        }
                                    },
                                    border = BorderStroke(1.dp, BusMovieColors.BrandCyan),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = BusMovieColors.SurfaceElevated,
                                        contentColor = BusMovieColors.BrandCyan
                                    )
                                ) {
                                    Text("Mở trình duyệt")
                                }
                                OutlinedButton(
                                    onClick = { activeModal = PlayerModal.SERVERS },
                                    border = BorderStroke(1.dp, BusMovieColors.Outline),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = BusMovieColors.SurfaceElevated,
                                        contentColor = BusMovieColors.TextPrimary
                                    )
                                ) {
                                    Text("Đổi server")
                                }
                                OutlinedButton(
                                    onClick = {
                                        viewModel.saveProgressNow()
                                        onBack()
                                    },
                                    border = BorderStroke(1.dp, BusMovieColors.Outline),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = BusMovieColors.SurfaceElevated,
                                        contentColor = BusMovieColors.TextPrimary
                                    )
                                ) { Text("Quay lại") }
                            }
                        }
                    }
                }
            }

            PlaybackSource.Unavailable -> {
                if (!state.isLoadingMovie && !state.isResolvingStream) {
                    SourceNoticeView(
                        title = "Tập phim chưa có nguồn phát",
                        description = "Tập này hiện chưa có liên kết phát từ API VSMOV. Bạn có thể chọn tập khác hoặc đổi server.",
                        primaryActionLabel = "Chọn tập / Server",
                        onPrimaryAction = { activeModal = PlayerModal.EPISODES },
                        onBack = {
                            viewModel.saveProgressNow()
                            onBack()
                        }
                    )
                }
            }
        }

        if (state.isLoadingMovie || state.isResolvingStream || (state.isBuffering && isPlayableSource)) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(color = BusMovieColors.BrandCyan)
                if (!state.isLoadingMovie && !state.isResolvingStream && state.isBuffering && !isInPipMode) {
                    Surface(
                        color = BusMovieColors.GlassSurface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, BusMovieColors.Outline)
                    ) {
                        Text(
                            text = "Đang đệm · ${NetworkSpeedFormatter.formatBytesPerSec(state.liveDownloadBytesPerSec)}",
                            color = BusMovieColors.TextPrimary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // Unified touch/mouse gesture layer above Video (and behind Controls/Modals):
        // - Single tap: toggle controls HUD
        // - Quick double tap (left/right): seek ±10s; center: toggle play/pause
        // - Double tap & hold: 2x speed while held, restore on release (YouTube style)
        if (!isInPipMode &&
            isPlayableSource &&
            activeModal == null &&
            state.fatalError == null &&
            state.embedError == null
        ) {
            if (!webTouchPassthrough) {
                val latestSingleTap by rememberUpdatedState {
                    controlsVisible = !controlsVisible
                    interactionNonce++
                }
                val latestQuickDoubleTap by rememberUpdatedState { pos: Offset, viewSize: IntSize ->
                    val w = viewSize.width.coerceAtLeast(1)
                    when {
                        pos.x < w * 0.4f -> dispatchSeekBy(-10_000L, showHudFeedback = true)
                        pos.x > w * 0.6f -> dispatchSeekBy(10_000L, showHudFeedback = true)
                        else -> dispatchTogglePlayPause()
                    }
                    interactionNonce++
                }
                val latestHold2xStart by rememberUpdatedState {
                    controlsVisible = false
                    viewModel.setHoldSpeed2x(true)
                    interactionNonce++
                }
                val latestHold2xEnd by rememberUpdatedState {
                    viewModel.setHoldSpeed2x(false)
                    interactionNonce++
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectYoutubeTouchGestures(
                                onSingleTap = { latestSingleTap() },
                                onQuickDoubleTap = { pos, size -> latestQuickDoubleTap(pos, size) },
                                onHold2xStart = { latestHold2xStart() },
                                onHold2xEnd = { latestHold2xEnd() }
                            )
                        }
                )
            } else {
                Surface(
                    onClick = {
                        webTouchPassthrough = false
                        controlsVisible = true
                        interactionNonce++
                    },
                    shape = RoundedCornerShape(20.dp),
                    color = BusMovieColors.GlassSurface,
                    border = BorderStroke(1.dp, BusMovieColors.Outline),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = null, tint = BusMovieColors.BrandCyan, modifier = Modifier.size(16.dp))
                        Text("Hiện menu", color = BusMovieColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Status / Failover banner
        state.statusBanner?.let { banner ->
            if (!isInPipMode) {
                Surface(
                    color = BusMovieColors.SurfaceElevated.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = if (isTvMode) 28.dp else 18.dp, start = 32.dp, end = 32.dp)
                ) {
                    Text(
                        text = banner,
                        color = BusMovieColors.AccentGold,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }

        // Transient remote seek / skip HUD feedback
        if (state.isHoldSpeed2x && !isInPipMode) {
            Surface(
                color = BusMovieColors.GlassSurface,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.5.dp, BusMovieColors.BrandCyan),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = if (isTvMode) 30.dp else 20.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FastForward,
                        contentDescription = null,
                        tint = BusMovieColors.BrandCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Tốc độ 2x",
                        color = Color.White,
                        fontSize = if (isTvMode) 15.sp else 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        } else {
            feedbackBannerText?.let { feedback ->
                if (!isInPipMode) {
                    Surface(
                        color = BusMovieColors.GlassSurface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, BusMovieColors.BrandCyan.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(
                                top = if (state.statusBanner != null) {
                                    if (isTvMode) 74.dp else 64.dp
                                } else {
                                    if (isTvMode) 28.dp else 18.dp
                                }
                            )
                    ) {
                        Text(
                            text = feedback,
                            color = Color.White,
                            fontSize = if (isTvMode) 15.sp else 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                        )
                    }
                }
            }
        }

        // Floating D-pad & touch Skip Ad / Skip Intro button (works even while player menu is hidden)
        if (showFloatingSkip) {
            val isAd = state.canSkipEmbedAd
            val labelText = if (isAd) {
                state.embedAdSkipLabel ?: "Bỏ qua quảng cáo"
            } else {
                "Bỏ qua giới thiệu (${formatDurationMs(state.introSkipSeconds * 1000L)})"
            }
            var skipFocused by remember { mutableStateOf(false) }
            Surface(
                onClick = {
                    if (isAd) dispatchSkipAd() else dispatchSkipIntro()
                    interactionNonce++
                },
                shape = RoundedCornerShape(12.dp),
                color = if (skipFocused) BusMovieColors.Primary else BusMovieColors.GlassSurface,
                border = BorderStroke(
                    width = if (skipFocused) 2.5.dp else 1.5.dp,
                    color = if (skipFocused) BusMovieColors.FocusBorder else BusMovieColors.BrandCyan
                ),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(
                        end = if (isTvMode) 44.dp else 20.dp,
                        bottom = if (isTvMode) 40.dp else 24.dp
                    )
                    .focusRequester(skipButtonFocusRequester)
                    .onFocusChanged { skipFocused = it.isFocused }
            ) {
                Row(
                    modifier = Modifier.padding(
                        horizontal = if (isTvMode) 18.dp else 14.dp,
                        vertical = if (isTvMode) 12.dp else 9.dp
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FastForward,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(if (isTvMode) 20.dp else 18.dp)
                    )
                    Text(
                        text = labelText,
                        color = Color.White,
                        fontSize = if (isTvMode) 15.sp else 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (isTvMode) {
                        Box(
                            modifier = Modifier
                                .background(Color.White.copy(alpha = 0.20f), RoundedCornerShape(5.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "OK",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }

        // Fatal error panel
        state.fatalError?.let { err ->
            LaunchedEffect(err, isTvMode) {
                if (isTvMode) runCatching { fatalErrorRetryFocusRequester.requestFocus() }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.78f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Text(err, color = BusMovieColors.TextPrimary, style = MaterialTheme.typography.bodyLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = { viewModel.retryManual() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BusMovieColors.Primary,
                                contentColor = Color.White
                            ),
                            modifier = Modifier.focusRequester(fatalErrorRetryFocusRequester)
                        ) { Text("Thử lại") }
                        OutlinedButton(
                            onClick = { activeModal = PlayerModal.SERVERS },
                            border = BorderStroke(1.dp, BusMovieColors.Outline),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = BusMovieColors.SurfaceElevated,
                                contentColor = BusMovieColors.TextPrimary
                            )
                        ) {
                            Text("Đổi server")
                        }
                        OutlinedButton(
                            onClick = {
                                viewModel.saveProgressNow()
                                onBack()
                            },
                            border = BorderStroke(1.dp, BusMovieColors.Outline),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = BusMovieColors.SurfaceElevated,
                                contentColor = BusMovieColors.TextPrimary
                            )
                        ) { Text("Quay lại") }
                    }
                }
            }
        }

        // Auto-next countdown bar
        state.nextEpisodeCountdownSec?.let { sec ->
            if (!isInPipMode) {
                LaunchedEffect(isTvMode) {
                    if (isTvMode) runCatching { nextEpisodeFocusRequester.requestFocus() }
                }
                Surface(
                    color = BusMovieColors.Surface.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(if (isTvMode) 40.dp else 24.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            "Chuyển tập tiếp theo sau ${sec}s",
                            color = BusMovieColors.TextPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Button(
                            onClick = { viewModel.playNextEpisode() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BusMovieColors.Primary,
                                contentColor = Color.White
                            ),
                            modifier = Modifier.focusRequester(nextEpisodeFocusRequester)
                        ) { Text("Phát ngay") }
                        OutlinedButton(
                            onClick = { viewModel.cancelAutoNextCountdown() },
                            border = BorderStroke(1.dp, BusMovieColors.Outline),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = BusMovieColors.SurfaceElevated,
                                contentColor = BusMovieColors.TextPrimary
                            )
                        ) {
                            Text("Hủy")
                        }
                    }
                }
            }
        }

        // Player Controls Overlay
        AnimatedVisibility(
            visible = controlsVisible && !isInPipMode && isPlayableSource && state.fatalError == null && state.embedError == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .align(Alignment.TopCenter)
                        .background(BusMovieBrushes.PlayerTopScrim)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .align(Alignment.BottomCenter)
                        .background(BusMovieBrushes.PlayerBottomScrim)
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            horizontal = if (isTvMode) 40.dp else 24.dp,
                            vertical = if (isTvMode) 28.dp else 18.dp
                        )
                ) {
                    // Top bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            FocusableIconBtn(
                                onClick = {
                                    interactionNonce++
                                    viewModel.saveProgressNow()
                                    onBack()
                                },
                                icon = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Quay lại"
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = state.movie?.name.orEmpty(),
                                    color = BusMovieColors.TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = if (isTvMode) 19.sp else 16.sp
                                )
                                val speedBadge = state.liveDownloadBytesPerSec
                                    .takeIf { it > 0L }
                                    ?.let { NetworkSpeedFormatter.formatBytesPerSec(it) }
                                val bufferBadge = (state.bufferedAheadMs / 1000L)
                                    .takeIf { it >= 1L }
                                    ?.let { "Đệm ${it}s" }
                                val netBadge = if (state.networkState.isConnected) {
                                    "${state.networkState.transport.label} (${state.networkHealth.label})"
                                } else {
                                    state.networkState.transport.label
                                }
                                val resBadge = when {
                                    isDirectStream && diagnostics.streamHeight > 0 -> "${diagnostics.streamHeight}p"
                                    !isDirectStream && state.embedVideoHeight > 0 -> "${state.embedVideoHeight}p"
                                    else -> null
                                }
                                val subtitleColor = when (state.networkHealth) {
                                    NetworkHealthLevel.GOOD -> BusMovieColors.BrandCyan
                                    NetworkHealthLevel.MODERATE -> BusMovieColors.AccentGold
                                    NetworkHealthLevel.SLOW, NetworkHealthLevel.OFFLINE -> BusMovieColors.ErrorRed
                                }
                                Text(
                                    text = listOfNotNull(
                                        state.currentEpisode?.name,
                                        state.currentServer?.serverName,
                                        resBadge,
                                        state.effectivePlaybackSpeed
                                            .takeIf { it != PlaybackSpeedPolicy.NORMAL_SPEED }
                                            ?.let { PlaybackSpeedPolicy.formatLabel(it) },
                                        speedBadge,
                                        bufferBadge,
                                        netBadge
                                    ).joinToString(" · "),
                                    color = subtitleColor,
                                    fontSize = 13.sp
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (canUsePip) {
                                FocusableIconBtn(
                                    onClick = {
                                        interactionNonce++
                                        onEnterPipRequested()
                                    },
                                    icon = Icons.Default.PictureInPictureAlt,
                                    contentDescription = "Picture-in-Picture"
                                )
                            }
                            if (!isDirectStream) {
                                FocusableIconBtn(
                                    onClick = {
                                        interactionNonce++
                                        embedReloadNonce++
                                    },
                                    icon = Icons.Default.Refresh,
                                    contentDescription = "Tải lại nguồn phát"
                                )
                            }
                        }
                    }

                    // Center playback buttons
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(28.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FocusableIconBtn(
                            onClick = {
                                interactionNonce++
                                dispatchSeekBy(-10_000L)
                            },
                            icon = Icons.Default.Replay10,
                            contentDescription = "Tua lùi 10 giây",
                            iconSize = 32,
                            containerColor = BusMovieColors.GlassSurface
                        )
                        FocusableIconBtn(
                            onClick = {
                                interactionNonce++
                                dispatchTogglePlayPause()
                            },
                            icon = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (state.isPlaying) "Tạm dừng" else "Phát",
                            iconSize = 42,
                            containerColor = BusMovieColors.Primary.copy(alpha = 0.90f),
                            modifier = Modifier.focusRequester(playPauseFocusRequester)
                        )
                        FocusableIconBtn(
                            onClick = {
                                interactionNonce++
                                dispatchSeekBy(10_000L)
                            },
                            icon = Icons.Default.Forward10,
                            contentDescription = "Tua tới 10 giây",
                            iconSize = 32,
                            containerColor = BusMovieColors.GlassSurface
                        )
                    }

                // Bottom seekbar & track/episode controls
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                ) {
                    val dur = state.durationMs.coerceAtLeast(1L)
                    if (isTvMode) {
                        TvSeekBar(
                            positionMs = state.positionMs,
                            durationMs = dur,
                            onSeekBy = { deltaMs ->
                                interactionNonce++
                                dispatchSeekBy(deltaMs, showHudFeedback = true)
                            },
                            onSeekTo = { posMs ->
                                interactionNonce++
                                dispatchSeekTo(posMs)
                            },
                            onTogglePlayPause = {
                                interactionNonce++
                                dispatchTogglePlayPause()
                            }
                        )
                    } else {
                        Slider(
                            value = state.positionMs.coerceIn(0L, dur).toFloat(),
                            onValueChange = {
                                interactionNonce++
                                dispatchSeekTo(it.toLong())
                            },
                            valueRange = 0f..dur.toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = BusMovieColors.BrandCyan,
                                activeTrackColor = BusMovieColors.BrandCyan,
                                inactiveTrackColor = BusMovieColors.Outline
                            )
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${formatDurationMs(state.positionMs)} / ${formatDurationMs(state.durationMs)}",
                            color = BusMovieColors.TextPrimary,
                            style = MaterialTheme.typography.labelMedium
                        )
                        Spacer(Modifier.width(12.dp))

                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                            if (state.canSkipEmbedAd) {
                                ControlPillButton(
                                    icon = Icons.Default.FastForward,
                                    label = state.embedAdSkipLabel ?: "Bỏ qua QC",
                                    highlighted = true,
                                    onClick = {
                                        interactionNonce++
                                        dispatchSkipAd()
                                    }
                                )
                            } else if (state.showSkipIntroButton) {
                                ControlPillButton(
                                    icon = Icons.Default.FastForward,
                                    label = "Bỏ qua giới thiệu",
                                    highlighted = true,
                                    onClick = {
                                        interactionNonce++
                                        dispatchSkipIntro()
                                    }
                                )
                            }
                            if (isDirectStream) {
                                val selectedOpt = tracks.qualities.firstOrNull { it.id == tracks.selectedQualityId }
                                val qualityPillText = if (selectedOpt?.isAuto != false && diagnostics.streamHeight > 0) {
                                    "Tự động (${diagnostics.streamHeight}p)"
                                } else {
                                    (selectedOpt?.label ?: "Tự động").substringBefore(" ·")
                                }
                                ControlPillButton(
                                    icon = Icons.Default.HighQuality,
                                    label = qualityPillText,
                                    onClick = {
                                        interactionNonce++
                                        activeModal = PlayerModal.QUALITY
                                    }
                                )
                                if (tracks.audioTracks.size > 1) {
                                    ControlPillButton(
                                        icon = Icons.Default.Audiotrack,
                                        label = "Âm thanh",
                                        onClick = {
                                            interactionNonce++
                                            activeModal = PlayerModal.AUDIO
                                        }
                                    )
                                }
                                ControlPillButton(
                                    icon = Icons.Default.Subtitles,
                                    label = "Phụ đề",
                                    onClick = {
                                        interactionNonce++
                                        activeModal = PlayerModal.SUBTITLES
                                    }
                                )
                            } else {
                                if (state.embedQualities.size > 1) {
                                    val activeLevel = state.embedQualities.firstOrNull { it.index == state.embedCurrentQualityIndex }
                                    val qLabel = when {
                                        activeLevel == null -> if (state.embedVideoHeight > 0) "${state.embedVideoHeight}p" else "Chất lượng"
                                        activeLevel.height <= 0 && state.embedVideoHeight > 0 -> "${activeLevel.label} (${state.embedVideoHeight}p)"
                                        else -> activeLevel.label
                                    }
                                    ControlPillButton(
                                        icon = Icons.Default.HighQuality,
                                        label = qLabel,
                                        onClick = {
                                            interactionNonce++
                                            activeModal = PlayerModal.QUALITY
                                        }
                                    )
                                }
                                ControlPillButton(
                                    icon = Icons.Default.Refresh,
                                    label = "Tải lại",
                                    onClick = {
                                        interactionNonce++
                                        embedReloadNonce++
                                    }
                                )
                                if (!isTvMode) {
                                    ControlPillButton(
                                        icon = Icons.Default.TouchApp,
                                        label = "Chạm web",
                                        onClick = {
                                            webTouchPassthrough = true
                                            controlsVisible = false
                                        }
                                    )
                                }
                            }
                            ControlPillButton(
                                icon = Icons.Default.Speed,
                                label = if (state.playbackSpeed == PlaybackSpeedPolicy.NORMAL_SPEED) {
                                    "Tốc độ"
                                } else {
                                    PlaybackSpeedPolicy.formatLabel(state.playbackSpeed)
                                },
                                highlighted = state.playbackSpeed != PlaybackSpeedPolicy.NORMAL_SPEED,
                                onClick = {
                                    interactionNonce++
                                    activeModal = PlayerModal.SPEED
                                }
                            )
                            ControlPillButton(
                                icon = Icons.Default.Dns,
                                label = "Server",
                                onClick = {
                                    interactionNonce++
                                    activeModal = PlayerModal.SERVERS
                                }
                            )
                            ControlPillButton(
                                icon = Icons.AutoMirrored.Filled.List,
                                label = "Tập",
                                onClick = {
                                    interactionNonce++
                                    activeModal = PlayerModal.EPISODES
                                }
                            )
                            if (state.hasNextEpisode) {
                                ControlPillButton(
                                    icon = Icons.Default.SkipNext,
                                    label = "Tập tiếp",
                                    onClick = {
                                        interactionNonce++
                                        viewModel.playNextEpisode()
                                    }
                                )
                            }
                        }
                        }
                    }
                    if (isTvMode) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "OK: Phát/Chọn · ◀▶: Tua 10s · CH+/−: Đổi tập · Back: Ẩn/Thoát",
                            color = BusMovieColors.TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
                }
            }
        }
    }

    activeModal?.let { modal ->
        androidx.compose.runtime.key(modal) {
            PlayerSelectionDialog(
                modal = modal,
                viewModel = viewModel,
                onEmbedQualitySelected = { index ->
                    embedController.selectQuality(index)
                    viewModel.onEmbedManualQualitySelected(index)
                },
                onOpenSubtitleStyle = { activeModal = PlayerModal.SUBTITLE_STYLE },
                onDismiss = { activeModal = null }
            )
        }
    }
}

@Composable
private fun FocusableIconBtn(
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color = BusMovieColors.TextPrimary,
    iconSize: Int = 26,
    containerColor: Color = Color.Transparent,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (focused) BusMovieColors.SurfaceFocus else containerColor,
        border = if (focused) BorderStroke(2.dp, BusMovieColors.FocusBorder) else null,
        modifier = modifier.onFocusChanged { focused = it.isFocused }
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier
                .padding(10.dp)
                .size(iconSize.dp)
        )
    }
}

@Composable
private fun TvSeekBar(
    positionMs: Long,
    durationMs: Long,
    onSeekBy: (Long) -> Unit,
    onSeekTo: (Long) -> Unit,
    onTogglePlayPause: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    var barWidthPx by remember { mutableIntStateOf(1) }
    val safeDur = durationMs.coerceAtLeast(1L)
    val fraction = (positionMs.coerceIn(0L, safeDur).toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)
    val density = LocalDensity.current
    val trackHeight = if (focused) 10.dp else 6.dp
    val thumbDiameter = if (focused) 18.dp else 12.dp
    val thumbPx = with(density) { thumbDiameter.toPx() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .onPreviewKeyEvent { ev ->
                val native = ev.nativeKeyEvent
                if (native.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                when (native.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        onSeekBy(-10_000L)
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        onSeekBy(10_000L)
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        onTogglePlayPause()
                        true
                    }
                    else -> false
                }
            }
            .onSizeChanged { barWidthPx = it.width.coerceAtLeast(1) }
            .pointerInput(safeDur) {
                detectTapGestures { offset ->
                    val ratio = (offset.x / barWidthPx.toFloat()).coerceIn(0f, 1f)
                    onSeekTo((ratio * safeDur).toLong())
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .clip(RoundedCornerShape(5.dp))
                .background(BusMovieColors.Outline)
                .then(
                    if (focused) {
                        Modifier.border(1.5.dp, BusMovieColors.FocusBorder, RoundedCornerShape(5.dp))
                    } else Modifier
                )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .background(BusMovieColors.BrandCyan)
            )
        }
        val offsetX = ((barWidthPx - thumbPx) * fraction).toInt().coerceAtLeast(0)
        Box(
            modifier = Modifier
                .offset { IntOffset(offsetX, 0) }
                .size(thumbDiameter)
                .background(
                    color = if (focused) Color.White else BusMovieColors.BrandCyan,
                    shape = CircleShape
                )
                .then(
                    if (focused) Modifier.border(2.dp, BusMovieColors.BrandCyan, CircleShape) else Modifier
                )
        )
    }
}

@Composable
private fun ControlPillButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = when {
            focused -> BusMovieColors.Primary
            highlighted -> BusMovieColors.Primary.copy(alpha = 0.85f)
            else -> BusMovieColors.SurfaceElevated.copy(alpha = 0.9f)
        },
        border = when {
            focused -> BorderStroke(2.dp, BusMovieColors.FocusBorder)
            highlighted -> BorderStroke(1.dp, BusMovieColors.BrandCyan)
            else -> null
        },
        modifier = Modifier.onFocusChanged { focused = it.isFocused }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = BusMovieColors.TextPrimary, modifier = Modifier.size(16.dp))
            Text(label, color = BusMovieColors.TextPrimary, fontSize = 12.sp)
        }
    }
}

@Composable
private fun SourceNoticeView(
    title: String,
    description: String,
    primaryActionLabel: String,
    onPrimaryAction: () -> Unit,
    onBack: () -> Unit
) {
    val primaryFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { primaryFocus.requestFocus() }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BusMovieColors.Background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .padding(28.dp)
                .width(520.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(title, color = BusMovieColors.AccentGold, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(description, color = BusMovieColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onPrimaryAction,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BusMovieColors.Primary,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.focusRequester(primaryFocus)
                ) { Text(primaryActionLabel) }
                OutlinedButton(
                    onClick = onBack,
                    border = BorderStroke(1.dp, BusMovieColors.Outline),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = BusMovieColors.SurfaceElevated,
                        contentColor = BusMovieColors.TextPrimary
                    )
                ) { Text("Quay lại") }
            }
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private fun createConfiguredPlayerView(
    context: android.content.Context,
    exoPlayer: androidx.media3.exoplayer.ExoPlayer,
    subtitleStyle: SubtitleStylePreferences
): PlayerView = PlayerView(context).apply {
    useController = false
    keepScreenOn = true
    player = exoPlayer
    subtitleView?.addOnLayoutChangeListener { view, _, top, _, bottom, _, oldTop, _, oldBottom ->
        if ((bottom - top) != (oldBottom - oldTop)) {
            val pos = view.tag as? SubtitleVerticalPosition
            if (pos != null) {
                applySubtitleVerticalPadding(this, pos)
            }
        }
    }
    applySubtitleStyle(this, subtitleStyle)
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private fun applySubtitleStyle(playerView: PlayerView, style: SubtitleStylePreferences) {
    val subtitleView = playerView.subtitleView ?: return
    val edgeType = when (style.edgeStyle) {
        SubtitleEdgeStyle.DROP_SHADOW -> CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
        SubtitleEdgeStyle.OUTLINE -> CaptionStyleCompat.EDGE_TYPE_OUTLINE
        SubtitleEdgeStyle.NONE -> CaptionStyleCompat.EDGE_TYPE_NONE
    }
    subtitleView.setApplyEmbeddedStyles(false)
    subtitleView.setApplyEmbeddedFontSizes(false)
    subtitleView.setStyle(
        CaptionStyleCompat(
            style.textColor.argb,
            style.backgroundOpacity.argb,
            android.graphics.Color.TRANSPARENT,
            edgeType,
            android.graphics.Color.BLACK,
            null
        )
    )
    subtitleView.setFractionalTextSize(
        SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * style.textSize.scale,
        true
    )
    subtitleView.setBottomPaddingFraction(0f)
    subtitleView.tag = style.verticalPosition
    applySubtitleVerticalPadding(playerView, style.verticalPosition)
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private fun applySubtitleVerticalPadding(playerView: PlayerView, position: SubtitleVerticalPosition) {
    val subtitleView = playerView.subtitleView ?: return
    val viewportH = subtitleView.height.takeIf { it > 0 } ?: playerView.height
    val bottomPadPx = position.computeBottomPaddingPx(viewportH)
    val inner = subtitleView.getChildAt(0)
    if (inner != null) {
        inner.setPadding(inner.paddingLeft, inner.paddingTop, inner.paddingRight, bottomPadPx)
        inner.invalidate()
    } else {
        subtitleView.setPadding(subtitleView.paddingLeft, subtitleView.paddingTop, subtitleView.paddingRight, bottomPadPx)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlayerSelectionDialog(
    modal: PlayerModal,
    viewModel: PlayerViewModel,
    onEmbedQualitySelected: (Int) -> Unit,
    onOpenSubtitleStyle: () -> Unit,
    onDismiss: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val tracks by viewModel.trackState.collectAsState()
    val firstFocus = remember { FocusRequester() }
    val selectedIndex = when (modal) {
        PlayerModal.QUALITY -> if (state.currentSource is PlaybackSource.DirectStream) {
            tracks.qualities.indexOfFirst { it.id == tracks.selectedQualityId }.coerceAtLeast(0)
        } else {
            state.embedQualities.indexOfFirst { it.index == state.embedCurrentQualityIndex }.coerceAtLeast(0)
        }
        PlayerModal.SPEED -> PlaybackSpeedPolicy.PRESETS.indexOfFirst {
            it == PlaybackSpeedPolicy.normalize(state.playbackSpeed)
        }.coerceAtLeast(1)
        PlayerModal.AUDIO -> tracks.audioTracks.indexOfFirst { it.isSelected }.coerceAtLeast(0)
        PlayerModal.SUBTITLES -> tracks.subtitleTracks.indexOfFirst { it.isSelected }.coerceAtLeast(0)
        PlayerModal.SUBTITLE_STYLE -> 0
        PlayerModal.SERVERS -> state.serverIndex.coerceAtLeast(0)
        PlayerModal.EPISODES -> state.episodeIndex.coerceAtLeast(0)
    }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = if (modal == PlayerModal.SPEED || modal == PlayerModal.SUBTITLE_STYLE) 0 else selectedIndex
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = modal != PlayerModal.SUBTITLE_STYLE
        )
    ) {
        Surface(
            color = BusMovieColors.Surface,
            shape = RoundedCornerShape(14.dp),
            modifier = if (modal == PlayerModal.SUBTITLE_STYLE) {
                Modifier
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .fillMaxWidth(0.76f)
                    .widthIn(max = 560.dp)
                    .heightIn(max = 380.dp)
            } else {
                Modifier.fillMaxWidth()
            }
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val title = when (modal) {
                    PlayerModal.QUALITY -> "Chọn chất lượng"
                    PlayerModal.SPEED -> "Tốc độ phát"
                    PlayerModal.AUDIO -> "Chọn âm thanh"
                    PlayerModal.SUBTITLES -> "Chọn phụ đề"
                    PlayerModal.SUBTITLE_STYLE -> "Tùy chỉnh phụ đề"
                    PlayerModal.SERVERS -> "Chọn server phát"
                    PlayerModal.EPISODES -> "Chọn tập phim"
                }
                Text(title, color = BusMovieColors.TextPrimary, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                if (modal == PlayerModal.SUBTITLE_STYLE) {
                    SubtitlePreviewBox(style = state.subtitleStyle, height = 68.dp)
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .heightIn(max = 300.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(if (modal == PlayerModal.SUBTITLE_STYLE) 10.dp else 6.dp)
                ) {
                    when (modal) {
                        PlayerModal.QUALITY -> {
                            if (state.currentSource is PlaybackSource.DirectStream) {
                                items(tracks.qualities.size) { idx ->
                                    val q = tracks.qualities[idx]
                                    ModalOptionRow(
                                        label = q.label,
                                        selected = q.id == tracks.selectedQualityId,
                                        modifier = if (idx == selectedIndex) Modifier.focusRequester(firstFocus) else Modifier,
                                        onClick = {
                                            viewModel.selectQuality(q)
                                            onDismiss()
                                        }
                                    )
                                }
                            } else {
                                items(state.embedQualities.size) { idx ->
                                    val q = state.embedQualities[idx]
                                    ModalOptionRow(
                                        label = q.label,
                                        selected = q.index == state.embedCurrentQualityIndex,
                                        modifier = if (idx == selectedIndex) Modifier.focusRequester(firstFocus) else Modifier,
                                        onClick = {
                                            onEmbedQualitySelected(q.index)
                                            onDismiss()
                                        }
                                    )
                                }
                            }
                        }

                        PlayerModal.SPEED -> {
                            items(PlaybackSpeedPolicy.PRESETS.size) { idx ->
                                val spd = PlaybackSpeedPolicy.PRESETS[idx]
                                val isCurrent = PlaybackSpeedPolicy.normalize(state.playbackSpeed) == spd
                                ModalOptionRow(
                                    label = PlaybackSpeedPolicy.formatOptionLabel(spd),
                                    selected = isCurrent,
                                    modifier = if (idx == selectedIndex) Modifier.focusRequester(firstFocus) else Modifier,
                                    onClick = {
                                        viewModel.setPlaybackSpeed(spd)
                                        onDismiss()
                                    }
                                )
                            }
                        }

                        PlayerModal.AUDIO -> {
                            items(tracks.audioTracks.size) { idx ->
                                val a = tracks.audioTracks[idx]
                                ModalOptionRow(
                                    label = a.label,
                                    selected = a.isSelected,
                                    modifier = if (idx == selectedIndex) Modifier.focusRequester(firstFocus) else Modifier,
                                    onClick = {
                                        viewModel.selectAudio(a)
                                        onDismiss()
                                    }
                                )
                            }
                        }

                        PlayerModal.SUBTITLES -> {
                            items(tracks.subtitleTracks.size) { idx ->
                                val s = tracks.subtitleTracks[idx]
                                ModalOptionRow(
                                    label = s.label,
                                    selected = s.isSelected,
                                    modifier = if (idx == selectedIndex) Modifier.focusRequester(firstFocus) else Modifier,
                                    onClick = {
                                        viewModel.selectSubtitle(s)
                                        onDismiss()
                                    }
                                )
                            }
                            if (tracks.subtitleTracks.size <= 1) {
                                item {
                                    Text(
                                        text = "Phim này hiện không có phụ đề rời (có thể là bản Lồng tiếng, Thuyết minh hoặc phụ đề gắn cứng vào video).",
                                        color = BusMovieColors.TextSecondary,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                            }
                        }

                        PlayerModal.SUBTITLE_STYLE -> {
                            item {
                                Text("Cỡ chữ", color = BusMovieColors.BrandCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(4.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    SubtitleTextSize.entries.forEachIndexed { idx, opt ->
                                        FocusableStyleOptionChip(
                                            label = opt.label,
                                            selected = state.subtitleStyle.textSize == opt,
                                            modifier = if (idx == 0) Modifier.focusRequester(firstFocus) else Modifier,
                                            onClick = { viewModel.setSubtitleTextSize(opt) }
                                        )
                                    }
                                }
                            }
                            item {
                                Text("Màu chữ", color = BusMovieColors.BrandCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(4.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    SubtitleTextColor.entries.forEach { opt ->
                                        FocusableStyleOptionChip(
                                            label = opt.label,
                                            selected = state.subtitleStyle.textColor == opt,
                                            swatchColor = Color(opt.argb),
                                            onClick = { viewModel.setSubtitleTextColor(opt) }
                                        )
                                    }
                                }
                            }
                            item {
                                Text("Nền phụ đề", color = BusMovieColors.BrandCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(4.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    SubtitleBackgroundOpacity.entries.forEach { opt ->
                                        FocusableStyleOptionChip(
                                            label = opt.label,
                                            selected = state.subtitleStyle.backgroundOpacity == opt,
                                            onClick = { viewModel.setSubtitleBackgroundOpacity(opt) }
                                        )
                                    }
                                }
                            }
                            item {
                                Text("Viền & Đổ bóng", color = BusMovieColors.BrandCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(4.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    SubtitleEdgeStyle.entries.forEach { opt ->
                                        FocusableStyleOptionChip(
                                            label = opt.label,
                                            selected = state.subtitleStyle.edgeStyle == opt,
                                            onClick = { viewModel.setSubtitleEdgeStyle(opt) }
                                        )
                                    }
                                }
                            }
                            item {
                                Text("Vị trí dọc", color = BusMovieColors.BrandCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(4.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    SubtitleVerticalPosition.entries.forEach { opt ->
                                        FocusableStyleOptionChip(
                                            label = opt.label,
                                            selected = state.subtitleStyle.verticalPosition == opt,
                                            onClick = { viewModel.setSubtitleVerticalPosition(opt) }
                                        )
                                    }
                                }
                            }
                        }

                        PlayerModal.SERVERS -> {
                            val servers = state.movie?.servers.orEmpty()
                            items(servers.size) { idx ->
                                val srv = servers[idx]
                                ModalOptionRow(
                                    label = "${srv.serverName} (${srv.audioVersion.label})",
                                    selected = idx == state.serverIndex,
                                    modifier = if (idx == selectedIndex) Modifier.focusRequester(firstFocus) else Modifier,
                                    onClick = {
                                        viewModel.selectServer(idx)
                                        onDismiss()
                                    }
                                )
                            }
                        }

                        PlayerModal.EPISODES -> {
                            val eps = state.currentServer?.episodes.orEmpty()
                            items(eps.size) { idx ->
                                val ep = eps[idx]
                                val label = if (ep.source is PlaybackSource.Unavailable) {
                                    "${ep.name} (Sắp có)"
                                } else {
                                    ep.name
                                }
                                ModalOptionRow(
                                    label = label,
                                    selected = idx == state.episodeIndex,
                                    modifier = if (idx == selectedIndex) Modifier.focusRequester(firstFocus) else Modifier,
                                    onClick = {
                                        if (ep.source !is PlaybackSource.Unavailable) {
                                            viewModel.selectEpisode(idx)
                                            onDismiss()
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    when (modal) {
                        PlayerModal.SUBTITLES -> {
                            OutlinedButton(
                                onClick = onOpenSubtitleStyle,
                                border = BorderStroke(1.dp, BusMovieColors.BrandCyan),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = BusMovieColors.SurfaceElevated,
                                    contentColor = BusMovieColors.BrandCyan
                                )
                            ) {
                                Text("Tùy chỉnh kiểu phụ đề")
                            }
                        }
                        PlayerModal.SUBTITLE_STYLE -> {
                            OutlinedButton(
                                onClick = { viewModel.resetSubtitleStyle() },
                                border = BorderStroke(1.dp, BusMovieColors.Outline),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = BusMovieColors.SurfaceElevated,
                                    contentColor = BusMovieColors.TextPrimary
                                )
                            ) {
                                Text("Mặc định")
                            }
                        }
                        else -> Spacer(Modifier.width(1.dp))
                    }
                    OutlinedButton(
                        onClick = onDismiss,
                        border = BorderStroke(1.dp, BusMovieColors.Outline),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = BusMovieColors.SurfaceElevated,
                            contentColor = BusMovieColors.TextPrimary
                        )
                    ) {
                        Text(if (modal == PlayerModal.SUBTITLE_STYLE) "Xong" else "Đóng")
                    }
                }
            }
        }
        LaunchedEffect(modal) {
            runCatching { firstFocus.requestFocus() }
        }
    }
}

@Composable
private fun FocusableStyleOptionChip(
    label: String,
    selected: Boolean,
    swatchColor: Color? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = when {
            focused -> BusMovieColors.SurfaceFocus
            selected -> BusMovieColors.Primary.copy(alpha = 0.30f)
            else -> BusMovieColors.SurfaceElevated
        },
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = when {
                focused -> BusMovieColors.FocusBorder
                selected -> BusMovieColors.BrandCyan
                else -> BusMovieColors.Outline
            }
        ),
        modifier = modifier.onFocusChanged { focused = it.isFocused }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (swatchColor != null) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(swatchColor)
                        .border(1.dp, Color.Black.copy(alpha = 0.4f), CircleShape)
                )
            }
            Text(
                text = label,
                color = BusMovieColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
            )
        }
    }
}

@Composable
private fun ModalOptionRow(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = when {
            focused -> BusMovieColors.SurfaceFocus
            selected -> BusMovieColors.Primary.copy(alpha = 0.25f)
            else -> BusMovieColors.SurfaceElevated
        },
        border = if (focused) BorderStroke(2.dp, BusMovieColors.FocusBorder) else null,
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
    ) {
        Text(
            text = if (selected) "✓ $label" else label,
            color = BusMovieColors.TextPrimary,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        )
    }
}

private suspend fun PointerInputScope.detectYoutubeTouchGestures(
    doubleTapTimeoutMs: Long = 260L,
    holdDelayMs: Long = 180L,
    onSingleTap: () -> Unit,
    onQuickDoubleTap: (Offset, IntSize) -> Unit,
    onHold2xStart: () -> Unit,
    onHold2xEnd: () -> Unit
) {
    val touchSlop = viewConfiguration.touchSlop
    val doubleTapSlopPx = touchSlop * 10f
    awaitEachGesture {
        val firstDown = awaitFirstDown(requireUnconsumed = false)
        if (firstDown.isConsumed) return@awaitEachGesture
        val firstDownPos = firstDown.position
        val firstDownTime = firstDown.uptimeMillis

        var firstUpTime = -1L
        var firstUpPos = firstDownPos
        var dragged = false
        var gotFirstUp = false
        withTimeoutOrNull<Unit>(320L) {
            while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Main)
                val ch = ev.changes.firstOrNull { it.id == firstDown.id } ?: continue
                if (ch.isConsumed || (ch.position - firstDownPos).getDistance() > touchSlop) {
                    dragged = true
                    return@withTimeoutOrNull
                }
                if (ch.changedToUpIgnoreConsumed()) {
                    firstUpTime = ch.uptimeMillis
                    firstUpPos = ch.position
                    gotFirstUp = true
                    return@withTimeoutOrNull
                }
                if (!ch.pressed) return@withTimeoutOrNull
            }
        }

        if (!gotFirstUp || dragged || firstUpTime < firstDownTime) {
            return@awaitEachGesture
        }

        var secondDownId: PointerId? = null
        var secondDownPos = firstUpPos
        withTimeoutOrNull<Unit>(doubleTapTimeoutMs) {
            while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Main)
                val down = ev.changes.firstOrNull { it.changedToDown() && !it.isConsumed }
                if (down != null) {
                    if ((down.position - firstUpPos).getDistance() <= doubleTapSlopPx) {
                        secondDownId = down.id
                        secondDownPos = down.position
                    }
                    return@withTimeoutOrNull
                }
            }
        }

        val targetId = secondDownId
        if (targetId == null) {
            onSingleTap()
            return@awaitEachGesture
        }

        var holdActivated = false
        try {
            var releasedEarly = false
            withTimeoutOrNull<Unit>(holdDelayMs) {
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Main)
                    val ch = ev.changes.firstOrNull { it.id == targetId } ?: continue
                    if (ch.changedToUpIgnoreConsumed() || !ch.pressed) {
                        releasedEarly = true
                        return@withTimeoutOrNull
                    }
                }
            }

            if (releasedEarly) {
                onQuickDoubleTap(secondDownPos, size)
            } else {
                holdActivated = true
                onHold2xStart()
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Main)
                    ev.changes.forEach { it.consume() }
                    if (ev.changes.none { it.pressed }) {
                        break
                    }
                }
            }
        } finally {
            if (holdActivated) {
                onHold2xEnd()
            }
        }
    }
}
