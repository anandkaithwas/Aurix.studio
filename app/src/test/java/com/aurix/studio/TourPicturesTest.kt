package com.aurix.studio

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.rememberNavController
import com.aurix.studio.data.prefs.AppSettings
import com.aurix.studio.data.prefs.ThemeMode
import com.aurix.studio.ui.LocalNavigator
import com.aurix.studio.ui.Navigator
import com.aurix.studio.ui.theme.AurixTheme
import com.aurix.studio.ui.theme.LocalContainer
import com.aurix.studio.ui.tour.Coach
import com.aurix.studio.ui.tour.CoachLayer
import com.aurix.studio.ui.tour.FirstSteps
import com.aurix.studio.ui.tour.FirstStepsClosing
import com.aurix.studio.ui.tour.TourAnchor
import com.aurix.studio.ui.tour.TourOverlay
import com.aurix.studio.ui.tour.TourPlan
import com.aurix.studio.ui.tour.TourState
import com.aurix.studio.ui.tour.Tour
import com.aurix.studio.ui.tour.tourAnchor
import com.aurix.studio.ui.tour.whatsNewPlan
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The tour as it's seen: What's new, a step on the coach and the closing card (pictures in `build/dj-screen/`, `mode-tour-*`). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi", application = android.app.Application::class)
class TourPicturesTest {
    @get:Rule val compose = createComposeRule()
    private val made = lazy { AppContainer(RuntimeEnvironment.getApplication()) }
    private val c by made

    @After fun close() { Coach.skip(); made.closeAfterTest() }

    private fun show(name: String, mode: ThemeMode = ThemeMode.DARK, accent: Long = 0xFFFF4713, fontScale: Float = 1f, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
        compose.setContent {
            val d = LocalDensity.current
            AurixTheme(AppSettings(themeMode = mode, reduceMotion = true, accent = accent.toInt()), artworkColor = null) {
                CompositionLocalProvider(LocalContainer provides c, LocalDensity provides Density(d.density, fontScale), LocalNavigator provides Navigator(rememberNavController(), openPlayer = {})) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
                }
            }
        }
        shot(name)
    }

    private fun shot(name: String) {
        compose.waitForIdle(); compose.mainClock.advanceTimeBy(900); compose.waitForIdle()
        val dir = File("build/dj-screen").apply { mkdirs() }
        File(dir, "mode-tour-$name.png").outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val plan: TourPlan get() = whatsNewPlan(Tour.V1_9_0, returning = true)!!

    @Test fun whatsNewFromTheLastRelease() {
        var done = 0
        show("new") { TourOverlay(plan, onOpen = {}, onDone = { done++ }) }
        compose.onNodeWithText(tr(R.string.start)).performClick(); shot("new-1")
        compose.onNodeWithText(tr(R.string.tour_110_title)).assertIsDisplayed()
        compose.onNodeWithText(tr(R.string.widget_next)).performClick(); shot("new-2")
        compose.onNodeWithText(tr(R.string.tour_110_because)).assertIsDisplayed()
        compose.onNodeWithText(tr(R.string.done)).performClick()
        assertEquals(1, done)
    }

    @Test fun inTheLightTheme() = show("new-light", ThemeMode.LIGHT, 0xFF17D3E6) { TourOverlay(plan.at(1), onOpen = {}, onDone = {}) }

    @Config(qualifiers = "w320dp-h533dp-xhdpi")
    @Test fun onASmallPhoneWithLargeText() = show("new-320-large-text", fontScale = 1.5f) { TourOverlay(plan.at(1), onOpen = {}, onDone = {}) }

    @Test fun aStepOnTheCoach() {
        FirstSteps.start(RuntimeEnvironment.getApplication()) { }
        compose.mainClock.autoAdvance = true
        Coach.run!!.apply { repeat(5) { next() } }
        show("step") {
            Box(Modifier.align(Alignment.TopEnd).padding(top = 120.dp, end = 70.dp).size(42.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh).tourAnchor(TourAnchor.VIDEO_KEY))
            Coach.run?.let { CoachLayer(it, TourState(route = com.aurix.studio.ui.Routes.HOME), reduceMotion = true) }
        }
        compose.onNodeWithText(tr(R.string.first_steps_video)).assertIsDisplayed()
    }

    @Test fun theClosingCard() = show("end") { FirstStepsClosing({}, {}) }
}
