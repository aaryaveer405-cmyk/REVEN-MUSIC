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
) {

    suspend fun importFromFileUri(uri: Uri): PlaylistImportResult = withContext(Dispatchers.IO) {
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

        val resolved = mutableListOf<Track>()
        val unresolved = mutableListOf<String>()
        parsed.take(40).forEach { entry ->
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
        }

        if (resolved.isEmpty()) {
            PlaylistImportResult.Error("Could not match any tracks from this file in available public catalogs.")
        } else {
            PlaylistImportResult.Success(
                ImportedPlaylistData(
                    title = fileName,
                    sourceLabel = if (isM3u) "M3U File" else "CSV File",
                    resolvedTracks = resolved.distinctBy { it.id },
                    unresolvedQueries = unresolved,
                )
            )
        }
    }

    suspend fun importFromLink(rawUrl: String): PlaylistImportResult = withContext(Dispatchers.IO) {
        val url = rawUrl.trim()
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            return@withContext PlaylistImportResult.Error("Please enter a valid https:// playlist link.")
        }

        val isSpotify = url.contains("spotify.com", ignoreCase = true)
        val isYouTube = url.contains("youtube.com", ignoreCase = true) || url.contains("youtu.be", ignoreCase = true)

        if (!isSpotify && !isYouTube) {
            return@withContext PlaylistImportResult.Error(
                "Supported links: public Spotify or YouTube Music playlist URLs, or import CSV/M3U files."
            )
        }

        val sourceLabel = if (isSpotify) "Spotify Link" else "YouTube Music Link"
        val oembedEndpoint = if (isSpotify) {
            "https://open.spotify.com/oembed?url=${URLEncoder.encode(url, "UTF-8")}"
        } else {
            "https://www.youtube.com/oembed?url=${URLEncoder.encode(url, "UTF-8")}&format=json"
        }

        val playlistTitle = runCatching {
            val req = Request.Builder().url(oembedEndpoint).build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    JSONObject(resp.body?.string().orEmpty()).optString("title").takeIf { it.isNotBlank() }
                } else null
            }
        }.getOrNull()

        // Try fetching public page metadata for visible track titles without bypassing auth/DRM
        val extractedQueries = extractPublicTrackQueries(url)
        val effectiveQueries = if (extractedQueries.isNotEmpty()) {
            extractedQueries
        } else if (!playlistTitle.isNullOrBlank()) {
            listOf(playlistTitle)
        } else {
            return@withContext PlaylistImportResult.Error(
                "This playlist appears private or unavailable publicly. Export it as CSV/M3U to import directly."
            )
        }

        val resolved = mutableListOf<Track>()
        val unresolved = mutableListOf<String>()
        effectiveQueries.take(25).forEach { q ->
            val tracks = catalogEngine.searchAll(q).tracks
            if (tracks.isNotEmpty()) {
                if (extractedQueries.isEmpty()) {
                    resolved.addAll(tracks.take(8))
                } else {
                    resolved.add(tracks.first())
                }
            } else {
                unresolved.add(q)
            }
        }

        if (resolved.isEmpty()) {
            PlaylistImportResult.Error(
                "Found '${playlistTitle ?: "playlist"}', but no matching public catalog tracks were resolved. Try importing an exported CSV/M3U file."
            )
        } else {
            PlaylistImportResult.Success(
                ImportedPlaylistData(
                    title = playlistTitle ?: "Imported $sourceLabel",
                    sourceLabel = sourceLabel,
                    resolvedTracks = resolved.distinctBy { it.id },
                    unresolvedQueries = unresolved,
                )
            )
        }
    }

    private fun extractPublicTrackQueries(url: String): List<String> {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
            .build()
        val html = runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
            }
        }.getOrDefault("")
        if (html.isBlank()) return emptyList()

        val metaSongTitles = Regex("""<meta\s+(?:property|name)="music:song"\s+content="([^"]+)"""", RegexOption.IGNORE_CASE)
            .findAll(html).map { it.groupValues[1].trim() }.toList()
        val ogDesc = Regex("""<meta\s+(?:property|name)="og:description"\s+content="([^"]+)"""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.get(1)?.trim().orEmpty()

        val queries = mutableListOf<String>()
        if (metaSongTitles.isNotEmpty()) {
            queries.addAll(metaSongTitles.take(15))
        }
        if (ogDesc.contains("·")) {
            ogDesc.split("·").map { it.trim() }.filter { it.length > 2 }.take(6).let { queries.addAll(it) }
        }
        return queries.distinct()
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
