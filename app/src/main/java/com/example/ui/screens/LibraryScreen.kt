package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.Album
import com.example.domain.model.Artist
import com.example.domain.model.ListeningStats
import com.example.domain.model.PlaybackUiState
import com.example.domain.model.Playlist
import com.example.domain.model.Track
import com.example.ui.ImportUiState
import com.example.ui.components.SectionHeader
import com.example.ui.components.TextInputDialog
import com.example.ui.components.TrackArtwork
import com.example.ui.components.TrackRowItem

private enum class LibraryFilter(val label: String) {
    ALL("All"),
    PLAYLISTS("Playlists"),
    IMPORTED("Imported"),
    ARTISTS("Artists"),
    ALBUMS("Albums"),
    MOST_PLAYED("Most Played"),
}

@Composable
fun LibraryScreen(
    playlists: List<Playlist>,
    likedTracks: List<Track>,
    downloadedTracks: List<Track>,
    recentlyPlayed: List<Track>,
    listeningStats: ListeningStats,
    playbackState: PlaybackUiState,
    importState: ImportUiState,
    onCreatePlaylist: (String) -> Unit,
    onImportLink: (String) -> Unit,
    onImportFile: (Uri) -> Unit,
    onClearImportState: () -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onPlaylistMore: (Playlist) -> Unit,
    onOpenLikedSongs: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenHistory: () -> Unit,
    onTrackClick: (Track, List<Track>) -> Unit,
    onTrackMore: (Track) -> Unit,
    onArtistClick: (Artist) -> Unit,
    onAlbumClick: (Album) -> Unit,
) {
    var selectedFilter by remember { mutableStateOf(LibraryFilter.ALL) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }

    val libraryArtists = remember(likedTracks, recentlyPlayed) {
        (likedTracks + recentlyPlayed)
            .distinctBy { it.artist }
            .map { Artist(id = it.artistId.ifBlank { it.artist }, name = it.artist, imageUrl = it.artworkUrl, sourceProvider = it.sourceProvider) }
    }
    val libraryAlbums = remember(likedTracks, recentlyPlayed) {
        (likedTracks + recentlyPlayed)
            .filter { it.album.isNotBlank() && !it.album.equals("Single", ignoreCase = true) }
            .distinctBy { it.album }
            .map { Album(id = it.albumId.ifBlank { it.album }, title = it.album, artist = it.artist, artworkUrl = it.artworkUrl, sourceProvider = it.sourceProvider) }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("library_list"),
        contentPadding = PaddingValues(bottom = 160.dp, top = 12.dp),
    ) {
        item(key = "lib_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Your Library", style = MaterialTheme.typography.headlineLarge)
                Row {
                    IconButton(
                        onClick = { showImportDialog = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("library_import_button"),
                    ) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = "Import playlist")
                    }
                    IconButton(
                        onClick = { showCreateDialog = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("library_create_playlist_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Create playlist")
                    }
                }
            }
        }

        item(key = "lib_filters") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(LibraryFilter.entries, key = { it.name }) { filter ->
                    val active = selectedFilter == filter
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { selectedFilter = filter }
                            .testTag("library_filter_${filter.name.lowercase()}"),
                    ) {
                        Text(
                            text = filter.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        )
                    }
                }
            }
        }

        // Quick smart collections
        if (selectedFilter == LibraryFilter.ALL) {
            item(key = "smart_collections") {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SmartCollectionTile(
                        icon = Icons.Rounded.Favorite,
                        title = "Liked Songs",
                        subtitle = "${likedTracks.size} tracks",
                        accent = true,
                        onClick = onOpenLikedSongs,
                        tag = "lib_liked_songs",
                    )
                    SmartCollectionTile(
                        icon = Icons.Rounded.DownloadDone,
                        title = "Downloaded Music",
                        subtitle = "${downloadedTracks.size} offline tracks",
                        onClick = onOpenDownloads,
                        tag = "lib_downloads",
                    )
                    SmartCollectionTile(
                        icon = Icons.Rounded.History,
                        title = "Listening History & Recently Played",
                        subtitle = "${recentlyPlayed.size} recent tracks",
                        onClick = onOpenHistory,
                        tag = "lib_history",
                    )
                }
            }
        }

        // Playlists / Imported Playlists
        if (selectedFilter == LibraryFilter.ALL || selectedFilter == LibraryFilter.PLAYLISTS || selectedFilter == LibraryFilter.IMPORTED) {
            val filteredPlaylists = if (selectedFilter == LibraryFilter.IMPORTED) {
                playlists.filter { it.isImported }
            } else {
                playlists
            }
            item(key = "playlists_title") {
                SectionHeader(
                    title = if (selectedFilter == LibraryFilter.IMPORTED) "Imported Playlists" else "Playlists",
                    actionLabel = "+ New",
                    onAction = { showCreateDialog = true },
                )
            }
            if (filteredPlaylists.isEmpty()) {
                item(key = "no_playlists") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp),
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = if (selectedFilter == LibraryFilter.IMPORTED) {
                                    "No imported playlists yet."
                                } else {
                                    "Create your first playlist or import a CSV/M3U."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(filteredPlaylists, key = { "lib_pl_${it.id}" }) { pl ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenPlaylist(pl) }
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .testTag("library_playlist_${pl.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TrackArtwork(pl.artworkUrl, pl.name, size = 56.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (pl.isPinned) {
                                    Icon(
                                        imageVector = Icons.Rounded.PushPin,
                                        contentDescription = "Pinned",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .size(14.dp)
                                            .padding(end = 4.dp),
                                    )
                                }
                                Text(
                                    text = pl.name,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = buildString {
                                    append("${pl.tracks.size} tracks")
                                    if (pl.isImported && !pl.importSource.isNullOrBlank()) {
                                        append(" · ${pl.importSource}")
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = { onPlaylistMore(pl) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("playlist_more_${pl.id}"),
                        ) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Playlist options")
                        }
                    }
                }
            }
        }

        // Most Played
        if (selectedFilter == LibraryFilter.ALL || selectedFilter == LibraryFilter.MOST_PLAYED) {
            if (listeningStats.topSongs.isNotEmpty()) {
                item(key = "most_played_header") {
                    SectionHeader(title = "Most Played")
                }
                val topTracks = listeningStats.topSongs.map { it.track }
                items(listeningStats.topSongs, key = { "most_${it.track.id}" }) { stat ->
                    TrackRowItem(
                        track = stat.track,
                        isCurrent = playbackState.currentTrack?.id == stat.track.id,
                        isPlaying = playbackState.isPlaying,
                        onClick = { onTrackClick(stat.track, topTracks) },
                        onMoreClick = { onTrackMore(stat.track) },
                    )
                }
            } else if (selectedFilter == LibraryFilter.MOST_PLAYED) {
                item(key = "most_played_empty") {
                    Row(
                        modifier = Modifier.padding(24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Repeat, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "Play tracks to see your Most Played rotation.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Library Artists
        if (selectedFilter == LibraryFilter.ARTISTS) {
            items(libraryArtists, key = { "lib_art_${it.id}" }) { artist ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onArtistClick(artist) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TrackArtwork(artist.imageUrl, artist.name, size = 50.dp, cornerRadius = 25.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(artist.name, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.Rounded.Person, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // Library Albums
        if (selectedFilter == LibraryFilter.ALBUMS) {
            items(libraryAlbums, key = { "lib_alb_${it.id}" }) { album ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onAlbumClick(album) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TrackArtwork(album.artworkUrl, album.title, size = 50.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(album.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(album.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Rounded.Album, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    if (showCreateDialog) {
        TextInputDialog(
            title = "Create Playlist",
            placeholder = "Playlist name",
            confirmLabel = "Create",
            onDismiss = { showCreateDialog = false },
            onConfirm = onCreatePlaylist,
        )
    }

    if (showImportDialog) {
        LibraryImportDialog(
            importState = importState,
            onDismiss = {
                onClearImportState()
                showImportDialog = false
            },
            onImportLink = onImportLink,
            onImportFile = onImportFile,
        )
    }
}

@Composable
private fun SmartCollectionTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Boolean = false,
    tag: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (accent) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                        else MaterialTheme.colorScheme.surfaceVariant
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun LibraryImportDialog(
    importState: ImportUiState,
    onDismiss: () -> Unit,
    onImportLink: (String) -> Unit,
    onImportFile: (Uri) -> Unit,
) {
    var link by remember { mutableStateOf("") }
    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri -> if (uri != null) onImportFile(uri) },
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import Playlist") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Paste a public Spotify or YouTube Music playlist link, or pick an exported CSV / M3U file.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = link,
                    onValueChange = { link = it },
                    placeholder = { Text("https://open.spotify.com/playlist/...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = { onImportLink(link) },
                    enabled = link.isNotBlank() && !importState.isImporting,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (importState.isImporting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Import From Link")
                }
                OutlinedButton(
                    onClick = { filePicker.launch(arrayOf("text/*", "audio/x-mpegurl", "*/*")) },
                    enabled = !importState.isImporting,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Choose CSV / M3U File")
                }
                if (importState.statusMessage != null) {
                    Text(
                        text = importState.statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (importState.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
    )
}
