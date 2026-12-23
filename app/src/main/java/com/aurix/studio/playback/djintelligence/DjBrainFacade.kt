package com.aurix.studio.playback.djintelligence

import com.aurix.studio.playback.DjSequencer
import com.aurix.studio.playback.DjTrack
import com.aurix.studio.playback.DjPersonality
import com.aurix.studio.playback.DjFlow
import com.aurix.studio.playback.MixTempo

/**
 * Shared entry point for AURIX's on-device DJ Brain.
 * It proposes decisions; MixEngine and DjSequencer remain the execution authorities.
 */
class DjBrainFacade(mixTempo: MixTempo) {
    private val analysis = DjAnalysisContextFactory(mixTempo)
    private val runtime = DjSkillRuntime()
    private val brain = DjMixBrain(analysis, runtime)

    fun assessTransition(
        outgoingId: String,
        incomingId: String,
        candidateIds: List<String> = emptyList()
    ): DjMixAssessment = brain.assess(outgoingId, incomingId, candidateIds)

    fun assessAllSkills(
        outgoingId: String?,
        incomingId: String?,
        candidateIds: List<String> = emptyList()
    ): List<DjSkillResult> {
        val context = analysis.context(outgoingId, incomingId, candidateIds)
        return CapabilityId.entries.map { runtime.evaluate(it, context) }
    }

    /** Rank candidates using the production queue scorer and the actual relative energy curve. */
    fun rankCandidates(
        outgoingId: String,
        candidateIds: List<String>,
        flow: DjFlow,
        personality: DjPersonality
    ): List<Pair<String, Double>> {
        val anchor = toSequencerTrack(outgoingId) ?: return emptyList()
        val candidates = candidateIds.distinct().filter { it != outgoingId }.mapNotNull(::toSequencerTrack)
        if (candidates.isEmpty()) return emptyList()

        val set = listOf(anchor) + candidates
        val energies = DjSequencer.energies(set)
        return candidates.mapIndexed { index, candidate ->
            val position = index + 2
            candidate.id to DjSequencer.step(
                anchor, candidate,
                energies[0], energies[position - 1],
                position, set.size, flow, personality
            )
        }.sortedBy { it.second }
    }

    private fun toSequencerTrack(id: String): DjTrack? {
        val track = analysis.track(id) ?: return null
        return DjTrack(
            id,
            musicKeyFromCamelot(track.camelotKey, track.keyConfidence),
            track.bpm,
            track.loudnessLufs?.toFloat(),
            null
        )
    }
}
