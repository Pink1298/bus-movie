package com.busmovie.app.ui.mobile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.busmovie.app.core.model.WatchProgress
import com.busmovie.app.ui.common.formatDurationMs
import com.busmovie.app.ui.theme.BusMovieColors
import com.busmovie.app.ui.viewmodel.HomeViewModel

@Composable
fun MobileFavoritesScreen(
    homeViewModel: HomeViewModel,
    onMovieClick: (String) -> Unit,
    onResumeClick: (WatchProgress) -> Unit
) {
    val favorites by homeViewModel.favorites.collectAsState()
    val history by homeViewModel.continueWatching.collectAsState()
    var tabIdx by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BusMovieColors.Background)
    ) {
        TabRow(
            selectedTabIndex = tabIdx,
            containerColor = BusMovieColors.Surface,
            contentColor = BusMovieColors.BrandCyan,
            indicator = { tabPositions ->
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[tabIdx]),
                    color = BusMovieColors.BrandCyan
                )
            }
        ) {
            Tab(selected = tabIdx == 0, onClick = { tabIdx = 0 }, text = { Text("Yêu thích (${favorites.size})") })
            Tab(selected = tabIdx == 1, onClick = { tabIdx = 1 }, text = { Text("Lịch sử xem (${history.size})") })
        }

        if (tabIdx == 0) {
            if (favorites.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.FavoriteBorder, contentDescription = null, tint = BusMovieColors.TextSecondary, modifier = Modifier.size(44.dp))
                        Text("Chưa có phim yêu thích nào", color = BusMovieColors.TextSecondary)
                    }
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(favorites, key = { it.movieSlug }) { fav ->
                        Surface(
                            color = BusMovieColors.SurfaceElevated,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, BusMovieColors.Outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onMovieClick(fav.movieSlug) }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AsyncImage(
                                    model = fav.posterUrl ?: fav.backdropUrl,
                                    contentDescription = fav.movieName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .width(64.dp)
                                        .height(92.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        fav.movieName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = BusMovieColors.TextPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (fav.originName.isNotBlank()) {
                                        Text(fav.originName, style = MaterialTheme.typography.bodySmall, color = BusMovieColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    fav.year?.let {
                                        Text(it.toString(), style = MaterialTheme.typography.labelSmall, color = BusMovieColors.BrandCyan)
                                    }
                                }
                                IconButton(onClick = { homeViewModel.removeFavorite(fav.movieSlug) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Xóa", tint = BusMovieColors.TextSecondary)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (history.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.History, contentDescription = null, tint = BusMovieColors.TextSecondary, modifier = Modifier.size(44.dp))
                        Text("Chưa có lịch sử xem", color = BusMovieColors.TextSecondary)
                    }
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(history, key = { it.movieSlug }) { prog ->
                        Surface(
                            color = BusMovieColors.SurfaceElevated,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, BusMovieColors.Outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onResumeClick(prog) }
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AsyncImage(
                                        model = prog.posterUrl,
                                        contentDescription = prog.movieName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .width(64.dp)
                                            .height(92.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            prog.movieName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = BusMovieColors.TextPrimary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            "${prog.episodeName} · ${formatDurationMs(prog.positionMs)} / ${formatDurationMs(prog.durationMs)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = BusMovieColors.BrandCyan
                                        )
                                    }
                                    IconButton(onClick = { homeViewModel.removeProgress(prog.movieSlug) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Xóa", tint = BusMovieColors.TextSecondary)
                                    }
                                }
                                LinearProgressIndicator(
                                    progress = { prog.progressFraction },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp),
                                    color = BusMovieColors.BrandCyan,
                                    trackColor = BusMovieColors.Outline
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
