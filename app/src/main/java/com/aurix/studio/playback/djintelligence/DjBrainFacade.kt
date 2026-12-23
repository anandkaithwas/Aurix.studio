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
        return tracks.map { candidate -> candidate.id to DjSequencer.step(anchor,candidate,0.5,0.5,1,tracks.size,flow,personality) }.sortedBy { it.second }
    }

    private fun toSequencerTrack(id:String):DjTrack? {
        val t=analysis.track(id) ?: return null
        return DjTrack(id,keyFromCamelot(t.camelotKey,t.keyConfidence),t.bpm,t.loudnessLufs?.toFloat(),null)
    }

    /** Inverse of MusicKey.camelotNumber; verify the conversion before exposing it to sequencing. */
    private fun keyFromCamelot(value:String?,confidence:Double):MusicKey? {
        val m=value?.let { Regex("^(1[0-2]|[1-9])([AB])$").matchEntire(it) } ?: return null
        val n=m.groupValues[1].toInt()
        val minor=m.groupValues[2]=="A"
        val tonic=Math.floorMod((n-1)*7 + if(minor) 9 else 7,12)
        return MusicKey(tonic,minor,confidence.toFloat()).takeIf { it.camelot==value }
    }
}
