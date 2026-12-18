package com.example

import com.example.data.remote.CatalogEngine
import com.example.data.remote.GitHubReleaseParser
import com.example.data.remote.JioSaavnProvider
import com.example.data.remote.LocalAudioImporter
import com.example.data.remote.LrcParser
import com.example.data.remote.SpotifySessionState
import com.example.data.remote.SpotifyTrackMetadata
import com.example.data.remote.TrackMatcher
import com.example.data.remote.TrackSearchBackend
import com.example.data.remote.VersionComparator
import com.example.data.repository.RevenRepository
import com.example.domain.model.AudioQuality
import com.example.domain.model.PerformanceProfile
import com.example.domain.model.PlaybackSettings
import com.example.domain.model.SearchUiState
import com.example.domain.model.Track
import com.example.ui.performance.DeviceCapabilities
import com.example.ui.performance.DevicePerformanceMonitor
import com.example.ui.performance.DeviceTier
import com.example.ui.performance.DisplayModeInfo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RevenJvmUnitTests {

    @Test
    fun `search suggestion ranker filters unrelated strings and ranks exact above prefix above substring`() {
        val ranked = CatalogEngine.rankAndFilterSuggestions(
            query = "blinding",
            candidates = listOf(
                "Completely Unrelated Pop Hit",
                "Random Track Name",
                "After Hours — Blinding Lights",
                "Blinding Lights",
                "Blinding",
                "blinding lights slowed",
            ),
            limit = 8,
        )
        assertEquals(listOf("Blinding", "Blinding Lights", "blinding lights slowed", "After Hours — Blinding Lights"), ranked)
        assertTrue(CatalogEngine.rankAndFilterSuggestions("a", listOf("Alpha"), 5).isEmpty())
    }

    @Test
    fun `discovery defaults and search state have zero fake trending entries`() {
        val state = SearchUiState()
        assertTrue(state.trendingSearches.isEmpty())
        assertTrue(state.songs.isEmpty())
        assertTrue(state.playlists.isEmpty())
    }

    @Test
    fun `track matcher prefers accurate version and rejects unrelated candidates without metadata spoofing`() = runBlocking {
        assertEquals(RevenConfig.VERSION_NAME, RevenConfig.installedVersionName())

        val flac = Track(
            id = "ia_1",
            title = "Set",
            artist = "Archive",
            streamUrl = "https://archive.org/download/set/track.flac",
            sourceProvider = "Internet Archive",
        )
        assertEquals("FLAC", flac.displayCodecBadge)
        assertTrue(VersionComparator.isNewer("8.70.01", "8.70.00"))
        assertFalse(VersionComparator.isNewer("8.70.00", "8.70.00"))

        val exactTrack = Track(
            id = "jio_1",
            title = "Blinding Lights",
            artist = "The Weeknd",
            album = "After Hours",
            durationMs = 200_000L,
            sourceProvider = "JioSaavn",
        )
        val slowedRemix = Track(
            id = "yt_remix",
            title = "Blinding Lights (Slowed + Reverb Remix)",
            artist = "The Weeknd",
            durationMs = 240_000L,
            sourceProvider = "YouTube Music",
        )
        val wrongArtist = Track(
            id = "yt_wrong",
            title = "Completely Different Track",
            artist = "Random Creator",
            durationMs = 200_000L,
            sourceProvider = "YouTube Music",
        )

        val matcher = TrackMatcher(object : TrackSearchBackend {
            override suspend fun searchTracks(query: String): List<Track> = when {
                query.contains("Blinding Lights", ignoreCase = true) -> listOf(slowedRemix, exactTrack, wrongArtist)
                else -> listOf(wrongArtist)
            }
        })

        val result = matcher.resolveTracks(
            tracks = listOf(
                SpotifyTrackMetadata(
                    title = "Blinding Lights (feat. Nobody)",
                    artist = "The Weeknd",
                    album = "After Hours",
                    durationMs = 200_500L,
                ),
                SpotifyTrackMetadata(
                    title = "Missing Track ABC",
                    artist = "Unknown Artist XYZ",
                    durationMs = 190_000L,
                ),
            ),
            playlistName = "Test Mix",
        )

        assertEquals(listOf("jio_1"), result.resolvedTracks.map { it.id })
        assertEquals(1, result.unmatchedTracks.size)
        assertEquals("Missing Track ABC", result.unmatchedTracks[0].title)
        assertEquals("Test Mix", result.unmatchedTracks[0].playlistName)
    }

    @Test
    fun `lrc parser and jiosaavn bitrate helper behave deterministically`() {
        val parsed = LrcParser.parse("[00:12.00]Second\n[00:02.00]First")
        assertEquals(listOf("First", "Second"), parsed.map { it.text })
        assertEquals(
            "https://aac.saavncdn.com/123/track_320.mp4",
            JioSaavnProvider.adjustSaavnBitrateSuffix("https://aac.saavncdn.com/123/track_96.mp4", AudioQuality.HIGH),
        )
    }

    @Test
    fun `spotify session and import state default cleanly with zero fake content`() {
        val session = SpotifySessionState()
        assertFalse(session.isSignedIn)
        assertFalse(session.isLoading)
        assertFalse(session.isExpired)
        assertTrue(session.playlists.isEmpty())
        assertEquals(null, session.errorMessage)

        val importState = com.example.ui.ImportUiState()
        assertFalse(importState.isImporting)
        assertEquals(0, importState.importedCount)
        assertEquals(null, importState.importedPlaylistId)
        assertTrue(importState.unmatchedTracks.isEmpty())
        assertTrue(importState.warnings.isEmpty())
        assertFalse(importState.canRetry)

        val idA = com.example.data.local.UserPreferencesRepository.generateListenerId()
        val idB = com.example.data.local.UserPreferencesRepository.generateListenerId()
        assertTrue(idA.startsWith("RVN-"))
        assertTrue(idA != idB)
    }

    @Test
    fun `global 60 fps cap selects matching 60Hz mode above 60Hz and leaves 60Hz or lower panels untouched`() {
        val modes120 = listOf(
            DisplayModeInfo(modeId = 1, width = 1080, height = 2400, refreshRate = 120f),
            DisplayModeInfo(modeId = 2, width = 1080, height = 2400, refreshRate = 60f),
            DisplayModeInfo(modeId = 3, width = 720, height = 1600, refreshRate = 60f),
        )
        assertEquals(2, DevicePerformanceMonitor.selectCapped60HzModeId(modes120, currentModeId = 1))

        val modes90 = listOf(
            DisplayModeInfo(modeId = 10, width = 1080, height = 2400, refreshRate = 90f),
            DisplayModeInfo(modeId = 11, width = 1080, height = 2400, refreshRate = 60f),
        )
        assertEquals(11, DevicePerformanceMonitor.selectCapped60HzModeId(modes90, currentModeId = 10))

        val modes144 = listOf(
            DisplayModeInfo(modeId = 20, width = 1440, height = 3120, refreshRate = 144f),
            DisplayModeInfo(modeId = 21, width = 1440, height = 3120, refreshRate = 60f),
        )
        assertEquals(21, DevicePerformanceMonitor.selectCapped60HzModeId(modes144, currentModeId = 20))

        // Already <= 60Hz or missing 60Hz mode: do not force unsupported modes
        assertNull(DevicePerformanceMonitor.selectCapped60HzModeId(modes120, currentModeId = 2))
        val modes50 = listOf(DisplayModeInfo(modeId = 30, width = 1080, height = 2400, refreshRate = 50f))
        assertNull(DevicePerformanceMonitor.selectCapped60HzModeId(modes50, currentModeId = 30))
        val no60Mode = listOf(DisplayModeInfo(modeId = 40, width = 1080, height = 2400, refreshRate = 90f))
        assertNull(DevicePerformanceMonitor.selectCapped60HzModeId(no60Mode, currentModeId = 40))
        assertNull(DevicePerformanceMonitor.selectCapped60HzModeId(emptyList(), currentModeId = 0))

        assertEquals(60f, DevicePerformanceMonitor.computePreferredWindowRefreshRate(120f), 0.01f)
        assertEquals(60f, DevicePerformanceMonitor.computePreferredWindowRefreshRate(90f), 0.01f)
        assertEquals(60f, DevicePerformanceMonitor.computePreferredWindowRefreshRate(144f), 0.01f)
        assertEquals(0f, DevicePerformanceMonitor.computePreferredWindowRefreshRate(60f), 0.01f)
        assertEquals(0f, DevicePerformanceMonitor.computePreferredWindowRefreshRate(50f), 0.01f)

        // Adaptive 90/120/144Hz displays idling at 60Hz must still pin modeId & 60f to block touch-boost spikes
        assertEquals(2, DevicePerformanceMonitor.selectLocked60HzModeId(modes120, currentModeId = 2))
        assertEquals(11, DevicePerformanceMonitor.selectLocked60HzModeId(modes90, currentModeId = 11))
        assertEquals(21, DevicePerformanceMonitor.selectLocked60HzModeId(modes144, currentModeId = 21))
        assertEquals(60f, DevicePerformanceMonitor.computeLockedWindowRefreshRate(modes120, displayRefreshRate = 60f), 0.01f)
        // Strictly 60Hz / 50Hz panels stay untouched
        val only60 = listOf(DisplayModeInfo(modeId = 5, width = 1080, height = 2400, refreshRate = 60f))
        assertNull(DevicePerformanceMonitor.selectLocked60HzModeId(only60, currentModeId = 5))
        assertEquals(0f, DevicePerformanceMonitor.computeLockedWindowRefreshRate(only60, displayRefreshRate = 60f), 0.01f)
        assertNull(DevicePerformanceMonitor.selectLocked60HzModeId(modes50, currentModeId = 30))
        assertEquals(0f, DevicePerformanceMonitor.computeLockedWindowRefreshRate(modes50, displayRefreshRate = 50f), 0.01f)
    }

    @Test
    fun `device tier classification and performance config resolution enforce global 60 fps cap`() {
        assertEquals(
            DeviceTier.LOW_END,
            DevicePerformanceMonitor.classifyDeviceTier(totalRamMb = 3072L, cpuCores = 8, isLowRamDevice = false),
        )
        assertEquals(
            DeviceTier.LOW_END,
            DevicePerformanceMonitor.classifyDeviceTier(totalRamMb = 8192L, cpuCores = 4, isLowRamDevice = false),
        )
        assertEquals(
            DeviceTier.LOW_END,
            DevicePerformanceMonitor.classifyDeviceTier(totalRamMb = 8192L, cpuCores = 8, isLowRamDevice = true),
        )
        assertEquals(
            DeviceTier.MID_RANGE,
            DevicePerformanceMonitor.classifyDeviceTier(totalRamMb = 6144L, cpuCores = 8, isLowRamDevice = false),
        )
        assertEquals(
            DeviceTier.HIGH_END,
            DevicePerformanceMonitor.classifyDeviceTier(totalRamMb = 8192L, cpuCores = 8, isLowRamDevice = false),
        )

        val highCaps = DeviceCapabilities(
            totalRamMb = 12288L,
            cpuCores = 8,
            isLowRamDevice = false,
            tier = DeviceTier.HIGH_END,
            systemReducedMotion = false,
            systemPowerSaveMode = false,
        )
        val highAuto = DevicePerformanceMonitor.resolveConfig(highCaps, PlaybackSettings())
        assertEquals(60, highAuto.targetMaxFps)
        assertEquals(DeviceTier.HIGH_END, highAuto.effectiveTier)
        assertTrue(highAuto.enableBlur)
        assertFalse(highAuto.useRgb565Decoding)
        assertEquals(320, highAuto.decodeThumbnailMaxPx)

        // Low-end phone in AUTO profile keeps smooth GPU animations ON while disabling blur & shadows
        val lowCaps = DeviceCapabilities(
            totalRamMb = 3072L,
            cpuCores = 4,
            isLowRamDevice = true,
            tier = DeviceTier.LOW_END,
            systemReducedMotion = false,
            systemPowerSaveMode = false,
        )
        val lowAuto = DevicePerformanceMonitor.resolveConfig(lowCaps, PlaybackSettings())
        assertEquals(60, lowAuto.targetMaxFps)
        assertEquals(DeviceTier.LOW_END, lowAuto.effectiveTier)
        assertFalse(lowAuto.reducedTransitions)
        assertTrue(lowAuto.enableMarquee)
        assertFalse(lowAuto.enableBlur)
        assertFalse(lowAuto.enableComplexShadows)
        assertFalse(lowAuto.enableAmbientAnimation)
        assertTrue(lowAuto.useRgb565Decoding)

        val lite = DevicePerformanceMonitor.resolveConfig(
            highCaps,
            PlaybackSettings(performanceProfile = PerformanceProfile.LITE),
        )
        assertEquals(60, lite.targetMaxFps)
        assertEquals(DeviceTier.LOW_END, lite.effectiveTier)
        assertFalse(lite.enableBlur)
        assertFalse(lite.enableComplexShadows)
        assertFalse(lite.enableAmbientAnimation)
        assertTrue(lite.useRgb565Decoding)
        assertTrue(lite.reducedTransitions)

        val noBlurPerf = DevicePerformanceMonitor.resolveConfig(
            highCaps,
            PlaybackSettings(performanceProfile = PerformanceProfile.PERFORMANCE, reduceBlurEffects = true),
        )
        assertEquals(60, noBlurPerf.targetMaxFps)
        assertFalse(noBlurPerf.enableBlur)

        val batterySaver = DevicePerformanceMonitor.resolveConfig(
            highCaps,
            PlaybackSettings(performanceProfile = PerformanceProfile.PERFORMANCE, batterySaver = true),
        )
        assertEquals(60, batterySaver.targetMaxFps)
        assertEquals(DeviceTier.LOW_END, batterySaver.effectiveTier)
        assertFalse(batterySaver.enableBlur)
        assertTrue(batterySaver.reducedTransitions)

        val sysReduced = DevicePerformanceMonitor.resolveConfig(
            highCaps.copy(systemReducedMotion = true, systemPowerSaveMode = true),
            PlaybackSettings(performanceProfile = PerformanceProfile.AUTO),
        )
        assertEquals(60, sysReduced.targetMaxFps)
        assertEquals(DeviceTier.LOW_END, sysReduced.effectiveTier)
        assertTrue(sysReduced.reducedTransitions)
        assertFalse(sysReduced.enableMarquee)
    }

    @Test
    fun `track deduplication normalizes signatures and preserves import order`() {
        assertEquals(
            "midnight city|m83",
            RevenRepository.trackSignature("  Midnight   City ", " M83 "),
        )

        val t1 = Track(id = "id_1", title = "Payal", artist = "Yo Yo Honey Singh", sourceProvider = "Spotify")
        val t1DupBySig = Track(id = "id_99", title = " payal ", artist = "yo yo   honey singh", sourceProvider = "YouTube Music")
        val t2 = Track(id = "id_2", title = "Blinding Lights", artist = "The Weeknd", sourceProvider = "Spotify")
        val t2DupById = Track(id = "id_2", title = "Different Title", artist = "Other", sourceProvider = "Spotify")
        val t3 = Track(id = "id_3", title = "Horizon", artist = "Daft Punk", sourceProvider = "Deezer")

        val deduped = RevenRepository.deduplicateTracksPreservingOrder(
            tracks = listOf(t1, t1DupBySig, t2, t2DupById, t3),
        )
        assertEquals(listOf("id_1", "id_2", "id_3"), deduped.map { it.id })

        val incremental = RevenRepository.deduplicateTracksPreservingOrder(
            tracks = listOf(t1, t2, t3),
            existingIds = setOf("id_1"),
            existingSignatures = setOf(RevenRepository.trackSignature("Blinding Lights", "The Weeknd")),
        )
        assertEquals(listOf("id_3"), incremental.map { it.id })
    }

    @Test
    fun `local audio format detector recognizes supported extensions and mime types`() {
        val supported = listOf(
            "song.mp3",
            "LOSSLESS_MIX.FLAC",
            "voice.aac",
            "album_cut.m4a",
            "master.wav",
            "track.ogg",
            "live_set.opus",
            "audio/mpeg",
            "audio/flac",
            "audio/mp4",
            "audio/x-wav",
            "audio/opus",
            "application/ogg",
        )
        supported.forEach { candidate ->
            assertTrue("Expected supported: $candidate", LocalAudioImporter.isSupportedAudioFileName(candidate))
        }

        val unsupported = listOf("", "   ", "cover.jpg", "notes.txt", "clip.mp4", "video/mp4", "application/pdf")
        unsupported.forEach { candidate ->
            assertFalse("Expected unsupported: $candidate", LocalAudioImporter.isSupportedAudioFileName(candidate))
        }
    }

    @Test
    fun `versionCode comparison detects older installs accurately across all historical versions`() {
        assertEquals(86000, VersionComparator.deriveVersionCode("8.60.00"))
        assertEquals(86500, VersionComparator.deriveVersionCode("8.65.00"))
        assertEquals(87000, VersionComparator.deriveVersionCode("8.70.00"))
        assertEquals(87100, VersionComparator.deriveVersionCode("8.71.00"))

        assertTrue(VersionComparator.isReleaseNewer(87100, "8.71.00", installedVersionCode = 86000, installedVersionName = "8.60.00"))
        assertTrue(VersionComparator.isReleaseNewer(87100, "8.71.00", installedVersionCode = 86500, installedVersionName = "8.65.00"))
        assertTrue(VersionComparator.isReleaseNewer(87100, "8.71.00", installedVersionCode = 87000, installedVersionName = "8.70.00"))
        assertFalse(VersionComparator.isReleaseNewer(87100, "8.71.00", installedVersionCode = 87100, installedVersionName = "8.71.00"))
        assertFalse(VersionComparator.isReleaseNewer(87000, "8.70.00", installedVersionCode = 87100, installedVersionName = "8.71.00"))
    }

    @Test
    fun `github release parser validates trusted repository URLs, metadata tags, and dismissal snooze`() {
        assertEquals("https://github.com/aaryaveer405-cmyk/Reven/releases", RevenConfig.GITHUB_RELEASES_PAGE_URL)
        assertEquals("https://github.com/aaryaveer405-cmyk/Reven/releases/latest/download/REVEN.apk", RevenConfig.GITHUB_LATEST_APK_DOWNLOAD_URL)
        assertEquals("https://api.github.com/repos/aaryaveer405-cmyk/Reven/releases/latest", RevenConfig.GITHUB_LATEST_RELEASE_API_URL)

        assertTrue(GitHubReleaseParser.isTrustedGitHubUrl("https://github.com/aaryaveer405-cmyk/Reven/releases/download/v8.71.00/REVEN.apk"))
        assertTrue(GitHubReleaseParser.isTrustedGitHubUrl("https://objects.githubusercontent.com/github-production-release-asset/123/REVEN.apk"))
        assertFalse(GitHubReleaseParser.isTrustedGitHubUrl("http://github.com/aaryaveer405-cmyk/Reven/releases/download/v8.71.00/REVEN.apk"))
        assertFalse(GitHubReleaseParser.isTrustedGitHubUrl("https://github.com/someone-else/evil/releases/download/v1/REVEN.apk"))
        assertFalse(GitHubReleaseParser.isTrustedGitHubUrl("https://evil.example.com/REVEN.apk"))

        val mandatoryBody = """
            <!-- versionCode: 87100 -->
            <!-- mandatory: true -->
            - Improved performance.
            - Better music importing.
        """.trimIndent()
        assertEquals(87100, GitHubReleaseParser.extractExplicitVersionCode(mandatoryBody))
        assertTrue(GitHubReleaseParser.isMandatoryRelease(mandatoryBody))
        assertEquals("- Improved performance.\n- Better music importing.", GitHubReleaseParser.cleanReleaseNotes(mandatoryBody))

        val normalBody = "- Minor polish and bug fixes (not mandatory)."
        assertFalse(GitHubReleaseParser.isMandatoryRelease(normalBody))

        val optionalUpdate = com.example.domain.model.UpdateReleaseInfo(
            tagName = "v8.71.00",
            versionName = "8.71.00",
            versionCode = 87100,
            releaseTitle = "REVEN 8.71.00",
            releaseNotes = normalBody,
            releaseHtmlUrl = RevenConfig.GITHUB_RELEASES_PAGE_URL,
            apkDownloadUrl = RevenConfig.GITHUB_LATEST_APK_DOWNLOAD_URL,
            apkFileName = "REVEN.apk",
            apkSizeBytes = 10_000_000L,
            publishedAt = "2026-12-09T10:00:00Z",
            isMandatory = false,
            isNewerThanInstalled = true,
        )
        val t0 = 1_700_000_000_000L
        assertFalse(
            GitHubReleaseParser.shouldShowPromptAfterDismissal(
                release = optionalUpdate,
                dismissedTag = "v8.71.00",
                dismissedAtMs = t0,
                nowMs = t0 + 60_000L,
            )
        )
        assertTrue(
            GitHubReleaseParser.shouldShowPromptAfterDismissal(
                release = optionalUpdate,
                dismissedTag = "v8.71.00",
                dismissedAtMs = t0,
                nowMs = t0 + RevenConfig.UPDATE_DISMISS_SNOOZE_MS + 1_000L,
            )
        )
        assertTrue(
            GitHubReleaseParser.shouldShowPromptAfterDismissal(
                release = optionalUpdate.copy(tagName = "v8.72.00"),
                dismissedTag = "v8.71.00",
                dismissedAtMs = t0,
                nowMs = t0 + 60_000L,
            )
        )
        assertTrue(
            GitHubReleaseParser.shouldShowPromptAfterDismissal(
                release = optionalUpdate.copy(isMandatory = true),
                dismissedTag = "v8.71.00",
                dismissedAtMs = t0,
                nowMs = t0 + 60_000L,
            )
        )
    }
}
