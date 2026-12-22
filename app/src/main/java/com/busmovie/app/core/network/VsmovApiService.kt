package com.busmovie.app.core.network

import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface VsmovApiService {
    @GET("danh-sach/{type}")
    suspend fun getMovieList(
        @Path("type") type: String,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int? = null
    ): VsmovMovieListResponseDto

    @GET("tim-kiem")
    suspend fun searchMovies(
        @Query("keyword") keyword: String,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("category") category: String? = null,
        @Query("country") country: String? = null,
        @Query("year") year: Int? = null,
        @Query("type") type: String? = null
    ): VsmovMovieListResponseDto

    @GET("the-loai")
    suspend fun getCategories(): VsmovTaxonListResponseDto

    @GET("the-loai/{slug}")
    suspend fun getMoviesByCategory(
        @Path("slug") slug: String,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("country") country: String? = null,
        @Query("year") year: Int? = null,
        @Query("type") type: String? = null
    ): VsmovMovieListResponseDto

    @GET("quoc-gia")
    suspend fun getCountries(): VsmovTaxonListResponseDto

    @GET("quoc-gia/{slug}")
    suspend fun getMoviesByCountry(
        @Path("slug") slug: String,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("year") year: Int? = null,
        @Query("type") type: String? = null
    ): VsmovMovieListResponseDto

    @GET("nam")
    suspend fun getYears(): VsmovTaxonListResponseDto

    @GET("nam/{year}")
    suspend fun getMoviesByYear(
        @Path("year") year: Int,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("type") type: String? = null
    ): VsmovMovieListResponseDto

    @GET("phim/{slug}")
    suspend fun getMovieDetail(
        @Path("slug") slug: String
    ): VsmovMovieDetailResponseDto
}
