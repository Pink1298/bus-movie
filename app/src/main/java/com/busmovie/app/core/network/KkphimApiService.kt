package com.busmovie.app.core.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

object LenientKkphimV1DataSerializer :
    LenientObjectSerializer<KkphimV1DataDto>(KkphimV1DataDto.serializer(), "LenientKkphimV1Data")

object LenientKkphimV1ParamsSerializer :
    LenientObjectSerializer<KkphimV1ParamsDto>(KkphimV1ParamsDto.serializer(), "LenientKkphimV1Params")

@Serializable
data class KkphimV1ListResponseDto(
    val status: JsonElement? = null,
    @Serializable(with = LenientStringSerializer::class)
    val msg: String? = null,
    @Serializable(with = LenientKkphimV1DataSerializer::class)
    val data: KkphimV1DataDto? = null
)

@Serializable
data class KkphimV1DataDto(
    @SerialName("APP_DOMAIN_CDN_IMAGE")
    @Serializable(with = LenientStringSerializer::class)
    val appDomainCdnImage: String? = null,
    @Serializable(with = LenientMovieSummaryListSerializer::class)
    val items: List<VsmovMovieSummaryDto> = emptyList(),
    @Serializable(with = LenientKkphimV1ParamsSerializer::class)
    val params: KkphimV1ParamsDto? = null
)

@Serializable
data class KkphimV1ParamsDto(
    @Serializable(with = LenientPaginationSerializer::class)
    val pagination: VsmovPaginationDto? = null
)

interface KkphimApiService {
    @GET("danh-sach/phim-moi-cap-nhat")
    suspend fun getNewUpdates(
        @Query("page") page: Int = 1
    ): VsmovMovieListResponseDto

    @GET("v1/api/danh-sach/{type}")
    suspend fun getV1MovieList(
        @Path("type") type: String,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("category") category: String? = null,
        @Query("country") country: String? = null,
        @Query("year") year: Int? = null
    ): KkphimV1ListResponseDto

    @GET("v1/api/tim-kiem")
    suspend fun searchMovies(
        @Query("keyword") keyword: String,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("category") category: String? = null,
        @Query("country") country: String? = null,
        @Query("year") year: Int? = null
    ): KkphimV1ListResponseDto

    @GET("v1/api/the-loai/{slug}")
    suspend fun getMoviesByCategory(
        @Path("slug") slug: String,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("country") country: String? = null,
        @Query("year") year: Int? = null
    ): KkphimV1ListResponseDto

    @GET("v1/api/quoc-gia/{slug}")
    suspend fun getMoviesByCountry(
        @Path("slug") slug: String,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("category") category: String? = null,
        @Query("year") year: Int? = null
    ): KkphimV1ListResponseDto

    @GET("v1/api/nam/{year}")
    suspend fun getMoviesByYear(
        @Path("year") year: Int,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("category") category: String? = null,
        @Query("country") country: String? = null
    ): KkphimV1ListResponseDto

    @GET("the-loai")
    suspend fun getCategories(): JsonElement

    @GET("quoc-gia")
    suspend fun getCountries(): JsonElement

    @GET("phim/{slug}")
    suspend fun getMovieDetail(
        @Path("slug") slug: String
    ): VsmovMovieDetailResponseDto
}
