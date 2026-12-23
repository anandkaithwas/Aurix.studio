package com.aurix.studio.playback.djintelligence

import com.aurix.studio.playback.Energy
import com.aurix.studio.playback.MixTempo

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

        // Tempo confidence is a z-score (roughly 1.5..8), not a 0..8 probability.
        // Reuse the same normalization used by AURIX's energy model.
        val confidenceSource = full?.confidence ?: traits?.tempo?.confidence
        val bpmConfidence = Energy.beatPart(confidenceSource)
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
