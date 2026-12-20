package com.aurix.studio.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DjSegmentPlannerTest {
    private fun tempo(durationMs: Long = 240_000L) = Tempo(
        bpm = 120.0, confidence = 8.0,
        firstSoundMs = 0, lastSoundMs = durationMs,
        firstBeatMs = 0, outroBeatMs = durationMs - 500,
    )

    private fun shape(values: FloatArray): SongShape = SongShape(values, FloatArray(values.size) { values[it] * 0.7f })

    @Test fun choosesSustainedHighEnergyPhraseAlignedSection() {
        val values = FloatArray(240) { 0.15f }
        // Two high-energy blocks; the later block is intentionally stronger.
        for (i in 64 until 160) values[i] = 0.65f
        for (i in 160 until values.size) values[i] = 0.95f

        val result = DjSegmentPlanner.choose(shape(values), tempo(), 240_000L)
        assertNotNull(result)
        result!!
        assertTrue(result.startMs >= 160_000L)
        assertEquals(DjSegmentPlanner.DEFAULT_LENGTH_MS, result.durationMs)
        assertEquals(0L, result.startMs % 8_000L)
    }

    @Test fun avoidsDetectedOutro() {
        val values = FloatArray(240) { 0.8f }
        for (i in 190 until values.size) values[i] = 0.05f
        val t = tempo().copy(lastSoundMs = 240_000L)
        val result = DjSegmentPlanner.choose(shape(values), t, 240_000L)
        assertNotNull(result)
        assertTrue(result!!.endMs <= 190_000L)
    }

    @Test fun returnsNoSegmentWithoutReliableBeatOrFullShape() {
        val values = FloatArray(240) { 0.8f }
        assertNull(DjSegmentPlanner.choose(null, tempo(), 240_000L))
        assertNull(DjSegmentPlanner.choose(shape(values), tempo().copy(confidence = 1.0), 240_000L))
        assertNull(DjSegmentPlanner.choose(shape(values), tempo(), 30_000L))
    }

    @Test fun rejectsSilentMaterialInsteadOfInventingAHighlight() {
        val values = FloatArray(240) { 0f }
        assertNull(DjSegmentPlanner.choose(shape(values), tempo(), 240_000L))
    }

    @Test fun bestPartExcerptContainsTheMarkerAndStartsOnAPhrase() {
        val result = DjSegmentPlanner.aroundBestPart(120_000L, tempo(), 240_000L)
        assertNotNull(result)
        result!!
        assertTrue(120_000L in result.startMs until result.endMs)
        assertEquals(DjSegmentPlanner.DEFAULT_LENGTH_MS, result.durationMs)
        assertEquals(0L, result.startMs % 8_000L)
        assertTrue(result.startMs >= 8_000L)
    }

    @Test fun bestPartNearTheEndMovesExcerptBackWithoutLosingTheMarker() {
        val result = DjSegmentPlanner.aroundBestPart(225_000L, tempo(), 240_000L)
        assertNotNull(result)
        result!!
        assertTrue(225_000L in result.startMs until result.endMs)
        assertTrue(result.endMs <= 240_000L)
        assertEquals(0L, result.startMs % 8_000L)
    }

    @Test fun rejectsBestPartMarkersOutsideAudibleTrackRange() {
        val t = tempo().copy(firstSoundMs = 10_000L, lastSoundMs = 230_000L)
        assertNull(DjSegmentPlanner.aroundBestPart(9_999L, t, 240_000L))
        assertNull(DjSegmentPlanner.aroundBestPart(230_000L, t, 240_000L))
        assertNull(DjSegmentPlanner.aroundBestPart(240_000L, tempo(), 240_000L))
        assertNull(DjSegmentPlanner.aroundBestPart(-1L, tempo(), 240_000L))
    }

    @Test fun bestPartExcerptRequiresMarkerAndReliableBeatGrid() {
        assertNull(DjSegmentPlanner.aroundBestPart(null, tempo(), 240_000L))
        assertNull(DjSegmentPlanner.aroundBestPart(120_000L, tempo().copy(confidence = 1.0), 240_000L))
    }

    @Test fun bestPartThatNoPhraseAlignedExcerptReachesGivesNone() {
        // The last phrase a 105 s excerpt can start on is 128 s, so it ends at 233 s (its end isn't part of it).
        assertEquals(128_000L, DjSegmentPlanner.aroundBestPart(232_999L, tempo(), 240_000L, 105_000L)?.startMs)
        assertNull(DjSegmentPlanner.aroundBestPart(233_000L, tempo(), 240_000L, 105_000L))
    }

    // ---- What a set plays of a song that hasn't been measured (most streamed ones)

    @Test fun aSongNotMeasuredPlaysAroundItsBestPart() {
        val s = DjSegmentPlanner.pick(90_000L, null, null, 240_000L)!!
        assertEquals(DjSegmentPlanner.DEFAULT_LENGTH_MS, s.durationMs)
        assertTrue(90_000L in s.startMs until s.endMs)
        // Near either end it stays inside the song.
        assertEquals(0L, DjSegmentPlanner.pick(5_000L, null, null, 240_000L)!!.startMs)
        assertEquals(240_000L, DjSegmentPlanner.pick(235_000L, null, null, 240_000L)!!.endMs)
    }

    @Test fun aSongNothingIsKnownOfPlaysItsOpeningNeverTheWholeOfIt() {
        assertEquals(DjSegment(0, DjSegmentPlanner.OPENING_MS, 0.0), DjSegmentPlanner.pick(null, null, null, 300_000L))
        assertNull("a short one plays whole", DjSegmentPlanner.pick(null, null, null, 130_000L))
    }

    @Test fun measuredItIsStillPlacedOnTheBeat() {
        assertEquals(DjSegmentPlanner.aroundBestPart(120_000L, tempo(), 240_000L), DjSegmentPlanner.pick(120_000L, null, tempo(), 240_000L))
    }

    @Test fun aSongAlreadyPlayingIsOnlyLeftEarlier() {
        val best = DjSegment(60_000, 135_000, 1.0)
        // The set's first song, from its top: on to the end of its best part.
        assertEquals(best, DjSegmentPlanner.whilePlaying(best, DjSegment(0, 120_000, 0.0), 4_000, 300_000))
        // One that came in at its best part isn't changed under way.
        assertEquals(best, DjSegmentPlanner.whilePlaying(DjSegment(0, 75_000, 1.0), best, 70_000, 300_000))
        // Switched on when the best part is over: left soon.
        assertEquals(200_000 + DjSegmentPlanner.GOES_ON_MS, DjSegmentPlanner.whilePlaying(best, null, 200_000, 300_000)!!.endMs)
        // Close to its end anyway: it plays out. Sought past its excerpt by the listener: so does that.
        assertNull(DjSegmentPlanner.whilePlaying(best, null, 260_000, 300_000))
        assertEquals(best, DjSegmentPlanner.whilePlaying(best, best, 200_000, 300_000))
    }
}
