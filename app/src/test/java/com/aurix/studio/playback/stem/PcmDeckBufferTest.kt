package com.aurix.studio.playback.stem

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PcmDeckBufferTest {
    /** Every float of a frame says which frame it is (counted round, as floats hold no more). */
    private class Numbered(override val totalFrames: Long = 64L, private val gate: CountDownLatch? = null) : LayerSource {
        override val rate = 1_000
        override fun read(start: Long, frames: Int, out: FloatArray) {
            gate?.await(2, TimeUnit.SECONDS)
            for (i in 0 until frames) for (k in 0 until Layer.WIDTH) out[i * Layer.WIDTH + k] = ((start + i) % ROUND).toFloat()
        }
    }

    private fun PcmDeckBuffer.await(frames: Int) = apply {
        val until = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
        while (bufferedFrames < frames && System.nanoTime() < until) Thread.sleep(2)
        assertTrue("$bufferedFrames of $frames read ahead", bufferedFrames >= frames)
    }
    private fun PcmDeckBuffer.take(n: Int): Pair<Int, List<Float>> { val out = FloatArray(n * Layer.WIDTH) { 9f }; val got = read(n, out); return got to List(n) { out[it * Layer.WIDTH + 7] } }

    @Test fun framesComeInOrderRoundTheRing() {
        PcmDeckBuffer(Numbered(), capacityFrames = 32, chunkFrames = 8).use { d ->
            d.await(24); assertEquals(16 to List(16) { it.toFloat() }, d.take(16))
            d.await(24); assertEquals(24 to List(24) { 16f + it }, d.take(24))
        }
    }

    @Test fun whatComesTooLateIsSilentAndItGoesOnFromWhereThePlayerIs() {
        val gate = CountDownLatch(1)
        PcmDeckBuffer(Numbered(gate = gate), capacityFrames = 32, chunkFrames = 8).use { d ->
            assertEquals(0 to List(8) { 0f }, d.take(8))
            assertEquals(8L, d.underflowFrames)
            gate.countDown()
            d.await(8); assertEquals(8 to List(8) { 8f + it }, d.take(8))
        }
    }

    @Test fun pastTheEndIsSilenceNotLateness() {
        PcmDeckBuffer(Numbered(), capacityFrames = 32, chunkFrames = 8, startFrame = 60L).use { d ->
            d.await(4); assertTrue(d.full)
            assertEquals(4 to listOf(60f, 61f, 62f, 63f, 0f, 0f, 0f, 0f), d.take(8))
            assertTrue(d.isEnded)
            assertEquals(0L, d.underflowFrames)
        }
    }

    /** A seek made while the player reads: never lost, and never a sound from the place left. */
    @Test fun aSeekWhileItIsReadIsNeverLostOrMixedUp() {
        PcmDeckBuffer(Numbered(totalFrames = Long.MAX_VALUE / 4), capacityFrames = 16_384, chunkFrames = 1_024).use { d ->
            val wrong = AtomicReference<String?>()
            val stop = AtomicBoolean()
            val reader = Thread {
                while (!stop.get() && wrong.get() == null) {
                    val (n, f) = d.take(8_192)
                    for (i in 1 until n) if (f[i] != (f[i - 1] + 1) % ROUND) wrong.set("${f[i - 1]} then ${f[i]}")
                    Thread.yield()
                }
            }.apply { start() }
            val until = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(700)
            var n = 0
            while (System.nanoTime() < until && wrong.get() == null) { d.seekTo(if (n++ % 2 == 0) 500_000L else 0L); Thread.sleep(0, 200_000) }
            stop.set(true); reader.join()
            assertEquals(null, wrong.get())
            d.seekTo(2_300_000L)
            assertEquals(300_000f, d.await(16).take(16).second.first())
        }
    }

    private companion object { const val ROUND = 1_000_000 }
}
