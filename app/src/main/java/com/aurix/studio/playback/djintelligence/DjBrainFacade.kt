package com.aurix.studio.playback.djintelligence

import com.aurix.studio.playback.DjSequencer
import com.aurix.studio.playback.DjTrack
import com.aurix.studio.playback.DjPersonality
import com.aurix.studio.playback.DjFlow
import com.aurix.studio.playback.MusicKey
import com.aurix.studio.playback.MixTempo
import kotlin.math.abs

/**
 * Shared entry point for AURIX's on-device DJ Brain.
 * It proposes decisions; MixEngine and DjSequencer remain the execution authorities.
 */
class DjBrainFacade(mixTempo: MixTempo) {
    private val analysis = DjAnalysisContextFactory(mixTempo)
    private val runtime = DjSkillRuntime()
    private val brain = DjMixBrain(analysis, runtime)

    fun assessTransition(outgoingId: String, incomingId: String, candidateIds: List<String> = emptyList()): DjMixAssessment =
        brain.assess(outgoingId, incomingId, candidateIds)

    fun assessAllSkills(outgoingId: String?, incomingId: String?, candidateIds: List<String> = emptyList()): List<DjSkillResult> =
        runtime.evaluateTransition(analysis.context(outgoingId, incomingId, candidateIds))

    /** Returns candidates ordered by the same scoring function used by the production DJ queue sequencer. */
    fun rankCandidates(
        outgoingId: String,
        candidateIds: List<String>,
        flow: DjFlow,
        personality: DjPersonality
    ): List<Pair<String, Double>> {
        val anchor = toSequencerTrack(outgoingId) ?: return emptyList()
        val tracks = candidateIds.mapNotNull(::toSequencerTrack)
        return tracks.map { candidate ->
            candidate.id to DjSequencer.step(anchor, candidate, 0.5, 0.5, 1, tracks.size, flow, personality)
        }.sortedBy { it.second }
    }

    private fun toSequencerTrack(id: String): DjTrack? {
        val track = analysis.track(id) ?: return null
        return DjTrack(id, keyFromCamelot(track.camelotKey, track.keyConfidence), track.bpm, track.loudnessLufs?.toFloat(), null)
    }

    private fun keyFromCamelot(value: String?, confidence: Double): MusicKey? {
        val match = value?.let { Regex("^(1[0-2]|[1-9])([AB])$").matchEntire(it) } ?: return null
        val number = match.groupValues[1].toInt()
        val minor = match.groupValues[2] == "A"
        val tonic = Math.floorMod(if (minor) (number - 1) * 7 + 9 else (number - 1) * 7 + 7, 12)
        return MusicKey(tonic, minor, confidence.toFloat())
    }
}
