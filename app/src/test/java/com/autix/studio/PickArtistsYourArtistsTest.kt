package com.autix.studio

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.rememberNavController
import com.autix.studio.data.FavoriteArtist
import com.autix.studio.data.prefs.AppSettings
import com.autix.studio.ui.LocalNavigator
import com.autix.studio.ui.Navigator
import com.autix.studio.ui.screens.PickArtistsScreen
import com.autix.studio.ui.theme.LocalContainer
import com.autix.studio.ui.theme.PrismTheme
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * #629 (1.8.9): "Your N artists" in the artist picker shows already-picked artists at the top and lets you unpick them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp", application = PrismApp::class)
class PickArtistsYourArtistsTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = RuntimeEnvironment.getApplication() as PrismApp

    @After fun clearFavorites() {
        app.container.artistPrefs.favorites.value.toList().forEach { app.container.artistPrefs.setFavorite(it, false) }
    }

    @Test fun showsYourNArtistsAndUnpicksOnTap() {
        val a1 = FavoriteArtist("UC1", "Daft Punk")
        val a2 = FavoriteArtist("UC2", "Tame Impala")
        app.container.artistPrefs.setFavorite(a1, true)
        app.container.artistPrefs.setFavorite(a2, true)

        compose.setContent {
            PrismTheme(AppSettings(), artworkColor = null) {
                val nav = rememberNavController()
                CompositionLocalProvider(
                    LocalContainer provides app.container,
                    LocalNavigator provides remember(nav) { Navigator(nav, {}) },
                ) {
                    PickArtistsScreen(onboarding = false, bottomPadding = 0.dp, onDone = {})
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText(trp(R.plurals.your_n_artists, 2)).assertExists()
        compose.onNodeWithText("Daft Punk").assertExists()
        compose.onNodeWithText("Tame Impala").assertExists()

        compose.onNodeWithText("Daft Punk").performClick()
        compose.waitForIdle()
        compose.onNodeWithText(trp(R.plurals.your_n_artists, 1)).assertExists()
        compose.onNodeWithText("Daft Punk").assertDoesNotExist()
    }
}
