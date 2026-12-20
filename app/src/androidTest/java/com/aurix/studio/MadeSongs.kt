package com.aurix.studio

import android.content.ContentValues
import android.provider.MediaStore
import com.aurix.studio.data.model.ArtistRef
import com.aurix.studio.data.model.Song
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Songs made up for the device tests, with beats at exactly known times. */
object MadeSongs {
    /** Drums, chords and a tune (the tune in bars 8–23 and 32–55), at [bpm], as a file of the phone's. */
    /** Where each made song's beats really are (s), by its id. */
    val beats = HashMap<String, DoubleArray>()

    /** [sway]: how far the speed wanders either side of [bpm] (0.02: 2 %), slowly up and down as a band's does. */
    fun song(app: android.content.Context, name: String, bpm: Double, root: Double, seed: Int, sway: Double = 0.0): Song {
        val rate = 44_100
        val bars = 60
        val starts = DoubleArray(bars * 4 + 1).also { it[0] = 0.5; for (b in 1..bars * 4) it[b] = it[b - 1] + 60 / (bpm * (1 + sway * sin(2 * PI * b / 70 + seed))) }
        val n = ((starts.last() + 1.5) * rate).toInt()
        val mid = FloatArray(n); val side = FloatArray(n)
        val r = Random(seed)
        val chords = listOf(0, 5, 7, 0)
        fun at(i: Int, len: Double, f: (Double) -> Double, into: FloatArray) { for (k in 0 until (len * rate).toInt()) if (i + k in 0 until n) into[i + k] += f(k.toDouble() / rate).toFloat() }
        for (b in 0 until bars * 4) {
            val i = (starts[b] * rate).toInt()
            val beat = starts[b + 1] - starts[b]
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
        beats[Song.LOCAL_PREFIX + uri.lastPathSegment] = starts
        return Song(Song.LOCAL_PREFIX + uri.lastPathSegment, name, listOf(ArtistRef("Test")), durationSec = n / rate)
    }
}
