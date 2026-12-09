package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackDao {
    @Query("SELECT * FROM tracks WHERE id = :id LIMIT 1")
    suspend fun getTrackById(id: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE id IN (:ids)")
    suspend fun getTracksByIds(ids: List<String>): List<TrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTrack(track: TrackEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTracks(tracks: List<TrackEntity>)

    @Query("SELECT * FROM tracks WHERE isLiked = 1 ORDER BY likedAtMs DESC")
    fun observeLikedTracks(): Flow<List<TrackEntity>>

    @Query("UPDATE tracks SET isLiked = :liked, likedAtMs = :likedAtMs WHERE id = :trackId")
    suspend fun setLiked(trackId: String, liked: Boolean, likedAtMs: Long)

    @Query("UPDATE tracks SET localFilePath = :localPath WHERE id = :trackId")
    suspend fun setLocalFilePath(trackId: String, localPath: String?)

    @Query("SELECT * FROM tracks WHERE localFilePath IS NOT NULL AND localFilePath != '' ORDER BY updatedAtMs DESC")
    fun observeDownloadedTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks ORDER BY updatedAtMs DESC LIMIT :limit")
    fun observeCachedTracks(limit: Int = 50): Flow<List<TrackEntity>>
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY isPinned DESC, createdAtMs DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists WHERE id = :playlistId LIMIT 1")
    suspend fun getPlaylistById(playlistId: String): PlaylistEntity?

    @Query("SELECT * FROM playlists WHERE id = :playlistId LIMIT 1")
    fun observePlaylistById(playlistId: String): Flow<PlaylistEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(playlist: PlaylistEntity)

    @Query("UPDATE playlists SET name = :name WHERE id = :playlistId")
    suspend fun renamePlaylist(playlistId: String, name: String)

    @Query("UPDATE playlists SET isPinned = :pinned WHERE id = :playlistId")
    suspend fun setPinned(playlistId: String, pinned: Boolean)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: String)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun clearPlaylistTracks(playlistId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylistTrack(crossRef: PlaylistTrackCrossRef)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylistTracks(crossRefs: List<PlaylistTrackCrossRef>)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun removeTrackFromPlaylist(playlistId: String, trackId: String)

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun nextSortOrder(playlistId: String): Int

    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN playlist_tracks pt ON t.id = pt.trackId
        WHERE pt.playlistId = :playlistId
        ORDER BY pt.sortOrder ASC
        """
    )
    fun observeTracksForPlaylist(playlistId: String): Flow<List<TrackEntity>>

    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN playlist_tracks pt ON t.id = pt.trackId
        WHERE pt.playlistId = :playlistId
        ORDER BY pt.sortOrder ASC
        """
    )
    suspend fun getTracksForPlaylist(playlistId: String): List<TrackEntity>

    @Query("SELECT * FROM playlist_tracks")
    fun observeAllCrossRefs(): Flow<List<PlaylistTrackCrossRef>>

    @Query(
        """
        SELECT DISTINCT t.* FROM tracks t
        INNER JOIN playlist_tracks pt ON t.id = pt.trackId
        """
    )
    fun observeAllPlaylistTracks(): Flow<List<TrackEntity>>

    @Transaction
    suspend fun reorderPlaylistTracks(playlistId: String, orderedTrackIds: List<String>) {
        clearPlaylistTracks(playlistId)
        val refs = orderedTrackIds.mapIndexed { index, trackId ->
            PlaylistTrackCrossRef(playlistId = playlistId, trackId = trackId, sortOrder = index)
        }
        insertPlaylistTracks(refs)
    }
}

@Dao
interface ListeningHistoryDao {
    @Insert
    suspend fun insertEvent(event: ListeningEventEntity)

    @Query("SELECT * FROM listening_events ORDER BY playedAtMs DESC")
    fun observeAllEvents(): Flow<List<ListeningEventEntity>>

    @Query("SELECT * FROM listening_events ORDER BY playedAtMs DESC LIMIT :limit")
    fun observeRecentEvents(limit: Int = 30): Flow<List<ListeningEventEntity>>

    @Query("SELECT * FROM listening_events WHERE yearMonth = :yearMonth ORDER BY playedAtMs DESC")
    fun observeEventsForMonth(yearMonth: String): Flow<List<ListeningEventEntity>>

    @Query("SELECT * FROM listening_events WHERE year = :year ORDER BY playedAtMs DESC")
    fun observeEventsForYear(year: Int): Flow<List<ListeningEventEntity>>

    @Query("SELECT COUNT(DISTINCT trackId) FROM listening_events")
    fun observeUniqueSongsCount(): Flow<Int>

    @Query("SELECT COUNT(DISTINCT trackId) FROM listening_events WHERE yearMonth = :yearMonth")
    fun observeUniqueSongsCountForMonth(yearMonth: String): Flow<Int>

    @Query("SELECT COUNT(DISTINCT trackId) FROM listening_events WHERE year = :year")
    fun observeUniqueSongsCountForYear(year: Int): Flow<Int>

    @Query("DELETE FROM listening_events")
    suspend fun clearHistory()
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY timestampMs DESC LIMIT 20")
    fun observeRecentSearches(): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSearch(entry: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE `query` = :query")
    suspend fun deleteSearch(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clearAll()
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY updatedAtMs DESC")
    fun observeDownloads(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE trackId = :trackId LIMIT 1")
    suspend fun getDownload(trackId: String): DownloadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDownload(download: DownloadEntity)

    @Query("DELETE FROM downloads WHERE trackId = :trackId")
    suspend fun deleteDownload(trackId: String)
}

@Dao
interface LyricsCacheDao {
    @Query("SELECT * FROM lyrics_cache WHERE trackKey = :trackKey LIMIT 1")
    suspend fun getCachedLyrics(trackKey: String): LyricsCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLyrics(entry: LyricsCacheEntity)
}
