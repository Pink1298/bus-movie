package com.busmovie.app.core.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        WatchProgressEntity::class,
        FavoriteMovieEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class BusMovieDatabase : RoomDatabase() {
    abstract fun watchProgressDao(): WatchProgressDao
    abstract fun favoriteDao(): FavoriteDao

    companion object {
        fun create(context: Context): BusMovieDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                BusMovieDatabase::class.java,
                "busmovie.db"
            ).fallbackToDestructiveMigration().build()
    }
}
