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

import android.net.Uri
import android.util.Base64
import com.example.BuildConfig
import com.example.data.local.SecureTokenStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class SpotifyHttpRequest(
    val url: String,
    val method: String = "GET",
    val headers: Map<String, String> = emptyMap(),
    val body: ByteArray? = null,
    val contentType: String = "application/json",
)

data class SpotifyHttpResponse(
    val code: Int,
    val bodyText: String,
) {
    val ok: Boolean get() = code in 200..299
}

fun interface SpotifyHttpClient {
    fun execute(request: SpotifyHttpRequest): SpotifyHttpResponse
}

class OkHttpSpotifyHttpClient(
    private val okHttpClient: OkHttpClient,
) : SpotifyHttpClient {
    override fun execute(request: SpotifyHttpRequest): SpotifyHttpResponse {
        val builder = Request.Builder().url(request.url)
        request.headers.forEach { (k, v) -> builder.header(k, v) }
        if (request.method.equals("POST", ignoreCase = true)) {
            val reqBody = (request.body ?: ByteArray(0)).toRequestBody(request.contentType.toMediaType())
            builder.post(reqBody)
        } else {
            builder.get()
        }
        return runCatching {
            okHttpClient.newCall(builder.build()).execute().use { resp ->
                SpotifyHttpResponse(
                    code = resp.code,
                    bodyText = resp.body?.string().orEmpty(),
                )
            }
        }.getOrElse {
            SpotifyHttpResponse(code = 599, bodyText = "")
        }
    }
}

/**
 * Manages Spotify web-player session capture (without developer API keys),
 * encrypted persistence, Pathfinder GraphQL & Web API multi-page playlist fetching,
 * multi-market link resolution, and public embed fallbacks.
 */
class SpotifyPlaylistManager(
    private val storage: SecureTokenStorage,
    private val httpClient: SpotifyHttpClient,
) {
    constructor(
        storage: SecureTokenStorage,
        okHttpClient: OkHttpClient,
    ) : this(storage, OkHttpSpotifyHttpClient(okHttpClient))

    @Serializable
    internal data class SavedQuery(
        val name: String,
        val hash: String,
        val url: String = "https://api-partner.spotify.com/pathfinder/v2/query",
        val post: Boolean = true,
        val guessed: Boolean = false,
    )

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val pathfinderQueries = ConcurrentHashMap<String, SavedQuery>()
    private val anonymousTokens = Collections.synchronizedSet(mutableSetOf<String>())

    @Volatile private var cachedAnonToken: String? = null
    @Volatile private var cachedAnonExpiryMs: Long = 0L

    private val _sessionState = MutableStateFlow(buildInitialSessionState())
    val sessionState: StateFlow<SpotifySessionState> = _sessionState.asStateFlow()

    init {
        loadSavedQueries()
    }

    private var accessToken: String?
        get() = storage.getString(KEY_ACCESS_TOKEN)
        set(value) = storage.putString(KEY_ACCESS_TOKEN, value)

    private var spDc: String?
        get() = storage.getString(KEY_SP_DC)
        set(value) = storage.putString(KEY_SP_DC, value)

    private var clientToken: String?
        get() = storage.getString(KEY_CLIENT_TOKEN)
        set(value) = storage.putString(KEY_CLIENT_TOKEN, value)

    private var clientId: String?
        get() = storage.getString(KEY_CLIENT_ID)
        set(value) = storage.putString(KEY_CLIENT_ID, value)

    private var clientVersion: String?
        get() = storage.getString(KEY_CLIENT_VERSION)
        set(value) = storage.putString(KEY_CLIENT_VERSION, value)

    private var appPlatform: String?
        get() = storage.getString(KEY_APP_PLATFORM)
        set(value) = storage.putString(KEY_APP_PLATFORM, value)

    private var appVersion: String?
        get() = storage.getString(KEY_APP_VERSION)
        set(value) = storage.putString(KEY_APP_VERSION, value)

    private var refreshToken: String?
        get() = storage.getString(KEY_REFRESH_TOKEN)
        set(value) = storage.putString(KEY_REFRESH_TOKEN, value)

    private var tokenExpiresAtMs: Long
        get() = storage.getString(KEY_TOKEN_EXPIRES_AT)?.toLongOrNull() ?: 0L
        set(value) = storage.putString(KEY_TOKEN_EXPIRES_AT, if (value > 0L) value.toString() else null)

    private var oauthClientId: String?
        get() = storage.getString(KEY_OAUTH_CLIENT_ID)
        set(value) = storage.putString(KEY_OAUTH_CLIENT_ID, value)

    private var pendingOAuthState: String?
        get() = storage.getString(KEY_PENDING_STATE)
        set(value) = storage.putString(KEY_PENDING_STATE, value)

    private var pendingCodeVerifier: String?
        get() = storage.getString(KEY_PENDING_VERIFIER)
        set(value) = storage.putString(KEY_PENDING_VERIFIER, value)

    private var tokenVerified: Boolean
        get() = storage.getString(KEY_TOKEN_VERIFIED) == "1"
        set(value) = storage.putString(KEY_TOKEN_VERIFIED, if (value) "1" else null)

    private fun buildInitialSessionState(): SpotifySessionState {
        val hasCreds = !accessToken.isNullOrBlank() || !spDc.isNullOrBlank() || !refreshToken.isNullOrBlank()
        val expiredMsg = storage.getString(KEY_EXPIRED)
        val isSignedIn = hasCreds && (tokenVerified || !spDc.isNullOrBlank() || !refreshToken.isNullOrBlank()) && expiredMsg == null
        return SpotifySessionState(
            isSignedIn = isSignedIn,
            isExpired = expiredMsg != null,
            displayName = storage.getString(KEY_PROFILE_NAME),
            handle = storage.getString(KEY_PROFILE_HANDLE),
            avatarUrl = storage.getString(KEY_PROFILE_AVATAR),
            region = storage.getString(KEY_PROFILE_REGION),
            planLabel = storage.getString(KEY_PROFILE_PLAN),
            accountLabel = storage.getString(KEY_ACCOUNT_LABEL),
            errorMessage = expiredMsg,
        )
    }

    /**
     * Captures authentication tokens, client headers, and Pathfinder query hashes from the
     * in-app Spotify WebView. Returns true when a verified non-anonymous user session is ready.
     */
    fun onCaptureHeader(name: String, value: String, url: String = ""): Boolean {
        val trimmed = value.trim()
        when (name.trim().lowercase(Locale.US)) {
            "authorization" -> {
                if (!trimmed.startsWith("Bearer ", ignoreCase = true)) return false
                val token = trimmed.substring(7).trim()
                if (token.length < 20 || token in anonymousTokens) return false
                accessToken = token
                storage.putString(KEY_EXPIRED, null)
            }
            "client-token" -> if (trimmed.isNotBlank()) clientToken = trimmed
            "app-platform" -> if (trimmed.isNotBlank()) appPlatform = trimmed
            "spotify-app-version" -> if (trimmed.isNotBlank()) appVersion = trimmed
            HEADER_SPOTIFY_COOKIE -> {
                if (trimmed.length >= 16) {
                    spDc = trimmed
                    storage.putString(KEY_EXPIRED, null)
                    if (!accessToken.isNullOrBlank()) tokenVerified = true
                }
            }
            HEADER_SPOTIFY_TOKEN -> {
                val obj = parseObj(trimmed) ?: return false
                obj.str("clientId")?.takeIf { it.isNotBlank() }?.let { clientId = it }
                obj.str("clientVersion")?.takeIf { it.isNotBlank() }?.let { clientVersion = it }
                val tok = obj.str("token")?.trim()?.takeIf { it.length >= 20 }
                val anon = (obj["anonymous"] as? JsonPrimitive)?.booleanOrNull
                if (tok != null) {
                    if (anon == true) {
                        anonymousTokens += tok
                        if (accessToken == tok) accessToken = null
                        return false
                    }
                    anonymousTokens.remove(tok)
                    accessToken = tok
                    storage.putString(KEY_EXPIRED, null)
                    if (anon == false) tokenVerified = true
                }
            }
            HEADER_WEB_PLAYER_QUERY -> {
                val obj = parseObj(trimmed) ?: return false
                val qName = obj.str("name") ?: return false
                val hash = obj.str("hash") ?: return false
                val qUrl = obj.str("url")?.takeIf { it.startsWith("https://") }
                    ?: "https://api-partner.spotify.com/pathfinder/v2/query"
                val post = (obj["post"] as? JsonPrimitive)?.booleanOrNull ?: true
                val guessed = (obj["guessed"] as? JsonPrimitive)?.booleanOrNull ?: false
                val existing = pathfinderQueries[qName]
                if (existing == null || (existing.guessed && !guessed)) {
                    pathfinderQueries[qName] = SavedQuery(qName, hash, qUrl, post, guessed)
                    persistSavedQueries()
                }
            }
        }
        return (tokenVerified && !accessToken.isNullOrBlank()) || (!spDc.isNullOrBlank() && !accessToken.isNullOrBlank())
    }

    /** Extracts `sp_dc` from a semicolon-delimited WebView CookieManager string. */
    fun updateSpDcFromCookieString(cookieString: String?): Boolean {
        if (cookieString.isNullOrBlank()) return false
        val rawSpDc = cookieString.split(';')
            .map { it.trim() }
            .firstOrNull { it.startsWith("sp_dc=", ignoreCase = true) }
            ?.substringAfter('=')
            ?.trim()
            ?.takeIf { it.length >= 16 }
            ?: return false
        return onCaptureHeader(HEADER_SPOTIFY_COOKIE, rawSpDc, "https://open.spotify.com/")
    }

    fun hasConfirmedSession(): Boolean =
        (tokenVerified && !accessToken.isNullOrBlank()) || !spDc.isNullOrBlank() || !refreshToken.isNullOrBlank()

    fun isSignedIn(): Boolean = _sessionState.value.isSignedIn

    fun clearError() {
        _sessionState.update { it.copy(errorMessage = null, statusMessage = null) }
    }

    fun setConnectingStatus(message: String = "Connecting to Spotify...") {
        _sessionState.update { it.copy(isLoading = true, statusMessage = message, errorMessage = null) }
    }

    fun onSignInCancelled(reason: String = "Spotify sign-in was cancelled.") {
        pendingOAuthState = null
        pendingCodeVerifier = null
        _sessionState.update { cur ->
            if (cur.isSignedIn) {
                cur.copy(isLoading = false, statusMessage = null)
            } else {
                cur.copy(isLoading = false, statusMessage = reason, errorMessage = null)
            }
        }
    }

    fun onAuthFailure(message: String) {
        pendingOAuthState = null
        pendingCodeVerifier = null
        _sessionState.update { it.copy(isLoading = false, statusMessage = null, errorMessage = message) }
    }

    fun beginPkceAuth(clientId: String = BuildConfig.SPOTIFY_CLIENT_ID): Uri {
        val verifier = SpotifyOAuthPkce.generateCodeVerifier()
        val state = SpotifyOAuthPkce.generateState()
        val challenge = SpotifyOAuthPkce.computeCodeChallenge(verifier)
        pendingOAuthState = state
        pendingCodeVerifier = verifier
        oauthClientId = clientId.trim()
        _sessionState.update {
            it.copy(
                isLoading = true,
                statusMessage = "Waiting for authorization...",
                errorMessage = null,
            )
        }
        return SpotifyOAuthPkce.buildAuthorizeUri(
            clientId = clientId,
            state = state,
            codeChallenge = challenge,
        )
    }

    suspend fun completePkceCallback(
        uri: Uri?,
        clientId: String = oauthClientId ?: BuildConfig.SPOTIFY_CLIENT_ID,
    ): SpotifySessionState = withContext(Dispatchers.IO) {
        val expectedState = pendingOAuthState
        val verifier = pendingCodeVerifier
        pendingOAuthState = null
        pendingCodeVerifier = null

        when (val callback = SpotifyOAuthPkce.parseCallbackUri(uri, expectedState)) {
            is SpotifyOAuthPkce.CallbackResult.Cancelled -> {
                val cancelled = _sessionState.value.copy(
                    isLoading = false,
                    statusMessage = callback.reason,
                    errorMessage = null,
                )
                _sessionState.value = cancelled
                return@withContext cancelled
            }
            is SpotifyOAuthPkce.CallbackResult.Failed -> {
                val failed = _sessionState.value.copy(
                    isLoading = false,
                    statusMessage = null,
                    errorMessage = callback.message,
                )
                _sessionState.value = failed
                return@withContext failed
            }
            is SpotifyOAuthPkce.CallbackResult.Code -> {
                if (verifier.isNullOrBlank()) {
                    val failed = _sessionState.value.copy(
                        isLoading = false,
                        statusMessage = null,
                        errorMessage = "Authentication failed (session expired). Please try again.",
                    )
                    _sessionState.value = failed
                    return@withContext failed
                }
                _sessionState.update {
                    it.copy(
                        isLoading = true,
                        statusMessage = "Connecting to Spotify...",
                        errorMessage = null,
                    )
                }
                val tokenResult = SpotifyOAuthPkce.exchangeCodeForTokens(
                    clientId = clientId,
                    code = callback.code,
                    codeVerifier = verifier,
                    httpClient = httpClient,
                )
                tokenResult.onFailure { err ->
                    val failed = _sessionState.value.copy(
                        isLoading = false,
                        statusMessage = null,
                        errorMessage = err.message ?: "Authentication failed.",
                    )
                    _sessionState.value = failed
                    return@withContext failed
                }
                val tokens = tokenResult.getOrThrow()
                accessToken = tokens.accessToken
                tokens.refreshToken?.let { refreshToken = it }
                tokenExpiresAtMs = System.currentTimeMillis() + (tokens.expiresInSec.coerceAtLeast(60L) * 1000L)
                oauthClientId = clientId.trim()
                storage.putString(KEY_EXPIRED, null)
                tokenVerified = true
                return@withContext verifyAndLoadPlaylists()
            }
        }
    }

    suspend fun verifyAndLoadPlaylists(): SpotifySessionState = withContext(Dispatchers.IO) {
        _sessionState.update {
            it.copy(
                isLoading = true,
                statusMessage = "Loading your playlists...",
                errorMessage = null,
            )
        }
        val verifiedState = verifyAccountInternal()
        if (!verifiedState.isSignedIn || verifiedState.errorMessage != null) {
            val resolved = verifiedState.copy(isLoading = false, statusMessage = null)
            _sessionState.value = resolved
            return@withContext resolved
        }
        val lists = runCatching { fetchPlaylistsInternal(limit = 500) }.getOrElse { emptyList() }
        val updated = verifiedState.copy(
            isLoading = false,
            playlists = lists,
            statusMessage = if (lists.isEmpty()) "No playlists found." else null,
            errorMessage = null,
        )
        _sessionState.value = updated
        updated
    }

    internal fun verifyAccountInternal(): SpotifySessionState {
        if (accessToken.isNullOrBlank() && spDc.isNullOrBlank() && refreshToken.isNullOrBlank()) {
            return SpotifySessionState(isSignedIn = false, isLoading = false)
        }
        ensureToken()

        val me = webApiGet("$API_BASE/me", retryRefresh = true)
        if (me != null && me.ok) {
            val obj = parseObj(me.bodyText)
            val id = obj?.str("id")
            if (!id.isNullOrBlank()) {
                val displayName = obj.str("display_name")?.takeIf { it.isNotBlank() } ?: id
                val avatar = largestImage(obj["images"] as? JsonArray)
                val region = obj.str("country")?.uppercase(Locale.US)
                val plan = obj.str("product")?.replaceFirstChar { it.uppercase() }
                saveProfile(displayName, id, avatar, region, plan)
                return SpotifySessionState(
                    isSignedIn = true,
                    isLoading = false,
                    displayName = displayName,
                    handle = id,
                    avatarUrl = avatar,
                    region = region,
                    planLabel = plan,
                    accountLabel = formatAccountLabel(displayName, region, plan),
                )
            }
        }

        val pfProfile = queryPathfinderProfile()
        if (pfProfile != null) {
            saveProfile(
                displayName = pfProfile.displayName ?: "Spotify",
                handle = pfProfile.handle,
                avatar = pfProfile.avatarUrl,
                region = pfProfile.region,
                plan = pfProfile.planLabel,
            )
            return pfProfile.copy(isSignedIn = true, isLoading = false)
        }

        val libQuery = bestLibraryQuery()
        if (libQuery != null) {
            val page = runPathfinder(libQuery, defaultLibraryVariables(offset = 0, limit = 1))
            if (page?.path("data", "me") is JsonObject) {
                val label = storage.getString(KEY_ACCOUNT_LABEL) ?: "Spotify Connected"
                storage.putString(KEY_ACCOUNT_LABEL, label)
                storage.putString(KEY_EXPIRED, null)
                tokenVerified = true
                return SpotifySessionState(
                    isSignedIn = true,
                    isLoading = false,
                    displayName = storage.getString(KEY_PROFILE_NAME) ?: "Spotify Listener",
                    handle = storage.getString(KEY_PROFILE_HANDLE),
                    avatarUrl = storage.getString(KEY_PROFILE_AVATAR),
                    region = storage.getString(KEY_PROFILE_REGION),
                    planLabel = storage.getString(KEY_PROFILE_PLAN),
                    accountLabel = label,
                )
            }
        }

        if (me?.code == 401 || me?.code == 403) {
            val msg = "Spotify signed this session out. Please sign in again."
            storage.putString(KEY_EXPIRED, msg)
            return SpotifySessionState(isSignedIn = false, isLoading = false, isExpired = true, errorMessage = msg)
        }

        if (me?.code == 599 && !tokenVerified) {
            return SpotifySessionState(
                isSignedIn = false,
                isLoading = false,
                errorMessage = "Internet connection unavailable.",
            )
        }

        if (tokenVerified && (!accessToken.isNullOrBlank() || !spDc.isNullOrBlank() || !refreshToken.isNullOrBlank())) {
            return SpotifySessionState(
                isSignedIn = true,
                isLoading = false,
                displayName = storage.getString(KEY_PROFILE_NAME) ?: "Spotify Listener",
                handle = storage.getString(KEY_PROFILE_HANDLE),
                avatarUrl = storage.getString(KEY_PROFILE_AVATAR),
                region = storage.getString(KEY_PROFILE_REGION),
                planLabel = storage.getString(KEY_PROFILE_PLAN),
                accountLabel = storage.getString(KEY_ACCOUNT_LABEL) ?: "Signed in",
                errorMessage = if (me?.code == 599) "Internet connection unavailable." else null,
            )
        }

        val msg = "Authentication failed. Please sign in with Spotify again."
        storage.putString(KEY_EXPIRED, msg)
        return SpotifySessionState(isSignedIn = false, isLoading = false, isExpired = true, errorMessage = msg)
    }

    suspend fun fetchPlaylists(limit: Int = 500): List<SpotifyPlaylistSummary> = withContext(Dispatchers.IO) {
        fetchPlaylistsInternal(limit)
    }

    internal fun fetchPlaylistsInternal(limit: Int = 500): List<SpotifyPlaylistSummary> {
        ensureToken() ?: return emptyList()
        val maxItems = limit.coerceIn(1, 500)

        // 1. Pathfinder first (works on restricted web-player tokens & includes folders flattened)
        bestLibraryQuery()?.let { query ->
            val pf = readPlaylistsViaPathfinder(query, maxItems)
            if (!pf.isNullOrEmpty()) return pf
        }

        // 2. Fallback: Spotify Web API
        val likedTotal = webApiGetJson("$API_BASE/me/tracks?limit=1")?.num("total")?.toInt() ?: 0
        val playlistsOnly = mutableListOf<SpotifyPlaylistSummary>()
        var next: String? = "$API_BASE/me/playlists?limit=50"
        var pages = 0
        while (next != null && pages++ < MAX_PAGES && playlistsOnly.size < maxItems) {
            val page = webApiGetJson(next) ?: break
            (page["items"] as? JsonArray).orEmpty().forEach { elem ->
                val p = elem as? JsonObject ?: return@forEach
                val id = p.str("id") ?: return@forEach
                val name = p.str("name") ?: "Untitled playlist"
                val owner = p.obj("owner")
                val ownerName = owner?.str("display_name") ?: owner?.str("id").orEmpty()
                val count = (p.obj("tracks") ?: p.obj("items"))?.num("total")?.toInt() ?: 0
                playlistsOnly += SpotifyPlaylistSummary(
                    id = id,
                    name = name,
                    ownerName = ownerName,
                    trackCount = count,
                    artworkUrl = largestImage(p["images"] as? JsonArray),
                    isLikedCollection = false,
                    shareUrl = p.obj("external_urls")?.str("spotify") ?: shareUrlFor("playlist", id),
                )
            }
            next = page.str("next")?.takeIf { it.startsWith(API_BASE) }
        }
        if (likedTotal <= 0 && playlistsOnly.isEmpty()) {
            return emptyList()
        }
        val result = ArrayList<SpotifyPlaylistSummary>(playlistsOnly.size + 1)
        result += SpotifyPlaylistSummary(
            id = LIKED_COLLECTION_ID,
            name = "Liked Songs",
            ownerName = "Saved Tracks",
            trackCount = likedTotal,
            isLikedCollection = true,
            shareUrl = "https://open.spotify.com/collection/tracks",
        )
        result += playlistsOnly
        return result
    }

    suspend fun fetchPlaylistTracks(playlist: SpotifyPlaylistSummary): List<SpotifyTrackMetadata> =
        withContext(Dispatchers.IO) {
            fetchPlaylistTracksInternal(playlist)
        }

    internal fun fetchPlaylistTracksInternal(playlist: SpotifyPlaylistSummary): List<SpotifyTrackMetadata> {
        ensureToken()

        // 1. Pathfinder GraphQL pagination
        val pfCandidates = if (playlist.isLikedCollection) likedQueries() else playlistQueries()
        for (query in pfCandidates) {
            val tracks = readTracksViaPathfinder(query, playlist)
            if (tracks != null && (tracks.isNotEmpty() || playlist.trackCount == 0)) {
                return tracks
            }
        }

        // 2. Spotify Web API (/tracks + 403/404 fallback to /items + multi-market)
        val webTracks = readPlaylistTracksViaWebApi(playlist)
        if (webTracks.isNotEmpty()) return webTracks

        // 3. Public Embed fallback for non-liked playlists
        if (!playlist.isLikedCollection) {
            val embed = resolveViaEmbed("playlist", playlist.id)
            if (embed != null && embed.tracks.isNotEmpty()) return embed.tracks
        }

        return emptyList()
    }

    suspend fun resolvePublicLink(url: String): ResolvedSpotifyLink? = withContext(Dispatchers.IO) {
        resolvePublicLinkInternal(url)
    }

    internal fun resolvePublicLinkInternal(url: String): ResolvedSpotifyLink? {
        val match = SPOTIFY_URL_REGEX.find(url.trim()) ?: return null
        val kind = match.groupValues[1].lowercase(Locale.US)
        val id = match.groupValues[2]

        // 1. Try signed-in / refreshed token OR anonymous Spotify web token against Web API
        val token = ensureToken() ?: fetchAnonymousWebToken()
        if (token != null) {
            val apiResult = when (kind) {
                "playlist" -> resolvePlaylistViaApi(id, token)
                "album" -> resolveAlbumViaApi(id, token)
                "track" -> resolveTrackViaApi(id, token)
                else -> null
            }
            if (apiResult != null && apiResult.tracks.isNotEmpty()) return apiResult
        }

        // 2. If signed in with Pathfinder playlist query, try Pathfinder for full pagination
        if (kind == "playlist" && !accessToken.isNullOrBlank()) {
            val stub = SpotifyPlaylistSummary(
                id = id,
                name = "Spotify playlist",
                shareUrl = shareUrlFor("playlist", id),
            )
            for (q in playlistQueries()) {
                val tracks = readTracksViaPathfinder(q, stub)
                if (!tracks.isNullOrEmpty()) {
                    val meta = resolveViaEmbed(kind, id)
                    return ResolvedSpotifyLink(
                        kind = kind,
                        id = id,
                        name = meta?.name ?: "Spotify playlist",
                        ownerName = meta?.ownerName,
                        artworkUrl = meta?.artworkUrl.orEmpty(),
                        shareUrl = shareUrlFor("playlist", id),
                        tracks = tracks,
                    )
                }
            }
        }

        // 3. Universal public embed fallback
        return resolveViaEmbed(kind, id)
    }

    fun disconnect() {
        storage.removeKeys(*ALL_STORAGE_KEYS.toTypedArray())
        anonymousTokens.clear()
        pathfinderQueries.clear()
        cachedAnonToken = null
        cachedAnonExpiryMs = 0L
        _sessionState.value = SpotifySessionState(isSignedIn = false)
    }

    private fun resolvePlaylistViaApi(id: String, token: String): ResolvedSpotifyLink? {
        val markets = candidateMarkets()
        var meta: JsonObject? = null
        var chosenMarket = "US"
        for (market in markets) {
            val res = httpGetWithToken("$API_BASE/playlists/$id?market=$market&fields=id,name,owner,images,external_urls,tracks.total", token)
            if (res.ok) {
                meta = parseObj(res.bodyText)
                chosenMarket = market
                break
            }
            if (res.code == 401) break
        }
        val name = meta?.str("name") ?: return null
        val owner = meta.obj("owner")
        val ownerName = owner?.str("display_name") ?: owner?.str("id")
        val cover = largestImage(meta["images"] as? JsonArray)

        val tracks = mutableListOf<SpotifyTrackMetadata>()
        var next: String? = "$API_BASE/playlists/$id/tracks?limit=100&market=$chosenMarket"
        var triedItems = false
        var pages = 0
        while (next != null && pages++ < MAX_PAGES) {
            val res = httpGetWithToken(next, token)
            if ((res.code == 403 || res.code == 404) && !triedItems) {
                triedItems = true
                next = "$API_BASE/playlists/$id/items?limit=100&market=$chosenMarket"
                continue
            }
            if (!res.ok) break
            triedItems = true
            val page = parseObj(res.bodyText) ?: break
            (page["items"] as? JsonArray).orEmpty().forEach { elem ->
                val entry = elem as? JsonObject ?: return@forEach
                val tObj = entry.obj("track") ?: entry.obj("item") ?: return@forEach
                parseWebApiTrack(tObj, addedAtMs = parseIsoMs(entry.str("added_at")))?.let { tracks += it }
            }
            next = page.str("next")?.takeIf { it.startsWith(API_BASE) }
        }
        if (tracks.isEmpty()) return null
        return ResolvedSpotifyLink(
            kind = "playlist",
            id = id,
            name = name,
            ownerName = ownerName,
            artworkUrl = cover,
            shareUrl = shareUrlFor("playlist", id),
            tracks = tracks,
        )
    }

    private fun resolveAlbumViaApi(id: String, token: String): ResolvedSpotifyLink? {
        for (market in candidateMarkets()) {
            val res = httpGetWithToken("$API_BASE/albums/$id?market=$market", token)
            if (!res.ok) {
                if (res.code == 401) break
                continue
            }
            val album = parseObj(res.bodyText) ?: continue
            val name = album.str("name") ?: continue
            val cover = largestImage(album["images"] as? JsonArray)
            val artist = (album["artists"] as? JsonArray).orEmpty()
                .mapNotNull { (it as? JsonObject)?.str("name") }
                .joinToString(", ")
            val tracks = mutableListOf<SpotifyTrackMetadata>()
            val firstTracks = album.obj("tracks")
            (firstTracks?.get("items") as? JsonArray).orEmpty().forEach { elem ->
                val tObj = elem as? JsonObject ?: return@forEach
                parseWebApiTrack(tObj, fallbackAlbum = name, fallbackCover = cover)?.let { tracks += it }
            }
            var next = firstTracks?.str("next")?.takeIf { it.startsWith(API_BASE) }
            var pages = 0
            while (next != null && pages++ < 40) {
                val pRes = httpGetWithToken(next, token)
                if (!pRes.ok) break
                val page = parseObj(pRes.bodyText) ?: break
                (page["items"] as? JsonArray).orEmpty().forEach { elem ->
                    val tObj = elem as? JsonObject ?: return@forEach
                    parseWebApiTrack(tObj, fallbackAlbum = name, fallbackCover = cover)?.let { tracks += it }
                }
                next = page.str("next")?.takeIf { it.startsWith(API_BASE) }
            }
            if (tracks.isNotEmpty()) {
                return ResolvedSpotifyLink(
                    kind = "album",
                    id = id,
                    name = name,
                    ownerName = artist.ifBlank { null },
                    artworkUrl = cover,
                    shareUrl = shareUrlFor("album", id),
                    tracks = tracks,
                )
            }
        }
        return null
    }

    private fun resolveTrackViaApi(id: String, token: String): ResolvedSpotifyLink? {
        for (market in candidateMarkets()) {
            val res = httpGetWithToken("$API_BASE/tracks/$id?market=$market", token)
            if (!res.ok) {
                if (res.code == 401) break
                continue
            }
            val obj = parseObj(res.bodyText) ?: continue
            val track = parseWebApiTrack(obj) ?: continue
            return ResolvedSpotifyLink(
                kind = "track",
                id = id,
                name = track.title,
                ownerName = track.artist.ifBlank { null },
                artworkUrl = track.artworkUrl,
                shareUrl = shareUrlFor("track", id),
                tracks = listOf(track),
            )
        }
        return null
    }

    internal fun resolveViaEmbed(kind: String, id: String): ResolvedSpotifyLink? {
        val resp = runCatching {
            httpClient.execute(
                SpotifyHttpRequest(
                    url = "https://open.spotify.com/embed/$kind/$id",
                    headers = mapOf(
                        "User-Agent" to DESKTOP_USER_AGENT,
                        "Accept-Language" to "en-US,en;q=0.9",
                    ),
                ),
            )
        }.getOrNull() ?: return null
        if (!resp.ok) return null
        return parseEmbedHtml(resp.bodyText, kind, id)
    }

    internal fun parseEmbedHtml(html: String, kind: String, id: String): ResolvedSpotifyLink? {
        val entity = extractNextDataEntity(html) ?: extractInitialStateEntity(html) ?: return null
        val name = entity.str("name") ?: entity.str("title") ?: "Spotify $kind"
        val cover = largestImage(entity.path("coverArt", "sources") as? JsonArray)
            .ifBlank { largestImage(entity.path("visualIdentity", "image") as? JsonArray) }
        val owner = entity.str("subtitle")?.replace('\u00A0', ' ')

        if (kind == "track") {
            val artist = (entity["artists"] as? JsonArray).orEmpty()
                .mapNotNull { (it as? JsonObject)?.str("name") }
                .joinToString(", ")
                .ifBlank { owner.orEmpty() }
            val track = SpotifyTrackMetadata(
                spotifyId = id,
                title = name,
                artist = artist,
                durationMs = entity.num("duration") ?: 0L,
                artworkUrl = cover,
            )
            return ResolvedSpotifyLink(
                kind = "track",
                id = id,
                name = name,
                ownerName = artist.ifBlank { null },
                artworkUrl = cover,
                shareUrl = shareUrlFor("track", id),
                tracks = listOf(track),
            )
        }

        val albumName = if (kind == "album") name else ""
        val tracks = (entity["trackList"] as? JsonArray).orEmpty().mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val title = obj.str("title") ?: return@mapNotNull null
            val uri = obj.str("uri")
            val trackId = uri?.removePrefix("spotify:track:")?.takeIf { uri.startsWith("spotify:track:") }
            SpotifyTrackMetadata(
                spotifyId = trackId,
                title = title,
                artist = obj.str("subtitle").orEmpty().replace('\u00A0', ' '),
                album = albumName,
                durationMs = obj.num("duration") ?: 0L,
                artworkUrl = if (kind == "album") cover else "",
            )
        }
        if (tracks.isEmpty()) return null

        val warnings = buildList {
            if (kind == "playlist" && tracks.size >= 100) {
                add("Public Spotify links without sign-in only include the first 100 songs. Sign in with Spotify to import the full playlist.")
            }
        }
        return ResolvedSpotifyLink(
            kind = kind,
            id = id,
            name = name,
            ownerName = owner,
            artworkUrl = cover,
            shareUrl = shareUrlFor(kind, id),
            tracks = tracks,
            warnings = warnings,
        )
    }

    private fun extractNextDataEntity(html: String): JsonObject? {
        val raw = NEXT_DATA_REGEX.find(html)?.groupValues?.get(1) ?: return null
        return parseObj(raw)?.path("props", "pageProps", "state", "data", "entity") as? JsonObject
    }

    private fun extractInitialStateEntity(html: String): JsonObject? {
        val raw = INITIAL_STATE_REGEX.find(html)?.groupValues?.get(1)?.trim() ?: return null
        val decoded = runCatching {
            String(Base64.decode(raw, Base64.DEFAULT), Charsets.UTF_8)
        }.getOrNull() ?: return null
        val root = parseObj(decoded) ?: return null
        return (root.path("data", "entity") as? JsonObject)
            ?: (root.path("props", "pageProps", "state", "data", "entity") as? JsonObject)
            ?: root.obj("entity")
    }

    private fun readPlaylistTracksViaWebApi(playlist: SpotifyPlaylistSummary): List<SpotifyTrackMetadata> {
        val markets = candidateMarkets()
        for (market in markets) {
            val tracks = mutableListOf<SpotifyTrackMetadata>()
            var next: String? = if (playlist.isLikedCollection) {
                "$API_BASE/me/tracks?limit=50&market=$market"
            } else {
                "$API_BASE/playlists/${playlist.id}/tracks?limit=100&market=$market"
            }
            var triedItems = playlist.isLikedCollection
            var pages = 0
            while (next != null && pages++ < MAX_PAGES) {
                val res = webApiGet(next, retryRefresh = true) ?: break
                if ((res.code == 403 || res.code == 404) && !triedItems) {
                    triedItems = true
                    next = "$API_BASE/playlists/${playlist.id}/items?limit=100&market=$market"
                    continue
                }
                if (!res.ok) break
                triedItems = true
                val page = parseObj(res.bodyText) ?: break
                (page["items"] as? JsonArray).orEmpty().forEach { elem ->
                    val entry = elem as? JsonObject ?: return@forEach
                    val tObj = entry.obj("track") ?: entry.obj("item") ?: return@forEach
                    parseWebApiTrack(tObj, addedAtMs = parseIsoMs(entry.str("added_at")))?.let { tracks += it }
                }
                next = page.str("next")?.takeIf { it.startsWith(API_BASE) }
            }
            if (tracks.isNotEmpty()) return tracks
        }
        return emptyList()
    }

    private fun readPlaylistsViaPathfinder(query: SavedQuery, maxItems: Int): List<SpotifyPlaylistSummary>? {
        val playlists = LinkedHashMap<String, SpotifyPlaylistSummary>()
        var likedCount: Int? = null
        var offset = 0
        var pages = 0
        while (pages++ < 40 && playlists.size < maxItems) {
            val page = runPathfinder(query, defaultLibraryVariables(offset, 50))
                ?: return if (pages == 1) null else break
            val before = playlists.size
            collectPathfinderPlaylists(page, null, playlists) { likedCount = it }
            val count = libraryPageSize(page, query.name)
            if (count <= 0 || (playlists.size == before && count < 50)) break
            offset += count
        }
        if ((likedCount ?: 0) <= 0 && playlists.isEmpty()) {
            return emptyList()
        }
        val liked = SpotifyPlaylistSummary(
            id = LIKED_COLLECTION_ID,
            name = "Liked Songs",
            ownerName = "Saved Tracks",
            trackCount = likedCount ?: 0,
            isLikedCollection = true,
            shareUrl = "https://open.spotify.com/collection/tracks",
        )
        return listOf(liked) + playlists.values
    }

    private fun readTracksViaPathfinder(query: SavedQuery, playlist: SpotifyPlaylistSummary): List<SpotifyTrackMetadata>? {
        val uri = if (playlist.isLikedCollection) null else "spotify:playlist:${playlist.id}"
        val tracks = mutableListOf<SpotifyTrackMetadata>()
        var offset = 0
        var pages = 0
        while (pages++ < MAX_PAGES) {
            val vars = buildJsonObject {
                put("offset", offset)
                put("limit", 100)
                if (uri != null) put("uri", uri)
                if (query.name == "fetchPlaylist" || query.name == "fetchPlaylistWithGatedEntityRelations") {
                    put("enableWatchFeedEntrypoint", false)
                }
            }
            val page = runPathfinder(query, vars) ?: return if (pages == 1) null else tracks
            val items = trackPageItems(page, playlist.isLikedCollection)
            val found = mutableListOf<SpotifyTrackMetadata>()
            if (items != null) {
                items.forEach { item ->
                    val addedAt = parseIsoMs(
                        item.path("addedAt")?.let {
                            (it as? JsonObject)?.str("isoString") ?: (it as? JsonPrimitive)?.contentOrNull
                        },
                    )
                    val sub = mutableListOf<SpotifyTrackMetadata>()
                    collectPathfinderTracks(item, null, sub)
                    sub.forEach { found += it.copy(addedAtMs = addedAt) }
                }
            } else {
                collectPathfinderTracks(page["data"] ?: page, null, found)
            }
            val pageCount = items?.size ?: found.size
            val total = trackPageTotal(page, playlist.isLikedCollection)
            if (found.isEmpty() && pageCount == 0) break
            tracks += found
            offset += pageCount
            if (pageCount == 0 || (total != null && offset >= total)) break
        }
        return tracks
    }

    private fun queryPathfinderProfile(): SpotifySessionState? {
        val query = pathfinderQueries["profileAttributes"] ?: return null
        val page = runPathfinder(query, JsonObject(emptyMap())) ?: return null
        val prof = page.path("data", "me", "profile") as? JsonObject ?: return null
        val name = prof.str("name") ?: prof.str("username") ?: return null
        val handle = prof.str("username")
        val avatar = largestImage(prof.path("avatar", "sources") as? JsonArray)
        return SpotifySessionState(
            isSignedIn = true,
            displayName = name,
            handle = handle,
            avatarUrl = avatar,
            accountLabel = formatAccountLabel(name, null, null),
        )
    }

    private fun runPathfinder(query: SavedQuery, variables: JsonObject): JsonObject? {
        val token = ensureToken() ?: return null
        val ct = ensureClientToken()
        val extensions = buildJsonObject {
            putJsonObject("persistedQuery") {
                put("version", 1)
                put("sha256Hash", query.hash)
            }
        }
        val headers = buildMap {
            put("Authorization", "Bearer $token")
            put("Accept", "application/json")
            put("Origin", "https://open.spotify.com")
            put("Referer", "https://open.spotify.com/")
            put("User-Agent", DESKTOP_USER_AGENT)
            ct?.let { put("client-token", it) }
            appPlatform?.let { put("app-platform", it) }
            appVersion?.let { put("spotify-app-version", it) }
        }
        val resp = runCatching {
            if (query.post) {
                val body = buildJsonObject {
                    put("variables", variables)
                    put("operationName", query.name)
                    put("extensions", extensions)
                }.toString().toByteArray(Charsets.UTF_8)
                httpClient.execute(
                    SpotifyHttpRequest(
                        url = query.url,
                        method = "POST",
                        headers = headers,
                        body = body,
                        contentType = "application/json",
                    ),
                )
            } else {
                val url = "${query.url}?operationName=${enc(query.name)}&variables=${enc(variables.toString())}&extensions=${enc(extensions.toString())}"
                httpClient.execute(SpotifyHttpRequest(url = url, headers = headers))
            }
        }.getOrNull() ?: return null
        if (!resp.ok) return null
        val obj = parseObj(resp.bodyText) ?: return null
        return if (obj["data"] is JsonObject) obj else null
    }

    private fun ensureToken(): String? {
        val current = accessToken?.takeIf { it.isNotBlank() }
        val expiresAt = tokenExpiresAtMs
        if (current != null && (expiresAt == 0L || System.currentTimeMillis() < expiresAt - 60_000L)) {
            return current
        }
        if (refreshOAuthTokenIfPossible()) return accessToken
        if (current != null) return current
        return if (refreshAccessTokenFromCookie()) accessToken else null
    }

    internal fun refreshOAuthTokenIfPossible(): Boolean {
        val rToken = refreshToken?.takeIf { it.isNotBlank() } ?: return false
        val cid = (oauthClientId ?: BuildConfig.SPOTIFY_CLIENT_ID).takeIf { SpotifyOAuthPkce.isClientIdConfigured(it) }
            ?: return false
        val refreshed = SpotifyOAuthPkce.refreshAccessToken(
            clientId = cid,
            refreshToken = rToken,
            httpClient = httpClient,
        ).getOrNull() ?: return false
        accessToken = refreshed.accessToken
        refreshed.refreshToken?.let { refreshToken = it }
        tokenExpiresAtMs = System.currentTimeMillis() + (refreshed.expiresInSec.coerceAtLeast(60L) * 1000L)
        storage.putString(KEY_EXPIRED, null)
        tokenVerified = true
        return true
    }

    internal fun refreshAccessTokenFromCookie(): Boolean {
        val cookie = spDc?.takeIf { it.isNotBlank() } ?: return false
        val headers = mapOf(
            "Cookie" to "sp_dc=$cookie",
            "User-Agent" to DESKTOP_USER_AGENT,
            "Accept" to "application/json",
            "Origin" to "https://open.spotify.com",
            "Referer" to "https://open.spotify.com/",
        )
        val res = runCatching {
            httpClient.execute(
                SpotifyHttpRequest(
                    url = "https://open.spotify.com/get_access_token?reason=transport&productType=web-player",
                    headers = headers,
                ),
            )
        }.getOrNull()
        if (res != null && res.ok) {
            val obj = parseObj(res.bodyText)
            val tok = obj?.str("accessToken")?.takeIf { it.length >= 20 }
            val anon = (obj?.get("isAnonymous") as? JsonPrimitive)?.booleanOrNull
            if (tok != null && anon != true) {
                accessToken = tok
                obj.str("clientId")?.let { clientId = it }
                storage.putString(KEY_EXPIRED, null)
                tokenVerified = true
                return true
            }
        }
        val page = runCatching {
            httpClient.execute(
                SpotifyHttpRequest(
                    url = "https://open.spotify.com/",
                    headers = headers + ("Accept" to "text/html"),
                ),
            )
        }.getOrNull()
        if (page != null && page.ok) {
            val sessionRaw = SESSION_SCRIPT_REGEX.find(page.bodyText)?.groupValues?.get(1)
            val session = sessionRaw?.let(::parseObj)
            val tok = session?.str("accessToken")?.takeIf { it.length >= 20 }
            val anon = (session?.get("isAnonymous") as? JsonPrimitive)?.booleanOrNull
            if (tok != null && anon != true) {
                accessToken = tok
                session.str("clientId")?.let { clientId = it }
                storage.putString(KEY_EXPIRED, null)
                tokenVerified = true
                return true
            }
        }
        return false
    }

    private fun fetchAnonymousWebToken(): String? {
        val now = System.currentTimeMillis()
        cachedAnonToken?.takeIf { now < cachedAnonExpiryMs - 30_000L }?.let { return it }
        val res = runCatching {
            httpClient.execute(
                SpotifyHttpRequest(
                    url = "https://open.spotify.com/get_access_token?reason=transport&productType=web-player",
                    headers = mapOf("User-Agent" to DESKTOP_USER_AGENT, "Accept" to "application/json"),
                ),
            )
        }.getOrNull() ?: return null
        if (!res.ok) return null
        val obj = parseObj(res.bodyText) ?: return null
        val tok = obj.str("accessToken")?.takeIf { it.length >= 20 } ?: return null
        cachedAnonToken = tok
        cachedAnonExpiryMs = obj.num("accessTokenExpirationTimestampMs") ?: (now + 20 * 60_000L)
        return tok
    }

    private fun ensureClientToken(): String? {
        clientToken?.takeIf { it.isNotBlank() }?.let { return it }
        val cid = clientId ?: return null
        val ver = clientVersion ?: fetchClientVersion() ?: return null
        val body = buildJsonObject {
            putJsonObject("client_data") {
                put("client_version", ver)
                put("client_id", cid)
                putJsonObject("js_sdk_data") {
                    put("device_brand", "unknown")
                    put("device_model", "unknown")
                    put("os", "windows")
                    put("os_version", "NT 10.0")
                    put("device_id", UUID.randomUUID().toString())
                    put("device_type", "computer")
                }
            }
        }.toString().toByteArray(Charsets.UTF_8)
        val resp = runCatching {
            httpClient.execute(
                SpotifyHttpRequest(
                    url = "https://clienttoken.spotify.com/v1/clienttoken",
                    method = "POST",
                    headers = mapOf("Accept" to "application/json", "User-Agent" to DESKTOP_USER_AGENT),
                    body = body,
                    contentType = "application/json",
                ),
            )
        }.getOrNull() ?: return null
        if (!resp.ok) return null
        val granted = parseObj(resp.bodyText)?.path("granted_token")?.let { it as? JsonObject }?.str("token")
            ?.takeIf { it.isNotBlank() } ?: return null
        clientToken = granted
        return granted
    }

    private fun fetchClientVersion(): String? {
        val resp = runCatching {
            httpClient.execute(
                SpotifyHttpRequest(
                    url = "https://open.spotify.com/",
                    headers = mapOf("User-Agent" to DESKTOP_USER_AGENT),
                ),
            )
        }.getOrNull() ?: return null
        val raw = APP_SERVER_CONFIG_REGEX.find(resp.bodyText)?.groupValues?.get(1)?.trim() ?: return null
        val decoded = runCatching { String(Base64.decode(raw, Base64.DEFAULT), Charsets.UTF_8) }.getOrNull() ?: return null
        return parseObj(decoded)?.str("clientVersion")?.takeIf { it.isNotBlank() }?.also { clientVersion = it }
    }

    private fun webApiGet(url: String, retryRefresh: Boolean): SpotifyHttpResponse? {
        val tok = ensureToken() ?: return null
        val first = httpGetWithToken(url, tok)
        if (first.code == 401 && retryRefresh && (refreshOAuthTokenIfPossible() || refreshAccessTokenFromCookie())) {
            val fresh = accessToken?.takeIf { it.isNotBlank() } ?: return first
            return httpGetWithToken(url, fresh)
        }
        return first
    }

    private fun webApiGetJson(url: String): JsonObject? {
        val res = webApiGet(url, retryRefresh = true) ?: return null
        return if (res.ok) parseObj(res.bodyText) else null
    }

    private fun httpGetWithToken(url: String, token: String): SpotifyHttpResponse =
        runCatching {
            httpClient.execute(
                SpotifyHttpRequest(
                    url = url,
                    headers = mapOf(
                        "Authorization" to "Bearer $token",
                        "Accept" to "application/json",
                        "User-Agent" to DESKTOP_USER_AGENT,
                    ),
                ),
            )
        }.getOrElse { SpotifyHttpResponse(599, "") }

    private fun candidateMarkets(): List<String> = buildList {
        storage.getString(KEY_PROFILE_REGION)?.takeIf { it.length == 2 }?.let { add(it.uppercase(Locale.US)) }
        add("US")
        add("GB")
        add("JP")
    }.distinct()

    private fun parseWebApiTrack(
        obj: JsonObject,
        addedAtMs: Long? = null,
        fallbackAlbum: String? = null,
        fallbackCover: String? = null,
    ): SpotifyTrackMetadata? {
        if (obj.str("type") == "episode") return null
        val title = obj.str("name") ?: return null
        val id = obj.str("id")
        val artists = (obj["artists"] as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonObject)?.str("name") }
            .joinToString(", ")
        val albumObj = obj.obj("album")
        val album = albumObj?.str("name") ?: fallbackAlbum.orEmpty()
        val cover = largestImage(albumObj?.get("images") as? JsonArray).ifBlank { fallbackCover.orEmpty() }
        val isrc = obj.obj("external_ids")?.str("isrc")
        return SpotifyTrackMetadata(
            spotifyId = id,
            title = title,
            artist = artists,
            album = album,
            durationMs = obj.num("duration_ms") ?: 0L,
            artworkUrl = cover,
            isrc = isrc,
            addedAtMs = addedAtMs,
        )
    }

    private fun collectPathfinderPlaylists(
        element: JsonElement,
        parentUri: String?,
        out: MutableMap<String, SpotifyPlaylistSummary>,
        onLikedCount: (Int) -> Unit,
    ) {
        when (element) {
            is JsonArray -> element.forEach { collectPathfinderPlaylists(it, null, out, onLikedCount) }
            is JsonObject -> {
                val uri = element.str("uri") ?: parentUri
                val name = element.str("name")
                val typename = element.str("__typename")
                if (uri == "spotify:collection:tracks" || (uri != null && uri.endsWith(":collection")) || typename == "PseudoPlaylist") {
                    element.num("count")?.let { onLikedCount(it.toInt()) }
                }
                val pid = uri?.let { PLAYLIST_URI_REGEX.matchEntire(it)?.groupValues?.get(1) }
                if (pid != null && name != null) {
                    val owner = element.path("ownerV2", "data")?.let { (it as? JsonObject)?.str("name") }
                        ?: element.obj("owner")?.str("display_name")
                        ?: element.obj("owner")?.str("name")
                        ?: ""
                    val cover = largestImage((element.path("images", "items") as? JsonArray)?.firstOrNull()?.path("sources") as? JsonArray)
                        .ifBlank { largestImage(element["images"] as? JsonArray) }
                    val count = (element.obj("content") ?: element.obj("tracks"))?.num("totalCount")?.toInt() ?: 0
                    out.getOrPut(pid) {
                        SpotifyPlaylistSummary(
                            id = pid,
                            name = name,
                            ownerName = owner,
                            trackCount = count,
                            artworkUrl = cover,
                            isLikedCollection = false,
                            shareUrl = shareUrlFor("playlist", pid),
                        )
                    }
                    return
                }
                element.forEach { (key, value) ->
                    val childUri = if (key == "data") element.str("_uri") ?: element.str("uri") ?: parentUri else null
                    collectPathfinderPlaylists(value, childUri, out, onLikedCount)
                }
            }
            else -> Unit
        }
    }

    private fun collectPathfinderTracks(element: JsonElement, parentUri: String?, out: MutableList<SpotifyTrackMetadata>) {
        when (element) {
            is JsonArray -> element.forEach { collectPathfinderTracks(it, null, out) }
            is JsonObject -> {
                val uri = element.str("uri") ?: parentUri
                val typename = element.str("__typename")
                if (typename == "Episode" || uri?.startsWith("spotify:episode:") == true) return
                val name = element.str("name")
                val isLocal = typename == "LocalTrack" || uri?.startsWith("spotify:local:") == true
                val isTrack = typename == "Track" || uri?.startsWith("spotify:track:") == true || isLocal
                if (isTrack && name != null) {
                    val artist = if (isLocal) {
                        element.str("artistName").orEmpty()
                    } else {
                        (element.path("artists", "items") as? JsonArray).orEmpty()
                            .mapNotNull {
                                (it.path("profile") as? JsonObject)?.str("name")
                                    ?: (it.path("data", "profile") as? JsonObject)?.str("name")
                                    ?: (it as? JsonObject)?.str("name")
                            }
                            .joinToString(", ")
                            .ifEmpty { element.str("artistName").orEmpty() }
                    }
                    val albumObj = element.obj("albumOfTrack") ?: element.obj("album")
                    val album = albumObj?.str("name") ?: element.str("albumName").orEmpty()
                    val cover = largestImage(albumObj?.path("coverArt", "sources") as? JsonArray)
                        .ifBlank { largestImage(albumObj?.get("images") as? JsonArray) }
                    val dur = (element.path("trackDuration") ?: element.path("duration") ?: element.path("localTrackDuration"))
                        ?.let { (it as? JsonObject)?.num("totalMilliseconds") }
                        ?: element.num("duration_ms")
                        ?: 0L
                    val trackId = uri?.takeIf { it.startsWith("spotify:track:") }?.removePrefix("spotify:track:")
                    out += SpotifyTrackMetadata(
                        spotifyId = trackId,
                        title = name,
                        artist = artist,
                        album = album,
                        durationMs = dur,
                        artworkUrl = cover,
                    )
                    return
                }
                element.forEach { (key, value) ->
                    val childUri = if (key == "data") element.str("_uri") ?: element.str("uri") ?: parentUri else null
                    collectPathfinderTracks(value, childUri, out)
                }
            }
            else -> Unit
        }
    }

    private fun bestLibraryQuery(): SavedQuery? =
        pathfinderQueries.values
            .filter { LIBRARY_QUERY_REGEX.matches(it.name) }
            .maxWithOrNull(
                compareBy<SavedQuery> { !it.guessed }
                    .thenBy { LIBRARY_QUERY_REGEX.find(it.name)?.groupValues?.get(1)?.toIntOrNull() ?: 0 },
            )

    private fun likedQueries(): List<SavedQuery> =
        pathfinderQueries.values
            .filter { it.name == "fetchLibraryTracks" || "LibraryTracks" in it.name || "LikedSongs" in it.name }
            .sortedWith(compareBy<SavedQuery> { it.guessed }.thenBy { if (it.name == "fetchLibraryTracks") 0 else 1 })

    private fun playlistQueries(): List<SavedQuery> =
        pathfinderQueries.values
            .filter { it.name.startsWith("fetchPlaylist") && "Metadata" !in it.name }
            .sortedWith(
                compareBy<SavedQuery> { it.guessed }
                    .thenBy {
                        when (it.name) {
                            "fetchPlaylistContents" -> 0
                            "fetchPlaylist" -> 1
                            "fetchPlaylistWithGatedEntityRelations" -> 2
                            else -> 3
                        }
                    },
            )

    private fun defaultLibraryVariables(offset: Int, limit: Int): JsonObject = buildJsonObject {
        put("filters", JsonArray(emptyList()))
        put("order", JsonNull)
        put("textFilter", "")
        put("features", JsonArray(listOf("LIKED_SONGS", "YOUR_EPISODES_V2").map(::JsonPrimitive)))
        put("limit", limit)
        put("offset", offset)
        put("flatten", true)
        put("expandedFolders", JsonArray(emptyList()))
        put("folderUri", JsonNull)
        put("includeFoldersWhenFlattening", true)
    }

    private fun libraryPageSize(page: JsonObject, queryName: String): Int {
        val candidates = listOf(queryName, "libraryV3", "libraryV2", "library")
        for (c in candidates) {
            val items = page.path("data", "me", c, "items") as? JsonArray
            if (items != null) return items.size
        }
        return 0
    }

    private fun trackPageItems(page: JsonObject, isLiked: Boolean): JsonArray? {
        val paths = if (isLiked) {
            listOf(
                arrayOf("data", "me", "library", "tracks", "items"),
                arrayOf("data", "me", "libraryV3", "tracks", "items"),
                arrayOf("data", "me", "tracks", "items"),
            )
        } else {
            listOf(
                arrayOf("data", "playlistV2", "content", "items"),
                arrayOf("data", "playlist", "content", "items"),
                arrayOf("data", "playlistV2", "tracks", "items"),
                arrayOf("data", "playlist", "tracks", "items"),
            )
        }
        return paths.firstNotNullOfOrNull { page.path(*it) as? JsonArray }
    }

    private fun trackPageTotal(page: JsonObject, isLiked: Boolean): Int? {
        val paths = if (isLiked) {
            listOf(
                arrayOf("data", "me", "library", "tracks"),
                arrayOf("data", "me", "libraryV3", "tracks"),
                arrayOf("data", "me", "tracks"),
            )
        } else {
            listOf(
                arrayOf("data", "playlistV2", "content"),
                arrayOf("data", "playlist", "content"),
                arrayOf("data", "playlistV2", "tracks"),
                arrayOf("data", "playlist", "tracks"),
            )
        }
        return paths.firstNotNullOfOrNull { (page.path(*it) as? JsonObject)?.num("totalCount")?.toInt() }
    }

    private fun saveProfile(
        displayName: String,
        handle: String?,
        avatar: String?,
        region: String?,
        plan: String?,
    ) {
        storage.putString(KEY_PROFILE_NAME, displayName)
        storage.putString(KEY_PROFILE_HANDLE, handle)
        storage.putString(KEY_PROFILE_AVATAR, avatar)
        storage.putString(KEY_PROFILE_REGION, region)
        storage.putString(KEY_PROFILE_PLAN, plan)
        storage.putString(KEY_ACCOUNT_LABEL, formatAccountLabel(displayName, region, plan))
        storage.putString(KEY_EXPIRED, null)
        tokenVerified = true
    }

    private fun formatAccountLabel(name: String, region: String?, plan: String?): String =
        listOfNotNull(name.takeIf { it.isNotBlank() }, plan, region).joinToString(" · ").ifBlank { "Signed in" }

    private fun loadSavedQueries() {
        val raw = storage.getString(KEY_QUERIES) ?: return
        runCatching {
            json.decodeFromString<List<SavedQuery>>(raw).forEach { pathfinderQueries[it.name] = it }
        }
    }

    private fun persistSavedQueries() {
        runCatching {
            storage.putString(KEY_QUERIES, json.encodeToString(pathfinderQueries.values.toList()))
        }
    }

    private fun parseObj(raw: String): JsonObject? =
        runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.num(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull
    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

    private fun JsonElement.path(vararg keys: String): JsonElement? {
        var cur: JsonElement? = this
        for (k in keys) {
            cur = (cur as? JsonObject)?.get(k) ?: return null
        }
        return cur
    }

    private fun largestImage(array: JsonArray?): String = array.orEmpty()
        .mapNotNull { it as? JsonObject }
        .maxByOrNull { it.num("width") ?: 0L }
        ?.str("url")
        .orEmpty()

    private fun parseIsoMs(iso: String?): Long? {
        if (iso.isNullOrBlank()) return null
        val cleaned = iso.trim().substringBefore('.').removeSuffix("Z")
        return runCatching {
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.parse(cleaned)?.time
        }.getOrNull()
    }

    private fun shareUrlFor(kind: String, id: String): String {
        val cleanKind = when (kind.lowercase(Locale.US)) {
            "playlist" -> "playlist"
            "album" -> "album"
            "artist" -> "artist"
            else -> "track"
        }
        return "https://open.spotify.com/$cleanKind/$id"
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    companion object {
        const val LIKED_COLLECTION_ID = "spotify:liked"
        const val HEADER_SPOTIFY_TOKEN = "reven-spotify-token"
        const val HEADER_WEB_PLAYER_QUERY = "reven-web-player-query"
        const val HEADER_SPOTIFY_COOKIE = "reven-spotify-cookie"

        const val SPOTIFY_LOGIN_URL = "https://accounts.spotify.com/login?continue=https%3A%2F%2Fopen.spotify.com%2F"
        val SPOTIFY_PLAYER_ORIGINS = setOf("https://open.spotify.com")
        val SPOTIFY_API_HOSTS = setOf("spotify.com", "spotifycdn.com", "scdn.co")
        val SPOTIFY_CLEAR_ORIGINS = listOf(
            "https://accounts.spotify.com",
            "https://open.spotify.com",
            "https://www.spotify.com",
            "https://spotify.com",
        )

        const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/136.0.0.0 Safari/537.36"

        private const val API_BASE = "https://api.spotify.com/v1"
        private const val MAX_PAGES = 200

        private val LIBRARY_QUERY_REGEX = Regex("""^libraryV(\d+)$""")
        private val PLAYLIST_URI_REGEX = Regex("""^spotify:(?:user:[^:]+:)?playlist:([A-Za-z0-9_-]+)$""")
        internal val SPOTIFY_URL_REGEX = Regex(
            """(?:open\.spotify\.com/(?:intl-[a-zA-Z-]+/)?(?:embed/)?(?:user/[^/?#]+/)?|spotify:(?:user:[^:]+:)?)(playlist|album|track)[/:]([A-Za-z0-9]{22})""",
            RegexOption.IGNORE_CASE,
        )
        private val NEXT_DATA_REGEX = Regex(
            """<script[^>]*id="?_?_NEXT_DATA__"?[^>]*>(.*?)</script>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
        )
        private val INITIAL_STATE_REGEX = Regex(
            """<script[^>]*id="?initial-state"?[^>]*>(.*?)</script>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
        )
        private val SESSION_SCRIPT_REGEX = Regex(
            """<script[^>]*id="?session"?[^>]*>(.*?)</script>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
        )
        private val APP_SERVER_CONFIG_REGEX = Regex(
            """<script[^>]*id="?appServerConfig"?[^>]*>([^<]+)</script>""",
            RegexOption.IGNORE_CASE,
        )

        private const val KEY_ACCESS_TOKEN = "sp_access_token"
        private const val KEY_SP_DC = "sp_dc"
        private const val KEY_CLIENT_TOKEN = "sp_client_token"
        private const val KEY_CLIENT_ID = "sp_client_id"
        private const val KEY_CLIENT_VERSION = "sp_client_version"
        private const val KEY_APP_PLATFORM = "sp_app_platform"
        private const val KEY_APP_VERSION = "sp_app_version"
        private const val KEY_TOKEN_VERIFIED = "sp_token_verified"
        private const val KEY_EXPIRED = "sp_expired"
        private const val KEY_ACCOUNT_LABEL = "sp_account_label"
        private const val KEY_PROFILE_NAME = "sp_profile_name"
        private const val KEY_PROFILE_HANDLE = "sp_profile_handle"
        private const val KEY_PROFILE_AVATAR = "sp_profile_avatar"
        private const val KEY_PROFILE_REGION = "sp_profile_region"
        private const val KEY_PROFILE_PLAN = "sp_profile_plan"
        private const val KEY_QUERIES = "sp_queries_json"
        private const val KEY_REFRESH_TOKEN = "sp_refresh_token"
        private const val KEY_TOKEN_EXPIRES_AT = "sp_token_expires_at"
        private const val KEY_OAUTH_CLIENT_ID = "sp_oauth_client_id"
        private const val KEY_PENDING_STATE = "sp_oauth_pending_state"
        private const val KEY_PENDING_VERIFIER = "sp_oauth_pending_verifier"

        private val ALL_STORAGE_KEYS = listOf(
            KEY_ACCESS_TOKEN,
            KEY_SP_DC,
            KEY_CLIENT_TOKEN,
            KEY_CLIENT_ID,
            KEY_CLIENT_VERSION,
            KEY_APP_PLATFORM,
            KEY_APP_VERSION,
            KEY_TOKEN_VERIFIED,
            KEY_EXPIRED,
            KEY_ACCOUNT_LABEL,
            KEY_PROFILE_NAME,
            KEY_PROFILE_HANDLE,
            KEY_PROFILE_AVATAR,
            KEY_PROFILE_REGION,
            KEY_PROFILE_PLAN,
            KEY_QUERIES,
            KEY_REFRESH_TOKEN,
            KEY_TOKEN_EXPIRES_AT,
            KEY_OAUTH_CLIENT_ID,
            KEY_PENDING_STATE,
            KEY_PENDING_VERIFIER,
        )
    }
}
