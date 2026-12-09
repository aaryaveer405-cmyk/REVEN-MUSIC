package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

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
    version = 2,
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
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tracks_isLiked` ON `tracks` (`isLiked`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tracks_localFilePath` ON `tracks` (`localFilePath`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tracks_updatedAtMs` ON `tracks` (`updatedAtMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_playlists_isImported` ON `playlists` (`isImported`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_playlists_createdAtMs` ON `playlists` (`createdAtMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_downloads_status` ON `downloads` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_downloads_updatedAtMs` ON `downloads` (`updatedAtMs`)")
            }
        }

        @Volatile
        private var INSTANCE: RevenDatabase? = null

        fun getInstance(context: Context): RevenDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RevenDatabase::class.java,
                    "reven_music.db",
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
