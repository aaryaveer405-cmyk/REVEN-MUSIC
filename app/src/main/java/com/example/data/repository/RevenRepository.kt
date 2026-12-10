package com.example.data.repository

import com.example.RevenConfig
import com.example.data.local.ListeningEventEntity
import com.example.data.local.ListeningHistoryDao
import com.example.data.local.PlaylistDao
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistTrackCrossRef
import com.example.data.local.SearchHistoryDao
import com.example.data.local.SearchHistoryEntity
import com.example.data.local.TrackDao
import com.example.data.local.toEntity
import com.example.domain.model.ArtistStat
import com.example.domain.model.GenreStat
import com.example.domain.model.ListeningStats
import com.example.domain.model.Playlist
import com.example.domain.model.Track
import com.example.domain.model.TrackStat
import com.example.domain.model.WrappedSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

class RevenRepository(
    private val trackDao: TrackDao,
    private val playlistDao: PlaylistDao,
    private val historyDao: ListeningHistoryDao,
    private val searchHistoryDao: SearchHistoryDao,
) {
    val likedTracks: Flow<List<Track>> = trackDao.observeLikedTracks().map { list -> list.map { it.toDomain() } }

    val downloadedTracks: Flow<List<Track>> = trackDao.observeDownloadedTracks().map { list -> list.map { it.toDomain() } }

    val cachedTracks: Flow<List<Track>> = trackDao.observeCachedTracks(500).map { list -> list.map { it.toDomain() } }

    val recentSearches: Flow<List<String>> = searchHistoryDao.observeRecentSearches().map { list -> list.map { it.query } }

    val playlistsWithTracks: Flow<List<Playlist>> = combine(
        playlistDao.observePlaylists(),
        playlistDao.observeAllCrossRefs(),
        playlistDao.observeAllPlaylistTracks(),
    ) { playlists, refs, tracks ->
        val trackMap = tracks.associate { it.id to it.toDomain() }
        val refsByPlaylist = refs.groupBy { it.playlistId }
        playlists.map { pl ->
            val plTracks = refsByPlaylist[pl.id]
                .orEmpty()
                .sortedBy { it.sortOrder }
                .mapNotNull { trackMap[it.trackId] }
            Playlist(
                id = pl.id,
                name = pl.name,
                description = pl.description,
                artworkUrl = pl.artworkUrl.ifBlank { plTracks.firstOrNull()?.artworkUrl.orEmpty() },
                isPinned = pl.isPinned,
                isImported = pl.isImported,
                importSource = pl.importSource,
                createdAtMs = pl.createdAtMs,
                tracks = plTracks,
            )
        }
    }

    val uniqueSongsCount: Flow<Int> = historyDao.observeUniqueSongsCount()

    val recentEvents: Flow<List<ListeningEventEntity>> = historyDao.observeRecentEvents(50)

    val allEvents: Flow<List<ListeningEventEntity>> = historyDao.observeAllEvents()

    val recentlyPlayedTracks: Flow<List<Track>> = combine(
        historyDao.observeRecentEvents(40),
        trackDao.observeCachedTracks(300),
    ) { events, cached ->
        val trackMap = cached.associate { it.id to it.toDomain() }
        events.mapNotNull { ev ->
            trackMap[ev.trackId] ?: Track(
                id = ev.trackId,
                title = ev.title,
                artist = ev.artist,
                album = ev.album,
                genre = ev.genre,
                artworkUrl = ev.artworkUrl,
            )
        }.distinctBy { it.id }
    }

    val listeningStats: Flow<ListeningStats> = combine(
        historyDao.observeAllEvents(),
        trackDao.observeCachedTracks(500),
    ) { events, cached ->
        computeStats(events, cached.associate { it.id to it.toDomain() })
    }

    /**
     * Weighted taste ranking: combines recency decay (14-day half-life), play duration,
     * and explicit likes/playlist affinity — just like Mochy's local taste scoring.
     */
    val weightedTopArtists: Flow<List<String>> = combine(
        historyDao.observeAllEvents(),
        likedTracks,
    ) { events, liked ->
        val now = System.currentTimeMillis()
        val scores = mutableMapOf<String, Double>()
        events.forEach { ev ->
            val ageDays = ((now - ev.playedAtMs).coerceAtLeast(0L) / 86_400_000.0)
            val recencyWeight = kotlin.math.exp(-ageDays / 14.0)
            val durationWeight = (ev.durationListenedMs / 60_000.0).coerceIn(0.3, 3.0)
            scores[ev.artist] = (scores[ev.artist] ?: 0.0) + (recencyWeight * durationWeight)
        }
        liked.forEach { t ->
            scores[t.artist] = (scores[t.artist] ?: 0.0) + 3.0
        }
        scores.entries.sortedByDescending { it.value }.map { it.key }
    }

    val forgottenFavorites: Flow<List<Track>> = combine(
        likedTracks,
        historyDao.observeRecentEvents(20),
    ) { liked, recent ->
        val recentIds = recent.map { it.trackId }.toSet()
        liked.filter { it.id !in recentIds }.take(10)
    }

    fun observeMonthlyWrapped(): Flow<WrappedSummary> {
        val now = Calendar.getInstance()
        val ym = SimpleDateFormat("yyyy-MM", Locale.US).format(now.time)
        val label = SimpleDateFormat("MMMM yyyy", Locale.US).format(now.time)
        return combine(
            historyDao.observeEventsForMonth(ym),
            trackDao.observeCachedTracks(500),
            historyDao.observeUniqueSongsCount(),
        ) { monthEvents, cached, totalUnique ->
            val map = cached.associate { it.id to it.toDomain() }
            val stats = computeStats(monthEvents, map)
            val eligible = totalUnique >= RevenConfig.WRAPPED_REQUIRED_UNIQUE_SONGS
            val milestones = buildList {
                if (stats.totalPlays > 0) add("Logged ${stats.totalPlays} full listening sessions in $label")
                if (stats.uniqueSongsCount > 0) add("Explored ${stats.uniqueSongsCount} distinct tracks this month")
                stats.topArtists.firstOrNull()?.let { add("${it.artist} led your rotation with ${it.playCount} plays") }
                stats.topGenres.firstOrNull()?.let { add("${it.genre} accounted for ${it.sharePercent}% of your vibe") }
            }
            WrappedSummary(
                isMonthly = true,
                periodLabel = label,
                uniqueSongsCount = totalUnique,
                requiredUniqueSongs = RevenConfig.WRAPPED_REQUIRED_UNIQUE_SONGS,
                isEligible = eligible,
                stats = stats,
                milestones = milestones,
            )
        }
    }

    fun observeYearlyWrapped(): Flow<WrappedSummary> {
        val year = Calendar.getInstance().get(Calendar.YEAR)
        return combine(
            historyDao.observeEventsForYear(year),
            trackDao.observeCachedTracks(500),
            historyDao.observeUniqueSongsCount(),
        ) { yearEvents, cached, totalUnique ->
            val map = cached.associate { it.id to it.toDomain() }
            val stats = computeStats(yearEvents, map)
            val eligible = totalUnique >= RevenConfig.WRAPPED_REQUIRED_UNIQUE_SONGS
            val milestones = buildList {
                val mins = (stats.totalListeningMs / 60_000L).coerceAtLeast(0L)
                add("$mins minutes of pure sound in $year")
                add("${stats.uniqueSongsCount} unique tracks discovered")
                stats.topArtists.firstOrNull()?.let { add("Top Artist: ${it.artist}") }
                stats.topAlbum?.let { add("Most Played Album: $it") }
            }
            WrappedSummary(
                isMonthly = false,
                periodLabel = "$year Year in Music",
                uniqueSongsCount = totalUnique,
                requiredUniqueSongs = RevenConfig.WRAPPED_REQUIRED_UNIQUE_SONGS,
                isEligible = eligible,
                stats = stats,
                milestones = milestones,
            )
        }
    }

    suspend fun toggleLike(track: Track): Boolean {
        val existing = trackDao.getTrackById(track.id)
        val newLiked = !(existing?.isLiked ?: track.isLiked)
        if (existing == null) {
            trackDao.upsertTrack(track.toEntity(existingLiked = newLiked))
        } else {
            trackDao.setLiked(track.id, newLiked, if (newLiked) System.currentTimeMillis() else 0L)
        }
        return newLiked
    }

    suspend fun ensureTrackSaved(track: Track) {
        val existing = trackDao.getTrackById(track.id)
        trackDao.upsertTrack(
            track.toEntity(
                existingLiked = existing?.isLiked ?: track.isLiked,
                existingLikedAt = existing?.likedAtMs ?: 0L,
                existingLocalPath = existing?.localFilePath,
            )
        )
    }

    suspend fun addLikedTracks(tracks: List<Track>): Int {
        if (tracks.isEmpty()) return 0
        val unique = deduplicateTracksPreservingOrder(tracks)
        val existingMap = trackDao.getTracksByIds(unique.map { it.id }).associateBy { it.id }
        val now = System.currentTimeMillis()
        var newlyLikedCount = 0
        val entities = unique.mapIndexed { idx, track ->
            val old = existingMap[track.id]
            val wasLiked = old?.isLiked == true
            if (!wasLiked) newlyLikedCount++
            track.toEntity(
                existingLiked = true,
                existingLikedAt = old?.likedAtMs?.takeIf { it > 0L } ?: (now + idx),
                existingLocalPath = old?.localFilePath ?: track.localFilePath,
            )
        }
        trackDao.upsertTracks(entities)
        return newlyLikedCount
    }

    suspend fun recordMeaningfulPlay(track: Track, durationListenedMs: Long) {
        if (durationListenedMs < RevenConfig.MEANINGFUL_PLAY_MIN_MS &&
            (track.durationMs <= 0L || durationListenedMs < (track.durationMs * RevenConfig.MEANINGFUL_PLAY_MIN_RATIO).toLong())
        ) {
            return
        }
        ensureTrackSaved(track)
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val ym = SimpleDateFormat("yyyy-MM", Locale.US).format(Date(now))
        historyDao.insertEvent(
            ListeningEventEntity(
                trackId = track.id,
                title = track.title,
                artist = track.artist,
                album = track.album,
                genre = track.genre,
                artworkUrl = track.artworkUrl,
                playedAtMs = now,
                durationListenedMs = durationListenedMs,
                yearMonth = ym,
                year = cal.get(Calendar.YEAR),
            )
        )
    }

    suspend fun createPlaylist(
        name: String,
        description: String = "",
        artworkUrl: String = "",
        initialTracks: List<Track> = emptyList(),
        isImported: Boolean = false,
        importSource: String? = null,
    ): String {
        val uniqueTracks = deduplicateTracksPreservingOrder(initialTracks)
        val id = "pl_${UUID.randomUUID().toString().take(8)}"
        val resolvedArt = artworkUrl.ifBlank { uniqueTracks.firstOrNull()?.artworkUrl.orEmpty() }
        playlistDao.upsertPlaylist(
            PlaylistEntity(
                id = id,
                name = name.trim().ifBlank { "Untitled Playlist" },
                description = description,
                artworkUrl = resolvedArt,
                isPinned = false,
                isImported = isImported,
                importSource = importSource,
                createdAtMs = System.currentTimeMillis(),
            )
        )
        if (uniqueTracks.isNotEmpty()) {
            val existing = trackDao.getTracksByIds(uniqueTracks.map { it.id }).associateBy { it.id }
            val entities = uniqueTracks.map { t ->
                val old = existing[t.id]
                t.toEntity(
                    existingLiked = old?.isLiked ?: t.isLiked,
                    existingLikedAt = old?.likedAtMs ?: 0L,
                    existingLocalPath = old?.localFilePath ?: t.localFilePath,
                )
            }
            trackDao.upsertTracks(entities)
            val refs = uniqueTracks.mapIndexed { idx, track ->
                PlaylistTrackCrossRef(id, track.id, idx)
            }
            playlistDao.insertPlaylistTracks(refs)
        }
        return id
    }

    suspend fun addTrackToPlaylist(playlistId: String, track: Track) {
        addTracksToPlaylist(playlistId, listOf(track))
    }

    suspend fun addTracksToPlaylist(playlistId: String, tracks: List<Track>): Int {
        if (tracks.isEmpty()) return 0
        val existingTracks = playlistDao.getTracksForPlaylist(playlistId)
        val existingIds = existingTracks.map { it.id }.toSet()
        val existingSigs = existingTracks.map { trackSignature(it.title, it.artist) }.toSet()
        val toAdd = deduplicateTracksPreservingOrder(
            tracks = tracks,
            existingIds = existingIds,
            existingSignatures = existingSigs,
        )
        if (toAdd.isEmpty()) return 0

        val savedMap = trackDao.getTracksByIds(toAdd.map { it.id }).associateBy { it.id }
        val entities = toAdd.map { t ->
            val old = savedMap[t.id]
            t.toEntity(
                existingLiked = old?.isLiked ?: t.isLiked,
                existingLikedAt = old?.likedAtMs ?: 0L,
                existingLocalPath = old?.localFilePath ?: t.localFilePath,
            )
        }
        trackDao.upsertTracks(entities)
        var order = playlistDao.nextSortOrder(playlistId)
        val refs = toAdd.map { track ->
            PlaylistTrackCrossRef(playlistId, track.id, order++)
        }
        playlistDao.insertPlaylistTracks(refs)
        return toAdd.size
    }

    companion object {
        fun trackSignature(title: String, artist: String): String {
            val normTitle = title.trim().lowercase().replace(Regex("""\s+"""), " ")
            val normArtist = artist.trim().lowercase().replace(Regex("""\s+"""), " ")
            return "$normTitle|$normArtist"
        }

        fun deduplicateTracksPreservingOrder(
            tracks: List<Track>,
            existingIds: Set<String> = emptySet(),
            existingSignatures: Set<String> = emptySet(),
        ): List<Track> {
            val seenIds = existingIds.toMutableSet()
            val seenSigs = existingSignatures.toMutableSet()
            val result = ArrayList<Track>(tracks.size)
            for (track in tracks) {
                val sig = trackSignature(track.title, track.artist)
                val addedId = seenIds.add(track.id)
                val hasMeaningfulSig = track.title.isNotBlank()
                val addedSig = if (hasMeaningfulSig) seenSigs.add(sig) else true
                if (addedId && addedSig) {
                    result.add(track)
                }
            }
            return result
        }
    }

    suspend fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        playlistDao.removeTrackFromPlaylist(playlistId, trackId)
    }

    suspend fun reorderPlaylistTracks(playlistId: String, orderedTracks: List<Track>) {
        playlistDao.reorderPlaylistTracks(playlistId, orderedTracks.map { it.id })
    }

    suspend fun renamePlaylist(playlistId: String, newName: String) {
        if (newName.isNotBlank()) playlistDao.renamePlaylist(playlistId, newName.trim())
    }

    suspend fun togglePinPlaylist(playlistId: String) {
        val existing = playlistDao.getPlaylistById(playlistId) ?: return
        playlistDao.setPinned(playlistId, !existing.isPinned)
    }

    suspend fun deletePlaylist(playlistId: String) {
        playlistDao.clearPlaylistTracks(playlistId)
        playlistDao.deletePlaylist(playlistId)
    }

    suspend fun saveSearchQuery(query: String) {
        val cleaned = query.trim()
        if (cleaned.isNotBlank()) {
            searchHistoryDao.insertSearch(SearchHistoryEntity(cleaned, System.currentTimeMillis()))
        }
    }

    suspend fun removeSearchQuery(query: String) {
        searchHistoryDao.deleteSearch(query)
    }

    suspend fun clearSearchHistory() {
        searchHistoryDao.clearAll()
    }

    suspend fun clearListeningHistory() {
        historyDao.clearHistory()
    }

    suspend fun getTracksByIdsOrdered(ids: List<String>): List<Track> {
        if (ids.isEmpty()) return emptyList()
        val map = trackDao.getTracksByIds(ids).associate { it.id to it.toDomain() }
        return ids.mapNotNull { map[it] }
    }

    private fun computeStats(events: List<ListeningEventEntity>, trackMap: Map<String, Track>): ListeningStats {
        if (events.isEmpty()) return ListeningStats()

        val totalMs = events.sumOf { it.durationListenedMs }
        val uniqueIds = events.map { it.trackId }.distinct()

        val topArtists = events.groupBy { it.artist }
            .map { (artist, list) ->
                ArtistStat(
                    artist = artist,
                    playCount = list.size,
                    listeningMs = list.sumOf { it.durationListenedMs },
                    artworkUrl = list.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl.orEmpty(),
                )
            }
            .sortedByDescending { it.playCount }
            .take(5)

        val totalEvents = events.size.coerceAtLeast(1)
        val topGenres = events.groupBy { it.genre.ifBlank { "Electronic" } }
            .map { (genre, list) ->
                GenreStat(
                    genre = genre,
                    playCount = list.size,
                    sharePercent = ((list.size * 100f) / totalEvents).toInt().coerceIn(1, 100),
                )
            }
            .sortedByDescending { it.playCount }
            .take(5)

        val topSongs = events.groupBy { it.trackId }
            .map { (trackId, list) ->
                val sample = list.first()
                val domain = trackMap[trackId] ?: Track(
                    id = trackId,
                    title = sample.title,
                    artist = sample.artist,
                    album = sample.album,
                    genre = sample.genre,
                    artworkUrl = sample.artworkUrl,
                )
                TrackStat(
                    track = domain,
                    playCount = list.size,
                    listeningMs = list.sumOf { it.durationListenedMs },
                )
            }
            .sortedByDescending { it.playCount }
            .take(10)

        val topAlbum = events
            .map { it.album }
            .filter { it.isNotBlank() && !it.equals("Single", ignoreCase = true) }
            .groupingBy { it }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key
            ?: topSongs.firstOrNull()?.track?.album

        val (personalityTitle, personalitySub) = when {
            uniqueIds.size >= 25 && topGenres.size >= 4 ->
                "Sonic Cartographer" to "You roam effortlessly across genres and unearth fresh cuts."
            (topArtists.firstOrNull()?.playCount ?: 0) >= 5 ->
                "Devoted Loyalist" to "When an artist resonates, you stay locked into their sound."
            totalMs >= 30 * 60_000L ->
                "Deep Immersionist" to "Long uninterrupted sessions define your listening ritual."
            else ->
                "Night Curator" to "Deliberate, nocturnal, and selective with every track you play."
        }

        return ListeningStats(
            totalListeningMs = totalMs,
            totalPlays = events.size,
            uniqueSongsCount = uniqueIds.size,
            topArtists = topArtists,
            topGenres = topGenres,
            topSongs = topSongs,
            topAlbum = topAlbum,
            personalityTitle = personalityTitle,
            personalitySubtitle = personalitySub,
        )
    }
}
