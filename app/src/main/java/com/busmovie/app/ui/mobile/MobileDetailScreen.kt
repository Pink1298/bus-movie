package com.busmovie.app.ui.mobile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.busmovie.app.core.model.PlaybackSource
import com.busmovie.app.ui.common.formatDurationMs
import com.busmovie.app.ui.theme.BusMovieBrushes
import com.busmovie.app.ui.theme.BusMovieColors
import com.busmovie.app.ui.viewmodel.DetailViewModel
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MobileDetailScreen(
    viewModel: DetailViewModel,
    onBack: () -> Unit,
    onPlay: (serverIndex: Int, episodeIndex: Int, resume: Boolean) -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val isFavorite by viewModel.isFavorite.collectAsState()
    val savedProgress by viewModel.watchProgress.collectAsState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BusMovieColors.Background)
    ) {
        when {
            state.isLoading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = BusMovieColors.BrandCyan)
                }
            }

            state.errorMessage != null || state.movie == null -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(state.errorMessage ?: "Không tải được thông tin phim", color = BusMovieColors.TextPrimary)
                        Button(
                            onClick = { viewModel.load() },
                            colors = ButtonDefaults.buttonColors(containerColor = BusMovieColors.Primary)
                        ) { Text("Thử lại") }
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

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 10f)
                                .background(BusMovieColors.SurfaceElevated)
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
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.Bottom,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                AsyncImage(
                                    model = movie.portraitPosterUrl ?: movie.landscapeBackdropUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .width(102.dp)
                                        .aspectRatio(2f / 3f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(1.dp, BusMovieColors.Outline, RoundedCornerShape(12.dp))
                                        .background(BusMovieColors.SurfaceElevated)
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        movie.name,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = BusMovieColors.TextPrimary
                                    )
                                    if (movie.originName.isNotBlank()) {
                                        Text(
                                            movie.originName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = BusMovieColors.TextSecondary
                                        )
                                    }
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        movie.year?.let {
                                            DetailBadge(it.toString(), BusMovieColors.BrandCyan)
                                        }
                                        movie.qualityLabel?.let {
                                            DetailBadge(it, BusMovieColors.TextPrimary)
                                        }
                                        movie.tmdbRating?.takeIf { it > 0.0 }?.let { score ->
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Icon(Icons.Default.Star, contentDescription = null, tint = BusMovieColors.AccentGold, modifier = Modifier.size(14.dp))
                                                Text(
                                                    String.format(Locale.US, "%.1f", score),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = BusMovieColors.AccentGold,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                    val subMeta = listOfNotNull(
                                        movie.durationText,
                                        movie.langLabel,
                                        movie.episodeCurrent
                                    ).joinToString(" · ")
                                    if (subMeta.isNotBlank()) {
                                        Text(subMeta, style = MaterialTheme.typography.labelSmall, color = BusMovieColors.TextSecondary)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                        ) {
                            if (savedProgress != null && savedProgress!!.positionMs > 5_000L && hasEpisodes) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(BusMovieBrushes.BrandGradient)
                                        .clickable { onPlay(savedServerIdx, savedEpIdx, true) }
                                        .padding(vertical = 13.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White)
                                        Text(
                                            "Tiếp tục (${formatDurationMs(savedProgress!!.positionMs)})",
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = { onPlay(state.selectedServerIndex, 0, false) },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, BusMovieColors.Outline),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = BusMovieColors.SurfaceElevated,
                                        contentColor = BusMovieColors.TextPrimary
                                    ),
                                    modifier = Modifier.weight(0.85f)
                                ) {
                                    Text("Xem từ đầu", color = BusMovieColors.TextPrimary, modifier = Modifier.padding(vertical = 4.dp))
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (hasEpisodes) BusMovieBrushes.BrandGradient
                                            else androidx.compose.ui.graphics.SolidColor(BusMovieColors.SurfaceElevated)
                                        )
                                        .clickable(enabled = hasEpisodes) { onPlay(state.selectedServerIndex, 0, false) }
                                        .padding(vertical = 13.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White)
                                        Text(
                                            if (hasEpisodes) "Xem ngay" else "Phim sắp chiếu",
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (movie.synopsis.isNotBlank()) {
                        item {
                            Text(
                                movie.synopsis,
                                style = MaterialTheme.typography.bodyMedium,
                                color = BusMovieColors.TextSecondary,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }

                    if (movie.categories.isNotEmpty() || movie.countries.isNotEmpty() ||
                        movie.directors.isNotEmpty() || movie.actors.isNotEmpty()
                    ) {
                        item {
                            Surface(
                                color = BusMovieColors.Surface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, BusMovieColors.Outline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    val cats = movie.categories.joinToString { it.name }
                                    val ctries = movie.countries.joinToString { it.name }
                                    if (cats.isNotBlank()) Text("Thể loại: $cats", style = MaterialTheme.typography.labelMedium, color = BusMovieColors.TextSecondary)
                                    if (ctries.isNotBlank()) Text("Quốc gia: $ctries", style = MaterialTheme.typography.labelMedium, color = BusMovieColors.TextSecondary)
                                    if (movie.directors.isNotEmpty()) Text("Đạo diễn: ${movie.directors.joinToString()}", style = MaterialTheme.typography.labelMedium, color = BusMovieColors.TextSecondary)
                                    if (movie.actors.isNotEmpty()) Text("Diễn viên: ${movie.actors.take(8).joinToString()}", style = MaterialTheme.typography.labelMedium, color = BusMovieColors.TextSecondary)
                                }
                            }
                        }
                    }

                    if (movie.servers.isNotEmpty()) {
                        item {
                            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                                Text("Phiên bản & Server", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = BusMovieColors.TextPrimary)
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    movie.servers.forEachIndexed { idx, srv ->
                                        FilterChip(
                                            selected = idx == state.selectedServerIndex,
                                            onClick = { viewModel.selectServer(idx) },
                                            label = { Text("${srv.serverName} (${srv.audioVersion.label})") },
                                            colors = FilterChipDefaults.filterChipColors(
                                                containerColor = BusMovieColors.SurfaceElevated,
                                                labelColor = BusMovieColors.TextPrimary,
                                                selectedContainerColor = BusMovieColors.Primary,
                                                selectedLabelColor = Color.White
                                            )
                                        )
                                    }
                                }
                            }
                        }

                        selectedServer?.let { srv ->
                            item {
                                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                                    Text("Danh sách tập (${srv.episodes.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = BusMovieColors.TextPrimary)
                                    Spacer(Modifier.height(10.dp))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        srv.episodes.forEachIndexed { epIdx, ep ->
                                            val isSavedEp = savedProgress?.episodeSlug == ep.slug
                                            val isUnavailable = ep.source is PlaybackSource.Unavailable
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = when {
                                                    isSavedEp -> BusMovieColors.Primary.copy(alpha = 0.30f)
                                                    isUnavailable -> BusMovieColors.Surface
                                                    else -> BusMovieColors.SurfaceElevated
                                                },
                                                modifier = Modifier
                                                    .border(
                                                        width = 1.dp,
                                                        color = if (isSavedEp) BusMovieColors.BrandCyan else BusMovieColors.Outline,
                                                        shape = RoundedCornerShape(10.dp)
                                                    )
                                                    .clickable(enabled = !isUnavailable) {
                                                        onPlay(state.selectedServerIndex, epIdx, isSavedEp)
                                                    }
                                            ) {
                                                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)) {
                                                    Text(
                                                        ep.name,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = if (isSavedEp) FontWeight.Bold else FontWeight.Medium,
                                                        color = if (isUnavailable) BusMovieColors.TextSecondary else BusMovieColors.TextPrimary
                                                    )
                                                    if (isUnavailable) {
                                                        Text("Sắp có", style = MaterialTheme.typography.labelSmall, color = BusMovieColors.TextSecondary)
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
            }
        }

        // Floating Back & Favorite top overlay
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                color = BusMovieColors.GlassSurface,
                shape = CircleShape,
                border = BorderStroke(1.dp, BusMovieColors.Outline)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại", tint = BusMovieColors.TextPrimary)
                }
            }
            state.movie?.let {
                Surface(
                    color = BusMovieColors.GlassSurface,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, BusMovieColors.Outline)
                ) {
                    IconButton(onClick = { viewModel.toggleFavorite() }, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Yêu thích",
                            tint = if (isFavorite) BusMovieColors.ErrorRed else BusMovieColors.TextPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailBadge(text: String, color: Color) {
    Surface(
        color = BusMovieColors.SurfaceElevated,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, BusMovieColors.Outline)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}
