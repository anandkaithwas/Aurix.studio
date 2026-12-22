package com.aurix.studio.playback

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sin

/** Beat Loop: the same frames again, to the frame, and the song going on untouched after. */
class LoopCoreTest {
    /** A song whose frames say which they are (mono, floats), fed a buffer at a time as a player does. */
    private class Rig(val frames: Int = 100_000, val float: Boolean = true, val buffer: Int = 1_000, val song: (Int) -> Float = { it.toFloat() }) {
        val core = LoopCore().apply { configure(1, float) }
        val out = ArrayList<Float>()
        var at = 0
        private var left = ByteBuffer.allocate(0)
        private val bytes = if (float) 4 else 2

        /** Until [n] more frames have come out (or the song is over). */
        fun run(n: Int): Rig {
            val until = out.size + n
            while (out.size < until) {
                if (!left.hasRemaining()) {
                    if (at + buffer > frames) return this
                    left = ByteBuffer.allocateDirect(buffer * bytes).order(ByteOrder.nativeOrder())
                    for (i in 0 until buffer) if (float) left.putFloat(song(at + i)) else left.putShort((song(at + i) * 32767).toInt().toShort())
                    left.flip()
                }
                val before = left.remaining()
                core.process(left, at.toLong(), "s") { size ->
                    ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder()).also { given = it }
                }
                at += (before - left.remaining()) / bytes
                given?.let { while (it.hasRemaining()) out += if (float) it.float else it.short / 32767f }
                given = null
            }
            return this
        }
        private var given: ByteBuffer? = null
    }
    private fun frames(from: Int, to: Int) = (from until to).map { it.toFloat() }
    /** All but the join at the end of each time round. */
    private fun assertRound(out: List<Float>, at: Int, from: Int, to: Int) {
        val n = to - from - LoopCore.FADE_FRAMES
        assertEquals("from frame $at", frames(from, from + n), out.subList(at, at + n))
    }

    @Test fun itGoesRoundToTheFrameForAsLongAsItsWanted() {
        val rig = Rig()
        rig.core.set(LoopCore.Range(5_000, 12_345, "s"))
        rig.run(5_000 + 7_345 * 50)
        assertEquals(frames(0, 5_000), rig.out.subList(0, 5_000))
        for (k in 0 until 50) assertRound(rig.out, 5_000 + k * 7_345, 5_000, 12_345)
        assertEquals("the song waits where the loop ends", 12_345, rig.at)
    }

    @Test fun letGoOfTheSongGoesOnWithNothingMissing() {
        val rig = Rig()
        rig.core.set(LoopCore.Range(5_000, 9_000, "s"))
        rig.run(5_000 + 4_000 * 2 + 1_500)
        rig.core.clear()
        rig.run(20_000)
        // This time round is played out, then on from its end.
        val from = 5_000 + 4_000 * 2
        val tail = rig.out.subList(from, rig.out.size)
        assertEquals(frames(5_000, 5_000 + tail.size), tail)
        assertFalse(rig.core.busy)
        assertEquals("given again: one whole round and the last", 4_000L * 2, rig.core.extra)
        assertEquals("so the player's place is right", rig.at.toLong(), rig.core.given - rig.core.extra)
    }

    @Test fun shorterAndLongerWithoutStoppingIt() {
        val rig = Rig()
        rig.core.set(LoopCore.Range(2_000, 10_000, "s"))
        rig.run(2_000 + 8_000 + 1_000)
        rig.core.set(LoopCore.Range(2_000, 6_000, "s"))
        rig.run(3_000 + 4_000 * 2)
        assertRound(rig.out, 2_000 + 8_000 + 4_000, 2_000, 6_000)
        rig.core.set(LoopCore.Range(2_000, 18_000, "s"))
        rig.run(40_000)
        // From the next start it plays through to the new end (past what was kept), and round again from there.
        val start = rig.out.withIndex().last { (i, v) -> v == 2_000f && i + 16_000 < rig.out.size }.index
        assertRound(rig.out, start, 2_000, 18_000)
        rig.core.clear(); rig.run(30_000)
        assertEquals(rig.at.toLong(), rig.core.given - rig.core.extra)
    }

    @Test fun theJoinDoesNotClick() {
        for (float in listOf(true, false)) {
            val rig = Rig(float = float, song = { (0.5 * sin(it * 0.05)).toFloat() })
            rig.core.set(LoopCore.Range(5_000, 9_777, "s"))
            rig.run(40_000)
            val steps = rig.out.zipWithNext { a, b -> abs(b - a) }
            assertTrue("float $float: ${steps.max()}", steps.max() < 0.032)
        }
    }

    @Test fun itSaysWhereTheSongIsHeard() {
        val rig = Rig()
        rig.core.set(LoopCore.Range(5_000, 9_000, "s"))
        rig.run(5_000 + 4_000 * 3 + 500)
        assertNull("the first time through, the player's own place is right", rig.core.heard(8_999))
        assertEquals(5_000L, rig.core.heard(9_000))
        assertEquals(6_234L, rig.core.heard(9_000 + 4_000 + 1_234))
        rig.core.clear(); rig.run(10_000)
        assertNull("and after it too", rig.core.heard(rig.core.given - 1))
    }

    @Test fun aPlaceAlreadyPastOrAnotherSongIsSaidToBeLost() {
        val rig = Rig().run(10_000)
        rig.core.set(LoopCore.Range(5_000, 9_000, "s")); rig.run(2_000)
        assertNotNull(rig.core.lost)
        assertEquals("and the song is left alone", frames(0, rig.out.size), rig.out.toList())
        rig.core.set(LoopCore.Range(50_000, 60_000, "other")); assertNull(rig.core.lost)
        rig.run(2_000)
        assertEquals(50_000L, rig.core.lost!!.from)
        assertFalse(rig.core.busy)
    }

    @Test fun aSeekForgetsWhatWasKeptAndTheLoopStaysSet() {
        val rig = Rig()
        rig.core.set(LoopCore.Range(5_000, 9_000, "s")); rig.run(20_000)
        rig.core.flush(); rig.at = 4_000; rig.out.clear()
        val fresh = Rig().also { it.at = 4_000 }
        assertTrue(rig.core.busy)
        assertEquals(0L, rig.core.extra)
        assertEquals(4_000, fresh.at)
    }

    /** Live decks take the sound over: the loop is over at once, and nothing kept for it comes back after. */
    @Test fun passedByItEndsAtOnceAndItsPlaceStaysCounted() {
        val rig = Rig()
        rig.core.set(LoopCore.Range(5_000, 9_000, "s")); rig.run(20_000)
        val extra = rig.core.extra
        assertTrue(rig.core.repeating && extra > 0)
        rig.core.passBy(1_000 * 4); rig.at += 1_000
        assertFalse(rig.core.repeating || rig.core.busy)
        assertEquals("said to be over", 5_000L, rig.core.lost!!.from)
        assertEquals(extra, rig.core.extra)
        assertNull(rig.core.heard(rig.core.given))
        rig.core.passBy(1_000 * 4)
    }

    @Test fun withNothingSetTheSoundIsUntouched() {
        val rig = Rig().run(30_000)
        assertArrayEquals(frames(0, 30_000).toFloatArray(), rig.out.toFloatArray(), 0f)
        assertEquals(0L, rig.core.extra)
    }
}
