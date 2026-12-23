package com.aurix.studio.playback.stem

import com.aurix.studio.playback.Move
import kotlin.math.sin

/** Pure gain policy shared by the live stem output and unit tests. */
object StemTransitionGains {
    data class DeckLevels(val outgoing: StemMixerProcessor.Levels, val incoming: StemMixerProcessor.Levels)

    fun calculate(
        move: Move?,
        progress: Float,
        pivot: Float,
        incomingMusic: Float,
        outgoingMusic: Float,
        verifiedVocalOverlapRisk: Double?
    ): DeckLevels {
        val p = progress.coerceIn(0f, 1f)
        val risk = verifiedVocalOverlapRisk
        val incomingVocalGain = if (risk != null && risk >= VOCAL_OVERLAP_DUCK_THRESHOLD) {
            1f - MAX_INCOMING_VOCAL_DUCK * sin(Math.PI * p).toFloat().coerceIn(0f, 1f)
        } else 1f
        val bassProgress = smoothStep(
            ((p - (pivot - BASS_SWAP_WINDOW)) / (2f * BASS_SWAP_WINDOW)).coerceIn(0f, 1f)
        )
        val outgoingBass = if (move == Move.BASS_SWAP) 1f - bassProgress else 1f
        val incomingBass = if (move == Move.BASS_SWAP) bassProgress else 1f
        return DeckLevels(
            outgoing = StemMixerProcessor.Levels(outgoingMusic, outgoingMusic, outgoingBass),
            incoming = StemMixerProcessor.Levels(incomingMusic, incomingMusic * incomingVocalGain, incomingBass)
        )
    }

    private fun smoothStep(value: Float): Float = value * value * (3f - 2f * value)

    private const val VOCAL_OVERLAP_DUCK_THRESHOLD = 0.45
    private const val MAX_INCOMING_VOCAL_DUCK = 0.45f
    private const val BASS_SWAP_WINDOW = 0.12f
}
