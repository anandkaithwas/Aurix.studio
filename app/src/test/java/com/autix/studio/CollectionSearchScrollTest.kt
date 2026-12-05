package com.autix.studio

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.rememberNavController
import com.autix.studio.data.SongsFrom
import com.autix.studio.data.model.CollectionKind
import com.autix.studio.data.model.CollectionPage
import com.autix.studio.data.model.PlaylistItem
import com.autix.studio.data.model.Song
import com.autix.studio.data.prefs.AppSettings
import com.autix.studio.ui.LocalNavigator
import com.autix.studio.ui.Navigator
import com.autix.studio.ui.screens.CollectionContent
import com.autix.studio.ui.screens.CollectionType
import com.autix.studio.ui.screens.LiveCollection
import com.autix.studio.ui.screens.SongsFromSheet
import com.autix.studio.ui.theme.LocalContainer
import com.autix.studio.ui.theme.PrismTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 1.8.9 Batch C Compose UI tests:
 * - I78: tapping a playlist's search box scrolls it to the top of the screen.
 * - I97 (#666): SongsFromSheet with stale ids shows none picked and saves count 0.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi", application = android.app.Application::class)
class CollectionSearchScrollTest {
    @get:Rule val compose = createComposeRule()

    private val made = lazy { AppContainer(RuntimeEnvironment.getApplication()) }
    private val container by made

    @After fun close() = made.closeAfterTest()

    @Test
    fun tappingPlaylistSearchMovesItToTheTop() {
        val songs = (1..40).map { Song("vid%08d".format(it), "Song $it") }
        val page = CollectionPage("PLtest", CollectionKind.PLAYLIST, "My Playlist", "40 songs", thumbnail = null, songs = songs)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val live = LiveCollection(page, scope, null)
        try {
            compose.setContent {
                val nav = Navigator(rememberNavController(), openPlayer = {})
                CompositionLocalProvider(LocalContainer provides container, LocalNavigator provides nav) {
                    PrismTheme(AppSettings(), artworkColor = null) {
                        CollectionContent(CollectionType.PLAYLIST, live, initialGenre = null, bottomPadding = 0.dp) {}
                    }
                }
            }
            compose.waitForIdle()
            val beforeTop = compose.onNodeWithTag("collectionSearch", useUnmergedTree = true).getBoundsInRoot().top
            compose.onNodeWithTag("collectionSearch", useUnmergedTree = true).performClick()
            compose.waitForIdle()
            val afterTop = compose.onNodeWithTag("collectionSearch", useUnmergedTree = true).getBoundsInRoot().top
            assertTrue("search box moved up toward the top (before=$beforeTop, after=$afterTop)", afterTop < beforeTop)
            assertTrue("search box sits near the top bar (after=$afterTop)", afterTop <= 140.dp)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun songsFromPickerWithStaleIdsSavesZeroPickedPlaylists() {
        val stale = SongsFrom(liked = true, playlists = listOf("PLgone1", "PLgone2", "PLgone3", "PLgone4"))
        val playlists = listOf(PlaylistItem("PLreal1", "Gym", "", null), PlaylistItem("PLreal2", "Road", "", null))
        var saved: SongsFrom? = null
        compose.setContent {
            PrismTheme(AppSettings(), artworkColor = null) {
                SongsFromSheet(stale, playlists, onDismiss = {}) { saved = it }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("fromDone", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertEquals(SongsFrom(liked = true, playlists = emptyList()), saved)
    }
}
