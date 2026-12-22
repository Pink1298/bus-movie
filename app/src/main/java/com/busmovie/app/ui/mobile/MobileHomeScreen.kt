package com.busmovie.app.ui.mobile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.busmovie.app.R
import com.busmovie.app.core.model.MovieSummary
import com.busmovie.app.core.model.WatchProgress
import com.busmovie.app.ui.common.formatDurationMs
import com.busmovie.app.ui.theme.BusMovieBrushes
import com.busmovie.app.ui.theme.BusMovieColors
import com.busmovie.app.ui.viewmodel.HomeViewModel
import java.util.Locale

@Composable
fun MobileHomeScreen(
    viewModel: HomeViewModel,
    onMovieClick: (String) -> Unit,
    onResumeClick: (WatchProgress) -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val continueWatching by viewModel.continueWatching.collectAsState()
    val favorites by viewModel.favorites.collectAsState()
    val activeSource by viewModel.activeSource.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BusMovieColors.Background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Image(
                painter = painterResource(R.drawable.logo_app),
                contentDescription = "BusMovie",
                contentScale = ContentScale.Fit,
                modifier = Modifier.height(34.dp)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = BusMovieColors.SurfaceElevated,
                    border = BorderStroke(
                        1.dp,
                        if (activeSource.isFallbackActive) BusMovieColors.AccentGold else BusMovieColors.Outline
                    )
                ) {
                    Text(
                        text = if (activeSource.isFallbackActive) {
                            "Dự phòng: ${activeSource.provider.displayName}"
                        } else {
                            activeSource.provider.displayName
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (activeSource.isFallbackActive) BusMovieColors.AccentGold else BusMovieColors.BrandCyan,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = BusMovieColors.SurfaceElevated,
                    border = BorderStroke(1.dp, BusMovieColors.Outline)
                ) {
                    IconButton(
                        onClick = { viewModel.refresh() },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "Làm mới",
                            tint = BusMovieColors.TextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        if (state.isLoading && state.newUpdates.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = BusMovieColors.BrandCyan)
            }
            return@Column
        }

        if (state.errorMessage != null && state.newUpdates.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        state.errorMessage ?: "Không thể tải danh mục phim",
                        color = BusMovieColors.TextPrimary,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Button(
                        onClick = { viewModel.refresh() },
                        colors = ButtonDefaults.buttonColors(containerColor = BusMovieColors.Primary)
                    ) {
                        Text("Thử lại")
                    }
                }
            }
            return@Column
        }

        val heroMovie = state.newUpdates.firstOrNull()

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            if (heroMovie != null) {
                item {
                    MobileHeroSpotlight(
                        movie = heroMovie,
                        onOpenDetail = { onMovieClick(heroMovie.slug) }
                    )
                }
            }

            if (continueWatching.isNotEmpty()) {
                item {
                    SectionHeader("Tiếp tục xem")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(continueWatching, key = { it.movieSlug }) { item ->
                            ContinueWatchingCard(item = item, onClick = { onResumeClick(item) })
                        }
                    }
                }
            }

            if (state.newUpdates.size > 1) {
                item {
                    MovieRowSection("Phim mới cập nhật", state.newUpdates.drop(1), onMovieClick)
                }
            }

            if (state.singleMovies.isNotEmpty()) {
                item {
                    MovieRowSection("Phim lẻ chọn lọc", state.singleMovies, onMovieClick)
                }
            }

            if (state.seriesMovies.isNotEmpty()) {
                item {
                    MovieRowSection("Phim bộ nổi bật", state.seriesMovies, onMovieClick)
                }
            }

            if (state.animationMovies.isNotEmpty()) {
                item {
                    MovieRowSection("Hoạt hình & Anime", state.animationMovies, onMovieClick)
                }
            }

            if (state.actionMovies.isNotEmpty()) {
                item {
                    MovieRowSection("Hành động kịch tính", state.actionMovies, onMovieClick)
                }
            }

            if (state.koreanMovies.isNotEmpty()) {
                item {
                    MovieRowSection("Phim Hàn Quốc", state.koreanMovies, onMovieClick)
                }
            }

            if (state.chineseMovies.isNotEmpty()) {
                item {
                    MovieRowSection("Phim Trung Quốc", state.chineseMovies, onMovieClick)
                }
            }

            if (state.westernMovies.isNotEmpty()) {
                item {
                    MovieRowSection("Phim Âu Mỹ", state.westernMovies, onMovieClick)
                }
            }

            if (state.horrorMovies.isNotEmpty()) {
                item {
                    MovieRowSection("Kinh dị & Giật gân", state.horrorMovies, onMovieClick)
                }
            }

            if (state.comedyMovies.isNotEmpty()) {
                item {
                    MovieRowSection("Hài hước giải trí", state.comedyMovies, onMovieClick)
                }
            }

            if (favorites.isNotEmpty()) {
                item {
                    MovieRowSection(
                        title = "Danh sách yêu thích",
                        movies = favorites.map { it.toSummary() },
                        onMovieClick = onMovieClick
                    )
                }
            }
        }
    }
}

@Composable
private fun MobileHeroSpotlight(
    movie: MovieSummary,
    onOpenDetail: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .aspectRatio(16f / 10f)
            .clip(RoundedCornerShape(18.dp))
            .border(1.dp, BusMovieColors.Outline, RoundedCornerShape(18.dp))
            .background(BusMovieColors.SurfaceElevated)
            .clickable(onClick = onOpenDetail)
    ) {
        AsyncImage(
            model = movie.landscapeBackdropUrl ?: movie.portraitPosterUrl,
            contentDescription = movie.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BusMovieBrushes.HeroBottomScrim)
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = BusMovieColors.Primary.copy(alpha = 0.9f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "Nổi bật",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                movie.year?.let { yr ->
                    Surface(
                        color = BusMovieColors.GlassSurface,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = yr.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = BusMovieColors.TextPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                movie.tmdbRating?.takeIf { it > 0.0 }?.let { score ->
                    Surface(
                        color = BusMovieColors.GlassSurface,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                Icons.Default.Star,
                                contentDescription = null,
                                tint = BusMovieColors.AccentGold,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = String.format(Locale.US, "%.1f", score),
                                style = MaterialTheme.typography.labelSmall,
                                color = BusMovieColors.AccentGold
                            )
                        }
                    }
                }
            }

            Text(
                text = movie.name,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = BusMovieColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (movie.originName.isNotBlank()) {
                Text(
                    text = movie.originName,
                    style = MaterialTheme.typography.bodySmall,
                    color = BusMovieColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(BusMovieBrushes.BrandGradient)
                        .clickable(onClick = onOpenDetail)
                        .padding(horizontal = 16.dp, vertical = 9.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Text("Xem ngay", color = Color.White, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                    }
                }
                OutlinedButton(
                    onClick = onOpenDetail,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, BusMovieColors.Outline),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = BusMovieColors.GlassSurface)
                ) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = BusMovieColors.TextPrimary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Chi tiết", color = BusMovieColors.TextPrimary)
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(18.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(BusMovieBrushes.BrandAccentBar)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = BusMovieColors.TextPrimary
        )
    }
}

@Composable
private fun MovieRowSection(
    title: String,
    movies: List<MovieSummary>,
    onMovieClick: (String) -> Unit
) {
    Column {
        SectionHeader(title)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(movies, key = { it.slug }) { movie ->
                MobileMoviePosterCard(movie = movie, onClick = { onMovieClick(movie.slug) })
            }
        }
    }
}

@Composable
fun MobileMoviePosterCard(
    movie: MovieSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(134.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, BusMovieColors.Outline.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                .background(BusMovieColors.SurfaceElevated)
        ) {
            AsyncImage(
                model = movie.portraitPosterUrl ?: movie.landscapeBackdropUrl,
                contentDescription = movie.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            movie.year?.let { yr ->
                Surface(
                    color = BusMovieColors.Background.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                ) {
                    Text(
                        text = yr.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = BusMovieColors.BrandCyan,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            movie.tmdbRating?.takeIf { it > 0.0 }?.let { score ->
                Surface(
                    color = BusMovieColors.Background.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            Icons.Default.Star,
                            contentDescription = null,
                            tint = BusMovieColors.AccentGold,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = String.format(Locale.US, "%.1f", score),
                            style = MaterialTheme.typography.labelSmall,
                            color = BusMovieColors.AccentGold
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = movie.name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = BusMovieColors.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (movie.originName.isNotBlank()) {
            Text(
                text = movie.originName,
                style = MaterialTheme.typography.labelSmall,
                color = BusMovieColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ContinueWatchingCard(
    item: WatchProgress,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(196.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, BusMovieColors.Outline, RoundedCornerShape(12.dp))
            .background(BusMovieColors.SurfaceElevated)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(108.dp)
                .background(BusMovieColors.Surface)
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
            Surface(
                color = BusMovieColors.Primary.copy(alpha = 0.92f),
                shape = CircleShape,
                modifier = Modifier.align(Alignment.Center)
            ) {
                Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = "Tiếp tục",
                    tint = Color.White,
                    modifier = Modifier.padding(9.dp)
                )
            }
        }
        LinearProgressIndicator(
            progress = { item.progressFraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp),
            color = BusMovieColors.BrandCyan,
            trackColor = BusMovieColors.Outline
        )
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = item.movieName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = BusMovieColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${item.episodeName} · ${formatDurationMs(item.positionMs)}",
                style = MaterialTheme.typography.labelSmall,
                color = BusMovieColors.BrandCyan,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
