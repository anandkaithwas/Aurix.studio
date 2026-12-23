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
        // Both the tempo relationship and the beat-grid confidence must pass.
        val beatMatchAllowed = tempoWithinLimit && syncConfidenceApproved
        val maskingRisk = vocalSkill.parameters["maskingRisk"]
        // Missing spectral evidence is not evidence that vocal overlap is safe.
        val avoidVocals = vocalSkill.status != SkillExecutionStatus.READY || (maskingRisk ?: 1.0) >= 0.65
        val cpuBudget = cpuSkill.parameters["cpuBudget"] ?: context.availableCpuBudget
        val safetyReady = safetySkill.status == SkillExecutionStatus.READY &&
            context.audioHeadroomDb >= 1.0 && cpuBudget >= 0.10
        val candidateScore = skills.firstOrNull { it.id == CapabilityId.MI_06 }
            ?.parameters?.values?.maxOrNull()

        val explanations = buildList {
            add("Advisory transition move: $move; DjMoves selects and executes the actual move.")
            if (!tempoWithinLimit) add("Tempo relationship is outside the configured limit; do not force beat matching.")
            if (!syncConfidenceApproved) add("Beat-grid confidence is insufficient; cross-deck sync is disabled.")
            if (avoidVocals) add("Vocal/midrange separation is not verified; avoid assuming overlap is safe.")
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
