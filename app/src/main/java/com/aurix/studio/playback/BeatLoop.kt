package com.aurix.studio.playback

/** A loop in the song playing, as the listener sees it. [toMs] null: its start is marked, its end is still to come. */
data class SongLoop(val songId: String, val fromMs: Double, val toMs: Double?, /** How many beats long, where it was asked for so. */ val beats: Int? = null)

/** Where a loop goes: on the song's own beats ([BeatClock]) where they're clear, else just where it was asked for. Pure. */
object BeatLoop {
    val BEATS = listOf(4, 8, 16, 32)
    const val LONGEST_MS = 60_000.0
    private const val SHORTEST_MS = 250.0
    /** Nothing loops over the last moment of a song: the next one may be joined on without a gap. */
    private const val END_MS = 300.0

    private fun clear(clock: BeatClock?, ms: Double) = clock != null && clock.trustAt(ms) >= BeatClock.TRUSTED

    /** The next [beats] beats from [afterMs] on. Null: the beat isn't clear there, or there isn't that much song left. */
    fun next(clock: BeatClock?, afterMs: Double, beats: Int, songMs: Double): Pair<Double, Double>? {
        if (!clear(clock, afterMs)) return null
        return of(clock!!, Math.ceil(clock.beatAt(afterMs) - 0.02), beats, songMs)
    }

    /** [beats] beats from the one nearest [fromMs]: a loop made longer or shorter. */
    fun from(clock: BeatClock?, fromMs: Double, beats: Int, songMs: Double): Pair<Double, Double>? =
        if (!clear(clock, fromMs)) null else of(clock!!, Math.rint(clock.beatAt(fromMs)), beats, songMs)

    private fun of(clock: BeatClock, beat: Double, beats: Int, songMs: Double): Pair<Double, Double>? {
        val a = clock.timeOf(beat); val b = clock.timeOf(beat + beats)
        return (a to b).takeIf { a >= 0 && b <= songMs - END_MS && clear(clock, b) && b - a in SHORTEST_MS..LONGEST_MS }
    }

    /** From [a] to [b] as marked by ear, each put on the nearest beat where that's clear (and at least a beat apart). */
    fun between(clock: BeatClock?, a: Double, b: Double, songMs: Double): Pair<Double, Double>? {
        if (clear(clock, a) && clear(clock, b)) {
            val i = Math.rint(clock!!.beatAt(a)); val j = maxOf(Math.rint(clock.beatAt(b)), i + 1)
            val on = clock.timeOf(i) to clock.timeOf(j)
            if (on.first >= 0 && on.second <= songMs - END_MS && on.second - on.first in SHORTEST_MS..LONGEST_MS) return on
        }
        val end = minOf(b, songMs - END_MS)
        return (a to end).takeIf { end - a in SHORTEST_MS..LONGEST_MS }
    }
}
