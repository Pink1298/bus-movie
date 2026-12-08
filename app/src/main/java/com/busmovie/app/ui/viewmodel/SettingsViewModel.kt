package com.busmovie.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.busmovie.app.core.data.local.IntroSkipPreset
import com.busmovie.app.core.data.local.QualityCapMode
import com.busmovie.app.core.data.local.UserPreferences
import com.busmovie.app.core.data.local.UserPreferencesRepository
import com.busmovie.app.core.platform.TvEnvironmentInfo
import com.busmovie.app.core.player.DeviceDisplayCapabilities
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val preferencesRepository: UserPreferencesRepository,
    val capabilities: DeviceDisplayCapabilities,
    val tvEnvironment: TvEnvironmentInfo
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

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

    class Factory(
        private val preferencesRepository: UserPreferencesRepository,
        private val capabilities: DeviceDisplayCapabilities,
        private val tvEnvironment: TvEnvironmentInfo
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SettingsViewModel(preferencesRepository, capabilities, tvEnvironment) as T
    }
}
