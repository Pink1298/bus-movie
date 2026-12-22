package com.busmovie.app.ui.tv

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.busmovie.app.core.model.ActiveSourceInfo
import com.busmovie.app.core.model.MovieSummary
import com.busmovie.app.core.model.WatchProgress
import com.busmovie.app.ui.common.formatDurationMs
import com.busmovie.app.ui.theme.BusMovieBrushes
import com.busmovie.app.ui.theme.BusMovieColors
import com.busmovie.app.ui.viewmodel.HomeViewModel
import java.util.Locale

@Composable
fun TvHomeScreen(
    viewModel: HomeViewModel,
    restoreSlug: String?,
    onMovieClick: (String) -> Unit,
    onResumeClick: (WatchProgress) -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val continueWatching by viewModel.continueWatching.collectAsState()
    val favorites by viewModel.favorites.collectAsState()
    val activeSource by viewModel.activeSource.collectAsState()

    val firstPosterRequester = remember { FocusRequester() }
    val heroFocusRequester = remember { FocusRequester() }
    val restoreRequester = remember { FocusRequester() }
    val retryFocusRequester = remember { FocusRequester() }

    if (state.isLoading && state.newUpdates.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = BusMovieColors.BrandCyan)
        }
        return
    }

    if (state.errorMessage != null && state.newUpdates.isEmpty()) {
        LaunchedEffect(state.errorMessage) {
            runCatching { retryFocusRequester.requestFocus() }
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(state.errorMessage ?: "Không thể tải danh mục phim", fontSize = 18.sp, color = BusMovieColors.TextPrimary)
                Button(
                    onClick = { viewModel.refresh() },
                    colors = ButtonDefaults.colors(
                        containerColor = BusMovieColors.Primary,
                        focusedContainerColor = BusMovieColors.PrimaryHover
                    ),
                    border = ButtonDefaults.border(
                        focusedBorder = Border(BorderStroke(2.dp, BusMovieColors.FocusBorder))
                    ),
                    modifier = Modifier
                        .focusRequester(retryFocusRequester)
                        .tvTapSupport { viewModel.refresh() }
                ) {
                    Text("Thử lại", fontSize = 16.sp)
                }
            }
        }
        return
    }

    val heroMovie = state.newUpdates.firstOrNull()
    val newUpdatesFeed = state.newUpdates.drop(1)
    val favoriteSummaries = remember(favorites) { favorites.map { it.toSummary() } }
    // Assign restoreRequester to at most ONE row (first match wins) so Compose never throws
    // or jumps erratically when the same movie appears across multiple home rows.
    val restoreOwnerSection = remember(
        restoreSlug,
        continueWatching,
        newUpdatesFeed,
        state.singleMovies,
        state.seriesMovies,
        state.animationMovies,
        state.actionMovies,
        state.koreanMovies,
        state.chineseMovies,
        state.westernMovies,
        state.horrorMovies,
        state.comedyMovies,
        favoriteSummaries
    ) {
        if (restoreSlug == null) null else when {
            continueWatching.any { it.movieSlug == restoreSlug } -> "continue"
            newUpdatesFeed.any { it.slug == restoreSlug } -> "new"
            state.singleMovies.any { it.slug == restoreSlug } -> "single"
            state.seriesMovies.any { it.slug == restoreSlug } -> "series"
            state.animationMovies.any { it.slug == restoreSlug } -> "anim"
            state.actionMovies.any { it.slug == restoreSlug } -> "action"
            state.koreanMovies.any { it.slug == restoreSlug } -> "korea"
            state.chineseMovies.any { it.slug == restoreSlug } -> "china"
            state.westernMovies.any { it.slug == restoreSlug } -> "western"
            state.horrorMovies.any { it.slug == restoreSlug } -> "horror"
            state.comedyMovies.any { it.slug == restoreSlug } -> "comedy"
            favoriteSummaries.any { it.slug == restoreSlug } -> "fav"
            else -> null
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 36.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(26.dp)
    ) {
        if (heroMovie != null) {
            item {
                TvHeroCard(
                    movie = heroMovie,
                    activeSource = activeSource,
                    primaryButtonRequester = heroFocusRequester,
                    onClick = { onMovieClick(heroMovie.slug) },
                    onRefresh = { viewModel.refresh() }
                )
            }
        }

        if (continueWatching.isNotEmpty()) {
            item {
                TvSectionHeader("Tiếp tục xem")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    items(continueWatching, key = { it.movieSlug }) { prog ->
                        val mod = if (restoreOwnerSection == "continue" && prog.movieSlug == restoreSlug) {
                            Modifier.focusRequester(restoreRequester)
                        } else Modifier
                        TvContinueCard(
                            item = prog,
                            onClick = { onResumeClick(prog) },
                            modifier = mod
                        )
                    }
                }
            }
        }

        if (newUpdatesFeed.isNotEmpty()) {
            item {
                TvMovieRow(
                    title = "Phim mới cập nhật",
                    movies = newUpdatesFeed,
                    restoreSlug = if (restoreOwnerSection == "new") restoreSlug else null,
                    firstItemRequester = firstPosterRequester,
                    restoreRequester = restoreRequester,
                    onMovieClick = onMovieClick
                )
            }
        }

        if (state.singleMovies.isNotEmpty()) {
            item {
                TvMovieRow(
                    title = "Phim lẻ chọn lọc",
                    movies = state.singleMovies,
                    restoreSlug = if (restoreOwnerSection == "single") restoreSlug else null,
                    firstItemRequester = null,
                    restoreRequester = restoreRequester,
                    onMovieClick = onMovieClick
                )
            }
        }

        if (state.seriesMovies.isNotEmpty()) {
            item {
                TvMovieRow(
                    title = "Phim bộ nổi bật",
                    movies = state.seriesMovies,
                    restoreSlug = if (restoreOwnerSection == "series") restoreSlug else null,
                    firstItemRequester = null,
                    restoreRequester = restoreRequester,
                    onMovieClick = onMovieClick
                )
            }
        }

        if (state.animationMovies.isNotEmpty()) {
            item {
                TvMovieRow(
                    title = "Hoạt hình & Anime",
                    movies = state.animationMovies,
                    restoreSlug = if (restoreOwnerSection == "anim") restoreSlug else null,
                    firstItemRequester = null,
                    restoreRequester = restoreRequester,
                    onMovieClick = onMovieClick
                )
            }
        }

        if (state.actionMovies.isNotEmpty()) {
            item {
                TvMovieRow(
                    title = "Hành động kịch tính",
                    movies = state.actionMovies,
                    restoreSlug = if (restoreOwnerSection == "action") restoreSlug else null,
                    firstItemRequester = null,
                    restoreRequester = restoreRequester,
                    onMovieClick = onMovieClick
                )
            }
        }

        if (state.koreanMovies.isNotEmpty()) {
            item {
                TvMovieRow(
                    title = "Phim Hàn Quốc",
                    movies = state.koreanMovies,
                    restoreSlug = if (restoreOwnerSection == "korea") restoreSlug else null,
                    firstItemRequester = null,
                    restoreRequester = restoreRequester,
                    onMovieClick = onMovieClick
                )
            }
        }

        if (state.chineseMovies.isNotEmpty()) {
            item {
                TvMovieRow(
                    title = "Phim Trung Quốc",
                    movies = state.chineseMovies,
                    restoreSlug = if (restoreOwnerSection == "china") restoreSlug else null,
                    firstItemRequester = null,
                    restoreRequester = restoreRequester,
                    onMovieClick = onMovieClick
                )
            }
        }

        if (state.westernMovies.isNotEmpty()) {
            item {
                TvMovieRow(
                    title = "Phim Âu Mỹ",
                    movies = state.westernMovies,
                    restoreSlug = if (restoreOwnerSection == "western") restoreSlug else null,
                    firstItemRequester = null,
                    restoreRequester = restoreRequester,
                    onMovieClick = onMovieClick
                )
            }
        }

        if (state.horrorMovies.isNotEmpty()) {
            item {
                TvMovieRow(
                    title = "Kinh dị & Giật gân",
                    movies = state.horrorMovies,
                    restoreSlug = if (restoreOwnerSection == "horror") restoreSlug else null,
                    firstItemRequester = null,
                    restoreRequester = restoreRequester,
                    onMovieClick = onMovieClick
                )
            }
        }

        if (state.comedyMovies.isNotEmpty()) {
            item {
                TvMovieRow(
                    title = "Hài hước giải trí",
                    movies = state.comedyMovies,
                    restoreSlug = if (restoreOwnerSection == "comedy") restoreSlug else null,
                    firstItemRequester = null,
                    restoreRequester = restoreRequester,
                    onMovieClick = onMovieClick
                )
            }
        }

        if (favoriteSummaries.isNotEmpty()) {
            item {
                TvMovieRow(
                    title = "Danh sách yêu thích",
                    movies = favoriteSummaries,
                    restoreSlug = if (restoreOwnerSection == "fav") restoreSlug else null,
                    firstItemRequester = null,
                    restoreRequester = restoreRequester,
                    onMovieClick = onMovieClick
                )
            }
        }
    }

    LaunchedEffect(restoreSlug, restoreOwnerSection, state.newUpdates.size) {
        if (restoreSlug != null) {
            val restored = if (restoreOwnerSection != null) {
                runCatching { restoreRequester.requestFocus() }.isSuccess
            } else false
            if (!restored && heroMovie != null) {
                if (newUpdatesFeed.isNotEmpty()) {
                    runCatching { firstPosterRequester.requestFocus() }
                } else {
                    runCatching { heroFocusRequester.requestFocus() }
                }
            }
        }
    }
}

@Composable
private fun TvSectionHeader(title: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(bottom = 12.dp)
    ) {
        Box(
            modifier = Modifier
                .width(5.dp)
                .height(22.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(BusMovieBrushes.BrandAccentBar)
        )
        Text(
            text = title,
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold,
            color = BusMovieColors.TextPrimary
        )
    }
}

@Composable
private fun TvHeroCard(
    movie: MovieSummary,
    activeSource: ActiveSourceInfo,
    primaryButtonRequester: FocusRequester,
    onClick: () -> Unit,
    onRefresh: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        colors = SurfaceDefaults.colors(containerColor = BusMovieColors.SurfaceElevated),
        modifier = Modifier
            .fillMaxWidth()
            .height(248.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = movie.landscapeBackdropUrl ?: movie.portraitPosterUrl,
                contentDescription = movie.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(BusMovieBrushes.HeroSideScrim)
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(BusMovieBrushes.HeroBottomScrim)
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "NỔI BẬT",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = BusMovieColors.BrandCyan
                    )
                    Text(
                        text = if (activeSource.isFallbackActive) {
                            "· Dự phòng: ${activeSource.provider.displayName}"
                        } else {
                            "· Nguồn: ${activeSource.provider.displayName}"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (activeSource.isFallbackActive) BusMovieColors.AccentGold else BusMovieColors.TextSecondary
                    )
                    movie.year?.let {
                        Text(text = "· $it", fontSize = 13.sp, color = BusMovieColors.TextSecondary)
                    }
                    movie.tmdbRating?.takeIf { it > 0.0 }?.let { score ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Icon(Icons.Default.Star, contentDescription = null, tint = BusMovieColors.AccentGold, modifier = Modifier.size(14.dp))
                            Text(String.format(Locale.US, "%.1f", score), fontSize = 13.sp, color = BusMovieColors.AccentGold, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                Text(
                    text = movie.name,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = BusMovieColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (movie.originName.isNotBlank()) {
                    Text(
                        text = movie.originName,
                        fontSize = 16.sp,
                        color = BusMovieColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = onClick,
                        colors = ButtonDefaults.colors(
                            containerColor = BusMovieColors.Primary,
                            focusedContainerColor = BusMovieColors.PrimaryHover
                        ),
                        border = ButtonDefaults.border(
                            focusedBorder = Border(BorderStroke(2.dp, BusMovieColors.FocusBorder))
                        ),
                        modifier = Modifier
                            .focusRequester(primaryButtonRequester)
                            .tvTapSupport(onClick = onClick)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Xem ngay", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = onRefresh,
                        colors = ButtonDefaults.colors(
                            containerColor = BusMovieColors.Surface,
                            focusedContainerColor = BusMovieColors.SurfaceFocus
                        ),
                        border = ButtonDefaults.border(
                            focusedBorder = Border(BorderStroke(2.dp, BusMovieColors.FocusBorder))
                        ),
                        modifier = Modifier.tvTapSupport(onClick = onRefresh)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Làm mới", fontSize = 15.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun TvMovieRow(
    title: String,
    movies: List<MovieSummary>,
    restoreSlug: String?,
    firstItemRequester: FocusRequester?,
    restoreRequester: FocusRequester,
    onMovieClick: (String) -> Unit
) {
    Column {
        TvSectionHeader(title)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            items(movies.size, key = { movies[it].slug }) { idx ->
                val movie = movies[idx]
                val mod = when {
                    movie.slug == restoreSlug -> Modifier.focusRequester(restoreRequester)
                    idx == 0 && firstItemRequester != null -> Modifier.focusRequester(firstItemRequester)
                    else -> Modifier
                }
                TvMoviePosterCard(
                    movie = movie,
                    onClick = { onMovieClick(movie.slug) },
                    modifier = mod
                )
            }
        }
    }
}

@Composable
fun TvMoviePosterCard(
    movie: MovieSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = BusMovieColors.SurfaceElevated,
            focusedContainerColor = BusMovieColors.SurfaceFocus
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, BusMovieColors.Outline.copy(alpha = 0.6f))),
            focusedBorder = Border(BorderStroke(3.dp, BusMovieColors.FocusBorder))
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.07f),
        modifier = modifier
            .width(158.dp)
            .tvTapSupport(onClick = onClick)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .background(BusMovieColors.Surface)
            ) {
                AsyncImage(
                    model = movie.portraitPosterUrl ?: movie.landscapeBackdropUrl,
                    contentDescription = movie.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                movie.year?.let {
                    Text(
                        text = it.toString(),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = BusMovieColors.BrandCyan,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .background(BusMovieColors.Background.copy(alpha = 0.85f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                movie.tmdbRating?.takeIf { it > 0.0 }?.let { score ->
                    Text(
                        text = "★ ${String.format(Locale.US, "%.1f", score)}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = BusMovieColors.AccentGold,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp)
                            .background(BusMovieColors.Background.copy(alpha = 0.85f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = movie.name,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = BusMovieColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun TvContinueCard(
    item: WatchProgress,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = BusMovieColors.SurfaceElevated,
            focusedContainerColor = BusMovieColors.SurfaceFocus
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, BusMovieColors.Outline)),
            focusedBorder = Border(BorderStroke(3.dp, BusMovieColors.FocusBorder))
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        modifier = modifier
            .width(238.dp)
            .tvTapSupport(onClick = onClick)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
            ) {
                AsyncImage(
                    model = item.posterUrl,
                    contentDescription = item.movieName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.25f))
                )
                Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(34.dp)
                        .background(BusMovieColors.Primary.copy(alpha = 0.9f), RoundedCornerShape(50))
                        .padding(6.dp)
                )
            }
            LinearProgressIndicator(
                progress = { item.progressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp),
                color = BusMovieColors.BrandCyan,
                trackColor = BusMovieColors.Outline
            )
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = item.movieName,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = BusMovieColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${item.episodeName} · ${formatDurationMs(item.positionMs)}",
                    fontSize = 13.sp,
                    color = BusMovieColors.BrandCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
