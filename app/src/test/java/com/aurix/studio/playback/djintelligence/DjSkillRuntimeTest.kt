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
        assertTrue(DjCapabilityRegistry.validate().isEmpty())
        CapabilityFamily.entries.forEach { family ->
            assertEquals(canonical.count { it.family == family }, runtime.evaluateFamily(family, DjSkillContext()).size)
        }
    }

    @Test fun implementationRequiredRegistryEntriesNeverClaimReady() {
        val rich = DjSkillContext(
            outgoing = DjTrackSnapshot(
                id = "a", bpm = 120.0, bpmConfidence = 0.95, camelotKey = "8A", keyConfidence = 0.9,
                energy = 0.6, loudnessLufs = -12.0, peakDbfs = -3.0,
                beatPhaseMs = 100.0, vocalActivity = 0.2, drumActivity = 0.8,
                bassActivity = 0.7, spectralLow = 0.6, spectralMid = 0.4, spectralHigh = 0.3,
                stemsAvailable = setOf("vocal", "drums", "bass", "instrumental"), waveformAvailable = true,
                videoAvailable = true
            ),
            incoming = DjTrackSnapshot(
                id = "b", bpm = 122.0, bpmConfidence = 0.95, camelotKey = "9A", keyConfidence = 0.9,
                energy = 0.65, loudnessLufs = -12.0, peakDbfs = -3.0,
                beatPhaseMs = 120.0, vocalActivity = 0.2, drumActivity = 0.8,
                bassActivity = 0.7, spectralLow = 0.6, spectralMid = 0.4, spectralHigh = 0.3,
                stemsAvailable = setOf("vocal", "drums", "bass", "instrumental"), waveformAvailable = true,
                videoAvailable = true
            ),
            candidates = listOf(DjTrackSnapshot("c", bpm = 124.0, bpmConfidence = 0.9, camelotKey = "10A", keyConfidence = 0.9, energy = 0.7)),
            deviceHasCueOutput = true, videoRenderAvailable = true,
            modelCapabilities = setOf("stems", "video", "visuals"), explicitUserControl = true
        )
        DjCapabilityRegistry.all
            .filter { it.status == CapabilityStatus.IMPLEMENTATION_REQUIRED }
            .forEach { spec ->
                assertNotEquals("Registry says implementation is required for ${spec.id}, but runtime returned READY",
                    SkillExecutionStatus.READY, runtime.evaluate(spec.id, rich).status)
            }
    }

    @Test fun orchestrationContractsRemainPartialUntilEndToEndGovernanceExists() {
        listOf(CapabilityId.OR_01, CapabilityId.OR_02, CapabilityId.OR_03).forEach { id ->
            assertEquals(id.toString(), SkillExecutionStatus.PARTIAL, runtime.evaluate(id, DjSkillContext()).status)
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
