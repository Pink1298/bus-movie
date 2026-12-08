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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import com.busmovie.app.BuildConfig
import com.busmovie.app.R
import com.busmovie.app.core.data.local.IntroSkipPreset
import com.busmovie.app.core.data.local.QualityCapMode
import com.busmovie.app.ui.theme.BusMovieColors
import com.busmovie.app.ui.viewmodel.SettingsViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MobileSettingsScreen(
    viewModel: SettingsViewModel
) {
    val prefs by viewModel.preferences.collectAsState()
    val caps = viewModel.capabilities
    val env = viewModel.tvEnvironment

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
