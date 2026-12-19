package com.aurix.studio

import com.aurix.studio.data.imports.ImportKeys
import com.aurix.studio.data.imports.LastFmHistory
import com.aurix.studio.data.imports.ParsedPlay
import com.aurix.studio.data.imports.TakeoutHistory
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

/**
 * Bring your history (1.8.1): the files people pick, read as they come: Google Takeout's watch history and
 * Last.fm's pages. The fixtures are small but written as the real files are.
 */
class ImportParsersTest {
    private fun res(name: String) = javaClass.getResourceAsStream("/imports/$name")!!.readBytes()

    @Test fun takeoutKeepsYouTubeMusicPlaysOnly() {
        val plays = ArrayList<ParsedPlay>()
        assertTrue(TakeoutHistory.read("watch-history.json", ByteArrayInputStream(res("watch-history.json"))) { plays += it })
        assertEquals("not YouTube's videos, removed videos or ads", listOf("Blinding Lights", "Tití Me Preguntó", "Africa"), plays.map { it.title })
        assertEquals("fHI8X4OXluQ", plays[0].youtubeId)
        assertEquals("The Weeknd", plays[0].artist)
        assertTrue(plays.all { it.estimated })
        // Newest first: the next play's time caps the one before it.
        assertEquals(4 * 60_000L, plays[1].playedMs)
        assertEquals("a day's gap is no listen", TakeoutHistory.CAP_MS, plays[2].playedMs)
        assertEquals("nothing after it", TakeoutHistory.CAP_MS, plays[0].playedMs)
        assertFalse(TakeoutHistory.read("search-history.json", ByteArrayInputStream("[]".toByteArray())) {})
    }

    @Test fun lastFmPagesAndPaging() = runBlocking {
        val one = LastFmHistory.page(res("lastfm-page1.json").decodeToString())!!
        assertEquals(2, one.totalPages)
        assertEquals("now playing isn't a scrobble", listOf("Paranoid Android", "Airbag"), one.plays.map { it.title })
        assertEquals("Radiohead", one.plays[0].artist)
        assertEquals("OK Computer", one.plays[0].album)
        assertEquals(1_714_557_600_000L, one.plays[0].timestamp)
        assertEquals("the gap to the next scrobble", 280_000L, one.plays[1].playedMs)
        val asked = ArrayList<Int>()
        val all = ArrayList<ParsedPlay>()
        val n = LastFmHistory.readAll({ p -> asked += p; res("lastfm-page$p.json").decodeToString() }, { all += it }, pause = 0)
        assertEquals(listOf(1, 2), asked)
        assertEquals(3, n.plays)
        assertTrue(n.finished)
        val lucky = all.last()
        assertEquals("a page with one scrobble", "Get Lucky (feat. Pharrell Williams & Nile Rodgers)", lucky.title)
        assertEquals("capped across pages", TakeoutHistory.CAP_MS, lucky.playedMs)
        // A page that keeps failing ends the reading with what was read.
        var tries = 0
        val partial = LastFmHistory.readAll({ p -> if (p == 1) res("lastfm-page1.json").decodeToString() else { tries++; throw java.io.IOException("offline") } }, {}, pause = 0)
        assertEquals(2, partial.plays)
        assertEquals(3, tries)
        // It says so, and the next import asks for everything again (not only since the newest scrobble it got).
        assertFalse(partial.finished)
        assertNull(LastFmHistory.fromSeconds(1_714_557_600_000L, lastFinished = false))
        assertEquals(1_714_557_600L, LastFmHistory.fromSeconds(1_714_557_600_000L, lastFinished = true))
        assertNull(LastFmHistory.page("{\"error\":6,\"message\":\"User not found\"}"))
    }

    @Test fun songKeysTieTheSameSongTogether() {
        assertEquals(ImportKeys.songKey("Get Lucky (feat. Pharrell Williams)", "Daft Punk"), ImportKeys.songKey("Get Lucky", "Daft Punk feat. Pharrell Williams"))
        assertEquals(ImportKeys.songKey("Bohemian Rhapsody - Remastered 2011", "Queen"), ImportKeys.songKey("Bohemian Rhapsody", "Queen"))
        assertTrue(ImportKeys.songKey("Blinding Lights", "The Weeknd") != ImportKeys.songKey("Blinding Lights", "Some Cover Band"))
        assertEquals("Simon & Garfunkel", ImportKeys.mainArtist("Simon & Garfunkel"))
        assertEquals("a comma is part of a name", "Earth, Wind & Fire", ImportKeys.mainArtist("Earth, Wind & Fire"))
        assertEquals("The Weeknd", ImportKeys.mainArtist("The Weeknd - Topic"))
        assertEquals(setOf("live"), ImportKeys.versionMarks("Hotel California - Live On MTV, 1994"))
        assertEquals(setOf("remaster"), ImportKeys.versionMarks("Hey Jude - Remastered 2015"))
        assertEquals("a song called Live Forever isn't live", emptySet<String>(), ImportKeys.versionMarks("Live Forever"))
        assertEquals(setOf("rerecorded"), ImportKeys.versionMarks("Love Story (Taylor's Version)"))
        assertEquals("Original Mix is the song", emptySet<String>(), ImportKeys.versionMarks("Strobe - Original Mix"))
    }
}
