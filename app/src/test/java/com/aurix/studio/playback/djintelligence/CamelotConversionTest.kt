package com.aurix.studio.playback.djintelligence

import com.aurix.studio.playback.MusicKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CamelotConversionTest {
    @Test fun allTwentyFourCamelotLabelsRoundTripToMusicKey() {
        for (minor in listOf(false, true)) {
            for (tonic in 0..11) {
                val source = MusicKey(tonic, minor, 0.9f)
                val converted = musicKeyFromCamelot(source.camelot, 0.9)
                assertEquals("Wrong tonic for ${source.camelot}", source.tonic, converted?.tonic)
                assertEquals("Wrong mode for ${source.camelot}", source.minor, converted?.minor)
                assertEquals("Wrong Camelot label for ${source.camelot}", source.camelot, converted?.camelot)
            }
        }
    }

    @Test fun malformedCamelotLabelsAreRejected() {
        assertNull(musicKeyFromCamelot("13A", 0.9))
        assertNull(musicKeyFromCamelot("8C", 0.9))
        assertNull(musicKeyFromCamelot("A8", 0.9))
    }
}
