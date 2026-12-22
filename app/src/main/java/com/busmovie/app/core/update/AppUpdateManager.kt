package com.busmovie.app.core.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.busmovie.app.core.data.local.UserPreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

sealed interface AppUpdateUiState {
    data object Idle : AppUpdateUiState
    data class Checking(val silent: Boolean) : AppUpdateUiState
    data class UpToDate(val currentVersionName: String, val silent: Boolean) : AppUpdateUiState
    data class Available(val release: AppUpdateInfo) : AppUpdateUiState
    data class Downloading(
        val release: AppUpdateInfo,
        val progressFraction: Float,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : AppUpdateUiState
    data class NeedsInstallPermission(val release: AppUpdateInfo, val apkFile: File) : AppUpdateUiState
    data class ReadyToInstall(val release: AppUpdateInfo, val apkFile: File) : AppUpdateUiState
    data class Error(val message: String, val release: AppUpdateInfo?, val silent: Boolean) : AppUpdateUiState
}

class AppUpdateManager(
    context: Context,
    private val okHttpClient: OkHttpClient,
    private val preferencesRepository: UserPreferencesRepository,
    private val manifestUrl: String,
    private val githubReleaseUrl: String,
    val currentVersionCode: Int,
    val currentVersionName: String
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow<AppUpdateUiState>(AppUpdateUiState.Idle)
    val state: StateFlow<AppUpdateUiState> = _state.asStateFlow()

    private var checkJob: Job? = null
    private var downloadJob: Job? = null

    private val updatesDir: File
        get() = File(appContext.cacheDir, "updates").apply { if (!exists()) mkdirs() }

    fun cleanupOldApks() {
        scope.launch(Dispatchers.IO) {
            runCatching {
                val dir = File(appContext.cacheDir, "updates")
                if (dir.exists()) {
                    dir.listFiles()?.forEach { f ->
                        if (f.name.endsWith(".apk") || f.name.endsWith(".part")) {
                            f.delete()
                        }
                    }
                }
            }
        }
    }

    fun checkForUpdates(silent: Boolean) {
        if (_state.value is AppUpdateUiState.Downloading) return
        checkJob?.cancel()
        checkJob = scope.launch {
            _state.value = AppUpdateUiState.Checking(silent = silent)
            val result = withContext(Dispatchers.IO) { fetchLatestRelease() }
            result.fold(
                onSuccess = { release ->
                    if (release == null || !AppUpdatePolicy.isNewerVersion(release, currentVersionCode, currentVersionName)) {
                        _state.value = AppUpdateUiState.UpToDate(currentVersionName, silent = silent)
                        return@fold
                    }
                    val dismissedCode = runCatching {
                        preferencesRepository.preferences.first().dismissedUpdateVersionCode
                    }.getOrDefault(0)
                    val shouldSuppress = silent &&
                        !release.mandatory &&
                        release.versionCode != null &&
                        release.versionCode <= dismissedCode
                    _state.value = if (shouldSuppress) {
                        AppUpdateUiState.Idle
                    } else {
                        AppUpdateUiState.Available(release)
                    }
                },
                onFailure = { err ->
                    _state.value = if (silent) {
                        AppUpdateUiState.Idle
                    } else {
                        AppUpdateUiState.Error(
                            message = err.localizedMessage ?: "Không thể kiểm tra cập nhật. Vui lòng thử lại sau.",
                            release = null,
                            silent = false
                        )
                    }
                }
            )
        }
    }

    fun startDownload(release: AppUpdateInfo) {
        if (!AppUpdatePolicy.isValidHttpsUrl(release.apkUrl)) {
            _state.value = AppUpdateUiState.Error(
                message = "Liên kết tải bản cập nhật không hợp lệ.",
                release = release,
                silent = false
            )
            return
        }
        downloadJob?.cancel()
        downloadJob = scope.launch {
            _state.value = AppUpdateUiState.Downloading(
                release = release,
                progressFraction = 0f,
                downloadedBytes = 0L,
                totalBytes = release.fileSizeBytes ?: -1L
            )
            val result = withContext(Dispatchers.IO) { downloadAndVerifyApk(release) }
            result.fold(
                onSuccess = { apkFile ->
                    _state.value = if (canRequestPackageInstalls()) {
                        AppUpdateUiState.ReadyToInstall(release, apkFile)
                    } else {
                        AppUpdateUiState.NeedsInstallPermission(release, apkFile)
                    }
                },
                onFailure = { err ->
                    if (err is CancellationException) throw err
                    _state.value = AppUpdateUiState.Error(
                        message = err.localizedMessage ?: "Tải bản cập nhật thất bại. Vui lòng thử lại.",
                        release = release,
                        silent = false
                    )
                }
            )
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        cleanupOldApks()
        _state.value = AppUpdateUiState.Idle
    }

    fun dismiss(skipThisVersion: Boolean = false) {
        val current = _state.value
        val versionToSkip = (current as? AppUpdateUiState.Available)?.release?.versionCode
        if (skipThisVersion && versionToSkip != null && versionToSkip > 0) {
            scope.launch {
                preferencesRepository.setDismissedUpdateVersionCode(versionToSkip)
            }
        }
        _state.value = AppUpdateUiState.Idle
    }

    fun onHostResumed() {
        val current = _state.value
        if (current is AppUpdateUiState.NeedsInstallPermission) {
            if (!current.apkFile.exists()) {
                _state.value = AppUpdateUiState.Available(current.release)
            } else if (canRequestPackageInstalls()) {
                _state.value = AppUpdateUiState.ReadyToInstall(current.release, current.apkFile)
            }
        }
    }

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { appContext.packageManager.canRequestPackageInstalls() }.getOrDefault(true)
        } else {
            true
        }
    }

    fun buildUnknownSourcesSettingsIntent(): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${appContext.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            null
        }
    }

    fun buildInstallApkIntent(apkFile: File): Intent {
        val apkUri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun fetchLatestRelease(): Result<AppUpdateInfo?> = runCatching {
        var lastError: Throwable? = null
        // 1) Preferred manifest JSON on GitHub raw (no API rate limit)
        try {
            val req = Request.Builder()
                .url(manifestUrl)
                .header("Cache-Control", "no-cache")
                .get()
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    val parsed = AppUpdatePolicy.parseUpdateManifestJson(body)
                    if (parsed != null) return@runCatching parsed
                }
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            lastError = t
        }

        // 2) Fallback: GitHub Releases latest API
        try {
            val req = Request.Builder()
                .url(githubReleaseUrl)
                .header("Accept", "application/vnd.github+json")
                .get()
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    val parsed = AppUpdatePolicy.parseGitHubLatestReleaseJson(body)
                    if (parsed != null) return@runCatching parsed
                    return@runCatching null
                } else if (resp.code == 404) {
                    return@runCatching null
                } else {
                    lastError = IllegalStateException("HTTP ${resp.code}")
                }
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            lastError = t
        }

        throw (lastError ?: IllegalStateException("Không thể đọc thông tin phiên bản mới."))
    }

    private fun downloadAndVerifyApk(release: AppUpdateInfo): Result<File> = runCatching {
        val dir = updatesDir
        dir.listFiles()?.forEach { f ->
            if (f.name.endsWith(".apk") || f.name.endsWith(".part")) f.delete()
        }

        val safeVer = release.versionName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val partFile = File(dir, "busmovie-$safeVer.apk.part")
        val finalFile = File(dir, "busmovie-$safeVer.apk")

        val req = Request.Builder()
            .url(release.apkUrl)
            .get()
            .build()

        val digest = MessageDigest.getInstance("SHA-256")
        var downloaded = 0L
        var lastEmitted = 0L

        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                error("Máy chủ trả lỗi HTTP ${resp.code} khi tải APK.")
            }
            val body = resp.body ?: error("Nội dung tệp APK trống.")
            val contentLength = body.contentLength().takeIf { it > 0L } ?: release.fileSizeBytes ?: -1L
            val buf = ByteArray(16 * 1024)

            body.byteStream().use { input ->
                FileOutputStream(partFile).use { output ->
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                        digest.update(buf, 0, read)
                        downloaded += read
                        if (downloaded - lastEmitted >= 64 * 1024 || downloaded == contentLength) {
                            lastEmitted = downloaded
                            val fraction = if (contentLength > 0L) {
                                (downloaded.toFloat() / contentLength.toFloat()).coerceIn(0f, 1f)
                            } else {
                                -1f
                            }
                            _state.value = AppUpdateUiState.Downloading(
                                release = release,
                                progressFraction = fraction,
                                downloadedBytes = downloaded,
                                totalBytes = contentLength
                            )
                        }
                    }
                    output.flush()
                }
            }
        }

        val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
        if (!AppUpdatePolicy.sha256Matches(release.sha256, actualSha256)) {
            partFile.delete()
            error("Mã kiểm tra toàn vẹn (SHA-256) không khớp. Đã hủy cài đặt để đảm bảo an toàn.")
        }

        if (finalFile.exists()) finalFile.delete()
        if (!partFile.renameTo(finalFile)) {
            partFile.copyTo(finalFile, overwrite = true)
            partFile.delete()
        }
        finalFile
    }
}
