package com.aurix.studio

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import com.aurix.studio.data.model.ArtistRef
import com.aurix.studio.data.model.Song
import com.aurix.studio.playback.mashup.Mashup
import com.aurix.studio.playback.mashup.MashupLength
import com.aurix.studio.playback.mashup.MashupState
import com.aurix.studio.playback.mashup.Part
import com.aurix.studio.playback.mashup.VideoState
import com.aurix.studio.playback.mashup.VideoWish
import com.aurix.studio.playback.sing.PcmDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * The AI DJ's mashup and Video DJ from end to end on a device: two made-up songs become one file, and that becomes a
 * video. The beat finder and the voice separation are the real ones, downloaded as they are for a listener.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
@Live
class MashupAppTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
    private val c get() = (app as PrismApp).container

    /** Drums, chords and a tune (the tune in bars 8–23 and 32–55), at [bpm], as a file of the phone's. */
    private fun song(name: String, bpm: Double, root: Double, seed: Int): Song {
        val rate = 44_100
        val beat = 60 / bpm
        val bars = 60
        val n = ((bars * 4 * beat + 2) * rate).toInt()
        val mid = FloatArray(n); val side = FloatArray(n)
        val r = Random(seed)
        val chords = listOf(0, 5, 7, 0)
        fun at(i: Int, len: Double, f: (Double) -> Double, into: FloatArray) { for (k in 0 until (len * rate).toInt()) if (i + k in 0 until n) into[i + k] += f(k.toDouble() / rate).toFloat() }
        for (b in 0 until bars * 4) {
            val i = ((0.5 + b * beat) * rate).toInt()
            if (b % 2 == 0) at(i, 0.3, { t -> 0.5 * sin(2 * PI * (50 * t + 2 * (1 - exp(-t * 30)))) * exp(-t * 9) }, mid)
            else at(i, 0.2, { t -> 0.25 * (r.nextDouble() * 2 - 1) * exp(-t * 22) }, mid)
            for (h in 0..1) at(i + (h * beat / 2 * rate).toInt(), 0.04, { t -> 0.06 * (r.nextDouble() * 2 - 1) * exp(-t * 90) }, side)
            val base = root * Math.pow(2.0, chords[b / 4 % 4] / 12.0)
            if (b % 4 == 0) for ((k, m) in listOf(1.0, 1.26, 1.5).withIndex()) at(i, beat * 4, { t -> 0.07 * sin(2 * PI * base * m * t) }, if (k == 0) mid else side)
            if (b / 4 in 8..23 || b / 4 in 32..55) {
                val f = base * 2 * listOf(1.0, 1.125, 1.26, 1.5)[r.nextInt(4)]
                at(i, beat * 0.9, { t -> (1..6).sumOf { h -> sin(2 * PI * f * h * t + 0.3 * sin(2 * PI * 5.5 * t)) / h } * 0.16 * minOf(1.0, t * 30, (beat * 0.9 - t) * 20) }, mid)
            }
        }
        val bytes = ByteArray(44 + n * 4)
        fun int(o: Int, v: Int, size: Int) { for (k in 0 until size) bytes[o + k] = (v shr (8 * k)).toByte() }
        "RIFF".toByteArray().copyInto(bytes, 0); int(4, 36 + n * 4, 4); "WAVEfmt ".toByteArray().copyInto(bytes, 8)
        int(16, 16, 4); int(20, 1, 2); int(22, 2, 2); int(24, rate, 4); int(28, rate * 4, 4); int(32, 4, 2); int(34, 16, 2)
        "data".toByteArray().copyInto(bytes, 36); int(40, n * 4, 4)
        for (i in 0 until n) { int(44 + i * 4, ((mid[i] + side[i]).coerceIn(-1f, 1f) * 32_000).toInt(), 2); int(46 + i * 4, ((mid[i] - side[i]).coerceIn(-1f, 1f) * 32_000).toInt(), 2) }
        val uri = app.contentResolver.insert(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "$name-${System.nanoTime()}.wav"); put(MediaStore.MediaColumns.MIME_TYPE, "audio/x-wav"); put(MediaStore.MediaColumns.RELATIVE_PATH, "Music/")
        })!!
        app.contentResolver.openOutputStream(uri)!!.use { it.write(bytes) }
        return Song(Song.LOCAL_PREFIX + uri.lastPathSegment, name, listOf(ArtistRef("Test")), durationSec = n / rate)
    }

    private fun mashup(a: Song, b: Song, length: MashupLength): Mashup {
        val before = c.mashups.made.value.size
        c.mashups.make(a, b, length)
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

    private fun lengthMs(f: File): Pair<Long, MediaMetadataRetriever> = MediaMetadataRetriever().let { r -> r.setDataSource(f.path); r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong() to r }

    @Test fun twoSongsBecomeOneAndThenAVideo() {
        assumeTrue("live test: run with record=true", InstrumentationRegistry.getArguments().getString("record") == "true")
        // With the app on screen, as the page asks: out of sight, heavy work waits (BackgroundBudget).
        app.startActivity(android.content.Intent(app, MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        val t0 = System.currentTimeMillis()
        val m = mashup(song("One", 92.0, 220.0, 1), song("Two", 96.0, 246.9, 2), MashupLength.REEL)
        Log.i(TAG, "made in ${System.currentTimeMillis() - t0} ms: ${m.seconds} s, turns ${m.turns}, rough ${m.rough}, parts ${m.parts}")
        assertTrue("the real beat finder should find these two can be laid over each other", !m.turns)
        assertTrue(m.parts.any { it.part == Part.SECOND_OVER_FIRST })
        // Both met half way: a bar between 2.5 s and 2.61 s.
        assertTrue("bar ${m.bars[1]}", m.bars[1] in 2.45..2.66)
        val file = c.mashups.fileOf(m)
        assertTrue(abs(lengthMs(file).first - m.seconds * 1000) < 300)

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

        // A video of photos.
        val photos = (0 until 5).map { i ->
            File(app.cacheDir, "p$i.png").also { f ->
                val b = Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888)
                Canvas(b).drawColor(Color.HSVToColor(floatArrayOf(i * 70f, 0.8f, 0.9f)))
                f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }.let(Uri::fromFile)
        }
        val first = video(m, photos, VideoWish(tall = true))
        // … and one of clips (the first video, cut up) and photos together, wide, without the names.
        val clip = File(app.cacheDir, "clip.mp4").also { first.copyTo(it, overwrite = true) }
        video(m, listOf(Uri.fromFile(clip)) + photos.take(2), VideoWish(tall = false, titles = false))
    }

    private fun video(m: Mashup, pictures: List<Uri>, wish: VideoWish): File {
        val t0 = System.currentTimeMillis()
        InstrumentationRegistry.getInstrumentation().runOnMainSync { c.videoDj.make(m, pictures, wish) }
        while (c.videoDj.state.value is VideoState.Working) { assertTrue("too long", System.currentTimeMillis() - t0 < 25 * 60_000); Thread.sleep(300) }
        assertEquals(VideoState.Idle, c.videoDj.state.value)
        val f = c.videoDj.fileOf(m)
        val (ms, r) = lengthMs(f)
        fun of(k: Int) = r.extractMetadata(k)!!.toInt()
        var (w, h) = of(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH) to of(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
        if (of(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 != 0) w = h.also { h = w }
        // The picture changes with the bars: the colors before and after each cut.
        val seen = (0 until 8).map { i -> r.getFrameAtTime((m.bars[2 * i] * 1e6 + 1_500_000).toLong(), MediaMetadataRetriever.OPTION_CLOSEST)!!.let { b -> FloatArray(3).also { Color.colorToHSV(b.getPixel(b.width / 2, b.height / 4), it) }.let { "%.0f/%.2f".format(it[0], it[2]) } } }
        Log.i(TAG, "video $w×$h, $ms ms of ${m.seconds} s, ${f.length() / 1024} KB, made in ${System.currentTimeMillis() - t0} ms, hues $seen")
        assertEquals(wish.tall, h > w)
        assertTrue("$ms ms", abs(ms - m.seconds * 1000) < 400)
        assertTrue("it has its sound", r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes")
        assertTrue("$seen", seen.toSet().size >= 3)
        return f
    }

    private companion object { const val TAG = "MashupAppTest" }
}
