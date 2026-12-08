package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.RevenDatabase
import com.example.data.repository.RevenRepository
import com.example.domain.model.Track
import com.example.ui.screens.TermsOnboardingScreen
import com.example.ui.screens.WelcomeScreen
import com.example.ui.theme.RevenTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var db: RevenDatabase
    private lateinit var repository: RevenRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, RevenDatabase::class.java)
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
    }

    @Test
    fun `app name and version match REVEN 8_70_00`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("REVEN", context.getString(R.string.app_name))
        assertEquals("8.70.00", RevenConfig.VERSION_NAME)
    }

    @Test
    fun `welcome screen triggers get started`() {
        var started = false
        composeTestRule.setContent {
            RevenTheme {
                WelcomeScreen(reducedMotion = true, onGetStarted = { started = true })
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Welcome to REVEN").assertIsDisplayed()
        composeTestRule.onNodeWithTag("onboarding_get_started").performClick()
        assertTrue(started)
    }

    @Test
    fun `wrapped eligibility requires 10 unique meaningful plays`() = runTest {
        // Record 5 unique tracks -> not eligible yet
        repeat(5) { idx ->
            repository.recordMeaningfulPlay(
                Track(
                    id = "t_$idx",
                    title = "Track $idx",
                    artist = "Artist A",
                    genre = "Electronic",
                    durationMs = 180_000L,
                ),
                durationListenedMs = 30_000L,
            )
        }
        val before = repository.observeMonthlyWrapped().first()
        assertFalse(before.isEligible)
        assertEquals(5, before.uniqueSongsCount)

        // Short skip (< 15s and < 25%) should NOT count as meaningful play
        repository.recordMeaningfulPlay(
            Track(id = "skip_track", title = "Skipped", artist = "Artist B", durationMs = 200_000L),
            durationListenedMs = 4_000L,
        )
        assertEquals(5, repository.uniqueSongsCount.first())

        // Record 5 more unique tracks -> 10 total -> eligible!
        for (idx in 5 until 10) {
            repository.recordMeaningfulPlay(
                Track(
                    id = "t_$idx",
                    title = "Track $idx",
                    artist = "Artist B",
                    genre = "Ambient",
                    durationMs = 180_000L,
                ),
                durationListenedMs = 45_000L,
            )
        }
        val after = repository.observeMonthlyWrapped().first()
        assertTrue(after.isEligible)
        assertEquals(10, after.uniqueSongsCount)
    }

    @Test
    fun `playlists and liked songs persist in Room`() = runTest {
        val track = Track(id = "track_1", title = "Obsidian Echo", artist = "Nocturne", durationMs = 210_000L)
        assertTrue(repository.toggleLike(track))
        val liked = repository.likedTracks.first()
        assertEquals(1, liked.size)
        assertEquals("Obsidian Echo", liked.first().title)

        val plId = repository.createPlaylist("Late Night", initialTracks = listOf(track))
        repository.togglePinPlaylist(plId)
        val playlists = repository.playlistsWithTracks.first()
        assertEquals(1, playlists.size)
        assertTrue(playlists.first().isPinned)
        assertEquals(1, playlists.first().tracks.size)
    }

    @Test
    fun `terms screen renders separate full page with agree button`() {
        composeTestRule.setContent {
            RevenTheme {
                TermsOnboardingScreen(onAgreeAndContinue = {}, onBack = {})
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Terms of Use").assertIsDisplayed()
        composeTestRule.onNodeWithTag("terms_agree_button").assertExists()
    }
}
