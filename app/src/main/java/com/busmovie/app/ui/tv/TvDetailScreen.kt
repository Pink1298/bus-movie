package com.busmovie.app.ui.tv

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.busmovie.app.core.model.PlaybackSource
import com.busmovie.app.ui.common.formatDurationMs
import com.busmovie.app.ui.theme.BusMovieBrushes
import com.busmovie.app.ui.theme.BusMovieColors
import com.busmovie.app.ui.viewmodel.DetailViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvDetailScreen(
    viewModel: DetailViewModel,
    onBack: () -> Unit,
    onPlay: (serverIndex: Int, episodeIndex: Int, resume: Boolean) -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val isFavorite by viewModel.isFavorite.collectAsState()
    val savedProgress by viewModel.watchProgress.collectAsState()
    val primaryFocus = remember { FocusRequester() }

    when {
        state.isLoading -> {
            Box(Modifier.fillMaxSize().background(BusMovieColors.Background), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = BusMovieColors.BrandCyan)
            }
        }

        state.errorMessage != null || state.movie == null -> {
            val retryFocus = remember { FocusRequester() }
            LaunchedEffect(state.errorMessage) {
                runCatching { retryFocus.requestFocus() }
            }
            Box(Modifier.fillMaxSize().background(BusMovieColors.Background), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(state.errorMessage ?: "Không tải được phim", fontSize = 18.sp, color = BusMovieColors.TextPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.focusRequester(retryFocus)) {
                            TvActionButton("Thử lại", selected = true) { viewModel.load() }
                        }
                        TvActionButton("Quay lại", selected = false) { onBack() }
                    }
                }
            }
        }

        else -> {
            val movie = state.movie!!
            val selectedServer = movie.servers.getOrNull(state.selectedServerIndex)
            val savedServerIdx = savedProgress?.let { prog ->
                movie.servers.indexOfFirst { it.serverName == prog.serverName }.takeIf { it >= 0 }
            } ?: state.selectedServerIndex
            val savedEpIdx = savedProgress?.let { prog ->
                movie.servers.getOrNull(savedServerIdx)?.episodes
                    ?.indexOfFirst { it.slug == prog.episodeSlug }?.takeIf { it >= 0 }
            } ?: 0
            val hasEpisodes = movie.servers.any { it.episodes.isNotEmpty() }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(BusMovieColors.Background)
            ) {
                // Atmospheric full-bleed backdrop
                AsyncImage(
                    model = movie.landscapeBackdropUrl ?: movie.portraitPosterUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alpha = 0.25f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .background(BusMovieBrushes.HeroBottomScrim)
                )

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 36.dp, vertical = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(26.dp), modifier = Modifier.fillMaxWidth()) {
                            AsyncImage(
                                model = movie.portraitPosterUrl ?: movie.landscapeBackdropUrl,
                                contentDescription = movie.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .width(196.dp)
                                    .aspectRatio(2f / 3f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(BusMovieColors.SurfaceElevated)
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(movie.name, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = BusMovieColors.TextPrimary)
                                if (movie.originName.isNotBlank()) {
                                    Text(movie.originName, fontSize = 17.sp, color = BusMovieColors.TextSecondary)
                                }
                                val meta = listOfNotNull(
                                    movie.year?.toString(),
                                    movie.durationText,
                                    movie.qualityLabel,
                                    movie.langLabel,
                                    movie.episodeCurrent
                                ).joinToString(" · ")
                                if (meta.isNotBlank()) {
                                    Text(meta, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = BusMovieColors.BrandCyan)
                                }
                                if (movie.synopsis.isNotBlank()) {
                                    Text(movie.synopsis, fontSize = 15.sp, color = BusMovieColors.TextSecondary, maxLines = 4)
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    if (savedProgress != null && savedProgress!!.positionMs > 5_000L && hasEpisodes) {
                                        Box(Modifier.focusRequester(primaryFocus)) {
                                            TvActionButton("Tiếp tục (${formatDurationMs(savedProgress!!.positionMs)})", selected = true) {
                                                onPlay(savedServerIdx, savedEpIdx, true)
                                            }
                                        }
                                        TvActionButton("Xem từ đầu", selected = false) {
                                            onPlay(state.selectedServerIndex, 0, false)
                                        }
                                    } else {
                                        Box(Modifier.focusRequester(primaryFocus)) {
                                            TvActionButton(if (hasEpisodes) "Xem ngay" else "Phim sắp chiếu", selected = true) {
                                                if (hasEpisodes) onPlay(state.selectedServerIndex, 0, false)
                                            }
                                        }
                                    }
                                    TvActionButton(if (isFavorite) "Đã yêu thích" else "Yêu thích", selected = isFavorite) {
                                        viewModel.toggleFavorite()
                                    }
                                    TvActionButton("Quay lại", selected = false) { onBack() }
                                }
                            }
                        }
                    }

                    if (movie.servers.isNotEmpty()) {
                        item {
                            Text("Phiên bản & Server", fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = BusMovieColors.TextPrimary)
                            Spacer(Modifier.height(8.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(movie.servers.size) { idx ->
                                    val srv = movie.servers[idx]
                                    TvActionButton("${srv.serverName} (${srv.audioVersion.label})", selected = idx == state.selectedServerIndex) {
                                        viewModel.selectServer(idx)
                                    }
                                }
                            }
                        }

                        selectedServer?.let { srv ->
                            item {
                                Text("Danh sách tập (${srv.episodes.size})", fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = BusMovieColors.TextPrimary)
                                Spacer(Modifier.height(10.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    srv.episodes.forEachIndexed { epIdx, ep ->
                                        val isSaved = savedProgress?.episodeSlug == ep.slug
                                        val isUnavailable = ep.source is PlaybackSource.Unavailable
                                        Surface(
                                            onClick = {
                                                if (!isUnavailable) onPlay(state.selectedServerIndex, epIdx, isSaved)
                                            },
                                            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                                            colors = ClickableSurfaceDefaults.colors(
                                                containerColor = when {
                                                    isSaved -> BusMovieColors.Primary.copy(alpha = 0.32f)
                                                    isUnavailable -> BusMovieColors.Surface
                                                    else -> BusMovieColors.SurfaceElevated
                                                },
                                                focusedContainerColor = BusMovieColors.SurfaceFocus
                                            ),
                                            border = ClickableSurfaceDefaults.border(
                                                border = Border(BorderStroke(1.dp, if (isSaved) BusMovieColors.BrandCyan else BusMovieColors.Outline)),
                                                focusedBorder = Border(BorderStroke(2.dp, BusMovieColors.FocusBorder))
                                            ),
                                            modifier = Modifier.tvTapSupport(enabled = !isUnavailable) {
                                                onPlay(state.selectedServerIndex, epIdx, isSaved)
                                            }
                                        ) {
                                            Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
                                                Text(
                                                    ep.name,
                                                    fontSize = 15.sp,
                                                    fontWeight = if (isSaved) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (isUnavailable) BusMovieColors.TextSecondary else BusMovieColors.TextPrimary
                                                )
                                                if (isUnavailable) {
                                                    Text("Sắp có", fontSize = 12.sp, color = BusMovieColors.TextSecondary)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            LaunchedEffect(movie.slug) {
                runCatching { primaryFocus.requestFocus() }
            }
        }
    }
}
