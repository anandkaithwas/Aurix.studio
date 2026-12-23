package com.aurix.studio.playback.djintelligence

import org.junit.Assert.*
import org.junit.Test

class DjSkillRuntimeIntegrationTest {
    private val runtime = DjSkillRuntime()

    private fun track(id: String, bpm: Double, key: String, energy: Double, phase: Double = 0.0) =
        DjTrackSnapshot(
            id = id, bpm = bpm, bpmConfidence = 0.9, camelotKey = key, keyConfidence = 0.9,
            energy = energy, loudnessLufs = -12.0, beatPhaseMs = phase,
            vocalActivity = 0.2, bassActivity = 0.8, spectralLow = 0.6,
            spectralMid = 0.3, spectralHigh = 0.3
        )

    @Test fun everyCanonicalSkillHasAnExplicitRuntimeDecision() {
        assertEquals(99, CapabilityId.entries.size)
        CapabilityId.entries.forEach { id ->
            val result = runtime.evaluate(id, DjSkillContext(
                outgoing = track("a", 120.0, "8A", 0.4),
                incoming = track("b", 122.0, "9A", 0.6),
                candidates = listOf(track("c", 124.0, "10A", 0.7)),
                deviceHasCueOutput = true, videoRenderAvailable = true,
                modelCapabilities = setOf("stems")
            ))
            assertEquals(id, result.id)
            assertTrue("Bad confidence for $id", result.confidence in 0.0..1.0)
            assertTrue("Missing summary for $id", result.summary.isNotBlank())
        }
    }

    @Test fun harmonicCompatibilityRewardsAdjacentCamelotKeys() {
        val ctx = DjSkillContext(track("a",120.0,"8A",0.4),track("b",120.0,"9A",0.4))
        val result = runtime.evaluate(CapabilityId.HM_01,ctx)
        assertEquals(SkillExecutionStatus.READY,result.status)
        assertTrue(result.parameters.getValue("compatibility") >= 0.65)
    }

    @Test fun transitionRecommendationsUseExecutableDjMoveNames() {
        val compatible = runtime.evaluate(CapabilityId.TR_01, DjSkillContext(
            outgoing = track("a", 120.0, "8A", 0.4),
            incoming = track("b", 122.0, "9A", 0.5)
        ))
        assertEquals("BASS_SWAP", compatible.labels["move"])

        val weakGrid = runtime.evaluate(CapabilityId.TR_01, DjSkillContext(
            outgoing = track("a", 120.0, "8A", 0.4).copy(bpmConfidence = 0.2),
            incoming = track("b", 122.0, "9A", 0.5).copy(bpmConfidence = 0.2)
        ))
        assertEquals("FILTER_OUT", weakGrid.labels["move"])
    }

    @Test fun syncConfidenceGateRejectsWeakBeatGrid() {
        val ctx = DjSkillContext(
            track("a",120.0,"8A",0.4).copy(bpmConfidence=0.2),
            track("b",120.0,"8A",0.4).copy(bpmConfidence=0.3)
        )
        assertEquals(0.0,runtime.evaluate(CapabilityId.BS_06,ctx).parameters.getValue("allowSync"),0.0001)
    }

    @Test fun trackSelectionScoresCandidatesAndPreservesUnknownMetadata() {
        val ctx = DjSkillContext(
            outgoing=track("a",120.0,"8A",0.4),
            candidates=listOf(track("close",122.0,"9A",0.45),track("far",170.0,"2B",0.9))
        )
        val result=runtime.evaluate(CapabilityId.MI_06,ctx)
        assertEquals(SkillExecutionStatus.PARTIAL,result.status)
        assertTrue(result.parameters.getValue("candidate_0") > result.parameters.getValue("candidate_1"))
    }

    @Test fun unsupportedCueRouteIsExplicit() {
        val result=runtime.evaluate(CapabilityId.LP_04,DjSkillContext())
        assertEquals(SkillExecutionStatus.UNSUPPORTED,result.status)
    }

    @Test fun invalidInputCannotProduceAReadyDecision() {
        val invalid=track("a",120.0,"8A",0.4).copy(energy=Double.NaN)
        val result=runtime.evaluate(CapabilityId.TR_01,DjSkillContext(invalid,track("b",120.0,"8A",0.4)))
        assertEquals(SkillExecutionStatus.UNSUPPORTED,result.status)
    }

    @Test fun invalidCandidateMetadataIsRejectedBeforeScoring() {
        val invalid = track("bad", 120.0, "8A", 0.4).copy(energy = Double.NaN)
        val result = runtime.evaluate(CapabilityId.MI_06, DjSkillContext(
            outgoing = track("a", 120.0, "8A", 0.4),
            candidates = listOf(invalid)
        ))
        assertEquals(SkillExecutionStatus.UNSUPPORTED, result.status)
    }

    @Test fun fullTransitionSkillFamilyIsEvaluated() {
        val results=runtime.evaluateTransition(DjSkillContext(
            track("a",120.0,"8A",0.4),track("b",122.0,"9A",0.5)
        ))
        assertTrue(results.isNotEmpty())
        assertTrue(results.any { it.id==CapabilityId.TR_01 })
        assertTrue(results.any { it.id==CapabilityId.AQ_02 })
    }
}
