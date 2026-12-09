package com.example.data.remote

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.BuildConfig
import com.example.data.local.SecureTokenStorage
import com.example.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

class MusicProviderImportManager(
    context: Context,
    private val okHttpClient: OkHttpClient,
    private val catalogEngine: CatalogEngine,
    private val spotifyClientId: String = BuildConfig.SPOTIFY_CLIENT_ID,
    private val appleMusicDeveloperToken: String = BuildConfig.APPLE_MUSIC_DEVELOPER_TOKEN,
    private val googleOAuthClientId: String = BuildConfig.GOOGLE_OAUTH_CLIENT_ID,
    private val tidalClientId: String = BuildConfig.TIDAL_CLIENT_ID,
) {
    private val storage = SecureTokenStorage(context)

    private val _sessions = MutableStateFlow(buildInitialSessions())
    val sessions: StateFlow<Map<ImportProvider, ProviderSessionState>> = _sessions.asStateFlow()

    private fun credentialFor(provider: ImportProvider): String = when (provider) {
        ImportProvider.SPOTIFY -> spotifyClientId.trim()
        ImportProvider.APPLE_MUSIC -> appleMusicDeveloperToken.trim()
        ImportProvider.YOUTUBE_MUSIC -> googleOAuthClientId.trim()
        ImportProvider.TIDAL -> tidalClientId.trim()
    }

    fun isProviderConfigured(provider: ImportProvider): Boolean =
        ProviderOAuthUtils.isConfiguredCredential(credentialFor(provider))

    private fun buildInitialSessions(): Map<ImportProvider, ProviderSessionState> =
        ImportProvider.entries.associateWith { provider ->
            val configured = isProviderConfigured(provider)
            val savedToken = storage.getString(keyAccessToken(provider)).orEmpty()
            val savedName = storage.getString(keyDisplayName(provider))
            ProviderSessionState(
                provider = provider,
                isConfigured = configured,
                isSignedIn = configured && savedToken.isNotBlank(),
                userDisplayName = savedName,
            )
        }

    fun clearError(provider: ImportProvider) {
        updateSession(provider) { it.copy(errorMessage = null) }
    }

    fun beginSignIn(provider: ImportProvider): ProviderAuthLaunch {
        val cred = credentialFor(provider)
        if (!ProviderOAuthUtils.isConfiguredCredential(cred)) {
            val msg = when (provider) {
                ImportProvider.YOUTUBE_MUSIC ->
                    "YouTube Music account sign-in is not enabled in this build yet. You can import any public YouTube or YouTube Music playlist link below."
                else ->
                    "${provider.displayName} account sign-in is not enabled in this build yet. You can still import any public playlist link or CSV / M3U file below."
            }
            updateSession(provider) { it.copy(errorMessage = msg) }
            return ProviderAuthLaunch.Unavailable(provider, msg)
        }

        if (provider == ImportProvider.APPLE_MUSIC) {
            updateSession(provider) { it.copy(errorMessage = null) }
            return ProviderAuthLaunch.AppleMusicKit(developerToken = cred)
        }

        val verifier = ProviderOAuthUtils.generateCodeVerifier()
        val challenge = ProviderOAuthUtils.generateCodeChallengeS256(verifier)
        val state = ProviderOAuthUtils.generateState()
        storage.putString(keyPendingVerifier(provider), verifier)
        storage.putString(keyPendingState(provider), state)

        val uri = when (provider) {
            ImportProvider.SPOTIFY -> ProviderOAuthUtils.buildSpotifyAuthUri(cred, state, challenge)
            ImportProvider.YOUTUBE_MUSIC -> ProviderOAuthUtils.buildYouTubeAuthUri(cred, state, challenge)
            ImportProvider.TIDAL -> ProviderOAuthUtils.buildTidalAuthUri(cred, state, challenge)
            ImportProvider.APPLE_MUSIC -> return ProviderAuthLaunch.AppleMusicKit(cred)
        }

        updateSession(provider) { it.copy(errorMessage = null) }
        return ProviderAuthLaunch.BrowserIntent(
            Intent(Intent.ACTION_VIEW, uri).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }

    suspend fun completeAppleMusicAuthorization(musicUserToken: String): ProviderAuthCallbackResult =
        withContext(Dispatchers.IO) {
            val cleanedToken = musicUserToken.trim()
            if (cleanedToken.isBlank()) {
                val msg = "Apple Music sign-in was cancelled or did not return authorization."
                updateSession(ImportProvider.APPLE_MUSIC) { it.copy(isLoading = false, errorMessage = msg) }
                return@withContext ProviderAuthCallbackResult.Cancelled(ImportProvider.APPLE_MUSIC, msg)
            }
            if (!isProviderConfigured(ImportProvider.APPLE_MUSIC)) {
                val msg = "Apple Music account sign-in is not enabled in this build yet."
                updateSession(ImportProvider.APPLE_MUSIC) { it.copy(isLoading = false, errorMessage = msg) }
                return@withContext ProviderAuthCallbackResult.Error(ImportProvider.APPLE_MUSIC, msg)
            }

            storage.putString(keyAccessToken(ImportProvider.APPLE_MUSIC), cleanedToken)
            storage.putString(keyDisplayName(ImportProvider.APPLE_MUSIC), "Apple Music Listener")
            storage.putLong(keyExpiresAt(ImportProvider.APPLE_MUSIC), Long.MAX_VALUE)

            updateSession(ImportProvider.APPLE_MUSIC) {
                it.copy(
                    isSignedIn = true,
                    userDisplayName = "Apple Music Listener",
                    isLoading = true,
                    errorMessage = null,
                )
            }
            refreshPlaylists(ImportProvider.APPLE_MUSIC)
            ProviderAuthCallbackResult.Authenticated(ImportProvider.APPLE_MUSIC, "Apple Music Listener")
        }

    fun reportAppleMusicErrorOrCancel(message: String, cancelled: Boolean) {
        updateSession(ImportProvider.APPLE_MUSIC) {
            it.copy(
                isLoading = false,
                errorMessage = if (cancelled) "Apple Music sign-in was cancelled." else message,
            )
        }
    }

    suspend fun handleOAuthCallback(uri: Uri): ProviderAuthCallbackResult = withContext(Dispatchers.IO) {
        val provider = ProviderOAuthUtils.detectProviderFromCallbackUri(uri)
            ?: return@withContext ProviderAuthCallbackResult.Error(null, "Unrecognized provider sign-in callback.")

        val errorParam = uri.getQueryParameter("error")
        if (!errorParam.isNullOrBlank()) {
            clearPendingAuth(provider)
            val isCancel = errorParam == "access_denied" || errorParam == "cancelled"
            val msg = if (isCancel) {
                "${provider.displayName} sign-in was cancelled."
            } else {
                "${provider.displayName} sign-in failed ($errorParam)."
            }
            updateSession(provider) { it.copy(isLoading = false, errorMessage = msg) }
            return@withContext if (isCancel) {
                ProviderAuthCallbackResult.Cancelled(provider, msg)
            } else {
                ProviderAuthCallbackResult.Error(provider, msg)
            }
        }

        val code = uri.getQueryParameter("code").orEmpty()
        val state = uri.getQueryParameter("state").orEmpty()
        val expectedState = storage.getString(keyPendingState(provider)).orEmpty()
        val verifier = storage.getString(keyPendingVerifier(provider)).orEmpty()
        val clientId = credentialFor(provider)
        clearPendingAuth(provider)

        if (code.isBlank() || verifier.isBlank() || !ProviderOAuthUtils.isConfiguredCredential(clientId)) {
            val msg = "Unable to verify ${provider.displayName} sign-in session. Please try again."
            updateSession(provider) { it.copy(isLoading = false, errorMessage = msg) }
            return@withContext ProviderAuthCallbackResult.Error(provider, msg)
        }

        if (expectedState.isNotBlank() && state != expectedState) {
            val msg = "Security verification failed during ${provider.displayName} sign-in. Please retry."
            updateSession(provider) { it.copy(isLoading = false, errorMessage = msg) }
            return@withContext ProviderAuthCallbackResult.Error(provider, msg)
        }

        updateSession(provider) { it.copy(isLoading = true, errorMessage = null) }

        val tokenEndpoint = when (provider) {
            ImportProvider.SPOTIFY -> "https://accounts.spotify.com/api/token"
            ImportProvider.YOUTUBE_MUSIC -> "https://oauth2.googleapis.com/token"
            ImportProvider.TIDAL -> "https://auth.tidal.com/v1/oauth2/token"
            ImportProvider.APPLE_MUSIC -> return@withContext ProviderAuthCallbackResult.Error(provider, "Invalid callback.")
        }
        val redirectUri = when (provider) {
            ImportProvider.SPOTIFY -> ProviderOAuthUtils.REDIRECT_SPOTIFY
            ImportProvider.YOUTUBE_MUSIC -> ProviderOAuthUtils.REDIRECT_YOUTUBE
            ImportProvider.TIDAL -> ProviderOAuthUtils.REDIRECT_TIDAL
            ImportProvider.APPLE_MUSIC -> ""
        }

        val form = FormBody.Builder()
            .add("client_id", clientId)
            .add("grant_type", "authorization_code")
            .add("code", code)
            .add("redirect_uri", redirectUri)
            .add("code_verifier", verifier)
            .build()

        val req = Request.Builder()
            .url(tokenEndpoint)
            .post(form)
            .header("Accept", "application/json")
            .build()

        val tokenJson = runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val desc = runCatching { JSONObject(raw).optString("error_description") }.getOrNull()
                    throw IllegalStateException(desc?.ifBlank { null } ?: "${provider.displayName} sign-in failed (${resp.code}).")
                }
                JSONObject(raw)
            }
        }.getOrElse { err ->
            val msg = err.message ?: "Unable to connect your ${provider.displayName} account."
            updateSession(provider) { it.copy(isLoading = false, errorMessage = msg) }
            return@withContext ProviderAuthCallbackResult.Error(provider, msg)
        }

        val accessToken = tokenJson.optString("access_token")
        val refreshToken = tokenJson.optString("refresh_token")
        val expiresInSec = tokenJson.optLong("expires_in", 3600L)
        if (accessToken.isBlank()) {
            val msg = "${provider.displayName} did not grant access."
            updateSession(provider) { it.copy(isLoading = false, errorMessage = msg) }
            return@withContext ProviderAuthCallbackResult.Error(provider, msg)
        }

        val expiresAtMs = System.currentTimeMillis() + (expiresInSec - 60L).coerceAtLeast(60L) * 1000L
        storage.putString(keyAccessToken(provider), accessToken)
        if (refreshToken.isNotBlank()) storage.putString(keyRefreshToken(provider), refreshToken)
        storage.putLong(keyExpiresAt(provider), expiresAtMs)

        val displayName = fetchUserDisplayName(provider, accessToken)
        if (!displayName.isNullOrBlank()) storage.putString(keyDisplayName(provider), displayName)

        updateSession(provider) {
            it.copy(
                isSignedIn = true,
                userDisplayName = displayName ?: "${provider.displayName} Listener",
                isLoading = false,
                errorMessage = null,
            )
        }
        refreshPlaylists(provider)
        ProviderAuthCallbackResult.Authenticated(provider, displayName)
    }

    fun disconnect(provider: ImportProvider) {
        storage.removeKeys(
            keyAccessToken(provider),
            keyRefreshToken(provider),
            keyExpiresAt(provider),
            keyDisplayName(provider),
            keyUserId(provider),
            keyPendingState(provider),
            keyPendingVerifier(provider),
        )
        updateSession(provider) {
            it.copy(
                isSignedIn = false,
                isLoading = false,
                userDisplayName = null,
                playlists = emptyList(),
                errorMessage = null,
            )
        }
    }

    suspend fun refreshPlaylists(provider: ImportProvider): List<ExternalPlaylistSummary> = withContext(Dispatchers.IO) {
        val token = ensureValidToken(provider)
        if (token.isNullOrBlank()) {
            updateSession(provider) {
                it.copy(
                    isSignedIn = false,
                    isLoading = false,
                    playlists = emptyList(),
                    errorMessage = "Your ${provider.displayName} session expired. Please sign in again.",
                )
            }
            return@withContext emptyList()
        }

        updateSession(provider) { it.copy(isLoading = true, errorMessage = null) }
        val result = runCatching {
            when (provider) {
                ImportProvider.SPOTIFY -> fetchSpotifyPlaylists(token)
                ImportProvider.APPLE_MUSIC -> fetchAppleMusicPlaylists(token)
                ImportProvider.YOUTUBE_MUSIC -> fetchYouTubePlaylists(token)
                ImportProvider.TIDAL -> fetchTidalPlaylists(token)
            }
        }

        result.fold(
            onSuccess = { lists ->
                updateSession(provider) {
                    it.copy(
                        isSignedIn = true,
                        isLoading = false,
                        playlists = lists,
                        errorMessage = null,
                    )
                }
                lists
            },
            onFailure = { err ->
                updateSession(provider) {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "Could not load ${provider.displayName} playlists.",
                    )
                }
                emptyList()
            },
        )
    }

    suspend fun fetchTracksForPlaylist(provider: ImportProvider, playlistId: String): List<ExternalTrackMetadata> =
        withContext(Dispatchers.IO) {
            val token = ensureValidToken(provider) ?: return@withContext emptyList()
            when (provider) {
                ImportProvider.SPOTIFY -> fetchSpotifyPlaylistTracks(token, playlistId)
                ImportProvider.APPLE_MUSIC -> fetchAppleMusicPlaylistTracks(token, playlistId)
                ImportProvider.YOUTUBE_MUSIC -> fetchYouTubePlaylistTracks(token, playlistId)
                ImportProvider.TIDAL -> fetchTidalPlaylistTracks(token, playlistId)
            }
        }

    suspend fun resolveTracksForImport(
        tracks: List<ExternalTrackMetadata>,
        onProgress: suspend (processed: Int, total: Int) -> Unit = { _, _ -> },
    ): ResolvedExternalImport = withContext(Dispatchers.IO) {
        val subset = tracks.take(250)
        val total = subset.size
        if (total == 0) return@withContext ResolvedExternalImport(emptyList(), emptyList())

        val resolved = mutableListOf<Track>()
        val failed = mutableListOf<String>()
        var processed = 0

        for (batch in subset.chunked(4)) {
            val batchResults = coroutineScope {
                batch.map { meta ->
                    async {
                        if (!meta.directYouTubeVideoId.isNullOrBlank()) {
                            val direct = Track(
                                id = "yt_${meta.directYouTubeVideoId}",
                                title = meta.title,
                                artist = meta.artist.ifBlank { "YouTube Music" },
                                album = meta.album.ifBlank { "YouTube Music" },
                                genre = "Music",
                                durationMs = meta.durationMs,
                                artworkUrl = meta.artworkUrl,
                                streamUrl = "piped://${meta.directYouTubeVideoId}",
                                sourceProvider = "YouTube Music",
                            )
                            return@async meta to direct
                        }
                        val q = "${meta.title} ${meta.artist}".trim()
                        val match = runCatching { catalogEngine.searchAll(q).tracks.firstOrNull() }.getOrNull()
                        meta to match
                    }
                }.awaitAll()
            }
            for ((meta, match) in batchResults) {
                if (match != null) {
                    val correctTrack = match.copy(
                        id = "${match.sourceProvider}_${meta.title.hashCode()}_${meta.artist.hashCode()}",
                        title = meta.title,
                        artist = meta.artist.ifBlank { match.artist },
                        album = meta.album.ifBlank { match.album },
                        durationMs = meta.durationMs.takeIf { it > 0L } ?: match.durationMs,
                        artworkUrl = meta.artworkUrl.ifBlank { match.artworkUrl },
                    )
                    resolved.add(correctTrack)
                }
                else failed.add("${meta.title} — ${meta.artist}")
                processed++
                onProgress(processed, total)
            }
        }
        ResolvedExternalImport(resolved.distinctBy { it.id }, failed)
    }

    // ---- Token lifecycle ----

    private suspend fun ensureValidToken(provider: ImportProvider): String? = withContext(Dispatchers.IO) {
        val access = storage.getString(keyAccessToken(provider)).orEmpty()
        val expiresAt = storage.getLong(keyExpiresAt(provider), 0L)
        if (access.isNotBlank() && System.currentTimeMillis() < expiresAt) return@withContext access

        if (provider == ImportProvider.APPLE_MUSIC) {
            return@withContext access.takeIf { it.isNotBlank() }
        }

        val refresh = storage.getString(keyRefreshToken(provider)).orEmpty()
        val clientId = credentialFor(provider)
        if (refresh.isBlank() || !ProviderOAuthUtils.isConfiguredCredential(clientId)) return@withContext null

        val endpoint = when (provider) {
            ImportProvider.SPOTIFY -> "https://accounts.spotify.com/api/token"
            ImportProvider.YOUTUBE_MUSIC -> "https://oauth2.googleapis.com/token"
            ImportProvider.TIDAL -> "https://auth.tidal.com/v1/oauth2/token"
            ImportProvider.APPLE_MUSIC -> return@withContext null
        }

        val form = FormBody.Builder()
            .add("client_id", clientId)
            .add("grant_type", "refresh_token")
            .add("refresh_token", refresh)
            .build()
        val req = Request.Builder().url(endpoint).post(form).build()
        runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val json = JSONObject(resp.body?.string().orEmpty())
                val newAccess = json.optString("access_token")
                if (newAccess.isBlank()) return@use null
                val newRefresh = json.optString("refresh_token").ifBlank { refresh }
                val newExpiry = System.currentTimeMillis() + (json.optLong("expires_in", 3600L) - 60L).coerceAtLeast(60L) * 1000L
                storage.putString(keyAccessToken(provider), newAccess)
                storage.putString(keyRefreshToken(provider), newRefresh)
                storage.putLong(keyExpiresAt(provider), newExpiry)
                newAccess
            }
        }.getOrNull()
    }

    private fun fetchUserDisplayName(provider: ImportProvider, token: String): String? = when (provider) {
        ImportProvider.SPOTIFY -> getJson("https://api.spotify.com/v1/me", token)
            ?.let { it.optString("display_name").ifBlank { it.optString("id") } }?.ifBlank { null }
        ImportProvider.YOUTUBE_MUSIC -> getJson("https://www.googleapis.com/youtube/v3/channels?part=snippet&mine=true", token)
            ?.optJSONArray("items")?.optJSONObject(0)?.optJSONObject("snippet")?.optString("title")?.ifBlank { null }
        ImportProvider.TIDAL -> {
            val v2 = getJson("https://openapi.tidal.com/v2/users/me", token)
            val v1 = v2 ?: getJson("https://api.tidal.com/v1/users/me", token)
            val id = v1?.optJSONObject("data")?.optString("id")?.ifBlank { null }
                ?: v1?.optLong("id", 0L)?.takeIf { it > 0L }?.toString()
            if (!id.isNullOrBlank()) storage.putString(keyUserId(ImportProvider.TIDAL), id)
            v1?.optJSONObject("data")?.optJSONObject("attributes")?.optString("username")?.ifBlank { null }
                ?: v1?.optString("username")?.ifBlank { null }
                ?: v1?.optString("fullName")?.ifBlank { null }
        }
        ImportProvider.APPLE_MUSIC -> "Apple Music Listener"
    }

    // ---- Spotify API ----

    private fun fetchSpotifyPlaylists(token: String): List<ExternalPlaylistSummary> {
        val out = mutableListOf<ExternalPlaylistSummary>()
        getJson("https://api.spotify.com/v1/me/tracks?limit=1", token)?.optInt("total", 0)?.let { total ->
            if (total > 0) {
                out.add(
                    ExternalPlaylistSummary(
                        id = ProviderOAuthUtils.LIKED_ID_SPOTIFY,
                        provider = ImportProvider.SPOTIFY,
                        name = "Liked Songs",
                        ownerName = _sessions.value[ImportProvider.SPOTIFY]?.userDisplayName ?: "Spotify",
                        trackCount = total,
                        isLikedCollection = true,
                    )
                )
            }
        }
        var nextUrl: String? = "https://api.spotify.com/v1/me/playlists?limit=50"
        var pages = 0
        while (!nextUrl.isNullOrBlank() && pages < 5) {
            pages++
            val json = getJson(nextUrl, token) ?: break
            val items = json.optJSONArray("items") ?: break
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                val id = item.optString("id").takeIf { it.isNotBlank() } ?: continue
                val name = item.optString("name").ifBlank { "Untitled Playlist" }
                val owner = item.optJSONObject("owner")?.optString("display_name").orEmpty()
                val totalTracks = item.optJSONObject("tracks")?.optInt("total", 0) ?: 0
                val artwork = item.optJSONArray("images")?.optJSONObject(0)?.optString("url").orEmpty()
                out.add(ExternalPlaylistSummary(id, ImportProvider.SPOTIFY, name, owner, totalTracks, artwork))
            }
            nextUrl = json.optString("next").takeIf { it.isNotBlank() && it != "null" }
        }
        return out
    }

    private fun fetchSpotifyPlaylistTracks(token: String, playlistId: String): List<ExternalTrackMetadata> {
        val out = mutableListOf<ExternalTrackMetadata>()
        var nextUrl: String? = if (playlistId == ProviderOAuthUtils.LIKED_ID_SPOTIFY) {
            "https://api.spotify.com/v1/me/tracks?limit=50"
        } else {
            "https://api.spotify.com/v1/playlists/$playlistId/tracks?limit=100"
        }
        var pages = 0
        while (!nextUrl.isNullOrBlank() && pages < 5) {
            pages++
            val json = getJson(nextUrl, token) ?: break
            val items = json.optJSONArray("items") ?: break
            for (i in 0 until items.length()) {
                val trackObj = items.optJSONObject(i)?.optJSONObject("track") ?: continue
                val title = trackObj.optString("name").takeIf { it.isNotBlank() } ?: continue
                val artistsArr = trackObj.optJSONArray("artists")
                val artist = buildList {
                    if (artistsArr != null) {
                        for (a in 0 until artistsArr.length()) {
                            artistsArr.optJSONObject(a)?.optString("name")?.takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                }.joinToString(", ")
                val albumObj = trackObj.optJSONObject("album")
                out.add(
                    ExternalTrackMetadata(
                        title = title,
                        artist = artist,
                        album = albumObj?.optString("name").orEmpty(),
                        durationMs = trackObj.optLong("duration_ms", 0L),
                        artworkUrl = albumObj?.optJSONArray("images")?.optJSONObject(0)?.optString("url").orEmpty(),
                    )
                )
            }
            nextUrl = json.optString("next").takeIf { it.isNotBlank() && it != "null" }
        }
        return out
    }

    // ---- Apple MusicKit API ----

    private fun fetchAppleMusicPlaylists(userToken: String): List<ExternalPlaylistSummary> {
        val devToken = credentialFor(ImportProvider.APPLE_MUSIC)
        val out = mutableListOf<ExternalPlaylistSummary>()
        getAppleJson("https://api.music.apple.com/v1/me/library/songs?limit=1", devToken, userToken)
            ?.optJSONObject("meta")?.optInt("total", 0)?.let { total ->
                if (total > 0) {
                    out.add(
                        ExternalPlaylistSummary(
                            id = ProviderOAuthUtils.LIKED_ID_APPLE_MUSIC,
                            provider = ImportProvider.APPLE_MUSIC,
                            name = "Favorite Songs",
                            ownerName = "Apple Music",
                            trackCount = total,
                            isLikedCollection = true,
                        )
                    )
                }
            }

        var nextPath: String? = "/v1/me/library/playlists?limit=50"
        var pages = 0
        while (!nextPath.isNullOrBlank() && pages < 5) {
            pages++
            val url = if (nextPath.startsWith("http")) nextPath else "https://api.music.apple.com$nextPath"
            val json = getAppleJson(url, devToken, userToken) ?: break
            val data = json.optJSONArray("data") ?: break
            for (i in 0 until data.length()) {
                val item = data.optJSONObject(i) ?: continue
                val id = item.optString("id").takeIf { it.isNotBlank() } ?: continue
                val attrs = item.optJSONObject("attributes") ?: continue
                val name = attrs.optString("name").ifBlank { "Apple Music Playlist" }
                val rawArt = attrs.optJSONObject("artwork")?.optString("url").orEmpty()
                val art = rawArt.replace("{w}", "500").replace("{h}", "500")
                val trackTotal = attrs.optJSONObject("playParams")?.let {
                    getAppleJson("https://api.music.apple.com/v1/me/library/playlists/$id/tracks?limit=1", devToken, userToken)
                        ?.optJSONObject("meta")?.optInt("total", 0)
                } ?: 0
                out.add(ExternalPlaylistSummary(id, ImportProvider.APPLE_MUSIC, name, "Apple Music", trackTotal, art))
            }
            nextPath = json.optString("next").takeIf { it.isNotBlank() && it != "null" }
        }
        return out
    }

    private fun fetchAppleMusicPlaylistTracks(userToken: String, playlistId: String): List<ExternalTrackMetadata> {
        val devToken = credentialFor(ImportProvider.APPLE_MUSIC)
        val out = mutableListOf<ExternalTrackMetadata>()
        var nextPath: String? = if (playlistId == ProviderOAuthUtils.LIKED_ID_APPLE_MUSIC) {
            "/v1/me/library/songs?limit=100"
        } else {
            "/v1/me/library/playlists/$playlistId/tracks?limit=100"
        }
        var pages = 0
        while (!nextPath.isNullOrBlank() && pages < 4) {
            pages++
            val url = if (nextPath.startsWith("http")) nextPath else "https://api.music.apple.com$nextPath"
            val json = getAppleJson(url, devToken, userToken) ?: break
            val data = json.optJSONArray("data") ?: break
            for (i in 0 until data.length()) {
                val attrs = data.optJSONObject(i)?.optJSONObject("attributes") ?: continue
                val title = attrs.optString("name").takeIf { it.isNotBlank() } ?: continue
                val rawArt = attrs.optJSONObject("artwork")?.optString("url").orEmpty()
                out.add(
                    ExternalTrackMetadata(
                        title = title,
                        artist = attrs.optString("artistName"),
                        album = attrs.optString("albumName"),
                        durationMs = attrs.optLong("durationInMillis", 0L),
                        artworkUrl = rawArt.replace("{w}", "400").replace("{h}", "400"),
                    )
                )
            }
            nextPath = json.optString("next").takeIf { it.isNotBlank() && it != "null" }
        }
        return out
    }

    // ---- YouTube Data API v3 ----

    private fun fetchYouTubePlaylists(token: String): List<ExternalPlaylistSummary> {
        val out = mutableListOf<ExternalPlaylistSummary>()
        getJson("https://www.googleapis.com/youtube/v3/videos?part=id&myRating=like&maxResults=1", token)
            ?.optJSONObject("pageInfo")?.optInt("totalResults", 0)?.let { total ->
                if (total > 0) {
                    out.add(
                        ExternalPlaylistSummary(
                            id = ProviderOAuthUtils.LIKED_ID_YOUTUBE,
                            provider = ImportProvider.YOUTUBE_MUSIC,
                            name = "Liked Music",
                            ownerName = _sessions.value[ImportProvider.YOUTUBE_MUSIC]?.userDisplayName ?: "YouTube Music",
                            trackCount = total,
                            isLikedCollection = true,
                        )
                    )
                }
            }
        val json = getJson("https://www.googleapis.com/youtube/v3/playlists?part=snippet,contentDetails&mine=true&maxResults=50", token)
        val items = json?.optJSONArray("items")
        if (items != null) {
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                val id = item.optString("id").takeIf { it.isNotBlank() } ?: continue
                val snippet = item.optJSONObject("snippet") ?: continue
                val title = snippet.optString("title").ifBlank { "YouTube Playlist" }
                val owner = snippet.optString("channelTitle").ifBlank { "YouTube Music" }
                val count = item.optJSONObject("contentDetails")?.optInt("itemCount", 0) ?: 0
                val thumbs = snippet.optJSONObject("thumbnails")
                val art = thumbs?.optJSONObject("high")?.optString("url").orEmpty()
                    .ifBlank { thumbs?.optJSONObject("medium")?.optString("url").orEmpty() }
                out.add(ExternalPlaylistSummary(id, ImportProvider.YOUTUBE_MUSIC, title, owner, count, art))
            }
        }
        return out
    }

    private fun fetchYouTubePlaylistTracks(token: String, playlistId: String): List<ExternalTrackMetadata> {
        val out = mutableListOf<ExternalTrackMetadata>()
        val baseUrl = if (playlistId == ProviderOAuthUtils.LIKED_ID_YOUTUBE) {
            "https://www.googleapis.com/youtube/v3/videos?part=snippet&myRating=like&maxResults=50"
        } else {
            "https://www.googleapis.com/youtube/v3/playlistItems?part=snippet,contentDetails&playlistId=$playlistId&maxResults=50"
        }
        var pageToken: String? = null
        var pages = 0
        while (pages < 4) {
            pages++
            val url = if (pageToken.isNullOrBlank()) baseUrl else "$baseUrl&pageToken=$pageToken"
            val json = getJson(url, token) ?: break
            val items = json.optJSONArray("items") ?: break
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                val snippet = item.optJSONObject("snippet") ?: continue
                val title = snippet.optString("title").takeIf { it.isNotBlank() && it != "Deleted video" && it != "Private video" } ?: continue
                val artist = snippet.optString("videoOwnerChannelTitle")
                    .ifBlank { snippet.optString("channelTitle") }
                    .removeSuffix(" - Topic")
                val videoId = if (playlistId == ProviderOAuthUtils.LIKED_ID_YOUTUBE) {
                    item.optString("id")
                } else {
                    item.optJSONObject("contentDetails")?.optString("videoId").orEmpty()
                }
                val thumbs = snippet.optJSONObject("thumbnails")
                val art = thumbs?.optJSONObject("high")?.optString("url").orEmpty()
                    .ifBlank { thumbs?.optJSONObject("medium")?.optString("url").orEmpty() }
                out.add(
                    ExternalTrackMetadata(
                        title = title,
                        artist = artist,
                        artworkUrl = art,
                        directYouTubeVideoId = videoId.takeIf { it.isNotBlank() },
                    )
                )
            }
            pageToken = json.optString("nextPageToken").takeIf { it.isNotBlank() && it != "null" } ?: break
        }
        return out
    }

    // ---- Tidal Official API ----

    private fun fetchTidalPlaylists(token: String): List<ExternalPlaylistSummary> {
        val userId = storage.getString(keyUserId(ImportProvider.TIDAL))
            ?: run {
                fetchUserDisplayName(ImportProvider.TIDAL, token)
                storage.getString(keyUserId(ImportProvider.TIDAL))
            }.orEmpty()
        if (userId.isBlank()) return emptyList()

        val out = mutableListOf<ExternalPlaylistSummary>()
        getJson("https://api.tidal.com/v1/users/$userId/favorites/tracks?limit=1&countryCode=US", token)
            ?.optInt("totalNumberOfItems", 0)?.let { total ->
                if (total > 0) {
                    out.add(
                        ExternalPlaylistSummary(
                            id = ProviderOAuthUtils.LIKED_ID_TIDAL,
                            provider = ImportProvider.TIDAL,
                            name = "My Tracks",
                            ownerName = "Tidal",
                            trackCount = total,
                            isLikedCollection = true,
                        )
                    )
                }
            }

        val plJson = getJson("https://api.tidal.com/v1/users/$userId/playlists?limit=50&countryCode=US", token)
        val items = plJson?.optJSONArray("items")
        if (items != null) {
            for (i in 0 until items.length()) {
                val p = items.optJSONObject(i) ?: continue
                val uuid = p.optString("uuid").takeIf { it.isNotBlank() } ?: continue
                val title = p.optString("title").ifBlank { "Tidal Playlist" }
                val tracks = p.optInt("numberOfTracks", 0)
                val imgUuid = p.optString("squareImage").ifBlank { p.optString("image") }
                val art = if (imgUuid.isNotBlank()) "https://resources.tidal.com/images/${imgUuid.replace('-', '/')}/640x640.jpg" else ""
                out.add(ExternalPlaylistSummary(uuid, ImportProvider.TIDAL, title, "Tidal", tracks, art))
            }
        }
        return out
    }

    private fun fetchTidalPlaylistTracks(token: String, playlistId: String): List<ExternalTrackMetadata> {
        val userId = storage.getString(keyUserId(ImportProvider.TIDAL)).orEmpty()
        val url = if (playlistId == ProviderOAuthUtils.LIKED_ID_TIDAL) {
            "https://api.tidal.com/v1/users/$userId/favorites/tracks?limit=100&countryCode=US"
        } else {
            "https://api.tidal.com/v1/playlists/$playlistId/tracks?limit=100&countryCode=US"
        }
        val json = getJson(url, token) ?: return emptyList()
        val items = json.optJSONArray("items") ?: return emptyList()
        return buildList {
            for (i in 0 until items.length()) {
                val raw = items.optJSONObject(i) ?: continue
                val t = raw.optJSONObject("item") ?: raw
                val title = t.optString("title").takeIf { it.isNotBlank() } ?: continue
                val artist = t.optJSONObject("artist")?.optString("name").orEmpty()
                    .ifBlank { t.optJSONArray("artists")?.optJSONObject(0)?.optString("name").orEmpty() }
                val albumObj = t.optJSONObject("album")
                val coverUuid = albumObj?.optString("cover").orEmpty()
                val art = if (coverUuid.isNotBlank()) "https://resources.tidal.com/images/${coverUuid.replace('-', '/')}/640x640.jpg" else ""
                add(
                    ExternalTrackMetadata(
                        title = title,
                        artist = artist,
                        album = albumObj?.optString("title").orEmpty(),
                        durationMs = t.optLong("duration", 0L) * 1000L,
                        artworkUrl = art,
                    )
                )
            }
        }
    }

    // ---- HTTP helpers ----

    private fun getJson(url: String, bearerToken: String): JSONObject? {
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $bearerToken")
            .header("Accept", "application/json")
            .build()
        return runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                if (resp.code == 401) throw SecurityException("Authentication expired. Please sign in again.")
                if (!resp.isSuccessful) return@use null
                JSONObject(resp.body?.string().orEmpty())
            }
        }.getOrNull()
    }

    private fun getAppleJson(url: String, developerToken: String, musicUserToken: String): JSONObject? {
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $developerToken")
            .header("Music-User-Token", musicUserToken)
            .header("Accept", "application/json")
            .build()
        return runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                if (resp.code == 401 || resp.code == 403) throw SecurityException("Apple Music authorization expired. Please sign in again.")
                if (!resp.isSuccessful) return@use null
                JSONObject(resp.body?.string().orEmpty())
            }
        }.getOrNull()
    }

    private fun clearPendingAuth(provider: ImportProvider) {
        storage.removeKeys(keyPendingState(provider), keyPendingVerifier(provider))
    }

    private inline fun updateSession(
        provider: ImportProvider,
        transform: (ProviderSessionState) -> ProviderSessionState,
    ) {
        _sessions.update { map ->
            val current = map[provider] ?: ProviderSessionState(provider, isConfigured = isProviderConfigured(provider))
            map + (provider to transform(current))
        }
    }

    private fun keyAccessToken(p: ImportProvider) = "${p.id}_access_token"
    private fun keyRefreshToken(p: ImportProvider) = "${p.id}_refresh_token"
    private fun keyExpiresAt(p: ImportProvider) = "${p.id}_expires_at"
    private fun keyDisplayName(p: ImportProvider) = "${p.id}_display_name"
    private fun keyUserId(p: ImportProvider) = "${p.id}_user_id"
    private fun keyPendingState(p: ImportProvider) = "${p.id}_pending_state"
    private fun keyPendingVerifier(p: ImportProvider) = "${p.id}_pending_verifier"
}
