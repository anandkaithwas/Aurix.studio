package com.aurix.studio.playback.mashup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class VideoCutsTest {
    private val bars = List(49) { it * 2.617 }
    private val parts = listOf(0.0, bars[10], bars[16], bars[32])
    private fun plan(clips: List<Long>, pace: VideoPace = VideoPace.STEADY) = VideoCuts.plan(bars, parts, clips, pace)
    private fun whole(shots: List<Shot>) {
        assertEquals(0L, shots.first().fromUs)
        shots.zipWithNext { a, b -> assertEquals(a.fromUs + a.lengthUs, b.fromUs) }
        assertTrue(abs(shots.last().let { it.fromUs + it.lengthUs } - bars.last() * 1e6) < 34_000)
        // Every cut is on a frame.
        shots.forEach { assertEquals(it.fromUs, VideoCuts.frameUs(Math.round(it.fromUs * 30 / 1e6))) }
    }

    @Test fun `photos change every two bars and at each new part, with no gap`() {
        val shots = plan(listOf(0, 0, 0))
        whole(shots)
        for (p in parts) assertTrue("$p", shots.any { abs(it.fromUs / 1e6 - p) < 0.02 })
        assertTrue(shots.all { it.lengthUs / 1e6 < 2 * 2.617 + 0.04 })
        assertEquals(listOf(0, 1, 2, 0), shots.take(4).map { it.clip })
    }

    @Test fun `faster means more pictures`() =
        assertTrue(plan(listOf(0), VideoPace.FAST).size > plan(listOf(0)).size && plan(listOf(0)).size > plan(listOf(0), VideoPace.CALM).size)

    @Test fun `a video is never played past its end, and goes on from where it was left`() {
        val clips = listOf(20_000_000L, 3_000_000L, 0L)
        for (pace in VideoPace.entries) {
            val shots = plan(clips, pace)
            whole(shots)
            for (s in shots) if (clips[s.clip] > 0) assertTrue("$s", s.inClipUs + s.lengthUs <= clips[s.clip] + 34_000)
        }
        val long = plan(clips).filter { it.clip == 0 }
        assertTrue(long[1].inClipUs > 0)
    }

    @Test fun `only very short clips still fill the video, or say they can't`() {
        whole(plan(listOf(900_000L)))
        assertTrue(plan(listOf(100_000L)).isEmpty())
        whole(plan(listOf(100_000L, 0L)))
        assertTrue(plan(emptyList()).isEmpty())
    }

    @Test fun `beats are where the curve peaks above nothing`() {
        val x = FloatArray(200) { -5f }
        x[50] = 2f; x[51] = 1f; x[100] = 3f; x[101] = 3f; x[150] = -1f
        assertEquals(listOf(1.0, 2.0), BeatFinder.peaks(x))
    }

    @Test fun `the half minutes cover every frame away from their edges`() {
        for (n in listOf(800, 1500, 6000, 15_011)) {
            val seen = BooleanArray(n)
            for (w in BeatFinder.windows(n)) for (i in BeatFinder.EDGE until BeatFinder.WINDOW - BeatFinder.EDGE) if (w + i in 0 until n) seen[w + i] = true
            assertTrue("$n", seen.all { it })
        }
    }
}
