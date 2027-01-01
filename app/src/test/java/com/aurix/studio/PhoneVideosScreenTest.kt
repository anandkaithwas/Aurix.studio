package com.aurix.studio

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.aurix.studio.data.local.PhoneVideo
import com.aurix.studio.data.local.VideoAccess
import com.aurix.studio.data.local.VideoPlaces
import com.aurix.studio.data.prefs.AppSettings
import com.aurix.studio.data.prefs.ThemeMode
import com.aurix.studio.data.video.BecauseWatched
import com.aurix.studio.data.video.OnlineVideo
import com.aurix.studio.data.video.VideoFeed
import com.aurix.studio.data.video.VideoKind
import androidx.navigation.compose.rememberNavController
import com.aurix.studio.ui.LocalNavigator
import com.aurix.studio.ui.Navigator
import com.aurix.studio.ui.screens.OnlineActions
import com.aurix.studio.ui.screens.OnlineState
import com.aurix.studio.ui.screens.OnlineVideosContent
import com.aurix.studio.ui.screens.PhoneVideosActions
import com.aurix.studio.ui.screens.PhoneVideosContent
import com.aurix.studio.ui.screens.PhoneVideosState
import com.aurix.studio.ui.screens.VideoSides
import com.aurix.studio.ui.theme.AurixTheme
import com.aurix.studio.ui.video.TrackChoice
import com.aurix.studio.ui.video.VideoActions
import com.aurix.studio.ui.video.VideoPlayerContent
import com.aurix.studio.ui.video.VideoProblem
import com.aurix.studio.ui.video.VideoShown
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The phone's videos and their player as they're seen, in every state (pictures in `build/dj-screen/`, `video-*`). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi", application = Application::class)
class PhoneVideosScreenTest {
    @get:Rule val compose = createComposeRule()

    private val camera = "external_primary:DCIM/Camera/"
    private val videos = listOf(
        PhoneVideo(1, "Shaadi sangeet highlights, full evening with everyone.mp4", camera, 754_000, 812_000_000, 1920, 1080, 50),
        PhoneVideo(2, "VID_20261224_201512.mp4", camera, 31_000, 64_000_000, 1080, 1920, 49),
        PhoneVideo(3, "Ganga aarti.mkv", "external_primary:Movies/", 5_412_000, 2_900_000_000, 3840, 2160, 40),
        PhoneVideo(4, "Status.mp4", "external_primary:WhatsApp/Media/WhatsApp Video/", 29_000, 4_000_000, 640, 360, 30),
    )
    private val place = VideoPlaces.Place(videos[2].key, 1_860_000, 5_412_000, 9)

    private fun show(name: String, mode: ThemeMode = ThemeMode.DARK, fontScale: Float = 1f, content: @Composable () -> Unit) {
        compose.setContent {
            val d = LocalDensity.current
            AurixTheme(AppSettings(themeMode = mode, reduceMotion = true), artworkColor = null) {
                CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale), LocalNavigator provides Navigator(rememberNavController(), openPlayer = {})) { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() } }
            }
        }
        shot(name)
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        val dir = File("build/dj-screen").apply { mkdirs() }
        File(dir, "video-$name.png").outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Composable private fun Page(s: PhoneVideosState, act: PhoneVideosActions = PhoneVideosActions()) = PhoneVideosContent(s, act, 0.dp, {}) { VideoSides(false) {} }

    @Test fun theFoldersAndTheVideoLeftLast() {
        var opened: String? = null; var played: Pair<PhoneVideo, List<PhoneVideo>>? = null
        show("folders") { Page(PhoneVideosState(videos = videos, places = listOf(place)), PhoneVideosActions(open = { opened = it }, play = { v, l -> played = v to l })) }
        compose.onNodeWithTag("videoContinue").performClick()
        assertEquals(videos[2], played?.first)
        compose.onNodeWithTag("videoFolder:Camera").performScrollTo().performClick()
        assertEquals(camera, opened)
    }

    @Test fun theFoldersInTheLight() = show("folders-light", ThemeMode.LIGHT) { Page(PhoneVideosState(videos = videos, places = listOf(place))) }

    @Test fun aFolderListsItsVideosAndPlaysThroughThem() {
        var played: Pair<PhoneVideo, List<PhoneVideo>>? = null
        show("folder") { Page(PhoneVideosState(videos = videos, folder = camera, places = listOf(VideoPlaces.Place(videos[0].key, 300_000, 754_000, 1))), PhoneVideosActions(play = { v, l -> played = v to l })) }
        compose.onNodeWithTag("phoneVideo:2").performClick()
        assertEquals(videos[1] to videos.take(2), played)
    }

    @Test fun withoutAccessItAsks() {
        var asked = 0
        show("allow") { Page(PhoneVideosState(VideoAccess.NONE), PhoneVideosActions(allow = { asked++ })) }
        compose.onNodeWithText(tr(R.string.lock_screen_allow)).performClick()
        assertEquals(1, asked)
    }

    @Test fun onlySomeAllowed() {
        show("some") { Page(PhoneVideosState(VideoAccess.SOME, videos.take(1))) }
        compose.onNodeWithText(tr(R.string.pv_pick_more)).assertIsDisplayed()
    }

    @Test fun noneYet() { show("none") { Page(PhoneVideosState(videos = emptyList())) }; compose.onNodeWithText(tr(R.string.pv_none)).assertIsDisplayed() }

    @Test fun nothingFound() { show("no-match") { Page(PhoneVideosState(videos = videos, query = "zzz")) }; compose.onNodeWithText(tr(R.string.pv_none_found, "zzz")).assertIsDisplayed() }

    @Config(qualifiers = "w320dp-h640dp-xhdpi")
    @Test fun aSmallPhoneWithLargeText() = show("folders-320-large-text", fontScale = 1.5f) { Page(PhoneVideosState(videos = videos, places = listOf(place))) }

    @Config(qualifiers = "w1000dp-h640dp-land-xhdpi")
    @Test fun aTablet() = show("tablet") { Page(PhoneVideosState(videos = videos, folder = "", places = listOf(place))) }

    // ---- The player

    private val film = VideoShown(
        "Ganga aarti", playing = false, durationMs = 5_412_000, hasPrevious = false, hasNext = true, canFloat = true,
        subtitles = listOf(TrackChoice("Hindi", true) {}, TrackChoice("English", false) {}), sounds = listOf(TrackChoice("Hindi", true) {}, TrackChoice("English · 5.1", false) {}),
    )

    @Composable private fun Sky() = Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFFFFC48A), Color(0xFF7A4B86), Color(0xFFE9F1F5)))))

    @Config(qualifiers = "w780dp-h360dp-land-xhdpi")
    @Test fun thePlayerOnItsSide() {
        val sought = ArrayList<Long>(); var toggled = 0; var level = -1f
        show("player", ThemeMode.LIGHT) { VideoPlayerContent(film, { 1_860_000 }, VideoActions(seekTo = { sought += it }, toggle = { toggled++ }, setVolume = { level = it })) { Sky() } }
        compose.onNodeWithTag("videoPrevious").assertIsNotEnabled()
        compose.onNodeWithTag("videoPlay").performClick()
        assertEquals(1, toggled)
        val g = compose.onNodeWithTag("videoGestures")
        g.performTouchInput { doubleClick(Offset(width * 0.9f, height * 0.4f)) }
        compose.waitForIdle()
        assertEquals("ten seconds on", 1_870_000L, sought.last())
        g.performTouchInput { swipe(Offset(width * 0.3f, height * 0.3f), Offset(width * 0.2f, height * 0.3f), 200) }
        compose.waitForIdle()
        assertTrue("$sought", sought.last() in 1_840_000L..1_855_000L)
        g.performTouchInput { swipe(Offset(width * 0.8f, height * 0.6f), Offset(width * 0.8f, height * 0.3f), 200) }
        compose.waitForIdle()
        assertTrue("$level", level > 0.8f)
    }

    @Test fun thePlayerUpright() {
        show("player-upright") { VideoPlayerContent(film, { 1_860_000 }, VideoActions()) { Sky() } }
        compose.onNodeWithTag("videoSubtitles").performClick()
        shot("player-subtitles")
        compose.onNodeWithTag("videoSubtitleFile").assertIsDisplayed()
    }

    @Config(qualifiers = "w320dp-h533dp-xhdpi")
    @Test fun thePlayerOnASmallPhoneWithLargeText() = show("player-320-large-text", fontScale = 1.5f) { VideoPlayerContent(film.copy(undecoded = "Dolby Digital (AC-3)"), { 1_860_000 }, VideoActions()) { Sky() } }

    @Test fun lockedNothingButTheLockAnswers() {
        var sought = 0
        show("player-open") { VideoPlayerContent(film, { 0 }, VideoActions(seekTo = { sought++ })) { Sky() } }
        compose.onNodeWithTag("videoLock").performClick()
        shot("player-locked")
        compose.onNodeWithTag("videoGestures").performTouchInput { swipe(Offset(width * 0.3f, height * 0.3f), Offset(width * 0.8f, height * 0.3f), 200) }
        compose.waitForIdle()
        assertEquals(0, sought)
        compose.onNodeWithTag("videoUnlock").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("videoPlay").assertIsDisplayed()
    }

    @Config(qualifiers = "w780dp-h360dp-land-xhdpi")
    @Test fun aFormatThePhoneDoesNotKnow() {
        show("player-problem") { VideoPlayerContent(film.copy(problem = VideoProblem.NO_DECODER, undecoded = "VC-1"), { 0 }, VideoActions()) { } }
        compose.onNodeWithText(tr(R.string.pv_no_decoder, "VC-1")).assertIsDisplayed()
        compose.onNodeWithTag("videoBack").assertIsDisplayed()
    }

    @Test fun whileItOpens() = show("player-opening") { VideoPlayerContent(film.copy(buffering = true), { 0 }, VideoActions()) { } }

    // ---- YouTube, on the same side

    private val online = listOf(
        OnlineVideo("aaaaaaaaaaa", "आज की बड़ी ख़बरें: देश और दुनिया की पूरी जानकारी एक साथ, सुबह से शाम तक", "Aaj Samachar", seconds = 1_325, views = 1_240_000, age = "3 hours ago"),
        OnlineVideo("bbbbbbbbbbb", "Live: evening aarti from the ghat", "Kashi Darshan", live = true, views = 8_210),
        OnlineVideo("ccccccccccc", "Ghar ki dal tadka", "Rasoi", seconds = 412, views = 53_000, age = "2 weeks ago"),
    )

    @Composable private fun Tube(s: OnlineState, act: OnlineActions = OnlineActions()) = OnlineVideosContent(s, act, 0.dp, {}) { VideoSides(true) {} }

    private val front = OnlineState(VideoFeed(videos = online, ended = true), begun = listOf(online[2] to 0.4f, online[0] to 0.7f))

    @Test fun youTubesFront() {
        var played: Pair<OnlineVideo, List<OnlineVideo>>? = null; var kind: VideoKind? = null
        show("youtube") { Tube(front, OnlineActions(play = { v, l -> played = v to l }, kind = { kind = it })) }
        compose.onNodeWithTag("onlineBegun").assertIsDisplayed()
        compose.onNodeWithTag("videoKind:COMEDY").performScrollTo().performClick()
        assertEquals(VideoKind.COMEDY, kind)
        compose.onNodeWithTag("onlineVideo:aaaaaaaaaaa").performClick()
        assertEquals(online[0] to online, played)
    }

    @Test fun youTubesFrontInTheLight() = show("youtube-light", ThemeMode.LIGHT) { Tube(front.copy(begun = emptyList())) }

    @Config(qualifiers = "w360dp-h1400dp-xhdpi")
    @Test fun whatIsLikeTheVideoWatchedLastComesUnderTheFirstTwo() {
        var played: List<OnlineVideo>? = null
        show("youtube-because") { Tube(front.copy(begun = emptyList(), because = BecauseWatched("z", "Ganga aarti, Varanasi", online.map { it.copy(id = it.id.reversed() + "x") })), OnlineActions(play = { _, l -> played = l })) }
        compose.onNodeWithTag("onlineBecause").assertIsDisplayed()
        compose.onNodeWithTag("onlineVideo:aaaaaaaaaaax").performClick()
        assertEquals(3, played?.size)
    }

    @Config(qualifiers = "w320dp-h640dp-xhdpi")
    @Test fun youTubeOnASmallPhoneWithLargeText() = show("youtube-320-large-text", fontScale = 1.5f) { Tube(front) }

    @Config(qualifiers = "w1000dp-h640dp-land-xhdpi")
    @Test fun youTubeOnATablet() = show("youtube-tablet") { Tube(front) }

    @Test fun whatWasSearchedForLiesUnderTheField() {
        var searched: String? = null; var forgotten: String? = null
        show("youtube-searches") { Tube(front.copy(typing = true, searches = listOf("dal tadka", "ganga aarti live")), OnlineActions(search = { searched = it }, forget = { forgotten = it })) }
        compose.onNodeWithText("dal tadka").performClick()
        compose.onNodeWithContentDescription(tr(R.string.remove) + ": ganga aarti live").performClick()
        assertEquals("dal tadka" to "ganga aarti live", searched to forgotten)
    }

    @Test fun whatYouTubeSuggests() = show("youtube-suggestions") { Tube(front.copy(typing = true, text = "ganga", suggestions = listOf("ganga aarti", "ganga song", "ganga river documentary in hindi"))) }

    @Test fun whatWasFound() = show("youtube-found") { Tube(OnlineState(VideoFeed(query = "aarti", videos = online, ended = true), text = "aarti")) }

    @Test fun youTubeOnItsWay() = show("youtube-loading") { Tube(OnlineState(VideoFeed())) }

    @Test fun youTubeWithoutAnAnswer() {
        var again = 0
        show("youtube-failed") { Tube(OnlineState(VideoFeed(failed = true)), OnlineActions(again = { again++ })) }
        compose.onNodeWithText(tr(R.string.try_again)).performClick()
        assertEquals(1, again)
    }

    @Test fun nothingOfYouTubes() { show("youtube-none") { Tube(OnlineState(VideoFeed(query = "zzz", videos = emptyList()), text = "zzz")) }; compose.onNodeWithText(tr(R.string.ov_none)).assertIsDisplayed() }

    private val tube = film.copy(title = online[0].title, channel = "Aaj Samachar", online = true, heights = listOf(2160, 1080, 720, 360), like = online)

    @Config(qualifiers = "w780dp-h360dp-land-xhdpi")
    @Test fun aVideoOfYouTubesAndWhatIsLikeIt() {
        var picked: Int? = null; var next: OnlineVideo? = null
        show("player-youtube") { VideoPlayerContent(tube, { 60_000 }, VideoActions(setHeight = { picked = it }, play = { next = it })) { Sky() } }
        compose.onNodeWithTag("videoQuality").performClick()
        shot("player-quality")
        compose.onNodeWithText("720p").performScrollTo().performClick()
        assertEquals(720, picked)
        compose.onNodeWithTag("videoLike").performClick()
        shot("player-like")
        compose.onNodeWithText("Ghar ki dal tadka").performScrollTo().performClick()
        assertEquals(online[2], next)
    }

    @Config(qualifiers = "w320dp-h533dp-xhdpi")
    @Test fun aVideoOfYouTubesOnASmallPhoneWithLargeText() = show("player-youtube-320-large-text", fontScale = 1.5f) { VideoPlayerContent(tube, { 60_000 }, VideoActions()) { Sky() } }

    @Config(qualifiers = "w780dp-h360dp-land-xhdpi")
    @Test fun onAirThereIsNoSeeking() {
        show("player-live") { VideoPlayerContent(tube.copy(live = true), { 0 }, VideoActions()) { Sky() } }
        compose.onNodeWithText(tr(R.string.live)).assertIsDisplayed()
        compose.onNodeWithTag("videoQuality").assertDoesNotExist()
    }

    @Config(qualifiers = "w780dp-h360dp-land-xhdpi")
    @Test fun whenYouTubeDoesNotGiveIt() {
        var again = 0
        show("player-youtube-problem") { VideoPlayerContent(tube.copy(problem = VideoProblem.ONLINE, said = "This video is private"), { 0 }, VideoActions(again = { again++ })) { } }
        compose.onNodeWithText("This video is private").assertIsDisplayed()
        compose.onNodeWithTag("videoAgain").performClick()
        assertEquals(1, again)
    }
}
