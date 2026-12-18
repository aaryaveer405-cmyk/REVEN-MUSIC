package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.remote.ImportService
import com.example.data.remote.SpotifyLibraryStatus
import com.example.domain.model.Album
import com.example.domain.model.Artist
import com.example.domain.model.Playlist
import com.example.domain.model.Track
import com.example.ui.components.AddToPlaylistSheet
import com.example.ui.components.FloatingMiniPlayer
import com.example.ui.components.PlaylistOptionsBottomSheet
import com.example.ui.components.ServiceCaptureDialog
import com.example.ui.components.SleepTimerModalSheet
import com.example.ui.components.SongOptionsBottomSheet
import com.example.ui.components.SourceSwitcherSheet
import com.example.ui.components.SpotifyImportModalBottomSheet
import com.example.ui.components.TextInputDialog
import com.example.ui.components.UpdateAvailableDialog
import com.example.ui.components.clearServiceWebSession
import com.example.ui.components.formatDurationMs
import com.example.ui.components.pressScale
import com.example.ui.navigation.RevenRoute
import com.example.ui.performance.LocalPerformanceConfig
import com.example.ui.theme.ObsidianHairline
import com.example.ui.theme.ObsidianSurfaceGlass
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.CollectionDetailScreen
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.EqualizerScreen
import com.example.ui.screens.HelpUsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.HubScreen
import com.example.ui.screens.ImportOnboardingScreen
import com.example.ui.screens.LibraryCategoryScreen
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

private fun NavDestination?.topTabIndex(): Int? = when {
    this == null -> null
    hasRoute<RevenRoute.Home>() -> 0
    hasRoute<RevenRoute.Search>() -> 1
    hasRoute<RevenRoute.Library>() -> 2
    hasRoute<RevenRoute.Hub>() -> 3
    else -> null
}

private fun NavDestination?.inferredTabSection(): Int? = when {
    this == null -> null
    hasRoute<RevenRoute.Home>() -> 0
    hasRoute<RevenRoute.Search>() -> 1
    hasRoute<RevenRoute.Library>() ||
        hasRoute<RevenRoute.LibraryCategory>() ||
        hasRoute<RevenRoute.PlaylistDetail>() ||
        hasRoute<RevenRoute.LikedSongs>() ||
        hasRoute<RevenRoute.Downloads>() ||
        hasRoute<RevenRoute.History>() -> 2
    hasRoute<RevenRoute.Hub>() ||
        hasRoute<RevenRoute.Settings>() ||
        hasRoute<RevenRoute.Equalizer>() ||
        hasRoute<RevenRoute.About>() ||
        hasRoute<RevenRoute.TermsFull>() ||
        hasRoute<RevenRoute.MeetDev>() ||
        hasRoute<RevenRoute.HelpUs>() -> 3
    else -> null
}

internal data class BottomTabItem(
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
    val playbackState by viewModel.structuralPlaybackState.collectAsStateWithLifecycle()
    val homeFeed by viewModel.homeFeed.collectAsStateWithLifecycle()
    val isHomeLoading by viewModel.isHomeLoading.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val likedTracks by viewModel.likedTracks.collectAsStateWithLifecycle()
    val downloadedTracks by viewModel.downloadedTracks.collectAsStateWithLifecycle()
    val cachedTracks by viewModel.cachedTracks.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val recentlyPlayed by viewModel.recentlyPlayed.collectAsStateWithLifecycle()
    val recentEvents by viewModel.recentHistoryEvents.collectAsStateWithLifecycle()
    val listeningStats by viewModel.listeningStats.collectAsStateWithLifecycle()
    val uniqueSongsCount by viewModel.uniqueSongsCount.collectAsStateWithLifecycle()
    val lyricsResult by viewModel.lyricsState.collectAsStateWithLifecycle()
    val isLyricsLoading by viewModel.isLyricsLoading.collectAsStateWithLifecycle()
    val detailState by viewModel.detailState.collectAsStateWithLifecycle()
    val monthlyWrapped by viewModel.monthlyWrapped.collectAsStateWithLifecycle()
    val yearlyWrapped by viewModel.yearlyWrapped.collectAsStateWithLifecycle()
    val availableUpdate by viewModel.availableUpdate.collectAsStateWithLifecycle()
    val showUpdateDialog by viewModel.showUpdateDialog.collectAsStateWithLifecycle()
    val updateCheckMessage by viewModel.updateCheckMessage.collectAsStateWithLifecycle()
    val updateDownloadState by viewModel.updateDownloadState.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val forgottenFavorites by viewModel.forgottenFavorites.collectAsStateWithLifecycle()
    val alternativeSources by viewModel.alternativeSources.collectAsStateWithLifecycle()
    val isLoadingSources by viewModel.isLoadingSources.collectAsStateWithLifecycle()
    val isMiniPlayerDismissed by viewModel.isMiniPlayerDismissed.collectAsStateWithLifecycle()
    val performanceConfig by viewModel.performanceConfig.collectAsStateWithLifecycle()
    val spotifySession by viewModel.spotifySession.collectAsStateWithLifecycle()
    val spotifyPlaylistPreview by viewModel.spotifyPlaylistPreview.collectAsStateWithLifecycle()
    val importState by viewModel.importState.collectAsStateWithLifecycle()

    var showNowPlaying by remember { mutableStateOf(false) }
    var nowPlayingInitialTab by remember { mutableStateOf(NowPlayingTab.ARTWORK) }
    var selectedTrackForMenu by remember { mutableStateOf<Track?>(null) }
    var trackForPlaylistAdd by remember { mutableStateOf<Track?>(null) }
    var trackForSourceSwitch by remember { mutableStateOf<Track?>(null) }
    var selectedPlaylistForMenu by remember { mutableStateOf<Playlist?>(null) }
    var playlistToRename by remember { mutableStateOf<Playlist?>(null) }
    var showGlobalSleepTimerSheet by remember { mutableStateOf(false) }
    var showSpotifyImportSheet by remember { mutableStateOf(false) }
    var showSpotifyCaptureDialog by remember { mutableStateOf(false) }

    val view = LocalView.current
    DisposableEffect(playbackState.keepScreenOn) {
        val prev = view.keepScreenOn
        view.keepScreenOn = playbackState.keepScreenOn
        onDispose { view.keepScreenOn = prev }
    }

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

    var selectedRootTab by rememberSaveable { mutableIntStateOf(0) }
    var visitedTabMask by rememberSaveable { mutableIntStateOf(1) }

    val openRootTab: (Int) -> Unit = { index ->
        val targetIndex = index.coerceIn(0, tabs.lastIndex)
        selectedRootTab = targetIndex
        visitedTabMask = visitedTabMask or (1 shl targetIndex)
        if (currentDest?.hasRoute<RevenRoute.Home>() != true) {
            navController.popBackStack<RevenRoute.Home>(inclusive = false)
        }
    }

    val isOnRootStage = currentDest?.hasRoute<RevenRoute.Home>() == true
    val barActiveIndex = if (isOnRootStage) {
        selectedRootTab
    } else {
        (currentDest.topTabIndex() ?: currentDest.inferredTabSection() ?: selectedRootTab)
            .coerceIn(0, tabs.lastIndex)
    }

    BackHandler(enabled = isOnRootStage && selectedRootTab != 0 && !showNowPlaying) {
        openRootTab(0)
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

    val startSpotifyAuth: () -> Unit = {
        viewModel.prepareSpotifySignIn(
            onLaunchPkce = { authUri ->
                val intent = Intent(Intent.ACTION_VIEW, authUri).apply {
                    addCategory(Intent.CATEGORY_BROWSABLE)
                }
                val started = runCatching {
                    context.startActivity(intent)
                    true
                }.getOrDefault(false)
                if (!started) {
                    viewModel.clearSpotifyError()
                    showSpotifyCaptureDialog = true
                }
            },
            onLaunchWebCapture = {
                showSpotifyCaptureDialog = true
            },
        )
    }

    RevenTheme(
        themePreference = settings.themePreference,
        fontPreference = settings.fontPreference,
    ) {
        CompositionLocalProvider(LocalPerformanceConfig provides performanceConfig) {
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
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(bottom = if (!isAuthOrSplashRoute && !useNavigationRail) 156.dp else 16.dp),
                    ) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = Color(0xFF1C1C22),
                            contentColor = Color.White,
                        )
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
                            tabs.forEachIndexed { index, tab ->
                                val selected = barActiveIndex == index
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { openRootTab(index) },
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
                        val minimalMotion = settings.reducedMotion || performanceConfig.reducedTransitions
                        NavHost(
                            navController = navController,
                            startDestination = RevenRoute.Splash,
                            enterTransition = {
                                if (minimalMotion) {
                                    fadeIn(tween(80))
                                } else {
                                    val fromTab = initialState.destination.topTabIndex()
                                    val toTab = targetState.destination.topTabIndex()
                                    if (fromTab != null && toTab != null) {
                                        val dir = if (toTab >= fromTab) 1 else -1
                                        slideInHorizontally(
                                            animationSpec = tween(210, easing = FastOutSlowInEasing),
                                        ) { width -> (width * 0.055f * dir).toInt() } +
                                            fadeIn(tween(185, easing = FastOutSlowInEasing))
                                    } else {
                                        slideInHorizontally(
                                            animationSpec = tween(230, easing = FastOutSlowInEasing),
                                        ) { width -> (width * 0.12f).toInt() } +
                                            fadeIn(tween(190, easing = FastOutSlowInEasing))
                                    }
                                }
                            },
                            exitTransition = {
                                if (minimalMotion) {
                                    fadeOut(tween(70))
                                } else {
                                    val fromTab = initialState.destination.topTabIndex()
                                    val toTab = targetState.destination.topTabIndex()
                                    if (fromTab != null && toTab != null) {
                                        val dir = if (toTab >= fromTab) -1 else 1
                                        slideOutHorizontally(
                                            animationSpec = tween(190, easing = FastOutSlowInEasing),
                                        ) { width -> (width * 0.045f * dir).toInt() } +
                                            fadeOut(tween(150, easing = FastOutSlowInEasing))
                                    } else {
                                        fadeOut(tween(155, easing = FastOutSlowInEasing))
                                    }
                                }
                            },
                            popEnterTransition = {
                                if (minimalMotion) {
                                    fadeIn(tween(80))
                                } else {
                                    slideInHorizontally(
                                        animationSpec = tween(210, easing = FastOutSlowInEasing),
                                    ) { width -> -(width * 0.08f).toInt() } +
                                        fadeIn(tween(180, easing = FastOutSlowInEasing))
                                }
                            },
                            popExitTransition = {
                                if (minimalMotion) {
                                    fadeOut(tween(70))
                                } else {
                                    slideOutHorizontally(
                                        animationSpec = tween(210, easing = FastOutSlowInEasing),
                                    ) { width -> (width * 0.14f).toInt() } +
                                        fadeOut(tween(170, easing = FastOutSlowInEasing))
                                }
                            },
                        ) {
                            composable<RevenRoute.Splash> {
                                SplashScreen(
                                    onboardingCompleted = viewModel.isOnboardingCompleted(),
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
                                    spotifySession = spotifySession,
                                    importState = importState,
                                    onOpenSpotifySignIn = startSpotifyAuth,
                                    onRefreshPlaylists = viewModel::verifyAndLoadSpotifyPlaylists,
                                    onDisconnectSpotify = {
                                        clearServiceWebSession(ImportService.SPOTIFY)
                                        viewModel.disconnectSpotify()
                                    },
                                    onImportSelectedPlaylists = viewModel::importSelectedSpotifyPlaylists,
                                    onImportLink = viewModel::importPlaylistFromLink,
                                    onImportFile = viewModel::importPlaylistFromFile,
                                    onCancelImport = viewModel::cancelImport,
                                    onRetryImport = viewModel::retryLastImport,
                                    onClearImportState = viewModel::clearImportState,
                                    onShowMessage = viewModel::showMessage,
                                    onContinue = {
                                        viewModel.completeOnboarding()
                                        navController.navigate(RevenRoute.Home) {
                                            popUpTo<RevenRoute.Welcome> { inclusive = true }
                                        }
                                    },
                                    onBack = { navController.popBackStack() },
                                    playlistPreviewState = spotifyPlaylistPreview,
                                    onInspectPlaylist = viewModel::openSpotifyPlaylistPreview,
                                    onClosePlaylistPreview = viewModel::closeSpotifyPlaylistPreview,
                                )
                            }

                            composable<RevenRoute.Home> {
                                RevenRootTabStage(
                                    selectedTab = selectedRootTab,
                                    visitedTabMask = visitedTabMask,
                                    reducedMotion = minimalMotion,
                                    homeContent = {
                                        val recentlyAddedTracks = remember(downloadedTracks, likedTracks, playlists) {
                                            (downloadedTracks + likedTracks + playlists.flatMap { it.tracks })
                                                .distinctBy { it.id }
                                                .take(16)
                                        }
                                        HomeScreen(
                                            userProfile = userProfile,
                                            feed = homeFeed,
                                            isLoading = isHomeLoading,
                                            playbackState = playbackState,
                                            recentlyPlayed = recentlyPlayed,
                                            recentlyAdded = recentlyAddedTracks,
                                            playlists = playlists,
                                            forgottenFavorites = forgottenFavorites,
                                            listeningStats = listeningStats,
                                            reducedMotion = minimalMotion,
                                            onRefresh = { viewModel.loadHomeFeed(force = true) },
                                            onTrackClick = { track, queue -> viewModel.playTrackNow(track, queue) },
                                            onTrackMore = { selectedTrackForMenu = it },
                                            onToggleLike = viewModel::toggleLike,
                                            onArtistClick = openArtist,
                                            onAlbumClick = openAlbum,
                                            onMoodClick = openMood,
                                            onOpenPlaylist = { pl -> navController.navigate(RevenRoute.PlaylistDetail(pl.id)) },
                                            onResumeCurrent = viewModel::togglePlayPause,
                                            onOpenProfile = { openRootTab(3) },
                                            onOpenHistory = { navController.navigate(RevenRoute.History) },
                                        )
                                    },
                                    searchContent = {
                                        val categoryPreviews = remember(homeFeed, recentlyPlayed) {
                                            (homeFeed.quickPicks + homeFeed.trending + recentlyPlayed)
                                                .mapNotNull { it.artworkUrl.takeIf(String::isNotBlank) }
                                                .distinct()
                                        }
                                        SearchScreen(
                                            searchState = searchState,
                                            playbackState = playbackState,
                                            userAvatarUri = userProfile.avatarUri,
                                            categoryPreviewArtworks = categoryPreviews,
                                            onQueryChange = viewModel::onSearchQueryChange,
                                            onSubmitSearch = viewModel::submitSearch,
                                            onRemoveRecent = viewModel::removeRecentSearch,
                                            onClearRecent = viewModel::clearRecentSearches,
                                            onTrackClick = { track, queue -> viewModel.playTrackNow(track, queue) },
                                            onTrackMore = { selectedTrackForMenu = it },
                                            onToggleLike = viewModel::toggleLike,
                                            onArtistClick = openArtist,
                                            onAlbumClick = openAlbum,
                                            onMoodClick = openMood,
                                            onOpenProfile = { openRootTab(3) },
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
                                    },
                                    libraryContent = {
                                        LibraryScreen(
                                            playlists = playlists,
                                            likedTracks = likedTracks,
                                            downloadedTracks = downloadedTracks,
                                            cachedTracks = cachedTracks,
                                            recentlyPlayed = recentlyPlayed,
                                            listeningStats = listeningStats,
                                            playbackState = playbackState,
                                            userAvatarUri = userProfile.avatarUri,
                                            spotifyConnected = spotifySession.isSignedIn &&
                                                spotifySession.libraryStatus != SpotifyLibraryStatus.AUTH_EXPIRED &&
                                                spotifySession.libraryStatus != SpotifyLibraryStatus.INSUFFICIENT_PERMISSIONS,
                                            onOpenImport = { showSpotifyImportSheet = true },
                                            onOpenProfile = { openRootTab(3) },
                                            onOpenLibraryCategory = { category ->
                                                navController.navigate(RevenRoute.LibraryCategory(category))
                                            },
                                            onCreatePlaylist = { name -> viewModel.createPlaylist(name) },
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
                                    },
                                    hubContent = {
                                        HubScreen(
                                            userProfile = userProfile,
                                            listeningStats = listeningStats,
                                            availableUpdate = availableUpdate,
                                            onUpdateAvatar = viewModel::updateAvatar,
                                            onUpdateUserName = viewModel::updateUserName,
                                            onShowMessage = viewModel::showMessage,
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
                                    },
                                )
                            }

                            composable<RevenRoute.Search> {
                                LaunchedEffect(Unit) { openRootTab(1) }
                            }

                            composable<RevenRoute.Library> {
                                LaunchedEffect(Unit) { openRootTab(2) }
                            }

                            composable<RevenRoute.LibraryCategory> { backStack ->
                                val route = backStack.toRoute<RevenRoute.LibraryCategory>()
                                val allLibraryTracks = remember(
                                    likedTracks,
                                    downloadedTracks,
                                    playlists,
                                ) {
                                    (likedTracks + downloadedTracks + playlists.flatMap { it.tracks })
                                        .distinctBy { it.id }
                                }
                                LibraryCategoryScreen(
                                    category = route.category,
                                    allTracks = allLibraryTracks,
                                    playlists = playlists,
                                    playbackState = playbackState,
                                    onBack = { navController.popBackStack() },
                                    onPlayAll = { tracks, shuffle -> viewModel.playQueue(tracks, 0, shuffle) },
                                    onTrackClick = { t, q -> viewModel.playTrackNow(t, q) },
                                    onTrackMore = { selectedTrackForMenu = it },
                                    onToggleLike = viewModel::toggleLike,
                                    onOpenPlaylist = { pl -> navController.navigate(RevenRoute.PlaylistDetail(pl.id)) },
                                    onPlaylistMore = { selectedPlaylistForMenu = it },
                                    onArtistClick = openArtist,
                                    onAlbumClick = openAlbum,
                                    onCreatePlaylist = { name -> viewModel.createPlaylist(name) },
                                )
                            }

                            composable<RevenRoute.Hub> {
                                LaunchedEffect(Unit) { openRootTab(3) }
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
                                    deviceCapabilities = viewModel.deviceCapabilities,
                                    performanceConfig = performanceConfig,
                                    userAvatarUri = userProfile.avatarUri,
                                    spotifySession = spotifySession,
                                    onOpenSpotifyImport = { showSpotifyImportSheet = true },
                                    onDisconnectSpotify = {
                                        clearServiceWebSession(ImportService.SPOTIFY)
                                        viewModel.disconnectSpotify()
                                    },
                                    onOpenProfile = { openRootTab(3) },
                                    onClearImageCache = viewModel::clearImageCache,
                                    onClearTempCache = viewModel::clearTemporaryCache,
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
                                MeetDevScreen(
                                    onBack = { navController.popBackStack() },
                                    onOpenHelpUs = { navController.navigate(RevenRoute.HelpUs) },
                                )
                            }

                            composable<RevenRoute.HelpUs> {
                                HelpUsScreen(
                                    onBack = { navController.popBackStack() },
                                    onShowMessage = viewModel::showMessage,
                                )
                            }
                        }

                        if (!isAuthOrSplashRoute && !useNavigationRail) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                Color.Transparent,
                                                Color.Black.copy(alpha = 0.68f),
                                                Color.Black.copy(alpha = 0.94f),
                                            )
                                        )
                                    )
                                    .windowInsetsPadding(WindowInsets.navigationBars),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 8.dp),
                                ) {
                                    FloatingMiniPlayer(
                                        playbackState = playbackState,
                                        isDismissed = isMiniPlayerDismissed,
                                        onDismiss = viewModel::dismissMiniPlayer,
                                        onExpandPlayer = {
                                            nowPlayingInitialTab = NowPlayingTab.ARTWORK
                                            showNowPlaying = true
                                        },
                                        onTogglePlayPause = viewModel::togglePlayPause,
                                        onOpenQueue = {
                                            nowPlayingInitialTab = NowPlayingTab.QUEUE
                                            showNowPlaying = true
                                        },
                                        onSkipNext = viewModel::skipNext,
                                        onSkipPrevious = viewModel::skipPrevious,
                                        positionMsFlow = viewModel.playbackPositionMs,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    RevenFloatingBottomBar(
                                        tabs = tabs,
                                        activeIndex = barActiveIndex,
                                        reducedMotion = minimalMotion,
                                        onSelectTab = openRootTab,
                                    )
                                }
                            }
                        }

                        if (useNavigationRail) {
                            FloatingMiniPlayer(
                                playbackState = playbackState,
                                isDismissed = isMiniPlayerDismissed,
                                onDismiss = viewModel::dismissMiniPlayer,
                                onExpandPlayer = {
                                    nowPlayingInitialTab = NowPlayingTab.ARTWORK
                                    showNowPlaying = true
                                },
                                onTogglePlayPause = viewModel::togglePlayPause,
                                onOpenQueue = {
                                    nowPlayingInitialTab = NowPlayingTab.QUEUE
                                    showNowPlaying = true
                                },
                                onSkipNext = viewModel::skipNext,
                                onSkipPrevious = viewModel::skipPrevious,
                                positionMsFlow = viewModel.playbackPositionMs,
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
                enter = if (settings.reducedMotion || performanceConfig.reducedTransitions) {
                    fadeIn(tween(110))
                } else {
                    slideInVertically(tween(290, easing = FastOutSlowInEasing)) { it } +
                        fadeIn(tween(220, easing = FastOutSlowInEasing))
                },
                exit = if (settings.reducedMotion || performanceConfig.reducedTransitions) {
                    fadeOut(tween(90))
                } else {
                    slideOutVertically(tween(250, easing = FastOutSlowInEasing)) { it } +
                        fadeOut(tween(190, easing = FastOutSlowInEasing))
                },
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
                    onClearQueue = {
                        viewModel.clearQueue()
                        showNowPlaying = false
                    },
                    onToggleAutoplay = { enabled ->
                        viewModel.updateSettings { it.copy(autoplayEnabled = enabled) }
                    },
                    onPlayRecommended = { track -> viewModel.playTrackNow(track) },
                    onAddRecommendedToQueue = viewModel::addToQueue,
                    onSelectPlayerStyle = { style ->
                        viewModel.updateSettings { it.copy(playerStyle = style) }
                    },
                    onSetSleepTimerMinutes = viewModel::setSleepTimerMinutes,
                    onSetSleepTimerEndOfTrack = viewModel::setSleepTimerEndOfTrack,
                    onCancelSleepTimer = viewModel::cancelSleepTimer,
                    positionMsFlow = viewModel.playbackPositionMs,
                )
            }

            // Song Options Sheet
            selectedTrackForMenu?.let { track ->
                val sleepLabel = when {
                    playbackState.sleepTimerEndOfTrack -> "End of track"
                    playbackState.sleepTimerRemainingMs != null -> formatDurationMs(playbackState.sleepTimerRemainingMs!!)
                    else -> null
                }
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
                    onSwitchSource = {
                        selectedTrackForMenu = null
                        trackForSourceSwitch = track
                        viewModel.loadAlternativeSources(track)
                    },
                    onStartRadio = { viewModel.startRadio(track) },
                    volume = playbackState.volume,
                    onVolumeChange = viewModel::setVolume,
                    keepScreenOn = playbackState.keepScreenOn,
                    onToggleKeepScreenOn = viewModel::toggleKeepScreenOn,
                    sleepTimerLabel = sleepLabel,
                    onOpenSleepTimer = { showGlobalSleepTimerSheet = true },
                )
            }

            if (showGlobalSleepTimerSheet) {
                SleepTimerModalSheet(
                    remainingMs = playbackState.sleepTimerRemainingMs,
                    endOfTrack = playbackState.sleepTimerEndOfTrack,
                    onDismiss = { showGlobalSleepTimerSheet = false },
                    onSelectMinutes = { mins ->
                        viewModel.setSleepTimerMinutes(mins)
                        showGlobalSleepTimerSheet = false
                    },
                    onSelectEndOfTrack = {
                        viewModel.setSleepTimerEndOfTrack()
                        showGlobalSleepTimerSheet = false
                    },
                    onCancelTimer = {
                        viewModel.cancelSleepTimer()
                        showGlobalSleepTimerSheet = false
                    },
                )
            }

            // Audio Source Switcher Sheet
            trackForSourceSwitch?.let { orig ->
                SourceSwitcherSheet(
                    originalTrack = orig,
                    sources = alternativeSources,
                    isLoading = isLoadingSources,
                    onDismiss = {
                        trackForSourceSwitch = null
                        viewModel.clearAlternativeSources()
                    },
                    onSelectSource = { candidate ->
                        viewModel.switchPlaybackTrackSource(candidate)
                    },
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
                    onLaunchInstaller = { uriStr ->
                        runCatching {
                            context.startActivity(viewModel.buildInstallApkIntent(uriStr))
                        }.onFailure {
                            viewModel.showMessage("Could not launch installer. Open GitHub Releases to download.")
                        }
                    },
                    onOpenInstallSettings = {
                        runCatching {
                            context.startActivity(viewModel.buildUnknownSourcesSettingsIntent())
                        }.onFailure {
                            viewModel.showMessage("Enable \"Install unknown apps\" for REVEN in Android Settings.")
                        }
                    },
                    onRefreshInstallPermission = viewModel::refreshInstallPermissionState,
                    onDismissLater = viewModel::dismissUpdateDialog,
                    onResetState = viewModel::resetUpdateDownload,
                )
            }

            if (showSpotifyImportSheet) {
                SpotifyImportModalBottomSheet(
                    spotifySession = spotifySession,
                    importState = importState,
                    onDismiss = {
                        showSpotifyImportSheet = false
                        viewModel.closeSpotifyPlaylistPreview()
                    },
                    onOpenSpotifySignIn = startSpotifyAuth,
                    onRefreshPlaylists = viewModel::verifyAndLoadSpotifyPlaylists,
                    onDisconnectSpotify = {
                        clearServiceWebSession(ImportService.SPOTIFY)
                        viewModel.disconnectSpotify()
                    },
                    onImportSelectedPlaylists = viewModel::importSelectedSpotifyPlaylists,
                    onImportLink = viewModel::importPlaylistFromLink,
                    onImportFile = viewModel::importPlaylistFromFile,
                    onCancelImport = viewModel::cancelImport,
                    onRetryImport = viewModel::retryLastImport,
                    onClearImportState = viewModel::clearImportState,
                    onOpenImportedPlaylist = { playlistId ->
                        navController.navigate(RevenRoute.PlaylistDetail(playlistId))
                    },
                    playlistPreviewState = spotifyPlaylistPreview,
                    onInspectPlaylist = viewModel::openSpotifyPlaylistPreview,
                    onClosePlaylistPreview = viewModel::closeSpotifyPlaylistPreview,
                    onScanLocalMusic = { viewModel.scanLocalMusicFromMediaStore(silent = false) },
                    onImportLocalAudioFolder = viewModel::importLocalAudioFolder,
                    onImportLocalAudioFiles = viewModel::importLocalAudioFiles,
                    onShowMessage = viewModel::showMessage,
                )
            }

            if (showSpotifyCaptureDialog) {
                ServiceCaptureDialog(
                    service = ImportService.SPOTIFY,
                    onCaptureHeader = { _, name, value, url -> viewModel.onSpotifyWebHeader(name, value, url) },
                    onCookiesUpdated = { _, cookieString -> viewModel.onSpotifyCookies(cookieString) },
                    isCaptureReady = { viewModel.isSpotifyWebCaptureReady() },
                    onSessionCaptured = {
                        showSpotifyCaptureDialog = false
                        viewModel.verifyAndLoadSpotifyPlaylists()
                    },
                    onDismiss = {
                        showSpotifyCaptureDialog = false
                        viewModel.onSpotifySignInCancelled()
                    },
                )
            }
        }
        }
    }
}

@Composable
internal fun RevenRootTabStage(
    selectedTab: Int,
    visitedTabMask: Int,
    reducedMotion: Boolean,
    homeContent: @Composable () -> Unit,
    searchContent: @Composable () -> Unit,
    libraryContent: @Composable () -> Unit,
    hubContent: @Composable () -> Unit,
) {
    var currentTab by remember { mutableIntStateOf(selectedTab) }
    var outgoingTab by remember { mutableIntStateOf(-1) }
    val progress = remember { Animatable(1f) }

    LaunchedEffect(selectedTab, reducedMotion) {
        if (selectedTab != currentTab) {
            outgoingTab = currentTab
            currentTab = selectedTab
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = if (reducedMotion) 85 else 210,
                    easing = FastOutSlowInEasing,
                ),
            )
            outgoingTab = -1
        } else if (progress.value < 1f) {
            progress.snapTo(1f)
            outgoingTab = -1
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        for (tabIndex in 0..3) {
            val isVisited = (visitedTabMask and (1 shl tabIndex)) != 0 || tabIndex == currentTab || tabIndex == outgoingTab
            if (isVisited) {
                val isCurrent = tabIndex == currentTab
                val isOutgoing = tabIndex == outgoingTab && outgoingTab != currentTab
                val shouldDisplay = isCurrent || (isOutgoing && progress.value < 0.999f)

                val slotModifier = Modifier
                    .fillMaxSize()
                    .zIndex(if (isCurrent) 1f else 0f)
                    .layout { measurable, constraints ->
                        if (!shouldDisplay) {
                            layout(0, 0) {}
                        } else {
                            val placeable = measurable.measure(constraints)
                            layout(placeable.width, placeable.height) {
                                placeable.place(0, 0)
                            }
                        }
                    }
                    .then(if (!isCurrent) Modifier.clearAndSetSemantics {} else Modifier)
                    .graphicsLayer {
                        val p = progress.value
                        when {
                            isCurrent && outgoingTab >= 0 -> {
                                val dir = if (currentTab >= outgoingTab) 1f else -1f
                                val slideSpan = size.width * 0.055f
                                alpha = (p * 1.18f).coerceIn(0f, 1f)
                                translationX = (1f - p) * dir * slideSpan
                                val s = 0.986f + (0.014f * p)
                                scaleX = s
                                scaleY = s
                            }
                            isCurrent -> {
                                alpha = 1f
                                translationX = 0f
                                scaleX = 1f
                                scaleY = 1f
                            }
                            isOutgoing -> {
                                val dir = if (currentTab >= outgoingTab) -1f else 1f
                                val slideSpan = size.width * 0.045f
                                alpha = (1f - (p * 1.25f)).coerceIn(0f, 1f)
                                translationX = p * dir * slideSpan
                                scaleX = 1f
                                scaleY = 1f
                            }
                            else -> {
                                alpha = 0f
                            }
                        }
                    }

                Box(modifier = slotModifier) {
                    when (tabIndex) {
                        0 -> homeContent()
                        1 -> searchContent()
                        2 -> libraryContent()
                        else -> hubContent()
                    }
                }
            }
        }
    }
}

@Composable
internal fun RevenFloatingBottomBar(
    tabs: List<BottomTabItem>,
    activeIndex: Int,
    reducedMotion: Boolean,
    onSelectTab: (Int) -> Unit,
) {
    val pillState = animateFloatAsState(
        targetValue = activeIndex.toFloat(),
        animationSpec = if (reducedMotion) {
            tween(90)
        } else {
            spring(
                dampingRatio = 0.76f,
                stiffness = 390f,
            )
        },
        label = "bottom_nav_pill_slide",
    )
    var barWidthPx by remember { mutableIntStateOf(0) }

    Surface(
        shape = RoundedCornerShape(36.dp),
        color = ObsidianSurfaceGlass.copy(alpha = 0.94f),
        shadowElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .height(66.dp)
            .border(
                width = 0.6.dp,
                color = ObsidianHairline,
                shape = RoundedCornerShape(36.dp),
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 7.dp)
                .onSizeChanged { barWidthPx = it.width },
            contentAlignment = Alignment.CenterStart,
        ) {
            // Pure GPU-composited sliding frosted capsule pill (zero recomposition/re-measure per frame)
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        val idx = pillState.value
                        val slotWidth = if (tabs.isNotEmpty()) barWidthPx / tabs.size.toFloat() else 0f
                        translationX = slotWidth * idx
                        val travel = kotlin.math.abs(idx - kotlin.math.round(idx))
                        scaleX = 1f + (travel * 0.14f)
                        scaleY = 1f - (travel * 0.04f)
                    }
                    .fillMaxWidth(1f / tabs.size)
                    .padding(horizontal = 3.dp)
                    .height(52.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color.White.copy(alpha = 0.16f))
                    .border(
                        width = 0.5.dp,
                        color = Color.White.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(28.dp),
                    ),
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEachIndexed { index, tab ->
                    val highlighted = activeIndex == index
                    val tabInteraction = remember { MutableInteractionSource() }
                    val selectionProgress = animateFloatAsState(
                        targetValue = if (highlighted) 1f else 0f,
                        animationSpec = if (reducedMotion) {
                            tween(80)
                        } else {
                            spring(dampingRatio = 0.78f, stiffness = 420f)
                        },
                        label = "tab_select_progress_$index",
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .pressScale(tabInteraction, pressedScale = 0.92f, reducedMotion = reducedMotion)
                            .clip(RoundedCornerShape(28.dp))
                            .clickable(
                                interactionSource = tabInteraction,
                                indication = androidx.compose.material3.ripple(
                                    bounded = true,
                                    color = Color.White.copy(alpha = 0.14f),
                                ),
                            ) {
                                onSelectTab(index)
                            }
                            .testTag(tab.tag),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(
                            modifier = Modifier.size(22.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = tab.unselectedIcon,
                                contentDescription = null,
                                tint = Color(0xFF90909A),
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer {
                                        val p = selectionProgress.value
                                        alpha = ((1f - p) * 0.92f).coerceIn(0f, 1f)
                                        val s = 0.94f + (0.06f * (1f - p))
                                        scaleX = s
                                        scaleY = s
                                    },
                            )
                            Icon(
                                imageVector = tab.selectedIcon,
                                contentDescription = tab.label,
                                tint = Color.White,
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer {
                                        val p = selectionProgress.value
                                        alpha = p.coerceIn(0f, 1f)
                                        val s = 0.88f + (0.21f * p)
                                        scaleX = s
                                        scaleY = s
                                        translationY = -1.5.dp.toPx() * p
                                    },
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.graphicsLayer {
                                val p = selectionProgress.value
                                alpha = 0.56f + (0.44f * p)
                                val ls = 0.94f + (0.06f * p)
                                scaleX = ls
                                scaleY = ls
                            },
                        )
                    }
                }
            }
        }
    }
}
