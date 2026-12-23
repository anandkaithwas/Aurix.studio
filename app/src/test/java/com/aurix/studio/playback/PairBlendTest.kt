package com.aurix.studio.playback

import com.aurix.studio.data.prefs.CrossfadeCurve
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.log10
import kotlin.math.pow

/** The crossfade made for its two songs: steady through a recording's own fade or intro, and one bass at a time. */
class PairBlendTest {
    private fun tempo(fade: Long = 0, intro: Long = 0) = Tempo(120.0, 8.0, 0, 200_000, 0, 199_500, fade, intro)

    /** The deepest the music sags (dB) in a blend by [pair], the recordings at [ending] and [next] of their full level. */
    private fun sag(pair: PairBlend, ending: (Double) -> Double, next: (Double) -> Double): Double = (1..99).minOf { i ->
        val x = i / 100.0
        val (a, b) = pair.gains(CrossfadeCurve.EQUAL_POWER, x.toFloat())
        10 * log10((a * next(x)).pow(2) + (b * ending(x)).pow(2) + 1e-12)
    }

    @Test fun nothingKnownIsTheListenersCurveItself() {
        for (c in CrossfadeCurve.entries) for (i in 0..20) assertEquals(c.gains(i / 20f), PairBlend.EVEN.gains(c, i / 20f))
        assertEquals(PairBlend.EVEN, PairBlend.of(null, null, 190_000, 0, 10_000))
        assertEquals("hard edges", PairBlend.EVEN, PairBlend.of(tempo(), tempo(), 190_000, 0, 10_000))
        assertEquals("not measured", PairBlend.EVEN, PairBlend.of(tempo(-1, -1), tempo(-1, -1), 190_000, 0, 10_000))
    }

    @Test fun aSongThatFadesByItselfIsntFadedTwice() {
        val pair = PairBlend.of(tempo(fade = 10_000), tempo(), 190_000, 0, 10_000)
        assertEquals(1f, pair.fade, 1e-6f)
        for (own in listOf<(Double) -> Double>({ 1 - it }, { 10.0.pow(-30 * it / 20) })) {
            val was = sag(PairBlend.EVEN, own) { 1.0 }; val now = sag(pair, own) { 1.0 }
            assertTrue("sagged $was dB, now $now dB", was < -2.0 && now > was * 0.4)
        }
    }

    @Test fun aQuietIntroHasTheEndingSongStayForIt() {
        val pair = PairBlend.of(tempo(), tempo(intro = 10_000), 190_000, 0, 10_000)
        val was = sag(PairBlend.EVEN, { 1.0 }) { it }; val now = sag(pair, { 1.0 }) { it }
        assertTrue("sagged $was dB, now $now dB", was < -2.0 && now > -0.7)
    }

    @Test fun onlyWhatsInTheBlendCounts() {
        // Out of the middle of a song (an AI DJ excerpt) its fade is far off; half in the blend is half.
        assertEquals(PairBlend.EVEN, PairBlend.of(tempo(fade = 10_000), tempo(intro = 8_000), 100_000, 60_000, 8_000))
        assertEquals(0.5f, PairBlend.of(tempo(fade = 5_000), tempo(), 190_000, 0, 10_000).fade, 1e-6f)
    }

    @Test fun everyBlendStartsOnTheOneSongAndEndsOnTheOther() {
        for (c in CrossfadeCurve.entries) for (p in listOf(PairBlend(1f, 0f), PairBlend(0f, 1f), PairBlend(1f, 1f), PairBlend(0.3f, 0.6f))) {
            assertEquals(0f, p.gains(c, 0f).first, 1e-5f); assertEquals(1f, p.gains(c, 0f).second, 1e-5f)
            assertEquals(1f, p.gains(c, 1f).first, 1e-5f); assertEquals(0f, p.gains(c, 1f).second, 1e-5f)
            var a = 0f; var b = 1f
            for (i in 1..200) { val (x, y) = p.gains(c, i / 200f); assertTrue("$c $p at $i", x >= a - 1e-6f && y <= b + 1e-6f && x <= 1f); a = x; b = y }
        }
    }

    private fun shape(bass: Float) = SongShape(FloatArray(200) { 0.8f }, FloatArray(200) { bass })
    private fun power(db: Float) = 10.0.pow(db / 10.0)

    @Test fun theBassesChangePlacesAndAreNeverBothThereNorBothGone() {
        val (out, into) = PairBlend.basses(shape(0.5f), shape(0.5f), 190_000, 3_000, 8_000, 0.96f, 500.0)!!
        for (t in 0..8_000 step 20) {
            val a = out.value(FxParam.BASS_DB, 190_000.0 + t); val b = into.value(FxParam.BASS_DB, 3_000 + t * 0.96)
            assertTrue("at $t: $a and $b dB", power(a) + power(b) in 0.95..1.3)
        }
        assertEquals("the next song starts without its own", -18f, into.value(FxParam.BASS_DB, 3_000.0), 0f)
        assertEquals("and has it back", 0f, into.value(FxParam.BASS_DB, 3_000 + 8_000 * 0.96), 0f)
        assertTrue(into.endsNeutral)
    }

    @Test fun noBassIsTakenWhereItNeednt() {
        assertNull("a thin song", PairBlend.basses(shape(0.05f), shape(0.5f), 190_000, 0, 8_000))
        assertNull(PairBlend.basses(shape(0.5f), shape(0.05f), 190_000, 0, 8_000))
        assertNull("over at once", PairBlend.basses(shape(0.5f), shape(0.5f), 190_000, 0, 3_000))
        assertNull("not known", PairBlend.basses(null, shape(0.5f), 190_000, 0, 8_000))
        assertNotNull(PairBlend.basses(shape(0.5f), shape(0.5f), 190_000, 0, 8_000))
    }
}
