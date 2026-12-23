package com.aurix.studio.playback.djintelligence

import org.junit.Assert.*
import org.junit.Test

class DjSkillRuntimeTest {
    private val runtime = DjSkillRuntime()

    @Test fun allCanonicalSkillsAreRegisteredAndCallable() {
        val canonical = CapabilityId.entries.toSet()
        assertEquals(99, canonical.size)
        assertEquals(canonical, runtime.availableSkills())
        assertEquals(canonical.size, DjCapabilityRegistry.all.size)
        assertEquals(canonical, DjCapabilityRegistry.all.map { it.id }.toSet())
        CapabilityFamily.entries.forEach { family ->
            assertEquals(canonical.count { it.family == family }, runtime.evaluateFamily(family, DjSkillContext()).size)
        }
    }

    @Test fun missingAnalysisIsNeverInvented() {
        val r = runtime.evaluate(CapabilityId.MI_01, DjSkillContext(outgoing = DjTrackSnapshot("a")))
        assertEquals(SkillExecutionStatus.NEEDS_ANALYSIS, r.status)
        assertEquals(0.0, r.confidence, 0.0)
    }

    @Test fun halfDoubleTempoIsResolved() {
        val r = runtime.evaluate(CapabilityId.BS_04, DjSkillContext(
            outgoing = DjTrackSnapshot("a", bpm = 90.0, bpmConfidence = .95),
            incoming = DjTrackSnapshot("b", bpm = 180.0, bpmConfidence = .92)))
        assertEquals(SkillExecutionStatus.READY, r.status)
        assertEquals(.5, r.parameters.getValue("ratio"), .001)
    }

    @Test fun adjacentCamelotKeysAreCompatible() {
        val r = runtime.evaluate(CapabilityId.HM_01, DjSkillContext(
            outgoing = DjTrackSnapshot("a", camelotKey = "8A", keyConfidence = .9),
            incoming = DjTrackSnapshot("b", camelotKey = "9A", keyConfidence = .9)))
        assertTrue(r.parameters.getValue("compatibility") >= .8)
    }

    @Test fun lowConfidenceSyncIsNotApproved() {
        val r = runtime.evaluate(CapabilityId.BS_06, DjSkillContext(
            outgoing = DjTrackSnapshot("a", bpmConfidence = .2),
            incoming = DjTrackSnapshot("b", bpmConfidence = .9)))
        assertEquals(0.0, r.parameters.getValue("allowSync"), 0.0)
    }

    @Test fun unsupportedCueRouteIsHonest() {
        assertEquals(SkillExecutionStatus.UNSUPPORTED,
            runtime.evaluate(CapabilityId.LP_04, DjSkillContext()).status)
    }

    @Test fun invalidNumericContextIsRejected() {
        assertEquals(SkillExecutionStatus.UNSUPPORTED,
            runtime.evaluate(CapabilityId.BS_01, DjSkillContext(outgoing = DjTrackSnapshot("a", bpm = Double.NaN))).status)
    }
}
