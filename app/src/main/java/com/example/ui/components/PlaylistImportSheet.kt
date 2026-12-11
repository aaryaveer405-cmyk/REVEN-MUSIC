/*
 * Adapted from Mochy-Music (https://github.com/realidkroo/Mochy-Music)
 * Copyright (C) Mochy-Music contributors
 * Modified and adapted for REVEN (2026-12)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details (root LICENSE file).
 */

package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.remote.LocalAudioImporter
import com.example.data.remote.SpotifyLibraryStatus
import com.example.data.remote.SpotifyPlaylistPreviewState
import com.example.data.remote.SpotifyPlaylistSummary
import com.example.data.remote.SpotifySessionState
import com.example.ui.ImportUiState

private val SpotifyGreen = Color(0xFF1DB954)

@Composable
fun SpotifyBrandIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = Stroke(width = size.minDimension * 0.11f, cap = StrokeCap.Round)
        listOf(0.32f to 0.14f, 0.50f to 0.11f, 0.68f to 0.08f).forEach { (yFrac, curve) ->
            val p = Path().apply {
                moveTo(size.width * 0.18f, size.height * yFrac)
                quadraticTo(
                    size.width * 0.50f,
                    size.height * (yFrac - curve),
                    size.width * 0.82f,
                    size.height * (yFrac + 0.05f),
                )
            }
            drawPath(p, color = Color(0xFF0A0A0E), style = stroke)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpotifyImportModalBottomSheet(
    spotifySession: SpotifySessionState,
    importState: ImportUiState,
    onDismiss: () -> Unit,
    onOpenSpotifySignIn: () -> Unit,
    onRefreshPlaylists: () -> Unit,
    onDisconnectSpotify: () -> Unit,
    onImportSelectedPlaylists: (Set<String>) -> Unit,
    onImportLink: (String) -> Unit,
    onImportFile: (Uri) -> Unit,
    onCancelImport: () -> Unit,
    onRetryImport: () -> Unit,
    onClearImportState: () -> Unit,
    onOpenImportedPlaylist: (String) -> Unit = {},
    playlistPreviewState: SpotifyPlaylistPreviewState = SpotifyPlaylistPreviewState(),
    onInspectPlaylist: (SpotifyPlaylistSummary) -> Unit = {},
    onClosePlaylistPreview: () -> Unit = {},
    onScanLocalMusic: (() -> Unit)? = null,
    onImportLocalAudioFolder: ((Uri) -> Unit)? = null,
    onImportLocalAudioFiles: ((List<Uri>) -> Unit)? = null,
    onShowMessage: (String) -> Unit = {},
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF141418),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 8.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.25f)),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .padding(bottom = 32.dp)
                .testTag("spotify_import_sheet"),
        ) {
            SpotifyImportContent(
                spotifySession = spotifySession,
                importState = importState,
                onOpenSpotifySignIn = onOpenSpotifySignIn,
                onRefreshPlaylists = onRefreshPlaylists,
                onDisconnectSpotify = onDisconnectSpotify,
                onImportSelectedPlaylists = onImportSelectedPlaylists,
                onImportLink = onImportLink,
                onImportFile = onImportFile,
                onCancelImport = onCancelImport,
                onRetryImport = onRetryImport,
                onClearImportState = onClearImportState,
                onOpenImportedPlaylist = { id ->
                    onDismiss()
                    onOpenImportedPlaylist(id)
                },
                playlistPreviewState = playlistPreviewState,
                onInspectPlaylist = onInspectPlaylist,
                onClosePlaylistPreview = onClosePlaylistPreview,
                onDoneAfterImport = {
                    onClearImportState()
                    onDismiss()
                },
                onScanLocalMusic = onScanLocalMusic?.let { action ->
                    {
                        action()
                        onDismiss()
                    }
                },
                onImportLocalAudioFolder = onImportLocalAudioFolder?.let { action ->
                    { uri ->
                        action(uri)
                        onDismiss()
                    }
                },
                onImportLocalAudioFiles = onImportLocalAudioFiles?.let { action ->
                    { uris ->
                        action(uris)
                        onDismiss()
                    }
                },
                onShowMessage = onShowMessage,
            )
        }
    }
}

@Composable
fun SpotifyImportContent(
    spotifySession: SpotifySessionState,
    importState: ImportUiState,
    onOpenSpotifySignIn: () -> Unit,
    onRefreshPlaylists: () -> Unit,
    onDisconnectSpotify: () -> Unit,
    onImportSelectedPlaylists: (Set<String>) -> Unit,
    onImportLink: (String) -> Unit,
    onImportFile: (Uri) -> Unit,
    onCancelImport: () -> Unit,
    onRetryImport: () -> Unit,
    onClearImportState: () -> Unit,
    onOpenImportedPlaylist: (String) -> Unit = {},
    onDoneAfterImport: () -> Unit = onClearImportState,
    playlistPreviewState: SpotifyPlaylistPreviewState = SpotifyPlaylistPreviewState(),
    onInspectPlaylist: (SpotifyPlaylistSummary) -> Unit = {},
    onClosePlaylistPreview: () -> Unit = {},
    onScanLocalMusic: (() -> Unit)? = null,
    onImportLocalAudioFolder: ((Uri) -> Unit)? = null,
    onImportLocalAudioFiles: ((List<Uri>) -> Unit)? = null,
    onShowMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var linkInput by remember { mutableStateOf("") }
    var showLinkAndFileSection by remember { mutableStateOf(false) }
    var showLocalMusicSection by remember { mutableStateOf(false) }
    var localPermissionDenied by remember { mutableStateOf(false) }

    LaunchedEffect(spotifySession.playlists) {
        val validIds = spotifySession.playlists.map { it.id }.toSet()
        selectedIds = selectedIds.intersect(validIds)
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) {
                onImportFile(uri)
            }
        },
    )

    val audioScanPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) {
                localPermissionDenied = false
                onScanLocalMusic?.invoke()
            } else {
                localPermissionDenied = true
            }
        },
    )

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
        onResult = { uri ->
            if (uri != null) onImportLocalAudioFolder?.invoke(uri)
        },
    )

    val localAudioFilesPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
        onResult = { uris ->
            if (uris.isNotEmpty()) onImportLocalAudioFiles?.invoke(uris)
        },
    )

    val hasActiveOrFinishedImport = importState.isImporting ||
        importState.statusMessage != null ||
        importState.importedCount > 0 ||
        importState.skippedDuplicates > 0 ||
        importState.unmatchedTracks.isNotEmpty()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (hasActiveOrFinishedImport) {
            ImportProgressAndResultSection(
                importState = importState,
                onCancelImport = onCancelImport,
                onRetryImport = onRetryImport,
                onDone = onDoneAfterImport,
                onOpenPlaylist = onOpenImportedPlaylist,
                onCopyUnmatched = {
                    val text = importState.unmatchedTracks.joinToString("\n") { item ->
                        buildString {
                            append("${item.title} — ${item.artist}")
                            if (item.playlistName.isNotBlank()) append(" (${item.playlistName})")
                        }
                    }
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("Not found tracks", text))
                    onShowMessage("Copied ${importState.unmatchedTracks.size} unmatched track(s)")
                },
            )
            return@Column
        }

        if (playlistPreviewState.playlist != null) {
            SpotifyPlaylistPreviewSection(
                previewState = playlistPreviewState,
                onBack = onClosePlaylistPreview,
                onRetry = { onInspectPlaylist(playlistPreviewState.playlist) },
                onImportPlaylist = {
                    onClosePlaylistPreview()
                    onImportSelectedPlaylists(setOf(playlistPreviewState.playlist.id))
                },
            )
            return@Column
        }

        if (spotifySession.isLoading) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF1A1A20),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.7.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(20.dp)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 42.dp, horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    CircularProgressIndicator(color = SpotifyGreen)
                    Text(
                        text = spotifySession.statusMessage ?: "Loading your playlists...",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                    )
                    Text(
                        text = when (spotifySession.statusMessage) {
                            "Waiting for authorization..." -> "Complete Spotify authorization in your browser to return to REVEN."
                            "Connecting to Spotify..." -> "Establishing a secure Spotify session."
                            "Refreshing Spotify session..." -> "Revalidating your Spotify session and loading playlists."
                            else -> "Verifying your Spotify session and fetching all playlists."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF9E9EA8),
                    )
                }
            }
        } else if (spotifySession.libraryStatus == SpotifyLibraryStatus.INSUFFICIENT_PERMISSIONS) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF1F1B16),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.7.dp, Color(0xFFFFB74D).copy(alpha = 0.4f), RoundedCornerShape(20.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = "Permissions needed",
                            tint = Color(0xFFFFB74D),
                        )
                        Text(
                            text = "Spotify playlist permissions needed",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                        )
                    }
                    Text(
                        text = spotifySession.errorMessage
                            ?: "REVEN was signed in, but Spotify did not grant permission to read your playlists. Please reauthorize and allow playlist access.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFFFE0B2),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                selectedIds = emptySet()
                                onDisconnectSpotify()
                            },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Disconnect")
                        }
                        Button(
                            onClick = onOpenSpotifySignIn,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SpotifyGreen,
                                contentColor = Color(0xFF06130A),
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("spotify_reauthorize_button"),
                        ) {
                            Text("Reauthorize", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else if (spotifySession.isSignedIn && spotifySession.libraryStatus != SpotifyLibraryStatus.AUTH_EXPIRED) {
            // Verified Account Header + Refresh + Disconnect
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(SpotifyGreen),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!spotifySession.avatarUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(spotifySession.avatarUrl)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = spotifySession.displayName ?: "Spotify profile",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(38.dp).clip(CircleShape),
                            )
                        } else {
                            SpotifyBrandIcon(modifier = Modifier.size(20.dp))
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = spotifySession.displayName?.takeIf { it.isNotBlank() } ?: "Spotify Account",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val isErrorState = spotifySession.libraryStatus == SpotifyLibraryStatus.NETWORK_OR_API_ERROR ||
                            !spotifySession.errorMessage.isNullOrBlank()
                        val metaBadge = if (isErrorState) {
                            "Playlist sync paused · tap Refresh"
                        } else {
                            listOfNotNull(
                                spotifySession.planLabel?.takeIf { it.isNotBlank() },
                                spotifySession.region?.takeIf { it.isNotBlank() },
                            ).joinToString(" · ").ifBlank {
                                if (spotifySession.playlists.isNotEmpty()) {
                                    "${spotifySession.playlists.size} collections loaded"
                                } else {
                                    spotifySession.handle?.let { "@$it" } ?: "Spotify Connected"
                                }
                            }
                        }
                        Text(
                            text = metaBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isErrorState) Color(0xFFFFB74D) else SpotifyGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onRefreshPlaylists,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("spotify_refresh_playlists"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh playlists",
                            tint = Color.White,
                        )
                    }
                    TextButton(
                        onClick = {
                            selectedIds = emptySet()
                            onDisconnectSpotify()
                        },
                        modifier = Modifier.testTag("spotify_disconnect_button"),
                    ) {
                        Text("Disconnect", color = Color(0xFF9E9EA8))
                    }
                }
            }

            if (!spotifySession.errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF241B1D),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(0.7.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f), RoundedCornerShape(16.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = spotifySession.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFFB4B4),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = onRefreshPlaylists,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.testTag("spotify_retry_load"),
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Retry")
                            }
                            TextButton(onClick = onOpenSpotifySignIn) {
                                Text("Sign in again", color = Color.White)
                            }
                        }
                    }
                }
            }

            if (spotifySession.playlists.isEmpty() && spotifySession.errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF1A1A20),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = spotifySession.statusMessage ?: "No playlists found.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF9E9EA8),
                        )
                        OutlinedButton(
                            onClick = onRefreshPlaylists,
                            shape = RoundedCornerShape(50),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Refresh playlists")
                        }
                    }
                }
            } else if (spotifySession.playlists.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${spotifySession.playlists.size} collections",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF9E9EA8),
                    )
                    Text(
                        text = if (selectedIds.size == spotifySession.playlists.size) "Deselect all" else "Select all",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                selectedIds = if (selectedIds.size == spotifySession.playlists.size) {
                                    emptySet()
                                } else {
                                    spotifySession.playlists.map { it.id }.toSet()
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("spotify_select_all"),
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    spotifySession.playlists.chunked(2).forEach { rowPair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            rowPair.forEach { playlist ->
                                SpotifyPlaylistGridCard(
                                    playlist = playlist,
                                    isSelected = playlist.id in selectedIds,
                                    onClick = {
                                        selectedIds = if (playlist.id in selectedIds) {
                                            selectedIds - playlist.id
                                        } else {
                                            selectedIds + playlist.id
                                        }
                                    },
                                    onInspectTracks = { onInspectPlaylist(playlist) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (rowPair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }

                Button(
                    onClick = { onImportSelectedPlaylists(selectedIds) },
                    enabled = selectedIds.isNotEmpty(),
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color.Black,
                        disabledContainerColor = Color(0xFF24242B),
                        disabledContentColor = Color(0xFF7E7E88),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("spotify_import_selected_button"),
                ) {
                    Text(
                        text = if (selectedIds.isNotEmpty()) {
                            "Import ${selectedIds.size} selected"
                        } else {
                            "Choose playlists to import"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }
        } else {
            // Signed Out / Expired Spotify Hero Card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF19191F),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.7.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(22.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(SpotifyGreen),
                            contentAlignment = Alignment.Center,
                        ) {
                            SpotifyBrandIcon(modifier = Modifier.size(26.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Import from Spotify",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                            )
                            Text(
                                text = "Bring your playlists & Liked Songs",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF9E9EA8),
                            )
                        }
                    }

                    Text(
                        text = "Sign in on Spotify's own page. Your password stays with Spotify and your playlists are imported straight to your library.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFB4B4BC),
                    )

                    val feedbackText = spotifySession.errorMessage ?: spotifySession.statusMessage
                    if (!feedbackText.isNullOrBlank()) {
                        val isErrorBanner = !spotifySession.errorMessage.isNullOrBlank()
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isErrorBanner) Color(0xFF241B1D) else Color(0xFF1E2229),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    0.7.dp,
                                    if (isErrorBanner) MaterialTheme.colorScheme.error.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.12f),
                                    RoundedCornerShape(12.dp),
                                ),
                        ) {
                            Text(
                                text = feedbackText,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isErrorBanner) Color(0xFFFFB4B4) else Color(0xFFD6D6E0),
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }

                    Button(
                        onClick = onOpenSpotifySignIn,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SpotifyGreen,
                            contentColor = Color(0xFF06130A),
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("spotify_signin_button"),
                    ) {
                        Text(
                            text = if (spotifySession.isExpired) "Sign in to Spotify again" else "Sign in with Spotify",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                }
            }
        }

        // Collapsible Public Link / CSV / M3U import section
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF18181D),
            modifier = Modifier
                .fillMaxWidth()
                .border(0.6.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp)),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showLinkAndFileSection = !showLinkAndFileSection }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("spotify_link_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Link,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Or import a Spotify link / CSV / M3U",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                        )
                        Text(
                            text = "Public playlist link or exported track list file",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF8E8E93),
                        )
                    }
                    Icon(
                        imageVector = if (showLinkAndFileSection) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = Color(0xFF9E9EA8),
                    )
                }

                AnimatedVisibility(visible = showLinkAndFileSection) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        HorizontalDivider(color = Color.White.copy(alpha = 0.07f))
                        OutlinedTextField(
                            value = linkInput,
                            onValueChange = { linkInput = it },
                            placeholder = { Text("https://open.spotify.com/playlist/...") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("import_link_input"),
                        )
                        Button(
                            onClick = { onImportLink(linkInput.trim()) },
                            enabled = linkInput.isNotBlank(),
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color.Black,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("import_link_submit"),
                        ) {
                            Text("Import Playlist Link", fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = { filePicker.launch(arrayOf("text/*", "audio/x-mpegurl", "*/*")) },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("import_file_button"),
                        ) {
                            Text("Choose CSV / M3U File")
                        }
                    }
                }
            }
        }

        // Optional Local Music section (shown when handlers are wired in Library/Settings sheet)
        if (onScanLocalMusic != null && onImportLocalAudioFolder != null && onImportLocalAudioFiles != null) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF18181D),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.6.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp)),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showLocalMusicSection = !showLocalMusicSection }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("local_music_toggle"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LibraryMusic,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Scan local audio files",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                            )
                            Text(
                                text = "Device MediaStore, folders, or MP3 / FLAC / WAV",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF8E8E93),
                            )
                        }
                        Icon(
                            imageVector = if (showLocalMusicSection) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = Color(0xFF9E9EA8),
                        )
                    }

                    AnimatedVisibility(visible = showLocalMusicSection) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            HorizontalDivider(color = Color.White.copy(alpha = 0.07f))
                            if (localPermissionDenied) {
                                Text(
                                    text = "Audio permission declined. You can still pick a folder or files below.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFFFB4B4),
                                )
                            }
                            LocalActionRow(
                                icon = Icons.Rounded.LibraryMusic,
                                title = "Scan device music",
                                tag = "local_scan_mediastore",
                                onClick = {
                                    if (LocalAudioImporter.hasAudioScanPermission(context)) {
                                        localPermissionDenied = false
                                        onScanLocalMusic.invoke()
                                    } else {
                                        audioScanPermissionLauncher.launch(LocalAudioImporter.requiredAudioPermission())
                                    }
                                },
                            )
                            LocalActionRow(
                                icon = Icons.Rounded.FolderOpen,
                                title = "Choose music folder",
                                tag = "local_scan_folder",
                                onClick = { folderPicker.launch(null) },
                            )
                            LocalActionRow(
                                icon = Icons.Rounded.AudioFile,
                                title = "Pick audio files",
                                tag = "local_pick_files",
                                onClick = { localAudioFilesPicker.launch(arrayOf("audio/*")) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpotifyPlaylistGridCard(
    playlist: SpotifyPlaylistSummary,
    isSelected: Boolean,
    onClick: () -> Unit,
    onInspectTracks: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "playlist_card_press",
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF1C1C22),
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .border(
                width = if (isSelected) 1.6.dp else 0.7.dp,
                color = if (isSelected) SpotifyGreen else Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(18.dp),
            )
            .clip(RoundedCornerShape(18.dp))
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .testTag("spotify_playlist_${playlist.id}"),
    ) {
        Box(modifier = Modifier.padding(10.dp)) {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (playlist.isLikedCollection) {
                                Brush.linearGradient(listOf(Color(0xFF392B7B), Color(0xFF1B1B24)))
                            } else {
                                Brush.linearGradient(listOf(Color(0xFF282830), Color(0xFF1D1D24)))
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (playlist.isLikedCollection) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = playlist.name,
                            tint = SpotifyGreen,
                            modifier = Modifier.size(34.dp),
                        )
                    } else if (playlist.artworkUrl.isNotBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(playlist.artworkUrl)
                                .crossfade(true)
                                .error(R.drawable.img_cover_fallback_1796719733351)
                                .placeholder(R.drawable.img_cover_fallback_1796719733351)
                                .build(),
                            contentDescription = playlist.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(92.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                            contentDescription = playlist.name,
                            tint = Color(0xFF8E8E93),
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        append("${playlist.trackCount} songs")
                        if (playlist.ownerName.isNotBlank()) append(" · ${playlist.ownerName}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF8E8E93),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0xFF282832),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onInspectTracks)
                        .testTag("spotify_playlist_preview_${playlist.id}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QueueMusic,
                            contentDescription = "View tracks in ${playlist.name}",
                            tint = Color(0xFFD0D0DA),
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = "View tracks",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFD0D0DA),
                        )
                    }
                }
            }

            if (isSelected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(SpotifyGreen),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Selected",
                        tint = Color.Black,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SpotifyPlaylistPreviewSection(
    previewState: SpotifyPlaylistPreviewState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onImportPlaylist: () -> Unit,
) {
    val playlist = previewState.playlist ?: return
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("spotify_playlist_preview_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("spotify_preview_back"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back to playlists",
                    tint = Color.White,
                )
            }
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF23232A)),
                contentAlignment = Alignment.Center,
            ) {
                if (playlist.isLikedCollection) {
                    Icon(Icons.Rounded.Favorite, contentDescription = null, tint = SpotifyGreen)
                } else if (playlist.artworkUrl.isNotBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(playlist.artworkUrl)
                            .crossfade(true)
                            .build(),
                        contentDescription = playlist.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(46.dp).clip(RoundedCornerShape(10.dp)),
                    )
                } else {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null, tint = Color(0xFF8E8E93))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        val shownCount = if (previewState.tracks.isNotEmpty()) previewState.tracks.size else playlist.trackCount
                        append("$shownCount songs")
                        if (playlist.ownerName.isNotBlank()) append(" · ${playlist.ownerName}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF9E9EA8),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        when {
            previewState.isLoading -> {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF1A1A20),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp, horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(color = SpotifyGreen)
                        Text(
                            text = "Loading tracks from Spotify...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                        )
                    }
                }
            }
            !previewState.errorMessage.isNullOrBlank() -> {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF241B1D),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(0.7.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f), RoundedCornerShape(16.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = previewState.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFFB4B4),
                        )
                        OutlinedButton(onClick = onRetry, shape = RoundedCornerShape(50)) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Retry")
                        }
                    }
                }
            }
            previewState.tracks.isEmpty() -> {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF1A1A20),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "No tracks found in this playlist.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF9E9EA8),
                        modifier = Modifier.padding(18.dp),
                    )
                }
            }
            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    previewState.tracks.forEach { track ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF1A1A21),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                TrackArtwork(
                                    artworkUrl = track.artworkUrl,
                                    contentDescription = track.title,
                                    size = 44.dp,
                                    cornerRadius = 8.dp,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = buildString {
                                            append(track.artist.ifBlank { "Unknown artist" })
                                            if (track.album.isNotBlank()) append(" · ${track.album}")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF9E9EA8),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (track.durationMs > 0L) {
                                    val secTotal = (track.durationMs / 1000L).coerceAtLeast(0L)
                                    val mins = secTotal / 60L
                                    val secs = secTotal % 60L
                                    Text(
                                        text = "%d:%02d".format(mins, secs),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF8E8E93),
                                    )
                                }
                            }
                        }
                    }
                }
                Button(
                    onClick = onImportPlaylist,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SpotifyGreen,
                        contentColor = Color(0xFF06130A),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("spotify_preview_import_button"),
                ) {
                    Text("Import playlist", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ImportProgressAndResultSection(
    importState: ImportUiState,
    onCancelImport: () -> Unit,
    onRetryImport: () -> Unit,
    onDone: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onCopyUnmatched: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("spotify_import_progress_card"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF1A1A20),
            modifier = Modifier
                .fillMaxWidth()
                .border(0.7.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(20.dp)),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    when {
                        importState.isImporting -> {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp,
                                color = SpotifyGreen,
                            )
                        }
                        importState.isError -> {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = "Import failed",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        else -> {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Import completed",
                                tint = SpotifyGreen,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                importState.isImporting -> "Importing playlist... ${importState.playlistName}"
                                importState.isError -> "Import issue"
                                else -> "Import completed."
                            },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val sub = when {
                            importState.currentLabel.isNotBlank() && importState.isImporting -> importState.currentLabel
                            importState.statusMessage != null -> importState.statusMessage
                            else -> importState.providerName
                        }
                        if (sub.isNotBlank()) {
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (importState.isError) Color(0xFFFFB4B4) else Color(0xFF9E9EA8),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (importState.isImporting) {
                    val total = importState.total.coerceAtLeast(1)
                    val progress = (importState.processed.toFloat() / total).coerceIn(0f, 1f)
                    if (importState.total > 0) {
                        LinearProgressIndicator(
                            progress = { progress },
                            color = SpotifyGreen,
                            trackColor = Color(0xFF282832),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "${importState.processed} / ${importState.total} tracks",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFA0A0AA),
                            )
                            Text(
                                text = "${(progress * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = SpotifyGreen,
                            )
                        }
                    } else {
                        LinearProgressIndicator(
                            color = SpotifyGreen,
                            trackColor = Color(0xFF282832),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                        )
                    }
                }

                // Live / Final stats chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ImportStatPill(
                        label = "Matched",
                        value = if (importState.isImporting) importState.matchedCount else importState.importedCount,
                        accent = SpotifyGreen,
                        modifier = Modifier.weight(1f),
                    )
                    ImportStatPill(
                        label = "Skipped",
                        value = importState.skippedDuplicates,
                        accent = Color(0xFFB4B4BC),
                        modifier = Modifier.weight(1f),
                    )
                    ImportStatPill(
                        label = "Not found",
                        value = if (importState.unmatchedTracks.isNotEmpty()) {
                            importState.unmatchedTracks.size
                        } else {
                            importState.failedCount
                        },
                        accent = Color(0xFFFFB74D),
                        modifier = Modifier.weight(1f),
                    )
                }

                if (importState.warnings.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF262116),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(0.6.dp, Color(0xFFFFB74D).copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = Color(0xFFFFB74D),
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = importState.warnings.joinToString(" "),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFFFE0B2),
                            )
                        }
                    }
                }
            }
        }

        if (importState.unmatchedTracks.isNotEmpty() && !importState.isImporting) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF18181D),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.6.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Unavailable (${importState.unmatchedTracks.size})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                        )
                        TextButton(
                            onClick = onCopyUnmatched,
                            modifier = Modifier.testTag("spotify_import_copy_unmatched"),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Copy list")
                        }
                    }
                    Text(
                        text = "These tracks could not be matched to a playable public stream and were skipped safely.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF9E9EA8),
                    )
                    val visibleUnmatched = importState.unmatchedTracks.take(150)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        visibleUnmatched.forEach { item ->
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = buildString {
                                        append(item.artist)
                                        if (item.playlistName.isNotBlank()) append(" · ${item.playlistName}")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF8E8E93),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (importState.unmatchedTracks.size > visibleUnmatched.size) {
                            Text(
                                text = "+ ${importState.unmatchedTracks.size - visibleUnmatched.size} more (tap Copy list to export all)",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF8E8E93),
                            )
                        }
                    }
                }
            }
        }

        if (importState.isImporting) {
            OutlinedButton(
                onClick = onCancelImport,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("spotify_import_cancel"),
            ) {
                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Stop import")
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (importState.isError && importState.canRetry) {
                    OutlinedButton(
                        onClick = onRetryImport,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("spotify_import_retry"),
                    ) {
                        Text("Retry")
                    }
                }
                val plId = importState.importedPlaylistId
                if (!plId.isNullOrBlank() && !importState.isError) {
                    OutlinedButton(
                        onClick = { onOpenPlaylist(plId) },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("spotify_import_open_playlist"),
                    ) {
                        Text("Open Playlist")
                    }
                }
                Button(
                    onClick = onDone,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color.Black,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("spotify_import_done"),
                ) {
                    Text("Done", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ImportStatPill(
    label: String,
    value: Int,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF141418),
        modifier = modifier.border(0.6.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = accent,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF8E8E93),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LocalActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    tag: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF141418),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
            Text(title, style = MaterialTheme.typography.bodyMedium, color = Color.White)
        }
    }
}
