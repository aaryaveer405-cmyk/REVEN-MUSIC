package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.AudioQuality
import com.example.domain.model.DownloadItem
import com.example.domain.model.DownloadStatus
import com.example.domain.model.Track

@Entity(
    tableName = "tracks",
    indices = [Index("isLiked"), Index("localFilePath"), Index("updatedAtMs")],
)
data class TrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val artistId: String,
    val album: String,
    val albumId: String,
    val genre: String,
    val durationMs: Long,
    val artworkUrl: String,
    val streamUrl: String,
    val downloadUrl: String,
    val isDownloadable: Boolean,
    val sourceProvider: String,
    val localFilePath: String?,
    val isLiked: Boolean,
    val likedAtMs: Long,
    val isVideoAvailable: Boolean,
    val videoUrl: String?,
    val updatedAtMs: Long = System.currentTimeMillis(),
) {
    fun toDomain(): Track = Track(
        id = id,
        title = title,
        artist = artist,
        artistId = artistId,
        album = album,
        albumId = albumId,
        genre = genre,
        durationMs = durationMs,
        artworkUrl = artworkUrl,
        streamUrl = streamUrl,
        downloadUrl = downloadUrl,
        isDownloadable = isDownloadable,
        sourceProvider = sourceProvider,
        localFilePath = localFilePath,
        isLiked = isLiked,
        isVideoAvailable = isVideoAvailable,
        videoUrl = videoUrl,
        supportedQualities = if (sourceProvider == "iTunes Preview") {
            listOf(AudioQuality.STANDARD)
        } else {
            listOf(AudioQuality.DATA_SAVER, AudioQuality.STANDARD, AudioQuality.HIGH)
        },
    )
}

fun Track.toEntity(existingLiked: Boolean = isLiked, existingLikedAt: Long = 0L, existingLocalPath: String? = localFilePath): TrackEntity {
    return TrackEntity(
        id = id,
        title = title,
        artist = artist,
        artistId = artistId,
        album = album,
        albumId = albumId,
        genre = genre,
        durationMs = durationMs,
        artworkUrl = artworkUrl,
        streamUrl = streamUrl,
        downloadUrl = downloadUrl,
        isDownloadable = isDownloadable,
        sourceProvider = sourceProvider,
        localFilePath = existingLocalPath ?: localFilePath,
        isLiked = existingLiked || isLiked,
        likedAtMs = if (existingLikedAt > 0L) existingLikedAt else if (isLiked) System.currentTimeMillis() else 0L,
        isVideoAvailable = isVideoAvailable,
        videoUrl = videoUrl,
    )
}

@Entity(
    tableName = "playlists",
    indices = [Index("isImported"), Index("createdAtMs")],
)
data class PlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val artworkUrl: String,
    val isPinned: Boolean,
    val isImported: Boolean,
    val importSource: String?,
    val createdAtMs: Long,
)

@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "trackId"],
    indices = [Index("playlistId"), Index("trackId")],
)
data class PlaylistTrackCrossRef(
    val playlistId: String,
    val trackId: String,
    val sortOrder: Int,
    val addedAtMs: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "listening_events",
    indices = [Index("trackId"), Index("yearMonth"), Index("year")],
)
data class ListeningEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String,
    val artworkUrl: String,
    val playedAtMs: Long,
    val durationListenedMs: Long,
    val yearMonth: String, // YYYY-MM
    val year: Int,
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val timestampMs: Long,
)

@Entity(
    tableName = "downloads",
    indices = [Index("status"), Index("updatedAtMs")],
)
data class DownloadEntity(
    @PrimaryKey val trackId: String,
    val title: String,
    val artist: String,
    val artworkUrl: String,
    val status: String,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val localPath: String?,
    val errorMessage: String?,
    val updatedAtMs: Long = System.currentTimeMillis(),
) {
    fun toDomain(): DownloadItem = DownloadItem(
        trackId = trackId,
        title = title,
        artist = artist,
        artworkUrl = artworkUrl,
        status = runCatching { DownloadStatus.valueOf(status) }.getOrDefault(DownloadStatus.FAILED),
        bytesDownloaded = bytesDownloaded,
        totalBytes = totalBytes,
        localPath = localPath,
        errorMessage = errorMessage,
    )
}

@Entity(tableName = "lyrics_cache")
data class LyricsCacheEntity(
    @PrimaryKey val trackKey: String,
    val syncedLrc: String?,
    val plainLyrics: String?,
    val providerName: String,
    val fetchedAtMs: Long,
)
