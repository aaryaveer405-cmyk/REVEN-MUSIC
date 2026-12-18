package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.domain.model.PlaybackUiState
import com.example.domain.model.Track
import com.example.ui.performance.LocalPerformanceConfig
import com.example.ui.theme.ObsidianHairline
import com.example.ui.theme.ObsidianSurfaceGlass
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs

fun Modifier.pressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.965f,
    reducedMotion: Boolean = false,
): Modifier = composed {
    if (reducedMotion) return@composed this
    val isPressed by interactionSource.collectIsPressedAsState()
    val scaleState = animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = 0.78f,
            stiffness = 460f,
        ),
        label = "press_scale",
    )
    this.graphicsLayer {
        val scale = scaleState.value
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun RevenLogoMark(
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
) {
    Image(
        painter = painterResource(id = R.drawable.ic_reven_logo_src_1796719731714),
        contentDescription = "REVEN logo",
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.24f)),
    )
}

@Composable
fun TrackArtwork(
    artworkUrl: String?,
    contentDescription: String,
    size: Dp = 52.dp,
    cornerRadius: Dp = 10.dp,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val perfConfig = LocalPerformanceConfig.current
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        if (artworkUrl.isNullOrBlank()) {
            Image(
                painter = painterResource(id = R.drawable.img_cover_fallback_1796719733351),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(artworkUrl)
                    .size(perfConfig.decodeThumbnailMaxPx)
                    .allowRgb565(perfConfig.useRgb565Decoding)
                    .crossfade(if (perfConfig.reducedTransitions) 0 else 180)
                    .error(R.drawable.img_cover_fallback_1796719733351)
                    .placeholder(R.drawable.img_cover_fallback_1796719733351)
                    .build(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
fun RevenTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("top_bar_back"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Navigate back",
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
        } else {
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
fun TrackRowItem(
    track: Track,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    onLikeClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val perfConfig = LocalPerformanceConfig.current
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .pressScale(interactionSource, pressedScale = 0.985f, reducedMotion = perfConfig.reducedTransitions)
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (isCurrent) MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.45f)
                else Color.Transparent,
            )
            .clickable(interactionSource = interactionSource, indication = androidx.compose.material3.ripple(), onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp)
            .testTag("track_row_${track.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            TrackArtwork(
                artworkUrl = track.artworkUrl,
                contentDescription = "${track.title} artwork",
                size = 52.dp,
                cornerRadius = 10.dp,
            )
            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.52f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Playing" else "Paused",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                ),
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (track.isDownloaded) {
                    Icon(
                        imageVector = Icons.Rounded.DownloadDone,
                        contentDescription = "Downloaded offline",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(14.dp)
                            .padding(end = 3.dp),
                    )
                    Spacer(Modifier.width(3.dp))
                }
                Text(
                    text = buildString {
                        append(track.artist)
                        if (track.durationMs > 0L) {
                            append(" · ")
                            append(formatDurationMs(track.durationMs))
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onLikeClick != null) {
            IconButton(
                onClick = onLikeClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("like_track_${track.id}"),
            ) {
                Icon(
                    imageVector = if (track.isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (track.isLiked) "Remove from favourites" else "Add to favourites",
                    tint = if (track.isLiked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        IconButton(
            onClick = onMoreClick,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("more_track_${track.id}"),
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "Song options for ${track.title}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun FloatingMiniPlayer(
    playbackState: PlaybackUiState,
    isDismissed: Boolean = false,
    onDismiss: () -> Unit = {},
    onExpandPlayer: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onOpenQueue: () -> Unit,
    onSkipNext: () -> Unit = {},
    onSkipPrevious: () -> Unit = {},
    modifier: Modifier = Modifier,
    positionMsFlow: StateFlow<Long>? = null,
) {
    val track = playbackState.currentTrack
    val perfConfig = LocalPerformanceConfig.current
    val dynamicAccent = rememberArtworkAccentColor(
        artworkUrl = track?.artworkUrl,
        fallbackColor = MaterialTheme.colorScheme.primary,
    )
    AnimatedVisibility(
        visible = track != null && !isDismissed,
        enter = if (perfConfig.reducedTransitions) fadeIn(tween(90))
        else fadeIn(tween(200)) + slideInVertically(tween(240)) { it / 2 },
        exit = if (perfConfig.reducedTransitions) fadeOut(tween(80))
        else fadeOut(tween(170)) + slideOutVertically(tween(200)) { it / 2 },
        modifier = modifier,
    ) {
        if (track != null) {
            var rawDragX by remember(track.id) { mutableFloatStateOf(0f) }
            var rawDragY by remember(track.id) { mutableFloatStateOf(0f) }
            var isDragging by remember(track.id) { mutableStateOf(false) }

            val animDragX by animateFloatAsState(
                targetValue = rawDragX,
                animationSpec = if (isDragging || perfConfig.reducedTransitions) tween(0)
                else spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
                label = "mini_drag_x",
            )
            val animDragY by animateFloatAsState(
                targetValue = rawDragY,
                animationSpec = if (isDragging || perfConfig.reducedTransitions) tween(0)
                else spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
                label = "mini_drag_y",
            )
            val displayDragX = if (isDragging) rawDragX else animDragX
            val displayDragY = if (isDragging) rawDragY else animDragY
            val interactionSource = remember { MutableInteractionSource() }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = ObsidianSurfaceGlass.copy(alpha = 0.95f),
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
                    .pressScale(interactionSource, pressedScale = 0.985f, reducedMotion = perfConfig.reducedTransitions)
                    .graphicsLayer {
                        translationX = displayDragX
                        translationY = displayDragY
                        alpha = when {
                            displayDragY > 0f -> (1f - (displayDragY / 180f)).coerceIn(0.35f, 1f)
                            displayDragY < 0f -> (1f - (abs(displayDragY) / 260f)).coerceIn(0.75f, 1f)
                            else -> 1f
                        }
                    }
                    .border(
                        width = 0.6.dp,
                        color = ObsidianHairline,
                        shape = RoundedCornerShape(18.dp),
                    )
                    .clip(RoundedCornerShape(18.dp))
                    .pointerInput(track.id) {
                        val expandThresholdPx = 26.dp.toPx()
                        val dismissThresholdPx = 28.dp.toPx()
                        val skipThresholdPx = 56.dp.toPx()
                        val axisSlopPx = 6.dp.toPx()
                        val maxHorizPx = 110.dp.toPx()
                        val maxUpPx = 72.dp.toPx()
                        val maxDownPx = 96.dp.toPx()
                        detectDragGestures(
                            onDragStart = { isDragging = true },
                            onDragEnd = {
                                isDragging = false
                                when {
                                    rawDragY < -expandThresholdPx && abs(rawDragY) >= abs(rawDragX) -> onExpandPlayer()
                                    rawDragY > dismissThresholdPx && abs(rawDragY) >= abs(rawDragX) -> onDismiss()
                                    rawDragX < -skipThresholdPx -> onSkipNext()
                                    rawDragX > skipThresholdPx -> onSkipPrevious()
                                }
                                rawDragX = 0f
                                rawDragY = 0f
                            },
                            onDragCancel = {
                                isDragging = false
                                rawDragX = 0f
                                rawDragY = 0f
                            },
                            onDrag = { _, dragAmount ->
                                if (abs(rawDragY) < axisSlopPx && abs(dragAmount.x) > abs(dragAmount.y)) {
                                    rawDragX = (rawDragX + dragAmount.x).coerceIn(-maxHorizPx, maxHorizPx)
                                } else if (abs(rawDragX) < axisSlopPx) {
                                    rawDragY = (rawDragY + dragAmount.y).coerceIn(-maxUpPx, maxDownPx)
                                }
                            },
                        )
                    }
                    .clickable(
                        interactionSource = interactionSource,
                        indication = androidx.compose.material3.ripple(),
                        onClick = onExpandPlayer,
                    )
                    .testTag("floating_mini_player"),
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AnimatedContent(
                            targetState = track,
                            transitionSpec = {
                                if (perfConfig.reducedTransitions) {
                                    fadeIn(tween(80)) togetherWith fadeOut(tween(70))
                                } else {
                                    (fadeIn(tween(200)) + slideInVertically(tween(200)) { it / 5 })
                                        .togetherWith(fadeOut(tween(150)) + slideOutVertically(tween(150)) { -it / 5 })
                                }
                            },
                            contentKey = { it.id },
                            label = "mini_player_track",
                            modifier = Modifier.weight(1f),
                        ) { displayedTrack ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TrackArtwork(
                                    artworkUrl = displayedTrack.artworkUrl,
                                    contentDescription = "${displayedTrack.title} artwork",
                                    size = 44.dp,
                                    cornerRadius = 10.dp,
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = displayedTrack.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = displayedTrack.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = onTogglePlayPause,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("mini_player_play_pause"),
                        ) {
                            if (playbackState.isBuffering) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        }
                        IconButton(
                            onClick = onSkipNext,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("mini_player_next"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = "Next track",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("mini_player_dismiss"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss mini player",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    MiniPlayerProgressBar(
                        durationMs = playbackState.durationMs,
                        fallbackPositionMs = playbackState.positionMs,
                        positionMsFlow = positionMsFlow,
                        accentColor = dynamicAccent,
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniPlayerProgressBar(
    durationMs: Long,
    fallbackPositionMs: Long,
    positionMsFlow: StateFlow<Long>?,
    accentColor: Color,
) {
    val positionMs by if (positionMsFlow != null) {
        positionMsFlow.collectAsStateWithLifecycle()
    } else {
        rememberUpdatedState(fallbackPositionMs)
    }
    val progress = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else 0f
    LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier
            .fillMaxWidth()
            .height(2.dp),
        color = accentColor,
        trackColor = Color.White.copy(alpha = 0.06f),
    )
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    showChevron: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onAction != null) {
                    Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable(onClick = onAction)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (showChevron || (onAction != null && actionLabel.isNullOrBlank())) {
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
fun UpiQrCodeImage(
    upiUri: String,
    sizeDp: Dp = 210.dp,
    modifier: Modifier = Modifier,
) {
    val bitmap = remember(upiUri) { generateQrBitmap(upiUri, 512) }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color.White,
        modifier = modifier.padding(4.dp),
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "UPI Payment QR Code",
                modifier = Modifier
                    .padding(14.dp)
                    .size(sizeDp),
            )
        }
    }
}

fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
    return runCatching {
        val hints = mapOf(EncodeHintType.MARGIN to 1)
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val pixels = IntArray(sizePx * sizePx)
        for (y in 0 until sizePx) {
            val offset = y * sizePx
            for (x in 0 until sizePx) {
                pixels[offset + x] = if (matrix.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
            }
        }
        Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
        }
    }.getOrNull()
}

fun buildUpiUri(upiId: String, payeeName: String, amountInr: Int? = null, note: String = "Support REVEN"): String {
    return buildString {
        append("upi://pay?pa=").append(upiId)
        append("&pn=").append(android.net.Uri.encode(payeeName))
        append("&cu=INR")
        append("&tn=").append(android.net.Uri.encode(note))
        if (amountInr != null && amountInr > 0) {
            append("&am=").append(amountInr)
        }
    }
}

fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}

@Composable
fun AmbientGradientBackdrop(
    accentColor: Color = MaterialTheme.colorScheme.primary,
    reducedMotion: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val topAlpha = if (reducedMotion) 0.14f else 0.24f
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        accentColor.copy(alpha = topAlpha),
                        MaterialTheme.colorScheme.background.copy(alpha = 0.92f),
                        MaterialTheme.colorScheme.background,
                    ),
                )
            ),
    )
}
