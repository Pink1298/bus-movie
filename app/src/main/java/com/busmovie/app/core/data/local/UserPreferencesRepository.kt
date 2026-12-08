package com.busmovie.app.core.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.userPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "busmovie_settings")

enum class QualityCapMode(
    val key: String,
    val label: String,
    val maxWidth: Int,
    val maxHeight: Int
) {
    AUTO_BEST("auto", "Tự động (Tối đa theo thiết bị)", Int.MAX_VALUE, Int.MAX_VALUE),
    CAP_1080P("1080p", "Cân bằng (Tối đa 1080p)", 1920, 1080),
    DATA_SAVER_720P("720p", "Tiết kiệm mạng (Tối đa 720p)", 1280, 720);

    companion object {
        fun fromKey(key: String?): QualityCapMode =
            entries.firstOrNull { it.key == key } ?: AUTO_BEST
    }
}

enum class IntroSkipPreset(
    val seconds: Int,
    val label: String
) {
    OFF(0, "Tắt"),
    SEC_30(30, "0:30"),
    SEC_65(65, "1:05 (Mặc định)"),
    SEC_90(90, "1:30"),
    SEC_120(120, "2:00");

    companion object {
        fun fromSeconds(seconds: Int): IntroSkipPreset =
            entries.firstOrNull { it.seconds == seconds } ?: SEC_65
    }
}

data class UserPreferences(
    val forceTvUi: Boolean = false,
    val lowRamBufferMode: Boolean = false,
    val autoPlayNext: Boolean = true,
    val subtitlesEnabled: Boolean = true,
    val qualityCapMode: QualityCapMode = QualityCapMode.AUTO_BEST,
    val limitCellularTo720p: Boolean = true,
    val introSkipSeconds: Int = 65,
    val autoSkipIntro: Boolean = false
)

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val FORCE_TV_UI = booleanPreferencesKey("force_tv_ui")
        val LOW_RAM_BUFFER_MODE = booleanPreferencesKey("low_ram_buffer_mode")
        val AUTO_PLAY_NEXT = booleanPreferencesKey("auto_play_next")
        val SUBTITLES_ENABLED = booleanPreferencesKey("subtitles_enabled")
        val QUALITY_CAP_MODE = stringPreferencesKey("quality_cap_mode")
        val LIMIT_CELLULAR_720P = booleanPreferencesKey("limit_cellular_720p")
        val INTRO_SKIP_SECONDS = intPreferencesKey("intro_skip_seconds")
        val AUTO_SKIP_INTRO = booleanPreferencesKey("auto_skip_intro")
    }

    val preferences: Flow<UserPreferences> = context.userPrefsDataStore.data.map { prefs ->
        UserPreferences(
            forceTvUi = prefs[Keys.FORCE_TV_UI] ?: false,
            lowRamBufferMode = prefs[Keys.LOW_RAM_BUFFER_MODE] ?: false,
            autoPlayNext = prefs[Keys.AUTO_PLAY_NEXT] ?: true,
            subtitlesEnabled = prefs[Keys.SUBTITLES_ENABLED] ?: true,
            qualityCapMode = QualityCapMode.fromKey(prefs[Keys.QUALITY_CAP_MODE]),
            limitCellularTo720p = prefs[Keys.LIMIT_CELLULAR_720P] ?: true,
            introSkipSeconds = prefs[Keys.INTRO_SKIP_SECONDS] ?: 65,
            autoSkipIntro = prefs[Keys.AUTO_SKIP_INTRO] ?: false
        )
    }

    suspend fun setForceTvUi(enabled: Boolean) {
        context.userPrefsDataStore.edit { it[Keys.FORCE_TV_UI] = enabled }
    }

    suspend fun setLowRamBufferMode(enabled: Boolean) {
        context.userPrefsDataStore.edit { it[Keys.LOW_RAM_BUFFER_MODE] = enabled }
    }

    suspend fun setAutoPlayNext(enabled: Boolean) {
        context.userPrefsDataStore.edit { it[Keys.AUTO_PLAY_NEXT] = enabled }
    }

    suspend fun setSubtitlesEnabled(enabled: Boolean) {
        context.userPrefsDataStore.edit { it[Keys.SUBTITLES_ENABLED] = enabled }
    }

    suspend fun setQualityCapMode(mode: QualityCapMode) {
        context.userPrefsDataStore.edit { it[Keys.QUALITY_CAP_MODE] = mode.key }
    }

    suspend fun setLimitCellularTo720p(enabled: Boolean) {
        context.userPrefsDataStore.edit { it[Keys.LIMIT_CELLULAR_720P] = enabled }
    }

    suspend fun setIntroSkipSeconds(seconds: Int) {
        context.userPrefsDataStore.edit { it[Keys.INTRO_SKIP_SECONDS] = seconds.coerceIn(0, 600) }
    }

    suspend fun setAutoSkipIntro(enabled: Boolean) {
        context.userPrefsDataStore.edit { it[Keys.AUTO_SKIP_INTRO] = enabled }
    }
}
