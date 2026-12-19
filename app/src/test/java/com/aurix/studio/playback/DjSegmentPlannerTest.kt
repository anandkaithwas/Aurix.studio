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
}
