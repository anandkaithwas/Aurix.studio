package com.aurix.studio

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.navigation.compose.rememberNavController
import com.aurix.studio.data.model.ArtistRef
import com.aurix.studio.data.model.Song
import com.aurix.studio.data.prefs.AppSettings
import com.aurix.studio.data.prefs.HomeSectionConfig
import com.aurix.studio.data.prefs.HomeSections
import com.aurix.studio.data.prefs.ThemeMode
import com.aurix.studio.ui.LocalNavigator
import com.aurix.studio.ui.Navigator
import com.aurix.studio.ui.screens.BecauseSection
import com.aurix.studio.ui.screens.PlaylistsForYouSection
import com.aurix.studio.ui.theme.AurixTheme
import com.aurix.studio.ui.theme.LocalContainer
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Home's "Because you played" and "Playlists for you" from what's kept on the phone (pictures in `build/dj-screen/`, `video-home-*`). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi", application = android.app.Application::class)
class BecauseScreenTest {
    @get:Rule val compose = createComposeRule()
    private val made = lazy { AppContainer(RuntimeEnvironment.getApplication()) }
    private val c by made

    @After fun close() = made.closeAfterTest()

    private fun songs(n: Int) = listOf("Kesariya" to "Arijit Singh", "Raataan Lambiyan" to "Jubin Nautiyal", "Lover" to "Diljit Dosanjh", "Ranjha" to "B Praak", "Tum Hi Ho" to "Arijit Singh", "Excuses" to "AP Dhillon", "Mann Bharryaa" to "B Praak")
        .mapIndexed { i, (t, a) -> Song("s$n$i", t, listOf(ArtistRef(a)), durationSec = 200) }

    private fun show(name: String, mode: ThemeMode) {
        RuntimeEnvironment.getApplication().getSharedPreferences("because", 0).edit()
            .putString("playlists", """[{"id":"PL1","title":"Arijit Singh: Essentials","subtitle":"Playlist · YouTube Music","picture":null},{"id":"PL2","title":"Best of Diljit","subtitle":"Playlist · Gurpreet","picture":null},{"id":"PL3","title":"B Praak sad songs","subtitle":"Playlist · Music Lover","picture":null}]""").commit()
        runBlocking {
            c.forYou.saveMix("because:1", "Apna Bana Le · Arijit Singh", "", emptyList(), 0, songs(1))
            c.forYou.saveMix("because:2", "Lollipop Lagelu · Pawan Singh", "", emptyList(), 0, songs(2))
            c.forYou.because.first { it.size == 2 }
        }
        compose.setContent {
            AurixTheme(AppSettings(themeMode = mode, reduceMotion = true), artworkColor = null) {
                CompositionLocalProvider(LocalContainer provides c, LocalNavigator provides Navigator(rememberNavController(), openPlayer = {})) {
                    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                        BecauseSection(HomeSectionConfig(HomeSections.BECAUSE, tr(R.string.section_because)), true, 0) { true }
                        PlaylistsForYouSection(HomeSectionConfig(HomeSections.PLAYLISTS, tr(R.string.section_playlists)), 0, null) {}
                    }
                }
            }
        }
        compose.waitForIdle()
        val dir = File("build/dj-screen").apply { mkdirs() }
        File(dir, "video-home-$name.png").outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun eachShelfIsNamedAfterItsSong() {
        show("because", ThemeMode.DARK)
        compose.onNodeWithText("Apna Bana Le · Arijit Singh").assertIsDisplayed()
        compose.onAllNodesWithText(tr(R.string.section_because))[0].assertIsDisplayed()
        compose.onNodeWithText(tr(R.string.section_playlists)).assertExists()
    }

    @Test fun inTheLight() = show("because-light", ThemeMode.LIGHT)
}
