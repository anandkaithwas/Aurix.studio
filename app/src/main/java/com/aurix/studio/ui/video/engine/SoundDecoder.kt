package com.aurix.studio.ui.video.engine

import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.decoder.DecoderOutputBuffer
import androidx.media3.decoder.SimpleDecoder
import androidx.media3.decoder.SimpleDecoderOutputBuffer

/** Sound by FFmpeg: 16-bit, for one ear or two (more channels are mixed into them, with the voices of the middle one). */
@OptIn(UnstableApi::class)
internal class SoundDecoder(format: Format) : SimpleDecoder<DecoderInputBuffer, SimpleDecoderOutputBuffer, EngineException>(arrayOfNulls(16), arrayOfNulls(16)) {
    private val own = EngineCodecs.own(format)
    private val decoder: Long = NativeVideo.openDecoder(
        if (own) format.initializationData.firstOrNull() else null, EngineCodecs.decoderFor(format), if (own) null else EngineCodecs.header(format), EngineCodecs.rate(format), EngineCodecs.channels(format), 1,
    )
    private var room = 32 * 1024
    val rate: Int get() = NativeVideo.soundRate(decoder)
    val channels: Int get() = NativeVideo.soundChannels(decoder)

    init { if (decoder == 0L) throw EngineException("no decoder for ${format.sampleMimeType}"); setInitialInputBufferSize(16 * 1024) }

    override fun getName() = "aurix"
    override fun createInputBuffer(): DecoderInputBuffer = DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_DIRECT)
    override fun createOutputBuffer(): SimpleDecoderOutputBuffer = SimpleDecoderOutputBuffer(DecoderOutputBuffer.Owner { releaseOutputBuffer(it) })
    override fun createUnexpectedDecodeException(t: Throwable) = EngineException("the sound's decoder stopped", t)

    override fun decode(input: DecoderInputBuffer, output: SimpleDecoderOutputBuffer, reset: Boolean): EngineException? {
        if (reset) NativeVideo.flushDecoder(decoder)
        val data = input.data!!
        var out = output.init(input.timeUs, room)
        var at = 0
        fun take() {
            while (true) {
                val n = NativeVideo.receiveSound(decoder, out, at)
                if (n == 0) return
                if (n > 0) { at += n; continue }
                room = (at - n) * 2
                out = output.grow(room)
            }
        }
        var r = NativeVideo.send(decoder, data, data.limit(), input.timeUs, false)
        take()
        if (r == 1) { r = NativeVideo.send(decoder, data, data.limit(), input.timeUs, false); take() }
        if (r < 0) return EngineException("out of memory")
        out.position(0); out.limit(at)
        if (at == 0) output.shouldBeSkipped = true
        return null
    }

    override fun release() { super.release(); NativeVideo.closeDecoder(decoder) }
}
