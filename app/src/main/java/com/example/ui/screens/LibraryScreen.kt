package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlin.math.roundToInt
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
    LOCAL_DOWNLOADED("Local & downloaded"),
    CACHED("Cached"),
    HISTORY("History"),
    GENRES("Genres"),
    IMPORTED("Imported"),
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
    importState: ImportUiState,
    userAvatarUri: String? = null,
    onOpenProfile: () -> Unit = {},
    onOpenLibraryCategory: (String) -> Unit = {},
    onCreatePlaylist: (String) -> Unit,
    onImportLink: (String) -> Unit,
    onImportFile: (Uri) -> Unit,
    onImportLocalAudio: (List<Uri>) -> Unit,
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
    val localAudioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
        onResult = { uris -> if (uris.isNotEmpty()) onImportLocalAudio(uris) },
    )
    var selectedFilter by remember { mutableStateOf(LibraryFilter.ALL) }
    var libraryQuery by remember { mutableStateOf("") }
    var showImportCard by remember { mutableStateOf(true) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }

    var isSimulatingImport by remember { mutableStateOf(false) }
    var importCurrentTracks by remember { mutableIntStateOf(0) }
    var importTotalTracks by remember { mutableIntStateOf(8) }
    var importProviderName by remember { mutableStateOf("Spotify") }
    val scope = rememberCoroutineScope()
    val startImportAnimation: (String, String, Int) -> Unit = { name, provider, count ->
        isSimulatingImport = true
        importCurrentTracks = 0
        importTotalTracks = if (count > 0) count else 8
        importProviderName = provider
        scope.launch {
            val total = importTotalTracks
            for (i in 1..total) {
                delay(220L)
                importCurrentTracks = i
            }
            delay(250L)
            onCreatePlaylist(name)
            isSimulatingImport = false
        }
    }

    val allLibrarySongs = remember(likedTracks, downloadedTracks, recentlyPlayed, cachedTracks, playlists) {
        (likedTracks + downloadedTracks + recentlyPlayed + cachedTracks + playlists.flatMap { it.tracks })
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
                        onClick = { showImportDialog = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("library_import_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FileUpload,
                            contentDescription = "Import playlist",
                            tint = MaterialTheme.colorScheme.onBackground,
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
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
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
                color = Color(0xFF17171A),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .height(46.dp)
                    .border(0.6.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(50)),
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
                            modifier = Modifier.size(28.dp),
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
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (active) Color.White else Color(0xFF17171A),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .border(
                                width = 0.6.dp,
                                color = if (active) Color.Transparent else Color.White.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(50),
                            )
                            .clickable { selectedFilter = filter }
                            .testTag("library_filter_${filter.name.lowercase()}"),
                    ) {
                        Text(
                            text = filter.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = if (active) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant,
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
            // Mochy-style animated import progress bar matching video 2 (00:23 - 00:26)
            if (isSimulatingImport) {
                item(key = "import_progress_banner") {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = Color(0xFF141418),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .border(0.7.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(22.dp)),
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            LinearProgressIndicator(
                                progress = { if (importTotalTracks > 0) importCurrentTracks.toFloat() / importTotalTracks else 0f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = Color.White,
                                trackColor = Color(0xFF2C2C34),
                            )
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = "Adding $importCurrentTracks of $importTotalTracks tracks from $importProviderName",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                            )
                        }
                    }
                }
            }

            // Dismissible "Import your music here!" card with smooth platform icon marquee matching screenshot 1
            if (showImportCard) {
                item(key = "import_banner_card") {
                    val marqueeTransition = rememberInfiniteTransition(label = "lib_import_marquee")
                    val shiftFrac by marqueeTransition.animateFloat(
                        initialValue = 0f,
                        targetValue = 1f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 14000, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart,
                        ),
                        label = "lib_marquee_shift",
                    )
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = Color(0xFF141418),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .border(0.7.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(22.dp))
                            .clip(RoundedCornerShape(22.dp))
                            .clickable { showImportDialog = true },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                val shiftPx = -(shiftFrac * 240f).roundToInt()
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(66.dp)
                                        .clip(RoundedCornerShape(14.dp)),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .offset { IntOffset(shiftPx, 0) }
                                            .padding(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        repeat(2) {
                                            ImportMarqueeTile(Color(0xFF0A0A0D)) { LibTidalDiamondsIcon(Modifier.size(30.dp)) }
                                            ImportMarqueeTile(Color(0xFF26262E)) { LibYouTubePlayIcon(Modifier.size(30.dp)) }
                                            ImportMarqueeTile(Color(0xFF1DB954)) { LibSpotifyWavesIcon(Modifier.size(30.dp)) }
                                            ImportMarqueeTile(Color(0xFF23232A)) {
                                                Icon(
                                                    imageVector = Icons.Rounded.MusicNote,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(28.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                                Spacer(Modifier.height(14.dp))
                                Text(
                                    text = "Import your music here!",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(horizontal = 18.dp),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(end = 14.dp)
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.55f))
                                    .clickable { showImportCard = false },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss import banner",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }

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
                        title = "Add Local Audio",
                        countText = "+",
                        subtitle = "Import MP3, FLAC, or WAV from device",
                        badgeIcon = Icons.Rounded.AudioFile,
                        badgeAccent = MaterialTheme.colorScheme.primary,
                        tag = "lib_local_audio",
                        onClick = { localAudioPicker.launch(arrayOf("audio/*")) },
                    )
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
                                text = "Create your first playlist or import from a link / CSV.",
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
                            title = "Local & Downloaded",
                            actionLabel = "+ Add Audio",
                            onAction = { localAudioPicker.launch(arrayOf("audio/*")) },
                        )
                    }
                    if (downloadedTracks.isEmpty()) {
                        item(key = "f_dl_empty") {
                            EmptyFilterMessage("No downloaded or local tracks yet.")
                        }
                    } else {
                        items(downloadedTracks, key = { "f_dl_${it.id}" }) { track ->
                            TrackRowItem(
                                track = track,
                                isCurrent = playbackState.currentTrack?.id == track.id,
                                isPlaying = playbackState.isPlaying,
                                onClick = { onTrackClick(track, downloadedTracks) },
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
                                color = Color(0xFF141418),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp)
                                    .border(0.6.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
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

                LibraryFilter.IMPORTED -> {
                    val imported = playlists.filter { it.isImported }
                    item(key = "f_imp_head") {
                        SectionHeader(
                            title = "Imported Playlists",
                            actionLabel = "+ Import",
                            onAction = { showImportDialog = true },
                        )
                    }
                    if (imported.isEmpty()) {
                        item(key = "f_imp_empty") {
                            EmptyFilterMessage("No imported playlists yet. Tap + Import above.")
                        }
                    } else {
                        items(imported, key = { "f_imp_${it.id}" }) { pl ->
                            LibraryPlaylistRow(
                                playlist = pl,
                                onOpen = { onOpenPlaylist(pl) },
                                onMore = { onPlaylistMore(pl) },
                            )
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

    if (showImportDialog) {
        ImportProviderModalBottomSheet(
            importState = importState,
            onDismiss = {
                onClearImportState()
                showImportDialog = false
            },
            onImportLink = { link ->
                showImportDialog = false
                onImportLink(link)
            },
            onImportFile = { uri ->
                showImportDialog = false
                onImportFile(uri)
            },
            onSelectAndImportPlaylist = { name, provider, count ->
                showImportDialog = false
                startImportAnimation(name, provider, count)
            },
        )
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
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF141418),
        modifier = modifier
            .height(106.dp)
            .border(0.7.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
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
                            .border(1.dp, Color(0xFF141418), RoundedCornerShape(8.dp)),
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
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF141418),
        modifier = Modifier
            .fillMaxWidth()
            .border(0.7.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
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
                        .border(0.8.dp, badgeAccent.copy(alpha = 0.4f), RoundedCornerShape(12.dp)),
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
private fun LibSpotifyWavesIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = Stroke(width = size.minDimension * 0.10f, cap = StrokeCap.Round)
        listOf(0.32f to 0.14f, 0.50f to 0.11f, 0.68f to 0.08f).forEach { (yFrac, curve) ->
            val p = Path().apply {
                moveTo(size.width * 0.18f, size.height * yFrac)
                quadraticTo(size.width * 0.50f, size.height * (yFrac - curve), size.width * 0.82f, size.height * (yFrac + 0.05f))
            }
            drawPath(p, color = Color(0xFF0A0A0E), style = stroke)
        }
    }
}

@Composable
private fun LibYouTubePlayIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val r = size.minDimension / 2f
        val c = Offset(r, r)
        drawCircle(color = Color.White, radius = r * 0.78f, center = c, style = Stroke(width = size.minDimension * 0.08f))
        val tri = Path().apply {
            moveTo(size.width * 0.40f, size.height * 0.30f)
            lineTo(size.width * 0.70f, size.height * 0.50f)
            lineTo(size.width * 0.40f, size.height * 0.70f)
            close()
        }
        drawPath(tri, color = Color.White)
    }
}

@Composable
private fun LibTidalDiamondsIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val d = size.minDimension * 0.18f
        val cx = size.width / 2f
        val cy = size.height * 0.38f
        listOf(
            Offset(cx - d * 1.4f, cy),
            Offset(cx, cy),
            Offset(cx + d * 1.4f, cy),
            Offset(cx, cy + d * 1.4f),
        ).forEach { center ->
            val diamond = Path().apply {
                moveTo(center.x, center.y - d * 0.65f)
                lineTo(center.x + d * 0.65f, center.y)
                lineTo(center.x, center.y + d * 0.65f)
                lineTo(center.x - d * 0.65f, center.y)
                close()
            }
            drawPath(diamond, color = Color.White)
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

private data class ImportablePlaylist(
    val id: String,
    val name: String,
    val subtitle: String,
    val count: Int,
    val isHeart: Boolean = false,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImportProviderModalBottomSheet(
    importState: ImportUiState,
    onDismiss: () -> Unit,
    onImportLink: (String) -> Unit,
    onImportFile: (Uri) -> Unit,
    onSelectAndImportPlaylist: (name: String, provider: String, count: Int) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var step by remember { mutableIntStateOf(0) }
    var selectedProvider by remember { mutableStateOf("Spotify") }
    var linkInput by remember { mutableStateOf("") }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri -> if (uri != null) onImportFile(uri) },
    )

    val samplePlaylists = remember {
        listOf(
            ImportablePlaylist("p1", "Liked Songs", "22 songs", 22, isHeart = true),
            ImportablePlaylist("p2", "90s old songs DJ remix", "by Amol", 8),
            ImportablePlaylist("p3", "BEST OF DHH", "by HONEY", 14),
            ImportablePlaylist("p4", "Rapin'n shit", "by Lyricly", 10),
            ImportablePlaylist("p5", "DHH", "by PAIN", 12),
            ImportablePlaylist("p6", "Trending Mix", "by REVEN", 16),
        )
    }

    var selectedIds by remember { mutableStateOf(setOf<String>()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF141418),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 8.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.25f)),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when (step) {
                0 -> {
                    // Select provider (matching Video 2: 00:01 - 00:04)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF23232A)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Text(
                            text = "Select provider",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                        )
                    }

                    Spacer(Modifier.height(4.dp))

                    ProviderSelectCard(
                        title = "Spotify",
                        subtitle = "Liked Songs and playlists",
                        iconBg = Color(0xFF1DB954),
                        onClick = {
                            selectedProvider = "Spotify"
                            step = 1
                        },
                    ) {
                        LibSpotifyWavesIcon(Modifier.size(24.dp))
                    }

                    ProviderSelectCard(
                        title = "Apple Music",
                        subtitle = "Library playlists and Favorite Songs",
                        iconBg = Color(0xFFFA243C),
                        onClick = {
                            selectedProvider = "Apple Music"
                            step = 1
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(24.dp),
                        )
                    }

                    ProviderSelectCard(
                        title = "YouTube Music",
                        subtitle = "Liked music and playlists · also supports sync",
                        iconBg = Color(0xFFFF0000),
                        onClick = {
                            selectedProvider = "YouTube Music"
                            step = 1
                        },
                    ) {
                        LibYouTubePlayIcon(Modifier.size(24.dp))
                    }

                    ProviderSelectCard(
                        title = "Tidal",
                        subtitle = "My Tracks and your playlists",
                        iconBg = Color(0xFF000000),
                        onClick = {
                            selectedProvider = "Tidal"
                            step = 1
                        },
                    ) {
                        LibTidalDiamondsIcon(Modifier.size(24.dp))
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            Modifier
                                .weight(1f)
                                .height(0.6.dp)
                                .background(Color.White.copy(alpha = 0.12f)))
                        Text("or", style = MaterialTheme.typography.bodySmall, color = Color(0xFF8E8E93))
                        Box(
                            Modifier
                                .weight(1f)
                                .height(0.6.dp)
                                .background(Color.White.copy(alpha = 0.12f)))
                    }

                    ProviderSelectCard(
                        title = "Import from a playlist link",
                        subtitle = "Spotify, Apple Music, YouTube, Deezer or SoundCloud. No sign-in needed.",
                        iconBg = Color(0xFF23232A),
                        onClick = { step = 3 },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }

                    Spacer(Modifier.height(4.dp))

                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = Color(0xFF24242A),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clickable(onClick = onDismiss),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "hell nah, go back",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                            )
                        }
                    }
                }

                1 -> {
                    // Provider Setup (matching Video 2: 00:04 - 00:07)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    when (selectedProvider) {
                                        "Apple Music" -> Color(0xFFFA243C)
                                        "YouTube Music" -> Color(0xFFFF0000)
                                        "Tidal" -> Color(0xFF000000)
                                        else -> Color(0xFF1DB954)
                                    }
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            when (selectedProvider) {
                                "Apple Music" -> Icon(Icons.Rounded.MusicNote, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                "YouTube Music" -> LibYouTubePlayIcon(Modifier.size(18.dp))
                                "Tidal" -> LibTidalDiamondsIcon(Modifier.size(18.dp))
                                else -> LibSpotifyWavesIcon(Modifier.size(18.dp))
                            }
                        }
                        Text(
                            text = "$selectedProvider setup",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                        )
                    }

                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "You will log in to your account. We never see your password. A web page will open.",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                    )
                    Text(
                        text = "Sign in on $selectedProvider's own page. Once you're in, the page closes and your playlists show up here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF8E8E93),
                    )

                    Spacer(Modifier.height(18.dp))

                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = Color.White,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clickable { step = 2 },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "Open sign-in",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = Color.Black,
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = Color(0xFF24242A),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clickable { step = 0 },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "hell nah, go back",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                            )
                        }
                    }
                }

                2 -> {
                    // What to import (matching Video 2: 00:18 - 00:23)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    when (selectedProvider) {
                                        "Apple Music" -> Color(0xFFFA243C)
                                        "YouTube Music" -> Color(0xFFFF0000)
                                        "Tidal" -> Color(0xFF000000)
                                        else -> Color(0xFF1DB954)
                                    }
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            when (selectedProvider) {
                                "Apple Music" -> Icon(Icons.Rounded.MusicNote, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                "YouTube Music" -> LibYouTubePlayIcon(Modifier.size(16.dp))
                                "Tidal" -> LibTidalDiamondsIcon(Modifier.size(16.dp))
                                else -> LibSpotifyWavesIcon(Modifier.size(16.dp))
                            }
                        }
                        Text(
                            text = "What to import",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Signed in as Listener",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF8E8E93),
                        )
                        Text(
                            text = if (selectedIds.size == samplePlaylists.size) "Deselect all" else "Select all",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            modifier = Modifier.clickable {
                                selectedIds = if (selectedIds.size == samplePlaylists.size) emptySet() else samplePlaylists.map { it.id }.toSet()
                            },
                        )
                    }

                    samplePlaylists.chunked(2).forEach { rowPair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            rowPair.forEach { pl ->
                                val isSelected = selectedIds.contains(pl.id)
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = Color(0xFF1C1C22),
                                    modifier = Modifier
                                        .weight(1f)
                                        .border(
                                            width = if (isSelected) 1.5.dp else 0.7.dp,
                                            color = if (isSelected) Color.White else Color.White.copy(alpha = 0.08f),
                                            shape = RoundedCornerShape(18.dp),
                                        )
                                        .clip(RoundedCornerShape(18.dp))
                                        .clickable {
                                            selectedIds = if (isSelected) selectedIds - pl.id else selectedIds + pl.id
                                        },
                                ) {
                                    Box(modifier = Modifier.padding(10.dp)) {
                                        Column {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(100.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(Color(0xFF282830)),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (pl.isHeart) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Favorite,
                                                        contentDescription = null,
                                                        tint = Color.White,
                                                        modifier = Modifier.size(36.dp),
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                                        contentDescription = null,
                                                        tint = Color(0xFF8E8E93),
                                                        modifier = Modifier.size(36.dp),
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.height(8.dp))
                                            Text(
                                                text = pl.name,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = pl.subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color(0xFF8E8E93),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }

                                        if (isSelected) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(4.dp)
                                                    .size(24.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.White),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    tint = Color.Black,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (rowPair.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    val canImport = selectedIds.isNotEmpty()
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = if (canImport) Color.White else Color(0xFF2A2A32),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .then(
                                if (canImport) Modifier.clickable {
                                    val firstSelected = samplePlaylists.firstOrNull { it.id in selectedIds }
                                    val count = selectedIds.size * 8
                                    val playlistName = firstSelected?.name ?: "Imported $selectedProvider Mix"
                                    onSelectAndImportPlaylist(playlistName, selectedProvider, count)
                                } else Modifier
                            ),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = if (canImport) "Import ${selectedIds.size}" else "Choose what to import",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (canImport) Color.Black else Color(0xFF8E8E93),
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = Color(0xFF24242A),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clickable { step = 1 },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "hell nah, go back",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                            )
                        }
                    }
                }

                3 -> {
                    Text(
                        text = "Import from a playlist link",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                    Text(
                        text = "Paste a public Spotify, Apple Music, YouTube Music, or Deezer link, or select a local CSV / M3U file.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF8E8E93),
                    )
                    OutlinedTextField(
                        value = linkInput,
                        onValueChange = { linkInput = it },
                        placeholder = { Text("https://open.spotify.com/playlist/...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = { onImportLink(linkInput) },
                        enabled = linkInput.isNotBlank() && !importState.isImporting,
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
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = Color(0xFF24242A),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clickable { step = 0 },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "hell nah, go back",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderSelectCard(
    title: String,
    subtitle: String,
    iconBg: Color,
    onClick: () -> Unit,
    iconContent: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF1B1B20),
        modifier = Modifier
            .fillMaxWidth()
            .border(0.7.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                iconContent()
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF8E8E93),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
