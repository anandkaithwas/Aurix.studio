package com.aurix.studio.playback.djintelligence

import com.aurix.studio.playback.DjSequencer
import com.aurix.studio.playback.DjTrack
import com.aurix.studio.playback.DjPersonality
import com.aurix.studio.playback.DjFlow
import com.aurix.studio.playback.MusicKey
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
    ): List<DjSkillResult> = runtime.evaluateTransition(analysis.context(outgoingId, incomingId, candidateIds))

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
            val position = index + 2 // position 1 is the currently playing anchor
            candidate.id to DjSequencer.step(
                anchor, candidate,
                energies[0], energies[position - 1],
                position, set.size, flow, personality
            )
        }.sortedBy { it.second }
    }

    private fun toSequencerTrack(id: String): DjTrack? {
        val t = analysis.track(id) ?: return null
        return DjTrack(id, keyFromCamelot(t.camelotKey, t.keyConfidence), t.bpm, t.loudnessLufs?.toFloat(), null)
    }

    /** Exact inverse of MusicKey.camelotNumber; round-trip checked before returning. */
    private fun keyFromCamelot(value: String?, confidence: Double): MusicKey? {
        val match = value?.let { Regex("^(1[0-2]|[1-9])([AB])$").matchEntire(it) } ?: return null
        val number = match.groupValues[1].toInt()
        val minor = match.groupValues[2] == "A"
        val tonic = Math.floorMod((number - 1) * 7 - (if (minor) 3 else 0) - 1, 12)
        return MusicKey(tonic, minor, confidence.toFloat()).takeIf { it.camelot == value }
    }
}
