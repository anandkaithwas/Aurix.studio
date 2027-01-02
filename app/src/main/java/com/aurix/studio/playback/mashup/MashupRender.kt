package com.aurix.studio.playback.mashup

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Plays a [MashupPlan] into samples (stereo, [RATE]): each song runs through its own parts, its music and its voice each
 * turned up or down as the plan says. A new part's music is in by its first beat; a voice comes in a beat early, for the
 * words before the bar, and trails a beat into the next part.
 */
class MashupRender(private val plan: MashupPlan, sources: List<StemSource>, gains: List<Float>, private val options: MashupOptions = MashupOptions()) {
    constructor(plan: MashupPlan, first: StemSource, second: StemSource, firstGain: Float, secondGain: Float) : this(plan, listOf(first, second), listOf(firstGain, secondGain))

    /** How loud a song's music and voice are from [at] (s) on. */
    private class Level(val at: Double, val music: Float, val voice: Float)

    /** A moment where a level actually changes (entries stand a step apart with the same levels between changes). */
    private class Change(val at: Double, val wasMusic: Float, val goesMusic: Float, val wasVoice: Float, val goesVoice: Float)

    /**
     * A stretch of the mashup in which a song plays straight on. [bar] is its bar length: a hand-over overlaps for a
     * bar, the way the mashups this is modelled on blend — the incoming song is already sounding under the outgoing
     * one's last bar, instead of starting when it stops.
     */
    private inner class Run(val from: Double, val to: Double, val beat: Double, val bar: Double, val levels: List<Level>, src: StemSource, up: Int, val gain: Float, at: (Double) -> Double) {
        private val begin = (from - bar).coerceAtLeast(0.0)
        private val sound = Stretch(src, begin, up, RATE, at)
        val firstFrame = (begin * RATE).toLong()
        val lastFrame = ((to + beat) * RATE).toLong()

        fun add(start: Long, frames: Int, out: FloatArray) {
            val a = maxOf(start, firstFrame)
            val b = minOf(start + frames, lastFrame)
            if (b <= a) return
            val n = (b - a).toInt()
            sound.next(n, mix, voice)
            val o = (a - start).toInt()
            for (i in 0 until n) {
                val t = (a + i).toDouble() / RATE
                val m = level(t, true) * gain
                val v = level(t, false) * gain
                for (ch in 0..1) {
                    val s = voice[i * 2 + ch]
                    out[(o + i) * 2 + ch] += (mix[i * 2 + ch] - s) * m + s * v
                }
            }
        }

        private var now = 0

        private val changes: List<Change> = levels.indices.filter { it > 0 && (levels[it].music != levels[it - 1].music || levels[it].voice != levels[it - 1].voice) }
            .map { Change(levels[it].at, levels[it - 1].music, levels[it].music, levels[it - 1].voice, levels[it].voice) }
        private var changeIdx = 0

        /**
         * How loud (music or voice) at [t]. Fades are worked out from the change itself: [levels] has an entry every
         * step (a fraction of a beat) but a level only changes at a part's edge, so reading "what went before" off the
         * entry next to the current one gives the new level while its fade is still running — the fade is skipped and
         * the change lands as a cut. A rise (and a music fall) fades in over the beat before its moment, a voice fall
         * over the beat after it; a run's start fades in from silence over the beat before it.
         */
        private fun level(t: Double, music: Boolean): Float {
            while (now + 1 < levels.size && levels[now + 1].at <= t) now++
            fun value(l: Level) = if (music) l.music else l.voice
            fun between(was: Float, goes: Float, x: Double) = (was * cos(x * PI / 2) + goes * sin(x * PI / 2)).toFloat()
            while (changeIdx < changes.size && changes[changeIdx].at <= t) changeIdx++
            // The next change, early: music over the bar before it (either way), a voice only when it is coming in,
            // over the beat before it.
            changes.getOrNull(changeIdx)?.let { nxt ->
                val was = if (music) nxt.wasMusic else nxt.wasVoice
                val goes = if (music) nxt.goesMusic else nxt.goesVoice
                val lead = if (music) bar else beat
                if (t >= nxt.at - lead && (music || goes > was)) {
                    val end = if (music) nxt.at else nxt.at - beat / 2
                    return between(was, goes, ((t - (nxt.at - lead)) / (end - (nxt.at - lead))).coerceIn(0.0, 1.0))
                }
            }
            val cur = value(levels[now])
            if (now == 0) {
                val at = levels[0].at
                if (at > 0 && cur > 0f && t < at) {
                    val lead = if (music) bar else beat
                    val end = if (music) at else at - beat / 2
                    return between(0f, cur, ((t - (at - lead)) / (end - (at - lead))).coerceIn(0.0, 1.0))
                }
                return cur
            }
            // The change just passed: a voice coming out fades over the beat after its moment.
            if (!music && changeIdx > 0) {
                val ch = changes[changeIdx - 1]
                if (ch.goesVoice < ch.wasVoice && t < ch.at + beat) return between(ch.wasVoice, ch.goesVoice, ((t - ch.at) / beat).coerceIn(0.0, 1.0))
            }
            return cur
        }
    }

    private val mix = FloatArray(CHUNK * 2)
    private val voice = FloatArray(CHUNK * 2)
    private val runs: List<Run> = sources.indices.flatMap { runs(it, sources[it], plan.ups[it], gains[it]) }

    /** How long the mashup is, in frames. */
    val frames: Long = (plan.seconds * RATE).toLong()
    private val fadeFrom = frames - (plan.blocks.last().let { it.barSec * minOf(2, it.bars) } * RATE).toLong()
    private var at = 0L

    /** The next piece (stereo, at most [CHUNK] frames), or null at the end. */
    fun next(): FloatArray? {
        val n = minOf(CHUNK.toLong(), frames - at).toInt()
        if (n <= 0) return null
        val out = FloatArray(n * 2)
        for (r in runs) r.add(at, n, out)
        for (i in 0 until n) {
            val left = if (at + i < fadeFrom) 1f else ((frames - at - i).toFloat() / (frames - fadeFrom)).let { it * it }
            for (ch in 0..1) out[i * 2 + ch] = soft(out[i * 2 + ch] * left)
        }
        at += n
        return out
    }

    private fun runs(song: Int, src: StemSource, up: Int, gain: Float): List<Run> {
        val grid = plan.songs[song].grid
        val out = ArrayList<Run>()
        val marks = ArrayList<Double>()   // mashup seconds of each bar of this run …
        val bars = ArrayList<Double>()    // … and the song's own
        val levels = ArrayList<Level>()
        var next = -1
        var t = 0.0
        var beat = 0.5
        var bar = 2.0
        fun close() {
            if (marks.isEmpty()) return
            val m = marks.toDoubleArray(); val s = bars.toDoubleArray()
            levels += Level(m.last(), 0f, 0f)
            out += Run(m.first(), m.last(), beat, bar, levels.toList(), src, up, gain) { x -> along(m, s, x) }
            marks.clear(); bars.clear(); levels.clear()
        }
        for (b in plan.blocks) {
            val isFirst = b.a == song && b.first >= 0
            val from = if (isFirst) b.first else if (b.b == song) b.second else -1
            if (from < 0) { close(); next = -1 } else {
                if (from != next) { close() } else { marks.removeAt(marks.lastIndex); bars.removeAt(bars.lastIndex) }
                beat = b.barSec / grid.beatsPerBar
                bar = b.barSec
                // Beat by beat, not only bar by bar: both songs' beats fall together inside the bars too.
                val steps = grid.steps
                for (i in 0 until b.bars) for (k in 0 until steps) { marks += t + (i + k.toDouble() / steps) * b.barSec; bars += grid.beat(from + i, k) }
                marks += t + b.bars * b.barSec; bars += grid.starts[from + b.bars]
                val (music, voice) = when (b.part) {
                    Part.FIRST, Part.SECOND -> 1f to 1f
                    Part.SECOND_OVER_FIRST -> if (isFirst) UNDER * options.music to 0f else 0f to OVER * options.voice
                    Part.FIRST_OVER_SECOND -> if (isFirst) 0f to OVER * options.voice else UNDER * options.music to 0f
                }
                levels += Level(t, music, voice)
                next = from + b.bars
            }
            t += b.seconds
        }
        close()
        return out
    }

    companion object {
        const val RATE = 44_100
        const val CHUNK = 8_192
        /** The other song's music under a voice, and the voice over it. */
        private const val UNDER = 0.8f
        private const val OVER = 1.15f

        /** Where [x] is on the line through ([m], [s]), carried on straight past both ends. */
        internal fun along(m: DoubleArray, s: DoubleArray, x: Double): Double {
            val i = (m.binarySearch(x).let { if (it >= 0) it else -it - 2 }).coerceIn(0, m.size - 2)
            return s[i] + (x - m[i]) / (m[i + 1] - m[i]) * (s[i + 1] - s[i])
        }

        /** Peaks are rounded off rather than cut. */
        internal fun soft(x: Float): Float = when {
            x > 0.8f -> 0.8f + 0.2f * tanh((x - 0.8f) / 0.2f)
            x < -0.8f -> -0.8f + 0.2f * tanh((x + 0.8f) / 0.2f)
            else -> x
        }
    }
}
