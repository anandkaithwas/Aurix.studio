package com.aurix.studio

import android.content.Intent
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import com.aurix.studio.playback.PlaybackServices
import com.aurix.studio.playback.QueueKind
import com.aurix.studio.playback.QueueSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Beat Loop and the Queue Rack in the app itself, playing for real: the player's own clock, its stuck-player check and all. */
@RunWith(AndroidJUnit4::class)
@LargeTest
@Live
class BeatLoopAppTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
    private val c get() = (app as PrismApp).container
    private fun <T> onMain(block: () -> T): T { var r: T? = null; InstrumentationRegistry.getInstrumentation().runOnMainSync { r = block() }; @Suppress("UNCHECKED_CAST") return r as T }
    private val place get() = onMain { c.player.position }
    private fun wait(what: String, ms: Long = 20_000, until: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + ms
        while (!onMain(until)) { assertTrue("waited for: $what", SystemClock.elapsedRealtime() < end); Thread.sleep(50) }
    }

    @Test fun aLoopGoesRoundOnTheBeatAndTheSongGoesOn() {
        assumeTrue("live test: run with record=true", InstrumentationRegistry.getArguments().getString("record") == "true")
        app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        c.settings.setOnboarded(true)
        Thread.sleep(8_000)
        val songs = listOf(MadeSongs.song(app, "Loop 0", 100.0, 220.0, 5, sway = 0.02), MadeSongs.song(app, "Loop 1", 96.0, 246.9, 6))
        val beats = MadeSongs.beats.getValue(songs[0].id)
        onMain { c.player.playQueue(songs, 0, QueueSource(QueueKind.PLAYLIST, "Loop list", originId = "loop-test")) }
        wait("the song playing") { c.player.isPlaying.value && c.player.position > 1_000 }
        assertTrue("its beat is heard", runBlocking { c.player.beatsFor(songs[0].id) })
        onMain { c.player.seekTo(30_000) }
        wait("the seek") { c.player.position in 30_200..34_000 }

        assertTrue(runBlocking { withContext(Dispatchers.Main) { c.player.loopBeats(4) } })
        val loop = c.player.loop.value!!
        val off = listOf(loop.fromMs, loop.toMs!!).map { ms -> beats.minOf { Math.abs(it * 1000 - ms) } }
        Log.i(TAG, "loop ${loop.fromMs} - ${loop.toMs}, off the true beats by $off ms")
        assertTrue("on the song's real beats: $off", off.all { it < 25 })
        // Longer than the player lets a place stand still (30 s on an emulator).
        val seen = ArrayList<Long>(); var rounds = 0
        val end = SystemClock.elapsedRealtime() + 45_000
        while (SystemClock.elapsedRealtime() < end) {
            val at = place
            if (seen.isNotEmpty() && at < seen.last() - 500) rounds++
            seen += at; Thread.sleep(50)
            assertNull(onMain { PlaybackServices.playerForTest?.playerError ?: c.player.player?.playerError })
        }
        Log.i(TAG, "rounds $rounds, places ${seen.drop(100).min()} to ${seen.max()}")
        assertTrue("it went round: $rounds", rounds >= 15)
        assertTrue(seen.drop(100).all { it >= loop.fromMs - 50 && it <= loop.toMs!! + 50 })

        // Made slower, it goes on.
        onMain { c.player.setMusicSpeed(0.8f) }
        Thread.sleep(6_000)
        assertEquals(0.8f, onMain { c.player.player!!.playbackParameters.speed })
        assertNotNull(c.player.loop.value)
        assertTrue("${place}", place in (loop.fromMs - 400).toLong()..(loop.toMs!! + 100).toLong())
        onMain { c.player.setMusicSpeed(1f) }
        Thread.sleep(3_000)

        // Let go of: the song goes on from the loop's end, at its own pace.
        onMain { c.player.endLoop() }
        wait("the song going on") { c.player.position > loop.toMs!! + 1_000 }
        val a = place; val t = SystemClock.elapsedRealtime(); Thread.sleep(8_000)
        val ran = place - a; val took = SystemClock.elapsedRealtime() - t
        Log.i(TAG, "after it: $ran ms of song in $took ms")
        assertTrue("$ran in $took", Math.abs(ran - took) < 600)

        // The next song, and back to this list from the rack.
        val left = place
        onMain { c.player.playQueue(listOf(songs[1], songs[0]), 0, QueueSource(QueueKind.PLAYLIST, "Other list", originId = "other-test")) }
        wait("the other list") { c.player.currentSong.value?.id == songs[1].id && c.player.isPlaying.value }
        assertNull("a loop is its song's", c.player.loop.value)
        val row = runBlocking { kotlinx.coroutines.withTimeout(10_000) { c.queueRack.rows.let { f -> while (f.value.none { it.title == "Loop list" }) kotlinx.coroutines.delay(50); f.value.first { it.title == "Loop list" } } } }
        assertTrue(runBlocking { withContext(Dispatchers.Main) { c.player.playFromRack(row.id) } })
        wait("the first list again") { c.player.currentSong.value?.id == songs[0].id && c.player.isPlaying.value }
        Log.i(TAG, "left at $left, back at $place")
        assertTrue("where it was left: $left, now $place", place in left - 1_500..left + 5_000)
        onMain { c.player.player?.pause() }
    }

    private companion object { const val TAG = "BeatLoopAppTest" }
}
