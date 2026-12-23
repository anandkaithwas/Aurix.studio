package com.aurix.studio.playback.djintelligence

import com.aurix.studio.playback.MixTempo

/**
 * Adapts AURIX's authoritative cached scan results to the on-device DJ skill runtime.
 * Cache-only: it never decodes, fetches, or starts a scan itself.
 */
class DjAnalysisContextFactory(private val mixTempo: MixTempo) {
    fun track(id: String): DjTrackSnapshot? {
        val full = mixTempo.cached(id)
        val bpm = full?.takeIf { it.steady }?.bpm ?: mixTempo.djBpm(id)
        val key = mixTempo.key(id)
        val loudness = mixTempo.djLoudness(id)
        val peak = mixTempo.peak(id)
        val traits = mixTempo.traitsFromPrefs(id)
        if (full == null && bpm == null && key == null && loudness == null && traits == null) return null

        val confidence = full?.takeIf { it.steady }?.confidence?.let { (it / 8.0).coerceIn(0.0,1.0) } ?: 0.0
        val energy = traits?.energy?.toDouble()?.takeIf { it.isFinite() }?.coerceIn(0.0,1.0)

        return DjTrackSnapshot(
            id=id, bpm=bpm, bpmConfidence=confidence,
            camelotKey=key?.camelot, keyConfidence=key?.confidence?.toDouble()?.coerceIn(0.0,1.0) ?: 0.0,
            energy=energy, loudnessLufs=loudness?.toDouble(),
            durationMs=full?.lastSoundMs?.takeIf { it>0 },
            introMs=full?.quietIntroMs?.takeIf { it>=0 },
            outroMs=full?.fadeOutMs?.takeIf { it>=0 },
            phraseLengthBeats=16, beatPhaseMs=full?.firstBeatMs?.toDouble(),
            peakDbfs=peak?.toDouble()
        )
    }

    fun context(outgoingId:String?, incomingId:String?, candidateIds:List<String> = emptyList()):DjSkillContext =
        DjSkillContext(outgoing=outgoingId?.let(::track), incoming=incomingId?.let(::track), candidates=candidateIds.mapNotNull(::track))
}
