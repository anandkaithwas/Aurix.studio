package com.aurix.studio

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.core.app.ApplicationProvider
import com.aurix.studio.data.model.Song
import com.aurix.studio.data.prefs.AppSettings
import com.aurix.studio.data.prefs.MiniPlayerStyle
import com.aurix.studio.data.prefs.ThemeMode
import com.aurix.studio.ui.player.MiniPlayer
import com.aurix.studio.ui.player.miniArtSize
import com.aurix.studio.ui.theme.LocalAppSettings
import com.aurix.studio.ui.theme.LocalContainer
import com.aurix.studio.ui.theme.AurixTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * #601 (1.8.9): with "Larger cover" on, the Card mini player's cover is slightly larger (52 dp vs 44 dp);
 * off by default and unchanged for Slim/Pill.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
class MiniLargeCoverTest {
    @get:Rule val compose = createComposeRule()
    private val c get() = ApplicationProvider.getApplicationContext<AurixApp>().container

    @Suppress("UNCHECKED_CAST")
    private fun setPlaying() {
        val song = Song("s601b", "Starlight", durationSec = 240)
        val f = c.player.javaClass.getDeclaredField("_current").apply { isAccessible = true }
        (f.get(c.player) as MutableStateFlow<Song?>).value = song
    }

    @Test fun defaultIsOffAndNonCardStylesAreUnchanged() {
        assertFalse("off as Aurix.Studio comes", AppSettings().view.miniLargeCover)
        assertEquals(44.dp, miniArtSize(MiniPlayerStyle.CARD, largeCover = false))
        assertEquals(52.dp, miniArtSize(MiniPlayerStyle.CARD, largeCover = true))
        assertEquals(40.dp, miniArtSize(MiniPlayerStyle.SLIM, largeCover = false))
        assertEquals(40.dp, miniArtSize(MiniPlayerStyle.SLIM, largeCover = true))
        assertEquals(44.dp, miniArtSize(MiniPlayerStyle.PILL, largeCover = false))
        assertEquals(44.dp, miniArtSize(MiniPlayerStyle.PILL, largeCover = true))
    }

    @Test fun cardMiniPlayerCoverGrowsWhenEnabledAndStaysUnchangedWhenOff() {
        setPlaying()
        var large by mutableStateOf(false)
        compose.setContent {
            val base = AppSettings(themeMode = ThemeMode.DARK)
            val s = base.copy(
                miniPlayerStyle = MiniPlayerStyle.CARD,
                view = base.view.copy(miniLargeCover = large),
            )
            CompositionLocalProvider(LocalContainer provides c) {
                AurixTheme(s, artworkColor = null) {
                    CompositionLocalProvider(LocalAppSettings provides s) {
                        Box(Modifier.width(400.dp).padding(8.dp)) { MiniPlayer(onOpen = {}) }
                    }
                }
            }
        }
        compose.waitForIdle()
        val offBounds = compose.onNodeWithTag("miniCover", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(44f, offBounds.width.value, 0.5f)
        assertEquals(44f, offBounds.height.value, 0.5f)

        compose.runOnUiThread { large = true }
        compose.waitForIdle()
        val onBounds = compose.onNodeWithTag("miniCover", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(52f, onBounds.width.value, 0.5f)
        assertEquals(52f, onBounds.height.value, 0.5f)
        assertTrue("cover grew when enabled", onBounds.width > offBounds.width)
    }
}
