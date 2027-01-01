package com.aurix.studio

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.aurix.studio.data.foryou.Mix
import com.aurix.studio.data.lang.inTurn
import com.aurix.studio.data.model.ArtistRef
import com.aurix.studio.data.model.Song
import com.aurix.studio.data.prefs.AppSettings
import com.aurix.studio.data.prefs.ThemeMode
import com.aurix.studio.playback.DjFlow
import com.aurix.studio.playback.DjProgress
import com.aurix.studio.playback.QueueEntry
import com.aurix.studio.ui.LocalNavigator
import com.aurix.studio.ui.Navigator
import com.aurix.studio.ui.screens.DeckSides
import com.aurix.studio.ui.screens.DjReading
import com.aurix.studio.ui.screens.DjScreen
import com.aurix.studio.ui.screens.DjScreenActions
import com.aurix.studio.ui.screens.DjScreenContent
import com.aurix.studio.ui.screens.DjScreenState
import com.aurix.studio.ui.screens.DjStart
import com.aurix.studio.ui.screens.firstSet
import com.aurix.studio.ui.screens.otherDeck
import com.aurix.studio.ui.theme.LocalContainer
import com.aurix.studio.ui.theme.AurixTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The AI DJ page: what it offers in each state, and how it looks (pictures in `build/dj-screen/`). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h1500dp-xhdpi", application = Application::class)
class DjScreenTest {
    @get:Rule val compose = createComposeRule()

    private val made = lazy { AppContainer(RuntimeEnvironment.getApplication()) }
    private val c by made
    @org.junit.After fun close() = made.closeAfterTest()

    private fun entry(i: Int, id: String = "s$i") =
        QueueEntry(i, Song(id, "Test song number $i with a rather long title", listOf(ArtistRef("Test artist $i")), durationSec = 200), "$id#$i")

    private val set = (0..5).map { entry(it) }
    private val mixing = DjScreenState(
        on = true, progress = DjProgress(looked = 3, all = 5, keyed = 2, needNetwork = 1), flow = DjFlow.BUILD,
        queueSize = 6, current = set[0].song, playing = true, upcoming = set.drop(1),
        readings = mapOf("s0" to DjReading(88, "8A"), "s1" to DjReading(128, "10A"), "s2" to DjReading(bpm = 96)),
    )

    private fun show(dark: Boolean = true, fontScale: Float = 1f, page: @Composable () -> Unit) {
        compose.setContent {
            val nav = Navigator(androidx.navigation.compose.rememberNavController(), openPlayer = {})
            val d = LocalDensity.current
            AurixTheme(AppSettings(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT), artworkColor = null) {
                CompositionLocalProvider(LocalContainer provides c, LocalNavigator provides nav, LocalDensity provides Density(d.density, fontScale)) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { page() }
                }
            }
        }
        compose.waitForIdle()
    }

    /** Nothing is cut off or runs past the page's edges. Songs' names may end in "…". */
    private fun assertEverythingFits() {
        val page = compose.onRoot().fetchSemanticsNode().size
        val texts = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
        val n = texts.fetchSemanticsNodes().size
        assertTrue("texts on the page: $n", n > 5)
        for (i in 0 until n) {
            val at = texts[i].fetchSemanticsNode()
            val r = mutableListOf<TextLayoutResult>().also { l -> at.config[SemanticsActions.GetTextLayoutResult].action?.invoke(l) }.single()
            val text = r.layoutInput.text.text
            val end = at.positionInRoot.x + at.size.width
            assertTrue("\"$text\" is past the edge: ${at.positionInRoot.x}..$end of ${page.width}", at.positionInRoot.x >= 0f && end <= page.width + 0.5f)
            if (text.startsWith("Test ")) continue
            assertTrue("\"$text\" is cut off", !r.multiParagraph.didExceedMaxLines && r.multiParagraph.height <= r.size.height + 0.5f)
        }
    }

    private fun shot(name: String) {
        assertEverythingFits()
        val dir = File("build/dj-screen").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** A new install: nothing played, nothing liked. There's still one clear key to start with. */
    @Test fun withNothingPlayingItOffersToStart() {
        show { DjScreen(0.dp) }
        compose.onNodeWithTag("aiDjToggle").assertDoesNotExist()
        compose.onNodeWithText(tr(R.string.dj_ready)).assertExists()
        compose.onNodeWithTag("aiDjStart").assertIsEnabled()
        // No transport and no empty list while there's nothing to play.
        compose.onNodeWithContentDescription(tr(R.string.widget_next)).assertDoesNotExist()
        compose.onNodeWithText(tr(R.string.dj_screen_no_up_next)).assertDoesNotExist()
        shot("empty-dark")
    }

    /** The console comes in one of several layouts, picked by chance: each says it's ready, and with what. */
    @Test fun everyConsoleSaysItIsReady() {
        val design = androidx.compose.runtime.mutableStateOf(com.aurix.studio.ui.screens.DjConsoleDesign.CLASSIC)
        show { DjScreenContent(DjScreenState(starters = set.map { it.song }, startersFrom = "Liked songs"), DjScreenActions(), 0.dp, look = com.aurix.studio.ui.screens.DjConsoleLook(design.value)) }
        for (d in com.aurix.studio.ui.screens.DjConsoleDesign.entries) {
            design.value = d
            compose.waitForIdle()
            compose.onNodeWithText(tr(R.string.dj_ready)).assertExists()
            compose.onNodeWithText("6 songs · Liked songs").assertExists()
            shot("ready-${d.name.lowercase()}")
        }
    }

    /** Every console with a set playing, on a small phone with large text: nothing cut off or past the edge. */
    @Test @Config(qualifiers = "w320dp-h2000dp-xhdpi") fun everyConsoleFitsASmallPhoneWithLargeText() {
        val design = androidx.compose.runtime.mutableStateOf(com.aurix.studio.ui.screens.DjConsoleDesign.CLASSIC)
        show(fontScale = 1.5f) { DjScreenContent(mixing, DjScreenActions(), 0.dp, look = com.aurix.studio.ui.screens.DjConsoleLook(design.value)) }
        for (d in com.aurix.studio.ui.screens.DjConsoleDesign.entries) {
            design.value = d
            compose.waitForIdle()
            shot("on-320-${d.name.lowercase()}")
        }
    }

    /** As wide as the screen, and low: every layout, with a set playing, on the owner's size of phone. */
    @Test @Config(qualifiers = "w393dp-h1500dp-xxhdpi") fun everyConsoleIsWideAndLow() {
        val design = androidx.compose.runtime.mutableStateOf(com.aurix.studio.ui.screens.DjConsoleDesign.CLASSIC)
        show { DjScreenContent(mixing, DjScreenActions(), 0.dp, look = com.aurix.studio.ui.screens.DjConsoleLook(design.value)) }
        for (d in com.aurix.studio.ui.screens.DjConsoleDesign.entries) {
            design.value = d
            compose.waitForIdle()
            val b = compose.onNodeWithTag("aiDjConsole:${d.name}").fetchSemanticsNode().boundsInRoot
            assertEquals("$d reaches both sides", 0f to 393f * 3, b.left to b.right)
            println("console $d: ${b.height / 3} dp high")
            assertTrue("$d is ${b.height / 3} dp high", b.height / 3 <= 350f)
            shot("wide-${d.name.lowercase()}")
        }
    }

    /** Never the last one's layout or lamps again: opening the page twice always shows two consoles. */
    @Test fun theConsoleIsAnotherOneEachTime() {
        val app = RuntimeEnvironment.getApplication()
        val seen = List(60) { com.aurix.studio.ui.screens.DjConsoleLook.next(app) }
        seen.zipWithNext { a, b -> assertTrue("$a then $b", a.design != b.design && a.lamps != b.lamps) }
        assertEquals(com.aurix.studio.ui.screens.DjConsoleDesign.entries.toSet(), seen.map { it.design }.toSet())
        assertEquals(com.aurix.studio.ui.screens.DjConsoleLamps.entries.toSet(), seen.map { it.lamps }.toSet())
    }

    /** The layers' lamps show the mixing, and the page says how many of the next songs are ready for it. */
    @Test fun theConsoleSaysHowManySongsAreReadyInLayers() {
        val state = androidx.compose.runtime.mutableStateOf(mixing.copy(decks = com.aurix.studio.playback.stem.DeckProgress(0, 2, true)))
        val heard = floatArrayOf(0.02f, 0.2f, 0.25f, 0.3f, 0.28f, 0.1f, 0.05f, 0f)
        show { DjScreenContent(state.value, DjScreenActions(), 0.dp, live = com.aurix.studio.ui.screens.DjLive(layers = { heard })) }
        compose.onNodeWithText(tr(R.string.dj_decks_working)).assertExists()
        state.value = mixing.copy(decks = com.aurix.studio.playback.stem.DeckProgress(2, 2, false, com.aurix.studio.playback.stem.BlendPlan(mixing.current!!.id, mixing.upcoming.first().song.id, 32, true)))
        compose.waitForIdle()
        compose.onNodeWithText(tr(R.string.dj_decks_ready, 2, 2)).assertExists()
        compose.onNodeWithText(tr(R.string.dj_plan_in_key, 32)).assertExists()
        for (l in listOf(R.string.dj_layer_vocals, R.string.dj_layer_melody, R.string.dj_layer_music, R.string.dj_layer_rhythm)) compose.onNodeWithText(tr(l)).assertExists()
        shot("layers-dark")
    }

    @Test fun theStartKeySaysWhatItStartsWith() {
        var started = 0
        show(dark = false) { DjScreenContent(DjScreenState(starters = set.map { it.song }, startersFrom = "Liked songs"), DjScreenActions(start = { started++ }), 0.dp) }
        compose.onNodeWithText("6 songs · Liked songs").assertExists()
        compose.onNodeWithTag("aiDjStart").performClick()
        assertEquals(1, started)
        shot("start-light")
    }

    @Test fun whileItLooksForSongsItSaysSoAndCannotBePressedTwice() {
        show { DjScreenContent(DjScreenState(start = DjStart.FINDING), DjScreenActions(), 0.dp) }
        compose.onNodeWithTag("aiDjStart").assertIsNotEnabled()
        compose.onNodeWithText(tr(R.string.dj_finding)).assertExists()
    }

    @Test fun whenNoSongsCouldBeLoadedItSaysWhyAndCanBeTriedAgain() {
        var again = 0
        show { DjScreenContent(DjScreenState(start = DjStart.FAILED), DjScreenActions(start = { again++ }), 0.dp) }
        compose.onNodeWithTag("aiDjFailed").assertExists()
        compose.onNodeWithTag("aiDjStart").performClick()
        assertEquals(1, again)
        shot("failed-dark")
    }

    @Test fun somethingPlayingWithoutItHasAStartKeyToo() {
        var started = 0
        show { DjScreenContent(mixing.copy(on = false, progress = null), DjScreenActions(start = { started++ }), 0.dp) }
        compose.onNodeWithTag("aiDjStart").performClick()
        assertEquals(1, started)
        // The transport stays: the song goes on.
        compose.onNodeWithContentDescription(tr(R.string.widget_pause)).assertExists()
    }

    @Test fun aFirstSetIsYourMixThenWhatYouLikedThenWhatYouPlayed() {
        val songs = set.map { it.song }
        val mix = Mix("m", "Aurix Mix 1", "", emptyList(), 0, 0L, songs.take(3))
        assertEquals("Aurix Mix 1", firstSet(listOf(mix), songs, songs)!!.title)
        assertEquals(tr(R.string.liked_songs), firstSet(emptyList(), songs.take(2), songs)!!.title)
        assertEquals(tr(R.string.recently_played), firstSet(emptyList(), songs.take(1), songs)!!.title)
        assertEquals("nothing on the phone yet: the songs are looked up", null, firstSet(emptyList(), emptyList(), songs.take(1)))
        assertEquals("the languages take turns", listOf(1, 4, 2, 3), inTurn(listOf(listOf(1, 2, 3), listOf(4))))
    }

    /** Among the tabs there is nowhere to go back to; opened from a tile there is. */
    @Test fun asATabItHasNoBackButton() {
        show { DjScreenContent(mixing, DjScreenActions(), 0.dp, showBack = false) }
        compose.onNodeWithContentDescription(tr(R.string.back)).assertDoesNotExist()
    }

    @Test fun offWithAQueueItHasOneWayToStart() {
        var started = 0
        show { DjScreenContent(mixing.copy(on = false, progress = null), DjScreenActions(start = { started++ }), 0.dp) }
        compose.onNodeWithTag("aiDjToggle").assertDoesNotExist()
        compose.onNodeWithTag("aiDjStart").performClick()
        assertEquals(1, started)
        assertTrue(compose.onAllNodesWithText(tr(R.string.dj_screen_new_set)).fetchSemanticsNodes().isEmpty())
        shot("off-with-a-queue")
    }

    @Test fun keysAndTemposAreReadOnMobileDataOrWifiOnly() {
        var data: Boolean? = null
        show { DjScreenContent(mixing.copy(mobileData = true), DjScreenActions(setMobileData = { data = it }), 0.dp) }
        compose.onNodeWithTag("aiDjWifiOnly").performClick()
        assertEquals(false, data)
        compose.onNodeWithTag("aiDjAnyData").performClick()
        assertEquals(true, data)
    }

    @Test @Config(qualifiers = "w360dp-h2000dp-xhdpi") fun onItShowsTheWholeSetAndEveryControlWorks() {
        val did = mutableListOf<String>()
        val act = DjScreenActions(
            setFlow = { did += it.name }, setOn = { did += "on $it" }, newSet = { did += "new" },
            previous = { did += "previous" }, togglePlay = { did += "toggle" }, next = { did += "next" },
        )
        show { DjScreenContent(mixing, act, 0.dp) }
        compose.onNodeWithTag("aiDjToggle").assertIsOn()
        compose.onNodeWithTag("aiDjStatus").assertExists()
        // The next song is on the other deck and first in the list.
        for (e in set) compose.onAllNodesWithText(e.song.title).assertCountEquals(if (e == set[1]) 2 else 1)
        compose.onNodeWithText(DjFlow.WIND_DOWN.label).performClick()
        compose.onNodeWithText(tr(R.string.dj_screen_new_set)).performClick()
        compose.onNodeWithTag("aiDjToggle").performClick()
        for (t in listOf(R.string.widget_previous, R.string.widget_pause, R.string.widget_next)) compose.onNodeWithContentDescription(tr(t)).performClick()
        assertEquals(listOf("WIND_DOWN", "new", "on false", "previous", "toggle", "next"), did)
        shot("on-dark")
    }

    /** The crossfader is a control: drawn across it starts the other deck's song, let go early it only springs back. */
    @Test fun drawingTheCrossfaderAcrossPlaysTheNextSong() {
        var next = 0
        show { DjScreenContent(mixing, DjScreenActions(next = { next++ }), 0.dp) }
        val fader = compose.onNodeWithTag("aiDjCrossfader")
        fader.performTouchInput { swipe(centerLeft, center) }
        compose.waitForIdle()
        assertEquals(0, next)
        fader.performTouchInput { swipe(centerLeft, centerRight) }
        compose.waitForIdle()
        assertEquals(1, next)
    }

    @Test fun withNoSongAfterThisOneTheCrossfaderDoesNothing() {
        var next = 0
        show { DjScreenContent(mixing.copy(upcoming = emptyList(), onOtherDeck = null), DjScreenActions(next = { next++ }), 0.dp) }
        compose.onNodeWithTag("aiDjCrossfader").performTouchInput { swipe(centerLeft, centerRight) }
        compose.waitForIdle()
        assertEquals(0, next)
        shot("last-song-dark")
    }

    @Test fun theDecksTakeTurns() {
        val sides = DeckSides()
        assertTrue(sides.leftPlays("a", "b"))
        assertTrue("b starts where it waited", !sides.leftPlays("b", "c"))
        assertTrue("and c on the left again", sides.leftPlays("c", "d"))
        assertTrue("the queue moving up first changes nothing", sides.leftPlays("c", "e"))
        assertTrue("d was waiting a moment ago", !sides.leftPlays("d", "e"))
        assertTrue("a song picked from elsewhere goes on the deck that plays", !sides.leftPlays("x", "y"))
        assertTrue("nothing playing: as it was", !sides.leftPlays(null, null))
    }

    @Test fun theOtherDeckHoldsTheBlendsOtherSong() {
        val (a, b, d) = set.map { it.song }
        val find = { id: String -> set.firstOrNull { it.song.id == id }?.song }
        assertEquals(b, otherDeck(a, b, null, null, find))
        // An end-of-song blend: the player is on the new song already, the old one fades out on the other deck.
        assertEquals(a, otherDeck(b, d, "s0", "s1", find))
        // A skip-blend: the player is still on the old one.
        assertEquals(d, otherDeck(a, b, "s0", "s2", find))
        // The queue not moved up yet: never the same song on both.
        assertEquals(null, otherDeck(b, b, null, null, find))
    }

    @Test fun theSameSongTwiceInTheQueueIsFine() {
        show { DjScreenContent(mixing.copy(onOtherDeck = null, upcoming = listOf(entry(1, "same"), entry(2, "same"))), DjScreenActions(), 0.dp) }
        compose.onNodeWithText(entry(2).song.title).assertExists()
    }

    @Test fun drawnLight() {
        show(dark = false) { DjScreenContent(mixing, DjScreenActions(), 0.dp) }
        shot("on-light")
    }

    @Test @Config(qualifiers = "w320dp-h2000dp-xhdpi") fun drawnOnASmallPhoneWithLargeText() {
        show(fontScale = 1.5f) { DjScreenContent(mixing, DjScreenActions(), 0.dp) }
        shot("on-320-large-text")
    }
}
