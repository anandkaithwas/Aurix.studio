package com.aurix.studio.playback.djintelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DjCapabilityRegistryTest {
    @Test fun registryContainsExactly99UniqueCapabilities() {
        assertTrue(DjCapabilityRegistry.validate().toString(), DjCapabilityRegistry.validate().isEmpty())
        assertEquals(99, DjCapabilityRegistry.all.size)
        assertEquals(99, DjCapabilityRegistry.all.map { it.id }.toSet().size)
    }

    @Test fun allSixteenOriginalFamiliesAreRepresented() {
        val families = DjCapabilityRegistry.all.map { it.id.family }.toSet()
        assertTrue(families.containsAll(CapabilityFamily.entries.filter { it != CapabilityFamily.PLATFORM_ORCHESTRATION }))
        assertEquals(17, families.size)
    }

    @Test fun existingBeatAndTransitionEnginesAreReusedRatherThanDuplicated() {
        val beat = DjCapabilityRegistry.get(CapabilityId.BS_01)
        val transition = DjCapabilityRegistry.get(CapabilityId.TR_02)
        assertEquals(CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, beat.status)
        assertTrue(beat.repositoryEvidence.contains("BeatSynchronizer.kt"))
        assertEquals(CapabilityStatus.REUSES_EXISTING_IMPLEMENTATION, transition.status)
        assertTrue(transition.repositoryEvidence.contains("Mix.kt"))
    }

    @Test fun unavailableRealtimeWorkIsRejectedByDefaultPolicy() {
        val request = CapabilityRequest(CapabilityId.ST_07, 0.9f, 10, requiresRealtime = true)
        val decision = DefaultDjCapabilityPolicy().decide(request, DjCapabilityRegistry.get(request.capability))
        assertFalse(decision.allowed)
        assertTrue(decision.reason.contains("Realtime"))
    }

    @Test fun modelAndDeviceDependenciesRequireVerifiedAvailability() {
        val spec = DjCapabilityRegistry.get(CapabilityId.ST_02)
        val request = CapabilityRequest(CapabilityId.ST_02, 0.9f, 10, requiresModel = true)
        assertFalse(DefaultDjCapabilityPolicy().decide(request, spec).allowed)
        assertTrue(DefaultDjCapabilityPolicy().decide(request.copy(dependencyAvailable = true), spec).allowed)
    }

    @Test fun invalidConfidenceIsRejected() {
        val request = CapabilityRequest(CapabilityId.MI_01, Float.NaN, 1)
        val decision = DefaultDjCapabilityPolicy().decide(request, DjCapabilityRegistry.get(request.capability))
        assertFalse(decision.allowed)
    }

    @Test fun contractOnlyCapabilityCannotBeExecutedByDefaultPolicy() {
        val spec = CapabilitySpec(
            CapabilityId.OR_01, "Contract only", "No implementation", CapabilityStatus.CONTRACT_DEFINED, emptyList()
        )
        val request = CapabilityRequest(CapabilityId.OR_01, 0.8f, 3)
        val decision = DefaultDjCapabilityPolicy().decide(request, spec)
        assertFalse(decision.allowed)
        assertTrue(decision.reason.contains("not yet available"))
    }

    @Test fun implementationRequiredCapabilityCannotBeExecutedByDefaultPolicy() {
        val request = CapabilityRequest(CapabilityId.MI_05, 0.8f, 3)
        val decision = DefaultDjCapabilityPolicy().decide(request, DjCapabilityRegistry.get(request.capability))
        assertFalse(decision.allowed)
        assertTrue(decision.reason.contains("not yet available"))
    }
}
