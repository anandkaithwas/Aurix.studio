package com.aurix.studio.playback

/**
 * How long a change of speed takes to be heard on this phone: through the decoder's output, Sonic and the player's buffer
 * before the speaker. Phones differ (a budget phone's took 1.1 s, where 0.3 s had been taken for granted), so each blend
 * that says enough adds what it found ([BeatSynchronizer.heardAfterMs]), and the middle of the last few is used. Kept
 * between launches, since it's the phone's. Until then, [BeatSynchronizer.PIPE_MS].
 */
internal class SpeedLag(private val store: LagStore = LagStore.None, private val name: String = "speed") {
    private val last = ArrayDeque(store.read(name).filter { it in FROM_MS..TO_MS }.takeLast(KEPT))

    /** As [BeatSynchronizer] takes it: a little over what was found, since taken for less it would push a song past the beat. */
    val ms: Double
        get() = if (last.size < ENOUGH) BeatSynchronizer.PIPE_MS
        else (last.sorted()[last.size / 2] + MARGIN_MS).toDouble().coerceIn(FROM_MS.toDouble(), TO_MS.toDouble())

    fun read(found: Double?) {
        val v = found?.toLong()?.takeIf { it in FROM_MS..TO_MS } ?: return
        last += v
        while (last.size > KEPT) last.removeFirst()
        store.write(name, last.toList())
    }

    internal companion object {
        const val FROM_MS = BeatSynchronizer.FIT_FROM_MS.toLong()
        const val TO_MS = BeatSynchronizer.FIT_TO_MS.toLong()
        const val KEPT = 5
        /** One blend says little: this many before the phone's own figure is used. */
        const val ENOUGH = 2
        const val MARGIN_MS = 100L
    }
}
