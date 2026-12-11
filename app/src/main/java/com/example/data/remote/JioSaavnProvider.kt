package com.example.data.remote

import android.util.Base64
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
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.DESKeySpec

/**
 * High-reliability JioSaavn catalog & full-length 320kbps AAC/M4A audio provider.
 * Queries official public JioSaavn endpoints with an open-source Saavn API mirror fallback
 * and decrypts encrypted_media_url locally via DES-ECB so every track plays instantly at
 * full song length without 30s preview truncation.
 */
class JioSaavnProvider(private val okHttpClient: OkHttpClient) : MusicCatalogProvider {
    override val providerName: String = "JioSaavn"

    private val officialHeaders = mapOf(
        "User-Agent" to "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36",
        "Accept" to "application/json, text/plain, */*",
        "Referer" to "https://www.jiosaavn.com/",
    )

    private val mirrorHosts = listOf(
        "https://saavn.sumit.co",
        "https://jiosaavn-api-privatecvc2.vercel.app",
    )

    private val streamCache = androidx.collection.LruCache<String, ResolvedAudioStream>(250)

    private val fastClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(3500, TimeUnit.MILLISECONDS)
            .readTimeout(3500, TimeUnit.MILLISECONDS)
            .callTimeout(5500, TimeUnit.MILLISECONDS)
            .build()
    }

    private suspend fun getJson(url: String, client: OkHttpClient = okHttpClient): JSONObject? = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).apply {
            officialHeaders.forEach { (k, v) -> header(k, v) }
        }.build()
        runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val raw = resp.body?.string().orEmpty().trim()
                when {
                    raw.startsWith("{") -> JSONObject(raw)
                    raw.startsWith("[") -> JSONObject().put("items", JSONArray(raw))
                    else -> null
                }
            }
        }.getOrNull()
    }

    override suspend fun getTrendingTracks(limit: Int): List<Track> {
        // Primary: JioSaavn Trending Top 50 / Launch Charts
        val chartUrl = "https://www.jiosaavn.com/api.php?__call=content.getTrending&api_version=4&_format=json&_marker=0&ctx=web6dot0&entity_type=song&entity_language=hindi"
        val chartJson = getJson(chartUrl)
        val chartTracks = parseOfficialTrackArray(chartJson?.optJSONArray("items"))
        if (chartTracks.isNotEmpty()) return chartTracks.take(limit)

        // Fallback: curated top hits query on JioSaavn + mirror
        return searchTracks("top hits 2025", limit)
    }

    override suspend fun getUndergroundOrDiscoveryTracks(limit: Int): List<Track> =
        searchTracks("indie chill electronic", limit)

    override suspend fun getTracksByMoodOrGenre(tag: String, limit: Int): List<Track> =
        searchTracks(tag, limit)

    override suspend fun searchTracks(query: String, limit: Int): List<Track> {
        if (query.isBlank()) return emptyList()
        val enc = URLEncoder.encode(query.trim(), "UTF-8")

        // 1. Official JioSaavn API
        val officialUrl = "https://www.jiosaavn.com/api.php?__call=search.getResults&_format=json&_marker=0&cc=in&includeMetaTags=1&n=$limit&p=1&q=$enc"
        val officialJson = getJson(officialUrl, client = fastClient)
        val officialList = parseOfficialTrackArray(officialJson?.optJSONArray("results"))
        if (officialList.isNotEmpty()) return officialList.take(limit)

        // 2. Open-source Saavn API mirrors
        for (host in mirrorHosts) {
            val mirrorUrl = "$host/api/search/songs?query=$enc&limit=$limit"
            val mirrorJson = getJson(mirrorUrl, client = fastClient)
            val dataObj = mirrorJson?.optJSONObject("data")
            val results = dataObj?.optJSONArray("results") ?: mirrorJson?.optJSONArray("results")
            val parsed = parseMirrorTrackArray(results)
            if (parsed.isNotEmpty()) return parsed.take(limit)
        }
        return emptyList()
    }

    override suspend fun searchArtists(query: String, limit: Int): List<Artist> {
        if (query.isBlank()) return emptyList()
        val enc = URLEncoder.encode(query.trim(), "UTF-8")
        for (host in mirrorHosts) {
            val json = getJson("$host/api/search/artists?query=$enc&limit=$limit", client = fastClient) ?: continue
            val results = json.optJSONObject("data")?.optJSONArray("results") ?: continue
            val list = buildList {
                for (i in 0 until results.length()) {
                    val obj = results.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val name = obj.optString("name").cleanHtml().ifBlank { continue }
                    val img = extractHighestMirrorImage(obj.optJSONArray("image"))
                    add(
                        Artist(
                            id = "saavn_artist_$id",
                            name = name,
                            imageUrl = img,
                            sourceProvider = providerName,
                        )
                    )
                }
            }
            if (list.isNotEmpty()) return list.take(limit)
        }
        return emptyList()
    }

    override suspend fun searchAlbums(query: String, limit: Int): List<Album> {
        if (query.isBlank()) return emptyList()
        val enc = URLEncoder.encode(query.trim(), "UTF-8")
        for (host in mirrorHosts) {
            val json = getJson("$host/api/search/albums?query=$enc&limit=$limit", client = fastClient) ?: continue
            val results = json.optJSONObject("data")?.optJSONArray("results") ?: continue
            val list = buildList {
                for (i in 0 until results.length()) {
                    val obj = results.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val title = obj.optString("name").cleanHtml().ifBlank { continue }
                    val img = extractHighestMirrorImage(obj.optJSONArray("image"))
                    val primaryArtist = obj.optJSONObject("artists")
                        ?.optJSONArray("primary")
                        ?.optJSONObject(0)
                        ?.optString("name")
                        ?.cleanHtml()
                        ?: obj.optString("artist").cleanHtml().ifBlank { "Various Artists" }
                    add(
                        Album(
                            id = "saavn_album_$id",
                            title = title,
                            artist = primaryArtist,
                            artworkUrl = img,
                            year = obj.optString("year"),
                            trackCount = obj.optInt("songCount", 0),
                            sourceProvider = providerName,
                        )
                    )
                }
            }
            if (list.isNotEmpty()) return list.take(limit)
        }
        return emptyList()
    }

    override suspend fun searchPlaylists(query: String, limit: Int): List<Playlist> {
        if (query.isBlank()) return emptyList()
        val enc = URLEncoder.encode(query.trim(), "UTF-8")
        for (host in mirrorHosts) {
            val json = getJson("$host/api/search/playlists?query=$enc&limit=$limit", client = fastClient) ?: continue
            val results = json.optJSONObject("data")?.optJSONArray("results") ?: continue
            val list = buildList {
                for (i in 0 until results.length()) {
                    val obj = results.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val title = obj.optString("name").cleanHtml().ifBlank { continue }
                    add(
                        Playlist(
                            id = "saavn_pl_$id",
                            name = title,
                            description = "${obj.optInt("songCount", 0)} tracks on JioSaavn",
                            artworkUrl = extractHighestMirrorImage(obj.optJSONArray("image")),
                        )
                    )
                }
            }
            if (list.isNotEmpty()) return list.take(limit)
        }
        return emptyList()
    }

    override suspend fun getArtistTracks(artistId: String, limit: Int): List<Track> {
        val rawId = artistId.removePrefix("saavn_artist_")
        for (host in mirrorHosts) {
            val json = getJson("$host/api/artists/$rawId/songs?page=0") ?: continue
            val songs = json.optJSONObject("data")?.optJSONArray("songs") ?: continue
            val parsed = parseMirrorTrackArray(songs)
            if (parsed.isNotEmpty()) return parsed.take(limit)
        }
        return emptyList()
    }

    override suspend fun getPlaylistTracks(playlistId: String): List<Track> {
        val rawId = playlistId.removePrefix("saavn_pl_")
        for (host in mirrorHosts) {
            val json = getJson("$host/api/playlists?id=$rawId&limit=50") ?: continue
            val songs = json.optJSONObject("data")?.optJSONArray("songs") ?: continue
            val parsed = parseMirrorTrackArray(songs)
            if (parsed.isNotEmpty()) return parsed
        }
        return emptyList()
    }

    suspend fun getAlbumTracks(albumId: String): List<Track> {
        val rawId = albumId.removePrefix("saavn_album_")
        for (host in mirrorHosts) {
            val json = getJson("$host/api/albums?id=$rawId") ?: continue
            val songs = json.optJSONObject("data")?.optJSONArray("songs") ?: continue
            val parsed = parseMirrorTrackArray(songs)
            if (parsed.isNotEmpty()) return parsed
        }
        return emptyList()
    }

    /**
     * Resolves a full-length 320kbps/160kbps/96kbps direct audio URL for a JioSaavn song ID.
     */
    suspend fun resolveAudioStream(
        songId: String,
        quality: AudioQuality = AudioQuality.HIGH,
    ): ResolvedAudioStream? {
        val cleanId = songId.removePrefix("saavn_").removePrefix("jiosaavn://").trim()
        if (cleanId.isBlank()) return null

        val cacheKey = "${cleanId}_${quality.name}"
        streamCache.get(cacheKey)?.let { return it }

        // 1. Official song.getDetails
        val encId = URLEncoder.encode(cleanId, "UTF-8")
        val officialJson = getJson(
            "https://www.jiosaavn.com/api.php?__call=song.getDetails&_format=json&_marker=0&pids=$encId",
            client = fastClient,
        )
        val songObj = officialJson?.optJSONObject(cleanId)
            ?: officialJson?.optJSONArray("songs")?.optJSONObject(0)
        if (songObj != null) {
            val encrypted = songObj.optString("encrypted_media_url").ifBlank {
                songObj.optJSONObject("more_info")?.optString("encrypted_media_url").orEmpty()
            }
            val url = decryptMediaUrl(encrypted, quality)
                ?: songObj.optString("media_url").takeIf { it.startsWith("http") }
            if (!url.isNullOrBlank()) {
                val durSec = songObj.optString("duration").toLongOrNull()
                    ?: songObj.optJSONObject("more_info")?.optString("duration")?.toLongOrNull()
                    ?: 210L
                return ResolvedAudioStream(
                    url = url,
                    durationMs = durSec * 1000L,
                    codecLabel = "M4A",
                ).also { streamCache.put(cacheKey, it) }
            }
        }

        // 2. Mirror lookup
        for (host in mirrorHosts) {
            val mirrorJson = getJson("$host/api/songs/$encId", client = fastClient) ?: continue
            val song = mirrorJson.optJSONArray("data")?.optJSONObject(0) ?: continue
            val downloadArr = song.optJSONArray("downloadUrl") ?: continue
            val bestUrl = pickMirrorDownloadUrl(downloadArr, quality)
            if (!bestUrl.isNullOrBlank()) {
                val durSec = song.optLong("duration", 210L).coerceAtLeast(46L)
                return ResolvedAudioStream(url = bestUrl, durationMs = durSec * 1000L, codecLabel = "M4A")
                    .also { streamCache.put(cacheKey, it) }
            }
        }
        return null
    }

    /**
     * Searches JioSaavn for the best full-length match and immediately returns a playable Track.
     */
    suspend fun searchAndResolveBest(query: String, quality: AudioQuality): Track? {
        val candidates = searchTracks(query, limit = 3)
        for (candidate in candidates) {
            if (candidate.streamUrl.startsWith("http")) {
                return applyQualitySuffix(candidate, quality)
            }
            val resolved = resolveAudioStream(candidate.id, quality)
            if (resolved != null && resolved.url.startsWith("http")) {
                return candidate.copy(
                    streamUrl = resolved.url,
                    downloadUrl = resolved.url,
                    durationMs = resolved.durationMs.takeIf { it > 45_000L } ?: candidate.durationMs,
                    isDownloadable = true,
                )
            }
        }
        return null
    }

    private fun parseOfficialTrackArray(arr: JSONArray?): List<Track> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                val title = (obj.optString("song").ifBlank { obj.optString("title") }).cleanHtml()
                if (title.isBlank()) continue

                val moreInfo = obj.optJSONObject("more_info")
                val durationSec = (obj.optString("duration").toLongOrNull()
                    ?: moreInfo?.optString("duration")?.toLongOrNull()
                    ?: 200L)
                if (durationSec in 1L..40L) continue

                val encryptedUrl = obj.optString("encrypted_media_url")
                    .ifBlank { moreInfo?.optString("encrypted_media_url").orEmpty() }
                val decryptedHigh = decryptMediaUrl(encryptedUrl, AudioQuality.HIGH)
                val streamUrl = decryptedHigh
                    ?: obj.optString("media_url").takeIf { it.startsWith("http") }
                    ?: "jiosaavn://$id"

                val primaryArtists = obj.optString("primary_artists").ifBlank {
                    moreInfo?.optJSONObject("artistMap")
                        ?.optJSONArray("primary_artists")
                        ?.let { artistArr ->
                            (0 until artistArr.length()).mapNotNull { idx ->
                                artistArr.optJSONObject(idx)?.optString("name")?.takeIf { it.isNotBlank() }
                            }.joinToString(", ")
                        }
                        .orEmpty()
                }.ifBlank { obj.optString("singers").ifBlank { obj.optString("subtitle") } }
                    .cleanHtml()
                    .ifBlank { "Artist" }

                val artistId = moreInfo?.optJSONObject("artistMap")
                    ?.optJSONArray("primary_artists")
                    ?.optJSONObject(0)
                    ?.optString("id")
                    ?.takeIf { it.isNotBlank() }
                    ?.let { "saavn_artist_$it" }
                    .orEmpty()

                val albumName = obj.optString("album").ifBlank {
                    moreInfo?.optString("album").orEmpty()
                }.cleanHtml().ifBlank { "Single" }

                val albumId = (obj.optString("albumid").ifBlank { moreInfo?.optString("album_id").orEmpty() })
                    .takeIf { it.isNotBlank() }
                    ?.let { "saavn_album_$it" }
                    .orEmpty()

                val artwork = obj.optString("image")
                    .replace("150x150", "500x500")
                    .replace("50x50", "500x500")
                    .replace("http://", "https://")

                add(
                    Track(
                        id = "saavn_$id",
                        title = title,
                        artist = primaryArtists,
                        artistId = artistId,
                        album = albumName,
                        albumId = albumId,
                        genre = obj.optString("language").replaceFirstChar { it.uppercase() }.ifBlank { "Music" },
                        durationMs = durationSec * 1000L,
                        artworkUrl = artwork,
                        streamUrl = streamUrl,
                        downloadUrl = if (streamUrl.startsWith("http")) streamUrl else "",
                        isDownloadable = true,
                        sourceProvider = providerName,
                        supportedQualities = listOf(AudioQuality.DATA_SAVER, AudioQuality.STANDARD, AudioQuality.HIGH),
                    )
                )
            }
        }
    }

    private fun parseMirrorTrackArray(arr: JSONArray?): List<Track> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                val title = obj.optString("name").cleanHtml().ifBlank { continue }
                val durationSec = obj.optLong("duration", 200L)
                if (durationSec in 1L..40L) continue

                val downloadArr = obj.optJSONArray("downloadUrl")
                val streamUrl = downloadArr?.let { pickMirrorDownloadUrl(it, AudioQuality.HIGH) }
                    ?.takeIf { it.startsWith("http") }
                    ?: "jiosaavn://$id"

                val primaryArr = obj.optJSONObject("artists")?.optJSONArray("primary")
                val artists = primaryArr?.let { pa ->
                    (0 until pa.length()).mapNotNull { idx ->
                        pa.optJSONObject(idx)?.optString("name")?.cleanHtml()?.takeIf { it.isNotBlank() }
                    }.joinToString(", ")
                }.orEmpty().ifBlank { "Artist" }

                val artistId = primaryArr?.optJSONObject(0)?.optString("id")
                    ?.takeIf { it.isNotBlank() }?.let { "saavn_artist_$it" }.orEmpty()

                val albumObj = obj.optJSONObject("album")
                val albumTitle = albumObj?.optString("name")?.cleanHtml()?.ifBlank { "Single" } ?: "Single"
                val albumId = albumObj?.optString("id")?.takeIf { it.isNotBlank() }?.let { "saavn_album_$it" }.orEmpty()
                val artwork = extractHighestMirrorImage(obj.optJSONArray("image"))

                add(
                    Track(
                        id = "saavn_$id",
                        title = title,
                        artist = artists,
                        artistId = artistId,
                        album = albumTitle,
                        albumId = albumId,
                        genre = obj.optString("language").replaceFirstChar { it.uppercase() }.ifBlank { "Music" },
                        durationMs = durationSec * 1000L,
                        artworkUrl = artwork,
                        streamUrl = streamUrl,
                        downloadUrl = if (streamUrl.startsWith("http")) streamUrl else "",
                        isDownloadable = true,
                        sourceProvider = providerName,
                        supportedQualities = listOf(AudioQuality.DATA_SAVER, AudioQuality.STANDARD, AudioQuality.HIGH),
                    )
                )
            }
        }
    }

    private fun extractHighestMirrorImage(arr: JSONArray?): String {
        if (arr == null || arr.length() == 0) return ""
        return arr.optJSONObject(arr.length() - 1)?.optString("url")
            ?.replace("http://", "https://")
            .orEmpty()
    }

    private fun pickMirrorDownloadUrl(arr: JSONArray, quality: AudioQuality): String? {
        val candidates = buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val url = obj.optString("url").takeIf { it.startsWith("http") } ?: continue
                val kbps = obj.optString("quality").removeSuffix("kbps").trim().toIntOrNull() ?: 160
                add(kbps to url.replace("http://", "https://"))
            }
        }.sortedBy { it.first }
        if (candidates.isEmpty()) return null
        return when (quality) {
            AudioQuality.HIGH -> candidates.last().second
            AudioQuality.STANDARD -> candidates.firstOrNull { it.first in 128..192 }?.second ?: candidates[candidates.size / 2].second
            AudioQuality.DATA_SAVER -> candidates.first().second
        }
    }

    private fun applyQualitySuffix(track: Track, quality: AudioQuality): Track {
        val u = track.streamUrl
        if (!u.startsWith("http")) return track
        val updated = adjustSaavnBitrateSuffix(u, quality)
        return if (updated == u) track else track.copy(streamUrl = updated, downloadUrl = updated)
    }

    private fun String.cleanHtml(): String =
        replace("&quot;", "\"")
            .replace("&amp;", "&")
            .replace("&#039;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .trim()

    companion object {
        private const val DES_KEY = "38346591"

        internal fun decryptMediaUrl(encryptedUrl: String, quality: AudioQuality = AudioQuality.HIGH): String? {
            if (encryptedUrl.isBlank()) return null
            return runCatching {
                val decoded = Base64.decode(encryptedUrl.trim(), Base64.DEFAULT)
                decryptDesEcbBytes(decoded, quality)
            }.getOrNull()
        }

        internal fun decryptDesEcbBytes(cipherBytes: ByteArray, quality: AudioQuality = AudioQuality.HIGH): String? {
            if (cipherBytes.isEmpty()) return null
            return runCatching {
                val keySpec = DESKeySpec(DES_KEY.toByteArray(Charsets.UTF_8))
                val secretKey = SecretKeyFactory.getInstance("DES").generateSecret(keySpec)
                val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
                cipher.init(Cipher.DECRYPT_MODE, secretKey)
                val rawUrl = String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
                    .trim()
                    .replace("http://", "https://")
                if (!rawUrl.startsWith("https://")) return@runCatching null
                adjustSaavnBitrateSuffix(rawUrl, quality)
            }.getOrNull()
        }

        internal fun adjustSaavnBitrateSuffix(url: String, quality: AudioQuality): String {
            val targetSuffix = when (quality) {
                AudioQuality.HIGH -> "_320.mp4"
                AudioQuality.STANDARD -> "_160.mp4"
                AudioQuality.DATA_SAVER -> "_96.mp4"
            }
            return url
                .replace("_96.mp4", targetSuffix)
                .replace("_160.mp4", targetSuffix)
                .replace("_320.mp4", targetSuffix)
        }
    }
}
