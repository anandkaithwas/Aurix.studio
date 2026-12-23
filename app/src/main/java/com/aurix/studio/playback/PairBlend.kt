package com.aurix.studio.playback

import com.aurix.studio.data.prefs.CrossfadeCurve
import kotlin.math.pow

/**
 * The crossfade made for the pair it plays: the listener's own curve ([CrossfadeCurve]), bent by what the two recordings
 * do by themselves meanwhile. A song that already fades out was faded a second time by the curve, and one with a quiet
 * intro held down as it was still coming up: the music sagged in the middle (2 to 5 dB). So the more of the blend is
 * the ending song's own fade ([fade], 0 … 1), the longer it's left up and the sooner the next one comes; the more of it
 * is the next song's quiet intro ([intro]), the longer the ending one stays. [EVEN], with neither (or not known), is the
 * curve exactly as chosen. The engine and the player's bar both use [gains], so what's drawn is what's heard.
 */
data class PairBlend(val fade: Float = 0f, val intro: Float = 0f) {
    /** The (incoming, outgoing) volumes [p] (0 … 1) of the way through. A cut is a cut: nothing to even out. */
    fun gains(curve: CrossfadeCurve, p: Float): Pair<Float, Float> {
        if (this == EVEN || curve == CrossfadeCurve.DJ_CUT) return curve.gains(p)
        val x = p.coerceIn(0f, 1f)
        return curve.gains(x.pow(1f / (1f + fade + 0.25f * intro))).first to curve.gains(x.pow(1f + maxOf(fade, intro))).second
    }

    companion object {
        val EVEN = PairBlend()
        /** Less than this of either is no different to the ear. */
        private const val WORTH = 0.1f
        /** The shortest blend whose basses change places: a quick one is over before two are heard. */
        private const val BASS_MIN_MS = 4_000L
        /** Bass at least this loud (against the song's loudest second) in both songs is two basses at once. */
        private const val BASS_HEARD = 0.15f
        /** How far a bass is taken down (dB) while the other song has it. */
        private const val BASS_DOWN = -18f
        /** The basses change places over at most this. */
        private const val SWAP_MOST_MS = 1_200.0

        /**
         * For a blend from [startMs] of the ending song (scanned as [ending]) and [inMs] of the next ([next]), [lengthMs]
         * long, the next song going at [ratio].
         */
        fun of(ending: Tempo?, next: Tempo?, startMs: Long, inMs: Long, lengthMs: Long, ratio: Float = 1f): PairBlend {
            if (lengthMs <= 0) return EVEN
            val fade = ending?.takeIf { it.fadeOutMs > 0 }?.let { share(it.lastSoundMs - it.fadeOutMs, it.lastSoundMs, startMs, lengthMs) } ?: 0f
            val intro = next?.takeIf { it.quietIntroMs > 0 }?.let { share(it.firstSoundMs, it.firstSoundMs + it.quietIntroMs, inMs, (lengthMs * ratio).toLong()) } ?: 0f
            return if (fade < WORTH && intro < WORTH) EVEN else PairBlend(fade, intro)
        }

        /** How much of the [lengthMs] from [at] lies between [from] and [to]. */
        private fun share(from: Long, to: Long, at: Long, lengthMs: Long): Float =
            ((minOf(to, at + lengthMs) - maxOf(from, at)).toFloat() / lengthMs).coerceIn(0f, 1f)

        /**
         * One bass at a time: the next song comes in with its bass held down, and in the middle (on a beat of the ending
         * song, with [beatMs]) the two change places, so the lows don't pile up into mud. Each song's effects in its own
         * time, for [TransitionFx]. Null when it isn't needed: a short blend, or a song with no bass there (or not known).
         */
        fun basses(ending: SongShape?, next: SongShape?, startMs: Long, inMs: Long, lengthMs: Long, ratio: Float = 1f, beatMs: Double = 0.0): Pair<FxScript, FxScript>? {
            if (lengthMs < BASS_MIN_MS || ending == null || next == null) return null
            if (bass(ending, startMs, lengthMs) < BASS_HEARD || bass(next, inMs, (lengthMs * ratio).toLong()) < BASS_HEARD) return null
            val half = lengthMs / 2.0
            val mid = if (beatMs > 0) Math.round(half / beatMs) * beatMs else half
            val over = minOf(lengthMs / 4.0, SWAP_MOST_MS)
            // The one comes up a little before the other goes: they pass each other 3 dB down, not at nothing.
            val up = mid - over * 5 / 6
            val down = mid - over / 6
            return FxScript(listOf(FxRamp(FxParam.BASS_DB, startMs + down, over, BASS_DOWN))) to FxScript(listOf(
                FxRamp(FxParam.BASS_DB, inMs - 50.0, 0.0, BASS_DOWN),
                FxRamp(FxParam.BASS_DB, inMs + up * ratio, over * ratio, 0f),
            ))
        }

        /** The song's bass over [lengthMs] from [fromMs], on average (0 … 1). */
        fun bass(shape: SongShape, fromMs: Long, lengthMs: Long): Float = average(shape.bass, fromMs, lengthMs)

        private fun average(x: FloatArray, fromMs: Long, lengthMs: Long): Float {
            if (x.isEmpty()) return 0f
            val a = (fromMs / 1000).toInt().coerceIn(0, x.size - 1)
            val b = ((fromMs + lengthMs) / 1000).toInt().coerceIn(a, x.size - 1)
            var sum = 0f
            for (i in a..b) sum += x[i]
            return sum / (b - a + 1)
        }
    }
}
