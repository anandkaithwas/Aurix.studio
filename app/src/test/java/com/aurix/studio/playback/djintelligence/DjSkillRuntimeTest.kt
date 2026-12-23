package com.aurix.studio.playback.djintelligence

import org.junit.Assert.*
import org.junit.Test

class DjSkillRuntimeTest {
    private val runtime = DjSkillRuntime()
    private fun context() = DjSkillContext(
        outgoing = DjSkillDeck("out", 120.0, 0.0, 0.95, "8A", 0.9, 0.45, -12.0, 0.2, 0.8, 16),
        incoming = DjSkillDeck("in", 124.0, 0.1, 0.92, "9A", 0.9, 0.70, -10.0, 0.1, 0.75, 16)
    )

    @Test fun packagesAll83UniqueSkills() {
        assertEquals(83, runtime.skills.size)
        assertEquals(83, runtime.skills.map { it.spec.id }.toSet().size)
        assertTrue(runtime.skills.all { it.instruction.isNotBlank() && it.inputs.isNotEmpty() })
    }
    @Test fun beatmatchProducesBoundedTarget() {
        val r = runtime.execute(CapabilityId.BS_01, context())
        assertEquals(DjSkillState.EXECUTED, r.state)
        assertTrue(r.commands.single() is DjSkillCommand.TempoMatch)
    }
    @Test fun harmonicSkillAcceptsAdjacentCamelotKey() {
        val r = runtime.execute(CapabilityId.HM_01, context())
        assertTrue((r.commands.single() as DjSkillCommand.HarmonicFit).compatible)
    }
    @Test fun syncNeedsConfidentBeatGrid() {
        val c = context().copy(outgoing = context().outgoing.copy(beatConfidence = 0.2))
        assertEquals(DjSkillState.NEEDS_ANALYSIS, runtime.execute(CapabilityId.BS_02, c).state)
    }
    @Test fun transitionPlanIsPhraseAlignedAndBounded() {
        val r = runtime.execute(CapabilityId.TR_04, context())
        val plan = r.commands.single() as DjSkillCommand.Transition
        assertEquals(DjSkillState.EXECUTED, r.state)
        assertTrue(plan.phraseAligned)
        assertTrue(plan.durationMs in 4_000L..90_000L)
    }
    @Test fun missingAnalysisDoesNotPretendToRun() {
        assertEquals(DjSkillState.ENGINE_ADAPTER_REQUIRED, runtime.execute(CapabilityId.MI_05, context()).state)
    }
    @Test fun safetyBlocksWhenHeadroomIsLow() {
        val r = runtime.execute(CapabilityId.AQ_02, context().copy(headroomDb = 0.2))
        assertFalse((r.commands.single() as DjSkillCommand.Safety).allowed)
    }
    @Test fun invalidConfidenceIsRejected() {
        val c = context().copy(outgoing = context().outgoing.copy(keyConfidence = Double.NaN))
        assertEquals(DjSkillState.REJECTED, runtime.execute(CapabilityId.HM_01, c).state)
    }
}
