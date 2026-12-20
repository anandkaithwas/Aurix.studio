package com.aurix.studio.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class DjMovesTest {
    /** [bpm] as it was measured ([off] of it wrong); the beats really are at [bpm] from [first] ms. */
    private fun tempo(bpm: Double, first: Long = 800, lengthMs: Long = 260_000, off: Double = 0.0, confidence: Double = 9.0, fade: Long = 0): Tempo {
        val beat = 60_000 / bpm
        val n = ((lengthMs - 3_000 - first) / beat).toLong()
        return Tempo(bpm * (1 + off), confidence, 300, lengthMs - 2_000, first, Math.round(first + n * beat), fade, 0)
    }
    private val c = MusicKey(0, false); private val g = MusicKey(7, false); private val fSharp = MusicKey(6, false)
    private fun side(t: Tempo?, key: MusicKey? = c) = MixSide(t, key, null, 260_000)
    private val leaves = DjSegment(60_000, 135_000, 1.0)
    private val enters = DjSegment(70_300, 145_300, 1.0)
    /** How far [ms] is from a bar line of a song at [bpm] (ms). */
    private fun offBar(ms: Double, bpm: Double, first: Long = 800): Double { val bar = 240_000 / bpm; val x = (ms - first) / bar; return abs(x - Math.round(x)) * bar }

    @Test fun `matched songs meet bar on bar, in the middle of both, and the basses trade on a bar`() {
        val p = DjMoves.place(side(tempo(96.0)), leaves, side(tempo(100.0), g), enters)!!
        assertEquals(Move.BASS_SWAP, p.move)
        assertTrue(offBar(p.startMs.toDouble(), 96.0) < 2 && offBar(p.inMs.toDouble(), 100.0) < 2)
        assertTrue(offBar(p.pivotMs.toDouble(), 96.0) < 2)
        assertEquals(96 / 100.0, p.ratio.toDouble(), 0.001)
        assertTrue(abs(p.inMs - enters.startMs) <= 1_200)
        assertTrue(p.startMs + p.lengthMs in leaves.endMs - 2_600..leaves.endMs + 2)
        assertEquals("four bars", 10_000, p.lengthMs)
    }

    @Test fun `a tempo measured a hair off doesn't slide off the beat over two minutes`() {
        for (off in listOf(-0.001, 0.001)) {
            val p = DjMoves.place(side(tempo(96.0, off = off)), leaves, side(tempo(100.0, off = -off), g), enters)!!
            assertTrue("$off", offBar(p.startMs.toDouble(), 96.0) < 12 && offBar(p.inMs.toDouble(), 100.0) < 12)
            assertEquals(0.96, p.ratio.toDouble(), 0.0005)
        }
    }

    @Test fun `half and double speed are the same beat`() {
        assertEquals(1.0, DjMoves.place(side(tempo(84.0)), leaves, side(tempo(168.0)), enters)!!.ratio.toDouble(), 0.001)
        assertEquals(1.0, DjMoves.place(side(tempo(168.0)), leaves, side(tempo(84.0)), enters)!!.ratio.toDouble(), 0.001)
    }

    @Test fun `keys that clash, or aren't known, are swept past each other`() {
        for (k in listOf(fSharp, null)) assertEquals(Move.FILTER_OUT, DjMoves.place(side(tempo(96.0)), leaves, side(tempo(97.0), k), enters)!!.move)
    }

    @Test fun `songs too far apart in speed aren't heard beat against beat`() {
        val p = DjMoves.place(side(tempo(90.0)), leaves, side(tempo(118.0)), enters)!!
        assertEquals(Move.ECHO_OUT, p.move)
        assertEquals(1f, p.ratio, 0f)
        assertTrue(offBar(p.startMs.toDouble(), 90.0) < 2 && offBar(p.inMs.toDouble(), 118.0) < 2)
        // Not three times running.
        val third = DjMoves.place(side(tempo(90.0)), leaves, side(tempo(118.0)), enters, listOf(Move.ECHO_OUT, Move.ECHO_OUT))!!
        assertEquals(Move.FILTER_OUT, third.move)
        assertEquals(DjMoves.NO_BEAT_MS, third.lengthMs)
    }

    @Test fun `with nothing measured it's short, from the excerpt's end into the excerpt's start`() {
        val p = DjMoves.place(side(null, null), leaves, side(null, null), enters)!!
        assertEquals(leaves.endMs, p.startMs + p.lengthMs)
        assertEquals(enters.startMs, p.inMs)
        assertEquals(DjMoves.NO_BEAT_MS, p.lengthMs)
    }

    @Test fun `a song played to its end is left as it fades, not after`() {
        val p = DjMoves.place(side(tempo(96.0, fade = 8_000)), null, side(tempo(96.0)), null)!!
        assertTrue(p.startMs + p.lengthMs <= 260_000 - 2_000 - 8_000 + 2)
        assertTrue(offBar(p.inMs.toDouble(), 96.0) < 2)
    }

    @Test fun `an echo has the song's own sound to repeat, and no room is no move`() {
        val late = DjSegment(150_000, 259_000, 1.0)
        val p = DjMoves.place(side(tempo(90.0)), late, side(tempo(118.0)), enters)!!
        assertTrue(p.startMs + p.lengthMs <= 260_000)
        assertNull(DjMoves.place(side(tempo(90.0)), DjSegment(60_000, 66_000, 1.0), side(tempo(91.0)), enters))
        assertNotNull(MixMoves.scripts(p))
    }

    @Test fun `slow songs overlap for two bars, not four`() = assertEquals(Math.round(8 * 60_000 / 70.0), DjMoves.place(side(tempo(70.0)), leaves, side(tempo(72.0)), enters)!!.lengthMs)

    @Test fun `how late a song starts is learned from the blends before`() {
        val lag = StartLag()
        assertEquals(0, lag.ms)
        lag.read(90); assertEquals(90, lag.ms)
        lag.read(110); lag.read(100); assertEquals("the middle one", 100, lag.ms)
        lag.read(390); assertTrue("one slow start changes little", lag.ms in 100..110)
        lag.read(2_500); assertTrue("one that had to load doesn't count", lag.ms in 100..110)
        repeat(8) { lag.read(-30) }
        assertEquals(0, lag.ms)
    }

    /** The first blend after the app opens is on the beat as well. */
    @Test fun `what was learned is there after the app is opened again`() {
        val kept = HashMap<String, List<Long>>()
        val store = object : LagStore {
            override val usualMs = 60L
            override fun read(name: String) = kept[name].orEmpty()
            override fun write(name: String, ms: List<Long>) { kept[name] = ms }
        }
        assertEquals("a guess at first", 60, StartLag(store, "start").ms)
        StartLag(store, "start").apply { read(120); read(130); read(125) }
        assertEquals(125, StartLag(store, "start").ms)
        assertEquals("each delay by itself", 60, StartLag(store, "jump").ms)
    }
}
