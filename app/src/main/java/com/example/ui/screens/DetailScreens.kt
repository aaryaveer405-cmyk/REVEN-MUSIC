package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ListeningEventEntity
import com.example.domain.model.DownloadItem
import com.example.domain.model.DownloadStatus
import com.example.domain.model.PlaybackUiState
import com.example.domain.model.Playlist
import com.example.domain.model.Track
import com.example.ui.DetailUiState
import com.example.ui.components.RevenTopBar
import com.example.ui.components.TrackArtwork
import com.example.ui.components.TrackRowItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PlaylistDetailScreen(
    playlist: Playlist?,
    playbackState: PlaybackUiState,
    onBack: () -> Unit,
    onPlayAll: (List<Track>, Boolean) -> Unit,
    onDownloadAll: (List<Track>, String) -> Unit,
    onPlaylistMore: (Playlist) -> Unit,
    onTrackClick: (Track, List<Track>) -> Unit,
    onTrackMore: (Track) -> Unit,
    onReorderTracks: (String, List<Track>) -> Unit,
    onRemoveTrack: (String, String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        RevenTopBar(
            title = playlist?.name ?: "Playlist",
            onBack = onBack,
            trailing = {
                if (playlist != null) {
                    IconButton(onClick = { onPlaylistMore(playlist) }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Playlist options")
                    }
                }
            },
        )
        if (playlist == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Playlist not found.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 160.dp),
        ) {
            item(key = "pl_hero") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    TrackArtwork(playlist.artworkUrl, playlist.name, size = 180.dp, cornerRadius = 20.dp)
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = playlist.name,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (playlist.description.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = playlist.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = { onPlayAll(playlist.tracks, false) },
                            enabled = playlist.tracks.isNotEmpty(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Play")
                        }
                        OutlinedButton(
                            onClick = { onPlayAll(playlist.tracks, true) },
                            enabled = playlist.tracks.isNotEmpty(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Shuffle")
                        }
                        IconButton(
                            onClick = { onDownloadAll(playlist.tracks, playlist.name) },
                            enabled = playlist.tracks.isNotEmpty(),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("playlist_download_all"),
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = "Download playlist")
                        }
                    }
                }
            }

            if (playlist.tracks.isEmpty()) {
                item(key = "pl_empty") {
                    Text(
                        text = "This playlist is empty. Add songs from Search or Home.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            } else {
                itemsIndexed(playlist.tracks, key = { idx, t -> "${t.id}_$idx" }) { index, track ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            TrackRowItem(
                                track = track,
                                isCurrent = playbackState.currentTrack?.id == track.id,
                                isPlaying = playbackState.isPlaying,
                                onClick = { onTrackClick(track, playlist.tracks) },
                                onMoreClick = { onTrackMore(track) },
                            )
                        }
                        Column {
                            if (index > 0) {
                                IconButton(
                                    onClick = {
                                        val mutable = playlist.tracks.toMutableList()
                                        val item = mutable.removeAt(index)
                                        mutable.add(index - 1, item)
                                        onReorderTracks(playlist.id, mutable)
                                    },
                                    modifier = Modifier.size(30.dp),
                                ) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(16.dp))
                                }
                            }
                            if (index < playlist.tracks.lastIndex) {
                                IconButton(
                                    onClick = {
                                        val mutable = playlist.tracks.toMutableList()
                                        val item = mutable.removeAt(index)
                                        mutable.add(index + 1, item)
                                        onReorderTracks(playlist.id, mutable)
                                    },
                                    modifier = Modifier.size(30.dp),
                                ) {
                                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                        IconButton(
                            onClick = { onRemoveTrack(playlist.id, track.id) },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Remove from playlist",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CollectionDetailScreen(
    detailState: DetailUiState,
    playbackState: PlaybackUiState,
    onBack: () -> Unit,
    onPlayAll: (List<Track>, Boolean) -> Unit,
    onDownloadAll: (List<Track>, String) -> Unit,
    onTrackClick: (Track, List<Track>) -> Unit,
    onTrackMore: (Track) -> Unit,
    onToggleLike: (Track) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        RevenTopBar(title = detailState.title, onBack = onBack)

        if (detailState.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
            return
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 160.dp),
        ) {
            item(key = "col_hero") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    TrackArtwork(detailState.artworkUrl, detailState.title, size = 164.dp, cornerRadius = 20.dp)
                    Spacer(Modifier.height(14.dp))
                    Text(detailState.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    if (detailState.subtitle.isNotBlank()) {
                        Text(
                            detailState.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = { onPlayAll(detailState.tracks, false) },
                            enabled = detailState.tracks.isNotEmpty(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Play All")
                        }
                        OutlinedButton(
                            onClick = { onPlayAll(detailState.tracks, true) },
                            enabled = detailState.tracks.isNotEmpty(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Shuffle")
                        }
                        IconButton(
                            onClick = { onDownloadAll(detailState.tracks, detailState.title) },
                            enabled = detailState.tracks.isNotEmpty(),
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = "Download all")
                        }
                    }
                }
            }

            if (detailState.errorMessage != null && detailState.tracks.isEmpty()) {
                item(key = "col_error") {
                    Text(
                        text = detailState.errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            } else {
                items(detailState.tracks, key = { "col_t_${it.id}" }) { track ->
                    TrackRowItem(
                        track = track,
                        isCurrent = playbackState.currentTrack?.id == track.id,
                        isPlaying = playbackState.isPlaying,
                        onClick = { onTrackClick(track, detailState.tracks) },
                        onMoreClick = { onTrackMore(track) },
                        onLikeClick = { onToggleLike(track) },
                    )
                }
            }
        }
    }
}

@Composable
fun DownloadsScreen(
    downloads: List<DownloadItem>,
    downloadedTracks: List<Track>,
    storageUsedBytes: Long,
    playbackState: PlaybackUiState,
    onBack: () -> Unit,
    onPlayOfflineTrack: (Track, List<Track>) -> Unit,
    onTrackMore: (Track) -> Unit,
    onPauseDownload: (String) -> Unit,
    onRetryDownload: (Track) -> Unit,
    onDeleteDownload: (String) -> Unit,
) {
    val trackLookup = downloadedTracks.associateBy { it.id }
    val sizeMb = String.format(Locale.US, "%.1f MB", storageUsedBytes / (1024f * 1024f))

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        RevenTopBar(title = "Downloads", onBack = onBack)

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Offline Storage Used", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${downloadedTracks.size} offline tracks ready",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = sizeMb,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 160.dp, top = 8.dp),
        ) {
            val activeOrFailed = downloads.filter { it.status != DownloadStatus.COMPLETED }
            if (activeOrFailed.isNotEmpty()) {
                item(key = "dl_queue_header") {
                    Text(
                        "Active & Queued",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                    )
                }
                items(activeOrFailed, key = { "dl_item_${it.trackId}" }) { item ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TrackArtwork(item.artworkUrl, item.title, size = 44.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        item.errorMessage ?: item.status.name.lowercase().replaceFirstChar { it.uppercase() },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (item.status == DownloadStatus.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (item.status == DownloadStatus.DOWNLOADING) {
                                    IconButton(onClick = { onPauseDownload(item.trackId) }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Pause download")
                                    }
                                } else {
                                    trackLookup[item.trackId]?.let { t ->
                                        IconButton(onClick = { onRetryDownload(t) }) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = "Retry download")
                                        }
                                    }
                                }
                                IconButton(onClick = { onDeleteDownload(item.trackId) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove download")
                                }
                            }
                            if (item.status == DownloadStatus.DOWNLOADING) {
                                Spacer(Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { item.progress },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }

            item(key = "dl_done_header") {
                Text(
                    "Offline Library",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                )
            }
            if (downloadedTracks.isEmpty()) {
                item(key = "dl_empty") {
                    Text(
                        "No offline tracks yet. Tap Download on any eligible song or playlist.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                    )
                }
            } else {
                items(downloadedTracks, key = { "offline_${it.id}" }) { track ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.weight(1f)) {
                            TrackRowItem(
                                track = track,
                                isCurrent = playbackState.currentTrack?.id == track.id,
                                isPlaying = playbackState.isPlaying,
                                onClick = { onPlayOfflineTrack(track, downloadedTracks) },
                                onMoreClick = { onTrackMore(track) },
                            )
                        }
                        IconButton(onClick = { onDeleteDownload(track.id) }) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete offline file",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ListeningHistoryScreen(
    events: List<ListeningEventEntity>,
    recentlyPlayed: List<Track>,
    playbackState: PlaybackUiState,
    onBack: () -> Unit,
    onClearHistory: () -> Unit,
    onTrackClick: (Track, List<Track>) -> Unit,
    onTrackMore: (Track) -> Unit,
) {
    val formatter = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        RevenTopBar(
            title = "Listening History",
            onBack = onBack,
            trailing = {
                if (events.isNotEmpty()) {
                    TextButton(onClick = onClearHistory) { Text("Clear") }
                }
            },
        )
        if (events.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "No meaningful listening history recorded yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            val trackMap = recentlyPlayed.associateBy { it.id }
            LazyColumn(contentPadding = PaddingValues(bottom = 160.dp)) {
                items(events, key = { it.id }) { ev ->
                    val track = trackMap[ev.trackId] ?: Track(
                        id = ev.trackId,
                        title = ev.title,
                        artist = ev.artist,
                        album = ev.album,
                        genre = ev.genre,
                        artworkUrl = ev.artworkUrl,
                    )
                    Column {
                        TrackRowItem(
                            track = track,
                            isCurrent = playbackState.currentTrack?.id == track.id,
                            isPlaying = playbackState.isPlaying,
                            onClick = { onTrackClick(track, recentlyPlayed) },
                            onMoreClick = { onTrackMore(track) },
                        )
                        Text(
                            text = "Played ${formatter.format(Date(ev.playedAtMs))}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 78.dp, bottom = 6.dp),
                        )
                    }
                }
            }
        }
    }
}
