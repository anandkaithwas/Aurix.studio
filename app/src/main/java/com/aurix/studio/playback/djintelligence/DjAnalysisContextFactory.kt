package com.aurix.studio.playback.djintelligence

import com.aurix.studio.playback.MixTempo

/**
 * Converts AURIX's cached MixTempo measurements into runtime skill inputs.
 * This adapter performs no decoding, network access, or stream fetching.
 */
class DjAnalysisContextFactory(
    private val mixTempo: MixTempo
) {
    fun track(id: String): DjTrackSnapshot? {
        val tempo = mixTempo.cached(id)
        val key = mixTempo.key(id)
        val loudness = mixTempo.loudness(id)
        val bpm = tempo?.takeIf { it.steady }?.bpm ?: mixTempo.djBpm(id)
        if (tempo == null && key == null && loudness == null && bpm == null) return null

        return DjTrackSnapshot(
            id = id,
            bpm = bpm,
            bpmConfidence = tempo?.confidence?.let { (it / 8.0).coerceIn(0.0, 1.0) } ?: 0.0,
            camelotKey = key?.camelot,
            keyConfidence = key?.confidence ?: 0.0,
            loudnessLufs = loudness?.toDouble(),
            durationMs = tempo?.lastSoundMs?.takeIf { it > 0 },
            introMs = tempo?.quietIntroMs?.takeIf { it >= 0 },
            outroMs = tempo?.fadeOutMs?.takeIf { it >= 0 },
            phraseLengthBeats = 16,
            beatPhaseMs = tempo?.firstBeatMs?.toDouble()
        )
    }

    fun context(outgoingId: String?, incomingId: String?, candidateIds: List<String> = emptyList()): DjSkillContext =
        DjSkillContext(
            outgoing = outgoingId?.let(::track),
            incoming = incomingId?.let(::track),
            candidates = candidateIds.mapNotNull(::track)
        )
}
