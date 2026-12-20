package com.aurix.studio

import androidx.compose.ui.graphics.Color
import com.aurix.studio.data.model.ArtistRef
import com.aurix.studio.data.model.Song
import com.aurix.studio.data.prefs.AppSettings
import com.aurix.studio.data.prefs.MiniPlayerStyle
import com.aurix.studio.data.prefs.NavBarStyle
import com.aurix.studio.ui.player.miniDeck
import com.aurix.studio.ui.screens.continueWith
import com.aurix.studio.ui.theme.AccentSwatches
import com.aurix.studio.ui.theme.Studio
import com.aurix.studio.ui.theme.contrastRatio
import com.aurix.studio.ui.theme.ink2
import com.aurix.studio.ui.theme.onSignal
import com.aurix.studio.ui.theme.schemeFromSeed
import com.aurix.studio.ui.theme.signal
import com.aurix.studio.ui.theme.toHsl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The redesign of 20 December 2026: its colors read in every accent, and what Home's deck and the bars go by. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class StudioLookTest {
    private val accents = AccentSwatches + listOf(Color.Black, Color(0xFFFFFF00), Color(0xFF0000FF), Color(0xFF808080), Color(0xFF1B1B3A))

    private fun reads(what: String, ink: Color, on: Color, atLeast: Float = 4.5f) =
        assertTrue("$what: ${contrastRatio(ink, on)}", contrastRatio(ink, on) >= atLeast)

    @Test fun theConsoleReadsInEveryAccent() {
        for (a in accents) {
            reads("lamp of $a", Studio.lamp(a), Studio.PANEL)
            reads("second lamp of $a", Studio.secondLamp(a), Studio.PANEL)
            reads("ink on the lamp of $a", Studio.inkOn(Studio.lamp(a)), Studio.lamp(a))
        }
        for (on in listOf(Studio.PANEL, Studio.KEY, Studio.KEY_LIT, Studio.WELL)) reads("ink on $on", Studio.INK, on)
        for (on in listOf(Studio.PANEL, Studio.KEY, Studio.WELL)) reads("quiet on $on", Studio.QUIET, on)
    }

    @Test fun theTwoDecksNeverShareAColor() {
        for (a in accents) {
            val one = Studio.lamp(a); val two = Studio.secondLamp(a)
            val (h1, s1, _) = one.toHsl(); val (h2, s2, _) = two.toHsl()
            val apart = kotlin.math.abs(h1 - h2).let { minOf(it, 360f - it) }
            assertTrue("$a: $one and $two", apart >= 25f || kotlin.math.abs(s1 - s2) > 0.4f)
        }
    }

    @Test fun theLitTabAndQuietTextReadOnEveryPage() {
        for (a in accents) for (dark in listOf(true, false)) {
            val c = schemeFromSeed(a, dark, pureBlack = false)
            reads("the lit tab, $a dark=$dark", c.onSignal, c.signal)
            for (on in listOf(c.background, c.surfaceContainerHigh, c.surfaceContainerHighest)) reads("secondary text, $a dark=$dark", c.onSurfaceVariant, on)
        }
    }

    /** Names are white on their sleeves whatever color YouTube gives a mood. */
    @Test fun aMoodsNameReadsOnItsSleeve() {
        for (a in accents) reads("sleeve of $a", Color.White, Studio.sleeve(a))
    }

    private fun song(id: String, episode: Boolean = false) = Song(id, "Song $id", listOf(ArtistRef("Artist")), durationSec = 200, isEpisode = episode)

    @Test fun homesDeckOffersTheRecordBeforeTheOneThatsOn() {
        val recent = listOf(song("e", episode = true), song("a"), song("b"))
        assertEquals("a", continueWith(recent, current = null)?.id)
        assertEquals("b", continueWith(recent, current = "a")?.id)
        assertEquals("the only one, even while it's on", "a", continueWith(recent.take(2), current = "a")?.id)
        assertNull(continueWith(emptyList(), current = null))
        assertNull("an episode isn't a record", continueWith(recent.take(1), current = null))
    }

    /** The tabs' own pages are plain as the app comes; album and artist pages keep their cover's colors. */
    @Test fun theGreyFrostIsOnlyBehindGlass() {
        val d = AppSettings()
        assertTrue(d.frostedPages)
        for (dark in listOf(true, false)) {
            assertFalse(com.aurix.studio.ui.theme.ambientFrostShown(d, dark))
            assertTrue(com.aurix.studio.ui.theme.ambientFrostShown(d.copy(frostedGlass = true), dark))
        }
    }

    @Test fun theMiniPlayerAndTabsAreOneDeckAsItComes() {
        val d = AppSettings()
        assertTrue(miniDeck(d))
        assertFalse(miniDeck(d.copy(navStyle = NavBarStyle.FLOATING)))
        assertFalse(miniDeck(d.copy(miniPlayerStyle = MiniPlayerStyle.SLIM)))
        assertFalse(miniDeck(d.copy(frostedGlass = true)))
    }
}
