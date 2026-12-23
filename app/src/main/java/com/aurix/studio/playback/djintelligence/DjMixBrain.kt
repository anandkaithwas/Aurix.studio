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
        val context = contextFactory.context(outgoingId,incomingId,candidates)
        val skills = runtime.evaluateTransition(context)
        val outgoing = context.outgoing
        val incoming = context.incoming
        val moveSkill = runtime.evaluate(CapabilityId.TR_01,context)
        val durationSkill = runtime.evaluate(CapabilityId.TR_03,context)
        val tempoSkill = runtime.evaluate(CapabilityId.BS_01,context)
        val vocalSkill = runtime.evaluate(CapabilityId.EQ_02,context)
        val safetySkill = runtime.evaluate(CapabilityId.AQ_02,context)
        val cpuSkill = runtime.evaluate(CapabilityId.OR_02,context)

        val move = moveSkill.labels["move"] ?: "SAFE_BLEND"
        val duration = durationSkill.parameters["durationMs"]?.toLong()
        val tempoAllowed = tempoSkill.parameters["withinLimit"] == 1.0
        val safetyReady = safetySkill.status == SkillExecutionStatus.READY &&
            context.audioHeadroomDb >= 1.0 && context.availableCpuBudget >= 0.10
        val avoidVocals = vocalSkill.parameters["maskingRisk"]?.let { it >= 0.65 } ?: false
        val candidateScore = skills.firstOrNull { it.id == CapabilityId.MI_06 }
            ?.parameters?.values?.maxOrNull()

        val explanations = buildList {
            add("Transition move: $move.")
            if (!tempoAllowed) add("Tempo gap is outside the configured safe beat-match limit; do not force sync.")
            if (avoidVocals) add("Both decks have substantial midrange overlap; avoid vocal/melodic collision.")
            if (!safetyReady) add("Audio headroom or CPU budget is insufficient for aggressive automation.")
            if (outgoing?.camelotKey == null || incoming?.camelotKey == null) add("Key information is incomplete; harmonic score is advisory only.")
            if (candidateScore != null) add("Best candidate compatibility: %.2f.".format(candidateScore))
        }

        return DjMixAssessment(
            outgoingId=outgoingId, incomingId=incomingId, skills=skills,
            candidateScore=candidateScore, recommendedMove=move, recommendedDurationMs=duration,
            shouldBeatMatch=tempoAllowed, shouldAvoidVocalOverlap=avoidVocals,
            safeToAutomate=safetyReady, explanation=explanations
        )
    }
}
