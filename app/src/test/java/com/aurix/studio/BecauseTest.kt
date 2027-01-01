package com.aurix.studio

import com.aurix.studio.data.foryou.Because
import com.aurix.studio.data.foryou.BecauseRules
import com.aurix.studio.data.foryou.ForYou
import com.aurix.studio.data.lastfm.LastFm
import com.aurix.studio.data.local.VideoPlaces
import com.aurix.studio.data.model.ArtistRef
import com.aurix.studio.data.model.Song
import com.aurix.studio.data.prefs.HomeSectionConfig
import com.aurix.studio.data.prefs.HomeSections
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Because you played" and "Playlists for you": what they start from and keep to. */
class BecauseTest {
    private val day = 86_400_000L
    private val now = 1_000 * day
    private fun song(id: String, artist: String) = Song(id, "Song $id", listOf(ArtistRef(artist)), durationSec = 200)
    private val songs = listOf(song("a", "Arijit Singh"), song("a2", "Arijit Singh"), song("p", "Pawan Singh"), song("d", "Diljit Dosanjh"), song("x", "")).associateBy { it.id }
    private fun play(id: String, daysAgo: Double, heard: Double = 1.0) = BecauseRules.Play(id, now - (daysAgo * day).toLong(), heard)

    @Test fun theLastSongListenedToComesFirstThenOneBySomeoneElse() {
        val plays = listOf(play("p", 3.0), play("p", 4.0), play("d", 5.0), play("a2", 2.0), play("a", 1.0), play("d", 0.1, heard = 0.1))
        assertEquals("one skipped after a moment says nothing", listOf("a", "p"), BecauseRules.seeds(plays, songs, now, 0).map { it.id })
        assertEquals("another one the next time", listOf("a", "d"), BecauseRules.seeds(plays, songs, now, 1).map { it.id })
        assertEquals(listOf("a", "p"), BecauseRules.seeds(plays, songs, now, 2).map { it.id })
    }

    @Test fun withoutListeningThereIsNone() {
        assertTrue(BecauseRules.seeds(emptyList(), songs, now, 3).isEmpty())
        assertTrue("long ago, or by nobody known", BecauseRules.seeds(listOf(play("a", 60.0), play("x", 1.0)), songs, now, 0).isEmpty())
        assertEquals("one song makes one shelf", listOf("a"), BecauseRules.seeds(listOf(play("a", 1.0)), songs, now, 0).map { it.id })
    }

    @Test fun aShelfIsntNamedAfterTheFilmToo() {
        assertEquals("Kesariya", BecauseRules.short("Kesariya (From \"Brahmastra\")"))
        assertEquals("Chaleya (Arabic Version)", BecauseRules.short("Chaleya (Arabic Version) [feat. Someone]"))
        assertEquals("Lover", BecauseRules.short("Lover"))
    }

    @Test fun noArtistFillsAShelf() {
        val all = (1..5).map { song("a$it", "Arijit Singh") } + song("p", "Pawan Singh")
        assertEquals(listOf("a1", "a2", "p"), BecauseRules.spread(all, 10, each = 2).map { it.id })
        assertEquals(1, BecauseRules.spread(all, 1, each = 2).size)
    }

    @Test fun otherServicesNamesAreTakenInTurnWithoutTheArtist() =
        assertEquals(listOf("Atif Aslam", "Jubin Nautiyal", "Darshan Raval"), BecauseRules.beside("Arijit Singh", listOf(listOf("Atif Aslam", "arijit singh", "Darshan Raval"), listOf("Jubin Nautiyal", "JUBIN NAUTIYAL", "KK")), 3))

    @Test fun theMostPlayedArtistsPlaylistsAreAlwaysThere() {
        val loved = ('a'..'j').map { "$it" }
        val seen = (0..5).map { BecauseRules.around(loved, it) }
        assertTrue(seen.all { it.first() == "a" && it.size == 4 && it.distinct().size == 4 })
        assertEquals("all of them come up", loved.toSet(), seen.flatten().toSet())
        assertEquals(listOf("a", "b"), BecauseRules.around(listOf("a", "b"), 5))
    }

    @Test fun lastFmsAnswerIsRead() {
        fun read(s: String) = LastFm.similarIn(Json.parseToJsonElement(s).jsonObject)
        assertEquals(listOf("Atif Aslam", "KK"), read("""{"similarartists":{"artist":[{"name":"Atif Aslam","match":"1"},{"name":"KK"}],"@attr":{"artist":"Arijit Singh"}}}"""))
        assertTrue(read("""{"similarartists":{}}""").isEmpty() && read("{}").isEmpty())
    }

    @Test fun aHomeArrangedByHandGetsThemOnceUnderHeavyRotation() {
        assertTrue(HomeSections.initial.map { it.key }.containsAll(listOf(HomeSections.BECAUSE, HomeSections.PLAYLISTS)))
        val mine = listOf(HomeSectionConfig(HomeSections.RECENT, "r"), HomeSectionConfig(HomeSections.ON_REPEAT, "o"), HomeSectionConfig(HomeSections.LIKED, "l"))
        val add = listOf(HomeSectionConfig(HomeSections.BECAUSE, "b"), HomeSectionConfig(HomeSections.PLAYLISTS, "p"))
        assertEquals(listOf(HomeSections.RECENT, HomeSections.ON_REPEAT, HomeSections.BECAUSE, HomeSections.PLAYLISTS, HomeSections.LIKED), HomeSections.withNewSections(mine, add, HomeSections.ON_REPEAT).map { it.key })
    }

    @Test fun itsQueueTeachesAsAMixsDoes() = assertTrue(ForYou.isMixId("because:1") && Because.isBecause("because:2") && !Because.isBecause("daily:1"))

    @Test fun aVideoOnlyLookedIntoIsntWatched() {
        assertFalse(VideoPlaces.reallyWatched(12_000, 600_000))
        assertTrue(VideoPlaces.reallyWatched(31_000, 600_000))
        assertTrue("a short one", VideoPlaces.reallyWatched(20_000, 45_000))
        assertFalse("its length not known", VideoPlaces.reallyWatched(10_000, 0))
    }
}
