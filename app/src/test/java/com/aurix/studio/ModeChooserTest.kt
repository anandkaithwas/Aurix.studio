package com.aurix.studio

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.aurix.studio.data.prefs.AppSettings
import com.aurix.studio.data.prefs.OpenIn
import com.aurix.studio.data.prefs.ThemeMode
import com.aurix.studio.ui.ModeChooser
import com.aurix.studio.ui.theme.AurixTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** "Music or video?": each deck opens its side, once, and only a ticked box is remembered (pictures in `build/dj-screen/`). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi", application = Application::class)
class ModeChooserTest {
    @get:Rule val compose = createComposeRule()
    private val picked = mutableListOf<Pair<OpenIn, Boolean>>()

    private fun show(name: String, fontScale: Float = 1f, mode: ThemeMode = ThemeMode.DARK, accent: Long? = null, still: Boolean = true) {
        compose.setContent {
            val d = LocalDensity.current
            AurixTheme(AppSettings(themeMode = mode, reduceMotion = still).let { if (accent == null) it else it.copy(accent = accent.toInt()) }, artworkColor = null) {
                CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) { ModeChooser { what, keep -> picked += what to keep } }
            }
        }
        if (still) shot(name)
    }

    private fun shot(name: String) {
        if (compose.mainClock.autoAdvance) compose.waitForIdle()
        val dir = File("build/dj-screen").apply { mkdirs() }
        File(dir, "mode-$name.png").outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun aTapOpensThatSideOnceAndRemembersNothing() {
        show("chooser")
        compose.onNodeWithTag("mode:music").assertIsDisplayed()
        compose.onNodeWithTag("mode:remember").assertIsDisplayed().assertIsOff().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag("mode:video").performClick()
        compose.onNodeWithTag("mode:music").performClick()
        compose.waitForIdle()
        assertEquals("the first tap counts", listOf(OpenIn.VIDEO to false), picked)
    }

    @Test fun inTheOwnersOrange() = show("chooser-orange", accent = 0xFFFF4713)
    @Test fun inPurple() = show("chooser-purple", accent = 0xFF8B3DFF)
    @Test fun inGrey() = show("chooser-grey", accent = 0xFF9E9E9E)

    /** The two come apart as the page opens, and the one picked sweeps over the other before it opens. */
    @Test fun thePickedSideSweepsOverTheOther() {
        compose.mainClock.autoAdvance = false
        show("", accent = 0xFFFF4713, still = false)
        compose.mainClock.advanceTimeBy(180)
        shot("chooser-moving-in")
        compose.mainClock.advanceTimeBy(1_500)
        compose.onNodeWithTag("mode:video").performClick()
        compose.mainClock.advanceTimeBy(260)
        shot("chooser-moving-out")
        assertEquals("not before it's over", 0, picked.size)
        compose.mainClock.advanceTimeBy(600)
        assertEquals(listOf(OpenIn.VIDEO to false), picked)
    }

    /** What moves comes to rest: a page that draws without an end takes its time from the music. */
    @Test fun afterAWhileNothingMoves() {
        show("", still = false)
        compose.mainClock.advanceTimeBy(12_000)
        compose.waitForIdle()
        compose.onNodeWithTag("mode:music").performClick()
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(OpenIn.MUSIC, picked.single().first)
    }

    @Test fun aTickedBoxIsRemembered() {
        show("chooser-light", mode = ThemeMode.LIGHT)
        compose.onNodeWithTag("mode:remember").performClick().assertIsOn()
        compose.onNodeWithTag("mode:music").performClick()
        compose.waitForIdle()
        assertEquals(listOf(OpenIn.MUSIC to true), picked)
    }

    @Config(qualifiers = "w320dp-h533dp-xhdpi")
    @Test fun everythingCanBeReachedOnASmallPhoneWithLargeText() {
        show("chooser-320-large-text", 1.5f)
        compose.onNodeWithTag("mode:remember").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("mode:video").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(OpenIn.VIDEO, picked.single().first)
    }

    @Config(qualifiers = "w780dp-h360dp-land-xhdpi")
    @Test fun aPhoneOnItsSide() {
        show("chooser-land")
        compose.onNodeWithTag("mode:music").assertIsDisplayed()
        compose.onNodeWithTag("mode:video").assertIsDisplayed()
    }
}
