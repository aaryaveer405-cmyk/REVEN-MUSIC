package com.example.ui.screens

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.domain.model.LyricsResult
import com.example.domain.model.PlaybackSettings
import com.example.domain.model.PlaybackUiState
import com.example.domain.model.PlayerStyle
import com.example.domain.model.RepeatModeState
import com.example.domain.model.Track
import com.example.ui.components.SleepTimerModalSheet
import com.example.ui.components.TrackArtwork
import com.example.ui.components.formatDurationMs
import com.example.ui.components.pressScale
import com.example.ui.components.rememberArtworkAccentColor
import com.example.ui.performance.LocalPerformanceConfig
import com.example.ui.theme.ObsidianHairline
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class NowPlayingTab {
    ARTWORK,
    LYRICS,
    QUEUE,
}

@Composable
fun NowPlayingScreen(
    playbackState: PlaybackUiState,
    playbackSettings: PlaybackSettings,
    lyricsResult: LyricsResult?,
    isLyricsLoading: Boolean,
    initialTab: NowPlayingTab = NowPlayingTab.ARTWORK,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: (Track) -> Unit,
    onTrackMore: (Track) -> Unit,
    onOpenEqualizer: () -> Unit,
    onJumpToQueueIndex: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onClearQueue: () -> Unit,
    onToggleAutoplay: (Boolean) -> Unit,
    onPlayRecommended: (Track) -> Unit,
    onAddRecommendedToQueue: (Track) -> Unit,
    onSelectPlayerStyle: (PlayerStyle) -> Unit = {},
    onSetSleepTimerMinutes: (Int) -> Unit = {},
    onSetSleepTimerEndOfTrack: () -> Unit = {},
    onCancelSleepTimer: () -> Unit = {},
    positionMsFlow: StateFlow<Long>? = null,
) {
    BackHandler {
        onCollapse()
    }
    val view = LocalView.current
    DisposableEffect(playbackState.keepScreenOn) {
        val prev = view.keepScreenOn
        view.keepScreenOn = playbackState.keepScreenOn
        onDispose { view.keepScreenOn = prev }
    }

    val track = playbackState.currentTrack
    val perfConfig = LocalPerformanceConfig.current
    val effectiveReducedMotion = playbackSettings.reducedMotion || perfConfig.reducedTransitions
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var showQuickActions by remember { mutableStateOf(false) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }

    val dynamicAccent = rememberArtworkAccentColor(
        artworkUrl = track?.artworkUrl,
        fallbackColor = Color(0xFF4A2511),
    )
    val deepAtmosphere = remember(dynamicAccent) {
        lerp(dynamicAccent, Color(0xFF0A0A0D), 0.72f)
    }
    val midAtmosphere = remember(dynamicAccent) {
        lerp(dynamicAccent, Color(0xFF141112), 0.48f)
    }

    var rawDragY by remember { mutableFloatStateOf(0f) }
    var isDraggingSheet by remember { mutableStateOf(false) }
    val animatedDragY by animateFloatAsState(
        targetValue = if (isDraggingSheet) rawDragY else 0f,
        animationSpec = if (effectiveReducedMotion) {
            tween(90)
        } else {
            spring(dampingRatio = 0.82f, stiffness = 420f)
        },
        label = "now_playing_drag_y",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = animatedDragY
                val dragRatio = (animatedDragY / 760f).coerceIn(0f, 0.35f)
                alpha = 1f - dragRatio
                val scale = 1f - (dragRatio * 0.12f)
                scaleX = scale
                scaleY = scale
            }
            .background(
                if (playbackSettings.playerStyle == PlayerStyle.BEDSIDE) Color(0xFF040406)
                else deepAtmosphere
            )
            .pointerInput(activeTab) {
                detectVerticalDragGestures(
                    onDragStart = {
                        isDraggingSheet = true
                        rawDragY = 0f
                    },
                    onVerticalDrag = { _, dragAmount ->
                        val next = rawDragY + dragAmount
                        rawDragY = if (next > 0f) next.coerceAtMost(620f) else 0f
                    },
                    onDragCancel = {
                        isDraggingSheet = false
                        rawDragY = 0f
                    },
                    onDragEnd = {
                        val finalDrag = rawDragY
                        isDraggingSheet = false
                        rawDragY = 0f
                        if (finalDrag > 145f) {
                            if (activeTab != NowPlayingTab.ARTWORK) activeTab = NowPlayingTab.ARTWORK
                            else onCollapse()
                        }
                    },
                )
            }
            .testTag("now_playing_screen"),
    ) {
        if (track == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .windowInsetsPadding(WindowInsets.navigationBars),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Nothing is playing right now.", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = onCollapse) { Text("Back to music") }
            }
            return@Box
        }

        if (playbackSettings.playerStyle != PlayerStyle.BEDSIDE) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(midAtmosphere.copy(alpha = 0.82f), deepAtmosphere, Color(0xFF0A0A0C))
                        )
                    ),
            )
        }

        // Full-bleed edge-to-edge top cover artwork fading smoothly into atmospheric backdrop
        AnimatedVisibility(
            visible = playbackSettings.playerStyle == PlayerStyle.MODERN && activeTab == NowPlayingTab.ARTWORK,
            enter = fadeIn(tween(if (effectiveReducedMotion) 80 else 240)),
            exit = fadeOut(tween(if (effectiveReducedMotion) 60 else 190)),
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.60f)
                .align(Alignment.TopCenter),
        ) {
            val context = LocalContext.current
            Box(modifier = Modifier.fillMaxSize()) {
                if (track.artworkUrl.isBlank()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_cover_fallback_1796719733351),
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(track.artworkUrl)
                            .size(perfConfig.decodeHeroMaxPx)
                            .allowRgb565(perfConfig.useRgb565Decoding)
                            .crossfade(if (perfConfig.reducedTransitions) 0 else 240)
                            .error(R.drawable.img_cover_fallback_1796719733351)
                            .build(),
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                // Subtle top scrim for artist title readability
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Black.copy(alpha = 0.56f), Color.Transparent)
                            )
                        ),
                )
                // Smooth multi-stop melt into bottom atmosphere
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.52f to Color.Transparent,
                                0.80f to midAtmosphere.copy(alpha = 0.86f),
                                1.0f to deepAtmosphere,
                            )
                        ),
                )
            }
        }

        // Dim scrim when expanded quick actions rail is open (matches screenshot 2)
        val dimAlpha by animateFloatAsState(
            targetValue = if (showQuickActions) 0.58f else 0f,
            animationSpec = tween(220),
            label = "quick_dim",
        )
        if (dimAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = dimAlpha))
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                    ) { showQuickActions = false },
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 580.dp)
                .align(Alignment.Center)
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.navigationBars),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top centered artist title & subtle pill drag handle (matches screenshots)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (activeTab != NowPlayingTab.ARTWORK) {
                            activeTab = NowPlayingTab.ARTWORK
                        } else {
                            onCollapse()
                        }
                    }
                    .padding(top = 8.dp, bottom = 6.dp)
                    .testTag("now_playing_collapse"),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = track.artist.uppercase(),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 32.dp),
                )
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .size(width = 42.dp, height = 4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.72f)),
                )
            }

            // Secondary mode switch pill only shown when inside Lyrics, Queue, Vinyl, or Bedside mode
            if (activeTab != NowPlayingTab.ARTWORK || playbackSettings.playerStyle != PlayerStyle.MODERN) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.12f))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        NowPlayingTabChip("Artwork", activeTab == NowPlayingTab.ARTWORK) { activeTab = NowPlayingTab.ARTWORK }
                        NowPlayingTabChip("Lyrics", activeTab == NowPlayingTab.LYRICS) { activeTab = NowPlayingTab.LYRICS }
                        NowPlayingTabChip("Queue (${playbackState.queue.size})", activeTab == NowPlayingTab.QUEUE) { activeTab = NowPlayingTab.QUEUE }
                    }
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.White.copy(alpha = 0.12f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                val styles = PlayerStyle.entries
                                val next = styles[(playbackSettings.playerStyle.ordinal + 1) % styles.size]
                                onSelectPlayerStyle(next)
                            }
                            .testTag("now_playing_style_toggle"),
                    ) {
                        Text(
                            text = playbackSettings.playerStyle.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        )
                    }
                }
            }

            // Center flexible stage with smooth animated tab switches
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = {
                        if (effectiveReducedMotion) {
                            fadeIn(tween(90)) togetherWith fadeOut(tween(70))
                        } else {
                            (fadeIn(tween(220)) + slideInVertically(tween(230)) { it / 18 }) togetherWith
                                (fadeOut(tween(150)) + slideOutVertically(tween(160)) { -it / 24 })
                        }
                    },
                    label = "now_playing_stage",
                ) { currentTab ->
                    when (currentTab) {
                        NowPlayingTab.ARTWORK -> {
                            when (playbackSettings.playerStyle) {
                                PlayerStyle.VINYL -> {
                                    VinylDiscArtwork(
                                        artworkUrl = track.artworkUrl,
                                        title = track.title,
                                        isPlaying = playbackState.isPlaying,
                                        reducedMotion = effectiveReducedMotion || !perfConfig.enableAmbientAnimation,
                                        accentColor = dynamicAccent,
                                    )
                                }
                                PlayerStyle.BEDSIDE -> {
                                    BedsideClockArtwork(
                                        track = track,
                                        accentColor = Color.White,
                                    )
                                }
                                PlayerStyle.MODERN -> {
                                    Spacer(Modifier.fillMaxSize())
                                }
                            }
                        }
                        NowPlayingTab.LYRICS -> {
                            Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                                SyncedLyricsPanel(
                                    lyricsResult = lyricsResult,
                                    isLoading = isLyricsLoading,
                                    fallbackPositionMs = playbackState.positionMs,
                                    positionMsFlow = positionMsFlow,
                                    reducedMotion = effectiveReducedMotion,
                                    enableBlur = perfConfig.enableBlur && playbackSettings.lyricsBlurInactive,
                                    autoScroll = playbackSettings.lyricsAutoScroll,
                                    onSeekTo = onSeekTo,
                                )
                            }
                        }
                        NowPlayingTab.QUEUE -> {
                            Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                                InteractiveQueuePanel(
                                    playbackState = playbackState,
                                    autoplayEnabled = playbackSettings.autoplayEnabled,
                                    onJumpToIndex = onJumpToQueueIndex,
                                    onMoveItem = onMoveQueueItem,
                                    onRemoveItem = onRemoveQueueItem,
                                    onClearQueue = onClearQueue,
                                    onToggleAutoplay = onToggleAutoplay,
                                    onPlayRecommended = onPlayRecommended,
                                    onAddRecommended = onAddRecommendedToQueue,
                                )
                            }
                        }
                    }
                }

                // Floating Right-Edge Action Rail (matches screenshot 2 cleanly!)
                androidx.compose.animation.AnimatedVisibility(
                    visible = showQuickActions,
                    enter = if (effectiveReducedMotion) fadeIn(tween(100)) else fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 5 },
                    exit = if (effectiveReducedMotion) fadeOut(tween(80)) else fadeOut(tween(140)) + slideOutVertically(tween(160)) { it / 5 },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 20.dp, bottom = 12.dp),
                ) {
                    val timerText = when {
                        playbackState.sleepTimerEndOfTrack -> "End of track"
                        playbackState.sleepTimerRemainingMs != null -> formatDurationMs(playbackState.sleepTimerRemainingMs)
                        else -> "Sleep timer"
                    }
                    val repeatLabel = when (playbackState.repeatMode) {
                        RepeatModeState.ONE -> "Repeat one"
                        RepeatModeState.ALL -> "Repeat all"
                        RepeatModeState.OFF -> "Repeat"
                    }
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        ExpandedActionPill(
                            label = "Other menu",
                            icon = Icons.Rounded.MoreHoriz,
                            tag = "now_playing_more",
                            onClick = {
                                showQuickActions = false
                                onTrackMore(track)
                            },
                        )
                        ExpandedActionPill(
                            label = timerText,
                            icon = Icons.Rounded.Timer,
                            highlighted = playbackState.sleepTimerRemainingMs != null || playbackState.sleepTimerEndOfTrack,
                            onClick = {
                                showQuickActions = false
                                showSleepTimerSheet = true
                            },
                        )
                        ExpandedActionPill(
                            label = "Queue (${playbackState.queue.size})",
                            icon = Icons.AutoMirrored.Rounded.QueueMusic,
                            onClick = {
                                showQuickActions = false
                                activeTab = if (activeTab == NowPlayingTab.QUEUE) NowPlayingTab.ARTWORK else NowPlayingTab.QUEUE
                            },
                        )
                        ExpandedActionPill(
                            label = if (playbackState.shuffleEnabled) "Shuffle on" else "Shuffle",
                            icon = Icons.Rounded.Shuffle,
                            highlighted = playbackState.shuffleEnabled,
                            tag = "now_playing_shuffle",
                            onClick = onToggleShuffle,
                        )
                        ExpandedActionPill(
                            label = repeatLabel,
                            icon = if (playbackState.repeatMode == RepeatModeState.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            highlighted = playbackState.repeatMode != RepeatModeState.OFF,
                            tag = "now_playing_repeat",
                            onClick = onCycleRepeat,
                        )
                        ExpandedActionPill(
                            label = "Equalizer",
                            icon = Icons.Rounded.Equalizer,
                            onClick = {
                                showQuickActions = false
                                onOpenEqualizer()
                            },
                        )
                        ExpandedActionPill(
                            label = "Style: ${playbackSettings.playerStyle.label}",
                            icon = Icons.Rounded.Album,
                            tag = "now_playing_style_toggle",
                            onClick = {
                                val styles = PlayerStyle.entries
                                val next = styles[(playbackSettings.playerStyle.ordinal + 1) % styles.size]
                                onSelectPlayerStyle(next)
                            },
                        )
                        ExpandedActionPill(
                            label = "Stop playback",
                            icon = Icons.Rounded.Close,
                            tag = "now_playing_stop_playback",
                            onClick = {
                                showQuickActions = false
                                onClearQueue()
                                onCollapse()
                            },
                        )
                    }
                }
            }

            // Bottom Track Info + Seekbar + Clean Bold Transport + Peeking Lyric Pill
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontSize = 23.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Box(
                                modifier = Modifier
                                    .border(0.9.dp, Color.White.copy(alpha = 0.42f), RoundedCornerShape(5.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = track.displayCodecBadge,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = Color.White.copy(alpha = 0.78f),
                                )
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                            color = Color.White.copy(alpha = 0.74f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    // Heart circular pill
                    val likeInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .pressScale(likeInteraction, pressedScale = 0.90f, reducedMotion = effectiveReducedMotion)
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(0.6.dp, ObsidianHairline, CircleShape)
                            .clickable(
                                interactionSource = likeInteraction,
                                indication = androidx.compose.material3.ripple(bounded = true),
                                onClick = { onToggleLike(track) },
                            )
                            .testTag("now_playing_like"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (track.isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = if (track.isLiked) "Remove from favourites" else "Add to favourites",
                            tint = Color.White,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    // Expand quick-menu chevron circular pill
                    val chevronRot by animateFloatAsState(
                        targetValue = if (showQuickActions) 180f else 0f,
                        animationSpec = if (effectiveReducedMotion) tween(80) else spring(dampingRatio = 0.8f, stiffness = 420f),
                        label = "expand_rot",
                    )
                    val expandInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .pressScale(expandInteraction, pressedScale = 0.90f, reducedMotion = effectiveReducedMotion)
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(
                                if (showQuickActions) Color.White.copy(alpha = 0.28f)
                                else Color.White.copy(alpha = 0.14f)
                            )
                            .border(0.6.dp, ObsidianHairline, CircleShape)
                            .clickable(
                                interactionSource = expandInteraction,
                                indication = androidx.compose.material3.ripple(bounded = true),
                                onClick = { showQuickActions = !showQuickActions },
                            )
                            .testTag("now_playing_expand_actions"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowUp,
                            contentDescription = "Quick actions",
                            tint = Color.White,
                            modifier = Modifier
                                .size(22.dp)
                                .rotate(chevronRot),
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Sleek Seekbar (isolated from full-screen recomposition on 500ms position ticks)
                NowPlayingSeekSection(
                    durationMs = playbackState.durationMs,
                    fallbackPositionMs = playbackState.positionMs,
                    positionMsFlow = positionMsFlow,
                    onSeekTo = onSeekTo,
                )

                Spacer(Modifier.height(16.dp))

                // Bold centered transport buttons matching Mochy Now Playing screenshot
                val prevInteraction = remember { MutableInteractionSource() }
                val playInteraction = remember { MutableInteractionSource() }
                val nextInteraction = remember { MutableInteractionSource() }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onSkipPrevious,
                        interactionSource = prevInteraction,
                        modifier = Modifier
                            .pressScale(prevInteraction, pressedScale = 0.90f, reducedMotion = effectiveReducedMotion)
                            .size(56.dp)
                            .testTag("now_playing_previous"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FastRewind,
                            contentDescription = "Previous track",
                            tint = Color.White,
                            modifier = Modifier.size(44.dp),
                        )
                    }

                    IconButton(
                        onClick = onTogglePlayPause,
                        interactionSource = playInteraction,
                        modifier = Modifier
                            .pressScale(playInteraction, pressedScale = 0.88f, reducedMotion = effectiveReducedMotion)
                            .size(68.dp)
                            .testTag("now_playing_play_pause"),
                    ) {
                        if (playbackState.isBuffering) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(34.dp),
                            )
                        } else {
                            AnimatedContent(
                                targetState = playbackState.isPlaying,
                                transitionSpec = {
                                    if (effectiveReducedMotion) {
                                        fadeIn(tween(80)) togetherWith fadeOut(tween(60))
                                    } else {
                                        (fadeIn(tween(140)) + scaleIn(tween(160), initialScale = 0.82f)) togetherWith
                                            (fadeOut(tween(100)) + scaleOut(tween(100), targetScale = 0.82f))
                                    }
                                },
                                label = "now_playing_play_icon",
                            ) { playing ->
                                Icon(
                                    imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playing) "Pause" else "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(52.dp),
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onSkipNext,
                        interactionSource = nextInteraction,
                        modifier = Modifier
                            .pressScale(nextInteraction, pressedScale = 0.90f, reducedMotion = effectiveReducedMotion)
                            .size(56.dp)
                            .testTag("now_playing_next"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FastForward,
                            contentDescription = "Next track",
                            tint = Color.White,
                            modifier = Modifier.size(44.dp),
                        )
                    }
                }

                Spacer(Modifier.height(22.dp))

                // Bottom Peeking Synced Lyric Pill (isolated from outer sheet recompositions)
                NowPlayingPeekingLyricPill(
                    activeTab = activeTab,
                    isLyricsLoading = isLyricsLoading,
                    lyricsResult = lyricsResult,
                    fallbackPositionMs = playbackState.positionMs,
                    positionMsFlow = positionMsFlow,
                    reducedMotion = effectiveReducedMotion,
                    onToggleLyrics = {
                        activeTab = if (activeTab == NowPlayingTab.LYRICS) NowPlayingTab.ARTWORK else NowPlayingTab.LYRICS
                    },
                )
            }
        }
    }

    if (showSleepTimerSheet) {
        SleepTimerModalSheet(
            remainingMs = playbackState.sleepTimerRemainingMs,
            endOfTrack = playbackState.sleepTimerEndOfTrack,
            onDismiss = { showSleepTimerSheet = false },
            onSelectMinutes = { mins ->
                onSetSleepTimerMinutes(mins)
                showSleepTimerSheet = false
            },
            onSelectEndOfTrack = {
                onSetSleepTimerEndOfTrack()
                showSleepTimerSheet = false
            },
            onCancelTimer = {
                onCancelSleepTimer()
                showSleepTimerSheet = false
            },
        )
    }
}

@Composable
private fun ExpandedActionPill(
    label: String,
    icon: ImageVector,
    highlighted: Boolean = false,
    tag: String? = null,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .clickable(onClick = onClick)
            .let { if (tag != null) it.testTag(tag) else it },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = if (highlighted) Color(0xFFFFD66B) else Color.White,
        )
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(if (highlighted) Color.White else Color.White.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (highlighted) Color(0xFF0A0A0C) else Color.White,
                modifier = Modifier.size(21.dp),
            )
        }
    }
}

@Composable
private fun NowPlayingTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) Color.White else Color.Transparent,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = if (selected) Color(0xFF0A0A0C) else Color.White.copy(alpha = 0.78f),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun NowPlayingSeekSection(
    durationMs: Long,
    fallbackPositionMs: Long,
    positionMsFlow: StateFlow<Long>?,
    onSeekTo: (Long) -> Unit,
) {
    val currentPositionMs by if (positionMsFlow != null) {
        positionMsFlow.collectAsStateWithLifecycle()
    } else {
        rememberUpdatedState(fallbackPositionMs)
    }
    val duration = durationMs.coerceAtLeast(1L)
    var isDragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val sliderValue = if (isDragging) dragValue else (currentPositionMs.toFloat() / duration).coerceIn(0f, 1f)

    Slider(
        value = sliderValue,
        onValueChange = {
            isDragging = true
            dragValue = it
        },
        onValueChangeFinished = {
            isDragging = false
            onSeekTo((dragValue * duration).toLong())
        },
        colors = SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = Color.White,
            inactiveTrackColor = Color.White.copy(alpha = 0.22f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("now_playing_seekbar"),
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        val shownPos = if (isDragging) (dragValue * duration).toLong() else currentPositionMs
        Text(
            text = formatDurationMs(shownPos),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
            color = Color.White.copy(alpha = 0.70f),
        )
        Text(
            text = formatDurationMs(durationMs),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
            color = Color.White.copy(alpha = 0.70f),
        )
    }
}

@Composable
private fun NowPlayingPeekingLyricPill(
    activeTab: NowPlayingTab,
    isLyricsLoading: Boolean,
    lyricsResult: LyricsResult?,
    fallbackPositionMs: Long,
    positionMsFlow: StateFlow<Long>?,
    reducedMotion: Boolean,
    onToggleLyrics: () -> Unit,
) {
    val currentPositionMs by if (positionMsFlow != null && lyricsResult?.isSynced == true && activeTab != NowPlayingTab.LYRICS) {
        positionMsFlow.collectAsStateWithLifecycle()
    } else {
        rememberUpdatedState(fallbackPositionMs)
    }
    val activeLyricLine = remember(lyricsResult, currentPositionMs) {
        if (lyricsResult == null || lyricsResult.isUnavailable || lyricsResult.lines.isEmpty()) null
        else if (lyricsResult.isSynced) {
            lyricsResult.lines.lastOrNull { (it.timestampMs ?: Long.MAX_VALUE) <= currentPositionMs + 250L }?.text
                ?: lyricsResult.lines.firstOrNull()?.text
        } else {
            lyricsResult.lines.firstOrNull()?.text
        }
    }
    val lyricPillInteraction = remember { MutableInteractionSource() }
    Surface(
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 12.dp, bottomEnd = 12.dp),
        color = Color.White.copy(alpha = 0.08f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .pressScale(lyricPillInteraction, pressedScale = 0.98f, reducedMotion = reducedMotion)
            .border(
                0.6.dp,
                Color.White.copy(alpha = 0.12f),
                RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 12.dp, bottomEnd = 12.dp),
            )
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 12.dp, bottomEnd = 12.dp))
            .clickable(
                interactionSource = lyricPillInteraction,
                indication = androidx.compose.material3.ripple(),
                onClick = onToggleLyrics,
            )
            .testTag("now_playing_lyric_pill"),
    ) {
        AnimatedContent(
            targetState = when {
                activeTab == NowPlayingTab.LYRICS -> "Tap to return to cover art"
                isLyricsLoading -> "Loading synced lyrics..."
                !activeLyricLine.isNullOrBlank() -> activeLyricLine
                else -> "Lyrics · Tap to view"
            },
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
            label = "peeking_lyric",
        ) { line ->
            Text(
                text = line,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White.copy(alpha = 0.86f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 15.dp),
            )
        }
    }
}

@Composable
private fun SyncedLyricsPanel(
    lyricsResult: LyricsResult?,
    isLoading: Boolean,
    fallbackPositionMs: Long,
    positionMsFlow: StateFlow<Long>?,
    reducedMotion: Boolean,
    enableBlur: Boolean,
    autoScroll: Boolean,
    onSeekTo: (Long) -> Unit,
) {
    val currentPositionMs by if (positionMsFlow != null) {
        positionMsFlow.collectAsStateWithLifecycle()
    } else {
        rememberUpdatedState(fallbackPositionMs)
    }
    if (isLoading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Color.White)
        }
        return
    }
    if (lyricsResult == null || lyricsResult.isUnavailable || lyricsResult.lines.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Rounded.Lyrics,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.65f),
                modifier = Modifier.size(38.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = lyricsResult?.errorMessage ?: "Lyrics are not available for this track.",
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = 0.75f),
                textAlign = TextAlign.Center,
            )
        }
        return
    }

    val lines = lyricsResult.lines
    val activeIndex = remember(lines, currentPositionMs, lyricsResult.isSynced) {
        if (!lyricsResult.isSynced) -1
        else lines.indexOfLast { (it.timestampMs ?: Long.MAX_VALUE) <= currentPositionMs + 250L }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(activeIndex, autoScroll) {
        if (autoScroll && lyricsResult.isSynced && activeIndex >= 0) {
            val target = (activeIndex - 2).coerceAtLeast(0)
            if (reducedMotion) listState.scrollToItem(target) else listState.animateScrollToItem(target)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = if (lyricsResult.isSynced) "Synced via ${lyricsResult.providerName} · Tap any line to seek" else "Lyrics via ${lyricsResult.providerName}",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.65f),
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        Spacer(Modifier.height(8.dp))
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            itemsIndexed(lines, key = { idx, line -> "${idx}_${line.timestampMs}" }) { index, line ->
                val isActive = !lyricsResult.isSynced || index == activeIndex
                val blurModifier = if (!isActive && enableBlur && !reducedMotion && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Modifier.blur(1.4.dp)
                } else {
                    Modifier
                }
                Text(
                    text = line.text,
                    style = if (index == activeIndex) {
                        MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                    } else {
                        MaterialTheme.typography.titleLarge
                    },
                    color = if (index == activeIndex) Color.White else Color.White.copy(alpha = 0.45f),
                    textAlign = TextAlign.Start,
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (isActive) 1f else 0.48f)
                        .then(blurModifier)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = line.timestampMs != null) {
                            line.timestampMs?.let(onSeekTo)
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun InteractiveQueuePanel(
    playbackState: PlaybackUiState,
    autoplayEnabled: Boolean,
    onJumpToIndex: (Int) -> Unit,
    onMoveItem: (Int, Int) -> Unit,
    onRemoveItem: (Int) -> Unit,
    onClearQueue: () -> Unit,
    onToggleAutoplay: (Boolean) -> Unit,
    onPlayRecommended: (Track) -> Unit,
    onAddRecommended: (Track) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "q_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Up Next", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = Color.White)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Autoplay", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.72f))
                    Spacer(Modifier.width(6.dp))
                    Switch(checked = autoplayEnabled, onCheckedChange = onToggleAutoplay)
                    Spacer(Modifier.width(4.dp))
                    if (playbackState.queue.isNotEmpty()) {
                        TextButton(
                            onClick = onClearQueue,
                            modifier = Modifier.testTag("now_playing_clear_queue"),
                        ) {
                            Text("Clear", color = Color.White)
                        }
                    }
                }
            }
        }

        itemsIndexed(playbackState.queue, key = { idx, t -> "q_${t.id}_$idx" }) { index, item ->
            val isCurrent = index == playbackState.currentIndex
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isCurrent) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.06f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onJumpToIndex(index) },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TrackArtwork(item.artworkUrl, item.title, size = 42.dp, cornerRadius = 8.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = item.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.70f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (!isCurrent) {
                        if (index > 0) {
                            IconButton(
                                onClick = { onMoveItem(index, index - 1) },
                                modifier = Modifier.minimumInteractiveComponentSize().size(32.dp),
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                        if (index < playbackState.queue.lastIndex) {
                            IconButton(
                                onClick = { onMoveItem(index, index + 1) },
                                modifier = Modifier.minimumInteractiveComponentSize().size(32.dp),
                            ) {
                                Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                        IconButton(
                            onClick = { onRemoveItem(index) },
                            modifier = Modifier.minimumInteractiveComponentSize().size(32.dp),
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Remove from queue", tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        if (playbackState.recommendedNext.isNotEmpty()) {
            item(key = "rec_next_header") {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Recommended Next",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                )
            }
            itemsIndexed(playbackState.recommendedNext, key = { _, t -> "rec_${t.id}" }) { _, rec ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onPlayRecommended(rec) }
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TrackArtwork(rec.artworkUrl, rec.title, size = 42.dp, cornerRadius = 8.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(rec.title, style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(rec.artist, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.68f))
                    }
                    IconButton(onClick = { onAddRecommended(rec) }) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add to queue", tint = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun VinylDiscArtwork(
    artworkUrl: String?,
    title: String,
    isPlaying: Boolean,
    reducedMotion: Boolean,
    accentColor: Color,
) {
    val transition = rememberInfiniteTransition(label = "vinyl_spin")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "vinyl_angle",
    )
    val rotation = if (isPlaying && !reducedMotion) angle else 0f

    Box(
        modifier = Modifier
            .size(292.dp)
            .rotate(rotation),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(color = Color(0xFF111115))
            val rings = listOf(0.95f, 0.86f, 0.77f, 0.68f, 0.59f)
            rings.forEach { ratio ->
                drawCircle(
                    color = Color.White.copy(alpha = 0.08f),
                    radius = (size.minDimension / 2f) * ratio,
                    style = Stroke(width = 1.5f),
                )
            }
            drawCircle(
                color = accentColor.copy(alpha = 0.45f),
                radius = (size.minDimension / 2f) * 0.98f,
                style = Stroke(width = 3f),
            )
        }
        TrackArtwork(
            artworkUrl = artworkUrl,
            contentDescription = title,
            size = 148.dp,
            cornerRadius = 74.dp,
        )
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(Color(0xFF0A0A0E))
                .border(2.dp, Color.White.copy(alpha = 0.75f), CircleShape),
        )
    }
}

@Composable
private fun BedsideClockArtwork(
    track: Track,
    accentColor: Color,
) {
    var timeString by remember {
        mutableStateOf(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()))
    }
    LaunchedEffect(Unit) {
        while (true) {
            timeString = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            delay(15_000L)
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = timeString,
            style = MaterialTheme.typography.displayLarge.copy(
                fontSize = 68.sp,
                fontWeight = FontWeight.Light,
            ),
            color = accentColor.copy(alpha = 0.9f),
        )
        Spacer(Modifier.height(14.dp))
        TrackArtwork(
            artworkUrl = track.artworkUrl,
            contentDescription = track.title,
            size = 112.dp,
            cornerRadius = 18.dp,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "BEDSIDE MODE",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.6f),
        )
    }
}
