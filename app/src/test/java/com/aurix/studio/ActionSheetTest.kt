package com.aurix.studio

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.aurix.studio.data.prefs.AppSettings
import com.aurix.studio.data.prefs.ThemeMode
import com.aurix.studio.ui.components.ActionGroup
import com.aurix.studio.ui.components.ActionHeader
import com.aurix.studio.ui.components.ActionItem
import com.aurix.studio.ui.components.QuickActions
import com.aurix.studio.ui.components.SheetIconButton
import com.aurix.studio.ui.components.StudioInk
import com.aurix.studio.ui.components.padRows
import com.aurix.studio.ui.theme.AurixIcons
import com.aurix.studio.ui.theme.AurixTheme
import com.aurix.studio.ui.theme.Studio
import com.aurix.studio.ui.theme.contrastRatio
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The menus behind ⋯ as studio panels: how their pads lie, that they can be read, and pictures of them (`build/dj-screen/`). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h1500dp-xhdpi", application = Application::class)
class ActionSheetTest {
    @get:Rule val compose = createComposeRule()
    private val taps = mutableListOf<String>()

    private fun a(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector = AurixIcons.Info, value: String? = null, active: Boolean = false, danger: Boolean = false, chip: String? = null) =
        ActionItem(icon, label, value, active, danger = danger, chip = chip) { taps += label }

    private fun names(rows: List<List<ActionItem>>) = rows.map { r -> r.map { it.label } }

    @Test fun padsLieTwoByTwoWithChipsAndDeletesOnTheirOwn() {
        val x = a("x", chip = "x"); val y = a("y", chip = "y")
        assertEquals(listOf(listOf("1", "2"), listOf("3")), names(padRows(listOf(a("1"), a("2"), a("3")), 2)))
        assertEquals("the chips wait for their line to fill", listOf(listOf("1", "2"), listOf("x", "y"), listOf("3")), names(padRows(listOf(a("1"), x, y, a("2"), a("3")), 2)))
        assertEquals("chips first", listOf(listOf("x", "y"), listOf("1", "2")), names(padRows(listOf(x, y, a("1"), a("2")), 2)))
        assertEquals("chips last", listOf(listOf("1"), listOf("x", "y")), names(padRows(listOf(a("1"), x, y), 2)))
        assertEquals("one artist is a pad like any other", listOf(listOf("1", "x")), names(padRows(listOf(a("1"), x), 2)))
        assertEquals("a delete is alone", listOf(listOf("1"), listOf("gone"), listOf("2")), names(padRows(listOf(a("1"), a("gone", danger = true), a("2")), 2)))
        val all = listOf(a("1"), a("2"), a("3"), x, y, a("gone", danger = true), a("4"), a("5"))
        for (across in 1..2) assertEquals("nothing is lost or shown twice", all.map { it.label }.sorted(), padRows(all, across).flatten().map { it.label }.sorted())
    }

    @Test fun everyInkReadsOnEveryPad() {
        for (pad in listOf(Studio.PANEL, Studio.KEY, Studio.KEY_LIT, Studio.WELL)) {
            assertTrue(contrastRatio(Studio.INK, pad) >= 4.5f)
            assertTrue("quiet on $pad", contrastRatio(Studio.QUIET, pad) >= 4.5f)
        }
        assertTrue(contrastRatio(Studio.HOT, Studio.KEY) >= 4.5f)
        // The lamp takes any accent, a white cover's or a black one's too.
        for (c in listOf(Color.White, Color.Black, Color(0xFFB71C1C), Color(0xFF1A237E), Color(0xFFFFEB3B))) {
            val lamp = Studio.lamp(c)
            assertTrue("$c", contrastRatio(lamp, Studio.KEY) >= 3f)
            assertTrue("$c", contrastRatio(Studio.inkOn(lamp), lamp) >= 4.5f)
        }
    }

    @Composable private fun PlayerMenu() = Column(Modifier.fillMaxWidth().background(Studio.PANEL).padding(top = 16.dp, bottom = 22.dp)) {
        ActionHeader(null, "Raat Bhar", "Arijit Singh, Shreya Ghoshal, Sajid-Wajid, Kausar Munir") {
            SheetIconButton(AurixIcons.HeartFilled, "Like", active = true) { taps += "Like" }
            SheetIconButton(AurixIcons.Share, "Share") { taps += "Share" }
        }
        QuickActions(listOf(a("Radio", AurixIcons.Radio), a("Download", AurixIcons.DownloadDone, "Downloaded", true), a("Playlist", AurixIcons.PlaylistAdd), a("Sleep", AurixIcons.Moon))) { it.onClick() }
        ActionGroup("This song", listOf(
            a("Add a tag", AurixIcons.Tag), a("Go to album", AurixIcons.Album, "Heropanti"),
            a("Go to Arijit Singh", AurixIcons.Person, chip = "Arijit Singh"), a("Go to Shreya Ghoshal", AurixIcons.Person, chip = "Shreya Ghoshal"), a("Go to Sajid-Wajid", AurixIcons.Person, chip = "Sajid-Wajid"), a("Go to Kausar Munir", AurixIcons.Person, chip = "Kausar Munir"),
            a("Song credits", AurixIcons.Info), a("Song details", AurixIcons.Replay), a("Play a different version", AurixIcons.SwapVertical), a("Change cover", AurixIcons.Photo, active = true), a("Not for me", AurixIcons.ThumbDown),
        )) { it.onClick() }
        ActionGroup("Lyrics", listOf(
            a("Open Mic", AurixIcons.Mic), a("Lyrics source", AurixIcons.Lyrics), a("Lyrics timing", AurixIcons.Timer), a("Sync these lyrics", AurixIcons.Sync),
            a("Translate lyrics", AurixIcons.Translate, "Off"), a("Romanize lyrics", AurixIcons.Romanize, "On", true), a("Download lyrics again", AurixIcons.Refresh),
        )) { it.onClick() }
        ActionGroup(null, listOf(a("Clear everything after this", AurixIcons.Delete, danger = true), a("Player settings", AurixIcons.Settings), a("Edit this menu", AurixIcons.Edit))) { it.onClick() }
    }

    private fun show(mode: ThemeMode, fontScale: Float = 1f, name: String) {
        compose.setContent {
            val d = LocalDensity.current
            AurixTheme(AppSettings(themeMode = mode, reduceMotion = true), artworkColor = null) {
                CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) { Box { StudioInk { PlayerMenu() } } }
            }
        }
        compose.waitForIdle()
        val dir = File("build/dj-screen").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Whatever the page's theme, the panel is the same dark one: the words can't be washed out by what's behind. */
    @Test fun theMenuIsAPanelInTheLightThemeToo() {
        show(ThemeMode.LIGHT, name = "menu-light")
        val shot = compose.onRoot().captureToImage().asAndroidBitmap()
        assertEquals(Studio.PANEL.toArgb(), shot.getPixel(4, 4))
    }

    @Test fun everyPadOpensWhatItSaysAndIsLargeEnough() {
        show(ThemeMode.DARK, name = "menu-dark")
        for (chip in listOf("Go to Arijit Singh", "Go to Kausar Munir")) {
            compose.onNode(hasContentDescription(chip) and hasClickAction()).assertHeightIsAtLeast(48.dp).performClick()
            assertEquals(chip, taps.last())
        }
        compose.onNode(androidx.compose.ui.test.hasText("Clear everything after this") and hasClickAction()).assertHeightIsAtLeast(48.dp).performClick()
        assertEquals("Clear everything after this", taps.last())
    }

    /** "Downloaded" was broken before its last letter: no word is, on the narrowest phone or with large text. */
    @Config(qualifiers = "w320dp-h900dp-xhdpi")
    @Test fun noQuickPadBreaksAWordInTwo() {
        for (words in listOf(listOf("Radio", "Downloaded", "Playlist", "Sleep"), listOf("Zur Warteschlange", "Wiedergabeliste", "Radio", "Herunterladen"))) for (scale in listOf(1f, 1.5f)) {
            taps.clear()
            shown.value = words to scale
            if (!started) {
                started = true
                compose.setContent {
                    val d = LocalDensity.current
                    val (labels, by) = shown.value
                    AurixTheme(AppSettings(reduceMotion = true), artworkColor = null) {
                        CompositionLocalProvider(LocalDensity provides Density(d.density, by)) { StudioInk { QuickActions(labels.map { a(it) }) { it.onClick() } } }
                    }
                }
            }
            compose.waitForIdle()
            for (w in words) {
                val lines = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
                compose.onNode(androidx.compose.ui.test.hasText(w), useUnmergedTree = true).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { it(lines) }
                val t = lines.single()
                for (l in 0 until t.lineCount - 1) assertTrue("$w at $scale is broken in line ${l + 1}", w[t.getLineEnd(l) - 1] == ' ' || w.getOrNull(t.getLineEnd(l)) == ' ')
            }
        }
    }
    private val shown = androidx.compose.runtime.mutableStateOf(listOf("x") to 1f)
    private var started = false

    @Config(qualifiers = "w320dp-h2400dp-xhdpi")
    @Test fun aSmallPhoneWithLargeText() = show(ThemeMode.DARK, 1.5f, "menu-320-large-text")
}
