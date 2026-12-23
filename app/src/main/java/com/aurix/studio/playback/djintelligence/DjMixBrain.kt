package com.aurix.studio.playback.djintelligence

/**
 * Orchestrates track intelligence for one DJ handover. This layer makes decisions only;
 * DjSequencer, DjSegmentPlanner, BeatSynchronizer and MixEngine remain execution authorities.
 */
data class DjMixAssessment(
    val outgoingId: String,
    val incomingId: String,
    val skills: List<DjSkillResult>,
    val candidateScore: Double?,
    val recommendedMove: String,
    val recommendedDurationMs: Long?,
    val shouldBeatMatch: Boolean,
    val shouldAvoidVocalOverlap: Boolean,
    val safeToAutomate: Boolean,
    val explanation: List<String>
)

class DjMixBrain(
    private val contextFactory: DjAnalysisContextFactory,
    private val runtime: DjSkillRuntime
) {
    fun assess(outgoingId: String, incomingId: String, candidates: List<String> = emptyList()): DjMixAssessment {
        val context = contextFactory.context(outgoingId, incomingId, candidates)
        val skills = runtime.evaluateTransition(context)
        val outgoing = context.outgoing
        val incoming = context.incoming
        val moveSkill = runtime.evaluate(CapabilityId.TR_01, context)
        val durationSkill = runtime.evaluate(CapabilityId.TR_03, context)
        val tempoSkill = runtime.evaluate(CapabilityId.BS_01, context)
        val syncGateSkill = runtime.evaluate(CapabilityId.BS_06, context)
        val vocalSkill = runtime.evaluate(CapabilityId.EQ_02, context)
        val peakSkill = runtime.evaluate(CapabilityId.AQ_02, context)
        val headroomSkill = runtime.evaluate(CapabilityId.AQ_03, context)
        val cpuSkill = runtime.evaluate(CapabilityId.OR_02, context)

        val move = moveSkill.labels["move"] ?: "SAFE_BLEND"
        val duration = durationSkill.parameters["durationMs"]?.toLong()
        val tempoWithinLimit = tempoSkill.status == SkillExecutionStatus.READY &&
            tempoSkill.parameters["withinLimit"] == 1.0
        val syncConfidenceAccepted = syncGateSkill.status == SkillExecutionStatus.READY &&
            syncGateSkill.parameters["allowSync"] == 1.0
        val shouldBeatMatch = tempoWithinLimit && syncConfidenceAccepted

        val peakKnownAndSafe = peakSkill.status == SkillExecutionStatus.READY &&
            peakSkill.parameters["gainReductionNeeded"] == 0.0
        val headroomAvailable = headroomSkill.parameters["headroomDb"]?.let { it >= 1.0 } == true
        val cpuAvailable = cpuSkill.parameters["cpuBudget"]?.let { it >= 0.10 } == true
        val safeToAutomate = peakKnownAndSafe && headroomAvailable && cpuAvailable

        val avoidVocals = vocalSkill.parameters["maskingRisk"]?.let { it >= 0.65 } ?: false
        val candidateScore = skills.firstOrNull { it.id == CapabilityId.MI_06 }
            ?.parameters?.values?.maxOrNull()

        val explanations = buildList {
            add("Transition move suggestion: $move.")
            if (!tempoWithinLimit) add("Tempo relationship is outside the configured limit or lacks measured BPM; beat matching is disabled.")
            if (tempoWithinLimit && !syncConfidenceAccepted) add("Beat-grid confidence is insufficient; do not force synchronization.")
            if (avoidVocals) add("Measured midrange overlap is high; avoid vocal or melodic collision.")
            if (!peakKnownAndSafe) add("Peak measurements are missing or require gain reduction; aggressive automation is not approved.")
            if (!headroomAvailable) add("Output headroom is insufficient for additional transition processing.")
            if (!cpuAvailable) add("Available CPU budget is insufficient for additional transition processing.")
            if (outgoing?.camelotKey == null || incoming?.camelotKey == null) add("Key information is incomplete; harmonic compatibility remains advisory.")
            if (candidateScore != null) add("Best candidate compatibility: %.2f.".format(candidateScore))
        }

        return DjMixAssessment(
            outgoingId = outgoingId,
            incomingId = incomingId,
            skills = skills,
            candidateScore = candidateScore,
            recommendedMove = move,
            recommendedDurationMs = duration,
            shouldBeatMatch = shouldBeatMatch,
            shouldAvoidVocalOverlap = avoidVocals,
            safeToAutomate = safeToAutomate,
            explanation = explanations
        )
    }
}
