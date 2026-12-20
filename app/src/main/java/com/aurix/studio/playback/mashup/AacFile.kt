package com.aurix.studio.playback.mashup

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.io.IOException
import java.nio.ByteOrder

/** Writes stereo sound to an .m4a file with the phone's own AAC encoder. */
class AacFile(file: File, private val rate: Int) : AutoCloseable {
    private val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
    private val muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    private val info = MediaCodec.BufferInfo()
    private var track = -1
    private var frames = 0L

    init {
        codec.configure(MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, 2).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 256_000)
        }, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
    }

    /** Adds [samples] (interleaved stereo, −1..1). */
    fun write(samples: FloatArray) {
        var at = 0
        while (at < samples.size) {
            val i = input()
            val buf = codec.getInputBuffer(i)!!.apply { clear() }.order(ByteOrder.nativeOrder()).asShortBuffer()
            val n = minOf(buf.remaining(), samples.size - at) / 2 * 2
            for (k in 0 until n) buf.put((samples[at + k] * 32_767f).toInt().coerceIn(-32_768, 32_767).toShort())
            codec.queueInputBuffer(i, 0, n * 2, frames * 1_000_000 / rate, 0)
            frames += n / 2
            at += n
            drain(false)
        }
    }

    /** Ends the file. Without it, what was written can't be played. */
    fun finish() {
        codec.queueInputBuffer(input(), 0, 0, frames * 1_000_000 / rate, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        drain(true)
        muxer.stop()
    }

    private fun input(): Int {
        repeat(1_000) {
            val i = codec.dequeueInputBuffer(10_000)
            if (i >= 0) return i
            drain(false)
        }
        throw IOException("The encoder stopped answering")
    }

    private fun drain(toEnd: Boolean) {
        var idle = 0
        while (true) {
            val o = codec.dequeueOutputBuffer(info, if (toEnd) 10_000 else 0)
            when {
                o == MediaCodec.INFO_TRY_AGAIN_LATER -> { if (!toEnd) return; if (++idle > 1_000) throw IOException("The encoder stopped answering") }
                o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> { track = muxer.addTrack(codec.outputFormat); muxer.start() }
                o >= 0 -> {
                    idle = 0
                    if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) muxer.writeSampleData(track, codec.getOutputBuffer(o)!!, info)
                    codec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                }
            }
        }
    }

    override fun close() {
        runCatching { codec.stop() }
        runCatching { codec.release() }
        runCatching { muxer.release() }
    }
}
