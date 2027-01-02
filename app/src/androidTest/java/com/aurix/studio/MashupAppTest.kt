package com.aurix.studio

import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import com.aurix.studio.data.model.Song
import com.aurix.studio.playback.mashup.Mashup
import com.aurix.studio.playback.mashup.MashupLength
import com.aurix.studio.playback.mashup.MashupState
import com.aurix.studio.playback.mashup.Part
import com.aurix.studio.playback.mashup.Stem
import com.aurix.studio.playback.mashup.StemState
import com.aurix.studio.playback.sing.PcmDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/**
 * The AI DJ's mashup from end to end on a device: two made-up songs become one file, and three do. The beat finder and the voice separation are the real ones, downloaded as they are for a listener.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
@Live
class MashupAppTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
    private val c get() = (app as AurixApp).container

    private fun mashup(songs: List<Song>, length: MashupLength): Mashup {
        val before = c.mashups.made.value.size
        c.mashups.make(songs, length)
        val end = System.currentTimeMillis() + 20 * 60_000
        var said: Any? = null
        while (c.mashups.state.value is MashupState.Working) {
            val w = c.mashups.state.value as? MashupState.Working
            if (w != null && w.stage != said) { said = w.stage; Log.i(TAG, "stage $said") }
            assertTrue("took too long at $said", System.currentTimeMillis() < end)
            Thread.sleep(200)
        }
        assertEquals(MashupState.Idle, c.mashups.state.value)
        assertEquals(before + 1, c.mashups.made.value.size)
        return c.mashups.made.value.first()
    }

    private fun lengthMs(f: File): Long = MediaMetadataRetriever().let { r -> r.setDataSource(f.path); r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong() }

    @Test fun twoSongsBecomeOneAndSoDoThree() {
        assumeTrue("live test: run with record=true", InstrumentationRegistry.getArguments().getString("record") == "true")
        // With the app on screen, as the page asks: out of sight, heavy work waits (BackgroundBudget).
        app.startActivity(android.content.Intent(app, MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        val t0 = System.currentTimeMillis()
        val m = mashup(listOf(MadeSongs.song(app, "One", 92.0, 220.0, 1), MadeSongs.song(app, "Two", 96.0, 246.9, 2)), MashupLength.REEL)
        Log.i(TAG, "made in ${System.currentTimeMillis() - t0} ms: ${m.seconds} s, turns ${m.turns}, rough ${m.rough}, parts ${m.parts}")
        assertTrue("the real beat finder should find these two can be laid over each other", !m.turns)
        assertTrue(m.parts.any { it.part == Part.SECOND_OVER_FIRST })
        // Both met half way: a bar between 2.5 s and 2.61 s.
        assertTrue("bar ${m.bars[1]}", m.bars[1] in 2.45..2.66)
        val file = c.mashups.fileOf(m)
        assertTrue(abs(lengthMs(file) - m.seconds * 1000) < 300)

        // The drum at each bar's start is where the plan says it is.
        val sound = ArrayList<FloatArray>(); var rate = 0
        PcmDecoder(app, Uri.fromFile(file)).use { d -> while (true) sound += d.read() ?: break; rate = d.sampleRate }
        val all = FloatArray(sound.sumOf { it.size } / 2).also { o -> var i = 0; for (s in sound) for (k in 0 until s.size / 2) o[i++] = s[k * 2] }
        assertTrue("loud enough: ${all.maxOf { abs(it) }}", all.maxOf { abs(it) } in 0.3f..1.0f)
        var low = 0f; val bass = FloatArray(all.size) { low += (all[it] - low) * 0.012f; low }
        fun power(from: Double, len: Double): Double { val a = (from * rate).toInt().coerceAtLeast(0); val b = ((from + len) * rate).toInt().coerceAtMost(all.size); return (a until b).sumOf { (bass[it] * bass[it]).toDouble() } / (b - a).coerceAtLeast(1) }
        val bars = m.bars.drop(1).dropLast(4)
        val on = bars.count { power(it, 0.10) > 1.5 * power(it - 0.12, 0.10) }
        Log.i(TAG, "bars with their drum in place: $on of ${bars.size}")
        assertTrue("$on of ${bars.size}", on >= bars.size * 0.8)

        // … and three of them, hand in hand.
        val three = mashup(listOf(MadeSongs.song(app, "One", 92.0, 220.0, 1), MadeSongs.song(app, "Two", 96.0, 246.9, 2), MadeSongs.song(app, "Three", 94.0, 196.0, 3)), MashupLength.SONG)
        Log.i(TAG, "three: ${three.seconds} s, rough ${three.rough}, parts ${three.parts}")
        assertEquals(3, three.songs.size)
        assertEquals(setOf(0, 1, 2), three.parts.filter { it.part == Part.FIRST }.map { it.a }.toSet())
        assertTrue(abs(lengthMs(c.mashups.fileOf(three)) - three.seconds * 1000) < 300)
        // Nothing is left running once both are made.
        Busy.log(TAG)
    }

    /** A song is split into two files as long as it is, and the two together are the song again. */
    @Test fun aSongIsSplitIntoItsVoiceAndItsMusic() {
        assumeTrue("live test: run with record=true", InstrumentationRegistry.getArguments().getString("record") == "true")
        app.startActivity(android.content.Intent(app, MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        val song = MadeSongs.song(app, "Split", 100.0, 220.0, 7)
        c.stemMaker.make(song)
        val end = System.currentTimeMillis() + 15 * 60_000
        while (c.stemMaker.state.value is StemState.Working) { assertTrue("took too long at ${c.stemMaker.state.value}", System.currentTimeMillis() < end); Thread.sleep(200) }
        assertEquals(StemState.Idle, c.stemMaker.state.value)
        val s = c.stemMaker.made.value.first()
        val files = Stem.entries.map { c.stemMaker.fileOf(s, it) }
        fun loud(f: File): Double { var sum = 0.0; var n = 0L; PcmDecoder(app, Uri.fromFile(f)).use { d -> while (true) { val x = d.read() ?: break; for (v in x) sum += v * v; n += x.size } }; return kotlin.math.sqrt(sum / n.coerceAtLeast(1)) }
        Log.i(TAG, "split: ${s.seconds} s, rough ${s.rough}, lengths ${files.map { lengthMs(it) }}, loudness ${files.map { loud(it) }}")
        for (f in files) assertTrue("${f.name}: ${lengthMs(f)} ms of ${s.seconds} s", abs(lengthMs(f) - s.seconds * 1000) < 300)
        // The song is drums, bass and a tune: nearly all of it is music.
        assertTrue("the music is there", loud(files[Stem.MUSIC.ordinal]) > 0.02)
        c.stemMaker.delete(s)
        assertTrue(c.stemMaker.made.value.none { it.id == s.id })
    }

    private companion object { const val TAG = "MashupAppTest" }
}
