package com.aurix.studio.playback.mashup

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Where a song's bars start, so two songs can be laid over each other bar by bar. [starts] (seconds) has one more entry
 * than there are bars: the last one is where the last bar ends.
 *
 * @property beatsPerBar how many beats the song counts to (4 for most film songs, 3 or 6 for a swaying one).
 * @property sure the bars agree with each other well enough to lay another song's voice over them.
 */
class BarGrid(val starts: DoubleArray, val beatsPerBar: Int, val sure: Boolean) {
    val count: Int get() = (starts.size - 1).coerceAtLeast(0)

    /** The usual length of a bar (s). */
    val barSec: Double = if (count == 0) 0.0 else DoubleArray(count) { starts[it + 1] - starts[it] }.sorted()[count / 2]

    /** A bar of the usual length: one cut short (a break, a missed beat) would sound rushed when stretched. */
    fun regular(bar: Int): Boolean = bar in 0 until count && abs(starts[bar + 1] - starts[bar] - barSec) <= barSec * 0.12

    /** [bars] bars from [bar] on are all there and all regular. */
    fun runs(bar: Int, bars: Int): Boolean = bar >= 0 && bar + bars <= count && (bar until bar + bars).all(::regular)

    /** The bar [sec] falls in, or the nearest one. */
    fun barAt(sec: Double): Int = starts.indexOfLast { it <= sec + 0.05 }.coerceIn(0, (count - 1).coerceAtLeast(0))

    /** Two bars counted as one, for a song written at half the other's speed. */
    fun doubled(): BarGrid = BarGrid(DoubleArray(count / 2 + 1) { starts[it * 2] }, beatsPerBar, sure)

    companion object {
        private const val MIN_BARS = 12

        /** Bars from the beats and bar starts a song was heard to have (s, in order), or null when there are too few. */
        fun of(beats: List<Double>, downbeats: List<Double>): BarGrid? {
            if (beats.size < MIN_BARS * 2 || downbeats.size < 4) return null
            val b = filled(beats)
            val at = downbeats.map { d -> nearest(b, d) }.distinct()
            // How many beats there usually are from one bar's start to the next.
            val per = at.zipWithNext { x, y -> y - x }.filter { it in 2..7 }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: return null
            val heard = at.toSet()
            val first = at.firstOrNull { it + per in heard } ?: return null
            val marks = ArrayList<Int>()
            var i = first
            while (i - per >= 0) i -= per
            while (i < b.size) {
                marks += i
                // The song's count moved (a half bar, a break): follow it when the new count holds for another bar.
                val next = i + per
                val moved = if (next in heard || i < first) null else (i + 1 until next).firstOrNull { it in heard && it + per in heard }
                i = moved ?: next
            }
            if (marks.size <= MIN_BARS) return null
            val grid = BarGrid(DoubleArray(marks.size) { b[marks[it]] }, per, true)
            val agree = at.count { it in marks.toSet() }.toDouble() / at.size
            val steady = (0 until grid.count).count(grid::regular).toDouble() / grid.count
            return BarGrid(grid.starts, per, agree >= 0.6 && steady >= 0.7)
        }

        /** Bars counted from a steady tempo alone: evenly long, but which beat each starts on is a guess. */
        fun even(bpm: Double, firstBeatSec: Double, endSec: Double): BarGrid? {
            if (bpm <= 0) return null
            val bar = 4 * 60.0 / bpm
            val n = ((endSec - firstBeatSec) / bar).toInt()
            return if (n < MIN_BARS) null else BarGrid(DoubleArray(n + 1) { firstBeatSec + it * bar }, 4, false)
        }

        /** [beats] with the ones that weren't heard put in, where a gap is two to eight beats long. */
        internal fun filled(beats: List<Double>): List<Double> {
            val usual = beats.zipWithNext { x, y -> y - x }.sorted().let { it[it.size / 2] }
            val out = ArrayList<Double>(beats.size)
            beats.zipWithNext { x, y ->
                out += x
                val n = ((y - x) / usual).roundToInt()
                if (n in 2..8) for (k in 1 until n) out += x + (y - x) * k / n
            }
            out += beats.last()
            return out
        }

        private fun nearest(b: List<Double>, t: Double): Int {
            val i = b.binarySearch(t).let { if (it >= 0) it else -it - 1 }
            return when {
                i == 0 -> 0
                i == b.size -> b.size - 1
                t - b[i - 1] < b[i] - t -> i - 1
                else -> i
            }
        }
    }
}
