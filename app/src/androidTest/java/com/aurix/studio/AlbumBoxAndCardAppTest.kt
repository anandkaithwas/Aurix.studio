package com.aurix.studio

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The box itself, in Prism: a playlist of test songs with a long description, opened from Library. */
@RunWith(AndroidJUnit4::class)
class AlbumBoxInPrismTest {
    @get:Rule val compose = androidx.compose.ui.test.junit4.createEmptyComposeRule()
    @get:Rule val shots = ScreenshotOnFailure()

    @Test fun aLongDescriptionIsAClosedBoxWithItsCredit() {
        Fixture.ready()
        val body = "An imagined record, made over two winters in a small town by the sea. ".repeat(8).trim()
        Fixture.container.prismLibrary.create(
            "Test long player", Fixture.songs(3),
            "$body\n\nFrom Wikipedia (https://en.wikipedia.org/wiki/Imagined_(album)) under Creative Commons Attribution CC-BY-SA 3.0 (https://creativecommons.org/licenses/by-sa/3.0/legalcode)",
        )
        Fixture.launch()
        compose.tapTab("Library")
        repeat(8) {
            if (compose.onAllNodes(hasText("Test long player")).fetchSemanticsNodes().isNotEmpty()) return@repeat
            compose.onRoot().performTouchInput { swipeUp(startY = centerY + height * 0.2f, endY = centerY - height * 0.2f) }
            compose.waitForIdle()
        }
        compose.clickWhenFound(hasText("Test long player") and hasClickAction(), 15_000)
        compose.waitForText("Show more")
        // Play stays above the box: under it, a long description pushed Play behind the mini player.
        val play = compose.onAllNodes(hasText("Play") and hasClickAction()).fetchSemanticsNodes().single().boundsInRoot
        val more = compose.onAllNodes(hasText("Show more", substring = true)).fetchSemanticsNodes().first().boundsInRoot
        assertTrue("Play at ${play.bottom}, the box's Show more at ${more.top}", play.bottom <= more.top)
        assertTrue("the credit's there", compose.onAllNodes(hasText("From Wikipedia", substring = true)).fetchSemanticsNodes().isNotEmpty())
        assertTrue("its address isn't read out", compose.onAllNodes(hasText("https", substring = true)).fetchSemanticsNodes().isEmpty())
        Fixture.screenshot("album-box-closed")
        compose.clickWhenFound(hasText("Show more") and hasClickAction())
        compose.waitForText("Show less")
        compose.waitForIdle()
        Fixture.screenshot("album-box-open")
    }
}
