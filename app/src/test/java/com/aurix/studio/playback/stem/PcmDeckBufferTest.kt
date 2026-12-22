package com.aurix.studio.playback.stem

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PcmDeckBufferTest {
    private class NumberedSource(
        override val rate: Int = 1_000,
        private val gate: CountDownLatch? = null,
    ) : StemSource {
        override val totalFrames: Long = 64L
        override fun read(start: Long, frames: Int, mix: FloatArray, voice: FloatArray) {
            gate?.await(2, TimeUnit.SECONDS)
            for (i in 0 until frames) {
                val value = (start + i).toFloat()
                mix[i * 2] = value
                mix[i * 2 + 1] = -value
                voice[i * 2] = value / 10f
                voice[i * 2 + 1] = -value / 10f
            }
        }
    }

    private fun awaitBuffered(deck: PcmDeckBuffer, frames: Int) {
        val until = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
        while (deck.bufferedFrames < frames && System.nanoTime() < until) Thread.sleep(2)
        assertTrue("producer did not buffer $frames frames; had ${deck.bufferedFrames}", deck.bufferedFrames >= frames)
    }

    @Test fun readsBothStemPlanesInOrderAcrossRingWrap() {
        PcmDeckBuffer(NumberedSource(), capacityFrames = 32, chunkFrames = 8).use { deck ->
            awaitBuffered(deck, 24)
            val mix = FloatArray(40)
            val voice = FloatArray(40)
            assertEquals(16, deck.read(16, mix, voice))
            assertEquals(0f, mix[0], 0f)
            assertEquals(-15f, mix[31], 0f)
            assertEquals(0f, voice[0], 0f)
            assertEquals(-1.5f, voice[31], 0.0001f)

            awaitBuffered(deck, 16)
            assertEquals(16, deck.read(16, mix, voice))
            assertEquals(16f, mix[0], 0f)
            assertEquals(-31f, mix[31], 0f)
            assertTrue(deck.bufferedFrames <= deck.capacityFrames)
        }
    }

    @Test fun underrunIsSilenceAndProducerCatchesUpToTheConsumerPlayhead() {
        val gate = CountDownLatch(1)
        PcmDeckBuffer(NumberedSource(gate = gate), capacityFrames = 32, chunkFrames = 8).use { deck ->
            val mix = FloatArray(16) { 9f }
            val voice = FloatArray(16) { 9f }
            assertEquals(0, deck.read(8, mix, voice))
            assertTrue(mix.all { it == 0f })
            assertTrue(voice.all { it == 0f })
            assertEquals(8L, deck.underflowFrames)

            gate.countDown()
            awaitBuffered(deck, 8)
            assertEquals(8, deck.read(8, mix, voice))
            assertEquals(8f, mix[0], 0f)
            assertEquals(9f, mix[2], 0f)
            assertEquals(0.8f, voice[0], 0.0001f)
        }
    }

    @Test fun seekStartsAtTheRequestedSourceFrameAndStopsAtEof() {
        PcmDeckBuffer(NumberedSource(), capacityFrames = 32, chunkFrames = 8, startFrame = 60L).use { deck ->
            awaitBuffered(deck, 4)
            val mix = FloatArray(16)
            val voice = FloatArray(16)
            assertEquals(4, deck.read(8, mix, voice))
            assertEquals(60f, mix[0], 0f)
            assertEquals(-63f, mix[7], 0f)
            assertTrue(deck.isEnded)
            assertTrue(mix.slice(8 until 16).all { it == 0f })
        }
    }

    @Test fun deckResamplesBothPlanesToTheRequestedSinkRate() {
        PcmDeckBuffer(NumberedSource(), outputRate = 2_000, capacityFrames = 32, chunkFrames = 8).use { deck ->
            assertEquals(2_000, deck.sampleRate)
            awaitBuffered(deck, 8)
            val mix = FloatArray(16)
            val voice = FloatArray(16)
            assertEquals(8, deck.read(8, mix, voice))
            assertEquals(0f, mix[0], 0f)
            assertEquals(0.5f, mix[2], 0.0001f)
            assertEquals(0.05f, voice[2], 0.0001f)
        }
    }

    /** A seek made while the player reads: never lost, and never a sound from the place left. */
    @Test fun aSeekWhileItIsReadIsNeverLostOrMixedUp() {
        val endless = object : StemSource {
            override val rate = 1_000
            override fun read(start: Long, frames: Int, mix: FloatArray, voice: FloatArray) {
                for (i in 0 until frames * 2) { mix[i] = ((start + i / 2) % 1_000_000).toFloat(); voice[i] = mix[i] }
            }
        }
        PcmDeckBuffer(endless, capacityFrames = 16_384, chunkFrames = 1_024).use { deck ->
            val wrong = java.util.concurrent.atomic.AtomicReference<String?>()
            val stop = java.util.concurrent.atomic.AtomicBoolean()
            val reader = Thread {
                val mix = FloatArray(16_384); val voice = FloatArray(16_384)
                while (!stop.get() && wrong.get() == null) {
                    val n = deck.read(8_192, mix, voice)
                    for (i in 1 until n) if (mix[i * 2] != (mix[i * 2 - 2] + 1) % 1_000_000) wrong.set("${mix[i * 2 - 2]} then ${mix[i * 2]}")
                    Thread.yield()
                }
            }.apply { start() }
            val until = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(700)
            var n = 0
            while (System.nanoTime() < until && wrong.get() == null) { deck.seekTo(if (n++ % 2 == 0) 500_000L else 0L); Thread.sleep(0, 200_000) }
            deck.seekTo(2_300_000L)
            stop.set(true); reader.join()
            assertEquals(null, wrong.get())
            awaitBuffered(deck, 16)
            val mix = FloatArray(32)
            assertEquals(16, deck.read(16, mix, FloatArray(32)))
            assertTrue("it plays on from the last seek: ${mix[0]}", mix[0] in 300_000f..480_000f)
        }
    }
}
