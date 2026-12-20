package com.aurix.studio.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** The beats as they're found ([BeatTracker], [BeatClock]) and as two songs are kept on them ([BeatSynchronizer]). */
class BeatSyncTest {
    /** Beats (s) at [bpm], which may change along the song. */
    private fun beats(seconds: Double = 240.0, from: Double = 0.5, bpm: (Double) -> Double) = ArrayList<Double>().apply { var t = from; while (t < seconds) { add(t); t += 60 / bpm(t) } }
    private fun map(beats: List<Double>, trust: Float = 1f, bar: Int = 0, bars: Boolean = true) = BeatMap(FloatArray(beats.size) { (beats[it] * 1000).toFloat() }, FloatArray(beats.size) { trust }, bar, bars)
    private fun clock(trust: Float = 1f, bars: Boolean = true, bpm: (Double) -> Double) = BeatClock.of(map(beats(bpm = bpm), trust, bars = bars), null)!!

    // ---- The beats found in a song's sound.

    private val rate = 11_025
    /** Kick, snare, hats, chords and a tune on [beats]. */
    private fun sound(beats: List<Double>): FloatArray {
        val r = Random(7)
        val n = ((beats.last() + 2) * rate).toInt()
        val x = FloatArray(n)
        fun add(t: Double, len: Double, f: (Double) -> Double) { val i = (t * rate).toInt(); for (k in 0 until (len * rate).toInt()) if (i + k in 0 until n) x[i + k] += f(k.toDouble() / rate).toFloat() }
        beats.forEachIndexed { b, t ->
            val p = if (b + 1 < beats.size) beats[b + 1] - t else 0.6
            if (b % 2 == 0) add(t, 0.25) { s -> (if (b % 4 == 0) 0.6 else 0.4) * sin(2 * PI * (55 * s + 2 * (1 - exp(-s * 30)))) * exp(-s * 10) } else add(t, 0.15) { s -> 0.22 * (r.nextDouble() * 2 - 1) * exp(-s * 25) }
            add(t + p / 2, 0.04) { s -> 0.06 * (r.nextDouble() * 2 - 1) * exp(-s * 90) }
            val f = 220 * 2.0.pow(listOf(0, 5, 7, 3)[b / 4 % 4] / 12.0)
            if (b % 4 == 0) add(t, p * 4) { s -> 0.08 * (sin(2 * PI * f * s) + sin(2 * PI * f * 1.5 * s)) * minOf(1.0, s * 20) }
            val v = f * 2 * listOf(1.0, 1.12, 1.26, 1.5)[r.nextInt(4)]
            add(t, p * 0.9) { s -> 0.16 * (1..4).sumOf { h -> sin(2 * PI * v * h * s) / h } * minOf(1.0, s * 25) }
        }
        return x
    }
    private fun hear(x: FloatArray): Pair<Tempo, BeatMap?> {
        val bands = VideoSync.bandFeatures(x, rate)
        val frame = rate / 100 * 1000.0 / rate; val offset = VideoSync.WINDOW / 2 * 1000.0 / rate
        val t = Tempo.analyze(bands, frame, offset)!!
        return t to BeatTracker.track(bands, frame, offset, t)
    }
    /** How far the beats of [c] are from the real ones in the middle of the song (ms), smallest first. */
    private fun misses(c: BeatClock, real: List<Double>) = real.filter { it in 40.0..200.0 }.map { abs(c.timeOf(Math.round(c.beatAt(it * 1000)).toDouble()) - it * 1000) }.sorted()

    @Test fun `every beat of a song played by hand is found, where one tempo is a quarter beat out`() {
        val real = beats { 88 * (1 + 0.025 * sin(it / 17)) }
        val (tempo, map) = hear(sound(real))
        val heard = misses(BeatClock.of(map, tempo)!!, real)
        assertTrue("median ${heard[heard.size / 2]}", heard[heard.size / 2] < 15)
        assertTrue("95 % ${heard[(heard.size * 0.95).toInt()]}", heard[(heard.size * 0.95).toInt()] < 25)
        // What it was before, and what's wrong with it.
        val one = BeatClock.of(null, tempo)
        if (one != null) { val was = misses(one, real); assertTrue("one tempo: ${was[was.size / 2]}", was[was.size / 2] > 60) }
    }

    @Test fun `a song that speeds up, and one that loses half a beat, are followed`() {
        for (real in listOf(beats { 84 + 6 * it / 240 }, ArrayList(beats(100.0) { 96.0 }).also { b -> b += beats(240.0, b.last() + 0.95) { 96.0 } })) {
            val (tempo, map) = hear(sound(real))
            val m = misses(BeatClock.of(map, tempo)!!, real)
            assertTrue("median ${m[m.size / 2]}, 95 % ${m[(m.size * 0.95).toInt()]}", m[m.size / 2] < 15 && m[(m.size * 0.95).toInt()] < 25)
        }
    }

    @Test fun `a sound with no beat isn't trusted`() {
        val r = Random(3)
        val x = FloatArray(rate * 120) { i -> (0.2 * sin(2 * PI * 220 * i / rate) + (r.nextDouble() - 0.5) * 0.05).toFloat() }
        val bands = VideoSync.bandFeatures(x, rate)
        val t = Tempo(100.0, 5.0, 0, 118_000, 300, 117_000)
        val m = BeatTracker.track(bands, 10.0, 0.0, t)
        assertTrue("${m?.trust?.average()}", m == null || m.trust.average() < BeatClock.TRUSTED)
    }

    // ---- The clock.

    @Test fun `beats and moments turn into each other, between beats and past both ends`() {
        val c = clock { 100 + 5 * sin(it / 10) }
        for (ms in listOf(-900.0, 500.0, 12_345.0, 99_999.0, 245_000.0)) assertEquals(ms, c.timeOf(c.beatAt(ms)), 0.01)
        assertEquals(600.0, clock { 100.0 }.periodAt(60_000.0), 0.1)
    }

    @Test fun `a map is kept in a few bytes a beat without drifting`() {
        val real = beats(600.0) { 97.3 + sin(it / 9) }
        val m = map(real, 0.8f, 2)
        val back = BeatMap.decode(m.encode())!!
        assertTrue(real.indices.all { abs(back.timesMs[it] - real[it] * 1000) < 0.2 })
        assertEquals(2, back.barOffset)
        assertEquals(0.8f, back.trust[5], 0.01f)
        assertNull(BeatMap.decode(byteArrayOf(9, 9)))
    }

    @Test fun `without beats there's one tempo, or nothing`() {
        assertNull(BeatClock.of(null, null))
        assertNull(BeatClock.of(null, Tempo(100.0, 1.0, 0, 200_000, 500, 199_000)))
        val c = BeatClock.of(null, Tempo(100.05, 6.0, 300, 200_000, 500, 199_700))!!
        assertFalse(c.heard)
        assertEquals(600.0, c.periodAt(100_000.0), 0.01)
        // Ends that don't belong to one count: not to be lined up on in the middle.
        assertTrue(BeatClock.of(null, Tempo(100.0, 6.0, 300, 200_000, 500, 199_400 + 250))!!.trustAt(100_000.0) < BeatClock.TRUSTED + 0.2f)
    }

    @Test fun `bars are counted from the beat they start on`() {
        val b = beats { 120.0 }
        val c = BeatClock.of(map(b, bar = 3), null)!!
        assertEquals(b[3] * 1000, c.barAt(b[5] * 1000), 0.5)
        assertEquals(b[7] * 1000, c.barAt(b[6] * 1000, near = true), 0.5)
        assertTrue(c.barAt(0.0, near = true) >= b[0] * 1000 - 1)
    }

    // ---- Two songs kept together: both players simulated, with the delay and the jitter theirs have.

    private class Blend(val a: BeatClock, val b: BeatClock, aboutA: Double, aboutB: Double, lateMs: Double = 0.0, val delayMs: Int = 400, val jitter: Double = 4.0, pipeMs: Double = BeatSynchronizer.PIPE_MS) {
        // On a bar of each, as [DjMoves] plans it.
        private val fromA = a.barAt(aboutA); private val fromB = b.barAt(aboutB, near = true)
        val sync = BeatSynchronizer(a, b, fromA, fromB, pipeMs)
        var pa = fromA; var pb = fromB - lateMs
        val errors = ArrayList<Double>(); val speeds = ArrayList<Double>(); var jumps = 0; val steps = ArrayList<BeatSynchronizer.Step>()
        private val r = Random(5)

        /** [seconds] of it, a look every half second; what's asked for is heard [delayMs] later. */
        fun run(seconds: Double, jumpFor: Double = 0.0, earlyFor: Double = 0.0): Blend {
            var speed = sync.tick(pa, pb).speed
            val coming = ArrayDeque<Pair<Int, Double>>()
            for (ms in 0 until (seconds * 1000).toInt()) {
                while (coming.isNotEmpty() && coming.first().first <= ms) speed = coming.removeFirst().second
                pa += 1.0; pb += speed
                if (ms % 100 == 0) errors += sync.errorMs(pa, pb)
                if (ms % 500 == 499) {
                    val s = sync.tick(pa + r.nextDouble(-jitter, jitter), pb + r.nextDouble(-jitter, jitter), mayJump = ms < jumpFor * 1000, early = ms < earlyFor * 1000)
                    steps += s; speeds += s.speed
                    if (s.jumpTo != null) { pb = s.jumpTo!!; jumps++ }
                    coming += ms + delayMs to s.speed
                }
            }
            return this
        }
        fun worstAfter(seconds: Double) = errors.drop((seconds * 10).toInt()).maxOf { abs(it) }
    }

    @Test fun `two steady songs at different speeds stay together`() {
        val x = Blend(clock { 96.0 }, clock { 100.0 }, 60_000.0, 70_100.0).run(10.0)
        assertEquals(0.96, x.speeds.last(), 0.005)
        assertTrue("${x.worstAfter(0.0)}", x.worstAfter(0.0) < 12)
    }

    @Test fun `a song that comes in late catches up without being heard to`() {
        for (late in listOf(40.0, -40.0)) {
            val x = Blend(clock { 96.0 }, clock { 100.0 }, 60_500.0, 70_100.0, lateMs = late).run(10.0)
            assertTrue("$late: ${x.worstAfter(6.0)}", x.worstAfter(6.0) < 14)
            assertTrue(x.steps.all { abs(it.trim) <= BeatSynchronizer.MOST_TRIM + 1e-9 })
            assertTrue("no step bigger than allowed", x.steps.map { it.trim }.zipWithNext { p, q -> abs(q - p) }.all { it <= BeatSynchronizer.MOST_STEP + 1e-9 })
        }
        val far = Blend(clock { 96.0 }, clock { 100.0 }, 60_500.0, 70_100.0, lateMs = 200.0).run(10.0, jumpFor = 2.0)
        assertEquals(1, far.jumps)
        assertTrue("${far.worstAfter(3.0)}", far.worstAfter(3.0) < 14)
    }

    /** Seen on a device: the next song 100 ms late, and four seconds until it was right. */
    @Test fun `a late start is put right while the song is still coming in`() {
        for (late in listOf(100.0, -100.0)) {
            val slow = Blend(clock { 96.0 }, clock { 100.0 }, 60_500.0, 70_100.0, lateMs = late).run(10.0)
            val x = Blend(clock { 96.0 }, clock { 100.0 }, 60_500.0, 70_100.0, lateMs = late).run(10.0, earlyFor = 3.5)
            assertTrue("${slow.worstAfter(3.0)}", slow.worstAfter(3.0) > 35)
            assertTrue("$late: ${x.worstAfter(3.0)}", x.worstAfter(3.0) < 25)
            assertTrue("and not past it: ${x.worstAfter(5.0)}", x.worstAfter(5.0) < 14)
            assertTrue(x.steps.all { abs(it.trim) <= BeatSynchronizer.EARLY_TRIM + 1e-9 })
            assertTrue("gentle again once it's up", x.steps.drop(8).all { abs(it.trim) <= BeatSynchronizer.MOST_TRIM + 1e-9 })
        }
    }

    /**
     * Seen on a device: a change of speed was heard 1.1 s after it was asked for, not 0.3 as was taken for granted, so a song
     * 100 ms ahead was pushed to 70 ms behind and back. However long it takes, it must not be pushed past the beat.
     */
    @Test fun `however late the player answers the song is not pushed past the beat`() {
        for (delay in listOf(150, 400, 700, 1_000, 1_200)) for (late in listOf(100.0, -100.0)) {
            val x = Blend(clock { 100.0 }, clock { 98.0 }, 60_500.0, 70_100.0, lateMs = late, delayMs = delay).run(10.0, earlyFor = 3.5)
            val past = x.errors.maxOf { it * Math.signum(late) }
            assertTrue("answering after $delay ms, $late ms late: pushed $past ms past", past < 26)
            assertTrue("$delay, $late: ${x.worstAfter(3.5)} after 3.5 s", x.worstAfter(3.5) < 32)
            assertTrue("$delay, $late: ${x.worstAfter(6.0)} after 6 s", x.worstAfter(6.0) < 16)
        }
    }

    @Test fun `songs that wander are followed, both of them, in opposite directions`() {
        val x = Blend(clock { 88 * (1 + 0.02 * sin(it / 7)) }, clock { 91 * (1 - 0.02 * sin(it / 6)) }, 60_000.0, 70_000.0).run(12.0)
        assertTrue("${x.worstAfter(1.0)}", x.worstAfter(1.0) < 25)
        // At one speed throughout, as it was, they come apart.
        val a = clock { 88 * (1 + 0.02 * sin(it / 7)) }; val b = clock { 91 * (1 - 0.02 * sin(it / 6)) }
        val fromA = a.barAt(60_000.0); val fromB = b.barAt(70_000.0, near = true)
        val s = BeatSynchronizer(a, b, fromA, fromB)
        assertTrue((0..12_000 step 100).maxOf { abs(s.errorMs(fromA + it, fromB + it * 88 / 91.0)) } > 35)
    }

    @Test fun `a long blend ends as close as it began`() {
        val x = Blend(clock { 96.02 }, clock { 99.97 }, 20_000.0, 20_000.0).run(180.0)
        assertTrue("start ${x.errors.take(200).maxOf { abs(it) }}, end ${x.errors.takeLast(200).maxOf { abs(it) }}", x.errors.takeLast(200).maxOf { abs(it) } < 14)
        assertTrue("${x.worstAfter(0.0)}", x.worstAfter(0.0) < 16)
    }

    @Test fun `half and double speed are the same beat`() {
        for ((bpm, per) in listOf(170.0 to 2.0, 42.5 to 0.5, 86.0 to 1.0)) {
            val x = Blend(clock { 85.0 }, clock { bpm }, 60_000.0, 60_000.0).run(10.0)
            assertEquals(per, x.sync.perBeat, 0.0)
            assertTrue("$bpm: ${x.speeds.last()}", abs(x.speeds.last() - 1) < 0.02)
            assertTrue("$bpm: ${x.worstAfter(3.0)}", x.worstAfter(3.0) < 16)
        }
    }

    @Test fun `unclear beats aren't steered by`() {
        val x = Blend(clock { 96.0 }, clock(trust = 0.2f) { 100.0 }, 60_000.0, 70_100.0, lateMs = 50.0).run(6.0, jumpFor = 6.0)
        assertTrue(x.steps.none { it.steered })
        assertEquals(0, x.jumps)
        assertTrue(x.speeds.all { it == x.speeds.first() })
    }

    @Test fun `one wild reading is let pass, two are believed`() {
        val s = BeatSynchronizer(clock { 100.0 }, clock { 100.0 }, 60_500.0, 60_500.0)
        s.tick(61_000.0, 61_000.0)
        assertEquals(0.0, s.tick(61_500.0, 61_600.0).trim, 0.0)
        assertEquals(0.0, s.tick(62_000.0, 62_000.0).trim, 0.0)
        s.tick(62_500.0, 62_600.0)
        assertTrue(s.tick(63_000.0, 63_100.0).trim < 0)
    }

    @Test fun `songs too far apart are never stretched past the limit`() {
        val s = BeatSynchronizer(clock { 80.0 }, clock { 110.0 }, 60_000.0, 60_000.0)
        assertTrue(abs(s.tick(60_000.0, 60_000.0).speed - 1) <= BeatSynchronizer.MOST_STRETCH + BeatSynchronizer.MOST_TRIM + 0.01)
        assertNotNull(s)
    }

    @Test fun `the outgoing song's own speed counts`() = assertEquals(1.2, BeatSynchronizer(clock { 100.0 }, clock { 100.0 }, 500.0, 500.0).tick(500.0, 500.0, leaderSpeed = 1.2).speed, 0.005)

    // ---- Bars, not only beats (docs/dj-skills/ALGORITHMS.md §3).

    @Test fun `a song a whole beat out is put on the bar line while it's still coming in`() {
        for (late in listOf(600.0, -600.0, 1_200.0)) {
            val x = Blend(clock { 100.0 }, clock { 100.0 }, 60_500.0, 70_100.0, lateMs = late).run(10.0, jumpFor = 2.0)
            assertEquals("$late", 1, x.jumps)
            val bar = x.sync.barErrorMs(x.pa, x.pb)!!
            assertTrue("$late ms late: ${bar} ms off the bar line", abs(bar) < 14)
        }
    }

    @Test fun `a song a whole beat out is left there where bars aren't sure`() {
        val x = Blend(clock { 100.0 }, clock(bars = false) { 100.0 }, 60_500.0, 70_100.0, lateMs = 600.0).run(10.0, jumpFor = 2.0)
        assertEquals(0, x.jumps)
        assertNull(x.sync.barErrorMs(x.pa, x.pb))
        assertTrue("${x.worstAfter(0.0)}", x.worstAfter(0.0) < 14)
    }

    @Test fun `once a song is heard it isn't jumped to the bar line`() {
        val x = Blend(clock { 100.0 }, clock { 100.0 }, 60_500.0, 70_100.0, lateMs = 600.0).run(10.0)
        assertEquals(0, x.jumps)
    }

    @Test fun `a beat's place in its bar is counted from the bar's first beat`() {
        val b = beats { 120.0 }
        val c = BeatClock.of(map(b, bar = 1), null)!!
        assertEquals(0.0, c.beatInBar(b[1] * 1000), 1e-6)
        assertEquals(3.5, c.beatInBar((b[4] + b[5]) * 500), 1e-6)
        assertEquals(3.0, c.beatInBar(b[0] * 1000), 1e-6)
    }

    // ---- How long this phone takes to play a change of speed (ALGORITHMS.md §2).

    @Test fun `a blend tells how late a change of speed was heard`() {
        for (delay in listOf(300, 700, 1_500)) for (late in listOf(100.0, -100.0)) {
            val x = Blend(clock { 100.0 }, clock { 98.0 }, 60_500.0, 70_100.0, lateMs = late, delayMs = delay).run(12.0, earlyFor = 3.5)
            val found = x.sync.heardAfterMs()
            assertNotNull("$delay, $late", found)
            assertEquals("answering after $delay ms, $late ms late", delay.toDouble(), found!!, 160.0)
        }
    }

    @Test fun `a blend with nothing to close tells nothing`() {
        val x = Blend(clock { 100.0 }, clock { 100.0 }, 60_000.0, 60_000.0, jitter = 0.5).run(12.0)
        assertNull(x.sync.heardAfterMs())
    }

    @Test fun `a phone that answers sooner is steered by its own delay, and not pushed past the beat`() {
        for (delay in listOf(200, 400)) for (late in listOf(100.0, -100.0)) {
            val usual = Blend(clock { 100.0 }, clock { 98.0 }, 60_500.0, 70_100.0, lateMs = late, delayMs = delay).run(10.0, earlyFor = 3.5)
            val own = Blend(clock { 100.0 }, clock { 98.0 }, 60_500.0, 70_100.0, lateMs = late, delayMs = delay, pipeMs = delay + 100.0).run(10.0, earlyFor = 3.5)
            val past = own.errors.maxOf { it * Math.signum(late) }
            assertTrue("$delay, $late: pushed $past ms past", past < 26)
            assertTrue("$delay, $late: ${own.worstAfter(3.0)} vs ${usual.worstAfter(3.0)}", own.worstAfter(3.0) <= usual.worstAfter(3.0) + 2)
            assertTrue("$delay, $late: ${own.worstAfter(6.0)}", own.worstAfter(6.0) < 16)
        }
    }

    @Test fun `what's learned is kept, and only a few blends' worth counts`() {
        val kept = HashMap<String, List<Long>>()
        val store = object : LagStore { override fun read(name: String) = kept[name].orEmpty(); override fun write(name: String, ms: List<Long>) { kept[name] = ms } }
        val lag = SpeedLag(store)
        assertEquals(BeatSynchronizer.PIPE_MS, lag.ms, 0.0)
        lag.read(400.0)
        assertEquals("one blend says little", BeatSynchronizer.PIPE_MS, lag.ms, 0.0)
        lag.read(420.0); lag.read(380.0); lag.read(null); lag.read(9_000.0)
        assertEquals(500.0, lag.ms, 0.0)
        assertEquals(500.0, SpeedLag(store).ms, 0.0)
        repeat(10) { lag.read(900.0) }
        assertEquals(SpeedLag.KEPT, kept["speed"]!!.size)
        assertEquals(1_000.0, lag.ms, 0.0)
    }

    // ---- The tempos DJ sets are played at (mixr's rule: 90, 128 and 150+), and a pair 6 % apart.

    @Test fun `blends hold at 90, 128 and 150 BPM, and between songs 6 percent apart`() {
        for (bpm in listOf(90.0, 128.0, 150.0, 172.0)) for (apart in listOf(1.0, 1.06, 1 / 1.06)) for (late in listOf(0.0, 60.0, -60.0)) {
            val x = Blend(clock { bpm }, clock { bpm * apart }, 60_500.0, 70_100.0, lateMs = late).run(10.0, earlyFor = 3.5)
            assertTrue("$bpm BPM, $apart apart, $late late: ${x.worstAfter(4.0)}", x.worstAfter(4.0) < 16)
            assertTrue("$bpm: ${x.steps.maxOf { abs(it.speed - 1) }}", x.steps.all { abs(it.speed - 1) <= BeatSynchronizer.MOST_STRETCH + BeatSynchronizer.EARLY_TRIM + 1e-9 })
        }
    }
}
