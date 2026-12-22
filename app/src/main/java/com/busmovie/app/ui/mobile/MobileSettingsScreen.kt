package com.busmovie.app.ui.mobile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import com.busmovie.app.BuildConfig
import com.busmovie.app.R
import com.busmovie.app.core.data.local.IntroSkipPreset
import com.busmovie.app.core.data.local.MovieSourceMode
import com.busmovie.app.core.data.local.QualityCapMode
import com.busmovie.app.core.data.local.SubtitleBackgroundOpacity
import com.busmovie.app.core.data.local.SubtitleEdgeStyle
import com.busmovie.app.core.data.local.SubtitleTextColor
import com.busmovie.app.core.data.local.SubtitleTextSize
import com.busmovie.app.core.data.local.SubtitleVerticalPosition
import com.busmovie.app.core.platform.CrashReporter
import com.busmovie.app.core.update.AppUpdateUiState
import com.busmovie.app.ui.common.SubtitlePreviewBox
import com.busmovie.app.ui.theme.BusMovieColors
import com.busmovie.app.ui.viewmodel.SettingsViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MobileSettingsScreen(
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
        modifier = Modifier
            .fillMaxSize()
            .background(BusMovieColors.Background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Surface(
                color = BusMovieColors.Surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, BusMovieColors.Outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Image(
                        painter = painterResource(R.drawable.logo_app),
                        contentDescription = "BusMovie",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.height(34.dp)
                    )
                    Text(
                        text = "Phiên bản ${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelMedium,
                        color = BusMovieColors.TextSecondary
                    )
                }
            }
        }

        item { SettingsSectionTitle("Giao diện") }

        item {
            SettingToggleCard(
                title = "Giao diện TV (cho TV Box)",
                subtitle = "Chuyển sang bố cục tối ưu điều khiển bằng remote từ xa. Thiết bị TV hệ thống: ${if (env.isSystemTv) "Có" else "Không"}.",
                checked = prefs.forceTvUi,
                onCheckedChange = { viewModel.setForceTvUi(it) }
            )
        }

        item { SettingsSectionTitle("Nguồn phim (Chính & Dự phòng)") }

        item {
            Surface(
                color = BusMovieColors.SurfaceElevated,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(
                    1.dp,
                    if (activeSource.isFallbackActive) BusMovieColors.AccentGold else BusMovieColors.Outline
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Nguồn dữ liệu phim",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = BusMovieColors.TextPrimary
                        )
                        Text(
                            text = if (activeSource.isFallbackActive) {
                                "Dự phòng: ${activeSource.provider.displayName}"
                            } else {
                                "Đang dùng: ${activeSource.provider.displayName}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (activeSource.isFallbackActive) BusMovieColors.AccentGold else BusMovieColors.BrandCyan
                        )
                    }
                    Text(
                        "Tự động chuyển sang nguồn KKPhim nếu VSMOV gặp sự cố mất kết nối hoặc quá tải.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BusMovieColors.TextSecondary
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MovieSourceMode.entries.forEach { mode ->
                            FilterChip(
                                selected = prefs.movieSourceMode == mode,
                                onClick = { viewModel.setMovieSourceMode(mode) },
                                label = { Text(mode.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = BusMovieColors.Surface,
                                    labelColor = BusMovieColors.TextPrimary,
                                    selectedContainerColor = BusMovieColors.Primary,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                }
            }
        }

        item { SettingsSectionTitle("Chất lượng & Đường truyền") }

        item {
            Surface(
                color = BusMovieColors.SurfaceElevated,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, BusMovieColors.Outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Giới hạn chất lượng video (Tự động ABR)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = BusMovieColors.TextPrimary
                    )
                    Text(
                        "Chọn trần chất lượng tối đa để phát mượt theo tốc độ đường truyền của bạn.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BusMovieColors.TextSecondary
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QualityCapMode.entries.forEach { mode ->
                            FilterChip(
                                selected = prefs.qualityCapMode == mode,
                                onClick = { viewModel.setQualityCapMode(mode) },
                                label = { Text(mode.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = BusMovieColors.Surface,
                                    labelColor = BusMovieColors.TextPrimary,
                                    selectedContainerColor = BusMovieColors.Primary,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                }
            }
        }

        item {
            SettingToggleCard(
                title = "Giới hạn 720p trên mạng di động (4G/5G)",
                subtitle = "Tự động hạ trần xuống 720p khi xem qua dữ liệu di động để tránh giật và tiết kiệm dung lượng.",
                checked = prefs.limitCellularTo720p,
                onCheckedChange = { viewModel.setLimitCellularTo720p(it) }
            )
        }

        item { SettingsSectionTitle("Trình phát") }

        item {
            SettingToggleCard(
                title = "Tự chuyển tập tiếp theo",
                subtitle = "Đếm ngược 8 giây khi hết tập và cho phép bấm Hủy.",
                checked = prefs.autoPlayNext,
                onCheckedChange = { viewModel.setAutoPlayNext(it) }
            )
        }

        item {
            Surface(
                color = BusMovieColors.SurfaceElevated,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, BusMovieColors.Outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Thời gian bỏ qua giới thiệu (Intro)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = BusMovieColors.TextPrimary
                    )
                    Text(
                        "Mốc tua nhanh khi bấm \"Bỏ qua giới thiệu\" ở đầu phim.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BusMovieColors.TextSecondary
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IntroSkipPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = prefs.introSkipSeconds == preset.seconds,
                                onClick = { viewModel.setIntroSkipSeconds(preset.seconds) },
                                label = { Text(preset.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = BusMovieColors.Surface,
                                    labelColor = BusMovieColors.TextPrimary,
                                    selectedContainerColor = BusMovieColors.Primary,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                }
            }
        }

        item {
            SettingToggleCard(
                title = "Tự động bỏ qua giới thiệu",
                subtitle = "Tự động tua qua đoạn mở đầu khi bắt đầu tập phim mới.",
                checked = prefs.autoSkipIntro,
                onCheckedChange = { viewModel.setAutoSkipIntro(it) }
            )
        }

        item {
            SettingToggleCard(
                title = "Chế độ bộ đệm tiết kiệm RAM",
                subtitle = "Tối ưu bộ nhớ đệm cho thiết bị cấu hình thấp (RAM thiết bị: ${caps.totalRamMb} MB).",
                checked = prefs.lowRamBufferMode,
                onCheckedChange = { viewModel.setLowRamBufferMode(it) }
            )
        }

        item { SettingsSectionTitle("Phụ đề") }

        item {
            SettingToggleCard(
                title = "Hiển thị phụ đề mặc định",
                subtitle = "Tự động bật phụ đề tiếng Việt khi phim có nguồn phụ đề rời.",
                checked = prefs.subtitlesEnabled,
                onCheckedChange = { viewModel.setSubtitlesEnabled(it) }
            )
        }

        item {
            Surface(
                color = BusMovieColors.SurfaceElevated,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, BusMovieColors.Outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Tùy chỉnh hiển thị phụ đề",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = BusMovieColors.TextPrimary
                        )
                        OutlinedButton(
                            onClick = { viewModel.resetSubtitleStyle() },
                            border = BorderStroke(1.dp, BusMovieColors.Outline)
                        ) {
                            Text("Mặc định", color = BusMovieColors.TextPrimary)
                        }
                    }
                    SubtitlePreviewBox(style = prefs.subtitleStyle)
                    SubtitleChipGroup(
                        title = "Cỡ chữ",
                        options = SubtitleTextSize.entries,
                        selected = prefs.subtitleStyle.textSize,
                        label = { it.label },
                        onSelect = { viewModel.setSubtitleTextSize(it) }
                    )
                    SubtitleChipGroup(
                        title = "Màu chữ",
                        options = SubtitleTextColor.entries,
                        selected = prefs.subtitleStyle.textColor,
                        label = { it.label },
                        onSelect = { viewModel.setSubtitleTextColor(it) }
                    )
                    SubtitleChipGroup(
                        title = "Nền phụ đề",
                        options = SubtitleBackgroundOpacity.entries,
                        selected = prefs.subtitleStyle.backgroundOpacity,
                        label = { it.label },
                        onSelect = { viewModel.setSubtitleBackgroundOpacity(it) }
                    )
                    SubtitleChipGroup(
                        title = "Viền & Đổ bóng",
                        options = SubtitleEdgeStyle.entries,
                        selected = prefs.subtitleStyle.edgeStyle,
                        label = { it.label },
                        onSelect = { viewModel.setSubtitleEdgeStyle(it) }
                    )
                    SubtitleChipGroup(
                        title = "Vị trí dọc",
                        options = SubtitleVerticalPosition.entries,
                        selected = prefs.subtitleStyle.verticalPosition,
                        label = { it.label },
                        onSelect = { viewModel.setSubtitleVerticalPosition(it) }
                    )
                }
            }
        }

        item { SettingsSectionTitle("Cập nhật ứng dụng") }

        item {
            val statusText = when (val s = updateState) {
                is AppUpdateUiState.Checking -> "Đang kiểm tra bản cập nhật mới..."
                is AppUpdateUiState.UpToDate -> "Bạn đang dùng phiên bản mới nhất (v${s.currentVersionName})."
                is AppUpdateUiState.Available -> "Có bản mới: v${s.release.versionName}"
                is AppUpdateUiState.Downloading -> "Đang tải v${s.release.versionName}..."
                is AppUpdateUiState.NeedsInstallPermission -> "Chờ cấp quyền cài đặt APK."
                is AppUpdateUiState.ReadyToInstall -> "Sẵn sàng cài đặt v${s.release.versionName}."
                is AppUpdateUiState.Error -> if (s.silent) "Tự động kiểm tra bản mới qua GitHub Releases." else s.message
                AppUpdateUiState.Idle -> "Tự động kiểm tra bản mới qua GitHub Releases."
            }
            val isBusy = updateState is AppUpdateUiState.Checking || updateState is AppUpdateUiState.Downloading
            Surface(
                color = BusMovieColors.SurfaceElevated,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, BusMovieColors.Outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            "Phiên bản hiện tại: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = BusMovieColors.TextPrimary
                        )
                        Text(
                            statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = when (updateState) {
                                is AppUpdateUiState.Available -> BusMovieColors.BrandCyan
                                is AppUpdateUiState.UpToDate -> BusMovieColors.SuccessGreen
                                is AppUpdateUiState.Error -> BusMovieColors.AccentGold
                                else -> BusMovieColors.TextSecondary
                            }
                        )
                    }
                    OutlinedButton(
                        enabled = !isBusy,
                        onClick = { viewModel.checkForUpdatesManual() },
                        border = BorderStroke(1.dp, BusMovieColors.BrandCyan)
                    ) {
                        Text(
                            if (updateState is AppUpdateUiState.Checking) "Đang kiểm..." else "Kiểm tra",
                            color = BusMovieColors.BrandCyan
                        )
                    }
                }
            }
        }

        item { SettingsSectionTitle("Thông tin thiết bị") }

        item {
            Surface(
                color = BusMovieColors.Surface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, BusMovieColors.Outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Màn hình / HDMI: ${caps.displayWidth}×${caps.displayHeight}", style = MaterialTheme.typography.bodySmall, color = BusMovieColors.TextSecondary)
                    Text("Giải mã phần cứng tối đa: ${caps.maxHardwareDecodeHeight}p", style = MaterialTheme.typography.bodySmall, color = BusMovieColors.TextSecondary)
                    Text(
                        "Codec 4K hỗ trợ: ${if (caps.supported4kCodecs.isEmpty()) "Tối đa 1080p" else caps.supported4kCodecs.joinToString()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = BusMovieColors.BrandCyan
                    )
                }
            }
        }

        lastCrash?.let { crashText ->
            item { SettingsSectionTitle("Nhật ký lỗi gần nhất") }
            item {
                Surface(
                    color = BusMovieColors.Surface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, BusMovieColors.ErrorRed),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(crashText, style = MaterialTheme.typography.bodySmall, color = BusMovieColors.TextSecondary)
                        OutlinedButton(
                            onClick = {
                                CrashReporter.clearLastCrash(context)
                                lastCrash = null
                            },
                            border = BorderStroke(1.dp, BusMovieColors.Outline)
                        ) {
                            Text("Xóa nhật ký", color = BusMovieColors.TextPrimary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = BusMovieColors.BrandCyan,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@Composable
private fun SettingToggleCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        color = BusMovieColors.SurfaceElevated,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, BusMovieColors.Outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = BusMovieColors.TextPrimary)
                Spacer(Modifier.height(4.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = BusMovieColors.TextSecondary)
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = BusMovieColors.Primary
                )
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> SubtitleChipGroup(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = BusMovieColors.BrandCyan
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { opt ->
                FilterChip(
                    selected = opt == selected,
                    onClick = { onSelect(opt) },
                    label = { Text(label(opt)) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = BusMovieColors.Surface,
                        labelColor = BusMovieColors.TextPrimary,
                        selectedContainerColor = BusMovieColors.Primary,
                        selectedLabelColor = Color.White
                    )
                )
            }
        }
    }
}
