package com.aurix.studio

import android.app.Application
import com.aurix.studio.data.lang.ShelfKind
import com.aurix.studio.data.lang.SuggestLanguage
import com.aurix.studio.data.lang.singersNow
import com.aurix.studio.ui.AppOpens
import com.aurix.studio.ui.greetingFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AppOpensTest {
    private var clock = 1_000L
    private fun opens() = AppOpens(RuntimeEnvironment.getApplication(), now = { clock })

    @Test fun eachOpeningCountsAndAMomentAwayDoesNot() {
        val o = opens()
        assertTrue("the app's start", o.opened())
        val turn = o.turn
        o.left(); clock += 5_000
        assertFalse("a photo picked", o.opened())
        assertEquals(1, o.count.value); assertEquals(turn, o.turn)
        o.left(); clock += AppOpens.A_MOMENT_MS
        assertTrue(o.opened())
        assertEquals(2, o.count.value); assertEquals(turn + 1, o.turn)
        // The next start goes on from there, so it doesn't look for the same things again.
        assertEquals(turn + 1, opens().turn)
    }

    @Test fun theGreetingGoesByTheHour() {
        val words = (0..23).map(::greetingFor)
        assertEquals("ten to two at night is morning", R.string.good_morning, greetingFor(1))
        assertTrue(words.subList(0, 12).all { it == R.string.good_morning })
        assertTrue(words.subList(12, 17).all { it == R.string.good_afternoon })
        assertTrue(words.subList(17, 24).all { it == R.string.good_evening })
    }

    /** Every kind of thing YouTube has gets a shelf, looked for by the language's name; the singers go round. */
    @Test fun homeLooksForEveryKindInAllFourLanguages() {
        assertEquals(ShelfKind.entries.size, ShelfKind.entries.map { it.title }.toSet().size)
        for (k in ShelfKind.entries) if (k != ShelfKind.ARTISTS) assertTrue("$k", k.searches.size >= 3 && k.searches.all { "%" in it })
        for (l in SuggestLanguage.entries) {
            assertTrue(l.searches.size >= 6 && l.searches.toSet().size == l.searches.size)
            assertEquals("$l: all of them in the course of it", l.singers.toSet(), (0 until l.singers.size).flatMap { singersNow(l, it) }.toSet())
            assertEquals(3, singersNow(l, 999_999).toSet().size)
        }
    }
}
