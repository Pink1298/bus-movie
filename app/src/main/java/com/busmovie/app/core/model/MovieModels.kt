package com.busmovie.app.core.model

enum class MovieSourceProvider(val key: String, val displayName: String) {
    VSMOV("vsmov", "VSMOV"),
    KKPHIM("kkphim", "KKPhim")
}

data class ActiveSourceInfo(
    val provider: MovieSourceProvider = MovieSourceProvider.VSMOV,
    val isFallbackActive: Boolean = false
)

enum class StreamType {
    HLS,
    DASH,
    MP4
}

data class ExternalSubtitle(
    val url: String,
    val label: String,
    val language: String,
    val isDefault: Boolean = false
)

sealed interface PlaybackSource {
    data class DirectStream(
        val url: String,
        val streamType: StreamType,
        val headers: Map<String, String> = emptyMap(),
        val subtitles: List<ExternalSubtitle> = emptyList(),
        val fallbackEmbedUrl: String? = null
    ) : PlaybackSource

    data class EmbedOnly(
        val embedUrl: String
    ) : PlaybackSource

    data object Unavailable : PlaybackSource
}

enum class AudioVersion(val label: String) {
    VIETSUB("Vietsub"),
    THUYET_MINH("Thuyết minh"),
    LONG_TIENG("Lồng tiếng"),
    RAW_OR_OTHER("Khác");

    companion object {
        fun fromServerName(serverName: String): AudioVersion {
            val lower = serverName.lowercase()
            return when {
                lower.contains("thuyết minh") || lower.contains("thuyet minh") -> THUYET_MINH
                lower.contains("lồng tiếng") || lower.contains("long tieng") -> LONG_TIENG
                lower.contains("vietsub") || lower.contains("sub") -> VIETSUB
                else -> RAW_OR_OTHER
            }
        }
    }
}

data class MovieSummary(
    val id: String,
    val slug: String,
    val name: String,
    val originName: String,
    val portraitPosterUrl: String?,
    val landscapeBackdropUrl: String?,
    val year: Int?,
    val tmdbType: String? = null,
    val tmdbRating: Double? = null
)

data class TaxonItem(
    val id: String,
    val name: String,
    val slug: String
)

data class EpisodeItem(
    val name: String,
    val slug: String,
    val filename: String,
    val source: PlaybackSource
)

data class EpisodeServer(
    val serverName: String,
    val audioVersion: AudioVersion,
    val episodes: List<EpisodeItem>
)

data class MovieDetail(
    val id: String,
    val slug: String,
    val name: String,
    val originName: String,
    val synopsis: String,
    val type: String,
    val status: String,
    val portraitPosterUrl: String?,
    val landscapeBackdropUrl: String?,
    val trailerUrl: String?,
    val durationText: String?,
    val episodeCurrent: String?,
    val episodeTotal: String?,
    val qualityLabel: String?,
    val langLabel: String?,
    val year: Int?,
    val viewCount: Long?,
    val tmdbRating: Double?,
    val actors: List<String>,
    val directors: List<String>,
    val categories: List<TaxonItem>,
    val countries: List<TaxonItem>,
    val servers: List<EpisodeServer>
) {
    fun toSummary(): MovieSummary = MovieSummary(
        id = id,
        slug = slug,
        name = name,
        originName = originName,
        portraitPosterUrl = portraitPosterUrl,
        landscapeBackdropUrl = landscapeBackdropUrl,
        year = year,
        tmdbType = type,
        tmdbRating = tmdbRating
    )
}

data class PaginationInfo(
    val currentPage: Int,
    val totalPages: Int,
    val totalItems: Int,
    val itemsPerPage: Int
) {
    val hasNextPage: Boolean get() = currentPage < totalPages
}

data class PagedResult<T>(
    val items: List<T>,
    val pagination: PaginationInfo
)

enum class CatalogListKind(
    val apiPath: String,
    val displayName: String,
    val queryTypeParam: String?
) {
    NEW_UPDATES("phim-moi-cap-nhat", "Phim mới cập nhật", null),
    SINGLE_MOVIES("phim-le", "Phim lẻ", "single"),
    SERIES_MOVIES("phim-bo", "Phim bộ", "series")
}

data class CatalogFilter(
    val keyword: String = "",
    val listKind: CatalogListKind = CatalogListKind.NEW_UPDATES,
    val categorySlug: String? = null,
    val countrySlug: String? = null,
    val year: Int? = null
) {
    val hasActiveCriteria: Boolean
        get() = keyword.isNotBlank() ||
            categorySlug != null ||
            countrySlug != null ||
            year != null ||
            listKind != CatalogListKind.NEW_UPDATES
}

data class WatchProgress(
    val movieSlug: String,
    val episodeSlug: String,
    val episodeName: String,
    val serverName: String,
    val movieName: String,
    val posterUrl: String?,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAtMs: Long
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

data class FavoriteMovie(
    val movieSlug: String,
    val movieName: String,
    val originName: String,
    val posterUrl: String?,
    val backdropUrl: String?,
    val year: Int?,
    val quality: String?,
    val lang: String?,
    val addedAtMs: Long
) {
    fun toSummary(): MovieSummary = MovieSummary(
        id = movieSlug,
        slug = movieSlug,
        name = movieName,
        originName = originName,
        portraitPosterUrl = posterUrl,
        landscapeBackdropUrl = backdropUrl,
        year = year
    )
}
