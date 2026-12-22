package com.busmovie.app

import com.busmovie.app.core.data.local.FavoriteDao
import com.busmovie.app.core.data.local.FavoriteMovieEntity
import com.busmovie.app.core.data.local.MovieSourceMode
import com.busmovie.app.core.data.local.WatchProgressDao
import com.busmovie.app.core.data.local.WatchProgressEntity
import com.busmovie.app.core.data.repository.MovieRepository
import com.busmovie.app.core.data.repository.SourceFailoverController
import com.busmovie.app.core.model.ActiveSourceInfo
import com.busmovie.app.core.model.AudioVersion
import com.busmovie.app.core.model.CatalogFilter
import com.busmovie.app.core.model.CatalogListKind
import com.busmovie.app.core.model.EpisodeItem
import com.busmovie.app.core.model.EpisodeServer
import com.busmovie.app.core.model.MovieDetail
import com.busmovie.app.core.model.MovieSourceProvider
import com.busmovie.app.core.model.MovieSummary
import com.busmovie.app.core.model.PagedResult
import com.busmovie.app.core.model.PaginationInfo
import com.busmovie.app.core.model.PlaybackSource
import com.busmovie.app.core.model.StreamType
import com.busmovie.app.core.model.TaxonItem
import com.busmovie.app.core.network.KkphimBrowseRoute
import com.busmovie.app.core.network.KkphimMapper
import com.busmovie.app.core.network.KkphimQueryPlanner
import com.busmovie.app.core.network.KkphimSlugMapper
import com.busmovie.app.core.network.KkphimV1ListResponseDto
import com.busmovie.app.core.network.MovieCatalogDataSource
import com.busmovie.app.core.network.VsmovMovieDetailResponseDto
import com.busmovie.app.core.network.VsmovMovieListResponseDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

class KkphimAndFailoverTest {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    }

    @Test
    fun `KkphimMapper maps v1 movie list with KKPhim portrait poster and CDN domain`() {
        val raw = """
            {
              "status": true,
              "msg": "done",
              "data": {
                "APP_DOMAIN_CDN_IMAGE": "https://phimimg.com",
                "items": [
                  {
                    "_id": "abc123",
                    "name": "Cửa Sổ Phòng Ngủ",
                    "origin_name": "The Bedroom Window",
                    "slug": "cua-so-phong-ngu",
                    "poster_url": "uploads/movies/20261222/cua-so-phong-ngu-poster.webp",
                    "thumb_url": "uploads/movies/20261222/cua-so-phong-ngu-thumb.webp",
                    "year": 1987,
                    "tmdb": {"type": "movie", "vote_average": 6.3}
                  }
                ],
                "params": {
                  "pagination": {"totalItems": 17604, "totalItemsPerPage": 20, "currentPage": 1, "totalPages": 881}
                }
              }
            }
        """.trimIndent()

        val mapped = KkphimMapper.mapV1MovieList(json.decodeFromString<KkphimV1ListResponseDto>(raw))
        assertEquals(1, mapped.items.size)
        val item = mapped.items.single()
        // KKPhim poster_url is portrait (500x750), thumb_url is landscape (780x438)
        assertEquals("https://phimimg.com/uploads/movies/20261222/cua-so-phong-ngu-poster.webp", item.portraitPosterUrl)
        assertEquals("https://phimimg.com/uploads/movies/20261222/cua-so-phong-ngu-thumb.webp", item.landscapeBackdropUrl)
        assertEquals(17604, mapped.pagination.totalItems)
        assertEquals(881, mapped.pagination.totalPages)
        assertTrue(mapped.pagination.hasNextPage)
    }

    @Test
    fun `KkphimMapper maps detail HLS direct stream with embed fallback and new updates list`() {
        val listRaw = """
            {
              "status": true,
              "items": [
                {
                  "_id": "m1",
                  "name": "Phim Mới",
                  "slug": "phim-moi",
                  "poster_url": "https://phimimg.com/p.webp",
                  "thumb_url": "https://phimimg.com/t.webp",
                  "year": 2026
                }
              ],
              "pagination": {"totalItems": 100, "totalItemsPerPage": 24, "currentPage": 1, "totalPages": 5}
            }
        """.trimIndent()
        val listMapped = KkphimMapper.mapNewUpdatesList(json.decodeFromString<VsmovMovieListResponseDto>(listRaw))
        assertEquals("https://phimimg.com/p.webp", listMapped.items.single().portraitPosterUrl)
        assertEquals("https://phimimg.com/t.webp", listMapped.items.single().landscapeBackdropUrl)

        val detailRaw = """
            {
              "status": true,
              "msg": "",
              "movie": {
                "_id": "m1",
                "name": "Cửa Sổ Phòng Ngủ",
                "slug": "cua-so-phong-ngu",
                "content": "<p>Phim &amp; hành động &ldquo;hay&rdquo;</p>",
                "poster_url": "https://phimimg.com/poster.webp",
                "thumb_url": "https://phimimg.com/thumb.webp",
                "year": 1987
              },
              "episodes": [
                {
                  "server_name": "Vietsub",
                  "server_data": [
                    {
                      "name": "Full",
                      "slug": "full",
                      "filename": "The Bedroom Window",
                      "link_embed": "https://player.phimapi.com/player/?url=https://a.kvp1202.com/index.m3u8",
                      "link_m3u8": "https://a.kvp1202.com/index.m3u8"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()
        val detail = KkphimMapper.mapMovieDetail(json.decodeFromString<VsmovMovieDetailResponseDto>(detailRaw))
        assertNotNull(detail)
        detail!!
        assertEquals("https://phimimg.com/poster.webp", detail.portraitPosterUrl)
        assertEquals("https://phimimg.com/thumb.webp", detail.landscapeBackdropUrl)
        assertEquals("Phim & hành động “hay”", detail.synopsis)
        val src = detail.servers.single().episodes.single().source as PlaybackSource.DirectStream
        assertEquals(StreamType.HLS, src.streamType)
        assertEquals("https://a.kvp1202.com/index.m3u8", src.url)
        assertEquals("https://player.phimapi.com/player/?url=https://a.kvp1202.com/index.m3u8", src.fallbackEmbedUrl)
    }

    @Test
    fun `KkphimMapper parses both wrapped object and bare array taxons plus default years`() {
        val wrapped = json.decodeFromString<JsonElement>(
            """{"status":"success","data":{"items":[{"_id":"1","name":"Hành Động","slug":"hanh-dong"}]}}"""
        )
        val bare = json.decodeFromString<JsonElement>(
            """[{"_id":"2","name":"Hài Hước","slug":"hai-huoc"}]"""
        )
        assertEquals("hanh-dong", KkphimMapper.mapTaxons(wrapped).single().slug)
        assertEquals("hai-huoc", KkphimMapper.mapTaxons(bare).single().slug)

        val years = KkphimMapper.defaultYears()
        assertEquals("2026", years.first().slug)
        assertEquals("1970", years.last().slug)
    }

    @Test
    fun `KkphimSlugMapper and KkphimQueryPlanner map slugs and multi-criteria routes`() {
        assertEquals("hai-huoc", KkphimSlugMapper.mapCategorySlug("hai"))
        assertEquals("hanh-dong", KkphimSlugMapper.mapCategorySlug("hanh-dong"))
        assertTrue(KkphimSlugMapper.isAnimationListSlug("hoat-hinh"))
        assertEquals(
            "avengers-4-hoi-ket",
            KkphimSlugMapper.stripNumericIdSuffix("avengers-4-hoi-ket-178544376755563")
        )
        assertEquals("mouse", KkphimSlugMapper.stripNumericIdSuffix("mouse"))

        val route = KkphimQueryPlanner.plan(
            CatalogFilter(
                listKind = CatalogListKind.SERIES_MOVIES,
                categorySlug = "hai",
                countrySlug = "han-quoc",
                year = 2025
            )
        )
        assertEquals(
            KkphimBrowseRoute.ByV1List(
                typePath = "phim-bo",
                categorySlug = "hai-huoc",
                countrySlug = "han-quoc",
                year = 2025,
                page = 1,
                limit = 20
            ),
            route
        )
    }

    @Test
    fun `SourceFailoverController handles modes, outage cooldown, 404 immunity, and recovery`() {
        var fakeNow = 1_000L
        val controller = SourceFailoverController(cooldownMs = 120_000L, nowMs = { fakeNow })

        assertEquals(
            listOf(MovieSourceProvider.VSMOV, MovieSourceProvider.KKPHIM),
            controller.orderedProviders(MovieSourceMode.AUTO_VSMOV)
        )
        assertEquals(
            listOf(MovieSourceProvider.KKPHIM, MovieSourceProvider.VSMOV),
            controller.orderedProviders(MovieSourceMode.PREFER_KKPHIM)
        )
        assertEquals(
            listOf(MovieSourceProvider.VSMOV),
            controller.orderedProviders(MovieSourceMode.VSMOV_ONLY)
        )
        assertEquals(
            listOf(MovieSourceProvider.KKPHIM),
            controller.orderedProviders(MovieSourceMode.KKPHIM_ONLY)
        )

        assertTrue(SourceFailoverController.isOutageException(IOException("timeout")))
        val err503 = HttpException(Response.error<Any>(503, "".toResponseBody("text/plain".toMediaType())))
        val err404 = HttpException(Response.error<Any>(404, "".toResponseBody("text/plain".toMediaType())))
        assertTrue(SourceFailoverController.isOutageException(err503))
        assertFalse(SourceFailoverController.isOutageException(err404))

        // 404 must not trigger cooldown
        controller.recordFailure(MovieSourceProvider.VSMOV, isOutage = false)
        assertFalse(controller.isCoolingDown(MovieSourceProvider.VSMOV))

        // Outage triggers cooldown and swaps backup to first
        controller.recordFailure(MovieSourceProvider.VSMOV, isOutage = true)
        assertTrue(controller.isCoolingDown(MovieSourceProvider.VSMOV))
        assertEquals(
            listOf(MovieSourceProvider.KKPHIM, MovieSourceProvider.VSMOV),
            controller.orderedProviders(MovieSourceMode.AUTO_VSMOV)
        )

        // Cooldown expires automatically
        fakeNow += 120_001L
        assertFalse(controller.isCoolingDown(MovieSourceProvider.VSMOV))
        assertEquals(
            listOf(MovieSourceProvider.VSMOV, MovieSourceProvider.KKPHIM),
            controller.orderedProviders(MovieSourceMode.AUTO_VSMOV)
        )

        // Manual reset clears cooldown immediately
        controller.recordFailure(MovieSourceProvider.KKPHIM, isOutage = true)
        assertTrue(controller.isCoolingDown(MovieSourceProvider.KKPHIM))
        controller.resetCooldowns()
        assertFalse(controller.isCoolingDown(MovieSourceProvider.KKPHIM))
    }

    @Test
    fun `MovieRepository falls back to KKPhim on VSMOV outage and resolves stripped slug detail`() = runBlocking {
        val sampleDetail = MovieDetail(
            id = "kk-1",
            slug = "avengers-4-hoi-ket",
            name = "Avengers 4: Hồi Kết",
            originName = "Avengers: Endgame",
            synopsis = "OK",
            type = "single",
            status = "completed",
            portraitPosterUrl = "https://phimimg.com/p.webp",
            landscapeBackdropUrl = "https://phimimg.com/t.webp",
            trailerUrl = null,
            durationText = "181 phút",
            episodeCurrent = "Full",
            episodeTotal = "1",
            qualityLabel = "FHD",
            langLabel = "Vietsub",
            year = 2019,
            viewCount = 10,
            tmdbRating = 8.4,
            actors = emptyList(),
            directors = emptyList(),
            categories = emptyList(),
            countries = emptyList(),
            servers = listOf(
                EpisodeServer(
                    serverName = "Vietsub",
                    audioVersion = AudioVersion.VIETSUB,
                    episodes = listOf(
                        EpisodeItem(
                            name = "Full",
                            slug = "full",
                            filename = "Avengers",
                            source = PlaybackSource.DirectStream("https://cdn.kkphim.test/index.m3u8", StreamType.HLS)
                        )
                    )
                )
            )
        )

        val vsmovDown = FakeCatalogDataSource(
            provider = MovieSourceProvider.VSMOV,
            failWith = IOException("vsmov unreachable")
        )
        val kkphimUp = FakeCatalogDataSource(
            provider = MovieSourceProvider.KKPHIM,
            homeItems = listOf(
                MovieSummary("kk-1", "avengers-4-hoi-ket", "Avengers 4: Hồi Kết", "Avengers: Endgame", "p", "t", 2019)
            ),
            detailsBySlug = mapOf("avengers-4-hoi-ket" to sampleDetail)
        )

        val repo = MovieRepository(
            vsmovDataSource = vsmovDown,
            kkphimDataSource = kkphimUp,
            watchProgressDao = NoOpWatchProgressDao(),
            favoriteDao = NoOpFavoriteDao(),
            sourceModeFlow = MutableStateFlow(MovieSourceMode.AUTO_VSMOV)
        )

        val homeRes = repo.getHomeCatalog(CatalogListKind.NEW_UPDATES)
        assertTrue(homeRes.isSuccess)
        assertEquals(1, homeRes.getOrThrow().items.size)
        assertEquals(
            ActiveSourceInfo(provider = MovieSourceProvider.KKPHIM, isFallbackActive = true),
            repo.activeSource.value
        )

        // Request using a VSMOV slug with numeric suffix — KKPhim fallback strips suffix and succeeds
        val detailRes = repo.getMovieDetail("avengers-4-hoi-ket-178544376755563")
        assertTrue(detailRes.isSuccess)
        assertEquals("avengers-4-hoi-ket", detailRes.getOrThrow().slug)
        assertTrue(detailRes.getOrThrow().servers.isNotEmpty())
    }

    private class FakeCatalogDataSource(
        override val provider: MovieSourceProvider,
        private val failWith: Throwable? = null,
        private val homeItems: List<MovieSummary> = emptyList(),
        private val detailsBySlug: Map<String, MovieDetail> = emptyMap()
    ) : MovieCatalogDataSource {
        override suspend fun getHomeCatalog(kind: CatalogListKind, page: Int): PagedResult<MovieSummary> {
            failWith?.let { throw it }
            return PagedResult(homeItems, PaginationInfo(page, 1, homeItems.size, 20))
        }

        override suspend fun getCategoryFeed(slug: String, limit: Int): PagedResult<MovieSummary> =
            getHomeCatalog(CatalogListKind.NEW_UPDATES, 1)

        override suspend fun getCountryFeed(slug: String, limit: Int): PagedResult<MovieSummary> =
            getHomeCatalog(CatalogListKind.NEW_UPDATES, 1)

        override suspend fun browse(filter: CatalogFilter, page: Int, limit: Int): PagedResult<MovieSummary> {
            failWith?.let { throw it }
            return PagedResult(homeItems, PaginationInfo(page, 1, homeItems.size, limit))
        }

        override suspend fun getCategories(): List<TaxonItem> = emptyList()
        override suspend fun getCountries(): List<TaxonItem> = emptyList()
        override suspend fun getYears(): List<TaxonItem> = emptyList()

        override suspend fun getMovieDetail(slug: String): MovieDetail? {
            failWith?.let { throw it }
            return detailsBySlug[slug]
        }
    }

    private class NoOpWatchProgressDao : WatchProgressDao {
        override fun observeRecent(limit: Int): Flow<List<WatchProgressEntity>> = flowOf(emptyList())
        override fun observeByMovie(movieSlug: String): Flow<WatchProgressEntity?> = flowOf(null)
        override suspend fun getByMovie(movieSlug: String): WatchProgressEntity? = null
        override suspend fun upsert(entity: WatchProgressEntity) = Unit
        override suspend fun deleteByMovie(movieSlug: String) = Unit
        override suspend fun clearAll() = Unit
    }

    private class NoOpFavoriteDao : FavoriteDao {
        override fun observeAll(): Flow<List<FavoriteMovieEntity>> = flowOf(emptyList())
        override fun observeIsFavorite(movieSlug: String): Flow<Boolean> = flowOf(false)
        override suspend fun upsert(entity: FavoriteMovieEntity) = Unit
        override suspend fun delete(movieSlug: String) = Unit
    }
}
