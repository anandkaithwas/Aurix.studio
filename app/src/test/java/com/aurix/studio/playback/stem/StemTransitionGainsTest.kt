package com.aurix.studio.playback.stem

import com.aurix.studio.playback.Move
import org.junit.Assert.assertEquals
import org.junit.Test

class StemTransitionGainsTest {
    @Test fun bassSwapTransfersLowEndAroundThePlannedPivot() {
        val before = StemTransitionGains.calculate(Move.BASS_SWAP, 0f, 0.5f, 0f, 1f, null)
        val after = StemTransitionGains.calculate(Move.BASS_SWAP, 1f, 0.5f, 1f, 0f, null)
        assertEquals(1f, before.outgoing.bass, 0.0001f)
        assertEquals(0f, before.incoming.bass, 0.0001f)
        assertEquals(0f, after.outgoing.bass, 0.0001f)
        assertEquals(1f, after.incoming.bass, 0.0001f)
    }

    @Test fun nonBassMovesDoNotAlterBassBalance() {
        val gains = StemTransitionGains.calculate(Move.FILTER_OUT, 0.5f, 0.5f, 0.5f, 0.5f, null)
        assertEquals(1f, gains.outgoing.bass, 0.0001f)
        assertEquals(1f, gains.incoming.bass, 0.0001f)
    }

    @Test fun verifiedVocalOverlapDucksOnlyIncomingVocals() {
        val gains = StemTransitionGains.calculate(Move.BLEND, 0.5f, 0.5f, 0.5f, 0.5f, 0.9)
        assertEquals(0.5f, gains.outgoing.vocals, 0.0001f)
        assertEquals(0.275f, gains.incoming.vocals, 0.0001f)
    }

    @Test fun missingOrLowConfidenceVocalEvidenceNeverDucksVocals() {
        val missing = StemTransitionGains.calculate(Move.BLEND, 0.5f, 0.5f, 0.5f, 0.5f, null)
        val lowRisk = StemTransitionGains.calculate(Move.BLEND, 0.5f, 0.5f, 0.5f, 0.5f, 0.2)
        assertEquals(0.5f, missing.incoming.vocals, 0.0001f)
        assertEquals(0.5f, lowRisk.incoming.vocals, 0.0001f)
    }

    @Test fun mutedIncomingDeckHasNoVocalOrMusicGainDuringPreroll() {
        val gains = StemTransitionGains.calculate(Move.BLEND, 0f, 0.5f, 0f, 1f, null)
        assertEquals(0f, gains.incoming.music, 0.0001f)
        assertEquals(0f, gains.incoming.vocals, 0.0001f)
    }
}
