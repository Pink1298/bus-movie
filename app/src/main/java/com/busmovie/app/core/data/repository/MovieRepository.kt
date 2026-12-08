package com.busmovie.app.core.data.repository

import com.busmovie.app.core.data.local.FavoriteDao
import com.busmovie.app.core.data.local.FavoriteMovieEntity
import com.busmovie.app.core.data.local.WatchProgressDao
import com.busmovie.app.core.data.local.WatchProgressEntity
import com.busmovie.app.core.model.CatalogFilter
import com.busmovie.app.core.model.CatalogListKind
import com.busmovie.app.core.model.FavoriteMovie
import com.busmovie.app.core.model.MovieDetail
import com.busmovie.app.core.model.MovieSummary
import com.busmovie.app.core.model.PagedResult
import com.busmovie.app.core.model.PaginationInfo
import com.busmovie.app.core.model.TaxonItem
import com.busmovie.app.core.model.WatchProgress
import com.busmovie.app.core.network.VsmovApiService
import com.busmovie.app.core.network.VsmovMapper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class MovieRepository(
    private val api: VsmovApiService,
    private val watchProgressDao: WatchProgressDao,
    private val favoriteDao: FavoriteDao
) {
    private var cachedCategories: List<TaxonItem>? = null
    private var cachedCountries: List<TaxonItem>? = null
    private var cachedYears: List<TaxonItem>? = null

    suspend fun getHomeCatalog(kind: CatalogListKind, page: Int = 1): Result<PagedResult<MovieSummary>> =
        runCatching {
            VsmovMapper.mapMovieList(api.getMovieList(kind.apiPath, page = page))
        }

    suspend fun getCategoryFeed(slug: String, limit: Int = 16): Result<PagedResult<MovieSummary>> =
        runCatching {
            VsmovMapper.mapMovieList(api.getMoviesByCategory(slug = slug, page = 1, limit = limit))
        }

    suspend fun getCountryFeed(slug: String, limit: Int = 16): Result<PagedResult<MovieSummary>> =
        runCatching {
            VsmovMapper.mapMovieList(api.getMoviesByCountry(slug = slug, page = 1, limit = limit))
        }

    suspend fun browse(filter: CatalogFilter, page: Int = 1, limit: Int = 20): Result<PagedResult<MovieSummary>> =
        runCatching {
            val trimmedKeyword = filter.keyword.trim()
            if (trimmedKeyword.isNotEmpty()) {
                val searchRes = VsmovMapper.mapMovieList(
                    api.searchMovies(keyword = trimmedKeyword, page = page, limit = limit)
                )
                return@runCatching searchRes.copy(items = refineYear(searchRes.items, filter.year))
            }

            // VSMOV endpoints /the-loai/{slug}, /quoc-gia/{slug}, /nam/{year} are distinct routes.
            // When combined with year, refine the returned page client-side if another primary route was chosen.
            val rawResult = when {
                !filter.categorySlug.isNullOrBlank() ->
                    VsmovMapper.mapMovieList(api.getMoviesByCategory(filter.categorySlug, page = page, limit = limit))
                !filter.countrySlug.isNullOrBlank() ->
                    VsmovMapper.mapMovieList(api.getMoviesByCountry(filter.countrySlug, page = page, limit = limit))
                filter.year != null ->
                    VsmovMapper.mapMovieList(api.getMoviesByYear(filter.year, page = page, limit = limit))
                else ->
                    VsmovMapper.mapMovieList(api.getMovieList(filter.listKind.apiPath, page = page, limit = limit))
            }

            if (filter.year != null && (!filter.categorySlug.isNullOrBlank() || !filter.countrySlug.isNullOrBlank())) {
                rawResult.copy(items = refineYear(rawResult.items, filter.year))
            } else {
                rawResult
            }
        }

    private fun refineYear(items: List<MovieSummary>, year: Int?): List<MovieSummary> {
        if (year == null) return items
        return items.filter { it.year == null || it.year == year }
    }

    suspend fun getCategories(): Result<List<TaxonItem>> = runCatching {
        cachedCategories ?: VsmovMapper.mapTaxons(api.getCategories()).also { cachedCategories = it }
    }

    suspend fun getCountries(): Result<List<TaxonItem>> = runCatching {
        cachedCountries ?: VsmovMapper.mapTaxons(api.getCountries()).also { cachedCountries = it }
    }

    suspend fun getYears(): Result<List<TaxonItem>> = runCatching {
        cachedYears ?: VsmovMapper.mapTaxons(api.getYears())
            .filter { (it.slug.toIntOrNull() ?: 0) in 1970..2027 }
            .sortedByDescending { it.slug.toIntOrNull() ?: 0 }
            .also { cachedYears = it }
    }

    suspend fun getMovieDetail(slug: String): Result<MovieDetail> = runCatching {
        val dto = api.getMovieDetail(slug)
        VsmovMapper.mapMovieDetail(dto)
            ?: error(dto.msg?.takeIf { it.isNotBlank() } ?: "Không tìm thấy thông tin phim")
    }

    fun observeContinueWatching(limit: Int = 24): Flow<List<WatchProgress>> =
        watchProgressDao.observeRecent(limit).map { list -> list.map { it.toDomain() } }

    fun observeWatchProgress(movieSlug: String): Flow<WatchProgress?> =
        watchProgressDao.observeByMovie(movieSlug).map { it?.toDomain() }

    suspend fun getWatchProgress(movieSlug: String): WatchProgress? =
        watchProgressDao.getByMovie(movieSlug)?.toDomain()

    suspend fun saveWatchProgress(progress: WatchProgress) {
        watchProgressDao.upsert(WatchProgressEntity.fromDomain(progress))
    }

    suspend fun removeWatchProgress(movieSlug: String) {
        watchProgressDao.deleteByMovie(movieSlug)
    }

    fun observeFavorites(): Flow<List<FavoriteMovie>> =
        favoriteDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeIsFavorite(movieSlug: String): Flow<Boolean> =
        favoriteDao.observeIsFavorite(movieSlug)

    suspend fun setFavorite(movie: MovieDetail, favorite: Boolean) {
        if (favorite) {
            favoriteDao.upsert(
                FavoriteMovieEntity(
                    movieSlug = movie.slug,
                    movieName = movie.name,
                    originName = movie.originName,
                    posterUrl = movie.portraitPosterUrl,
                    backdropUrl = movie.landscapeBackdropUrl,
                    year = movie.year,
                    quality = movie.qualityLabel,
                    lang = movie.langLabel,
                    addedAtMs = System.currentTimeMillis()
                )
            )
        } else {
            favoriteDao.delete(movie.slug)
        }
    }

    suspend fun removeFavorite(movieSlug: String) {
        favoriteDao.delete(movieSlug)
    }

    companion object {
        fun emptyPage(): PagedResult<MovieSummary> = PagedResult(
            items = emptyList(),
            pagination = PaginationInfo(1, 1, 0, 20)
        )
    }
}
