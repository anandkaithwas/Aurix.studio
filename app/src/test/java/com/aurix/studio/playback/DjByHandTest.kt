package com.aurix.studio.playback

import com.aurix.studio.data.DjCues
import com.aurix.studio.playback.stem.DeckTimeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Lines of music, and the listener's own say in the blends. */
class DjByHandTest {
    private fun beats(bpm: Double, seconds: Double = 240.0, trust: Float = 0.9f): BeatMap {
        val n = (seconds * bpm / 60).toInt()
        return BeatMap(FloatArray(n) { (it * 60_000 / bpm).toFloat() }, FloatArray(n) { trust }, 0, true)
    }
    private fun clock(bpm: Double, trust: Float = 0.9f) = BeatClock.of(beats(bpm, trust = trust), null)!!

    /** Louder and quieter in turns of eight bars, the first turn [late] beats in. */
    private fun shape(bpm: Double, late: Int, seconds: Int = 240): SongShape {
        val beat = 60 / bpm
        val x = FloatArray(seconds) { s -> if (Math.floorMod(Math.floor((s + 0.5 - late * beat) / (32 * beat)).toInt(), 2) == 0) 0.9f else 0.25f }
        return SongShape(x, FloatArray(seconds) { x[it] * 0.6f })
    }

    @Test fun `a song's lines start where it turns`() {
        for (bpm in listOf(84.0, 100.0, 126.0)) for (late in listOf(0, 4, 8, 12)) {
            val p = PhraseMap.of(clock(bpm), shape(bpm, late))!!
            assertTrue("$bpm BPM, $late beats in: clear", p.sure)
            val at = (late + 64) * 60_000 / bpm
            assertEquals("$bpm BPM, $late beats in", at, p.startAt(at + 3_000), 2.0)
            assertEquals(3.0, p.beatIn(at + 3 * 60_000 / bpm), 0.01)
            assertEquals("the next line", at, p.nextFrom(at - 1_000), 2.0)
            assertEquals("already on one", at, p.nextFrom(at), 2.0)
        }
    }

    @Test fun `where nothing stands out no line is claimed`() {
        val flat = SongShape(FloatArray(240) { 0.6f }, FloatArray(240) { 0.3f })
        assertFalse(PhraseMap.of(clock(100.0), flat)!!.sure)
        assertFalse(PhraseMap.of(clock(100.0), null)!!.sure)
        val random = java.util.Random(4)
        val noise = (1..30).count { PhraseMap.of(clock(100.0), FloatArray(240) { 0.4f + 0.3f * random.nextFloat() }.let { SongShape(it, it) })!!.sure }
        assertTrue("noise taken for lines $noise times of 30", noise <= 6)
        assertNull(PhraseMap.of(null, flat))
    }

    /** The decks: what's left ends a line, what comes in begins one. */
    @Test fun `on the decks a line ends as the next song's begins`() {
        val a = clock(100.0); val b = clock(100.0); val beat = 600.0
        val la = PhraseMap.of(a, shape(100.0, 8)); val lb = PhraseMap.of(b, shape(100.0, 4))
        val t = DeckTimeline.of(a, 100_000.0, 240_000.0, b, 60_000.0, 240_000.0, 32, la, lb)!!
        val end = t.startMs + t.mixMs
        assertEquals("the ending song's line", 0.0, ((end / beat - 8) / 16).let { abs(it - Math.rint(it)) }, 1e-3)
        assertEquals("the next song's", 0.0, ((t.nextAt(t.mixMs) / beat - 4) / 16).let { abs(it - Math.rint(it)) }, 1e-3)
        assertTrue("left no later than asked, and not much sooner: $end", end <= 100_001 && end >= 100_000 - 16 * beat)
        val plain = DeckTimeline.of(a, 100_000.0, 240_000.0, b, 60_000.0, 240_000.0, 32)!!
        assertTrue("without lines it's on a bar, as before", abs(plain.startMs / (4 * beat) - Math.rint(plain.startMs / (4 * beat))) < 1e-3)
    }

    private fun tempo(bpm: Double) = Tempo(bpm, 6.0, 0, 238_000, 0, 200_000, 0, 0)
    private fun side(bpm: Double, late: Int? = null, key: MusicKey? = null) = MixSide(tempo(bpm), key, late?.let { shape(bpm, it) }, 240_000, beats(bpm))
    private val leaves = DjSegment(20_000, 100_000, 1.0)
    private val enters = DjSegment(60_000, 130_000, 1.0)
    private val phrased = DjCall(onPhrase = true)

    @Test fun `on two players a blend starts on a line of both songs`() {
        val p = DjMoves.place(side(100.0, 8), leaves, side(100.0, 4), enters, call = phrased)!!
        assertEquals(0.0, ((p.startMs / 600.0 - 8) / 16).let { abs(it - Math.rint(it)) }, 1e-3)
        assertEquals(0.0, ((p.inMs / 600.0 - 4) / 16).let { abs(it - Math.rint(it)) }, 1e-3)
        assertTrue("the skill book says so", listOf(DjTask.HAND_OVER, DjTask.LAYERS).all { DjSkillBook.ask(it, DjScene(DjPersonality.PARTY, ending = DjDeck(100.0), next = DjDeck(102.0))).onPhrase })
    }

    @Test fun `the effect and the length picked are what's played`() {
        for (m in listOf(Move.BLEND, Move.BASS_SWAP, Move.FILTER_OUT)) for (n in DjHands.BEATS) {
            val p = DjMoves.place(side(100.0), leaves, side(102.0), enters, hands = DjHands("a", m, n))!!
            assertEquals(m, p.move)
            assertEquals("$m over $n beats", n * 600.0, p.lengthMs.toDouble(), 2.0)
        }
        assertEquals(Move.ECHO_OUT, DjMoves.place(side(100.0), leaves, side(100.0), enters, listOf(Move.ECHO_OUT, Move.ECHO_OUT), hands = DjHands("a", Move.ECHO_OUT))!!.move)
        val cut = DjMoves.place(side(100.0), leaves, side(100.0), enters, hands = DjHands("a", Move.CUT))!!
        assertEquals(Move.CUT, cut.move)
        assertEquals("on a bar", 0.0, (cut.pivotMs / 2_400.0).let { abs(it - Math.rint(it)) }, 1e-3)
        // Tempos that can't meet: a blend is still a blend, and a bass swap, which needs a common beat, a sweep.
        assertEquals(Move.BLEND, DjMoves.place(side(90.0), leaves, side(118.0), enters, hands = DjHands("a", Move.BLEND))!!.move)
        assertNotNull(DjMoves.place(MixSide(null, durationMs = 240_000), leaves, MixSide(null, durationMs = 240_000), enters, hands = DjHands("a", Move.CUT)))
    }

    @Test fun `mix now waits for a line, or a bar, and leaves time to get ready`() {
        val c = clock(100.0); val lines = PhraseMap.of(c, shape(100.0, 8))
        for (at in listOf(0L, 3_000L, 31_234L, 90_001L)) {
            val s = DjHands.startMs(at, c, lines)
            assertTrue("asked at $at: $s", s >= at + DjHands.READY_MS && s <= maxOf(at + DjHands.READY_MS, 10_500) + 7_001)
            assertEquals("on a bar", 0.0, (s / 2_400.0).let { abs(it - Math.rint(it)) }, 1e-3)
            // And there the move is put, neither a bar before nor after.
            val end = s + Math.round(16 * 600.0) + 20
            val p = DjMoves.place(side(100.0, 8), DjSegment(0, end, 1.0), side(101.0), enters, call = phrased, hands = DjHands("a", now = true))!!
            assertEquals("asked at $at", s.toDouble(), p.startMs.toDouble(), 2.0)
        }
        assertEquals("no beat: as soon as it can", 30_000 + DjHands.READY_MS, DjHands.startMs(30_000, null, null))
    }

    @Test fun `what's in the listener's hands is for one song`() {
        val dj = DjMode()
        dj.take("a") { it.copy(move = Move.CUT) }; dj.take("a") { it.copy(stay = true) }
        assertEquals(DjHands("a", Move.CUT, stay = true), dj.hands.value)
        dj.letGo("a"); assertTrue("still that song", dj.hands.value.any)
        dj.take("b") { it.copy(beats = 8) }
        assertEquals("another song starts afresh", DjHands("b", beats = 8), dj.hands.value)
        dj.letGo("c"); assertFalse(dj.hands.value.any)
        dj.take("b") { it.copy(now = true) }; dj.setOn(false); assertFalse(dj.hands.value.any)
    }

    @Test fun `a beat jump keeps its place in the beat`() {
        val c = clock(120.0)
        assertEquals(10_200.0, BeatLoop.jump(c, 8_200.0, 4, 240_000.0)!!, 0.5)
        assertEquals(200.0, BeatLoop.jump(c, 8_200.0, -16, 240_000.0)!!, 0.5)
        assertNull("before its start", BeatLoop.jump(c, 1_000.0, -16, 240_000.0))
        assertNull("past its end", BeatLoop.jump(c, 234_000.0, 16, 240_000.0))
        assertNull("no clear beat", BeatLoop.jump(clock(120.0, trust = 0.1f), 8_000.0, 4, 240_000.0))
        assertEquals(8_000.0, BeatLoop.onBeat(c, 8_120.0), 0.5)
        assertEquals(8_120.0, BeatLoop.onBeat(null, 8_120.0), 0.0)
        for (n in BeatLoop.PADS) assertNotNull("$n beats loop", BeatLoop.next(c, 8_120.0, n, 240_000.0))
    }

    @Test fun `cue points are kept pad by pad`() {
        assertEquals(listOf(null, 12_000L, null, 0L), DjCues.decode(DjCues.encode(listOf(null, 12_000L, null, 0L))))
        assertEquals(List(4) { null }, DjCues.decode(null))
        assertEquals(listOf(5L, null, null, null), DjCues.decode("5,x,-3"))
    }
}
