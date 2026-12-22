package com.aurix.studio.playback.stem

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.aurix.studio.playback.BeatClock
import com.aurix.studio.playback.BeatMap
import com.aurix.studio.playback.DjPersonality
import com.aurix.studio.playback.mashup.Stretch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/** The AI DJ's live decks: a song in its layers, when each song is where, how each mood mixes, and what's heard. */
class LiveDecksTest {
    private val rate = 44_100

    // ---- The layers

    private fun split(mix: FloatArray, voice: FloatArray): FloatArray {
        val s = LayerSplitter(rate)
        val out = ArrayList<FloatArray>()
        var at = 0
        // In uneven pieces, as a decoder gives them.
        while (at < mix.size) { val n = minOf(5_002, mix.size - at); out += s.push(mix.copyOfRange(at, at + n), voice.copyOfRange(at, at + n), n / 2); at += n }
        out += s.finish()
        return out.fold(FloatArray(0)) { a, b -> a + b }
    }
    private fun rms(x: FloatArray, layer: Layer, from: Double = 0.5, to: Double = 2.5): Double {
        var s = 0.0; var n = 0
        for (i in (from * rate).toInt() until (to * rate).toInt()) { val v = x[i * Layer.WIDTH + layer.ordinal * 2]; s += v * v; n++ }
        return sqrt(s / n)
    }

    @Test fun theFourLayersAddUpToTheSongExactly() {
        val r = java.util.Random(4)
        val mix = FloatArray(rate * 2) { (0.3 * sin(it * 0.01) + 0.2 * r.nextGaussian()).toFloat() }
        val voice = FloatArray(mix.size) { (0.1 * sin(it * 0.05)).toFloat() }
        val x = split(mix, voice)
        assertEquals("as long as it went in", mix.size / 2, x.size / Layer.WIDTH)
        for (i in mix.indices) {
            val f = i / 2 * Layer.WIDTH + i % 2
            assertEquals("frame ${i / 2}", mix[i], x[f] + x[f + 2] + x[f + 4] + x[f + 6], 1e-5f)
            assertEquals(voice[i], x[f], 0f)
        }
    }

    @Test fun drumsBassAndTuneGoToTheirOwnLayers() {
        val n = rate * 3
        fun part(f: (Double, Int) -> Double) = FloatArray(n * 2) { f(it / 2 / rate.toDouble(), it / 2).toFloat() }
        val noise = java.util.Random(1).let { r -> FloatArray(n) { r.nextGaussian().toFloat() } }
        val drums = part { t, i -> 0.5 * noise[i] * exp(-(t % 0.5) * 60) }
        val bass = part { t, _ -> 0.3 * sin(2 * PI * 70 * t) }
        val tune = part { t, _ -> 0.2 * sin(2 * PI * 880 * t) + 0.1 * sin(2 * PI * 1320 * t) }
        val none = FloatArray(n * 2)
        for ((sound, home) in listOf(drums to Layer.RHYTHM, bass to Layer.MUSIC, tune to Layer.MELODY)) {
            val x = split(sound, none)
            val all = Layer.entries.associateWith { rms(x, it) }
            assertTrue("$home gets it: $all", Layer.entries.all { it == home || all.getValue(it) < all.getValue(home) * 0.35 })
        }
        assertEquals("and all of a voice is the voice", 0.0, rms(split(tune, tune), Layer.MELODY), 1e-6)
    }

    // ---- The time plan

    private fun clock(bpm: Double, seconds: Double, first: Double = 0.0, trust: Float = 1f): BeatClock {
        val n = ((seconds - first) * bpm / 60).toInt()
        return BeatClock.of(BeatMap(FloatArray(n) { ((first + it * 60 / bpm) * 1000).toFloat() }, FloatArray(n) { trust }, 0, true), null)!!
    }

    @Test fun beatsMeetAllThroughTheMixThenTheNextSongEasesBackToItsOwnSpeed() {
        val a = clock(100.0, 240.0); val b = clock(104.0, 240.0, first = 0.3)
        val t = DeckTimeline.of(a, 90_000.0, 240_000.0, b, 60_000.0, 240_000.0, 32)!!
        assertTrue(t.matched)
        assertEquals("32 beats at 100", 19_200.0, t.mixMs, 1.0)
        assertTrue("and over by about where it was to be left", t.startMs + t.mixMs in 87_000.0..90_100.0)
        assertEquals("from a bar line", 0.0, a.beatAt(t.startMs) % 4, 1e-3)
        for (i in 0..32) { val beat = b.beatAt(t.nextAt(t.beats[i])); assertEquals("beat $i", Math.round(beat).toDouble(), beat, 1e-3) }
        assertEquals("its own part starts as the mix is over", 60_000.0, t.nextAt(t.mixMs), 1_300.0)
        // Beat lengths go one way, without a jump, to the song's own.
        val speeds = (0 until 16).map { i -> val x = t.mixMs + i * 580.0; (t.nextAt(x + 100) - t.nextAt(x)) / 100 }
        assertEquals(1.04 / 1.0, 1 / speeds.first(), 0.01)
        assertTrue("$speeds", speeds.zipWithNext { x, y -> y >= x - 1e-3 && y - x < 0.02 }.all { it })
        for (x in listOf(0.0, 1_000.0, 5_000.0)) assertEquals("then it's simply playing", t.leadMs, t.nextAt(t.totalMs - x) - (t.totalMs - x), 0.01)
    }

    @Test fun halfAndDoubleSpeedGoTogetherAndSongsTooFarApartPassEachOther() {
        val t = DeckTimeline.of(clock(88.0, 240.0), 90_000.0, 240_000.0, clock(172.0, 240.0), 60_000.0, 240_000.0, 32)!!
        assertTrue(t.matched)
        assertEquals("two of its beats to one", 2.0 * 60 / 172 / (60 / 88.0), (t.nextAt(t.beats[8]) - t.nextAt(t.beats[4])) / (t.beats[8] - t.beats[4]), 0.01)
        val far = DeckTimeline.of(clock(88.0, 240.0), 90_000.0, 240_000.0, clock(112.0, 240.0), 60_000.0, 240_000.0, 32)!!
        assertFalse(far.matched)
        assertEquals("at its own speed", 1_000.0, far.nextAt(3_000.0) - far.nextAt(2_000.0), 1e-6)
        assertFalse("nor where a beat isn't clear", DeckTimeline.of(clock(100.0, 240.0, trust = 0.1f), 90_000.0, 240_000.0, clock(100.0, 240.0), 60_000.0, 240_000.0, 32)!!.matched)
        assertFalse(DeckTimeline.of(null, 90_000.0, 240_000.0, null, 60_000.0, 240_000.0, 32)!!.matched)
    }

    @Test fun aSlowSongIsMixedForFewerBeatsAndAShortOneNotAtAll() {
        val t = DeckTimeline.of(clock(70.0, 240.0), 90_000.0, 240_000.0, clock(70.0, 240.0), 60_000.0, 240_000.0, 48)!!
        assertEquals(24 + 1, t.beats.size)
        assertNull("too little left of the next song", DeckTimeline.of(clock(100.0, 240.0), 90_000.0, 240_000.0, clock(100.0, 60.0), 40_000.0, 60_000.0, 32))
        assertNotNull("taken up at its very start there's nothing before it", DeckTimeline.of(clock(100.0, 240.0), 90_000.0, 240_000.0, clock(100.0, 240.0), 0.0, 240_000.0, 32)?.also { assertEquals(0.0, it.nextAt(0.0), 1e-6) })
    }

    // ---- The moods

    @Test fun everyMoodStartsAsTheOneSongAndEndsAsTheOther() {
        for (mood in DjPersonality.entries) for (r in listOf(DjRecipe.of(mood, false), DjRecipe.of(mood, true), DjRecipe.apart(mood))) {
            val x = FloatArray(8)
            r.levels(0.0, x)
            assertEquals("$mood starts", listOf(1f, 1f, 1f, 1f, 0f, 0f, 0f, 0f), x.toList())
            r.levels(1.0, x)
            assertEquals("$mood ends", listOf(0f, 0f, 0f, 0f, 1f, 1f, 1f, 1f), x.toList())
        }
    }

    @Test fun noTwoMoodsMixAlike() {
        fun shape(m: DjPersonality) = FloatArray(8 * 64).also { all -> val x = FloatArray(8); for (i in 0 until 64) { DjRecipe.of(m, false).levels(i / 64.0, x); x.copyInto(all, i * 8) } }
        val moods = DjPersonality.entries
        for (a in moods) for (b in moods) if (a < b) {
            val d = shape(a).zip(shape(b)) { x, y -> abs(x - y) }.average()
            assertTrue("$a and $b are only $d apart", d > 0.08)
            assertTrue("$a and $b sound alike", DjRecipe.of(a, false).cues.map { it.sound } != DjRecipe.of(b, false).cues.map { it.sound } || d > 0.2)
        }
    }

    @Test fun tunesThatClashAreNeverHeardTogether() {
        val x = FloatArray(8)
        for (m in DjPersonality.entries) for (i in 0..400) {
            DjRecipe.of(m, true).levels(i / 400.0, x)
            assertTrue("$m at $i", x[Layer.MELODY.ordinal] * x[4 + Layer.MELODY.ordinal] < 0.02f)
        }
    }

    // ---- What's heard

    private class Made(override val rate: Int, override val totalFrames: Long, val sound: (Long, Layer) -> Float) : LayerSource {
        override fun read(start: Long, frames: Int, out: FloatArray) {
            for (i in 0 until frames) for (l in Layer.entries) { val v = if (start + i < totalFrames) sound(start + i, l) else 0f; out[i * Layer.WIDTH + l.ordinal * 2] = v; out[i * Layer.WIDTH + l.ordinal * 2 + 1] = v }
        }
    }

    private fun song(hz: Double) = { f: Long, l: Layer -> (0.1 * sin(2 * PI * hz * (l.ordinal + 1) * f / rate)).toFloat() }
    private fun whole(s: (Long, Layer) -> Float, f: Long) = Layer.entries.sumOf { s(f, it).toDouble() }.toFloat()

    private fun set(mood: DjPersonality, t: DeckTimeline) = DeckSet(t, DjRecipe.of(mood, false), Made(rate, 30L * rate, song(200.0)), Made(rate, t.framesAt(t.totalMs, rate), song(330.0)))
    private val time = DeckTimeline.of(clock(100.0, 240.0), 90_000.0, 240_000.0, clock(100.0, 240.0), 60_000.0, 240_000.0, 32)!!
    private fun DeckMixer.whenReady() = apply { val until = System.nanoTime() + 3_000_000_000; while (!ready && System.nanoTime() < until) Thread.sleep(2); assertTrue(ready) }

    @Test fun theDecksTakeOverUnheardAndLeaveTheNextSongAlone() {
        for (mood in DjPersonality.entries) DeckMixer(set(mood, time)).whenReady().use { m ->
            val end = time.framesAt(time.mixMs, rate)
            val out = FloatArray(1024)
            m.next(512, out)
            for (i in 0 until 256) assertEquals("$mood, frame $i", whole(song(200.0), i.toLong()), out[i * 2], 0.02f)
            m.seekTo(end + rate * 2L); m.whenReady()
            m.next(512, out)
            // (Seconds after the mix even the echo is gone.)
            for (i in 0 until 512) assertEquals("$mood after it", whole(song(330.0), end + rate * 2L + i), out[i * 2], 1e-4f)
            assertEquals(0L, m.missed)
        }
    }

    @Test fun nothingInAMixIsEverTooLoudOrBroken() {
        for (mood in DjPersonality.entries) DeckMixer(set(mood, time)).whenReady().use { m ->
            val out = FloatArray(4096)
            var left = time.framesAt(time.mixMs, rate) + rate
            var top = 0f
            while (left > 0) { while (!m.ready) Thread.sleep(1); m.next(2048, out); left -= 2048; for (v in out) { assertTrue(v.isFinite()); top = maxOf(top, abs(v)) } }
            assertTrue("$mood: $top", top in 0.2f..1f)
        }
    }

    private fun processor(m: DeckMixer, startMs: Double, rate: Int = this.rate, positionUs: Long = 0) = LiveDeckProcessor(m, startMs).apply {
        configure(AudioProcessor.AudioFormat(rate, 2, C.ENCODING_PCM_16BIT))
        flush(AudioProcessor.StreamMetadata.Builder().setPositionOffsetUs(positionUs).build())
    }

    /** What comes out for [n] frames of a song that is its layers added up, from frame [from] of the song. */
    private fun LiveDeckProcessor.play(from: Long, n: Int, start: Long): List<Float> {
        val b = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder())
        for (i in 0 until n) { val v = Math.round(whole(song(200.0), from + i - start) * 32768).toShort(); b.putShort(v); b.putShort(v) }
        b.flip(); queueInput(b)
        assertFalse(b.hasRemaining())
        val o = output.order(ByteOrder.nativeOrder())
        return List(o.remaining() / 4) { val v = o.short / 32768f; o.short; v }
    }

    @Test fun fromTheirVeryFrameTheDecksAreHeardInTheSongsPlace() {
        DeckMixer(set(DjPersonality.SMOOTH, time)).whenReady().use { m ->
            val start = 1_000L
            val p = processor(m, start * 1000.0 / rate)
            val out = p.play(0, 1_500, start) + p.play(1_500, 1_500, start)
            assertEquals("not a frame more or less", 3_000, out.size)
            // All the ending song's layers are up here (the drums of the next one only begin): no seam.
            for (i in 0 until 3_000) assertEquals("frame $i", whole(song(200.0), i - start), out[i], 0.03f)
        }
    }

    @Test fun afterASeekTheDecksAreWhereTheSongIs() {
        DeckMixer(set(DjPersonality.SMOOTH, time)).whenReady().use { m ->
            val into = time.framesAt(time.mixMs, rate) + rate * 2L
            val p = processor(m, 10_000.0, positionUs = 10_000_000L + into * 1_000_000 / rate)
            m.whenReady()
            val out = p.play(0, 500, 0)
            for (i in 0 until 500) assertEquals("frame $i", whole(song(330.0), into + i), out[i], 0.02f)
        }
    }

    @Test fun atAnotherRateTheSongPassesAsItIsAndThatsSaid() {
        DeckMixer(set(DjPersonality.PARTY, time)).use { m ->
            val p = processor(m, 0.0, rate = 48_000)
            assertTrue(p.unfit)
            val out = p.play(0, 500, 0)
            for (i in 0 until 500) assertEquals(whole(song(200.0), i.toLong()), out[i], 1e-4f)
        }
    }

    /** The next song as the mashup engine stretches it: once at its own speed, sample for sample the song (moved by [Stretch.offBy]). */
    @Test fun backAtItsOwnSpeedTheStretchedSongIsTheSongAgain() {
        val t = DeckTimeline.of(clock(100.0, 240.0), 90_000.0, 240_000.0, clock(104.0, 240.0), 60_000.0, 240_000.0, 16)!!
        val r = java.util.Random(9)
        val tune = FloatArray(rate) { (0.3 * sin(it * 2 * PI * 5 / 441) + 0.1 * r.nextGaussian()).toFloat() }
        fun at(f: Long) = tune[Math.floorMod(f, rate.toLong()).toInt()]
        val src = object : StemSource {
            override val rate = this@LiveDecksTest.rate
            override fun read(start: Long, frames: Int, mix: FloatArray, voice: FloatArray) { for (i in 0 until frames) { mix[i * 2] = at(start + i); mix[i * 2 + 1] = mix[i * 2]; voice[i * 2] = 0f; voice[i * 2 + 1] = 0f } }
        }
        val s = Stretch(src, 0.0, 0, rate) { x -> t.nextAt(x * 1000) / 1000 }
        val total = t.framesAt(t.totalMs, rate)
        var left = total
        val mix = FloatArray(8192); val voice = FloatArray(8192)
        while (left > 4096) { s.next(4096, mix, voice); left -= 4096 }
        val from = total - left - 4096
        val place = Math.round((t.leadMs / 1000) * rate) + from + s.offBy
        val off = (-3..3).minBy { d -> (0 until 4096).sumOf { abs(mix[it * 2] - at(place + d + it)).toDouble() } }
        for (i in 0 until 4096) assertEquals("frame $i, $off off", at(place + off + i), mix[i * 2], 1e-3f)
        assertTrue("within 12 ms of where it's said to be: ${s.offBy}", abs(s.offBy) <= rate * 0.013)
    }
}
