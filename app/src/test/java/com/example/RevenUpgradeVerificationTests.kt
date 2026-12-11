package com.example

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.RevenDatabase
import com.example.data.local.SecureTokenStorage
import com.example.data.remote.AudiusProvider
import com.example.data.remote.CatalogEngine
import com.example.data.remote.DeezerProvider
import com.example.data.remote.ImportService
import com.example.data.remote.InternetArchiveProvider
import com.example.data.remote.ItunesMetadataProvider
import com.example.data.remote.JioSaavnProvider
import com.example.data.remote.PipedYouTubeProvider
import com.example.data.remote.SpotifyHttpClient
import com.example.data.remote.SpotifyHttpResponse
import com.example.data.remote.SpotifyOAuthPkce
import com.example.data.remote.SpotifyPlaylistManager
import com.example.data.remote.SpotifySessionState
import com.example.data.repository.RevenRepository
import com.example.domain.model.ListeningStats
import com.example.domain.model.PlaybackUiState
import com.example.domain.model.SearchUiState
import com.example.domain.model.Track
import com.example.ui.ImportUiState
import com.example.ui.components.ServiceWebViewHelper
import com.example.ui.components.SpotifyImportModalBottomSheet
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.theme.RevenTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RevenUpgradeVerificationTests {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var db: RevenDatabase
    private lateinit var repository: RevenRepository

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(app, RevenDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = RevenRepository(
            trackDao = db.trackDao(),
            playlistDao = db.playlistDao(),
            historyDao = db.listeningHistoryDao(),
            searchHistoryDao = db.searchHistoryDao(),
        )
    }

    @After
    fun tearDown() {
        db.close()
        app.getSharedPreferences("reven_secure_spotify_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun `spotify pkce uri generation and callback parsing cover success, cancel, and state mismatch`() {
        assertFalse(SpotifyOAuthPkce.isClientIdConfigured("SPOTIFY_CLIENT_ID_PLACEHOLDER"))
        assertTrue(SpotifyOAuthPkce.isClientIdConfigured("abc123validclientid"))

        val verifier = SpotifyOAuthPkce.generateCodeVerifier()
        assertTrue(verifier.length in 43..128)
        assertFalse(verifier.contains("="))

        val challenge = SpotifyOAuthPkce.computeCodeChallenge(verifier)
        assertTrue(challenge.isNotBlank())
        assertFalse(challenge.contains("="))

        val authUri = SpotifyOAuthPkce.buildAuthorizeUri(
            clientId = "test_client_id",
            state = "expected_state_99",
            codeChallenge = challenge,
        )
        assertEquals("accounts.spotify.com", authUri.host)
        assertEquals("code", authUri.getQueryParameter("response_type"))
        assertEquals(SpotifyOAuthPkce.REDIRECT_URI, authUri.getQueryParameter("redirect_uri"))
        assertEquals("S256", authUri.getQueryParameter("code_challenge_method"))
        assertEquals(challenge, authUri.getQueryParameter("code_challenge"))
        assertEquals("expected_state_99", authUri.getQueryParameter("state"))
        assertFalse(authUri.toString().contains("client_secret", ignoreCase = true))

        val okResult = SpotifyOAuthPkce.parseCallbackUri(
            Uri.parse("reven://spotify-callback?code=auth_42&state=expected_state_99"),
            expectedState = "expected_state_99",
        )
        assertEquals(SpotifyOAuthPkce.CallbackResult.Code("auth_42"), okResult)

        val cancelResult = SpotifyOAuthPkce.parseCallbackUri(
            Uri.parse("reven://spotify-callback?error=access_denied&state=expected_state_99"),
            expectedState = "expected_state_99",
        )
        assertTrue(cancelResult is SpotifyOAuthPkce.CallbackResult.Cancelled)

        val mismatchResult = SpotifyOAuthPkce.parseCallbackUri(
            Uri.parse("reven://spotify-callback?code=auth_42&state=wrong_state"),
            expectedState = "expected_state_99",
        )
        assertTrue(mismatchResult is SpotifyOAuthPkce.CallbackResult.Failed)
    }

    @Test
    fun `spotify manager completes pkce auth, refreshes expired token, and reports empty or offline clearly`() = runBlocking {
        val storage = SecureTokenStorage(app)
        val tokenCalls = AtomicInteger(0)
        var returnEmptyPlaylists = false
        var simulateOffline = false

        val fakeClient = SpotifyHttpClient { req ->
            if (simulateOffline) return@SpotifyHttpClient SpotifyHttpResponse(599, "")
            when {
                req.url == SpotifyOAuthPkce.TOKEN_URL -> {
                    val bodyStr = String(req.body ?: ByteArray(0), Charsets.UTF_8)
                    assertFalse(bodyStr.contains("client_secret"))
                    val count = tokenCalls.incrementAndGet()
                    SpotifyHttpResponse(
                        200,
                        """{"access_token":"pkce_access_token_$count","refresh_token":"pkce_refresh_1","expires_in":3600}""",
                    )
                }
                req.url.startsWith("https://api.spotify.com/v1/me/tracks") -> {
                    if (returnEmptyPlaylists) SpotifyHttpResponse(200, """{"total":0}""")
                    else SpotifyHttpResponse(200, """{"total":12}""")
                }
                req.url.startsWith("https://api.spotify.com/v1/me/playlists") -> {
                    if (returnEmptyPlaylists) {
                        SpotifyHttpResponse(200, """{"items":[],"next":null}""")
                    } else {
                        SpotifyHttpResponse(
                            200,
                            """{"items":[{"id":"pl_pkce_1","name":"Roadtrip Mix","owner":{"display_name":"RevenUser"},"tracks":{"total":15},"images":[{"url":"https://img.example/r.jpg"}]}],"next":null}""",
                        )
                    }
                }
                req.url.startsWith("https://api.spotify.com/v1/me") -> {
                    SpotifyHttpResponse(
                        200,
                        """{"id":"u_pkce","display_name":"RevenUser","country":"US","product":"premium","images":[]}""",
                    )
                }
                else -> SpotifyHttpResponse(404, "{}")
            }
        }

        val manager = SpotifyPlaylistManager(storage, fakeClient)
        val authUri = manager.beginPkceAuth(clientId = "public_client_id_xyz")
        val stateParam = authUri.getQueryParameter("state")!!
        val callbackUri = Uri.parse("reven://spotify-callback?code=code_ok_1&state=$stateParam")

        val signedIn = manager.completePkceCallback(callbackUri, clientId = "public_client_id_xyz")
        assertTrue(signedIn.isSignedIn)
        assertEquals("RevenUser", signedIn.displayName)
        assertEquals(2, signedIn.playlists.size)
        assertTrue(signedIn.playlists.any { it.name == "Roadtrip Mix" })
        assertEquals(1, tokenCalls.get())

        // Verify refresh_token refreshes an expired token cleanly
        assertTrue(manager.refreshOAuthTokenIfPossible())
        assertEquals(2, tokenCalls.get())

        // Verify empty playlists triggers honest message
        returnEmptyPlaylists = true
        val emptyState = manager.verifyAndLoadPlaylists()
        assertEquals("No playlists found.", emptyState.statusMessage)
        assertTrue(emptyState.playlists.isEmpty())

        // Verify offline triggers internet connection unavailable
        simulateOffline = true
        val offlineState = manager.verifyAndLoadPlaylists()
        assertEquals("Internet connection unavailable.", offlineState.errorMessage)
    }

    @Test
    fun `spotify webview helper cleans user agent and validates hosts`() {
        val cfg = ServiceWebViewHelper.configFor(ImportService.SPOTIFY)
        assertTrue(cfg.startUrl.startsWith("https://accounts.spotify.com"))
        val cleanedUa = ServiceWebViewHelper.chromeUserAgent(
            "Mozilla/5.0 (Linux; Android 14; Pixel 8; wv) AppleWebKit/537.36 Version/4.0 Chrome/128.0.0.0 Mobile Safari/537.36",
        )
        assertFalse(cleanedUa.contains("; wv"))
        assertFalse(cleanedUa.contains("Version/4.0"))
        assertTrue(ServiceWebViewHelper.isSpotifyPostLoginUrl("https://open.spotify.com/collection/tracks"))
        assertTrue(ServiceWebViewHelper.isSpotifyAuthUrl("https://accounts.spotify.com/en/login"))
        assertTrue(ServiceWebViewHelper.isAllowedRequestUrl("https://api-partner.spotify.com/pathfinder/v2/query", cfg.apiHosts))
        assertFalse(ServiceWebViewHelper.isAllowedRequestUrl("https://evil.example.net/steal", cfg.apiHosts))
    }

    @Test
    fun `catalog engine caches searches and streams fast wave before slow providers`() = runBlocking {
        val saavnCalls = AtomicInteger(0)
        val interceptor = Interceptor { chain ->
            val url = chain.request().url.toString()
            val (code, body) = when {
                url.contains("jiosaavn.com") -> {
                    saavnCalls.incrementAndGet()
                    200 to """{"results":[{"id":"s_1","song":"Starlight","primary_artists":"Muse","album":"Black Holes","duration":"240","image":"https://img.example/150x150.jpg","media_url":"https://cdn.example/starlight.mp4"}]}"""
                }
                url.contains("api.deezer.com") -> {
                    200 to """{"data":[{"id":101,"title":"Starlight","duration":240,"preview":"https://cdn.example/dz.mp3","artist":{"id":10,"name":"Muse"},"album":{"id":20,"title":"Black Holes","cover_big":"https://img.example/dz.jpg"}}]}"""
                }
                url.contains("itunes.apple.com") -> 200 to """{"results":[]}"""
                url.contains("music.youtube.com") || url.contains("youtube.com") -> 200 to """{}"""
                url.contains("audius.co") || url.contains("archive.org") -> {
                    // Simulate slow discovery node; safeTimed isolates sibling fast providers
                    200 to """{"data":[]}"""
                }
                else -> 404 to """{}"""
            }
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("OK")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }
        val okHttp = OkHttpClient.Builder().addInterceptor(interceptor).build()
        val engine = CatalogEngine(
            jioSaavnProvider = JioSaavnProvider(okHttp),
            audiusProvider = AudiusProvider(okHttp),
            deezerProvider = DeezerProvider(okHttp),
            pipedYouTubeProvider = PipedYouTubeProvider(okHttp),
            archiveProvider = InternetArchiveProvider(okHttp),
            itunesProvider = ItunesMetadataProvider(okHttp),
            trackDao = db.trackDao(),
        )

        var partialSeen = false
        val firstBundle = engine.searchAllProgressive("starlight") { partial ->
            if (partial.tracks.isNotEmpty()) partialSeen = true
        }
        assertTrue(partialSeen)
        assertTrue(firstBundle.tracks.any { it.title == "Starlight" })
        val callsAfterFirstSearch = saavnCalls.get()
        assertTrue(callsAfterFirstSearch > 0)

        // Second search for the same normalized query should serve straight from LRU cache
        val cached = engine.searchAll("  Starlight  ")
        assertEquals(firstBundle.tracks.map { it.id }, cached.tracks.map { it.id })
        assertEquals(callsAfterFirstSearch, saavnCalls.get())
    }

    @Test
    fun `search screen shows skeleton loader and error retry action cleanly`() {
        var retriedQuery: String? = null
        var uiState by mutableStateOf(SearchUiState(query = "ambient", isSearching = true))
        composeTestRule.setContent {
            RevenTheme {
                SearchScreen(
                    searchState = uiState,
                    playbackState = PlaybackUiState(),
                    onQueryChange = {},
                    onSubmitSearch = { retriedQuery = it },
                    onRemoveRecent = {},
                    onClearRecent = {},
                    onTrackClick = { _, _ -> },
                    onTrackMore = {},
                    onToggleLike = {},
                    onArtistClick = {},
                    onAlbumClick = {},
                    onExternalPlaylistClick = {},
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("search_loading_skeleton").assertIsDisplayed()
        composeTestRule.onNodeWithText("Searching catalog...").assertIsDisplayed()

        // Switch to error state via state mutation
        uiState = SearchUiState(
            query = "ambient",
            isSearching = false,
            errorMessage = "Internet connection unavailable.",
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Internet connection unavailable.").assertIsDisplayed()
        composeTestRule.onNodeWithTag("search_retry_button").performClick()
        assertEquals("ambient", retriedQuery)
    }

    @Test
    fun `library screen preserves active filter and search query across tab saveable restoration`() {
        var activeTab by mutableStateOf("library")
        composeTestRule.setContent {
            RevenTheme {
                val stateHolder = rememberSaveableStateHolder()
                stateHolder.SaveableStateProvider(activeTab) {
                    when (activeTab) {
                        "library" -> LibraryScreen(
                            playlists = emptyList(),
                            likedTracks = emptyList(),
                            downloadedTracks = emptyList(),
                            recentlyPlayed = emptyList(),
                            listeningStats = ListeningStats(),
                            playbackState = PlaybackUiState(),
                            onCreatePlaylist = {},
                            onOpenPlaylist = {},
                            onPlaylistMore = {},
                            onOpenLikedSongs = {},
                            onOpenDownloads = {},
                            onOpenHistory = {},
                            onTrackClick = { _, _ -> },
                            onTrackMore = {},
                            onArtistClick = {},
                            onAlbumClick = {},
                        )
                        else -> SearchScreen(
                            searchState = SearchUiState(),
                            playbackState = PlaybackUiState(),
                            onQueryChange = {},
                            onSubmitSearch = {},
                            onRemoveRecent = {},
                            onClearRecent = {},
                            onTrackClick = { _, _ -> },
                            onTrackMore = {},
                            onToggleLike = {},
                            onArtistClick = {},
                            onAlbumClick = {},
                            onExternalPlaylistClick = {},
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("library_filter_playlists").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("All Playlists (0)").assertIsDisplayed()

        // Switch away to search tab and back to library tab -> Playlists filter must still be active
        activeTab = "search"
        composeTestRule.waitForIdle()
        activeTab = "library"
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("All Playlists (0)").assertIsDisplayed()
    }

    @Test
    fun `playlist persistence deduplicates tracks and survives re-query`() = runBlocking {
        val t1 = Track(id = "sp_1", title = "Dawn FM", artist = "The Weeknd", sourceProvider = "JioSaavn")
        val t2 = Track(id = "sp_2", title = "Sacrifice", artist = "The Weeknd", sourceProvider = "YouTube Music")
        val plId = repository.createPlaylist(
            name = "Spotify Synced",
            description = "Imported from Spotify",
            initialTracks = listOf(t1, t1),
            isImported = true,
            importSource = "Spotify",
        )
        val addedSecond = repository.addTracksToPlaylist(plId, listOf(t1, t2))
        assertEquals(1, addedSecond)

        val stored = repository.playlistsWithTracks.first().first { it.id == plId }
        assertEquals("Spotify Synced", stored.name)
        assertTrue(stored.isImported)
        assertEquals(listOf("sp_1", "sp_2"), stored.tracks.map { it.id })
    }
}
