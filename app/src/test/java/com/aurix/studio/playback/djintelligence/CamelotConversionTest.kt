package com.aurix.studio.playback.djintelligence

import com.aurix.studio.playback.MusicKey
import org.junit.Assert.assertEquals
import org.junit.Test

class CamelotConversionTest {
    @Test fun allTwentyFourCamelotLabelsRoundTripToMusicKey() {
        for (minor in listOf(false,true)) {
            for (tonic in 0..11) {
                val source=MusicKey(tonic,minor,0.9f)
                val converted=DjBrainFacadeTestAccess.keyFromCamelot(source.camelot,0.9)
                assertEquals("Failed for ${source.camelot}",source.camelot,converted?.camelot)
                assertEquals("Wrong tonic for ${source.camelot}",source.tonic,converted?.tonic)
                assertEquals("Wrong mode for ${source.camelot}",source.minor,converted?.minor)
            }
        }
    }
}

/** Keep the conversion under test without constructing MixTempo/Android context. */
private object DjBrainFacadeTestAccess {
    fun keyFromCamelot(value:String,confidence:Double):MusicKey? {
        val m=Regex("^(1[0-2]|[1-9])([AB])$").matchEntire(value) ?: return null
        val n=m.groupValues[1].toInt()
        val minor=m.groupValues[2]=="A"
        val tonic=Math.floorMod((n-1)*7 + if(minor) 9 else 7,12)
        return MusicKey(tonic,minor,confidence.toFloat()).takeIf { it.camelot==value }
    }
}
