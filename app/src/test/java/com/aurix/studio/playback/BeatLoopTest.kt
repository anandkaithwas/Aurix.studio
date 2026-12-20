package com.aurix.studio.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Where a loop is put: on the song's own beats where they're clear, by ear elsewhere, and never off the song's end. */
class BeatLoopTest {
    /** A beat every 0.6 s from 0.5 s on, for four minutes; [drift] makes each a little longer than the last. */
    private fun clock(trust: Float = 1f, drift: Double = 0.0): Pair<BeatClock, DoubleArray> {
        val t = DoubleArray(380); t[0] = 500.0
        for (i in 1 until t.size) t[i] = t[i - 1] + 600 + drift * i
        return BeatClock.of(BeatMap(FloatArray(t.size) { t[it].toFloat() }, FloatArray(t.size) { trust }, 0, true), null)!! to t
    }
    private val song = 240_000.0

    @Test fun theNextBeatsFromHere() {
        val (c, t) = clock()
        val (a, b) = BeatLoop.next(c, 30_000.0, 8, song)!!
        assertEquals(t[50], a, 1.0)
        assertEquals(t[58], b, 1.0)
    }

    @Test fun aSongWhoseSpeedChangesIsLoopedOnItsOwnBeats() {
        val (c, t) = clock(drift = 0.4)
        val (a, b) = BeatLoop.next(c, t[100] + 100, 16, 400_000.0)!!
        assertEquals(t[101], a, 1.0)
        assertEquals(t[117], b, 1.0)
    }

    @Test fun madeLongerItStartsWhereItDid() {
        val (c, _) = clock()
        val short = BeatLoop.next(c, 30_000.0, 4, song)!!
        assertEquals(short.first, BeatLoop.from(c, short.first, 32, song)!!.first, 0.0)
    }

    @Test fun marksByEarGoToTheNearestBeatOrStayWhereTheyWere() {
        val (c, t) = clock()
        val on = BeatLoop.between(c, t[20] + 130, t[28] - 200, song)!!
        assertEquals(t[20], on.first, 1.0); assertEquals(t[28], on.second, 1.0)
        assertEquals("never less than a beat", t[21], BeatLoop.between(c, t[20] + 10, t[20] + 200, song)!!.second, 1.0)
        for (none in listOf(null, clock(trust = 0.1f).first)) assertEquals(12_345.0 to 15_000.0, BeatLoop.between(none, 12_345.0, 15_000.0, song))
    }

    @Test fun whatCantBeLoopedIsSaidSo() {
        val (c, _) = clock()
        assertNull("no clear beat", BeatLoop.next(clock(trust = 0.1f).first, 30_000.0, 8, song))
        assertNull("no beat known", BeatLoop.next(null, 30_000.0, 8, song))
        assertNull("past the end", BeatLoop.next(c, 30_000.0, 32, 45_000.0))
        assertNull("the end before the start", BeatLoop.between(null, 20_000.0, 10_000.0, song))
        assertNull("over a minute", BeatLoop.between(null, 20_000.0, 90_000.0, song))
        assertNotNull(BeatLoop.between(null, 20_000.0, 80_000.0, song))
    }
}
