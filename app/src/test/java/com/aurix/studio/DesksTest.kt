package com.aurix.studio

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.aurix.studio.data.looks.BuiltInLooks
import com.aurix.studio.data.prefs.ThemeMode
import com.aurix.studio.ui.screens.settings.HomeLibraryPage
import com.aurix.studio.ui.screens.settings.LyricsSingPage
import com.aurix.studio.ui.screens.settings.PlaybackPage
import com.aurix.studio.ui.screens.settings.PlayerPage
import com.aurix.studio.ui.screens.settings.SettingsPageId
import com.aurix.studio.ui.screens.settings.SettingsTags
import com.aurix.studio.ui.screens.settings.SettingsUnitLit
import com.aurix.studio.ui.screens.settings.TabsMiniPlayerPage
import com.aurix.studio.ui.screens.settings.TextIconsPage
import com.aurix.studio.ui.screens.settings.ThemeColorsPage
import com.aurix.studio.ui.tour.TourOverlay
import com.aurix.studio.ui.tour.whatsNewPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Style Studio's desks as equipment, and the tour in the same room, drawn for real (`build/dj-screen/vibe-desk-…`, `vibe-tour-…`). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w360dp-h800dp-xhdpi")
class DesksTest : ThemeLooksPageHarness() {
    private fun shot(name: String) = File(File("build/dj-screen").apply { mkdirs() }, "$name.png").outputStream()
        .use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }

    private fun desk(name: String, mode: ThemeMode, page: @Composable () -> Unit) {
        container.settings.setThemeMode(mode); await { stored.themeMode == mode }
        show(routes = true) { page() }
        shot("vibe-desk-$name")
        // Each titled group is a unit of the rack.
        assertTrue(units().isNotEmpty())
    }

    private fun units() = compose.onAllNodes(hasTestTag(SettingsTags.GROUP)).fetchSemanticsNodes().filter { SettingsUnitLit in it.config }

    @Test fun colorDesk() = desk("color", ThemeMode.DARK) { ThemeColorsPage(0.dp, onSearch = {}) }
    @Test fun colorDeskInLight() = desk("color-light", ThemeMode.LIGHT) { ThemeColorsPage(0.dp, onSearch = {}) }
    @Test fun typeDesk() = desk("type", ThemeMode.DARK) { TextIconsPage(0.dp, onSearch = {}) }
    @Test fun playerDesk() = desk("player", ThemeMode.DARK) { PlayerPage(0.dp, onSearch = {}) }
    @Test fun lyricsDesk() = desk("lyrics", ThemeMode.LIGHT) { LyricsSingPage(0.dp, onSearch = {}) }
    @Test fun homeDesk() = desk("home", ThemeMode.DARK) { HomeLibraryPage(0.dp, onSearch = {}) }
    @Test fun barDesk() = desk("bar", ThemeMode.LIGHT) { TabsMiniPlayerPage(0.dp, onSearch = {}) }

    @Config(qualifiers = "w360dp-h800dp-xhdpi")
    @Test fun aDeskInAVibeAtLargeText() {
        kotlinx.coroutines.runBlocking { container.looks.apply(BuiltInLooks.of("ganga_ghat")!!) }
        await("Ganga Ghat") { container.looks.currentId.value == "ganga_ghat" }
        show(fontScale = 1.5f) { TabsMiniPlayerPage(0.dp, onSearch = {}) }
        shot("vibe-desk-large")
        assertNoRowTextIsCutOff()
    }

    /** A unit's lamp is a real reading: lit while something in it isn't as the app comes, and out again once it is. */
    @Config(qualifiers = "w360dp-h6000dp-xhdpi")
    @Test fun aUnitsLampIsLitWhileSomethingInItIsChanged() {
        show { ThemeColorsPage(0.dp, onSearch = {}) }
        fun first() = units().first().config[SettingsUnitLit]
        val before = stored.reduceMotion
        val was = first()
        container.settings.setReduceMotion(!before); await { stored.reduceMotion != before }
        compose.waitForIdle()
        assertTrue("lit with a change in it", first())
        container.settings.setReduceMotion(before); await { stored.reduceMotion == before }
        compose.waitForIdle()
        assertEquals(was, first())
    }

    /** Settings that aren't about the look stay as they were: no units, and a plain title. */
    @Test fun otherSettingsPagesAreNotDesks() {
        show { PlaybackPage(0.dp, onSearch = {}) }
        assertEquals(0, units().size)
        assertEquals(SettingsPageId.PLAYBACK.title, compose.onNodeWithTag(SettingsTags.PAGE_TITLE).fetchSemanticsNode().config[SemanticsProperties.Text].first().text)
    }

    private fun tour(name: String, page: Int) {
        show(routes = true) { TourOverlay(whatsNewPlan(71, returning = true)!!.at(page), onOpen = {}, onDone = {}) }
        shot("vibe-tour-$name")
    }

    @Test fun theTourOpens() = tour("0", 0)
    @Test fun theToursHeadline() = tour("1", 1)
    @Test fun theToursTools() { container.settings.setThemeMode(ThemeMode.LIGHT); await { stored.themeMode == ThemeMode.LIGHT }; tour("2", 2) }
}
