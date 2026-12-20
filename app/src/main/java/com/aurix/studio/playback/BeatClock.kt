package com.aurix.studio.playback

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * A song's beats as they were heard, one by one ([BeatTracker]): a hand-played song speeds up and slows down, and one
 * tempo for all of it is soon a half beat out. [timesMs] are the beats in order; [trust] is how clearly each was heard
 * (0–1, over the few bars round it); [barOffset] is which of the first four beats starts a bar, with [barsSure] saying
 * whether that was heard or is only a guess.
 */
class BeatMap(val timesMs: FloatArray, val trust: FloatArray, val barOffset: Int, val barsSure: Boolean) {
    val count: Int get() = timesMs.size

    /** Small enough to keep one for every song: the first beat, then the steps between beats in tenths of a millisecond. */
    fun encode(): ByteArray {
        val out = java.nio.ByteBuffer.allocate(10 + count * 3)
        out.put(VERSION).put(barOffset.toByte()).put(if (barsSure) 1 else 0).putShort(count.toShort()).putFloat(timesMs.firstOrNull() ?: 0f).put(0)
        var at = (timesMs.firstOrNull() ?: 0f).toDouble()
        for (i in 0 until count) {
            // Each step from where the last ones really lead, so rounding never adds up.
            val step = ((timesMs[i] - at) * 10).roundToInt().coerceIn(0, 65_535)
            at += step / 10.0
            out.putShort(step.toShort()).put((trust[i].coerceIn(0f, 1f) * 255).roundToInt().toByte())
        }
        return out.array()
    }

    companion object {
        const val VERSION: Byte = 1

        fun decode(bytes: ByteArray): BeatMap? = runCatching {
            val b = java.nio.ByteBuffer.wrap(bytes)
            if (b.get() != VERSION) return null
            val offset = b.get().toInt(); val sure = b.get().toInt() == 1
            val n = b.getShort().toInt() and 0xFFFF
            var at = b.getFloat().toDouble(); b.get()
            val times = FloatArray(n); val trust = FloatArray(n)
            for (i in 0 until n) { at += (b.getShort().toInt() and 0xFFFF) / 10.0; times[i] = at.toFloat(); trust[i] = (b.get().toInt() and 0xFF) / 255f }
            BeatMap(times, trust, offset, sure)
        }.getOrNull()
    }
}

/**
 * Tells the beat at any moment of a song, and the moment of any beat: beats are counted from 0, with what lies between two
 * of them as a fraction ([beatAt] 12.5 is half way from beat 12 to 13). From the beats as heard ([BeatMap]) where there are
 * some; else from one steady tempo ([Tempo]), which says so by its low [trustAt] away from the song's two ends.
 */
class BeatClock private constructor(private val times: DoubleArray, private val trust: FloatArray, private val bar: Int, val barsSure: Boolean, /** The beats were heard one by one. */ val heard: Boolean) {
    /** The beat count at [ms]; past either end it goes on at the speed found there. */
    fun beatAt(ms: Double): Double {
        val i = segment(ms)
        return i + (ms - times[i]) / (times[i + 1] - times[i])
    }

    fun timeOf(beat: Double): Double {
        val i = floor(beat).toInt().coerceIn(0, times.size - 2)
        return times[i] + (beat - i) * (times[i + 1] - times[i])
    }

    /** How long a beat lasts round [ms] (ms): over the eight beats there, so one early hit doesn't count as a change of speed. */
    fun periodAt(ms: Double): Double {
        val b = floor(beatAt(ms)).toInt()
        val from = (b - 4).coerceIn(0, (times.size - 9).coerceAtLeast(0))
        val to = minOf(from + 8, times.size - 1)
        return (times[to] - times[from]) / (to - from)
    }

    fun bpmAt(ms: Double): Double = 60_000 / periodAt(ms)

    /** How far the beats round [ms] can be gone by, 0–1. */
    fun trustAt(ms: Double): Float {
        if (ms < times.first() - 2_000 || ms > times.last() + 2_000) return trust[if (ms < times.first()) 0 else trust.size - 1] / 2
        return trust[segment(ms)]
    }

    /** The least [trustAt] from [from] to [to]. */
    fun trustOver(from: Double, to: Double): Float {
        var t = minOf(trustAt(from), trustAt(to))
        for (i in segment(from)..segment(to)) t = minOf(t, trust[i])
        return t
    }

    /** Where [ms] is in its bar, in beats: 0 on the bar line, up to [BAR] (counted from the bar's first beat). */
    fun beatInBar(ms: Double): Double = (beatAt(ms) - bar).mod(BAR.toDouble())

    /** The bar line at or before [ms]; nearest it with [near], never before the song's first beat. */
    fun barAt(ms: Double, near: Boolean = false): Double {
        val bars = (beatAt(ms) - bar) / BAR
        val n = if (near) Math.round(bars).toDouble() else floor(bars + 1e-6)
        var beat = bar + n * BAR
        while (near && timeOf(beat) < times.first() - 1) beat += BAR
        return timeOf(beat)
    }

    private fun segment(ms: Double): Int {
        val i = times.binarySearch(ms).let { if (it >= 0) it else -it - 2 }
        return i.coerceIn(0, times.size - 2)
    }

    companion object {
        const val BAR = 4
        /** Beats must be this clear to be matched beat on beat. */
        const val TRUSTED = 0.35f

        fun of(map: BeatMap?, tempo: Tempo?): BeatClock? {
            if (map != null && map.count >= 16) return BeatClock(DoubleArray(map.count) { map.timesMs[it].toDouble() }, map.trust, map.barOffset, map.barsSure, true)
            return if (tempo != null && tempo.steady) steady(tempo) else null
        }

        /**
         * One beat after another at [t]'s tempo. Measured a hair off, that's a whole beat's drift over a few minutes: the
         * beats found at both ends of the song say exactly how long one is, when they can belong to one count.
         */
        private fun steady(t: Tempo): BeatClock {
            val span = t.outroBeatMs - t.firstBeatMs
            val n = Math.round(span / t.periodMs).toInt()
            val fitted = if (n > 0) span.toDouble() / n else t.periodMs
            val one = n >= 32 && abs(fitted / t.periodMs - 1) <= 0.004
            val period = if (one) fitted else t.periodMs
            val beats = maxOf(n, 16) + 1
            // Nobody has heard the middle of the song: it's only as good as the song is steady.
            return BeatClock(DoubleArray(beats) { t.firstBeatMs + it * period }, FloatArray(beats) { if (one) 0.5f else 0.3f }, 0, false, false)
        }
    }
}
