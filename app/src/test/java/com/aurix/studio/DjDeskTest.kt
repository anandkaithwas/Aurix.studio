package com.aurix.studio

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.aurix.studio.data.model.ArtistRef
import com.aurix.studio.data.model.Song
import com.aurix.studio.data.prefs.AppSettings
import com.aurix.studio.data.prefs.ThemeMode
import com.aurix.studio.playback.BeatClock
import com.aurix.studio.playback.BeatMap
import com.aurix.studio.playback.DjHands
import com.aurix.studio.playback.Move
import com.aurix.studio.playback.PhraseMap
import com.aurix.studio.playback.QueueEntry
import com.aurix.studio.playback.SongLoop
import com.aurix.studio.playback.SongShape
import com.aurix.studio.record.RecordState
import com.aurix.studio.record.RecordedMix
import com.aurix.studio.ui.LocalNavigator
import com.aurix.studio.ui.Navigator
import com.aurix.studio.ui.screens.DeckSong
import com.aurix.studio.ui.screens.DjConsoleDesign
import com.aurix.studio.ui.screens.DjConsoleLook
import com.aurix.studio.ui.screens.DjDeskActions
import com.aurix.studio.ui.screens.DjDeskState
import com.aurix.studio.ui.screens.DjLive
import com.aurix.studio.ui.screens.DjReading
import com.aurix.studio.ui.screens.DjScreenActions
import com.aurix.studio.ui.screens.DjScreenContent
import com.aurix.studio.ui.screens.DjScreenState
import com.aurix.studio.ui.screens.songsFor
import com.aurix.studio.ui.theme.AurixTheme
import com.aurix.studio.ui.theme.LocalContainer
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

/** The desk under the AI DJ's console: what each of its keys does, and how it looks (pictures in `build/dj-screen/`). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h1700dp-xhdpi", application = Application::class)
class DjDeskTest {
    @get:Rule val compose = createComposeRule()
    private val made = lazy { AppContainer(RuntimeEnvironment.getApplication()) }
    private val c by made
    @org.junit.After fun close() = made.closeAfterTest()

    private val names = listOf("Raat Ki Dhun" to "Asha Verma", "Neon Dhol" to "Kabir Rao", "Jugnu" to "Meera Joshi", "Sheher Baarish" to "Dev Malik", "Pahadi Hawa" to "Naina Gill", "Gulabi Shaam" to "Rohan Das")
    private val set = names.mapIndexed { i, (t, a) -> QueueEntry(i, Song("s$i", t, listOf(ArtistRef(a)), durationSec = 200), "s$i#$i") }
    private val clock = BeatClock.of(BeatMap(FloatArray(330) { it * 600f }, FloatArray(330) { 0.9f }, 0, true), null)
    private fun deck(id: String, seed: Int): DeckSong {
        val r = java.util.Random(seed.toLong())
        val e = FloatArray(200) { s -> ((if ((s / 19) % 3 == 0) 0.3f else 0.75f) * (0.7f + 0.3f * r.nextFloat())).coerceAtMost(1f) }
        return DeckSong(id, e, 200_000, clock, PhraseMap.of(clock, SongShape(e, e)))
    }
    private val desk = DjDeskState(playing = deck("s0", 1), other = deck("s1", 2), blendAtMs = 120_000, blendMs = 9_600, cues = listOf(12_000L, 75_000L, null, null))
    private val page = DjScreenState(
        on = true, queueSize = 6, current = set[0].song, playing = true, upcoming = set.drop(1), desk = desk,
        readings = set.mapIndexed { i, e -> e.song.id to DjReading(listOf(96, 100, 104, 108, 112, 101)[i], listOf("8A", "9A", "9B", "10B", "3A", "8A")[i], listOf(4, 5, 7, 8, 9, 6)[i]) }.toMap(),
    )
    private val live = DjLive(played = { 0.405f }, placeMs = { 81_000L })
    private val state = mutableStateOf(page)

    private fun show(dark: Boolean = true, fontScale: Float = 1f, act: DjDeskActions = DjDeskActions(), look: DjConsoleLook = DjConsoleLook(DjConsoleDesign.CLASSIC)) {
        compose.setContent {
            val nav = Navigator(androidx.navigation.compose.rememberNavController(), openPlayer = {})
            val d = LocalDensity.current
            AurixTheme(AppSettings(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT), artworkColor = null) {
                CompositionLocalProvider(LocalContainer provides c, LocalNavigator provides nav, LocalDensity provides Density(d.density, fontScale)) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { DjScreenContent(state.value, DjScreenActions(desk = act), 0.dp, live = live, look = look) }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun shot(name: String) {
        val width = compose.onRoot().fetchSemanticsNode().size.width
        val texts = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
        for (at in texts.fetchSemanticsNodes()) {
            val r = mutableListOf<TextLayoutResult>().also { l -> at.config[SemanticsActions.GetTextLayoutResult].action?.invoke(l) }.single()
            val text = r.layoutInput.text.text
            assertTrue("\"$text\" is past the edge", at.positionInRoot.x >= 0f && at.positionInRoot.x + at.size.width <= width + 0.5f)
            if (names.any { text in listOf(it.first, it.second) }) continue
            assertTrue("\"$text\" is cut off", !r.multiParagraph.didExceedMaxLines && r.multiParagraph.height <= r.size.height + 0.5f)
        }
        val dir = File("build/dj-screen").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun tap(tag: String) { compose.onNodeWithTag(tag).performScrollTo().performClick(); compose.waitForIdle() }

    @Test fun theBlendSaysWhenItComesAndEveryKeyOfItWorks() {
        val did = mutableListOf<String>()
        show(act = DjDeskActions(move = { did += "move $it" }, beats = { did += "beats $it" }, stay = { did += "stay $it" }, mixNow = { did += "now" }, letGo = { did += "go" }))
        compose.onNodeWithText(tr(R.string.dj_blend_in, "0:39")).assertExists()
        compose.onNodeWithText("8A → 9A · " + tr(R.string.dj_keys_fit)).assertExists()
        shot("desk-blend-dark")
        compose.onNodeWithTag("aiDjLetGo").assertDoesNotExist()
        for (t in listOf("aiDjMove:BASS_SWAP", "aiDjMove:AUTO", "aiDjBeats:32", "aiDjStay", "aiDjMixNow")) tap(t)
        state.value = page.copy(desk = desk.copy(hands = DjHands("s0", Move.ECHO_OUT, now = true)))
        compose.waitForIdle()
        compose.onNodeWithTag("aiDjMixNow").assertIsNotEnabled()
        compose.onNodeWithTag("aiDjBeats:8").assertDoesNotExist()
        shot("desk-blend-by-hand")
        tap("aiDjLetGo")
        assertEquals(listOf("move BASS_SWAP", "move null", "beats 32", "stay true", "now", "go"), did)
    }

    @Test fun thePadsMarkJumpAndLoop() {
        val did = mutableListOf<String>()
        show(act = DjDeskActions(cue = { did += "cue $it" }, clearCue = { did += "clear $it" }, jump = { did += "jump $it" }, loop = { did += "loop $it" }, endLoop = { did += "end" }))
        tap("aiDjTab:PADS")
        for (t in listOf("aiDjCue:0", "aiDjCue:2", "aiDjJump:-16", "aiDjJump:4", "aiDjLoop:2")) tap(t)
        compose.onNodeWithTag("aiDjCue:1").performTouchInput { longClick() }
        compose.onNodeWithTag("aiDjCue:3").performTouchInput { longClick() }
        state.value = page.copy(desk = desk.copy(loop = SongLoop("s0", 78_000.0, 82_800.0, 8), said = R.string.loop_no_room))
        compose.waitForIdle()
        shot("desk-pads-dark")
        compose.onNodeWithTag("aiDjSaid").assertExists()
        tap("aiDjLoop:8")
        assertEquals("an empty pad has nothing to clear", listOf("cue 0", "cue 2", "jump -16", "jump 4", "loop 2", "clear 1", "end"), did.filter { it != "cue 3" })
    }

    @Test fun aSetIsBuiltToLengthAndTheMixIsRecorded() {
        val did = mutableListOf<String>()
        show(dark = false, act = DjDeskActions(build = { did += "build $it" }, record = { did += "record" }, stopRecord = { did += "stop" }, playMix = { did += "play ${it.id}" }, deleteMix = { did += "delete ${it.id}" }))
        tap("aiDjTab:SET"); tap("aiDjMinutes:60"); tap("aiDjBuild"); tap("aiDjRecord")
        state.value = page.copy(desk = desk.copy(record = RecordState.Recording(android.os.SystemClock.elapsedRealtime() - 65_000), mixes = listOf(RecordedMix("m", "DJ mix, 1 Jan 2027, 21:40", 1_834.0, 0))))
        compose.waitForIdle()
        compose.onNodeWithTag("aiDjRecording").assertExists()
        shot("desk-set-light")
        tap("aiDjRecordStop")
        assertEquals(listOf("build 60", "record", "stop"), did)
        assertEquals("a party moves on after a minute", 30, songsFor(30, com.aurix.studio.playback.DjPersonality.PARTY, com.aurix.studio.playback.DjFlow.BUILD))
    }

    @Test fun withNothingPlayingASetCanBeBuiltAndNotRecorded() {
        state.value = DjScreenState(desk = DjDeskState(canRecord = false))
        show()
        compose.onNodeWithTag("aiDjTab:PADS").assertDoesNotExist()
        compose.onNodeWithTag("aiDjBuild").assertExists()
        compose.onNodeWithTag("aiDjRecord").assertIsNotEnabled()
        compose.onNodeWithText(tr(R.string.dj_record_old)).assertExists()
        shot("desk-idle")
    }

    /** Off, the song's own pads are there; there's no blend of the AI DJ's to change. */
    @Test fun withoutTheAiDjThereIsNoBlendTab() {
        state.value = page.copy(on = false)
        show()
        compose.onNodeWithTag("aiDjTab:BLEND").assertDoesNotExist()
        compose.onNodeWithTag("aiDjCue:0").assertExists()
    }

    @Test @Config(qualifiers = "w320dp-h2600dp-xhdpi") fun everyTabFitsASmallPhoneWithLargeText() {
        state.value = page.copy(desk = desk.copy(hands = DjHands("s0", beats = 16, stay = true), mixes = listOf(RecordedMix("m", "DJ mix, 1 Jan 2027, 21:40", 1_834.0, 0))))
        show(fontScale = 1.5f)
        for (t in listOf("BLEND", "PADS", "SET")) { tap("aiDjTab:$t"); shot("desk-320-${t.lowercase()}") }
    }
}
