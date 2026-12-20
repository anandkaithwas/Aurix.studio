package com.aurix.studio

import com.aurix.studio.ui.tour.FirstSteps
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.8.8 (plan-tour.md §3 B, D11): a new install's first visit is one thing at a time. The two Home offer cards
 * (Performance mode, Smart Downloads) wait while First steps is pending. The rule, and that Home asks it where they're
 * shown. No season's question comes at all.
 */
class FirstRunOrderTest {
    @Test fun theOfferCardsWaitWhileFirstStepsIsPending() {
        assertTrue(FirstSteps.offersWait(pending = true))
        assertFalse(FirstSteps.offersWait(pending = false))
    }

    private fun source(path: String) = File("src/main/java/com/aurix/studio/$path").readText()

    @Test fun homeAsksBeforeEitherOfferCard() {
        val home = source("ui/screens/HomeScreen.kt")
        for (offer in listOf("PerformanceOffer(")) {
            val line = home.lines().single { offer in it && "item(key" in it }
            assertTrue("$offer waits for First steps: $line", "FirstSteps.offersWait(" in line && line.indexOf("FirstSteps.offersWait(") < line.indexOf(offer))
        }
    }

    /** The owner, 20 December 2026: Home never asks about downloading ahead. Its switch is in Downloads & data. */
    @Test fun homeDoesNotOfferDownloads() = assertFalse("SmartDownloadsOffer" in source("ui/screens/HomeScreen.kt"))

    @Test fun noSeasonAsksAnything() {
        val main = source("MainActivity.kt") + source("ui/screens/LookSettings.kt")
        assertFalse("SeasonPrompt" in main || "HolidayMode" in main)
    }
}
