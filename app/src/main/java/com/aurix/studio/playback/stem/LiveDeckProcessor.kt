package com.aurix.studio.playback.stem

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer

/**
 * The AI DJ's two decks in the output of the player that carries a hand-over. That player plays the ending song; up to
 * where the decks take over its sound passes untouched, and from that very frame on [DeckMixer]'s is heard in its place.
 * All of the song's layers up are the song itself, so the change can't be heard.
 *
 * First in the chain: it counts the song's own frames, as [com.aurix.studio.playback.EdgeSilenceProcessor] does.
 */
@UnstableApi
class LiveDeckProcessor(private val mixer: DeckMixer, startMs: Double) : BaseAudioProcessor() {
    /** What passes here can't be mixed at (another rate than the layers were made at, or more than two channels). */
    @Volatile var unfit = false
        private set
    /** Lets the song pass as it is from now on: another one comes next after all. */
    @Volatile var off = false

    private val start = Math.round(startMs * mixer.rate / 1000)
    private var channels = 2
    private var float = false
    private var position = 0L
    private var sought = false
    private val stereo = FloatArray(CHUNK * 2)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val enc = inputAudioFormat.encoding
        if (enc != C.ENCODING_PCM_16BIT && enc != C.ENCODING_PCM_FLOAT) { unfit = true; return AudioProcessor.AudioFormat.NOT_SET }
        channels = inputAudioFormat.channelCount
        float = enc == C.ENCODING_PCM_FLOAT
        unfit = inputAudioFormat.sampleRate != mixer.rate || channels !in 1..2
        return inputAudioFormat
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        position = if (streamMetadata.positionOffsetUs == C.TIME_UNSET) 0 else streamMetadata.positionOffsetUs * mixer.rate / 1_000_000
        // Back before the decks' place, or into the middle of it: they go to where the song is.
        if (position > start || sought) { mixer.seekTo((position - start).coerceAtLeast(0)); sought = position > start }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val bytes = inputBuffer.remaining()
        if (bytes == 0) return
        val sample = if (float) 4 else 2
        val out = replaceOutputBuffer(bytes)
        if (unfit || off) { position += bytes / (sample * channels); out.put(inputBuffer); out.flip(); return }
        var frames = bytes / (sample * channels)
        val before = (start - position).coerceIn(0, frames.toLong()).toInt()
        if (before > 0) {
            val limit = inputBuffer.limit()
            inputBuffer.limit(inputBuffer.position() + before * sample * channels)
            out.put(inputBuffer); inputBuffer.limit(limit)
            position += before; frames -= before
        }
        while (frames > 0) {
            val n = minOf(frames, CHUNK)
            sought = true
            mixer.next(n, stereo)
            for (i in 0 until n) {
                // Crossed over in a few milliseconds, should the two decoders differ by a hair.
                val x = ((position + i - start).toFloat() / CROSS).coerceAtMost(1f)
                val song0 = read(inputBuffer); val song1 = if (channels == 2) read(inputBuffer) else song0
                val l = song0 + (stereo[i * 2] - song0) * x
                val r = song1 + (stereo[i * 2 + 1] - song1) * x
                if (channels == 2) { write(out, l); write(out, r) } else write(out, (l + r) / 2)
            }
            position += n; frames -= n
        }
        out.flip()
    }

    private fun read(b: ByteBuffer): Float = if (float) b.float else b.short / 32768f
    private fun write(b: ByteBuffer, v: Float) { if (float) b.putFloat(v) else b.putShort(Math.round(v * 32768f).coerceIn(-32768, 32767).toShort()) }

    private companion object {
        const val CHUNK = 512
        const val CROSS = 400f
    }
}
