package com.example.data.remote

import android.content.Context
import android.net.Uri
import com.example.domain.model.Track
import kotlinx.coroutines.Dispatchers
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
    val unresolvedQueries: List<String>,
)

sealed interface PlaylistImportResult {
    data class Success(val data: ImportedPlaylistData) : PlaylistImportResult
    data class Error(val message: String) : PlaylistImportResult
}

class PlaylistImporter(
    private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val catalogEngine: CatalogEngine,
    private val deezerProvider: DeezerProvider? = null,
    private val pipedYouTubeProvider: PipedYouTubeProvider? = null,
) {

    suspend fun importFromFileUri(
        uri: Uri,
        onProgress: suspend (processed: Int, total: Int) -> Unit = { _, _ -> },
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

        val subset = parsed.take(100)
        val total = subset.size
        val resolved = mutableListOf<Track>()
        val unresolved = mutableListOf<String>()

        subset.forEachIndexed { idx, entry ->
            if (entry.directUrl != null && entry.directUrl.startsWith("http")) {
                resolved.add(
                    Track(
                        id = "m3u_${entry.title.hashCode()}_${entry.directUrl.hashCode()}",
                        title = entry.title,
                        artist = entry.artist.ifBlank { "Imported Stream" },
                        streamUrl = entry.directUrl,
                        sourceProvider = "M3U Import",
                    )
                )
            } else {
                val query = if (entry.artist.isNotBlank()) "${entry.title} ${entry.artist}" else entry.title
                val match = catalogEngine.searchAll(query).tracks.firstOrNull()
                if (match != null) resolved.add(match) else unresolved.add(query)
            }
            onProgress(idx + 1, total)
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
                    unresolvedQueries = unresolved,
                )
            )
        }
    }

    suspend fun importFromLink(
        rawUrl: String,
        onProgress: suspend (processed: Int, total: Int) -> Unit = { _, _ -> },
    ): PlaylistImportResult = withContext(Dispatchers.IO) {
        val url = rawUrl.trim()
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            return@withContext PlaylistImportResult.Error("Please enter a valid https:// playlist link.")
        }

        val isSpotify = url.contains("spotify.com", ignoreCase = true)
        val isAppleMusic = url.contains("music.apple.com", ignoreCase = true)
        val isYouTube = url.contains("youtube.com", ignoreCase = true) ||
            url.contains("music.youtube.com", ignoreCase = true) ||
            url.contains("youtu.be", ignoreCase = true)
        val isTidal = url.contains("tidal.com", ignoreCase = true)
        val isDeezer = url.contains("deezer.com", ignoreCase = true)

        if (!isSpotify && !isAppleMusic && !isYouTube && !isTidal && !isDeezer) {
            return@withContext PlaylistImportResult.Error(
                "Supported public playlist links: Spotify, Apple Music, YouTube / YouTube Music, Tidal, or Deezer — or import CSV / M3U files."
            )
        }

        // 1. Direct YouTube / YouTube Music playlist ID fetch
        if (isYouTube && pipedYouTubeProvider != null) {
            val listId = extractYouTubePlaylistId(url)
            if (!listId.isNullOrBlank()) {
                val ytTracks = runCatching { pipedYouTubeProvider.getPlaylistTracks("yt_pl_$listId") }.getOrDefault(emptyList())
                if (ytTracks.isNotEmpty()) {
                    val oembedTitle = fetchOembedTitle("https://www.youtube.com/oembed?url=${URLEncoder.encode(url, "UTF-8")}&format=json")
                    onProgress(ytTracks.size, ytTracks.size)
                    return@withContext PlaylistImportResult.Success(
                        ImportedPlaylistData(
                            title = oembedTitle ?: "YouTube Playlist",
                            sourceLabel = "YouTube Music Link",
                            artworkUrl = ytTracks.firstOrNull()?.artworkUrl.orEmpty(),
                            resolvedTracks = ytTracks.distinctBy { it.id },
                            unresolvedQueries = emptyList(),
                        )
                    )
                }
            }
        }

        // 2. Direct Deezer playlist fetch
        if (isDeezer && deezerProvider != null) {
            val dzId = Regex("""playlist/(\d+)""").find(url)?.groupValues?.getOrNull(1)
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
                    onProgress(dzTracks.size, dzTracks.size)
                    return@withContext PlaylistImportResult.Success(
                        ImportedPlaylistData(
                            title = dzTitle ?: "Deezer Playlist",
                            sourceLabel = "Deezer Link",
                            artworkUrl = dzArt.ifBlank { dzTracks.firstOrNull()?.artworkUrl.orEmpty() },
                            resolvedTracks = dzTracks.distinctBy { it.id },
                            unresolvedQueries = emptyList(),
                        )
                    )
                }
            }
        }

        // 3. Public HTML/oEmbed fallback (Spotify, Apple Music, Tidal, or YouTube fallback)
        val sourceLabel = when {
            isSpotify -> "Spotify Link"
            isAppleMusic -> "Apple Music Link"
            isTidal -> "Tidal Link"
            isDeezer -> "Deezer Link"
            else -> "YouTube Music Link"
        }
        val oembedEndpoint = when {
            isSpotify -> "https://open.spotify.com/oembed?url=${URLEncoder.encode(url, "UTF-8")}"
            isYouTube -> "https://www.youtube.com/oembed?url=${URLEncoder.encode(url, "UTF-8")}&format=json"
            else -> null
        }

        val (htmlTitle, extractedQueries) = extractPublicHtmlMetadata(url)
        val playlistTitle = oembedEndpoint?.let { fetchOembedTitle(it) } ?: htmlTitle
        val effectiveQueries = extractedQueries.ifEmpty {
            if (!playlistTitle.isNullOrBlank()) {
                // Search catalogEngine for playlist title to get relevant tracks if HTML metadata had no songs
                runCatching { catalogEngine.searchAll(playlistTitle).tracks.map { "${it.title} ${it.artist}" } }.getOrDefault(emptyList())
            } else emptyList()
        }

        if (effectiveQueries.isEmpty()) {
            val guidance = "This playlist is private or does not expose public track details. Sign in with your account or import a CSV / M3U file instead."
            return@withContext PlaylistImportResult.Error(guidance)
        }

        val subset = effectiveQueries.take(200)
        val resolved = mutableListOf<Track>()
        val unresolved = mutableListOf<String>()
        subset.forEachIndexed { idx, q ->
            val tracks = catalogEngine.searchAll(q).tracks
            if (tracks.isNotEmpty()) {
                resolved.add(tracks.first())
            } else {
                unresolved.add(q)
            }
            onProgress(idx + 1, subset.size)
        }

        if (resolved.isEmpty()) {
            PlaylistImportResult.Error(
                "Found '${playlistTitle ?: "playlist"}', but no matching public tracks were available. Try signing in with your account or importing CSV / M3U."
            )
        } else {
            PlaylistImportResult.Success(
                ImportedPlaylistData(
                    title = playlistTitle ?: "Imported $sourceLabel",
                    sourceLabel = sourceLabel,
                    artworkUrl = resolved.firstOrNull()?.artworkUrl.orEmpty(),
                    resolvedTracks = resolved.distinctBy { it.id },
                    unresolvedQueries = unresolved,
                )
            )
        }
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

    private fun extractPublicHtmlMetadata(url: String): Pair<String?, List<String>> {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
            .build()
        val html = runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
            }
        }.getOrDefault("")
        if (html.isBlank()) return null to emptyList()

        val ogTitle = Regex("""<meta\s+(?:property|name)="og:title"\s+content="([^"]+)"""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() }

        val metaSongTitles = Regex("""<meta\s+(?:property|name)="music:song"\s+content="([^"]+)"""", RegexOption.IGNORE_CASE)
            .findAll(html).map { it.groupValues[1].trim() }.toList()
        val ariaTrackTitles = Regex("""aria-label="track\s+([^"]+)"""", RegexOption.IGNORE_CASE)
            .findAll(html).map { it.groupValues[1].trim() }.toList()
        
        val jsonLdTracks = mutableListOf<String>()
        val jsonLdRegex = Regex("""<script\s+type="application/ld\+json">([\s\S]*?)</script>""", RegexOption.IGNORE_CASE)
        jsonLdRegex.findAll(html).forEach { match ->
            val jsonText = match.groupValues[1]
            runCatching {
                val json = JSONObject(jsonText.trim())
                val tracksArr = json.optJSONArray("track") ?: json.optJSONArray("itemListElement")
                if (tracksArr != null) {
                    for (i in 0 until tracksArr.length()) {
                        val tr = tracksArr.optJSONObject(i) ?: continue
                        val item = tr.optJSONObject("item") ?: tr
                        val name = item.optString("name")
                        val artist = item.optJSONObject("byArtist")?.optString("name")
                            ?: item.optString("byArtist")
                            ?: item.optString("creator")
                        if (name.isNotBlank()) {
                            jsonLdTracks.add(if (!artist.isNullOrBlank()) "$name $artist" else name)
                        }
                    }
                }
            }
        }

        val basicJsonLdTracks = Regex(""""@type"\s*:\s*"MusicRecording"[^}]*"name"\s*:\s*"([^"]+)"""", RegexOption.IGNORE_CASE)
            .findAll(html).map { it.groupValues[1].trim() }.toList()

        val queries = mutableListOf<String>()
        if (jsonLdTracks.isNotEmpty()) queries.addAll(jsonLdTracks)
        if (basicJsonLdTracks.isNotEmpty()) queries.addAll(basicJsonLdTracks)
        if (metaSongTitles.isNotEmpty()) queries.addAll(metaSongTitles)
        if (ariaTrackTitles.isNotEmpty()) queries.addAll(ariaTrackTitles)

        return ogTitle to queries.distinct().take(200)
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
}
