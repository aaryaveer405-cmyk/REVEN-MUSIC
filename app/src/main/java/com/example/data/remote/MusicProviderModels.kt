package com.example.data.remote

import android.content.Intent
import android.net.Uri
import android.util.Base64
import com.example.domain.model.Track
import java.security.MessageDigest
import java.security.SecureRandom

enum class ImportProvider(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val collectionHint: String,
    val supportsSync: Boolean = false,
) {
    SPOTIFY(
        id = "spotify",
        displayName = "Spotify",
        subtitle = "Liked Songs and playlists",
        collectionHint = "Liked Songs & playlists",
    ),
    APPLE_MUSIC(
        id = "apple_music",
        displayName = "Apple Music",
        subtitle = "Library playlists and Favorite Songs",
        collectionHint = "Library playlists & Favorite Songs",
    ),
    YOUTUBE_MUSIC(
        id = "youtube_music",
        displayName = "YouTube Music",
        subtitle = "Liked music and playlists · also supports sync",
        collectionHint = "Liked Music & playlists",
        supportsSync = true,
    ),
    TIDAL(
        id = "tidal",
        displayName = "Tidal",
        subtitle = "My Tracks and your playlists",
        collectionHint = "My Tracks & playlists",
    ),
}

data class ExternalPlaylistSummary(
    val id: String,
    val provider: ImportProvider,
    val name: String,
    val ownerName: String,
    val trackCount: Int,
    val artworkUrl: String = "",
    val isLikedCollection: Boolean = false,
)

data class ExternalTrackMetadata(
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val artworkUrl: String = "",
    val directYouTubeVideoId: String? = null,
)

data class ProviderSessionState(
    val provider: ImportProvider,
    val isConfigured: Boolean = false,
    val isSignedIn: Boolean = false,
    val isLoading: Boolean = false,
    val userDisplayName: String? = null,
    val playlists: List<ExternalPlaylistSummary> = emptyList(),
    val errorMessage: String? = null,
)

sealed interface ProviderAuthLaunch {
    data class BrowserIntent(val intent: Intent) : ProviderAuthLaunch
    data class AppleMusicKit(val developerToken: String) : ProviderAuthLaunch
    data class Unavailable(val provider: ImportProvider, val message: String) : ProviderAuthLaunch
}

sealed interface ProviderAuthCallbackResult {
    data class Authenticated(val provider: ImportProvider, val displayName: String?) : ProviderAuthCallbackResult
    data class Cancelled(val provider: ImportProvider, val reason: String) : ProviderAuthCallbackResult
    data class Error(val provider: ImportProvider?, val message: String) : ProviderAuthCallbackResult
}

data class ResolvedExternalImport(
    val resolvedTracks: List<Track>,
    val failedQueries: List<String>,
)

object ProviderOAuthUtils {
    const val REDIRECT_SPOTIFY = "reven://callback/spotify"
    const val REDIRECT_YOUTUBE = "reven://callback/youtube"
    const val REDIRECT_TIDAL = "reven://callback/tidal"

    const val LIKED_ID_SPOTIFY = "__spotify_liked_songs__"
    const val LIKED_ID_APPLE_MUSIC = "__apple_music_library_songs__"
    const val LIKED_ID_YOUTUBE = "__youtube_liked_music__"
    const val LIKED_ID_TIDAL = "__tidal_my_tracks__"

    fun isConfiguredCredential(value: String?): Boolean {
        val cleaned = value?.trim().orEmpty()
        return cleaned.isNotBlank() &&
            !cleaned.endsWith("_PLACEHOLDER", ignoreCase = true) &&
            !cleaned.startsWith("MY_", ignoreCase = true) &&
            !cleaned.startsWith("YOUR_", ignoreCase = true)
    }

    fun generateCodeVerifier(): String {
        val bytes = ByteArray(64)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    fun generateCodeChallengeS256(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    fun generateState(): String {
        val bytes = ByteArray(24)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    fun detectProviderFromCallbackUri(uri: Uri?): ImportProvider? {
        if (uri == null) return null
        if (!uri.scheme.equals("reven", ignoreCase = true) ||
            !uri.host.equals("callback", ignoreCase = true)
        ) {
            return null
        }
        val path = uri.path.orEmpty().lowercase()
        return when {
            path.contains("spotify") -> ImportProvider.SPOTIFY
            path.contains("youtube") || path.contains("google") -> ImportProvider.YOUTUBE_MUSIC
            path.contains("tidal") -> ImportProvider.TIDAL
            else -> null
        }
    }

    fun buildSpotifyAuthUri(clientId: String, state: String, codeChallenge: String): Uri =
        Uri.parse("https://accounts.spotify.com/authorize").buildUpon()
            .appendQueryParameter("client_id", clientId.trim())
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", REDIRECT_SPOTIFY)
            .appendQueryParameter(
                "scope",
                "playlist-read-private playlist-read-collaborative user-library-read user-read-private",
            )
            .appendQueryParameter("state", state)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("code_challenge", codeChallenge)
            .appendQueryParameter("show_dialog", "true")
            .build()

    fun buildYouTubeAuthUri(clientId: String, state: String, codeChallenge: String): Uri =
        Uri.parse("https://accounts.google.com/o/oauth2/v2/auth").buildUpon()
            .appendQueryParameter("client_id", clientId.trim())
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", REDIRECT_YOUTUBE)
            .appendQueryParameter("scope", "https://www.googleapis.com/auth/youtube.readonly")
            .appendQueryParameter("state", state)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("code_challenge", codeChallenge)
            .appendQueryParameter("access_type", "offline")
            .appendQueryParameter("prompt", "consent")
            .build()

    fun buildTidalAuthUri(clientId: String, state: String, codeChallenge: String): Uri =
        Uri.parse("https://login.tidal.com/authorize").buildUpon()
            .appendQueryParameter("client_id", clientId.trim())
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", REDIRECT_TIDAL)
            .appendQueryParameter("scope", "user.read playlists.read collection.read")
            .appendQueryParameter("state", state)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("code_challenge", codeChallenge)
            .build()
}
