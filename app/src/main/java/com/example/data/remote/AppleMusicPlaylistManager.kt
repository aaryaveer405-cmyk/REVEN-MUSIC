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

import com.example.data.local.SecureTokenStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import java.util.Locale

/**
 * Apple Music account & public link importer adapted from Mochy-Music's AppleMusicAccount & LinkImporter.
 * Captures `Authorization: Bearer` developer token + `Media-User-Token` from `music.apple.com`,
 * scrapes public AMPWebPlay ES256 developer JWT as fallback, handles localized `AppleMusicFavorites`,
 * retries `/tracks?include=catalog` on HTTP 400, and parses SSR `serialized-server-data` for links.
 */
class AppleMusicPlaylistManager(
    private val storage: SecureTokenStorage,
    private val httpClient: SpotifyHttpClient,
) {
    constructor(
        storage: SecureTokenStorage,
        okHttpClient: OkHttpClient,
    ) : this(storage, OkHttpSpotifyHttpClient(okHttpClient))

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    @Volatile private var cachedScrapedDevToken: String? = null

    private val _sessionState = MutableStateFlow(buildInitialState())
    val sessionState: StateFlow<SpotifySessionState> = _sessionState.asStateFlow()

    private var devToken: String?
        get() = storage.getString(KEY_DEV_TOKEN)
        set(value) = storage.putString(KEY_DEV_TOKEN, value)

    private var userToken: String?
        get() = storage.getString(KEY_USER_TOKEN)
        set(value) = storage.putString(KEY_USER_TOKEN, value)

    private var storefront: String?
        get() = storage.getString(KEY_STOREFRONT)
        set(value) = storage.putString(KEY_STOREFRONT, value)

    private fun buildInitialState(): SpotifySessionState {
        val hasCreds = !userToken.isNullOrBlank()
        val expired = storage.getString(KEY_EXPIRED)
        return SpotifySessionState(
            isSignedIn = hasCreds && expired == null,
            isExpired = expired != null,
            displayName = storage.getString(KEY_PROFILE_NAME),
            region = storage.getString(KEY_STOREFRONT)?.uppercase(Locale.US),
            accountLabel = storage.getString(KEY_PROFILE_NAME),
            errorMessage = expired,
        )
    }

    fun hasConfirmedSession(): Boolean = !userToken.isNullOrBlank()

    fun onCaptureHeader(name: String, value: String, url: String = ""): Boolean {
        val trimmed = value.trim()
        when (name.trim().lowercase(Locale.US)) {
            "authorization" -> {
                if (trimmed.startsWith("Bearer ", ignoreCase = true)) {
                    val tok = trimmed.substring(7).trim()
                    if (tok.length >= 20) {
                        devToken = tok
                        storage.putString(KEY_EXPIRED, null)
                    }
                }
            }
            "media-user-token" -> {
                if (trimmed.length >= 16) {
                    userToken = trimmed
                    storage.putString(KEY_EXPIRED, null)
                }
            }
            HEADER_APPLE_PROBE -> {
                val obj = runCatching { json.parseToJsonElement(trimmed) as? JsonObject }.getOrNull()
                val d = obj?.str("devToken")?.trim().orEmpty()
                val u = obj?.str("userToken")?.trim().orEmpty()
                if (d.length >= 20) devToken = d
                if (u.length >= 16) {
                    userToken = u
                    storage.putString(KEY_EXPIRED, null)
                }
            }
        }
        return hasConfirmedSession()
    }

    fun clearError() {
        _sessionState.update { it.copy(errorMessage = null) }
    }

    fun disconnect() {
        storage.removeKeys(*ALL_KEYS.toTypedArray())
        cachedScrapedDevToken = null
        _sessionState.value = SpotifySessionState()
    }

    suspend fun verifyAndLoadPlaylists(): SpotifySessionState = withContext(Dispatchers.IO) {
        if (!hasConfirmedSession()) {
            val next = SpotifySessionState(
                isSignedIn = false,
                errorMessage = "Please sign in on music.apple.com to import your Apple Music library.",
            )
            _sessionState.value = next
            return@withContext next
        }

        _sessionState.update { it.copy(isLoading = true, errorMessage = null) }

        val activeDevToken = resolveDeveloperToken()
        if (activeDevToken.isNullOrBlank()) {
            val next = SpotifySessionState(
                isSignedIn = false,
                isLoading = false,
                errorMessage = "Could not obtain Apple Music developer token. Please retry sign-in.",
            )
            _sessionState.value = next
            return@withContext next
        }

        val storefrontResp = ampGet("$AMP_API_BASE/v1/me/storefront", activeDevToken, includeUserToken = true)
        if (storefrontResp.code == 401 || storefrontResp.code == 403) {
            storage.putString(KEY_EXPIRED, "Apple Music session expired (HTTP ${storefrontResp.code}). Please reconnect.")
            val expired = SpotifySessionState(
                isSignedIn = false,
                isExpired = true,
                isLoading = false,
                errorMessage = "Apple Music session expired. Please sign in again.",
            )
            _sessionState.value = expired
            return@withContext expired
        }

        if (storefrontResp.ok) {
            val root = runCatching { json.parseToJsonElement(storefrontResp.bodyText) as? JsonObject }.getOrNull()
            val data = root?.get("data") as? JsonArray
            val first = data?.firstOrNull() as? JsonObject
            val sfId = first?.str("id")?.trim()?.lowercase(Locale.US)
            val sfName = first?.obj("attributes")?.str("name")
            if (!sfId.isNullOrBlank()) storefront = sfId
            if (!sfName.isNullOrBlank()) storage.putString(KEY_PROFILE_NAME, "Apple Music ($sfName)")
        }

        val playlists = fetchPlaylistsInternal()
        val state = SpotifySessionState(
            isSignedIn = true,
            isLoading = false,
            isExpired = false,
            displayName = storage.getString(KEY_PROFILE_NAME) ?: "Apple Music",
            region = (storefront ?: "us").uppercase(Locale.US),
            accountLabel = storage.getString(KEY_PROFILE_NAME) ?: "Apple Music",
            playlists = playlists,
            errorMessage = null,
        )
        _sessionState.value = state
        state
    }

    suspend fun fetchPlaylists(): List<SpotifyPlaylistSummary> = withContext(Dispatchers.IO) {
        fetchPlaylistsInternal()
    }

    internal fun fetchPlaylistsInternal(): List<SpotifyPlaylistSummary> {
        val activeDev = resolveDeveloperToken() ?: return emptyList()
        if (!hasConfirmedSession()) return emptyList()

        val favorites = mutableListOf<SpotifyPlaylistSummary>()
        val regular = mutableListOf<SpotifyPlaylistSummary>()
        var nextPath: String? = "/v1/me/library/playlists?limit=100"
        var pageCount = 0

        while (!nextPath.isNullOrBlank() && pageCount < MAX_PAGES) {
            val url = if (nextPath.startsWith("http")) nextPath else "$AMP_API_BASE$nextPath"
            val resp = ampGet(url, activeDev, includeUserToken = true)
            if (!resp.ok) break
            val page = runCatching { json.parseToJsonElement(resp.bodyText) as? JsonObject }.getOrNull() ?: break
            (page["data"] as? JsonArray).orEmpty().forEach { el ->
                val obj = el as? JsonObject ?: return@forEach
                val id = obj.str("id")?.trim().orEmpty()
                val attrs = obj.obj("attributes") ?: return@forEach
                val name = attrs.str("name")?.trim().orEmpty()
                if (id.isBlank() || name.isBlank()) return@forEach

                val artUrl = formatArtworkUrl(attrs.obj("artwork")?.str("url").orEmpty())
                val isFavorite = attrs["isFavorite"]?.let { (it as? JsonPrimitive)?.booleanOrNull } == true ||
                    name.lowercase(Locale.US) in APPLE_FAVORITE_NAMES
                val summary = SpotifyPlaylistSummary(
                    id = id,
                    name = name,
                    ownerName = if (isFavorite) "Apple Music" else "Library",
                    trackCount = (attrs["trackCount"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 0,
                    artworkUrl = artUrl,
                    isLikedCollection = isFavorite,
                )
                if (isFavorite) {
                    favorites += summary
                } else {
                    regular += summary
                }
            }
            nextPath = page.str("next")
            pageCount++
        }

        val librarySongs = SpotifyPlaylistSummary(
            id = LIBRARY_SONGS_ID,
            name = "Library Songs",
            ownerName = "Apple Music",
            trackCount = 0,
            isLikedCollection = true,
        )

        return favorites + regular + librarySongs
    }

    suspend fun fetchPlaylistTracks(playlist: SpotifyPlaylistSummary): List<SpotifyTrackMetadata> =
        withContext(Dispatchers.IO) {
            fetchPlaylistTracksInternal(playlist)
        }

    internal fun fetchPlaylistTracksInternal(playlist: SpotifyPlaylistSummary): List<SpotifyTrackMetadata> {
        val activeDev = resolveDeveloperToken() ?: return emptyList()
        if (!hasConfirmedSession()) return emptyList()

        val out = mutableListOf<SpotifyTrackMetadata>()
        var nextPath: String? = if (playlist.id == LIBRARY_SONGS_ID) {
            "/v1/me/library/songs?limit=100&include=catalog"
        } else {
            "/v1/me/library/playlists/${playlist.id}/tracks?limit=100&include=catalog"
        }
        var pageCount = 0

        while (!nextPath.isNullOrBlank() && pageCount < MAX_PAGES) {
            var url = if (nextPath.startsWith("http")) nextPath else "$AMP_API_BASE$nextPath"
            var resp = ampGet(url, activeDev, includeUserToken = true)
            if (resp.code == 400 && url.contains("include=catalog")) {
                url = url.replace("&include=catalog", "").replace("?include=catalog", "")
                resp = ampGet(url, activeDev, includeUserToken = true)
            }
            if (!resp.ok) break
            val page = runCatching { json.parseToJsonElement(resp.bodyText) as? JsonObject }.getOrNull() ?: break
            (page["data"] as? JsonArray).orEmpty().forEach { el ->
                val obj = el as? JsonObject ?: return@forEach
                parseAppleTrackNode(obj, fallbackAlbum = "")?.let { out += it }
            }
            nextPath = page.str("next")
            pageCount++
        }
        return out
    }

    suspend fun resolvePublicLink(rawUrl: String): ResolvedSpotifyLink? = withContext(Dispatchers.IO) {
        val match = APPLE_LINK_REGEX.find(rawUrl.trim()) ?: return@withContext null
        val sf = match.groupValues[1].lowercase(Locale.US).ifBlank { storefront ?: "us" }
        val kind = match.groupValues[2].lowercase(Locale.US)
        val slugOrId = match.groupValues[3]
        val explicitId = match.groupValues.getOrNull(4)?.takeIf { it.isNotBlank() } ?: slugOrId
        val songParam = SONG_PARAM_REGEX.find(rawUrl)?.groupValues?.getOrNull(1)

        val activeDev = resolveDeveloperToken()
        if (!activeDev.isNullOrBlank()) {
            val apiUrl = when {
                songParam != null -> "$AMP_API_BASE/v1/catalog/$sf/songs/$songParam"
                kind == "song" -> "$AMP_API_BASE/v1/catalog/$sf/songs/$explicitId"
                kind == "album" -> "$AMP_API_BASE/v1/catalog/$sf/albums/$explicitId"
                else -> "$AMP_API_BASE/v1/catalog/$sf/playlists/$explicitId"
            }
            val resp = ampGet(apiUrl, activeDev, includeUserToken = false)
            if (resp.ok) {
                val parsed = parseCatalogLinkResponse(resp.bodyText, kind, explicitId, rawUrl)
                if (parsed != null && parsed.tracks.isNotEmpty()) {
                    return@withContext parsed
                }
            }
        }

        // Fallback to SSR `serialized-server-data` HTML extraction (Mochy pattern)
        val htmlResp = httpClient.execute(
            SpotifyHttpRequest(
                url = rawUrl.trim(),
                method = "GET",
                headers = mapOf(
                    "User-Agent" to SpotifyPlaylistManager.DESKTOP_USER_AGENT,
                    "Accept" to "text/html,application/xhtml+xml",
                ),
            ),
        )
        if (htmlResp.ok) {
            return@withContext parseSerializedServerDataHtml(htmlResp.bodyText, kind, explicitId, rawUrl)
        }
        null
    }

    private fun parseCatalogLinkResponse(
        bodyText: String,
        kind: String,
        id: String,
        shareUrl: String,
    ): ResolvedSpotifyLink? {
        val root = runCatching { json.parseToJsonElement(bodyText) as? JsonObject }.getOrNull() ?: return null
        val primary = (root["data"] as? JsonArray)?.firstOrNull() as? JsonObject ?: return null
        val attrs = primary.obj("attributes") ?: return null
        val name = attrs.str("name")?.trim().orEmpty().ifBlank { "Apple Music $kind" }
        val owner = attrs.str("curatorName") ?: attrs.str("artistName")
        val art = formatArtworkUrl(attrs.obj("artwork")?.str("url").orEmpty())

        if (kind == "song" || primary.str("type") == "songs") {
            val single = parseAppleTrackNode(primary, fallbackAlbum = attrs.str("albumName").orEmpty()) ?: return null
            return ResolvedSpotifyLink(
                kind = "track",
                id = id,
                name = single.title,
                ownerName = single.artist,
                artworkUrl = single.artworkUrl.ifBlank { art },
                shareUrl = shareUrl,
                tracks = listOf(single),
            )
        }

        val tracks = mutableListOf<SpotifyTrackMetadata>()
        val relTracks = primary.obj("relationships")?.obj("tracks")
        (relTracks?.get("data") as? JsonArray).orEmpty().forEach { el ->
            val obj = el as? JsonObject ?: return@forEach
            parseAppleTrackNode(obj, fallbackAlbum = if (kind == "album") name else "")?.let { tracks += it }
        }

        val activeDev = resolveDeveloperToken()
        var nextPath = relTracks?.str("next")
        var pageCount = 0
        while (!nextPath.isNullOrBlank() && !activeDev.isNullOrBlank() && pageCount < MAX_PAGES) {
            val nextUrl = if (nextPath.startsWith("http")) nextPath else "$AMP_API_BASE$nextPath"
            val pageResp = ampGet(nextUrl, activeDev, includeUserToken = false)
            if (!pageResp.ok) break
            val pageObj = runCatching { json.parseToJsonElement(pageResp.bodyText) as? JsonObject }.getOrNull() ?: break
            (pageObj["data"] as? JsonArray).orEmpty().forEach { el ->
                val obj = el as? JsonObject ?: return@forEach
                parseAppleTrackNode(obj, fallbackAlbum = if (kind == "album") name else "")?.let { tracks += it }
            }
            nextPath = pageObj.str("next")
            pageCount++
        }

        return ResolvedSpotifyLink(
            kind = kind,
            id = id,
            name = name,
            ownerName = owner,
            artworkUrl = art,
            shareUrl = shareUrl,
            tracks = tracks,
        )
    }

    private fun parseSerializedServerDataHtml(
        html: String,
        kind: String,
        id: String,
        shareUrl: String,
    ): ResolvedSpotifyLink? {
        val m = SERIALIZED_SERVER_DATA_REGEX.find(html) ?: return null
        val jsonText = m.groupValues[1].trim()
        val root = runCatching { json.parseToJsonElement(jsonText) as? JsonObject }.getOrNull() ?: return null
        val tracks = mutableListOf<SpotifyTrackMetadata>()
        var titleGuess = ""
        var artGuess = ""

        fun walk(el: JsonElement?) {
            when (el) {
                is JsonObject -> {
                    val seo = el.obj("seoData")
                    if (seo != null && titleGuess.isBlank()) {
                        titleGuess = seo.str("ogTitle")?.trim().orEmpty()
                    }
                    val t = el.str("title")?.trim()
                    val subtitleLinks = el["subtitleLinks"] as? JsonArray
                    if (!t.isNullOrBlank() && subtitleLinks != null) {
                        val artist = subtitleLinks.mapNotNull { (it as? JsonObject)?.str("title")?.trim() }
                            .filter { it.isNotBlank() }
                            .joinToString(", ")
                        if (artist.isNotBlank()) {
                            val dur = (el["duration"] as? JsonPrimitive)?.longOrNull ?: 0L
                            val art = formatArtworkUrl(el.obj("artwork")?.obj("dictionary")?.str("url").orEmpty())
                            if (artGuess.isBlank() && art.isNotBlank()) artGuess = art
                            tracks += SpotifyTrackMetadata(
                                title = t,
                                artist = artist,
                                album = el.str("albumName").orEmpty(),
                                durationMs = dur,
                                artworkUrl = art,
                            )
                        }
                    }
                    el.values.forEach { walk(it) }
                }
                is JsonArray -> el.forEach { walk(it) }
                else -> Unit
            }
        }
        walk(root)

        if (tracks.isEmpty()) return null
        return ResolvedSpotifyLink(
            kind = kind,
            id = id,
            name = titleGuess.ifBlank { "Apple Music Playlist" },
            artworkUrl = artGuess.ifBlank { tracks.firstOrNull()?.artworkUrl.orEmpty() },
            shareUrl = shareUrl,
            tracks = tracks,
        )
    }

    private fun parseAppleTrackNode(obj: JsonObject, fallbackAlbum: String): SpotifyTrackMetadata? {
        val attrs = obj.obj("attributes") ?: return null
        val catAttrs = obj.obj("relationships")?.obj("catalog")?.get("data")
            ?.let { it as? JsonArray }
            ?.firstOrNull()
            ?.let { (it as? JsonObject)?.obj("attributes") }

        val title = attrs.str("name")?.trim() ?: catAttrs?.str("name")?.trim() ?: return null
        val artist = attrs.str("artistName")?.trim() ?: catAttrs?.str("artistName")?.trim().orEmpty()
        if (title.isBlank() || artist.isBlank()) return null

        val album = attrs.str("albumName")?.trim()
            ?: catAttrs?.str("albumName")?.trim()
            ?: fallbackAlbum
        val durationMs = (attrs["durationInMillis"] as? JsonPrimitive)?.longOrNull
            ?: (catAttrs?.get("durationInMillis") as? JsonPrimitive)?.longOrNull
            ?: 0L
        val isrc = attrs.str("isrc") ?: catAttrs?.str("isrc")
        val art = formatArtworkUrl(
            attrs.obj("artwork")?.str("url")
                ?: catAttrs?.obj("artwork")?.str("url")
                ?: "",
        )
        val id = obj.str("id")

        return SpotifyTrackMetadata(
            spotifyId = id,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            artworkUrl = art,
            isrc = isrc,
        )
    }

    private fun resolveDeveloperToken(): String? {
        devToken?.takeIf { it.isNotBlank() }?.let { return it }
        cachedScrapedDevToken?.takeIf { it.isNotBlank() }?.let { return it }

        val homeResp = httpClient.execute(
            SpotifyHttpRequest(
                url = "https://music.apple.com/",
                method = "GET",
                headers = mapOf("User-Agent" to SpotifyPlaylistManager.DESKTOP_USER_AGENT),
            ),
        )
        if (!homeResp.ok) return null
        val directJwt = APPLE_ES256_JWT_REGEX.find(homeResp.bodyText)?.value
        if (!directJwt.isNullOrBlank()) {
            cachedScrapedDevToken = directJwt
            devToken = directJwt
            return directJwt
        }
        val scriptPath = APPLE_JS_BUNDLE_REGEX.find(homeResp.bodyText)?.groupValues?.getOrNull(1) ?: return null
        val scriptUrl = if (scriptPath.startsWith("http")) scriptPath else "https://music.apple.com$scriptPath"
        val jsResp = httpClient.execute(
            SpotifyHttpRequest(
                url = scriptUrl,
                method = "GET",
                headers = mapOf("User-Agent" to SpotifyPlaylistManager.DESKTOP_USER_AGENT),
            ),
        )
        if (!jsResp.ok) return null
        val jwt = APPLE_ES256_JWT_REGEX.find(jsResp.bodyText)?.value ?: return null
        cachedScrapedDevToken = jwt
        devToken = jwt
        return jwt
    }

    private fun ampGet(url: String, developerToken: String, includeUserToken: Boolean): SpotifyHttpResponse {
        val headers = linkedMapOf(
            "Authorization" to "Bearer $developerToken",
            "Origin" to "https://music.apple.com",
            "Referer" to "https://music.apple.com/",
            "User-Agent" to SpotifyPlaylistManager.DESKTOP_USER_AGENT,
        )
        if (includeUserToken) {
            userToken?.takeIf { it.isNotBlank() }?.let { headers["Media-User-Token"] = it }
        }
        return httpClient.execute(
            SpotifyHttpRequest(
                url = url,
                method = "GET",
                headers = headers,
            ),
        )
    }

    private fun formatArtworkUrl(raw: String): String =
        raw.replace("{w}", "500").replace("{h}", "500").replace("{f}", "jpg")

    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    companion object {
        const val AMP_API_BASE = "https://amp-api.music.apple.com"
        const val APPLE_LOGIN_URL = "https://music.apple.com/library/playlists"
        const val LIBRARY_SONGS_ID = "apple:library-songs"
        const val HEADER_APPLE_PROBE = "x-reven-apple-probe"

        private const val MAX_PAGES = 50
        private const val KEY_DEV_TOKEN = "am_dev_token"
        private const val KEY_USER_TOKEN = "am_user_token"
        private const val KEY_STOREFRONT = "am_storefront"
        private const val KEY_PROFILE_NAME = "am_profile_name"
        private const val KEY_EXPIRED = "am_expired"

        private val ALL_KEYS = listOf(KEY_DEV_TOKEN, KEY_USER_TOKEN, KEY_STOREFRONT, KEY_PROFILE_NAME, KEY_EXPIRED)

        val APPLE_PLAYER_ORIGINS = setOf("https://music.apple.com")
        val APPLE_CLEAR_ORIGINS = setOf(
            "https://music.apple.com",
            "https://idmsa.apple.com",
            "https://amp-api.music.apple.com",
        )
        val APPLE_LINK_REGEX = Regex(
            """https?://(?:beta\.)?music\.apple\.com/([a-z]{2})/(album|playlist|song)/([^/?#]+)(?:/([^/?#]+))?""",
            RegexOption.IGNORE_CASE,
        )
        private val SONG_PARAM_REGEX = Regex("""[?&]i=(\d+)""")
        private val SERIALIZED_SERVER_DATA_REGEX = Regex(
            """<script[^>]*id=["']serialized-server-data["'][^>]*>(.*?)</script>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
        )
        private val APPLE_JS_BUNDLE_REGEX = Regex("""(/assets/index[^"']+\.js)""")
        private val APPLE_ES256_JWT_REGEX = Regex(
            """eyJhbGciOiJFUzI1NiIsInR5cCI6IkpXVCIsImtpZCI6[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+""",
        )

        val APPLE_FAVORITE_NAMES = setOf(
            "favourite songs",
            "favorite songs",
            "canciones favoritas",
            "lieblingssongs",
            "morceaux préférés",
            "titres préférés",
            "brani preferiti",
            "músicas favoritas",
            "favoriete nummers",
            "favoritlåtar",
            "favorittlåter",
            "suosikkikappaleet",
            "ulubione utwory",
            "favori şarkılar",
            "любимые песни",
            "お気に入りの曲",
            "좋아하는 노래",
            "最爱的歌曲",
            "喜愛的歌曲",
            "الآغاني المفضلة",
            "الأغاني المفضلة",
            "पसंदीदा गाने",
        )
    }
}
