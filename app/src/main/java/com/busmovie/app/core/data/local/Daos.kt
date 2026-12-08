package com.busmovie.app.core.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface WatchProgressDao {
    @Query("SELECT * FROM watch_progress ORDER BY updatedAtMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 30): Flow<List<WatchProgressEntity>>

    @Query("SELECT * FROM watch_progress WHERE movieSlug = :movieSlug LIMIT 1")
    fun observeByMovie(movieSlug: String): Flow<WatchProgressEntity?>

    @Query("SELECT * FROM watch_progress WHERE movieSlug = :movieSlug LIMIT 1")
    suspend fun getByMovie(movieSlug: String): WatchProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: WatchProgressEntity)

    @Query("DELETE FROM watch_progress WHERE movieSlug = :movieSlug")
    suspend fun deleteByMovie(movieSlug: String)

    @Query("DELETE FROM watch_progress")
    suspend fun clearAll()
}

@Dao
interface FavoriteDao {
    @Query("SELECT * FROM favorite_movies ORDER BY addedAtMs DESC")
    fun observeAll(): Flow<List<FavoriteMovieEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorite_movies WHERE movieSlug = :movieSlug)")
    fun observeIsFavorite(movieSlug: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: FavoriteMovieEntity)

    @Query("DELETE FROM favorite_movies WHERE movieSlug = :movieSlug")
    suspend fun delete(movieSlug: String)
}
