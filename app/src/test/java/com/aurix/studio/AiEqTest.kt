package com.aurix.studio

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Timeline
import androidx.media3.common.audio.AudioProcessor
import com.aurix.studio.data.prefs.AiEqAmount
import com.aurix.studio.data.prefs.EqSettings
import com.aurix.studio.playback.AiEq
import com.aurix.studio.playback.AiEqCurve
import com.aurix.studio.playback.AiEqEar
import com.aurix.studio.playback.AiEqState.Phase
import com.aurix.studio.playback.ParametricEqProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The AI Equalizer: the change it picks for a song's balance, and the ear that listens in the player's sound. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class AiEqTest {
    private val balanced = AiEqCurve.TARGET

    private fun off(vararg by: Pair<Int, Double>) = balanced.copyOf().also { l -> by.forEach { (band, db) -> l[band] += db } }

    // ------------------------------------------------------------------ The curve

    @Test fun aBalancedSongIsLeftAlone() {
        for (a in AiEqAmount.entries) {
            assertArrayEquals(DoubleArray(10), AiEqCurve.gains(balanced, a), 1e-9)
            // However loud it is: only the balance counts.
            assertArrayEquals(DoubleArray(10), AiEqCurve.gains(DoubleArray(10) { balanced[it] - 30 }, a), 1e-9)
        }
        assertTrue(AiEqCurve.profile(DoubleArray(10), balanced).filters.isEmpty())
    }

    @Test fun aBoomySongLosesBassAndADullOneGainsTreble() {
        val boomy = AiEqCurve.gains(off(0 to 8.0, 1 to 8.0, 2 to 6.0), AiEqAmount.BALANCED)
        assertTrue("bass down: ${boomy.toList()}", boomy[1] < -2 && boomy[6] > -0.5)
        val dull = AiEqCurve.gains(off(7 to -6.0, 8 to -8.0, 9 to -8.0), AiEqAmount.BALANCED)
        assertTrue("treble up: ${dull.toList()}", dull[8] > 1.5 && abs(dull[3]) < 0.5)
    }

    @Test fun strongerGoesFurtherAndNoneGoesTooFar() {
        val wild = DoubleArray(10) { if (it % 3 == 0) 40.0 else -40.0 }
        for (a in AiEqAmount.entries) {
            val g = AiEqCurve.gains(wild, a)
            assertTrue("$a: ${g.toList()}", g.all { abs(it) <= a.maxDb + 1e-9 })
            // What the filters really do, together, stays close to what was asked for.
            val done = AiEqCurve.response(AiEqCurve.profile(g, wild))
            assertTrue("$a really does ${done.toList()}", done.all { abs(it) <= a.maxDb * 1.35 })
        }
        val boomy = off(1 to 9.0, 2 to 9.0)
        val (l, b, s) = AiEqAmount.entries.map { AiEqCurve.gains(boomy, it)[1] }
        assertTrue("$l, $b, $s", s < b && b < l && l < 0)
    }

    /** An old recording has nothing above 10 kHz: lifting it there would only bring up its hiss. */
    @Test fun aBandWithNothingInItIsNotLifted() {
        val old = AiEqCurve.gains(off(9 to -45.0), AiEqAmount.STRONG)
        assertEquals(0.0, old[9], 0.05)
    }

    /** Louder would only seem better: the song's level stays, whatever is lifted. */
    @Test fun aSongIsNeverMadeLouder() {
        for (levels in listOf(off(1 to -9.0, 2 to -9.0), off(8 to -7.0), off(5 to 9.0), DoubleArray(10))) {
            val p = AiEqCurve.profile(AiEqCurve.gains(levels, AiEqAmount.STRONG), levels)
            val curve = AiEqCurve.response(p)
            fun power(with: (Int) -> Double) = levels.indices.sumOf { Math.pow(10.0, (levels[it] + with(it)) / 10) }
            val change = 10 * Math.log10(power { curve[it] + p.preampDb } / power { 0.0 })
            assertTrue("changes the level by $change dB", change < 0.01)
            assertTrue(p.preampDb <= 0)
        }
    }

    // ------------------------------------------------------------------ The settings

    @Test fun itIsOnAsTheAppComesAndTakesTurnsWithTheBandsSetByHand() {
        assertTrue(EqSettings().aiOn)
        val byHand = EqSettings(enabled = true, preset = "Rock")
        assertTrue("a listener's own equalizer is never overruled", !byHand.aiOn)
        val ai = byHand.withAi(true)
        assertTrue(ai.aiOn && !ai.enabled)
        assertEquals("the bands are kept for next time", "Rock", ai.preset)
        assertTrue(!ai.withAi(false).aiOn)
    }

    // ------------------------------------------------------------------ The ear

    private class Songs(private val ids: List<String>) : Timeline() {
        override fun getWindowCount() = ids.size
        override fun getWindow(i: Int, w: Window, at: Long): Window =
            w.set(ids[i], MediaItem.Builder().setMediaId(ids[i]).build(), null, 0, 0, 0, true, false, null, 0, 60_000_000, i, i, 0)
        override fun getPeriodCount() = ids.size
        override fun getPeriod(i: Int, p: Period, setIds: Boolean): Period = p.set(ids[i], ids[i], i, 60_000_000, 0)
        override fun getIndexOfPeriod(uid: Any) = ids.indexOf(uid).takeIf { it >= 0 } ?: C.INDEX_UNSET
        override fun getUidOfPeriod(i: Int): Any = ids[i]
    }

    private inner class Deck(val ai: AiEq) {
        val eq = ParametricEqProcessor()
        val ear = AiEqEar(ai, eq) { it.mediaId != "podcast" }
        private val rate = 44_100
        private val tl = Songs(listOf("a", "b", "podcast"))
        private val noise = java.util.Random(7)

        init { for (p in listOf(ear, eq)) p.configure(AudioProcessor.AudioFormat(rate, 2, C.ENCODING_PCM_16BIT)) }

        fun song(id: String) = apply {
            val m = AudioProcessor.StreamMetadata.Builder().setTimeline(tl).setPeriodUid(id).setPositionOffsetUs(0).build()
            ear.flush(m); eq.flush(m)
        }

        /** [seconds] of white noise (far brighter than music); true when it came out as it went in. */
        fun play(seconds: Double): Boolean {
            var same = true
            repeat((seconds * rate / FRAMES).toInt()) {
                val b = ByteBuffer.allocateDirect(FRAMES * 4).order(ByteOrder.nativeOrder())
                repeat(FRAMES) { val v = (noise.nextGaussian() * 3000).toInt().coerceIn(-32768, 32767).toShort(); b.putShort(v); b.putShort(v) }
                b.flip()
                val sent = ByteArray(b.remaining()).also { b.duplicate().get(it) }
                ear.queueInput(b)
                val heard = ear.output
                assertTrue("the ear changes nothing itself", ByteArray(heard.remaining()).also { heard.duplicate().get(it) }.contentEquals(sent))
                eq.queueInput(heard)
                val out = eq.output
                if (!ByteArray(out.remaining()).also { out.get(it) }.contentEquals(sent)) same = false
            }
            return same
        }
    }

    @Test fun itListensThenTunesALittleAtATimeAndRemembersTheSong() {
        val ai = AiEq().apply { amount = AiEqAmount.BALANCED }
        val deck = Deck(ai).song("a")
        assertTrue("untouched while it listens", deck.play(2.0))
        assertEquals(Phase.LISTENING, ai.state.value.phase)
        deck.play(2.5)
        val early = ai.state.value
        assertEquals(Phase.TUNED, early.phase)
        assertEquals("a", early.songId)
        deck.play(10.0)
        val done = ai.state.value.curve
        assertTrue("it moves in steps: ${early.curve} then $done", abs(early.curve[8]) < abs(done[8]))
        assertTrue("treble down, bass up: $done", done[8] < -2 && done[1] > 1)

        // Another song starts as it is; the first one, played again, is tuned from its start.
        deck.song("b")
        assertTrue(deck.play(1.0))
        assertEquals(Phase.LISTENING, ai.state.value.phase)
        deck.song("a")
        assertEquals(Phase.TUNED, ai.state.value.phase)
        assertEquals(done[8], ai.state.value.curve[8], 0.6f)
    }

    @Test fun anAlbumPlayedThroughDoesNotJumpAtTheNextSong() {
        val ai = AiEq().apply { amount = AiEqAmount.STRONG }
        val deck = Deck(ai).song("a")
        deck.play(12.0)
        val before = ai.state.value.curve
        // Gapless: the chain plays out the last song, then is flushed for the next.
        deck.ear.queueEndOfStream(); deck.eq.queueEndOfStream()
        deck.song("b")
        assertEquals("b", ai.state.value.songId)
        assertEquals(before, ai.state.value.curve)
    }

    @Test fun podcastsAndAnythingWithItOffPlayAsTheyAre() {
        val ai = AiEq().apply { amount = AiEqAmount.STRONG }
        val deck = Deck(ai).song("podcast")
        assertTrue(deck.play(6.0))
        assertEquals(Phase.WAITING, ai.state.value.phase)
        deck.song("a").play(8.0)
        assertEquals(Phase.TUNED, ai.state.value.phase)
        ai.amount = null
        deck.play(0.5)
        assertNull("no filters left", deck.eq.active)
        assertTrue(deck.play(2.0))
        assertEquals(Phase.WAITING, ai.state.value.phase)
    }

    private companion object { const val FRAMES = 2048 }
}
