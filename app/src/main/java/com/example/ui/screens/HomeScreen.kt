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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.remote.HomeFeedData
import com.example.domain.model.Album
import com.example.domain.model.Artist
import com.example.domain.model.ListeningStats
import com.example.domain.model.PlaybackUiState
import com.example.domain.model.Track
import com.example.domain.model.UserProfile
import com.example.ui.components.AmbientGradientBackdrop
import com.example.ui.components.RevenLogoMark
import com.example.ui.components.SectionHeader
import com.example.ui.components.TrackArtwork
import com.example.ui.components.TrackRowItem
import java.util.Calendar

@Composable
fun HomeScreen(
    userProfile: UserProfile,
    feed: HomeFeedData,
    isLoading: Boolean,
    playbackState: PlaybackUiState,
    recentlyPlayed: List<Track>,
    listeningStats: ListeningStats,
    reducedMotion: Boolean,
    onRefresh: () -> Unit,
    onTrackClick: (Track, List<Track>) -> Unit,
    onTrackMore: (Track) -> Unit,
    onToggleLike: (Track) -> Unit,
    onArtistClick: (Artist) -> Unit,
    onAlbumClick: (Album) -> Unit,
    onMoodClick: (String) -> Unit,
    onResumeCurrent: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenHistory: () -> Unit,
) {
    val greeting = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when {
            hour < 12 -> "Good morning"
            hour < 17 -> "Good afternoon"
            else -> "Good evening"
        }
    }
    val moods = remember {
        listOf("Electronic", "Ambient", "Lo-Fi", "Hip-Hop", "Indie", "Synthwave", "House", "Jazz")
    }
    val videoTracks = remember(feed) {
        (feed.trending + feed.discovery).filter { it.isVideoAvailable }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AmbientGradientBackdrop(reducedMotion = reducedMotion)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("home_feed_list"),
            contentPadding = PaddingValues(bottom = 160.dp, top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Top editorial greeting bar
            item(key = "home_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RevenLogoMark(size = 38.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (userProfile.name.isNotBlank()) "$greeting, ${userProfile.name}" else greeting,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "REVEN Audio",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("home_refresh_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh discovery feed",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            .clickable(onClick = onOpenProfile)
                            .testTag("home_profile_avatar"),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!userProfile.avatarUri.isNullOrBlank()) {
                            AsyncImage(
                                model = userProfile.avatarUri,
                                contentDescription = "Open profile",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = "Open profile",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }

            // Moods & Genres strip
            item(key = "mood_chips") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(moods, key = { it }) { mood ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .border(0.8.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(50))
                                .clip(RoundedCornerShape(50))
                                .clickable { onMoodClick(mood) }
                                .testTag("mood_chip_$mood"),
                        ) {
                            Text(
                                text = mood,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                            )
                        }
                    }
                }
            }

            // Continue Listening card (only if a track is loaded and paused)
            val activeTrack = playbackState.currentTrack
            if (activeTrack != null) {
                item(key = "continue_listening") {
                    SectionHeader(title = "Continue Listening")
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                            .clip(RoundedCornerShape(18.dp))
                            .clickable(onClick = onResumeCurrent)
                            .testTag("continue_listening_card"),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TrackArtwork(activeTrack.artworkUrl, activeTrack.title, size = 56.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeTrack.title,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = activeTrack.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                                    .clickable(onClick = onResumeCurrent),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playbackState.isPlaying) "Pause" else "Resume",
                                    tint = Color.White,
                                )
                            }
                        }
                    }
                }
            }

            // REAL Recently Played (only when user has real plays)
            if (recentlyPlayed.isNotEmpty()) {
                item(key = "recently_played") {
                    SectionHeader(
                        title = "Recently Played",
                        actionLabel = "History",
                        onAction = onOpenHistory,
                    )
                    HorizontalTrackCarousel(
                        tracks = recentlyPlayed.take(12),
                        currentTrackId = playbackState.currentTrack?.id,
                        onTrackClick = { t -> onTrackClick(t, recentlyPlayed) },
                        onTrackMore = onTrackMore,
                    )
                }
            }

            // REAL Heavy Rotation & Most Played (only when real history exists)
            if (listeningStats.topSongs.isNotEmpty()) {
                item(key = "heavy_rotation") {
                    SectionHeader(
                        title = "Your Heavy Rotation",
                        subtitle = "${listeningStats.totalPlays} meaningful plays logged",
                    )
                    val topList = listeningStats.topSongs.map { it.track }
                    HorizontalTrackCarousel(
                        tracks = topList,
                        currentTrackId = playbackState.currentTrack?.id,
                        onTrackClick = { t -> onTrackClick(t, topList) },
                        onTrackMore = onTrackMore,
                    )
                }
            }

            // REAL Because You Listen To / Made For You (strictly gated behind real listening activity)
            val topArtist = listeningStats.topArtists.firstOrNull()
            if (topArtist != null && feed.moodTracks.isNotEmpty()) {
                val firstGenreEntry = feed.moodTracks.entries.firstOrNull()
                if (firstGenreEntry != null) {
                    item(key = "because_you_listen") {
                        SectionHeader(
                            title = "Because You Listen to ${topArtist.artist}",
                            subtitle = "Curated around ${firstGenreEntry.key}",
                        )
                        HorizontalTrackCarousel(
                            tracks = firstGenreEntry.value,
                            currentTrackId = playbackState.currentTrack?.id,
                            onTrackClick = { t -> onTrackClick(t, firstGenreEntry.value) },
                            onTrackMore = onTrackMore,
                        )
                    }
                }
            }

            if (listeningStats.uniqueSongsCount >= 3 && feed.moodTracks.size >= 2) {
                val secondGenre = feed.moodTracks.entries.elementAt(1)
                item(key = "made_for_you") {
                    SectionHeader(
                        title = "Made For You",
                        subtitle = "Tailored ${secondGenre.key} discovery",
                    )
                    HorizontalTrackCarousel(
                        tracks = secondGenre.value,
                        currentTrackId = playbackState.currentTrack?.id,
                        onTrackClick = { t -> onTrackClick(t, secondGenre.value) },
                        onTrackMore = onTrackMore,
                    )
                }
            }

            if (isLoading && feed.trending.isEmpty()) {
                item(key = "home_loading") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 42.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Loading live music catalogs...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else if (feed.isOfflineOrEmpty && feed.trending.isEmpty()) {
                item(key = "home_offline") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WifiOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(34.dp),
                            )
                            Spacer(Modifier.height(10.dp))
                            Text("Catalog Unavailable Offline", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Play your downloaded tracks in Library or reconnect to browse live music.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(14.dp))
                            Button(onClick = onRefresh) { Text("Retry") }
                        }
                    }
                }
            }

            // General Discovery: Trending Music
            if (feed.trending.isNotEmpty()) {
                item(key = "trending_header") {
                    SectionHeader(
                        title = "Trending Music",
                        subtitle = "Live independent & rising charts",
                    )
                    HorizontalTrackCarousel(
                        tracks = feed.trending.take(12),
                        currentTrackId = playbackState.currentTrack?.id,
                        onTrackClick = { t -> onTrackClick(t, feed.trending) },
                        onTrackMore = onTrackMore,
                    )
                }
            }

            // Recommended Artists
            if (feed.recommendedArtists.isNotEmpty()) {
                item(key = "recommended_artists") {
                    SectionHeader(
                        title = if (topArtist != null) "Recommended Artists" else "Featured Artists",
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(feed.recommendedArtists, key = { it.id }) { artist ->
                            Column(
                                modifier = Modifier
                                    .width(110.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onArtistClick(artist) }
                                    .padding(4.dp)
                                    .testTag("home_artist_${artist.id}"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                TrackArtwork(
                                    artworkUrl = artist.imageUrl,
                                    contentDescription = artist.name,
                                    size = 96.dp,
                                    cornerRadius = 48.dp,
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = artist.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            // Recommended Albums
            if (feed.recommendedAlbums.isNotEmpty()) {
                item(key = "recommended_albums") {
                    SectionHeader(
                        title = if (topArtist != null) "Recommended Albums" else "Featured Albums",
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(feed.recommendedAlbums, key = { it.id }) { album ->
                            Column(
                                modifier = Modifier
                                    .width(142.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onAlbumClick(album) }
                                    .padding(2.dp)
                                    .testTag("home_album_${album.id}"),
                            ) {
                                TrackArtwork(
                                    artworkUrl = album.artworkUrl,
                                    contentDescription = album.title,
                                    size = 138.dp,
                                    cornerRadius = 14.dp,
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = album.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = album.artist,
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

            // Music Videos (only rendered when actually available)
            if (videoTracks.isNotEmpty()) {
                item(key = "music_videos") {
                    SectionHeader(title = "Music Videos")
                    HorizontalTrackCarousel(
                        tracks = videoTracks,
                        currentTrackId = playbackState.currentTrack?.id,
                        onTrackClick = { t -> onTrackClick(t, videoTracks) },
                        onTrackMore = onTrackMore,
                    )
                }
            }

            // Discovery List
            if (feed.discovery.isNotEmpty()) {
                item(key = "discovery_header") {
                    SectionHeader(
                        title = "Discover Underground",
                        subtitle = "Fresh releases across REVEN catalogs",
                    )
                }
                items(feed.discovery.take(10), key = { "disc_${it.id}" }) { track ->
                    TrackRowItem(
                        track = track,
                        isCurrent = playbackState.currentTrack?.id == track.id,
                        isPlaying = playbackState.isPlaying,
                        onClick = { onTrackClick(track, feed.discovery) },
                        onMoreClick = { onTrackMore(track) },
                        onLikeClick = { onToggleLike(track) },
                    )
                }
            }

            // Creative Commons Archive Gems
            if (feed.archiveGems.isNotEmpty()) {
                item(key = "archive_header") {
                    SectionHeader(
                        title = "Archive Sessions",
                        subtitle = "Creative Commons & live audio recordings",
                    )
                    HorizontalTrackCarousel(
                        tracks = feed.archiveGems,
                        currentTrackId = playbackState.currentTrack?.id,
                        onTrackClick = { t -> onTrackClick(t, feed.archiveGems) },
                        onTrackMore = onTrackMore,
                    )
                }
            }
        }
    }
}

@Composable
private fun HorizontalTrackCarousel(
    tracks: List<Track>,
    currentTrackId: String?,
    onTrackClick: (Track) -> Unit,
    onTrackMore: (Track) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(tracks, key = { it.id }) { track ->
            val isCurrent = track.id == currentTrackId
            Column(
                modifier = Modifier
                    .width(146.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onTrackClick(track) }
                    .padding(2.dp)
                    .testTag("carousel_track_${track.id}"),
            ) {
                Box {
                    TrackArtwork(
                        artworkUrl = track.artworkUrl,
                        contentDescription = track.title,
                        size = 142.dp,
                        cornerRadius = 14.dp,
                    )
                    if (isCurrent) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .padding(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = "Currently playing",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f))
                            .clickable { onTrackMore(track) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Track options",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
