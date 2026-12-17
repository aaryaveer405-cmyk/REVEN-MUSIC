package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.remote.HomeFeedData
import com.example.domain.model.Album
import com.example.domain.model.Artist
import com.example.domain.model.ListeningStats
import com.example.domain.model.PlaybackUiState
import com.example.domain.model.Playlist
import com.example.domain.model.Track
import com.example.domain.model.UserProfile
import com.example.ui.components.AmbientGradientBackdrop
import com.example.ui.components.RevenLogoMark
import com.example.ui.components.SectionHeader
import com.example.ui.components.TrackArtwork
import com.example.ui.components.TrackRowItem
import com.example.ui.components.pressScale
import com.example.ui.components.rememberArtworkAccentColor
import com.example.ui.performance.LocalPerformanceConfig
import com.example.ui.theme.ObsidianHairline
import com.example.ui.theme.ObsidianSurface

@Composable
fun HomeScreen(
    userProfile: UserProfile,
    feed: HomeFeedData,
    isLoading: Boolean,
    playbackState: PlaybackUiState,
    recentlyPlayed: List<Track>,
    recentlyAdded: List<Track> = emptyList(),
    playlists: List<Playlist> = emptyList(),
    forgottenFavorites: List<Track>,
    listeningStats: ListeningStats,
    reducedMotion: Boolean,
    onRefresh: () -> Unit,
    onTrackClick: (Track, List<Track>) -> Unit,
    onTrackMore: (Track) -> Unit,
    onToggleLike: (Track) -> Unit,
    onArtistClick: (Artist) -> Unit,
    onAlbumClick: (Album) -> Unit,
    onMoodClick: (String) -> Unit,
    onOpenPlaylist: (Playlist) -> Unit = {},
    onResumeCurrent: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenHistory: () -> Unit,
) {
    val perfConfig = LocalPerformanceConfig.current
    val context = LocalContext.current
    val effectiveReducedMotion = reducedMotion || !perfConfig.enableAmbientAnimation
    val heroTrack = remember(feed, playbackState.currentTrack, recentlyPlayed) {
        feed.becauseArtistTracks.firstOrNull()
            ?: feed.quickPicks.firstOrNull()
            ?: feed.trending.firstOrNull()
            ?: playbackState.currentTrack
            ?: recentlyPlayed.firstOrNull()
    }
    val heroAccent = rememberArtworkAccentColor(
        artworkUrl = heroTrack?.artworkUrl ?: playbackState.currentTrack?.artworkUrl,
        fallbackColor = MaterialTheme.colorScheme.primary,
    )
    val videoTracks = remember(feed) {
        (feed.trending + feed.discovery).filter { it.isVideoAvailable }
    }
    val moods = remember {
        listOf("Electronic", "Ambient", "Lo-Fi", "Hip-Hop", "Indie", "Synthwave", "House", "Jazz")
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AmbientGradientBackdrop(
            accentColor = heroAccent,
            reducedMotion = effectiveReducedMotion,
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("home_feed_list"),
            contentPadding = PaddingValues(bottom = 160.dp, top = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Mochy-style minimal top bar: REVEN mark + "Home" + refresh + profile icon
            item(key = "home_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RevenLogoMark(size = 30.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Home",
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f),
                    )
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
                            .minimumInteractiveComponentSize()
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(0.6.dp, ObsidianHairline, CircleShape)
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
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            // Hero "Because you listen to <Artist>" / Featured spotlight card (matches 00:03, 00:07-00:09)
            if (heroTrack != null) {
                item(key = "hero_spotlight") {
                    val basedOnArtist = feed.becauseArtistName
                        ?: listeningStats.topArtists.firstOrNull()?.artist
                    val heroQueue = (feed.becauseArtistTracks + feed.quickPicks + feed.trending)
                        .distinctBy { it.id }
                    val heroInteraction = remember { MutableInteractionSource() }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .padding(horizontal = 16.dp)
                            .pressScale(heroInteraction, pressedScale = 0.985f, reducedMotion = perfConfig.reducedTransitions)
                            .clip(RoundedCornerShape(24.dp))
                            .background(ObsidianSurface)
                            .border(0.5.dp, ObsidianHairline, RoundedCornerShape(24.dp))
                            .clickable(
                                interactionSource = heroInteraction,
                                indication = androidx.compose.material3.ripple(),
                            ) { onTrackClick(heroTrack, heroQueue) }
                            .testTag("home_hero_card"),
                    ) {
                        if (heroTrack.artworkUrl.isNotBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(heroTrack.artworkUrl)
                                    .size(perfConfig.decodeHeroMaxPx)
                                    .allowRgb565(perfConfig.useRgb565Decoding)
                                    .crossfade(if (perfConfig.reducedTransitions) 0 else 200)
                                    .build(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .matchParentSize()
                                    .alpha(0.42f),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = 0.18f),
                                            Color.Black.copy(alpha = 0.62f),
                                            Color.Black.copy(alpha = 0.92f),
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 18.dp, vertical = 18.dp),
                            verticalArrangement = Arrangement.Bottom,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (basedOnArtist != null) "Because you listen to" else "Spotlight pick",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.78f),
                                )
                                if (basedOnArtist != null) {
                                    Spacer(Modifier.width(8.dp))
                                    TrackArtwork(
                                        artworkUrl = heroTrack.artworkUrl,
                                        contentDescription = basedOnArtist,
                                        size = 20.dp,
                                        cornerRadius = 10.dp,
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = basedOnArtist,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = heroTrack.title,
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = 30.sp,
                                ),
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = heroTrack.artist,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(14.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color(0xFFE5E5EA),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable { onTrackClick(heroTrack, heroQueue) }
                                        .testTag("hero_play_button"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "Play",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = Color(0xFF0A0A0C),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                            contentDescription = null,
                                            tint = Color(0xFF0A0A0C),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // REAL Recently Played > (matches 00:02, 00:03, 00:08, 00:09)
            if (recentlyPlayed.isNotEmpty()) {
                item(key = "recently_played") {
                    SectionHeader(
                        title = "Recently Played",
                        showChevron = true,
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

            // REAL Most Played > (ranked 3-row columns: 1,2,3 | 4,5,6 — matches 00:03, 00:05, 00:06)
            if (listeningStats.topSongs.isNotEmpty()) {
                item(key = "most_played_ranked") {
                    SectionHeader(
                        title = "Most Played",
                        showChevron = true,
                        onAction = onOpenHistory,
                    )
                    val topTracks = listeningStats.topSongs.map { it.track }
                    val rankedColumns = remember(listeningStats.topSongs) {
                        listeningStats.topSongs.chunked(3)
                    }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        items(rankedColumns.size) { colIndex ->
                            val colItems = rankedColumns[colIndex]
                            Column(
                                modifier = Modifier.width(304.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                colItems.forEachIndexed { rowIdx, stat ->
                                    val rank = colIndex * 3 + rowIdx + 1
                                    val isCurrent = playbackState.currentTrack?.id == stat.track.id
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { onTrackClick(stat.track, topTracks) }
                                            .padding(vertical = 4.dp)
                                            .testTag("most_played_rank_$rank"),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "$rank",
                                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                            color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.width(28.dp),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        TrackArtwork(stat.track.artworkUrl, stat.track.title, size = 50.dp, cornerRadius = 10.dp)
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stat.track.title,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = stat.track.artist,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        IconButton(
                                            onClick = { onTrackMore(stat.track) },
                                            modifier = Modifier.minimumInteractiveComponentSize(),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.MoreHoriz,
                                                contentDescription = "Track options",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Quick Picks 4-row horizontal column grid
            val quickPickList = feed.quickPicks.ifEmpty { feed.trending.take(16) }
            if (quickPickList.isNotEmpty()) {
                item(key = "quick_picks") {
                    SectionHeader(
                        title = "Quick Picks",
                        subtitle = if (feed.becauseArtistName != null) "Tuned from your rotation" else "Instant radio starters",
                    )
                    val columns = remember(quickPickList) { quickPickList.chunked(4) }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(columns.size) { colIdx ->
                            val colTracks = columns[colIdx]
                            Column(
                                modifier = Modifier.width(292.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                colTracks.forEach { track ->
                                    val isCurrent = playbackState.currentTrack?.id == track.id
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                                else Color(0xFF121214).copy(alpha = 0.72f)
                                            )
                                            .clickable { onTrackClick(track, quickPickList) }
                                            .padding(horizontal = 8.dp, vertical = 6.dp)
                                            .testTag("quick_pick_${track.id}"),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        TrackArtwork(track.artworkUrl, track.title, size = 48.dp, cornerRadius = 8.dp)
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = track.title,
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                                                ),
                                                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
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
                                        IconButton(
                                            onClick = { onTrackMore(track) },
                                            modifier = Modifier.minimumInteractiveComponentSize(),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.MoreHoriz,
                                                contentDescription = "Track options",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Your Playlists carousel (real user & imported playlists)
            if (playlists.isNotEmpty()) {
                item(key = "your_playlists_home") {
                    SectionHeader(
                        title = "Your Playlists",
                        subtitle = "${playlists.size} collection${if (playlists.size == 1) "" else "s"}",
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(playlists.take(12), key = { "home_pl_${it.id}" }) { pl ->
                            val plInteraction = remember { MutableInteractionSource() }
                            Column(
                                modifier = Modifier
                                    .width(142.dp)
                                    .pressScale(plInteraction, reducedMotion = perfConfig.reducedTransitions)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(
                                        interactionSource = plInteraction,
                                        indication = androidx.compose.material3.ripple(),
                                    ) { onOpenPlaylist(pl) }
                                    .padding(2.dp)
                                    .testTag("home_playlist_${pl.id}"),
                            ) {
                                TrackArtwork(
                                    artworkUrl = pl.artworkUrl.ifBlank { pl.tracks.firstOrNull()?.artworkUrl.orEmpty() },
                                    contentDescription = pl.name,
                                    size = 138.dp,
                                    cornerRadius = 14.dp,
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = pl.name,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${pl.tracks.size} track${if (pl.tracks.size == 1) "" else "s"}",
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

            // Recently Added tracks carousel
            if (recentlyAdded.isNotEmpty()) {
                item(key = "recently_added_home") {
                    SectionHeader(
                        title = "Recently Added",
                        subtitle = "Fresh additions to your library",
                    )
                    HorizontalTrackCarousel(
                        tracks = recentlyAdded.take(12),
                        currentTrackId = playbackState.currentTrack?.id,
                        onTrackClick = { t -> onTrackClick(t, recentlyAdded) },
                        onTrackMore = onTrackMore,
                    )
                }
            }

            // "More like <Avatar> <Artist>" (matches 00:04-00:06)
            val topArtist = feed.becauseArtistName ?: listeningStats.topArtists.firstOrNull()?.artist
            val topArtistArt = listeningStats.topArtists.firstOrNull()?.artworkUrl
                ?: feed.recommendedArtists.firstOrNull()?.imageUrl
            val becauseList = feed.becauseArtistTracks.ifEmpty { feed.moodTracks.entries.firstOrNull()?.value.orEmpty() }
            if (topArtist != null && becauseList.isNotEmpty()) {
                item(key = "more_like_artist") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TrackArtwork(
                            artworkUrl = topArtistArt,
                            contentDescription = topArtist,
                            size = 38.dp,
                            cornerRadius = 19.dp,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "More like",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = topArtist,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    HorizontalTrackCarousel(
                        tracks = becauseList,
                        currentTrackId = playbackState.currentTrack?.id,
                        onTrackClick = { t -> onTrackClick(t, becauseList) },
                        onTrackMore = onTrackMore,
                    )
                }
            }

            // History > compact list on Home (matches 00:04-00:06)
            if (recentlyPlayed.isNotEmpty()) {
                item(key = "home_history_header") {
                    SectionHeader(
                        title = "History",
                        showChevron = true,
                        onAction = onOpenHistory,
                    )
                }
                items(recentlyPlayed.take(4), key = { "home_hist_${it.id}" }) { track ->
                    TrackRowItem(
                        track = track,
                        isCurrent = playbackState.currentTrack?.id == track.id,
                        isPlaying = playbackState.isPlaying,
                        onClick = { onTrackClick(track, recentlyPlayed) },
                        onMoreClick = { onTrackMore(track) },
                    )
                }
            }

            // Mood & Genre pills
            item(key = "mood_chips") {
                SectionHeader(title = "Browse Vibes")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(moods, key = { it }) { mood ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color(0xFF1A1A1E),
                            modifier = Modifier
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

            // Forgotten Favorites
            if (forgottenFavorites.isNotEmpty()) {
                item(key = "forgotten_favorites") {
                    SectionHeader(
                        title = "Forgotten Favorites",
                        subtitle = "Liked songs ready for a spin again",
                    )
                    HorizontalTrackCarousel(
                        tracks = forgottenFavorites,
                        currentTrackId = playbackState.currentTrack?.id,
                        onTrackClick = { t -> onTrackClick(t, forgottenFavorites) },
                        onTrackMore = onTrackMore,
                    )
                }
            }

            if (isLoading && feed.trending.isEmpty()) {
                item(key = "home_loading") {
                    HomeShimmerSkeleton(reducedMotion = effectiveReducedMotion)
                }
            } else if (feed.isOfflineOrEmpty && feed.trending.isEmpty()) {
                item(key = "home_offline") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFF121214),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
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
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(14.dp))
                            Button(onClick = onRefresh) { Text("Retry") }
                        }
                    }
                }
            }

            // Trending Music
            if (feed.trending.isNotEmpty()) {
                item(key = "trending_header") {
                    SectionHeader(title = "Trending Music", showChevron = false)
                    HorizontalTrackCarousel(
                        tracks = feed.trending.take(12),
                        currentTrackId = playbackState.currentTrack?.id,
                        onTrackClick = { t -> onTrackClick(t, feed.trending) },
                        onTrackMore = onTrackMore,
                    )
                }
            }

            // Artists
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
                                    .width(106.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onArtistClick(artist) }
                                    .padding(4.dp)
                                    .testTag("home_artist_${artist.id}"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                TrackArtwork(
                                    artworkUrl = artist.imageUrl,
                                    contentDescription = artist.name,
                                    size = 94.dp,
                                    cornerRadius = 47.dp,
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

            // Albums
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
                                    .width(144.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onAlbumClick(album) }
                                    .padding(2.dp)
                                    .testTag("home_album_${album.id}"),
                            ) {
                                TrackArtwork(
                                    artworkUrl = album.artworkUrl,
                                    contentDescription = album.title,
                                    size = 140.dp,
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

            if (feed.discovery.isNotEmpty()) {
                item(key = "discovery_header") {
                    SectionHeader(title = "Discover Underground")
                }
                items(feed.discovery.take(8), key = { "disc_${it.id}" }) { track ->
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

            if (feed.archiveGems.isNotEmpty()) {
                item(key = "archive_header") {
                    SectionHeader(title = "Archive Sessions")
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
    val perfConfig = LocalPerformanceConfig.current
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(tracks, key = { it.id }) { track ->
            val isCurrent = track.id == currentTrackId
            val cardInteraction = remember { MutableInteractionSource() }
            Column(
                modifier = Modifier
                    .width(148.dp)
                    .pressScale(cardInteraction, pressedScale = 0.96f, reducedMotion = perfConfig.reducedTransitions)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(
                        interactionSource = cardInteraction,
                        indication = androidx.compose.material3.ripple(),
                    ) { onTrackClick(track) }
                    .padding(2.dp)
                    .testTag("carousel_track_${track.id}"),
            ) {
                Box {
                    TrackArtwork(
                        artworkUrl = track.artworkUrl,
                        contentDescription = track.title,
                        size = 144.dp,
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
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = { onTrackMore(track) },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .minimumInteractiveComponentSize(),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.56f)),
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

@Composable
private fun HomeShimmerSkeleton(reducedMotion: Boolean) {
    val transition = rememberInfiniteTransition(label = "home_shimmer")
    val shift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (reducedMotion) 2400 else 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmer_offset",
    )
    val brush = if (reducedMotion) {
        Brush.linearGradient(listOf(Color(0xFF151519), Color(0xFF1C1C22)))
    } else {
        Brush.linearGradient(
            colors = listOf(Color(0xFF141418), Color(0xFF24242B), Color(0xFF141418)),
            start = androidx.compose.ui.geometry.Offset(shift - 300f, 0f),
            end = androidx.compose.ui.geometry.Offset(shift, 300f),
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Hero skeleton card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(216.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(brush),
        )
        // Row header placeholder
        Box(
            modifier = Modifier
                .width(160.dp)
                .height(20.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(brush),
        )
        // Carousel card placeholders
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(3) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .size(136.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(brush),
                    )
                    Box(
                        modifier = Modifier
                            .width(104.dp)
                            .height(14.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(brush),
                    )
                }
            }
        }
        // Ranked track list placeholders
        repeat(4) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(brush),
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .width(190.dp)
                            .height(14.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(brush),
                    )
                    Box(
                        modifier = Modifier
                            .width(120.dp)
                            .height(11.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(brush),
                    )
                }
            }
        }
    }
}

