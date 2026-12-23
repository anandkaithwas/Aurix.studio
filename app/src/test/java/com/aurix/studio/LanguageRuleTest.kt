package com.aurix.studio

import com.aurix.studio.data.lang.LanguageRule
import com.aurix.studio.data.lang.LanguageVerdict
import com.aurix.studio.data.lang.LanguageVerdict.NO
import com.aurix.studio.data.lang.LanguageVerdict.UNKNOWN
import com.aurix.studio.data.lang.LanguageVerdict.YES
import com.aurix.studio.data.lang.Remixes
import com.aurix.studio.data.meta.Genres
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Suggestions are in Hindi, Punjabi, Bhojpuri and Haryanvi only: what tells a song's language ([LanguageRule]). */
class LanguageRuleTest {
    private fun of(title: String, vararg artists: String, known: Map<String, LanguageVerdict> = emptyMap()) =
        LanguageRule.of(title, artists.toList()) { known[it] ?: UNKNOWN }

    @Test fun theFourLanguagesAreSuggested() {
        for ((title, artist) in listOf(
            "Kesariya" to "Arijit Singh", "Lover" to "Diljit Dosanjh", "Lollipop Lagelu" to "Pawan Singh", "52 Gaj Ka Daman" to "Renuka Panwar",
            "Tum Hi Ho" to "Arijit Singh, Mithoon", "Softly" to "Karan Aujla", "Filhall" to "B Praak",
        )) assertEquals("$title by $artist", YES, of(title, artist))
        // Nobody known sings these: by their words or script.
        assertEquals(YES, of("Tere Bina Zindagi", "Someone New"))
        assertEquals(YES, of("तेरे बिना", "Someone New"))
        assertEquals(YES, of("ਤੇਰੇ ਬਿਨਾ", "Someone New"))
        assertEquals(YES, of("Saiyan Ji Ke Godi Me", "Nobody Yadav"))
        assertEquals("the artist's own name in Devanagari", YES, of("Song", "पवन सिंह"))
        assertEquals("one of them is enough", YES, of("Hass Hass", "Diljit Dosanjh", "Sia"))
    }

    @Test fun otherLanguagesAreNot() {
        assertEquals("a language the title names, whoever sings", NO, of("Kesariya (Telugu)", "Arijit Singh"))
        assertEquals(NO, of("Tum Hi Ho - Tamil Version", "Arijit Singh"))
        for (t in listOf("நான் ஈ", "నాటు నాటు", "ಕನ್ನಡ ಹಾಡು", "আমার সোনার বাংলা", "강남스타일", "夜に駆ける", "Катюша", "حبيبي")) assertEquals(t, NO, of(t, "Someone"))
        assertEquals(NO, of("Yellow", "Coldplay", known = mapOf("coldplay" to NO)))
        assertEquals("not known yet: not suggested until it is", UNKNOWN, of("Yellow", "Coldplay"))
        assertEquals(UNKNOWN, of("Blinding Lights", "The Weeknd"))
        assertEquals(UNKNOWN, of("Con Te Partirò", "Andrea Bocelli"))
        assertEquals(UNKNOWN, of("Se te nota tu amor", "Lele Pons"))
    }

    /** Remixes, mashups and long mixes are told by their titles; ordinary songs aren't taken for them. */
    @Test fun remixesAreToldByTheirTitles() {
        for (t in listOf("Kesariya (Remix)", "The Breakup Mashup", "Love Mash-Up 2026", "52 Gaj Ka Daman Remix", "Hindi Nonstop DJ Mix", "Non-Stop Party 2026", "Bhojpuri DJ Song", "लव मैशअप", "डीजे रीमिक्स"))
            assertTrue(t, Remixes.named(t))
        for (t in listOf("Kesariya", "Mixed Feelings", "Djinn", "Tum Hi Ho", "Mitti Di Khushboo", "")) assertFalse(t, Remixes.named(t))
        assertTrue(Remixes.nonstop("Punjabi Non Stop Bhangra Mix")); assertFalse(Remixes.nonstop("Kala Chashma (Remix)"))
        assertEquals("another language's stays out", NO, of("Tamil Mashup 2026", "DJ Someone"))
    }

    @Test fun remixesComeBetweenTheSongs() {
        assertEquals(listOf(1, 2, 10, 3, 4, 11, 5), Remixes.weave(listOf(1, 2, 3, 4, 5), listOf(10, 11, 12), 2))
        assertEquals(listOf(1, 10, 2, 3), Remixes.weave(listOf(1, 2, 3), listOf(10), 1))
        assertEquals(listOf(1, 2), Remixes.weave(listOf(1, 2), listOf(10), 0))
        assertEquals(emptyList<Int>(), Remixes.weave(emptyList(), listOf(10), 1))
    }

    /** "Songs, not videos" keeps a radio's remixes and mashups, which have no song version; other uploads still go. */
    @Test fun aRadioAsSongsKeepsItsRemixes() {
        fun s(id: String, title: String, video: Boolean) = com.aurix.studio.data.model.Song(id, title, isVideo = video)
        val r = com.aurix.studio.data.model.NextResult(
            listOf(s("a", "Kesariya", false), s("b", "The Breakup Mashup", true), s("c", "A fan's clip", true), s("d", "Lover", false), s("e", "Deva Deva", true)),
            null, null, emptyMap(), mapOf("e" to s("e2", "Deva Deva", false)),
        )
        assertEquals(listOf("a", "b", "d", "e2"), r.songsOnly().songs.map { it.id })
    }

    @Test fun cardsGoByTheirTitleThenTheirArtists() {
        fun card(title: String, small: String) = LanguageRule.of(title, listOf(small), card = true)
        assertEquals(YES, card("Bollywood Hitlist", "Playlist • YouTube Music"))
        assertEquals(YES, card("My Mix 1", "Arijit Singh, Pritam, Atif Aslam…"))
        assertEquals(YES, card("Rockstar", "Album • Mohit Chauhan"))
        assertEquals(NO, card("Tamil Hits", "Playlist • YouTube Music"))
        assertEquals(NO, card("South Indian Hits", "YouTube Music"))
        assertEquals(UNKNOWN, card("Today's Hits", "YouTube Music"))
        // A phone in Hindi has every card's words in Devanagari.
        assertEquals(UNKNOWN, card("आज के हिट", "प्लेलिस्ट • YouTube Music"))
        assertEquals(YES, card("भोजपुरी हिट", "प्लेलिस्ट • YouTube Music"))
        assertEquals(NO, card("तमिल हिट", "प्लेलिस्ट • YouTube Music"))
    }

    @Test fun anArtistIsLearnedFromTheirSongs() {
        assertEquals(YES, LanguageRule.ofArtist(mapOf("a" to "Bollywood", "b" to "Indian Pop", "c" to "Pop")))
        assertEquals("by the songs' own words", YES, LanguageRule.ofArtist(mapOf("tere bina" to "Worldwide", "pyar hua" to "Worldwide", "x" to "Worldwide")))
        assertEquals(NO, LanguageRule.ofArtist(mapOf("a" to "Tamil", "b" to "Tamil", "c" to "Bollywood")))
        assertEquals(NO, LanguageRule.ofArtist(mapOf("a" to "Pop", "b" to "Dance")))
        assertEquals(null, LanguageRule.ofArtist(emptyMap()))
    }

    @Test fun moodTilesKeepTheFourAndDropTheRest() {
        for (t in listOf("Bollywood & Indian", "Hindi", "Punjabi", "Bhojpuri", "Haryanvi", "Romance", "Party", "Sufi", "Devotional")) assertFalse(t, Genres.isRegional(t))
        for (t in listOf("Tamil", "Telugu", "Bengali", "K-Pop", "Latin", "Arabic")) assertTrue(t, Genres.isRegional(t))
    }
}
