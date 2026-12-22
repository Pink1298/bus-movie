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

enum class MovieSourceMode(
    val key: String,
    val label: String
) {
    AUTO_VSMOV("auto", "Tự động (VSMOV → KKPhim)"),
    PREFER_KKPHIM("kkphim", "Ưu tiên KKPhim (dự phòng VSMOV)"),
    VSMOV_ONLY("vsmov_only", "Chỉ VSMOV"),
    KKPHIM_ONLY("kkphim_only", "Chỉ KKPhim");

    companion object {
        fun fromKey(key: String?): MovieSourceMode =
            entries.firstOrNull { it.key == key } ?: AUTO_VSMOV
    }
}

enum class QualityCapMode(
    val key: String,
    val label: String,
    val maxWidth: Int,
    val maxHeight: Int
) {
    AUTO_BEST("auto", "Tự động (Tối đa theo thiết bị)", Int.MAX_VALUE, Int.MAX_VALUE),
    CAP_1080P("1080p", "Cân bằng (Tối đa 1080p)", 1920, 1080),
    DATA_SAVER_720P("720p", "Tiết kiệm mạng (Tối đa 720p)", 1280, 720),
    DATA_SAVER_480P("480p", "Mạng yếu (Tối đa 480p)", 854, 480);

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

enum class SubtitleTextSize(
    val key: String,
    val label: String,
    val scale: Float
) {
    SMALL("small", "Nhỏ", 0.75f),
    MEDIUM("medium", "Vừa", 1.0f),
    LARGE("large", "Lớn", 1.25f),
    EXTRA_LARGE("xlarge", "Rất lớn", 1.50f);

    companion object {
        fun fromKey(key: String?): SubtitleTextSize =
            entries.firstOrNull { it.key == key } ?: MEDIUM
    }
}

enum class SubtitleTextColor(
    val key: String,
    val label: String,
    val argb: Int
) {
    WHITE("white", "Trắng", 0xFFFFFFFF.toInt()),
    YELLOW("yellow", "Vàng", 0xFFFFEB3B.toInt()),
    CYAN("cyan", "Xanh ngọc", 0xFF4DD0E1.toInt()),
    GREEN("green", "Xanh lá", 0xFF81C784.toInt());

    companion object {
        fun fromKey(key: String?): SubtitleTextColor =
            entries.firstOrNull { it.key == key } ?: WHITE
    }
}

enum class SubtitleBackgroundOpacity(
    val key: String,
    val label: String,
    val argb: Int
) {
    NONE("none", "Không nền", 0x00000000),
    LIGHT("light", "Mờ nhẹ", 0x73000000),
    DARK("dark", "Tối (75%)", 0xBF000000.toInt()),
    SOLID("solid", "Đen đặc", 0xFF000000.toInt());

    companion object {
        fun fromKey(key: String?): SubtitleBackgroundOpacity =
            entries.firstOrNull { it.key == key } ?: DARK
    }
}

enum class SubtitleEdgeStyle(
    val key: String,
    val label: String
) {
    DROP_SHADOW("shadow", "Đổ bóng"),
    OUTLINE("outline", "Viền đen"),
    NONE("none", "Không viền");

    companion object {
        fun fromKey(key: String?): SubtitleEdgeStyle =
            entries.firstOrNull { it.key == key } ?: DROP_SHADOW
    }
}

enum class SubtitleVerticalPosition(
    val key: String,
    val label: String,
    val bottomPaddingFraction: Float
) {
    LOW("low", "Thấp", 0.03f),
    MEDIUM("medium", "Vừa", 0.09f),
    HIGH("high", "Cao", 0.16f),
    VERY_HIGH("very_high", "Rất cao", 0.24f);

    fun computeBottomPaddingPx(viewportHeightPx: Int): Int =
        if (viewportHeightPx <= 0) 0 else (viewportHeightPx * bottomPaddingFraction).toInt().coerceAtLeast(0)

    companion object {
        fun fromKey(key: String?): SubtitleVerticalPosition =
            entries.firstOrNull { it.key == key } ?: MEDIUM
    }
}

data class SubtitleStylePreferences(
    val textSize: SubtitleTextSize = SubtitleTextSize.MEDIUM,
    val textColor: SubtitleTextColor = SubtitleTextColor.WHITE,
    val backgroundOpacity: SubtitleBackgroundOpacity = SubtitleBackgroundOpacity.DARK,
    val edgeStyle: SubtitleEdgeStyle = SubtitleEdgeStyle.DROP_SHADOW,
    val verticalPosition: SubtitleVerticalPosition = SubtitleVerticalPosition.MEDIUM
)

data class UserPreferences(
    val forceTvUi: Boolean = false,
    val lowRamBufferMode: Boolean = false,
    val autoPlayNext: Boolean = true,
    val subtitlesEnabled: Boolean = true,
    val qualityCapMode: QualityCapMode = QualityCapMode.AUTO_BEST,
    val limitCellularTo720p: Boolean = true,
    val introSkipSeconds: Int = 65,
    val autoSkipIntro: Boolean = false,
    val subtitleStyle: SubtitleStylePreferences = SubtitleStylePreferences(),
    val movieSourceMode: MovieSourceMode = MovieSourceMode.AUTO_VSMOV,
    val dismissedUpdateVersionCode: Int = 0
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
        val SUBTITLE_TEXT_SIZE = stringPreferencesKey("subtitle_text_size")
        val SUBTITLE_TEXT_COLOR = stringPreferencesKey("subtitle_text_color")
        val SUBTITLE_BG_OPACITY = stringPreferencesKey("subtitle_bg_opacity")
        val SUBTITLE_EDGE_STYLE = stringPreferencesKey("subtitle_edge_style")
        val SUBTITLE_VERTICAL_POS = stringPreferencesKey("subtitle_vertical_pos")
        val MOVIE_SOURCE_MODE = stringPreferencesKey("movie_source_mode")
        val DISMISSED_UPDATE_VERSION_CODE = intPreferencesKey("dismissed_update_version_code")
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
            autoSkipIntro = prefs[Keys.AUTO_SKIP_INTRO] ?: false,
            subtitleStyle = SubtitleStylePreferences(
                textSize = SubtitleTextSize.fromKey(prefs[Keys.SUBTITLE_TEXT_SIZE]),
                textColor = SubtitleTextColor.fromKey(prefs[Keys.SUBTITLE_TEXT_COLOR]),
                backgroundOpacity = SubtitleBackgroundOpacity.fromKey(prefs[Keys.SUBTITLE_BG_OPACITY]),
                edgeStyle = SubtitleEdgeStyle.fromKey(prefs[Keys.SUBTITLE_EDGE_STYLE]),
                verticalPosition = SubtitleVerticalPosition.fromKey(prefs[Keys.SUBTITLE_VERTICAL_POS])
            ),
            movieSourceMode = MovieSourceMode.fromKey(prefs[Keys.MOVIE_SOURCE_MODE]),
            dismissedUpdateVersionCode = prefs[Keys.DISMISSED_UPDATE_VERSION_CODE] ?: 0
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

    suspend fun setSubtitleTextSize(size: SubtitleTextSize) {
        context.userPrefsDataStore.edit { it[Keys.SUBTITLE_TEXT_SIZE] = size.key }
    }

    suspend fun setSubtitleTextColor(color: SubtitleTextColor) {
        context.userPrefsDataStore.edit { it[Keys.SUBTITLE_TEXT_COLOR] = color.key }
    }

    suspend fun setSubtitleBackgroundOpacity(opacity: SubtitleBackgroundOpacity) {
        context.userPrefsDataStore.edit { it[Keys.SUBTITLE_BG_OPACITY] = opacity.key }
    }

    suspend fun setSubtitleEdgeStyle(edgeStyle: SubtitleEdgeStyle) {
        context.userPrefsDataStore.edit { it[Keys.SUBTITLE_EDGE_STYLE] = edgeStyle.key }
    }

    suspend fun setSubtitleVerticalPosition(position: SubtitleVerticalPosition) {
        context.userPrefsDataStore.edit { it[Keys.SUBTITLE_VERTICAL_POS] = position.key }
    }

    suspend fun setMovieSourceMode(mode: MovieSourceMode) {
        context.userPrefsDataStore.edit { it[Keys.MOVIE_SOURCE_MODE] = mode.key }
    }

    suspend fun setDismissedUpdateVersionCode(versionCode: Int) {
        context.userPrefsDataStore.edit { it[Keys.DISMISSED_UPDATE_VERSION_CODE] = versionCode.coerceAtLeast(0) }
    }

    suspend fun resetSubtitleStyle() {
        val defaults = SubtitleStylePreferences()
        context.userPrefsDataStore.edit {
            it[Keys.SUBTITLE_TEXT_SIZE] = defaults.textSize.key
            it[Keys.SUBTITLE_TEXT_COLOR] = defaults.textColor.key
            it[Keys.SUBTITLE_BG_OPACITY] = defaults.backgroundOpacity.key
            it[Keys.SUBTITLE_EDGE_STYLE] = defaults.edgeStyle.key
            it[Keys.SUBTITLE_VERTICAL_POS] = defaults.verticalPosition.key
        }
    }
}
