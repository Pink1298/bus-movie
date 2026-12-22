package com.busmovie.app.core.network

import com.busmovie.app.core.data.repository.BrowseApiRoute
import com.busmovie.app.core.data.repository.CatalogQueryPlanner
import com.busmovie.app.core.model.CatalogFilter
import com.busmovie.app.core.model.CatalogListKind
import com.busmovie.app.core.model.MovieDetail
import com.busmovie.app.core.model.MovieSourceProvider
import com.busmovie.app.core.model.MovieSummary
import com.busmovie.app.core.model.PagedResult
import com.busmovie.app.core.model.TaxonItem

interface MovieCatalogDataSource {
    val provider: MovieSourceProvider

    suspend fun getHomeCatalog(kind: CatalogListKind, page: Int = 1): PagedResult<MovieSummary>
    suspend fun getCategoryFeed(slug: String, limit: Int = 16): PagedResult<MovieSummary>
    suspend fun getCountryFeed(slug: String, limit: Int = 16): PagedResult<MovieSummary>
    suspend fun browse(filter: CatalogFilter, page: Int = 1, limit: Int = 20): PagedResult<MovieSummary>
    suspend fun getCategories(): List<TaxonItem>
    suspend fun getCountries(): List<TaxonItem>
    suspend fun getYears(): List<TaxonItem>
    suspend fun getMovieDetail(slug: String): MovieDetail?
}

class VsmovCatalogDataSource(
    private val api: VsmovApiService
) : MovieCatalogDataSource {
    override val provider: MovieSourceProvider = MovieSourceProvider.VSMOV

    override suspend fun getHomeCatalog(kind: CatalogListKind, page: Int): PagedResult<MovieSummary> =
        VsmovMapper.mapMovieList(api.getMovieList(kind.apiPath, page = page))

    override suspend fun getCategoryFeed(slug: String, limit: Int): PagedResult<MovieSummary> =
        VsmovMapper.mapMovieList(api.getMoviesByCategory(slug = slug, page = 1, limit = limit))

    override suspend fun getCountryFeed(slug: String, limit: Int): PagedResult<MovieSummary> =
        VsmovMapper.mapMovieList(api.getMoviesByCountry(slug = slug, page = 1, limit = limit))

    override suspend fun browse(filter: CatalogFilter, page: Int, limit: Int): PagedResult<MovieSummary> {
        val dto = when (val route = CatalogQueryPlanner.plan(filter, page = page, limit = limit)) {
            is BrowseApiRoute.Search -> api.searchMovies(
                keyword = route.keyword,
                page = route.page,
                limit = route.limit,
                category = route.categorySlug,
                country = route.countrySlug,
                year = route.year,
                type = route.type
            )
            is BrowseApiRoute.ByCategory -> api.getMoviesByCategory(
                slug = route.categorySlug,
                page = route.page,
                limit = route.limit,
                country = route.countrySlug,
                year = route.year,
                type = route.type
            )
            is BrowseApiRoute.ByCountry -> api.getMoviesByCountry(
                slug = route.countrySlug,
                page = route.page,
                limit = route.limit,
                year = route.year,
                type = route.type
            )
            is BrowseApiRoute.ByYear -> api.getMoviesByYear(
                year = route.year,
                page = route.page,
                limit = route.limit,
                type = route.type
            )
            is BrowseApiRoute.ByListKind -> api.getMovieList(
                type = route.listPath,
                page = route.page,
                limit = route.limit
            )
        }
        return VsmovMapper.mapMovieList(dto)
    }

    override suspend fun getCategories(): List<TaxonItem> =
        VsmovMapper.mapTaxons(api.getCategories())

    override suspend fun getCountries(): List<TaxonItem> =
        VsmovMapper.mapTaxons(api.getCountries())

    override suspend fun getYears(): List<TaxonItem> =
        VsmovMapper.mapTaxons(api.getYears())
            .filter { (it.slug.toIntOrNull() ?: 0) in 1970..2027 }
            .sortedByDescending { it.slug.toIntOrNull() ?: 0 }

    override suspend fun getMovieDetail(slug: String): MovieDetail? =
        VsmovMapper.mapMovieDetail(api.getMovieDetail(slug))
}

sealed interface KkphimBrowseRoute {
    data class Search(
        val keyword: String,
        val categorySlug: String?,
        val countrySlug: String?,
        val year: Int?,
        val page: Int,
        val limit: Int
    ) : KkphimBrowseRoute

    data class ByV1List(
        val typePath: String,
        val categorySlug: String?,
        val countrySlug: String?,
        val year: Int?,
        val page: Int,
        val limit: Int
    ) : KkphimBrowseRoute

    data class ByCategory(
        val categorySlug: String,
        val countrySlug: String?,
        val year: Int?,
        val page: Int,
        val limit: Int
    ) : KkphimBrowseRoute

    data class ByCountry(
        val countrySlug: String,
        val year: Int?,
        val page: Int,
        val limit: Int
    ) : KkphimBrowseRoute

    data class ByYear(
        val year: Int,
        val page: Int,
        val limit: Int
    ) : KkphimBrowseRoute

    data class NewUpdates(val page: Int) : KkphimBrowseRoute
}

object KkphimQueryPlanner {
    fun plan(filter: CatalogFilter, page: Int = 1, limit: Int = 20): KkphimBrowseRoute {
        val kw = filter.keyword.trim()
        val cat = filter.categorySlug?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { KkphimSlugMapper.mapCategorySlug(it) }
        val ctry = filter.countrySlug?.trim()?.takeIf { it.isNotEmpty() }
        val yr = filter.year

        return when {
            kw.isNotEmpty() -> KkphimBrowseRoute.Search(
                keyword = kw,
                categorySlug = cat,
                countrySlug = ctry,
                year = yr,
                page = page,
                limit = limit
            )
            filter.listKind != CatalogListKind.NEW_UPDATES -> KkphimBrowseRoute.ByV1List(
                typePath = filter.listKind.apiPath,
                categorySlug = cat,
                countrySlug = ctry,
                year = yr,
                page = page,
                limit = limit
            )
            cat != null -> KkphimBrowseRoute.ByCategory(
                categorySlug = cat,
                countrySlug = ctry,
                year = yr,
                page = page,
                limit = limit
            )
            ctry != null -> KkphimBrowseRoute.ByCountry(
                countrySlug = ctry,
                year = yr,
                page = page,
                limit = limit
            )
            yr != null -> KkphimBrowseRoute.ByYear(
                year = yr,
                page = page,
                limit = limit
            )
            else -> KkphimBrowseRoute.NewUpdates(page = page)
        }
    }
}

class KkphimCatalogDataSource(
    private val api: KkphimApiService
) : MovieCatalogDataSource {
    override val provider: MovieSourceProvider = MovieSourceProvider.KKPHIM

    override suspend fun getHomeCatalog(kind: CatalogListKind, page: Int): PagedResult<MovieSummary> =
        when (kind) {
            CatalogListKind.NEW_UPDATES -> KkphimMapper.mapNewUpdatesList(api.getNewUpdates(page = page))
            CatalogListKind.SINGLE_MOVIES, CatalogListKind.SERIES_MOVIES ->
                KkphimMapper.mapV1MovieList(api.getV1MovieList(type = kind.apiPath, page = page, limit = 20))
        }

    override suspend fun getCategoryFeed(slug: String, limit: Int): PagedResult<MovieSummary> =
        if (KkphimSlugMapper.isAnimationListSlug(slug)) {
            KkphimMapper.mapV1MovieList(api.getV1MovieList(type = "hoat-hinh", page = 1, limit = limit))
        } else {
            val mappedSlug = KkphimSlugMapper.mapCategorySlug(slug)
            KkphimMapper.mapV1MovieList(api.getMoviesByCategory(slug = mappedSlug, page = 1, limit = limit))
        }

    override suspend fun getCountryFeed(slug: String, limit: Int): PagedResult<MovieSummary> =
        KkphimMapper.mapV1MovieList(api.getMoviesByCountry(slug = slug, page = 1, limit = limit))

    override suspend fun browse(filter: CatalogFilter, page: Int, limit: Int): PagedResult<MovieSummary> =
        when (val route = KkphimQueryPlanner.plan(filter, page = page, limit = limit)) {
            is KkphimBrowseRoute.Search -> KkphimMapper.mapV1MovieList(
                api.searchMovies(
                    keyword = route.keyword,
                    page = route.page,
                    limit = route.limit,
                    category = route.categorySlug,
                    country = route.countrySlug,
                    year = route.year
                )
            )
            is KkphimBrowseRoute.ByV1List -> KkphimMapper.mapV1MovieList(
                api.getV1MovieList(
                    type = route.typePath,
                    page = route.page,
                    limit = route.limit,
                    category = route.categorySlug,
                    country = route.countrySlug,
                    year = route.year
                )
            )
            is KkphimBrowseRoute.ByCategory -> KkphimMapper.mapV1MovieList(
                api.getMoviesByCategory(
                    slug = route.categorySlug,
                    page = route.page,
                    limit = route.limit,
                    country = route.countrySlug,
                    year = route.year
                )
            )
            is KkphimBrowseRoute.ByCountry -> KkphimMapper.mapV1MovieList(
                api.getMoviesByCountry(
                    slug = route.countrySlug,
                    page = route.page,
                    limit = route.limit,
                    year = route.year
                )
            )
            is KkphimBrowseRoute.ByYear -> KkphimMapper.mapV1MovieList(
                api.getMoviesByYear(
                    year = route.year,
                    page = route.page,
                    limit = route.limit
                )
            )
            is KkphimBrowseRoute.NewUpdates -> KkphimMapper.mapNewUpdatesList(
                api.getNewUpdates(page = route.page)
            )
        }

    override suspend fun getCategories(): List<TaxonItem> =
        KkphimMapper.mapTaxons(api.getCategories())

    override suspend fun getCountries(): List<TaxonItem> =
        KkphimMapper.mapTaxons(api.getCountries())

    override suspend fun getYears(): List<TaxonItem> =
        KkphimMapper.defaultYears()

    override suspend fun getMovieDetail(slug: String): MovieDetail? =
        KkphimMapper.mapMovieDetail(api.getMovieDetail(slug))
}
