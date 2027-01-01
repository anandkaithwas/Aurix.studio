package com.aurix.studio.playback.stem

import com.aurix.studio.playback.BeatClock
import com.aurix.studio.playback.DjMoves
import com.aurix.studio.playback.PhraseMap
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToLong

/**
 * When each of two songs is where while the AI DJ's decks play them together. Time runs from [startMs] of the ending
 * song, which goes at its own speed all through. The next one keeps to its beats for the [mixMs] they share, eases back
 * to its own speed over the bars after, and then goes on at it until [totalMs]: the player takes over from it there.
 */
class DeckTimeline private constructor(
    /** Where in the ending song the decks take over. */
    val startMs: Double,
    /** The ending song's beats (ms from the start) as far as they share it: one more than there are beats. */
    val beats: DoubleArray,
    val totalMs: Double,
    /** The next song beat by beat: its place (ms, [song]) at each moment ([at]). */
    private val at: DoubleArray,
    private val song: DoubleArray,
    /** The two are on one beat. */
    val matched: Boolean,
) {
    val mixMs: Double get() = beats.last()

    /** Where the next song is at [ms]. */
    fun nextAt(ms: Double): Double {
        val i = at.binarySearch(ms).let { if (it >= 0) it else -it - 2 }.coerceIn(0, at.size - 2)
        return song[i] + (ms - at[i]) / (at[i + 1] - at[i]) * (song[i + 1] - song[i])
    }

    /** The next song's place less the time, once it's at its own speed again: where the player has to be to take over. */
    val leadMs: Double get() = song.last() - at.last()

    /** The beat at [ms], counted from the start (a fraction in between; on past the last at its pace). */
    fun beatAt(ms: Double): Double {
        val i = beats.binarySearch(ms).let { if (it >= 0) it else -it - 2 }.coerceIn(0, beats.size - 2)
        return i + (ms - beats[i]) / (beats[i + 1] - beats[i])
    }

    companion object {
        /** The longest the two are heard together, whatever the mood asks for. */
        const val LONGEST_MS = 27_000.0
        /** How long the next song plays on at its own speed before the player takes over: time to get in step. */
        const val OWN_MS = 7_000.0
        private const val EASE_BEATS = 16
        /** How much sooner than asked the ending song may be left for the sake of a common beat. */
        private val SOONER = doubleArrayOf(0.0, 8_000.0, 16_000.0).toList()
        /** Songs that can't share a beat pass each other over this many (made-up) beats of half a second. */
        private const val APART_BEATS = 16
        private const val APART_BEAT_MS = 500.0

        /**
         * The time plan for leaving [ending] at about [leaveMs] for [next], whose part to play starts at [comeInMs]: over
         * [wanted] beats (half as many where that's too long). The next song's own part starts as the mix ends, if it has
         * enough before it to be mixed in under. [endingLines], [nextLines]: where each song's musical lines start; clear in
         * both or either, the mix ends where a line of the one ends and its part of the other begins. Null when either song is
         * too short for it.
         */
        fun of(ending: BeatClock?, leaveMs: Double, endingLengthMs: Double, next: BeatClock?, comeInMs: Double, nextLengthMs: Double, wanted: Int, endingLines: PhraseMap? = null, nextLines: PhraseMap? = null): DeckTimeline? {
            val b = next?.takeIf { it.trustOver(comeInMs, comeInMs + LONGEST_MS) >= BeatClock.TRUSTED }
            // Where the ending song's beat isn't clear just there (a break, a held note), a little sooner may do: better a
            // few bars less of it than two songs that only pass each other.
            val made = (if (ending != null && b != null) SOONER.firstNotNullOfOrNull { sooner ->
                val leave = leaveMs - sooner
                if (ending.trustOver(leave - LONGEST_MS, leave) < BeatClock.TRUSTED) null
                else {
                    fun on(a: PhraseMap?, c: PhraseMap?) = together(ending, leave, endingLengthMs, b, comeInMs, wanted, a, c)?.takeIf { it.startMs >= 0 && it.nextAt(0.0) >= 0 }
                    on(endingLines?.takeIf { it.sure }, nextLines?.takeIf { it.sure }) ?: on(null, null)
                }
            } else null) ?: apart(ending, leaveMs, endingLengthMs, next, comeInMs)
            return made?.takeIf { it.startMs >= 0 && it.nextAt(0.0) >= 0 && it.startMs + it.totalMs + 500 <= endingLengthMs && it.nextAt(it.totalMs) + 15_000 <= nextLengthMs }
        }

        private fun together(a: BeatClock, leaveMs: Double, lengthMs: Double, b: BeatClock, comeInMs: Double, wanted: Int, aLines: PhraseMap?, bLines: PhraseMap?): DeckTimeline? {
            val period = a.periodAt(leaveMs - LONGEST_MS / 2)
            val own = b.periodAt(comeInMs)
            // Beats of the next song to one of the ending song's: a song counted at half or double the speed goes along too.
            val per = listOf(1.0, 2.0, 0.5).minBy { abs(ln(it * own / period)) }
            if (abs(per * own / period - 1) > DjMoves.MAX_STRETCH) return null
            var n = wanted
            while (n * period > LONGEST_MS && n > 8) n /= 2
            var start = a.beatAt(a.barAt(leaveMs - n * period))
            // Over where a line of the ending song is, when one is within three bars before.
            var back = BeatClock.BAR
            aLines?.startAt(leaveMs)?.let { a.beatAt(it) - n }?.takeIf { start - it in -0.5..12.5 }?.let { start = Math.rint(it); back = PhraseMap.BEATS }
            // On bar lines both: the ending song's, and the next one's so that its part starts as the mix is over.
            // (The ending song plays on underneath till the player takes over, so it can't be over before.)
            while (a.timeOf(start + n + EASE_BEATS * 1.15) + OWN_MS + 1_000 > lengthMs && start >= back) start -= back
            val bar = b.beatAt(b.barAt(comeInMs, near = true))
            val drop = bLines?.startAt(comeInMs, near = true)?.let { Math.rint(b.beatAt(it)) }?.takeIf { it >= 0 && abs(it - bar) <= PhraseMap.BEATS / 2 } ?: bar
            val from = if (b.timeOf(drop - n * per) >= 0) drop - n * per else drop
            val zero = a.timeOf(start)
            val beats = DoubleArray(n + 1) { a.timeOf(start + it) - zero }
            val at = ArrayList<Double>(); val song = ArrayList<Double>()
            for (i in 0..n) { at += beats[i]; song += b.timeOf(from + i * per) }
            val last = beats[n] - beats[n - 1]
            for (i in 1..EASE_BEATS) {
                val place = b.timeOf(from + (n + i) * per)
                val natural = place - song.last()
                at += at.last() + last * (natural / (song[n] - song[n - 1])).coerceIn(0.8, 1.25) * (1 - i / (EASE_BEATS + 1.0)) + natural * (i / (EASE_BEATS + 1.0))
                song += place
            }
            return finished(zero, beats, at, song, true)
        }

        /** No common beat: the ending song goes, and the next one starts clean on its own bar. */
        private fun apart(a: BeatClock?, leaveMs: Double, lengthMs: Double, b: BeatClock?, comeInMs: Double): DeckTimeline? {
            val length = APART_BEATS * APART_BEAT_MS
            val want = minOf(leaveMs, lengthMs - OWN_MS - 1_000) - length
            val zero = a?.barAt(want) ?: want
            val drop = b?.barAt(comeInMs, near = true) ?: comeInMs
            // It comes in for the last quarter.
            val from = (drop - length * COMES_IN).takeIf { it >= 0 } ?: return finished(zero, DoubleArray(APART_BEATS + 1) { it * APART_BEAT_MS }, arrayListOf(0.0, length), arrayListOf(drop, drop + length), false)
            return finished(zero, DoubleArray(APART_BEATS + 1) { it * APART_BEAT_MS }, arrayListOf(0.0, length), arrayListOf(from, from + length), false)
        }

        /** How far into a pass without a common beat the next song starts, of it all. */
        const val COMES_IN = 0.75

        private fun finished(zero: Double, beats: DoubleArray, at: ArrayList<Double>, song: ArrayList<Double>, matched: Boolean): DeckTimeline {
            // At its own speed from here.
            at += at.last() + OWN_MS; song += song.last() + OWN_MS
            return DeckTimeline(zero, beats, at.last(), at.toDoubleArray(), song.toDoubleArray(), matched)
        }
    }

    /** The beats and the end in frames at [rate], for playing by. */
    fun framesAt(ms: Double, rate: Int): Long = (ms * rate / 1000).roundToLong()
}
