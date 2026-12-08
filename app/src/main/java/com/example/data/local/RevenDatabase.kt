package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        TrackEntity::class,
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class,
        ListeningEventEntity::class,
        SearchHistoryEntity::class,
        DownloadEntity::class,
        LyricsCacheEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class RevenDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun listeningHistoryDao(): ListeningHistoryDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun downloadDao(): DownloadDao
    abstract fun lyricsCacheDao(): LyricsCacheDao

    companion object {
        @Volatile
        private var INSTANCE: RevenDatabase? = null

        fun getInstance(context: Context): RevenDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RevenDatabase::class.java,
                    "reven_music.db",
                ).build().also { INSTANCE = it }
            }
        }
    }
}
