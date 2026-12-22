package com.busmovie.app.ui.tv

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.busmovie.app.BuildConfig
import com.busmovie.app.R
import com.busmovie.app.core.data.local.IntroSkipPreset
import com.busmovie.app.core.model.WatchProgress
import com.busmovie.app.core.platform.CrashReporter
import com.busmovie.app.core.update.AppUpdateUiState
import com.busmovie.app.ui.common.SubtitlePreviewBox
import com.busmovie.app.ui.common.formatDurationMs
import com.busmovie.app.ui.theme.BusMovieColors
import com.busmovie.app.ui.viewmodel.HomeViewModel
import com.busmovie.app.ui.viewmodel.SettingsViewModel

@Composable
fun TvFavoritesScreen(
    homeViewModel: HomeViewModel,
    onMovieClick: (String) -> Unit,
    onResumeClick: (WatchProgress) -> Unit
) {
    val favorites by homeViewModel.favorites.collectAsState()
    val history by homeViewModel.continueWatching.collectAsState()
    var tab by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TvActionButton("Yêu thích (${favorites.size})", selected = tab == 0) { tab = 0 }
            TvActionButton("Lịch sử xem (${history.size})", selected = tab == 1) { tab = 1 }
        }

        if (tab == 0) {
            if (favorites.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Chưa có phim yêu thích", fontSize = 18.sp, color = BusMovieColors.TextSecondary)
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(favorites, key = { it.movieSlug }) { fav ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                onClick = { onMovieClick(fav.movieSlug) },
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = BusMovieColors.SurfaceElevated,
                                    focusedContainerColor = BusMovieColors.SurfaceFocus
                                ),
                                border = ClickableSurfaceDefaults.border(
                                    border = Border(BorderStroke(1.dp, BusMovieColors.Outline)),
                                    focusedBorder = Border(BorderStroke(2.dp, BusMovieColors.FocusBorder))
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .tvTapSupport { onMovieClick(fav.movieSlug) }
                            ) {
                                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    AsyncImage(
                                        model = fav.posterUrl ?: fav.backdropUrl,
                                        contentDescription = fav.movieName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.width(64.dp).height(90.dp).clip(RoundedCornerShape(8.dp))
                                    )
                                    Column {
                                        Text(fav.movieName, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = BusMovieColors.TextPrimary)
                                        Text(fav.originName, fontSize = 14.sp, color = BusMovieColors.TextSecondary)
                                    }
                                }
                            }
                            TvActionButton("Xóa", selected = false) { homeViewModel.removeFavorite(fav.movieSlug) }
                        }
                    }
                }
            }
        } else {
            if (history.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Chưa có lịch sử xem", fontSize = 18.sp, color = BusMovieColors.TextSecondary)
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(history, key = { it.movieSlug }) { prog ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                onClick = { onResumeClick(prog) },
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = BusMovieColors.SurfaceElevated,
                                    focusedContainerColor = BusMovieColors.SurfaceFocus
                                ),
                                border = ClickableSurfaceDefaults.border(
                                    border = Border(BorderStroke(1.dp, BusMovieColors.Outline)),
                                    focusedBorder = Border(BorderStroke(2.dp, BusMovieColors.FocusBorder))
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .tvTapSupport { onResumeClick(prog) }
                            ) {
                                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    AsyncImage(
                                        model = prog.posterUrl,
                                        contentDescription = prog.movieName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.width(64.dp).height(90.dp).clip(RoundedCornerShape(8.dp))
                                    )
                                    Column {
                                        Text(prog.movieName, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = BusMovieColors.TextPrimary)
                                        Text("${prog.episodeName} · ${formatDurationMs(prog.positionMs)}", fontSize = 14.sp, color = BusMovieColors.BrandCyan)
                                    }
                                }
                            }
                            TvActionButton("Xóa", selected = false) { homeViewModel.removeProgress(prog.movieSlug) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TvSettingsScreen(
    viewModel: SettingsViewModel
) {
    val prefs by viewModel.preferences.collectAsState()
    val activeSource by viewModel.activeSource.collectAsState()
    val updateState by viewModel.updateState.collectAsState()
    val caps = viewModel.capabilities
    val env = viewModel.tvEnvironment
    val context = LocalContext.current
    var lastCrash by remember { mutableStateOf(CrashReporter.readLastCrash(context)) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Cài đặt", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = BusMovieColors.TextPrimary)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Image(
                        painter = painterResource(R.drawable.logo_app),
                        contentDescription = "BusMovie",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.height(30.dp)
                    )
                    Text("v${BuildConfig.VERSION_NAME}", fontSize = 13.sp, color = BusMovieColors.TextSecondary)
                }
            }
        }

        item {
            TvToggleRow(
                title = "Giao diện TV (cho TV Box)",
                subtitle = "Nhấn OK để chuyển đổi giữa giao diện TV và di động. TV hệ thống: ${if (env.isSystemTv) "Có" else "Không"}.",
                checked = prefs.forceTvUi,
                onToggle = { viewModel.setForceTvUi(!prefs.forceTvUi) }
            )
        }

        item {
            val activeLabel = if (activeSource.isFallbackActive) {
                "Đang dùng dự phòng: ${activeSource.provider.displayName}"
            } else {
                "Đang dùng: ${activeSource.provider.displayName}"
            }
            TvCycleRow(
                title = "Nguồn phim (Chính & Dự phòng)",
                subtitle = "$activeLabel · Nhấn OK để đổi chế độ chuyển nguồn tự động.",
                value = prefs.movieSourceMode.label,
                onCycle = { viewModel.cycleMovieSourceMode() }
            )
        }

        item {
            Surface(
                onClick = { viewModel.cycleQualityCapMode() },
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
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
                    .tvTapSupport { viewModel.cycleQualityCapMode() }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                        Text("Giới hạn chất lượng video (Tự động ABR)", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = BusMovieColors.TextPrimary)
                        Text("Nhấn OK để đổi trần chất lượng tối đa theo đường truyền.", fontSize = 14.sp, color = BusMovieColors.TextSecondary)
                    }
                    Text(
                        text = prefs.qualityCapMode.label,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = BusMovieColors.BrandCyan
                    )
                }
            }
        }

        item {
            TvToggleRow(
                title = "Giới hạn 720p khi dùng mạng di động / đo lưu lượng",
                subtitle = "Tự hạ trần xuống 720p khi phát qua hotspot/4G để tránh giật và tiết kiệm dung lượng.",
                checked = prefs.limitCellularTo720p,
                onToggle = { viewModel.setLimitCellularTo720p(!prefs.limitCellularTo720p) }
            )
        }

        item {
            TvToggleRow(
                title = "Tự chuyển tập tiếp theo",
                subtitle = "Đếm ngược 8 giây khi kết thúc tập và cho phép bấm Hủy.",
                checked = prefs.autoPlayNext,
                onToggle = { viewModel.setAutoPlayNext(!prefs.autoPlayNext) }
            )
        }

        item {
            Surface(
                onClick = { viewModel.cycleIntroSkipSeconds() },
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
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
                    .tvTapSupport { viewModel.cycleIntroSkipSeconds() }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                        Text("Thời gian bỏ qua giới thiệu (Intro)", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = BusMovieColors.TextPrimary)
                        Text("Nhấn OK để đổi mốc tua khi bấm \"Bỏ qua giới thiệu\".", fontSize = 14.sp, color = BusMovieColors.TextSecondary)
                    }
                    Text(
                        text = IntroSkipPreset.fromSeconds(prefs.introSkipSeconds).label,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = BusMovieColors.BrandCyan
                    )
                }
            }
        }

        item {
            TvToggleRow(
                title = "Tự động bỏ qua giới thiệu",
                subtitle = "Tự tua qua phần mở đầu khi bắt đầu tập mới (không cần bấm OK).",
                checked = prefs.autoSkipIntro,
                onToggle = { viewModel.setAutoSkipIntro(!prefs.autoSkipIntro) }
            )
        }

        item {
            TvToggleRow(
                title = "Chế độ bộ đệm tiết kiệm RAM",
                subtitle = "Tối ưu bộ nhớ cho TV Box cấu hình thấp (RAM máy: ${caps.totalRamMb} MB).",
                checked = prefs.lowRamBufferMode,
                onToggle = { viewModel.setLowRamBufferMode(!prefs.lowRamBufferMode) }
            )
        }

        item {
            TvToggleRow(
                title = "Hiển thị phụ đề mặc định",
                subtitle = "Tự động bật phụ đề tiếng Việt khi phim có nguồn phụ đề rời.",
                checked = prefs.subtitlesEnabled,
                onToggle = { viewModel.setSubtitlesEnabled(!prefs.subtitlesEnabled) }
            )
        }

        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                colors = SurfaceDefaults.colors(containerColor = BusMovieColors.Surface),
                border = Border(BorderStroke(1.dp, BusMovieColors.Outline)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Xem trước phụ đề", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = BusMovieColors.TextPrimary)
                        TvActionButton("Đặt lại mặc định", selected = false) {
                            viewModel.resetSubtitleStyle()
                        }
                    }
                    SubtitlePreviewBox(style = prefs.subtitleStyle)
                }
            }
        }

        item {
            TvCycleRow(
                title = "Cỡ chữ phụ đề",
                subtitle = "Nhấn OK để thay đổi kích thước chữ phụ đề.",
                value = prefs.subtitleStyle.textSize.label,
                onCycle = { viewModel.cycleSubtitleTextSize() }
            )
        }

        item {
            TvCycleRow(
                title = "Màu chữ phụ đề",
                subtitle = "Nhấn OK để đổi màu chữ (Trắng, Vàng, Xanh ngọc, Xanh lá).",
                value = prefs.subtitleStyle.textColor.label,
                onCycle = { viewModel.cycleSubtitleTextColor() }
            )
        }

        item {
            TvCycleRow(
                title = "Nền phụ đề",
                subtitle = "Nhấn OK để chỉnh độ tối hộp nền phía sau phụ đề.",
                value = prefs.subtitleStyle.backgroundOpacity.label,
                onCycle = { viewModel.cycleSubtitleBackgroundOpacity() }
            )
        }

        item {
            TvCycleRow(
                title = "Viền & Đổ bóng phụ đề",
                subtitle = "Nhấn OK để đổi kiểu viền giúp chữ nổi bật hơn.",
                value = prefs.subtitleStyle.edgeStyle.label,
                onCycle = { viewModel.cycleSubtitleEdgeStyle() }
            )
        }

        item {
            TvCycleRow(
                title = "Vị trí dọc phụ đề",
                subtitle = "Nhấn OK để chỉnh khoảng cách phụ đề so với mép dưới màn hình.",
                value = prefs.subtitleStyle.verticalPosition.label,
                onCycle = { viewModel.cycleSubtitleVerticalPosition() }
            )
        }

        item {
            val statusLabel = when (val s = updateState) {
                is AppUpdateUiState.Checking -> "Đang kiểm tra..."
                is AppUpdateUiState.UpToDate -> "Mới nhất (v${s.currentVersionName})"
                is AppUpdateUiState.Available -> "Có bản v${s.release.versionName}"
                is AppUpdateUiState.Downloading -> "Đang tải..."
                is AppUpdateUiState.NeedsInstallPermission -> "Chờ cấp quyền"
                is AppUpdateUiState.ReadyToInstall -> "Sẵn sàng cài"
                is AppUpdateUiState.Error -> if (s.silent) "Kiểm tra ngay" else "Lỗi kết nối"
                AppUpdateUiState.Idle -> "Kiểm tra ngay"
            }
            TvCycleRow(
                title = "Cập nhật ứng dụng (v${BuildConfig.VERSION_NAME})",
                subtitle = "Nhấn OK để kiểm tra và tải bản BusMovie mới nhất từ GitHub (không cần chép USB).",
                value = statusLabel,
                onCycle = { viewModel.checkForUpdatesManual() }
            )
        }

        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                colors = SurfaceDefaults.colors(containerColor = BusMovieColors.Surface),
                border = Border(BorderStroke(1.dp, BusMovieColors.Outline)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Thông tin hiển thị & Phần cứng", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = BusMovieColors.TextPrimary)
                    Text("Độ phân giải HDMI/Màn hình: ${caps.displayWidth}×${caps.displayHeight}", fontSize = 14.sp, color = BusMovieColors.TextSecondary)
                    Text("Giải mã phần cứng tối đa: ${caps.maxHardwareDecodeHeight}p", fontSize = 14.sp, color = BusMovieColors.TextSecondary)
                    Text(
                        "Codec 4K hỗ trợ: ${if (caps.supported4kCodecs.isEmpty()) "Tối đa 1080p" else caps.supported4kCodecs.joinToString()}",
                        fontSize = 14.sp,
                        color = BusMovieColors.BrandCyan
                    )
                }
            }
        }

        lastCrash?.let { crashText ->
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    colors = SurfaceDefaults.colors(containerColor = BusMovieColors.Surface),
                    border = Border(BorderStroke(1.dp, BusMovieColors.ErrorRed)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Nhật ký lỗi gần nhất", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = BusMovieColors.ErrorRed)
                        Text(crashText, fontSize = 12.sp, color = BusMovieColors.TextSecondary)
                        TvActionButton("Xóa nhật ký", selected = false) {
                            CrashReporter.clearLastCrash(context)
                            lastCrash = null
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: () -> Unit
) {
    Surface(
        onClick = onToggle,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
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
            .tvTapSupport(onClick = onToggle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = BusMovieColors.TextPrimary)
                Text(subtitle, fontSize = 14.sp, color = BusMovieColors.TextSecondary)
            }
            Text(
                text = if (checked) "ĐANG BẬT" else "ĐANG TẮT",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = if (checked) BusMovieColors.SuccessGreen else BusMovieColors.TextSecondary
            )
        }
    }
}

@Composable
private fun TvCycleRow(
    title: String,
    subtitle: String,
    value: String,
    onCycle: () -> Unit
) {
    Surface(
        onClick = onCycle,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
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
            .tvTapSupport(onClick = onCycle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = BusMovieColors.TextPrimary)
                Text(subtitle, fontSize = 14.sp, color = BusMovieColors.TextSecondary)
            }
            Text(
                text = value,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = BusMovieColors.BrandCyan
            )
        }
    }
}
