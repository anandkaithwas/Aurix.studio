package com.aurix.studio

import com.aurix.studio.data.prefs.CrossfadeCurve
import com.aurix.studio.playback.AurixBlendEnvelope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AurixBlendEnvelopeTest {
    @Test fun everyLegacyPreferenceHasExactEndpoints() {
        for (curve in CrossfadeCurve.entries) {
            assertEquals("$curve incoming start", 0f, AurixBlendEnvelope.gains(0f, curve).first, 1e-6f)
            assertEquals("$curve outgoing start", 1f, AurixBlendEnvelope.gains(0f, curve).second, 1e-6f)
            assertEquals("$curve incoming end", 1f, AurixBlendEnvelope.gains(1f, curve).first, 1e-6f)
            assertEquals("$curve outgoing end", 0f, AurixBlendEnvelope.gains(1f, curve).second, 1e-6f)
        }
    }

    @Test fun allCurvesRemainFiniteAndBounded() {
        for (curve in CrossfadeCurve.entries) for (i in -10..110) {
            val (incoming, outgoing) = AurixBlendEnvelope.gains(i / 100f, curve)
            assertTrue("$curve incoming=$incoming", incoming.isFinite() && incoming in 0f..1f)
            assertTrue("$curve outgoing=$outgoing", outgoing.isFinite() && outgoing in 0f..1f)
        }
    }

    @Test fun balancedBlendMaintainsUnitPower() {
        for (i in 0..100) {
            val (incoming, outgoing) = AurixBlendEnvelope.gains(i / 100f, AurixBlendEnvelope.Character.BALANCED)
            assertEquals(1f, incoming * incoming + outgoing * outgoing, 1e-5f)
        }
    }

    @Test fun gainEnvelopesMoveOnlyInTheirExpectedDirection() {
        for (curve in CrossfadeCurve.entries) {
            var previousIn = -1f
            var previousOut = 2f
            for (i in 0..100) {
                val (incoming, outgoing) = AurixBlendEnvelope.gains(i / 100f, curve)
                assertTrue("$curve incoming regressed at $i", incoming + 1e-6f >= previousIn)
                assertTrue("$curve outgoing rose at $i", outgoing <= previousOut + 1e-6f)
                previousIn = incoming
                previousOut = outgoing
            }
        }
    }

    @Test fun invalidProgressIsSafe() {
        val start = AurixBlendEnvelope.gains(Float.NaN, AurixBlendEnvelope.Character.BALANCED)
        assertEquals(0f, start.first, 0f)
        assertEquals(1f, start.second, 0f)
        val end = AurixBlendEnvelope.gains(Float.POSITIVE_INFINITY, AurixBlendEnvelope.Character.LINEAR)
        assertEquals(1f, end.first, 0f)
        assertEquals(0f, end.second, 0f)
    }

    @Test fun duplicateDeckHandoverUsesUnityAmplitudeExchange() {
        for (i in 0..100) {
            val progress = i / 100f
            val (main, deck) = AurixBlendEnvelope.gains(progress, AurixBlendEnvelope.Character.LINEAR)
            assertEquals(1f, main + deck, 1e-6f)
        }
    }

    @Test fun punchKeepsBothDecksUpBeforeItsExchangeWindow() {
        val (incoming, outgoing) = AurixBlendEnvelope.gains(0.2f, AurixBlendEnvelope.Character.PUNCH)
        assertEquals(0f, incoming, 0f)
        assertEquals(1f, outgoing, 0f)
        val (incomingAfter, outgoingAfter) = AurixBlendEnvelope.gains(0.8f, AurixBlendEnvelope.Character.PUNCH)
        assertEquals(1f, incomingAfter, 0f)
        assertEquals(0f, outgoingAfter, 0f)
    }
}
