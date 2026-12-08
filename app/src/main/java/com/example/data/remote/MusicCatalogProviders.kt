package com.example.data.remote

import com.example.data.local.TrackDao
import com.example.data.local.toEntity
import com.example.domain.model.Album
import com.example.domain.model.Artist
import com.example.domain.model.AudioQuality
import com.example.domain.model.Playlist
import com.example.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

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

    private suspend fun resolveHost(): String = withContext(Dispatchers.IO) {
        cachedHost?.let { return@withContext it }
        val request = Request.Builder()
            .url("https://api.audius.co")
            .header("Accept", "application/json")
            .build()
        runCatching {
            okHttpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body?.string().orEmpty()
                val json = JSONObject(body)
                val data = json.optJSONArray("data") ?: return@runCatching null
                if (data.length() > 0) data.optString(0).trimEnd('/') else null
            }
        }.getOrNull()?.also { cachedHost = it } ?: "https://discoveryprovider.audius.co"
    }

    private suspend fun getJson(path: String): JSONObject? = withContext(Dispatchers.IO) {
        val host = resolveHost()
        val sep = if (path.contains("?")) "&" else "?"
        val url = "$host$path${sep}app_name=$appNameParam"
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .build()
        val firstAttempt = runCatching {
            okHttpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) null else JSONObject(resp.body?.string().orEmpty())
            }
        }.getOrNull()
        if (firstAttempt != null) return@withContext firstAttempt

        // Refresh host once if node was unreachable
        cachedHost = null
        val fallbackHost = resolveHost()
        if (fallbackHost == host) return@withContext null
        val retryReq = Request.Builder()
            .url("$fallbackHost$path${sep}app_name=$appNameParam")
            .header("Accept", "application/json")
            .build()
        runCatching {
            okHttpClient.newCall(retryReq).execute().use { resp ->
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
        val host = resolveHost()
        val json = getJson("/v1/tracks/search?query=${encode(query)}&limit=$limit") ?: return emptyList()
        return parseTrackArray(json.optJSONArray("data"), host)
    }

    override suspend fun searchArtists(query: String, limit: Int): List<Artist> {
        if (query.isBlank()) return emptyList()
        val json = getJson("/v1/users/search?query=${encode(query)}&limit=$limit") ?: return emptyList()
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
        val json = getJson("/v1/playlists/search?query=${encode(query)}&limit=$limit") ?: return emptyList()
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

    override suspend fun getTrendingTracks(limit: Int): List<Track> =
        searchTracks("cc-music ambient electronic", limit)

    override suspend fun getUndergroundOrDiscoveryTracks(limit: Int): List<Track> =
        searchTracks("netlabel creative commons", limit)

    override suspend fun getTracksByMoodOrGenre(tag: String, limit: Int): List<Track> =
        searchTracks(tag, limit)

    override suspend fun searchTracks(query: String, limit: Int): List<Track> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val encoded = URLEncoder.encode("mediatype:audio AND ($query)", "UTF-8")
        val url = "https://archive.org/advancedsearch.php?q=$encoded&fl[]=identifier,title,creator,downloads&sort[]=downloads+desc&rows=${limit.coerceAtMost(12)}&output=json"
        val req = Request.Builder().url(url).build()
        val identifiers = runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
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

        identifiers.take(6).mapNotNull { (identifier, fallbackTitle, creator) ->
            resolveArchiveTrack(identifier, fallbackTitle, creator)
        }
    }

    private suspend fun resolveArchiveTrack(identifier: String, fallbackTitle: String, creator: String): Track? =
        withContext(Dispatchers.IO) {
            val metaReq = Request.Builder().url("https://archive.org/metadata/$identifier").build()
            runCatching {
                okHttpClient.newCall(metaReq).execute().use { resp ->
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

    suspend fun searchTracks(query: String, limit: Int = 12): List<Track> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://itunes.apple.com/search?term=$encoded&media=music&entity=song&limit=$limit"
        val req = Request.Builder().url(url).build()
        runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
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
            okHttpClient.newCall(req).execute().use { resp ->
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
    val trending: List<Track> = emptyList(),
    val discovery: List<Track> = emptyList(),
    val recommendedArtists: List<Artist> = emptyList(),
    val recommendedAlbums: List<Album> = emptyList(),
    val moodTracks: Map<String, List<Track>> = emptyMap(),
    val archiveGems: List<Track> = emptyList(),
    val isOfflineOrEmpty: Boolean = false,
)

class CatalogEngine(
    private val audiusProvider: AudiusProvider,
    private val archiveProvider: InternetArchiveProvider,
    private val itunesProvider: ItunesMetadataProvider,
    private val trackDao: TrackDao,
) {
    suspend fun loadHomeFeed(topGenres: List<String>, topArtists: List<String>): HomeFeedData = coroutineScope {
        val trendingDeferred = async { audiusProvider.getTrendingTracks(20) }
        val discoveryDeferred = async { audiusProvider.getUndergroundOrDiscoveryTracks(16) }
        val archiveDeferred = async { archiveProvider.getTrendingTracks(8) }
        val moodGenres = if (topGenres.isNotEmpty()) topGenres.take(3) else listOf("Electronic", "Lo-Fi", "Ambient")
        val moodDeferreds = moodGenres.associateWith { genre ->
            async { audiusProvider.getTracksByMoodOrGenre(genre, 12) }
        }
        val artistQuery = topArtists.firstOrNull() ?: "Electronic"
        val artistsDeferred = async { audiusProvider.searchArtists(artistQuery, 10) }
        val albumsDeferred = async { itunesProvider.searchAlbums(artistQuery, 10) }

        val trending = trendingDeferred.await()
        val discovery = discoveryDeferred.await()
        val archiveGems = archiveDeferred.await()
        val artists = artistsDeferred.await()
        val albums = albumsDeferred.await()
        val moodMap = moodDeferreds.mapValues { it.value.await() }.filterValues { it.isNotEmpty() }

        val allTracks = (trending + discovery + archiveGems + moodMap.values.flatten()).distinctBy { it.id }
        if (allTracks.isNotEmpty()) {
            cacheTracks(allTracks)
        }

        HomeFeedData(
            trending = trending,
            discovery = discovery,
            recommendedArtists = artists,
            recommendedAlbums = albums,
            moodTracks = moodMap,
            archiveGems = archiveGems,
            isOfflineOrEmpty = allTracks.isEmpty(),
        )
    }

    suspend fun searchAll(query: String): SearchBundle = coroutineScope {
        val audiusTracksDef = async { audiusProvider.searchTracks(query, 20) }
        val itunesTracksDef = async { itunesProvider.searchTracks(query, 10) }
        val archiveTracksDef = async { archiveProvider.searchTracks(query, 6) }
        val artistsDef = async { audiusProvider.searchArtists(query, 12) }
        val albumsDef = async { itunesProvider.searchAlbums(query, 10) }
        val playlistsDef = async { audiusProvider.searchPlaylists(query, 10) }

        val audiusTracks = audiusTracksDef.await()
        val archiveTracks = archiveTracksDef.await()
        val itunesTracks = itunesTracksDef.await()
        val combinedTracks = (audiusTracks + archiveTracks + itunesTracks).distinctBy { it.id }
        if (combinedTracks.isNotEmpty()) {
            cacheTracks(combinedTracks)
        }
        SearchBundle(
            tracks = combinedTracks,
            artists = artistsDef.await(),
            albums = albumsDef.await(),
            playlists = playlistsDef.await(),
        )
    }

    suspend fun getSuggestions(query: String): List<String> = coroutineScope {
        val audiusSug = async {
            audiusProvider.searchTracks(query, 5).flatMap { listOf(it.title, it.artist) }
        }
        val itunesSug = async { itunesProvider.getSuggestions(query) }
        (audiusSug.await() + itunesSug.await()).distinct().take(8)
    }

    suspend fun getRecommendationsForTrack(track: Track, limit: Int = 10): List<Track> = coroutineScope {
        val byGenre = async { audiusProvider.getTracksByMoodOrGenre(track.genre, limit) }
        val byArtist = async {
            if (track.artistId.startsWith("audius_user_")) {
                audiusProvider.getArtistTracks(track.artistId, 8)
            } else {
                audiusProvider.searchTracks(track.artist, 8)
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
        val tracks = if (artistId.startsWith("audius_user_")) {
            audiusProvider.getArtistTracks(artistId, 25)
        } else {
            audiusProvider.searchTracks(artistName, 20)
        }
        if (tracks.isNotEmpty()) cacheTracks(tracks)
        return tracks
    }

    suspend fun getAlbumTracks(album: Album): List<Track> {
        val tracks = when {
            album.id.startsWith("itunes_album_") -> itunesProvider.getAlbumTracks(album.id)
            album.id.startsWith("audius_pl_") -> audiusProvider.getPlaylistTracks(album.id)
            else -> audiusProvider.searchTracks("${album.title} ${album.artist}", 12)
        }
        if (tracks.isNotEmpty()) cacheTracks(tracks)
        return tracks
    }

    suspend fun getMoodTracks(tag: String): List<Track> {
        val tracks = audiusProvider.getTracksByMoodOrGenre(tag, 20)
        if (tracks.isNotEmpty()) cacheTracks(tracks)
        return tracks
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
    )
}
