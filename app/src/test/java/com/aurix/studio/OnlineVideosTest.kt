package com.aurix.studio

import com.aurix.studio.data.local.PhoneVideo
import com.aurix.studio.data.local.VideoPlaces
import com.aurix.studio.data.stream.LiveStreamException
import com.aurix.studio.data.stream.SongStreamException
import com.aurix.studio.data.stream.StreamException
import com.aurix.studio.data.video.OnlineVideo
import com.aurix.studio.data.video.OnlineVideos
import com.aurix.studio.data.video.VideoExtras
import com.aurix.studio.data.video.VideoKind
import com.aurix.studio.data.video.VideoPage
import com.aurix.studio.data.video.VideoRules
import com.aurix.studio.data.video.VideoSource
import com.aurix.studio.ui.screens.begunOnline
import com.aurix.studio.ui.video.VideoProblems
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** YouTube on the video side: what its page opens on, search, and what's like a video, without the network. */
class OnlineVideosTest {
    private fun v(id: String, at: Long = 0, live: Boolean = false) = OnlineVideo(id, "Video $id", "Channel", seconds = 60, at = at, live = live)

    private class Source : VideoSource {
        val asked = ArrayList<List<String>>()
        var answer: suspend (List<String>) -> VideoPage = { q -> VideoPage(q.map { listOf(OnlineVideo("$it-1", it), OnlineVideo("$it-2", it)) }, listOf("rest")) }
        var rest: suspend () -> VideoPage = { VideoPage(listOf(listOf(OnlineVideo("rest-1", "rest"))), emptyList()) }
        override suspend fun search(queries: List<String>): VideoPage { asked += queries; return answer(queries) }
        override suspend fun more(next: List<Any>) = rest()
        override suspend fun suggestions(text: String) = listOf(text)
        var like: List<OnlineVideo> = emptyList(); var extrasAsked = 0
        override suspend fun extras(id: String): VideoExtras { extrasAsked++; return VideoExtras(like, emptyList()) }
    }

    private class Searches(override var searches: List<String> = emptyList()) : OnlineVideos.Recents

    private var now = 10_000_000_000L
    private val source = Source()
    private val recents = Searches()
    private val videos by lazy { OnlineVideos(source, CoroutineScope(Dispatchers.Unconfined), recents) { now } }

    @Test fun whatIsAskedForIsInTheAppsLanguagesAndNotOnlyMusic() {
        VideoKind.entries.filter { it != VideoKind.ALL }.forEach { assertTrue(it.name, it.searches.isNotEmpty()) }
        val all = VideoKind.ALL.asked(0)
        assertEquals(VideoKind.MIXED.size, all.size)
        assertTrue("another page later", VideoKind.ALL.asked(1) != all)
        assertEquals("the same turn the same page", all, VideoKind.ALL.asked(0))
        assertEquals(1, all.count { it in VideoKind.MUSIC.searches })
    }

    @Test fun listsAreTakenInTurnEachVideoOnce() {
        val a = listOf(v("a"), v("b")); val b = listOf(v("c"), v("a"), v("d"))
        assertEquals(listOf("a", "c", "b", "d"), VideoRules.together(VideoKind.COMEDY, listOf(a, b), 0).map { it.id })
    }

    @Test fun oldNewsIsLeftOutWhileEnoughIsFresh() {
        val day = 86_400L; val t = 1_000 * day
        val fresh = (1..6).map { v("f$it", t - day) }; val old = (1..3).map { v("o$it", t - 40 * day) }
        assertEquals(fresh, VideoRules.together(VideoKind.NEWS, listOf(fresh + old), t))
        assertEquals("too few: all of them", 5, VideoRules.together(VideoKind.NEWS, listOf(fresh.take(2) + old), t).size)
    }

    @Test fun onlyWhatIsOnAirIsLive() {
        val some = listOf(listOf(v("a"), v("b", live = true)))
        assertEquals(listOf("b"), VideoRules.together(VideoKind.LIVE, some, 0).map { it.id })
        assertEquals(listOf("a"), VideoRules.together(VideoKind.COMEDY, some, 0).map { it.id })
    }

    @Test fun aKindIsAskedOnceAndGoneBackTo() {
        videos.open(); videos.kind(VideoKind.NEWS); videos.kind(VideoKind.ALL); videos.open()
        assertEquals(2, source.asked.size)
        now += 31 * 60_000
        videos.kind(VideoKind.NEWS)
        assertEquals("half an hour later the news is asked for again", 3, source.asked.size)
    }

    @Test fun searchLeavesNothingOutAndIsRemembered() {
        videos.open()
        source.answer = { VideoPage(listOf(listOf(v("x", live = true), v("y"))), emptyList()) }
        videos.search("  tamil news "); videos.search("gol gappe"); videos.search("Tamil News")
        assertEquals(listOf("x", "y"), videos.feed.value.videos?.map { it.id })
        assertEquals("Tamil News", videos.feed.value.query)
        assertEquals(listOf("Tamil News", "gol gappe"), recents.searches)
        videos.forget("gol gappe")
        assertEquals(listOf("Tamil News"), videos.searches.value)
        videos.endSearch()
        assertNull(videos.feed.value.query)
        assertEquals("back to what was there, not asked again", 4, source.asked.size)
    }

    @Test fun theLastEightSearchesAreKept() {
        (1..12).forEach { videos.search("s$it") }
        assertEquals((12 downTo 5).map { "s$it" }, recents.searches)
    }

    @Test fun moreComesAfterAndThenItEnds() {
        videos.search("a"); videos.more()
        assertEquals(listOf("a-1", "a-2", "rest-1"), videos.feed.value.videos?.map { it.id })
        assertTrue(videos.feed.value.ended)
        videos.more()
        assertEquals(3, videos.feed.value.videos?.size)
    }

    @Test fun withoutAnAnswerWhatIsThereStaysAndItCanBeAskedAgain() {
        source.answer = { throw IOException("offline") }
        videos.open()
        assertTrue(videos.feed.value.failed)
        source.answer = { q -> VideoPage(listOf(listOf(OnlineVideo("1", q.first()))), listOf("rest")) }
        videos.again()
        assertEquals(1, videos.feed.value.videos?.size)
        val rest = source.rest
        source.rest = { throw IOException("offline") }
        videos.more()
        assertTrue(videos.feed.value.stuck); assertFalse(videos.feed.value.adding)
        assertEquals(1, videos.feed.value.videos?.size)
        source.rest = rest
        videos.more()
        assertFalse(videos.feed.value.stuck)
        assertEquals(2, videos.feed.value.videos?.size)
    }

    @Test fun aLateAnswerDoesNotCoverTheNewOne() {
        val late = CompletableDeferred<VideoPage>()
        source.answer = { late.await() }
        videos.search("slow")
        source.answer = { VideoPage(listOf(listOf(v("new"))), emptyList()) }
        videos.search("new")
        late.complete(VideoPage(listOf(listOf(v("slow"))), emptyList()))
        assertEquals(listOf("new"), videos.feed.value.videos?.map { it.id })
    }

    @Test fun thePlayerTakesItAsOneOfItsOwn() {
        val p = PhoneVideo.of(OnlineVideo("dQw4w9WgXcQ", "Ep. 4 of 10. The end", "Someone", seconds = 65))
        assertEquals("dQw4w9WgXcQ", p.online)
        assertEquals("nothing of its title is taken for a file's ending", "Ep. 4 of 10. The end", p.title)
        assertEquals("prism://watch/dQw4w9WgXcQ", p.key)
        assertTrue("apart from Android's numbers and a file's opened by hand", p.id < -1)
        assertNull(PhoneVideo(3, "a.mp4", "", 0, 0, 0, 0, 0).online)
        assertEquals("abc", OnlineVideo.idOf("prism://watch/abc?x=1"))
        assertNull(OnlineVideo.idOf("prism://video/abc"))
    }

    @Test fun whatWasBegunComesBackWithItsPicture() {
        val at = VideoPlaces.Place("prism://watch/abc", 30_000, 60_000, 5, title = "T", channel = "C", picture = "p")
        val begun = begunOnline(listOf(at, at.copy(key = "prism://watch/seen", positionMs = 0), at.copy(key = "7:900")))
        assertEquals(listOf(OnlineVideo("abc", "T", "C", "p", 60) to 0.5f), begun)
    }

    @Test fun whatIsLikeTheLastVideoWatchedLeavesOutWhatWasSeen() {
        source.like = listOf(v("seen"), v("b"), v("c", live = true), v("d"), v("e"))
        videos.becauseOf(listOf("last" to "Title", "seen" to "Old"))
        assertEquals("last" to "Title", videos.because.value?.let { it.id to it.of })
        assertEquals(listOf("b", "d", "e"), videos.because.value?.videos?.map { it.id })
        videos.becauseOf(listOf("last" to "Title"))
        assertEquals("asked once", 1, source.extrasAsked)
        source.like = listOf(v("b"))
        videos.becauseOf(listOf("other" to "T"))
        assertNull("too few", videos.because.value)
    }

    @Test fun whatYouTubeRefusesIsntAskedAgainButTheNetworkIs() {
        fun refused(e: Throwable) = VideoProblems.refused(generateSequence(e) { it.cause }.toList())
        assertTrue(refused(SongStreamException("x", "private", StreamException("private"))))
        assertTrue("it's on air", refused(IOException(LiveStreamException("x"))))
        assertFalse("the connection", refused(SongStreamException("x", "offline", StreamException("offline", IOException("no route")))))
        assertFalse(refused(IOException("timeout")))
    }

    @Test fun heightsAreOfferedOnceTheTallestFirst() = assertEquals(listOf(2160, 1080, 360), VideoRules.heights(listOf(360, 1080, 1080, 0, 2160)))
}
