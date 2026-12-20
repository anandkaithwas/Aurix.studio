package com.aurix.studio

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.aurix.studio.data.prefs.AppSettings
import com.aurix.studio.data.prefs.ThemeMode
import com.aurix.studio.ui.LocalNavigator
import com.aurix.studio.ui.Navigator
import com.aurix.studio.ui.screens.EqualizerScreen
import com.aurix.studio.ui.screens.WelcomeScreen
import com.aurix.studio.ui.theme.LocalContainer
import com.aurix.studio.ui.theme.PrismTheme
import java.io.File
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The first screen: its ways on can be read and pressed, in both themes and with large text (pictures in `build/welcome/`). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h760dp-xhdpi", application = Application::class)
class WelcomeScreenTest {
    @get:Rule val compose = createComposeRule()
    private val made = lazy { AppContainer(RuntimeEnvironment.getApplication()) }
    @org.junit.After fun close() = made.closeAfterTest()

    private val went = mutableListOf<String>()

    private fun show(mode: ThemeMode, fontScale: Float = 1f) {
        compose.setContent {
            val d = LocalDensity.current
            val nav = Navigator(androidx.navigation.compose.rememberNavController(), openPlayer = {})
            // (Still, or the test would wait for the record to stop.)
            PrismTheme(AppSettings(themeMode = mode, reduceMotion = true), artworkColor = null) {
                CompositionLocalProvider(LocalContainer provides made.value, LocalNavigator provides nav, LocalDensity provides Density(d.density, fontScale)) {
                    WelcomeScreen({ went += "google" }, { went += "account" }, { went += "skip" })
                }
            }
        }
        compose.waitForIdle()
    }

    /** The words of a button stand out from what's right behind them (4.5 to 1, as for any text). */
    private fun assertReadable(label: String) {
        val bmp = compose.onNodeWithText(label, useUnmergedTree = true).captureToImage().asAndroidBitmap()
        val seen = HashMap<Int, Int>()
        for (x in 0 until bmp.width) for (y in 0 until bmp.height) seen.merge(bmp.getPixel(x, y), 1, Int::plus)
        val ground = seen.maxByOrNull { it.value }!!.key
        val best = seen.keys.maxOf { androidx.core.graphics.ColorUtils.calculateContrast(it or (0xFF shl 24), ground or (0xFF shl 24)) }
        assertTrue("\"$label\" against its button: $best", best >= 4.5)
    }

    private fun shot(name: String) {
        val dir = File("build/welcome").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun everyWayOn(mode: ThemeMode, name: String, fontScale: Float = 1f) {
        show(mode, fontScale)
        val labels = listOf(R.string.sign_in_with_google, R.string.welcome_go_on, R.string.prism_account, R.string.restore_from_a_backup).map { tr(it) }
        for (l in labels) {
            compose.onNode(hasText(l) and hasClickAction()).assertIsDisplayed()
            assertReadable(l)
            val r = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(l, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(r)
            val m = r.single().multiParagraph
            assertTrue("\"$l\" is cut off", !m.didExceedMaxLines && m.height <= r.single().size.height + 1f && (0 until m.lineCount).all { m.getLineWidth(it) <= r.single().size.width + 1f })
        }
        shot(name)
        for (l in labels.take(3)) compose.onNodeWithText(l).performClick()
        assertEquals(listOf("google", "skip", "account"), went)
    }

    @Test fun inTheLightTheme() = everyWayOn(ThemeMode.LIGHT, "light")
    @Test fun inTheDarkTheme() = everyWayOn(ThemeMode.DARK, "dark")
    /** It opens at the buttons, however large the text. */
    @Test fun withLargeText() = everyWayOn(ThemeMode.LIGHT, "large-text", 1.8f)
    @Test @Config(qualifiers = "w760dp-h360dp-land-xhdpi") fun onItsSide() = everyWayOn(ThemeMode.DARK, "side")

    /** The AI Equalizer's page with nothing playing: on, waiting, and its amounts can be picked. */
    @Test @Config(qualifiers = "w360dp-h2600dp-xhdpi") fun theAiEqualizersPage() {
        compose.setContent {
            val nav = Navigator(androidx.navigation.compose.rememberNavController(), openPlayer = {})
            PrismTheme(AppSettings(themeMode = ThemeMode.LIGHT, reduceMotion = true), artworkColor = null) {
                CompositionLocalProvider(LocalContainer provides made.value, LocalNavigator provides nav) { EqualizerScreen(androidx.compose.ui.unit.Dp(0f)) }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText(tr(R.string.ai_eq_waiting)).assertExists()
        compose.onNodeWithText(tr(R.string.strong)).performClick()
        compose.waitForIdle()
        val kept = kotlinx.coroutines.runBlocking {
            kotlinx.coroutines.withTimeout(5_000) { made.value.settings.flow.first { it.eq.aiAmount == com.aurix.studio.data.prefs.AiEqAmount.STRONG } }
        }
        assertEquals(AppSettings().eq.copy(aiAmount = com.aurix.studio.data.prefs.AiEqAmount.STRONG), kept.eq)
        shot("ai-equalizer")
    }
}
