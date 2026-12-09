package com.example.player

import android.content.ComponentName
import android.content.Context
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.local.UserPreferencesRepository
import com.example.data.remote.CatalogEngine
import com.example.data.repository.RevenRepository
import com.example.domain.model.PlaybackSettings
import com.example.domain.model.PlaybackUiState
import com.example.domain.model.RepeatModeState
import com.example.domain.model.Track
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

class RevenPlayerController(
    private val context: Context,
    private val repository: RevenRepository,
    private val preferences: UserPreferencesRepository,
    private val catalogEngine: CatalogEngine,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow(PlaybackUiState())
    val uiState: StateFlow<PlaybackUiState> = _uiState.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var pendingCommand: ((MediaController) -> Unit)? = null

    private var currentSettings = PlaybackSettings()
    private var queueTracks: MutableList<Track> = mutableListOf()
    private var userTargetVolume: Float = 1f

    private var positionTickerJob: Job? = null
    private var fadeJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var playResolutionJob: Job? = null
    private var crossfadeInProgress = false
    private var retryAttempts = 0

    // Meaningful playback tracking
    private var trackedTrackId: String? = null
    private var accumulatedListenMs: Long = 0L
    private var alreadyRecordedForTrack: Boolean = false

    // Android hardware Equalizer & BassBoost
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null

    init {
        scope.launch {
            preferences.playbackSettings.collect { settings ->
                currentSettings = settings
                applyAudioEffectsSettings(settings)
            }
        }
        connect()
    }

    fun connect() {
        if (controller != null || controllerFuture != null) return
        val sessionToken = SessionToken(context, ComponentName(context, RevenPlaybackService::class.java))
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching {
                    val mc = future.get()
                    controller = mc
                    attachPlayerListener(mc)
                    val pending = pendingCommand
                    pendingCommand = null
                    if (pending != null) {
                        pending(mc)
                    } else {
                        restoreQueueIfEmpty(mc)
                    }
                }
            },
            MoreExecutors.directExecutor(),
        )
    }

    private fun restoreQueueIfEmpty(mc: MediaController) {
        if (mc.mediaItemCount > 0) {
            syncFromPlayer(mc)
            return
        }
        scope.launch {
            val (ids, index, posMs) = preferences.getQueueSnapshot()
            if (ids.isEmpty()) return@launch
            val restored = repository.getTracksByIdsOrdered(ids)
                .filter { it.id.isNotBlank() && it.title.isNotBlank() }
            if (restored.isEmpty()) {
                preferences.saveQueueSnapshot(emptyList(), -1, 0L)
                return@launch
            }
            if (queueTracks.isNotEmpty() || mc.mediaItemCount > 0) return@launch
            queueTracks = restored.toMutableList()
            val safeIndex = index.coerceIn(0, restored.lastIndex)
            mc.setMediaItems(restored.map { it.toMediaItem() }, safeIndex, posMs.coerceAtLeast(0L))
            mc.prepare()
            mc.pause()
            _uiState.update {
                it.copy(
                    queue = restored,
                    currentIndex = safeIndex,
                    currentTrack = restored[safeIndex],
                    positionMs = posMs,
                    durationMs = restored[safeIndex].durationMs,
                    isBuffering = false,
                    isPlaying = false,
                )
            }
            refreshRecommendations(restored[safeIndex])
        }
    }

    private fun executeWithController(action: (MediaController) -> Unit) {
        val mc = controller
        if (mc != null) {
            action(mc)
        } else {
            pendingCommand = action
            connect()
        }
    }

    fun playTrackNow(track: Track, contextQueue: List<Track> = emptyList()) {
        if (track.id.isBlank() || track.title.isBlank()) return
        val newQueue = if (contextQueue.isNotEmpty() && contextQueue.any { it.id == track.id }) {
            contextQueue.distinctBy { it.id }
        } else {
            listOf(track) + contextQueue.filter { it.id != track.id }
        }
        val startIndex = newQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        playQueue(newQueue, startIndex)
    }

    fun playQueue(tracks: List<Track>, startIndex: Int = 0, shuffle: Boolean = false) {
        val validTracks = tracks.filter { it.id.isNotBlank() && it.title.isNotBlank() }
        if (validTracks.isEmpty()) return
        playResolutionJob?.cancel()
        fadeJob?.cancel()
        val ordered = if (shuffle) validTracks.shuffled() else validTracks
        val safeIndex = if (shuffle) 0 else startIndex.coerceIn(0, ordered.lastIndex)
        queueTracks = ordered.toMutableList()
        retryAttempts = 0
        crossfadeInProgress = false

        val initial = ordered[safeIndex]
        _uiState.update {
            it.copy(
                currentTrack = initial,
                queue = ordered,
                currentIndex = safeIndex,
                isBuffering = true,
                errorMessage = null,
            )
        }

        // Persist queue tracks asynchronously on IO so DB transactions never stall playback startup
        scope.launch(Dispatchers.IO) {
            ordered.take(25).forEach { runCatching { repository.ensureTrackSaved(it) } }
        }

        playResolutionJob = scope.launch {
            var resolvedCurrent = catalogEngine.resolvePlayableTrack(initial, currentSettings.audioQuality)
            if (!isActive) return@launch
            if (!isPlayableMediaUri(resolvedCurrent)) {
                resolvedCurrent = catalogEngine.resolvePlayableTrack(
                    track = initial,
                    quality = currentSettings.audioQuality,
                    forceReSearch = true,
                )
            }
            if (!isActive) return@launch
            if (!isPlayableMediaUri(resolvedCurrent)) {
                _uiState.update {
                    it.copy(
                        isBuffering = false,
                        errorMessage = "Stream unavailable right now. Check connection or try another source.",
                    )
                }
                return@launch
            }
            if (safeIndex in queueTracks.indices) {
                queueTracks[safeIndex] = resolvedCurrent
                _uiState.update {
                    it.copy(
                        currentTrack = resolvedCurrent,
                        queue = queueTracks.toList(),
                        durationMs = resolvedCurrent.durationMs.takeIf { d -> d > 0L } ?: it.durationMs,
                    )
                }
            }
            // Background resolve next track for gapless preloading without delaying playback start
            val nextIdx = safeIndex + 1
            if (nextIdx in queueTracks.indices && catalogEngine.isShortPreviewOrPlaceholder(queueTracks[nextIdx])) {
                launch(Dispatchers.IO) {
                    val nextResolved = catalogEngine.resolvePlayableTrack(queueTracks[nextIdx], currentSettings.audioQuality)
                    if (isPlayableMediaUri(nextResolved) && nextIdx in queueTracks.indices) {
                        scope.launch {
                            if (nextIdx in queueTracks.indices) {
                                queueTracks[nextIdx] = nextResolved
                                controller?.replaceMediaItem(nextIdx, nextResolved.toMediaItem())
                                _uiState.update { it.copy(queue = queueTracks.toList()) }
                            }
                        }
                    }
                }
            }

            executeWithController { mc ->
                mc.shuffleModeEnabled = shuffle
                mc.setMediaItems(queueTracks.map { it.toMediaItem() }, safeIndex, 0L)
                mc.prepare()
                mc.volume = userTargetVolume
                mc.playWhenReady = true
                mc.play()
                persistQueueSnapshot(mc)
            }
            refreshRecommendations(resolvedCurrent)
        }
    }

    fun togglePlayPause() {
        executeWithController { mc ->
            if (mc.isPlaying) {
                if (currentSettings.fadeOnPlayPause) {
                    fadeVolume(mc, mc.volume, 0f, 260L) {
                        mc.pause()
                        mc.volume = userTargetVolume
                    }
                } else {
                    mc.pause()
                }
            } else {
                if (mc.playbackState == Player.STATE_IDLE || mc.playbackState == Player.STATE_ENDED) {
                    if (mc.playbackState == Player.STATE_ENDED) mc.seekTo(0L)
                    mc.prepare()
                }
                if (currentSettings.fadeOnPlayPause) {
                    mc.volume = 0f
                    mc.play()
                    fadeVolume(mc, 0f, userTargetVolume, 320L)
                } else {
                    mc.volume = userTargetVolume
                    mc.play()
                }
            }
        }
    }

    fun skipNext() {
        executeWithController { mc ->
            if (mc.hasNextMediaItem()) {
                crossfadeTo(mc) { mc.seekToNextMediaItem() }
            } else if (_uiState.value.recommendedNext.isNotEmpty() && currentSettings.autoplayEnabled) {
                val nextRec = _uiState.value.recommendedNext.first()
                addTrackToQueueAndPlay(nextRec)
            }
        }
    }

    fun skipPrevious() {
        executeWithController { mc ->
            if (mc.currentPosition > 3500L) {
                mc.seekTo(0L)
            } else if (mc.hasPreviousMediaItem()) {
                crossfadeTo(mc) { mc.seekToPreviousMediaItem() }
            } else {
                mc.seekTo(0L)
            }
        }
    }

    fun seekTo(positionMs: Long) {
        executeWithController { mc ->
            mc.seekTo(positionMs.coerceAtLeast(0L))
            _uiState.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
        }
    }

    fun setVolume(volume: Float) {
        userTargetVolume = volume.coerceIn(0f, 1f)
        controller?.volume = userTargetVolume
        _uiState.update { it.copy(volume = userTargetVolume) }
    }

    fun toggleShuffle() {
        executeWithController { mc ->
            val next = !mc.shuffleModeEnabled
            mc.shuffleModeEnabled = next
            _uiState.update { it.copy(shuffleEnabled = next) }
        }
    }

    fun cycleRepeatMode() {
        executeWithController { mc ->
            val next = when (mc.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
            mc.repeatMode = next
            _uiState.update { it.copy(repeatMode = next.toRepeatState()) }
        }
    }

    fun playNextInQueue(track: Track) {
        scope.launch { repository.ensureTrackSaved(track) }
        executeWithController { mc ->
            if (queueTracks.isEmpty()) {
                playTrackNow(track)
                return@executeWithController
            }
            val existingIdx = queueTracks.indexOfFirst { it.id == track.id }
            val currentIdx = mc.currentMediaItemIndex.coerceAtLeast(0)
            val insertIdx = (currentIdx + 1).coerceAtMost(queueTracks.size)
            if (existingIdx >= 0 && existingIdx != currentIdx) {
                queueTracks.removeAt(existingIdx)
                val adjustedInsert = if (existingIdx < insertIdx) insertIdx - 1 else insertIdx
                queueTracks.add(adjustedInsert, track)
                mc.moveMediaItem(existingIdx, adjustedInsert)
            } else if (existingIdx < 0) {
                queueTracks.add(insertIdx, track)
                mc.addMediaItem(insertIdx, track.toMediaItem())
            }
            syncFromPlayer(mc)
            persistQueueSnapshot(mc)
        }
    }

    fun addToQueue(track: Track) {
        scope.launch { repository.ensureTrackSaved(track) }
        executeWithController { mc ->
            if (queueTracks.isEmpty()) {
                playTrackNow(track)
                return@executeWithController
            }
            if (queueTracks.none { it.id == track.id }) {
                queueTracks.add(track)
                mc.addMediaItem(track.toMediaItem())
                syncFromPlayer(mc)
                persistQueueSnapshot(mc)
            }
        }
    }

    private fun addTrackToQueueAndPlay(track: Track) {
        scope.launch {
            repository.ensureTrackSaved(track)
            var resolved = catalogEngine.resolvePlayableTrack(track, currentSettings.audioQuality)
            if (!isPlayableMediaUri(resolved)) {
                resolved = catalogEngine.resolvePlayableTrack(track, currentSettings.audioQuality, forceReSearch = true)
            }
            if (!isPlayableMediaUri(resolved)) return@launch
            executeWithController { mc ->
                queueTracks.add(resolved)
                mc.addMediaItem(resolved.toMediaItem())
                mc.seekTo(queueTracks.lastIndex, 0L)
                mc.prepare()
                mc.play()
                syncFromPlayer(mc)
            }
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        if (fromIndex == toIndex) return
        if (fromIndex !in queueTracks.indices || toIndex !in queueTracks.indices) return
        executeWithController { mc ->
            val item = queueTracks.removeAt(fromIndex)
            queueTracks.add(toIndex, item)
            mc.moveMediaItem(fromIndex, toIndex)
            syncFromPlayer(mc)
            persistQueueSnapshot(mc)
        }
    }

    fun removeQueueItem(index: Int) {
        if (index !in queueTracks.indices) return
        executeWithController { mc ->
            if (queueTracks.size == 1) {
                clearQueue()
                return@executeWithController
            }
            queueTracks.removeAt(index)
            mc.removeMediaItem(index)
            syncFromPlayer(mc)
            persistQueueSnapshot(mc)
        }
    }

    fun clearQueue() {
        playResolutionJob?.cancel()
        playResolutionJob = null
        fadeJob?.cancel()
        fadeJob = null
        stopPositionTicker()
        cancelSleepTimer()
        crossfadeInProgress = false
        retryAttempts = 0
        trackedTrackId = null
        accumulatedListenMs = 0L
        alreadyRecordedForTrack = false
        queueTracks.clear()
        _uiState.update {
            it.copy(
                currentTrack = null,
                queue = emptyList(),
                recommendedNext = emptyList(),
                currentIndex = -1,
                isPlaying = false,
                isBuffering = false,
                positionMs = 0L,
                durationMs = 0L,
                errorMessage = null,
            )
        }
        scope.launch { preferences.saveQueueSnapshot(emptyList(), -1, 0L) }
        controller?.let { mc ->
            mc.stop()
            mc.clearMediaItems()
            mc.volume = userTargetVolume
        }
    }

    fun jumpToQueueIndex(index: Int) {
        if (index !in queueTracks.indices) return
        val target = queueTracks[index]
        if (catalogEngine.isShortPreviewOrPlaceholder(target)) {
            scope.launch {
                val resolved = catalogEngine.resolvePlayableTrack(target, currentSettings.audioQuality)
                if (isPlayableMediaUri(resolved) && index in queueTracks.indices) {
                    queueTracks[index] = resolved
                    _uiState.update { it.copy(currentTrack = resolved, queue = queueTracks.toList()) }
                    executeWithController { mc ->
                        mc.replaceMediaItem(index, resolved.toMediaItem())
                        mc.seekTo(index, 0L)
                        mc.prepare()
                        mc.play()
                    }
                }
            }
        } else {
            executeWithController { mc ->
                mc.seekTo(index, 0L)
                mc.prepare()
                mc.play()
            }
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun setSleepTimerMinutes(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            cancelSleepTimer()
            return
        }
        val totalMs = minutes * 60_000L
        _uiState.update { it.copy(sleepTimerRemainingMs = totalMs, sleepTimerEndOfTrack = false) }
        sleepTimerJob = scope.launch {
            var remaining = totalMs
            while (remaining > 0L) {
                delay(1_000L)
                remaining -= 1_000L
                _uiState.update { it.copy(sleepTimerRemainingMs = remaining.coerceAtLeast(0L)) }
            }
            pauseForSleepTimer()
        }
    }

    fun setSleepTimerEndOfTrack() {
        sleepTimerJob?.cancel()
        _uiState.update { it.copy(sleepTimerRemainingMs = null, sleepTimerEndOfTrack = true) }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _uiState.update { it.copy(sleepTimerRemainingMs = null, sleepTimerEndOfTrack = false) }
    }

    private fun pauseForSleepTimer() {
        cancelSleepTimer()
        executeWithController { mc ->
            if (mc.isPlaying) {
                fadeVolume(mc, mc.volume, 0f, 800L) {
                    mc.pause()
                    mc.volume = userTargetVolume
                }
            }
        }
    }

    fun toggleKeepScreenOn() {
        _uiState.update { it.copy(keepScreenOn = !it.keepScreenOn) }
    }

    fun updateEqualizerBand(bandIndex: Int, levelMb: Int) {
        val eq = equalizer ?: return
        runCatching {
            eq.setBandLevel(bandIndex.toShort(), levelMb.toShort())
            val currentLevels = (0 until eq.numberOfBands.toInt()).map {
                eq.getBandLevel(it.toShort()).toInt()
            }
            scope.launch {
                preferences.updatePlaybackSettings { it.copy(eqBandLevels = currentLevels) }
            }
        }
    }

    fun applyEqualizerPreset(presetIndex: Int) {
        val eq = equalizer ?: return
        runCatching {
            if (presetIndex in 0 until eq.numberOfPresets.toInt()) {
                eq.usePreset(presetIndex.toShort())
                val levels = (0 until eq.numberOfBands.toInt()).map {
                    eq.getBandLevel(it.toShort()).toInt()
                }
                scope.launch {
                    preferences.updatePlaybackSettings {
                        it.copy(eqPresetIndex = presetIndex, eqBandLevels = levels)
                    }
                }
            }
        }
    }

    fun getEqualizerPresetNames(): List<String> {
        val eq = equalizer ?: return emptyList()
        return runCatching {
            (0 until eq.numberOfPresets.toInt()).map { eq.getPresetName(it.toShort()) }
        }.getOrDefault(emptyList())
    }

    private fun attachPlayerListener(mc: MediaController) {
        mc.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _uiState.update { it.copy(isPlaying = isPlaying) }
                if (isPlaying) {
                    startPositionTicker(mc)
                } else {
                    stopPositionTicker()
                    persistQueueSnapshot(mc)
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val buffering = playbackState == Player.STATE_BUFFERING
                _uiState.update { it.copy(isBuffering = buffering) }
                if (playbackState == Player.STATE_READY) {
                    retryAttempts = 0
                    initAudioEffectsIfNeeded(mc)
                }
                if (playbackState == Player.STATE_ENDED) {
                    if (_uiState.value.sleepTimerEndOfTrack) {
                        cancelSleepTimer()
                        mc.pause()
                    } else if (currentSettings.autoplayEnabled) {
                        val nextRec = _uiState.value.recommendedNext.firstOrNull()
                        if (nextRec != null && !mc.hasNextMediaItem()) {
                            addTrackToQueueAndPlay(nextRec)
                        }
                    }
                }
                syncFromPlayer(mc)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (_uiState.value.sleepTimerEndOfTrack && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    cancelSleepTimer()
                    mc.pause()
                    return
                }
                crossfadeInProgress = false
                retryAttempts = 0
                trackedTrackId = mediaItem?.mediaId
                accumulatedListenMs = 0L
                alreadyRecordedForTrack = false
                syncFromPlayer(mc)
                persistQueueSnapshot(mc)
                val idx = mc.currentMediaItemIndex
                val current = _uiState.value.currentTrack
                if (current != null && catalogEngine.isShortPreviewOrPlaceholder(current) && idx in queueTracks.indices) {
                    scope.launch {
                        val resolved = catalogEngine.resolvePlayableTrack(current, currentSettings.audioQuality)
                        if (isPlayableMediaUri(resolved) && idx in queueTracks.indices) {
                            queueTracks[idx] = resolved
                            _uiState.update { it.copy(currentTrack = resolved, queue = queueTracks.toList()) }
                            mc.replaceMediaItem(idx, resolved.toMediaItem())
                            mc.prepare()
                            mc.play()
                        }
                    }
                }
                if (current != null) {
                    refreshRecommendations(current)
                }
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                initAudioEffectsForSession(audioSessionId)
            }

            override fun onPlayerError(error: PlaybackException) {
                val idx = mc.currentMediaItemIndex
                val current = queueTracks.getOrNull(idx) ?: _uiState.value.currentTrack
                if (retryAttempts < 2 && current != null) {
                    retryAttempts++
                    scope.launch {
                        val reResolved = catalogEngine.resolvePlayableTrack(
                            track = current,
                            quality = currentSettings.audioQuality,
                            forceReSearch = true,
                        )
                        if (isPlayableMediaUri(reResolved) && idx in queueTracks.indices) {
                            queueTracks[idx] = reResolved
                            _uiState.update { it.copy(currentTrack = reResolved, queue = queueTracks.toList()) }
                            mc.replaceMediaItem(idx, reResolved.toMediaItem())
                            mc.prepare()
                            mc.play()
                        } else {
                            delay(500L)
                            mc.prepare()
                            mc.play()
                        }
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isBuffering = false,
                            isPlaying = false,
                            errorMessage = "Unable to stream this track (${error.errorCodeName}). Check connection or try another source.",
                        )
                    }
                    if (mc.hasNextMediaItem()) {
                        mc.seekToNextMediaItem()
                        mc.prepare()
                        mc.play()
                    }
                }
            }
        })
        syncFromPlayer(mc)
        if (mc.isPlaying) startPositionTicker(mc)
    }

    @OptIn(UnstableApi::class)
    private fun initAudioEffectsIfNeeded(mc: MediaController) {
        val sessionId = mc.sessionExtras.getInt("audio_session_id", 0)
        if (sessionId > 0) initAudioEffectsForSession(sessionId)
    }

    private fun initAudioEffectsForSession(sessionId: Int) {
        if (sessionId <= 0) return
        runCatching {
            equalizer?.release()
            bassBoost?.release()
            val eq = Equalizer(0, sessionId)
            val bb = BassBoost(0, sessionId)
            equalizer = eq
            bassBoost = bb
            val bandCount = eq.numberOfBands.toInt()
            val range = eq.bandLevelRange
            val labels = (0 until bandCount).map { idx ->
                val hz = eq.getCenterFreq(idx.toShort()) / 1000
                if (hz >= 1000) "${hz / 1000}kHz" else "${hz}Hz"
            }
            _uiState.update {
                it.copy(
                    audioSessionId = sessionId,
                    eqSupported = true,
                    eqBandCount = bandCount,
                    eqBandLabels = labels,
                    eqMinLevelMb = range.getOrNull(0)?.toInt() ?: -1500,
                    eqMaxLevelMb = range.getOrNull(1)?.toInt() ?: 1500,
                )
            }
            applyAudioEffectsSettings(currentSettings)
        }.onFailure {
            _uiState.update { it.copy(eqSupported = false) }
        }
    }

    private fun applyAudioEffectsSettings(settings: PlaybackSettings) {
        runCatching {
            equalizer?.let { eq ->
                eq.enabled = settings.equalizerEnabled
                val bandCount = eq.numberOfBands.toInt()
                if (settings.eqBandLevels.size == bandCount) {
                    settings.eqBandLevels.forEachIndexed { idx, level ->
                        eq.setBandLevel(idx.toShort(), level.toShort())
                    }
                }
            }
            bassBoost?.let { bb ->
                if (bb.strengthSupported) {
                    bb.enabled = settings.equalizerEnabled && settings.bassBoostStrength > 0
                    bb.setStrength(settings.bassBoostStrength.coerceIn(0, 1000).toShort())
                }
            }
        }
    }

    private fun startPositionTicker(mc: MediaController) {
        positionTickerJob?.cancel()
        positionTickerJob = scope.launch {
            while (isActive && mc.isPlaying) {
                val pos = mc.currentPosition.coerceAtLeast(0L)
                val dur = mc.duration.takeIf { it > 0L } ?: (_uiState.value.currentTrack?.durationMs ?: 0L)
                _uiState.update { it.copy(positionMs = pos, durationMs = dur) }

                // Track meaningful playback
                val currentTrack = _uiState.value.currentTrack
                if (currentTrack != null) {
                    if (trackedTrackId != currentTrack.id) {
                        trackedTrackId = currentTrack.id
                        accumulatedListenMs = 0L
                        alreadyRecordedForTrack = false
                    }
                    accumulatedListenMs += 500L
                    if (!alreadyRecordedForTrack && accumulatedListenMs >= 15_000L) {
                        alreadyRecordedForTrack = true
                        launch {
                            repository.recordMeaningfulPlay(currentTrack, accumulatedListenMs)
                        }
                    }
                }

                // Smooth automatic crossfade near end of track
                val crossfadeMs = currentSettings.crossfadeSeconds * 1000L
                if (crossfadeMs > 0L && dur > crossfadeMs * 2 && mc.hasNextMediaItem() && !crossfadeInProgress) {
                    val remaining = dur - pos
                    if (remaining in 400L..crossfadeMs) {
                        crossfadeInProgress = true
                        val half = (remaining / 2L).coerceIn(300L, 2500L)
                        fadeVolume(mc, mc.volume, 0.05f, half) {
                            if (mc.hasNextMediaItem()) {
                                mc.seekToNextMediaItem()
                                fadeVolume(mc, 0.05f, userTargetVolume, half)
                            } else {
                                mc.volume = userTargetVolume
                            }
                            crossfadeInProgress = false
                        }
                    }
                }
                delay(500L)
            }
        }
    }

    private fun stopPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = null
    }

    private fun crossfadeTo(mc: MediaController, onSwitch: () -> Unit) {
        val crossfadeMs = currentSettings.crossfadeSeconds * 1000L
        if (crossfadeMs <= 0L) {
            onSwitch()
            return
        }
        val half = (crossfadeMs / 3L).coerceIn(220L, 1200L)
        fadeVolume(mc, mc.volume, 0f, half) {
            onSwitch()
            fadeVolume(mc, 0f, userTargetVolume, half)
        }
    }

    private fun fadeVolume(
        mc: MediaController,
        from: Float,
        to: Float,
        durationMs: Long,
        onComplete: (() -> Unit)? = null,
    ) {
        fadeJob?.cancel()
        fadeJob = scope.launch {
            val steps = 12
            val stepDelay = (durationMs / steps).coerceAtLeast(16L)
            for (i in 1..steps) {
                val t = i.toFloat() / steps
                mc.volume = (from + (to - from) * t).coerceIn(0f, 1f)
                delay(stepDelay)
            }
            mc.volume = to.coerceIn(0f, 1f)
            onComplete?.invoke()
        }
    }

    private fun syncFromPlayer(mc: MediaController) {
        if (mc.mediaItemCount == 0 && queueTracks.isEmpty()) {
            _uiState.update {
                it.copy(
                    currentTrack = null,
                    queue = emptyList(),
                    currentIndex = -1,
                    isPlaying = false,
                    isBuffering = false,
                    positionMs = 0L,
                    durationMs = 0L,
                )
            }
            return
        }
        val idx = mc.currentMediaItemIndex
        val current = queueTracks.getOrNull(idx)
            ?: mc.currentMediaItem?.let { item ->
                val rawTitle = item.mediaMetadata.title?.toString()?.trim().orEmpty()
                if (item.mediaId.isBlank() || rawTitle.isBlank()) {
                    null
                } else {
                    Track(
                        id = item.mediaId,
                        title = rawTitle,
                        artist = item.mediaMetadata.artist?.toString()?.takeIf { it.isNotBlank() } ?: "Unknown Artist",
                        album = item.mediaMetadata.albumTitle?.toString()?.takeIf { it.isNotBlank() } ?: "Single",
                        artworkUrl = item.mediaMetadata.artworkUri?.toString().orEmpty(),
                        streamUrl = item.localConfiguration?.uri?.toString().orEmpty(),
                    )
                }
            }
        val dur = mc.duration.takeIf { it > 0L } ?: (current?.durationMs ?: 0L)
        _uiState.update {
            it.copy(
                currentTrack = current,
                queue = queueTracks.toList(),
                currentIndex = if (current == null) -1 else idx,
                isPlaying = mc.isPlaying,
                positionMs = if (current == null) 0L else mc.currentPosition.coerceAtLeast(0L),
                durationMs = if (current == null) 0L else dur,
                shuffleEnabled = mc.shuffleModeEnabled,
                repeatMode = mc.repeatMode.toRepeatState(),
            )
        }
    }

    private fun persistQueueSnapshot(mc: MediaController) {
        val ids = queueTracks.map { it.id }
        val idx = mc.currentMediaItemIndex
        val pos = mc.currentPosition.coerceAtLeast(0L)
        scope.launch {
            preferences.saveQueueSnapshot(ids, idx, pos)
        }
    }

    private fun refreshRecommendations(track: Track) {
        scope.launch {
            val recs = runCatching { catalogEngine.getRecommendationsForTrack(track, 8) }.getOrDefault(emptyList())
            val queueIds = queueTracks.map { it.id }.toSet()
            _uiState.update { state ->
                state.copy(recommendedNext = recs.filter { it.id !in queueIds })
            }
        }
    }

    private fun Track.toMediaItem(): MediaItem {
        val localFile = localFilePath?.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }
        val uri = if (localFile != null) Uri.fromFile(localFile) else Uri.parse(streamUrl)
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setGenre(genre)
            .apply {
                if (artworkUrl.isNotBlank()) {
                    setArtworkUri(Uri.parse(artworkUrl))
                }
            }
            .setExtras(Bundle().apply {
                putString("sourceProvider", sourceProvider)
            })
            .build()

        return MediaItem.Builder()
            .setMediaId(id)
            .setUri(uri)
            .setMediaMetadata(metadata)
            .build()
    }

    private fun isPlayableMediaUri(track: Track): Boolean {
        if (!track.localFilePath.isNullOrBlank()) return true
        val uri = track.streamUrl
        return uri.startsWith("http://") ||
            uri.startsWith("https://") ||
            uri.startsWith("content://") ||
            uri.startsWith("file://")
    }

    private fun Int.toRepeatState(): RepeatModeState = when (this) {
        Player.REPEAT_MODE_ALL -> RepeatModeState.ALL
        Player.REPEAT_MODE_ONE -> RepeatModeState.ONE
        else -> RepeatModeState.OFF
    }
}
