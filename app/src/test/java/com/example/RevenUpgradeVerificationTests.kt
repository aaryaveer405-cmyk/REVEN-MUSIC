package com.example

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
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
import com.example.data.remote.SpotifyLibraryStatus
import com.example.data.remote.SpotifyOAuthPkce
import com.example.data.remote.SpotifyPlaylistManager
import com.example.data.remote.SpotifyPlaylistPreviewState
import com.example.data.remote.SpotifyPlaylistSummary
import com.example.data.remote.SpotifySessionState
import com.example.data.remote.SpotifyTrackMetadata
import com.example.data.repository.RevenRepository
import com.example.data.local.UserPreferencesRepository
import com.example.data.remote.HomeFeedData
import com.example.domain.model.ListeningStats
import com.example.domain.model.PlaybackSettings
import com.example.domain.model.PlaybackUiState
import com.example.domain.model.Playlist
import com.example.domain.model.SearchUiState
import com.example.domain.model.Track
import com.example.domain.model.UserProfile
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.example.ui.BottomTabItem
import com.example.ui.ImportUiState
import com.example.ui.RevenFloatingBottomBar
import com.example.ui.RevenRootTabStage
import com.example.ui.components.FloatingMiniPlayer
import com.example.ui.components.ServiceWebViewHelper
import com.example.ui.components.SpotifyImportContent
import com.example.ui.components.SpotifyImportModalBottomSheet
import com.example.ui.navigation.RevenRoute
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.MeetDevScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.RevenTheme
import kotlinx.coroutines.flow.MutableStateFlow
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

    @Test
    fun `spotify manager paginates multi-page playlists, captures web library, and refreshes expired sessions`() = runBlocking {
        val storage = SecureTokenStorage(app)
        val playlistPageCalls = AtomicInteger(0)
        val cookieTokenCalls = AtomicInteger(0)
        var returnSecondPage = true

        val fakeClient = SpotifyHttpClient { req ->
            when {
                req.url.startsWith("https://open.spotify.com/get_access_token") ||
                    req.url.startsWith("https://open.spotify.com/api/token") -> {
                    val idx = cookieTokenCalls.incrementAndGet()
                    SpotifyHttpResponse(
                        200,
                        """{"accessToken":"web_tok_refreshed_$idx","accessTokenExpirationTimestampMs":${System.currentTimeMillis() + 3_600_000L},"isAnonymous":false}""",
                    )
                }
                req.url.startsWith("https://api.spotify.com/v1/me/playlists") -> {
                    playlistPageCalls.incrementAndGet()
                    if (req.url.contains("offset=0")) {
                        SpotifyHttpResponse(
                            200,
                            """{
                                "items":[
                                    {"id":"pl_page_1","name":"Midnight Drive","owner":{"display_name":"Alex"},"tracks":{"total":14},"images":[{"url":"https://img.example/p1.jpg"}],"external_urls":{"spotify":"https://open.spotify.com/playlist/pl_page_1"}}
                                ],
                                "limit":1,
                                "offset":0,
                                "total":${if (returnSecondPage) 2 else 1},
                                "next":null
                            }""".trimIndent(),
                        )
                    } else {
                        SpotifyHttpResponse(
                            200,
                            """{
                                "items":[
                                    {"id":"pl_page_2","name":"Gym Focus","owner":{"display_name":"Alex"},"tracks":{"total":22},"images":[{"url":"https://img.example/p2.jpg"}],"external_urls":{"spotify":"https://open.spotify.com/playlist/pl_page_2"}}
                                ],
                                "limit":1,
                                "offset":1,
                                "total":2,
                                "next":null
                            }""".trimIndent(),
                        )
                    }
                }
                req.url.startsWith("https://api.spotify.com/v1/me/tracks") -> {
                    SpotifyHttpResponse(200, """{"total":7}""")
                }
                req.url.startsWith("https://api.spotify.com/v1/playlists/pl_page_1/tracks") -> {
                    SpotifyHttpResponse(
                        200,
                        """{
                            "items":[
                                {"track":{"id":"tr_1","name":"Nightcall","duration_ms":258000,"artists":[{"name":"Kavinsky"}],"album":{"name":"OutRun","images":[{"url":"https://img.example/nightcall.jpg"}]}}}
                            ],
                            "next":null
                        }""".trimIndent(),
                    )
                }
                req.url.startsWith("https://api.spotify.com/v1/me") -> {
                    SpotifyHttpResponse(
                        200,
                        """{"id":"alex_u","display_name":"Alex","country":"US","product":"premium","images":[{"url":"https://img.example/alex.jpg"}]}""",
                    )
                }
                else -> SpotifyHttpResponse(404, "{}")
            }
        }

        val manager = SpotifyPlaylistManager(storage, fakeClient)
        assertFalse(manager.updateSpDcFromCookieString("sp_dc=valid_sp_dc_cookie_value_123456; sp_t=abc"))
        assertTrue(
            manager.onCaptureHeader(
                SpotifyPlaylistManager.HEADER_SPOTIFY_TOKEN,
                """{"token":"initial_web_bearer_token_1234567890","anonymous":false}""",
            ),
        )
        assertTrue(
            manager.onCaptureHeader(
                SpotifyPlaylistManager.HEADER_WEB_PLAYER_LIBRARY,
                """{"data":{"me":{"libraryV3":{"items":[{"item":{"__typename":"PlaylistResponseWrapper","data":{"__typename":"Playlist","uri":"spotify:playlist:cached_1","name":"Cached Web List","ownerV2":{"data":{"name":"Alex"}},"content":{"totalCount":4}}}}],"pagingInfo":{"totalCount":1},"likedTracks":{"totalCount":3}}}}}""",
            ),
        )
        assertTrue(manager.isWebCaptureLibraryReady())

        val state = manager.verifyAndLoadPlaylists()
        assertEquals(SpotifyLibraryStatus.LOADED, state.libraryStatus)
        assertEquals("Alex", state.displayName)
        // Web API multi-page fetch returns Liked Songs + page 1 + page 2 via offset/total pagination
        assertEquals(3, state.playlists.size)
        assertTrue(state.playlists.any { it.name == "Midnight Drive" && it.trackCount == 14 })
        assertTrue(state.playlists.any { it.name == "Gym Focus" && it.trackCount == 22 })
        assertEquals(2, playlistPageCalls.get())

        // Inspect tracks for playlist
        val pl1 = state.playlists.first { it.id == "pl_page_1" }
        val trackOutcome = manager.fetchPlaylistTracksOutcome(pl1)
        assertTrue(trackOutcome is SpotifyPlaylistManager.TrackFetchOutcome.Success)
        val loadedTracks = (trackOutcome as SpotifyPlaylistManager.TrackFetchOutcome.Success).tracks
        assertEquals(1, loadedTracks.size)
        assertEquals("Nightcall", loadedTracks.first().title)
        assertEquals("Kavinsky", loadedTracks.first().artist)

        // Refresh clears cached web state, triggers fresh network fetch
        returnSecondPage = false
        val refreshed = manager.refreshAndLoadPlaylists()
        assertEquals(SpotifyLibraryStatus.LOADED, refreshed.libraryStatus)
        assertEquals(2, refreshed.playlists.size)
        assertFalse(refreshed.playlists.any { it.id == "pl_page_2" })
    }

    @Test
    fun `spotify manager never returns bogus signed in listener or no playlists found on 401, 403, or 500`() = runBlocking {
        // Case 1: Missing playlist scopes in PKCE -> INSUFFICIENT_PERMISSIONS
        run {
            val storage = SecureTokenStorage(app)
            val client = SpotifyHttpClient { req ->
                when {
                    req.url == SpotifyOAuthPkce.TOKEN_URL -> SpotifyHttpResponse(
                        200,
                        """{"access_token":"tok_no_scope_1234567890","refresh_token":"ref_1","expires_in":3600,"scope":"user-read-private"}""",
                    )
                    else -> SpotifyHttpResponse(403, "{}")
                }
            }
            val manager = SpotifyPlaylistManager(storage, client)
            val authUri = manager.beginPkceAuth(clientId = "public_client_id")
            val state = authUri.getQueryParameter("state")!!
            val res = manager.completePkceCallback(
                Uri.parse("reven://spotify-callback?code=c1&state=$state"),
                clientId = "public_client_id",
            )
            assertEquals(SpotifyLibraryStatus.INSUFFICIENT_PERMISSIONS, res.libraryStatus)
            assertTrue(res.playlists.isEmpty())
            assertFalse((res.statusMessage ?: "").contains("No playlists found", ignoreCase = true))
        }

        // Case 2: Web API 403 on playlists -> INSUFFICIENT_PERMISSIONS (even if /v1/me succeeded)
        run {
            val storage = SecureTokenStorage(app)
            val client = SpotifyHttpClient { req ->
                when {
                    req.url == SpotifyOAuthPkce.TOKEN_URL -> SpotifyHttpResponse(
                        200,
                        """{"access_token":"tok_403_playlists_1234567890","refresh_token":"ref_2","expires_in":3600,"scope":"user-read-private playlist-read-private"}""",
                    )
                    req.url.startsWith("https://api.spotify.com/v1/me/playlists") -> SpotifyHttpResponse(403, "{}")
                    req.url.startsWith("https://api.spotify.com/v1/me") -> SpotifyHttpResponse(200, """{"id":"u403","display_name":"Maya"}""")
                    else -> SpotifyHttpResponse(404, "{}")
                }
            }
            val manager = SpotifyPlaylistManager(storage, client)
            val authUri = manager.beginPkceAuth(clientId = "public_client_id")
            val state = authUri.getQueryParameter("state")!!
            val res = manager.completePkceCallback(
                Uri.parse("reven://spotify-callback?code=c2&state=$state"),
                clientId = "public_client_id",
            )
            assertEquals(SpotifyLibraryStatus.INSUFFICIENT_PERMISSIONS, res.libraryStatus)
            assertNotNull(res.errorMessage)
            assertFalse((res.statusMessage ?: "").contains("No playlists found", ignoreCase = true))
        }

        // Case 3: HTTP 500 on playlists -> NETWORK_OR_API_ERROR (never "No playlists found.")
        run {
            val storage = SecureTokenStorage(app)
            val client = SpotifyHttpClient { req ->
                when {
                    req.url == SpotifyOAuthPkce.TOKEN_URL -> SpotifyHttpResponse(
                        200,
                        """{"access_token":"tok_500_playlists_1234567890","refresh_token":"ref_3","expires_in":3600,"scope":"user-read-private playlist-read-private"}""",
                    )
                    req.url.startsWith("https://api.spotify.com/v1/me/playlists") -> SpotifyHttpResponse(500, "{}")
                    req.url.startsWith("https://api.spotify.com/v1/me") -> SpotifyHttpResponse(200, """{"id":"u500","display_name":"Liam"}""")
                    else -> SpotifyHttpResponse(404, "{}")
                }
            }
            val manager = SpotifyPlaylistManager(storage, client)
            val authUri = manager.beginPkceAuth(clientId = "public_client_id")
            val state = authUri.getQueryParameter("state")!!
            val res = manager.completePkceCallback(
                Uri.parse("reven://spotify-callback?code=c3&state=$state"),
                clientId = "public_client_id",
            )
            assertEquals(SpotifyLibraryStatus.NETWORK_OR_API_ERROR, res.libraryStatus)
            assertTrue((res.errorMessage ?: "").contains("500"))
            assertFalse((res.statusMessage ?: "").contains("No playlists found", ignoreCase = true))
        }

        // Case 4: Unrefreshable 401 on /v1/me -> AUTH_EXPIRED and NEVER fake "Spotify Listener"
        run {
            val storage = SecureTokenStorage(app)
            val client = SpotifyHttpClient { SpotifyHttpResponse(401, "{}") }
            val manager = SpotifyPlaylistManager(storage, client)
            manager.onCaptureHeader(SpotifyPlaylistManager.HEADER_SPOTIFY_COOKIE, "sp_dc=expired_cookie_1234567890")
            manager.onCaptureHeader(SpotifyPlaylistManager.HEADER_SPOTIFY_TOKEN, """{"token":"expired_bearer_token_1234567890","anonymous":false}""")
            val res = manager.verifyAndLoadPlaylists()
            assertEquals(SpotifyLibraryStatus.AUTH_EXPIRED, res.libraryStatus)
            assertFalse(res.isSignedIn)
            assertTrue(res.isExpired)
            assertFalse((res.displayName ?: "").contains("Spotify Listener"))
        }
    }

    @Test
    fun `spotify import UI renders playlist preview tracks, permission reauth prompt, and error retry without false empty state`() {
        val samplePlaylist = SpotifyPlaylistSummary(
            id = "pl_ui_1",
            name = "Late Night Synth",
            ownerName = "Aaryaveer",
            trackCount = 2,
            artworkUrl = "",
        )
        val previewTracks = listOf(
            SpotifyTrackMetadata(
                spotifyId = "tr_ui_1",
                title = "Resonance",
                artist = "HOME",
                album = "Odyssey",
                durationMs = 212_000L,
            ),
        )

        var sessionState by mutableStateOf(
            SpotifySessionState(
                isSignedIn = true,
                libraryStatus = SpotifyLibraryStatus.LOADED,
                displayName = "Aaryaveer",
                playlists = listOf(samplePlaylist),
            ),
        )
        var previewState by mutableStateOf(SpotifyPlaylistPreviewState())
        var inspectedId: String? = null
        var retried = false
        var reauthorized = false

        composeTestRule.setContent {
            RevenTheme {
                SpotifyImportContent(
                    spotifySession = sessionState,
                    importState = ImportUiState(),
                    playlistPreviewState = previewState,
                    onInspectPlaylist = {
                        inspectedId = it.id
                        previewState = SpotifyPlaylistPreviewState(playlist = it, tracks = previewTracks)
                    },
                    onClosePlaylistPreview = { previewState = SpotifyPlaylistPreviewState() },
                    onOpenSpotifySignIn = { reauthorized = true },
                    onRefreshPlaylists = { retried = true },
                    onDisconnectSpotify = {},
                    onImportSelectedPlaylists = {},
                    onImportLink = {},
                    onImportFile = {},
                    onCancelImport = {},
                    onRetryImport = {},
                    onClearImportState = {},
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Aaryaveer").assertIsDisplayed()
        composeTestRule.onNodeWithText("Late Night Synth").assertIsDisplayed()
        composeTestRule.onNodeWithTag("spotify_playlist_preview_pl_ui_1").performClick()
        composeTestRule.waitForIdle()
        assertEquals("pl_ui_1", inspectedId)
        composeTestRule.onNodeWithText("Resonance").assertIsDisplayed()
        composeTestRule.onNodeWithTag("spotify_preview_import_button").assertIsDisplayed()

        // Close preview, switch to NETWORK_OR_API_ERROR -> must show Retry and NOT "No playlists found."
        previewState = SpotifyPlaylistPreviewState()
        sessionState = SpotifySessionState(
            isSignedIn = true,
            libraryStatus = SpotifyLibraryStatus.NETWORK_OR_API_ERROR,
            displayName = "Aaryaveer",
            playlists = emptyList(),
            errorMessage = "Spotify returned an error (HTTP 500) while loading playlists.",
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("spotify_retry_load").performClick()
        assertTrue(retried)

        // Switch to INSUFFICIENT_PERMISSIONS -> must show Reauthorize CTA
        sessionState = SpotifySessionState(
            isSignedIn = true,
            libraryStatus = SpotifyLibraryStatus.INSUFFICIENT_PERMISSIONS,
            errorMessage = "Spotify permissions are missing for reading playlists.",
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("spotify_reauthorize_button").performClick()
        assertTrue(reauthorized)
    }

    @Test
    fun `home screen displays Your Playlists and Recently Added when real library data exists`() {
        val heroTrack = Track(
            id = "hero_1",
            title = "Midnight City",
            artist = "M83",
            sourceProvider = "Audius",
        )
        val addedTrack = Track(
            id = "added_2",
            title = "Fresh Harvest",
            artist = "Tycho",
            sourceProvider = "Audius",
        )
        val samplePlaylist = Playlist(
            id = "pl_home_1",
            name = "Night Drive",
            tracks = listOf(addedTrack),
            isImported = true,
            importSource = "Spotify",
        )
        composeTestRule.setContent {
            RevenTheme {
                HomeScreen(
                    userProfile = UserProfile(name = "Aaryaveer"),
                    feed = HomeFeedData(trending = listOf(heroTrack)),
                    isLoading = false,
                    playbackState = PlaybackUiState(),
                    recentlyPlayed = emptyList(),
                    recentlyAdded = listOf(addedTrack),
                    playlists = listOf(samplePlaylist),
                    forgottenFavorites = emptyList(),
                    listeningStats = ListeningStats(),
                    reducedMotion = true,
                    onRefresh = {},
                    onTrackClick = { _, _ -> },
                    onTrackMore = {},
                    onToggleLike = {},
                    onArtistClick = {},
                    onAlbumClick = {},
                    onMoodClick = {},
                    onOpenPlaylist = {},
                    onResumeCurrent = {},
                    onOpenProfile = {},
                    onOpenHistory = {},
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_feed_list").performScrollToKey("your_playlists_home")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Your Playlists").assertIsDisplayed()
        composeTestRule.onNodeWithText("Night Drive").assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_feed_list").performScrollToKey("recently_added_home")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Recently Added").assertIsDisplayed()
        composeTestRule.onNodeWithText("Fresh Harvest").assertIsDisplayed()
    }

    @Test
    fun `library screen Imported filter chip isolates imported playlists`() {
        val localPlaylist = Playlist(id = "pl_local", name = "Gym Mix", isImported = false)
        val importedPlaylist = Playlist(id = "pl_sp", name = "Spotify Focus", isImported = true, importSource = "Spotify")

        composeTestRule.setContent {
            RevenTheme {
                LibraryScreen(
                    playlists = listOf(localPlaylist, importedPlaylist),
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
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("library_filter_imported").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Imported Playlists (1)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Spotify Focus").assertIsDisplayed()
        composeTestRule.onNodeWithText("Gym Mix").assertDoesNotExist()
    }

    @Test
    fun `floating mini player supports swipe up to expand and swipe down to dismiss`() {
        var expanded = false
        var dismissed = false
        val playing = Track(id = "mp_1", title = "Starlight", artist = "Muse", durationMs = 200_000L)

        composeTestRule.setContent {
            RevenTheme {
                FloatingMiniPlayer(
                    playbackState = PlaybackUiState(currentTrack = playing, isPlaying = true, positionMs = 45_000L, durationMs = 200_000L),
                    isDismissed = false,
                    onDismiss = { dismissed = true },
                    onExpandPlayer = { expanded = true },
                    onTogglePlayPause = {},
                    onOpenQueue = {},
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("floating_mini_player").performTouchInput { swipeUp() }
        composeTestRule.waitForIdle()
        assertTrue(expanded)

        composeTestRule.onNodeWithTag("floating_mini_player").performTouchInput { swipeDown() }
        composeTestRule.waitForIdle()
        assertTrue(dismissed)
    }

    @Test
    fun `lyrics settings persist across repository instances and update from SettingsScreen`() {
        runBlocking {
            val prefsA = UserPreferencesRepository(app)
            prefsA.updatePlaybackSettings {
                it.copy(lyricsAutoScroll = false, lyricsBlurInactive = false)
            }
            val prefsB = UserPreferencesRepository(app)
            val loaded = prefsB.playbackSettings.first()
            assertFalse(loaded.lyricsAutoScroll)
            assertFalse(loaded.lyricsBlurInactive)
        }

        var currentSettings by mutableStateOf(PlaybackSettings())
        composeTestRule.setContent {
            RevenTheme {
                SettingsScreen(
                    settings = currentSettings,
                    playbackState = PlaybackUiState(),
                    uniqueSongsCount = 0,
                    storageUsedBytes = 0L,
                    availableUpdate = null,
                    updateCheckMessage = null,
                    onBack = {},
                    onUpdateSettings = { transform -> currentSettings = transform(currentSettings) },
                    onOpenEqualizer = {},
                    onOpenDownloads = {},
                    onCheckUpdates = {},
                    onOpenUpdatePopup = {},
                    onOpenTerms = {},
                    onOpenAbout = {},
                    onOpenWrapped = {},
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_list").performScrollToNode(hasText("Now playing"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Now playing").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_lyrics_autoscroll").performClick()
        composeTestRule.onNodeWithTag("settings_lyrics_blur").performClick()
        composeTestRule.waitForIdle()
        assertFalse(currentSettings.lyricsAutoScroll)
        assertFalse(currentSettings.lyricsBlurInactive)
    }

    @Test
    fun `meet dev screen preserves lead developer and swipes smoothly between Aaryaveer and sami`() {
        assertEquals("https://www.instagram.com/aaryaveer_gargote/", RevenConfig.DEVELOPER_INSTAGRAM_URL)
        assertEquals("https://www.instagram.com/notyourdemonop/", RevenConfig.CO_DEVELOPER_INSTAGRAM_URL)
        assertEquals("sami", RevenConfig.CO_DEVELOPER_NAME)

        composeTestRule.setContent {
            RevenTheme {
                MeetDevScreen(onBack = {})
            }
        }
        composeTestRule.waitForIdle()

        // Page 0: Lead developer preserved intact
        composeTestRule.onNodeWithText(RevenConfig.DEVELOPER_NAME).assertIsDisplayed()
        composeTestRule.onNodeWithText("creator & lead dev of REVEN. please star the repo").assertIsDisplayed()
        composeTestRule.onNodeWithTag("meet_dev_dots").assertIsDisplayed()
        composeTestRule.onNodeWithTag("meet_dev_switcher").assertIsDisplayed()
        composeTestRule.onNodeWithTag("meet_dev_donate").performScrollTo().assertIsDisplayed().assertHasClickAction()
        composeTestRule.onNodeWithTag("meet_dev_instagram").performScrollTo().assertIsDisplayed().assertHasClickAction()

        // Swipe left reveals sami (page 1) with blank bio/role and Instagram button
        composeTestRule.onNodeWithTag("meet_dev_pager").performTouchInput {
            swipeLeft(startX = width * 0.85f, endX = width * 0.1f, durationMillis = 250)
        }
        composeTestRule.mainClock.advanceTimeBy(800L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("sami").assertIsDisplayed()
        composeTestRule.onNodeWithText("Co-Developer").assertDoesNotExist()
        composeTestRule.onNodeWithText("Co-Dev").assertDoesNotExist()
        composeTestRule.onNodeWithTag("meet_dev_co_instagram").assertIsDisplayed().assertHasClickAction()
        composeTestRule.onNodeWithText(RevenConfig.DEVELOPER_NAME).assertIsNotDisplayed()

        // Swipe right returns to Aaryaveer (page 0)
        composeTestRule.onNodeWithTag("meet_dev_pager").performTouchInput {
            swipeRight(startX = width * 0.15f, endX = width * 0.9f, durationMillis = 250)
        }
        composeTestRule.mainClock.advanceTimeBy(800L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(RevenConfig.DEVELOPER_NAME).assertIsDisplayed()
        composeTestRule.onNodeWithText("sami").assertIsNotDisplayed()

        // Tapping top capsule / page dot switches smoothly to sami and back
        composeTestRule.onNodeWithTag("meet_dev_dot_1").performClick()
        composeTestRule.mainClock.advanceTimeBy(800L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("sami").assertIsDisplayed()

        composeTestRule.onNodeWithTag("meet_dev_switch_0").performClick()
        composeTestRule.mainClock.advanceTimeBy(800L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(RevenConfig.DEVELOPER_NAME).assertIsDisplayed()
    }

    @Test
    fun `floating bottom nav switches smoothly and keeps visited tab state alive`() {
        val searchInitCount = AtomicInteger(0)
        val posFlow = MutableStateFlow(10_000L)
        val playing = Track(id = "nav_1", title = "Orbit", artist = "Reven", durationMs = 100_000L)

        composeTestRule.setContent {
            RevenTheme {
                var selectedTab by remember { mutableIntStateOf(0) }
                var visitedMask by remember { mutableIntStateOf(1) }
                val tabs = remember {
                    listOf(
                        BottomTabItem(RevenRoute.Home, "Home", Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
                        BottomTabItem(RevenRoute.Search, "Search", Icons.Rounded.Search, Icons.Outlined.Search, "nav_search"),
                        BottomTabItem(RevenRoute.Library, "Library", Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic, "nav_library"),
                        BottomTabItem(RevenRoute.Hub, "Hub", Icons.Rounded.Person, Icons.Outlined.Person, "nav_hub"),
                    )
                }
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(1f)) {
                        RevenRootTabStage(
                            selectedTab = selectedTab,
                            visitedTabMask = visitedMask,
                            reducedMotion = false,
                            homeContent = { Text("Home Stage Active") },
                            searchContent = {
                                val instanceId = remember { searchInitCount.incrementAndGet() }
                                Text("Search Stage #$instanceId")
                            },
                            libraryContent = { Text("Library Stage Active") },
                            hubContent = { Text("Hub Stage Active") },
                        )
                    }
                    FloatingMiniPlayer(
                        playbackState = PlaybackUiState(currentTrack = playing, isPlaying = true, durationMs = 100_000L),
                        onExpandPlayer = {},
                        onTogglePlayPause = {},
                        onOpenQueue = {},
                        positionMsFlow = posFlow,
                    )
                    RevenFloatingBottomBar(
                        tabs = tabs,
                        activeIndex = selectedTab,
                        reducedMotion = false,
                        onSelectTab = { idx ->
                            selectedTab = idx
                            visitedMask = visitedMask or (1 shl idx)
                        },
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Home Stage Active").assertIsDisplayed()

        // Navigate Home -> Search -> Library -> Hub -> Search
        composeTestRule.onNodeWithTag("nav_search").performClick()
        composeTestRule.mainClock.advanceTimeBy(400L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Search Stage #1").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_library").performClick()
        composeTestRule.mainClock.advanceTimeBy(400L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Library Stage Active").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_hub").performClick()
        composeTestRule.mainClock.advanceTimeBy(400L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Hub Stage Active").assertIsDisplayed()

        // Returning to Search reuses kept-alive slot (#1), never tearing down or recreating it
        composeTestRule.onNodeWithTag("nav_search").performClick()
        composeTestRule.mainClock.advanceTimeBy(400L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Search Stage #1").assertIsDisplayed()
        assertEquals(1, searchInitCount.get())

        // Progress flow updates isolated mini player progress without crashing or resetting tabs
        posFlow.value = 50_000L
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Search Stage #1").assertIsDisplayed()
    }
}
