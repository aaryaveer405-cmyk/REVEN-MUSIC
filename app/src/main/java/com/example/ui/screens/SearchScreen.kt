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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.domain.model.Album
import com.example.domain.model.Artist
import com.example.domain.model.PlaybackUiState
import com.example.domain.model.Playlist
import com.example.domain.model.SearchUiState
import com.example.domain.model.Track
import com.example.ui.components.TrackArtwork
import com.example.ui.components.TrackRowItem
import com.example.ui.components.pressScale
import com.example.ui.performance.LocalPerformanceConfig
import com.example.ui.theme.ObsidianHairline
import com.example.ui.theme.ObsidianSurfaceElevated

private enum class SearchFilter(val label: String) {
    ALL("All"),
    SONGS("Songs"),
    ARTISTS("Artists"),
    ALBUMS("Albums"),
    PLAYLISTS("Playlists"),
}

private data class CategoryTile(
    val title: String,
    val tint: Color,
)

@Composable
fun SearchScreen(
    searchState: SearchUiState,
    playbackState: PlaybackUiState,
    userAvatarUri: String? = null,
    categoryPreviewArtworks: List<String> = emptyList(),
    onOpenProfile: () -> Unit = {},
    onMoodClick: (String) -> Unit = {},
    onQueryChange: (String) -> Unit,
    onSubmitSearch: (String?) -> Unit,
    onRemoveRecent: (String) -> Unit,
    onClearRecent: () -> Unit,
    onTrackClick: (Track, List<Track>) -> Unit,
    onTrackMore: (Track) -> Unit,
    onToggleLike: (Track) -> Unit,
    onArtistClick: (Artist) -> Unit,
    onAlbumClick: (Album) -> Unit,
    onExternalPlaylistClick: (Playlist) -> Unit,
) {
    val focusManager = LocalFocusManager.current
    var activeFilterName by rememberSaveable { mutableStateOf(SearchFilter.ALL.name) }
    val activeFilter = remember(activeFilterName) {
        SearchFilter.entries.firstOrNull { it.name == activeFilterName } ?: SearchFilter.ALL
    }
    var isSearchFocused by remember { mutableStateOf(false) }

    val moodsAndMoments = remember {
        listOf(
            CategoryTile("Chill", Color(0xFF4B4D35)),
            CategoryTile("Commute", Color(0xFF6B532A)),
            CategoryTile("Energize", Color(0xFF42386E)),
            CategoryTile("Feel good", Color(0xFF285060)),
            CategoryTile("Focus", Color(0xFF2B4358)),
            CategoryTile("Gaming", Color(0xFF493259)),
            CategoryTile("Party", Color(0xFF632B45)),
            CategoryTile("Romance", Color(0xFF6B3647)),
            CategoryTile("Sad", Color(0xFF2D3952)),
            CategoryTile("Sleep", Color(0xFF253C4A)),
            CategoryTile("Workout", Color(0xFF5A3B2E)),
        )
    }

    val genreTiles = remember {
        listOf(
            CategoryTile("African", Color(0xFF3E4A28)),
            CategoryTile("Arabic", Color(0xFF4F2C52)),
            CategoryTile("Electronic", Color(0xFF234D59)),
            CategoryTile("Hip-Hop", Color(0xFF59322B)),
            CategoryTile("Indie", Color(0xFF34485E)),
            CategoryTile("Classical", Color(0xFF4E4032)),
            CategoryTile("Lo-Fi", Color(0xFF3C3357)),
            CategoryTile("Synthwave", Color(0xFF592A4C)),
            CategoryTile("Jazz", Color(0xFF524426)),
            CategoryTile("Ambient", Color(0xFF234A3C)),
        )
    }

    val hasResults = searchState.songs.isNotEmpty() || searchState.artists.isNotEmpty() ||
        searchState.albums.isNotEmpty() || searchState.playlists.isNotEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(top = 6.dp),
    ) {
        // Header: "Search" + Profile avatar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Search",
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.onBackground,
            )
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(0.6.dp, ObsidianHairline, CircleShape)
                    .clickable(onClick = onOpenProfile),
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
                    Icon(Icons.Rounded.Person, contentDescription = "Open profile", modifier = Modifier.size(20.dp))
                }
            }
        }

        // Mochy-style Full-Width Pill Search Bar
        Surface(
            shape = RoundedCornerShape(50),
            color = ObsidianSurfaceElevated,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .height(48.dp)
                .border(0.6.dp, ObsidianHairline, RoundedCornerShape(50)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 14.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isSearchFocused || searchState.query.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            onQueryChange("")
                            isSearchFocused = false
                            focusManager.clearFocus()
                        },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Exit search focus",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (searchState.query.isEmpty()) {
                        Text(
                            text = "Search for tracks, albums, lyrics...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = searchState.query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onBackground),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.onBackground),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                focusManager.clearFocus()
                                isSearchFocused = false
                                onSubmitSearch(null)
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { isSearchFocused = it.isFocused }
                            .testTag("search_input_field"),
                    )
                }
                if (searchState.query.isNotEmpty()) {
                    IconButton(
                        onClick = { onQueryChange("") },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("search_clear_button"),
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        if (hasResults || searchState.isSearching) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(SearchFilter.entries, key = { it.name }) { filter ->
                    val selected = activeFilter == filter
                    val pillBg by animateColorAsState(
                        targetValue = if (selected) Color(0xFFE5E5EA) else ObsidianSurfaceElevated,
                        animationSpec = tween(170),
                        label = "search_filter_bg",
                    )
                    val pillText by animateColorAsState(
                        targetValue = if (selected) Color(0xFF0A0A0C) else MaterialTheme.colorScheme.onSurface,
                        animationSpec = tween(170),
                        label = "search_filter_fg",
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = pillBg,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { activeFilterName = filter.name }
                            .testTag("search_filter_${filter.name.lowercase()}"),
                    ) {
                        Text(
                            text = filter.label,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                            color = pillText,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        )
                    }
                }
            }
        }

        if (searchState.isSearching && hasResults) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.onBackground,
                trackColor = Color(0xFF1A1A1E),
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 160.dp, top = 6.dp),
        ) {
            // Search History + Suggestions while focused/typing (matches 00:13-00:14)
            if ((isSearchFocused || searchState.query.isNotBlank()) && !hasResults && !searchState.isSearching) {
                if (searchState.recentSearches.isNotEmpty()) {
                    item(key = "search_history_title") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Search history",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            )
                            TextButton(onClick = onClearRecent) {
                                Text("Clear", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    val matchingRecents = if (searchState.query.isBlank()) {
                        searchState.recentSearches
                    } else {
                        searchState.recentSearches.filter { it.contains(searchState.query, ignoreCase = true) }
                    }
                    items(matchingRecents, key = { "hist_$it" }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    focusManager.clearFocus()
                                    isSearchFocused = false
                                    onSubmitSearch(item)
                                }
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(14.dp))
                            Text(
                                text = item,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = { onRemoveRecent(item) },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove $item",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = { onQueryChange(item) },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NorthWest,
                                    contentDescription = "Fill $item",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                if (searchState.suggestions.isNotEmpty()) {
                    item(key = "sug_header") {
                        Text(
                            text = "Suggestions",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                        )
                    }
                    items(searchState.suggestions, key = { "sug_$it" }) { suggestion ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    focusManager.clearFocus()
                                    isSearchFocused = false
                                    onSubmitSearch(suggestion)
                                }
                                .padding(horizontal = 18.dp, vertical = 11.dp)
                                .testTag("search_suggestion_$suggestion"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(14.dp))
                            Text(
                                text = suggestion,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                imageVector = Icons.Rounded.NorthWest,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            if (searchState.isSearching && !hasResults) {
                item(key = "searching_skeleton") {
                    SearchLoadingSkeleton()
                }
            } else if (searchState.errorMessage != null && !hasResults) {
                item(key = "search_error") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = searchState.errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (searchState.query.isNotBlank()) {
                            OutlinedButton(
                                onClick = { onSubmitSearch(searchState.query) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("search_retry_button"),
                            ) {
                                Text("Retry", color = MaterialTheme.colorScheme.onBackground)
                            }
                        }
                    }
                }
            }

            // Idle Moods & moments + Genres 2-column grid (matches 00:10-00:12)
            if (searchState.query.isBlank() && !hasResults && !isSearchFocused) {
                item(key = "moods_title") {
                    Text(
                        text = "Moods & moments",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
                val moodRows = moodsAndMoments.chunked(2)
                items(moodRows.size, key = { "mood_row_$it" }) { rowIdx ->
                    val pair = moodRows[rowIdx]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        pair.forEachIndexed { colIdx, tile ->
                            val art1 = categoryPreviewArtworks.getOrNull((rowIdx * 2 + colIdx) % categoryPreviewArtworks.size.coerceAtLeast(1))
                            val art2 = categoryPreviewArtworks.getOrNull((rowIdx * 2 + colIdx + 3) % categoryPreviewArtworks.size.coerceAtLeast(1))
                            MoodGenreGridCard(
                                title = tile.title,
                                tint = tile.tint,
                                artwork1 = art1,
                                artwork2 = art2,
                                onClick = { onMoodClick(tile.title) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("search_mood_${tile.title}"),
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }

                item(key = "genres_title") {
                    Text(
                        text = "Genres",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 10.dp),
                    )
                }
                val genreRows = genreTiles.chunked(2)
                items(genreRows.size, key = { "genre_row_$it" }) { rowIdx ->
                    val pair = genreRows[rowIdx]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        pair.forEachIndexed { colIdx, tile ->
                            val art1 = categoryPreviewArtworks.getOrNull((rowIdx * 2 + colIdx + 2) % categoryPreviewArtworks.size.coerceAtLeast(1))
                            val art2 = categoryPreviewArtworks.getOrNull((rowIdx * 2 + colIdx + 5) % categoryPreviewArtworks.size.coerceAtLeast(1))
                            MoodGenreGridCard(
                                title = tile.title,
                                tint = tile.tint,
                                artwork1 = art1,
                                artwork2 = art2,
                                onClick = { onMoodClick(tile.title) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("search_genre_${tile.title}"),
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }

            // Search Results
            if (activeFilter == SearchFilter.ALL || activeFilter == SearchFilter.SONGS) {
                if (searchState.songs.isNotEmpty()) {
                    item(key = "songs_header") {
                        Text(
                            text = "Songs",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        )
                    }
                    items(searchState.songs, key = { "search_song_${it.id}" }) { track ->
                        TrackRowItem(
                            track = track,
                            isCurrent = playbackState.currentTrack?.id == track.id,
                            isPlaying = playbackState.isPlaying,
                            onClick = { onTrackClick(track, searchState.songs) },
                            onMoreClick = { onTrackMore(track) },
                            onLikeClick = { onToggleLike(track) },
                        )
                    }
                }
            }

            if (activeFilter == SearchFilter.ALL || activeFilter == SearchFilter.ARTISTS) {
                if (searchState.artists.isNotEmpty()) {
                    item(key = "artists_header") {
                        Text(
                            text = "Artists",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        )
                    }
                    items(searchState.artists, key = { "search_artist_${it.id}" }) { artist ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onArtistClick(artist) }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TrackArtwork(artist.imageUrl, artist.name, size = 50.dp, cornerRadius = 25.dp)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(artist.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    artist.sourceProvider,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            if (activeFilter == SearchFilter.ALL || activeFilter == SearchFilter.ALBUMS) {
                if (searchState.albums.isNotEmpty()) {
                    item(key = "albums_header") {
                        Text(
                            text = "Albums",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        )
                    }
                    items(searchState.albums, key = { "search_album_${it.id}" }) { album ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onAlbumClick(album) }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TrackArtwork(album.artworkUrl, album.title, size = 52.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(album.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${album.artist} · ${album.year.ifBlank { "Album" }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            if (activeFilter == SearchFilter.ALL || activeFilter == SearchFilter.PLAYLISTS) {
                if (searchState.playlists.isNotEmpty()) {
                    item(key = "playlists_header") {
                        Text(
                            text = "Playlists",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        )
                    }
                    items(searchState.playlists, key = { "search_pl_${it.id}" }) { pl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onExternalPlaylistClick(pl) }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TrackArtwork(pl.artworkUrl, pl.name, size = 52.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(pl.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    pl.description.ifBlank { "Public Playlist" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MoodGenreGridCard(
    title: String,
    tint: Color,
    artwork1: String?,
    artwork2: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val perfConfig = LocalPerformanceConfig.current
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .height(78.dp)
            .pressScale(interactionSource, pressedScale = 0.96f, reducedMotion = perfConfig.reducedTransitions)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        tint.copy(alpha = 0.65f),
                        tint.copy(alpha = 0.25f),
                        Color(0xFF141418),
                    )
                )
            )
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth(0.58f),
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(64.dp)
                .height(54.dp),
        ) {
            TrackArtwork(
                artworkUrl = artwork2,
                contentDescription = "",
                size = 44.dp,
                cornerRadius = 8.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 2.dp, y = 4.dp)
                    .rotate(10f),
            )
            TrackArtwork(
                artworkUrl = artwork1,
                contentDescription = "",
                size = 44.dp,
                cornerRadius = 8.dp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = 0.dp, y = 0.dp)
                    .rotate(-12f),
            )
        }
    }
}

@Composable
private fun SearchLoadingSkeleton() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("search_loading_skeleton"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = "Searching catalog...",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
        repeat(6) { idx ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1A1A20)),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (idx % 2 == 0) 0.68f else 0.52f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF1F1F26)),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (idx % 2 == 0) 0.42f else 0.34f)
                            .height(11.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF17171D)),
                    )
                }
            }
        }
    }
}
