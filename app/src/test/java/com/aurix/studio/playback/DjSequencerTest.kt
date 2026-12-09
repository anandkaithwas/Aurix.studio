package com.aurix.studio.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DjSequencerTest {
    private fun track(
        id: String,
        bpm: Double? = 120.0,
        loudness: Float? = -12f,
        artist: String? = id,
    ) = DjTrack(id, null, bpm, loudness, artist)

    @Test fun tempoGapTreatsHalfAndDoubleTimeAsEquivalent() {
        assertEquals(0.0, DjSequencer.tempoGap(85.0, 170.0)!!, 1e-9)
        assertEquals(0.0, DjSequencer.tempoGap(170.0, 85.0)!!, 1e-9)
    }

    @Test fun invalidTemposAreUnknownRatherThanNanScores() {
        assertNull(DjSequencer.tempoGap(Double.NaN, 120.0))
        assertNull(DjSequencer.tempoGap(120.0, Double.POSITIVE_INFINITY))
        assertNull(DjSequencer.tempoGap(0.0, 120.0))

        val score = DjSequencer.step(track("a", Double.NaN), track("b", Double.POSITIVE_INFINITY),
            0.5, 0.5, 1, 2, DjFlow.STEADY)
        assertTrue(score.isFinite())
    }

    @Test fun invalidLoudnessAndTempoCountAsUnknownEnergy() {
        val values = DjSequencer.energies(listOf(
            track("playing"),
            track("invalid", bpm = Double.NaN, loudness = Float.NaN),
            track("quiet", bpm = 100.0, loudness = -18f),
            track("loud", bpm = 130.0, loudness = -8f),
        ))
        assertEquals(4, values.size)
        assertEquals(0.5, values[1], 0.0)
        assertTrue(values.all { it.isFinite() && it in 0.0..1.0 })
    }

    @Test fun sequencingRemainsStableWhenSomeAnalysisIsInvalid() {
        val start = track("start")
        val tracks = listOf(
            track("bad", bpm = Double.NaN, loudness = Float.NaN),
            track("next", bpm = 121.0, loudness = -11f),
            track("last", bpm = 126.0, loudness = -9f),
        )
        val ordered = DjSequencer.order(start, tracks, DjFlow.BUILD)
        assertEquals(tracks.size, ordered.size)
        assertEquals(tracks.map { it.id }.toSet(), ordered.map { it.id }.toSet())
        assertFalse(ordered.any { it.id == "start" })
    }

    @Test fun oneAnalysedTrackIsNeverPromotedBehindAnUnanalysedLead() {
        val only = track("only")
        val unknownA = null
        val unknownB = null
        assertNull(DjSequencer.newSet(track("start"), listOf(only, unknownA, unknownB), DjFlow.STEADY, java.util.Random(1)))
        assertEquals(
            listOf(2, 0, 1),
            DjSequencer.newSet(track("start"), listOf(unknownA, unknownB, only), DjFlow.STEADY, java.util.Random(1)),
        )
    }

    @Test fun newSetWithoutAnalysisCanStillShuffleTheWindow() {
        val result = DjSequencer.newSet(null, listOf(null, null, null), DjFlow.STEADY, java.util.Random(4))
        assertEquals(3, result!!.size)
        assertEquals((0..2).toSet(), result.toSet())
        assertTrue(result.first() != 0)
    }
}
