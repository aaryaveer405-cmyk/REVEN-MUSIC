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

import android.util.Base64
import com.example.data.local.SecureTokenStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import java.util.Locale

/**
 * Tidal account & public link importer adapted from Mochy-Music's TidalAccount & LinkImporter.
 * Captures Tidal Bearer token from `listen.tidal.com`, verifies `/v1/sessions` + JWT fallback,
 * probes country codes, fetches `My Tracks` + owned + saved playlists, paginates `/items`,
 * and resolves public links via `TIDAL_PUBLIC_TOKENS` or `application/ld+json` fallback.
 */
class TidalPlaylistManager(
    private val storage: SecureTokenStorage,
    private val httpClient: SpotifyHttpClient,
) {
    constructor(
        storage: SecureTokenStorage,
        okHttpClient: OkHttpClient,
    ) : this(storage, OkHttpSpotifyHttpClient(okHttpClient))

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val _sessionState = MutableStateFlow(buildInitialState())
    val sessionState: StateFlow<SpotifySessionState> = _sessionState.asStateFlow()

    private var accessToken: String?
        get() = storage.getString(KEY_ACCESS_TOKEN)
        set(value) = storage.putString(KEY_ACCESS_TOKEN, value)

    private var userId: String?
        get() = storage.getString(KEY_USER_ID)
        set(value) = storage.putString(KEY_USER_ID, value)

    private var countryCode: String?
        get() = storage.getString(KEY_COUNTRY)
        set(value) = storage.putString(KEY_COUNTRY, value)

    private fun buildInitialState(): SpotifySessionState {
        val hasCreds = !accessToken.isNullOrBlank()
        val expired = storage.getString(KEY_EXPIRED)
        return SpotifySessionState(
            isSignedIn = hasCreds && expired == null,
            isExpired = expired != null,
            displayName = storage.getString(KEY_PROFILE_NAME),
            handle = storage.getString(KEY_PROFILE_HANDLE),
            region = storage.getString(KEY_COUNTRY)?.uppercase(Locale.US),
            accountLabel = storage.getString(KEY_PROFILE_HANDLE) ?: storage.getString(KEY_PROFILE_NAME),
            errorMessage = expired,
        )
    }

    fun hasConfirmedSession(): Boolean = !accessToken.isNullOrBlank()

    fun onCaptureHeader(name: String, value: String, url: String = ""): Boolean {
        if (!name.trim().equals("authorization", ignoreCase = true)) return false
        val trimmed = value.trim()
        if (!trimmed.startsWith("Bearer ", ignoreCase = true)) return false
        val token = trimmed.substring(7).trim()
        if (token.length < 24) return false

        // Reject public/non-user client tokens (Mochy checks JWT claims uid/sub)
        val claims = decodeJwtPayload(token)
        if (claims != null) {
            val hasUserClaim = !claims.str("uid").isNullOrBlank() ||
                !claims.str("sub").isNullOrBlank() ||
                claims["uid"] != null
            if (!hasUserClaim) return false
            claims.str("uid")?.takeIf { it.isNotBlank() }?.let { userId = it }
            claims.str("cc")?.takeIf { it.isNotBlank() }?.let { countryCode = it.uppercase(Locale.US) }
        }

        accessToken = token
        storage.putString(KEY_EXPIRED, null)
        return true
    }

    fun clearError() {
        _sessionState.update { it.copy(errorMessage = null) }
    }

    fun disconnect() {
        storage.removeKeys(*ALL_KEYS.toTypedArray())
        _sessionState.value = SpotifySessionState()
    }

    suspend fun verifyAndLoadPlaylists(): SpotifySessionState = withContext(Dispatchers.IO) {
        val tok = accessToken
        if (tok.isNullOrBlank()) {
            val next = SpotifySessionState(
                isSignedIn = false,
                errorMessage = "Please sign in on listen.tidal.com to connect your Tidal account.",
            )
            _sessionState.value = next
            return@withContext next
        }

        _sessionState.update { it.copy(isLoading = true, errorMessage = null) }

        val sessResp = tidalGet("$API_BASE/v1/sessions", tok)
        if (sessResp.code == 401 || sessResp.code == 403) {
            storage.putString(KEY_EXPIRED, "Tidal session expired (HTTP ${sessResp.code}). Please reconnect.")
            val expired = SpotifySessionState(
                isSignedIn = false,
                isExpired = true,
                isLoading = false,
                errorMessage = "Tidal session expired. Please sign in again.",
            )
            _sessionState.value = expired
            return@withContext expired
        }

        if (sessResp.ok) {
            val obj = runCatching { json.parseToJsonElement(sessResp.bodyText) as? JsonObject }.getOrNull()
            obj?.str("userId")?.takeIf { it.isNotBlank() }?.let { userId = it }
            obj?.str("countryCode")?.takeIf { it.isNotBlank() }?.let { countryCode = it.uppercase(Locale.US) }
            val userObj = obj?.obj("user")
            val firstName = userObj?.str("firstName")?.trim().orEmpty()
            val username = userObj?.str("username")?.trim().orEmpty()
            val display = firstName.ifBlank { username }.ifBlank { "Tidal User" }
            storage.putString(KEY_PROFILE_NAME, display)
            if (username.isNotBlank()) storage.putString(KEY_PROFILE_HANDLE, username)
        }

        val playlists = fetchPlaylistsInternal()
        val state = SpotifySessionState(
            isSignedIn = true,
            isLoading = false,
            isExpired = false,
            displayName = storage.getString(KEY_PROFILE_NAME) ?: "Tidal",
            handle = storage.getString(KEY_PROFILE_HANDLE),
            region = (countryCode ?: "US").uppercase(Locale.US),
            accountLabel = storage.getString(KEY_PROFILE_NAME) ?: "Tidal",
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
        val tok = accessToken ?: return emptyList()
        val uid = userId ?: return emptyList()
        val cc = (countryCode ?: "US").uppercase(Locale.US)

        val result = LinkedHashMap<String, SpotifyPlaylistSummary>()
        val favResp = tidalGet("$API_BASE/v1/users/$uid/favorites/tracks?countryCode=$cc&limit=1", tok)
        val favTotal = if (favResp.ok) {
            (runCatching { json.parseToJsonElement(favResp.bodyText) as? JsonObject }.getOrNull()
                ?.get("totalNumberOfItems") as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 0
        } else {
            0
        }

        result[FAVORITES_ID] = SpotifyPlaylistSummary(
            id = FAVORITES_ID,
            name = "My Tracks",
            ownerName = storage.getString(KEY_PROFILE_NAME) ?: "Tidal",
            trackCount = favTotal,
            isLikedCollection = true,
        )

        var offset = 0
        var page = 0
        while (page < MAX_PAGES) {
            val url = "$API_BASE/v1/users/$uid/playlistsAndFavoritePlaylists?countryCode=$cc&limit=50&offset=$offset"
            val resp = tidalGet(url, tok)
            if (!resp.ok) break
            val root = runCatching { json.parseToJsonElement(resp.bodyText) as? JsonObject }.getOrNull() ?: break
            val items = root["items"] as? JsonArray ?: break
            if (items.isEmpty()) break

            items.forEach { el ->
                val wrapper = el as? JsonObject ?: return@forEach
                val pl = wrapper.obj("playlist") ?: wrapper
                val uuid = pl.str("uuid")?.trim().orEmpty()
                val title = pl.str("title")?.trim().orEmpty()
                if (uuid.isNotBlank() && title.isNotBlank()) {
                    val count = (pl["numberOfTracks"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 0
                    val artId = pl.str("squareImage") ?: pl.str("image")
                    val artUrl = formatTidalImageUrl(artId)
                    result.putIfAbsent(
                        uuid,
                        SpotifyPlaylistSummary(
                            id = uuid,
                            name = title,
                            ownerName = storage.getString(KEY_PROFILE_NAME) ?: "Tidal",
                            trackCount = count,
                            artworkUrl = artUrl,
                            shareUrl = "https://listen.tidal.com/playlist/$uuid",
                        ),
                    )
                }
            }
            if (items.size < 50) break
            offset += 50
            page++
        }

        return result.values.toList()
    }

    suspend fun fetchPlaylistTracks(playlist: SpotifyPlaylistSummary): List<SpotifyTrackMetadata> =
        withContext(Dispatchers.IO) {
            fetchPlaylistTracksInternal(playlist)
        }

    internal fun fetchPlaylistTracksInternal(playlist: SpotifyPlaylistSummary): List<SpotifyTrackMetadata> {
        val tok = accessToken ?: return emptyList()
        val uid = userId
        val cc = (countryCode ?: "US").uppercase(Locale.US)
        val tracks = mutableListOf<SpotifyTrackMetadata>()

        var offset = 0
        var page = 0
        while (page < MAX_PAGES) {
            val url = if (playlist.isLikedCollection || playlist.id == FAVORITES_ID) {
                if (uid.isNullOrBlank()) break
                "$API_BASE/v1/users/$uid/favorites/tracks?countryCode=$cc&limit=100&offset=$offset"
            } else {
                "$API_BASE/v1/playlists/${playlist.id}/items?countryCode=$cc&limit=100&offset=$offset"
            }
            val resp = tidalGet(url, tok)
            if (!resp.ok) break
            val root = runCatching { json.parseToJsonElement(resp.bodyText) as? JsonObject }.getOrNull() ?: break
            val items = root["items"] as? JsonArray ?: break
            if (items.isEmpty()) break

            items.forEach { el ->
                val wrapper = el as? JsonObject ?: return@forEach
                val node = wrapper.obj("item") ?: wrapper
                parseTidalTrackNode(node, fallbackAlbum = "")?.let { tracks += it }
            }
            val total = (root["totalNumberOfItems"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 0
            offset += items.size
            if (items.size < 100 || (total > 0 && offset >= total)) break
            page++
        }
        return tracks
    }

    suspend fun resolvePublicLink(rawUrl: String): ResolvedSpotifyLink? = withContext(Dispatchers.IO) {
        val trimmed = rawUrl.trim()
        val match = TIDAL_LINK_REGEX.find(trimmed)
        if (match != null) {
            val kind = match.groupValues[1].lowercase(Locale.US)
            val id = match.groupValues[2]
            val cc = (countryCode ?: "US").uppercase(Locale.US)
            val token = accessToken ?: TIDAL_PUBLIC_TOKENS.first()

            val apiResp = when (kind) {
                "playlist" -> tidalPublicGet("$API_BASE/v1/playlists/$id/items?countryCode=$cc&limit=100", token)
                "album" -> tidalPublicGet("$API_BASE/v1/albums/$id/items?countryCode=$cc&limit=100", token)
                "track" -> tidalPublicGet("$API_BASE/v1/tracks/$id?countryCode=$cc", token)
                else -> SpotifyHttpResponse(404, "")
            }

            if (apiResp.ok) {
                val root = runCatching { json.parseToJsonElement(apiResp.bodyText) as? JsonObject }.getOrNull()
                if (root != null) {
                    if (kind == "track") {
                        val tr = parseTidalTrackNode(root, fallbackAlbum = "")
                        if (tr != null) {
                            return@withContext ResolvedSpotifyLink(
                                kind = "track",
                                id = id,
                                name = tr.title,
                                ownerName = tr.artist,
                                artworkUrl = tr.artworkUrl,
                                shareUrl = trimmed,
                                tracks = listOf(tr),
                            )
                        }
                    } else {
                        val tracks = (root["items"] as? JsonArray).orEmpty().mapNotNull { el ->
                            val wrapper = el as? JsonObject ?: return@mapNotNull null
                            val node = wrapper.obj("item") ?: wrapper
                            parseTidalTrackNode(node, fallbackAlbum = "")
                        }
                        if (tracks.isNotEmpty()) {
                            return@withContext ResolvedSpotifyLink(
                                kind = kind,
                                id = id,
                                name = "Tidal ${kind.replaceFirstChar { it.uppercase() }}",
                                artworkUrl = tracks.firstOrNull()?.artworkUrl.orEmpty(),
                                shareUrl = trimmed,
                                tracks = tracks,
                            )
                        }
                    }
                }
            }
        }

        // Fallback: scrape `application/ld+json` MusicPlaylist/MusicAlbum from browse page
        val browseUrl = trimmed.replace("listen.tidal.com/", "tidal.com/browse/")
        val htmlResp = httpClient.execute(
            SpotifyHttpRequest(
                url = browseUrl,
                method = "GET",
                headers = mapOf("User-Agent" to SpotifyPlaylistManager.DESKTOP_USER_AGENT),
            ),
        )
        if (htmlResp.ok) {
            return@withContext parseLdJsonHtml(htmlResp.bodyText, trimmed)
        }
        null
    }

    private fun parseLdJsonHtml(html: String, shareUrl: String): ResolvedSpotifyLink? {
        val matches = LD_JSON_REGEX.findAll(html)
        for (m in matches) {
            val raw = m.groupValues[1].trim()
            val root = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: continue
            val name = root.str("name")?.trim().orEmpty().ifBlank { "Tidal Playlist" }
            val tracksArr = root["track"] as? JsonArray ?: continue
            val parsed = tracksArr.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val title = obj.str("name")?.trim().orEmpty()
                val artist = obj.obj("byArtist")?.str("name")?.trim()
                    ?: (obj["byArtist"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.str("name") }?.joinToString(", ")
                    ?: ""
                if (title.isBlank() || artist.isBlank()) return@mapNotNull null
                val durMs = parseIsoDurationMs(obj.str("duration").orEmpty())
                SpotifyTrackMetadata(
                    title = title,
                    artist = artist,
                    durationMs = durMs,
                    artworkUrl = obj.str("image").orEmpty(),
                )
            }
            if (parsed.isNotEmpty()) {
                return ResolvedSpotifyLink(
                    kind = "playlist",
                    id = shareUrl.substringAfterLast('/'),
                    name = name,
                    artworkUrl = parsed.firstOrNull()?.artworkUrl.orEmpty(),
                    shareUrl = shareUrl,
                    tracks = parsed,
                )
            }
        }
        return null
    }

    private fun parseTidalTrackNode(obj: JsonObject, fallbackAlbum: String): SpotifyTrackMetadata? {
        val title = obj.str("title")?.trim() ?: return null
        val artists = (obj["artists"] as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonObject)?.str("name")?.trim() }
            .filter { it.isNotBlank() }
        val artist = artists.joinToString(", ")
            .ifBlank { obj.obj("artist")?.str("name")?.trim().orEmpty() }
        if (title.isBlank() || artist.isBlank()) return null

        val albumObj = obj.obj("album")
        val album = albumObj?.str("title")?.trim().orEmpty().ifBlank { fallbackAlbum }
        val durSec = (obj["duration"] as? JsonPrimitive)?.longOrNull ?: 0L
        val artUrl = formatTidalImageUrl(albumObj?.str("cover"))

        return SpotifyTrackMetadata(
            spotifyId = (obj["id"] as? JsonPrimitive)?.contentOrNull,
            title = title,
            artist = artist,
            album = album,
            durationMs = durSec * 1000L,
            artworkUrl = artUrl,
            isrc = obj.str("isrc"),
        )
    }

    private fun tidalGet(url: String, bearerToken: String): SpotifyHttpResponse {
        return httpClient.execute(
            SpotifyHttpRequest(
                url = url,
                method = "GET",
                headers = mapOf(
                    "Authorization" to "Bearer $bearerToken",
                    "Origin" to "https://listen.tidal.com",
                    "Referer" to "https://listen.tidal.com/",
                    "User-Agent" to SpotifyPlaylistManager.DESKTOP_USER_AGENT,
                ),
            ),
        )
    }

    private fun tidalPublicGet(url: String, token: String): SpotifyHttpResponse {
        return httpClient.execute(
            SpotifyHttpRequest(
                url = url,
                method = "GET",
                headers = mapOf(
                    "x-tidal-token" to token,
                    "Authorization" to "Bearer $token",
                    "User-Agent" to SpotifyPlaylistManager.DESKTOP_USER_AGENT,
                ),
            ),
        )
    }

    private fun decodeJwtPayload(jwt: String): JsonObject? {
        val parts = jwt.split('.')
        if (parts.size < 2) return null
        val decoded = runCatching {
            String(Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8)
        }.getOrNull() ?: return null
        return runCatching { json.parseToJsonElement(decoded) as? JsonObject }.getOrNull()
    }

    private fun formatTidalImageUrl(rawId: String?): String {
        val clean = rawId?.trim().orEmpty()
        if (clean.isBlank()) return ""
        if (clean.startsWith("http")) return clean
        return "https://resources.tidal.com/images/${clean.replace('-', '/')}/640x640.jpg"
    }

    private fun parseIsoDurationMs(iso: String): Long {
        val m = ISO_DURATION_REGEX.find(iso) ?: return 0L
        val mins = m.groupValues[1].toLongOrNull() ?: 0L
        val secs = m.groupValues[2].toLongOrNull() ?: 0L
        return (mins * 60L + secs) * 1000L
    }

    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    companion object {
        const val API_BASE = "https://api.tidal.com"
        const val TIDAL_LOGIN_URL = "https://listen.tidal.com/"
        const val FAVORITES_ID = "tidal:favorites"

        private const val MAX_PAGES = 40
        private const val KEY_ACCESS_TOKEN = "tidal_access_token"
        private const val KEY_USER_ID = "tidal_user_id"
        private const val KEY_COUNTRY = "tidal_country_code"
        private const val KEY_PROFILE_NAME = "tidal_profile_name"
        private const val KEY_PROFILE_HANDLE = "tidal_profile_handle"
        private const val KEY_EXPIRED = "tidal_expired"

        private val ALL_KEYS = listOf(
            KEY_ACCESS_TOKEN,
            KEY_USER_ID,
            KEY_COUNTRY,
            KEY_PROFILE_NAME,
            KEY_PROFILE_HANDLE,
            KEY_EXPIRED,
        )

        val TIDAL_CLEAR_ORIGINS = setOf(
            "https://listen.tidal.com",
            "https://login.tidal.com",
            "https://auth.tidal.com",
            "https://api.tidal.com",
        )

        private val TIDAL_PUBLIC_TOKENS = listOf(
            "CzET4vdadNUFQ5JU",
            "49YxDN9g2aFV66Bc",
        )

        private val TIDAL_LINK_REGEX = Regex(
            """https?://(?:listen\.)?tidal\.com/(?:browse/)?(playlist|album|track)/([A-Za-z0-9-]+)""",
            RegexOption.IGNORE_CASE,
        )
        private val LD_JSON_REGEX = Regex(
            """<script[^>]*type=["']application/ld\+json["'][^>]*>(.*?)</script>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
        )
        private val ISO_DURATION_REGEX = Regex("""PT(?:(\d+)M)?(?:(\d+)S)?""")
    }
}
