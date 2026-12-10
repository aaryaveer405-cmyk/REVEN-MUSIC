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

package com.example.data.remote

import com.example.domain.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

interface TrackSearchBackend {
    suspend fun searchTracks(query: String): List<Track>
}

class CatalogTrackSearchBackend(
    private val jioSaavnProvider: JioSaavnProvider,
    private val pipedYouTubeProvider: PipedYouTubeProvider,
    private val audiusProvider: AudiusProvider,
    private val archiveProvider: InternetArchiveProvider,
) : TrackSearchBackend {
    override suspend fun searchTracks(query: String): List<Track> = coroutineScope {
        if (query.isBlank()) return@coroutineScope emptyList()
        val saavnDef = async { runCatchingNonFatal { jioSaavnProvider.searchTracks(query, 8) } }
        val ytDef = async { runCatchingNonFatal { pipedYouTubeProvider.searchTracks(query, 8) } }
        val audiusDef = async { runCatchingNonFatal { audiusProvider.searchTracks(query, 5) } }
        val archiveDef = async { runCatchingNonFatal { archiveProvider.searchTracks(query, 3) } }
        (saavnDef.await() + ytDef.await() + audiusDef.await() + archiveDef.await())
            .distinctBy { it.id }
    }

    private suspend inline fun runCatchingNonFatal(block: () -> List<Track>): List<Track> {
        return try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }
}

/**
 * Matches imported track metadata (e.g. from Spotify or CSV) against REVEN's full-length
 * streaming providers using NFKD normalization, artist overlap, duration tolerance,
 * version-word penalties (remix/live/slowed/cover), and ISRC fallback.
 * Never returns unrelated tracks or overwrites mismatched metadata onto wrong streams.
 */
class TrackMatcher(
    private val backend: TrackSearchBackend,
) {
    private val cache = HashMap<String, Track?>()

    data class Candidate(val track: Track, val score: Double)

    suspend fun resolveTracks(
        tracks: List<SpotifyTrackMetadata>,
        playlistName: String,
        onProgress: suspend (
            processed: Int,
            total: Int,
            matchedCount: Int,
            unmatchedCount: Int,
            currentLabel: String,
        ) -> Unit = { _, _, _, _, _ -> },
    ): ResolvedSpotifyImport {
        val total = tracks.size
        if (total == 0) {
            return ResolvedSpotifyImport(emptyList(), emptyList(), skippedDuplicates = 0)
        }
        val resolved = ArrayList<Track>(total)
        val unmatched = ArrayList<SpotifyUnmatchedTrack>()
        var processed = 0

        for (batch in tracks.chunked(3)) {
            currentCoroutineContext().ensureActive()
            val results = coroutineScope {
                batch.map { meta ->
                    async { meta to match(meta) }
                }.awaitAll()
            }
            for ((meta, matched) in results) {
                currentCoroutineContext().ensureActive()
                if (matched != null) {
                    resolved += matched
                } else {
                    unmatched += SpotifyUnmatchedTrack(
                        title = meta.title,
                        artist = meta.artist,
                        album = meta.album,
                        playlistName = playlistName,
                        reason = "No matching full track found",
                    )
                }
                processed++
                val label = if (meta.artist.isNotBlank()) "${meta.title} — ${meta.artist}" else meta.title
                onProgress(processed, total, resolved.size, unmatched.size, label)
            }
        }
        return ResolvedSpotifyImport(
            resolvedTracks = resolved,
            unmatchedTracks = unmatched,
            skippedDuplicates = 0,
        )
    }

    suspend fun match(track: SpotifyTrackMetadata): Track? {
        if (track.title.isBlank()) return null
        val key = "${normalizeTitle(track.title)}|${normalizeText(track.artist)}|${track.durationMs / 5000L}"
        val (searched, cached) = synchronized(cache) { cache.containsKey(key) to cache[key] }
        val found = if (searched) {
            cached
        } else {
            findBest(track).also { synchronized(cache) { cache[key] = it } }
        } ?: return null

        // Enrich blank artwork / generic album metadata only after strict match verification succeeds.
        return found.copy(
            artworkUrl = found.artworkUrl.ifBlank { track.artworkUrl },
            album = found.album.takeIf { it.isNotBlank() && !it.equals("Single", ignoreCase = true) }
                ?: track.album.ifBlank { found.album },
        )
    }

    fun clearCache() {
        synchronized(cache) { cache.clear() }
    }

    private suspend fun findBest(track: SpotifyTrackMetadata): Track? {
        val primaryQuery = searchQuery(track)
        if (primaryQuery.isBlank()) return null
        val primaryScored = searchWithRetry(primaryQuery).map { it to score(track, it) }
        pick(track, primaryScored, SONG_ACCEPT)?.let { return it }

        // ISRC lookup helps bridge non-Latin / localized title differences.
        val isrc = track.isrc?.trim()?.takeIf { it.length >= 10 }
        if (isrc != null) {
            val isrcScored = searchWithRetry(isrc).map { it to score(track, it) }
            pick(track, isrcScored, SONG_FALLBACK_ACCEPT)?.let { return it }
            val sourceSec = track.durationMs.takeIf { it > 0L }?.div(1000.0)
            if (sourceSec != null) {
                isrcScored.firstOrNull { (cand, _) ->
                    val candSec = cand.durationMs / 1000.0
                    cand.durationMs > 45_000L && abs(candSec - sourceSec) <= CLOSE_SECONDS + 2.0
                }?.first?.let { return it }
            }
        }

        val altQuery = fallbackSearchQuery(track, primaryQuery)
        val altScored = if (altQuery != null) {
            searchWithRetry(altQuery).map { it to score(track, it) }
        } else {
            emptyList()
        }
        pick(track, altScored, SONG_ACCEPT)?.let { return it }

        return pick(track, primaryScored + altScored, SONG_FALLBACK_ACCEPT)
    }

    private fun searchQuery(track: SpotifyTrackMetadata): String {
        val firstArtist = splitArtists(track.artist).firstOrNull().orEmpty()
        return "${cleanTitleForSearch(track.title)} $firstArtist".trim()
    }

    private fun fallbackSearchQuery(track: SpotifyTrackMetadata, primary: String): String? {
        val firstArtist = splitArtists(track.artist).firstOrNull().orEmpty()
        val raw = "${track.title} $firstArtist".trim()
        if (!raw.equals(primary, ignoreCase = true) && raw.isNotBlank()) return raw
        val album = track.album.trim().takeIf { it.isNotBlank() && !it.equals(track.title, ignoreCase = true) }
        if (album != null) return "${cleanTitleForSearch(track.title)} $album".trim()
        return null
    }

    private suspend fun searchWithRetry(query: String): List<Track> {
        repeat(2) { attempt ->
            try {
                return backend.searchTracks(query).take(16)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (attempt == 0) delay(350L)
            }
        }
        return emptyList()
    }

    internal fun pick(
        track: SpotifyTrackMetadata,
        scored: List<Pair<Track, Double>>,
        accept: Double = SONG_ACCEPT,
    ): Track? {
        if (scored.isEmpty()) return null
        val sourceSeconds = track.durationMs.takeIf { it > 0L }?.div(1000.0)
        if (sourceSeconds != null) {
            scored
                .filter { (cand, _) ->
                    val candSec = cand.durationMs.takeIf { it > 0L }?.div(1000.0) ?: return@filter false
                    abs(candSec - sourceSeconds) <= CLOSE_SECONDS
                }
                .maxByOrNull { it.second }
                ?.takeIf { it.second >= accept }
                ?.let { return it.first }
        }
        return scored.maxByOrNull { it.second }?.takeIf { it.second >= accept }?.first
    }

    internal fun score(track: SpotifyTrackMetadata, candidate: Track): Double {
        val targetTitle = normalizeTitle(track.title)
        val candidateTitle = normalizeTitle(candidate.title)
        if (targetTitle.isBlank() || candidateTitle.isBlank()) return 0.0

        var titleScore = similarity(targetTitle, candidateTitle)
        val targetArtists = splitArtists(track.artist).map(::normalizeText).filter { it.isNotEmpty() }
        val candidateArtists = splitArtists(candidate.artist).map(::normalizeText).filter { it.isNotEmpty() }

        var artistScore = if (targetArtists.isEmpty()) {
            0.5
        } else {
            targetArtists.maxOf { target ->
                candidateArtists.maxOfOrNull { similarity(target, it) } ?: 0.0
            }
        }

        // Video uploads on YouTube are often titled "Artist - Title (Official Video)"
        if (artistScore < 0.6 && targetArtists.any { it.isNotEmpty() && candidateTitle.contains(it) }) {
            artistScore = 0.8
            val stripped = targetArtists.fold(candidateTitle) { acc, a -> acc.replace(a, " ") }.trim()
            if (stripped.isNotBlank()) {
                titleScore = max(titleScore, similarity(targetTitle, stripped))
            }
        }

        if (titleScore < MIN_TITLE) return 0.0

        val durationScore = durationScore(track.durationMs, candidate.durationMs)
        val rawTarget = " ${normalizeText(track.title)} "
        val rawCandidate = " ${normalizeText(candidate.title)} "
        val versionPenalty = VERSION_WORDS.count { word ->
            rawCandidate.contains(" $word ") != rawTarget.contains(" $word ")
        } * VERSION_PENALTY

        // Punish unrelated artists so homonymous song titles don't pass on title + duration alone
        val artistMismatchPenalty = if (targetArtists.isNotEmpty() && candidateArtists.isNotEmpty() && artistScore < 0.2) {
            0.45
        } else {
            0.0
        }

        return titleScore * 0.5 +
            artistScore * 0.25 +
            durationScore * 0.25 +
            albumScore(track.album, candidate.album) -
            versionPenalty -
            artistMismatchPenalty
    }

    private fun albumScore(sourceAlbum: String, candidateAlbum: String): Double {
        if (candidateAlbum.isBlank()) return 0.0
        val candidate = " ${normalizeText(candidateAlbum)} "
        val source = " ${normalizeText(sourceAlbum)} "
        val liveAlbum = LIVE_ALBUM_WORDS.any { candidate.contains(" $it ") && !source.contains(" $it ") }
        if (liveAlbum) return -VERSION_PENALTY
        if (sourceAlbum.isBlank()) return 0.0
        return if (similarity(source.trim(), candidate.trim()) >= 0.8) 0.05 else 0.0
    }

    private fun durationScore(sourceMs: Long, candidateMs: Long): Double {
        if (sourceMs <= 0L || candidateMs <= 0L) return 0.5
        val diff = abs(sourceMs - candidateMs) / 1000.0
        return when {
            diff <= CLOSE_SECONDS -> 1.0
            diff <= 8.0 -> 0.6
            diff <= 20.0 -> 0.1
            diff <= 60.0 -> -0.3
            else -> -1.0
        }
    }

    companion object {
        const val SONG_ACCEPT = 0.62
        const val SONG_FALLBACK_ACCEPT = 0.50
        const val MIN_TITLE = 0.45
        const val CLOSE_SECONDS = 3.0
        private const val VERSION_PENALTY = 0.30

        private val VERSION_WORDS = listOf(
            "remix", "live", "instrumental", "inst", "acoustic", "karaoke", "cover", "sped up", "slowed",
            "nightcore", "reverb", "8d", "stage", "dance practice", "practice", "performance", "fancam",
            "concert", "rehearsal", "reaction", "1 hour", "hour", "loop", "extended",
            "japanese", "korean", "english", "chinese",
        )
        private val LIVE_ALBUM_WORDS = listOf("live", "tour", "concert", "unplugged", "session", "sessions")
        private val NOISE_IN_BRACKETS = Regex(
            """[(\[][^)\]]*\b(feat|ft|with|remaster|remastered|version|edit|mono|stereo|deluxe|explicit|clean|bonus|from|official|audio|video|lyrics?|visuali[sz]er|hd|hq|4k)\b[^)\]]*[)\]]""",
            RegexOption.IGNORE_CASE,
        )
        private val DASH_SUFFIX = Regex(
            """\s[-–—]\s.*(remaster|version|edit|mono|stereo|mix\b|from |live at|bonus).*$""",
            RegexOption.IGNORE_CASE,
        )
        private val FEAT_TAIL = Regex("""\s+(feat\.?|ft\.?|featuring|with)\s+.+$""", RegexOption.IGNORE_CASE)
        private val TRAILING_PARENS = Regex("""\s*\([^)]*\)\s*$""")
        private val COMBINING_MARKS = Regex("""\p{M}+""")
        private val JOINERS = Regex("""\s*(&|\+|\bfeat\.?|\bft\.?|\bfeaturing)\s*""", RegexOption.IGNORE_CASE)
        private val PUNCTUATION = Regex("""[^\p{L}\p{N}\s]""")
        private val ARTIST_SEPARATORS = Regex("""\s*(?:,|&|/|;|\s+[xX×]\s+|\bfeat\.?\s+|\bft\.?\s+|\bfeaturing\s+|\bwith\s+)\s*""", RegexOption.IGNORE_CASE)

        fun cleanTitleForSearch(title: String): String {
            var out = title.replace(NOISE_IN_BRACKETS, " ").replace(DASH_SUFFIX, " ").trim()
            out = out.replace(FEAT_TAIL, " ").trim()
            while (TRAILING_PARENS.containsMatchIn(out)) {
                val stripped = out.replace(TRAILING_PARENS, "").trim()
                if (stripped.isEmpty()) break
                out = stripped
            }
            return out.replace(Regex("""\s+"""), " ").trim().ifEmpty { title.trim() }
        }

        fun normalizeTitle(title: String): String = normalizeText(cleanTitleForSearch(title))

        fun normalizeText(text: String): String {
            val nfkd = Normalizer.normalize(text, Normalizer.Form.NFKD)
            return COMBINING_MARKS.replace(nfkd, "")
                .lowercase()
                .replace(JOINERS, " ")
                .replace(PUNCTUATION, " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
        }

        fun splitArtists(artist: String): List<String> =
            artist.split(ARTIST_SEPARATORS)
                .map { it.trim() }
                .filter { it.isNotEmpty() }

        fun similarity(a: String, b: String): Double {
            if (a.isEmpty() || b.isEmpty()) return 0.0
            if (a == b) return 1.0
            val tokensA = a.split(" ").filter { it.isNotEmpty() }.toSet()
            val tokensB = b.split(" ").filter { it.isNotEmpty() }.toSet()
            val intersection = tokensA.intersect(tokensB).size
            val union = tokensA.union(tokensB).size
            val jaccard = if (union == 0) 0.0 else intersection.toDouble() / union

            val compactA = a.replace(" ", "")
            val compactB = b.replace(" ", "")
            val edit = 1.0 - levenshtein(compactA, compactB).toDouble() / max(compactA.length, compactB.length)
            val containment = if (
                compactA.length >= 3 && compactB.length >= 3 &&
                (compactA.contains(compactB) || compactB.contains(compactA))
            ) {
                0.8
            } else {
                0.0
            }
            return maxOf(jaccard, edit, containment)
        }

        private fun levenshtein(a: String, b: String): Int {
            if (a.length > 200 || b.length > 200) return abs(a.length - b.length)
            var prev = IntArray(b.length + 1) { it }
            var curr = IntArray(b.length + 1)
            for (i in 1..a.length) {
                curr[0] = i
                for (j in 1..b.length) {
                    val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                    curr[j] = minOf(curr[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
                }
                val tmp = prev
                prev = curr
                curr = tmp
            }
            return prev[b.length]
        }
    }
}
