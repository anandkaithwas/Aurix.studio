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
import com.aurix.studio.playback.PhraseMap
import com.aurix.studio.playback.QueueEntry
import com.aurix.studio.playback.SongShape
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
import com.aurix.studio.ui.theme.AurixTheme
import com.aurix.studio.ui.theme.LocalContainer
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.swipeLeft
import com.aurix.studio.data.DjGesture
import com.aurix.studio.data.DjLayout
import com.aurix.studio.data.DjPanel
import com.aurix.studio.data.DjScores
import com.aurix.studio.data.DjSet
import com.aurix.studio.data.DjSetup
import com.aurix.studio.data.DjVisual
import com.aurix.studio.data.SetBlend
import com.aurix.studio.data.SetSong
import com.aurix.studio.playback.DjAction
import com.aurix.studio.playback.mashup.MashupOf
import com.aurix.studio.playback.mashup.MashupStage
import com.aurix.studio.playback.mashup.SongStems
import com.aurix.studio.playback.mashup.StemState
import com.aurix.studio.ui.screens.DjReportsContent
import com.aurix.studio.ui.screens.DjSetupContent
import com.aurix.studio.ui.screens.DjTheme
import com.aurix.studio.ui.screens.StemScreenActions
import com.aurix.studio.ui.screens.StemScreenContent
import com.aurix.studio.ui.screens.reportLines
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

/** The AI DJ's page laid out by the listener, and the pages around it: setup, reports, Stem Studio (pictures in `build/dj-screen/`). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h1700dp-xhdpi", application = Application::class)
class DjStudioTest {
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
    private val mixed = DjSet(
        1_798_900_000_000, 1_798_902_460_000, "PARTY",
        set.mapIndexed { i, e -> SetSong(e.song.id, e.song.title, e.song.artistText, i * 410_000L, listOf(96, 100, 104, 108, 112, 101)[i], listOf("8A", "9A", "9B", "10B", "3A", "8A")[i], listOf(4, 5, 7, 8, 9, 6)[i]) },
        List(5) { i -> SetBlend("s$i", "s${i + 1}", i * 410_000L, 9_600, if (i == 2) null else listOf("BASS_SWAP", "ECHO_OUT", "", "BASS_SWAP", "BASS_SWAP")[i], true, listOf(12, 48, null, 20, 95)[i], i == 2) },
    )
    private val live = DjLive(played = { 0.405f }, placeMs = { 81_000L })
    private val state = mutableStateOf(page)

    private fun show(dark: Boolean = true, fontScale: Float = 1f, act: DjDeskActions = DjDeskActions(), look: DjConsoleLook = DjConsoleLook(DjConsoleDesign.CLASSIC), page: @androidx.compose.runtime.Composable () -> Unit = { DjScreenContent(state.value, DjScreenActions(desk = act), 0.dp, live = live, look = look) }) {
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

    private val setup = mutableStateOf(DjSetup())

    @Test fun everyBuiltInLayoutShowsItsPanels() {
        show()
        for ((name, l) in DjLayout.BUILT_IN) {
            state.value = page.copy(setup = DjSetup(layout = l), set = mixed)
            compose.waitForIdle()
            for ((p, tag) in mapOf(DjPanel.LANES to "aiDjLanes", DjPanel.QUICK to "aiDjQuick", DjPanel.VISUAL to "aiDjVisual", DjPanel.REPORT to "aiDjLiveReport")) {
                if (tag == "aiDjLanes") continue
                val n = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().size
                assertEquals("$name: $p", if (p in l.panels) 1 else 0, n)
            }
            compose.onNodeWithTag("aiDjSetup").assertExists()
            shot("layout-${name.lowercase()}")
        }
    }

    @Test fun theQuickKeysAndTheGesturesDoWhatWasPicked() {
        val did = mutableListOf<DjAction>()
        state.value = page.copy(setup = DjSetup(layout = DjLayout(listOf(DjPanel.QUICK)), gestures = mapOf(DjGesture.DOUBLE_TAP to DjAction.NEXT, DjGesture.SWIPE_LEFT to DjAction.PREVIOUS)))
        show(act = DjDeskActions(run = { did += it }))
        tap("aiDjQuick:LOOP")
        val deck = compose.onNodeWithTag("aiDjPlayingDeck")
        deck.performTouchInput { doubleClick() }; compose.waitForIdle()
        deck.performTouchInput { swipeLeft() }; compose.waitForIdle()
        deck.performTouchInput { longClick() }; compose.waitForIdle()
        assertEquals(listOf(DjAction.LOOP, DjAction.NEXT, DjAction.PREVIOUS), did)
        compose.onNodeWithTag("aiDjStems").assertExists()
    }

    @Test fun everyVisualizerIsDrawn() {
        val heard = com.aurix.studio.ui.player.VisualizerState().apply { for (i in bands.indices) bands[i] = (0.95f - i * 0.6f / bands.size) * (0.55f + 0.45f * kotlin.math.sin(i * 0.9f)) }
        show { DjScreenContent(state.value, DjScreenActions(), 0.dp, live = DjLive(played = { 0.4f }, levels = heard), look = DjTheme.LAGOON.look) }
        for (v in DjVisual.entries) { state.value = page.copy(setup = DjSetup(layout = DjLayout(listOf(DjPanel.VISUAL)), visual = v)); compose.waitForIdle(); compose.onNodeWithTag("aiDjVisual").assertExists(); shot("visual-" + v.name.lowercase()) }
    }

    private fun showSetup(dark: Boolean = true, fontScale: Float = 1f, listen: (((Int) -> Unit)?) -> Unit = {}) = show(dark, fontScale) { DjSetupContent(setup.value, { with -> setup.value = with(setup.value) }, listen, 0.dp) }

    @Test @Config(qualifiers = "w360dp-h3600dp-xhdpi") fun thePageIsSetUp() {
        var key: ((Int) -> Unit)? = null
        showSetup(listen = { key = it })
        shot("setup-dark")
        tap("djPanel:VISUAL"); tap("djUp:BLEND"); tap("djLayoutSave"); tap("djTheme:ICE"); tap("djQuick:CUE_1"); tap("djQuick:STAY")
        assertEquals(DjPanel.BLEND, setup.value.layout.panels.first()); assertTrue(DjPanel.VISUAL in setup.value.layout.panels)
        assertEquals(1, setup.value.saved.size); assertEquals("ICE", setup.value.theme); assertTrue(DjAction.STAY in setup.value.quick && DjAction.CUE_1 !in setup.value.quick)
        tap("djKey:LOOP"); key!!.invoke(android.view.KeyEvent.KEYCODE_Q); compose.waitForIdle()
        assertEquals(DjAction.LOOP, setup.value.keys[android.view.KeyEvent.KEYCODE_Q]); assertEquals(null, key)
        tap("djReset")
        assertEquals("what was saved stays", DjSetup(saved = setup.value.saved), setup.value)
    }

    @Test @Config(qualifiers = "w320dp-h5600dp-xhdpi") fun theSetupFitsASmallPhoneWithLargeText() { showSetup(dark = false, fontScale = 1.5f); shot("setup-320") }

    @Test @Config(qualifiers = "w360dp-h2600dp-xhdpi") fun aSetIsReportedOn() {
        val shared = mutableListOf<Long>()
        show { DjReportsContent(listOf(mixed, mixed.copy(id = 1_798_800_000_000, endedAt = 1_798_801_000_000, mood = "CHILL")), { shared += it.id }, {}, 0.dp) }
        shot("reports")
        tap("djSet:${mixed.id}")
        for (t in listOf("djReportScore", "djReportText", "djReportEnergy", "djReportBpm", "djReportKeys", "djReportBlends")) compose.onNodeWithTag(t).assertExists()
        shot("report-set")
        tap("djReportShare")
        assertEquals(listOf(mixed.id), shared)
        assertTrue(reportLines(mixed, DjScores.report(mixed)).any { "Gulabi Shaam" in it })
    }

    @Test @Config(qualifiers = "w320dp-h4200dp-xhdpi") fun aReportFitsASmallPhoneWithLargeText() { show(dark = false, fontScale = 1.5f) { DjReportsContent(listOf(mixed), {}, {}, 0.dp) }; tap("djSet:${mixed.id}"); shot("report-320") }

    @Test fun withoutASetTheReportsSayHowToGetOne() { show { DjReportsContent(emptyList(), {}, {}, 0.dp) }; compose.onNodeWithText(tr(R.string.report_none)).assertExists() }

    @Test fun aSongIsSplitAndItsHalvesArePlayedAndShared() {
        val did = mutableListOf<String>()
        val made = listOf(SongStems("m", MashupOf("s0", "Raat Ki Dhun", "Asha Verma"), 214.0, 0, rough = true))
        val now = mutableStateOf<StemState>(StemState.Idle)
        show { StemScreenContent(set[0].song, now.value, made, "210 MB", "mVOICE", StemScreenActions(make = { did += "make" }, stop = { did += "stop" }, play = { _, x -> did += "play $x" }, share = { _, x -> did += "share $x" }, delete = { did += "delete" }), 0.dp) }
        shot("stems")
        for (t in listOf("stemMake", "stemPlay:VOICE", "stemShare:MUSIC", "stemDelete")) tap(t)
        now.value = StemState.Working(MashupStage.entries[1], 0.4f); compose.waitForIdle()
        shot("stems-working"); tap("stemStop")
        now.value = StemState.Failed(tr(R.string.stems_failed)); compose.waitForIdle()
        compose.onNodeWithTag("stemFailed").assertExists()
        assertEquals(listOf("make", "play VOICE", "share MUSIC", "delete", "stop"), did)
    }

    @Test fun everyThemeIsDrawn() {
        val t = mutableStateOf(DjTheme.CLUB)
        show { DjScreenContent(state.value, DjScreenActions(), 0.dp, live = live, look = t.value.look) }
        state.value = page.copy(setup = DjSetup(layout = DjLayout(emptyList())))
        for (x in DjTheme.entries) { t.value = x; compose.waitForIdle(); shot("theme-" + x.name.lowercase()) }
    }
}
