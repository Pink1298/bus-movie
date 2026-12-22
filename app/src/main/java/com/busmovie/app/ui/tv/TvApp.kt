package com.busmovie.app.ui.tv

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.busmovie.app.AppContainer
import com.busmovie.app.R
import com.busmovie.app.core.data.local.UserPreferences
import com.busmovie.app.core.platform.TvEnvironmentInfo
import com.busmovie.app.ui.player.PlayerScreen
import com.busmovie.app.ui.theme.BusMovieColors
import com.busmovie.app.ui.viewmodel.BrowseViewModel
import com.busmovie.app.ui.viewmodel.DetailViewModel
import com.busmovie.app.ui.viewmodel.HomeViewModel
import com.busmovie.app.ui.viewmodel.PlayerViewModel
import com.busmovie.app.ui.viewmodel.SettingsViewModel

private enum class TvSection(val label: String, val icon: ImageVector) {
    HOME("Trang chủ", Icons.Default.Home),
    BROWSE("Tìm & Lọc", Icons.Default.Explore),
    FAVORITES("Yêu thích", Icons.Default.Favorite),
    SETTINGS("Cài đặt", Icons.Default.Settings)
}

private sealed interface TvRoute {
    data object Shell : TvRoute
    data class Detail(val slug: String) : TvRoute
    data class Player(
        val slug: String,
        val serverIndex: Int,
        val episodeIndex: Int,
        val resume: Boolean
    ) : TvRoute
}

private val TvRouteSaver = listSaver<TvRoute?, Any>(
    save = { route ->
        when (route) {
            null, TvRoute.Shell -> listOf("shell")
            is TvRoute.Detail -> listOf("detail", route.slug)
            is TvRoute.Player -> listOf("player", route.slug, route.serverIndex, route.episodeIndex, route.resume)
        }
    },
    restore = { list ->
        when (list.firstOrNull() as? String) {
            "detail" -> TvRoute.Detail(list[1] as String)
            "player" -> TvRoute.Player(
                slug = list[1] as String,
                serverIndex = list[2] as Int,
                episodeIndex = list[3] as Int,
                resume = list[4] as Boolean
            )
            else -> TvRoute.Shell
        }
    }
)

@Composable
fun TvApp(
    appContext: android.content.Context,
    container: AppContainer,
    tvEnv: TvEnvironmentInfo,
    currentPrefs: UserPreferences
) {
    var activeSection by rememberSaveable { mutableStateOf(TvSection.HOME) }
    var route by rememberSaveable(stateSaver = TvRouteSaver) { mutableStateOf<TvRoute?>(null) }
    var lastFocusedSlug by rememberSaveable { mutableStateOf<String?>(null) }
    val currentRoute = route ?: TvRoute.Shell

    val homeVm: HomeViewModel = viewModel(factory = HomeViewModel.Factory(container.movieRepository))
    val browseVm: BrowseViewModel = viewModel(factory = BrowseViewModel.Factory(container.movieRepository))
    val settingsVm: SettingsViewModel = viewModel(
        factory = SettingsViewModel.Factory(
            preferencesRepository = container.preferencesRepository,
            movieRepository = container.movieRepository,
            appUpdateManager = container.appUpdateManager,
            capabilities = container.deviceCapabilities,
            tvEnvironment = tvEnv
        )
    )

    when (val r = currentRoute) {
        is TvRoute.Player -> {
            val playerVm = remember(r.slug, r.serverIndex, r.episodeIndex, r.resume) {
                PlayerViewModel(
                    appContext = appContext,
                    okHttpClient = container.okHttpClient,
                    capabilities = container.deviceCapabilities,
                    movieSlug = r.slug,
                    initialServerIndex = r.serverIndex,
                    initialEpisodeIndex = r.episodeIndex,
                    resumeFromSaved = r.resume,
                    isTvMode = true,
                    initialPrefs = currentPrefs,
                    movieRepository = container.movieRepository,
                    preferencesRepository = container.preferencesRepository,
                    networkMonitor = container.networkMonitor
                )
            }
            DisposableEffect(playerVm) {
                onDispose { playerVm.release() }
            }
            PlayerScreen(
                viewModel = playerVm,
                isTvMode = true,
                isInPipMode = false,
                onPipAllowedChanged = {},
                onEnterPipRequested = {},
                onBack = { route = TvRoute.Detail(r.slug) }
            )
        }

        is TvRoute.Detail -> {
            BackHandler {
                route = TvRoute.Shell
            }
            val detailVm: DetailViewModel = viewModel(
                key = "tv_detail_${r.slug}",
                factory = DetailViewModel.Factory(r.slug, container.movieRepository)
            )
            TvDetailScreen(
                viewModel = detailVm,
                onBack = { route = TvRoute.Shell },
                onPlay = { serverIdx, epIdx, resume ->
                    route = TvRoute.Player(r.slug, serverIdx, epIdx, resume)
                }
            )
        }

        TvRoute.Shell -> {
            val navFocusRequesters = remember { TvSection.entries.associateWith { FocusRequester() } }
            val context = LocalContext.current
            var lastBackPressMs by remember { mutableLongStateOf(0L) }
            var showExitPrompt by remember { mutableStateOf(false) }

            LaunchedEffect(showExitPrompt) {
                if (showExitPrompt) {
                    kotlinx.coroutines.delay(2500L)
                    showExitPrompt = false
                }
            }

            BackHandler {
                if (activeSection != TvSection.HOME) {
                    activeSection = TvSection.HOME
                    runCatching { navFocusRequesters.getValue(TvSection.HOME).requestFocus() }
                } else {
                    val now = System.currentTimeMillis()
                    if (now - lastBackPressMs <= 2500L) {
                        (context as? Activity)?.finish()
                    } else {
                        lastBackPressMs = now
                        showExitPrompt = true
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(BusMovieColors.Background)
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .width(226.dp)
                            .fillMaxHeight()
                            .background(BusMovieColors.Surface)
                            .padding(start = 24.dp, end = 14.dp, top = 28.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                    Image(
                        painter = painterResource(R.drawable.logo_app),
                        contentDescription = "BusMovie",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .padding(horizontal = 6.dp)
                    )
                    Spacer(Modifier.height(8.dp))

                    TvSection.entries.forEach { section ->
                        val selected = activeSection == section
                        Surface(
                            onClick = { activeSection = section },
                            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                            colors = ClickableSurfaceDefaults.colors(
                                containerColor = if (selected) BusMovieColors.Primary.copy(alpha = 0.28f) else BusMovieColors.Surface,
                                focusedContainerColor = BusMovieColors.SurfaceFocus,
                                contentColor = BusMovieColors.TextPrimary,
                                focusedContentColor = BusMovieColors.TextPrimary
                            ),
                            border = ClickableSurfaceDefaults.border(
                                focusedBorder = Border(BorderStroke(2.dp, BusMovieColors.FocusBorder))
                            ),
                            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(navFocusRequesters.getValue(section))
                                .tvTapSupport { activeSection = section }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = section.icon,
                                    contentDescription = section.label,
                                    tint = if (selected) BusMovieColors.BrandCyan else BusMovieColors.TextPrimary
                                )
                                Text(
                                    text = section.label,
                                    fontSize = 16.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = BusMovieColors.TextPrimary
                                )
                            }
                        }
                    }

                    Spacer(Modifier.weight(1f))
                    if (tvEnv.hasTouchscreen && !tvEnv.isSystemTv) {
                        Surface(
                            onClick = { settingsVm.setForceTvUi(false) },
                            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                            colors = ClickableSurfaceDefaults.colors(
                                containerColor = BusMovieColors.SurfaceElevated,
                                focusedContainerColor = BusMovieColors.SurfaceFocus
                            ),
                            border = ClickableSurfaceDefaults.border(
                                border = Border(BorderStroke(1.dp, BusMovieColors.Outline)),
                                focusedBorder = Border(BorderStroke(2.dp, BusMovieColors.FocusBorder))
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .tvTapSupport { settingsVm.setForceTvUi(false) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PhoneAndroid,
                                    contentDescription = null,
                                    tint = BusMovieColors.BrandCyan
                                )
                                Text(
                                    text = "Về giao diện điện thoại",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = BusMovieColors.TextPrimary
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                    Text(
                        text = "D-pad / Chạm để chọn\nBack để quay lại",
                        fontSize = 12.sp,
                        color = BusMovieColors.TextSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    when (activeSection) {
                        TvSection.HOME -> TvHomeScreen(
                            viewModel = homeVm,
                            restoreSlug = lastFocusedSlug,
                            onMovieClick = { slug ->
                                lastFocusedSlug = slug
                                route = TvRoute.Detail(slug)
                            },
                            onResumeClick = { progress ->
                                lastFocusedSlug = progress.movieSlug
                                route = TvRoute.Player(progress.movieSlug, 0, 0, true)
                            }
                        )

                        TvSection.BROWSE -> TvBrowseScreen(
                            viewModel = browseVm,
                            restoreSlug = lastFocusedSlug,
                            onMovieClick = { slug ->
                                lastFocusedSlug = slug
                                route = TvRoute.Detail(slug)
                            }
                        )

                        TvSection.FAVORITES -> TvFavoritesScreen(
                            homeViewModel = homeVm,
                            onMovieClick = { slug ->
                                lastFocusedSlug = slug
                                route = TvRoute.Detail(slug)
                            },
                            onResumeClick = { progress ->
                                lastFocusedSlug = progress.movieSlug
                                route = TvRoute.Player(progress.movieSlug, 0, 0, true)
                            }
                        )

                        TvSection.SETTINGS -> TvSettingsScreen(
                            viewModel = settingsVm
                        )
                    }
                }
            }

            if (showExitPrompt) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    colors = SurfaceDefaults.colors(containerColor = BusMovieColors.SurfaceElevated),
                    border = Border(BorderStroke(1.dp, BusMovieColors.BrandCyan)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 32.dp)
                ) {
                    Text(
                        text = "Nhấn Back lần nữa để thoát BusMovie",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                    )
                }
            }
        }

            LaunchedEffect(Unit) {
                if (lastFocusedSlug == null) {
                    runCatching { navFocusRequesters.getValue(activeSection).requestFocus() }
                }
            }
        }
    }
}
