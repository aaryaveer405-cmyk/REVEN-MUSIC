package com.example.ui.components

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.remote.ImportProvider
import com.example.data.remote.LocalAudioImporter
import com.example.data.remote.ProviderAuthLaunch
import com.example.data.remote.ProviderSessionState
import com.example.ui.ImportUiState
import com.example.ui.performance.LocalPerformanceConfig
import org.json.JSONObject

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

@Composable
fun AppleMusicBrandIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val beamPath = Path().apply {
            moveTo(w * 0.38f, h * 0.24f)
            lineTo(w * 0.78f, h * 0.16f)
            lineTo(w * 0.78f, h * 0.30f)
            lineTo(w * 0.38f, h * 0.38f)
            close()
        }
        drawPath(beamPath, color = Color.White)
        val stemWidth = w * 0.09f
        drawLine(
            color = Color.White,
            start = Offset(w * 0.42f, h * 0.28f),
            end = Offset(w * 0.42f, h * 0.72f),
            strokeWidth = stemWidth,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = Color.White,
            start = Offset(w * 0.74f, h * 0.20f),
            end = Offset(w * 0.74f, h * 0.64f),
            strokeWidth = stemWidth,
            cap = StrokeCap.Round,
        )
        drawCircle(color = Color.White, radius = w * 0.11f, center = Offset(w * 0.33f, h * 0.73f))
        drawCircle(color = Color.White, radius = w * 0.11f, center = Offset(w * 0.65f, h * 0.65f))
    }
}

@Composable
fun YouTubeMusicBrandIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val r = size.minDimension / 2f
        val c = Offset(r, r)
        drawCircle(
            color = Color.White,
            radius = r * 0.78f,
            center = c,
            style = Stroke(width = size.minDimension * 0.08f, join = StrokeJoin.Round),
        )
        val tri = Path().apply {
            moveTo(size.width * 0.41f, size.height * 0.31f)
            lineTo(size.width * 0.69f, size.height * 0.50f)
            lineTo(size.width * 0.41f, size.height * 0.69f)
            close()
        }
        drawPath(tri, color = Color.White)
    }
}

@Composable
fun TidalBrandIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val d = size.minDimension * 0.18f
        val cx = size.width / 2f
        val cy = size.height * 0.38f
        listOf(
            Offset(cx - d * 1.4f, cy),
            Offset(cx, cy),
            Offset(cx + d * 1.4f, cy),
            Offset(cx, cy + d * 1.4f),
        ).forEach { center ->
            val diamond = Path().apply {
                moveTo(center.x, center.y - d * 0.65f)
                lineTo(center.x + d * 0.65f, center.y)
                lineTo(center.x, center.y + d * 0.65f)
                lineTo(center.x - d * 0.65f, center.y)
                close()
            }
            drawPath(diamond, color = Color.White)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportProviderModalBottomSheet(
    importState: ImportUiState,
    providerSessions: Map<ImportProvider, ProviderSessionState>,
    onDismiss: () -> Unit,
    onClearProviderError: (ImportProvider) -> Unit,
    onLaunchProviderAuth: (ImportProvider) -> ProviderAuthLaunch,
    onCompleteAppleMusicAuth: (String) -> Unit,
    onReportAppleMusicError: (String, Boolean) -> Unit,
    onRefreshProviderPlaylists: (ImportProvider) -> Unit,
    onDisconnectProvider: (ImportProvider) -> Unit,
    onImportProviderPlaylists: (ImportProvider, Set<String>) -> Unit,
    onImportLink: (String) -> Unit,
    onImportFile: (Uri) -> Unit,
    onScanLocalMusic: () -> Unit = {},
    onImportLocalAudioFolder: (Uri) -> Unit = {},
    onImportLocalAudioFiles: (List<Uri>) -> Unit = {},
    onRetryImport: () -> Unit = {},
    initialStep: Int = 0,
    initialProvider: ImportProvider = ImportProvider.SPOTIFY,
) {
    val context = LocalContext.current
    val perfConfig = LocalPerformanceConfig.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var step by remember(initialStep, initialProvider) { mutableIntStateOf(initialStep) }
    var selectedProvider by remember(initialProvider) { mutableStateOf(initialProvider) }
    var linkInput by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var appleMusicDevTokenForWeb by remember { mutableStateOf<String?>(null) }
    var localPermissionDenied by remember { mutableStateOf(false) }

    val activeSession = providerSessions[selectedProvider]
        ?: ProviderSessionState(selectedProvider)

    // Auto-advance from Setup to Playlist Picker as soon as authentication succeeds
    LaunchedEffect(activeSession.isSignedIn, selectedProvider, step) {
        if (activeSession.isSignedIn && step == 1) {
            step = 2
            selectedIds = emptySet()
            if (activeSession.playlists.isEmpty() && !activeSession.isLoading) {
                onRefreshProviderPlaylists(selectedProvider)
            }
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) {
                onImportFile(uri)
                onDismiss()
            }
        },
    )

    val audioScanPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) {
                localPermissionDenied = false
                onScanLocalMusic()
                onDismiss()
            } else {
                localPermissionDenied = true
            }
        },
    )

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
        onResult = { uri ->
            if (uri != null) {
                onImportLocalAudioFolder(uri)
                onDismiss()
            }
        },
    )

    val localAudioFilesPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
        onResult = { uris ->
            if (uris.isNotEmpty()) {
                onImportLocalAudioFiles(uris)
                onDismiss()
            }
        },
    )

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
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                val enterDuration = if (perfConfig.reducedTransitions) 80 else 180
                val exitDuration = if (perfConfig.reducedTransitions) 60 else 120
                fadeIn(tween(enterDuration)) togetherWith fadeOut(tween(exitDuration))
            },
            label = "import_sheet_step",
        ) { currentStep ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 32.dp)
                    .testTag("import_provider_sheet"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (currentStep) {
                    0 -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF23232A)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Text(
                                text = "Select provider",
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                            )
                        }

                        ImportProvider.entries.forEach { provider ->
                            val session = providerSessions[provider] ?: ProviderSessionState(provider)
                            val cardSubtitle = if (session.isSignedIn) {
                                "Connected${session.userDisplayName?.let { " as $it" } ?: ""} · Tap to choose playlists"
                            } else {
                                provider.subtitle
                            }
                            ProviderSelectCard(
                                title = provider.displayName,
                                subtitle = cardSubtitle,
                                connected = session.isSignedIn,
                                isLoading = session.isLoading,
                                iconBg = providerGradient(provider),
                                tag = "provider_${provider.id}",
                                onClick = {
                                    selectedProvider = provider
                                    selectedIds = emptySet()
                                    onClearProviderError(provider)
                                    if (session.isSignedIn) {
                                        step = 2
                                        if (session.playlists.isEmpty() && !session.isLoading) {
                                            onRefreshProviderPlaylists(provider)
                                        }
                                    } else {
                                        step = 1
                                    }
                                },
                            ) {
                                ProviderBrandLogo(provider = provider, modifier = Modifier.size(26.dp))
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(Modifier.weight(1f).height(0.6.dp).background(Color.White.copy(alpha = 0.12f)))
                            Text("or", style = MaterialTheme.typography.bodySmall, color = Color(0xFF8E8E93))
                            Box(Modifier.weight(1f).height(0.6.dp).background(Color.White.copy(alpha = 0.12f)))
                        }

                        ProviderSelectCard(
                            title = "Import from a playlist link",
                            subtitle = "Spotify, Apple Music, YouTube, Tidal, or Deezer",
                            connected = false,
                            isLoading = false,
                            iconBg = Brush.linearGradient(listOf(Color(0xFF282832), Color(0xFF1E1E26))),
                            tag = "provider_link_import",
                            onClick = { step = 3 },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }

                        ProviderSelectCard(
                            title = "Scan local music",
                            subtitle = "Device MediaStore, folders, or MP3 / FLAC / WAV",
                            connected = false,
                            isLoading = false,
                            iconBg = Brush.linearGradient(listOf(Color(0xFF263038), Color(0xFF1A2229))),
                            tag = "provider_local_music",
                            onClick = { step = 4 },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LibraryMusic,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }

                        Spacer(Modifier.height(2.dp))
                        SheetSecondaryButton(label = "Close", tag = "import_sheet_cancel", onClick = onDismiss)
                    }

                    1 -> {
                        // Uniform Consumer Setup Screen for ALL 4 Providers — Zero Developer Inputs
                        ProviderHeaderRow(provider = selectedProvider, title = "${selectedProvider.displayName} setup")

                        Text(
                            text = "You will log in to your account. We never see your password. A web page will open.",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                        )
                        Text(
                            text = "Sign in on ${selectedProvider.displayName}'s own page. Once you're in, the page closes and your playlists show up here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF9E9EA8),
                        )

                        if (activeSession.isLoading) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF1B1B22),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                                    Text(
                                        text = "Connecting to ${selectedProvider.displayName}...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White,
                                    )
                                }
                            }
                        }

                        if (!activeSession.errorMessage.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF241B1D),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(0.7.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = activeSession.errorMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFFFB4B4),
                                    )
                                    Text(
                                        text = "Import from a playlist link instead →",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.White,
                                        modifier = Modifier
                                            .clickable {
                                                onClearProviderError(selectedProvider)
                                                step = 3
                                            }
                                            .padding(top = 2.dp)
                                            .testTag("provider_error_link_fallback"),
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(6.dp))

                        SheetPrimaryButton(
                            label = "Open sign-in",
                            enabled = !activeSession.isLoading,
                            tag = "provider_open_signin_button",
                            onClick = {
                                when (val launch = onLaunchProviderAuth(selectedProvider)) {
                                    is ProviderAuthLaunch.AppleMusicKit -> {
                                        appleMusicDevTokenForWeb = launch.developerToken
                                    }
                                    else -> Unit
                                }
                            },
                        )

                        SheetSecondaryButton(
                            label = "Back",
                            tag = "provider_setup_back",
                            onClick = {
                                onClearProviderError(selectedProvider)
                                step = 0
                            },
                        )
                    }

                    2 -> {
                        // Uniform Playlist Selector for Spotify, Apple Music, YouTube Music, and Tidal
                        ProviderHeaderRow(provider = selectedProvider, title = "What to import")

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Signed in as ${activeSession.userDisplayName ?: selectedProvider.displayName}",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = providerAccent(selectedProvider),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onRefreshProviderPlaylists(selectedProvider) },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.Refresh,
                                        contentDescription = "Refresh playlists",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        onDisconnectProvider(selectedProvider)
                                        selectedIds = emptySet()
                                        step = 1
                                    },
                                    modifier = Modifier.testTag("provider_disconnect_button"),
                                ) {
                                    Text("Disconnect", color = Color(0xFF9E9EA8))
                                }
                            }
                        }

                        if (!activeSession.errorMessage.isNullOrBlank()) {
                            Text(
                                text = activeSession.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }

                        if (activeSession.isLoading) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(color = Color.White)
                            }
                        } else if (activeSession.playlists.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color(0xFF1B1B22),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "No playlists found in this ${selectedProvider.displayName} account yet. Tap refresh or import via link.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFF8E8E93),
                                    modifier = Modifier.padding(18.dp),
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${activeSession.playlists.size} collections",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFF8E8E93),
                                )
                                Text(
                                    text = if (selectedIds.size == activeSession.playlists.size) "Deselect all" else "Select all",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White,
                                    modifier = Modifier
                                        .clickable {
                                            selectedIds = if (selectedIds.size == activeSession.playlists.size) {
                                                emptySet()
                                            } else {
                                                activeSession.playlists.map { it.id }.toSet()
                                            }
                                        }
                                        .padding(4.dp)
                                        .testTag("provider_select_all"),
                                )
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 320.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                activeSession.playlists.chunked(2).forEach { rowPair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        rowPair.forEach { pl ->
                                            val isSelected = selectedIds.contains(pl.id)
                                            Surface(
                                                shape = RoundedCornerShape(18.dp),
                                                color = Color(0xFF1C1C22),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .border(
                                                        width = if (isSelected) 1.5.dp else 0.7.dp,
                                                        color = if (isSelected) Color.White else Color.White.copy(alpha = 0.08f),
                                                        shape = RoundedCornerShape(18.dp),
                                                    )
                                                    .clip(RoundedCornerShape(18.dp))
                                                    .clickable {
                                                        selectedIds = if (isSelected) selectedIds - pl.id else selectedIds + pl.id
                                                    }
                                                    .testTag("playlist_pick_${pl.id}"),
                                            ) {
                                                Box(modifier = Modifier.padding(10.dp)) {
                                                    Column {
                                                        Box(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .height(96.dp)
                                                                .clip(RoundedCornerShape(12.dp))
                                                                .background(Color(0xFF282830)),
                                                            contentAlignment = Alignment.Center,
                                                        ) {
                                                            if (pl.isLikedCollection) {
                                                                Icon(
                                                                    imageVector = Icons.Rounded.Favorite,
                                                                    contentDescription = pl.name,
                                                                    tint = providerAccent(selectedProvider),
                                                                    modifier = Modifier.size(36.dp),
                                                                )
                                                            } else if (pl.artworkUrl.isNotBlank()) {
                                                                TrackArtwork(
                                                                    artworkUrl = pl.artworkUrl,
                                                                    contentDescription = pl.name,
                                                                    size = 96.dp,
                                                                    cornerRadius = 12.dp,
                                                                    modifier = Modifier.fillMaxWidth(),
                                                                )
                                                            } else {
                                                                Icon(
                                                                    imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                                                    contentDescription = pl.name,
                                                                    tint = Color(0xFF8E8E93),
                                                                    modifier = Modifier.size(36.dp),
                                                                )
                                                            }
                                                        }
                                                        Spacer(Modifier.height(8.dp))
                                                        Text(
                                                            text = pl.name,
                                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                                            color = Color.White,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        Text(
                                                            text = buildString {
                                                                append("${pl.trackCount} songs")
                                                                if (pl.ownerName.isNotBlank()) append(" · ${pl.ownerName}")
                                                            },
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = Color(0xFF8E8E93),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                    if (isSelected) {
                                                        Box(
                                                            modifier = Modifier
                                                                .align(Alignment.TopEnd)
                                                                .padding(4.dp)
                                                                .size(24.dp)
                                                                .clip(CircleShape)
                                                                .background(Color.White),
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
                                        if (rowPair.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        SheetPrimaryButton(
                            label = if (selectedIds.isNotEmpty()) "Import ${selectedIds.size}" else "Choose what to import",
                            enabled = selectedIds.isNotEmpty() && !activeSession.isLoading,
                            tag = "provider_import_selected_button",
                            onClick = {
                                onImportProviderPlaylists(selectedProvider, selectedIds)
                                onDismiss()
                            },
                        )
                        SheetSecondaryButton(label = "Back", tag = "provider_picker_back", onClick = { step = 0 })
                    }

                    3 -> {
                        Text(
                            text = "Import from a playlist link",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                        )
                        Text(
                            text = "Paste a public playlist link from Spotify, Apple Music, YouTube Music, Tidal, or Deezer — or pick a CSV / M3U file.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF8E8E93),
                        )
                        OutlinedTextField(
                            value = linkInput,
                            onValueChange = { linkInput = it },
                            placeholder = { Text("https://open.spotify.com/playlist/...") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("import_link_input"),
                        )
                        Button(
                            onClick = {
                                onImportLink(linkInput)
                                onDismiss()
                            },
                            enabled = linkInput.isNotBlank() && !importState.isImporting,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("import_link_submit"),
                        ) {
                            if (importState.isImporting) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                            }
                            Text("Import Playlist")
                        }
                        OutlinedButton(
                            onClick = { filePicker.launch(arrayOf("text/*", "audio/x-mpegurl", "*/*")) },
                            enabled = !importState.isImporting,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("import_file_button"),
                        ) {
                            Text("Choose CSV / M3U File")
                        }
                        if (importState.isImporting && importState.total > 0) {
                            LinearProgressIndicator(
                                progress = { (importState.processed.toFloat() / importState.total).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (importState.statusMessage != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = importState.statusMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (importState.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f),
                                )
                                if (importState.isError && importState.canRetry) {
                                    TextButton(
                                        onClick = {
                                            onRetryImport()
                                            onDismiss()
                                        },
                                        modifier = Modifier.testTag("import_sheet_retry"),
                                    ) {
                                        Text("Retry")
                                    }
                                }
                            }
                        }
                        SheetSecondaryButton(label = "Back", tag = "import_link_back", onClick = { step = 0 })
                    }

                    4 -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF232C34)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LibraryMusic,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Text(
                                text = "Scan local music",
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                            )
                        }
                        Text(
                            text = "Scan your device storage automatically or choose a music folder or individual MP3, FLAC, AAC, M4A, WAV, OGG, or OPUS files.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF9E9EA8),
                        )

                        if (localPermissionDenied) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF241B1D),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(0.7.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
                            ) {
                                Text(
                                    text = "Audio permission was declined. You can still pick a music folder or files below without granting full storage access.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFFFB4B4),
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }

                        ProviderSelectCard(
                            title = "Scan device music",
                            subtitle = "Read audio library from MediaStore & keep it synced",
                            connected = false,
                            isLoading = false,
                            iconBg = Brush.linearGradient(listOf(Color(0xFF263038), Color(0xFF1A2229))),
                            tag = "local_scan_mediastore",
                            onClick = {
                                if (LocalAudioImporter.hasAudioScanPermission(context)) {
                                    localPermissionDenied = false
                                    onScanLocalMusic()
                                    onDismiss()
                                } else {
                                    audioScanPermissionLauncher.launch(LocalAudioImporter.requiredAudioPermission())
                                }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LibraryMusic,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }

                        ProviderSelectCard(
                            title = "Choose music folder",
                            subtitle = "Scan an entire folder & subfolders (no extra permission)",
                            connected = false,
                            isLoading = false,
                            iconBg = Brush.linearGradient(listOf(Color(0xFF282832), Color(0xFF1E1E26))),
                            tag = "local_scan_folder",
                            onClick = { folderPicker.launch(null) },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }

                        ProviderSelectCard(
                            title = "Pick audio files",
                            subtitle = "Select specific MP3, FLAC, M4A, or WAV tracks",
                            connected = false,
                            isLoading = false,
                            iconBg = Brush.linearGradient(listOf(Color(0xFF282832), Color(0xFF1E1E26))),
                            tag = "local_pick_files",
                            onClick = { localAudioFilesPicker.launch(arrayOf("audio/*")) },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AudioFile,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }

                        SheetSecondaryButton(label = "Back", tag = "local_import_back", onClick = { step = 0 })
                    }
                }
            }
        }
    }

    // In-app Official Apple MusicKit Web Authorization Sheet (only shown when APPLE_MUSIC_DEVELOPER_TOKEN is configured)
    appleMusicDevTokenForWeb?.let { devToken ->
        AppleMusicKitAuthDialog(
            developerToken = devToken,
            onSuccess = { userToken ->
                appleMusicDevTokenForWeb = null
                onCompleteAppleMusicAuth(userToken)
            },
            onCancel = {
                appleMusicDevTokenForWeb = null
                onReportAppleMusicError("Apple Music sign-in cancelled.", true)
            },
            onError = { err ->
                appleMusicDevTokenForWeb = null
                onReportAppleMusicError(err, false)
            },
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun AppleMusicKitAuthDialog(
    developerToken: String,
    onSuccess: (String) -> Unit,
    onCancel: () -> Unit,
    onError: (String) -> Unit,
) {
    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF141418),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 32.dp)
                .height(480.dp),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    ProviderHeaderRow(provider = ImportProvider.APPLE_MUSIC, title = "Sign in to Apple Music")
                    IconButton(onClick = onCancel) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }
                }
                AndroidView(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            webChromeClient = WebChromeClient()
                            webViewClient = WebViewClient()
                            addJavascriptInterface(
                                object {
                                    @JavascriptInterface
                                    fun onAuthorized(token: String) {
                                        post { onSuccess(token) }
                                    }

                                    @JavascriptInterface
                                    fun onFailed(reason: String) {
                                        post { onError(reason.ifBlank { "Apple Music sign-in failed." }) }
                                    }
                                },
                                "RevenAppleBridge",
                            )
                            val quotedToken = JSONObject.quote(developerToken)
                            val html = """
                                <!doctype html>
                                <html>
                                <head>
                                  <meta name="viewport" content="width=device-width,initial-scale=1"/>
                                  <script src="https://js-cdn.music.apple.com/musickit/v3/musickit.js"></script>
                                  <style>
                                    body { background:#141418; color:#fff; font-family:sans-serif; display:flex; flex-direction:column; align-items:center; justify-content:center; height:100vh; margin:0; text-align:center; padding:24px; }
                                    button { background:#FA243C; color:#fff; border:none; border-radius:24px; padding:14px 28px; font-size:15px; font-weight:700; margin-top:16px; }
                                  </style>
                                </head>
                                <body>
                                  <div id="status">Connecting with Apple Music...</div>
                                  <button id="btn" style="display:none" onclick="auth()">Continue with Apple Account</button>
                                  <script>
                                    async function auth() {
                                      try {
                                        const music = await MusicKit.configure({
                                          developerToken: $quotedToken,
                                          app: { name: 'REVEN', build: '8.70.00' }
                                        });
                                        const userToken = await music.authorize();
                                        if (userToken) RevenAppleBridge.onAuthorized(userToken);
                                        else RevenAppleBridge.onFailed('Sign-in was cancelled.');
                                      } catch (e) {
                                        RevenAppleBridge.onFailed((e && e.message) ? e.message : 'Unable to authorize Apple Music.');
                                      }
                                    }
                                    document.addEventListener('musickitloaded', auth);
                                    setTimeout(function() { document.getElementById('btn').style.display='inline-block'; }, 1600);
                                  </script>
                                </body>
                                </html>
                            """.trimIndent()
                            loadDataWithBaseURL("https://music.apple.com", html, "text/html", "UTF-8", null)
                        }
                    },
                )
            }
        }
    }
}

fun providerGradient(provider: ImportProvider): Brush = when (provider) {
    ImportProvider.SPOTIFY -> Brush.linearGradient(listOf(Color(0xFF1DB954), Color(0xFF159B43)))
    ImportProvider.APPLE_MUSIC -> Brush.linearGradient(listOf(Color(0xFFFA243C), Color(0xFFE0185A)))
    ImportProvider.YOUTUBE_MUSIC -> Brush.linearGradient(listOf(Color(0xFFFF1A1A), Color(0xFFCC0000)))
    ImportProvider.TIDAL -> Brush.linearGradient(listOf(Color(0xFF101014), Color(0xFF000000)))
}

fun providerAccent(provider: ImportProvider): Color = when (provider) {
    ImportProvider.SPOTIFY -> Color(0xFF1DB954)
    ImportProvider.APPLE_MUSIC -> Color(0xFFFA243C)
    ImportProvider.YOUTUBE_MUSIC -> Color(0xFFFF3B30)
    ImportProvider.TIDAL -> Color.White
}

@Composable
fun ProviderBrandLogo(provider: ImportProvider, modifier: Modifier = Modifier) {
    when (provider) {
        ImportProvider.SPOTIFY -> SpotifyBrandIcon(modifier)
        ImportProvider.APPLE_MUSIC -> AppleMusicBrandIcon(modifier)
        ImportProvider.YOUTUBE_MUSIC -> YouTubeMusicBrandIcon(modifier)
        ImportProvider.TIDAL -> TidalBrandIcon(modifier)
    }
}

@Composable
private fun ProviderHeaderRow(provider: ImportProvider, title: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(providerGradient(provider)),
            contentAlignment = Alignment.Center,
        ) {
            ProviderBrandLogo(provider = provider, modifier = Modifier.size(18.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ProviderSelectCard(
    title: String,
    subtitle: String,
    connected: Boolean,
    isLoading: Boolean,
    iconBg: Brush,
    tag: String,
    onClick: () -> Unit,
    iconContent: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
        label = "provider_card_press",
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF1B1B20),
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .border(
                width = 0.7.dp,
                color = if (connected) Color(0xFF1DB954).copy(alpha = 0.45f) else Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(18.dp),
            )
            .clip(RoundedCornerShape(18.dp))
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .testTag(tag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                iconContent()
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                    if (connected) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color(0xFF1DB954).copy(alpha = 0.18f),
                        ) {
                            Text(
                                text = "Connected",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color(0xFF1DB954),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF8E8E93),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
            }
        }
    }
}

@Composable
private fun SheetPrimaryButton(
    label: String,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = if (enabled) Color.White else Color(0xFF2A2A32),
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(28.dp))
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .testTag(tag),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = if (enabled) Color.Black else Color(0xFF8E8E93),
            )
        }
    }
}

@Composable
private fun SheetSecondaryButton(
    label: String,
    tag: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = Color(0xFF24242A),
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(28.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
            )
        }
    }
}
