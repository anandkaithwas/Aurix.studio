package com.aurix.studio.playback

import com.aurix.studio.playback.djintelligence.DjMixAssessment
import com.aurix.studio.playback.djintelligence.DjTrackSnapshot

/**
 * Produces one immutable skill assessment for the next handover, on the service orchestration thread.
 * Audio processors do not call this class; they continue to consume MixEngine's prepared plan.
 */
internal class DjSkillHandover(
    private val assess: (String, String, List<String>) -> DjMixAssessment
) {
    @Volatile private var latest: DjMixAssessment? = null

    fun prepare(outgoingId: String, incomingId: String, candidates: List<String> = emptyList()): DjMixAssessment {
        val next = assess(outgoingId, incomingId, candidates)
        latest = next
        return next
    }

    fun current(): DjMixAssessment? = latest

    fun clear() { latest = null }
}
