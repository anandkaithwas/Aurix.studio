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
    /** Advisory only; DjMoves remains the transition-style executor. */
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
        val syncGate = runtime.evaluate(CapabilityId.BS_06, context)
        val vocalSkill = runtime.evaluate(CapabilityId.EQ_02, context)
        val safetySkill = runtime.evaluate(CapabilityId.AQ_02, context)
        val cpuSkill = runtime.evaluate(CapabilityId.OR_02, context)

        val move = moveSkill.labels["move"] ?: "SAFE_BLEND"
        val duration = durationSkill.parameters["durationMs"]?.toLong()
        val tempoWithinLimit = tempoSkill.parameters["withinLimit"] == 1.0
        val syncConfidenceApproved = syncGate.parameters["allowSync"] == 1.0
        val beatMatchAllowed = tempoWithinLimit && syncConfidenceApproved

        val maskingRisk = vocalSkill.parameters["maskingRisk"]
        // A preliminary estimate can inform the recommendation; absent evidence never means "safe".
        val avoidVocals = maskingRisk?.let { it >= 0.65 } ?: true

        val peakSafe = safetySkill.status == SkillExecutionStatus.READY &&
            safetySkill.parameters["gainReductionNeeded"] == 0.0
        val cpuBudget = cpuSkill.parameters["cpuBudget"] ?: context.availableCpuBudget
        val safetyReady = peakSafe && context.audioHeadroomDb >= 1.0 && cpuBudget >= 0.10

        val candidateScore = skills.firstOrNull { it.id == CapabilityId.MI_06 }
            ?.parameters?.values?.maxOrNull()

        val explanations = buildList {
            add("Advisory transition move: $move; DjMoves selects and executes the actual move.")
            if (!tempoWithinLimit) add("Tempo relationship is outside the configured limit; do not force beat matching.")
            if (!syncConfidenceApproved) add("Beat-grid confidence is insufficient; cross-deck sync is disabled.")
            if (maskingRisk == null) add("Midrange analysis is unavailable; do not assume vocal overlap is safe.")
            else if (avoidVocals) add("Estimated midrange overlap is high; avoid vocal/melodic collision.")
            if (!peakSafe && safetySkill.status == SkillExecutionStatus.READY) add("Peak analysis indicates gain reduction is needed before aggressive automation.")
            if (!safetyReady) add("Measured output headroom or CPU budget is insufficient for aggressive automation.")
            if (outgoing?.camelotKey == null || incoming?.camelotKey == null) add("Key information is incomplete; harmonic score is advisory only.")
            if (candidateScore != null) add("Best candidate compatibility: %.2f.".format(candidateScore))
        }

        return DjMixAssessment(
            outgoingId = outgoingId,
            incomingId = incomingId,
            skills = skills,
            candidateScore = candidateScore,
            recommendedMove = move,
            recommendedDurationMs = duration,
            shouldBeatMatch = beatMatchAllowed,
            shouldAvoidVocalOverlap = avoidVocals,
            safeToAutomate = safetyReady,
            explanation = explanations
        )
    }
}
