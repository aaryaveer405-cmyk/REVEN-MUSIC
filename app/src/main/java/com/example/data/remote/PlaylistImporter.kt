package com.example.data.remote

import android.content.Context
import android.net.Uri
import com.example.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder

data class ImportedPlaylistData(
    val title: String,
    val sourceLabel: String,
    val artworkUrl: String = "",
    val resolvedTracks: List<Track>,
    val unmatchedTracks: List<SpotifyUnmatchedTrack> = emptyList(),
    val warnings: List<String> = emptyList(),
)

sealed interface PlaylistImportResult {
    data class Success(val data: ImportedPlaylistData) : PlaylistImportResult
    data class Error(val message: String) : PlaylistImportResult
}

/**
 * Handles Spotify share links (via SpotifyPlaylistManager + strict TrackMatcher),
 * direct YouTube/Deezer playlist links, and local CSV/M3U playlist files.
 * Never falls back to searching by playlist title or inserting unrelated tracks.
 */
class PlaylistImporter(
    private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val spotifyPlaylistManager: SpotifyPlaylistManager? = null,
    private val trackMatcher: TrackMatcher,
    private val deezerProvider: DeezerProvider? = null,
    private val pipedYouTubeProvider: PipedYouTubeProvider? = null,
) {
    constructor(
        context: Context,
        okHttpClient: OkHttpClient,
        catalogEngine: CatalogEngine,
        spotifyPlaylistManager: SpotifyPlaylistManager? = null,
        trackMatcher: TrackMatcher? = null,
        deezerProvider: DeezerProvider? = null,
        pipedYouTubeProvider: PipedYouTubeProvider? = null,
    ) : this(
        context = context,
        okHttpClient = okHttpClient,
        spotifyPlaylistManager = spotifyPlaylistManager,
        trackMatcher = trackMatcher ?: TrackMatcher(object : TrackSearchBackend {
            override suspend fun searchTracks(query: String): List<Track> =
                catalogEngine.searchAll(query).tracks
        }),
        deezerProvider = deezerProvider,
        pipedYouTubeProvider = pipedYouTubeProvider,
    )

    suspend fun importFromFileUri(
        uri: Uri,
        onProgress: suspend (processed: Int, total: Int, matched: Int, unmatched: Int, label: String) -> Unit = { _, _, _, _, _ -> },
    ): PlaylistImportResult = withContext(Dispatchers.IO) {
        val text = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.getOrNull() ?: return@withContext PlaylistImportResult.Error("Unable to read the selected playlist file.")

        val fileName = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')
            ?.takeIf { it.isNotBlank() } ?: "Imported Playlist"

        val isM3u = text.contains("#EXTM3U", ignoreCase = true) || text.contains("#EXTINF", ignoreCase = true)
        val parsed = if (isM3u) parseM3u(text) else parseCsv(text)
        if (parsed.isEmpty()) {
            return@withContext PlaylistImportResult.Error(
                "No valid tracks found. Supported formats: CSV (Track, Artist) or M3U/M3U8."
            )
        }

        val subset = parsed.take(MAX_IMPORT_TRACKS)
        val total = subset.size
        val resolved = mutableListOf<Track>()
        val unmatched = mutableListOf<SpotifyUnmatchedTrack>()

        val searchQueue = mutableListOf<SpotifyTrackMetadata>()
        var processedSoFar = 0

        subset.forEach { entry ->
            currentCoroutineContext().ensureActive()
            if (entry.directUrl != null && entry.directUrl.startsWith("http")) {
                resolved.add(
                    Track(
                        id = "m3u_${entry.title.hashCode()}_${entry.directUrl.hashCode()}",
                        title = entry.title,
                        artist = entry.artist.ifBlank { "Imported Stream" },
                        streamUrl = entry.directUrl,
                        sourceProvider = "M3U Import",
                    ),
                )
                processedSoFar++
                onProgress(processedSoFar, total, resolved.size, unmatched.size, entry.title)
            } else {
                searchQueue += SpotifyTrackMetadata(
                    title = entry.title,
                    artist = entry.artist,
                )
            }
        }

        if (searchQueue.isNotEmpty()) {
            val baseProcessed = processedSoFar
            val matchedResult = trackMatcher.resolveTracks(searchQueue, fileName) { done, _, _, _, label ->
                onProgress(baseProcessed + done, total, resolved.size + done, unmatched.size, label)
            }
            resolved.addAll(matchedResult.resolvedTracks)
            unmatched.addAll(matchedResult.unmatchedTracks)
        }

        if (resolved.isEmpty()) {
            PlaylistImportResult.Error("Could not match any tracks from this file in available public catalogs.")
        } else {
            PlaylistImportResult.Success(
                ImportedPlaylistData(
                    title = fileName,
                    sourceLabel = if (isM3u) "M3U File" else "CSV File",
                    artworkUrl = resolved.firstOrNull()?.artworkUrl.orEmpty(),
                    resolvedTracks = resolved.distinctBy { it.id },
                    unmatchedTracks = unmatched,
                ),
            )
        }
    }

    suspend fun importFromLink(
        rawUrl: String,
        onProgress: suspend (processed: Int, total: Int, matched: Int, unmatched: Int, label: String) -> Unit = { _, _, _, _, _ -> },
    ): PlaylistImportResult = withContext(Dispatchers.IO) {
        val rawTrimmed = rawUrl.trim()
        val extracted = extractUrl(rawTrimmed) ?: rawTrimmed
        val resolvedShort = if (SHORT_LINK_HOSTS.any { extracted.contains(it, ignoreCase = true) }) {
            resolveShortLink(extracted)
        } else {
            extracted
        }

        val isSpotify = resolvedShort.contains("spotify", ignoreCase = true)
        val isYouTube = resolvedShort.contains("youtube.com", ignoreCase = true) ||
            resolvedShort.contains("youtu.be", ignoreCase = true)
        val isDeezer = resolvedShort.contains("deezer.com", ignoreCase = true)

        if (!isSpotify && !isYouTube && !isDeezer) {
            return@withContext PlaylistImportResult.Error(
                "Paste a Spotify playlist/album/track link, YouTube Music playlist link, Deezer link, or import a CSV / M3U file."
            )
        }

        // 1. Spotify links: full Web API + Pathfinder + Embed parsing + strict TrackMatcher
        if (isSpotify) {
            val manager = spotifyPlaylistManager
                ?: return@withContext PlaylistImportResult.Error("Spotify link resolver is unavailable.")
            val linkResult = manager.resolvePublicLink(resolvedShort)
                ?: return@withContext PlaylistImportResult.Error(
                    "Couldn't read that Spotify link. Make sure the playlist is public, or sign in with Spotify to import private/full playlists."
                )
            val resolved = trackMatcher.resolveTracks(linkResult.tracks, linkResult.name, onProgress)
            if (resolved.resolvedTracks.isEmpty()) {
                return@withContext PlaylistImportResult.Error(
                    "Found '${linkResult.name}' (${linkResult.tracks.size} tracks), but none could be matched to playable streams."
                )
            }
            return@withContext PlaylistImportResult.Success(
                ImportedPlaylistData(
                    title = linkResult.name,
                    sourceLabel = "Spotify",
                    artworkUrl = linkResult.artworkUrl.ifBlank { resolved.resolvedTracks.firstOrNull()?.artworkUrl.orEmpty() },
                    resolvedTracks = resolved.resolvedTracks.distinctBy { it.id },
                    unmatchedTracks = resolved.unmatchedTracks,
                    warnings = linkResult.warnings,
                ),
            )
        }

        // 2. Direct YouTube / YouTube Music playlist
        if (isYouTube && pipedYouTubeProvider != null) {
            val listId = extractYouTubePlaylistId(resolvedShort)
            if (!listId.isNullOrBlank()) {
                val ytTracks = runCatching { pipedYouTubeProvider.getPlaylistTracks("yt_pl_$listId") }.getOrDefault(emptyList())
                if (ytTracks.isNotEmpty()) {
                    val oembedTitle = fetchOembedTitle(
                        "https://www.youtube.com/oembed?url=${URLEncoder.encode(resolvedShort, "UTF-8")}&format=json",
                    )
                    onProgress(ytTracks.size, ytTracks.size, ytTracks.size, 0, oembedTitle ?: "YouTube Playlist")
                    return@withContext PlaylistImportResult.Success(
                        ImportedPlaylistData(
                            title = oembedTitle ?: "YouTube Playlist",
                            sourceLabel = "YouTube Music Link",
                            artworkUrl = ytTracks.firstOrNull()?.artworkUrl.orEmpty(),
                            resolvedTracks = ytTracks.distinctBy { it.id },
                        ),
                    )
                }
            }
        }

        // 3. Direct Deezer playlist
        if (isDeezer && deezerProvider != null) {
            val dzId = Regex("""playlist/(\d+)""").find(resolvedShort)?.groupValues?.getOrNull(1)
            if (!dzId.isNullOrBlank()) {
                val dzJson = runCatching {
                    val req = Request.Builder().url("https://api.deezer.com/playlist/$dzId").build()
                    okHttpClient.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) JSONObject(resp.body?.string().orEmpty()) else null
                    }
                }.getOrNull()
                val dzTitle = dzJson?.optString("title")?.takeIf { it.isNotBlank() }
                val dzArt = dzJson?.optString("picture_big").orEmpty()
                val dzTracks = runCatching { deezerProvider.getPlaylistTracks("deezer_pl_$dzId") }.getOrDefault(emptyList())
                if (dzTracks.isNotEmpty()) {
                    onProgress(dzTracks.size, dzTracks.size, dzTracks.size, 0, dzTitle ?: "Deezer Playlist")
                    return@withContext PlaylistImportResult.Success(
                        ImportedPlaylistData(
                            title = dzTitle ?: "Deezer Playlist",
                            sourceLabel = "Deezer Link",
                            artworkUrl = dzArt.ifBlank { dzTracks.firstOrNull()?.artworkUrl.orEmpty() },
                            resolvedTracks = dzTracks.distinctBy { it.id },
                        ),
                    )
                }
            }
        }

        return@withContext PlaylistImportResult.Error(
            "Unable to extract tracks from this link. For Spotify playlists, sign in with Spotify above or export as CSV / M3U."
        )
    }

    private fun extractUrl(text: String): String? {
        if (text.startsWith("spotify:", ignoreCase = true)) return text
        return Regex("""https?://\S+""").find(text)?.value?.trimEnd('.', ',', ')', '"', '\'', '>', ']')
    }

    private fun resolveShortLink(url: String): String {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", SpotifyPlaylistManager.DESKTOP_USER_AGENT)
            .build()
        return runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                val finalUrl = resp.request.url.toString()
                if (SpotifyPlaylistManager.SPOTIFY_URL_REGEX.containsMatchIn(finalUrl)) return finalUrl
                val body = resp.body?.string().orEmpty()
                SpotifyPlaylistManager.SPOTIFY_URL_REGEX.find(body)?.let {
                    return "https://open.spotify.com/${it.groupValues[1].lowercase()}/${it.groupValues[2]}"
                }
                finalUrl
            }
        }.getOrDefault(url)
    }

    private fun fetchOembedTitle(oembedEndpoint: String): String? {
        return runCatching {
            val req = Request.Builder().url(oembedEndpoint).build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    JSONObject(resp.body?.string().orEmpty()).optString("title").takeIf { it.isNotBlank() }
                } else null
            }
        }.getOrNull()
    }

    private fun extractYouTubePlaylistId(url: String): String? {
        return runCatching {
            Uri.parse(url).getQueryParameter("list")?.takeIf { it.isNotBlank() }
        }.getOrNull() ?: Regex("""[?&]list=([A-Za-z0-9_-]+)""").find(url)?.groupValues?.getOrNull(1)
    }

    internal data class ParsedEntry(
        val title: String,
        val artist: String = "",
        val directUrl: String? = null,
    )

    internal fun parseM3u(content: String): List<ParsedEntry> {
        val entries = mutableListOf<ParsedEntry>()
        var pendingTitle = ""
        var pendingArtist = ""
        content.lines().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#EXTM3U", ignoreCase = true)) return@forEach
            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                val meta = line.substringAfter(",", "").trim()
                if (meta.contains(" - ")) {
                    pendingArtist = meta.substringBefore(" - ").trim()
                    pendingTitle = meta.substringAfter(" - ").trim()
                } else {
                    pendingTitle = meta
                    pendingArtist = ""
                }
            } else if (!line.startsWith("#")) {
                val title = pendingTitle.ifBlank {
                    line.substringAfterLast('/').substringBeforeLast('.').replace("_", " ")
                }
                entries.add(ParsedEntry(title = title, artist = pendingArtist, directUrl = line))
                pendingTitle = ""
                pendingArtist = ""
            }
        }
        return entries
    }

    internal fun parseCsv(content: String): List<ParsedEntry> {
        val lines = content.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.isEmpty()) return emptyList()
        val header = splitCsvLine(lines.first()).map { it.lowercase() }
        val hasHeader = header.any {
            it.contains("track") || it.contains("title") || it.contains("song") || it.contains("artist")
        }
        val titleIdx = header.indexOfFirst { it.contains("track") || it.contains("title") || it.contains("song") }
            .takeIf { it >= 0 } ?: 0
        val artistIdx = header.indexOfFirst { it.contains("artist") }.takeIf { it >= 0 } ?: 1

        val dataLines = if (hasHeader) lines.drop(1) else lines
        return dataLines.mapNotNull { line ->
            val cols = splitCsvLine(line)
            val title = cols.getOrNull(titleIdx)?.trim().orEmpty()
            val artist = cols.getOrNull(artistIdx)?.trim().orEmpty()
            if (title.isBlank()) null else ParsedEntry(title = title, artist = artist)
        }
    }

    private fun splitCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    result.add(current.toString().trim())
                    current.clear()
                }
                else -> current.append(ch)
            }
        }
        result.add(current.toString().trim())
        return result
    }

    companion object {
        private const val MAX_IMPORT_TRACKS = 2000
        private val SHORT_LINK_HOSTS = listOf("spotify.link", "spotify.app.link", "spoti.fi")
    }
}
