package com.aurix.studio

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import com.aurix.studio.ui.WELCOME_TAG
import com.aurix.studio.ui.WelcomeMomentContent
import com.aurix.studio.ui.theme.PrismTheme
import com.aurix.studio.data.prefs.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** "Welcome to Aurix.Studio." as the app opens: it says so, goes by itself, and a tap goes straight on. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi", application = android.app.Application::class)
class WelcomeMomentTest {
    @get:Rule val compose = createComposeRule()
    private var done = 0

    private fun show(still: Boolean) {
        compose.mainClock.autoAdvance = false
        compose.setContent { PrismTheme(AppSettings(), artworkColor = null) { WelcomeMomentContent(still) { done++ } } }
        compose.mainClock.advanceTimeByFrame()
    }

    @Test fun itWelcomesAndThenGoesByItself() {
        assertEquals("Welcome to Aurix.Studio.", tr(R.string.welcome_message))
        show(still = false)
        compose.onNode(hasContentDescription(tr(R.string.welcome_message))).assertExists()
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals("the words are still coming", 0, done)
        compose.mainClock.advanceTimeBy(3_000)
        assertEquals("gone once, by itself", 1, done)
    }

    @Test fun aTapGoesStraightOn() {
        show(still = false)
        compose.onNodeWithTag(WELCOME_TAG).performTouchInput { click() }
        compose.mainClock.advanceTimeBy(600)
        assertEquals(1, done)
        compose.mainClock.advanceTimeBy(4_000)
        assertEquals("only once", 1, done)
    }

    @Test fun withMotionReducedItIsShorter() {
        show(still = true)
        compose.mainClock.advanceTimeBy(1_200)
        assertEquals(1, done)
    }

    /** Every language's message names the app, so none reads as an unfinished sentence. */
    @Test fun everyLanguageNamesTheApp() {
        val files = java.io.File("src/main/res").listFiles().orEmpty().map { java.io.File(it, "strings.xml") }.filter { it.exists() }
        assertTrue(files.size >= 32)
        for (f in files) {
            val said = Regex("<string name=\"welcome_message\">(.*?)</string>").find(f.readText())?.groupValues?.get(1)
            assertTrue("${f.parentFile.name}: $said", said != null && "Aurix.Studio" in said)
        }
    }
}
