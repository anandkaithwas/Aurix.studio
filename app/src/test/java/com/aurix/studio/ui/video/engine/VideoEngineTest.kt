package com.aurix.studio.ui.video.engine

import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.extractor.DefaultExtractorInput
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import java.io.File
import java.io.FileDescriptor
import java.io.FileInputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * The video engine. Its rules run everywhere; the films need its desktop copy (`tools/video-engine/build.sh host`, its path
 * in AURIX_VIDEO_LIB) and ffmpeg to make them with. On a device `scripts/video-check.py` plays the same kinds.
 */
class VideoEngineTest {
    @Test fun thePhoneIsAskedFirstForWhatItDecodesItself() {
        assertEquals(MimeTypes.VIDEO_H264, EngineCodecs.videoMime("h264", timed = true))
        assertEquals("AVI says only when it's decoded", "video/x-aurix-h264", EngineCodecs.videoMime("h264", timed = false))
        assertEquals("video/x-aurix-rv40", EngineCodecs.videoMime("rv40", timed = true))
        assertEquals("rv40", EngineCodecs.decoderFor(Format.Builder().setSampleMimeType("video/x-aurix-rv40").build()))
        assertEquals("dca", EngineCodecs.decoderFor(Format.Builder().setSampleMimeType(MimeTypes.AUDIO_DTS).build()))
        assertNull(EngineCodecs.decoderFor(Format.Builder().setSampleMimeType(MimeTypes.VIDEO_AV1).build()))
    }

    @Test fun filesMedia3CannotReadAreTheEnginesFromTheStart() {
        for (n in listOf("a.AVI", "b.rmvb", "c.wmv", "d.vob")) assertTrue(n, EngineCodecs.readsFirst(n))
        for (n in listOf("a.mp4", "b.mkv", "avi", "c.webm")) assertFalse(n, EngineCodecs.readsFirst(n))
    }

    @Test fun aHeaderInPiecesIsPutTogether() {
        val f = Format.Builder().setInitializationData(listOf(byteArrayOf(1, 2), byteArrayOf(3)))
        assertArrayEquals(byteArrayOf(1, 2, 3), EngineCodecs.header(f.setSampleMimeType(MimeTypes.VIDEO_H264).build()))
        assertArrayEquals(byteArrayOf(1, 2), EngineCodecs.header(f.setSampleMimeType(MimeTypes.AUDIO_OPUS).build()))
        assertNull(EngineCodecs.header(f.setSampleMimeType(MimeTypes.VIDEO_VP9).build()))
    }

    // ---- Films

    private class Sample(val time: Long, val flags: Int, val bytes: ByteArray)
    private class Track : TrackOutput {
        lateinit var format: Format
        val samples = ArrayList<Sample>()
        private val held = java.io.ByteArrayOutputStream()
        override fun format(f: Format) { format = f }
        override fun sampleData(d: DataReader, n: Int, end: Boolean, part: Int): Int = error("not used")
        override fun sampleData(d: ParsableByteArray, n: Int, part: Int) { held.write(d.data, d.position, n) }
        override fun sampleMetadata(t: Long, flags: Int, size: Int, offset: Int, c: TrackOutput.CryptoData?) { samples += Sample(t, flags, held.toByteArray()); held.reset() }
    }

    private class Film(file: File) : ExtractorOutput, AutoCloseable {
        val tracks = LinkedHashMap<Int, Track>()
        lateinit var map: SeekMap
        private val stream = FileInputStream(file)
        private val extractor = FileExtractor(file.name) { OpenFile(FileDescriptor::class.java.getDeclaredField("fd").apply { isAccessible = true }.getInt(stream.fd), stream) }
        private val nothing = DefaultExtractorInput(DataReader { _, _, n -> n }, 0, Long.MAX_VALUE / 4)
        init { extractor.init(this); extractor.read(nothing, PositionHolder()) }
        override fun track(id: Int, type: Int): TrackOutput = tracks.getOrPut(id) { Track() }
        override fun endTracks() {}
        override fun seekMap(m: SeekMap) { map = m }
        val picture get() = tracks.values.first { it.format.sampleMimeType!!.startsWith("video") }
        val sound get() = tracks.values.first { it.format.sampleMimeType!!.startsWith("audio") }
        fun read(most: Int = Int.MAX_VALUE) { var n = 0; while (n++ < most && extractor.read(nothing, PositionHolder()) == Extractor.RESULT_CONTINUE) Unit }
        fun seek(us: Long) { tracks.values.forEach { it.samples.clear() }; extractor.seek(0, us) }
        override fun close() = extractor.release()
    }

    private val lib = System.getenv("AURIX_VIDEO_LIB")
    private fun film(name: String, vararg how: String, seconds: Int = 4, size: String = "320x240"): File {
        assumeTrue("needs the engine's desktop copy", lib != null && File(lib).exists())
        System.setProperty("aurix.video.lib", lib!!)
        assertTrue("the library loads", NativeVideo.available)
        val out = File(File("build/video-engine").apply { mkdirs() }, name)
        // White for its first half, then black: what's shown tells where it is.
        val p = ProcessBuilder(
            listOf("ffmpeg", "-v", "error", "-y", "-f", "lavfi", "-i", "color=white:size=$size:rate=25:duration=$seconds,drawbox=color=black:t=fill:enable='gte(t,${seconds / 2})'", "-f", "lavfi", "-i", "sine=frequency=440:duration=$seconds") + how + out.path,
        ).redirectErrorStream(true).start()
        val said = p.inputStream.bufferedReader().readText()
        assertEquals(said, 0, p.waitFor())
        return out
    }

    /** All the pictures of a track, as the player would get them: when, and how light in the middle. */
    private fun pictures(t: Track, from: Long = C.TIME_UNSET): List<Triple<Long, Int, Int>> {
        val d = PictureDecoder(t.format)
        if (from != C.TIME_UNSET) d.setOutputStartTimeUs(from)
        val out = ArrayList<Triple<Long, Int, Int>>()
        var i = 0; var ended = false
        val until = System.nanoTime() + 20_000_000_000
        while (System.nanoTime() < until) {
            if (!ended) d.dequeueInputBuffer()?.let { b ->
                if (i == t.samples.size) { b.addFlag(C.BUFFER_FLAG_END_OF_STREAM); ended = true }
                else { val s = t.samples[i++]; b.clear(); b.timeUs = s.time; b.setFlags(s.flags); b.ensureSpaceForWrite(s.bytes.size); b.data!!.put(s.bytes); b.flip() }
                d.queueInputBuffer(b)
            }
            val o = d.dequeueOutputBuffer() ?: run { Thread.sleep(1); null } ?: continue
            if (o.isEndOfStream) { o.release(); break }
            if (!o.shouldBeSkipped) out += Triple(o.timeUs, NativeVideo.lightness(o.decoderPrivate), o.width)
            o.release()
        }
        d.release()
        return out
    }

    /** How much sound a track makes: seconds and loudness. */
    private fun sound(t: Track): Pair<Double, Double> {
        val d = SoundDecoder(t.format)
        var samples = 0L; var sum = 0.0
        for (s in t.samples) {
            var b = d.dequeueInputBuffer()
            while (b == null) { Thread.sleep(1); b = d.dequeueInputBuffer() }
            b.clear(); b.timeUs = s.time; b.setFlags(s.flags); b.ensureSpaceForWrite(s.bytes.size); b.data!!.put(s.bytes); b.flip()
            d.queueInputBuffer(b)
            var o = d.dequeueOutputBuffer(); val wait = System.nanoTime() + 2_000_000_000
            while (o == null && System.nanoTime() < wait) { Thread.sleep(0, 50_000); o = d.dequeueOutputBuffer() }
            if (o == null) continue
            if (!o.shouldBeSkipped) { val x = o.data!!.asShortBuffer(); samples += x.remaining() / d.channels; while (x.hasRemaining()) { val v = x.get() / 32768.0; sum += v * v / d.channels } }
            o.release()
        }
        val rate = d.rate
        d.release()
        return samples.toDouble() / rate to kotlin.math.sqrt(sum / samples)
    }

    private fun plays(f: File, codec: String, seconds: Int = 4, pictures: Int = seconds * 25) = Film(f).use { film ->
        film.read()
        assertTrue("${f.name}: ${film.picture.format.sampleMimeType}", film.picture.format.sampleMimeType!!.endsWith(codec))
        assertEquals("${f.name}'s length", seconds.toDouble(), film.map.durationUs / 1e6, 0.4)
        val p = pictures(film.picture)
        assertTrue("${f.name}: ${p.size} pictures of $pictures", p.size in pictures - 2..pictures + 1)
        assertTrue("${f.name}: in order, ${p.map { it.first / 1000 }}", p.zipWithNext().all { (a, b) -> b.first > a.first })
        val dark = p.first { it.second < 60 }.first / 1e6
        assertEquals("${f.name}: dark from the middle on", seconds / 2.0, dark, 0.15)
        assertTrue("white before", p.first().second > 200)
        val (long, loud) = sound(film.sound)
        assertEquals("${f.name}'s sound", seconds.toDouble(), long, 0.35)
        assertTrue("${f.name}: how loud: $loud", loud > 0.05)
        println("${f.name}: ${film.picture.format.sampleMimeType}, ${film.sound.format.sampleMimeType}, ${p.size} pictures, sound %.2f s".format(long))
    }

    @Test fun windowsMedia() { plays(film("a.wmv", "-c:v", "wmv2", "-c:a", "wmav2"), "wmv2"); plays(film("b.wmv", "-c:v", "wmv1", "-c:a", "wmav1"), "wmv1") }
    @Test fun realMedia() { plays(film("a.rm", "-c:v", "rv20", "-c:a", "ac3", "-b:v", "800k"), "rv20") }
    @Test fun oldAvi() {
        plays(film("divx3.avi", "-c:v", "msmpeg4v3", "-c:a", "libmp3lame"), "msmpeg4v3")
        plays(film("xvid.avi", "-c:v", "mpeg4", "-bf", "2", "-vtag", "XVID", "-c:a", "ac3"), "mpeg4")
        plays(film("h264.avi", "-c:v", "libx264", "-pix_fmt", "yuv420p", "-c:a", "libmp3lame"), "h264")
        plays(film("motion.avi", "-c:v", "mjpeg", "-pix_fmt", "yuvj422p", "-c:a", "pcm_s16le"), "mjpeg")
    }
    @Test fun discs() {
        plays(film("a.mpg", "-c:v", "mpeg1video", "-c:a", "mp2"), "mpeg1video")
        plays(film("a.vob", "-c:v", "mpeg2video", "-bf", "2", "-c:a", "ac3", "-f", "vob"), "mpeg2video")
    }
    @Test fun flash() = plays(film("a.flv", "-c:v", "flv", "-c:a", "libmp3lame", "-ar", "44100"), "flv1")
    @Test fun whatThePhoneWouldDecodeKeepsItsNameAndTheEngineCanToo() {
        plays(film("a.ts", "-c:v", "libx264", "-pix_fmt", "yuv420p", "-c:a", "aac"), "avc")
        plays(film("b.mp4", "-c:v", "libx265", "-pix_fmt", "yuv420p10le", "-x265-params", "log-level=error", "-c:a", "aac"), "hevc")
        plays(film("c.mkv", "-c:v", "libvpx-vp9", "-deadline", "realtime", "-c:a", "libopus"), "x-vnd.on2.vp9")
    }
    @Test fun cinemaSound() { for ((n, c) in listOf("dts" to "dca", "eac3" to "eac3", "truehd" to "truehd")) plays(film("$n.mkv", "-c:v", "mpeg4", "-c:a", c, "-strict", "-2", "-ac", "6", "-ar", "48000"), "mpeg4") }

    @Test fun aWidePictureOfNarrowDotsIsShownWide() = Film(film("wide.vob", "-c:v", "mpeg2video", "-aspect", "16:9", "-c:a", "mp2", "-f", "vob", size = "720x576")).use {
        it.read(60)
        assertEquals(1024, pictures(it.picture).first().third)
    }

    @Test fun aStillIsMadeForTheList() {
        for (f in listOf(film("still.wmv", "-c:v", "wmv2", "-c:a", "wmav2"), film("still.avi", "-c:v", "mpeg4", "-bf", "2", "-c:a", "libmp3lame"), film("still.vob", "-c:v", "mpeg2video", "-aspect", "16:9", "-c:a", "ac3", "-f", "vob", size = "720x576"))) FileInputStream(f).use { s ->
            val still = StillPicture.of(FileDescriptor::class.java.getDeclaredField("fd").apply { isAccessible = true }.getInt(s.fd), f.name, 256)!!
            assertEquals(f.name, if (f.name.endsWith("vob")) 256 to 144 else 256 to 192, still.width to still.height)
            val middle = (still.height / 2 * still.width + still.width / 2) * 4
            for (k in 0..3) assertTrue("${f.name}: white, and solid", still.pixels.get(middle + k).toInt() and 255 > 230)
        }
    }

    @Test fun seekingLandsOnAKeyFrameBeforeAndShowsFromThere() {
        for (f in listOf(film("seek.wmv", "-c:v", "wmv2", "-g", "25", "-c:a", "wmav2", seconds = 10), film("seek.avi", "-c:v", "mpeg4", "-bf", "2", "-g", "25", "-c:a", "libmp3lame", seconds = 10), film("seek.vob", "-c:v", "mpeg2video", "-g", "25", "-c:a", "ac3", "-f", "vob", seconds = 10))) Film(f).use {
            it.read(20)
            it.seek(7_000_000); it.read()
            val first = it.picture.samples.first()
            assertTrue("${f.name} from ${first.time}", first.time in 4_500_000L..7_100_000L)
            val p = pictures(it.picture, from = 7_000_000)
            assertEquals("${f.name}", 7.0, p.first().first / 1e6, 0.1)
            assertTrue("${f.name}: dark there", p.first().second < 60)
            it.seek(0); it.read(40)
            assertTrue("${f.name}: back to the start: ${it.picture.samples.first().time}", it.picture.samples.first().time < 200_000)
        }
    }

    @Test fun aDamagedFilmPlaysOnAndNonsenseIsRefused() {
        val whole = film("whole.wmv", "-c:v", "wmv2", "-c:a", "wmav2")
        val b = whole.readBytes()
        java.util.Random(1).let { r -> repeat(300) { b[b.size / 3 + r.nextInt(b.size / 3)] = r.nextInt().toByte() } }
        val hurt = File(whole.parentFile, "hurt.wmv").apply { writeBytes(b) }
        Film(hurt).use { it.read(); assertTrue(pictures(it.picture).size > 40) }
        val cut = File(whole.parentFile, "cut.wmv").apply { writeBytes(whole.readBytes().copyOf(whole.length().toInt() / 2)) }
        Film(cut).use { it.read(); assertTrue(pictures(it.picture).size > 20) }
        val none = File(whole.parentFile, "none.wmv").apply { writeBytes(ByteArray(50_000) { (it * 31).toByte() }) }
        assertTrue(runCatching { Film(none) }.exceptionOrNull() is androidx.media3.common.ParserException)
    }

    @Test fun flushingInTheMiddleLosesNoBufferAndMixesNothingUp() {
        Film(film("flush.avi", "-c:v", "mpeg4", "-bf", "2", "-c:a", "libmp3lame")).use { f ->
            f.read()
            val d = PictureDecoder(f.picture.format)
            val s = f.picture.samples
            repeat(60) { round ->
                repeat(round % 9) { i -> d.dequeueInputBuffer()?.let { b -> b.clear(); b.timeUs = s[i].time; b.setFlags(s[i].flags); b.ensureSpaceForWrite(s[i].bytes.size); b.data!!.put(s[i].bytes); b.flip(); d.queueInputBuffer(b) } }
                if (round % 3 == 0) Thread.sleep(2)
                if (round % 4 == 0) d.dequeueOutputBuffer()?.release()
                d.flush()
                assertNull(d.dequeueOutputBuffer())
            }
            d.release()
        }
        assertTrue(true)
    }
}
