package com.example.ui.components

import android.app.DownloadManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.Playlist
import com.example.domain.model.Track
import com.example.domain.model.UpdateDownloadState
import com.example.domain.model.UpdateReleaseInfo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongOptionsBottomSheet(
    track: Track,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit,
    onViewArtist: () -> Unit,
    onViewAlbum: () -> Unit,
    onToggleFavourite: () -> Unit,
    onSwitchSource: () -> Unit = {},
    onStartRadio: () -> Unit = onPlay,
    volume: Float = 1f,
    onVolumeChange: (Float) -> Unit = {},
    keepScreenOn: Boolean = false,
    onToggleKeepScreenOn: () -> Unit = {},
    sleepTimerLabel: String? = null,
    onOpenSleepTimer: () -> Unit = {},
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0E0E11),
        modifier = Modifier.testTag("song_options_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header row with artwork + title + "by Artist on Album"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TrackArtwork(
                    artworkUrl = track.artworkUrl,
                    contentDescription = track.title,
                    size = 54.dp,
                    cornerRadius = 10.dp,
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "by ${track.artist} on ${track.album}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF9A9AA2),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(Modifier.height(2.dp))

            // 2x2 Action Tile Grid (Start radio, Add to playlist, Download, Share)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SheetSquareTile(
                    icon = Icons.Rounded.Radio,
                    label = "Start radio",
                    tag = "song_opt_radio",
                    onClick = { onStartRadio(); onDismiss() },
                    modifier = Modifier.weight(1f),
                )
                SheetSquareTile(
                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    label = "Add to playlist",
                    tag = "song_opt_playlist",
                    onClick = { onAddToPlaylist() },
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SheetSquareTile(
                    icon = Icons.Rounded.Download,
                    label = if (track.isDownloaded) "Downloaded" else "Download",
                    tag = "song_opt_download",
                    onClick = { onDownload(); onDismiss() },
                    modifier = Modifier.weight(1f),
                )
                SheetSquareTile(
                    icon = Icons.Rounded.Share,
                    label = "Share",
                    tag = "song_opt_share",
                    onClick = { onShare(); onDismiss() },
                    modifier = Modifier.weight(1f),
                )
            }

            // Rounded Full-Width Pill Action Cards
            SheetPillCard(Icons.Rounded.PlayArrow, "Play", "song_opt_play") { onPlay(); onDismiss() }
            SheetPillCard(Icons.AutoMirrored.Rounded.PlaylistPlay, "Play next", "song_opt_play_next") { onPlayNext(); onDismiss() }
            SheetPillCard(Icons.AutoMirrored.Rounded.QueueMusic, "Add to queue", "song_opt_queue") { onAddToQueue(); onDismiss() }
            SheetPillCard(
                icon = if (track.isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                label = if (track.isLiked) "Remove from favourites" else "Add to favourites",
                tag = "song_opt_fav",
            ) { onToggleFavourite(); onDismiss() }

            // Device output & live playback volume slider card (matches screenshot!)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF17171B),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Volume",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = Build.MODEL ?: "Device Audio",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                        )
                    }
                    Slider(
                        value = volume,
                        onValueChange = onVolumeChange,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = Color.White.copy(alpha = 0.22f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            SheetPillCard(
                icon = Icons.Rounded.Timer,
                label = if (sleepTimerLabel != null) "Sleep timer ($sleepTimerLabel)" else "Sleep timer",
                tag = "song_opt_sleep_timer",
            ) {
                onDismiss()
                onOpenSleepTimer()
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF17171B),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onToggleKeepScreenOn)
                    .testTag("song_opt_keep_screen_on"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Keep screen on",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Text(
                        text = "Keep screen on",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = Color.White,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = keepScreenOn,
                        onCheckedChange = { onToggleKeepScreenOn() },
                    )
                }
            }

            SheetPillCard(Icons.Rounded.SwapHoriz, "Switch audio source", "song_opt_switch_source") { onSwitchSource() }
            SheetPillCard(Icons.Rounded.Person, "View artist", "song_opt_artist") { onViewArtist(); onDismiss() }
            SheetPillCard(Icons.Rounded.Album, "View album", "song_opt_album") { onViewAlbum(); onDismiss() }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistOptionsBottomSheet(
    playlist: Playlist,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onDownloadPlaylist: () -> Unit,
    onRename: () -> Unit,
    onTogglePin: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0E0E11),
        modifier = Modifier.testTag("playlist_options_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TrackArtwork(
                    artworkUrl = playlist.artworkUrl,
                    contentDescription = playlist.name,
                    size = 54.dp,
                    cornerRadius = 10.dp,
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = playlist.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${playlist.tracks.size} songs",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF9A9AA2),
                    )
                }
            }

            Spacer(Modifier.height(2.dp))

            // 2-Column Big Tiles (Play / Shuffle) matching Mochy playlist menu screenshot
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SheetSquareTile(
                    icon = Icons.Rounded.PlayArrow,
                    label = "Play",
                    tag = "pl_opt_play",
                    onClick = { onPlay(); onDismiss() },
                    modifier = Modifier.weight(1f),
                )
                SheetSquareTile(
                    icon = Icons.Rounded.Shuffle,
                    label = "Shuffle",
                    tag = "pl_opt_shuffle",
                    onClick = { onShuffle(); onDismiss() },
                    modifier = Modifier.weight(1f),
                )
            }

            SheetPillCard(Icons.AutoMirrored.Rounded.PlaylistPlay, "Play next", "pl_opt_play_next") { onPlayNext(); onDismiss() }
            SheetPillCard(Icons.AutoMirrored.Rounded.QueueMusic, "Add to queue", "pl_opt_queue") { onAddToQueue(); onDismiss() }
            SheetPillCard(Icons.Rounded.DriveFileRenameOutline, "Edit", "pl_opt_rename") { onRename() }
            SheetPillCard(
                icon = Icons.Rounded.PushPin,
                label = if (playlist.isPinned) "Unpin from library" else "Pin to library",
                tag = "pl_opt_pin",
            ) { onTogglePin(); onDismiss() }
            SheetPillCard(Icons.Rounded.Download, "Download", "pl_opt_download") { onDownloadPlaylist(); onDismiss() }
            SheetPillCard(Icons.Rounded.Share, "Share", "pl_opt_share") { onShare(); onDismiss() }
            SheetPillCard(
                icon = Icons.Rounded.DeleteOutline,
                label = "Delete",
                tag = "pl_opt_delete",
                isDestructive = true,
            ) { onDelete(); onDismiss() }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepTimerModalSheet(
    remainingMs: Long?,
    endOfTrack: Boolean,
    onDismiss: () -> Unit,
    onSelectMinutes: (Int) -> Unit,
    onSelectEndOfTrack: () -> Unit,
    onCancelTimer: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0E0E11),
        modifier = Modifier.testTag("sleep_timer_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Sleep timer",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            if (remainingMs != null || endOfTrack) {
                Text(
                    text = if (endOfTrack) "Stopping at the end of current track" else "Stopping in ${formatDurationMs(remainingMs ?: 0L)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            listOf(10, 15, 30, 45, 60).forEach { mins ->
                SheetPillCard(Icons.Rounded.Timer, "$mins minutes", "sleep_timer_${mins}m") {
                    onSelectMinutes(mins)
                }
            }
            SheetPillCard(Icons.Rounded.Timer, "End of track", "sleep_timer_end_track") {
                onSelectEndOfTrack()
            }
            if (remainingMs != null || endOfTrack) {
                SheetPillCard(
                    icon = Icons.Rounded.DeleteOutline,
                    label = "Turn off timer",
                    tag = "sleep_timer_off",
                    isDestructive = true,
                ) {
                    onCancelTimer()
                }
            }
        }
    }
}

@Composable
private fun SheetSquareTile(
    icon: ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF17171B),
        modifier = modifier
            .height(92.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SheetPillCard(
    icon: ImageVector,
    label: String,
    tag: String,
    isDestructive: Boolean = false,
    onClick: () -> Unit,
) {
    val tint = if (isDestructive) MaterialTheme.colorScheme.error else Color.White
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF17171B),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(21.dp),
            )
            Spacer(Modifier.width(14.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = tint,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistSheet(
    playlists: List<Playlist>,
    onDismiss: () -> Unit,
    onSelectPlaylist: (Playlist) -> Unit,
    onCreateNew: (String) -> Unit,
) {
    var newName by remember { mutableStateOf("") }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0E0E11),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
        ) {
            Text("Add to Playlist", style = MaterialTheme.typography.headlineSmall, color = Color.White)
            Spacer(Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    placeholder = { Text("New playlist name") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (newName.isNotBlank()) {
                            onCreateNew(newName.trim())
                            onDismiss()
                        }
                    },
                    enabled = newName.isNotBlank(),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Create")
                }
            }
            Spacer(Modifier.height(12.dp))
            LazyColumn(modifier = Modifier.height(240.dp)) {
                items(playlists, key = { it.id }) { pl ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectPlaylist(pl)
                                onDismiss()
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TrackArtwork(pl.artworkUrl, pl.name, size = 44.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(pl.name, style = MaterialTheme.typography.titleMedium, color = Color.White)
                            Text(
                                "${pl.tracks.size} tracks",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF9A9AA2),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun TextInputDialog(
    title: String,
    initialValue: String = "",
    placeholder: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember(initialValue) { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text(placeholder) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    if (text.isNotBlank()) {
                        onConfirm(text.trim())
                        onDismiss()
                    }
                },
                enabled = text.isNotBlank(),
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun UpdateAvailableDialog(
    release: UpdateReleaseInfo,
    downloadState: UpdateDownloadState,
    onDownloadNow: () -> Unit,
    onDismissLater: () -> Unit,
    onResetState: () -> Unit,
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismissLater,
        icon = {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = "Update available",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp),
            )
        },
        title = {
            Text(
                text = "A new version of REVEN is available.",
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = "Version ${release.versionName}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = release.releaseNotes.take(600),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))
                when (downloadState) {
                    is UpdateDownloadState.Downloading -> {
                        LinearProgressIndicator(
                            progress = { downloadState.progress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Downloading APK... ${(downloadState.progress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                    is UpdateDownloadState.Downloaded -> {
                        Text(
                            text = "Saved to ${downloadState.displayPath}. Open Downloads or tap the downloaded APK to confirm installation in Android.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    is UpdateDownloadState.Failed -> {
                        Text(
                            text = downloadState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    UpdateDownloadState.Idle -> Unit
                }
            }
        },
        confirmButton = {
            when (downloadState) {
                is UpdateDownloadState.Downloaded -> {
                    Button(
                        onClick = {
                            val downloadsIntent = Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)
                            val fallbackBrowser = Intent(Intent.ACTION_VIEW, Uri.parse(downloadState.releaseUrl))
                            runCatching { context.startActivity(downloadsIntent) }
                                .onFailure { runCatching { context.startActivity(fallbackBrowser) } }
                        },
                    ) {
                        Text("Open Downloads")
                    }
                }
                is UpdateDownloadState.Failed -> {
                    Button(onClick = {
                        onResetState()
                        onDownloadNow()
                    }) {
                        Text("Retry Download")
                    }
                }
                is UpdateDownloadState.Downloading -> {
                    OutlinedButton(onClick = onDismissLater) { Text("Hide") }
                }
                UpdateDownloadState.Idle -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (release.apkDownloadUrl != null) {
                            Button(
                                onClick = onDownloadNow,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                modifier = Modifier.testTag("update_download_now"),
                            ) {
                                Text("Download Now")
                            }
                        } else {
                            Button(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.releaseHtmlUrl)))
                                    }
                                },
                                modifier = Modifier.testTag("update_open_release"),
                            ) {
                                Text("Download Now")
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            if (downloadState !is UpdateDownloadState.Downloading) {
                TextButton(
                    onClick = onDismissLater,
                    modifier = Modifier.testTag("update_later"),
                ) {
                    Text("Later")
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SourceSwitcherSheet(
    originalTrack: Track,
    sources: List<Track>,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onSelectSource: (Track) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0E0E11),
        modifier = Modifier.testTag("source_switcher_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Text("Audio Sources", style = MaterialTheme.typography.headlineSmall, color = Color.White)
            Text(
                text = "Current: ${originalTrack.sourceProvider} · ${originalTrack.title}",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF9A9AA2),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(14.dp))
            if (isLoading) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Searching JioSaavn, YouTube Music, Audius & Deezer...", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                }
            } else if (sources.isEmpty()) {
                Text(
                    text = "No alternative streams found across catalogs for this track.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFF9A9AA2),
                    modifier = Modifier.padding(vertical = 20.dp),
                )
            } else {
                LazyColumn(modifier = Modifier.height(280.dp)) {
                    items(sources, key = { it.id }) { candidate ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectSource(candidate)
                                    onDismiss()
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TrackArtwork(candidate.artworkUrl, candidate.title, size = 44.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = candidate.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${candidate.sourceProvider} · ${candidate.artist} · ${formatDurationMs(candidate.durationMs)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF9A9AA2),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Play source", tint = Color.White)
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
