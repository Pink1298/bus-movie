package com.busmovie.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.busmovie.app.core.data.local.IntroSkipPreset
import com.busmovie.app.core.data.local.MovieSourceMode
import com.busmovie.app.core.data.local.QualityCapMode
import com.busmovie.app.core.data.local.SubtitleBackgroundOpacity
import com.busmovie.app.core.data.local.SubtitleEdgeStyle
import com.busmovie.app.core.data.local.SubtitleTextColor
import com.busmovie.app.core.data.local.SubtitleTextSize
import com.busmovie.app.core.data.local.SubtitleVerticalPosition
import com.busmovie.app.core.data.local.UserPreferences
import com.busmovie.app.core.data.local.UserPreferencesRepository
import com.busmovie.app.core.data.repository.MovieRepository
import com.busmovie.app.core.model.ActiveSourceInfo
import com.busmovie.app.core.platform.TvEnvironmentInfo
import com.busmovie.app.core.player.DeviceDisplayCapabilities
import com.busmovie.app.core.update.AppUpdateManager
import com.busmovie.app.core.update.AppUpdateUiState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val preferencesRepository: UserPreferencesRepository,
    private val movieRepository: MovieRepository,
    private val appUpdateManager: AppUpdateManager,
    val capabilities: DeviceDisplayCapabilities,
    val tvEnvironment: TvEnvironmentInfo
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    val activeSource: StateFlow<ActiveSourceInfo> = movieRepository.activeSource
    val updateState: StateFlow<AppUpdateUiState> = appUpdateManager.state

    fun checkForUpdatesManual() {
        appUpdateManager.checkForUpdates(silent = false)
    }

    fun setMovieSourceMode(mode: MovieSourceMode) {
        movieRepository.resetFailoverState()
        viewModelScope.launch { preferencesRepository.setMovieSourceMode(mode) }
    }

    fun cycleMovieSourceMode() {
        val entries = MovieSourceMode.entries
        val curIdx = entries.indexOf(preferences.value.movieSourceMode).coerceAtLeast(0)
        setMovieSourceMode(entries[(curIdx + 1) % entries.size])
    }

    fun setForceTvUi(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setForceTvUi(enabled) }
    }

    fun setLowRamBufferMode(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setLowRamBufferMode(enabled) }
    }

    fun setAutoPlayNext(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoPlayNext(enabled) }
    }

    fun setSubtitlesEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setSubtitlesEnabled(enabled) }
    }

    fun setQualityCapMode(mode: QualityCapMode) {
        viewModelScope.launch { preferencesRepository.setQualityCapMode(mode) }
    }

    fun cycleQualityCapMode() {
        val entries = QualityCapMode.entries
        val curIdx = entries.indexOf(preferences.value.qualityCapMode).coerceAtLeast(0)
        setQualityCapMode(entries[(curIdx + 1) % entries.size])
    }

    fun setLimitCellularTo720p(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setLimitCellularTo720p(enabled) }
    }

    fun setIntroSkipSeconds(seconds: Int) {
        viewModelScope.launch { preferencesRepository.setIntroSkipSeconds(seconds) }
    }

    fun cycleIntroSkipSeconds() {
        val entries = IntroSkipPreset.entries
        val curPreset = IntroSkipPreset.fromSeconds(preferences.value.introSkipSeconds)
        val curIdx = entries.indexOf(curPreset).coerceAtLeast(0)
        setIntroSkipSeconds(entries[(curIdx + 1) % entries.size].seconds)
    }

    fun setAutoSkipIntro(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoSkipIntro(enabled) }
    }

    fun setSubtitleTextSize(size: SubtitleTextSize) {
        viewModelScope.launch { preferencesRepository.setSubtitleTextSize(size) }
    }

    fun cycleSubtitleTextSize() {
        val entries = SubtitleTextSize.entries
        val curIdx = entries.indexOf(preferences.value.subtitleStyle.textSize).coerceAtLeast(0)
        setSubtitleTextSize(entries[(curIdx + 1) % entries.size])
    }

    fun setSubtitleTextColor(color: SubtitleTextColor) {
        viewModelScope.launch { preferencesRepository.setSubtitleTextColor(color) }
    }

    fun cycleSubtitleTextColor() {
        val entries = SubtitleTextColor.entries
        val curIdx = entries.indexOf(preferences.value.subtitleStyle.textColor).coerceAtLeast(0)
        setSubtitleTextColor(entries[(curIdx + 1) % entries.size])
    }

    fun setSubtitleBackgroundOpacity(opacity: SubtitleBackgroundOpacity) {
        viewModelScope.launch { preferencesRepository.setSubtitleBackgroundOpacity(opacity) }
    }

    fun cycleSubtitleBackgroundOpacity() {
        val entries = SubtitleBackgroundOpacity.entries
        val curIdx = entries.indexOf(preferences.value.subtitleStyle.backgroundOpacity).coerceAtLeast(0)
        setSubtitleBackgroundOpacity(entries[(curIdx + 1) % entries.size])
    }

    fun setSubtitleEdgeStyle(edgeStyle: SubtitleEdgeStyle) {
        viewModelScope.launch { preferencesRepository.setSubtitleEdgeStyle(edgeStyle) }
    }

    fun cycleSubtitleEdgeStyle() {
        val entries = SubtitleEdgeStyle.entries
        val curIdx = entries.indexOf(preferences.value.subtitleStyle.edgeStyle).coerceAtLeast(0)
        setSubtitleEdgeStyle(entries[(curIdx + 1) % entries.size])
    }

    fun setSubtitleVerticalPosition(position: SubtitleVerticalPosition) {
        viewModelScope.launch { preferencesRepository.setSubtitleVerticalPosition(position) }
    }

    fun cycleSubtitleVerticalPosition() {
        val entries = SubtitleVerticalPosition.entries
        val curIdx = entries.indexOf(preferences.value.subtitleStyle.verticalPosition).coerceAtLeast(0)
        setSubtitleVerticalPosition(entries[(curIdx + 1) % entries.size])
    }

    fun resetSubtitleStyle() {
        viewModelScope.launch { preferencesRepository.resetSubtitleStyle() }
    }

    class Factory(
        private val preferencesRepository: UserPreferencesRepository,
        private val movieRepository: MovieRepository,
        private val appUpdateManager: AppUpdateManager,
        private val capabilities: DeviceDisplayCapabilities,
        private val tvEnvironment: TvEnvironmentInfo
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SettingsViewModel(
                preferencesRepository,
                movieRepository,
                appUpdateManager,
                capabilities,
                tvEnvironment
            ) as T
    }
}
