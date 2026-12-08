package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.domain.model.WrappedSummary
import com.example.ui.components.RevenLogoMark
import com.example.ui.components.TrackArtwork
import java.io.File
import java.io.FileOutputStream

@Composable
fun WrappedScreen(
    monthlySummary: WrappedSummary,
    yearlySummary: WrappedSummary,
    initialYearly: Boolean,
    reducedMotion: Boolean,
    onClose: () -> Unit,
) {
    var showYearly by remember(initialYearly) { mutableStateOf(initialYearly) }
    val active = if (showYearly) yearlySummary else monthlySummary
    val context = LocalContext.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .testTag("wrapped_screen"),
    ) {
        if (!active.isEligible) {
            val remaining = (active.requiredUniqueSongs - active.uniqueSongsCount).coerceAtLeast(1)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(28.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                RevenLogoMark(size = 64.dp)
                Spacer(Modifier.height(20.dp))
                Text(
                    text = "REVEN Wrapped",
                    style = MaterialTheme.typography.headlineLarge,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Listen to $remaining more unique songs to discover your Wrapped.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("wrapped_not_ready_text"),
                )
                Spacer(Modifier.height(24.dp))
                Button(onClick = onClose) { Text("Keep Listening") }
            }
            return@Box
        }

        val slides = remember(active) { buildSlideIndices(active) }
        val pagerState = rememberPagerState(pageCount = { slides.size })

        val slideGradients = listOf(
            listOf(Color(0xFF3A0F1B), Color(0xFF0A0A0E)),
            listOf(Color(0xFF1A1436), Color(0xFF070709)),
            listOf(Color(0xFF2E1A0E), Color(0xFF08080C)),
            listOf(Color(0xFF0F2B28), Color(0xFF070709)),
            listOf(Color(0xFF331126), Color(0xFF09090D)),
            listOf(Color(0xFF1F1F2E), Color(0xFF070709)),
        )
        val gradient = slideGradients[pagerState.currentPage % slideGradients.size]

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(gradient)),
        )

        Column(modifier = Modifier.fillMaxSize()) {
            // Story progress indicators + period switcher
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                repeat(slides.size) { idx ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(3.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (idx <= pagerState.currentPage) Color.White else Color.White.copy(alpha = 0.25f)
                            ),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.1f))
                        .padding(3.dp),
                ) {
                    PeriodPill("Monthly", !showYearly) { showYearly = false }
                    PeriodPill("Year", showYearly) { showYearly = true }
                }
                Row {
                    IconButton(
                        onClick = { shareWrappedSummaryCard(context, active) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("wrapped_share_button"),
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share Wrapped card", tint = Color.White)
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("wrapped_close_button"),
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close Wrapped", tint = Color.White)
                    }
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f),
            ) { page ->
                WrappedSlideContent(
                    slideType = slides[page],
                    summary = active,
                    reducedMotion = reducedMotion,
                )
            }

            Text(
                text = "Swipe left or right · ${active.periodLabel}",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.65f),
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 18.dp),
            )
        }
    }
}

private enum class WrappedSlideType {
    INTRO,
    TOTAL_MINUTES,
    TOP_ARTIST,
    TOP_SONGS,
    TOP_GENRES,
    PERSONALITY_AND_MILESTONES,
}

private fun buildSlideIndices(summary: WrappedSummary): List<WrappedSlideType> {
    return listOf(
        WrappedSlideType.INTRO,
        WrappedSlideType.TOTAL_MINUTES,
        WrappedSlideType.TOP_ARTIST,
        WrappedSlideType.TOP_SONGS,
        WrappedSlideType.TOP_GENRES,
        WrappedSlideType.PERSONALITY_AND_MILESTONES,
    )
}

@Composable
private fun PeriodPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) Color.White else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = if (selected) Color.Black else Color.White,
        )
    }
}

@Composable
private fun WrappedSlideContent(
    slideType: WrappedSlideType,
    summary: WrappedSummary,
    reducedMotion: Boolean,
) {
    val stats = summary.stats
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 26.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (slideType) {
            WrappedSlideType.INTRO -> {
                RevenLogoMark(size = 74.dp)
                Spacer(Modifier.height(22.dp))
                Text(
                    text = summary.periodLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (summary.isMonthly) "Your Month in Sound" else "Your Year in Music",
                    style = MaterialTheme.typography.displayMedium,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "${stats.totalPlays} real listening sessions · ${stats.uniqueSongsCount} unique tracks",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.8f),
                    textAlign = TextAlign.Center,
                )
            }
            WrappedSlideType.TOTAL_MINUTES -> {
                val targetMinutes = (stats.totalListeningMs / 60_000L).toInt().coerceAtLeast(1)
                val animatedMinutes by animateIntAsState(
                    targetValue = targetMinutes,
                    animationSpec = tween(if (reducedMotion) 150 else 950),
                    label = "minutes_counter",
                )
                Text(
                    text = "LISTENING TIME",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "$animatedMinutes",
                    style = MaterialTheme.typography.displayLarge,
                    color = Color.White,
                )
                Text(
                    text = "minutes of pure audio",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White.copy(alpha = 0.85f),
                )
                if (!stats.topAlbum.isNullOrBlank()) {
                    Spacer(Modifier.height(26.dp))
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White.copy(alpha = 0.08f),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text("MOST PLAYED ALBUM", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                            Spacer(Modifier.height(4.dp))
                            Text(stats.topAlbum, style = MaterialTheme.typography.titleLarge, color = Color.White, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
            WrappedSlideType.TOP_ARTIST -> {
                val topArtist = stats.topArtists.firstOrNull()
                Text("YOUR #1 ARTIST", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(18.dp))
                if (topArtist != null) {
                    TrackArtwork(topArtist.artworkUrl, topArtist.artist, size = 156.dp, cornerRadius = 78.dp)
                    Spacer(Modifier.height(18.dp))
                    Text(topArtist.artist, style = MaterialTheme.typography.displayMedium, color = Color.White, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${topArtist.playCount} plays · ${(topArtist.listeningMs / 60_000L).coerceAtLeast(1)} mins",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.75f),
                    )
                }
                if (stats.topArtists.size > 1) {
                    Spacer(Modifier.height(22.dp))
                    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        stats.topArtists.forEachIndexed { idx, art ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("${idx + 1}. ${art.artist}", style = MaterialTheme.typography.titleMedium, color = Color.White)
                                Text("${art.playCount} plays", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.7f))
                            }
                        }
                    }
                }
            }
            WrappedSlideType.TOP_SONGS -> {
                val limit = if (summary.isMonthly) 5 else 10
                val list = stats.topSongs.take(limit)
                Text("TOP $limit SONGS", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(14.dp))
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    list.forEachIndexed { idx, stat ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${idx + 1}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.width(26.dp),
                            )
                            TrackArtwork(stat.track.artworkUrl, stat.track.title, size = 38.dp, cornerRadius = 8.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stat.track.title, style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(stat.track.artist, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text("${stat.playCount}x", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f))
                        }
                    }
                }
            }
            WrappedSlideType.TOP_GENRES -> {
                Text("YOUR SONIC PALETTE", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(18.dp))
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    stats.topGenres.forEachIndexed { idx, genre ->
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("${idx + 1}. ${genre.genre}", style = MaterialTheme.typography.titleLarge, color = Color.White)
                                Text("${genre.sharePercent}%", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                            }
                            Spacer(Modifier.height(5.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White.copy(alpha = 0.14f)),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(genre.sharePercent / 100f)
                                        .height(7.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(MaterialTheme.colorScheme.primary),
                                )
                            }
                        }
                    }
                }
            }
            WrappedSlideType.PERSONALITY_AND_MILESTONES -> {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(44.dp))
                Spacer(Modifier.height(14.dp))
                Text("LISTENING PERSONALITY", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(8.dp))
                Text(stats.personalityTitle, style = MaterialTheme.typography.displayMedium, color = Color.White, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text(stats.personalitySubtitle, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.85f), textAlign = TextAlign.Center)
                Spacer(Modifier.height(20.dp))
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    summary.milestones.forEach { m ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.08f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "• $m",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun shareWrappedSummaryCard(context: Context, summary: WrappedSummary) {
    val width = 1080
    val height = 1350
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val bgPaint = Paint().apply {
        shader = LinearGradient(
            0f, 0f, width.toFloat(), height.toFloat(),
            intArrayOf(0xFF2D0B16.toInt(), 0xFF0A0A0E.toInt(), 0xFF14141D.toInt()),
            null,
            Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textSize = 68f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFF2E54.toInt()
        textSize = 38f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFD0D0DC.toInt()
        textSize = 40f
    }

    canvas.drawText("REVEN WRAPPED", 80f, 130f, accentPaint)
    canvas.drawText(summary.periodLabel, 80f, 220f, titlePaint)
    val mins = (summary.stats.totalListeningMs / 60_000L).coerceAtLeast(0L)
    canvas.drawText("$mins minutes · ${summary.stats.uniqueSongsCount} unique tracks", 80f, 300f, bodyPaint)
    canvas.drawText("Personality: ${summary.stats.personalityTitle}", 80f, 380f, accentPaint)

    var y = 490f
    canvas.drawText("Top Artists", 80f, y, titlePaint.apply { textSize = 46f })
    y += 64f
    summary.stats.topArtists.take(3).forEachIndexed { idx, a ->
        canvas.drawText("${idx + 1}. ${a.artist} (${a.playCount} plays)", 80f, y, bodyPaint)
        y += 56f
    }

    y += 40f
    canvas.drawText("Top Songs", 80f, y, titlePaint)
    y += 64f
    summary.stats.topSongs.take(5).forEachIndexed { idx, s ->
        canvas.drawText("${idx + 1}. ${s.track.title} — ${s.track.artist}", 80f, y, bodyPaint)
        y += 54f
    }

    val sharedDir = File(context.cacheDir, "shared").apply { mkdirs() }
    val outFile = File(sharedDir, "reven_wrapped_${System.currentTimeMillis()}.png")
    FileOutputStream(outFile).use { bitmap.compress(Bitmap.CompressFormat.PNG, 95, it) }

    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, "My ${summary.periodLabel} on REVEN (${summary.stats.personalityTitle})")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(shareIntent, "Share REVEN Wrapped"))
}
