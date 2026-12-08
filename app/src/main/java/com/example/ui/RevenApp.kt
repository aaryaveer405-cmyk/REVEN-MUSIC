package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.domain.model.Album
import com.example.domain.model.Artist
import com.example.domain.model.Playlist
import com.example.domain.model.Track
import com.example.ui.components.AddToPlaylistSheet
import com.example.ui.components.FloatingMiniPlayer
import com.example.ui.components.PlaylistOptionsBottomSheet
import com.example.ui.components.SongOptionsBottomSheet
import com.example.ui.components.TextInputDialog
import com.example.ui.components.UpdateAvailableDialog
import com.example.ui.navigation.RevenRoute
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.CollectionDetailScreen
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.EqualizerScreen
import com.example.ui.screens.HelpUsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.HubScreen
import com.example.ui.screens.ImportOnboardingScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ListeningHistoryScreen
import com.example.ui.screens.MeetDevScreen
import com.example.ui.screens.NowPlayingScreen
import com.example.ui.screens.NowPlayingTab
import com.example.ui.screens.PlaylistDetailScreen
import com.example.ui.screens.ProfileSetupScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.TermsFullScreen
import com.example.ui.screens.TermsOnboardingScreen
import com.example.ui.screens.WelcomeScreen
import com.example.ui.screens.WrappedScreen
import com.example.ui.theme.RevenTheme

private data class BottomTabItem(
    val route: RevenRoute,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
)

@Composable
fun RevenApp(viewModel: RevenViewModel) {
    val context = LocalContext.current
    val navController = rememberNavController()

    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val settings by viewModel.playbackSettings.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val homeFeed by viewModel.homeFeed.collectAsStateWithLifecycle()
    val isHomeLoading by viewModel.isHomeLoading.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val likedTracks by viewModel.likedTracks.collectAsStateWithLifecycle()
    val downloadedTracks by viewModel.downloadedTracks.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val recentlyPlayed by viewModel.recentlyPlayed.collectAsStateWithLifecycle()
    val recentEvents by viewModel.recentHistoryEvents.collectAsStateWithLifecycle()
    val listeningStats by viewModel.listeningStats.collectAsStateWithLifecycle()
    val uniqueSongsCount by viewModel.uniqueSongsCount.collectAsStateWithLifecycle()
    val lyricsResult by viewModel.lyricsState.collectAsStateWithLifecycle()
    val isLyricsLoading by viewModel.isLyricsLoading.collectAsStateWithLifecycle()
    val importState by viewModel.importState.collectAsStateWithLifecycle()
    val detailState by viewModel.detailState.collectAsStateWithLifecycle()
    val monthlyWrapped by viewModel.monthlyWrapped.collectAsStateWithLifecycle()
    val yearlyWrapped by viewModel.yearlyWrapped.collectAsStateWithLifecycle()
    val availableUpdate by viewModel.availableUpdate.collectAsStateWithLifecycle()
    val showUpdateDialog by viewModel.showUpdateDialog.collectAsStateWithLifecycle()
    val updateCheckMessage by viewModel.updateCheckMessage.collectAsStateWithLifecycle()
    val updateDownloadState by viewModel.updateDownloadState.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    var showNowPlaying by remember { mutableStateOf(false) }
    var nowPlayingInitialTab by remember { mutableStateOf(NowPlayingTab.ARTWORK) }
    var selectedTrackForMenu by remember { mutableStateOf<Track?>(null) }
    var trackForPlaylistAdd by remember { mutableStateOf<Track?>(null) }
    var selectedPlaylistForMenu by remember { mutableStateOf<Playlist?>(null) }
    var playlistToRename by remember { mutableStateOf<Playlist?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeSnackbar()
    }

    // Request POST_NOTIFICATIONS gracefully after onboarding completes (Android 13+)
    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = {},
    )
    LaunchedEffect(userProfile.onboardingCompleted) {
        if (userProfile.onboardingCompleted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val navBackStack by navController.currentBackStackEntryAsState()
    val currentDest = navBackStack?.destination

    val isAuthOrSplashRoute = currentDest?.let { dest ->
        dest.hasRoute<RevenRoute.Splash>() ||
            dest.hasRoute<RevenRoute.Welcome>() ||
            dest.hasRoute<RevenRoute.TermsOnboarding>() ||
            dest.hasRoute<RevenRoute.ProfileSetup>() ||
            dest.hasRoute<RevenRoute.ImportOnboarding>() ||
            dest.hasRoute<RevenRoute.Wrapped>()
    } ?: true

    val tabs = remember {
        listOf(
            BottomTabItem(RevenRoute.Home, "Home", Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
            BottomTabItem(RevenRoute.Search, "Search", Icons.Rounded.Search, Icons.Outlined.Search, "nav_search"),
            BottomTabItem(RevenRoute.Library, "Library", Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic, "nav_library"),
            BottomTabItem(RevenRoute.Hub, "Hub", Icons.Rounded.Person, Icons.Outlined.Person, "nav_hub"),
        )
    }

    val openArtist: (Artist) -> Unit = { artist ->
        viewModel.loadArtistDetail(artist)
        navController.navigate(RevenRoute.CollectionDetail("artist", artist.name))
    }
    val openAlbum: (Album) -> Unit = { album ->
        viewModel.loadAlbumDetail(album)
        navController.navigate(RevenRoute.CollectionDetail("album", album.title))
    }
    val openMood: (String) -> Unit = { mood ->
        viewModel.loadMoodDetail(mood)
        navController.navigate(RevenRoute.CollectionDetail("mood", mood))
    }
    val shareTrack: (Track) -> Unit = { track ->
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "Listening to \"${track.title}\" by ${track.artist} on REVEN")
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share Song"))
    }
    val sharePlaylist: (Playlist) -> Unit = { pl ->
        val trackSummary = pl.tracks.take(5).joinToString("\n") { "• ${it.title} — ${it.artist}" }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "Playlist \"${pl.name}\" (${pl.tracks.size} tracks) on REVEN:\n$trackSummary")
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share Playlist"))
    }

    RevenTheme(
        themePreference = settings.themePreference,
        fontPreference = settings.fontPreference,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            val useNavigationRail = maxWidth >= 700.dp && !isAuthOrSplashRoute

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = {
                    SnackbarHost(hostState = snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                },
                bottomBar = {
                    if (!isAuthOrSplashRoute && !useNavigationRail) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .windowInsetsPadding(WindowInsets.navigationBars),
                        ) {
                            FloatingMiniPlayer(
                                playbackState = playbackState,
                                onExpandPlayer = {
                                    nowPlayingInitialTab = NowPlayingTab.ARTWORK
                                    showNowPlaying = true
                                },
                                onTogglePlayPause = viewModel::togglePlayPause,
                                onOpenQueue = {
                                    nowPlayingInitialTab = NowPlayingTab.QUEUE
                                    showNowPlaying = true
                                },
                            )
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                                tonalElevation = 0.dp,
                            ) {
                                tabs.forEach { tab ->
                                    val selected = currentDest?.hasRoute(tab.route::class) == true
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            navController.navigate(tab.route) {
                                                popUpTo<RevenRoute.Home> { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label,
                                            )
                                        },
                                        label = { Text(tab.label) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.primary,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        ),
                                        modifier = Modifier.testTag(tab.tag),
                                    )
                                }
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (useNavigationRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxHeight()
                                .windowInsetsPadding(WindowInsets.safeDrawing),
                        ) {
                            tabs.forEach { tab ->
                                val selected = currentDest?.hasRoute(tab.route::class) == true
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo<RevenRoute.Home> { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label,
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag(tab.tag),
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .then(if (!isAuthOrSplashRoute) Modifier.statusBarsPadding() else Modifier),
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = RevenRoute.Splash,
                            enterTransition = { fadeIn() },
                            exitTransition = { fadeOut() },
                        ) {
                            composable<RevenRoute.Splash> {
                                SplashScreen(
                                    onboardingCompleted = userProfile.onboardingCompleted,
                                    reducedMotion = settings.reducedMotion,
                                    onNavigateToHome = {
                                        navController.navigate(RevenRoute.Home) {
                                            popUpTo<RevenRoute.Splash> { inclusive = true }
                                        }
                                    },
                                    onNavigateToWelcome = {
                                        navController.navigate(RevenRoute.Welcome) {
                                            popUpTo<RevenRoute.Splash> { inclusive = true }
                                        }
                                    },
                                )
                            }

                            composable<RevenRoute.Welcome> {
                                WelcomeScreen(
                                    reducedMotion = settings.reducedMotion,
                                    onGetStarted = { navController.navigate(RevenRoute.TermsOnboarding) },
                                )
                            }

                            composable<RevenRoute.TermsOnboarding> {
                                TermsOnboardingScreen(
                                    onAgreeAndContinue = {
                                        viewModel.acceptTerms()
                                        navController.navigate(RevenRoute.ProfileSetup)
                                    },
                                    onBack = { navController.popBackStack() },
                                )
                            }

                            composable<RevenRoute.ProfileSetup> {
                                ProfileSetupScreen(
                                    onContinue = { name, listenerId, avatarUri ->
                                        viewModel.saveProfile(name, listenerId, avatarUri)
                                        navController.navigate(RevenRoute.ImportOnboarding)
                                    },
                                    onBack = { navController.popBackStack() },
                                )
                            }

                            composable<RevenRoute.ImportOnboarding> {
                                ImportOnboardingScreen(
                                    importState = importState,
                                    reducedMotion = settings.reducedMotion,
                                    onImportLink = viewModel::importPlaylistFromLink,
                                    onImportFile = viewModel::importPlaylistFromFile,
                                    onSkipOrFinish = {
                                        viewModel.clearImportState()
                                        viewModel.completeOnboarding()
                                        navController.navigate(RevenRoute.Home) {
                                            popUpTo<RevenRoute.Welcome> { inclusive = true }
                                        }
                                    },
                                )
                            }

                            composable<RevenRoute.Home> {
                                HomeScreen(
                                    userProfile = userProfile,
                                    feed = homeFeed,
                                    isLoading = isHomeLoading,
                                    playbackState = playbackState,
                                    recentlyPlayed = recentlyPlayed,
                                    listeningStats = listeningStats,
                                    reducedMotion = settings.reducedMotion,
                                    onRefresh = { viewModel.loadHomeFeed(force = true) },
                                    onTrackClick = { track, queue -> viewModel.playTrackNow(track, queue) },
                                    onTrackMore = { selectedTrackForMenu = it },
                                    onToggleLike = viewModel::toggleLike,
                                    onArtistClick = openArtist,
                                    onAlbumClick = openAlbum,
                                    onMoodClick = openMood,
                                    onResumeCurrent = viewModel::togglePlayPause,
                                    onOpenProfile = { navController.navigate(RevenRoute.Hub) },
                                    onOpenHistory = { navController.navigate(RevenRoute.History) },
                                )
                            }

                            composable<RevenRoute.Search> {
                                SearchScreen(
                                    searchState = searchState,
                                    playbackState = playbackState,
                                    onQueryChange = viewModel::onSearchQueryChange,
                                    onSubmitSearch = viewModel::submitSearch,
                                    onRemoveRecent = viewModel::removeRecentSearch,
                                    onClearRecent = viewModel::clearRecentSearches,
                                    onTrackClick = { track, queue -> viewModel.playTrackNow(track, queue) },
                                    onTrackMore = { selectedTrackForMenu = it },
                                    onToggleLike = viewModel::toggleLike,
                                    onArtistClick = openArtist,
                                    onAlbumClick = openAlbum,
                                    onExternalPlaylistClick = { pl ->
                                        openAlbum(
                                            Album(
                                                id = pl.id,
                                                title = pl.name,
                                                artist = pl.description,
                                                artworkUrl = pl.artworkUrl,
                                            )
                                        )
                                    },
                                )
                            }

                            composable<RevenRoute.Library> {
                                LibraryScreen(
                                    playlists = playlists,
                                    likedTracks = likedTracks,
                                    downloadedTracks = downloadedTracks,
                                    recentlyPlayed = recentlyPlayed,
                                    listeningStats = listeningStats,
                                    playbackState = playbackState,
                                    importState = importState,
                                    onCreatePlaylist = { name -> viewModel.createPlaylist(name) },
                                    onImportLink = viewModel::importPlaylistFromLink,
                                    onImportFile = viewModel::importPlaylistFromFile,
                                    onClearImportState = viewModel::clearImportState,
                                    onOpenPlaylist = { pl -> navController.navigate(RevenRoute.PlaylistDetail(pl.id)) },
                                    onPlaylistMore = { selectedPlaylistForMenu = it },
                                    onOpenLikedSongs = { navController.navigate(RevenRoute.LikedSongs) },
                                    onOpenDownloads = { navController.navigate(RevenRoute.Downloads) },
                                    onOpenHistory = { navController.navigate(RevenRoute.History) },
                                    onTrackClick = { track, queue -> viewModel.playTrackNow(track, queue) },
                                    onTrackMore = { selectedTrackForMenu = it },
                                    onArtistClick = openArtist,
                                    onAlbumClick = openAlbum,
                                )
                            }

                            composable<RevenRoute.Hub> {
                                HubScreen(
                                    userProfile = userProfile,
                                    listeningStats = listeningStats,
                                    availableUpdate = availableUpdate,
                                    onUpdateAvatar = viewModel::updateAvatar,
                                    onOpenWrappedMonthly = { navController.navigate(RevenRoute.Wrapped(initialYearly = false)) },
                                    onOpenWrappedYearly = { navController.navigate(RevenRoute.Wrapped(initialYearly = true)) },
                                    onOpenDownloads = { navController.navigate(RevenRoute.Downloads) },
                                    onOpenEqualizer = { navController.navigate(RevenRoute.Equalizer) },
                                    onOpenSettings = { navController.navigate(RevenRoute.Settings) },
                                    onCheckUpdates = {
                                        if (availableUpdate != null) viewModel.openUpdateDialog()
                                        else viewModel.checkForUpdates(manual = true)
                                    },
                                    onOpenAbout = { navController.navigate(RevenRoute.About) },
                                    onOpenTerms = { navController.navigate(RevenRoute.TermsFull) },
                                    onOpenMeetDev = { navController.navigate(RevenRoute.MeetDev) },
                                    onOpenHelpUs = { navController.navigate(RevenRoute.HelpUs) },
                                )
                            }

                            composable<RevenRoute.PlaylistDetail> { backStack ->
                                val route = backStack.toRoute<RevenRoute.PlaylistDetail>()
                                val playlist = playlists.find { it.id == route.playlistId }
                                PlaylistDetailScreen(
                                    playlist = playlist,
                                    playbackState = playbackState,
                                    onBack = { navController.popBackStack() },
                                    onPlayAll = { tracks, shuffle -> viewModel.playQueue(tracks, 0, shuffle) },
                                    onDownloadAll = viewModel::downloadCollection,
                                    onPlaylistMore = { selectedPlaylistForMenu = it },
                                    onTrackClick = { t, q -> viewModel.playTrackNow(t, q) },
                                    onTrackMore = { selectedTrackForMenu = it },
                                    onReorderTracks = viewModel::reorderPlaylistTracks,
                                    onRemoveTrack = viewModel::removeTrackFromPlaylist,
                                )
                            }

                            composable<RevenRoute.CollectionDetail> {
                                CollectionDetailScreen(
                                    detailState = detailState,
                                    playbackState = playbackState,
                                    onBack = { navController.popBackStack() },
                                    onPlayAll = { tracks, shuffle -> viewModel.playQueue(tracks, 0, shuffle) },
                                    onDownloadAll = viewModel::downloadCollection,
                                    onTrackClick = { t, q -> viewModel.playTrackNow(t, q) },
                                    onTrackMore = { selectedTrackForMenu = it },
                                    onToggleLike = viewModel::toggleLike,
                                )
                            }

                            composable<RevenRoute.LikedSongs> {
                                CollectionDetailScreen(
                                    detailState = DetailUiState(
                                        title = "Liked Songs",
                                        subtitle = "${likedTracks.size} favourite tracks",
                                        artworkUrl = likedTracks.firstOrNull()?.artworkUrl.orEmpty(),
                                        tracks = likedTracks,
                                        isLoading = false,
                                        errorMessage = if (likedTracks.isEmpty()) "Tap the heart icon on any song to save it here." else null,
                                    ),
                                    playbackState = playbackState,
                                    onBack = { navController.popBackStack() },
                                    onPlayAll = { tracks, shuffle -> viewModel.playQueue(tracks, 0, shuffle) },
                                    onDownloadAll = viewModel::downloadCollection,
                                    onTrackClick = { t, q -> viewModel.playTrackNow(t, q) },
                                    onTrackMore = { selectedTrackForMenu = it },
                                    onToggleLike = viewModel::toggleLike,
                                )
                            }

                            composable<RevenRoute.Downloads> {
                                DownloadsScreen(
                                    downloads = downloads,
                                    downloadedTracks = downloadedTracks,
                                    storageUsedBytes = viewModel.getDownloadsStorageBytes(),
                                    playbackState = playbackState,
                                    onBack = { navController.popBackStack() },
                                    onPlayOfflineTrack = { t, q -> viewModel.playTrackNow(t, q) },
                                    onTrackMore = { selectedTrackForMenu = it },
                                    onPauseDownload = viewModel::pauseDownload,
                                    onRetryDownload = viewModel::downloadTrack,
                                    onDeleteDownload = viewModel::deleteDownload,
                                )
                            }

                            composable<RevenRoute.History> {
                                ListeningHistoryScreen(
                                    events = recentEvents,
                                    recentlyPlayed = recentlyPlayed,
                                    playbackState = playbackState,
                                    onBack = { navController.popBackStack() },
                                    onClearHistory = viewModel::clearHistory,
                                    onTrackClick = { t, q -> viewModel.playTrackNow(t, q) },
                                    onTrackMore = { selectedTrackForMenu = it },
                                )
                            }

                            composable<RevenRoute.Settings> {
                                SettingsScreen(
                                    settings = settings,
                                    playbackState = playbackState,
                                    uniqueSongsCount = uniqueSongsCount,
                                    storageUsedBytes = viewModel.getDownloadsStorageBytes(),
                                    availableUpdate = availableUpdate,
                                    updateCheckMessage = updateCheckMessage,
                                    onBack = { navController.popBackStack() },
                                    onUpdateSettings = viewModel::updateSettings,
                                    onOpenEqualizer = { navController.navigate(RevenRoute.Equalizer) },
                                    onOpenDownloads = { navController.navigate(RevenRoute.Downloads) },
                                    onCheckUpdates = { viewModel.checkForUpdates(manual = true) },
                                    onOpenUpdatePopup = viewModel::openUpdateDialog,
                                    onOpenTerms = { navController.navigate(RevenRoute.TermsFull) },
                                    onOpenAbout = { navController.navigate(RevenRoute.About) },
                                    onOpenWrapped = { navController.navigate(RevenRoute.Wrapped(false)) },
                                )
                            }

                            composable<RevenRoute.Equalizer> {
                                EqualizerScreen(
                                    settings = settings,
                                    playbackState = playbackState,
                                    presetNames = viewModel.getEqualizerPresetNames(),
                                    onBack = { navController.popBackStack() },
                                    onToggleEnabled = { enabled ->
                                        viewModel.updateSettings { it.copy(equalizerEnabled = enabled) }
                                    },
                                    onBassChange = { strength ->
                                        viewModel.updateSettings { it.copy(bassBoostStrength = strength) }
                                    },
                                    onBandChange = viewModel::updateEqualizerBand,
                                    onSelectPreset = viewModel::applyEqualizerPreset,
                                )
                            }

                            composable<RevenRoute.Wrapped> { backStack ->
                                val route = backStack.toRoute<RevenRoute.Wrapped>()
                                WrappedScreen(
                                    monthlySummary = monthlyWrapped,
                                    yearlySummary = yearlyWrapped,
                                    initialYearly = route.initialYearly,
                                    reducedMotion = settings.reducedMotion,
                                    onClose = { navController.popBackStack() },
                                )
                            }

                            composable<RevenRoute.About> {
                                AboutScreen(
                                    onBack = { navController.popBackStack() },
                                    onOpenTerms = { navController.navigate(RevenRoute.TermsFull) },
                                    onOpenMeetDev = { navController.navigate(RevenRoute.MeetDev) },
                                )
                            }

                            composable<RevenRoute.TermsFull> {
                                TermsFullScreen(onBack = { navController.popBackStack() })
                            }

                            composable<RevenRoute.MeetDev> {
                                MeetDevScreen(onBack = { navController.popBackStack() })
                            }

                            composable<RevenRoute.HelpUs> {
                                HelpUsScreen(
                                    onBack = { navController.popBackStack() },
                                    onShowMessage = viewModel::showMessage,
                                )
                            }
                        }

                        if (useNavigationRail) {
                            FloatingMiniPlayer(
                                playbackState = playbackState,
                                onExpandPlayer = {
                                    nowPlayingInitialTab = NowPlayingTab.ARTWORK
                                    showNowPlaying = true
                                },
                                onTogglePlayPause = viewModel::togglePlayPause,
                                onOpenQueue = {
                                    nowPlayingInitialTab = NowPlayingTab.QUEUE
                                    showNowPlaying = true
                                },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 12.dp),
                            )
                        }
                    }
                }
            }

            // Playback error banner
            val playerError = playbackState.errorMessage
            if (!playerError.isNullOrBlank()) {
                Snackbar(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(16.dp),
                    action = {
                        TextButton(onClick = viewModel::dismissPlayerError) {
                            Text("Dismiss")
                        }
                    },
                ) {
                    Text(playerError)
                }
            }

            // Full-screen Now Playing overlay
            AnimatedVisibility(
                visible = showNowPlaying,
                enter = if (settings.reducedMotion) fadeIn() else slideInVertically { it } + fadeIn(),
                exit = if (settings.reducedMotion) fadeOut() else slideOutVertically { it } + fadeOut(),
            ) {
                NowPlayingScreen(
                    playbackState = playbackState,
                    playbackSettings = settings,
                    lyricsResult = lyricsResult,
                    isLyricsLoading = isLyricsLoading,
                    initialTab = nowPlayingInitialTab,
                    onCollapse = { showNowPlaying = false },
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onSkipNext = viewModel::skipNext,
                    onSkipPrevious = viewModel::skipPrevious,
                    onSeekTo = viewModel::seekTo,
                    onVolumeChange = viewModel::setVolume,
                    onToggleShuffle = viewModel::toggleShuffle,
                    onCycleRepeat = viewModel::cycleRepeatMode,
                    onToggleLike = viewModel::toggleLike,
                    onTrackMore = { selectedTrackForMenu = it },
                    onOpenEqualizer = {
                        showNowPlaying = false
                        navController.navigate(RevenRoute.Equalizer)
                    },
                    onJumpToQueueIndex = viewModel::jumpToQueueIndex,
                    onMoveQueueItem = viewModel::moveQueueItem,
                    onRemoveQueueItem = viewModel::removeQueueItem,
                    onClearQueue = viewModel::clearQueue,
                    onToggleAutoplay = { enabled ->
                        viewModel.updateSettings { it.copy(autoplayEnabled = enabled) }
                    },
                    onPlayRecommended = { track -> viewModel.playTrackNow(track) },
                    onAddRecommendedToQueue = viewModel::addToQueue,
                )
            }

            // Song Options Sheet
            selectedTrackForMenu?.let { track ->
                SongOptionsBottomSheet(
                    track = track,
                    onDismiss = { selectedTrackForMenu = null },
                    onPlay = { viewModel.playTrackNow(track) },
                    onPlayNext = { viewModel.playNextInQueue(track) },
                    onAddToQueue = { viewModel.addToQueue(track) },
                    onAddToPlaylist = {
                        selectedTrackForMenu = null
                        trackForPlaylistAdd = track
                    },
                    onDownload = { viewModel.downloadTrack(track) },
                    onShare = { shareTrack(track) },
                    onViewArtist = {
                        showNowPlaying = false
                        openArtist(Artist(id = track.artistId, name = track.artist, imageUrl = track.artworkUrl, sourceProvider = track.sourceProvider))
                    },
                    onViewAlbum = {
                        showNowPlaying = false
                        openAlbum(Album(id = track.albumId, title = track.album, artist = track.artist, artworkUrl = track.artworkUrl, sourceProvider = track.sourceProvider))
                    },
                    onToggleFavourite = { viewModel.toggleLike(track) },
                )
            }

            // Add to Playlist Sheet
            trackForPlaylistAdd?.let { track ->
                AddToPlaylistSheet(
                    playlists = playlists,
                    onDismiss = { trackForPlaylistAdd = null },
                    onSelectPlaylist = { pl -> viewModel.addTrackToPlaylist(pl.id, track) },
                    onCreateNew = { name -> viewModel.createPlaylist(name, initialTrack = track) },
                )
            }

            // Playlist Options Sheet
            selectedPlaylistForMenu?.let { pl ->
                PlaylistOptionsBottomSheet(
                    playlist = pl,
                    onDismiss = { selectedPlaylistForMenu = null },
                    onPlay = { if (pl.tracks.isNotEmpty()) viewModel.playQueue(pl.tracks, 0, false) },
                    onShuffle = { if (pl.tracks.isNotEmpty()) viewModel.playQueue(pl.tracks, 0, true) },
                    onPlayNext = { pl.tracks.reversed().forEach { viewModel.playNextInQueue(it) } },
                    onAddToQueue = { pl.tracks.forEach { viewModel.addToQueue(it) } },
                    onDownloadPlaylist = { viewModel.downloadCollection(pl.tracks, pl.name) },
                    onRename = {
                        selectedPlaylistForMenu = null
                        playlistToRename = pl
                    },
                    onTogglePin = { viewModel.togglePinPlaylist(pl.id) },
                    onShare = { sharePlaylist(pl) },
                    onDelete = { viewModel.deletePlaylist(pl.id) },
                )
            }

            // Rename Playlist Dialog
            playlistToRename?.let { pl ->
                TextInputDialog(
                    title = "Rename Playlist",
                    initialValue = pl.name,
                    placeholder = "New name",
                    confirmLabel = "Save",
                    onDismiss = { playlistToRename = null },
                    onConfirm = { newName -> viewModel.renamePlaylist(pl.id, newName) },
                )
            }

            // GitHub Update Available Dialog
            val updateInfo = availableUpdate
            if (showUpdateDialog && updateInfo != null) {
                UpdateAvailableDialog(
                    release = updateInfo,
                    downloadState = updateDownloadState,
                    onDownloadNow = viewModel::downloadUpdateApk,
                    onDismissLater = viewModel::dismissUpdateDialog,
                    onResetState = viewModel::resetUpdateDownload,
                )
            }
        }
    }
}
