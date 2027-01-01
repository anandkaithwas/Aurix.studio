package com.aurix.studio.playback

import kotlin.math.floor
import kotlin.math.sqrt

/**
 * Where a song's musical lines begin. Music counts in sixteens (four bars), and what changes, changes there: the singer
 * comes in, the drums drop out. The beats say where a beat is but not which of them starts a line, so that's heard from the
 * song's shape: of the four bars a line could start on, it's the one where the song's energy and bass turn the most.
 * [sure]: it stood out. Where it didn't, lines are counted from the song's first bar, and nothing is moved for their sake.
 */
class PhraseMap private constructor(private val clock: BeatClock, private val first: Int, val sure: Boolean) {
    /** How far into its line the song is at [ms], in beats: 0 up to [BEATS]. */
    fun beatIn(ms: Double): Double = (clock.beatAt(ms) - first).mod(BEATS.toDouble())

    /** The start of the line [ms] is in; with [near], of whichever line starts nearest. */
    fun startAt(ms: Double, near: Boolean = false): Double {
        val lines = (clock.beatAt(ms) - first) / BEATS
        return clock.timeOf(first + BEATS * if (near) Math.rint(lines) else floor(lines + 1e-6))
    }

    /** The first line that starts at [ms] or later. */
    fun nextFrom(ms: Double): Double = startAt(ms).let { if (it >= ms - 1) it else clock.timeOf(clock.beatAt(it) + BEATS) }

    companion object {
        const val BEATS = MixMoves.PHRASE_BEATS
        private const val BAR = BeatClock.BAR
        /** The best of the four has to have this share of all the turning there is (a quarter each: none stands out). */
        private const val STANDS_OUT = 0.42
        /** And this much of it at all (mean square of the change). */
        private const val LEAST = 0.002
        /** Seconds looked at on either side. */
        private const val SIDE = 3

        fun of(clock: BeatClock?, shape: SongShape?): PhraseMap? {
            if (clock == null) return null
            val from = clock.firstBar
            val last = (shape?.seconds ?: 0) * 1000.0
            if (shape == null || last < 60_000) return PhraseMap(clock, from, false)
            val turn = DoubleArray(BEATS / BAR) { i ->
                var sum = 0.0; var n = 0
                var beat = from + i * BAR
                while (true) {
                    val at = clock.timeOf(beat.toDouble())
                    if (at > last - SIDE * 1000) break
                    if (at >= SIDE * 1000) { sum += turned(shape, Math.round(at / 1000).toInt()); n++ }
                    beat += BEATS
                }
                if (n == 0) 0.0 else sum / n
            }
            val best = turn.indices.maxBy { turn[it] }
            val sure = clock.heard && turn[best] >= LEAST && turn[best] >= STANDS_OUT * turn.sum()
            return PhraseMap(clock, if (sure) from + best * BAR else from, sure)
        }

        /** How much the song changes at second [s]: what comes after against what came before. */
        private fun turned(shape: SongShape, s: Int): Double {
            fun mean(x: FloatArray, a: Int, b: Int): Double { var v = 0.0; for (i in a until b) v += sqrt(x[i.coerceIn(0, x.size - 1)].toDouble()); return v / (b - a) }
            val e = mean(shape.energy, s, s + SIDE) - mean(shape.energy, s - SIDE, s)
            val b = mean(shape.bass, s, s + SIDE) - mean(shape.bass, s - SIDE, s)
            return e * e + b * b
        }
    }
}
