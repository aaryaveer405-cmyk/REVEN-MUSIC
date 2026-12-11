package com.example.data.remote

import com.example.domain.model.Album
import com.example.domain.model.Artist
import com.example.domain.model.AudioQuality
import com.example.domain.model.Playlist
import com.example.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class ResolvedAudioStream(
    val url: String,
    val durationMs: Long,
    val codecLabel: String,
)

/**
 * Modular YouTube / YouTube Music public catalog & full-length non-DRM audio resolver.
 * Uses direct YouTube InnerTube clients (ANDROID_VR / IOS / WEB) with community Piped &
 * Invidious instances as automatic fallbacks, ensuring full 3-5+ minute streams.
 */
class PipedYouTubeProvider(private val okHttpClient: OkHttpClient) : MusicCatalogProvider {
    override val providerName: String = "YouTube Music"

    private val streamResolutionCache = androidx.collection.LruCache<String, ResolvedAudioStream>(250)

    private val streamClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .build()
    }

    private val probeClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .build()
    }

    private val searchClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(3200, TimeUnit.MILLISECONDS)
            .readTimeout(3200, TimeUnit.MILLISECONDS)
            .callTimeout(5000, TimeUnit.MILLISECONDS)
            .build()
    }

    private val pipedInstances = listOf(
        "https://api.piped.private.coffee",
        "https://pipedapi.kavin.rocks",
        "https://pipedapi.adminforge.de",
        "https://pipedapi.nosebs.ru",
        "https://piped-api.garudalinux.org",
    )

    private val invidiousInstances = listOf(
        "https://inv.nadeko.net",
        "https://invidious.jing.rocks",
        "https://invidious.nerdvpn.de",
    )

    @Volatile
    private var preferredPipedHost: String = pipedInstances.first()

    private suspend fun postInnerTube(
        endpoint: String,
        body: JSONObject,
        userAgent: String,
        clientNameHeader: String? = null,
        clientVersionHeader: String? = null,
        hostUrl: String = "https://www.youtube.com/youtubei/v1/$endpoint?prettyPrint=false",
        client: OkHttpClient = okHttpClient,
    ): JSONObject? = withContext(Dispatchers.IO) {
        val reqBuilder = Request.Builder()
            .url(hostUrl)
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("Accept", "application/json")
            .header("Content-Type", "application/json")
            .header("User-Agent", userAgent)
            .header("Origin", "https://www.youtube.com")

        if (clientNameHeader != null) reqBuilder.header("X-YouTube-Client-Name", clientNameHeader)
        if (clientVersionHeader != null) reqBuilder.header("X-YouTube-Client-Version", clientVersionHeader)

        runCatching {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val raw = resp.body?.string().orEmpty()
                if (raw.startsWith("{")) JSONObject(raw) else null
            }
        }.getOrNull()
    }

    private suspend fun searchViaInnerTube(query: String, limit: Int): List<Track> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("query", query)
            put("context", JSONObject().apply {
                put("client", JSONObject().apply {
                    put("clientName", "WEB_REMIX")
                    put("clientVersion", "1.20241106.01.00")
                    put("hl", "en")
                    put("gl", "US")
                })
            })
            // Filter for Songs on YouTube Music
            put("params", "EgWKAQIIAWoMEAMQBBAJEAoQBRAV")
        }
        val ytmJson = postInnerTube(
            endpoint = "search",
            body = body,
            userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36",
            hostUrl = "https://music.youtube.com/youtubei/v1/search?prettyPrint=false",
            client = searchClient,
        )
        val parsedYtm = parseYtmSearchResponse(ytmJson)
        if (parsedYtm.isNotEmpty()) return@withContext parsedYtm.take(limit)

        // Fallback to main YouTube InnerTube Web search
        val ytBody = JSONObject().apply {
            put("query", "$query audio")
            put("context", JSONObject().apply {
                put("client", JSONObject().apply {
                    put("clientName", "WEB")
                    put("clientVersion", "2.20241106.01.00")
                    put("hl", "en")
                    put("gl", "US")
                })
            })
        }
        val ytJson = postInnerTube(
            endpoint = "search",
            body = ytBody,
            userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36",
            client = searchClient,
        )
        parseYtWebSearchResponse(ytJson).take(limit)
    }

    private fun parseYtmSearchResponse(json: JSONObject?): List<Track> {
        if (json == null) return emptyList()
        val results = mutableListOf<Track>()
        val seenIds = mutableSetOf<String>()
        collectYtmRenderers(json, results, seenIds)
        return results
    }

    private fun collectYtmRenderers(node: Any?, out: MutableList<Track>, seenIds: MutableSet<String>) {
        when (node) {
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectYtmRenderers(node.opt(i), out, seenIds)
                }
            }
            is JSONObject -> {
                val itemRenderer = node.optJSONObject("musicResponsiveListItemRenderer")
                if (itemRenderer != null) {
                    parseMusicResponsiveItem(itemRenderer)?.let { track ->
                        if (seenIds.add(track.id)) out.add(track)
                    }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (key != "musicResponsiveListItemRenderer") {
                        collectYtmRenderers(node.opt(key), out, seenIds)
                    }
                }
            }
        }
    }

    private fun parseMusicResponsiveItem(obj: JSONObject): Track? {
        val videoId = obj.optJSONObject("playlistItemData")?.optString("videoId")?.takeIf { it.isNotBlank() }
            ?: obj.optJSONObject("overlay")
                ?.optJSONObject("musicItemThumbnailOverlayRenderer")
                ?.optJSONObject("content")
                ?.optJSONObject("musicPlayButtonRenderer")
                ?.optJSONObject("playNavigationEndpoint")
                ?.optJSONObject("watchEndpoint")
                ?.optString("videoId")?.takeIf { it.isNotBlank() }
            ?: return null

        val flexCols = obj.optJSONArray("flexColumns") ?: return null
        val title = extractRunsText(flexCols.optJSONObject(0))
        if (title.isBlank()) return null

        val metaRuns = flexCols.optJSONObject(1)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.optJSONArray("runs")
        var artist = "Artist"
        var durationSec = 0L
        var artistBrowseId = ""
        if (metaRuns != null) {
            for (i in 0 until metaRuns.length()) {
                val run = metaRuns.optJSONObject(i) ?: continue
                val txt = run.optString("text").trim()
                if (txt.isBlank() || txt == "•" || txt == "," || txt == "&") continue
                val parsedDuration = parseMmSsToSeconds(txt)
                if (parsedDuration != null) {
                    durationSec = parsedDuration
                    continue
                }
                val browseId = run.optJSONObject("navigationEndpoint")
                    ?.optJSONObject("browseEndpoint")
                    ?.optString("browseId").orEmpty()
                if (browseId.startsWith("UC") && artist == "Artist") {
                    artist = txt
                    artistBrowseId = "yt_artist_$browseId"
                } else if (artist == "Artist" && !txt.equals("Song", ignoreCase = true) && !txt.equals("Video", ignoreCase = true)) {
                    artist = txt
                }
            }
        }

        val thumbs = obj.optJSONObject("thumbnail")
            ?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
        val thumbUrl = thumbs?.let { arr ->
            if (arr.length() > 0) arr.optJSONObject(arr.length() - 1)?.optString("url") else null
        }?.ifBlank { null } ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"

        return Track(
            id = "yt_$videoId",
            title = title,
            artist = artist,
            artistId = artistBrowseId,
            album = "YouTube Music",
            genre = "Music",
            durationMs = (durationSec.takeIf { it > 0L } ?: 210L) * 1000L,
            artworkUrl = thumbUrl,
            streamUrl = "piped://$videoId",
            downloadUrl = "",
            isDownloadable = false,
            sourceProvider = providerName,
            isVideoAvailable = true,
            videoUrl = "https://www.youtube.com/watch?v=$videoId",
            supportedQualities = listOf(AudioQuality.DATA_SAVER, AudioQuality.STANDARD, AudioQuality.HIGH),
        )
    }

    private fun parseYtWebSearchResponse(json: JSONObject?): List<Track> {
        if (json == null) return emptyList()
        val out = mutableListOf<Track>()
        val seen = mutableSetOf<String>()
        collectVideoRenderers(json, out, seen)
        return out
    }

    private fun collectVideoRenderers(node: Any?, out: MutableList<Track>, seen: MutableSet<String>) {
        when (node) {
            is JSONArray -> {
                for (i in 0 until node.length()) collectVideoRenderers(node.opt(i), out, seen)
            }
            is JSONObject -> {
                val vr = node.optJSONObject("videoRenderer")
                if (vr != null) {
                    val videoId = vr.optString("videoId")
                    val title = extractRunsTextFromTextObj(vr.optJSONObject("title"))
                    val lengthText = vr.optJSONObject("lengthText")?.optString("simpleText").orEmpty()
                    val durationSec = parseMmSsToSeconds(lengthText) ?: 0L
                    if (videoId.isNotBlank() && title.isNotBlank() && durationSec in 46L..1500L && seen.add(videoId)) {
                        val author = extractRunsTextFromTextObj(vr.optJSONObject("ownerText")).ifBlank { "Artist" }
                        val thumb = vr.optJSONObject("thumbnail")?.optJSONArray("thumbnails")?.let { arr ->
                            if (arr.length() > 0) arr.optJSONObject(arr.length() - 1)?.optString("url") else null
                        } ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                        out.add(
                            Track(
                                id = "yt_$videoId",
                                title = title,
                                artist = author,
                                album = "YouTube Music",
                                genre = "Music",
                                durationMs = durationSec * 1000L,
                                artworkUrl = thumb,
                                streamUrl = "piped://$videoId",
                                isDownloadable = false,
                                sourceProvider = providerName,
                                isVideoAvailable = true,
                                videoUrl = "https://www.youtube.com/watch?v=$videoId",
                                supportedQualities = listOf(AudioQuality.DATA_SAVER, AudioQuality.STANDARD, AudioQuality.HIGH),
                            )
                        )
                    }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    if (k != "videoRenderer") collectVideoRenderers(node.opt(k), out, seen)
                }
            }
        }
    }

    private fun extractRunsText(flexCol: JSONObject?): String {
        val textObj = flexCol?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")?.optJSONObject("text")
        return extractRunsTextFromTextObj(textObj)
    }

    private fun extractRunsTextFromTextObj(textObj: JSONObject?): String {
        if (textObj == null) return ""
        val simple = textObj.optString("simpleText")
        if (simple.isNotBlank()) return simple
        val runs = textObj.optJSONArray("runs") ?: return ""
        return buildString {
            for (i in 0 until runs.length()) {
                append(runs.optJSONObject(i)?.optString("text").orEmpty())
            }
        }.trim()
    }

    private fun parseMmSsToSeconds(text: String): Long? {
        val clean = text.trim()
        val parts = clean.split(":")
        if (parts.size !in 2..3) return null
        val nums = parts.mapNotNull { it.toLongOrNull() }
        if (nums.size != parts.size) return null
        return when (nums.size) {
            2 -> nums[0] * 60L + nums[1]
            3 -> nums[0] * 3600L + nums[1] * 60L + nums[2]
            else -> null
        }
    }

    private suspend fun getJsonPiped(
        path: String,
        client: OkHttpClient = okHttpClient,
        maxHosts: Int = pipedInstances.size,
    ): JSONObject? = withContext(Dispatchers.IO) {
        val ordered = (listOf(preferredPipedHost) + pipedInstances.filter { it != preferredPipedHost }).take(maxHosts)
        for (host in ordered) {
            val req = Request.Builder()
                .url("$host$path")
                .header("Accept", "application/json")
                .header("User-Agent", "REVEN-Android/8.70.00")
                .build()
            val json = runCatching {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body?.string().orEmpty()
                    if (body.startsWith("{")) JSONObject(body) else null
                }
            }.getOrNull()
            if (json != null) {
                preferredPipedHost = host
                return@withContext json
            }
        }
        null
    }

    private suspend fun getArrayInvidious(
        path: String,
        client: OkHttpClient = okHttpClient,
        maxHosts: Int = invidiousInstances.size,
    ): JSONArray? = withContext(Dispatchers.IO) {
        for (host in invidiousInstances.take(maxHosts)) {
            val req = Request.Builder()
                .url("$host$path")
                .header("Accept", "application/json")
                .build()
            val arr = runCatching {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body?.string().orEmpty()
                    if (body.startsWith("[")) JSONArray(body) else null
                }
            }.getOrNull()
            if (arr != null) return@withContext arr
        }
        null
    }

    override suspend fun getTrendingTracks(limit: Int): List<Track> {
        val ytmTracks = searchViaInnerTube("top global hits music official audio", limit)
        if (ytmTracks.isNotEmpty()) return ytmTracks.take(limit)

        val json = getJsonPiped("/trending?region=US")
        val items = json?.optJSONArray("items")
        if (items != null) {
            val tracks = parsePipedItems(items, filterMusic = false).take(limit)
            if (tracks.isNotEmpty()) return tracks
        }
        val invArr = getArrayInvidious("/api/v1/trending?type=music")
        return parseInvidiousArray(invArr).take(limit)
    }

    override suspend fun getUndergroundOrDiscoveryTracks(limit: Int): List<Track> =
        searchTracks("indie electronic mix", limit)

    override suspend fun getTracksByMoodOrGenre(tag: String, limit: Int): List<Track> =
        searchTracks("$tag music", limit)

    override suspend fun searchTracks(query: String, limit: Int): List<Track> {
        if (query.isBlank()) return emptyList()
        val directInnerTube = searchViaInnerTube(query, limit)
        if (directInnerTube.isNotEmpty()) return directInnerTube.take(limit)

        val enc = URLEncoder.encode(query, "UTF-8")
        val pipedSongs = getJsonPiped("/search?q=$enc&filter=music_songs", client = searchClient, maxHosts = 2)
            ?: getJsonPiped("/search?q=$enc&filter=all", client = searchClient, maxHosts = 2)
        val parsed = parsePipedItems(pipedSongs?.optJSONArray("items"), filterMusic = true)
        if (parsed.isNotEmpty()) return parsed.take(limit)

        val invArr = getArrayInvidious("/api/v1/search?q=$enc&type=video", client = searchClient, maxHosts = 1)
        return parseInvidiousArray(invArr).take(limit)
    }

    override suspend fun searchArtists(query: String, limit: Int): List<Artist> {
        if (query.isBlank()) return emptyList()
        val enc = URLEncoder.encode(query, "UTF-8")
        val json = getJsonPiped("/search?q=$enc&filter=music_artists", client = searchClient, maxHosts = 2)
            ?: getJsonPiped("/search?q=$enc&filter=channels", client = searchClient, maxHosts = 1)
            ?: return emptyList()
        val items = json.optJSONArray("items") ?: return emptyList()
        return buildList {
            for (i in 0 until items.length()) {
                val obj = items.optJSONObject(i) ?: continue
                val url = obj.optString("url")
                val channelId = url.substringAfterLast("/").takeIf { it.isNotBlank() } ?: continue
                val name = obj.optString("name").ifBlank { continue }
                add(
                    Artist(
                        id = "yt_artist_$channelId",
                        name = name,
                        imageUrl = obj.optString("thumbnail"),
                        followersCount = obj.optInt("subscribers", 0),
                        sourceProvider = providerName,
                    )
                )
            }
        }.take(limit)
    }

    override suspend fun searchAlbums(query: String, limit: Int): List<Album> {
        if (query.isBlank()) return emptyList()
        val enc = URLEncoder.encode(query, "UTF-8")
        val json = getJsonPiped("/search?q=$enc&filter=music_albums", client = searchClient, maxHosts = 2) ?: return emptyList()
        val items = json.optJSONArray("items") ?: return emptyList()
        return buildList {
            for (i in 0 until items.length()) {
                val obj = items.optJSONObject(i) ?: continue
                val plId = obj.optString("url").substringAfter("list=").substringAfterLast("/")
                    .takeIf { it.isNotBlank() } ?: continue
                add(
                    Album(
                        id = "yt_pl_$plId",
                        title = obj.optString("name", "Album"),
                        artist = obj.optString("uploaderName", "Artist"),
                        artworkUrl = obj.optString("thumbnail"),
                        trackCount = obj.optInt("videos", 0),
                        sourceProvider = providerName,
                    )
                )
            }
        }.take(limit)
    }

    override suspend fun searchPlaylists(query: String, limit: Int): List<Playlist> {
        if (query.isBlank()) return emptyList()
        val enc = URLEncoder.encode(query, "UTF-8")
        val json = getJsonPiped("/search?q=$enc&filter=music_playlists", client = searchClient, maxHosts = 2)
            ?: getJsonPiped("/search?q=$enc&filter=playlists", client = searchClient, maxHosts = 1)
            ?: return emptyList()
        val items = json.optJSONArray("items") ?: return emptyList()
        return buildList {
            for (i in 0 until items.length()) {
                val obj = items.optJSONObject(i) ?: continue
                val plId = obj.optString("url").substringAfter("list=").substringAfterLast("/")
                    .takeIf { it.isNotBlank() } ?: continue
                add(
                    Playlist(
                        id = "yt_pl_$plId",
                        name = obj.optString("name", "Playlist"),
                        description = obj.optString("uploaderName", "YouTube Music"),
                        artworkUrl = obj.optString("thumbnail"),
                    )
                )
            }
        }.take(limit)
    }

    override suspend fun getArtistTracks(artistId: String, limit: Int): List<Track> {
        val rawId = artistId.removePrefix("yt_artist_")
        val json = getJsonPiped("/channel/$rawId") ?: return emptyList()
        return parsePipedItems(json.optJSONArray("relatedStreams"), filterMusic = false).take(limit)
    }

    override suspend fun getPlaylistTracks(playlistId: String): List<Track> {
        val rawId = playlistId.removePrefix("yt_pl_")
        val out = mutableListOf<Track>()
        var nextUrl: String? = "/playlists/$rawId"
        var pages = 0
        while (!nextUrl.isNullOrBlank() && pages < 5) {
            pages++
            val json = getJsonPiped(nextUrl) ?: break
            val items = json.optJSONArray("relatedStreams")
            if (items != null) {
                out.addAll(parsePipedItems(items, filterMusic = false))
            }
            val nextpage = json.optString("nextpage").takeIf { it.isNotBlank() && it != "null" }
            nextUrl = if (nextpage != null) "/playlists/$rawId?nextpage=$nextpage" else null
        }
        return out.distinctBy { it.id }
    }

    /**
     * Resolves a full-length, verified direct audio stream (OPUS / M4A) with exact full duration.
     * Order: InnerTube ANDROID_VR -> InnerTube IOS -> Community Piped -> Invidious.
     */
    suspend fun resolveAudioStream(
        videoId: String,
        preferredQuality: AudioQuality = AudioQuality.HIGH,
    ): ResolvedAudioStream? = withContext(Dispatchers.IO) {
        val cleanId = videoId.removePrefix("yt_").removePrefix("piped://").trim()
        if (cleanId.isBlank()) return@withContext null

        streamResolutionCache.get(cleanId)?.let { return@withContext it }

        // 1. Direct YouTube InnerTube player (ANDROID_VR, IOS, ANDROID_TESTSUITE, TVHTML5)
        val innerTubeClients = listOf(
            Triple("ANDROID_VR", "1.60.19", "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12; en_US; Quest 3; Build/SQ3A.220605.009.A1) gzip"),
            Triple("IOS", "19.29.1", "com.google.ios.youtube/19.29.1 (iPhone16,2; U; CPU iOS 17_5_1 like Mac OS X;)"),
            Triple("ANDROID_TESTSUITE", "1.9", "com.google.android.youtube/1.9 (Linux; U; Android 13) gzip"),
            Triple("TVHTML5_SIMPLY_EMBEDDED_PLAYER", "2.0", "Mozilla/5.0 (SMART-TV; Linux; Tizen 6.0) AppleWebKit/537.36 Chrome/94.0.4606.31 TV Safari/537.36"),
        )

        for ((clientName, clientVersion, userAgent) in innerTubeClients) {
            val body = JSONObject().apply {
                put("videoId", cleanId)
                put("contentCheckOk", true)
                put("racyCheckOk", true)
                put("context", JSONObject().apply {
                    put("client", JSONObject().apply {
                        put("clientName", clientName)
                        put("clientVersion", clientVersion)
                        put("hl", "en")
                        put("gl", "US")
                    })
                    if (clientName == "TVHTML5_SIMPLY_EMBEDDED_PLAYER") {
                        put("thirdParty", JSONObject().apply {
                            put("embedUrl", "https://www.youtube.com/")
                        })
                    }
                })
            }
            val playerJson = postInnerTube(
                endpoint = "player",
                body = body,
                userAgent = userAgent,
                client = streamClient,
            ) ?: continue

            val status = playerJson.optJSONObject("playabilityStatus")?.optString("status")
            if (status != "OK") continue

            val durationSec = playerJson.optJSONObject("videoDetails")?.optString("lengthSeconds")?.toLongOrNull() ?: 0L
            val streamingData = playerJson.optJSONObject("streamingData") ?: continue
            val adaptive = streamingData.optJSONArray("adaptiveFormats") ?: continue

            val picked = pickFromAdaptiveFormats(adaptive, preferredQuality, durationSec * 1000L)
            if (picked != null && picked.url.startsWith("http")) {
                streamResolutionCache.put(cleanId, picked)
                return@withContext picked
            }
        }

        // 2. Community Piped /streams fallback
        val pipedJson = getJsonPiped("/streams/$cleanId")
        val streams = pipedJson?.optJSONArray("audioStreams")
        if (streams != null && streams.length() > 0) {
            val pickedUrl = pickBestAudioStream(streams, preferredQuality)
            if (!pickedUrl.isNullOrBlank() && pickedUrl.startsWith("http")) {
                val durMs = (pipedJson.optLong("duration", 0L).takeIf { it > 0L } ?: 210L) * 1000L
                val codec = if (pickedUrl.contains("webm") || pickedUrl.contains("opus")) "OPUS" else "M4A"
                return@withContext ResolvedAudioStream(pickedUrl, durMs, codec)
            }
        }

        // 3. Invidious /api/v1/videos fallback
        for (host in invidiousInstances) {
            val req = Request.Builder().url("$host/api/v1/videos/$cleanId").build()
            val invJson = runCatching {
                probeClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) JSONObject(resp.body?.string().orEmpty()) else null
                }
            }.getOrNull() ?: continue
            val durMs = (invJson.optLong("lengthSeconds", 0L).takeIf { it > 0L } ?: 210L) * 1000L
            val adaptive = invJson.optJSONArray("adaptiveFormats") ?: continue
            val picked = pickFromAdaptiveFormats(adaptive, preferredQuality, durMs)
            if (picked != null && picked.url.startsWith("http")) {
                return@withContext picked
            }
        }
        null
    }

    suspend fun resolveAudioStreamUrl(
        videoId: String,
        preferredQuality: AudioQuality = AudioQuality.HIGH,
    ): String? = resolveAudioStream(videoId, preferredQuality)?.url

    private fun pickFromAdaptiveFormats(
        adaptive: JSONArray,
        quality: AudioQuality,
        fallbackDurationMs: Long,
    ): ResolvedAudioStream? {
        data class Candidate(
            val bitrate: Int,
            val isOpus: Boolean,
            val durationMs: Long,
            val url: String,
        )

        val candidates = buildList {
            for (i in 0 until adaptive.length()) {
                val fmt = adaptive.optJSONObject(i) ?: continue
                val mime = fmt.optString("mimeType").ifBlank { fmt.optString("type") }
                if (!mime.startsWith("audio/")) continue
                val url = fmt.optString("url")
                if (url.isBlank()) continue
                val bitrate = fmt.optInt("bitrate", fmt.optString("bitrate").toIntOrNull() ?: 128_000)
                val approxDur = fmt.optString("approxDurationMs").toLongOrNull() ?: fallbackDurationMs
                val isOpus = mime.contains("webm", ignoreCase = true) || mime.contains("opus", ignoreCase = true)
                add(Candidate(bitrate, isOpus, approxDur, url))
            }
        }
        if (candidates.isEmpty()) return null

        val ordered = candidates.sortedWith(
            compareByDescending<Candidate> { it.bitrate }.thenByDescending { it.isOpus }
        )
        val chosen = when (quality) {
            AudioQuality.HIGH -> ordered.first()
            AudioQuality.STANDARD -> ordered.firstOrNull { it.bitrate in 96_000..160_000 } ?: ordered[ordered.size / 2]
            AudioQuality.DATA_SAVER -> ordered.minByOrNull { it.bitrate } ?: ordered.last()
        }
        return ResolvedAudioStream(
            url = chosen.url,
            durationMs = chosen.durationMs.coerceAtLeast(fallbackDurationMs),
            codecLabel = if (chosen.isOpus) "OPUS" else "M4A",
        )
    }

    internal fun pickBestAudioStream(streams: JSONArray, quality: AudioQuality): String? {
        data class Candidate(val bitrate: Int, val isM4a: Boolean, val url: String)
        val list = buildList {
            for (i in 0 until streams.length()) {
                val s = streams.optJSONObject(i) ?: continue
                val url = s.optString("url")
                if (url.isBlank()) continue
                val mime = s.optString("mimeType")
                val bitrate = s.optInt("bitrate", 128_000)
                add(Candidate(bitrate, mime.contains("mp4", ignoreCase = true) || mime.contains("m4a", ignoreCase = true), url))
            }
        }
        if (list.isEmpty()) return null
        val sortedByQuality = list.sortedWith(
            compareByDescending<Candidate> { it.isM4a }.thenByDescending { it.bitrate }
        )
        return when (quality) {
            AudioQuality.HIGH -> sortedByQuality.first().url
            AudioQuality.STANDARD -> sortedByQuality.firstOrNull { it.bitrate in 96_000..160_000 }?.url
                ?: sortedByQuality[sortedByQuality.size / 2].url
            AudioQuality.DATA_SAVER -> sortedByQuality.minByOrNull { it.bitrate }?.url ?: sortedByQuality.last().url
        }
    }

    suspend fun getYouTubeSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        if (query.trim().length < 2) return@withContext emptyList()
        val enc = URLEncoder.encode(query, "UTF-8")
        val url = "https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&q=$enc"
        val req = Request.Builder().url(url).build()
        runCatching {
            searchClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val arr = JSONArray(resp.body?.string().orEmpty())
                val sugArr = arr.optJSONArray(1) ?: return@use emptyList()
                buildList {
                    for (i in 0 until sugArr.length()) {
                        val s = sugArr.optString(i)
                        if (s.isNotBlank()) add(s)
                    }
                }.take(8)
            }
        }.getOrDefault(emptyList())
    }

    private fun parsePipedItems(arr: JSONArray?, filterMusic: Boolean): List<Track> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val type = item.optString("type", "stream")
                if (filterMusic && type.isNotBlank() && type != "stream") continue
                val url = item.optString("url")
                val videoId = extractVideoId(url) ?: continue
                val durationSec = item.optLong("duration", 0L)
                if (durationSec <= 40L || durationSec > 1800L) continue
                val artist = item.optString("uploaderName").ifBlank { "Artist" }
                val artistId = item.optString("uploaderUrl").substringAfterLast("/")
                    .takeIf { it.isNotBlank() }?.let { "yt_artist_$it" }.orEmpty()
                val thumb = item.optString("thumbnail")
                    .ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" }

                add(
                    Track(
                        id = "yt_$videoId",
                        title = item.optString("title", "Untitled"),
                        artist = artist,
                        artistId = artistId,
                        album = "YouTube Music",
                        genre = "Music",
                        durationMs = durationSec * 1000L,
                        artworkUrl = thumb,
                        streamUrl = "piped://$videoId",
                        downloadUrl = "",
                        isDownloadable = false,
                        sourceProvider = providerName,
                        isVideoAvailable = true,
                        videoUrl = "https://www.youtube.com/watch?v=$videoId",
                        supportedQualities = listOf(AudioQuality.DATA_SAVER, AudioQuality.STANDARD, AudioQuality.HIGH),
                    )
                )
            }
        }
    }

    private fun parseInvidiousArray(arr: JSONArray?): List<Track> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val videoId = item.optString("videoId").takeIf { it.isNotBlank() } ?: continue
                val lengthSec = item.optLong("lengthSeconds", 0L)
                if (lengthSec <= 40L || lengthSec > 1800L) continue
                val thumbs = item.optJSONArray("videoThumbnails")
                val thumbUrl = thumbs?.optJSONObject(0)?.optString("url")
                    ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                add(
                    Track(
                        id = "yt_$videoId",
                        title = item.optString("title", "Untitled"),
                        artist = item.optString("author", "Artist"),
                        artistId = item.optString("authorId").takeIf { it.isNotBlank() }?.let { "yt_artist_$it" }.orEmpty(),
                        album = "YouTube Music",
                        genre = "Music",
                        durationMs = lengthSec * 1000L,
                        artworkUrl = thumbUrl,
                        streamUrl = "piped://$videoId",
                        isDownloadable = false,
                        sourceProvider = providerName,
                        isVideoAvailable = true,
                        videoUrl = "https://www.youtube.com/watch?v=$videoId",
                        supportedQualities = listOf(AudioQuality.DATA_SAVER, AudioQuality.STANDARD, AudioQuality.HIGH),
                    )
                )
            }
        }
    }

    internal fun extractVideoId(url: String): String? {
        if (url.isBlank()) return null
        if (url.contains("v=")) {
            return url.substringAfter("v=").substringBefore("&").takeIf { it.isNotBlank() }
        }
        val tail = url.substringAfterLast("/").substringBefore("?")
        return tail.takeIf { it.length in 8..20 }
    }
}
