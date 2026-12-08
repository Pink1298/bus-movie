package com.busmovie.app.core.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.busmovie.app.core.model.FavoriteMovie
import com.busmovie.app.core.model.WatchProgress

@Entity(tableName = "watch_progress")
data class WatchProgressEntity(
    @PrimaryKey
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
    fun toDomain(): WatchProgress = WatchProgress(
        movieSlug = movieSlug,
        episodeSlug = episodeSlug,
        episodeName = episodeName,
        serverName = serverName,
        movieName = movieName,
        posterUrl = posterUrl,
        positionMs = positionMs,
        durationMs = durationMs,
        updatedAtMs = updatedAtMs
    )

    companion object {
        fun fromDomain(progress: WatchProgress): WatchProgressEntity = WatchProgressEntity(
            movieSlug = progress.movieSlug,
            episodeSlug = progress.episodeSlug,
            episodeName = progress.episodeName,
            serverName = progress.serverName,
            movieName = progress.movieName,
            posterUrl = progress.posterUrl,
            positionMs = progress.positionMs,
            durationMs = progress.durationMs,
            updatedAtMs = progress.updatedAtMs
        )
    }
}

@Entity(tableName = "favorite_movies")
data class FavoriteMovieEntity(
    @PrimaryKey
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
    fun toDomain(): FavoriteMovie = FavoriteMovie(
        movieSlug = movieSlug,
        movieName = movieName,
        originName = originName,
        posterUrl = posterUrl,
        backdropUrl = backdropUrl,
        year = year,
        quality = quality,
        lang = lang,
        addedAtMs = addedAtMs
    )
}
