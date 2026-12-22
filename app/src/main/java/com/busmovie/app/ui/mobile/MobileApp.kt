package com.busmovie.app.ui.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import com.busmovie.app.AppContainer
import com.busmovie.app.core.data.local.UserPreferences
import com.busmovie.app.core.platform.TvEnvironmentInfo
import com.busmovie.app.ui.player.PlayerScreen
import com.busmovie.app.ui.theme.BusMovieColors
import com.busmovie.app.ui.viewmodel.BrowseViewModel
import com.busmovie.app.ui.viewmodel.DetailViewModel
import com.busmovie.app.ui.viewmodel.HomeViewModel
import com.busmovie.app.ui.viewmodel.PlayerViewModel
import com.busmovie.app.ui.viewmodel.SettingsViewModel

private enum class MobileTab(val label: String, val icon: ImageVector) {
    HOME("Trang chủ", Icons.Default.Home),
    BROWSE("Khám phá", Icons.Default.Explore),
    FAVORITES("Yêu thích", Icons.Default.Favorite),
    SETTINGS("Cài đặt", Icons.Default.Settings)
}

private sealed interface MobileRoute {
    data object Tabs : MobileRoute
    data class Detail(val slug: String) : MobileRoute
    data class Player(
        val slug: String,
        val serverIndex: Int,
        val episodeIndex: Int,
        val resume: Boolean
    ) : MobileRoute
}

private val MobileRouteSaver = listSaver<MobileRoute?, Any>(
    save = { route ->
        when (route) {
            null, MobileRoute.Tabs -> listOf("tabs")
            is MobileRoute.Detail -> listOf("detail", route.slug)
            is MobileRoute.Player -> listOf("player", route.slug, route.serverIndex, route.episodeIndex, route.resume)
        }
    },
    restore = { list ->
        when (list.firstOrNull() as? String) {
            "detail" -> MobileRoute.Detail(list[1] as String)
            "player" -> MobileRoute.Player(
                slug = list[1] as String,
                serverIndex = list[2] as Int,
                episodeIndex = list[3] as Int,
                resume = list[4] as Boolean
            )
            else -> MobileRoute.Tabs
        }
    }
)

@Composable
fun MobileApp(
    appContext: android.content.Context,
    container: AppContainer,
    tvEnv: TvEnvironmentInfo,
    currentPrefs: UserPreferences,
    onPipAllowedChanged: (Boolean) -> Unit,
    onEnterPipRequested: () -> Unit,
    isInPipMode: Boolean
) {
    var activeTab by rememberSaveable { mutableStateOf(MobileTab.HOME) }
    var route by rememberSaveable(stateSaver = MobileRouteSaver) { mutableStateOf<MobileRoute?>(null) }
    val currentRoute = route ?: MobileRoute.Tabs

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
        is MobileRoute.Player -> {
            val playerVm = remember(r.slug, r.serverIndex, r.episodeIndex, r.resume) {
                PlayerViewModel(
                    appContext = appContext,
                    okHttpClient = container.okHttpClient,
                    capabilities = container.deviceCapabilities,
                    movieSlug = r.slug,
                    initialServerIndex = r.serverIndex,
                    initialEpisodeIndex = r.episodeIndex,
                    resumeFromSaved = r.resume,
                    isTvMode = false,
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
                isTvMode = false,
                isInPipMode = isInPipMode,
                onPipAllowedChanged = onPipAllowedChanged,
                onEnterPipRequested = onEnterPipRequested,
                onBack = {
                    onPipAllowedChanged(false)
                    route = MobileRoute.Detail(r.slug)
                }
            )
        }

        is MobileRoute.Detail -> {
            LaunchedEffect(Unit) { onPipAllowedChanged(false) }
            BackHandler {
                route = MobileRoute.Tabs
            }
            val detailVm: DetailViewModel = viewModel(
                key = "mobile_detail_${r.slug}",
                factory = DetailViewModel.Factory(r.slug, container.movieRepository)
            )
            MobileDetailScreen(
                viewModel = detailVm,
                onBack = { route = MobileRoute.Tabs },
                onPlay = { serverIdx, epIdx, resume ->
                    route = MobileRoute.Player(r.slug, serverIdx, epIdx, resume)
                }
            )
        }

        MobileRoute.Tabs -> {
            LaunchedEffect(Unit) { onPipAllowedChanged(false) }
            BackHandler(enabled = activeTab != MobileTab.HOME) {
                activeTab = MobileTab.HOME
            }
            Scaffold(
                containerColor = BusMovieColors.Background,
                bottomBar = {
                    NavigationBar(containerColor = BusMovieColors.Surface) {
                        MobileTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = BusMovieColors.BrandCyan,
                                    selectedTextColor = BusMovieColors.TextPrimary,
                                    unselectedIconColor = BusMovieColors.TextSecondary,
                                    unselectedTextColor = BusMovieColors.TextSecondary,
                                    indicatorColor = BusMovieColors.SurfaceElevated
                                )
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Crossfade(
                    targetState = activeTab,
                    modifier = Modifier.padding(innerPadding),
                    label = "mobile_tab_crossfade"
                ) { tab ->
                    when (tab) {
                        MobileTab.HOME -> MobileHomeScreen(
                            viewModel = homeVm,
                            onMovieClick = { slug -> route = MobileRoute.Detail(slug) },
                            onResumeClick = { progress ->
                                route = MobileRoute.Player(progress.movieSlug, 0, 0, true)
                            }
                        )
                        MobileTab.BROWSE -> MobileBrowseScreen(
                            viewModel = browseVm,
                            onMovieClick = { slug -> route = MobileRoute.Detail(slug) }
                        )
                        MobileTab.FAVORITES -> MobileFavoritesScreen(
                            homeViewModel = homeVm,
                            onMovieClick = { slug -> route = MobileRoute.Detail(slug) },
                            onResumeClick = { progress ->
                                route = MobileRoute.Player(progress.movieSlug, 0, 0, true)
                            }
                        )
                        MobileTab.SETTINGS -> MobileSettingsScreen(
                            viewModel = settingsVm
                        )
                    }
                }
            }
        }
    }
}
