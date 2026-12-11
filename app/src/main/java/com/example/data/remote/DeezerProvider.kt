package com.example.data.remote

import com.example.domain.model.Album
import com.example.domain.model.Artist
import com.example.domain.model.AudioQuality
import com.example.domain.model.Playlist
import com.example.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Public unauthenticated Deezer catalog provider for rich mainstream metadata,
 * charts, related artists, album tracklists, and official 30s preview streams.
 */
class DeezerProvider(private val okHttpClient: OkHttpClient) : MusicCatalogProvider {
    override val providerName: String = "Deezer Catalog"

    private val searchClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(3200, TimeUnit.MILLISECONDS)
            .readTimeout(3200, TimeUnit.MILLISECONDS)
            .callTimeout(5000, TimeUnit.MILLISECONDS)
            .build()
    }

    private suspend fun getJson(url: String, client: OkHttpClient = okHttpClient): JSONObject? = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .build()
        runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null else JSONObject(resp.body?.string().orEmpty())
            }
        }.getOrNull()
    }

    override suspend fun getTrendingTracks(limit: Int): List<Track> {
        val json = getJson("https://api.deezer.com/chart/0/tracks?limit=$limit") ?: return emptyList()
        return parseTracks(json.optJSONArray("data"))
    }

    override suspend fun getUndergroundOrDiscoveryTracks(limit: Int): List<Track> {
        val json = getJson("https://api.deezer.com/chart/0/tracks?index=15&limit=$limit") ?: return emptyList()
        return parseTracks(json.optJSONArray("data"))
    }

    suspend fun getTrendingArtists(limit: Int = 10): List<Artist> {
        val json = getJson("https://api.deezer.com/chart/0/artists?limit=$limit") ?: return emptyList()
        val arr = json.optJSONArray("data") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val a = arr.optJSONObject(i) ?: continue
                val id = a.optLong("id", 0L)
                if (id == 0L) continue
                add(
                    Artist(
                        id = "deezer_artist_$id",
                        name = a.optString("name", "Artist"),
                        imageUrl = a.optString("picture_big").ifBlank { a.optString("picture_medium") },
                        followersCount = a.optInt("nb_fan", 0),
                        sourceProvider = providerName,
                    )
                )
            }
        }
    }

    suspend fun getTrendingAlbums(limit: Int = 10): List<Album> {
        val json = getJson("https://api.deezer.com/chart/0/albums?limit=$limit") ?: return emptyList()
        val arr = json.optJSONArray("data") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val al = arr.optJSONObject(i) ?: continue
                val id = al.optLong("id", 0L)
                if (id == 0L) continue
                val artistObj = al.optJSONObject("artist")
                add(
                    Album(
                        id = "deezer_album_$id",
                        title = al.optString("title", "Album"),
                        artist = artistObj?.optString("name", "Artist") ?: "Artist",
                        artistId = artistObj?.optLong("id", 0L)?.let { "deezer_artist_$it" }.orEmpty(),
                        artworkUrl = al.optString("cover_big").ifBlank { al.optString("cover_medium") },
                        trackCount = al.optInt("nb_tracks", 0),
                        sourceProvider = providerName,
                    )
                )
            }
        }
    }

    override suspend fun getTracksByMoodOrGenre(tag: String, limit: Int): List<Track> {
        return searchTracks(tag, limit)
    }

    override suspend fun searchTracks(query: String, limit: Int): List<Track> {
        if (query.isBlank()) return emptyList()
        val enc = URLEncoder.encode(query, "UTF-8")
        val json = getJson("https://api.deezer.com/search/track?q=$enc&limit=$limit", client = searchClient) ?: return emptyList()
        return parseTracks(json.optJSONArray("data"))
    }

    override suspend fun searchArtists(query: String, limit: Int): List<Artist> {
        if (query.isBlank()) return emptyList()
        val enc = URLEncoder.encode(query, "UTF-8")
        val json = getJson("https://api.deezer.com/search/artist?q=$enc&limit=$limit", client = searchClient) ?: return emptyList()
        val arr = json.optJSONArray("data") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val a = arr.optJSONObject(i) ?: continue
                val id = a.optLong("id", 0L)
                if (id == 0L) continue
                add(
                    Artist(
                        id = "deezer_artist_$id",
                        name = a.optString("name", "Artist"),
                        imageUrl = a.optString("picture_big").ifBlank { a.optString("picture_medium") },
                        followersCount = a.optInt("nb_fan", 0),
                        sourceProvider = providerName,
                    )
                )
            }
        }
    }

    override suspend fun searchAlbums(query: String, limit: Int): List<Album> {
        if (query.isBlank()) return emptyList()
        val enc = URLEncoder.encode(query, "UTF-8")
        val json = getJson("https://api.deezer.com/search/album?q=$enc&limit=$limit", client = searchClient) ?: return emptyList()
        val arr = json.optJSONArray("data") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val al = arr.optJSONObject(i) ?: continue
                val id = al.optLong("id", 0L)
                if (id == 0L) continue
                val artistObj = al.optJSONObject("artist")
                add(
                    Album(
                        id = "deezer_album_$id",
                        title = al.optString("title", "Album"),
                        artist = artistObj?.optString("name", "Artist") ?: "Artist",
                        artistId = artistObj?.optLong("id", 0L)?.let { "deezer_artist_$it" }.orEmpty(),
                        artworkUrl = al.optString("cover_big").ifBlank { al.optString("cover_medium") },
                        trackCount = al.optInt("nb_tracks", 0),
                        sourceProvider = providerName,
                    )
                )
            }
        }
    }

    override suspend fun searchPlaylists(query: String, limit: Int): List<Playlist> {
        if (query.isBlank()) return emptyList()
        val enc = URLEncoder.encode(query, "UTF-8")
        val json = getJson("https://api.deezer.com/search/playlist?q=$enc&limit=$limit", client = searchClient) ?: return emptyList()
        val arr = json.optJSONArray("data") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val p = arr.optJSONObject(i) ?: continue
                val id = p.optLong("id", 0L)
                if (id == 0L) continue
                val creator = p.optJSONObject("user")?.optString("name").orEmpty()
                add(
                    Playlist(
                        id = "deezer_pl_$id",
                        name = p.optString("title", "Playlist"),
                        description = creator.ifBlank { "${p.optInt("nb_tracks", 0)} tracks" },
                        artworkUrl = p.optString("picture_big").ifBlank { p.optString("picture_medium") },
                    )
                )
            }
        }
    }

    override suspend fun getArtistTracks(artistId: String, limit: Int): List<Track> {
        val rawId = artistId.removePrefix("deezer_artist_")
        val json = getJson("https://api.deezer.com/artist/$rawId/top?limit=$limit") ?: return emptyList()
        return parseTracks(json.optJSONArray("data"))
    }

    suspend fun getRelatedArtists(artistId: String, limit: Int = 8): List<Artist> {
        val rawId = artistId.removePrefix("deezer_artist_")
        val json = getJson("https://api.deezer.com/artist/$rawId/related?limit=$limit") ?: return emptyList()
        val arr = json.optJSONArray("data") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val a = arr.optJSONObject(i) ?: continue
                val id = a.optLong("id", 0L)
                if (id == 0L) continue
                add(
                    Artist(
                        id = "deezer_artist_$id",
                        name = a.optString("name", "Artist"),
                        imageUrl = a.optString("picture_big").ifBlank { a.optString("picture_medium") },
                        followersCount = a.optInt("nb_fan", 0),
                        sourceProvider = providerName,
                    )
                )
            }
        }
    }

    suspend fun getAlbumTracks(albumId: String): List<Track> {
        val rawId = albumId.removePrefix("deezer_album_")
        val json = getJson("https://api.deezer.com/album/$rawId") ?: return emptyList()
        val albumTitle = json.optString("title", "Album")
        val cover = json.optString("cover_big").ifBlank { json.optString("cover_medium") }
        val tracksArr = json.optJSONObject("tracks")?.optJSONArray("data")
        return parseTracks(tracksArr, fallbackAlbum = albumTitle, fallbackAlbumId = albumId, fallbackCover = cover)
    }

    override suspend fun getPlaylistTracks(playlistId: String): List<Track> {
        val rawId = playlistId.removePrefix("deezer_pl_")
        val out = mutableListOf<Track>()
        var nextUrl: String? = "https://api.deezer.com/playlist/$rawId/tracks?limit=100"
        var pages = 0
        while (!nextUrl.isNullOrBlank() && pages < 5) {
            pages++
            val json = getJson(nextUrl) ?: break
            val data = json.optJSONArray("data")
            if (data != null) {
                out.addAll(parseTracks(data))
            }
            nextUrl = json.optString("next").takeIf { it.isNotBlank() && it != "null" }
        }
        return out.distinctBy { it.id }
    }

    suspend fun getSuggestions(query: String): List<String> {
        if (query.trim().length < 2) return emptyList()
        val tracks = searchTracks(query, 6)
        return buildSet {
            tracks.forEach {
                add(it.title)
                add(it.artist)
            }
        }.take(6)
    }

    private fun parseTracks(
        arr: JSONArray?,
        fallbackAlbum: String? = null,
        fallbackAlbumId: String? = null,
        fallbackCover: String? = null,
    ): List<Track> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val t = arr.optJSONObject(i) ?: continue
                val id = t.optLong("id", 0L)
                val preview = t.optString("preview")
                if (id == 0L || preview.isBlank()) continue
                val artistObj = t.optJSONObject("artist")
                val albumObj = t.optJSONObject("album")
                val art = albumObj?.optString("cover_big").orEmpty()
                    .ifBlank { albumObj?.optString("cover_medium").orEmpty() }
                    .ifBlank { fallbackCover.orEmpty() }

                val durationSec = t.optLong("duration", 0L).coerceAtLeast(30L)
                add(
                    Track(
                        id = "deezer_$id",
                        title = t.optString("title", "Untitled"),
                        artist = artistObj?.optString("name").orEmpty().ifBlank { "Artist" },
                        artistId = artistObj?.optLong("id", 0L)?.let { "deezer_artist_$it" }.orEmpty(),
                        album = albumObj?.optString("title").orEmpty().ifBlank { fallbackAlbum ?: "Single" },
                        albumId = albumObj?.optLong("id", 0L)?.let { "deezer_album_$it" } ?: fallbackAlbumId.orEmpty(),
                        genre = "Pop / Global",
                        durationMs = durationSec * 1000L,
                        artworkUrl = art,
                        streamUrl = preview,
                        downloadUrl = "",
                        isDownloadable = false,
                        sourceProvider = providerName,
                        supportedQualities = listOf(AudioQuality.STANDARD, AudioQuality.HIGH),
                    )
                )
            }
        }
    }
}
