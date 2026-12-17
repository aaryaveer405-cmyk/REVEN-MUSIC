package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.RevenConfig
import com.example.data.remote.SpotifyLibraryStatus
import com.example.data.remote.SpotifySessionState
import com.example.domain.model.AudioQuality
import com.example.domain.model.FontPreference
import com.example.domain.model.PerformanceProfile
import com.example.domain.model.PlaybackSettings
import com.example.domain.model.PlaybackUiState
import com.example.domain.model.PlayerStyle
import com.example.domain.model.ThemePreference
import com.example.domain.model.UpdateReleaseInfo
import com.example.ui.components.RevenTopBar
import com.example.ui.components.pressScale
import com.example.ui.performance.DeviceCapabilities
import com.example.ui.performance.LocalPerformanceConfig
import com.example.ui.performance.ResolvedPerformanceConfig
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianHairline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: PlaybackSettings,
    playbackState: PlaybackUiState,
    uniqueSongsCount: Int,
    storageUsedBytes: Long,
    availableUpdate: UpdateReleaseInfo?,
    updateCheckMessage: String?,
    deviceCapabilities: DeviceCapabilities = DeviceCapabilities(),
    performanceConfig: ResolvedPerformanceConfig = ResolvedPerformanceConfig(),
    userAvatarUri: String? = null,
    spotifySession: SpotifySessionState = SpotifySessionState(),
    onOpenSpotifyImport: () -> Unit = {},
    onDisconnectSpotify: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    onClearImageCache: () -> Unit = {},
    onClearTempCache: () -> Unit = {},
    onBack: () -> Unit,
    onUpdateSettings: ((PlaybackSettings) -> PlaybackSettings) -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenDownloads: () -> Unit,
    onCheckUpdates: () -> Unit,
    onOpenUpdatePopup: () -> Unit,
    onOpenTerms: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenWrapped: () -> Unit,
) {
    val supportedQualities = playbackState.currentTrack?.supportedQualities
        ?: listOf(AudioQuality.DATA_SAVER, AudioQuality.STANDARD, AudioQuality.HIGH)
    val remainingWrapped = (RevenConfig.WRAPPED_REQUIRED_UNIQUE_SONGS - uniqueSongsCount).coerceAtLeast(0)
    val storageMb = String.format(Locale.US, "%.1f MB", storageUsedBytes / (1024f * 1024f))
    var settingsQuery by remember { mutableStateOf("") }
    var expandedSection by remember { mutableStateOf<String?>(null) }
    val normalized = settingsQuery.trim().lowercase()

    fun matchesQuery(vararg keywords: String): Boolean {
        if (normalized.isBlank()) return true
        return keywords.any { it.lowercase().contains(normalized) }
    }

    fun isSectionExpanded(key: String): Boolean {
        return normalized.isNotBlank() || expandedSection == key
    }

    fun toggleSection(key: String) {
        expandedSection = if (expandedSection == key) null else key
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack),
    ) {
        // Top header aligned with Mochy AMOLED clean hierarchy
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = ObsidianSurfaceElevated,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(38.dp)
                        .clip(CircleShape)
                        .border(0.6.dp, ObsidianHairline, CircleShape)
                        .clickable(onClick = onBack)
                        .testTag("top_bar_back"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Navigate back",
                            tint = Color.White,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = Color.White,
                )
            }
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(ObsidianSurfaceElevated)
                    .border(0.8.dp, ObsidianHairline, CircleShape)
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
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = "Open profile",
                        modifier = Modifier.size(18.dp),
                        tint = Color.White,
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("settings_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 150.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Live "Search settings" pill bar
            item(key = "set_search_bar") {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = ObsidianSurfaceElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .border(0.6.dp, ObsidianHairline, RoundedCornerShape(50)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = Color(0xFF8E8E93),
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (settingsQuery.isEmpty()) {
                                Text(
                                    text = "Search settings",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = Color(0xFF8E8E93),
                                )
                            }
                            BasicTextField(
                                value = settingsQuery,
                                onValueChange = { settingsQuery = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = Color.White,
                                ),
                                cursorBrush = SolidColor(Color.White),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_search_input"),
                            )
                        }
                        if (settingsQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { settingsQuery = "" },
                                modifier = Modifier.minimumInteractiveComponentSize().size(28.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear search",
                                    tint = Color(0xFF8E8E93),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Recommended for you card
            if (normalized.isBlank()) {
                item(key = "set_recommended") {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = ObsidianSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(0.7.dp, ObsidianHairline, RoundedCornerShape(22.dp)),
                    ) {
                        Column(modifier = Modifier.padding(top = 14.dp, bottom = 6.dp)) {
                            Text(
                                text = "Recommended for you",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color(0xFF9A9AA2),
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
                            )
                            RecommendedRow(
                                icon = Icons.Rounded.Headphones,
                                title = "Tune spatial audio & equalizer",
                                subtitle = "Settings > Audio Lab",
                                onClick = onOpenEqualizer,
                            )
                        }
                    }
                }

                // Clean Audio Lab pill row
                item(key = "set_audio_lab") {
                    val labInteraction = remember { MutableInteractionSource() }
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = ObsidianSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .pressScale(labInteraction, pressedScale = 0.98f, reducedMotion = settings.reducedMotion)
                            .border(0.7.dp, ObsidianHairline, RoundedCornerShape(22.dp))
                            .clip(RoundedCornerShape(22.dp))
                            .clickable(
                                interactionSource = labInteraction,
                                indication = androidx.compose.material3.ripple(),
                                onClick = onOpenEqualizer,
                            ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF212127)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Equalizer,
                                    contentDescription = "Audio Lab",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Audio Lab",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White,
                                )
                                if (settings.equalizerEnabled) {
                                    Text(
                                        text = "Equalizer active",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF9A9AA2),
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = Color(0xFF9A9AA2),
                            )
                        }
                    }
                }
            }

            // Playback (Crossfade, Smooth Fade, Gapless, Autoplay)
            if (matchesQuery("playback", "crossfade", "fade", "gapless", "autoplay")) {
                item(key = "set_playback") {
                    SettingsAccordionPill(
                        icon = Icons.Rounded.PlayCircleOutline,
                        title = "Playback",
                        expanded = isSectionExpanded("playback"),
                        reducedMotion = settings.reducedMotion,
                        onToggle = { toggleSection("playback") },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Crossfade Duration", style = MaterialTheme.typography.titleSmall, color = Color.White)
                            Text(
                                text = if (settings.crossfadeSeconds == 0) "Off" else "${settings.crossfadeSeconds}s",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                            )
                        }
                        Slider(
                            value = settings.crossfadeSeconds.toFloat(),
                            onValueChange = { v -> onUpdateSettings { it.copy(crossfadeSeconds = v.toInt()) } },
                            valueRange = 0f..12f,
                            steps = 11,
                            modifier = Modifier.testTag("settings_crossfade_slider"),
                        )
                        SettingsToggleRow(
                            title = "Smooth Fade on Play / Pause",
                            subtitle = "Gently ramps volume instead of abrupt cuts",
                            checked = settings.fadeOnPlayPause,
                            onCheckedChange = { c -> onUpdateSettings { it.copy(fadeOnPlayPause = c) } },
                        )
                        SettingsToggleRow(
                            title = "Gapless Queue Preloading",
                            subtitle = "Prepares next queue item in advance",
                            checked = settings.gaplessPlayback,
                            onCheckedChange = { c -> onUpdateSettings { it.copy(gaplessPlayback = c) } },
                        )
                        SettingsToggleRow(
                            title = "Autoplay Similar Tracks",
                            subtitle = "Continues playback when queue finishes",
                            checked = settings.autoplayEnabled,
                            onCheckedChange = { c -> onUpdateSettings { it.copy(autoplayEnabled = c) } },
                        )
                    }
                }
            }

            // Now playing (Layout & Synced Lyrics options)
            if (matchesQuery("now playing", "player", "style", "vinyl", "bedside", "layout", "lyrics", "scroll", "blur")) {
                item(key = "set_now_playing") {
                    SettingsAccordionPill(
                        icon = Icons.Rounded.Album,
                        title = "Now playing",
                        expanded = isSectionExpanded("now_playing"),
                        reducedMotion = settings.reducedMotion,
                        onToggle = { toggleSection("now_playing") },
                    ) {
                        Text("Now Playing Layout", style = MaterialTheme.typography.labelMedium, color = Color(0xFF9A9AA2))
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PlayerStyle.entries.forEach { ps ->
                                ChoiceChip(
                                    label = ps.label,
                                    selected = settings.playerStyle == ps,
                                    onClick = { onUpdateSettings { it.copy(playerStyle = ps) } },
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(color = ObsidianHairline)
                        Spacer(Modifier.height(8.dp))
                        SettingsToggleRow(
                            title = "Auto-scroll Synced Lyrics",
                            subtitle = "Follow active line automatically during playback",
                            checked = settings.lyricsAutoScroll,
                            switchModifier = Modifier.testTag("settings_lyrics_autoscroll"),
                            onCheckedChange = { c -> onUpdateSettings { it.copy(lyricsAutoScroll = c) } },
                        )
                        SettingsToggleRow(
                            title = "Blur Inactive Lyric Lines",
                            subtitle = "Focus spotlight on the current sung line",
                            checked = settings.lyricsBlurInactive,
                            switchModifier = Modifier.testTag("settings_lyrics_blur"),
                            onCheckedChange = { c -> onUpdateSettings { it.copy(lyricsBlurInactive = c) } },
                        )
                    }
                }
            }

            // App behaviour (Transitions & Update behaviour)
            if (matchesQuery("app behaviour", "behavior", "transitions", "animations", "notifications", "updates")) {
                item(key = "set_behaviour") {
                    SettingsAccordionPill(
                        icon = Icons.Rounded.Settings,
                        title = "App behaviour",
                        expanded = isSectionExpanded("behaviour"),
                        reducedMotion = settings.reducedMotion,
                        onToggle = { toggleSection("behaviour") },
                    ) {
                        SettingsToggleRow(
                            title = "Smooth Navigation Transitions",
                            subtitle = "Enable fluid tab & modal animations across screens",
                            checked = !settings.reducedMotion,
                            onCheckedChange = { smooth -> onUpdateSettings { it.copy(reducedMotion = !smooth) } },
                        )
                        SettingsToggleRow(
                            title = "Update Available Notifications",
                            subtitle = "Notify when a new GitHub Release is published",
                            checked = settings.updateNotificationsEnabled,
                            onCheckedChange = { c -> onUpdateSettings { it.copy(updateNotificationsEnabled = c) } },
                        )
                    }
                }
            }

            // Customisation (Theme, Fonts, Low-end mode)
            if (matchesQuery("customisation", "customization", "theme", "font", "reduced motion", "black", "amoled", "appearance")) {
                item(key = "set_customisation") {
                    SettingsAccordionPill(
                        icon = Icons.Rounded.Palette,
                        title = "Customisation",
                        expanded = isSectionExpanded("customisation"),
                        reducedMotion = settings.reducedMotion,
                        onToggle = { toggleSection("customisation") },
                    ) {
                        Text("Theme", style = MaterialTheme.typography.labelMedium, color = Color(0xFF9A9AA2))
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ThemePreference.entries.forEach { t ->
                                ChoiceChip(
                                    label = t.label,
                                    selected = settings.themePreference == t,
                                    onClick = { onUpdateSettings { it.copy(themePreference = t) } },
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("Font Scale & Style", style = MaterialTheme.typography.labelMedium, color = Color(0xFF9A9AA2))
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FontPreference.entries.forEach { f ->
                                ChoiceChip(
                                    label = f.label,
                                    selected = settings.fontPreference == f,
                                    onClick = { onUpdateSettings { it.copy(fontPreference = f) } },
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Animation, blur & battery tuning are in Settings > Performance.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF9A9AA2),
                        )
                    }
                }
            }

            // Dedicated Performance Section (Auto / Lite / Balanced / Performance, Toggles, Cache Clear — NO FPS selector)
            if (matchesQuery("performance", "lite", "balanced", "auto", "animation", "blur", "battery", "cache", "smooth", "60")) {
                item(key = "set_performance") {
                    SettingsAccordionPill(
                        icon = Icons.Rounded.Tune,
                        title = "Performance",
                        expanded = isSectionExpanded("performance"),
                        reducedMotion = settings.reducedMotion,
                        onToggle = { toggleSection("performance") },
                    ) {
                        Text(
                            text = "Detected: ${deviceCapabilities.tier.label} · ${deviceCapabilities.totalRamMb} MB RAM · ${deviceCapabilities.cpuCores} cores · Active: ${performanceConfig.effectiveTier.label} (60 FPS cap)",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF9A9AA2),
                        )
                        Spacer(Modifier.height(10.dp))
                        Text("Performance Profile", style = MaterialTheme.typography.labelMedium, color = Color(0xFF9A9AA2))
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PerformanceProfile.entries.forEach { profile ->
                                ChoiceChip(
                                    label = profile.label,
                                    selected = settings.performanceProfile == profile,
                                    onClick = { onUpdateSettings { it.copy(performanceProfile = profile) } },
                                    modifier = Modifier.testTag("perf_profile_${profile.name.lowercase()}"),
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = settings.performanceProfile.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF8E8E93),
                        )
                        Spacer(Modifier.height(10.dp))
                        SettingsToggleRow(
                            title = "Reduce Animations",
                            subtitle = "Simplify screen, sheet & marquee motion",
                            checked = settings.reducedMotion,
                            onCheckedChange = { c -> onUpdateSettings { it.copy(reducedMotion = c) } },
                        )
                        SettingsToggleRow(
                            title = "Reduce Blur Effects",
                            subtitle = "Disable GPU blur layers for steadier framing",
                            checked = settings.reduceBlurEffects,
                            onCheckedChange = { c -> onUpdateSettings { it.copy(reduceBlurEffects = c) } },
                        )
                        SettingsToggleRow(
                            title = "Battery Saver",
                            subtitle = "Use lightest 60 FPS rendering & smaller image buffers",
                            checked = settings.batterySaver,
                            onCheckedChange = { c -> onUpdateSettings { it.copy(batterySaver = c) } },
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = onClearImageCache,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_clear_image_cache"),
                            ) {
                                Text("Clear Image Cache", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onClearTempCache,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_clear_temp_cache"),
                            ) {
                                Text("Clear Temp Cache", maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Storage
            if (matchesQuery("storage", "download", "cache", "wifi", "offline")) {
                item(key = "set_storage") {
                    SettingsAccordionPill(
                        icon = Icons.Rounded.Storage,
                        title = "Storage",
                        expanded = isSectionExpanded("storage"),
                        reducedMotion = settings.reducedMotion,
                        onToggle = { toggleSection("storage") },
                    ) {
                        SettingsToggleRow(
                            title = "Prefer Wi-Fi for Downloads",
                            subtitle = "Save mobile data when downloading tracks",
                            checked = settings.downloadOverWifiOnly,
                            onCheckedChange = { c -> onUpdateSettings { it.copy(downloadOverWifiOnly = c) } },
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Offline Storage Used: $storageMb", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                            OutlinedButton(onClick = onOpenDownloads, shape = RoundedCornerShape(50)) { Text("Manage") }
                        }
                    }
                }
            }

            // Integrations
            if (matchesQuery("integrations", "spotify", "import", "playlist", "providers", "streaming", "catalogs", "audio")) {
                item(key = "set_integrations") {
                    SettingsAccordionPill(
                        icon = Icons.Rounded.Extension,
                        title = "Integrations",
                        expanded = isSectionExpanded("integrations"),
                        reducedMotion = settings.reducedMotion,
                        onToggle = { toggleSection("integrations") },
                    ) {
                        Text(
                            text = "REVEN streams high-quality music seamlessly across JioSaavn, YouTube Music, Audius & Internet Archive catalogs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF9A9AA2),
                        )
                        Spacer(Modifier.height(12.dp))
                        val spotifyHealthy = spotifySession.isSignedIn &&
                            spotifySession.libraryStatus != SpotifyLibraryStatus.AUTH_EXPIRED &&
                            spotifySession.libraryStatus != SpotifyLibraryStatus.INSUFFICIENT_PERMISSIONS
                        val spotifyStatusLabel = when {
                            spotifySession.libraryStatus == SpotifyLibraryStatus.AUTH_EXPIRED ->
                                "Spotify session expired. Reconnect to refresh playlists."
                            spotifySession.libraryStatus == SpotifyLibraryStatus.INSUFFICIENT_PERMISSIONS ->
                                "Spotify playlist permission missing. Tap to reauthorize."
                            spotifySession.isSignedIn ->
                                "Spotify connected${spotifySession.displayName?.let { " as $it" } ?: ""}"
                            else ->
                                "Connect your Spotify account to import playlists and Liked Songs."
                        }
                        Text(
                            text = spotifyStatusLabel,
                            style = MaterialTheme.typography.titleSmall,
                            color = when {
                                spotifyHealthy -> Color(0xFF1DB954)
                                spotifySession.isSignedIn -> Color(0xFFFFB74D)
                                else -> Color.White
                            },
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = onOpenSpotifyImport,
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF1DB954),
                                    contentColor = Color(0xFF06130A),
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_import_spotify_button"),
                            ) {
                                Text("Import Spotify Playlists", fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                            if (spotifySession.isSignedIn) {
                                OutlinedButton(
                                    onClick = onDisconnectSpotify,
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.testTag("settings_disconnect_spotify_button"),
                                ) {
                                    Text("Disconnect")
                                }
                            }
                        }
                    }
                }
            }

            // Audio quality
            if (matchesQuery("audio", "quality", "bitrate", "streaming", "youtube", "jiosaavn", "kbps", "data saver")) {
                item(key = "set_quality") {
                    SettingsAccordionPill(
                        icon = Icons.Rounded.GraphicEq,
                        title = "Audio quality",
                        expanded = isSectionExpanded("quality"),
                        reducedMotion = settings.reducedMotion,
                        onToggle = { toggleSection("quality") },
                    ) {
                        Text(
                            text = if (playbackState.currentTrack?.sourceProvider == "iTunes Preview") {
                                "Current track source supports Standard preview stream only."
                            } else {
                                "Select preferred JioSaavn, YouTube Music & streaming bitrate."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF9A9AA2),
                        )
                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            supportedQualities.forEach { q ->
                                ChoiceChip(
                                    label = "${q.label} (${q.detail})",
                                    selected = settings.audioQuality == q,
                                    onClick = { onUpdateSettings { it.copy(audioQuality = q) } },
                                )
                            }
                        }
                    }
                }
            }

            // Updates & Legal
            if (matchesQuery("update", "version", "release", "github", "wrapped", "terms", "about", "legal")) {
                item(key = "set_updates") {
                    SettingsAccordionPill(
                        icon = Icons.Rounded.SystemUpdate,
                        title = "Updates & Legal",
                        expanded = isSectionExpanded("updates"),
                        reducedMotion = settings.reducedMotion,
                        onToggle = { toggleSection("updates") },
                    ) {
                        Text(
                            "Installed Version: ${RevenConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                        )
                        if (!updateCheckMessage.isNullOrBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = updateCheckMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        SettingsToggleRow(
                            title = "Update Available Notifications",
                            subtitle = "Notify when a new GitHub Release is published",
                            checked = settings.updateNotificationsEnabled,
                            onCheckedChange = { c -> onUpdateSettings { it.copy(updateNotificationsEnabled = c) } },
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = onCheckUpdates,
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = Color.Black,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_check_updates"),
                            ) {
                                Text("Check Updates", fontWeight = FontWeight.SemiBold)
                            }
                            if (availableUpdate != null) {
                                OutlinedButton(
                                    onClick = onOpenUpdatePopup,
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("View ${availableUpdate.versionName}")
                                }
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        HorizontalDivider(color = Color.White.copy(alpha = 0.07f))
                        Spacer(Modifier.height(14.dp))

                        if (remainingWrapped > 0) {
                            Text(
                                text = "Listen to $remainingWrapped more unique songs to discover your Wrapped.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF9A9AA2),
                            )
                        } else {
                            Button(
                                onClick = onOpenWrapped,
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = Color.Black,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_open_wrapped"),
                            ) {
                                Text("Open REVEN Wrapped", fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(onClick = onOpenTerms, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f)) {
                                Text("Terms of Use")
                            }
                            OutlinedButton(onClick = onOpenAbout, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f)) {
                                Text("About REVEN")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsAccordionPill(
    icon: ImageVector,
    title: String,
    expanded: Boolean,
    reducedMotion: Boolean = false,
    onToggle: () -> Unit,
    content: @Composable () -> Unit,
) {
    val perfConfig = LocalPerformanceConfig.current
    val effectiveReduced = reducedMotion || perfConfig.reducedTransitions
    val interactionSource = remember { MutableInteractionSource() }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (effectiveReduced) tween(80) else spring(dampingRatio = 0.82f, stiffness = 420f),
        label = "accordion_chevron",
    )

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = ObsidianSurface,
        modifier = Modifier
            .fillMaxWidth()
            .border(0.7.dp, ObsidianHairline, RoundedCornerShape(22.dp)),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pressScale(interactionSource, pressedScale = 0.985f, reducedMotion = effectiveReduced)
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(
                        interactionSource = interactionSource,
                        indication = androidx.compose.material3.ripple(),
                        onClick = onToggle,
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF212127)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = Color(0xFF8E8E93),
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(chevronRotation),
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = if (effectiveReduced) fadeIn(tween(80)) else expandVertically(tween(220)) + fadeIn(tween(200)),
                exit = if (effectiveReduced) fadeOut(tween(60)) else shrinkVertically(tween(180)) + fadeOut(tween(140)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                ) {
                    HorizontalDivider(color = ObsidianHairline)
                    Spacer(Modifier.height(12.dp))
                    content()
                }
            }
        }
    }
}

@Composable
private fun RecommendedRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun EqualizerScreen(
    settings: PlaybackSettings,
    playbackState: PlaybackUiState,
    presetNames: List<String>,
    onBack: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onBassChange: (Int) -> Unit,
    onBandChange: (Int, Int) -> Unit,
    onSelectPreset: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        RevenTopBar(title = "Equalizer", onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 140.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "eq_toggle") {
                SettingsCard(title = "Audio Effects Engine") {
                    SettingsToggleRow(
                        title = "Enable Equalizer & Bass Boost",
                        subtitle = if (playbackState.eqSupported) {
                            "Bound to Media3 audio session #${playbackState.audioSessionId}"
                        } else {
                            "Play any track to initialize device audio effects"
                        },
                        checked = settings.equalizerEnabled,
                        onCheckedChange = onToggleEnabled,
                    )
                }
            }

            if (playbackState.eqSupported) {
                if (presetNames.isNotEmpty()) {
                    item(key = "eq_presets") {
                        SettingsCard(title = "Presets") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                presetNames.take(4).forEachIndexed { index, name ->
                                    ChoiceChip(
                                        label = name,
                                        selected = settings.eqPresetIndex == index,
                                        onClick = { onSelectPreset(index) },
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "eq_bass") {
                    SettingsCard(title = "Bass Boost") {
                        Text(
                            text = "Strength: ${settings.bassBoostStrength / 10}%",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Slider(
                            value = settings.bassBoostStrength.toFloat(),
                            onValueChange = { onBassChange(it.toInt()) },
                            valueRange = 0f..1000f,
                            enabled = settings.equalizerEnabled,
                        )
                    }
                }

                item(key = "eq_bands") {
                    SettingsCard(title = "Frequency Bands") {
                        val minMb = playbackState.eqMinLevelMb.toFloat()
                        val maxMb = playbackState.eqMaxLevelMb.toFloat()
                        playbackState.eqBandLabels.forEachIndexed { idx, label ->
                            val currentLevel = settings.eqBandLevels.getOrNull(idx) ?: 0
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(label, style = MaterialTheme.typography.labelLarge)
                                Text(
                                    "${currentLevel / 100} dB",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Slider(
                                value = currentLevel.toFloat().coerceIn(minMb, maxMb),
                                onValueChange = { onBandChange(idx, it.toInt()) },
                                valueRange = minMb..maxMb,
                                enabled = settings.equalizerEnabled,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: ImageVector? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ObsidianSurface,
        modifier = Modifier
            .fillMaxWidth()
            .border(0.7.dp, ObsidianHairline, RoundedCornerShape(18.dp)),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    switchModifier: Modifier = Modifier,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = switchModifier,
        )
    }
}

@Composable
private fun ChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val perfConfig = LocalPerformanceConfig.current
    val interactionSource = remember { MutableInteractionSource() }
    val bgColor by animateColorAsState(
        targetValue = if (selected) Color.White else ObsidianSurfaceElevated,
        animationSpec = tween(if (perfConfig.reducedTransitions) 60 else 180),
        label = "choice_chip_bg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) Color.Black else MaterialTheme.colorScheme.onSurface,
        animationSpec = tween(if (perfConfig.reducedTransitions) 60 else 180),
        label = "choice_chip_fg",
    )
    Surface(
        shape = RoundedCornerShape(50),
        color = bgColor,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .pressScale(interactionSource, pressedScale = 0.94f, reducedMotion = perfConfig.reducedTransitions)
            .border(0.6.dp, ObsidianHairline, RoundedCornerShape(50))
            .clip(RoundedCornerShape(50))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick,
            ),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = contentColor,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}
