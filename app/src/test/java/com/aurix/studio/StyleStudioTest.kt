package com.aurix.studio

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.aurix.studio.data.looks.BuiltInLooks
import com.aurix.studio.data.prefs.ThemeMode
import com.aurix.studio.ui.screens.LookGrid
import com.aurix.studio.ui.screens.settings.StyleStudioScreen
import com.aurix.studio.ui.screens.settings.VIBE_RACK_TAG
import com.aurix.studio.ui.theme.Backdrop
import com.aurix.studio.ui.theme.VIBE_KINDS
import com.aurix.studio.ui.theme.drawDesign
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Style Studio's rack and the app's own Vibes, worked and drawn for real (pictures in `build/dj-screen/`, `vibe-…`). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w360dp-h900dp-xhdpi")
class StyleStudioTest : ThemeLooksPageHarness() {
    private val dir = File("build/dj-screen").apply { mkdirs() }
    private fun write(name: String, b: Bitmap) = File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    private fun shot(name: String) = write(name, compose.onRoot().captureToImage().asAndroidBitmap())

    @Test fun aTapOnTheRackWearsTheVibe() {
        show(routes = true) { StyleStudioScreen(0.dp) }
        val rack = compose.onNode(androidx.compose.ui.test.hasScrollToIndexAction() and hasAnyAncestor(hasTestTag(VIBE_RACK_TAG)))
        val sleeve = isSelectable() and hasText("Night Session")
        rack.performScrollToNode(sleeve)
        compose.onNode(sleeve).performClick()
        await("Night Session") { container.looks.currentId.value == "night_session" }
        assertEquals(ThemeMode.DARK, stored.themeMode)
        rack.performScrollToNode(sleeve)
        compose.onNode(sleeve and isSelected()).assertExists()
    }

    @Test fun drawnInDark() {
        container.settings.setThemeMode(ThemeMode.DARK); await { stored.themeMode == ThemeMode.DARK }
        show(routes = true) { StyleStudioScreen(0.dp) }
        compose.onNodeWithTag(VIBE_RACK_TAG).assertExists()
        shot("vibe-studio-dark")
    }

    @Test fun drawnInAVibeOfItsOwn() {
        kotlinx.coroutines.runBlocking { container.looks.apply(BuiltInLooks.of("ganga_ghat")!!) }
        await("Ganga Ghat") { container.looks.currentId.value == "ganga_ghat" }
        show(routes = true) { StyleStudioScreen(0.dp) }
        shot("vibe-studio-ghat")
    }

    @Config(qualifiers = "w360dp-h1100dp-xhdpi")
    @Test fun everyVibesCard() {
        container.settings.setThemeMode(ThemeMode.DARK); await { stored.themeMode == ThemeMode.DARK }
        show { Column { LookGrid(BuiltInLooks.all.filter { it.id !in setOf("harvest", "holiday") }, "baraat", onPick = {}, onMore = {}) } }
        for (l in BuiltInLooks.all.take(10)) assertTrue(l.name, compose.onAllNodes(isSelectable() and hasText(l.name)).fetchSemanticsNodes().isNotEmpty())
        shot("vibe-cards")
    }

    /** The Vibe Crate's cards, as the Vibes page has them. */
    @Test fun theCratesCards() {
        container.settings.setThemeMode(ThemeMode.DARK); await { stored.themeMode == ThemeMode.DARK }
        val crate = kotlinx.coroutines.runBlocking { container.lookGallery.looks() }.map { it.look }
        assertTrue(crate.map { it.name }.containsAll(listOf("Truck Art", "Phulkari", "Jugnu", "Kohra", "Chai Tapri", "Dhaba")))
        show { Column { LookGrid(crate.take(6), null, onPick = {}, onMore = null) } }
        shot("vibe-crate")
    }

    /** Each background in dark and in light, on one sheet, and none of them loud: its page color is what's seen most. */
    @Test fun theBackgrounds() {
        val own = Backdrop.entries.filter { it.kind in VIBE_KINDS }
        assertEquals(14, own.size)
        val w = 270; val h = 585
        val sheet = Bitmap.createBitmap(w * 7, h * 4, Bitmap.Config.ARGB_8888)
        val on = android.graphics.Canvas(sheet)
        for ((row, dark) in listOf(true, false).withIndex()) own.forEachIndexed { i, b ->
            val one = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            CanvasDrawScope().draw(Density(0.75f), LayoutDirection.Ltr, Canvas(one.asImageBitmap()), Size(w.toFloat(), h.toFloat())) {
                drawDesign(b.kind, b.colors(dark).map { Color(it) }, dark, 0.3f, 0.75f)
            }
            val seen = IntArray(w * h).also { one.getPixels(it, 0, w, 0, 0, w, h) }
            assertTrue("${b.name} draws something", seen.toSet().size > 8)
            on.drawBitmap(one, (i % 7) * w.toFloat(), (row * 2 + i / 7) * h.toFloat(), null)
        }
        write("vibe-backgrounds", sheet)
    }
}
