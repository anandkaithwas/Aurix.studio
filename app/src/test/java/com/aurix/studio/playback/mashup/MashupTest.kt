package com.aurix.studio.playback.mashup

import com.aurix.studio.playback.MusicKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

class MashupTest {
    private fun beats(bpm: Double, n: Int, from: Double = 0.4) = List(n) { from + it * 60 / bpm }
    private fun grid(bpm: Double, bars: Int, per: Int = 4, from: Double = 0.4) =
        beats(bpm, bars * per + 1, from).let { b -> BarGrid.of(b, b.filterIndexed { i, _ -> i % per == 0 })!! }

    /** Sung in bars 8–23 and 32–47, loudest in the second lot. */
    private fun song(bpm: Double, per: Int = 4, hookBar: Int? = 32, key: MusicKey? = null): MashupSong {
        val g = grid(bpm, 64, per)
        val sung = { i: Int -> i in 8..23 || i in 32..47 }
        return MashupSong(g, FloatArray(g.count) { if (sung(it)) 0.9f else 0.02f }, FloatArray(g.count) { if (it in 32..47) 0.9f else 0.6f }, hookBar?.let { g.starts[it] }, key)
    }

    // The bars.

    @Test fun `bars are found from the beats, and a beat that wasn't heard is put in`() {
        val b = beats(90.0, 129)
        val g = BarGrid.of(b.filterIndexed { i, _ -> i != 37 && i != 70 }, b.filterIndexed { i, _ -> i % 4 == 2 && i != 42 })!!
        assertEquals(4, g.beatsPerBar)
        assertTrue(g.sure)
        assertEquals(60 / 90.0 * 4, g.barSec, 0.001)
        assertTrue((0 until g.count).all(g::regular))
        assertTrue(g.starts.any { abs(it - b[42]) < 0.001 })
    }

    @Test fun `a song in three counts to three`() = assertEquals(3, grid(100.0, 40, 3).beatsPerBar)

    @Test fun `a half bar moves the count, and the bar it cuts short is never used`() {
        val b = beats(100.0, 162)
        val g = BarGrid.of(b, b.filterIndexed { i, _ -> if (i < 82) i % 4 == 0 else i % 4 == 2 })!!
        assertEquals(1, (0 until g.count).count { !g.regular(it) })
        assertTrue(g.starts.any { abs(it - b[82]) < 0.001 })
        assertFalse(g.runs(16, 8))
    }

    @Test fun `too few beats give no bars`() = assertNull(BarGrid.of(beats(90.0, 10), beats(22.5, 3)))

    @Test fun `bars counted from the tempo alone are never sure`() {
        val g = BarGrid.even(120.0, 0.5, 100.0)!!
        assertEquals(2.0, g.barSec, 1e-9)
        assertFalse(g.sure)
    }

    // The plan.

    @Test fun `two songs close in speed are laid over each other, and meet half way`() {
        val p = MashupPlan.of(song(88.0), song(92.0), MashupLength.SONG)!!
        assertTrue(p.layered)
        assertTrue(p.blocks.any { it.part == Part.SECOND_OVER_FIRST } && p.blocks.any { it.part == Part.FIRST_OVER_SECOND })
        val bar = p.blocks.first().barSec
        assertTrue(bar < 240 / 88.0 && bar > 240 / 92.0)
        assertEquals(Part.FIRST, p.blocks.last().part)
    }

    @Test fun `a song at half the speed is counted at the other's`() {
        val p = MashupPlan.of(song(90.0), song(178.0), MashupLength.SONG)!!
        assertTrue(p.layered)
        assertEquals(p.songs[0].grid.barSec, p.songs[1].grid.barSec, 0.05)
    }

    @Test fun `songs that count differently, or are too far apart, take turns at their own speed`() {
        for (other in listOf(song(90.0, per = 3), song(118.0))) {
            val p = MashupPlan.of(song(90.0), other, MashupLength.SONG)!!
            assertFalse(p.layered)
            assertTrue(p.blocks.all { it.part == Part.FIRST || it.part == Part.SECOND })
            assertEquals(0 to 0, p.ups[0] to p.ups[1])
            assertTrue(p.blocks.all { it.barSec == (if (it.part == Part.FIRST) p.songs[0] else p.songs[1]).grid.barSec })
        }
    }

    @Test fun `each length comes out near what was asked`() {
        for ((l, range) in listOf(MashupLength.REEL to 50.0..110.0, MashupLength.SONG to 180.0..340.0, MashupLength.LONG to 400.0..640.0)) {
            for (bpm in listOf(72.0, 90.0, 128.0)) {
                val s = MashupPlan.of(song(bpm), song(bpm * 1.03), l)!!.seconds
                assertTrue("$l at $bpm: $s", s in range)
            }
        }
    }

    @Test fun `every part plays bars that are there, and a voice part has singing in it`() {
        for (l in MashupLength.entries) {
            val p = MashupPlan.of(song(88.0), song(92.0), l)!!
            for (b in p.blocks) {
                if (b.first >= 0) assertTrue("$b", p.songs[0].grid.runs(b.first, b.bars))
                if (b.second >= 0) assertTrue("$b", p.songs[1].grid.runs(b.second, b.bars))
                val sung = when (b.part) { Part.SECOND_OVER_FIRST -> p.songs[1].voice[b.second]; Part.FIRST_OVER_SECOND -> p.songs[0].voice[b.first]; else -> 1f }
                assertTrue("$b", sung > 0.5f)
            }
        }
    }

    @Test fun `a short one opens on the best part`() {
        val p = MashupPlan.of(song(88.0, hookBar = 32), song(92.0), MashupLength.REEL)!!
        assertEquals(32, p.blocks.first().first)
    }

    @Test fun `the bars to cut pictures on run from the start to the end`() {
        val p = MashupPlan.of(song(88.0), song(92.0), MashupLength.REEL)!!
        val b = p.barStarts()
        assertEquals(0.0, b.first(), 0.0)
        assertEquals(p.seconds, b.last(), 1e-6)
        assertEquals(p.blocks.sumOf { it.bars } + 1, b.size)
    }

    @Test fun `keys are brought together with the least movement, shared`() {
        val c = MusicKey(0, false); val fSharp = MusicKey(6, false)
        for (k in 0..11) for (minor in listOf(true, false)) {
            val (x, y) = MashupPlan.keys(c, MusicKey(k, minor))
            assertTrue(abs(x) <= 2 && abs(y) <= 2)
            assertTrue("$k $minor", MusicKey.clash(c.shifted(x), MusicKey(k, minor).shifted(y)) <= (if (minor) 0.65 else 0.25))
        }
        assertEquals(0 to 0, MashupPlan.keys(c, c))
        assertEquals(0 to 0, MashupPlan.keys(c, MusicKey(6, false, 0f)))
        assertEquals(0 to 0, MashupPlan.keys(null, fSharp))
    }

    // The sound.

    private class Made(override val rate: Int, val mix: (Double) -> Float, val voice: (Double) -> Float) : StemSource {
        override fun read(start: Long, frames: Int, mix: FloatArray, voice: FloatArray) {
            for (i in 0 until frames) {
                val t = (start + i).toDouble() / rate
                val v = if (start + i < 0) 0f else voice(t)
                val m = if (start + i < 0) 0f else mix(t) + v
                mix[i * 2] = m; mix[i * 2 + 1] = m; voice[i * 2] = v; voice[i * 2 + 1] = v
            }
        }
    }
    private fun tone(hz: Double, level: Float = 0.3f) = { t: Double -> (level * sin(2 * PI * hz * t)).toFloat() }
    private fun crossings(x: FloatArray, n: Int, from: Int) = (from + 1 until n).count { x[it * 2 - 2] < 0 && x[it * 2] >= 0 }

    @Test fun `stretching keeps the note, and moving the key moves it by just that much`() {
        for ((semis, want) in listOf(0 to 440.0, 2 to 493.88, -2 to 392.0)) for (speed in listOf(0.92, 1.0, 1.08)) {
            val n = 44_100 * 3
            val mix = FloatArray(n * 2); val voice = FloatArray(n * 2)
            Stretch(Made(48_000, tone(440.0)) { 0f }, 0.0, semis, 44_100) { it * speed }.next(n, mix, voice)
            assertEquals("$semis at $speed", want, crossings(mix, n, 4410) / 2.9, want * 0.01)
            assertTrue(voice.all { it == 0f })
            // The level holds too: no dips where the pieces meet.
            val quiet = (0 until 28).minOf { w -> (4410 * (w + 1) until 4410 * (w + 2)).maxOf { abs(mix[it * 2]) } }
            assertTrue("$semis at $speed: $quiet", quiet > 0.25f)
        }
    }

    @Test fun `at its own speed and key a song comes through as it was`() {
        val n = 30_000
        val mix = FloatArray(n * 2); val voice = FloatArray(n * 2)
        val src = Made(44_100, tone(331.0), tone(700.0, 0.1f))
        Stretch(src, 1.0, 0, 44_100) { it }.next(n, mix, voice)
        val m = FloatArray(n * 2); val v = FloatArray(n * 2)
        src.read(44_100, n, m, v)
        assertTrue((0 until n * 2).all { abs(mix[it] - m[it]) < 2e-3 && abs(voice[it] - v[it]) < 2e-3 })
    }

    /** A click at each bar of [g]. */
    private fun clicks(g: BarGrid, hz: Double) = { t: Double ->
        val d = t - g.starts[g.barAt(t - 0.05)]
        if (d in 0.0..0.03) (0.6 * exp(-d * 150) * sin(2 * PI * hz * d)).toFloat() else 0f
    }

    @Test fun `bars of both songs land together, even in a song whose timing drifts`() {
        val steady = song(88.0)
        val b = ArrayList<Double>().apply { var t = 0.4; repeat(257) { add(t); t += 60 / 91.0 * (1 + 0.03 * sin(it / 30.0)) } }
        val drifting = song(91.0).let { MashupSong(BarGrid.of(b, b.filterIndexed { i, _ -> i % 4 == 0 })!!, it.voice, it.energy, null, null) }
        val p = MashupPlan.of(steady, drifting, MashupLength.SONG)!!
        assertTrue(p.layered)
        val r = MashupRender(p, Made(44_100, clicks(steady.grid, 1500.0)) { 0f }, Made(48_000, clicks(drifting.grid, 1500.0)) { 0f }, 1f, 1f)
        val out = FloatArray((r.frames + 8192).toInt()); var n = 0
        while (true) { val x = r.next() ?: break; for (i in 0 until x.size / 2) out[n++] = x[i * 2] }
        assertEquals(r.frames, n.toLong())
        var far = 0
        val bars = p.barStarts().drop(1).dropLast(3)
        for (t in bars) {
            val at = (t * 44_100).toInt()
            val hit = (at - 3000 until at + 3000).firstOrNull { abs(out[it]) > 0.08f }
            if (hit == null || abs(hit - at) > 44_100 * 0.025) far++
        }
        assertTrue("$far of ${bars.size} bars are off", far <= bars.size / 25)
    }

    @Test fun `the other song's own voice is gone where a voice is laid over its music`() {
        val a = song(88.0); val c = song(90.0)
        val p = MashupPlan.of(a, c, MashupLength.REEL)!!
        val r = MashupRender(p, Made(44_100, tone(200.0, 0.1f), tone(1000.0, 0.2f)), Made(44_100, tone(330.0, 0.1f), tone(1700.0, 0.2f)), 1f, 1f)
        val over = p.blocks.indexOfFirst { it.part == Part.SECOND_OVER_FIRST }
        val from = p.blocks.take(over).sumOf { it.seconds } + 2 * p.blocks[over].barSec
        val out = ArrayList<Float>()
        while (true) { val x = r.next() ?: break; for (i in 0 until x.size / 2) out += x[i * 2] }
        fun level(hz: Double): Double {
            val s = (from * 44_100).toInt(); var re = 0.0; var im = 0.0; val n = 44_100
            // Over short stretches, as a piece can begin anywhere in the wave.
            var sum = 0.0
            for (w in 0 until n / 2205) { re = 0.0; im = 0.0; for (i in 0 until 2205) { val x = out[s + w * 2205 + i]; re += x * kotlin.math.cos(2 * PI * hz * i / 44_100); im += x * sin(2 * PI * hz * i / 44_100) }; sum += kotlin.math.hypot(re, im) / 2205 * 2 }
            return sum / (n / 2205)
        }
        fun near(hz: Double) = (-60..60 step 10).maxOf { level(hz + it) }
        assertTrue("first's music", near(200.0) > 0.04)
        assertTrue("second's voice", near(1700.0) > 0.1)
        assertTrue("first's voice ${near(1000.0)}", near(1000.0) < 0.02)
    }

    @Test fun `a song taking its turn fades in and out instead of cutting`() {
        // Songs too far apart in speed take turns: each part ends where the next begins, on the bar.
        val a = song(60.0); val c = song(90.0, per = 3)
        val p = MashupPlan.of(a, c, MashupLength.REEL)!!
        assertTrue(p.layered.not())
        val r = MashupRender(p, Made(44_100, tone(200.0)) { 0f }, Made(44_100, tone(330.0)) { 0f }, 1f, 1f)
        val out = ArrayList<Float>()
        while (true) { val x = r.next() ?: break; for (i in 0 until x.size / 2) out += x[i * 2] }
        // How much of [hz] is sounding for a tenth of a second from [from] (s).
        fun level(hz: Double, from: Double): Double {
            val s = (from * 44_100).toInt(); val n = 4410
            var re = 0.0; var im = 0.0
            for (i in 0 until n) { val x = out[s + i]; re += x * cos(2 * PI * hz * i / 44_100); im += x * sin(2 * PI * hz * i / 44_100) }
            return hypot(re, im) / n * 2
        }
        val boundary = p.blocks.first().seconds
        // Just before the hand-over both songs are sounding: the first on its way out, the second already coming in.
        assertTrue("second coming in ${level(330.0, boundary - 0.2)}", level(330.0, boundary - 0.2) > 0.08)
        assertTrue("first going out ${level(200.0, boundary - 0.2)}", level(200.0, boundary - 0.2) in 0.01..0.22)
        // And after it, only the second is left, at its full level.
        assertTrue("second full ${level(330.0, boundary + 0.6)}", level(330.0, boundary + 0.6) > 0.2)
        assertTrue("first gone ${level(200.0, boundary + 0.6)}", level(200.0, boundary + 0.6) < 0.02)
    }

    @Test fun `nothing is ever louder than full level`() {
        assertTrue(MashupRender.soft(5f) <= 1f && MashupRender.soft(-5f) >= -1f)
        assertEquals(0.5f, MashupRender.soft(0.5f), 0f)
    }

    /** Three to ten songs: every one is heard, near the length asked for, out of bars that are there. */
    @Test fun `up to ten songs go hand in hand`() {
        for (n in 3..MashupPlan.MOST_SONGS) for (l in MashupLength.entries) {
            val songs = List(n) { song(88.0 + it * 1.2) }
            val p = MashupPlan.of(songs, l)!!
            assertEquals("$n songs, $l", (0 until n).toSet(), p.blocks.filter { it.part == Part.FIRST }.map { it.a }.toSet())
            assertTrue("$n songs, $l: ${p.seconds} s", p.seconds in l.seconds * 0.5..maxOf(l.seconds * 1.5, n * 14.0))
            for (b in p.blocks) {
                assertTrue("$b", p.songs[b.a].grid.runs(b.first, b.bars))
                if (b.part == Part.SECOND_OVER_FIRST) assertTrue("$b", p.songs[b.b].grid.runs(b.second, b.bars) && b.a != b.b)
            }
            if (l != MashupLength.REEL) assertTrue("their voices go over one another", p.layered && p.blocks.count { it.part == Part.SECOND_OVER_FIRST } >= n - 1)
            // No jump in speed while a song goes on; a clean cut to another one brings that one's own.
            p.blocks.zipWithNext { a, b -> if (a.a == b.a || b.a == a.b && a.part == Part.SECOND_OVER_FIRST) assertTrue("$a then $b", abs(a.barSec / b.barSec - 1) < 0.035) }
        }
        assertNull(MashupPlan.of(List(11) { song(90.0) }, MashupLength.SONG))
        assertNull(MashupPlan.of(listOf(song(90.0)), MashupLength.SONG))
    }

    @Test fun `songs of any speed can be in one, those too far apart taking turns`() {
        val p = MashupPlan.of(listOf(song(70.0), song(100.0), song(128.0), song(101.0)), MashupLength.SONG)!!
        assertEquals(setOf(0, 1, 2, 3), p.blocks.filter { it.part == Part.FIRST }.map { it.a }.toSet())
        assertTrue(p.blocks.none { it.part == Part.SECOND_OVER_FIRST && setOf(it.a, it.b) == setOf(1, 2) })
    }

    @Test fun `three songs come out as long as planned, each in its place`() {
        val songs = List(3) { song(90.0 + it) }
        val p = MashupPlan.of(songs, MashupLength.REEL)!!
        val hz = listOf(200.0, 500.0, 1100.0)
        val r = MashupRender(p, hz.map { h -> Made(44_100, tone(h)) { 0f } }, List(3) { 1f })
        val out = ArrayList<Float>(); while (true) { val x = r.next() ?: break; for (i in x.indices step 2) out += x[i] }
        assertEquals(p.seconds, out.size / 44_100.0, 0.01)
        var t = 0.0
        for (b in p.blocks) {
            if (b.part == Part.FIRST) {
                val from = ((t + b.seconds * 0.45) * 44_100).toInt()
                val power = hz.map { h -> var c = 0.0; var s = 0.0; for (i in 0 until 8_820) { val w = 2 * PI * h * i / 44_100; c += out[from + i] * cos(w); s += out[from + i] * sin(w) }; c * c + s * s }
                assertEquals("at $t s of $b: $power", b.a, power.indices.maxBy { power[it] })
            }
            t += b.seconds
        }
    }

    @Test fun `a plan is made of the songs' own singing`() = assertNotNull(MashupPlan.of(song(60.0), song(61.0), MashupLength.REEL))

    @Test fun `beats fall together inside the bars too, in songs that lean and hang back`() {
        // Every bar pushes on and then waits: its ends are even, its beats aren't.
        fun leaning(bpm: Double, by: Double): BarGrid {
            val bar = 240 / bpm
            val b = List(64 * 4 + 1) { i -> 0.4 + (i / 4 + i % 4 / 4.0 + by * sin(PI * (i % 4) / 4.0)) * bar }
            val from = com.aurix.studio.playback.BeatMap(FloatArray(b.size) { (b[it] * 1000).toFloat() }, FloatArray(b.size) { 1f }, 0, true)
            return BarGrid.of(from)!!
        }
        val a = leaning(90.0, 0.03); val c = leaning(92.0, -0.03)
        assertTrue(a.sure)
        val voice = song(90.0).voice; val energy = song(90.0).energy
        val p = MashupPlan.of(MashupSong(a, voice, energy, null, null), MashupSong(c, voice, energy, null, null), MashupLength.REEL)!!
        assertTrue(p.layered)
        fun ticks(g: BarGrid) = { t: Double ->
            val bar = g.barAt(t - 0.05); val k = (0 until g.steps).last { it == 0 || g.beat(bar, it) <= t }
            val d = t - g.beat(bar, k); if (d in 0.0..0.03) (0.6 * exp(-d * 150) * sin(2 * PI * 1500 * d)).toFloat() else 0f
        }
        val r = MashupRender(p, Made(44_100, ticks(a)) { 0f }, Made(44_100, ticks(c)) { 0f }, 1f, 1f)
        val out = FloatArray((r.frames + 8192).toInt()); var n = 0
        while (true) { val x = r.next() ?: break; for (i in 0 until x.size / 2) out[n++] = x[i * 2] }
        // Every beat of the mashup, evenly spaced whichever song it's from.
        val step = p.blocks.first().barSec / 4
        val beats = (4 until ((p.seconds - 6) / step).toInt()).map { it * step }
        val off = beats.count { t -> val at = (t * 44_100).toInt(); val hit = (at - 4000 until at + 4000).firstOrNull { abs(out[it]) > 0.08f }; hit == null || abs(hit - at) > 44_100 * 0.02 }
        assertTrue("$off of ${beats.size} beats are off", off <= beats.size / 20)
    }
}
