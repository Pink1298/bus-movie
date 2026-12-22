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

object VsmovMapper {
    private const val BASE_ORIGIN = "https://vsmov.com"
    private val whitespaceRegex = Regex("\\s+")
    private val htmlTagRegex = Regex("<[^>]+>")
    private val numericEntityRegex = Regex("&#(x?[0-9A-Fa-f]+);")
    private val namedEntities = mapOf(
        "&nbsp;" to " ",
        "&amp;" to "&",
        "&quot;" to "\"",
        "&apos;" to "'",
        "&#39;" to "'",
        "&lt;" to "<",
        "&gt;" to ">",
        "&ndash;" to "–",
        "&mdash;" to "—",
        "&hellip;" to "…",
        "&ldquo;" to "“",
        "&rdquo;" to "”",
        "&lsquo;" to "‘",
        "&rsquo;" to "’"
    )

    fun mapMovieList(dto: VsmovMovieListResponseDto): PagedResult<MovieSummary> {
        val baseImageHost = normalizeBaseImageHost(dto.pathImage)
        val items = dto.items
            .mapNotNull { mapSummary(it, baseImageHost) }
            .distinctBy { it.slug }
        val pagination = mapPagination(dto.pagination, fallbackCount = items.size)
        return PagedResult(items = items, pagination = pagination)
    }

    fun mapTaxons(dto: VsmovTaxonListResponseDto): List<TaxonItem> {
        val raw = dto.data?.items?.takeIf { it.isNotEmpty() } ?: dto.items
        return raw.mapNotNull { item ->
            val slug = item.slug?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val name = item.name?.trim()?.takeIf { it.isNotEmpty() } ?: slug
            val id = item.rawId.asStringOrNull() ?: item.id.asStringOrNull() ?: slug
            TaxonItem(id = id, name = name, slug = slug)
        }.distinctBy { it.slug }
    }

    fun mapMovieDetail(dto: VsmovMovieDetailResponseDto): MovieDetail? {
        val movie = dto.movie ?: return null
        val slug = movie.slug?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val name = movie.name?.trim()?.takeIf { it.isNotEmpty() } ?: slug

        // Verified against live VSMOV API: thumb_url is 500x750 portrait, poster_url is 500x281 backdrop.
        val portrait = normalizeImageUrl(movie.thumbUrl) ?: normalizeImageUrl(movie.posterUrl)
        val landscape = normalizeImageUrl(movie.posterUrl) ?: normalizeImageUrl(movie.thumbUrl)

        val servers = dto.episodes.mapNotNull { srv ->
            val cleanName = normalizeWhitespace(srv.serverName).ifEmpty { "Server mặc định" }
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
            synopsis = stripHtml(movie.content),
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
            actors = movie.actor.orEmpty().map { it.trim() }.filter { it.isNotEmpty() },
            directors = movie.director.orEmpty().map { it.trim() }.filter { it.isNotEmpty() },
            categories = movie.category.orEmpty().mapNotNull { cat ->
                val cSlug = cat.slug?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                TaxonItem(
                    id = cat.rawId.asStringOrNull() ?: cat.id.asStringOrNull() ?: cSlug,
                    name = cat.name?.trim()?.takeIf { it.isNotEmpty() } ?: cSlug,
                    slug = cSlug
                )
            },
            countries = movie.country.orEmpty().mapNotNull { c ->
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
        val portrait = normalizeImageUrl(dto.thumbUrl, baseImageHost)
            ?: normalizeImageUrl(dto.posterUrl, baseImageHost)
        val landscape = normalizeImageUrl(dto.posterUrl, baseImageHost)
            ?: normalizeImageUrl(dto.thumbUrl, baseImageHost)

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

    /**
     * Strictly prioritizes verified direct media URLs: HLS > DASH > MP4.
     * Embed links are NEVER passed to ExoPlayer as direct streams.
     */
    fun classifyPlaybackSource(dto: VsmovEpisodeDataDto): PlaybackSource {
        val hlsUrl = normalizeWebUrl(dto.linkM3u8)?.takeIf { isValidHttpUrl(it) }
        if (hlsUrl != null) {
            return PlaybackSource.DirectStream(hlsUrl, StreamType.HLS)
        }

        val dashUrl = (normalizeWebUrl(dto.linkDash) ?: normalizeWebUrl(dto.linkMpd))
            ?.takeIf { isValidHttpUrl(it) }
        if (dashUrl != null) {
            return PlaybackSource.DirectStream(dashUrl, StreamType.DASH)
        }

        val mp4Url = normalizeWebUrl(dto.linkMp4)?.takeIf { isValidHttpUrl(it) }
        if (mp4Url != null) {
            return PlaybackSource.DirectStream(mp4Url, StreamType.MP4)
        }

        val embedUrl = normalizeWebUrl(dto.linkEmbed)?.takeIf { isValidHttpUrl(it) }
        if (embedUrl != null) {
            detectDirectStreamTypeFromUrl(embedUrl)?.let { inferredDirectType ->
                return PlaybackSource.DirectStream(embedUrl, inferredDirectType)
            }
            return PlaybackSource.EmbedOnly(embedUrl)
        }

        return PlaybackSource.Unavailable
    }

    fun detectDirectStreamTypeFromUrl(url: String): StreamType? {
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        return when {
            path.endsWith(".m3u8") -> StreamType.HLS
            path.endsWith(".mpd") -> StreamType.DASH
            path.endsWith(".mp4") || path.endsWith(".m4v") -> StreamType.MP4
            else -> null
        }
    }

    fun normalizeImageUrl(raw: String?, baseHost: String = BASE_ORIGIN): String? {
        val cleaned = raw?.trim()?.replace("\\/", "/")?.takeIf { it.isNotEmpty() } ?: return null
        return when {
            cleaned.startsWith("http://", ignoreCase = true) ||
                cleaned.startsWith("https://", ignoreCase = true) -> cleaned
            cleaned.startsWith("//") -> "https:$cleaned"
            cleaned.startsWith("/") -> "${baseHost.trimEnd('/')}$cleaned"
            else -> "${baseHost.trimEnd('/')}/$cleaned"
        }
    }

    private fun normalizeBaseImageHost(pathImage: String?): String {
        val trimmed = pathImage?.trim()?.takeIf { it.isNotEmpty() } ?: return BASE_ORIGIN
        return when {
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed.trimEnd('/')
            else -> BASE_ORIGIN
        }
    }

    private fun normalizeWebUrl(raw: String?): String? {
        val cleaned = raw?.trim()?.replace("\\/", "/")?.takeIf { it.isNotEmpty() } ?: return null
        return if (cleaned.startsWith("//")) "https:$cleaned" else cleaned
    }

    private fun isValidHttpUrl(url: String): Boolean =
        url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)

    fun normalizeWhitespace(input: String?): String =
        input?.replace(whitespaceRegex, " ")?.trim().orEmpty()

    internal fun stripHtml(input: String?): String {
        if (input.isNullOrBlank()) return ""
        var text = input.replace(htmlTagRegex, " ")
        namedEntities.forEach { (entity, replacement) ->
            if (text.contains(entity, ignoreCase = true)) {
                text = text.replace(entity, replacement, ignoreCase = true)
            }
        }
        text = numericEntityRegex.replace(text) { match ->
            val raw = match.groupValues[1]
            val codePoint = if (raw.startsWith("x", ignoreCase = true)) {
                raw.substring(1).toIntOrNull(16)
            } else {
                raw.toIntOrNull(10)
            }
            if (codePoint != null && codePoint in 32..0x10FFFF) {
                String(Character.toChars(codePoint))
            } else {
                ""
            }
        }
        return text.replace(whitespaceRegex, " ").trim()
    }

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
