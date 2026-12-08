package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.RevenApplication
import com.example.data.local.ListeningEventEntity
import com.example.data.remote.HomeFeedData
import com.example.data.remote.PlaylistImportResult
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ImportUiState(
    val isImporting: Boolean = false,
    val statusMessage: String? = null,
    val isError: Boolean = false,
    val importedPlaylistId: String? = null,
)

data class DetailUiState(
    val title: String = "",
    val subtitle: String = "",
    val artworkUrl: String = "",
    val tracks: List<Track> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
)

class RevenViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as RevenApplication).container
    private val preferences = container.preferences
    private val repository = container.repository
    private val catalogEngine = container.catalogEngine
    private val lyricsEngine = container.lyricsEngine
    private val playlistImporter = container.playlistImporter
    private val downloadManager = container.downloadManager
    private val playerController = container.playerController
    private val updateService = container.updateService
    private val localAudioImporter = container.localAudioImporter

    val userProfile: StateFlow<UserProfile> = preferences.userProfile
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserProfile())

    val playbackSettings: StateFlow<PlaybackSettings> = preferences.playbackSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PlaybackSettings())

    val playbackState: StateFlow<PlaybackUiState> = playerController.uiState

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

    private val _searchState = MutableStateFlow(SearchUiState())
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()

    private val _lyricsState = MutableStateFlow<LyricsResult?>(null)
    val lyricsState: StateFlow<LyricsResult?> = _lyricsState.asStateFlow()

    private val _isLyricsLoading = MutableStateFlow(false)
    val isLyricsLoading: StateFlow<Boolean> = _isLyricsLoading.asStateFlow()

    private val _importState = MutableStateFlow(ImportUiState())
    val importState: StateFlow<ImportUiState> = _importState.asStateFlow()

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

    private var suggestionJob: Job? = null
    private var searchJob: Job? = null
    private var lastLoadedLyricsTrackId: String? = null

    init {
        viewModelScope.launch {
            combine(_searchState, repository.recentSearches) { s, recents ->
                s.copy(recentSearches = recents)
            }.collect { updated ->
                _searchState.value = updated
            }
        }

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

        // Automatic background update check on launch (battery-safe, silent when offline)
        viewModelScope.launch {
            delay(2500L)
            val lastCheck = preferences.getLastUpdateCheckMs()
            val sixHoursMs = 6L * 60L * 60L * 1000L
            if (System.currentTimeMillis() - lastCheck > sixHoursMs) {
                checkForUpdates(manual = false)
            }
        }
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

    // Search
    fun onSearchQueryChange(newQuery: String) {
        _searchState.update { it.copy(query = newQuery, errorMessage = null) }
        suggestionJob?.cancel()
        if (newQuery.trim().length < 2) {
            _searchState.update { it.copy(suggestions = emptyList()) }
            return
        }
        suggestionJob = viewModelScope.launch {
            delay(240L)
            val sug = runCatching { catalogEngine.getSuggestions(newQuery) }.getOrDefault(emptyList())
            _searchState.update { it.copy(suggestions = sug) }
        }
    }

    fun submitSearch(queryOverride: String? = null) {
        val q = (queryOverride ?: _searchState.value.query).trim()
        if (q.isBlank()) return
        _searchState.update { it.copy(query = q, isSearching = true, suggestions = emptyList(), errorMessage = null) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            repository.saveSearchQuery(q)
            val bundle = runCatching { catalogEngine.searchAll(q) }.getOrNull()
            if (bundle == null) {
                _searchState.update {
                    it.copy(isSearching = false, errorMessage = "Unable to search right now. Check your connection.")
                }
            } else {
                _searchState.update {
                    it.copy(
                        isSearching = false,
                        songs = bundle.tracks,
                        artists = bundle.artists,
                        albums = bundle.albums,
                        playlists = bundle.playlists,
                        errorMessage = if (bundle.tracks.isEmpty() && bundle.artists.isEmpty() && bundle.albums.isEmpty()) {
                            "No results found for \"$q\"."
                        } else null,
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

    // Playback controls
    fun playTrackNow(track: Track, contextQueue: List<Track> = emptyList()) {
        playerController.playTrackNow(track, contextQueue)
    }

    fun playQueue(tracks: List<Track>, startIndex: Int = 0, shuffle: Boolean = false) {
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
    fun clearQueue() = playerController.clearQueue()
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

    // Playlist Import
    fun importPlaylistFromLink(url: String) {
        viewModelScope.launch {
            _importState.value = ImportUiState(isImporting = true)
            when (val res = playlistImporter.importFromLink(url)) {
                is PlaylistImportResult.Success -> {
                    val plId = repository.createPlaylist(
                        name = res.data.title,
                        description = "Imported via ${res.data.sourceLabel}",
                        initialTracks = res.data.resolvedTracks,
                        isImported = true,
                        importSource = res.data.sourceLabel,
                    )
                    _importState.value = ImportUiState(
                        isImporting = false,
                        statusMessage = "Imported \"${res.data.title}\" (${res.data.resolvedTracks.size} tracks).",
                        importedPlaylistId = plId,
                    )
                }
                is PlaylistImportResult.Error -> {
                    _importState.value = ImportUiState(
                        isImporting = false,
                        statusMessage = res.message,
                        isError = true,
                    )
                }
            }
        }
    }

    fun importPlaylistFromFile(uri: Uri) {
        viewModelScope.launch {
            _importState.value = ImportUiState(isImporting = true)
            when (val res = playlistImporter.importFromFileUri(uri)) {
                is PlaylistImportResult.Success -> {
                    val plId = repository.createPlaylist(
                        name = res.data.title,
                        description = "Imported via ${res.data.sourceLabel}",
                        initialTracks = res.data.resolvedTracks,
                        isImported = true,
                        importSource = res.data.sourceLabel,
                    )
                    _importState.value = ImportUiState(
                        isImporting = false,
                        statusMessage = "Imported \"${res.data.title}\" (${res.data.resolvedTracks.size} tracks).",
                        importedPlaylistId = plId,
                    )
                }
                is PlaylistImportResult.Error -> {
                    _importState.value = ImportUiState(
                        isImporting = false,
                        statusMessage = res.message,
                        isError = true,
                    )
                }
            }
        }
    }

    fun clearImportState() {
        _importState.value = ImportUiState()
    }

    fun importLocalAudioFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val imported = runCatching { localAudioImporter.importLocalAudioUris(uris) }.getOrDefault(emptyList())
            if (imported.isEmpty()) {
                showMessage("Could not read selected audio files.")
                return@launch
            }
            imported.forEach { repository.ensureTrackSaved(it) }
            val existingDevicePl = playlists.value.firstOrNull { it.name == "Device Audio" }
            if (existingDevicePl != null) {
                imported.forEach { track ->
                    if (existingDevicePl.tracks.none { it.id == track.id }) {
                        repository.addTrackToPlaylist(existingDevicePl.id, track)
                    }
                }
            } else {
                repository.createPlaylist(
                    name = "Device Audio",
                    description = "Local files added via Storage Access Framework",
                    initialTracks = imported,
                    isImported = true,
                    importSource = "Local Device",
                )
            }
            showMessage("Added ${imported.size} local track${if (imported.size == 1) "" else "s"} to Device Audio")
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
            val result = updateService.checkLatestRelease()
            result.onSuccess { info ->
                preferences.setLastUpdateCheckMs(System.currentTimeMillis())
                if (info != null && info.isNewerThanInstalled) {
                    _availableUpdate.value = info
                    val dismissed = preferences.dismissedUpdateTag.first()
                    if (manual || dismissed != info.tagName) {
                        _showUpdateDialog.value = true
                    }
                    if (!manual && playbackSettings.value.updateNotificationsEnabled && dismissed != info.tagName) {
                        updateService.showUpdateAvailableNotification(info)
                    }
                    _updateCheckMessage.value = "REVEN ${info.versionName} is available."
                } else {
                    if (manual) _updateCheckMessage.value = "You are on the latest version (${com.example.RevenConfig.VERSION_NAME})."
                }
            }.onFailure { err ->
                if (manual) {
                    _updateCheckMessage.value = if (err.message == "Offline") {
                        "You're offline. Update check will retry automatically later."
                    } else {
                        "Unable to check updates right now."
                    }
                }
            }
        }
    }

    fun dismissUpdateDialog() {
        _showUpdateDialog.value = false
        val tag = _availableUpdate.value?.tagName ?: return
        viewModelScope.launch { preferences.setDismissedUpdateTag(tag) }
    }

    fun openUpdateDialog() {
        if (_availableUpdate.value != null) _showUpdateDialog.value = true
    }

    fun downloadUpdateApk() {
        val release = _availableUpdate.value ?: return
        viewModelScope.launch { updateService.downloadApk(release) }
    }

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
