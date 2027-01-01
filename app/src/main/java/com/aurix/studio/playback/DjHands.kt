package com.aurix.studio.playback

/**
 * What the listener has taken into their own hands on the AI DJ's page. It's for the song playing ([songId]) and the blend
 * out of it: with the next song the AI DJ has the decks again. Everything null or false: it's the AI DJ's to decide.
 */
data class DjHands(
    val songId: String? = null,
    /** How the next song comes in (null: as the AI DJ would). */
    val move: Move? = null,
    /** Over how many beats (null: as the AI DJ would). */
    val beats: Int? = null,
    /** The song plays to its own end, not only the part the set would play of it. */
    val stay: Boolean = false,
    /** "Mix now" was pressed: the part of the song that's played ends where that blend does. */
    val now: Boolean = false,
) {
    /** The blend is the listener's: the one the AI DJ has ready on its decks isn't played. */
    val blend: Boolean get() = move != null || beats != null || now
    val any: Boolean get() = blend || stay

    companion object {
        /** What can be picked, in the order it's shown. */
        val MOVES = listOf(Move.BLEND, Move.BASS_SWAP, Move.FILTER_OUT, Move.ECHO_OUT, Move.CUT)
        val BEATS = listOf(8, 16, 32)
        /** How long "Mix now" overlaps where no length is picked. */
        const val NOW_BEATS = 16
        /** The second player has to be got ready and brought in step: no blend starts sooner than this after it's asked for. */
        const val READY_MS = 8_500L
        /** Waited for a line to start, at most; else the next bar will do. */
        private const val WAIT_MS = 7_000.0

        /**
         * Where "Mix now", pressed at [positionMs], starts its blend: at the next line of the song that leaves time to get
         * ready, or the next bar where that's too far off or the lines aren't clear; without a clear beat, as soon as it can.
         */
        fun startMs(positionMs: Long, clock: BeatClock?, phrases: PhraseMap?): Long {
            val soonest = maxOf(positionMs + READY_MS, DjMoves.LEAST_PLAYED_MS + 500).toDouble()
            if (clock == null || clock.trustAt(soonest) < BeatClock.TRUSTED) return soonest.toLong()
            val line = phrases?.takeIf { it.sure }?.nextFrom(soonest)
            if (line != null && line - soonest <= WAIT_MS) return Math.round(line)
            val bar = clock.barAt(soonest)
            return Math.round(if (bar >= soonest) bar else clock.timeOf(clock.beatAt(bar) + BeatClock.BAR))
        }
    }
}
