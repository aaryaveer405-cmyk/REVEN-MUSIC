package com.example.ui.components

import android.app.DownloadManager
import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.testTag("song_options_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TrackArtwork(
                    artworkUrl = track.artworkUrl,
                    contentDescription = track.title,
                    size = 54.dp,
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${track.artist} · ${track.sourceProvider}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            SheetActionRow(Icons.Rounded.PlayArrow, "Play", "song_opt_play") { onPlay(); onDismiss() }
            SheetActionRow(Icons.AutoMirrored.Rounded.PlaylistPlay, "Play next", "song_opt_play_next") { onPlayNext(); onDismiss() }
            SheetActionRow(Icons.AutoMirrored.Rounded.QueueMusic, "Add to queue", "song_opt_queue") { onAddToQueue(); onDismiss() }
            SheetActionRow(Icons.AutoMirrored.Rounded.PlaylistAdd, "Add to playlist", "song_opt_playlist") { onAddToPlaylist() }
            SheetActionRow(
                icon = if (track.isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                label = if (track.isLiked) "Remove from favourites" else "Add to favourites",
                tag = "song_opt_fav",
            ) { onToggleFavourite(); onDismiss() }
            SheetActionRow(
                icon = Icons.Rounded.Download,
                label = if (track.isDownloaded) "Downloaded offline" else "Download",
                tag = "song_opt_download",
            ) { onDownload(); onDismiss() }
            SheetActionRow(Icons.Rounded.Person, "View artist", "song_opt_artist") { onViewArtist(); onDismiss() }
            SheetActionRow(Icons.Rounded.Album, "View album", "song_opt_album") { onViewAlbum(); onDismiss() }
            SheetActionRow(Icons.Rounded.Share, "Share", "song_opt_share") { onShare(); onDismiss() }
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
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.testTag("playlist_options_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TrackArtwork(
                    artworkUrl = playlist.artworkUrl,
                    contentDescription = playlist.name,
                    size = 54.dp,
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = playlist.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${playlist.tracks.size} tracks",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            SheetActionRow(Icons.Rounded.PlayArrow, "Play", "pl_opt_play") { onPlay(); onDismiss() }
            SheetActionRow(Icons.Rounded.Shuffle, "Shuffle", "pl_opt_shuffle") { onShuffle(); onDismiss() }
            SheetActionRow(Icons.AutoMirrored.Rounded.PlaylistPlay, "Play next", "pl_opt_play_next") { onPlayNext(); onDismiss() }
            SheetActionRow(Icons.AutoMirrored.Rounded.QueueMusic, "Add to queue", "pl_opt_queue") { onAddToQueue(); onDismiss() }
            SheetActionRow(Icons.Rounded.Download, "Download playlist", "pl_opt_download") { onDownloadPlaylist(); onDismiss() }
            SheetActionRow(Icons.Rounded.DriveFileRenameOutline, "Rename", "pl_opt_rename") { onRename() }
            SheetActionRow(
                icon = Icons.Rounded.PushPin,
                label = if (playlist.isPinned) "Unpin playlist" else "Pin playlist",
                tag = "pl_opt_pin",
            ) { onTogglePin(); onDismiss() }
            SheetActionRow(Icons.Rounded.Share, "Share", "pl_opt_share") { onShare(); onDismiss() }
            SheetActionRow(
                icon = Icons.Rounded.DeleteOutline,
                label = "Delete playlist",
                tag = "pl_opt_delete",
                isDestructive = true,
            ) { onDelete(); onDismiss() }
        }
    }
}

@Composable
private fun SheetActionRow(
    icon: ImageVector,
    label: String,
    tag: String,
    isDestructive: Boolean = false,
    onClick: () -> Unit,
) {
    val tint = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 13.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = tint,
        )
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
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
        ) {
            Text("Add to Playlist", style = MaterialTheme.typography.headlineSmall)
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
                            Text(pl.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${pl.tracks.size} tracks",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
