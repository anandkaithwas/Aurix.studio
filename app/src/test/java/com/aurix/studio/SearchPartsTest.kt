package com.aurix.studio

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.unit.Density
import com.aurix.studio.data.lang.SuggestLanguage
import com.aurix.studio.data.model.MoodItem
import com.aurix.studio.data.prefs.AppSettings
import com.aurix.studio.ui.screens.GenreSpine
import com.aurix.studio.ui.screens.LanguageKeys
import com.aurix.studio.ui.screens.MoodTuner
import com.aurix.studio.ui.theme.PrismTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Search's own parts: the language keys, the mood tuner and the genres' spines. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp", application = Application::class)
class SearchPartsTest {
    @get:Rule val compose = createComposeRule()

    private val moods = listOf("Party", "Romance", "Sad", "Energy Boosters").mapIndexed { i, t -> MoodItem("m$i", t, "p$i", 0xFFB3262E) }

    private fun show(fontScale: Float = 1f, content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent {
            val d = LocalDensity.current
            PrismTheme(AppSettings(), artworkColor = null) {
                CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) { Column { content() } }
            }
        }
        compose.waitForIdle()
    }

    @Test fun theLitKeyOpensTheMoodUnderTheNeedle() {
        val opened = mutableListOf<String>()
        show { MoodTuner(moods, { opened += it.title }) }
        compose.onNodeWithTag("moodTunerOpen").performClick()
        compose.onNodeWithContentDescription(tr(R.string.widget_next)).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("moodTunerOpen").performClick()
        // A name at the side is tuned to first, and opened once it's under the needle.
        compose.onNodeWithText("Energy Boosters").performClick()
        compose.waitForIdle()
        assertEquals(listOf("Romance", "Sad"), opened)
        compose.onNodeWithText("Energy Boosters").performClick()
        // Past the last one it goes round.
        compose.onNodeWithContentDescription(tr(R.string.widget_next)).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("moodTunerOpen").performClick()
        assertEquals(listOf("Romance", "Sad", "Energy Boosters", "Party"), opened)
    }

    @Test fun whileTheMoodsLoadItIsSwitchedOff() {
        show { MoodTuner(emptyList(), {}) }
        compose.onNodeWithTag("moodTunerOpen").assertIsNotEnabled()
        compose.onNodeWithContentDescription(tr(R.string.widget_previous)).assertIsNotEnabled()
    }

    @Test fun whenTheMoodsComeItOpensWithOneOnEitherSide() {
        var shown by androidx.compose.runtime.mutableStateOf(emptyList<MoodItem>())
        var opened: String? = null
        show { MoodTuner(shown, { opened = it.title }) }
        compose.runOnIdle { shown = moods }
        compose.onNodeWithTag("moodTunerOpen").assertIsEnabled().performClick()
        assertEquals("Romance", opened)
    }

    private fun languagesFit(fontScale: Float) {
        val picked = mutableListOf<SuggestLanguage>()
        show(fontScale) { LanguageKeys({ picked += it }) }
        for (l in SuggestLanguage.entries) {
            for (t in listOf(l.own, l.label)) {
                val text = compose.onNodeWithText(t, useUnmergedTree = true).fetchSemanticsNode()
                val r = mutableListOf<TextLayoutResult>().also { text.config[SemanticsActions.GetTextLayoutResult].action?.invoke(it) }.single()
                assertTrue("$t fits its key at ${fontScale}x", r.multiParagraph.width <= r.size.width + 0.5f && !r.didOverflowWidth)
            }
            compose.onNodeWithTag("language:" + l.name).performClick()
        }
        assertEquals(SuggestLanguage.entries, picked)
    }

    @Test fun everyLanguageHasAKey() = languagesFit(1f)
    @Test fun theyFitWithLargeText() = languagesFit(1.8f)

    @Test fun aGenreOpens() {
        var opened = false
        show { GenreSpine(moods[0]) { opened = true } }
        compose.onNodeWithText("Party").performClick()
        assertTrue(opened)
    }
}
