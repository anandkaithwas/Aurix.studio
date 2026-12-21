package com.aurix.studio.playback.mashup

import com.aurix.studio.playback.MusicKey
import kotlin.math.abs
import kotlin.math.sqrt

/** How long a mashup is wanted. */
enum class MashupLength(val seconds: Int) { REEL(70), SONG(240), LONG(510) }

/**
 * One of the two songs as the plan sees it: its bars, and for each bar how much singing there is in it ([voice], 0..1)
 * and how loud it is ([energy], 0..1). [hookSec] is its best part, where that's known.
 */
class MashupSong(val grid: BarGrid, val voice: FloatArray, val energy: FloatArray, val hookSec: Double?, val key: MusicKey?) {
    /** This song with two bars counted as one. */
    fun doubled(): MashupSong {
        fun pairs(x: FloatArray) = FloatArray(x.size / 2) { (x[it * 2] + x[it * 2 + 1]) / 2 }
        return MashupSong(grid.doubled(), pairs(voice), pairs(energy), hookSec, key)
    }
}

/** What's heard in a part of the mashup. */
enum class Part { FIRST, SECOND, SECOND_OVER_FIRST, FIRST_OVER_SECOND }

/**
 * [bars] bars of the mashup: the first song from its bar [first], the second from its bar [second] (-1: it isn't in this
 * part), each bar lasting [barSec].
 */
data class MashupBlock(val part: Part, val first: Int, val second: Int, val bars: Int, val barSec: Double) {
    val seconds: Double get() = bars * barSec
}

/**
 * What to play when. [layered] says whether one song's voice goes over the other's music; songs that count differently
 * or are too far apart in speed take turns instead. [firstUp] and [secondUp] are how far each song's key is moved
 * (semitones).
 */
class MashupPlan(val songs: Pair<MashupSong, MashupSong>, val blocks: List<MashupBlock>, val layered: Boolean, val firstUp: Int, val secondUp: Int) {
    val seconds: Double get() = blocks.sumOf { it.seconds }

    /** Where each bar of the mashup starts (s), for cutting pictures on. */
    fun barStarts(): DoubleArray {
        val out = ArrayList<Double>()
        var t = 0.0
        for (b in blocks) { for (i in 0 until b.bars) out += t + i * b.barSec; t += b.seconds }
        out += t
        return out.toDoubleArray()
    }

    companion object {
        /** The most either song's speed is changed to meet the other (both meet half way). */
        internal const val MOST_STRETCH = 0.10

        /** A plan for [a] and [b], or null when neither has enough regular bars to cut on. */
        fun of(a: MashupSong, b: MashupSong, length: MashupLength): MashupPlan? {
            var x = a
            var y = b
            if (x.grid.count == 0 || y.grid.count == 0) return null
            // One written at half the other's speed: two of its bars make one of the other's.
            if (y.grid.barSec / x.grid.barSec < 1 / sqrt(2.0)) y = y.doubled() else if (y.grid.barSec / x.grid.barSec > sqrt(2.0)) x = x.doubled()
            val meet = sqrt(x.grid.barSec * y.grid.barSec)
            val stretch = maxOf(meet / x.grid.barSec, x.grid.barSec / meet) - 1
            val layered = x.grid.sure && y.grid.sure && x.grid.beatsPerBar == y.grid.beatsPerBar && stretch <= MOST_STRETCH
            val phrase = if (maxOf(x.grid.barSec, y.grid.barSec) <= 2.7) 8 else 4
            val sx = sections(x, phrase)
            val sy = sections(y, phrase)
            if (sx.isEmpty() || sy.isEmpty()) return null
            val (ux, uy) = if (layered) keys(x.key, y.key) else 0 to 0
            val blocks = if (layered) weave(x, y, sx, sy, phrase, meet, length) else turns(x, y, sx, sy, phrase, length)
            return MashupPlan(x to y, blocks, layered, ux, uy)
        }

        /**
         * Where the singing starts in [s], as bars to begin a part of [phrase] bars at, in the order they come: places
         * where a voice comes in after a breath, spread through the song, the best part among them.
         */
        internal fun sections(s: MashupSong, phrase: Int): List<Int> {
            val n = s.grid.count
            val hook = s.hookSec?.let(s.grid::barAt)
            fun score(i: Int): Double {
                val v = (i until i + phrase).map { s.voice[it].toDouble() }.average()
                val e = (i until i + phrase).map { s.energy[it].toDouble() }.average()
                val onset = (s.voice[i] - (if (i > 0) s.voice[i - 1] else 0f)).toDouble().coerceAtLeast(0.0)
                val fourths = hook != null && Math.floorMod(i - hook, 4) == 0
                return v + 0.5 * onset + 0.25 * e + (if (fourths) 0.15 else 0.0) + (if (i == hook) 0.4 else 0.0)
            }
            val places = (0..n - phrase).filter { s.grid.runs(it, phrase) }
            val loudest = places.maxOfOrNull { i -> (i until i + phrase).map { s.voice[it] }.average() } ?: return emptyList()
            val sung = places.filter { i -> (i until i + phrase).map { s.voice[it] }.average() >= loudest * 0.4 }
            val picked = ArrayList<Int>()
            for (i in sung.sortedByDescending(::score)) {
                if (picked.size == 6) break
                if (picked.none { abs(it - i) < phrase }) picked += i
            }
            return picked.sorted()
        }

        /** The section the best part is in (or the fullest one, when that isn't known). */
        private fun hookOf(s: MashupSong, sections: List<Int>, phrase: Int): Int {
            s.hookSec?.let { h -> val bar = s.grid.barAt(h); sections.minByOrNull { abs(it - bar) }?.takeIf { abs(it - bar) <= phrase }?.let { return it } }
            return sections.maxBy { i -> (i until i + phrase).sumOf { (s.energy[it] + s.voice[it]).toDouble() } }
        }

        /**
         * One song, the other's voice over its music, the other song, the first one's voice over that, and round again
         * with the next lines; the best parts come last.
         */
        private fun weave(x: MashupSong, y: MashupSong, sx: List<Int>, sy: List<Int>, p: Int, bar: Double, length: MashupLength): List<MashupBlock> {
            val out = ArrayList<MashupBlock>()
            val hx = hookOf(x, sx, p)
            val hy = hookOf(y, sy, p)
            fun onward(s: MashupSong, from: Int, bars: Int, hook: Int) = if (s.grid.runs(from, bars)) from else hook
            /** A round from [a] and [b]: each song on its own for [own] bars. The last line of the first song is [last]. */
            fun round(a: Int, b: Int, last: Int, own: Int, lead: Int = 0) {
                val ownA = if (x.grid.runs(a, own)) own else p
                out += MashupBlock(Part.FIRST, a - lead, -1, ownA + lead, bar)
                out += MashupBlock(Part.SECOND_OVER_FIRST, onward(x, a + ownA, p, hx), b, p, bar)
                // The second song takes over with its next lines, not the ones just sung.
                val go = onward(y, b + p, p, hy)
                val ownB = if (y.grid.runs(go, own)) own else p
                out += MashupBlock(Part.SECOND, -1, go, ownB, bar)
                out += MashupBlock(Part.FIRST_OVER_SECOND, last, onward(y, go + ownB, p, hy), p, bar)
            }
            if (length == MashupLength.REEL) {
                round(hx, hy, hx, p)
                return out
            }
            var i = 0
            while (true) {
                val a = sx[i % sx.size]
                val lead = if (i == 0) (p / 2).takeIf { x.grid.runs(a - it, it) } ?: 0 else 0
                round(a, sy[i % sy.size], sx[(i + 1) % sx.size], p * 2, lead)
                i++
                val more = out.sumOf { it.seconds } / i
                if (out.sumOf { it.seconds } + more * 0.75 > length.seconds) break
            }
            // The first song's best part to end on.
            out += MashupBlock(Part.FIRST, hx, -1, if (x.grid.runs(hx, p * 2)) p * 2 else p, bar)
            return out
        }

        /**
         * The songs take turns at their own speed, as a medley goes: the first song's sung sections in their own order
         * (its story, not its highlights shuffled — the way the album mashups this is modelled on run), then the
         * second's, then the first's best part to end on. Each hand-over overlaps in the rendering (see MashupRender).
         */
        private fun turns(x: MashupSong, y: MashupSong, sx: List<Int>, sy: List<Int>, p: Int, length: MashupLength): List<MashupBlock> {
            val out = ArrayList<MashupBlock>()
            fun add(first: Boolean, at: Int) {
                val s = if (first) x else y
                val bars = if (length != MashupLength.REEL && s.grid.runs(at, p * 2)) p * 2 else p
                out += MashupBlock(if (first) Part.FIRST else Part.SECOND, if (first) at else -1, if (first) -1 else at, bars, s.grid.barSec)
            }
            if (length == MashupLength.REEL) {
                val hx = hookOf(x, sx, p); val hy = hookOf(y, sy, p)
                add(true, hx); add(false, hy)
                return out
            }
            fun journey(first: Boolean, sections: List<Int>, until: Double) {
                for (at in sections) {
                    val s = if (first) x else y
                    val bars = if (s.grid.runs(at, p * 2)) p * 2 else p
                    if (out.sumOf { it.seconds } + bars * s.grid.barSec > until) break
                    add(first, at)
                }
            }
            journey(true, sx, length.seconds * 0.42)
            if (out.none { it.part == Part.FIRST }) add(true, hookOf(x, sx, p))
            val before = out.size
            journey(false, sy, length.seconds * 0.88)
            if (out.size == before) add(false, hookOf(y, sy, p))
            // The first song's best part to end on, as in a weave.
            val hx = hookOf(x, sx, p)
            out += MashupBlock(Part.FIRST, hx, -1, if (x.grid.runs(hx, p * 2)) p * 2 else p, x.grid.barSec)
            return out
        }

        /**
         * How far to move each song's key (at most two semitones each) so their notes agree: the least movement that gets
         * there, shared between them. A key that isn't clear leaves both as they are.
         */
        internal fun keys(a: MusicKey?, b: MusicKey?): Pair<Int, Int> {
            if (a == null || b == null || !a.sure || !b.sure) return 0 to 0
            return (-2..2).flatMap { x -> (-2..2).map { x to it } }
                .minBy { (x, y) -> MusicKey.clash(a.shifted(x), b.shifted(y)) * 10 + (abs(x) + abs(y)) * 0.5 + maxOf(abs(x), abs(y)) * 0.1 }
        }
    }
}
