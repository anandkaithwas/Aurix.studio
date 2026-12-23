package com.aurix.studio.playback.djintelligence

import org.junit.Assert.*
import org.junit.Test

class DjSkillRuntimeTest {
    private val runtime = DjSkillRuntime()

    @Test fun all83CanonicalSkillsAreRegisteredAndCallable() {
        assertEquals(83, runtime.availableSkills().size)
        assertEquals(CapabilityId.entries.toSet(), runtime.availableSkills())
        assertEquals(83, runtime.evaluateFamily(CapabilityFamily.MUSIC_INTELLIGENCE, DjSkillContext()).size +
            runtime.evaluateFamily(CapabilityFamily.MUSICAL_STRUCTURE, DjSkillContext()).size +
            runtime.evaluateFamily(CapabilityFamily.BEAT_SYNC, DjSkillContext()).size +
            runtime.evaluateFamily(CapabilityFamily.HARMONIC_MIXING, DjSkillContext()).size +
            runtime.evaluateFamily(CapabilityFamily.PHRASE_TIMING, DjSkillContext()).size +
            runtime.evaluateFamily(CapabilityFamily.EQ_MIXING, DjSkillContext()).size +
            runtime.evaluateFamily(CapabilityFamily.TRANSITION_DESIGN, DjSkillContext()).size +
            runtime.evaluateFamily(CapabilityFamily.STEM_INTELLIGENCE, DjSkillContext()).size +
            runtime.evaluateFamily(CapabilityFamily.CREATIVE_PERFORMANCE, DjSkillContext()).size +
            runtime.evaluateFamily(CapabilityFamily.EFFECTS, DjSkillContext()).size +
            runtime.evaluateFamily(CapabilityFamily.AUDIO_QUALITY, DjSkillContext()).size +
            runtime.evaluateFamily(CapabilityFamily.SET_PLANNING, DjSkillContext()).size +
            runtime.evaluateFamily(CapabilityFamily.LIVE_PERFORMANCE, DjSkillContext()).size +
            runtime.evaluateFamily(CapabilityFamily.ADAPTATION, DjSkillContext()).size +
            runtime.evaluateFamily(CapabilityFamily.VIDEO_DJ, DjSkillContext()).size +
            runtime.evaluateFamily(CapabilityFamily.QUALITY_ASSURANCE, DjSkillContext()).size +
            runtime.evaluateFamily(CapabilityFamily.PLATFORM_ORCHESTRATION, DjSkillContext()).size)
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
