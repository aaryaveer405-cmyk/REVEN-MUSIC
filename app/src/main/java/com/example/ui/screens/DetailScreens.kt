package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.ListeningEventEntity
import com.example.domain.model.Album
import com.example.domain.model.Artist
import com.example.domain.model.DownloadItem
import com.example.domain.model.DownloadStatus
import com.example.domain.model.PlaybackUiState
import com.example.domain.model.Playlist
import com.example.domain.model.Track
import com.example.ui.DetailUiState
import com.example.ui.components.RevenTopBar
import com.example.ui.components.TextInputDialog
import com.example.ui.components.TrackArtwork
import com.example.ui.components.TrackRowItem
import com.example.ui.theme.ObsidianHairline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import kotlinx.coroutines.launch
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
                                    modifier = Modifier.minimumInteractiveComponentSize().size(30.dp),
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
                                    modifier = Modifier.minimumInteractiveComponentSize().size(30.dp),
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
            color = ObsidianSurface,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .border(0.7.dp, ObsidianHairline, RoundedCornerShape(16.dp)),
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

@Composable
fun LibraryCategoryScreen(
    category: String,
    allTracks: List<Track>,
    playlists: List<Playlist>,
    playbackState: PlaybackUiState,
    onBack: () -> Unit,
    onPlayAll: (List<Track>, Boolean) -> Unit,
    onTrackClick: (Track, List<Track>) -> Unit,
    onTrackMore: (Track) -> Unit,
    onToggleLike: (Track) -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onPlaylistMore: (Playlist) -> Unit,
    onArtistClick: (Artist) -> Unit,
    onAlbumClick: (Album) -> Unit,
    onCreatePlaylist: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var filterQuery by remember { mutableStateOf("") }
    var isGridView by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    val normalized = filterQuery.trim().lowercase()

    val songs = remember(allTracks, normalized) {
        allTracks
            .filter {
                normalized.isBlank() ||
                    it.title.lowercase().contains(normalized) ||
                    it.artist.lowercase().contains(normalized)
            }
            .sortedBy { it.title.lowercase() }
    }
    val filteredPlaylists = remember(playlists, normalized) {
        playlists
            .filter { normalized.isBlank() || it.name.lowercase().contains(normalized) }
            .sortedBy { it.name.lowercase() }
    }
    val albums = remember(allTracks, normalized) {
        allTracks
            .filter { it.album.isNotBlank() && !it.album.equals("Single", ignoreCase = true) }
            .distinctBy { it.album.lowercase() }
            .map {
                Album(
                    id = it.albumId.ifBlank { it.album },
                    title = it.album,
                    artist = it.artist,
                    artworkUrl = it.artworkUrl,
                    sourceProvider = it.sourceProvider,
                )
            }
            .filter {
                normalized.isBlank() ||
                    it.title.lowercase().contains(normalized) ||
                    it.artist.lowercase().contains(normalized)
            }
            .sortedBy { it.title.lowercase() }
    }
    val artists = remember(allTracks, normalized) {
        allTracks
            .filter { it.artist.isNotBlank() }
            .distinctBy { it.artist.lowercase() }
            .map {
                Artist(
                    id = it.artistId.ifBlank { it.artist },
                    name = it.artist,
                    imageUrl = it.artworkUrl,
                    sourceProvider = it.sourceProvider,
                )
            }
            .filter { normalized.isBlank() || it.name.lowercase().contains(normalized) }
            .sortedBy { it.name.lowercase() }
    }

    val title = when (category) {
        "songs" -> "Songs"
        "playlists" -> "Playlists"
        "albums" -> "Albums"
        "artists" -> "Artists"
        else -> "Library"
    }
    val subtitle = when (category) {
        "songs" -> {
            val totalMin = (songs.sumOf { it.durationMs } / 60_000L).coerceAtLeast(0L)
            "${songs.size} song${if (songs.size == 1) "" else "s"} · ${totalMin}m"
        }
        "playlists" -> "${filteredPlaylists.size} playlist${if (filteredPlaylists.size == 1) "" else "s"}"
        "albums" -> "${albums.size} album${if (albums.size == 1) "" else "s"}"
        "artists" -> "${artists.size} artist${if (artists.size == 1) "" else "s"}"
        else -> ""
    }
    val backdropArt = when (category) {
        "songs" -> songs.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl
        "playlists" -> filteredPlaylists.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl
        "albums" -> albums.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl
        "artists" -> artists.firstOrNull { it.imageUrl.isNotBlank() }?.imageUrl
        else -> null
    }

    // Build alphabetical index map for quick jump scrubber
    fun firstLetter(text: String): Char {
        val ch = text.trim().firstOrNull()?.uppercaseChar() ?: '#'
        return if (ch in 'A'..'Z') ch else '#'
    }

    val letterToListIndex = remember(category, songs, filteredPlaylists, albums, artists, isGridView) {
        val map = linkedMapOf<Char, Int>()
        var idx = 1 // header is index 0
        when (category) {
            "songs" -> {
                songs.groupBy { firstLetter(it.title) }.toSortedMap().forEach { (letter, group) ->
                    map[letter] = idx
                    idx += 1 + group.size
                }
            }
            "playlists" -> {
                filteredPlaylists.groupBy { firstLetter(it.name) }.toSortedMap().forEach { (letter, group) ->
                    map[letter] = idx
                    idx += 1 + if (isGridView) group.chunked(2).size else group.size
                }
            }
            "albums" -> {
                albums.groupBy { firstLetter(it.title) }.toSortedMap().forEach { (letter, group) ->
                    map[letter] = idx
                    idx += 1 + if (isGridView) group.chunked(2).size else group.size
                }
            }
            "artists" -> {
                artists.groupBy { firstLetter(it.name) }.toSortedMap().forEach { (letter, group) ->
                    map[letter] = idx
                    idx += 1 + group.size
                }
            }
        }
        map
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        if (!backdropArt.isNullOrBlank()) {
            AsyncImage(
                model = backdropArt,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .alpha(0.22f),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(230.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                MaterialTheme.colorScheme.background.copy(alpha = 0.85f),
                                MaterialTheme.colorScheme.background,
                            ),
                        ),
                    ),
            )
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("library_category_list"),
            contentPadding = PaddingValues(bottom = 164.dp, end = 24.dp),
        ) {
            item(key = "cat_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = ObsidianSurfaceElevated,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(40.dp)
                                .clip(CircleShape)
                                .border(0.6.dp, ObsidianHairline, CircleShape)
                                .clickable(onClick = onBack)
                                .testTag("top_bar_back"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        if (category == "playlists") {
                            Surface(
                                shape = CircleShape,
                                color = ObsidianSurfaceElevated,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .border(0.6.dp, ObsidianHairline, CircleShape)
                                    .clickable { showCreatePlaylistDialog = true },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "New playlist",
                                        tint = MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.displayMedium.copy(
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    if (subtitle.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val playablePool = when (category) {
                            "songs" -> songs
                            "playlists" -> filteredPlaylists.flatMap { it.tracks }
                            "albums" -> allTracks.filter { it.album.isNotBlank() }
                            "artists" -> allTracks
                            else -> allTracks
                        }
                        Button(
                            onClick = { if (playablePool.isNotEmpty()) onPlayAll(playablePool, false) },
                            enabled = playablePool.isNotEmpty(),
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color.Black,
                            ),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Play", fontWeight = FontWeight.SemiBold)
                        }
                        Surface(
                            shape = CircleShape,
                            color = ObsidianSurfaceElevated,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(42.dp)
                                .clip(CircleShape)
                                .border(0.6.dp, ObsidianHairline, CircleShape)
                                .clickable(enabled = playablePool.isNotEmpty()) {
                                    onPlayAll(playablePool, true)
                                },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Shuffle,
                                    contentDescription = "Shuffle",
                                    tint = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        if (category == "playlists" || category == "albums") {
                            Surface(
                                shape = CircleShape,
                                color = ObsidianSurfaceElevated,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .border(0.6.dp, ObsidianHairline, CircleShape)
                                    .clickable { isGridView = !isGridView },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (isGridView) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                                        contentDescription = "Toggle grid or list view",
                                        tint = MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    // Inline filter pill matching Mochy 00:18-00:26
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = ObsidianSurfaceElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .border(0.6.dp, ObsidianHairline, RoundedCornerShape(50)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (filterQuery.isEmpty()) {
                                    Text(
                                        text = when (category) {
                                            "songs" -> "Find a song by its title or artist"
                                            "playlists" -> "Find a playlist by name"
                                            "albums" -> "Find an album by title or artist"
                                            else -> "Find an artist by name"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                BasicTextField(
                                    value = filterQuery,
                                    onValueChange = { filterQuery = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onBackground,
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            if (filterQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { filterQuery = "" },
                                    modifier = Modifier.minimumInteractiveComponentSize().size(26.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear filter",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            when (category) {
                "songs" -> {
                    val grouped = songs.groupBy { firstLetter(it.title) }.toSortedMap()
                    if (grouped.isEmpty()) {
                        item(key = "cat_empty") { CategoryEmptyState("No songs in your library yet.") }
                    } else {
                        grouped.forEach { (letter, group) ->
                            item(key = "hdr_$letter") { AlphabetSectionLabel(letter.toString()) }
                            items(group, key = { "cat_s_${it.id}" }) { track ->
                                TrackRowItem(
                                    track = track,
                                    isCurrent = playbackState.currentTrack?.id == track.id,
                                    isPlaying = playbackState.isPlaying,
                                    onClick = { onTrackClick(track, songs) },
                                    onMoreClick = { onTrackMore(track) },
                                    onLikeClick = { onToggleLike(track) },
                                )
                            }
                        }
                    }
                }

                "playlists" -> {
                    val grouped = filteredPlaylists.groupBy { firstLetter(it.name) }.toSortedMap()
                    if (grouped.isEmpty()) {
                        item(key = "cat_empty") { CategoryEmptyState("No playlists yet.") }
                    } else {
                        grouped.forEach { (letter, group) ->
                            item(key = "hdr_$letter") { AlphabetSectionLabel(letter.toString()) }
                            if (isGridView) {
                                val rows = group.chunked(2)
                                items(rows.size, key = { "pl_grid_${letter}_$it" }) { idx ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        rows[idx].forEach { pl ->
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable { onOpenPlaylist(pl) },
                                            ) {
                                                TrackArtwork(pl.artworkUrl, pl.name, size = 154.dp, cornerRadius = 14.dp)
                                                Spacer(Modifier.height(6.dp))
                                                Text(pl.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("${pl.tracks.size} tracks", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        if (rows[idx].size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            } else {
                                items(group, key = { "cat_pl_${it.id}" }) { pl ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onOpenPlaylist(pl) }
                                            .padding(horizontal = 16.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        TrackArtwork(pl.artworkUrl, pl.name, size = 54.dp, cornerRadius = 10.dp)
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(pl.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${pl.tracks.size} tracks", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        IconButton(onClick = { onPlaylistMore(pl) }) {
                                            Icon(Icons.Rounded.MoreVert, contentDescription = "Playlist options")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                "albums" -> {
                    val grouped = albums.groupBy { firstLetter(it.title) }.toSortedMap()
                    if (grouped.isEmpty()) {
                        item(key = "cat_empty") { CategoryEmptyState("No albums saved in your library yet.") }
                    } else {
                        grouped.forEach { (letter, group) ->
                            item(key = "hdr_$letter") { AlphabetSectionLabel(letter.toString()) }
                            if (isGridView) {
                                val rows = group.chunked(2)
                                items(rows.size, key = { "alb_grid_${letter}_$it" }) { idx ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        rows[idx].forEach { alb ->
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable { onAlbumClick(alb) },
                                            ) {
                                                TrackArtwork(alb.artworkUrl, alb.title, size = 154.dp, cornerRadius = 14.dp)
                                                Spacer(Modifier.height(6.dp))
                                                Text(alb.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(alb.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                            }
                                        }
                                        if (rows[idx].size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            } else {
                                items(group, key = { "cat_alb_${it.id}_${it.title}" }) { alb ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onAlbumClick(alb) }
                                            .padding(horizontal = 16.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        TrackArtwork(alb.artworkUrl, alb.title, size = 54.dp, cornerRadius = 10.dp)
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(alb.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(alb.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                "artists" -> {
                    val grouped = artists.groupBy { firstLetter(it.name) }.toSortedMap()
                    if (grouped.isEmpty()) {
                        item(key = "cat_empty") { CategoryEmptyState("No artists in your library yet.") }
                    } else {
                        grouped.forEach { (letter, group) ->
                            item(key = "hdr_$letter") { AlphabetSectionLabel(letter.toString()) }
                            items(group, key = { "cat_art_${it.id}_${it.name}" }) { art ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onArtistClick(art) }
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    TrackArtwork(art.imageUrl, art.name, size = 50.dp, cornerRadius = 25.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Text(art.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Right-edge A-Z quick jump index scrubber matching 00:18-00:26
        if (letterToListIndex.size >= 2) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 6.dp, top = 120.dp, bottom = 140.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                letterToListIndex.forEach { (letter, targetIdx) ->
                    Text(
                        text = letter.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                scope.launch { listState.animateScrollToItem(targetIdx) }
                            }
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }
            }
        }
    }

    if (showCreatePlaylistDialog) {
        TextInputDialog(
            title = "Create Playlist",
            placeholder = "Playlist name",
            confirmLabel = "Create",
            onDismiss = { showCreatePlaylistDialog = false },
            onConfirm = onCreatePlaylist,
        )
    }
}

@Composable
private fun AlphabetSectionLabel(letter: String) {
    Text(
        text = letter,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
    )
}

@Composable
private fun CategoryEmptyState(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(24.dp),
    )
}

