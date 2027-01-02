package com.aurix.studio

import android.Manifest
import android.content.Intent
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import com.aurix.studio.playback.Move
import com.aurix.studio.playback.PlaybackServices
import com.aurix.studio.playback.QueueKind
import com.aurix.studio.playback.QueueSource
import com.aurix.studio.playback.sing.PcmDecoder
import com.aurix.studio.record.RecordState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The AI DJ by hand on a running phone: a jump, a cue, "Mix now" with a picked effect, and all of it recorded. */
@RunWith(AndroidJUnit4::class)
@LargeTest
@Live
class DjByHandAppTest {
    private val on = InstrumentationRegistry.getInstrumentation()
    private val app = on.targetContext.applicationContext
    private val c get() = (app as AurixApp).container
    private fun <T> main(block: suspend () -> T): T = runBlocking { withContext(Dispatchers.Main) { block() } }
    private fun shell(cmd: String) = on.uiAutomation.executeShellCommand(cmd).use { android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes().decodeToString() }
    private fun until(ms: Long, what: String, done: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { if (done()) return; Thread.sleep(100) }
        throw AssertionError("not in ${ms / 1000} s: $what")
    }
    private val at get() = main { c.player.position }

    @Test fun theListenerMixesAndRecordsIt() {
        assumeTrue("live test: run with record=true", InstrumentationRegistry.getArguments().getString("record") == "true")
        c.settings.setOpenIn(com.aurix.studio.data.prefs.OpenIn.MUSIC)
        app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        c.settings.setOnboarded(true)
        Thread.sleep(5_000)
        on.uiAutomation.grantRuntimePermission(app.packageName, Manifest.permission.RECORD_AUDIO)
        // Android's own question answered beforehand: nobody is here to tap it.
        Log.i(TAG, "projection: " + shell("appops set ${app.packageName} PROJECT_MEDIA allow"))
        val songs = listOf(96.0, 100.0, 98.0).mapIndexed { i, bpm -> MadeSongs.song(app, "Hand $i", bpm, 220.0, i + 40) }
        runBlocking { for (s in songs) c.mixTempo.measure(s.id, network = false, edges = true, key = true, wave = true, beats = true) }
        main { c.player.playDjSet(songs, QueueSource(QueueKind.PLAYLIST, "By hand")) }
        until(30_000, "the set plays") { c.player.isPlaying.value && c.dj.on.value && at > 2_000 }
        val first = c.player.currentSong.value!!.id

        main { c.mixRecorder.start() }
        until(30_000, "recording (${c.mixRecorder.state.value})") { c.mixRecorder.state.value is RecordState.Recording }

        val before = at
        assertTrue("a jump on", main { c.player.beatJump(16) })
        Thread.sleep(1_500)
        Log.i(TAG, "jumped from $before to $at")
        assertTrue("sixteen beats on: $before to $at", at - before in 9_000..16_000)
        main { c.player.cue(0) }
        val cue = c.djCues.of(first)[0]
        Thread.sleep(3_000)
        main { c.player.cue(0) }
        Thread.sleep(800)
        Log.i(TAG, "cue at $cue, back at $at")
        assertTrue("back at the cue: $cue, $at", cue != null && at - cue in -200..3_000)

        main { c.player.djTake { it.copy(move = Move.BASS_SWAP, beats = 8) } }
        assertTrue("mix now", main { c.player.djMixNow() })
        until(60_000, "the next song has come in") { c.player.currentSong.value?.id != first }
        // (The song changes a moment before the blend is told of, so that nothing is told isn't yet its end.)
        until(40_000, "the blend is over and in the set's report") { c.mixState.blend.value == null && !c.djLog.live.value?.blends.isNullOrEmpty() }
        assertEquals("the effect picked", Move.BASS_SWAP, main { PlaybackServices.mixForTest?.recentMoves?.lastOrNull() })
        assertTrue("the AI DJ has the decks again", !c.dj.hands.value.any)
        // What was played is in the set's report.
        val set = c.djLog.live.value
        Log.i(TAG, "set: ${set?.songs?.map { "${it.title} ${it.bpm} ${it.key} ${it.energy}" }} ${set?.blends}")
        Log.i(TAG, "score: ${set?.let { com.aurix.studio.data.DjScores.report(it).scores }}")
        val b = set?.blends?.single()
        assertEquals("a new set has a report of its own, from its first song on", first, set?.songs?.first()?.id)
        assertEquals("the blend's songs", first to c.player.currentSong.value?.id, b?.fromId to b?.toId)
        assertTrue("by hand", b!!.byHand)
        assertEquals(Move.BASS_SWAP.name, b.move)
        // The widget's keys, and a loop let go of again.
        for (looping in listOf(true, false)) {
            Log.i(TAG, "loop ${c.player.loop.value}, playing ${c.player.isPlaying.value}, at $at, DJ ${c.dj.on.value}")
            app.sendBroadcast(Intent(com.aurix.studio.widget.Widgets.ACTION_DJ + "LOOP").setClass(app, com.aurix.studio.widget.WidgetActionReceiver::class.java))
            until(15_000, "loop $looping") { (c.player.loop.value != null) == looping }
        }

        main { c.mixRecorder.stop() }
        until(20_000, "the recording is kept") { c.mixRecorder.made.value.isNotEmpty() && c.mixRecorder.state.value == RecordState.Idle }
        val m = c.mixRecorder.made.value.first()
        var sum = 0.0; var n = 0L
        PcmDecoder(app, android.net.Uri.fromFile(c.mixRecorder.fileOf(m))).use { d -> while (true) { val x = d.read() ?: break; for (v in x) sum += v * v; n += x.size } }
        val loud = kotlin.math.sqrt(sum / n.coerceAtLeast(1))
        Log.i(TAG, "recorded ${m.title}: ${m.seconds} s, loudness $loud")
        main { c.player.player?.pause() }
        assertTrue("seconds: ${m.seconds}", m.seconds > 15)
        assertTrue("there's sound in it: $loud", loud > 0.003)
    }

    private companion object { const val TAG = "DjByHandAppTest" }
}
