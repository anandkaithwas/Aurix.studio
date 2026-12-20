package com.aurix.studio.playback

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.roundToLong

/**
 * How the AI DJ goes from one song's excerpt into the next one's ([DjSegment]), as pure functions. Both are in full swing
 * there, voices and all, so a plain crossfade is two songs at once. Instead:
 *  - tempos that can be matched, keys that agree: the basses trade places on a bar line, beat on beat ([Move.BASS_SWAP]);
 *  - matched, but the keys clash or aren't known: the ending song is swept thin as the next opens up ([Move.FILTER_OUT]);
 *  - not matched: the ending song's last beat echoes away and the next starts clean on its own beat ([Move.ECHO_OUT]);
 *  - no clear beat: a short sweep, so neither the two beats nor the two voices fight for long.
 */
object DjMoves {
    /** How far a song's speed may be moved to meet the other's: a little more than a plain crossfade's 6 %. */
    const val MAX_STRETCH = 0.08
    /** The longest the two are heard together. */
    internal const val LONGEST_MS = 10_500L
    internal const val NO_BEAT_MS = 4_500L
    private const val BAR = 4
    /** A song that dies away by itself is left as it starts to, at most this long before its end. */
    private const val MOST_FADE_MS = 12_000L

    /**
     * A song's beats at any point of it. Its tempo is measured a hair off, which is a whole beat's drift over a few
     * minutes: the beats found at both ends of the song say exactly how long one is, and are what's counted from.
     */
    class Beats(t: Tempo) {
        private val first = t.firstBeatMs.toDouble()
        val periodMs: Double = run {
            val span = t.outroBeatMs - t.firstBeatMs
            val n = Math.round(span / t.periodMs)
            val fitted = if (n > 0) span.toDouble() / n else t.periodMs
            // Further out than the measuring can be: the ends don't belong to one steady count.
            if (n >= 32 && abs(fitted / t.periodMs - 1) <= 0.004) fitted else t.periodMs
        }

        /** The bar line at or before [ms]. */
        fun barAtOrBefore(ms: Double): Double = first + floor((ms - first) / (BAR * periodMs) + 1e-6) * BAR * periodMs
        /** The bar line nearest [ms], never before the song's first. */
        fun barNear(ms: Double): Double = (first + Math.round((ms - first) / (BAR * periodMs)) * BAR * periodMs).coerceAtLeast(first)
    }

    /** The next song's speed that puts its beats on the ending song's, octave-free; null when they're too far apart. */
    fun ratio(a: Beats, b: Beats): Double? {
        val beat = listOf(b.periodMs, b.periodMs / 2, b.periodMs * 2).minBy { abs(ln(it / a.periodMs)) }
        return (beat / a.periodMs).takeIf { abs(it - 1) <= MAX_STRETCH }
    }

    /**
     * The move from [ending], left at its excerpt's end [from] (null: it plays to its end), into [next], taken up at its
     * excerpt's start [into] (null: from its start). [last]: the moves before, oldest first; an echo doesn't come three
     * times running. Null when there's no room for one.
     */
    fun place(ending: MixSide, from: DjSegment?, next: MixSide, into: DjSegment?, last: List<Move> = emptyList()): MovePlace? {
        val dur = ending.durationMs.takeIf { it > 0 } ?: return null
        val a = ending.tempo
        val b = next.tempo
        val end = from?.endMs?.coerceAtMost(dur) ?: run {
            val music = a?.lastSoundMs?.takeIf { it in dur / 2..dur } ?: dur
            music - (a?.fadeOutMs ?: 0L).coerceIn(0L, MOST_FADE_MS)
        }
        val ab = a?.takeIf { it.steady }?.let(::Beats)
        val bb = b?.takeIf { it.steady }?.let(::Beats)
        // Where the next song is taken up: a bar line of its own, or as near as is known.
        val at = into?.startMs ?: (b?.firstSoundMs ?: 0L).coerceIn(0, 10_000)
        val inMs = (if (bb != null) bb.barNear(at.toDouble()) else at.toDouble()).roundToLong().coerceAtLeast(0)

        val r = if (ab != null && bb != null) ratio(ab, bb) else null
        if (ab != null && r != null) {
            // Four bars, or two of a slow song's: long enough to hear the hand-over, too short to hear two songs.
            val beats = if (4 * BAR * ab.periodMs <= LONGEST_MS) 4 * BAR else 2 * BAR
            val len = beats * ab.periodMs
            val start = ab.barAtOrBefore(end - len)
            val clash = MixMoves.clash(ending.key, next.key)
            val move = if (clash != null && clash < 0.5) Move.BASS_SWAP else Move.FILTER_OUT
            return fits(MovePlace(move, start.roundToLong(), inMs, len.roundToLong(), r.toFloat(), ab.periodMs, (start + len / 2).roundToLong()), from, next)
        }
        if (ab != null && !(last.size >= 2 && last.takeLast(2).all { it == Move.ECHO_OUT })) {
            val beat = ab.periodMs
            val len = MixMoves.ECHO_BEATS * beat
            var catch = ab.barAtOrBefore(end.toDouble())
            while (catch + len > dur) catch -= BAR * beat
            return fits(MovePlace(Move.ECHO_OUT, catch.roundToLong(), inMs, len.roundToLong(), 1f, beat, catch.roundToLong()), from, next)
        }
        val start = end - NO_BEAT_MS
        return fits(MovePlace(Move.FILTER_OUT, start, inMs, NO_BEAT_MS, 1f, 0.0, start + NO_BEAT_MS / 2), from, next)
    }

    private fun fits(p: MovePlace, from: DjSegment?, next: MixSide): MovePlace? =
        p.takeIf { it.startMs > (from?.startMs ?: 0L) + 10_000 && (next.durationMs <= 0 || it.inMs + 3 * it.lengthMs <= next.durationMs) }
}
