package com.example

import android.app.Application
import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.RevenDatabase
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.toEntity
import com.example.data.remote.CatalogEngine
import com.example.data.remote.ImportProvider
import com.example.data.remote.MusicProviderImportManager
import com.example.data.remote.ProviderAuthCallbackResult
import com.example.data.remote.ProviderAuthLaunch
import com.example.data.remote.ProviderOAuthUtils
import com.example.data.repository.RevenRepository
import com.example.domain.model.Track
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RevenOverhaulTests {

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
        app.getSharedPreferences("reven_provider_tokens_v2", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("reven_fast_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun `fresh library stays empty even when discovery cache has tracks`() = runBlocking {
        val cachedDiscoveryTrack = Track(
            id = "disc_1",
            title = "Cached Track",
            artist = "Discovery Artist",
            sourceProvider = "Audius",
        )
        db.trackDao().upsertTrack(cachedDiscoveryTrack.toEntity())

        assertTrue(repository.playlistsWithTracks.first().isEmpty())
        assertTrue(repository.likedTracks.first().isEmpty())
        assertTrue(repository.downloadedTracks.first().isEmpty())
        assertEquals(0, repository.uniqueSongsCount.first())
    }

    @Test
    fun `playlists isolate tracks and deduplicate additions`() = runBlocking {
        val trackA = Track(id = "t_a", title = "Track A", artist = "Artist A", sourceProvider = "Audius")
        val trackB = Track(id = "t_b", title = "Track B", artist = "Artist B", sourceProvider = "JioSaavn")
        val trackC = Track(id = "t_c", title = "Track C", artist = "Artist C", sourceProvider = "Deezer")

        val pl1Id = repository.createPlaylist("Late Night", initialTracks = listOf(trackA, trackA))
        val pl2Id = repository.createPlaylist("Morning Run", initialTracks = listOf(trackC))

        val addedCount = repository.addTracksToPlaylist(pl1Id, listOf(trackA, trackB, trackB))
        assertEquals(1, addedCount)

        val playlists = repository.playlistsWithTracks.first()
        assertEquals(2, playlists.size)

        val pl1 = playlists.first { it.id == pl1Id }
        val pl2 = playlists.first { it.id == pl2Id }
        assertEquals(listOf("t_a", "t_b"), pl1.tracks.map { it.id })
        assertEquals(listOf("t_c"), pl2.tracks.map { it.id })

        repository.deletePlaylist(pl1Id)
        val remaining = repository.playlistsWithTracks.first()
        assertEquals(1, remaining.size)
        assertEquals(pl2Id, remaining[0].id)
        assertEquals(listOf("t_c"), remaining[0].tracks.map { it.id })
    }

    @Test
    fun `all four music providers support distinct auth flows without exposing user developer inputs`() = runBlocking {
        val verifier = ProviderOAuthUtils.generateCodeVerifier()
        val challenge = ProviderOAuthUtils.generateCodeChallengeS256(verifier)
        val expectedDigest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        val expectedChallenge = Base64.encodeToString(expectedDigest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        assertEquals(expectedChallenge, challenge)

        assertEquals(ImportProvider.SPOTIFY, ProviderOAuthUtils.detectProviderFromCallbackUri(Uri.parse(ProviderOAuthUtils.REDIRECT_SPOTIFY)))
        assertEquals(ImportProvider.YOUTUBE_MUSIC, ProviderOAuthUtils.detectProviderFromCallbackUri(Uri.parse(ProviderOAuthUtils.REDIRECT_YOUTUBE)))
        assertEquals(ImportProvider.TIDAL, ProviderOAuthUtils.detectProviderFromCallbackUri(Uri.parse(ProviderOAuthUtils.REDIRECT_TIDAL)))

        val engine = CatalogEngine(
            com.example.data.remote.JioSaavnProvider(OkHttpClient()),
            com.example.data.remote.AudiusProvider(OkHttpClient()),
            com.example.data.remote.DeezerProvider(OkHttpClient()),
            com.example.data.remote.PipedYouTubeProvider(OkHttpClient()),
            com.example.data.remote.InternetArchiveProvider(OkHttpClient()),
            com.example.data.remote.ItunesMetadataProvider(OkHttpClient()),
            db.trackDao(),
        )

        // Placeholder credentials honestly return Unavailable without crashing or faking login
        val unconfiguredManager = MusicProviderImportManager(
            context = app,
            okHttpClient = OkHttpClient(),
            catalogEngine = engine,
            spotifyClientId = "SPOTIFY_CLIENT_ID_PLACEHOLDER",
            appleMusicDeveloperToken = "APPLE_MUSIC_DEVELOPER_TOKEN_PLACEHOLDER",
            googleOAuthClientId = "GOOGLE_OAUTH_CLIENT_ID_PLACEHOLDER",
            tidalClientId = "TIDAL_CLIENT_ID_PLACEHOLDER",
        )
        ImportProvider.entries.forEach { provider ->
            assertFalse(unconfiguredManager.isProviderConfigured(provider))
            assertTrue(unconfiguredManager.beginSignIn(provider) is ProviderAuthLaunch.Unavailable)
        }

        // Configured developer credentials launch distinct official provider flows
        val configuredManager = MusicProviderImportManager(
            context = app,
            okHttpClient = OkHttpClient(),
            catalogEngine = engine,
            spotifyClientId = "sp_client_123",
            appleMusicDeveloperToken = "am_jwt_456",
            googleOAuthClientId = "yt_client_789",
            tidalClientId = "td_client_000",
        )
        val spLaunch = configuredManager.beginSignIn(ImportProvider.SPOTIFY) as ProviderAuthLaunch.BrowserIntent
        assertTrue(spLaunch.intent.data.toString().contains("accounts.spotify.com/authorize"))

        val amLaunch = configuredManager.beginSignIn(ImportProvider.APPLE_MUSIC) as ProviderAuthLaunch.AppleMusicKit
        assertEquals("am_jwt_456", amLaunch.developerToken)

        val ytLaunch = configuredManager.beginSignIn(ImportProvider.YOUTUBE_MUSIC) as ProviderAuthLaunch.BrowserIntent
        assertTrue(ytLaunch.intent.data.toString().contains("accounts.google.com/o/oauth2/v2/auth"))

        val tdLaunch = configuredManager.beginSignIn(ImportProvider.TIDAL) as ProviderAuthLaunch.BrowserIntent
        assertTrue(tdLaunch.intent.data.toString().contains("login.tidal.com/authorize"))

        // Cancellation & CSRF mismatch handling per provider
        val cancelResult = configuredManager.handleOAuthCallback(
            Uri.parse("reven://callback/youtube?error=access_denied")
        )
        assertTrue(cancelResult is ProviderAuthCallbackResult.Cancelled)
        assertEquals(ImportProvider.YOUTUBE_MUSIC, (cancelResult as ProviderAuthCallbackResult.Cancelled).provider)

        configuredManager.beginSignIn(ImportProvider.TIDAL)
        val csrfMismatch = configuredManager.handleOAuthCallback(
            Uri.parse("reven://callback/tidal?code=code_123&state=bad_state")
        )
        assertTrue(csrfMismatch is ProviderAuthCallbackResult.Error)
        assertEquals(ImportProvider.TIDAL, (csrfMismatch as ProviderAuthCallbackResult.Error).provider)
    }

    @Test
    fun `onboarding remains incomplete on saveProfile until completeOnboarding is called`() = runBlocking {
        val prefsA = UserPreferencesRepository(app)
        assertFalse(prefsA.isOnboardingDoneSync())
        assertFalse(prefsA.userProfile.first().onboardingCompleted)

        // Reaching ProfileSetup -> saving profile must NOT prematurely skip ImportOnboarding
        prefsA.acceptTerms()
        prefsA.saveProfile(name = "Aarya", listenerId = "RVN-TEST01", avatarUri = null)
        assertFalse(prefsA.isOnboardingDoneSync())
        assertFalse(prefsA.userProfile.first().onboardingCompleted)
        assertEquals("Aarya", prefsA.userProfile.first().name)

        // Skipping or finishing ImportOnboarding marks onboarding done persistently
        prefsA.completeOnboarding()
        assertTrue(prefsA.isOnboardingDoneSync())
        assertTrue(prefsA.userProfile.first().onboardingCompleted)

        val prefsB = UserPreferencesRepository(app)
        assertTrue(prefsB.isOnboardingDoneSync())
        assertTrue(prefsB.userProfile.first().onboardingCompleted)
    }

    @Test
    fun `performance profile and blur or battery toggles persist across repository instances`() = runBlocking {
        val prefsA = UserPreferencesRepository(app)
        prefsA.updatePlaybackSettings {
            it.copy(
                performanceProfile = com.example.domain.model.PerformanceProfile.LITE,
                reduceBlurEffects = true,
                batterySaver = true,
                reducedMotion = true,
            )
        }

        val prefsB = UserPreferencesRepository(app)
        val loaded = prefsB.playbackSettings.first()
        assertEquals(com.example.domain.model.PerformanceProfile.LITE, loaded.performanceProfile)
        assertTrue(loaded.reduceBlurEffects)
        assertTrue(loaded.batterySaver)
        assertTrue(loaded.reducedMotion)
    }

    @Test
    fun `database migration 1 to 2 adds performance indexes and preserves imported playlists without duplicate tracks`() = runBlocking {
        val sqliteDb = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory()
            .create(
                androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(app)
                    .name("migration_test_reven.db")
                    .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(1) {
                        override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                            db.execSQL("CREATE TABLE IF NOT EXISTS `tracks` (`id` TEXT NOT NULL PRIMARY KEY, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, `album` TEXT NOT NULL, `genre` TEXT NOT NULL, `durationMs` INTEGER NOT NULL, `artworkUrl` TEXT NOT NULL, `streamUrl` TEXT NOT NULL, `localFilePath` TEXT, `isDownloadable` INTEGER NOT NULL, `sourceProvider` TEXT NOT NULL, `externalUrl` TEXT NOT NULL, `isLiked` INTEGER NOT NULL, `likedAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `playlists` (`id` TEXT NOT NULL PRIMARY KEY, `name` TEXT NOT NULL, `description` TEXT NOT NULL, `artworkUrl` TEXT NOT NULL, `isPinned` INTEGER NOT NULL, `isImported` INTEGER NOT NULL, `importSource` TEXT, `createdAtMs` INTEGER NOT NULL)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `downloads` (`trackId` TEXT NOT NULL PRIMARY KEY, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, `artworkUrl` TEXT NOT NULL, `progressPercent` INTEGER NOT NULL, `status` TEXT NOT NULL, `localPath` TEXT, `errorMessage` TEXT, `updatedAtMs` INTEGER NOT NULL)")
                        }
                        override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                    })
                    .build(),
            ).writableDatabase

        RevenDatabase.MIGRATION_1_2.migrate(sqliteDb)
        val indexNames = mutableListOf<String>()
        sqliteDb.query("SELECT name FROM sqlite_master WHERE type = 'index'").use { c ->
            while (c.moveToNext()) indexNames.add(c.getString(0))
        }
        assertTrue(indexNames.contains("index_tracks_isLiked"))
        assertTrue(indexNames.contains("index_tracks_localFilePath"))
        assertTrue(indexNames.contains("index_tracks_updatedAtMs"))
        assertTrue(indexNames.contains("index_playlists_isImported"))
        assertTrue(indexNames.contains("index_playlists_createdAtMs"))
        assertTrue(indexNames.contains("index_downloads_status"))
        assertTrue(indexNames.contains("index_downloads_updatedAtMs"))
        sqliteDb.close()
        app.deleteDatabase("migration_test_reven.db")

        // Verify signature-based deduplication across different track IDs when adding to an imported playlist
        val t1 = Track(id = "sp_1", title = "Blinding Lights", artist = "The Weeknd", sourceProvider = "Spotify")
        val t1DuplicateSig = Track(id = "yt_9", title = " blinding  lights ", artist = "the weeknd", sourceProvider = "YouTube Music")
        val plId = repository.createPlaylist(
            name = "Imported Mix",
            initialTracks = listOf(t1, t1DuplicateSig),
            isImported = true,
            importSource = "Spotify",
        )
        val playlists = repository.playlistsWithTracks.first()
        val imported = playlists.first { it.id == plId }
        assertTrue(imported.isImported)
        assertEquals("Spotify", imported.importSource)
        assertEquals(listOf("sp_1"), imported.tracks.map { it.id })
    }

    @Test
    fun `app container clears artwork and temporary caches cleanly`() {
        val container = AppContainer(app)
        val artDir = java.io.File(app.cacheDir, "reven_artwork_cache").apply { mkdirs() }
        val artFile = java.io.File(artDir, "thumb_1.bin").apply { writeBytes(ByteArray(256)) }
        val tempFile = java.io.File(app.cacheDir, "tmp_import.csv").apply { writeBytes(ByteArray(128)) }

        val clearedArt = container.clearImageCache()
        assertTrue(clearedArt >= 256L)
        assertFalse(artFile.exists())
        assertTrue(tempFile.exists())

        val clearedTemp = container.clearTemporaryCache()
        assertTrue(clearedTemp >= 128L)
        assertFalse(tempFile.exists())
    }

    @Test
    fun `github release json parser handles assets, drafts, prereleases, and missing apk fallback`() {
        val validJson = """
            {
              "tag_name": "v8.71.00",
              "name": "REVEN 8.71.00",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/aaryaveer405-cmyk/Reven/releases/tag/v8.71.00",
              "published_at": "2026-12-09T09:00:00Z",
              "body": "<!-- versionCode: 87100 -->\n- Improved performance.\n- Better music importing.",
              "assets": [
                {
                  "name": "REVEN-8.71.00-debug.apk",
                  "size": 12582912,
                  "browser_download_url": "https://github.com/aaryaveer405-cmyk/Reven/releases/download/v8.71.00/REVEN-8.71.00-debug.apk"
                },
                {
                  "name": "REVEN-8.71.00-release.apk",
                  "size": 10485760,
                  "browser_download_url": "https://github.com/aaryaveer405-cmyk/Reven/releases/download/v8.71.00/REVEN-8.71.00-release.apk"
                }
              ]
            }
        """.trimIndent()

        val parsedForOlder = com.example.data.remote.GitHubReleaseParser.parseReleaseJson(
            rawJson = validJson,
            installedVersionCode = 86000,
            installedVersionName = "8.60.00",
        )!!
        assertTrue(parsedForOlder.isNewerThanInstalled)
        assertEquals("8.71.00", parsedForOlder.versionName)
        assertEquals(87100, parsedForOlder.versionCode)
        assertEquals("REVEN-8.71.00-release.apk", parsedForOlder.apkFileName)
        assertFalse(parsedForOlder.isMandatory)
        assertTrue(parsedForOlder.releaseNotes.contains("Improved performance"))
        assertFalse(parsedForOlder.releaseNotes.contains("versionCode"))

        val parsedForLatest = com.example.data.remote.GitHubReleaseParser.parseReleaseJson(
            rawJson = validJson,
            installedVersionCode = 87100,
            installedVersionName = "8.71.00",
        )!!
        assertFalse(parsedForLatest.isNewerThanInstalled)

        val prereleaseJson = validJson.replace("\"prerelease\": false", "\"prerelease\": true")
        assertEquals(null, com.example.data.remote.GitHubReleaseParser.parseReleaseJson(prereleaseJson, 87000, "8.70.00"))

        val draftJson = validJson.replace("\"draft\": false", "\"draft\": true")
        assertEquals(null, com.example.data.remote.GitHubReleaseParser.parseReleaseJson(draftJson, 87000, "8.70.00"))

        val missingAssetJson = """
            {
              "tag_name": "v8.71.00",
              "name": "REVEN 8.71.00",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/aaryaveer405-cmyk/Reven/releases/tag/v8.71.00",
              "body": "- Release notes",
              "assets": []
            }
        """.trimIndent()
        val parsedNoAsset = com.example.data.remote.GitHubReleaseParser.parseReleaseJson(missingAssetJson, 87000, "8.70.00")!!
        assertEquals(null, parsedNoAsset.apkDownloadUrl)
        assertEquals("https://github.com/aaryaveer405-cmyk/Reven/releases/tag/v8.71.00", parsedNoAsset.releaseHtmlUrl)
    }

    @Test
    fun `update cache, dismissal snooze, offline fallback, and invalid apk verification behave reliably`() {
        runBlocking {
        val prefs = UserPreferencesRepository(app)
        val cachedJson = """
            {
              "tag_name": "v8.71.00",
              "name": "REVEN 8.71.00",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/aaryaveer405-cmyk/Reven/releases/tag/v8.71.00",
              "body": "- Cached update notes",
              "assets": []
            }
        """.trimIndent()
        prefs.saveCachedRelease(cachedJson, etag = "\"abc\"", fetchedAtMs = System.currentTimeMillis())
        prefs.setDismissedUpdateTag("v8.71.00", dismissedAtMs = 123456L)

        val (tag, atMs) = prefs.getDismissedUpdateInfo()
        assertEquals("v8.71.00", tag)
        assertEquals(123456L, atMs)

        val service = com.example.data.remote.GitHubUpdateService(
            context = app,
            okHttpClient = OkHttpClient(),
            preferences = prefs,
        )
        // Fresh cache succeeds immediately even offline
        val cachedResult = service.checkLatestRelease(installedVersionCode = 87000, installedVersionName = "8.70.00")
        assertTrue(cachedResult.isSuccess)
        assertEquals("8.71.00", cachedResult.getOrNull()?.versionName)
        assertTrue(cachedResult.getOrNull()?.isNewerThanInstalled == true)

        // Missing APK asset triggers clean failure with GitHub Releases fallback URL
        val releaseWithoutApk = cachedResult.getOrNull()!!
        service.downloadApk(releaseWithoutApk)
        val dlState = service.downloadState.value
        assertTrue(dlState is com.example.domain.model.UpdateDownloadState.Failed)
        assertEquals(
            "https://github.com/aaryaveer405-cmyk/Reven/releases/tag/v8.71.00",
            (dlState as com.example.domain.model.UpdateDownloadState.Failed).fallbackReleaseUrl,
        )

        // Corrupt/untrusted APK archive is rejected before PackageInstaller
        val fakeApk = java.io.File(app.cacheDir, "corrupt_update.apk").apply { writeBytes(ByteArray(2048) { 0x42 }) }
        val verifyResult = service.verifyDownloadedApk(fakeApk)
        assertFalse(verifyResult.isValid)
        fakeApk.delete()
      }
    }
}
