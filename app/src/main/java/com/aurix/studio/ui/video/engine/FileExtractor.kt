package com.aurix.studio.ui.video.engine

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.ParserException
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SeekPoint
import androidx.media3.extractor.TrackOutput
import java.io.FileNotFoundException
import java.nio.ByteBuffer

/** A file opened for reading: its number, and who closes it. */
internal class OpenFile(val fd: Int, val owner: java.io.Closeable)

/**
 * A file read by FFmpeg, as one of Media3's extractors. FFmpeg goes about the file by itself ([open] gives it), so what
 * Media3 reads for it is an endless nothing ([Nothing]); going through as much of that as was read from the file tells
 * Media3 when it has enough for now.
 */
@OptIn(UnstableApi::class)
internal class FileExtractor(private val name: String, private val open: () -> OpenFile) : Extractor {
    private var reader = 0L
    private var file: OpenFile? = null
    private lateinit var output: ExtractorOutput
    private var tracks: Array<TrackOutput?> = emptyArray()
    private var videos = BooleanArray(0)
    /** The file says when each picture is shown. AVI doesn't, only in what order they're decoded. */
    private var saysWhen = true
    private var packet = ByteBuffer.allocateDirect(64 * 1024)
    private var bytes = ByteArray(64 * 1024)
    private val sample = ParsableByteArray()
    private val info = LongArray(4)
    private var seekTo = C.TIME_UNSET

    override fun sniff(input: ExtractorInput): Boolean = true
    override fun init(output: ExtractorOutput) { this.output = output }

    override fun seek(position: Long, timeUs: Long) { if (reader != 0L) seekTo = timeUs }

    override fun release() { if (reader != 0L) NativeVideo.closeReader(reader); reader = 0L; runCatching { file?.owner?.close() }; file = null }

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int {
        if (reader == 0L) { begin(); return Extractor.RESULT_CONTINUE }
        if (seekTo != C.TIME_UNSET) { NativeVideo.seekReader(reader, seekTo); seekTo = C.TIME_UNSET }
        var n = NativeVideo.readPacket(reader, packet, info)
        if (n == -3) { packet = ByteBuffer.allocateDirect((info[0] * 5 / 4).toInt()); n = NativeVideo.readPacket(reader, packet, info) }
        // A file that breaks off is over there: what came before it has been seen.
        if (n < 0) return Extractor.RESULT_END_OF_INPUT
        val i = info[0].toInt()
        val track = tracks.getOrNull(i)
        if (track != null && n > 0) {
            if (bytes.size < n) bytes = ByteArray(packet.capacity())
            packet.position(0); packet.get(bytes, 0, n)
            sample.reset(bytes, n)
            track.sampleData(sample, n)
            val timed = (saysWhen || !videos[i]) && info[1] != NativeVideo.NO_TIME
            val time = if (timed) info[1] else if (info[2] != NativeVideo.NO_TIME) info[2] else 0
            // Every packet of sound can be begun with.
            val flags = (if (info[3] != 0L || !videos[i]) C.BUFFER_FLAG_KEY_FRAME else 0) or (if (timed) 0 else EngineCodecs.DECODE_TIME)
            track.sampleMetadata(time.coerceAtLeast(0), flags, n, 0, null)
        }
        input.skipFully(n.coerceAtLeast(1))
        return Extractor.RESULT_CONTINUE
    }

    private fun begin() {
        val f = open().also { file = it }
        reader = NativeVideo.openReader(f.fd, name)
        if (reader == 0L) throw ParserException.createForUnsupportedContainerFeature("FFmpeg can't read $name")
        val n = NativeVideo.streams(reader)
        tracks = arrayOfNulls(n); videos = BooleanArray(n)
        saysWhen = NativeVideo.formatName(reader) != "avi"
        val about = IntArray(8)
        for (i in 0 until n) {
            NativeVideo.stream(reader, i, about)
            val (kind, width, height) = about
            if (kind == 0) continue
            val codec = NativeVideo.codecName(reader, i)
            val b = Format.Builder().setId(i).setLanguage(NativeVideo.language(reader, i))
            if (kind == 1) {
                videos[i] = true
                val mime = EngineCodecs.videoMime(codec, saysWhen)
                b.setSampleMimeType(mime).setWidth(width).setHeight(height).setPixelWidthHeightRatio(about[3].toFloat() / about[4])
                if (about[7] > 0) b.setFrameRate(about[7] / 1000f)
                val data = if (mime.startsWith(EngineCodecs.OWN_VIDEO)) NativeVideo.parameters(reader, i) else NativeVideo.header(reader, i)
                if (data.isNotEmpty()) b.setInitializationData(listOf(data))
            } else {
                b.setSampleMimeType(EngineCodecs.OWN_SOUND + codec).setSampleRate(about[5]).setChannelCount(about[6]).setInitializationData(listOf(NativeVideo.parameters(reader, i)))
            }
            tracks[i] = output.track(i, if (kind == 1) C.TRACK_TYPE_VIDEO else C.TRACK_TYPE_AUDIO).also { it.format(b.build()) }
        }
        if (tracks.all { it == null }) throw ParserException.createForUnsupportedContainerFeature("$name has nothing to play")
        output.endTracks()
        val duration = NativeVideo.durationUs(reader).takeIf { it > 0 } ?: C.TIME_UNSET
        output.seekMap(object : SeekMap {
            override fun isSeekable() = true
            override fun getDurationUs() = duration
            // Any time will do, and the nothing starts anywhere.
            override fun getSeekPoints(timeUs: Long) = SeekMap.SeekPoints(SeekPoint(timeUs, 0))
        })
    }

    companion object {
        /** The engine's source for [item], with its subtitle files read as always. [name]: the file's, which helps to tell what it is. */
        fun source(context: Context, item: MediaItem, name: String): MediaSource {
            val uri = item.localConfiguration!!.uri
            val others = DefaultDataSource.Factory(context)
            val data = DataSource.Factory { FilmOrOther(uri, others.createDataSource()) }
            val open = { context.contentResolver.openFileDescriptor(uri, "r")?.let { OpenFile(it.fd, it) } ?: throw FileNotFoundException(name) }
            return DefaultMediaSourceFactory(data, ExtractorsFactory { arrayOf(FileExtractor(name, open)) }).createMediaSource(item)
        }
    }
}

/** An endless nothing for the film's own address, and for any other (its subtitles) what's there. */
@OptIn(UnstableApi::class)
private class FilmOrOther(private val film: Uri, private val other: DataSource) : DataSource {
    private var uri: Uri? = null
    override fun addTransferListener(l: TransferListener) = other.addTransferListener(l)
    override fun open(spec: DataSpec): Long { uri = spec.uri; return if (spec.uri == film) ENDLESS - spec.position else other.open(spec) }
    override fun getUri(): Uri? = if (uri == film) film else other.uri
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = if (uri == film) length else other.read(buffer, offset, length)
    override fun close() { if (uri != film) other.close(); uri = null }

    private companion object { const val ENDLESS = Long.MAX_VALUE / 4 }
}
