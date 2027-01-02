package com.aurix.studio

import android.app.Application
import com.aurix.studio.ui.screens.SongPickState
import com.aurix.studio.ui.screens.SongPickContent
import com.aurix.studio.ui.screens.SongPickActions
import com.aurix.studio.playback.mashup.SongFacts
import com.aurix.studio.playback.mashup.MashupPicksState
import com.aurix.studio.playback.mashup.MashupPick
import com.aurix.studio.playback.mashup.MashupMatch
import com.aurix.studio.playback.mashup.MashupComparison
import com.aurix.studio.playback.MusicKey
import androidx.compose.ui.test.performTextInput
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.aurix.studio.data.model.ArtistRef
import com.aurix.studio.data.model.Song
import com.aurix.studio.data.prefs.AppSettings
import com.aurix.studio.data.prefs.ThemeMode
import com.aurix.studio.playback.mashup.MadePart
import com.aurix.studio.playback.mashup.Mashup
import com.aurix.studio.playback.mashup.MashupOf
import com.aurix.studio.playback.mashup.MashupStage
import com.aurix.studio.playback.mashup.MashupState
import com.aurix.studio.playback.mashup.Part
import com.aurix.studio.ui.LocalNavigator
import com.aurix.studio.ui.Navigator
import com.aurix.studio.ui.screens.MashupScreenActions
import com.aurix.studio.ui.screens.MashupScreenContent
import com.aurix.studio.ui.screens.MashupScreenState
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

/** The mashup page in each state, with pictures in `build/dj-screen/`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h1500dp-xhdpi", application = Application::class)
class MashupScreenTest {
    @get:Rule val compose = createComposeRule()
    private val made = lazy { AppContainer(RuntimeEnvironment.getApplication()) }
    private val c by made
    @org.junit.After fun close() = made.closeAfterTest()

    private fun song(i: Int) = Song("s$i", "Test song $i with a long name to it", listOf(ArtistRef("Test artist $i")), durationSec = 300)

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

    private fun shot(name: String) {
        val page = compose.onRoot().fetchSemanticsNode().size
        val texts = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
        for (i in 0 until texts.fetchSemanticsNodes().size) {
            val at = texts[i].fetchSemanticsNode()
            val r = mutableListOf<TextLayoutResult>().also { l -> at.config[SemanticsActions.GetTextLayoutResult].action?.invoke(l) }.single()
            val text = r.layoutInput.text.text
            assertTrue("\"$text\" is past the edge", at.positionInRoot.x >= 0f && at.positionInRoot.x + at.size.width <= page.width + 0.5f)
            if (!text.startsWith("Test ")) assertTrue("\"$text\" is cut off", !r.multiParagraph.didExceedMaxLines)
        }
        File("build/dj-screen").apply { mkdirs() }.resolve("$name.png").outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun withNothingPickedItCantBeMadeYet() {
        val picked = mutableListOf<Int>()
        show { MashupScreenContent(MashupScreenState(download = "60 MB download, 84 MB on the phone"), MashupScreenActions(pick = { picked += it }), 0.dp) }
        compose.onNodeWithTag("mashupMake").assertIsNotEnabled()
        compose.onNodeWithTag("mashupFirst").performClick()
        // The second one goes with the first, so that comes first.
        compose.onNodeWithTag("mashupSecond").assertIsNotEnabled()
        compose.onNodeWithTag("mashupAdd").assertDoesNotExist()
        assertEquals(listOf(0), picked)
        shot("mashup-empty-dark")
    }

    @Test fun twoDifferentSongsCanBeMadeIntoOne() {
        var go = 0
        show(dark = false) { MashupScreenContent(MashupScreenState(listOf(song(1), song(2)), made = listOf(sampleMashup())), MashupScreenActions(make = { go++ }), 0.dp) }
        compose.onNodeWithTag("mashupMake").assertIsEnabled().performClick()
        assertEquals(1, go)
        shot("mashup-ready-light")
    }

    private val facts = SongFacts(96.0, MusicKey(9, true), 0.6f, "Pop", "hindi")
    private fun goes(b: SongFacts, reading: Boolean = false, waiting: Boolean = false) = MashupComparison(facts, b, MashupMatch.of(facts, b), reading, waiting)

    @Test fun thePageSaysHowTheTwoGoTogether() {
        show { MashupScreenContent(MashupScreenState(listOf(song(1), song(2)), comparison = goes(facts.copy(bpm = 140.0))), MashupScreenActions(), 0.dp) }
        compose.onNodeWithTag("mashupMatch").assertExists()
        compose.onNodeWithText(tr(R.string.mashup_beat_apart)).assertExists()
        compose.onNodeWithTag("mashupMake").assertIsEnabled()
        shot("mashup-match-dark")
    }

    /** The song playing is offered first, not picked by itself. */
    @Test fun theFirstSongIsPickedByATap() {
        val tapped = mutableListOf<String>()
        show { SongPickContent(SongPickState(playing = song(1), own = listOf(song(1), song(2))), SongPickActions(tap = { tapped += it.id })) }
        compose.onNodeWithText(tr(R.string.mashup_pick_first)).assertExists()
        assertTrue(tapped.isEmpty())
        compose.onNodeWithTag("pick-s2").performClick()
        assertEquals(listOf("s2"), tapped)
        shot("pick-first-dark")
    }

    @Test fun theSecondIsSuggestedOrYoursOrSearchedFor() {
        val tapped = mutableListOf<String>()
        var words = ""
        val picks = MashupPicksState(listOf(MashupPick(song(2), MashupMatch.of(facts, facts), facts), MashupPick(song(3), MashupMatch.of(facts, SongFacts()), SongFacts())), working = false, waiting = 2)
        show(dark = false) { SongPickContent(SongPickState(song(1), own = listOf(song(1), song(2), song(4)), picks = picks), SongPickActions(search = { words = it }, tap = { tapped += it.id })) }
        compose.onNodeWithText(tr(R.string.mashup_great)).assertExists()
        compose.onNodeWithText(tr(R.string.mashup_unread)).assertExists()
        compose.onNodeWithText(tr(R.string.mashup_waiting)).assertExists()
        compose.onNodeWithTag("pick-s1").assertDoesNotExist()
        for (i in 2..4) compose.onNodeWithTag("pick-s$i").performClick()
        assertEquals(listOf("s2", "s3", "s4"), tapped)
        compose.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextInput("tum")
        assertEquals("tum", words)
        shot("pick-second-light")
    }

    @Test fun withNothingToSuggestItSaysSoAndSearchStays() {
        show { SongPickContent(SongPickState(song(1), picks = MashupPicksState(working = false)), SongPickActions()) }
        compose.onNodeWithText(tr(R.string.mashup_no_picks)).assertExists()
        compose.onNodeWithTag("mashupSearch").assertExists()
    }

    @Test fun whileItListensAndWhenASearchFailsItSaysSo() {
        var again = 0
        val state = mutableStateOf(SongPickState(song(1), picks = MashupPicksState()))
        // A spinner never stands still: the clock is moved by hand.
        compose.mainClock.autoAdvance = false
        show { SongPickContent(state.value, SongPickActions(again = { again++ })) }
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithTag("mashupReading").assertExists()
        state.value = SongPickState(song(1), query = "x", found = Result.failure(java.io.IOException("offline")))
        compose.mainClock.advanceTimeBy(200)
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText(tr(R.string.try_again)).performClick()
        assertEquals(1, again)
    }

    /** A tap only shows how they go together; using it is a second one, and looking further is always there. */
    @Test fun theSecondSongIsConfirmedWithWhatsKnownOfBoth() {
        val did = mutableListOf<String>()
        show(fontScale = 1.3f) {
            SongPickContent(
                SongPickState(song(1), considering = song(2), comparison = goes(facts.copy(bpm = 104.0, key = MusicKey(10, true)))),
                SongPickActions(use = { did += it.id }, back = { did += "back" }),
            )
        }
        compose.onNodeWithText(tr(R.string.mashup_beat_meets)).assertExists()
        compose.onNodeWithText(tr(R.string.mashup_key_moved)).assertExists()
        compose.onNodeWithText(tr(R.string.transition_bpm, "104")).assertExists()
        compose.onNodeWithTag("mashupUse").performClick()
        compose.onNodeWithTag("mashupOther").performClick()
        assertEquals(listOf("s2", "back"), did)
        shot("pick-consider-large-text")
    }

    @Test fun beatLoopOffersBeatsWhereTheresAClearOneAndByEarAlways() {
        val did = mutableListOf<String>()
        val state = mutableStateOf<Triple<com.aurix.studio.playback.SongLoop?, Boolean?, Int?>>(Triple(null, true, null))
        show(fontScale = 1.3f) {
            val (loop, beats, failed) = state.value
            com.aurix.studio.ui.player.BeatLoopContent(loop, beats, failed, { did += "$it" }, { did += "start" }, { did += "end" }, { did += "stop" })
        }
        compose.onNodeWithTag("loop-8").performClick()
        compose.onNodeWithTag("loopEnd").assertIsNotEnabled()
        compose.onNodeWithTag("loopStop").assertDoesNotExist()
        compose.onNodeWithTag("loopStart").performClick()
        shot("beat-loop-dark")
        state.value = Triple(com.aurix.studio.playback.SongLoop("s1", 61_000.0, null), false, R.string.loop_bad_length)
        compose.waitForIdle()
        compose.onNodeWithTag("loop-8").assertDoesNotExist()
        compose.onNodeWithTag("loopNoBeat").assertExists()
        compose.onNodeWithTag("loopFailed").assertExists()
        compose.onNodeWithTag("loopEnd").performClick()
        compose.onNodeWithTag("loopStop").performClick()
        assertEquals(listOf("8", "start", "end", "stop"), did)
        shot("beat-loop-no-beat")
    }

    @Test fun theQueueRackGoesBackToAQueueOrLetsItGo() {
        val did = mutableListOf<String>()
        val rows = (1..3).map { com.aurix.studio.playback.RackRow(it.toLong(), "Test list $it", 40, it, 95_000, "Test song", "Test artist", song(it)) }
        val state = mutableStateOf(rows)
        show(dark = false) { com.aurix.studio.ui.player.QueueRackContent(state.value, { did += "play $it" }, { did += "remove $it" }) }
        compose.onNodeWithText(tr(R.string.queue_rack_place, 3, 40, "1:35")).assertExists()
        compose.onNodeWithTag("rack-2").performClick()
        compose.onNodeWithTag("rackRemove-3").performClick()
        assertEquals(listOf("play 2", "remove 3"), did)
        shot("queue-rack-light")
        state.value = emptyList()
        compose.waitForIdle()
        compose.onNodeWithText(tr(R.string.queue_rack_empty)).assertExists()
    }

    @Test fun aSongIsntMixedWithItself() {
        show { MashupScreenContent(MashupScreenState(listOf(song(1), song(1))), MashupScreenActions(), 0.dp) }
        compose.onNodeWithTag("mashupMake").assertIsNotEnabled()
    }

    @Test fun whileItWorksItSaysWhatItsDoingAndCanBeStopped() {
        var stopped = 0
        show { MashupScreenContent(MashupScreenState(listOf(song(1), song(2)), state = MashupState.Working(MashupStage.VOICES, 0.4f)), MashupScreenActions(stop = { stopped++ }), 0.dp) }
        compose.onNodeWithText(tr(R.string.mashup_stage_voices)).assertExists()
        compose.onNodeWithTag("mashupMake").assertDoesNotExist()
        compose.onNodeWithTag("mashupStop").performClick()
        assertEquals(1, stopped)
        shot("mashup-working-dark")
    }

    @Test fun whenItFailsItSaysWhyAndCanBeTriedAgain() {
        show(fontScale = 1.3f) { MashupScreenContent(MashupScreenState(listOf(song(1), song(2)), state = MashupState.Failed(tr(R.string.mashup_no_beat)), made = listOf(sampleMashup(turns = true))), MashupScreenActions(), 0.dp) }
        compose.onNodeWithTag("mashupFailed").assertExists()
        compose.onNodeWithTag("mashupMake").assertIsEnabled()
        shot("mashup-failed-large-text")
    }

    @Test fun aMashupIsSetByHand() {
        val o = androidx.compose.runtime.mutableStateOf(com.aurix.studio.playback.mashup.MashupOptions())
        show { MashupScreenContent(MashupScreenState(listOf(song(1), song(2)), options = o.value), MashupScreenActions(setOptions = { o.value = it }), 0.dp) }
        compose.onNodeWithTag("mashupVoice:1.2").assertDoesNotExist()
        for (t in listOf("mashupByHand", "mashupVoice:1.2", "mashupKey:-2", "mashupSpeed:1.05")) { compose.onNodeWithTag(t).performScrollTo().performClick(); compose.waitForIdle() }
        assertEquals(com.aurix.studio.playback.mashup.MashupOptions(voice = 1.2f, up = -2, speed = 1.05f), o.value)
        shot("mashup-by-hand")
        compose.onNodeWithTag("mashupTurns").performScrollTo().performClick(); compose.waitForIdle()
        compose.onNodeWithTag("mashupVoice:1.2").assertDoesNotExist()
        compose.onNodeWithTag("mashupReset").performScrollTo().performClick(); compose.waitForIdle()
        assertTrue(o.value.usual)
    }

    /** Up to ten songs: one more can be added until then, and any can be changed or taken away. */
    @Test fun upToTenSongsGoIntoOne() {
        val did = mutableListOf<String>()
        val state = mutableStateOf(MashupScreenState((1..2).map(::song)))
        show(fontScale = 1.3f) { MashupScreenContent(state.value, MashupScreenActions(pick = { did += "pick $it" }, remove = { did += "remove $it" }), 0.dp) }
        compose.onNodeWithTag("mashupAdd").performClick()
        state.value = MashupScreenState((1..7).map(::song), made = listOf(manySongs()))
        compose.waitForIdle()
        compose.onNodeWithText("7/10").assertExists()
        compose.onNodeWithTag("mashupMake").assertIsEnabled()
        compose.onNodeWithTag("mashupSong4").performClick()
        compose.onNodeWithTag("mashupSong5-remove").performClick()
        assertEquals(listOf("pick 2", "pick 4", "remove 5"), did)
        shot("mashup-seven-large-text")
        state.value = MashupScreenState((1..10).map(::song))
        compose.waitForIdle()
        compose.onNodeWithTag("mashupAdd").assertDoesNotExist()
        compose.onNodeWithTag("mashupMake").assertIsEnabled()
        shot("mashup-ten-dark")
    }
}

/** Five songs, hand in hand. */
private fun manySongs(): Mashup {
    val parts = (0 until 5).flatMap { i -> listOf(MadePart(i * 40.0, Part.FIRST, i, (i + 1) % 5), MadePart(i * 40.0 + 24, Part.SECOND_OVER_FIRST, i, (i + 1) % 5)) }.dropLast(1)
    val of = ('a'..'e').map { MashupOf("$it", "Test $it", "One") }
    return Mashup("many", 0, of[0], of[1], 184.0, List(93) { it * 2.0 }, parts, more = of.drop(2))
}

/** Something to draw the page with: a made mashup with every kind of part. */
private fun sampleMashup(id: String = "demo", turns: Boolean = false) = Mashup(
    id, 0, MashupOf("a", "First song", "One"), MashupOf("b", "Second song", "Two"), 96.0, List(49) { it * 2.0 },
    listOf(MadePart(0.0, Part.FIRST), MadePart(32.0, Part.SECOND_OVER_FIRST), MadePart(48.0, Part.SECOND), MadePart(80.0, Part.FIRST_OVER_SECOND)), turns,
)
