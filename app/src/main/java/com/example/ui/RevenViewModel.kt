package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.RevenApplication
import com.example.data.local.ListeningEventEntity
import com.example.data.remote.HomeFeedData
import com.example.data.remote.PlaylistImportResult
import com.example.data.remote.SpotifyLibraryStatus
import com.example.data.remote.SpotifyOAuthPkce
import com.example.data.remote.SpotifyPlaylistManager
import com.example.data.remote.SpotifyPlaylistPreviewState
import com.example.data.remote.SpotifyPlaylistSummary
import com.example.data.remote.SpotifySessionState
import com.example.data.remote.SpotifyUnmatchedTrack
import com.example.domain.model.Album
import com.example.domain.model.Artist
import com.example.domain.model.DownloadItem
import com.example.domain.model.ListeningStats
import com.example.domain.model.LyricsResult
import com.example.domain.model.PlaybackSettings
import com.example.domain.model.PlaybackUiState
import com.example.domain.model.Playlist
import com.example.domain.model.SearchUiState
import com.example.domain.model.Track
import com.example.domain.model.UpdateDownloadState
import com.example.domain.model.UpdateReleaseInfo
import com.example.domain.model.UserProfile
import com.example.domain.model.WrappedSummary
import com.example.ui.performance.DeviceCapabilities
import com.example.ui.performance.DevicePerformanceMonitor
import com.example.ui.performance.ResolvedPerformanceConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

data class DetailUiState(
    val title: String = "",
    val subtitle: String = "",
    val artworkUrl: String = "",
    val tracks: List<Track> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
)

data class ImportUiState(
    val isImporting: Boolean = false,
    val providerName: String = "",
    val playlistName: String = "",
    val currentLabel: String = "",
    val processed: Int = 0,
    val total: Int = 0,
    val importedCount: Int = 0,
    val matchedCount: Int = 0,
    val skippedDuplicates: Int = 0,
    val failedCount: Int = 0,
    val unmatchedTracks: List<SpotifyUnmatchedTrack> = emptyList(),
    val warnings: List<String> = emptyList(),
    val statusMessage: String? = null,
    val isError: Boolean = false,
    val canRetry: Boolean = false,
    val importedPlaylistId: String? = null,
)

class RevenViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as RevenApplication).container
    private val preferences = container.preferences
    private val repository = container.repository
    private val catalogEngine = container.catalogEngine
    private val lyricsEngine = container.lyricsEngine
    private val downloadManager = container.downloadManager
    private val playerController = container.playerController
    private val updateService = container.updateService
    private val localAudioImporter = container.localAudioImporter
    private val spotifyPlaylistManager = container.spotifyPlaylistManager
    private val trackMatcher = container.trackMatcher
    private val playlistImporter = container.playlistImporter

    val userProfile: StateFlow<UserProfile> = preferences.userProfile
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            UserProfile(onboardingCompleted = preferences.isOnboardingDoneSync())
        )

    fun isOnboardingCompleted(): Boolean = preferences.isOnboardingDoneSync() || userProfile.value.onboardingCompleted

    val playbackSettings: StateFlow<PlaybackSettings> = preferences.playbackSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PlaybackSettings())

    val deviceCapabilities: DeviceCapabilities = container.deviceCapabilities

    val performanceConfig: StateFlow<ResolvedPerformanceConfig> = playbackSettings
        .map { settings ->
            DevicePerformanceMonitor.resolveConfig(deviceCapabilities, settings)
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            DevicePerformanceMonitor.resolveConfig(deviceCapabilities, PlaybackSettings()),
        )

    val playbackState: StateFlow<PlaybackUiState> = playerController.uiState

    val structuralPlaybackState: StateFlow<PlaybackUiState> = playerController.uiState
        .map { it.copy(positionMs = 0L) }
        .distinctUntilChanged()
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            playerController.uiState.value.copy(positionMs = 0L),
        )

    val playbackPositionMs: StateFlow<Long> = playerController.uiState
        .map { it.positionMs }
        .distinctUntilChanged()
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            playerController.uiState.value.positionMs,
        )

    val likedTracks: StateFlow<List<Track>> = repository.likedTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloadedTracks: StateFlow<List<Track>> = repository.downloadedTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val cachedTracks: StateFlow<List<Track>> = repository.cachedTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloads: StateFlow<List<DownloadItem>> = downloadManager.downloads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<Playlist>> = repository.playlistsWithTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentlyPlayed: StateFlow<List<Track>> = repository.recentlyPlayedTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentHistoryEvents: StateFlow<List<ListeningEventEntity>> = repository.recentEvents
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val listeningStats: StateFlow<ListeningStats> = repository.listeningStats
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ListeningStats())

    val uniqueSongsCount: StateFlow<Int> = repository.uniqueSongsCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val weightedTopArtists: StateFlow<List<String>> = repository.weightedTopArtists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val forgottenFavorites: StateFlow<List<Track>> = repository.forgottenFavorites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val monthlyWrapped: StateFlow<WrappedSummary> = repository.observeMonthlyWrapped()
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            WrappedSummary(true, "This Month", 0, 10, false, ListeningStats(), emptyList()),
        )

    val yearlyWrapped: StateFlow<WrappedSummary> = repository.observeYearlyWrapped()
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            WrappedSummary(false, "Year in Music", 0, 10, false, ListeningStats(), emptyList()),
        )

    private val _homeFeed = MutableStateFlow(HomeFeedData())
    val homeFeed: StateFlow<HomeFeedData> = _homeFeed.asStateFlow()

    private val _isHomeLoading = MutableStateFlow(true)
    val isHomeLoading: StateFlow<Boolean> = _isHomeLoading.asStateFlow()

    private val _searchInternalState = MutableStateFlow(SearchUiState())
    val searchState: StateFlow<SearchUiState> = combine(
        _searchInternalState,
        repository.recentSearches,
    ) { state, recents ->
        state.copy(recentSearches = recents)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        SearchUiState(),
    )

    private val _lyricsState = MutableStateFlow<LyricsResult?>(null)
    val lyricsState: StateFlow<LyricsResult?> = _lyricsState.asStateFlow()

    private val _isLyricsLoading = MutableStateFlow(false)
    val isLyricsLoading: StateFlow<Boolean> = _isLyricsLoading.asStateFlow()

    private val _isMiniPlayerDismissed = MutableStateFlow(false)
    val isMiniPlayerDismissed: StateFlow<Boolean> = _isMiniPlayerDismissed.asStateFlow()

    private val _detailState = MutableStateFlow(DetailUiState())
    val detailState: StateFlow<DetailUiState> = _detailState.asStateFlow()

    private val _availableUpdate = MutableStateFlow<UpdateReleaseInfo?>(null)
    val availableUpdate: StateFlow<UpdateReleaseInfo?> = _availableUpdate.asStateFlow()

    private val _showUpdateDialog = MutableStateFlow(false)
    val showUpdateDialog: StateFlow<Boolean> = _showUpdateDialog.asStateFlow()

    private val _updateCheckMessage = MutableStateFlow<String?>(null)
    val updateCheckMessage: StateFlow<String?> = _updateCheckMessage.asStateFlow()

    val updateDownloadState: StateFlow<UpdateDownloadState> = updateService.downloadState

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _alternativeSources = MutableStateFlow<List<Track>>(emptyList())
    val alternativeSources: StateFlow<List<Track>> = _alternativeSources.asStateFlow()

    private val _isLoadingSources = MutableStateFlow(false)
    val isLoadingSources: StateFlow<Boolean> = _isLoadingSources.asStateFlow()

    val spotifySession: StateFlow<SpotifySessionState> = spotifyPlaylistManager.sessionState

    private val _spotifyPlaylistPreview = MutableStateFlow(SpotifyPlaylistPreviewState())
    val spotifyPlaylistPreview: StateFlow<SpotifyPlaylistPreviewState> = _spotifyPlaylistPreview.asStateFlow()

    private val _importState = MutableStateFlow(ImportUiState())
    val importState: StateFlow<ImportUiState> = _importState.asStateFlow()

    private val latestSearchSeq = AtomicLong(0L)
    @Volatile
    private var activeSearchQuery: String? = null
    private var suggestionJob: Job? = null
    private var debounceSearchJob: Job? = null
    private var searchJob: Job? = null
    private var localScanJob: Job? = null
    private var importJob: Job? = null
    private var lastImportRetryAction: (() -> Unit)? = null
    private var lastLoadedLyricsTrackId: String? = null

    init {
        // Load home feed using real stats
        loadHomeFeed(force = false)

        // Observe current track to refresh lyrics lazily when track changes
        viewModelScope.launch {
            playbackState.collect { pb ->
                val track = pb.currentTrack
                if (track != null && track.id != lastLoadedLyricsTrackId) {
                    lastLoadedLyricsTrackId = track.id
                    fetchLyrics(track)
                } else if (track == null) {
                    lastLoadedLyricsTrackId = null
                    _lyricsState.value = null
                }
            }
        }

        // Check for updates immediately on app launch
        viewModelScope.launch {
            delay(1200L)
            checkForUpdates(manual = false)
        }

        // Auto-refresh local device library when audio permission is already granted
        localAudioImporter.registerMediaObserver {
            scanLocalMusicFromMediaStore(silent = true)
        }

        // Refresh Spotify playlists silently when an encrypted Spotify session is already stored
        if (spotifyPlaylistManager.hasConfirmedSession()) {
            viewModelScope.launch {
                runCatching { spotifyPlaylistManager.verifyAndLoadPlaylists() }
            }
        }
    }

    override fun onCleared() {
        localAudioImporter.unregisterMediaObserver()
        super.onCleared()
    }

    fun loadHomeFeed(force: Boolean = true) {
        if (!force && _homeFeed.value.trending.isNotEmpty()) return
        viewModelScope.launch {
            _isHomeLoading.value = true
            val stats = listeningStats.value
            val topGenres = stats.topGenres.map { it.genre }
            val topArtists = weightedTopArtists.value.ifEmpty { stats.topArtists.map { it.artist } }
            val likedGenres = likedTracks.value.map { it.genre }.filter { it.isNotBlank() }.distinct()
            val feed = runCatching {
                catalogEngine.loadHomeFeed(
                    topGenres = topGenres,
                    topArtists = topArtists,
                    likedGenres = likedGenres,
                )
            }.getOrElse {
                HomeFeedData(isOfflineOrEmpty = true)
            }
            _homeFeed.value = feed
            _isHomeLoading.value = false
        }
    }

    fun acceptTerms() {
        viewModelScope.launch { preferences.acceptTerms() }
    }

    fun saveProfile(name: String, listenerId: String, avatarUri: String?) {
        viewModelScope.launch {
            preferences.saveProfile(name, listenerId, avatarUri)
        }
    }

    fun updateUserName(name: String) {
        viewModelScope.launch {
            preferences.updateUserName(name)
        }
    }

    fun updateAvatar(uri: Uri?) {
        viewModelScope.launch {
            preferences.updateAvatar(uri?.toString())
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch { preferences.completeOnboarding() }
    }

    private fun isInternetAvailable(): Boolean {
        val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    // Search (local library + remote catalogs with debounce, sequence guard, and LRU cache)
    private fun currentLocalLibraryTracks(): List<Track> {
        return (likedTracks.value + downloadedTracks.value + playlists.value.flatMap { it.tracks })
            .distinctBy { it.id }
    }

    fun onSearchQueryChange(newQuery: String) {
        _searchInternalState.update { it.copy(query = newQuery, errorMessage = null) }
        suggestionJob?.cancel()
        debounceSearchJob?.cancel()
        val trimmed = newQuery.trim()
        if (trimmed.isEmpty()) {
            latestSearchSeq.incrementAndGet()
            searchJob?.cancel()
            activeSearchQuery = null
            _searchInternalState.update {
                it.copy(
                    isSearching = false,
                    suggestions = emptyList(),
                    songs = emptyList(),
                    artists = emptyList(),
                    albums = emptyList(),
                    playlists = emptyList(),
                    errorMessage = null,
                )
            }
            return
        }
        if (trimmed.length < 2) {
            latestSearchSeq.incrementAndGet()
            searchJob?.cancel()
            activeSearchQuery = null
            _searchInternalState.update { it.copy(isSearching = false, suggestions = emptyList()) }
            return
        }
        val localHints = buildList {
            playlists.value.forEach { add(it.name) }
            currentLocalLibraryTracks().forEach {
                add(it.title)
                add(it.artist)
            }
        }
        suggestionJob = viewModelScope.launch {
            delay(180L)
            val sug = runCatching { catalogEngine.getSuggestions(newQuery, localHints) }.getOrDefault(emptyList())
            if (_searchInternalState.value.query == newQuery) {
                _searchInternalState.update { it.copy(suggestions = sug) }
            }
        }
        debounceSearchJob = viewModelScope.launch {
            delay(380L)
            if (_searchInternalState.value.query.trim() == trimmed) {
                executeSearch(queryOverride = trimmed, saveHistory = false)
            }
        }
    }

    fun submitSearch(queryOverride: String? = null) {
        debounceSearchJob?.cancel()
        executeSearch(queryOverride = queryOverride, saveHistory = true)
    }

    private fun executeSearch(queryOverride: String?, saveHistory: Boolean) {
        val q = (queryOverride ?: _searchInternalState.value.query).trim()
        if (q.isBlank()) return
        val normKey = q.lowercase().replace(Regex("\\s+"), " ")
        if (normKey == activeSearchQuery && searchJob?.isActive == true) {
            if (_searchInternalState.value.query != q) {
                _searchInternalState.update { it.copy(query = q) }
            }
            return
        }

        val qLower = q.lowercase()
        val localSongs = currentLocalLibraryTracks().filter {
            it.title.lowercase().contains(qLower) ||
                it.artist.lowercase().contains(qLower) ||
                it.album.lowercase().contains(qLower)
        }
        val localPlaylists = playlists.value.filter {
            it.name.lowercase().contains(qLower) ||
                it.description.lowercase().contains(qLower)
        }

        // Fast LRU cache hit returns immediately without spinner
        val cached = catalogEngine.getCachedSearch(q)
        if (cached != null) {
            searchJob?.cancel()
            activeSearchQuery = null
            latestSearchSeq.incrementAndGet()
            val mergedSongs = (localSongs + cached.tracks).distinctBy { it.id }
            val mergedPlaylists = (localPlaylists + cached.playlists).distinctBy { it.id }
            _searchInternalState.update {
                it.copy(
                    query = q,
                    isSearching = false,
                    suggestions = emptyList(),
                    songs = mergedSongs,
                    artists = cached.artists,
                    albums = cached.albums,
                    playlists = mergedPlaylists,
                    errorMessage = if (mergedSongs.isEmpty() && cached.artists.isEmpty() && cached.albums.isEmpty() && mergedPlaylists.isEmpty()) {
                        "No results found for \"$q\"."
                    } else null,
                )
            }
            if (saveHistory) {
                viewModelScope.launch { repository.saveSearchQuery(q) }
            }
            return
        }

        if (!isInternetAvailable()) {
            searchJob?.cancel()
            activeSearchQuery = null
            latestSearchSeq.incrementAndGet()
            val hasLocal = localSongs.isNotEmpty() || localPlaylists.isNotEmpty()
            _searchInternalState.update {
                it.copy(
                    query = q,
                    isSearching = false,
                    suggestions = emptyList(),
                    songs = localSongs,
                    artists = emptyList(),
                    albums = emptyList(),
                    playlists = localPlaylists,
                    errorMessage = if (hasLocal) null else "Internet connection unavailable.",
                )
            }
            return
        }

        val seq = latestSearchSeq.incrementAndGet()
        activeSearchQuery = normKey
        _searchInternalState.update {
            it.copy(
                query = q,
                isSearching = true,
                suggestions = emptyList(),
                songs = localSongs,
                artists = emptyList(),
                albums = emptyList(),
                playlists = localPlaylists,
                errorMessage = null,
            )
        }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            try {
                if (saveHistory) {
                    repository.saveSearchQuery(q)
                }
                val bundle = catalogEngine.searchAllProgressive(q) { partial ->
                    if (latestSearchSeq.get() != seq) return@searchAllProgressive
                    val partialSongs = (localSongs + partial.tracks).distinctBy { it.id }
                    val partialPlaylists = (localPlaylists + partial.playlists).distinctBy { it.id }
                    _searchInternalState.update {
                        it.copy(
                            isSearching = true,
                            songs = partialSongs,
                            artists = partial.artists,
                            albums = partial.albums,
                            playlists = partialPlaylists,
                            errorMessage = null,
                        )
                    }
                }
                if (latestSearchSeq.get() != seq) return@launch
                activeSearchQuery = null
                val mergedSongs = (localSongs + bundle.tracks).distinctBy { it.id }
                val mergedPlaylists = (localPlaylists + bundle.playlists).distinctBy { it.id }
                val anyFound = mergedSongs.isNotEmpty() || bundle.artists.isNotEmpty() || bundle.albums.isNotEmpty() || mergedPlaylists.isNotEmpty()
                _searchInternalState.update {
                    it.copy(
                        isSearching = false,
                        songs = mergedSongs,
                        artists = bundle.artists,
                        albums = bundle.albums,
                        playlists = mergedPlaylists,
                        errorMessage = when {
                            anyFound -> null
                            !isInternetAvailable() -> "Internet connection unavailable."
                            else -> "No results found for \"$q\"."
                        },
                    )
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                if (latestSearchSeq.get() != seq) return@launch
                activeSearchQuery = null
                val hasLocal = localSongs.isNotEmpty() || localPlaylists.isNotEmpty()
                _searchInternalState.update {
                    it.copy(
                        isSearching = false,
                        errorMessage = when {
                            hasLocal -> null
                            !isInternetAvailable() -> "Internet connection unavailable."
                            else -> "Unable to search right now. Try again."
                        },
                    )
                }
            }
        }
    }

    fun removeRecentSearch(query: String) {
        viewModelScope.launch { repository.removeSearchQuery(query) }
    }

    fun clearRecentSearches() {
        viewModelScope.launch { repository.clearSearchHistory() }
    }

    // Playback controls & 3-state Mini-Player
    fun dismissMiniPlayer() {
        _isMiniPlayerDismissed.value = true
    }

    fun showMiniPlayer() {
        _isMiniPlayerDismissed.value = false
    }

    fun playTrackNow(track: Track, contextQueue: List<Track> = emptyList()) {
        _isMiniPlayerDismissed.value = false
        playerController.playTrackNow(track, contextQueue)
    }

    fun playQueue(tracks: List<Track>, startIndex: Int = 0, shuffle: Boolean = false) {
        _isMiniPlayerDismissed.value = false
        playerController.playQueue(tracks, startIndex, shuffle)
    }

    fun togglePlayPause() = playerController.togglePlayPause()
    fun skipNext() = playerController.skipNext()
    fun skipPrevious() = playerController.skipPrevious()
    fun seekTo(positionMs: Long) = playerController.seekTo(positionMs)
    fun setVolume(volume: Float) = playerController.setVolume(volume)
    fun toggleShuffle() = playerController.toggleShuffle()
    fun cycleRepeatMode() = playerController.cycleRepeatMode()
    fun playNextInQueue(track: Track) {
        playerController.playNextInQueue(track)
        showMessage("Playing \"${track.title}\" next")
    }

    fun addToQueue(track: Track) {
        playerController.addToQueue(track)
        showMessage("Added \"${track.title}\" to queue")
    }

    fun moveQueueItem(from: Int, to: Int) = playerController.moveQueueItem(from, to)
    fun removeQueueItem(index: Int) = playerController.removeQueueItem(index)
    fun clearQueue() {
        _isMiniPlayerDismissed.value = false
        playerController.clearQueue()
    }
    fun jumpToQueueIndex(index: Int) = playerController.jumpToQueueIndex(index)
    fun dismissPlayerError() = playerController.dismissError()

    fun setSleepTimerMinutes(minutes: Int) {
        playerController.setSleepTimerMinutes(minutes)
        if (minutes > 0) showMessage("Sleep timer set for $minutes min")
    }

    fun setSleepTimerEndOfTrack() {
        playerController.setSleepTimerEndOfTrack()
        showMessage("Sleep timer set for end of track")
    }

    fun cancelSleepTimer() {
        playerController.cancelSleepTimer()
        showMessage("Sleep timer turned off")
    }

    fun toggleKeepScreenOn() {
        playerController.toggleKeepScreenOn()
    }

    fun startRadio(track: Track) {
        viewModelScope.launch {
            showMessage("Starting radio from \"${track.title}\"...")
            val recs = runCatching { catalogEngine.getRecommendationsForTrack(track, 16) }.getOrDefault(emptyList())
            val radioQueue = (listOf(track) + recs).distinctBy { it.id }
            playerController.playQueue(radioQueue, 0, shuffle = false)
        }
    }

    // Lyrics
    fun fetchLyrics(track: Track) {
        viewModelScope.launch {
            _isLyricsLoading.value = true
            val res = runCatching { lyricsEngine.loadLyrics(track) }.getOrElse {
                LyricsResult(track.id, emptyList(), false, "None", isUnavailable = true, errorMessage = "Unable to load lyrics.")
            }
            _lyricsState.value = res
            _isLyricsLoading.value = false
        }
    }

    // Favourites & Playlists
    fun toggleLike(track: Track) {
        viewModelScope.launch {
            val liked = repository.toggleLike(track)
            showMessage(if (liked) "Added to Liked Songs" else "Removed from Liked Songs")
        }
    }

    fun createPlaylist(name: String, description: String = "", initialTrack: Track? = null) {
        viewModelScope.launch {
            repository.createPlaylist(
                name = name,
                description = description,
                initialTracks = listOfNotNull(initialTrack),
            )
            showMessage("Created playlist \"$name\"")
        }
    }

    fun addTrackToPlaylist(playlistId: String, track: Track) {
        viewModelScope.launch {
            repository.addTrackToPlaylist(playlistId, track)
            showMessage("Added \"${track.title}\" to playlist")
        }
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        viewModelScope.launch { repository.removeTrackFromPlaylist(playlistId, trackId) }
    }

    fun reorderPlaylistTracks(playlistId: String, tracks: List<Track>) {
        viewModelScope.launch { repository.reorderPlaylistTracks(playlistId, tracks) }
    }

    fun renamePlaylist(playlistId: String, newName: String) {
        viewModelScope.launch { repository.renamePlaylist(playlistId, newName) }
    }

    fun togglePinPlaylist(playlistId: String) {
        viewModelScope.launch { repository.togglePinPlaylist(playlistId) }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
            showMessage("Playlist deleted")
        }
    }

    // Spotify OAuth 2.0 PKCE + Web Session Capture & Playlist Import (Mochy-adapted)
    fun prepareSpotifySignIn(
        onLaunchPkce: (Uri) -> Unit,
        onLaunchWebCapture: () -> Unit,
    ) {
        if (!isInternetAvailable()) {
            val offlineMsg = "Internet connection unavailable."
            spotifyPlaylistManager.onAuthFailure(offlineMsg)
            showMessage(offlineMsg)
            return
        }
        if (SpotifyOAuthPkce.isClientIdConfigured()) {
            val authUri = spotifyPlaylistManager.beginPkceAuth()
            onLaunchPkce(authUri)
        } else {
            spotifyPlaylistManager.setConnectingStatus("Connecting to Spotify...")
            onLaunchWebCapture()
        }
    }

    fun handleSpotifyOAuthRedirect(uri: Uri?) {
        if (uri == null || !SpotifyOAuthPkce.isSpotifyCallbackUri(uri)) return
        viewModelScope.launch {
            val state = spotifyPlaylistManager.completePkceCallback(uri)
            when {
                state.libraryStatus == SpotifyLibraryStatus.LOADED || state.libraryStatus == SpotifyLibraryStatus.EMPTY -> {
                    val who = state.displayName?.takeIf { it.isNotBlank() }?.let { " as $it" }.orEmpty()
                    showMessage("Connected to Spotify$who · ${state.playlists.size} collections")
                }
                !state.errorMessage.isNullOrBlank() -> showMessage(state.errorMessage)
                !state.statusMessage.isNullOrBlank() -> showMessage(state.statusMessage)
            }
        }
    }

    fun onSpotifySignInCancelled() {
        spotifyPlaylistManager.onSignInCancelled("Spotify sign-in was cancelled.")
    }

    fun onSpotifyWebHeader(name: String, value: String, url: String): Boolean =
        spotifyPlaylistManager.onCaptureHeader(name, value, url)

    fun onSpotifyCookies(cookieString: String?): Boolean =
        spotifyPlaylistManager.updateSpDcFromCookieString(cookieString)

    fun isSpotifyWebCaptureReady(): Boolean =
        spotifyPlaylistManager.isWebCaptureLibraryReady()

    fun clearSpotifyError() = spotifyPlaylistManager.clearError()

    fun verifyAndLoadSpotifyPlaylists() {
        if (!isInternetAvailable()) {
            val offlineMsg = "Internet connection unavailable."
            spotifyPlaylistManager.onAuthFailure(offlineMsg)
            showMessage(offlineMsg)
            return
        }
        viewModelScope.launch {
            val state = spotifyPlaylistManager.refreshAndLoadPlaylists()
            when (state.libraryStatus) {
                SpotifyLibraryStatus.LOADED -> {
                    val who = state.displayName?.takeIf { it.isNotBlank() }?.let { " as $it" }.orEmpty()
                    showMessage("Loaded ${state.playlists.size} playlists$who")
                }
                SpotifyLibraryStatus.EMPTY -> {
                    showMessage("No playlists found on this Spotify account.")
                }
                else -> {
                    state.errorMessage?.takeIf { it.isNotBlank() }?.let { showMessage(it) }
                }
            }
        }
    }

    fun openSpotifyPlaylistPreview(playlist: SpotifyPlaylistSummary) {
        if (!isInternetAvailable()) {
            _spotifyPlaylistPreview.value = SpotifyPlaylistPreviewState(
                playlist = playlist,
                isLoading = false,
                errorMessage = "Internet connection unavailable.",
            )
            return
        }
        _spotifyPlaylistPreview.value = SpotifyPlaylistPreviewState(
            playlist = playlist,
            isLoading = true,
        )
        viewModelScope.launch {
            val outcome = spotifyPlaylistManager.fetchPlaylistTracksOutcome(playlist)
            _spotifyPlaylistPreview.value = when (outcome) {
                is SpotifyPlaylistManager.TrackFetchOutcome.Success -> SpotifyPlaylistPreviewState(
                    playlist = playlist,
                    isLoading = false,
                    tracks = outcome.tracks,
                )
                is SpotifyPlaylistManager.TrackFetchOutcome.Empty -> SpotifyPlaylistPreviewState(
                    playlist = playlist,
                    isLoading = false,
                    tracks = emptyList(),
                    errorMessage = outcome.message,
                )
                is SpotifyPlaylistManager.TrackFetchOutcome.AuthExpired -> SpotifyPlaylistPreviewState(
                    playlist = playlist,
                    isLoading = false,
                    errorMessage = outcome.message,
                )
                is SpotifyPlaylistManager.TrackFetchOutcome.InsufficientPermissions -> SpotifyPlaylistPreviewState(
                    playlist = playlist,
                    isLoading = false,
                    errorMessage = outcome.message,
                )
                is SpotifyPlaylistManager.TrackFetchOutcome.NetworkOrApiError -> SpotifyPlaylistPreviewState(
                    playlist = playlist,
                    isLoading = false,
                    errorMessage = outcome.message,
                )
            }
        }
    }

    fun closeSpotifyPlaylistPreview() {
        _spotifyPlaylistPreview.value = SpotifyPlaylistPreviewState()
    }

    fun disconnectSpotify() {
        if (importState.value.isImporting && importState.value.providerName == "Spotify") {
            importJob?.cancel()
            importJob = null
            _importState.value = ImportUiState()
        }
        _spotifyPlaylistPreview.value = SpotifyPlaylistPreviewState()
        spotifyPlaylistManager.disconnect()
        showMessage("Disconnected from Spotify")
    }

    fun importSelectedSpotifyPlaylists(selectedIds: Set<String>) {
        if (selectedIds.isEmpty()) return
        if (!isInternetAvailable()) {
            val offlineMsg = "Internet connection unavailable."
            _importState.value = ImportUiState(
                isImporting = false,
                providerName = "Spotify",
                isError = true,
                canRetry = true,
                statusMessage = offlineMsg,
            )
            showMessage(offlineMsg)
            return
        }
        val available = spotifySession.value.playlists.filter { it.id in selectedIds }
        if (available.isEmpty()) return

        lastImportRetryAction = { importSelectedSpotifyPlaylists(selectedIds) }
        importJob?.cancel()
        importJob = viewModelScope.launch {
            var totalAdded = 0
            var totalSkipped = 0
            val totalUnmatched = mutableListOf<SpotifyUnmatchedTrack>()
            var lastPlaylistId: String? = null
            var hadExtractableTracks = false

            try {
                for (summary in available) {
                    _importState.value = ImportUiState(
                        isImporting = true,
                        providerName = "Spotify",
                        playlistName = summary.name,
                        currentLabel = "Fetching tracks...",
                        processed = 0,
                        total = summary.trackCount.coerceAtLeast(1),
                        matchedCount = totalAdded,
                        skippedDuplicates = totalSkipped,
                        failedCount = totalUnmatched.size,
                    )

                    val rawTracks = spotifyPlaylistManager.fetchPlaylistTracks(summary)
                    if (rawTracks.isEmpty()) continue
                    hadExtractableTracks = true

                    val resolved = trackMatcher.resolveTracks(
                        tracks = rawTracks,
                        playlistName = summary.name,
                    ) { done, total, matchedSoFar, unmatchedSoFar, label ->
                        _importState.update {
                            it.copy(
                                isImporting = true,
                                providerName = "Spotify",
                                playlistName = summary.name,
                                currentLabel = label,
                                processed = done,
                                total = total,
                                matchedCount = totalAdded + matchedSoFar,
                                failedCount = totalUnmatched.size + unmatchedSoFar,
                            )
                        }
                    }

                    totalUnmatched.addAll(resolved.unmatchedTracks)
                    if (resolved.resolvedTracks.isEmpty()) continue

                    if (summary.isLikedCollection) {
                        val added = repository.addLikedTracks(resolved.resolvedTracks)
                        totalAdded += added
                        totalSkipped += (resolved.resolvedTracks.size - added).coerceAtLeast(0)
                    } else {
                        val existingPlaylist = playlists.value.firstOrNull {
                            it.name.equals(summary.name, ignoreCase = true) && it.importSource == "Spotify"
                        }
                        if (existingPlaylist != null) {
                            val added = repository.addTracksToPlaylist(existingPlaylist.id, resolved.resolvedTracks)
                            totalAdded += added
                            totalSkipped += (resolved.resolvedTracks.size - added).coerceAtLeast(0)
                            lastPlaylistId = existingPlaylist.id
                        } else {
                            val createdId = repository.createPlaylist(
                                name = summary.name,
                                description = if (summary.ownerName.isNotBlank()) {
                                    "Imported from Spotify (${summary.ownerName})"
                                } else {
                                    "Imported from Spotify"
                                },
                                artworkUrl = summary.artworkUrl,
                                initialTracks = resolved.resolvedTracks,
                                isImported = true,
                                importSource = "Spotify",
                            )
                            totalAdded += resolved.resolvedTracks.size
                            lastPlaylistId = createdId
                        }
                    }
                }

                if (!hadExtractableTracks || (totalAdded == 0 && totalSkipped == 0)) {
                    val errMsg = if (!hadExtractableTracks) {
                        "Could not read tracks from the selected Spotify collection(s). Try refreshing your Spotify connection."
                    } else {
                        "No matching playable tracks were found for the selected Spotify playlist(s)."
                    }
                    _importState.value = ImportUiState(
                        isImporting = false,
                        providerName = "Spotify",
                        unmatchedTracks = totalUnmatched,
                        failedCount = totalUnmatched.size,
                        isError = true,
                        canRetry = true,
                        statusMessage = errMsg,
                    )
                } else {
                    lastImportRetryAction = null
                    val summaryMsg = buildString {
                        append("Imported $totalAdded track${if (totalAdded == 1) "" else "s"} from Spotify")
                        if (totalSkipped > 0) append(" ($totalSkipped duplicate${if (totalSkipped == 1) "" else "s"} skipped)")
                        if (totalUnmatched.isNotEmpty()) append(" · ${totalUnmatched.size} not found")
                    }
                    _importState.value = ImportUiState(
                        isImporting = false,
                        providerName = "Spotify",
                        importedCount = totalAdded,
                        matchedCount = totalAdded,
                        skippedDuplicates = totalSkipped,
                        failedCount = totalUnmatched.size,
                        unmatchedTracks = totalUnmatched,
                        statusMessage = summaryMsg,
                        importedPlaylistId = lastPlaylistId,
                    )
                    showMessage(summaryMsg)
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (err: Exception) {
                _importState.value = ImportUiState(
                    isImporting = false,
                    providerName = "Spotify",
                    importedCount = totalAdded,
                    matchedCount = totalAdded,
                    skippedDuplicates = totalSkipped,
                    failedCount = totalUnmatched.size,
                    unmatchedTracks = totalUnmatched,
                    isError = true,
                    canRetry = true,
                    statusMessage = err.message ?: "Spotify import failed unexpectedly.",
                )
            }
        }
    }

    // Playlist Import (Public Links & CSV/M3U)
    fun importPlaylistFromLink(url: String) {
        lastImportRetryAction = { importPlaylistFromLink(url) }
        importJob?.cancel()
        importJob = viewModelScope.launch {
            _importState.value = ImportUiState(
                isImporting = true,
                providerName = "Playlist Link",
                playlistName = url,
                currentLabel = "Resolving playlist...",
            )
            try {
                val res = playlistImporter.importFromLink(url) { processed, total, matched, unmatched, label ->
                    _importState.update {
                        it.copy(
                            isImporting = true,
                            processed = processed,
                            total = total,
                            matchedCount = matched,
                            failedCount = unmatched,
                            currentLabel = label,
                        )
                    }
                }
                when (res) {
                    is PlaylistImportResult.Success -> {
                        lastImportRetryAction = null
                        val existingPl = playlists.value.firstOrNull {
                            it.name.equals(res.data.title, ignoreCase = true) &&
                                it.importSource == res.data.sourceLabel
                        }
                        val plId: String
                        val addedCount: Int
                        val skippedCount: Int
                        if (existingPl != null) {
                            plId = existingPl.id
                            addedCount = repository.addTracksToPlaylist(plId, res.data.resolvedTracks)
                            skippedCount = (res.data.resolvedTracks.size - addedCount).coerceAtLeast(0)
                        } else {
                            plId = repository.createPlaylist(
                                name = res.data.title,
                                description = "Imported via ${res.data.sourceLabel}",
                                artworkUrl = res.data.artworkUrl,
                                initialTracks = res.data.resolvedTracks,
                                isImported = true,
                                importSource = res.data.sourceLabel,
                            )
                            addedCount = res.data.resolvedTracks.size
                            skippedCount = 0
                        }
                        val msg = buildString {
                            append("Imported \"${res.data.title}\" ($addedCount tracks)")
                            if (skippedCount > 0) append(" · $skippedCount duplicates skipped")
                            if (res.data.unmatchedTracks.isNotEmpty()) append(" · ${res.data.unmatchedTracks.size} not found")
                        }
                        _importState.value = ImportUiState(
                            isImporting = false,
                            providerName = res.data.sourceLabel,
                            playlistName = res.data.title,
                            importedCount = addedCount,
                            matchedCount = addedCount,
                            skippedDuplicates = skippedCount,
                            failedCount = res.data.unmatchedTracks.size,
                            unmatchedTracks = res.data.unmatchedTracks,
                            warnings = res.data.warnings,
                            statusMessage = msg,
                            importedPlaylistId = plId,
                        )
                        showMessage(msg)
                    }
                    is PlaylistImportResult.Error -> {
                        _importState.value = ImportUiState(
                            isImporting = false,
                            providerName = "Playlist Link",
                            statusMessage = res.message,
                            isError = true,
                            canRetry = true,
                        )
                    }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (err: Exception) {
                _importState.value = ImportUiState(
                    isImporting = false,
                    providerName = "Playlist Link",
                    statusMessage = err.message ?: "Failed to import playlist link.",
                    isError = true,
                    canRetry = true,
                )
            }
        }
    }

    fun importPlaylistFromFile(uri: Uri) {
        lastImportRetryAction = { importPlaylistFromFile(uri) }
        importJob?.cancel()
        importJob = viewModelScope.launch {
            _importState.value = ImportUiState(
                isImporting = true,
                providerName = "Playlist File",
                currentLabel = "Reading playlist file...",
            )
            try {
                val res = playlistImporter.importFromFileUri(uri) { processed, total, matched, unmatched, label ->
                    _importState.update {
                        it.copy(
                            isImporting = true,
                            processed = processed,
                            total = total,
                            matchedCount = matched,
                            failedCount = unmatched,
                            currentLabel = label,
                        )
                    }
                }
                when (res) {
                    is PlaylistImportResult.Success -> {
                        lastImportRetryAction = null
                        val existingPl = playlists.value.firstOrNull {
                            it.name.equals(res.data.title, ignoreCase = true) &&
                                it.importSource == res.data.sourceLabel
                        }
                        val plId: String
                        val addedCount: Int
                        val skippedCount: Int
                        if (existingPl != null) {
                            plId = existingPl.id
                            addedCount = repository.addTracksToPlaylist(plId, res.data.resolvedTracks)
                            skippedCount = (res.data.resolvedTracks.size - addedCount).coerceAtLeast(0)
                        } else {
                            plId = repository.createPlaylist(
                                name = res.data.title,
                                description = "Imported via ${res.data.sourceLabel}",
                                artworkUrl = res.data.artworkUrl,
                                initialTracks = res.data.resolvedTracks,
                                isImported = true,
                                importSource = res.data.sourceLabel,
                            )
                            addedCount = res.data.resolvedTracks.size
                            skippedCount = 0
                        }
                        val msg = buildString {
                            append("Imported \"${res.data.title}\" ($addedCount tracks)")
                            if (skippedCount > 0) append(" · $skippedCount duplicates skipped")
                            if (res.data.unmatchedTracks.isNotEmpty()) append(" · ${res.data.unmatchedTracks.size} not found")
                        }
                        _importState.value = ImportUiState(
                            isImporting = false,
                            providerName = res.data.sourceLabel,
                            playlistName = res.data.title,
                            importedCount = addedCount,
                            matchedCount = addedCount,
                            skippedDuplicates = skippedCount,
                            failedCount = res.data.unmatchedTracks.size,
                            unmatchedTracks = res.data.unmatchedTracks,
                            warnings = res.data.warnings,
                            statusMessage = msg,
                            importedPlaylistId = plId,
                        )
                        showMessage(msg)
                    }
                    is PlaylistImportResult.Error -> {
                        _importState.value = ImportUiState(
                            isImporting = false,
                            providerName = "Playlist File",
                            statusMessage = res.message,
                            isError = true,
                            canRetry = true,
                        )
                    }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (err: Exception) {
                _importState.value = ImportUiState(
                    isImporting = false,
                    providerName = "Playlist File",
                    statusMessage = err.message ?: "Failed to import playlist file.",
                    isError = true,
                    canRetry = true,
                )
            }
        }
    }

    fun cancelImport() {
        importJob?.cancel()
        importJob = null
        _importState.update {
            it.copy(
                isImporting = false,
                statusMessage = "Import stopped.",
                canRetry = lastImportRetryAction != null,
            )
        }
    }

    fun retryLastImport() {
        lastImportRetryAction?.invoke()
    }

    fun clearImportState() {
        _importState.value = ImportUiState()
        lastImportRetryAction = null
    }

    fun importLocalAudioFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _importState.value = ImportUiState(
                isImporting = true,
                providerName = "Local Device",
                playlistName = "Device Audio",
            )
            val imported = runCatching { localAudioImporter.importLocalAudioUris(uris) }.getOrDefault(emptyList())
            saveLocalTracksCollection(
                imported = imported,
                playlistName = "Device Audio",
                description = "Local files added via Storage Access Framework",
                emptyErrorMessage = "Could not read selected audio files.",
                silent = false,
            )
        }
    }

    fun importLocalAudioFolder(treeUri: Uri) {
        localScanJob?.cancel()
        localScanJob = viewModelScope.launch {
            _importState.value = ImportUiState(
                isImporting = true,
                providerName = "Local Device",
                playlistName = "Local Folder",
            )
            val imported = runCatching { localAudioImporter.scanFolderTreeUri(treeUri) }.getOrDefault(emptyList())
            saveLocalTracksCollection(
                imported = imported,
                playlistName = "Device Audio",
                description = "Local audio scanned from device folder",
                emptyErrorMessage = "No supported audio files (MP3, FLAC, AAC, M4A, WAV, OGG, OPUS) found in that folder.",
                silent = false,
            )
        }
    }

    fun scanLocalMusicFromMediaStore(silent: Boolean = false) {
        localScanJob?.cancel()
        localScanJob = viewModelScope.launch {
            if (!silent) {
                _importState.value = ImportUiState(
                    isImporting = true,
                    providerName = "Local Device",
                    playlistName = "Device Audio",
                )
            }
            localAudioImporter.registerMediaObserver {
                scanLocalMusicFromMediaStore(silent = true)
            }
            val imported = runCatching { localAudioImporter.scanDeviceMediaStore() }.getOrDefault(emptyList())
            saveLocalTracksCollection(
                imported = imported,
                playlistName = "Device Audio",
                description = "Local music scanned from your device storage",
                emptyErrorMessage = "No music files found on device storage yet. Try choosing a folder or audio files.",
                silent = silent,
            )
        }
    }

    private suspend fun saveLocalTracksCollection(
        imported: List<Track>,
        playlistName: String,
        description: String,
        emptyErrorMessage: String,
        silent: Boolean,
    ) {
        if (imported.isEmpty()) {
            if (!silent) {
                _importState.value = ImportUiState(
                    isImporting = false,
                    providerName = "Local Device",
                    isError = true,
                    statusMessage = emptyErrorMessage,
                )
                showMessage(emptyErrorMessage)
            }
            return
        }
        imported.forEach { repository.ensureTrackSaved(it) }
        val existingDevicePl = playlists.value.firstOrNull { it.name.equals(playlistName, ignoreCase = true) }
        val plId: String
        val addedCount: Int
        val skipped: Int
        if (existingDevicePl != null) {
            plId = existingDevicePl.id
            addedCount = repository.addTracksToPlaylist(existingDevicePl.id, imported)
            skipped = (imported.size - addedCount).coerceAtLeast(0)
        } else {
            plId = repository.createPlaylist(
                name = playlistName,
                description = description,
                initialTracks = imported,
                isImported = true,
                importSource = "Local Device",
            )
            addedCount = imported.size
            skipped = 0
        }
        if (!silent) {
            val msg = buildString {
                if (addedCount > 0) {
                    append("Added $addedCount local track${if (addedCount == 1) "" else "s"} to $playlistName")
                } else {
                    append("All $skipped local tracks are already in $playlistName")
                }
                if (addedCount > 0 && skipped > 0) append(" · $skipped duplicate${if (skipped == 1) "" else "s"} skipped")
            }
            _importState.value = ImportUiState(
                isImporting = false,
                providerName = "Local Device",
                playlistName = playlistName,
                importedCount = addedCount,
                skippedDuplicates = skipped,
                statusMessage = msg,
                importedPlaylistId = plId,
            )
            showMessage(msg)
        }
    }

    fun clearImageCache() {
        viewModelScope.launch {
            val cleared = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                container.clearImageCache()
            }
            val mb = String.format(java.util.Locale.US, "%.1f MB", cleared / (1024f * 1024f))
            showMessage("Image cache cleared ($mb freed)")
        }
    }

    fun clearTemporaryCache() {
        viewModelScope.launch {
            val cleared = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                container.clearTemporaryCache()
            }
            val mb = String.format(java.util.Locale.US, "%.1f MB", cleared / (1024f * 1024f))
            showMessage("Temporary cache cleared ($mb freed)")
        }
    }

    fun loadAlternativeSources(track: Track) {
        viewModelScope.launch {
            _isLoadingSources.value = true
            _alternativeSources.value = emptyList()
            val sources = runCatching { catalogEngine.findAlternativeSources(track) }.getOrDefault(emptyList())
            _alternativeSources.value = sources
            _isLoadingSources.value = false
        }
    }

    fun clearAlternativeSources() {
        _alternativeSources.value = emptyList()
        _isLoadingSources.value = false
    }

    fun switchPlaybackTrackSource(newTrack: Track) {
        playTrackNow(newTrack)
        showMessage("Switched stream source to ${newTrack.sourceProvider}")
    }

    // Downloads
    fun downloadTrack(track: Track) {
        if (!downloadManager.isTrackEligibleForDownload(track)) {
            showMessage("This track source only permits streaming previews.")
            return
        }
        downloadManager.enqueueTrack(track)
        showMessage("Downloading \"${track.title}\"")
    }

    fun downloadCollection(tracks: List<Track>, title: String) {
        val count = downloadManager.enqueueCollection(tracks)
        if (count == 0) {
            showMessage("No downloadable tracks found in \"$title\".")
        } else {
            showMessage("Downloading $count tracks from \"$title\"")
        }
    }

    fun pauseDownload(trackId: String) = downloadManager.pauseOrCancelDownload(trackId)
    fun deleteDownload(trackId: String) = downloadManager.deleteDownload(trackId)
    fun getDownloadsStorageBytes(): Long = downloadManager.getStorageUsedBytes()

    // Detail loaders
    fun loadArtistDetail(artist: Artist) {
        viewModelScope.launch {
            _detailState.value = DetailUiState(
                title = artist.name,
                subtitle = "${artist.sourceProvider} Artist",
                artworkUrl = artist.imageUrl,
                isLoading = true,
            )
            val tracks = runCatching { catalogEngine.getArtistTracks(artist.id, artist.name) }.getOrDefault(emptyList())
            _detailState.update {
                it.copy(
                    tracks = tracks,
                    isLoading = false,
                    errorMessage = if (tracks.isEmpty()) "No public tracks found for ${artist.name}." else null,
                )
            }
        }
    }

    fun loadAlbumDetail(album: Album) {
        viewModelScope.launch {
            _detailState.value = DetailUiState(
                title = album.title,
                subtitle = album.artist,
                artworkUrl = album.artworkUrl,
                isLoading = true,
            )
            val tracks = runCatching { catalogEngine.getAlbumTracks(album) }.getOrDefault(emptyList())
            _detailState.update {
                it.copy(
                    tracks = tracks,
                    isLoading = false,
                    errorMessage = if (tracks.isEmpty()) "No playable tracks resolved for this album." else null,
                )
            }
        }
    }

    fun loadMoodDetail(moodName: String) {
        viewModelScope.launch {
            _detailState.value = DetailUiState(
                title = moodName,
                subtitle = "Mood & Genre Mix",
                isLoading = true,
            )
            val tracks = runCatching { catalogEngine.getMoodTracks(moodName) }.getOrDefault(emptyList())
            _detailState.update {
                it.copy(
                    artworkUrl = tracks.firstOrNull()?.artworkUrl.orEmpty(),
                    tracks = tracks,
                    isLoading = false,
                    errorMessage = if (tracks.isEmpty()) "Unable to load $moodName tracks right now." else null,
                )
            }
        }
    }

    // Settings & Equalizer
    fun updateSettings(transform: (PlaybackSettings) -> PlaybackSettings) {
        viewModelScope.launch { preferences.updatePlaybackSettings(transform) }
    }

    fun updateEqualizerBand(bandIndex: Int, levelMb: Int) =
        playerController.updateEqualizerBand(bandIndex, levelMb)

    fun applyEqualizerPreset(presetIndex: Int) =
        playerController.applyEqualizerPreset(presetIndex)

    fun getEqualizerPresetNames(): List<String> =
        playerController.getEqualizerPresetNames()

    // Updates
    fun checkForUpdates(manual: Boolean) {
        viewModelScope.launch {
            if (manual) _updateCheckMessage.value = "Checking GitHub Releases..."
            val result = updateService.checkLatestRelease(forceNetwork = manual)
            result.onSuccess { info ->
                preferences.setLastUpdateCheckMs(System.currentTimeMillis())
                if (info != null && info.isNewerThanInstalled) {
                    _availableUpdate.value = info
                    val (dismissedTag, dismissedAtMs) = preferences.getDismissedUpdateInfo()
                    val shouldShow = com.example.data.remote.GitHubReleaseParser.shouldShowPromptAfterDismissal(
                        release = info,
                        dismissedTag = dismissedTag,
                        dismissedAtMs = dismissedAtMs,
                        manual = manual,
                    )
                    if (shouldShow) {
                        _showUpdateDialog.value = true
                    }
                    if (!manual && playbackSettings.value.updateNotificationsEnabled && shouldShow) {
                        updateService.showUpdateAvailableNotification(info)
                    }
                    _updateCheckMessage.value = "REVEN ${info.versionName} is available."
                } else {
                    _availableUpdate.value = null
                    _showUpdateDialog.value = false
                    if (manual) {
                        _updateCheckMessage.value =
                            "You are on the latest version (${com.example.RevenConfig.installedVersionName()})."
                    }
                }
            }.onFailure { err ->
                if (manual) {
                    _updateCheckMessage.value = when {
                        err is com.example.data.remote.UpdateCheckException && err.isOffline ->
                            "You're offline. Update check will retry automatically later."
                        err is com.example.data.remote.UpdateCheckException && err.isRateLimited ->
                            err.message
                        err.message == "Offline" ->
                            "You're offline. Update check will retry automatically later."
                        else ->
                            "Unable to check updates right now."
                    }
                }
            }
        }
    }

    fun dismissUpdateDialog() {
        val current = _availableUpdate.value
        if (current?.isMandatory == true) return
        _showUpdateDialog.value = false
        val tag = current?.tagName ?: return
        viewModelScope.launch { preferences.setDismissedUpdateTag(tag) }
    }

    fun openUpdateDialog() {
        if (_availableUpdate.value != null) _showUpdateDialog.value = true
    }

    fun downloadUpdateApk() {
        val release = _availableUpdate.value ?: return
        viewModelScope.launch { updateService.downloadApk(release) }
    }

    fun buildInstallApkIntent(contentUriString: String): android.content.Intent =
        updateService.buildInstallApkIntent(contentUriString)

    fun buildUnknownSourcesSettingsIntent(): android.content.Intent =
        updateService.buildUnknownSourcesSettingsIntent()

    fun refreshInstallPermissionState() = updateService.refreshInstallPermissionState()

    fun resetUpdateDownload() = updateService.resetDownloadState()

    fun showMessage(message: String) {
        _snackbarMessage.value = message
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearListeningHistory()
            showMessage("Listening history cleared")
        }
    }
}
