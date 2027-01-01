package com.aurix.studio.playback

import kotlin.math.abs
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
    /** A song is heard at least this long before it's left. */
    internal const val LEAST_PLAYED_MS = 10_000L
    /** A line isn't gone back further than this for (beats): the song would be left too soon. */
    private const val LINE_BACK = 12.0
    private const val BAR = 4
    /** A song that dies away by itself is left as it starts to, at most this long before its end. */
    private const val MOST_FADE_MS = 12_000L

    /** The next song's speed that puts its beats on the ending song's, octave-free; null when they're too far apart. */
    fun ratio(endingBeatMs: Double, nextBeatMs: Double): Double? {
        val beat = listOf(nextBeatMs, nextBeatMs / 2, nextBeatMs * 2).minBy { abs(ln(it / endingBeatMs)) }
        return (beat / endingBeatMs).takeIf { abs(it - 1) <= MAX_STRETCH }
    }

    /**
     * The move from [ending], left at its excerpt's end [from] (null: it plays to its end), into [next], taken up at its
     * excerpt's start [into] (null: from its start). [last]: the moves before, oldest first; an echo doesn't come three
     * times running. [call]: what the DJ's skills say of these two ([DjSkillBook]). [hands]: what the listener decided
     * themselves, which comes before all of it, as far as the two songs allow. Null when there's no room for one.
     */
    fun place(ending: MixSide, from: DjSegment?, next: MixSide, into: DjSegment?, last: List<Move> = emptyList(), call: DjCall = DjCall.USUAL, hands: DjHands = DjHands()): MovePlace? {
        val dur = ending.durationMs.takeIf { it > 0 } ?: return null
        val a = ending.tempo
        val b = next.tempo
        val end = from?.endMs?.coerceAtMost(dur) ?: run {
            val music = a?.lastSoundMs?.takeIf { it in dur / 2..dur } ?: dur
            music - (a?.fadeOutMs ?: 0L).coerceIn(0L, MOST_FADE_MS)
        }
        // Both songs by their own beats, as heard where they meet; a song whose beats aren't clear there has none to meet on.
        val ab = BeatClock.of(ending.beats, a)?.takeIf { it.trustOver(end - LONGEST_MS.toDouble(), end.toDouble()) >= BeatClock.TRUSTED }
        val at = into?.startMs ?: (b?.firstSoundMs ?: 0L).coerceIn(0, 10_000)
        val bb = BeatClock.of(next.beats, b)?.takeIf { it.trustOver(at.toDouble(), at + LONGEST_MS.toDouble()) >= BeatClock.TRUSTED }
        // Where the next song is taken up: a bar line of its own, or as near as is known.
        val bar = bb?.barAt(at.toDouble(), near = true)
        // On a line of its own where that's near and clear: the two songs' lines then run together.
        val line = bb?.takeIf { call.onPhrase }?.let { PhraseMap.of(it, next.shape) }?.takeIf { it.sure }?.startAt(at.toDouble(), near = true)
            ?.takeIf { it >= 0 && abs(bb.beatAt(it) - bb.beatAt(at.toDouble())) <= BAR * 2 }
        val inMs = (line ?: bar ?: at.toDouble()).roundToLong().coerceAtLeast(0)

        val r = if (ab != null && bb != null) ratio(ab.periodAt(end - LONGEST_MS / 2.0), bb.periodAt(at + LONGEST_MS / 2.0)) else null
        if (ab != null && r != null && hands.move != Move.ECHO_OUT && hands.move != Move.CUT) {
            // Four bars, or two of a slow song's: long enough to hear the hand-over, too short to hear two songs.
            val beat = ab.periodAt(end - LONGEST_MS / 2.0)
            val beats = hands.beats ?: if (hands.now) DjHands.NOW_BEATS else call.beats(if (4 * BAR * beat <= LONGEST_MS) 4 * BAR else 2 * BAR, beat, LONGEST_MS.toDouble())
            val onBar = ab.barAt(end - beats * beat)
            // Left where a line of the song ends, if one does shortly before. (Mix now was put in its place already.)
            val start = if (hands.now || !call.onPhrase) onBar else PhraseMap.of(ab, ending.shape)?.takeIf { it.sure }?.startAt(end - beats * beat)
                ?.takeIf { ab.beatAt(onBar) - ab.beatAt(it) <= LINE_BACK } ?: onBar
            val first = ab.beatAt(start)
            // To the beat it ends on, wherever the song has that.
            val len = ab.timeOf(first + beats) - start
            val pivot = ab.timeOf(first + beats / 2)
            val clash = MixMoves.clash(ending.key, next.key)
            val move = hands.move ?: if (clash != null && clash < 0.5 && !call.sweep) Move.BASS_SWAP else Move.FILTER_OUT
            return fits(MovePlace(move, start.roundToLong(), inMs, len.roundToLong(), r.toFloat(), len / beats, pivot.roundToLong()), from, next)
        }
        if (hands.move == Move.CUT) {
            val beat = ab?.periodAt(end.toDouble()) ?: 500.0
            val cut = ab?.barAt(end.toDouble()) ?: end.toDouble()
            return fits(MovePlace(Move.CUT, (cut - beat).roundToLong(), (inMs - beat.roundToLong()).coerceAtLeast(0), (2 * beat).roundToLong(), 1f, if (ab != null) beat else 0.0, cut.roundToLong()), from, next)
        }
        if (ab != null && (hands.move == Move.ECHO_OUT || hands.move == null && !(last.size >= 2 && last.takeLast(2).all { it == Move.ECHO_OUT }))) {
            val beat = ab.periodAt(end.toDouble())
            val len = MixMoves.ECHO_BEATS * beat
            var catch = ab.barAt(end.toDouble())
            while (catch + len > dur) catch = ab.barAt(catch - BAR * beat, near = true)
            return fits(MovePlace(Move.ECHO_OUT, catch.roundToLong(), inMs, len.roundToLong(), 1f, beat, catch.roundToLong()), from, next)
        }
        val start = end - NO_BEAT_MS
        return fits(MovePlace(if (hands.move == Move.BLEND) Move.BLEND else Move.FILTER_OUT, start, inMs, NO_BEAT_MS, 1f, 0.0, start + NO_BEAT_MS / 2), from, next)
    }

    private fun fits(p: MovePlace, from: DjSegment?, next: MixSide): MovePlace? =
        p.takeIf { it.startMs > (from?.startMs ?: 0L) + LEAST_PLAYED_MS && (next.durationMs <= 0 || it.inMs + 3 * it.lengthMs <= next.durationMs) }
}
