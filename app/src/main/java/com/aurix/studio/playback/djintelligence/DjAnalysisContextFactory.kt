package com.aurix.studio.playback.djintelligence

import com.aurix.studio.playback.MixTempo
import com.aurix.studio.playback.Tempo

/**
 * Adapts authoritative cached scan results to DJ skill inputs.
 * Cache-only: never decodes, fetches, writes, or starts a scan.
 */
class DjAnalysisContextFactory(private val mixTempo: MixTempo) {
    fun track(id: String): DjTrackSnapshot? {
        val full = mixTempo.cached(id)
        val traits = mixTempo.traitsFromPrefs(id)
        val bpm = full?.takeIf { it.steady }?.bpm ?: mixTempo.djBpm(id)
        val key = mixTempo.key(id)
        val loudness = mixTempo.djLoudness(id)
        val peak = mixTempo.peak(id)

        if (full == null && traits == null && bpm == null && key == null && loudness == null && peak == null) return null

        // Map the native z-score to 0..1 while preserving Mix's established steady threshold.
        val confidenceSource = full?.confidence ?: traits?.tempo?.confidence
        val bpmConfidence = tempoConfidence01(confidenceSource)
        val energy = traits?.energy?.toDouble()?.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0)

        return DjTrackSnapshot(
            id = id,
            bpm = bpm,
            bpmConfidence = bpmConfidence,
            camelotKey = key?.takeIf { it.sure }?.camelot,
            keyConfidence = key?.confidence?.toDouble()?.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0) ?: 0.0,
            energy = energy,
            loudnessLufs = loudness?.toDouble(),
            // lastSoundMs is the end of audible content, not the source file's full duration.
            durationMs = null,
            introMs = full?.quietIntroMs?.takeIf { it >= 0 },
            outroMs = full?.fadeOutMs?.takeIf { it >= 0 },
            phraseLengthBeats = 16,
            beatPhaseMs = full?.firstBeatMs?.toDouble(),
            peakDbfs = peak?.toDouble()
        )
    }

    fun context(
        outgoingId: String?,
        incomingId: String?,
        candidateIds: List<String> = emptyList()
    ): DjSkillContext = DjSkillContext(
        outgoing = outgoingId?.let(::track),
        incoming = incomingId?.let(::track),
        candidates = candidateIds.mapNotNull(::track)
    )
}

/**
 * Tempo.confidence is a z-score, not a probability. Mix considers 3.0 steady; map that boundary to
 * the runtime's 0.65 sync gate so the intelligence layer does not silently contradict MixTempo.
 */
internal fun tempoConfidence01(zScore: Double?): Double {
    if (zScore == null || !zScore.isFinite() || zScore <= 0.0) return 0.0
    val steady = Tempo.MIN_CONFIDENCE
    val strong = 8.0 // upper end of the native confidence range documented by Energy
    return if (zScore < steady) {
        (zScore / steady * 0.65).coerceIn(0.0, 0.65)
    } else {
        (0.65 + ((zScore - steady) / (strong - steady)).coerceIn(0.0, 1.0) * 0.35)
            .coerceIn(0.65, 1.0)
    }
}
