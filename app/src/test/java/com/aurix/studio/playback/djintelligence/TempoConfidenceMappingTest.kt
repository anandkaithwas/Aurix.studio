package com.aurix.studio.playback.djintelligence

import com.aurix.studio.playback.Tempo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TempoConfidenceMappingTest {
    @Test fun nativeSteadyThresholdMapsToRuntimeSyncGate() {
        assertEquals(0.65, tempoConfidence01(Tempo.MIN_CONFIDENCE), 0.0001)
        assertEquals(0.0, tempoConfidence01(null), 0.0)
        assertEquals(0.0, tempoConfidence01(Double.NaN), 0.0)
    }

    @Test fun strongerNativeConfidenceScalesMonotonicallyToOne() {
        val below = tempoConfidence01(2.0)
        val steady = tempoConfidence01(Tempo.MIN_CONFIDENCE)
        val strong = tempoConfidence01(8.0)
        assertEquals(1.0, strong, 0.0001)
        assertTrue(below < steady)
        assertTrue(steady < strong)
    }
}
