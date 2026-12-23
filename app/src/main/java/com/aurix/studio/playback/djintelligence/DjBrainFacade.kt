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

    fun assessTransition(outgoingId: String, incomingId: String, candidateIds: List<String> = emptyList()): DjMixAssessment =
        brain.assess(outgoingId, incomingId, candidateIds)

    fun assessAllSkills(outgoingId: String?, incomingId: String?, candidateIds: List<String> = emptyList()): List<DjSkillResult> =
        runtime.evaluateTransition(analysis.context(outgoingId, incomingId, candidateIds))

    fun rankCandidates(outgoingId:String,candidateIds:List<String>,flow:DjFlow,personality:DjPersonality):List<Pair<String,Double>> {
        val anchor=toSequencerTrack(outgoingId) ?: return emptyList()
        val tracks=candidateIds.mapNotNull(::toSequencerTrack)
        val energy = DjSequencer.energies(listOf(anchor) + tracks)
        // Compare every candidate for the same first slot; the full queue order is still produced by DjSequencer.order.
        return tracks.mapIndexed { index, candidate ->
            candidate.id to DjSequencer.step(anchor, candidate, energy[0], energy[index + 1], 1, tracks.size, flow, personality)
        }.sortedBy { it.second }
    }

    private fun toSequencerTrack(id:String):DjTrack? {
        val t=analysis.track(id) ?: return null
        return DjTrack(id,keyFromCamelot(t.camelotKey,t.keyConfidence),t.bpm,t.loudnessLufs?.toFloat(),null)
    }

    private fun keyFromCamelot(value:String?,confidence:Double):MusicKey? =
        value?.let { musicKeyFromCamelot(it, confidence) }
}

/** Converts a Camelot label by matching the project's canonical MusicKey mapping, not a duplicated formula. */
internal fun musicKeyFromCamelot(value: String, confidence: Double): MusicKey? {
    val match = Regex("^(1[0-2]|[1-9])([AB])$", RegexOption.IGNORE_CASE).matchEntire(value) ?: return null
    val minor = match.groupValues[2].equals("A", ignoreCase = true)
    return (0..11).asSequence()
        .map { tonic -> MusicKey(tonic, minor, confidence.toFloat()) }
        .firstOrNull { it.camelot.equals(value, ignoreCase = true) }
}
