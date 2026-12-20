package com.aurix.studio.playback

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Finds every beat of a song, however its speed wanders, from the same band energies its tempo is read from
 * ([VideoSync.bandFeatures]). Two passes of the best path through the song: first how fast it goes, every second of it
 * (from how its onsets repeat over the ten seconds around), then the beats themselves, each where an onset is and about
 * a beat after the last. A beat nobody plays is carried over at the speed around it.
 */
object BeatTracker {
    private const val STEP_S = 1.0
    private const val LOOK_S = 10.0
    /** How far the speed may wander from the song's usual one. */
    private const val WANDER = 0.14
    /** How much an uneven step costs against a clear onset. */
    private const val EVEN = 260.0

    fun track(bands: Array<FloatArray>, frameMs: Double, offsetMs: Double, tempo: Tempo): BeatMap? {
        val n = bands.firstOrNull()?.size ?: return null
        val fps = 1000 / frameMs
        val first = ((tempo.firstSoundMs - offsetMs) / frameMs).toInt().coerceIn(0, n - 1)
        val last = ((tempo.lastSoundMs - offsetMs) / frameMs).toInt().coerceIn(first, n - 1)
        val usual = tempo.periodMs / frameMs
        if (last - first < 24 * usual) return null
        val on = onsets(bands, (fps * 3).toInt())
        val speed = speeds(on, first, last, usual, fps)
        fun period(t: Int): Double = along(speed, (t - first) / (STEP_S * fps))

        // The best run of beats ending at each frame.
        val score = DoubleArray(n)
        val from = IntArray(n) { -1 }
        val shortest = (usual * 0.6).toInt()
        // The cost of a step depends only on its ratio to the speed there: worked out once per frame's speed.
        for (t in first..last) {
            val p = period(t)
            var best = 0.0
            var at = -1
            for (gap in maxOf(shortest, (p * 0.75).toInt())..(p * 1.35).toInt()) {
                val b = t - gap
                if (b < first) break
                val off = ln(gap / p)
                val s = score[b] - EVEN * off * off
                if (s > best) { best = s; at = b }
            }
            score[t] = on[t] + best
            from[t] = at
        }
        var t = ((last - (2 * usual).toInt()).coerceAtLeast(first)..last).maxBy { score[it] }
        val found = ArrayList<Int>()
        while (t >= 0) { found += t; t = from[t] }
        found.reverse()
        if (found.size < 24) return null

        // To a part of a frame: the onset's own peak, then evened over the beats around (a hit is never placed to the millisecond).
        val raw = DoubleArray(found.size) { i ->
            val k = found[i]
            if (k in 1 until n - 1) { val a = on[k - 1]; val b = on[k]; val c = on[k + 1]; val d = a - 2 * b + c; k + (if (d < -1e-6) (0.5 * (a - c) / d).coerceIn(-0.5, 0.5) else 0.0) } else k.toDouble()
        }
        val even = evened(raw, usual)
        val trust = trust(on, even, raw, usual)
        val (bar, sure) = bars(bands, even)
        return BeatMap(FloatArray(even.size) { (even[it] * frameMs + offsetMs).toFloat() }, trust, bar, sure)
    }

    /** Rises in the bands' energy less what's usual around, as loud against their own few seconds in a quiet song as in a loud one. */
    private fun onsets(bands: Array<FloatArray>, around: Int): DoubleArray {
        val n = bands[0].size
        val flux = DoubleArray(n)
        for (t in 1 until n) { var s = 0.0; for (b in bands) { val d = b[t] - b[t - 1]; if (d > 0) s += d }; flux[t] = s }
        fun mean(x: DoubleArray, half: Int): DoubleArray {
            val sum = DoubleArray(n + 1); for (i in 0 until n) sum[i + 1] = sum[i] + x[i]
            return DoubleArray(n) { i -> val lo = max(0, i - half); val hi = min(n, i + half + 1); (sum[hi] - sum[lo]) / (hi - lo) }
        }
        val local = mean(flux, 20)
        val up = DoubleArray(n) { max(0.0, flux[it] - local[it]) }
        val size = mean(DoubleArray(n) { up[it] * up[it] }, around)
        return DoubleArray(n) { i ->
            // A hit counts over its neighbours too: a drummer isn't exact to ten milliseconds.
            val s = up[i] + 0.5 * ((if (i > 0) up[i - 1] else 0.0) + (if (i < n - 1) up[i + 1] else 0.0))
            min(6.0, s / (sqrt(size[i]) + 1e-3))
        }
    }

    /** The length of a beat (frames) at every [STEP_S] of the song: the smoothest way through what the onsets say. */
    private fun speeds(on: DoubleArray, first: Int, last: Int, usual: Double, fps: Double): DoubleArray {
        val count = ((last - first) / (STEP_S * fps)).toInt() + 1
        val options = 57
        val lag = DoubleArray(options) { usual * exp(ln(1 + WANDER) * (2.0 * it / (options - 1) - 1)) }
        val half = (LOOK_S / 2 * fps).toInt()
        val fit = Array(count) { k ->
            val mid = first + (k * STEP_S * fps).toInt()
            val a = max(first, mid - half); val b = min(last, mid + half)
            val x = DoubleArray(options) { o ->
                // One, two and four beats on: four tell nearly equal speeds apart.
                var s = 0.0
                for ((m, w) in MULTIPLES) {
                    val l = lag[o] * m
                    val i = l.toInt(); val f = l - i
                    var sum = 0.0; var c = 0
                    var t = a
                    while (t + i + 1 <= b) { sum += on[t] * (on[t + i] * (1 - f) + on[t + i + 1] * f); t++; c++ }
                    if (c > 0) s += w * sum / c
                }
                s
            }
            val top = x.max().coerceAtLeast(1e-9); val low = x.min()
            DoubleArray(options) { (x[it] - low) / (top - low + 0.05 * top) }
        }
        val best = Array(count) { DoubleArray(options) }
        val back = Array(count) { IntArray(options) }
        for (k in 0 until count) for (o in 0 until options) {
            if (k == 0) { best[k][o] = fit[k][o]; continue }
            var top = -1e9; var at = o
            for (p in max(0, o - 6)..min(options - 1, o + 6)) { val s = best[k - 1][p] - 0.03 * (o - p) * (o - p); if (s > top) { top = s; at = p } }
            best[k][o] = fit[k][o] + top; back[k][o] = at
        }
        val path = IntArray(count); path[count - 1] = best[count - 1].indices.maxBy { best[count - 1][it] }
        for (k in count - 1 downTo 1) path[k - 1] = back[k][path[k]]
        return DoubleArray(count) { k -> (max(0, k - 2)..min(count - 1, k + 2)).map { lag[path[it]] }.average() }
    }

    private val MULTIPLES = listOf(1 to 1.0, 2 to 0.8, 4 to 0.8)

    private fun along(x: DoubleArray, at: Double): Double {
        val i = at.toInt().coerceIn(0, x.size - 1); val j = min(i + 1, x.size - 1)
        return x[i] + (x[j] - x[i]) * (at - i).coerceIn(0.0, 1.0)
    }

    /** Each beat put on the line through the four on either side, where they make one: not across a break in the song. */
    internal fun evened(x: DoubleArray, usual: Double): DoubleArray {
        val most = usual * 0.12
        return DoubleArray(x.size) { i ->
            var lo = i; while (lo > 0 && i - lo < 4 && abs((x[lo] - x[lo - 1]) - (x[min(i + 1, x.size - 1)] - x[max(i - 1, 0)]) / (min(i + 1, x.size - 1) - max(i - 1, 0))) < most) lo--
            var hi = i; while (hi < x.size - 1 && hi - i < 4 && abs((x[hi + 1] - x[hi]) - (x[min(i + 1, x.size - 1)] - x[max(i - 1, 0)]) / (min(i + 1, x.size - 1) - max(i - 1, 0))) < most) hi++
            if (hi - lo < 4) return@DoubleArray x[i]
            val n = hi - lo + 1
            val mk = (lo..hi).average(); var mx = 0.0; for (k in lo..hi) mx += x[k]; mx /= n
            var num = 0.0; var den = 0.0
            for (k in lo..hi) { num += (k - mk) * (x[k] - mx); den += (k - mk) * (k - mk) }
            mx + num / den * (i - mk)
        }
    }

    /** How clear the beats are round each one: onsets on them rather than between, and evenly placed. */
    private fun trust(on: DoubleArray, beats: DoubleArray, raw: DoubleArray, usual: Double): FloatArray {
        fun at(t: Double): Double { val i = t.roundToInt(); return if (i in 1 until on.size - 1) maxOf(on[i - 1], on[i], on[i + 1]) else 0.0 }
        val hit = DoubleArray(beats.size) { at(beats[it]) }
        // Away from the beat and its half: where a song's own off-beat doesn't count against it.
        val miss = DoubleArray(beats.size) { i -> val p = if (i + 1 < beats.size) beats[i + 1] - beats[i] else usual; (at(beats[i] + p * 0.27) + at(beats[i] + p * 0.73)) / 2 }
        return FloatArray(beats.size) { i ->
            val a = max(0, i - 8); val b = min(beats.size - 1, i + 8)
            var h = 0.0; var m = 0.0; var off = 0.0
            for (k in a..b) { h += hit[k]; m += miss[k]; off += abs(raw[k] - beats[k]) }
            val clear = ((h - m) / (h + m + 1e-6)).coerceIn(0.0, 1.0)
            val placed = (1 - off / (b - a + 1) / (0.06 * usual)).coerceIn(0.0, 1.0)
            (clear * 1.4 * (0.4 + 0.6 * placed)).coerceIn(0.0, 1.0).toFloat()
        }
    }

    /** Which beat in four the low drum and the chords change on. */
    private fun bars(bands: Array<FloatArray>, beats: DoubleArray): Pair<Int, Boolean> {
        val n = bands[0].size
        val sum = DoubleArray(4); val count = IntArray(4)
        beats.forEachIndexed { i, b ->
            val t = b.roundToInt()
            if (t !in 3 until n - 4) return@forEachIndexed
            var s = 0.0
            for (k in 0 until min(3, bands.size)) s += max(0f, maxOf(bands[k][t], bands[k][t + 1], bands[k][t + 2]) - minOf(bands[k][t - 1], bands[k][t - 2], bands[k][t - 3]))
            sum[i % 4] += s; count[i % 4]++
        }
        val x = DoubleArray(4) { sum[it] / count[it].coerceAtLeast(1) }
        val top = x.indices.maxBy { x[it] }
        val next = x.filterIndexed { i, _ -> i != top }.max()
        return if (x[top] > next * 1.04) top to true else 0 to false
    }
}
