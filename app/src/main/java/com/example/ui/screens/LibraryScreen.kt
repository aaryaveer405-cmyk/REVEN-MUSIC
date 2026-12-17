package com.example.ui.screens


import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.domain.model.Album
import com.example.domain.model.Artist
import com.example.domain.model.ListeningStats
import com.example.domain.model.PlaybackUiState
import com.example.domain.model.Playlist
import com.example.domain.model.Track
import com.example.ui.components.SectionHeader
import com.example.ui.components.SpotifyBrandIcon
import com.example.ui.components.TextInputDialog
import com.example.ui.components.TrackArtwork
import com.example.ui.components.TrackRowItem
import com.example.ui.components.pressScale
import com.example.ui.performance.LocalPerformanceConfig
import com.example.ui.theme.ObsidianHairline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated

private enum class LibraryFilter(val label: String) {
    ALL("All"),
    LOCAL_DOWNLOADED("Local & downloaded"),
    CACHED("Cached"),
    HISTORY("History"),
    IMPORTED("Imported"),
    SONGS("Songs"),
    PLAYLISTS("Playlists"),
    GENRES("Genres"),
}

private enum class LibrarySortOrder(val label: String) {
    RECENT("Recent"),
    TITLE_AZ("Title A-Z"),
    ARTIST("Artist"),
}

@Composable
fun LibraryScreen(
    playlists: List<Playlist>,
    likedTracks: List<Track>,
    downloadedTracks: List<Track>,
    cachedTracks: List<Track> = emptyList(),
    recentlyPlayed: List<Track>,
    listeningStats: ListeningStats,
    playbackState: PlaybackUiState,
    userAvatarUri: String? = null,
    spotifyConnected: Boolean = false,
    onOpenImport: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    onOpenLibraryCategory: (String) -> Unit = {},
    onCreatePlaylist: (String) -> Unit,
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
    val perfConfig = LocalPerformanceConfig.current
    var selectedFilterName by rememberSaveable { mutableStateOf(LibraryFilter.ALL.name) }
    val selectedFilter = remember(selectedFilterName) {
        LibraryFilter.entries.firstOrNull { it.name == selectedFilterName } ?: LibraryFilter.ALL
    }
    var sortOrderName by rememberSaveable { mutableStateOf(LibrarySortOrder.RECENT.name) }
    val sortOrder = remember(sortOrderName) {
        LibrarySortOrder.entries.firstOrNull { it.name == sortOrderName } ?: LibrarySortOrder.RECENT
    }
    var libraryQuery by rememberSaveable { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }

    val allLibrarySongs = remember(likedTracks, downloadedTracks, playlists) {
        (likedTracks + downloadedTracks + playlists.flatMap { it.tracks })
            .distinctBy { it.id }
    }
    val libraryArtists = remember(allLibrarySongs) {
        allLibrarySongs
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
    }
    val libraryAlbums = remember(allLibrarySongs) {
        allLibrarySongs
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
    }
    val libraryGenres = remember(allLibrarySongs) {
        allLibrarySongs
            .groupBy { it.genre.ifBlank { "Electronic" } }
            .mapValues { it.value.size }
            .entries
            .sortedByDescending { it.value }
    }

    val sortedLocalAndDownloaded = remember(downloadedTracks, allLibrarySongs, sortOrder) {
        val combined = (downloadedTracks + allLibrarySongs.filter {
            it.sourceProvider == "Local Device" || !it.localFilePath.isNullOrBlank()
        }).distinctBy { it.id }
        when (sortOrder) {
            LibrarySortOrder.RECENT -> combined
            LibrarySortOrder.TITLE_AZ -> combined.sortedBy { it.title.lowercase() }
            LibrarySortOrder.ARTIST -> combined.sortedBy { it.artist.lowercase() }
        }
    }
    val sortedSongs = remember(allLibrarySongs, sortOrder) {
        when (sortOrder) {
            LibrarySortOrder.RECENT -> allLibrarySongs
            LibrarySortOrder.TITLE_AZ -> allLibrarySongs.sortedBy { it.title.lowercase() }
            LibrarySortOrder.ARTIST -> allLibrarySongs.sortedBy { it.artist.lowercase() }
        }
    }
    val sortedPlaylists = remember(playlists, sortOrder) {
        if (sortOrder == LibrarySortOrder.TITLE_AZ) playlists.sortedBy { it.name.lowercase() } else playlists
    }
    val importedPlaylists = remember(playlists, sortOrder) {
        val base = playlists.filter { it.isImported }
        if (sortOrder == LibrarySortOrder.TITLE_AZ) base.sortedBy { it.name.lowercase() } else base
    }

    val normalizedQuery = libraryQuery.trim().lowercase()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("library_list"),
        contentPadding = PaddingValues(bottom = 164.dp, top = 10.dp),
    ) {
        // Header matching video 00:15
        item(key = "lib_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Library",
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    IconButton(
                        onClick = onOpenImport,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("library_import_icon"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudDownload,
                            contentDescription = "Import from Spotify",
                            tint = if (spotifyConnected) Color(0xFF1DB954) else MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    IconButton(
                        onClick = { showCreateDialog = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("library_create_playlist_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Create playlist",
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(0.8.dp, ObsidianHairline, CircleShape)
                            .clickable(onClick = onOpenProfile)
                            .testTag("library_profile_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!userAvatarUri.isNullOrBlank()) {
                            AsyncImage(
                                model = userAvatarUri,
                                contentDescription = "Open profile",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = "Open profile",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }
                }
            }
        }

        // Inline search bar matching "Search your library"
        item(key = "lib_search_bar") {
            Surface(
                shape = RoundedCornerShape(50),
                color = ObsidianSurfaceElevated,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .height(46.dp)
                    .border(0.5.dp, ObsidianHairline, RoundedCornerShape(50)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 14.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (libraryQuery.isEmpty()) {
                            Text(
                                text = "Search your library",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        BasicTextField(
                            value = libraryQuery,
                            onValueChange = { libraryQuery = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onBackground,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("library_search_input"),
                        )
                    }
                    if (libraryQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { libraryQuery = "" },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }

        // Filter Pills
        item(key = "lib_filters") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(LibraryFilter.entries, key = { it.name }) { filter ->
                    val active = selectedFilter == filter
                    val pillColor by animateColorAsState(
                        targetValue = if (active) Color.White else ObsidianSurfaceElevated,
                        animationSpec = tween(170),
                        label = "lib_filter_bg",
                    )
                    val labelColor by animateColorAsState(
                        targetValue = if (active) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = tween(170),
                        label = "lib_filter_fg",
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = pillColor,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .border(
                                width = 0.5.dp,
                                color = if (active) Color.Transparent else ObsidianHairline,
                                shape = RoundedCornerShape(50),
                            )
                            .clickable { selectedFilterName = filter.name }
                            .testTag("library_filter_${filter.name.lowercase()}"),
                    ) {
                        Text(
                            text = filter.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = labelColor,
                            modifier = Modifier.padding(horizontal = 15.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }

        // Live library search results when query is non-blank
        if (normalizedQuery.isNotBlank()) {
            val matchedPlaylists = playlists.filter { it.name.lowercase().contains(normalizedQuery) }
            val matchedSongs = allLibrarySongs.filter {
                it.title.lowercase().contains(normalizedQuery) ||
                    it.artist.lowercase().contains(normalizedQuery) ||
                    it.album.lowercase().contains(normalizedQuery)
            }
            if (matchedPlaylists.isNotEmpty()) {
                item(key = "search_pl_header") {
                    SectionHeader(title = "Playlists")
                }
                items(matchedPlaylists, key = { "lib_spl_${it.id}" }) { pl ->
                    LibraryPlaylistRow(
                        playlist = pl,
                        onOpen = { onOpenPlaylist(pl) },
                        onMore = { onPlaylistMore(pl) },
                    )
                }
            }
            if (matchedSongs.isNotEmpty()) {
                item(key = "search_song_header") {
                    SectionHeader(title = "Songs")
                }
                items(matchedSongs, key = { "lib_ss_${it.id}" }) { track ->
                    TrackRowItem(
                        track = track,
                        isCurrent = playbackState.currentTrack?.id == track.id,
                        isPlaying = playbackState.isPlaying,
                        onClick = { onTrackClick(track, matchedSongs) },
                        onMoreClick = { onTrackMore(track) },
                    )
                }
            }
            if (matchedPlaylists.isEmpty() && matchedSongs.isEmpty()) {
                item(key = "lib_search_empty") {
                    Text(
                        text = "No library matches for \"$libraryQuery\".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            }
        } else if (selectedFilter == LibraryFilter.ALL) {
            // 2x2 Bento Stat Grid: Songs, Playlists, Albums, Artists (matching video 00:15-00:17)
            item(key = "lib_bento_grid") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        LibraryBentoCard(
                            title = "Songs",
                            count = allLibrarySongs.size,
                            artworkUrls = allLibrarySongs.mapNotNull { it.artworkUrl.takeIf(String::isNotBlank) }.take(2),
                            fallbackIcon = Icons.Rounded.MusicNote,
                            onClick = { onOpenLibraryCategory("songs") },
                            tag = "bento_songs",
                            modifier = Modifier.weight(1f),
                        )
                        LibraryBentoCard(
                            title = "Playlists",
                            count = playlists.size,
                            artworkUrls = playlists.mapNotNull { it.artworkUrl.takeIf(String::isNotBlank) }.take(2),
                            fallbackIcon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                            onClick = { onOpenLibraryCategory("playlists") },
                            tag = "bento_playlists",
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        LibraryBentoCard(
                            title = "Albums",
                            count = libraryAlbums.size,
                            artworkUrls = libraryAlbums.mapNotNull { it.artworkUrl.takeIf(String::isNotBlank) }.take(2),
                            fallbackIcon = Icons.Rounded.Album,
                            onClick = { onOpenLibraryCategory("albums") },
                            tag = "bento_albums",
                            modifier = Modifier.weight(1f),
                        )
                        LibraryBentoCard(
                            title = "Artists",
                            count = libraryArtists.size,
                            artworkUrls = libraryArtists.mapNotNull { it.imageUrl.takeIf(String::isNotBlank) }.take(2),
                            fallbackIcon = Icons.Rounded.Person,
                            onClick = { onOpenLibraryCategory("artists") },
                            tag = "bento_artists",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Wide Bento Summary Cards matching 00:16-00:17
            item(key = "lib_wide_cards") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    WideLibraryBentoCard(
                        title = "Liked",
                        countText = "${likedTracks.size}",
                        subtitle = if (likedTracks.isEmpty()) "Save songs you love" else "${likedTracks.size} favourite tracks",
                        badgeIcon = Icons.Rounded.Favorite,
                        badgeAccent = Color.White,
                        tag = "lib_liked_songs",
                        onClick = onOpenLikedSongs,
                    )
                    WideLibraryBentoCard(
                        title = "Downloads & Offline",
                        countText = "${downloadedTracks.size}",
                        subtitle = "${downloadedTracks.size} offline tracks ready",
                        badgeIcon = Icons.Rounded.DownloadDone,
                        badgeAccent = Color(0xFFD1D1D6),
                        tag = "lib_downloads",
                        onClick = onOpenDownloads,
                    )
                    WideLibraryBentoCard(
                        title = "Recently Played",
                        countText = "${recentlyPlayed.size}",
                        subtitle = "Listening history & rotation",
                        badgeIcon = Icons.Rounded.History,
                        badgeAccent = Color(0xFFA1A1AA),
                        tag = "lib_history",
                        onClick = onOpenHistory,
                    )
                    WideLibraryBentoCard(
                        title = "Local & Device Audio",
                        countText = "${downloadedTracks.size}",
                        subtitle = "Downloaded audio files",
                        badgeIcon = Icons.Rounded.AudioFile,
                        badgeAccent = MaterialTheme.colorScheme.primary,
                        tag = "lib_local_audio",
                        onClick = onOpenDownloads,
                    )
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFF141418),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                0.8.dp,
                                if (spotifyConnected) Color(0xFF1DB954).copy(alpha = 0.45f) else Color.White.copy(alpha = 0.08f),
                                RoundedCornerShape(18.dp),
                            )
                            .clip(RoundedCornerShape(18.dp))
                            .clickable(onClick = onOpenImport)
                            .testTag("library_import_spotify_button"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF1DB954)),
                                contentAlignment = Alignment.Center,
                            ) {
                                SpotifyBrandIcon(modifier = Modifier.size(22.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Import from Spotify",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White,
                                )
                                Text(
                                    text = if (spotifyConnected) {
                                        "Connected · Choose playlists & Liked Songs"
                                    } else {
                                        "Sign in to bring your playlists or paste a link"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (spotifyConnected) Color(0xFF1DB954) else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // Pinned & Custom Playlists preview
            item(key = "playlists_title") {
                Spacer(Modifier.height(6.dp))
                SectionHeader(
                    title = "Your Playlists",
                    actionLabel = "+ New",
                    onAction = { showCreateDialog = true },
                )
            }
            if (playlists.isEmpty()) {
                item(key = "no_playlists") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF141418),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .border(0.7.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp)),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(30.dp),
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Create your first playlist by tapping + New above.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(playlists, key = { "lib_pl_${it.id}" }) { pl ->
                    LibraryPlaylistRow(
                        playlist = pl,
                        onOpen = { onOpenPlaylist(pl) },
                        onMore = { onPlaylistMore(pl) },
                    )
                }
            }
        } else {
            // Filtered views matching top pill bar
            when (selectedFilter) {
                LibraryFilter.LOCAL_DOWNLOADED -> {
                    item(key = "f_dl_head") {
                        SectionHeader(
                            title = "Local & Downloaded (${sortedLocalAndDownloaded.size})",
                        )
                    }
                    item(key = "f_dl_sort") {
                        LibrarySortChipsRow(
                            selected = sortOrder,
                            options = LibrarySortOrder.entries,
                            onSelect = { sortOrderName = it.name },
                        )
                    }
                    if (sortedLocalAndDownloaded.isEmpty()) {
                        item(key = "f_dl_empty") {
                            EmptyFilterMessage("No downloaded or local tracks yet.")
                        }
                    } else {
                        items(sortedLocalAndDownloaded, key = { "f_dl_${it.id}" }) { track ->
                            TrackRowItem(
                                track = track,
                                isCurrent = playbackState.currentTrack?.id == track.id,
                                isPlaying = playbackState.isPlaying,
                                onClick = { onTrackClick(track, sortedLocalAndDownloaded) },
                                onMoreClick = { onTrackMore(track) },
                            )
                        }
                    }
                }

                LibraryFilter.CACHED -> {
                    item(key = "f_cache_head") {
                        SectionHeader(title = "Cached Songs (${cachedTracks.size})")
                    }
                    if (cachedTracks.isEmpty()) {
                        item(key = "f_cache_empty") {
                            EmptyFilterMessage("Songs you play or save appear here.")
                        }
                    } else {
                        items(cachedTracks, key = { "f_cache_${it.id}" }) { track ->
                            TrackRowItem(
                                track = track,
                                isCurrent = playbackState.currentTrack?.id == track.id,
                                isPlaying = playbackState.isPlaying,
                                onClick = { onTrackClick(track, cachedTracks) },
                                onMoreClick = { onTrackMore(track) },
                            )
                        }
                    }
                }

                LibraryFilter.HISTORY -> {
                    item(key = "f_hist_head") {
                        SectionHeader(title = "Listening History", showChevron = true, onAction = onOpenHistory)
                    }
                    if (recentlyPlayed.isEmpty()) {
                        item(key = "f_hist_empty") {
                            EmptyFilterMessage("Start playing music to build your history.")
                        }
                    } else {
                        items(recentlyPlayed, key = { "f_hist_${it.id}" }) { track ->
                            TrackRowItem(
                                track = track,
                                isCurrent = playbackState.currentTrack?.id == track.id,
                                isPlaying = playbackState.isPlaying,
                                onClick = { onTrackClick(track, recentlyPlayed) },
                                onMoreClick = { onTrackMore(track) },
                            )
                        }
                    }
                }

                LibraryFilter.SONGS -> {
                    item(key = "f_songs_head") {
                        SectionHeader(
                            title = "All Songs (${sortedSongs.size})",
                        )
                    }
                    item(key = "f_songs_sort") {
                        LibrarySortChipsRow(
                            selected = sortOrder,
                            options = LibrarySortOrder.entries,
                            onSelect = { sortOrderName = it.name },
                        )
                    }
                    if (sortedSongs.isEmpty()) {
                        item(key = "f_songs_empty") {
                            EmptyFilterMessage("Your library songs will appear here as you like and save music.")
                        }
                    } else {
                        items(sortedSongs, key = { "f_song_${it.id}" }) { track ->
                            TrackRowItem(
                                track = track,
                                isCurrent = playbackState.currentTrack?.id == track.id,
                                isPlaying = playbackState.isPlaying,
                                onClick = { onTrackClick(track, sortedSongs) },
                                onMoreClick = { onTrackMore(track) },
                            )
                        }
                    }
                }

                LibraryFilter.PLAYLISTS -> {
                    item(key = "f_pl_head") {
                        SectionHeader(
                            title = "All Playlists (${sortedPlaylists.size})",
                            actionLabel = "+ New",
                            onAction = { showCreateDialog = true },
                        )
                    }
                    item(key = "f_pl_sort") {
                        LibrarySortChipsRow(
                            selected = if (sortOrder == LibrarySortOrder.ARTIST) LibrarySortOrder.RECENT else sortOrder,
                            options = listOf(LibrarySortOrder.RECENT, LibrarySortOrder.TITLE_AZ),
                            onSelect = { sortOrderName = it.name },
                        )
                    }
                    if (sortedPlaylists.isEmpty()) {
                        item(key = "f_pl_empty") {
                            EmptyFilterMessage("No playlists yet. Tap + New to create one.")
                        }
                    } else {
                        items(sortedPlaylists, key = { "f_pl_${it.id}" }) { pl ->
                            LibraryPlaylistRow(
                                playlist = pl,
                                onOpen = { onOpenPlaylist(pl) },
                                onMore = { onPlaylistMore(pl) },
                            )
                        }
                    }
                }

                LibraryFilter.IMPORTED -> {
                    item(key = "f_imp_head") {
                        SectionHeader(
                            title = "Imported Playlists (${importedPlaylists.size})",
                            actionLabel = "Import",
                            onAction = onOpenImport,
                        )
                    }
                    if (importedPlaylists.isEmpty()) {
                        item(key = "f_imp_empty") {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = ObsidianSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                                    .border(0.5.dp, ObsidianHairline, RoundedCornerShape(18.dp)),
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = "No imported playlists yet.",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onBackground,
                                    )
                                    Text(
                                        text = "Bring your Spotify playlists, public playlist links, or CSV/M3U files directly into REVEN.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    OutlinedButton(onClick = onOpenImport) {
                                        Text("Open Playlist Importer")
                                    }
                                }
                            }
                        }
                    } else {
                        items(importedPlaylists, key = { "f_imp_pl_${it.id}" }) { pl ->
                            LibraryPlaylistRow(
                                playlist = pl,
                                onOpen = { onOpenPlaylist(pl) },
                                onMore = { onPlaylistMore(pl) },
                            )
                        }
                    }
                }

                LibraryFilter.GENRES -> {
                    item(key = "f_genre_head") {
                        SectionHeader(title = "Your Library Genres")
                    }
                    if (libraryGenres.isEmpty()) {
                        item(key = "f_genre_empty") {
                            EmptyFilterMessage("Genres will appear as you save and listen to tracks.")
                        }
                    } else {
                        items(libraryGenres, key = { "f_gen_${it.key}" }) { (genre, count) ->
                            val matching = remember(allLibrarySongs, genre) {
                                allLibrarySongs.filter { it.genre.equals(genre, ignoreCase = true) }
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = ObsidianSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp)
                                    .border(0.5.dp, ObsidianHairline, RoundedCornerShape(16.dp))
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        matching.firstOrNull()?.let { first -> onTrackClick(first, matching) }
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = genre,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    )
                                    Text(
                                        text = "$count track${if (count == 1) "" else "s"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                LibraryFilter.ALL -> Unit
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
}

@Composable
private fun LibrarySortChipsRow(
    selected: LibrarySortOrder,
    options: List<LibrarySortOrder>,
    onSelect: (LibrarySortOrder) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(options, key = { it.name }) { option ->
            val active = option == selected
            Surface(
                shape = RoundedCornerShape(50),
                color = if (active) Color(0xFF282832) else Color(0xFF141418),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .border(
                        width = 0.6.dp,
                        color = if (active) Color.White.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(50),
                    )
                    .clickable { onSelect(option) }
                    .testTag("library_sort_${option.name.lowercase()}"),
            ) {
                Text(
                    text = option.label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                    color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun LibraryBentoCard(
    title: String,
    count: Int,
    artworkUrls: List<String>,
    fallbackIcon: ImageVector,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val perfConfig = LocalPerformanceConfig.current
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ObsidianSurface,
        modifier = modifier
            .height(106.dp)
            .pressScale(interactionSource, pressedScale = 0.965f, reducedMotion = perfConfig.reducedTransitions)
            .border(0.5.dp, ObsidianHairline, RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick,
            )
            .testTag(tag),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
        ) {
            Column(modifier = Modifier.align(Alignment.TopStart)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.displayMedium.copy(
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.align(Alignment.BottomStart),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(46.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (artworkUrls.isNotEmpty()) {
                    if (artworkUrls.size > 1) {
                        TrackArtwork(
                            artworkUrl = artworkUrls[1],
                            contentDescription = title,
                            size = 34.dp,
                            cornerRadius = 8.dp,
                            modifier = Modifier
                                .offset(x = (-8).dp, y = (-4).dp)
                                .rotate(-8f),
                        )
                    }
                    TrackArtwork(
                        artworkUrl = artworkUrls[0],
                        contentDescription = title,
                        size = 36.dp,
                        cornerRadius = 8.dp,
                        modifier = Modifier
                            .offset(x = 6.dp, y = 4.dp)
                            .rotate(6f)
                            .border(1.dp, ObsidianSurface, RoundedCornerShape(8.dp)),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.06f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = fallbackIcon,
                            contentDescription = title,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WideLibraryBentoCard(
    title: String,
    countText: String,
    subtitle: String,
    badgeIcon: ImageVector,
    badgeAccent: Color,
    tag: String,
    onClick: () -> Unit,
) {
    val perfConfig = LocalPerformanceConfig.current
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ObsidianSurface,
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interactionSource, pressedScale = 0.98f, reducedMotion = perfConfig.reducedTransitions)
            .border(0.5.dp, ObsidianHairline, RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick,
            )
            .testTag(tag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    text = countText,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(badgeAccent.copy(alpha = 0.14f))
                        .border(0.6.dp, badgeAccent.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = badgeIcon,
                        contentDescription = title,
                        tint = badgeAccent,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ImportMarqueeTile(
    bg: Color,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bg,
        modifier = Modifier
            .size(62.dp)
            .border(0.7.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp)),
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}


@Composable
private fun LibraryPlaylistRow(
    playlist: Playlist,
    onOpen: () -> Unit,
    onMore: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("library_playlist_${playlist.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TrackArtwork(playlist.artworkUrl, playlist.name, size = 54.dp, cornerRadius = 10.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (playlist.isPinned) {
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
                    text = playlist.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = buildString {
                    append("${playlist.tracks.size} track${if (playlist.tracks.size == 1) "" else "s"}")
                    if (playlist.isImported && !playlist.importSource.isNullOrBlank()) {
                        append(" · ${playlist.importSource}")
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(
            onClick = onMore,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("playlist_more_${playlist.id}"),
        ) {
            Icon(Icons.Rounded.MoreVert, contentDescription = "Playlist options")
        }
    }
}

@Composable
private fun EmptyFilterMessage(message: String) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
    )
}


