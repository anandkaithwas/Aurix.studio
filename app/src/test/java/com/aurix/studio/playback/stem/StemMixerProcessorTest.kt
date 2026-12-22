package com.aurix.studio.playback.stem

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The live decks in the player's output: heard in the song's place while they're there, and not at all when they aren't. */
class StemMixerProcessorTest {
    private val rate = 1_000

    /** One level all through: [mix] in all, [voice] of it sung. */
    private fun deck(mix: Float, voice: Float, rate: Int = this.rate) = PcmDeckBuffer(object : StemSource {
        override val rate = rate
        override fun read(start: Long, frames: Int, mix_: FloatArray, voice_: FloatArray) {
            java.util.Arrays.fill(mix_, 0, frames * 2, mix); java.util.Arrays.fill(voice_, 0, frames * 2, voice)
        }
    }, capacityFrames = 400, chunkFrames = 50).also { d -> while (d.bufferedFrames < 200) Thread.sleep(1) }

    private fun mixer() = StemMixerProcessor().apply {
        configure(AudioProcessor.AudioFormat(rate, 2, C.ENCODING_PCM_16BIT)); flush(AudioProcessor.StreamMetadata.DEFAULT)
    }

    /** What comes out for 100 frames of the song at 1000. */
    private fun StemMixerProcessor.play(): List<Short> {
        val song = ByteBuffer.allocateDirect(400).order(ByteOrder.nativeOrder())
        repeat(200) { song.putShort(1_000) }; song.flip()
        queueInput(song)
        assertFalse("all of it is taken", song.hasRemaining())
        val out = output.order(ByteOrder.nativeOrder())
        return List(out.remaining() / 2) { out.short }
    }

    @Test fun withoutDecksTheSongIsUntouched() {
        val m = mixer()
        assertTrue("part of the chain", m.isActive())
        assertFalse(m.hasDecks)
        assertEquals(List(200) { 1_000.toShort() }, m.play())
    }

    @Test fun twoDecksAreHeardInTheSongsPlaceByTheirOwnLevels() {
        deck(0.5f, 0.2f).use { a -> deck(0.4f, 0.1f).use { b ->
            val m = mixer()
            // The first one's music with the second one's voice: (0.5 - 0.2) + 0.1.
            m.setDecks(a, b, StemMixerProcessor.Levels(music = 1f, vocals = 0f), StemMixerProcessor.Levels(music = 0f, vocals = 1f))
            assertTrue(m.hasDecks)
            val out = m.play()
            assertEquals(200, out.size)
            assertTrue("$out", out.all { it in 13_100..13_110 })
            m.clearDecks()
            assertEquals(List(200) { 1_000.toShort() }, m.play())
        } }
    }

    @Test fun aDeckAtAnotherRateIsLeftOutAndSaidSo() {
        deck(0.5f, 0f, rate = 2_000).use { a ->
            val m = mixer()
            m.setDecks(a)
            assertEquals(List(200) { 1_000.toShort() }, m.play())
            assertNotNull(m.incompatibility)
            m.clearDecks(); m.play()
            assertNull(m.incompatibility)
        }
    }
}
