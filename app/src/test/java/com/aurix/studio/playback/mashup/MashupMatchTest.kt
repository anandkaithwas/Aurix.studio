package com.aurix.studio.playback.mashup

import com.aurix.studio.playback.MusicKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which songs are suggested to go with the first one of a mashup, and what's said about them. */
class MashupMatchTest {
    private val aMinor = MusicKey(9, true)
    private val first = SongFacts(96.0, aMinor, 0.6f, "Pop", "hindi", setOf("one"))

    @Test fun theSameBeatAndKeyIsAGreatMatch() {
        val m = MashupMatch.of(first, first.copy(bpm = 97.0, artists = setOf("two")), similar = 0.9)
        assertEquals(MashupMatch.Grade.GREAT, m.grade)
        assertEquals(BeatFit.SAME, m.beat)
        assertEquals(KeyFit.SAME, m.key)
        assertTrue(m.sameGenre && m.sameLanguage && m.sameEnergy)
        assertFalse(m.sameArtist)
    }

    @Test fun halfAndDoubleTempoCountAsTheSameBeat() {
        assertEquals(BeatFit.SAME, MashupMatch.of(first, first.copy(bpm = 192.0)).beat)
        assertEquals(BeatFit.SAME, MashupMatch.of(first, first.copy(bpm = 48.0)).beat)
    }

    /** What's said here is what the mashup then does: layered up to a tenth each way, turn about beyond that. */
    @Test fun speedsMeetAsFarAsTheMashupStretchesThem() {
        assertEquals(BeatFit.MEETS, MashupMatch.of(first, first.copy(bpm = 96.0 * 1.2)).beat)
        val apart = MashupMatch.of(first, first.copy(bpm = 96.0 * 1.25))
        assertEquals(BeatFit.APART, apart.beat)
        assertEquals("however much else agrees", MashupMatch.Grade.ROUGH, apart.grade)
    }

    @Test fun keysThatCanBeBroughtTogetherAreSaidToBe() {
        assertEquals(KeyFit.SAME, MashupMatch.of(first, first.copy(key = MusicKey(0, false))).key)
        assertEquals(KeyFit.MOVED, MashupMatch.of(first, first.copy(key = MusicKey(10, true))).key)
        assertEquals("not sure enough to say", null, MashupMatch.of(first, first.copy(key = MusicKey(10, true, 0.01f))).key)
    }

    @Test fun nothingReadIsNeitherGoodNorBad() {
        val m = MashupMatch.of(SongFacts(), SongFacts())
        assertEquals(MashupMatch.Grade.UNREAD, m.grade)
        assertEquals(45, m.score)
        assertEquals(0.0, m.known, 1e-9)
        assertEquals("a genre alone doesn't say how it would sound", MashupMatch.Grade.UNREAD, MashupMatch.of(SongFacts(genre = "Pop"), SongFacts(genre = "Pop")).grade)
    }

    @Test fun eachThingCounts() {
        val best = MashupMatch.of(first, first).score
        for (worse in listOf(first.copy(bpm = 108.0), first.copy(genre = "Metal"), first.copy(language = "punjabi"), first.copy(energy = 0.1f), first.copy(artists = setOf("two"))))
            assertTrue("$worse", MashupMatch.of(first, worse).score < best)
        // Keys two semitones each can't mend don't exist in this wheel; a moved key still counts a little less.
        assertTrue(MashupMatch.of(first, first.copy(key = MusicKey(10, true))).score < best)
    }

    @Test fun theBestComeFirstAndSongsTooFarApartLast() {
        val songs = mapOf("apart" to first.copy(bpm = 140.0), "unread" to SongFacts(), "near" to first.copy(bpm = 100.0), "same" to first)
        assertEquals(listOf("same", "near", "unread", "apart"), MashupMatch.ranked(songs.keys.toList()) { MashupMatch.of(first, songs.getValue(it)) }.map { it.first })
    }
}
