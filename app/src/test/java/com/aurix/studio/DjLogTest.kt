package com.aurix.studio

import android.view.KeyEvent
import com.aurix.studio.data.BlendScore
import com.aurix.studio.data.DjLayout
import com.aurix.studio.data.DjLog
import com.aurix.studio.data.DjPanel
import com.aurix.studio.data.DjScores
import com.aurix.studio.data.DjSet
import com.aurix.studio.data.DjSetup
import com.aurix.studio.data.DjSetupStore
import com.aurix.studio.data.SetBlend
import com.aurix.studio.data.SetReport
import com.aurix.studio.data.SetSong
import com.aurix.studio.playback.DjAction
import com.aurix.studio.playback.mashup.MashupBlock
import com.aurix.studio.playback.mashup.MashupOptions
import com.aurix.studio.playback.mashup.MashupPlan
import com.aurix.studio.playback.mashup.Part
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** What a set is given for its blends, how it's kept, and the page's setup. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class DjLogTest {
    @get:Rule val folder = TemporaryFolder()

    private fun song(id: String, bpm: Int? = null, key: String? = null, energy: Int? = null) = SetSong(id, "Song $id", "Singer", 0, bpm, key, energy)
    private fun blend(a: String, b: String, apart: Int? = 10, matched: Boolean = true, decks: Boolean = false, move: String? = "BASS_SWAP") = SetBlend(a, b, 0, 8_000, move, matched, apart, decks)

    @Test fun keysNextToEachOtherOnTheWheelFit() {
        for ((a, b) in listOf("8A" to "8A", "8A" to "8B", "8A" to "9A", "12A" to "1A", "1B" to "12B")) assertEquals("$a $b", true, DjScores.keysFit(a, b))
        for ((a, b) in listOf("8A" to "9B", "8A" to "3A", "1A" to "11A")) assertEquals("$a $b", false, DjScores.keysFit(a, b))
        assertNull(DjScores.keysFit(null, "8A")); assertNull(DjScores.keysFit("what", "8A"))
    }

    @Test fun aBlendIsJudgedByWhatWasMeasured() {
        val a = song("a", 100, "8A", 5)
        assertEquals(BlendScore(100, 100, 100, 100, 100), DjScores.of(blend("a", "b"), a, song("b", 102, "9A", 6)))
        // The beats count the most: the same pair, 120 ms apart.
        val off = DjScores.of(blend("a", "b", apart = 120), a, song("b", 102, "9A", 6))!!
        assertEquals(20, off.beats); assertEquals(68, off.total)
        assertEquals("half the speed is the same speed", 100, DjScores.of(blend("a", "b"), a, song("b", 50, "8A", 5))!!.tempo)
        assertNull("nothing read, nothing said", DjScores.of(blend("a", "b", apart = null), song("a"), song("b")))
        assertNull("beats not brought together aren't judged", DjScores.of(blend("a", "b", matched = false), a, song("b", 130, "3B", 9))!!.beats)
    }

    @Test fun aReportFindsTheBestTheWeakestAndWhatToDo() {
        val set = DjSet(1_000, 601_000, "PARTY", listOf(song("a", 98, "8A", 5), song("b", 100, "9A", 6), song("c", 111, "3B", 7)), listOf(blend("a", "b"), blend("b", "c"), blend("c", "x", apart = null)))
        val r = DjScores.report(set)
        assertEquals(0, r.best); assertEquals(1, r.weakest); assertNull("one of an unknown song isn't counted", r.scores[2])
        assertEquals(2, r.keyed); assertEquals(1, r.inKey); assertEquals(98, r.slowest); assertEquals(111, r.fastest)
        assertEquals(listOf(95 to 1, 100 to 1, 105 to 0, 110 to 1), r.tempos)
        assertEquals(SetReport.Advice.KEYS, r.advice)
        assertEquals(3, DjScores.summary(listOf(set)).blends)
        val none = DjScores.report(DjSet(1, 2, "PARTY"))
        assertNull(none.average); assertNull(none.best); assertNull(none.advice); assertTrue(none.tempos.isEmpty())
    }

    @Test fun setsAreKeptOnceTheyHaveABlendAndReadAgain() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        var clock = 10_000L
        val read = { _: String -> Triple(100 as Int?, "8A" as String?, null as Int?) }
        val log = DjLog(folder.root, scope) { clock }
        log.begin("PARTY"); log.song(song("a"), read)
        assertTrue("a song alone isn't a set", log.sets.value.isEmpty())
        clock += 60_000; log.song(song("b"), read); log.blend(blend("a", "b"), read)
        log.blend(blend("of the set before", "b"), read)
        val kept = log.sets.value.single()
        assertEquals("one begun in another set isn't counted", 1, kept.blends.size)
        assertEquals(listOf(0L, 60_000L), kept.songs.map { it.atMs }); assertEquals(100, kept.songs[0].bpm); assertEquals(60_000, kept.lengthMs)
        until { folder.root.list().orEmpty().any { it == "10000.json" && java.io.File(folder.root, it).length() > 0 } }
        val again = DjLog(folder.root, scope) { clock }
        until { again.sets.value.isNotEmpty() }
        assertEquals(kept, again.sets.value.single())
        again.delete(kept.id)
        until { folder.root.list().orEmpty().isEmpty() }
        assertTrue(again.sets.value.isEmpty())
    }
    private fun until(done: () -> Boolean) { val end = System.nanoTime() + 5_000_000_000; while (!done()) { assertTrue("took too long", System.nanoTime() < end); Thread.sleep(20) } }

    @Test fun theSetupIsKeptAndABrokenOneIsTheAppsOwn() {
        val s = DjSetup().show(DjPanel.VISUAL, true).move(DjPanel.VISUAL, -7).key(DjAction.LOOP, KeyEvent.KEYCODE_M)
        assertEquals(DjPanel.VISUAL, s.layout.panels.first())
        assertEquals("a key does one thing", DjAction.LOOP, s.keys[KeyEvent.KEYCODE_M]); assertFalse(DjAction.MIX_NOW in s.keys.values); assertNull(s.keys[KeyEvent.KEYCODE_L])
        assertEquals(s, DjSetupStore.decode(DjSetupStore.encode(s)))
        assertEquals(DjSetup(), DjSetupStore.decode("{broken")); assertEquals(DjSetup(), DjSetupStore.decode(null))
        assertEquals("past the end, it stays", s, s.move(DjPanel.VISUAL, -1))
        assertTrue(DjLayout.BUILT_IN.all { (_, l) -> l.panels == l.panels.distinct() })
    }

    @Test fun aKeyboardsKeysAreTakenOnlyWhileThePageIsOpen() {
        val store = DjSetupStore(RuntimeEnvironment.getApplication())
        fun key(code: Int, action: Int = KeyEvent.ACTION_DOWN, meta: Int = 0) = KeyEvent(0, 0, action, code, 0, meta)
        val did = mutableListOf<DjAction>()
        assertFalse(store.pressed(key(KeyEvent.KEYCODE_M)))
        store.onAction = { did += it }
        assertTrue(store.pressed(key(KeyEvent.KEYCODE_M))); assertTrue(store.pressed(key(KeyEvent.KEYCODE_M, KeyEvent.ACTION_UP)))
        assertFalse("the arrows move through the page", store.pressed(key(KeyEvent.KEYCODE_DPAD_DOWN)))
        assertFalse("Ctrl+M is someone else's", store.pressed(key(KeyEvent.KEYCODE_M, meta = KeyEvent.META_CTRL_ON)))
        assertFalse("nothing is on Q", store.pressed(key(KeyEvent.KEYCODE_Q)))
        assertEquals(listOf(DjAction.MIX_NOW), did)
    }

    @Test fun aMashupSetByHandIsFasterAndHigher() {
        val plan = MashupPlan(emptyList(), listOf(MashupBlock(Part.FIRST, 0, -1, 4, 2.0)), true, listOf(0, -1))
        assertTrue(plan === plan.with(MashupOptions(voice = 1.2f)))
        val p = plan.with(MashupOptions(up = 2, speed = 1.1f))
        assertEquals(8 / 1.1, p.seconds, 0.001); assertEquals(listOf(2, 1), p.ups)
    }
}
