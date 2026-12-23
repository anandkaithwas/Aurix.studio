package com.aurix.studio.playback.stem

/**
 * Measured, short-window stem activity from the live output processor.
 *
 * RMS values are linear amplitudes in 0..1-ish range. Bass RMS is a 150 Hz low-pass estimate
 * of the instrumental plane, not an isolated bass stem. Consumers must check [verified] and
 * [capturedAtNanos] before using it to automate a transition.
 */
data class StemActivitySnapshot(
    val capturedAtNanos: Long,
    val sampleRate: Int,
    val deckA: Boolean,
    val deckB: Boolean,
    val deckAVocalRms: Float,
    val deckAInstrumentalRms: Float,
    val deckABassRms: Float,
    val deckBVocalRms: Float,
    val deckBInstrumentalRms: Float,
    val deckBBassRms: Float,
    val underflowFrames: Long,
    val verified: Boolean
) {
    fun vocalOverlapRisk(): Double? {
        if (!verified) return null
        val a = deckAVocalRms.takeIf { deckA } ?: 0f
        val b = deckBVocalRms.takeIf { deckB } ?: 0f
        if (!deckA || !deckB) return null
        val floor = 0.0025f
        val bothActive = a >= floor && b >= floor
        return if (bothActive) {
            (minOf(a, b) / maxOf(a, b, floor)).toDouble().coerceIn(0.0, 1.0)
        } else 0.0
    }

    fun bassOverlapRisk(): Double? {
        if (!verified || !deckA || !deckB) return null
        val a = deckABassRms
        val b = deckBBassRms
        val floor = 0.0025f
        if (a < floor || b < floor) return 0.0
        return (minOf(a, b) / maxOf(a, b, floor)).toDouble().coerceIn(0.0, 1.0)
    }
}
