package com.aurix.studio.ui.video.engine

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.Decoder
import androidx.media3.decoder.DecoderException
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.decoder.DecoderOutputBuffer
import androidx.media3.decoder.VideoDecoderOutputBuffer
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
internal class EngineException(what: String, cause: Throwable? = null) : DecoderException(what, cause)

/**
 * Pictures by FFmpeg, on a thread of its own. Unlike Media3's simple decoders a packet in isn't a picture out: films hold
 * pictures back to show them in another order, and the last ones come only when it's told there's no more.
 */
@OptIn(UnstableApi::class)
internal class PictureDecoder(format: Format) : Decoder<DecoderInputBuffer, VideoDecoderOutputBuffer, EngineException> {
    private class Packet : DecoderInputBuffer(BUFFER_REPLACEMENT_MODE_DIRECT) { val decodeOnly get() = getFlag(EngineCodecs.DECODE_TIME) }

    private val lock = Object()
    private val freeIn = ArrayDeque(List(INPUTS) { Packet() })
    private val queued = ArrayDeque<Packet>()
    private val freeOut = ArrayDeque<VideoDecoderOutputBuffer>()
    private val ready = ArrayDeque<VideoDecoderOutputBuffer>()
    private var lent: Packet? = null
    /** Counts flushes: what was begun before one is thrown away after it. */
    private var turn = 0
    private var flush = false
    private var released = false
    private var failed: EngineException? = null
    private var from = C.TIME_UNSET
    private val step = (1_000_000 / (format.frameRate.takeIf { it > 1 } ?: 25f)).toLong()

    private val decoder: Long
    private val thread: Thread

    init {
        val own = EngineCodecs.own(format)
        decoder = NativeVideo.openDecoder(
            if (own) format.initializationData.firstOrNull() else null, EngineCodecs.decoderFor(format), if (own) null else EngineCodecs.header(format), 0, 0, EngineCodecs.threads(),
        )
        if (decoder == 0L) throw EngineException("no decoder for ${format.sampleMimeType}")
        repeat(OUTPUTS) { freeOut += VideoDecoderOutputBuffer(DecoderOutputBuffer.Owner(::back)) }
        thread = Thread(::work, "AurixVideo").apply { start() }
    }

    override fun getName() = "aurix"
    override fun setOutputStartTimeUs(us: Long) { synchronized(lock) { from = us } }

    override fun dequeueInputBuffer(): DecoderInputBuffer? = synchronized(lock) { failed?.let { throw it }; lent = lent ?: freeIn.removeFirstOrNull(); lent }

    override fun queueInputBuffer(b: DecoderInputBuffer) = synchronized(lock) { failed?.let { throw it }; queued += b as Packet; lent = null; lock.notifyAll() }

    override fun dequeueOutputBuffer(): VideoDecoderOutputBuffer? = synchronized(lock) { failed?.let { throw it }; ready.removeFirstOrNull() }

    override fun flush() = synchronized(lock) {
        turn++; flush = true
        lent?.let { it.clear(); freeIn += it }; lent = null
        queued.forEach { it.clear(); freeIn += it }; queued.clear()
        while (ready.isNotEmpty()) ready.removeFirst().release()
        lock.notifyAll()
    }

    override fun release() {
        synchronized(lock) { released = true; lock.notifyAll() }
        runCatching { thread.join() }
        synchronized(lock) { while (ready.isNotEmpty()) ready.removeFirst().release() }
        NativeVideo.closeDecoder(decoder)
    }

    /** A picture the player is done with. */
    private fun back(b: VideoDecoderOutputBuffer) {
        if (b.decoderPrivate != 0L) NativeVideo.freePicture(b.decoderPrivate)
        b.decoderPrivate = 0; b.clear()
        synchronized(lock) { freeOut += b; lock.notifyAll() }
    }

    private fun work() {
        try { decode() } catch (t: Throwable) { synchronized(lock) { failed = EngineException("the decoder stopped", t) } }
    }

    private fun decode() {
        val info = LongArray(6)
        var last = 0L
        /** A picture may be ready without another packet. */
        var more = false
        var packet: Packet? = null
        var mine = 0
        while (true) {
            synchronized(lock) {
                while (!released && !flush && (freeOut.isEmpty() || !more && packet == null && queued.isEmpty())) lock.wait()
                if (released) return
                if (flush) { flush = false; mine = turn; more = false; packet?.let { it.clear(); freeIn += it }; packet = null; NativeVideo.flushDecoder(decoder) }
                else if (!more && packet == null) packet = queued.removeFirst()
            }
            if (!more) {
                val p = packet ?: continue
                val r = if (p.isEndOfStream) NativeVideo.send(decoder, null, 0, 0, false) else p.data!!.let { NativeVideo.send(decoder, it, it.limit(), p.timeUs, p.decodeOnly) }
                if (r < 0) throw EngineException("out of memory")
                if (r == 0) { packet = null; synchronized(lock) { p.clear(); freeIn += p } }
                more = true
                continue
            }
            val r = NativeVideo.receivePicture(decoder, info)
            if (r == 1) { more = false; continue }
            synchronized(lock) {
                if (flush || mine != turn) { if (r == 0) NativeVideo.freePicture(info[0]); return@synchronized }
                val out = freeOut.removeFirst()
                if (r == 2) { out.addFlag(C.BUFFER_FLAG_END_OF_STREAM); ready += out; more = false; return@synchronized }
                last = if (info[1] != NativeVideo.NO_TIME) info[1] else last + step
                out.init(last, C.VIDEO_OUTPUT_MODE_SURFACE_YUV, null)
                // A picture of wide or narrow dots is as wide as it's shown.
                out.initForPrivateFrame(if (info[4] > 0 && info[5] > 0) (info[2] * info[4].toDouble() / info[5]).roundToInt() else info[2].toInt(), info[3].toInt())
                out.decoderPrivate = info[0]
                out.shouldBeSkipped = from != C.TIME_UNSET && last < from
                ready += out
            }
        }
    }

    private companion object { const val INPUTS = 8; const val OUTPUTS = 5 }
}
