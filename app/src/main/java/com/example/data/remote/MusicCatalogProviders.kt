package com.example.data.remote

import com.example.data.local.TrackDao
import com.example.data.local.toEntity
import com.example.domain.model.Album
import com.example.domain.model.Artist
import com.example.domain.model.AudioQuality
import com.example.domain.model.Playlist
import com.example.domain.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

interface MusicCatalogProvider {
    val providerName: String
    suspend fun getTrendingTracks(limit: Int = 25): List<Track>
    suspend fun getUndergroundOrDiscoveryTracks(limit: Int = 20): List<Track>
    suspend fun getTracksByMoodOrGenre(tag: String, limit: Int = 20): List<Track>
    suspend fun searchTracks(query: String, limit: Int = 25): List<Track>
    suspend fun searchArtists(query: String, limit: Int = 15): List<Artist>
    suspend fun searchAlbums(query: String, limit: Int = 15): List<Album>
    suspend fun searchPlaylists(query: String, limit: Int = 15): List<Playlist>
    suspend fun getArtistTracks(artistId: String, limit: Int = 25): List<Track>
    suspend fun getPlaylistTracks(playlistId: String): List<Track>
}

class AudiusProvider(private val okHttpClient: OkHttpClient) : MusicCatalogProvider {
    override val providerName: String = "Audius"

    @Volatile
    private var cachedHost: String? = null
    private val appNameParam = "REVEN_MUSIC_PLAYER"

    private val searchClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(3000, TimeUnit.MILLISECONDS)
            .readTimeout(3000, TimeUnit.MILLISECONDS)
            .callTimeout(4500, TimeUnit.MILLISECONDS)
            .build()
    }

    private suspend fun resolveHost(client: OkHttpClient = okHttpClient): String = withContext(Dispatchers.IO) {
        cachedHost?.let { return@withContext it }
        val request = Request.Builder()
            .url("https://api.audius.co")
            .header("Accept", "application/json")
            .build()
        runCatching {
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body?.string().orEmpty()
                val json = JSONObject(body)
                val data = json.optJSONArray("data") ?: return@runCatching null
                if (data.length() > 0) data.optString(0).trimEnd('/') else null
            }
        }.getOrNull()?.also { cachedHost = it } ?: "https://discoveryprovider.audius.co"
    }

    private suspend fun getJson(path: String, client: OkHttpClient = okHttpClient): JSONObject? = withContext(Dispatchers.IO) {
        val host = resolveHost(client)
        val sep = if (path.contains("?")) "&" else "?"
        val url = "$host$path${sep}app_name=$appNameParam"
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .build()
        val firstAttempt = runCatching {
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) null else JSONObject(resp.body?.string().orEmpty())
            }
        }.getOrNull()
        if (firstAttempt != null) return@withContext firstAttempt

        // Refresh host once if node was unreachable
        cachedHost = null
        val fallbackHost = resolveHost(client)
        if (fallbackHost == host) return@withContext null
        val retryReq = Request.Builder()
            .url("$fallbackHost$path${sep}app_name=$appNameParam")
            .header("Accept", "application/json")
            .build()
        runCatching {
            client.newCall(retryReq).execute().use { resp ->
                if (!resp.isSuccessful) null else JSONObject(resp.body?.string().orEmpty())
            }
        }.getOrNull()
    }

    override suspend fun getTrendingTracks(limit: Int): List<Track> {
        val host = resolveHost()
        val json = getJson("/v1/tracks/trending?limit=$limit") ?: return emptyList()
        return parseTrackArray(json.optJSONArray("data"), host)
    }

    override suspend fun getUndergroundOrDiscoveryTracks(limit: Int): List<Track> {
        val host = resolveHost()
        val json = getJson("/v1/tracks/underground/trending?limit=$limit")
            ?: getJson("/v1/tracks/trending?time=week&limit=$limit")
            ?: return emptyList()
        return parseTrackArray(json.optJSONArray("data"), host)
    }

    override suspend fun getTracksByMoodOrGenre(tag: String, limit: Int): List<Track> {
        val host = resolveHost()
        val encoded = encode(tag)
        val json = getJson("/v1/tracks/trending?genre=$encoded&limit=$limit")
            ?: getJson("/v1/tracks/search?query=$encoded&limit=$limit")
            ?: return emptyList()
        val list = parseTrackArray(json.optJSONArray("data"), host)
        return if (list.isNotEmpty()) list else searchTracks(tag, limit)
    }

    override suspend fun searchTracks(query: String, limit: Int): List<Track> {
        if (query.isBlank()) return emptyList()
        val host = resolveHost(searchClient)
        val json = getJson("/v1/tracks/search?query=${encode(query)}&limit=$limit", client = searchClient) ?: return emptyList()
        return parseTrackArray(json.optJSONArray("data"), host)
    }

    override suspend fun searchArtists(query: String, limit: Int): List<Artist> {
        if (query.isBlank()) return emptyList()
        val json = getJson("/v1/users/search?query=${encode(query)}&limit=$limit", client = searchClient) ?: return emptyList()
        val arr = json.optJSONArray("data") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val u = arr.optJSONObject(i) ?: continue
                val id = u.optString("id").takeIf { it.isNotBlank() } ?: continue
                val pic = u.optJSONObject("profile_picture")
                val imgUrl = pic?.optString("480x480").orEmpty()
                    .ifBlank { pic?.optString("150x150").orEmpty() }
                add(
                    Artist(
                        id = "audius_user_$id",
                        name = u.optString("name").ifBlank { u.optString("handle") },
                        imageUrl = imgUrl,
                        followersCount = u.optInt("follower_count", 0),
                        bio = u.optString("bio", ""),
                        sourceProvider = providerName,
                    )
                )
            }
        }
    }

    override suspend fun searchAlbums(query: String, limit: Int): List<Album> {
        val playlists = searchPlaylists(query, limit)
        return playlists.map { pl ->
            Album(
                id = pl.id,
                title = pl.name,
                artist = pl.description.ifBlank { "Various Artists" },
                artworkUrl = pl.artworkUrl,
                trackCount = pl.tracks.size,
                sourceProvider = providerName,
                tracks = pl.tracks,
            )
        }
    }

    override suspend fun searchPlaylists(query: String, limit: Int): List<Playlist> {
        if (query.isBlank()) return emptyList()
        val json = getJson("/v1/playlists/search?query=${encode(query)}&limit=$limit", client = searchClient) ?: return emptyList()
        val arr = json.optJSONArray("data") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val p = arr.optJSONObject(i) ?: continue
                val id = p.optString("id").takeIf { it.isNotBlank() } ?: continue
                val art = p.optJSONObject("artwork")
                val artUrl = art?.optString("480x480").orEmpty()
                    .ifBlank { art?.optString("150x150").orEmpty() }
                val user = p.optJSONObject("user")?.optString("name").orEmpty()
                add(
                    Playlist(
                        id = "audius_pl_$id",
                        name = p.optString("playlist_name", "Playlist"),
                        description = user.ifBlank { p.optString("description", "") },
                        artworkUrl = artUrl,
                        tracks = emptyList(),
                    )
                )
            }
        }
    }

    override suspend fun getArtistTracks(artistId: String, limit: Int): List<Track> {
        val rawId = artistId.removePrefix("audius_user_")
        val host = resolveHost()
        val json = getJson("/v1/users/$rawId/tracks?limit=$limit") ?: return emptyList()
        return parseTrackArray(json.optJSONArray("data"), host)
    }

    override suspend fun getPlaylistTracks(playlistId: String): List<Track> {
        val rawId = playlistId.removePrefix("audius_pl_")
        val host = resolveHost()
        val json = getJson("/v1/playlists/$rawId/tracks") ?: return emptyList()
        return parseTrackArray(json.optJSONArray("data"), host)
    }

    private fun parseTrackArray(arr: JSONArray?, host: String): List<Track> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val t = arr.optJSONObject(i) ?: continue
                val id = t.optString("id").takeIf { it.isNotBlank() } ?: continue
                val isStreamable = t.optBoolean("is_streamable", true)
                if (!isStreamable) continue

                val userObj = t.optJSONObject("user")
                val artistName = userObj?.optString("name").orEmpty().ifBlank { "Independent Artist" }
                val artistId = userObj?.optString("id").orEmpty().let { if (it.isNotBlank()) "audius_user_$it" else "" }
                val artObj = t.optJSONObject("artwork")
                val artUrl = artObj?.optString("1000x1000").orEmpty()
                    .ifBlank { artObj?.optString("480x480").orEmpty() }
                    .ifBlank { artObj?.optString("150x150").orEmpty() }
                val durationSec = t.optLong("duration", 0L)
                val streamUrl = "$host/v1/tracks/$id/stream?app_name=$appNameParam"
                val downloadable = t.optBoolean("is_downloadable", false) ||
                    t.optJSONObject("download")?.optBoolean("is_downloadable", false) == true
                val downloadUrl = if (downloadable) "$host/v1/tracks/$id/download?app_name=$appNameParam" else ""

                add(
                    Track(
                        id = "audius_$id",
                        title = t.optString("title", "Untitled"),
                        artist = artistName,
                        artistId = artistId,
                        album = t.optString("mood").takeIf { it.isNotBlank() } ?: "Single",
                        genre = t.optString("genre").ifBlank { "Electronic" },
                        durationMs = durationSec * 1000L,
                        artworkUrl = artUrl,
                        streamUrl = streamUrl,
                        downloadUrl = downloadUrl,
                        isDownloadable = downloadable,
                        sourceProvider = providerName,
                        supportedQualities = listOf(AudioQuality.DATA_SAVER, AudioQuality.STANDARD, AudioQuality.HIGH),
                    )
                )
            }
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
}

class InternetArchiveProvider(private val okHttpClient: OkHttpClient) : MusicCatalogProvider {
    override val providerName: String = "Internet Archive"

    private val fastArchiveClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(3000, TimeUnit.MILLISECONDS)
            .readTimeout(3000, TimeUnit.MILLISECONDS)
            .callTimeout(4500, TimeUnit.MILLISECONDS)
            .build()
    }

    override suspend fun getTrendingTracks(limit: Int): List<Track> =
        searchTracks("cc-music ambient electronic", limit)

    override suspend fun getUndergroundOrDiscoveryTracks(limit: Int): List<Track> =
        searchTracks("netlabel creative commons", limit)

    override suspend fun getTracksByMoodOrGenre(tag: String, limit: Int): List<Track> =
        searchTracks(tag, limit)

    override suspend fun searchTracks(query: String, limit: Int): List<Track> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val encoded = URLEncoder.encode("mediatype:audio AND ($query)", "UTF-8")
        val url = "https://archive.org/advancedsearch.php?q=$encoded&fl[]=identifier,title,creator,downloads&sort[]=downloads+desc&rows=${limit.coerceAtMost(8)}&output=json"
        val req = Request.Builder().url(url).build()
        val identifiers = runCatching {
            fastArchiveClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList<Triple<String, String, String>>()
                val json = JSONObject(resp.body?.string().orEmpty())
                val docs = json.optJSONObject("response")?.optJSONArray("docs") ?: return@use emptyList()
                buildList {
                    for (i in 0 until docs.length()) {
                        val doc = docs.optJSONObject(i) ?: continue
                        val id = doc.optString("identifier")
                        val title = doc.optString("title", id)
                        val creator = doc.optString("creator", "Archive Artist")
                        if (id.isNotBlank()) add(Triple(id, title, creator))
                    }
                }
            }
        }.getOrDefault(emptyList())

        coroutineScope {
            identifiers.take(4).map { (identifier, fallbackTitle, creator) ->
                async { resolveArchiveTrack(identifier, fallbackTitle, creator) }
            }.awaitAll().filterNotNull()
        }
    }

    private suspend fun resolveArchiveTrack(identifier: String, fallbackTitle: String, creator: String): Track? =
        withContext(Dispatchers.IO) {
            val metaReq = Request.Builder().url("https://archive.org/metadata/$identifier").build()
            runCatching {
                fastArchiveClient.newCall(metaReq).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val files = json.optJSONArray("files") ?: return@use null
                    var mp3Name: String? = null
                    var durationSec = 180L
                    var title = fallbackTitle
                    for (i in 0 until files.length()) {
                        val f = files.optJSONObject(i) ?: continue
                        val name = f.optString("name")
                        if (name.endsWith(".mp3", ignoreCase = true)) {
                            mp3Name = name
                            durationSec = f.optString("length").toDoubleOrNull()?.toLong() ?: 180L
                            val t = f.optString("title")
                            if (t.isNotBlank()) title = t
                            break
                        }
                    }
                    val chosen = mp3Name ?: return@use null
                    val encodedFile = URLEncoder.encode(chosen, "UTF-8").replace("+", "%20")
                    val streamUrl = "https://archive.org/download/$identifier/$encodedFile"
                    Track(
                        id = "ia_$identifier",
                        title = title,
                        artist = creator.ifBlank { "Internet Archive" },
                        album = fallbackTitle,
                        genre = "Creative Commons",
                        durationMs = durationSec * 1000L,
                        artworkUrl = "https://archive.org/services/img/$identifier",
                        streamUrl = streamUrl,
                        downloadUrl = streamUrl,
                        isDownloadable = true,
                        sourceProvider = providerName,
                        supportedQualities = listOf(AudioQuality.STANDARD, AudioQuality.HIGH),
                    )
                }
            }.getOrNull()
        }

    override suspend fun searchArtists(query: String, limit: Int): List<Artist> = emptyList()
    override suspend fun searchAlbums(query: String, limit: Int): List<Album> = emptyList()
    override suspend fun searchPlaylists(query: String, limit: Int): List<Playlist> = emptyList()
    override suspend fun getArtistTracks(artistId: String, limit: Int): List<Track> = emptyList()
    override suspend fun getPlaylistTracks(playlistId: String): List<Track> = emptyList()
}

class ItunesMetadataProvider(private val okHttpClient: OkHttpClient) {
    val providerName = "iTunes Preview"

    private val searchClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(3200, TimeUnit.MILLISECONDS)
            .readTimeout(3200, TimeUnit.MILLISECONDS)
            .callTimeout(5000, TimeUnit.MILLISECONDS)
            .build()
    }

    suspend fun searchTracks(query: String, limit: Int = 12): List<Track> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://itunes.apple.com/search?term=$encoded&media=music&entity=song&limit=$limit"
        val req = Request.Builder().url(url).build()
        runCatching {
            searchClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val json = JSONObject(resp.body?.string().orEmpty())
                val results = json.optJSONArray("results") ?: return@use emptyList()
                buildList {
                    for (i in 0 until results.length()) {
                        val r = results.optJSONObject(i) ?: continue
                        val previewUrl = r.optString("previewUrl")
                        if (previewUrl.isBlank()) continue
                        val trackId = r.optLong("trackId", 0L)
                        val art = r.optString("artworkUrl100").replace("100x100bb", "600x600bb")
                        add(
                            Track(
                                id = "itunes_$trackId",
                                title = r.optString("trackName", "Unknown"),
                                artist = r.optString("artistName", "Unknown Artist"),
                                artistId = "itunes_artist_${r.optLong("artistId")}",
                                album = r.optString("collectionName", "Single"),
                                albumId = "itunes_album_${r.optLong("collectionId")}",
                                genre = r.optString("primaryGenreName", "Pop"),
                                durationMs = 30_000L, // Official iTunes 30s lawful preview
                                artworkUrl = art,
                                streamUrl = previewUrl,
                                downloadUrl = "",
                                isDownloadable = false,
                                sourceProvider = providerName,
                                supportedQualities = listOf(AudioQuality.STANDARD),
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun searchAlbums(query: String, limit: Int = 10): List<Album> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://itunes.apple.com/search?term=$encoded&media=music&entity=album&limit=$limit"
        val req = Request.Builder().url(url).build()
        runCatching {
            searchClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val json = JSONObject(resp.body?.string().orEmpty())
                val results = json.optJSONArray("results") ?: return@use emptyList()
                buildList {
                    for (i in 0 until results.length()) {
                        val r = results.optJSONObject(i) ?: continue
                        val id = r.optLong("collectionId", 0L)
                        if (id == 0L) continue
                        val art = r.optString("artworkUrl100").replace("100x100bb", "600x600bb")
                        add(
                            Album(
                                id = "itunes_album_$id",
                                title = r.optString("collectionName", "Album"),
                                artist = r.optString("artistName", "Artist"),
                                artistId = "itunes_artist_${r.optLong("artistId")}",
                                artworkUrl = art,
                                genre = r.optString("primaryGenreName", ""),
                                year = r.optString("releaseDate").take(4),
                                trackCount = r.optInt("trackCount", 0),
                                sourceProvider = providerName,
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun getAlbumTracks(albumId: String): List<Track> = withContext(Dispatchers.IO) {
        val rawId = albumId.removePrefix("itunes_album_")
        val url = "https://itunes.apple.com/lookup?id=$rawId&entity=song"
        val req = Request.Builder().url(url).build()
        runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val json = JSONObject(resp.body?.string().orEmpty())
                val results = json.optJSONArray("results") ?: return@use emptyList()
                buildList {
                    for (i in 0 until results.length()) {
                        val r = results.optJSONObject(i) ?: continue
                        if (r.optString("wrapperType") != "track") continue
                        val previewUrl = r.optString("previewUrl")
                        if (previewUrl.isBlank()) continue
                        val art = r.optString("artworkUrl100").replace("100x100bb", "600x600bb")
                        add(
                            Track(
                                id = "itunes_${r.optLong("trackId")}",
                                title = r.optString("trackName", "Track"),
                                artist = r.optString("artistName", "Artist"),
                                artistId = "itunes_artist_${r.optLong("artistId")}",
                                album = r.optString("collectionName", "Album"),
                                albumId = albumId,
                                genre = r.optString("primaryGenreName", "Music"),
                                durationMs = 30_000L,
                                artworkUrl = art,
                                streamUrl = previewUrl,
                                isDownloadable = false,
                                sourceProvider = providerName,
                                supportedQualities = listOf(AudioQuality.STANDARD),
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun getSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        if (query.trim().length < 2) return@withContext emptyList()
        val tracks = searchTracks(query, 8)
        buildSet {
            tracks.forEach {
                add(it.title)
                add(it.artist)
                add("${it.title} - ${it.artist}")
            }
        }.take(7)
    }
}

data class HomeFeedData(
    val quickPicks: List<Track> = emptyList(),
    val trending: List<Track> = emptyList(),
    val discovery: List<Track> = emptyList(),
    val recommendedArtists: List<Artist> = emptyList(),
    val recommendedAlbums: List<Album> = emptyList(),
    val moodTracks: Map<String, List<Track>> = emptyMap(),
    val archiveGems: List<Track> = emptyList(),
    val becauseArtistName: String? = null,
    val becauseArtistTracks: List<Track> = emptyList(),
    val isOfflineOrEmpty: Boolean = false,
)

class CatalogEngine(
    private val jioSaavnProvider: JioSaavnProvider,
    private val audiusProvider: AudiusProvider,
    private val deezerProvider: DeezerProvider,
    private val pipedYouTubeProvider: PipedYouTubeProvider,
    private val archiveProvider: InternetArchiveProvider,
    private val itunesProvider: ItunesMetadataProvider,
    private val trackDao: TrackDao,
) {
    private data class CachedSearchEntry(
        val bundle: SearchBundle,
        val cachedAtMs: Long,
    )

    private val resolvedTrackCache = androidx.collection.LruCache<String, Track>(200)
    private val searchCache = androidx.collection.LruCache<String, CachedSearchEntry>(40)
    private val suggestionCache = androidx.collection.LruCache<String, List<String>>(80)

    private fun normalizeQueryKey(query: String): String =
        query.trim().lowercase().replace(Regex("\\s+"), " ")

    fun getCachedSearch(query: String): SearchBundle? {
        val key = normalizeQueryKey(query)
        if (key.isBlank()) return null
        val entry = searchCache.get(key) ?: return null
        return if (System.currentTimeMillis() - entry.cachedAtMs <= SEARCH_CACHE_TTL_MS) {
            entry.bundle
        } else {
            searchCache.remove(key)
            null
        }
    }

    fun clearSearchCache() {
        searchCache.evictAll()
        suggestionCache.evictAll()
    }

    private suspend inline fun <T> safeTimed(
        timeoutMs: Long,
        fallback: T,
        crossinline block: suspend () -> T,
    ): T = withTimeoutOrNull(timeoutMs) {
        try {
            block()
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Throwable) {
            fallback
        }
    } ?: fallback

    suspend fun loadHomeFeed(
        topGenres: List<String>,
        topArtists: List<String>,
        likedGenres: List<String> = emptyList(),
    ): HomeFeedData = coroutineScope {
        val trendingSaavnDef = async { safeTimed(4500L, emptyList()) { jioSaavnProvider.getTrendingTracks(18) } }
        val trendingYtDef = async { safeTimed(4500L, emptyList()) { pipedYouTubeProvider.getTrendingTracks(14) } }
        val trendingAudiusDef = async { safeTimed(4500L, emptyList()) { audiusProvider.getTrendingTracks(12) } }
        val trendingDeezerDef = async { safeTimed(4500L, emptyList()) { deezerProvider.getTrendingTracks(12) } }
        val discoveryDef = async { safeTimed(4500L, emptyList()) { audiusProvider.getUndergroundOrDiscoveryTracks(12) } }
        val archiveDef = async { safeTimed(4000L, emptyList()) { archiveProvider.getTrendingTracks(6) } }

        val effectiveGenres = (topGenres + likedGenres).distinct().take(3)
            .ifEmpty { listOf("Electronic", "Lo-Fi", "Ambient") }
        val moodDeferreds = effectiveGenres.associateWith { genre ->
            async {
                safeTimed(4500L, emptyList()) {
                    (jioSaavnProvider.getTracksByMoodOrGenre(genre, 8) +
                        audiusProvider.getTracksByMoodOrGenre(genre, 8)).distinctBy { it.id }
                }
            }
        }

        val primaryArtist = topArtists.firstOrNull()?.takeIf { it.isNotBlank() }
        val artistsDef = async {
            safeTimed(4500L, emptyList()) {
                if (primaryArtist != null) {
                    (jioSaavnProvider.searchArtists(primaryArtist, 6) +
                        deezerProvider.searchArtists(primaryArtist, 6) +
                        audiusProvider.searchArtists(primaryArtist, 4)).distinctBy { it.name.lowercase() }
                } else {
                    deezerProvider.getTrendingArtists(10)
                }
            }
        }
        val albumsDef = async {
            safeTimed(4500L, emptyList()) {
                if (primaryArtist != null) {
                    (jioSaavnProvider.searchAlbums(primaryArtist, 6) +
                        deezerProvider.searchAlbums(primaryArtist, 6))
                        .ifEmpty { itunesProvider.searchAlbums(primaryArtist, 6) }
                } else {
                    deezerProvider.getTrendingAlbums(10)
                }
            }
        }

        // Personalized "Because You Listen to X" strictly only when user has genuine listening history
        val becauseDef = async {
            if (primaryArtist == null) {
                emptyList()
            } else {
                safeTimed(4500L, emptyList()) {
                    val saavnArtist = jioSaavnProvider.searchTracks(primaryArtist, 8)
                    val ytArtist = pipedYouTubeProvider.searchTracks(primaryArtist, 8)
                    val matchedArtist = deezerProvider.searchArtists(primaryArtist, 1).firstOrNull()
                    val related = if (matchedArtist != null) {
                        val relArtists = deezerProvider.getRelatedArtists(matchedArtist.id, 4)
                        val relatedTracks = relArtists.take(3).flatMap { ra ->
                            deezerProvider.getArtistTracks(ra.id, 4)
                        }
                        val audiusSimilar = audiusProvider.searchTracks(primaryArtist, 6)
                        (saavnArtist + ytArtist + audiusSimilar + relatedTracks).distinctBy { it.id }
                    } else {
                        (saavnArtist + ytArtist + audiusProvider.searchTracks(primaryArtist, 8)).distinctBy { it.id }
                    }
                    related.filterNot { it.artist.equals(primaryArtist, ignoreCase = true) }.take(12)
                }
            }
        }

        val saavnTrending = trendingSaavnDef.await()
        val ytTrending = trendingYtDef.await()
        val audiusTrending = trendingAudiusDef.await()
        val deezerTrending = trendingDeezerDef.await()
        val discovery = discoveryDef.await()
        val archiveGems = archiveDef.await()
        val artists = artistsDef.await()
        val albums = albumsDef.await()
        val moodMap = moodDeferreds.mapValues { it.value.await() }.filterValues { it.isNotEmpty() }
        val becauseTracks = becauseDef.await()

        val combinedTrending = interleave(saavnTrending, interleave(ytTrending, interleave(audiusTrending, deezerTrending)))
        val quickPicks = (becauseTracks.take(4) + combinedTrending.take(12) + discovery.take(4))
            .distinctBy { it.id }
            .take(16)

        val allTracks = (quickPicks + combinedTrending + discovery + archiveGems + becauseTracks + moodMap.values.flatten())
            .distinctBy { it.id }
        if (allTracks.isNotEmpty()) {
            cacheTracks(allTracks)
        }

        HomeFeedData(
            quickPicks = quickPicks,
            trending = combinedTrending,
            discovery = discovery,
            recommendedArtists = artists,
            recommendedAlbums = albums,
            moodTracks = moodMap,
            archiveGems = archiveGems,
            becauseArtistName = primaryArtist,
            becauseArtistTracks = becauseTracks,
            isOfflineOrEmpty = allTracks.isEmpty(),
        )
    }

    suspend fun searchAll(query: String): SearchBundle =
        searchAllProgressive(query = query, forceRefresh = false) {}

    suspend fun searchAllProgressive(
        query: String,
        forceRefresh: Boolean = false,
        onPartial: suspend (SearchBundle) -> Unit,
    ): SearchBundle = coroutineScope {
        val cleanQuery = query.trim()
        val cacheKey = normalizeQueryKey(cleanQuery)
        if (cacheKey.isBlank()) {
            return@coroutineScope SearchBundle(emptyList(), emptyList(), emptyList(), emptyList())
        }
        if (!forceRefresh) {
            getCachedSearch(cacheKey)?.let { cached ->
                return@coroutineScope cached
            }
        }

        // Fast primary providers (returned via progressive callback without waiting on slower discovery nodes)
        val saavnTracksDef = async { safeTimed(FAST_SEARCH_TIMEOUT_MS, emptyList()) { jioSaavnProvider.searchTracks(cleanQuery, 18) } }
        val ytTracksDef = async { safeTimed(FAST_SEARCH_TIMEOUT_MS, emptyList()) { pipedYouTubeProvider.searchTracks(cleanQuery, 16) } }
        val deezerTracksDef = async { safeTimed(FAST_SEARCH_TIMEOUT_MS, emptyList()) { deezerProvider.searchTracks(cleanQuery, 10) } }
        val itunesTracksDef = async { safeTimed(FAST_SEARCH_TIMEOUT_MS, emptyList()) { itunesProvider.searchTracks(cleanQuery, 5) } }
        val saavnArtistsDef = async { safeTimed(FAST_SEARCH_TIMEOUT_MS, emptyList()) { jioSaavnProvider.searchArtists(cleanQuery, 6) } }
        val deezerArtistsDef = async { safeTimed(FAST_SEARCH_TIMEOUT_MS, emptyList()) { deezerProvider.searchArtists(cleanQuery, 6) } }
        val ytArtistsDef = async { safeTimed(FAST_SEARCH_TIMEOUT_MS, emptyList()) { pipedYouTubeProvider.searchArtists(cleanQuery, 6) } }
        val saavnAlbumsDef = async { safeTimed(FAST_SEARCH_TIMEOUT_MS, emptyList()) { jioSaavnProvider.searchAlbums(cleanQuery, 8) } }
        val deezerAlbumsDef = async { safeTimed(FAST_SEARCH_TIMEOUT_MS, emptyList()) { deezerProvider.searchAlbums(cleanQuery, 8) } }
        val ytAlbumsDef = async { safeTimed(FAST_SEARCH_TIMEOUT_MS, emptyList()) { pipedYouTubeProvider.searchAlbums(cleanQuery, 6) } }
        val itunesAlbumsDef = async { safeTimed(FAST_SEARCH_TIMEOUT_MS, emptyList()) { itunesProvider.searchAlbums(cleanQuery, 5) } }
        val saavnPlDef = async { safeTimed(FAST_SEARCH_TIMEOUT_MS, emptyList()) { jioSaavnProvider.searchPlaylists(cleanQuery, 6) } }
        val ytPlDef = async { safeTimed(FAST_SEARCH_TIMEOUT_MS, emptyList()) { pipedYouTubeProvider.searchPlaylists(cleanQuery, 6) } }
        val deezerPlDef = async { safeTimed(FAST_SEARCH_TIMEOUT_MS, emptyList()) { deezerProvider.searchPlaylists(cleanQuery, 6) } }

        // Secondary discovery & archive wave (strictly capped so slow mirrors never block primary results)
        val audiusTracksDef = async { safeTimed(SLOW_SEARCH_TIMEOUT_MS, emptyList()) { audiusProvider.searchTracks(cleanQuery, 12) } }
        val archiveTracksDef = async { safeTimed(SLOW_SEARCH_TIMEOUT_MS, emptyList()) { archiveProvider.searchTracks(cleanQuery, 4) } }
        val audiusArtistsDef = async { safeTimed(SLOW_SEARCH_TIMEOUT_MS, emptyList()) { audiusProvider.searchArtists(cleanQuery, 6) } }
        val audiusPlDef = async { safeTimed(SLOW_SEARCH_TIMEOUT_MS, emptyList()) { audiusProvider.searchPlaylists(cleanQuery, 6) } }

        val saavnTracks = saavnTracksDef.await()
        val ytTracks = ytTracksDef.await()
        val deezerTracks = deezerTracksDef.await()
        val itunesTracks = itunesTracksDef.await()
        val saavnArtists = saavnArtistsDef.await()
        val deezerArtists = deezerArtistsDef.await()
        val ytArtists = ytArtistsDef.await()
        val saavnAlbums = saavnAlbumsDef.await()
        val deezerAlbums = deezerAlbumsDef.await()
        val ytAlbums = ytAlbumsDef.await()
        val itunesAlbums = itunesAlbumsDef.await()
        val saavnPls = saavnPlDef.await()
        val ytPls = ytPlDef.await()
        val deezerPls = deezerPlDef.await()

        val fastBundle = SearchBundle(
            tracks = (interleave(saavnTracks, interleave(ytTracks, deezerTracks)) + itunesTracks).distinctBy { it.id },
            artists = (saavnArtists + deezerArtists + ytArtists).distinctBy { it.name.lowercase() },
            albums = (saavnAlbums + deezerAlbums + ytAlbums + itunesAlbums).distinctBy { "${it.title.lowercase()}_${it.artist.lowercase()}" },
            playlists = (saavnPls + ytPls + deezerPls).distinctBy { it.id },
        )
        if (!fastBundle.isEmpty()) {
            onPartial(fastBundle)
        }

        val audiusTracks = audiusTracksDef.await()
        val archiveTracks = archiveTracksDef.await()
        val audiusArtists = audiusArtistsDef.await()
        val audiusPls = audiusPlDef.await()

        val primaryBlend = interleave(saavnTracks, interleave(ytTracks, interleave(audiusTracks, deezerTracks)))
        val combinedTracks = (primaryBlend + archiveTracks + itunesTracks).distinctBy { it.id }
        if (combinedTracks.isNotEmpty()) {
            cacheTracks(combinedTracks)
        }
        val finalBundle = SearchBundle(
            tracks = combinedTracks,
            artists = (saavnArtists + deezerArtists + ytArtists + audiusArtists)
                .distinctBy { it.name.lowercase() },
            albums = (saavnAlbums + deezerAlbums + ytAlbums + itunesAlbums)
                .distinctBy { "${it.title.lowercase()}_${it.artist.lowercase()}" },
            playlists = (saavnPls + ytPls + deezerPls + audiusPls)
                .distinctBy { it.id },
        )
        if (!finalBundle.isEmpty()) {
            searchCache.put(cacheKey, CachedSearchEntry(finalBundle, System.currentTimeMillis()))
        }
        finalBundle
    }

    suspend fun findAlternativeSources(track: Track): List<Track> = coroutineScope {
        val q = "${track.title} ${track.artist}"
        val saavnDef = async { jioSaavnProvider.searchTracks(q, 5) }
        val ytDef = async { pipedYouTubeProvider.searchTracks(q, 5) }
        val audiusDef = async { audiusProvider.searchTracks(q, 5) }
        val deezerDef = async { deezerProvider.searchTracks(q, 4) }
        val archiveDef = async { archiveProvider.searchTracks(q, 3) }
        val list = (saavnDef.await() + ytDef.await() + audiusDef.await() + deezerDef.await() + archiveDef.await())
            .filter { it.id != track.id }
            .distinctBy { it.id }
        if (list.isNotEmpty()) cacheTracks(list)
        list
    }

    internal fun isShortPreviewOrPlaceholder(track: Track): Boolean {
        if (!track.localFilePath.isNullOrBlank()) return false
        val u = track.streamUrl.lowercase()
        return u.isBlank() ||
            u.startsWith("piped://") ||
            u.startsWith("jiosaavn://") ||
            u.contains("dzcdn.net") ||
            u.contains("cdns-preview") ||
            u.contains("itunes.apple.com") ||
            track.sourceProvider.contains("Preview", ignoreCase = true) ||
            (track.durationMs in 1L..45_000L)
    }

    suspend fun resolvePlayableTrack(
        track: Track,
        quality: AudioQuality,
        forceReSearch: Boolean = false,
    ): Track {
        if (!track.localFilePath.isNullOrBlank()) return track
        val cacheKey = "${track.id}_${quality.name}"
        if (!forceReSearch) {
            resolvedTrackCache.get(cacheKey)?.let { return it }
        }
        if (!forceReSearch && !isShortPreviewOrPlaceholder(track)) {
            if (track.sourceProvider == jioSaavnProvider.providerName && track.streamUrl.startsWith("http")) {
                val adjusted = JioSaavnProvider.adjustSaavnBitrateSuffix(track.streamUrl, quality)
                if (adjusted != track.streamUrl) {
                    val out = track.copy(streamUrl = adjusted, downloadUrl = adjusted)
                    resolvedTrackCache.put(cacheKey, out)
                    return out
                }
            }
            resolvedTrackCache.put(cacheKey, track)
            return track
        }

        // 1. Direct jiosaavn:// track resolution
        if (track.streamUrl.startsWith("jiosaavn://") && !forceReSearch) {
            val resolvedSaavn = jioSaavnProvider.resolveAudioStream(track.id, quality)
            if (resolvedSaavn != null && resolvedSaavn.url.startsWith("http")) {
                val resolved = track.copy(
                    streamUrl = resolvedSaavn.url,
                    downloadUrl = resolvedSaavn.url,
                    durationMs = resolvedSaavn.durationMs.takeIf { it > 45_000L } ?: track.durationMs,
                    isDownloadable = true,
                )
                resolvedTrackCache.put(cacheKey, resolved)
                return resolved
            }
        }

        // 2. Direct piped:// YouTube video ID resolution
        if (track.streamUrl.startsWith("piped://") && !forceReSearch) {
            val videoId = track.streamUrl.removePrefix("piped://")
            val resolvedStream = pipedYouTubeProvider.resolveAudioStream(videoId, quality)
            if (resolvedStream != null && resolvedStream.url.startsWith("http")) {
                val resolved = track.copy(
                    streamUrl = resolvedStream.url,
                    downloadUrl = resolvedStream.url,
                    durationMs = resolvedStream.durationMs.takeIf { it > 45_000L } ?: track.durationMs,
                    isDownloadable = true,
                )
                resolvedTrackCache.put(cacheKey, resolved)
                return resolved
            }
        }

        // 3. Cross-provider auto-upgrade / search: JioSaavn 320kbps M4A -> YouTube Music -> Audius -> Archive
        val query = "${track.title} ${track.artist}".trim()
        val saavnMatch = jioSaavnProvider.searchAndResolveBest(query, quality)
        if (saavnMatch != null && saavnMatch.streamUrl.startsWith("http")) {
            val upgraded = track.copy(
                streamUrl = saavnMatch.streamUrl,
                downloadUrl = saavnMatch.streamUrl,
                durationMs = saavnMatch.durationMs.takeIf { it > 45_000L } ?: track.durationMs,
                artworkUrl = track.artworkUrl.ifBlank { saavnMatch.artworkUrl },
                isDownloadable = true,
                sourceProvider = if (track.sourceProvider.contains("Preview", true)) "JioSaavn" else track.sourceProvider,
            )
            resolvedTrackCache.put(cacheKey, upgraded)
            return upgraded
        }

        val ytCandidates = pipedYouTubeProvider.searchTracks(query, 3)
            .filter { it.durationMs > 45_000L || it.durationMs == 0L }
            .take(3)
        for (candidate in ytCandidates) {
            val vid = candidate.streamUrl.removePrefix("piped://")
            val resolvedStream = pipedYouTubeProvider.resolveAudioStream(vid, quality)
            if (resolvedStream != null && resolvedStream.url.startsWith("http") && resolvedStream.durationMs > 45_000L) {
                val upgraded = track.copy(
                    streamUrl = resolvedStream.url,
                    downloadUrl = resolvedStream.url,
                    durationMs = resolvedStream.durationMs,
                    artworkUrl = track.artworkUrl.ifBlank { candidate.artworkUrl },
                    isDownloadable = true,
                    isVideoAvailable = true,
                    videoUrl = candidate.videoUrl,
                    sourceProvider = "YouTube Music",
                )
                resolvedTrackCache.put(cacheKey, upgraded)
                return upgraded
            }
        }

        val audiusFull = audiusProvider.searchTracks(query, 3)
            .firstOrNull { it.durationMs > 45_000L && it.streamUrl.startsWith("http") }
        if (audiusFull != null) {
            val upgraded = track.copy(
                streamUrl = audiusFull.streamUrl,
                downloadUrl = audiusFull.downloadUrl,
                durationMs = audiusFull.durationMs,
                artworkUrl = track.artworkUrl.ifBlank { audiusFull.artworkUrl },
                sourceProvider = audiusFull.sourceProvider,
            )
            resolvedTrackCache.put(cacheKey, upgraded)
            return upgraded
        }

        val archiveFull = archiveProvider.searchTracks(query, 2)
            .firstOrNull { it.durationMs > 45_000L && it.streamUrl.startsWith("http") }
        if (archiveFull != null) {
            val upgraded = track.copy(
                streamUrl = archiveFull.streamUrl,
                downloadUrl = archiveFull.downloadUrl,
                durationMs = archiveFull.durationMs,
                artworkUrl = track.artworkUrl.ifBlank { archiveFull.artworkUrl },
                sourceProvider = archiveFull.sourceProvider,
            )
            resolvedTrackCache.put(cacheKey, upgraded)
            return upgraded
        }

        // Last-resort playable fallback so playback never stalls on unplayable custom URIs when online
        if (!track.streamUrl.startsWith("http")) {
            val deezerFallback = deezerProvider.searchTracks(query, 2)
                .firstOrNull { it.streamUrl.startsWith("http") }
                ?: itunesProvider.searchTracks(query, 2).firstOrNull { it.streamUrl.startsWith("http") }
            if (deezerFallback != null) {
                return track.copy(
                    streamUrl = deezerFallback.streamUrl,
                    durationMs = deezerFallback.durationMs.takeIf { it > 0L } ?: track.durationMs,
                    artworkUrl = track.artworkUrl.ifBlank { deezerFallback.artworkUrl },
                )
            }
        }
        return track
    }

    suspend fun getSuggestions(query: String, localHints: List<String> = emptyList()): List<String> = coroutineScope {
        val key = normalizeQueryKey(query)
        if (key.length < 2) return@coroutineScope emptyList()
        val remoteCached = suggestionCache.get(key)
        val remoteCandidates = if (remoteCached != null) {
            remoteCached
        } else {
            val ytSug = async { safeTimed(SUGGESTION_TIMEOUT_MS, emptyList()) { pipedYouTubeProvider.getYouTubeSuggestions(query) } }
            val deezerSug = async { safeTimed(SUGGESTION_TIMEOUT_MS, emptyList()) { deezerProvider.getSuggestions(query) } }
            val saavnSug = async {
                safeTimed(SUGGESTION_TIMEOUT_MS, emptyList()) {
                    jioSaavnProvider.searchTracks(query, 4).flatMap { listOf(it.title, it.artist) }
                }
            }
            val fetched = (ytSug.await() + saavnSug.await() + deezerSug.await()).distinct()
            if (fetched.isNotEmpty()) {
                suggestionCache.put(key, fetched)
            }
            fetched
        }
        rankAndFilterSuggestions(query = query, candidates = localHints + remoteCandidates, limit = 8)
    }

    suspend fun getRecommendationsForTrack(track: Track, limit: Int = 10): List<Track> = coroutineScope {
        val byGenre = async {
            (jioSaavnProvider.getTracksByMoodOrGenre(track.genre, limit) +
                audiusProvider.getTracksByMoodOrGenre(track.genre, limit)).distinctBy { it.id }
        }
        val byArtist = async {
            when {
                track.artistId.startsWith("saavn_artist_") -> jioSaavnProvider.getArtistTracks(track.artistId, 8)
                track.artistId.startsWith("audius_user_") -> audiusProvider.getArtistTracks(track.artistId, 8)
                track.artistId.startsWith("deezer_artist_") -> {
                    val related = deezerProvider.getRelatedArtists(track.artistId, 3)
                    related.flatMap { deezerProvider.getArtistTracks(it.id, 3) }
                }
                else -> jioSaavnProvider.searchTracks(track.artist, 6) +
                    deezerProvider.searchTracks(track.artist, 6) +
                    audiusProvider.searchTracks(track.artist, 4)
            }
        }
        val combined = (byArtist.await() + byGenre.await())
            .filter { it.id != track.id }
            .distinctBy { it.id }
            .take(limit)
        if (combined.isNotEmpty()) cacheTracks(combined)
        combined
    }

    suspend fun getArtistTracks(artistId: String, artistName: String): List<Track> {
        val tracks = when {
            artistId.startsWith("saavn_artist_") -> jioSaavnProvider.getArtistTracks(artistId, 25)
            artistId.startsWith("audius_user_") -> audiusProvider.getArtistTracks(artistId, 25)
            artistId.startsWith("deezer_artist_") -> deezerProvider.getArtistTracks(artistId, 25)
            artistId.startsWith("yt_artist_") -> pipedYouTubeProvider.getArtistTracks(artistId, 25)
            else -> (jioSaavnProvider.searchTracks(artistName, 12) +
                pipedYouTubeProvider.searchTracks(artistName, 12) +
                audiusProvider.searchTracks(artistName, 10) +
                deezerProvider.searchTracks(artistName, 10)).distinctBy { it.id }
        }
        if (tracks.isNotEmpty()) cacheTracks(tracks)
        return tracks
    }

    suspend fun getAlbumTracks(album: Album): List<Track> {
        val tracks = when {
            album.id.startsWith("saavn_album_") -> jioSaavnProvider.getAlbumTracks(album.id)
            album.id.startsWith("saavn_pl_") -> jioSaavnProvider.getPlaylistTracks(album.id)
            album.id.startsWith("deezer_album_") -> deezerProvider.getAlbumTracks(album.id)
            album.id.startsWith("deezer_pl_") -> deezerProvider.getPlaylistTracks(album.id)
            album.id.startsWith("yt_pl_") -> pipedYouTubeProvider.getPlaylistTracks(album.id)
            album.id.startsWith("itunes_album_") -> itunesProvider.getAlbumTracks(album.id)
            album.id.startsWith("audius_pl_") -> audiusProvider.getPlaylistTracks(album.id)
            else -> (jioSaavnProvider.searchTracks("${album.title} ${album.artist}", 10) +
                pipedYouTubeProvider.searchTracks("${album.title} ${album.artist}", 10) +
                deezerProvider.searchTracks("${album.title} ${album.artist}", 8) +
                audiusProvider.searchTracks("${album.title} ${album.artist}", 6)).distinctBy { it.id }
        }
        if (tracks.isNotEmpty()) cacheTracks(tracks)
        return tracks
    }

    suspend fun getMoodTracks(tag: String): List<Track> {
        val tracks = (jioSaavnProvider.getTracksByMoodOrGenre(tag, 12) +
            pipedYouTubeProvider.getTracksByMoodOrGenre(tag, 10) +
            audiusProvider.getTracksByMoodOrGenre(tag, 12) +
            deezerProvider.searchTracks(tag, 8)).distinctBy { it.id }
        if (tracks.isNotEmpty()) cacheTracks(tracks)
        return tracks
    }

    private fun interleave(a: List<Track>, b: List<Track>): List<Track> {
        val out = mutableListOf<Track>()
        val max = maxOf(a.size, b.size)
        for (i in 0 until max) {
            if (i < a.size) out.add(a[i])
            if (i < b.size) out.add(b[i])
        }
        return out
    }

    private suspend fun cacheTracks(tracks: List<Track>) {
        val existing = trackDao.getTracksByIds(tracks.map { it.id }).associateBy { it.id }
        val entities = tracks.map { track ->
            val old = existing[track.id]
            track.toEntity(
                existingLiked = old?.isLiked ?: false,
                existingLikedAt = old?.likedAtMs ?: 0L,
                existingLocalPath = old?.localFilePath,
            )
        }
        trackDao.upsertTracks(entities)
    }

    data class SearchBundle(
        val tracks: List<Track>,
        val artists: List<Artist>,
        val albums: List<Album>,
        val playlists: List<Playlist>,
    ) {
        fun isEmpty(): Boolean =
            tracks.isEmpty() && artists.isEmpty() && albums.isEmpty() && playlists.isEmpty()
    }

    companion object {
        private const val FAST_SEARCH_TIMEOUT_MS = 3500L
        private const val SLOW_SEARCH_TIMEOUT_MS = 2600L
        private const val SUGGESTION_TIMEOUT_MS = 1800L
        private const val SEARCH_CACHE_TTL_MS = 300_000L
        /**
         * Strictly filters out unrelated/garbage suggestions and ranks matches by query relevance:
         * 1. Exact match
         * 2. Prefix match
         * 3. Full-query substring match
         * 4. Multi-token match where all meaningful query tokens appear
         */
        fun rankAndFilterSuggestions(
            query: String,
            candidates: List<String>,
            limit: Int = 8,
        ): List<String> {
            val normQ = query.trim().lowercase().replace(Regex("\\s+"), " ")
            if (normQ.length < 2) return emptyList()
            val tokens = normQ.split(" ").filter { it.isNotBlank() }
            if (tokens.isEmpty()) return emptyList()

            return candidates
                .asSequence()
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase() }
                .mapNotNull { candidate ->
                    val lc = candidate.lowercase()
                    val score = when {
                        lc == normQ -> 1000
                        lc.startsWith(normQ) -> 700
                        lc.contains(normQ) -> 500
                        tokens.all { tok -> lc.contains(tok) } -> 350
                        tokens.size == 1 && tokens[0].length >= 3 && lc.split(Regex("[^a-z0-9]+")).any { it.startsWith(tokens[0]) } -> 300
                        else -> return@mapNotNull null
                    }
                    candidate to (score - candidate.length.coerceAtMost(80))
                }
                .sortedByDescending { it.second }
                .map { it.first }
                .take(limit)
                .toList()
        }
    }
}
