package com.busmovie.app.core.data.repository

import com.busmovie.app.core.data.local.FavoriteDao
import com.busmovie.app.core.data.local.FavoriteMovieEntity
import com.busmovie.app.core.data.local.MovieSourceMode
import com.busmovie.app.core.data.local.WatchProgressDao
import com.busmovie.app.core.data.local.WatchProgressEntity
import com.busmovie.app.core.model.ActiveSourceInfo
import com.busmovie.app.core.model.CatalogFilter
import com.busmovie.app.core.model.CatalogListKind
import com.busmovie.app.core.model.FavoriteMovie
import com.busmovie.app.core.model.MovieDetail
import com.busmovie.app.core.model.MovieSourceProvider
import com.busmovie.app.core.model.MovieSummary
import com.busmovie.app.core.model.PagedResult
import com.busmovie.app.core.model.PaginationInfo
import com.busmovie.app.core.model.TaxonItem
import com.busmovie.app.core.model.WatchProgress
import com.busmovie.app.core.network.KkphimSlugMapper
import com.busmovie.app.core.network.MovieCatalogDataSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import retrofit2.HttpException
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

sealed interface BrowseApiRoute {
    data class Search(
        val keyword: String,
        val categorySlug: String?,
        val countrySlug: String?,
        val year: Int?,
        val type: String?,
        val page: Int,
        val limit: Int
    ) : BrowseApiRoute

    data class ByCategory(
        val categorySlug: String,
        val countrySlug: String?,
        val year: Int?,
        val type: String?,
        val page: Int,
        val limit: Int
    ) : BrowseApiRoute

    data class ByCountry(
        val countrySlug: String,
        val year: Int?,
        val type: String?,
        val page: Int,
        val limit: Int
    ) : BrowseApiRoute

    data class ByYear(
        val year: Int,
        val type: String?,
        val page: Int,
        val limit: Int
    ) : BrowseApiRoute

    data class ByListKind(
        val listPath: String,
        val page: Int,
        val limit: Int
    ) : BrowseApiRoute
}

object CatalogQueryPlanner {
    fun plan(filter: CatalogFilter, page: Int = 1, limit: Int = 20): BrowseApiRoute {
        val kw = filter.keyword.trim()
        val cat = filter.categorySlug?.trim()?.takeIf { it.isNotEmpty() }
        val ctry = filter.countrySlug?.trim()?.takeIf { it.isNotEmpty() }
        val yr = filter.year
        val type = filter.listKind.queryTypeParam

        return when {
            kw.isNotEmpty() -> BrowseApiRoute.Search(
                keyword = kw,
                categorySlug = cat,
                countrySlug = ctry,
                year = yr,
                type = type,
                page = page,
                limit = limit
            )
            cat != null -> BrowseApiRoute.ByCategory(
                categorySlug = cat,
                countrySlug = ctry,
                year = yr,
                type = type,
                page = page,
                limit = limit
            )
            ctry != null -> BrowseApiRoute.ByCountry(
                countrySlug = ctry,
                year = yr,
                type = type,
                page = page,
                limit = limit
            )
            yr != null -> BrowseApiRoute.ByYear(
                year = yr,
                type = type,
                page = page,
                limit = limit
            )
            else -> BrowseApiRoute.ByListKind(
                listPath = filter.listKind.apiPath,
                page = page,
                limit = limit
            )
        }
    }
}

class SourceFailoverController(
    private val cooldownMs: Long = DEFAULT_COOLDOWN_MS,
    private val nowMs: () -> Long = { System.currentTimeMillis() }
) {
    private val cooldownUntilMs = mutableMapOf<MovieSourceProvider, Long>()

    @Synchronized
    fun orderedProviders(
        mode: MovieSourceMode,
        preferredHint: MovieSourceProvider? = null
    ): List<MovieSourceProvider> = when (mode) {
        MovieSourceMode.VSMOV_ONLY -> listOf(MovieSourceProvider.VSMOV)
        MovieSourceMode.KKPHIM_ONLY -> listOf(MovieSourceProvider.KKPHIM)
        MovieSourceMode.AUTO_VSMOV -> resolveAutoOrder(
            primary = MovieSourceProvider.VSMOV,
            secondary = MovieSourceProvider.KKPHIM,
            preferredHint = preferredHint
        )
        MovieSourceMode.PREFER_KKPHIM -> resolveAutoOrder(
            primary = MovieSourceProvider.KKPHIM,
            secondary = MovieSourceProvider.VSMOV,
            preferredHint = preferredHint
        )
    }

    private fun resolveAutoOrder(
        primary: MovieSourceProvider,
        secondary: MovieSourceProvider,
        preferredHint: MovieSourceProvider?
    ): List<MovieSourceProvider> {
        val now = nowMs()
        if (preferredHint != null && !isCoolingDownAt(preferredHint, now)) {
            val other = if (preferredHint == primary) secondary else primary
            return listOf(preferredHint, other)
        }
        val primaryCooling = isCoolingDownAt(primary, now)
        val secondaryCooling = isCoolingDownAt(secondary, now)
        return if (primaryCooling && !secondaryCooling) {
            listOf(secondary, primary)
        } else {
            listOf(primary, secondary)
        }
    }

    @Synchronized
    fun isCoolingDown(provider: MovieSourceProvider): Boolean = isCoolingDownAt(provider, nowMs())

    private fun isCoolingDownAt(provider: MovieSourceProvider, now: Long): Boolean {
        val until = cooldownUntilMs[provider] ?: return false
        if (now >= until) {
            cooldownUntilMs.remove(provider)
            return false
        }
        return true
    }

    @Synchronized
    fun recordFailure(provider: MovieSourceProvider, isOutage: Boolean) {
        if (isOutage) {
            cooldownUntilMs[provider] = nowMs() + cooldownMs
        }
    }

    @Synchronized
    fun recordSuccess(provider: MovieSourceProvider) {
        cooldownUntilMs.remove(provider)
    }

    @Synchronized
    fun resetCooldowns() {
        cooldownUntilMs.clear()
    }

    companion object {
        const val DEFAULT_COOLDOWN_MS = 120_000L

        fun isOutageException(throwable: Throwable): Boolean = when (throwable) {
            is IOException -> true
            is HttpException -> {
                val code = throwable.code()
                code >= 500 || code == 403 || code == 429 || code in 520..526
            }
            else -> false
        }

        fun defaultPrimaryFor(mode: MovieSourceMode): MovieSourceProvider = when (mode) {
            MovieSourceMode.PREFER_KKPHIM, MovieSourceMode.KKPHIM_ONLY -> MovieSourceProvider.KKPHIM
            MovieSourceMode.AUTO_VSMOV, MovieSourceMode.VSMOV_ONLY -> MovieSourceProvider.VSMOV
        }
    }
}

class MovieRepository(
    private val vsmovDataSource: MovieCatalogDataSource,
    private val kkphimDataSource: MovieCatalogDataSource,
    private val watchProgressDao: WatchProgressDao,
    private val favoriteDao: FavoriteDao,
    private val sourceModeFlow: Flow<MovieSourceMode>,
    private val failoverController: SourceFailoverController = SourceFailoverController()
) {
    private val sourcesByProvider: Map<MovieSourceProvider, MovieCatalogDataSource> = mapOf(
        MovieSourceProvider.VSMOV to vsmovDataSource,
        MovieSourceProvider.KKPHIM to kkphimDataSource
    )

    private val cachedCategories = ConcurrentHashMap<MovieSourceProvider, List<TaxonItem>>()
    private val cachedCountries = ConcurrentHashMap<MovieSourceProvider, List<TaxonItem>>()
    private val cachedYears = ConcurrentHashMap<MovieSourceProvider, List<TaxonItem>>()
    private val movieProviderHint = ConcurrentHashMap<String, MovieSourceProvider>()

    private val _activeSource = MutableStateFlow(ActiveSourceInfo())
    val activeSource: StateFlow<ActiveSourceInfo> = _activeSource.asStateFlow()

    val sourceMode: Flow<MovieSourceMode> = sourceModeFlow.distinctUntilChanged()

    fun resetFailoverState() {
        failoverController.resetCooldowns()
    }

    private fun markActiveSuccess(mode: MovieSourceMode, provider: MovieSourceProvider) {
        failoverController.recordSuccess(provider)
        val defaultPrimary = SourceFailoverController.defaultPrimaryFor(mode)
        val isAutoMode = mode == MovieSourceMode.AUTO_VSMOV || mode == MovieSourceMode.PREFER_KKPHIM
        _activeSource.value = ActiveSourceInfo(
            provider = provider,
            isFallbackActive = isAutoMode && provider != defaultPrimary
        )
    }

    private fun recordSummaryHints(provider: MovieSourceProvider, result: PagedResult<MovieSummary>) {
        result.items.forEach { movieProviderHint[it.slug] = provider }
    }

    private suspend fun <T> executeWithFailover(
        preferredHint: MovieSourceProvider? = null,
        block: suspend (MovieCatalogDataSource) -> T
    ): Result<T> {
        val mode = sourceModeFlow.first()
        val providers = failoverController.orderedProviders(mode, preferredHint = preferredHint)
        var lastError: Throwable? = null

        for (provider in providers) {
            val ds = sourcesByProvider.getValue(provider)
            try {
                val value = block(ds)
                markActiveSuccess(mode, provider)
                return Result.success(value)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                failoverController.recordFailure(provider, SourceFailoverController.isOutageException(t))
                lastError = t
            }
        }
        return Result.failure(lastError ?: IllegalStateException("Không có nguồn phim khả dụng"))
    }

    suspend fun getHomeCatalog(kind: CatalogListKind, page: Int = 1): Result<PagedResult<MovieSummary>> =
        executeWithFailover { ds ->
            ds.getHomeCatalog(kind, page = page).also { recordSummaryHints(ds.provider, it) }
        }

    suspend fun getCategoryFeed(slug: String, limit: Int = 16): Result<PagedResult<MovieSummary>> =
        executeWithFailover { ds ->
            ds.getCategoryFeed(slug = slug, limit = limit).also { recordSummaryHints(ds.provider, it) }
        }

    suspend fun getCountryFeed(slug: String, limit: Int = 16): Result<PagedResult<MovieSummary>> =
        executeWithFailover { ds ->
            ds.getCountryFeed(slug = slug, limit = limit).also { recordSummaryHints(ds.provider, it) }
        }

    suspend fun browse(filter: CatalogFilter, page: Int = 1, limit: Int = 20): Result<PagedResult<MovieSummary>> =
        executeWithFailover { ds ->
            ds.browse(filter, page = page, limit = limit).also { recordSummaryHints(ds.provider, it) }
        }

    suspend fun getCategories(): Result<List<TaxonItem>> =
        executeWithFailover { ds ->
            cachedCategories[ds.provider] ?: ds.getCategories()
                .also { if (it.isNotEmpty()) cachedCategories[ds.provider] = it }
        }

    suspend fun getCountries(): Result<List<TaxonItem>> =
        executeWithFailover { ds ->
            cachedCountries[ds.provider] ?: ds.getCountries()
                .also { if (it.isNotEmpty()) cachedCountries[ds.provider] = it }
        }

    suspend fun getYears(): Result<List<TaxonItem>> =
        executeWithFailover { ds ->
            cachedYears[ds.provider] ?: ds.getYears()
                .also { if (it.isNotEmpty()) cachedYears[ds.provider] = it }
        }

    suspend fun getMovieDetail(slug: String): Result<MovieDetail> {
        val mode = sourceModeFlow.first()
        val defaultPrimary = SourceFailoverController.defaultPrimaryFor(mode)
        val providers = failoverController.orderedProviders(mode, preferredHint = movieProviderHint[slug])
        var lastError: Throwable? = null
        var fallbackEmptyDetail: MovieDetail? = null

        for ((index, provider) in providers.withIndex()) {
            val ds = sourcesByProvider.getValue(provider)
            val allowSlugFallback = index > 0 ||
                provider != defaultPrimary ||
                KkphimSlugMapper.stripNumericIdSuffix(slug) != slug
            val detail = try {
                fetchDetailWithSlugFallback(ds, slug, allowKeywordSearch = allowSlugFallback)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                failoverController.recordFailure(provider, SourceFailoverController.isOutageException(t))
                lastError = t
                null
            }

            if (detail != null) {
                if (detail.servers.isNotEmpty() || index == providers.lastIndex) {
                    markActiveSuccess(mode, provider)
                    movieProviderHint[slug] = provider
                    movieProviderHint[detail.slug] = provider
                    return Result.success(detail)
                }
                // Keep empty-server detail in case the backup provider also has no playable servers.
                fallbackEmptyDetail = detail
            }
        }

        fallbackEmptyDetail?.let { return Result.success(it) }
        return Result.failure(lastError ?: NoSuchElementException("Không tìm thấy thông tin phim"))
    }

    private suspend fun fetchDetailWithSlugFallback(
        ds: MovieCatalogDataSource,
        slug: String,
        allowKeywordSearch: Boolean
    ): MovieDetail? {
        val direct = try {
            ds.getMovieDetail(slug)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            if (SourceFailoverController.isOutageException(t) || !allowKeywordSearch) {
                throw t
            }
            null
        }
        if (direct != null && direct.servers.isNotEmpty()) return direct

        val cleanSlug = KkphimSlugMapper.stripNumericIdSuffix(slug)
        if (allowKeywordSearch && cleanSlug != slug) {
            val byCleanSlug = runCatchingNonCancellation { ds.getMovieDetail(cleanSlug) }
            if (byCleanSlug != null && byCleanSlug.servers.isNotEmpty()) return byCleanSlug
        }

        if (allowKeywordSearch) {
            val keyword = cleanSlug.replace('-', ' ').trim()
            if (keyword.isNotEmpty()) {
                val searchRes = runCatchingNonCancellation {
                    ds.browse(CatalogFilter(keyword = keyword), page = 1, limit = 5)
                }
                val match = searchRes?.items?.let { items ->
                    items.firstOrNull { it.slug == slug }
                        ?: items.firstOrNull { it.slug == cleanSlug }
                        ?: items.firstOrNull { KkphimSlugMapper.stripNumericIdSuffix(it.slug) == cleanSlug }
                        ?: items.firstOrNull()
                }
                if (match != null && match.slug != slug && match.slug != cleanSlug) {
                    val searchedDetail = runCatchingNonCancellation { ds.getMovieDetail(match.slug) }
                    if (searchedDetail != null) return searchedDetail
                }
            }
        }
        return direct
    }

    private suspend fun <T> runCatchingNonCancellation(block: suspend () -> T): T? = try {
        block()
    } catch (ce: CancellationException) {
        throw ce
    } catch (_: Throwable) {
        null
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
