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
    private val c get() = (app as AurixApp).container
    private fun <T> onMain(block: () -> T): T { var r: T? = null; InstrumentationRegistry.getInstrumentation().runOnMainSync { r = block() }; @Suppress("UNCHECKED_CAST") return r as T }

    @Test fun eachSongIsMixedIntoTheNextOnTheBeat() = set(0.0, mostMs = 25.0)

    /** As bands play: the speed goes up and down by 2 % through each song, so that no one tempo fits it. */
    @Test fun songsWhoseSpeedWandersStayTogetherToo() = set(0.02, mostMs = 35.0)

    /** The next songs split into their layers and handed over on the live decks: on time, nothing missing, the player in step. */
    @Test fun theDecksMixSongsInLayers() {
        assumeTrue("live test: run with record=true", InstrumentationRegistry.getArguments().getString("record") == "true")
        // "Music or video?" answered: the same screen as before there was one.
        c.settings.setOpenIn(com.aurix.studio.data.prefs.OpenIn.MUSIC)
        app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        c.settings.setOnboarded(true)
        Thread.sleep(5_000)
        val songs = listOf(96.0, 100.0, 98.0, 95.0).mapIndexed { i, bpm -> MadeSongs.song(app, "Deck $i", bpm, listOf(220.0, 246.9)[i % 2], i + 20) }
        kotlinx.coroutines.runBlocking { for (s in songs) c.mixTempo.measure(s.id, network = false, edges = true, key = true, wave = true, beats = true) }
        onMain { PlaybackServices.mixForTest?.decksOn = true; c.player.playDjSet(songs, QueueSource(QueueKind.PLAYLIST, "Deck set")) }
        val before = onMain { PlaybackServices.mixForTest?.decksPlayed ?: 0 }
        val end = System.currentTimeMillis() + 12 * 60_000
        var held = false; var loudest = FloatArray(8); var said: Any? = null
        while (System.currentTimeMillis() < end) {
            val ready = c.dj.decks.value
            if (ready != said) { said = ready; Log.i(TAG, "decks $ready") }
            // This phone in a computer is slow: the song waits near its end for the decks a real one has ready long before.
            val left = onMain { c.player.player?.let { it.duration - it.currentPosition } ?: 0L }
            if (!held && (ready?.ready ?: 0) == 0 && left in 1..70_000) { held = true; onMain { c.player.player?.pause() }; Log.i(TAG, "waiting for the decks") }
            if (held && (ready?.ready ?: 0) > 0) { held = false; onMain { c.player.player?.play() } }
            c.mixState.layers?.let { h -> loudest = FloatArray(8) { maxOf(loudest[it], h[it]) } }
            if (onMain { PlaybackServices.mixForTest?.decksPlayed ?: 0 } > before) break
            Thread.sleep(100)
        }
        val (off, late) = onMain { PlaybackServices.mixForTest?.lastDeck } ?: (null to -1L)
        Log.i(TAG, "decks played ${onMain { PlaybackServices.mixForTest?.decksPlayed }}, the player $off ms off, $late frames late, layers ${loudest.map { "%.3f".format(it) }}")
        Thread.sleep(3_000)
        val on = onMain { c.player.player?.isPlaying }
        onMain { c.player.player?.pause() }
        assertTrue("a hand-over on the decks in twelve minutes", onMain { PlaybackServices.mixForTest?.decksPlayed ?: 0 } > before)
        assertEquals("the music goes on", true, on)
        assertTrue("the player took over in step: $off ms", off != null && Math.abs(off) <= 30)
        assertTrue("frames that came late: $late", late in 0..4_410)
        assertTrue("both songs' layers were heard: ${loudest.toList()}", loudest.take(4).count { it > 0.01f } >= 3 && loudest.drop(4).count { it > 0.01f } >= 3)
    }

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

    private fun set(sway: Double, mostMs: Double) {
        assumeTrue("live test: run with record=true", InstrumentationRegistry.getArguments().getString("record") == "true")
        // "Music or video?" answered: the same screen as before there was one.
        c.settings.setOpenIn(com.aurix.studio.data.prefs.OpenIn.MUSIC)
        app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        c.settings.setOnboarded(true)
        Thread.sleep(8_000)
        Busy.log(TAG)
        val bpm = listOf(96.0, 100.0, 98.0)
        val songs = listOf(220.0, 246.9, 220.0).mapIndexed { i, root -> MadeSongs.song(app, "Set $i", bpm[i], root, i + 5, sway) }
        kotlinx.coroutines.runBlocking { for (s in songs) c.mixTempo.measure(s.id, network = false, edges = true, key = true, wave = true, beats = true) }
        for (s in songs) Log.i(TAG, "${s.title}: ${c.mixTempo.cached(s.id)} key ${c.mixTempo.key(s.id)?.name}")
        // The hand-overs of the DJ's own moves; the decks' have a test of their own.
        onMain { PlaybackServices.mixForTest?.decksOn = false; c.player.playDjSet(songs, QueueSource(QueueKind.PLAYLIST, "Test set")); PlaybackServices.mixForTest?.decksOn = false }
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
