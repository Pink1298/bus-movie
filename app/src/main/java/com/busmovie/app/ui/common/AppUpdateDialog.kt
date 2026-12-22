package com.busmovie.app.ui.common

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.busmovie.app.core.update.AppUpdateManager
import com.busmovie.app.core.update.AppUpdateUiState
import com.busmovie.app.ui.theme.BusMovieColors
import java.io.File
import java.util.Locale

@Composable
fun AppUpdateHost(
    updateManager: AppUpdateManager,
    isTvMode: Boolean
) {
    val state by updateManager.state.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var launchError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(lifecycleOwner, updateManager) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                updateManager.onHostResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state) {
        if (state is AppUpdateUiState.ReadyToInstall) {
            val ready = state as AppUpdateUiState.ReadyToInstall
            launchError = launchApkInstaller(context, updateManager, ready.apkFile)
        } else {
            launchError = null
        }
    }

    val shouldShowDialog = when (val s = state) {
        is AppUpdateUiState.Available,
        is AppUpdateUiState.Downloading,
        is AppUpdateUiState.NeedsInstallPermission,
        is AppUpdateUiState.ReadyToInstall -> true
        is AppUpdateUiState.Error -> !s.silent
        else -> false
    }
    if (!shouldShowDialog) return

    val primaryFocus = remember { FocusRequester() }
    val isMandatory = when (val s = state) {
        is AppUpdateUiState.Available -> s.release.mandatory
        is AppUpdateUiState.Downloading -> s.release.mandatory
        is AppUpdateUiState.NeedsInstallPermission -> s.release.mandatory
        is AppUpdateUiState.ReadyToInstall -> s.release.mandatory
        else -> false
    }

    Dialog(
        onDismissRequest = {
            if (!isMandatory && state !is AppUpdateUiState.Downloading) {
                updateManager.dismiss(skipThisVersion = false)
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = !isMandatory && state !is AppUpdateUiState.Downloading,
            dismissOnClickOutside = !isMandatory && state !is AppUpdateUiState.Downloading
        )
    ) {
        Surface(
            color = BusMovieColors.Surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, BusMovieColors.Outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (val s = state) {
                    is AppUpdateUiState.Available -> {
                        val sizeText = s.release.fileSizeBytes?.let { " · ${formatBytesMb(it)}" }.orEmpty()
                        Text(
                            text = "Có bản cập nhật mới",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = BusMovieColors.TextPrimary
                        )
                        Text(
                            text = "BusMovie v${s.release.versionName}$sizeText (bạn đang dùng v${updateManager.currentVersionName})",
                            style = MaterialTheme.typography.bodySmall,
                            color = BusMovieColors.BrandCyan,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (s.release.releaseNotes.isNotBlank()) {
                            Surface(
                                color = BusMovieColors.SurfaceElevated,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, BusMovieColors.Outline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 180.dp)
                            ) {
                                Text(
                                    text = s.release.releaseNotes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BusMovieColors.TextSecondary,
                                    modifier = Modifier
                                        .verticalScroll(rememberScrollState())
                                        .padding(12.dp)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                        ) {
                            if (!s.release.mandatory) {
                                DialogSecondaryButton(
                                    label = "Để sau",
                                    onClick = { updateManager.dismiss(skipThisVersion = false) }
                                )
                                if (s.release.versionCode != null) {
                                    DialogSecondaryButton(
                                        label = "Bỏ qua bản này",
                                        onClick = { updateManager.dismiss(skipThisVersion = true) }
                                    )
                                }
                            }
                            DialogPrimaryButton(
                                label = "Cập nhật ngay",
                                modifier = Modifier.focusRequester(primaryFocus),
                                onClick = { updateManager.startDownload(s.release) }
                            )
                        }
                    }

                    is AppUpdateUiState.Downloading -> {
                        val pct = if (s.progressFraction >= 0f) {
                            "${(s.progressFraction * 100).toInt()}%"
                        } else {
                            ""
                        }
                        val bytesText = if (s.totalBytes > 0L) {
                            "${formatBytesMb(s.downloadedBytes)} / ${formatBytesMb(s.totalBytes)}"
                        } else {
                            formatBytesMb(s.downloadedBytes)
                        }
                        Text(
                            text = "Đang tải BusMovie v${s.release.versionName}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = BusMovieColors.TextPrimary
                        )
                        if (s.progressFraction >= 0f) {
                            LinearProgressIndicator(
                                progress = { s.progressFraction },
                                color = BusMovieColors.BrandCyan,
                                trackColor = BusMovieColors.Outline,
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(
                                color = BusMovieColors.BrandCyan,
                                trackColor = BusMovieColors.Outline,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Text(
                            text = listOf(pct, bytesText).filter { it.isNotEmpty() }.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = BusMovieColors.TextSecondary
                        )
                        if (!s.release.mandatory) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                DialogSecondaryButton(
                                    label = "Hủy tải",
                                    modifier = Modifier.focusRequester(primaryFocus),
                                    onClick = { updateManager.cancelDownload() }
                                )
                            }
                        }
                    }

                    is AppUpdateUiState.NeedsInstallPermission -> {
                        Text(
                            text = "Cần cấp quyền cài đặt",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = BusMovieColors.TextPrimary
                        )
                        Text(
                            text = "Đã tải xong BusMovie v${s.release.versionName}. Lần đầu cập nhật, vui lòng bật \"Cho phép cài đặt ứng dụng không xác định\" cho BusMovie rồi quay lại.",
                            style = MaterialTheme.typography.bodySmall,
                            color = BusMovieColors.TextSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                        ) {
                            if (!s.release.mandatory) {
                                DialogSecondaryButton(
                                    label = "Đóng",
                                    onClick = { updateManager.dismiss() }
                                )
                            }
                            DialogPrimaryButton(
                                label = "Mở cài đặt cấp quyền",
                                modifier = Modifier.focusRequester(primaryFocus),
                                onClick = {
                                    val settingsIntent = updateManager.buildUnknownSourcesSettingsIntent()
                                    val opened = if (settingsIntent != null) {
                                        runCatching { context.startActivity(settingsIntent) }.isSuccess
                                    } else {
                                        false
                                    }
                                    if (!opened) {
                                        launchError = launchApkInstaller(context, updateManager, s.apkFile)
                                    }
                                }
                            )
                        }
                        launchError?.let { err ->
                            Text(err, style = MaterialTheme.typography.bodySmall, color = BusMovieColors.ErrorRed)
                        }
                    }

                    is AppUpdateUiState.ReadyToInstall -> {
                        Text(
                            text = "Sẵn sàng cài đặt v${s.release.versionName}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = BusMovieColors.TextPrimary
                        )
                        Text(
                            text = "Nếu trình cài đặt Android chưa tự mở, bấm \"Cài đặt ngay\" để cập nhật đè (giữ nguyên toàn bộ lịch sử xem & yêu thích).",
                            style = MaterialTheme.typography.bodySmall,
                            color = BusMovieColors.TextSecondary
                        )
                        launchError?.let { err ->
                            Text(err, style = MaterialTheme.typography.bodySmall, color = BusMovieColors.ErrorRed)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                        ) {
                            if (!s.release.mandatory) {
                                DialogSecondaryButton(
                                    label = "Đóng",
                                    onClick = { updateManager.dismiss() }
                                )
                            }
                            DialogPrimaryButton(
                                label = "Cài đặt ngay",
                                modifier = Modifier.focusRequester(primaryFocus),
                                onClick = {
                                    launchError = launchApkInstaller(context, updateManager, s.apkFile)
                                }
                            )
                        }
                    }

                    is AppUpdateUiState.Error -> {
                        Text(
                            text = "Lỗi cập nhật",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = BusMovieColors.ErrorRed
                        )
                        Text(
                            text = s.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = BusMovieColors.TextSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                        ) {
                            DialogSecondaryButton(
                                label = "Đóng",
                                onClick = { updateManager.dismiss() }
                            )
                            DialogPrimaryButton(
                                label = "Thử lại",
                                modifier = Modifier.focusRequester(primaryFocus),
                                onClick = {
                                    if (s.release != null) {
                                        updateManager.startDownload(s.release)
                                    } else {
                                        updateManager.checkForUpdates(silent = false)
                                    }
                                }
                            )
                        }
                    }

                    else -> Unit
                }
            }
        }
    }

    LaunchedEffect(state, isTvMode) {
        if (isTvMode) {
            runCatching { primaryFocus.requestFocus() }
        }
    }
}

@Composable
private fun DialogPrimaryButton(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (focused) BusMovieColors.PrimaryHover else BusMovieColors.Primary,
            contentColor = Color.White
        ),
        border = if (focused) BorderStroke(2.dp, BusMovieColors.FocusBorder) else null,
        modifier = modifier.onFocusChanged { focused = it.isFocused }
    ) {
        Text(label, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun DialogSecondaryButton(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    OutlinedButton(
        onClick = onClick,
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = if (focused) BusMovieColors.FocusBorder else BusMovieColors.Outline
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (focused) BusMovieColors.SurfaceFocus else BusMovieColors.SurfaceElevated,
            contentColor = BusMovieColors.TextPrimary
        ),
        modifier = modifier.onFocusChanged { focused = it.isFocused }
    ) {
        Text(label)
    }
}

private fun launchApkInstaller(
    context: Context,
    updateManager: AppUpdateManager,
    apkFile: File
): String? {
    return runCatching {
        val intent: Intent = updateManager.buildInstallApkIntent(apkFile)
        context.startActivity(intent)
        null
    }.getOrElse { err ->
        "Không mở được trình cài đặt APK (${err.localizedMessage ?: err.javaClass.simpleName})."
    }
}

private fun formatBytesMb(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.2f MB", mb)
}
