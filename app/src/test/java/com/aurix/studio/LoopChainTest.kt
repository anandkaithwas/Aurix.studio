package com.aurix.studio

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Timeline
import androidx.media3.common.audio.AudioProcessingPipeline
import androidx.media3.common.audio.AudioProcessor
import com.aurix.studio.playback.EdgeSilenceProcessor
import com.aurix.studio.playback.LoopProcessor
import com.google.common.collect.ImmutableList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Beat Loop in Media3's own pipeline of processors, and the player's place as its sink works it out. */
@RunWith(RobolectricTestRunner::class)
class LoopChainTest {
    private val rate = 8_000

    private class Songs(private val seconds: List<Double>) : Timeline() {
        override fun getWindowCount() = seconds.size
        override fun getWindow(i: Int, w: Window, d: Long): Window = w.set("w$i", MediaItem.Builder().setMediaId("song$i").build(), null, 0, 0, 0, true, false, null, 0, (seconds[i] * 1e6).toLong(), i, i, 0)
        override fun getPeriodCount() = seconds.size
        override fun getPeriod(i: Int, p: Period, ids: Boolean): Period = p.set("p$i", "p$i", i, (seconds[i] * 1e6).toLong(), 0)
        override fun getIndexOfPeriod(uid: Any) = seconds.indices.firstOrNull { "p$it" == uid } ?: C.INDEX_UNSET
        override fun getUidOfPeriod(i: Int): Any = "p$i"
    }

    /** The chain as the player has it, fed a song (or two) whose samples count up, and its output read as a sink does. */
    private inner class Rig(skipSilence: Boolean = false) {
        val edges = EdgeSilenceProcessor().apply { enabled = skipSilence }
        val lost = ArrayList<Any?>()
        val loop = LoopProcessor(edges) { lost += it.song }
        val chain = EdgeSilenceProcessor.Chain(edges, arrayOf<AudioProcessor>(loop, edges), loop)
        val pipe = AudioProcessingPipeline(ImmutableList.copyOf(chain.audioProcessors))
        val songs = Songs(listOf(40.0, 40.0))
        val out = ArrayList<Short>()
        var fed = 0
        private var input: ByteBuffer = ByteBuffer.allocate(0)
        private var offsetUs = 0L

        fun start(us: Long = 0): Rig {
            pipe.configure(AudioProcessor.AudioFormat(rate, 1, C.ENCODING_PCM_16BIT))
            pipe.flush(AudioProcessor.StreamMetadata.Builder().setTimeline(songs).setPeriodUid("p0").setPositionOffsetUs(us).build())
            out.clear(); input = ByteBuffer.allocate(0); fed = (us * rate / 1_000_000).toInt(); offsetUs = us
            return this
        }
        fun sample(i: Int): Short = (1_000 + i % 20_000).toShort()
        fun run(seconds: Double): Rig {
            val until = out.size + (seconds * rate).toInt()
            while (out.size < until) {
                if (!input.hasRemaining()) {
                    input = ByteBuffer.allocateDirect(800).order(ByteOrder.nativeOrder())
                    repeat(400) { input.putShort(sample(fed++)) }
                    input.flip()
                }
                pipe.queueInput(input)
                val o = pipe.output.order(ByteOrder.nativeOrder())
                while (o.hasRemaining()) out += o.short
            }
            return this
        }
        /** The player's place (s) once all that's come out is heard, as DefaultAudioSink works it out. */
        fun place(): Double {
            val us = chain.getMediaDuration(out.size * 1_000_000L / rate)
            return (offsetUs + us + chain.skippedOutputFrameCount * 1_000_000L / rate) / 1e6
        }
    }

    /** While it goes round: at the loop's end, or a block of sound (2,048 frames) before it, as one is always made ahead. */
    private fun assertWaits(end: Double, place: Double) = assertTrue("$place, waiting at $end", place in end - 2_048.0 / rate - 0.02..end + 0.02)

    @Test fun theSongsPlaceWaitsAtTheLoopsEndAndIsRightAfter() {
        for (skip in listOf(false, true)) {
            val rig = Rig(skip).start()
            rig.loop.set(4_000.0, 6_000.0, "p0")
            rig.run(6.0 + 2.0 * 7 + 0.5)
            assertWaits(6.0, rig.place())
            // What comes out comes a block at a time, so a little more than was asked for may have.
            assertEquals("heard half a second in", 4_000.0 + (rig.out.size * 1000.0 / rate - 4_000) % 2_000, rig.loop.heardMs!!.toDouble(), 2.0)
            assertTrue("it goes round", rig.out.subList(6 * rate, 6 * rate + 1_000) == rig.out.subList(4 * rate, 4 * rate + 1_000))
            rig.loop.clear()
            rig.run(5.0)
            // 1.5 s of the round, then 3.5 s of song.
            assertEquals(9.5, rig.place(), 0.3)
            assertNull(rig.loop.heardMs)
            assertEquals("nothing of the song is missing", rig.sample(Math.round(rig.place() * rate).toInt() - 1), rig.out.last())
            assertTrue(rig.lost.isEmpty())
        }
    }

    /** A place standing still for 10 s is an error to the player: it has to move, if by a hair. */
    @Test fun whileItGoesRoundThePlaceStillMoves() {
        val rig = Rig().start()
        rig.loop.set(4_000.0, 6_000.0, "p0")
        rig.run(10.0)
        val at = rig.place()
        rig.run(8.0)
        assertTrue("${rig.place()} after $at", rig.place() - at >= 0.002)
        assertTrue(rig.place() - at < 0.05)
    }

    @Test fun theNextSongIsCountedFromItsOwnStart() {
        val rig = Rig().start().run(45.0)
        rig.loop.set(8_000.0, 9_000.0, "p1")
        rig.run(8.0)
        assertTrue("${rig.lost}", rig.lost.isEmpty())
        // 40 s of the first, 9 of the second, then round: 4 s more.
        assertWaits(49.0, rig.place())
        assertNotNull(rig.loop.heardMs)
        rig.loop.clear(); rig.run(2.0)
        rig.loop.set(30_000.0, 31_000.0, "p0"); rig.run(1.0)
        assertEquals("of a song that's over", listOf<Any?>("p0"), rig.lost)
    }

    @Test fun afterASeekTheLoopIsTakenUpAgain() {
        val rig = Rig().start()
        rig.loop.set(4_000.0, 6_000.0, "p0")
        rig.run(12.0)
        rig.start(3_800_000)
        rig.run(0.2 + 2.0 * 3)
        assertTrue(rig.lost.isEmpty())
        assertWaits(6.0, rig.place())
        // Into the middle of it: what came before isn't kept, and it's said so.
        rig.start(5_000_000)
        rig.run(1.0)
        assertEquals(listOf<Any?>("p0"), rig.lost)
    }
}
