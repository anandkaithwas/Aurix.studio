package com.aurix.studio

import android.content.Intent
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import com.aurix.studio.playback.Move
import com.aurix.studio.playback.PlaybackServices
import com.aurix.studio.playback.QueueKind
import com.aurix.studio.playback.QueueSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** An AI DJ set really played: three made-up songs, each left for the next by one of the DJ's own moves, on the beat. */
@RunWith(AndroidJUnit4::class)
@LargeTest
@Live
class DjBlendAppTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
    private val c get() = (app as PrismApp).container
    private fun <T> onMain(block: () -> T): T { var r: T? = null; InstrumentationRegistry.getInstrumentation().runOnMainSync { r = block() }; @Suppress("UNCHECKED_CAST") return r as T }

    @Test fun eachSongIsMixedIntoTheNextOnTheBeat() = set(0.0, mostMs = 25.0)

    /** As bands play: the speed goes up and down by 2 % through each song, so that no one tempo fits it. */
    @Test fun songsWhoseSpeedWandersStayTogetherToo() = set(0.02, mostMs = 35.0)

    /** How far apart two songs' beats really are (ms), from where they were made to be. */
    private fun apart(r: com.aurix.studio.playback.BeatReading): Double {
        fun at(id: String, ms: Long): Pair<Double, Double> {
            val b = MadeSongs.beats.getValue(id); val s = ms / 1000.0
            val i = b.indexOfLast { it <= s }.coerceIn(0, b.size - 2)
            return (s - b[i]) / (b[i + 1] - b[i]) to b[i + 1] - b[i]
        }
        val (a, beat) = at(r.fromId, r.fromMs); val (b, _) = at(r.toId, r.toMs)
        val d = b - a
        return (d - Math.round(d)) * beat * 1000
    }

    /** Who uses the processor before the set starts: what came before (a mashup, a video) has to have let go of it. */
    private fun busy() {
        fun used() = java.io.File("/proc/self/task").listFiles().orEmpty().mapNotNull { t ->
            runCatching { val x = java.io.File(t, "stat").readText(); val p = x.substringAfterLast(')').trim().split(' '); t.name to (x.substringAfter('(').substringBeforeLast(')') to p[11].toLong() + p[12].toLong()) }.getOrNull()
        }.toMap()
        val before = used(); Thread.sleep(5_000); val after = used()
        val mine = after.map { (id, v) -> v.first to v.second - (before[id]?.second ?: 0) }.filter { it.second > 0 }.sortedByDescending { it.second }
        Log.i(TAG, "in 5 s this app used ${mine.sumOf { it.second } * 10} ms of processor: ${mine.take(8).joinToString { "${it.first} ${it.second * 10}" }}")
        val top = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("top -b -n 1 -m 10 -s 9")
        android.os.ParcelFileDescriptor.AutoCloseInputStream(top).bufferedReader().readLines().forEach { if (it.isNotBlank()) Log.i(TAG, "top: $it") }
    }

    private fun set(sway: Double, mostMs: Double) {
        assumeTrue("live test: run with record=true", InstrumentationRegistry.getArguments().getString("record") == "true")
        app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        c.settings.setOnboarded(true)
        Thread.sleep(8_000)
        busy()
        val bpm = listOf(96.0, 100.0, 98.0)
        val songs = listOf(220.0, 246.9, 220.0).mapIndexed { i, root -> MadeSongs.song(app, "Set $i", bpm[i], root, i + 5, sway) }
        kotlinx.coroutines.runBlocking { for (s in songs) c.mixTempo.measure(s.id, network = false, edges = true, key = true, wave = true, beats = true) }
        for (s in songs) Log.i(TAG, "${s.title}: ${c.mixTempo.cached(s.id)} key ${c.mixTempo.key(s.id)?.name}")
        onMain { c.player.playDjSet(songs, QueueSource(QueueKind.PLAYLIST, "Test set")) }
        val end = System.currentTimeMillis() + 6 * 60_000
        var blends = 0
        var last: Pair<String, String>? = null
        val off = ArrayList<List<Double>>()
        while (blends < 2 && System.currentTimeMillis() < end) {
            val b = c.mixState.blend.value
            if (b != null && b.progress in 0.35f..0.9f) {
                if (last != b.fromId to b.toId) { last = b.fromId to b.toId; Log.i(TAG, "blend ${b.fromId} -> ${b.toId}, moves ${onMain { PlaybackServices.mixForTest?.recentMoves }}") }
            }
            if (b == null && last != null) { blends++; off += onMain { PlaybackServices.mixForTest?.lastBeats.orEmpty() }.map(::apart); Log.i(TAG, "really apart (ms): ${off.last().map { it.toInt() }}"); Log.i(TAG, "blend $blends over: now ${onMain { c.player.currentSong.value?.title }} at ${onMain { c.player.player?.currentPosition }} ms"); last = null }
            Thread.sleep(100)
        }
        val moves = onMain { PlaybackServices.mixForTest?.recentMoves.orEmpty() }
        Log.i(TAG, "moves $moves")
        onMain { c.player.player?.pause() }
        assertEquals("two hand-overs in six minutes", 2, blends)
        assertTrue("$moves", moves.size >= 2 && moves.all { it == Move.BASS_SWAP || it == Move.FILTER_OUT })
        for (o in off) {
            assertTrue("the beats were compared: $o", o.size >= 3)
            // From a third of the way in, when the next song has come up: what's before is the phone's start put right.
            val sizes = o.drop(o.size / 3).map { Math.abs(it) }.sorted()
            assertTrue("beats within $mostMs ms, half the time or more: $o", sizes[sizes.size / 2] <= mostMs)
            assertTrue("and no drifting apart toward the end: $o", Math.abs(o.last()) <= mostMs * 1.5)
        }
    }

    private companion object { const val TAG = "DjBlendAppTest" }
}
