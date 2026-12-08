package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.RevenConfig
import com.example.domain.model.AudioQuality
import com.example.domain.model.FontPreference
import com.example.domain.model.PlaybackSettings
import com.example.domain.model.PlaybackUiState
import com.example.domain.model.ThemePreference
import com.example.domain.model.UpdateReleaseInfo
import com.example.ui.components.RevenTopBar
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        RevenTopBar(title = "Settings", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("settings_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Audio Quality
            item(key = "set_quality") {
                SettingsCard("Audio Quality") {
                    Text(
                        text = if (playbackState.currentTrack?.sourceProvider == "iTunes Preview") {
                            "Current track source supports Standard preview stream only."
                        } else {
                            "Select preferred streaming quality supported by active sources."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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

            // Playback & Crossfade
            item(key = "set_playback") {
                SettingsCard("Playback & Transitions") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Crossfade Duration", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (settings.crossfadeSeconds == 0) "Off" else "${settings.crossfadeSeconds}s",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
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
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = onOpenEqualizer, modifier = Modifier.fillMaxWidth()) {
                        Text("Open Equalizer & Bass Boost")
                    }
                }
            }

            // Appearance & Performance
            item(key = "set_theme") {
                SettingsCard("Theme, Typography & Performance") {
                    Text("Theme", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    Text("Font Scale & Style", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    SettingsToggleRow(
                        title = "Reduced Motion / Low-End Mode",
                        subtitle = "Lightweight transitions and minimal blur for affordable devices",
                        checked = settings.reducedMotion,
                        onCheckedChange = { c -> onUpdateSettings { it.copy(reducedMotion = c) } },
                    )
                }
            }

            // Downloads & Storage
            item(key = "set_storage") {
                SettingsCard("Downloads & Storage") {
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
                        Text("Offline Cache Used: $storageMb", style = MaterialTheme.typography.bodyMedium)
                        OutlinedButton(onClick = onOpenDownloads) { Text("Manage") }
                    }
                }
            }

            // Updates
            item(key = "set_updates") {
                SettingsCard("Updates & Version") {
                    Text(
                        "Installed Version: ${RevenConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    if (!updateCheckMessage.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = updateCheckMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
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
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_check_updates"),
                        ) {
                            Text("Check for Updates")
                        }
                        if (availableUpdate != null) {
                            OutlinedButton(
                                onClick = onOpenUpdatePopup,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("View ${availableUpdate.versionName}")
                            }
                        }
                    }
                }
            }

            // Wrapped + Legal
            item(key = "set_wrapped_legal") {
                SettingsCard("Wrapped & Legal") {
                    if (remainingWrapped > 0) {
                        Text(
                            text = "Listen to $remainingWrapped more unique songs to discover your Wrapped.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Button(
                            onClick = onOpenWrapped,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_open_wrapped"),
                        ) {
                            Text("Open REVEN Wrapped")
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = onOpenTerms, modifier = Modifier.weight(1f)) {
                            Text("Terms of Use")
                        }
                        OutlinedButton(onClick = onOpenAbout, modifier = Modifier.weight(1f)) {
                            Text("About REVEN")
                        }
                    }
                }
                Spacer(Modifier.height(120.dp))
            }
        }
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
                SettingsCard("Audio Effects Engine") {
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
                        SettingsCard("Presets") {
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
                    SettingsCard("Bass Boost") {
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
                    SettingsCard("Frequency Bands") {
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
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground,
            )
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
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        )
    }
}
