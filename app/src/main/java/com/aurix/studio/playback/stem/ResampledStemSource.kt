package com.aurix.studio.playback.stem

import kotlin.math.ceil
import kotlin.math.floor

/**
 * Seekable linear sample-rate converter for a stem source. It reads a contiguous source window on
 * the deck producer thread and interpolates both stereo planes at the requested output rate.
 */
class ResampledStemSource(
    private val source: StemSource,
    override val rate: Int,
) : StemSource, AutoCloseable {
    private val ratio = source.rate.toDouble() / rate
    private var mix = FloatArray(0)
    private var voice = FloatArray(0)

    init {
        require(source.rate > 0 && rate > 0)
    }

    override val totalFrames: Long? = source.totalFrames?.let {
        ceil(it.toDouble() / ratio).toLong()
    }

    override fun read(start: Long, frames: Int, mixOut: FloatArray, voiceOut: FloatArray) {
        require(frames >= 0 && mixOut.size >= frames * 2 && voiceOut.size >= frames * 2)
        if (frames == 0) return
        val firstPosition = start * ratio
        val firstSourceFrame = floor(firstPosition).toLong()
        val lastPosition = (start + frames - 1) * ratio
        val sourceFrames = (ceil(lastPosition - firstSourceFrame).toInt() + 2).coerceAtLeast(2)
        val samples = sourceFrames * 2
        if (mix.size < samples) {
            mix = FloatArray(samples)
            voice = FloatArray(samples)
        }
        source.read(firstSourceFrame, sourceFrames, mix, voice)
        for (frame in 0 until frames) {
            val position = (start + frame) * ratio - firstSourceFrame
            val index = floor(position).toInt().coerceIn(0, sourceFrames - 2)
            val fraction = (position - index).toFloat()
            val out = frame * 2
            val from = index * 2
            for (channel in 0..1) {
                val at = from + channel
                mixOut[out + channel] = mix[at] + (mix[at + 2] - mix[at]) * fraction
                voiceOut[out + channel] = voice[at] + (voice[at + 2] - voice[at]) * fraction
            }
        }
    }

    override fun close() {
        (source as? AutoCloseable)?.let { runCatching { it.close() } }
    }
}
