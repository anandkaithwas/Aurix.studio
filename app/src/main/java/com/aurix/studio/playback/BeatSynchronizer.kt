package com.aurix.studio.playback

import kotlin.math.abs

/** Both songs' places (ms) when their beats were compared, and how far apart they were by what's heard of them. */
data class BeatReading(val fromId: String, val fromMs: Long, val toId: String, val toMs: Long, val errorMs: Double)

/**
 * Keeps the song coming in on the beats of the song going out for as long as both are heard. From where each song is, by
 * its own [BeatClock], it says how fast the incoming one should play:
 *  - the speed that covers its beats in the time of the other's, as both are *there*: it follows a song that wanders, not
 *    one tempo measured for the whole of it;
 *  - and a little on top to close what's left of the gap, in proportion to it: never more than [MOST_TRIM], never changing
 *    by more than [MOST_STEP] at once, so it's never heard as a wobble.
 * While the incoming song is only just coming in, a gap is closed faster ([EARLY_TRIM]): how late a song starts differs
 * from phone to phone, and a moment at another speed under the other song is far less heard than beats apart.
 *
 * Where the beats of either song aren't clear it stops steering and lets both play at the speed last known to be right: a
 * guess followed closely is worse than none.
 *
 * Pure: it's told the time and the places, and the engine ([MixEngine]) does what it says.
 */
class BeatSynchronizer(
    private val leader: BeatClock,
    private val follower: BeatClock,
    /** A place in each song where a beat of the one should be heard with a beat of the other. */
    leaderFrom: Double,
    followerFrom: Double,
    /** How long a change of speed takes to be heard on this phone ([PIPE_MS] until learned: [heardAfterMs]). */
    private val pipeMs: Double = PIPE_MS,
) {
    /** Beats of the incoming song to one of the other's: 1, or 2 or a half for a song counted at double or half the speed. */
    val perBeat: Double = listOf(1.0, 2.0, 0.5).minBy { abs(it * follower.periodAt(followerFrom) / leader.periodAt(leaderFrom) - 1) }
    private val leader0 = Math.round(leader.beatAt(leaderFrom)).toDouble()
    private val follower0 = Math.round(follower.beatAt(followerFrom)).toDouble()

    /** What was last asked for, over the plain matching speed (0.01: one percent faster). */
    var trim = 0.0
        private set
    private var steering = false
    private var steady = match(leaderFrom, followerFrom)
    private var lastError = Double.NaN
    private var doubted = false

    /** What to do now. */
    data class Step(
        /** The speed for the incoming song (with the other one at [tick]'s `leaderSpeed`). */
        val speed: Double,
        /** How far it's ahead of the beat (ms of its own time; behind: negative). */
        val errorMs: Double,
        val trim: Double,
        val leaderBpm: Double,
        val followerBpm: Double,
        /** How clear the beats are just here, in the less clear song. */
        val trust: Float,
        /** Being steered: the beats are clear enough. */
        val steered: Boolean,
        /** Too far out for the speed to close soon: where the incoming song should be instead, if it may still jump. */
        val jumpTo: Double? = null,
    )

    /** The speed that keeps the incoming song's beats as long as the other's, from here. */
    private fun match(leaderMs: Double, followerMs: Double): Double =
        (perBeat * follower.periodAt(followerMs) / leader.periodAt(leaderMs)).coerceIn(1 - MOST_STRETCH, 1 + MOST_STRETCH)

    /** Both songs' bars are sure, and they count beats alike: a gap can be told to the bar line, not only the beat. */
    private val bars = perBeat == 1.0 && leader.barsSure && follower.barsSure

    /**
     * The gap to the nearest bar line of the other song (ms of the incoming song), where both songs' bars are sure; else
     * null. [errorMs] goes to the nearest beat, so a song a whole beat out would be kept there, in time but off the bar.
     */
    fun barErrorMs(leaderMs: Double, followerMs: Double): Double? {
        if (!bars) return null
        val off = follower.beatInBar(followerMs) - leader.beatInBar(leaderMs)
        return (off - BeatClock.BAR * Math.round(off / BeatClock.BAR)) * follower.periodAt(followerMs)
    }

    /** The gap at [leaderMs] and [followerMs] (ms of the incoming song), to the nearest beat. */
    fun errorMs(leaderMs: Double, followerMs: Double): Double {
        val off = (follower.beatAt(followerMs) - follower0) - perBeat * (leader.beatAt(leaderMs) - leader0)
        return (off - Math.round(off)) * follower.periodAt(followerMs)
    }

    /**
     * One look, with the outgoing song at [leaderMs] and the incoming one at [followerMs] (both as heard, at one moment).
     * [mayJump]: the incoming song is still all but silent; [early]: it's still coming in, well under the other.
     */
    fun tick(leaderMs: Double, followerMs: Double, leaderSpeed: Double = 1.0, mayJump: Boolean = false, early: Boolean = false): Step {
        val error = errorMs(leaderMs, followerMs)
        val trust = minOf(leader.trustAt(leaderMs), follower.trustAt(followerMs))
        val clear = trust >= BeatClock.TRUSTED
        fun step(jump: Double? = null) =
            Step((steady * (1 + trim)) * leaderSpeed, error, trim, leader.bpmAt(leaderMs), follower.bpmAt(followerMs), trust, clear, jump)
        if (!clear) {
            // On at the last speed that was right; what was being closed is let go of, gently.
            trim = toward(0.0)
            steering = false
            lastError = Double.NaN
            return step()
        }
        steady = match(leaderMs, followerMs)
        val real = leaderMs / leaderSpeed.coerceAtLeast(0.1)
        fun asks(s: Step): Step { asked += real to trim; if (allAsked.size < MOST_KEPT) allAsked += doubleArrayOf(real, trim); return s }
        // A reading far from the last one is a player's clock settling, or a beat heard elsewhere: believed when it's said twice.
        val strange = !lastError.isNaN() && abs(error - lastError) > STRANGE_MS
        if (strange && !doubted) { doubted = true; return asks(step()) }
        doubted = false
        lastError = error
        // While it's still all but silent, a song off the other's bar line by whole beats is put on it.
        val offBar = if (mayJump) barErrorMs(leaderMs, followerMs)?.takeIf { abs(it - error) >= follower.periodAt(followerMs) / 2 } else null
        if (mayJump && (abs(error) >= JUMP_MS || offBar != null)) {
            trim = 0.0
            lastError = Double.NaN
            asked.clear()
            heard += doubleArrayOf(real, Double.NaN)
            return step(followerMs - (offBar ?: error))
        }
        if (heard.size < MOST_KEPT) heard += doubleArrayOf(real, error)
        // Starts closing a gap that could be heard, and stops once it's well within what can't.
        steering = if (steering) abs(error) > CLOSED_MS else abs(error) > HEARD_MS
        // What was asked for last is still on its way through the player: it's counted, not asked for twice.
        val left = error + coming(real)
        trim = when {
            early && steering && abs(left) > EARLY_OVER_MS -> (-left / EARLY_CLOSE_MS).coerceIn(-EARLY_TRIM, EARLY_TRIM)
            else -> {
                trim = trim.coerceIn(-MOST_TRIM, MOST_TRIM)
                toward(if (steering) (-left / CLOSE_OVER_MS).coerceIn(-MOST_TRIM, MOST_TRIM) else 0.0)
            }
        }
        return asks(step())
    }

    /** Every trim asked for, and when (real time, ms), for [heardAfterMs]. */
    private val allAsked = ArrayList<DoubleArray>()
    /** Clear readings: real time and gap (NaN: a jump, after which gaps aren't comparable with those before). */
    private val heard = ArrayList<DoubleArray>()

    /** The trim being played at [t] (real ms), if what was asked for is heard [delay] ms later. */
    private fun trimHeard(t: Double, delay: Double): Double {
        var v = 0.0
        for (a in allAsked) if (a[0] + delay <= t) v = a[1] else break
        return v
    }

    /** How far the trims heard between [from] and [to] (real ms) moved the incoming song, if heard [delay] ms late. */
    private fun movedBy(from: Double, to: Double, delay: Double): Double {
        var ms = 0.0
        var t = from
        val changes = allAsked.map { it[0] + delay }.filter { it > from && it < to }
        for (c in changes + to) { ms += trimHeard(t, delay) * (c - t); t = c }
        return ms
    }

    /**
     * How long a change of speed took to be heard in this blend (ms), worked out from it: the delay that best explains how
     * the gap moved, given the trims asked for. Null where the blend says too little (few readings, hardly any trim,
     * or no delay explains the gap better than leaving the trims out).
     */
    fun heardAfterMs(): Double? {
        val pairs = heard.zipWithNext().filter { (a, b) -> !a[1].isNaN() && !b[1].isNaN() && b[0] > a[0] }
        if (pairs.size < MIN_PAIRS) return null
        if (allAsked.zipWithNext { a, b -> abs(b[1] - a[1]) }.sum() < MIN_TRIM_MOVED) return null
        fun sse(delay: Double?): Double {
            val ys = pairs.map { (a, b) -> (b[1] - a[1]) - (if (delay == null) 0.0 else movedBy(a[0], b[0], delay)) }
            val dts = pairs.map { (a, b) -> b[0] - a[0] }
            // What's left at a steady rate (the two songs' speeds a hair apart) isn't the trims' doing.
            val c = ys.indices.sumOf { ys[it] * dts[it] } / dts.sumOf { it * it }
            return ys.indices.sumOf { (ys[it] - c * dts[it]).let { r -> r * r } }
        }
        val fits = (FIT_FROM_MS..FIT_TO_MS step FIT_STEP_MS).map { it.toDouble() to sse(it.toDouble()) }
        val best = fits.minBy { it.second }
        return best.first.takeIf { best.second < sse(null) * FIT_BETTER }
    }

    /** What was asked for and when (real time, ms), as far back as it may still be on its way. */
    private val asked = ArrayDeque<Pair<Double, Double>>()
    /** How far (ms) the changes of speed still on their way will move the incoming song against the other, at [now]. */
    private fun coming(now: Double): Double {
        while (asked.size > 1 && asked[1].first <= now - pipeMs) asked.removeFirst()
        var ms = 0.0
        for (i in asked.indices) {
            val from = maxOf(asked[i].first, now - pipeMs)
            val to = if (i + 1 < asked.size) asked[i + 1].first else now
            if (to > from) ms += asked[i].second * (to - from)
        }
        return ms
    }

    private fun toward(wanted: Double): Double = trim + (wanted - trim).coerceIn(-MOST_STEP, MOST_STEP)

    companion object {
        /** Two hits closer than this are heard as one. */
        const val HEARD_MS = 10.0
        private const val CLOSED_MS = 4.0
        /** A gap is closed over about this long. */
        const val CLOSE_OVER_MS = 2_500.0
        /** The most the speed is bent to close a gap, and to match the two songs at all. */
        const val MOST_TRIM = 0.03
        const val MOST_STEP = 0.012
        const val MOST_STRETCH = 0.12
        /** As much as that while the incoming song is still coming in, for a gap over [EARLY_OVER_MS], closed over about [EARLY_CLOSE_MS]. */
        const val EARLY_TRIM = 0.08
        private const val EARLY_OVER_MS = 25.0
        private const val EARLY_CLOSE_MS = 900.0
        /**
         * How long a change of speed takes to be heard, at most: through the player's buffer (up to 750 ms) and the window a
         * place is read over. Where it's less, the gap closes a little later; taken for less than it is, the song would be
         * pushed past the beat and back again.
         */
        const val PIPE_MS = 1_000.0
        /** What can be learned of it ([heardAfterMs]), and the readings and trims that takes. */
        const val FIT_FROM_MS = 100
        const val FIT_TO_MS = 2_000
        private const val FIT_STEP_MS = 50
        private const val MIN_PAIRS = 12
        private const val MIN_TRIM_MOVED = 0.02
        /** The best delay must explain the gap this much better than the trims left out (its squared misses, as a share). */
        private const val FIT_BETTER = 0.5
        private const val MOST_KEPT = 120
        /** More than [EARLY_TRIM] closes in time. */
        const val JUMP_MS = 130.0
        private const val STRANGE_MS = 60.0
    }
}
