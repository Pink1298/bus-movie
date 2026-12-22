package com.busmovie.app.core.network

import com.busmovie.app.core.model.AudioVersion
import com.busmovie.app.core.model.EpisodeItem
import com.busmovie.app.core.model.EpisodeServer
import com.busmovie.app.core.model.MovieDetail
import com.busmovie.app.core.model.MovieSummary
import com.busmovie.app.core.model.PagedResult
import com.busmovie.app.core.model.PaginationInfo
import com.busmovie.app.core.model.PlaybackSource
import com.busmovie.app.core.model.StreamType
import com.busmovie.app.core.model.TaxonItem
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

object KkphimSlugMapper {
    private val trailingNumericIdRegex = Regex("""-\d{8,}$""")

    fun mapCategorySlug(slug: String): String {
        val cleaned = slug.trim().lowercase()
        return when (cleaned) {
            "hai" -> "hai-huoc"
            else -> cleaned
        }
    }

    fun isAnimationListSlug(slug: String): Boolean =
        slug.trim().equals("hoat-hinh", ignoreCase = true)

    fun stripNumericIdSuffix(slug: String): String =
        slug.trim().replace(trailingNumericIdRegex, "")
}

object KkphimMapper {
    private const val DEFAULT_CDN_IMAGE_HOST = "https://phimimg.com"
    private const val DEFAULT_YEAR_MAX = 2026
    private const val DEFAULT_YEAR_MIN = 1970

    fun mapNewUpdatesList(dto: VsmovMovieListResponseDto): PagedResult<MovieSummary> {
        val baseHost = normalizeCdnHost(dto.pathImage)
        val items = dto.items
            .mapNotNull { mapSummary(it, baseHost) }
            .distinctBy { it.slug }
        return PagedResult(
            items = items,
            pagination = mapPagination(dto.pagination, fallbackCount = items.size)
        )
    }

    fun mapV1MovieList(dto: KkphimV1ListResponseDto): PagedResult<MovieSummary> {
        val data = dto.data
        val baseHost = normalizeCdnHost(data?.appDomainCdnImage)
        val items = data?.items.orEmpty()
            .mapNotNull { mapSummary(it, baseHost) }
            .distinctBy { it.slug }
        return PagedResult(
            items = items,
            pagination = mapPagination(data?.params?.pagination, fallbackCount = items.size)
        )
    }

    fun mapTaxons(raw: JsonElement): List<TaxonItem> {
        val array: JsonArray = when (raw) {
            is JsonArray -> raw
            is JsonObject -> {
                val nestedData = raw["data"] as? JsonObject
                (nestedData?.get("items") as? JsonArray)
                    ?: (raw["items"] as? JsonArray)
                    ?: return emptyList()
            }
            else -> return emptyList()
        }

        return array.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val slug = obj["slug"].asStringOrNull() ?: return@mapNotNull null
            val name = obj["name"].asStringOrNull() ?: slug
            val id = obj["_id"].asStringOrNull() ?: obj["id"].asStringOrNull() ?: slug
            TaxonItem(id = id, name = name, slug = slug)
        }.distinctBy { it.slug }
    }

    fun defaultYears(maxYear: Int = DEFAULT_YEAR_MAX, minYear: Int = DEFAULT_YEAR_MIN): List<TaxonItem> =
        (maxYear downTo minYear).map { yr ->
            val s = yr.toString()
            TaxonItem(id = s, name = s, slug = s)
        }

    fun mapMovieDetail(dto: VsmovMovieDetailResponseDto): MovieDetail? {
        val movie = dto.movie ?: return null
        val slug = movie.slug?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val name = movie.name?.trim()?.takeIf { it.isNotEmpty() } ?: slug

        // Verified against live KKPhim WebP headers: poster_url is 500x750 portrait, thumb_url is 780x438 landscape.
        val portrait = VsmovMapper.normalizeImageUrl(movie.posterUrl, DEFAULT_CDN_IMAGE_HOST)
            ?: VsmovMapper.normalizeImageUrl(movie.thumbUrl, DEFAULT_CDN_IMAGE_HOST)
        val landscape = VsmovMapper.normalizeImageUrl(movie.thumbUrl, DEFAULT_CDN_IMAGE_HOST)
            ?: VsmovMapper.normalizeImageUrl(movie.posterUrl, DEFAULT_CDN_IMAGE_HOST)

        val servers = dto.episodes.mapNotNull { srv ->
            val cleanName = VsmovMapper.normalizeWhitespace(srv.serverName).ifEmpty { "Server mặc định" }
            val audioVersion = AudioVersion.fromServerName(cleanName)
            val eps = srv.serverData.mapIndexedNotNull { idx, epDto ->
                mapEpisode(epDto, idx)
            }
            if (eps.isEmpty()) null else EpisodeServer(
                serverName = cleanName,
                audioVersion = audioVersion,
                episodes = eps
            )
        }

        return MovieDetail(
            id = movie.rawId.asStringOrNull() ?: slug,
            slug = slug,
            name = name,
            originName = movie.originName?.trim().orEmpty(),
            synopsis = VsmovMapper.stripHtml(movie.content),
            type = movie.type?.trim().orEmpty(),
            status = movie.status?.trim().orEmpty(),
            portraitPosterUrl = portrait,
            landscapeBackdropUrl = landscape,
            trailerUrl = normalizeWebUrl(movie.trailerUrl),
            durationText = movie.time?.trim()?.takeIf { it.isNotEmpty() },
            episodeCurrent = movie.episodeCurrent?.trim()?.takeIf { it.isNotEmpty() },
            episodeTotal = movie.episodeTotal?.trim()?.takeIf { it.isNotEmpty() },
            qualityLabel = movie.quality?.trim()?.takeIf { it.isNotEmpty() },
            langLabel = movie.lang?.trim()?.takeIf { it.isNotEmpty() },
            year = movie.year.asIntOrNull(),
            viewCount = movie.view.asLongOrNull(),
            tmdbRating = movie.tmdb?.voteAverage.asDoubleOrNull(),
            actors = movie.actor.map { it.trim() }.filter { it.isNotEmpty() },
            directors = movie.director.map { it.trim() }.filter { it.isNotEmpty() },
            categories = movie.category.mapNotNull { cat ->
                val cSlug = cat.slug?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                TaxonItem(
                    id = cat.rawId.asStringOrNull() ?: cat.id.asStringOrNull() ?: cSlug,
                    name = cat.name?.trim()?.takeIf { it.isNotEmpty() } ?: cSlug,
                    slug = cSlug
                )
            },
            countries = movie.country.mapNotNull { c ->
                val cSlug = c.slug?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                TaxonItem(
                    id = c.rawId.asStringOrNull() ?: c.id.asStringOrNull() ?: cSlug,
                    name = c.name?.trim()?.takeIf { it.isNotEmpty() } ?: cSlug,
                    slug = cSlug
                )
            },
            servers = servers
        )
    }

    private fun mapSummary(dto: VsmovMovieSummaryDto, baseImageHost: String): MovieSummary? {
        val slug = dto.slug?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val name = dto.name?.trim()?.takeIf { it.isNotEmpty() } ?: slug

        // Verified against live KKPhim WebP headers: poster_url is 500x750 portrait, thumb_url is 780x438 landscape.
        val portrait = VsmovMapper.normalizeImageUrl(dto.posterUrl, baseImageHost)
            ?: VsmovMapper.normalizeImageUrl(dto.thumbUrl, baseImageHost)
        val landscape = VsmovMapper.normalizeImageUrl(dto.thumbUrl, baseImageHost)
            ?: VsmovMapper.normalizeImageUrl(dto.posterUrl, baseImageHost)

        return MovieSummary(
            id = dto.rawId.asStringOrNull() ?: slug,
            slug = slug,
            name = name,
            originName = dto.originName?.trim().orEmpty(),
            portraitPosterUrl = portrait,
            landscapeBackdropUrl = landscape,
            year = dto.year.asIntOrNull(),
            tmdbType = dto.tmdb?.type?.trim()?.takeIf { it.isNotEmpty() },
            tmdbRating = dto.tmdb?.voteAverage.asDoubleOrNull()
        )
    }

    private fun mapEpisode(dto: VsmovEpisodeDataDto, index: Int): EpisodeItem? {
        val epName = dto.name?.trim()?.takeIf { it.isNotEmpty() } ?: "Tập ${index + 1}"
        val epSlug = dto.slug?.trim()?.takeIf { it.isNotEmpty() } ?: "tap-${index + 1}"
        val filename = dto.filename?.trim().orEmpty().ifEmpty { epName }
        val source = classifyPlaybackSource(dto)
        return EpisodeItem(
            name = epName,
            slug = epSlug,
            filename = filename,
            source = source
        )
    }

    fun classifyPlaybackSource(dto: VsmovEpisodeDataDto): PlaybackSource {
        val embedFallback = normalizeWebUrl(dto.linkEmbed)?.takeIf { isValidHttpUrl(it) }
        val hlsUrl = normalizeWebUrl(dto.linkM3u8)?.takeIf { isValidHttpUrl(it) }
        if (hlsUrl != null) {
            return PlaybackSource.DirectStream(
                url = hlsUrl,
                streamType = StreamType.HLS,
                fallbackEmbedUrl = embedFallback
            )
        }
        val dashUrl = (normalizeWebUrl(dto.linkDash) ?: normalizeWebUrl(dto.linkMpd))
            ?.takeIf { isValidHttpUrl(it) }
        if (dashUrl != null) {
            return PlaybackSource.DirectStream(
                url = dashUrl,
                streamType = StreamType.DASH,
                fallbackEmbedUrl = embedFallback
            )
        }
        val mp4Url = normalizeWebUrl(dto.linkMp4)?.takeIf { isValidHttpUrl(it) }
        if (mp4Url != null) {
            return PlaybackSource.DirectStream(
                url = mp4Url,
                streamType = StreamType.MP4,
                fallbackEmbedUrl = embedFallback
            )
        }
        if (embedFallback != null) {
            VsmovMapper.detectDirectStreamTypeFromUrl(embedFallback)?.let { inferred ->
                return PlaybackSource.DirectStream(url = embedFallback, streamType = inferred)
            }
            return PlaybackSource.EmbedOnly(embedFallback)
        }
        return PlaybackSource.Unavailable
    }

    private fun normalizeCdnHost(raw: String?): String {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return DEFAULT_CDN_IMAGE_HOST
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed.trimEnd('/')
        } else {
            DEFAULT_CDN_IMAGE_HOST
        }
    }

    private fun normalizeWebUrl(raw: String?): String? {
        val cleaned = raw?.trim()?.replace("\\/", "/")?.takeIf { it.isNotEmpty() } ?: return null
        return if (cleaned.startsWith("//")) "https:$cleaned" else cleaned
    }

    private fun isValidHttpUrl(url: String): Boolean =
        url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)

    private fun mapPagination(dto: VsmovPaginationDto?, fallbackCount: Int): PaginationInfo {
        val current = (dto?.currentPage.asIntOrNull() ?: 1).coerceAtLeast(1)
        val totalPages = (dto?.totalPages.asIntOrNull() ?: current).coerceAtLeast(1)
        val totalItems = (dto?.totalItems.asIntOrNull() ?: fallbackCount).coerceAtLeast(0)
        val perPage = (dto?.totalItemsPerPage.asIntOrNull() ?: fallbackCount.coerceAtLeast(1))
            .coerceAtLeast(1)
        return PaginationInfo(
            currentPage = current,
            totalPages = totalPages,
            totalItems = totalItems,
            itemsPerPage = perPage
        )
    }
}
