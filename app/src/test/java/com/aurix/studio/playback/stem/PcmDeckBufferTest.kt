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

}
