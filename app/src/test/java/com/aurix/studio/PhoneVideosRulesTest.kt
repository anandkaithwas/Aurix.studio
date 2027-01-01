package com.aurix.studio

import androidx.media3.common.PlaybackException
import com.aurix.studio.data.local.PhoneVideo
import com.aurix.studio.data.local.SubtitleFiles
import com.aurix.studio.data.local.VideoLists
import com.aurix.studio.data.local.VideoPlaces
import com.aurix.studio.data.local.VideoSort
import com.aurix.studio.ui.video.VideoDrag
import com.aurix.studio.ui.video.VideoGestures
import com.aurix.studio.ui.video.VideoProblem
import com.aurix.studio.ui.video.VideoProblems
import com.aurix.studio.ui.video.VideoTap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The phone's videos without a phone: their lists, subtitle files, places to come back to, and the player's gestures. */
class PhoneVideosRulesTest {
    private fun video(id: Long, name: String, folder: String = "external_primary:Movies/", added: Long = id, ms: Long = 60_000, size: Long = 1_000) = PhoneVideo(id, name, folder, ms, size, 1920, 1080, added)

    @Test fun foldersAreByWhereTheFilesAre() {
        val f = VideoLists.folders(listOf(
            video(1, "a.mp4"), video(5, "b.mkv", "external_primary:DCIM/Camera/"), video(3, "c.mp4"),
            // The card's folder of the same name is another one.
            video(2, "d.mp4", "1234-5678:Movies/"),
        ))
        assertEquals(listOf("Camera" to 1, "Movies" to 2, "Movies" to 1), f.map { it.name to it.videos.size })
        assertEquals("the top of the storage", "/", com.aurix.studio.data.local.VideoFolder("external_primary:/", emptyList()).name)
        assertEquals("before Android 10", "Films", com.aurix.studio.data.local.VideoFolder("/storage/emulated/0/Films", emptyList()).name)
    }

    @Test fun partTenComesAfterPartTwo() {
        val v = listOf("Show 10.mkv", "Show 2.mkv", "another.mp4", "Show 1.mkv").mapIndexed { i, n -> video(i.toLong(), n) }
        assertEquals(listOf("another", "Show 1", "Show 2", "Show 10"), VideoLists.sorted(v, VideoSort.NAME).map { it.title })
        assertEquals(listOf(3L, 2L, 1L, 0L), VideoLists.sorted(v, VideoSort.NEWEST).map { it.id })
    }

    @Test fun everyWordTypedHasToBeThere() {
        val v = listOf(video(1, "Holi in Lucknow.mp4"), video(2, "Holi.mp4"), video(3, "x.mp4", "external_primary:Lucknow/"))
        assertEquals(listOf(1L), VideoLists.matching(v, " holi  LUCK ").map { it.id })
        assertEquals(listOf(1L, 3L), VideoLists.matching(v, "lucknow").map { it.id })
        assertEquals(3, VideoLists.matching(v, " ").size)
    }

    @Test fun aSubtitleFileBelongsToTheVideoOfItsName() {
        assertEquals("", SubtitleFiles.labelFor("Film.2020.mkv", "film.2020.srt"))
        assertEquals("hi", SubtitleFiles.labelFor("Film.mkv", "Film.hi.srt"))
        assertNull("another film", SubtitleFiles.labelFor("Film.mkv", "Film 2.srt"))
        assertNull("not a subtitle", SubtitleFiles.labelFor("Film.mkv", "Film.jpg"))
    }

    @Test fun aVideoIsComeBackToUnlessItHasHardlyBegunOrIsOver() {
        val film = 7_200_000L
        assertEquals(0, VideoPlaces.worthKeeping(4_000, film))
        assertEquals(3_000_000, VideoPlaces.worthKeeping(3_000_000, film))
        assertEquals("the credits", 0, VideoPlaces.worthKeeping(film - 60_000, film))
        assertEquals("a short clip's middle counts", 15_000, VideoPlaces.worthKeeping(15_000, 30_000))
        assertEquals(0, VideoPlaces.worthKeeping(28_000, 30_000))
    }

    @Test fun aDragIsReadByItsFirstWayAndItsSide() {
        assertEquals(VideoDrag.SEEK, VideoGestures.dragOf(100f, 1000f, 30f, 10f))
        assertEquals(VideoDrag.BRIGHTNESS, VideoGestures.dragOf(100f, 1000f, 5f, -30f))
        assertEquals(VideoDrag.VOLUME, VideoGestures.dragOf(900f, 1000f, 5f, 30f))
        assertFalse("Android's own Back swipe", VideoGestures.starts(5f, 300f, 1000f, 600f, 40f))
        assertTrue(VideoGestures.starts(500f, 300f, 1000f, 600f, 40f))
    }

    @Test fun seekingAndLevelsStayWithinTheirEnds() {
        assertEquals("half the picture is a minute of a long film", 660_000, VideoGestures.seek(600_000, 500f, 1000f, 7_200_000))
        assertEquals(0, VideoGestures.seek(10_000, -900f, 1000f, 7_200_000))
        assertEquals(20_000, VideoGestures.seek(10_000, 900f, 1000f, 20_000))
        assertEquals(1f, VideoGestures.level(0.5f, -600f, 600f), 0f)
        assertEquals(0f, VideoGestures.level(0.5f, 600f, 600f), 0f)
        assertEquals(listOf(VideoTap.BACK, VideoTap.PLAY, VideoTap.AHEAD), listOf(100f, 500f, 900f).map { VideoGestures.tapOf(it, 1000f) })
    }

    @Test fun whatWentWrongIsSaidForWhatItIs() {
        assertEquals(VideoProblem.GONE, VideoProblems.of(PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND))
        assertEquals(VideoProblem.NO_DECODER, VideoProblems.of(PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED))
        assertEquals(VideoProblem.DAMAGED, VideoProblems.of(PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED))
        assertEquals("Dolby Digital (AC-3)", VideoProblems.name("audio/ac3"))
    }
}
