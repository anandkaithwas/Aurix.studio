package com.aurix.studio.playback.stem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StemActivitySnapshotTest {
    private fun snapshot(
        verified: Boolean = true,
        aVoice: Float = 0.2f,
        bVoice: Float = 0.1f,
        aBass: Float = 0.3f,
        bBass: Float = 0.15f
    ) = StemActivitySnapshot(
        capturedAtNanos = 1L,
        sampleRate = 48_000,
        deckA = true,
        deckB = true,
        deckAVocalRms = aVoice,
        deckAInstrumentalRms = 0.4f,
        deckABassRms = aBass,
        deckBVocalRms = bVoice,
        deckBInstrumentalRms = 0.35f,
        deckBBassRms = bBass,
        underflowFrames = 0L,
        verified = verified
    )

    @Test fun vocalOverlapRiskRequiresVerifiedTwoDeckMeasurement() {
        assertEquals(0.5, snapshot().vocalOverlapRisk()!!, 0.0001)
        assertNull(snapshot(verified = false).vocalOverlapRisk())
    }

    @Test fun bassOverlapRiskUsesMeasuredLowFrequencyEnergy() {
        assertEquals(0.5, snapshot().bassOverlapRisk()!!, 0.0001)
        assertNull(snapshot(verified = false).bassOverlapRisk())
    }

    @Test fun missingDeckCannotBeTreatedAsVerifiedOverlapEvidence() {
        val singleDeck = snapshot().copy(deckB = false)
        assertNull(singleDeck.vocalOverlapRisk())
        assertNull(singleDeck.bassOverlapRisk())
    }
}
