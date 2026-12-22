package com.aurix.studio.playback.stem

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.tanh

/**
 * Two-deck live stem mixer, installed in the main Media3 output chain.
 *
 * When no decks are attached, the decoded player audio passes through byte-for-byte. With one or
 * two compatible decks attached, the deck PCM replaces the decoder input and is mixed as
 * (mix - vocals) * musicGain + vocals * vocalGain for each deck. This lets the caller independently
 * ride each deck's instrumental and vocal layers.
 *
 * Deck reads are non-blocking and allocation-free. File I/O remains on each PcmDeckBuffer producer.
 * This first output stage deliberately requires mono or stereo PCM at the sink's sample rate; incompatible
 * decks are bypassed rather than played at the wrong speed or pitch.
 */
@UnstableApi
class StemMixerProcessor(
    private val chunkFrames: Int = DEFAULT_CHUNK_FRAMES,
) : BaseAudioProcessor() {
    data class Levels(val music: Float = 1f, val vocals: Float = 1f) {
        fun safe() = Levels(music.coerceIn(0f, 2f), vocals.coerceIn(0f, 2f))
    }

    private data class Decks(
        val a: PcmDeckBuffer?,
        val b: PcmDeckBuffer?,
        val aLevels: Levels,
        val bLevels: Levels,
    )

    @Volatile private var decks = Decks(null, null, Levels(), Levels())
    @Volatile var incompatibility: String? = null
        private set

    @Volatile private var rate = 0
    /** The sink's current PCM sample rate; 0 until Media3 configures the processor. */
    val outputSampleRate: Int get() = rate
    private var channels = 0
    private var encoding = C.ENCODING_INVALID
    private val aMix = FloatArray(chunkFrames * 2)
    private val aVoice = FloatArray(chunkFrames * 2)
    private val bMix = FloatArray(chunkFrames * 2)
    private val bVoice = FloatArray(chunkFrames * 2)

    init { require(chunkFrames > 0) }

    /** Whether a live deck is installed in the output path. (Not `isActive`: that is the AudioProcessor's own.) */
    val hasDecks: Boolean get() = decks.a != null || decks.b != null

    /**
     * Attach or replace decks. Ownership and each deck's playhead remain with the caller: construct
     * with the desired start frame or call PcmDeckBuffer.seekTo before/after attaching.
     */
    fun setDecks(
        deckA: PcmDeckBuffer?,
        deckB: PcmDeckBuffer? = null,
        levelsA: Levels = Levels(),
        levelsB: Levels = Levels(),
    ) {
        decks = Decks(deckA, deckB, levelsA.safe(), levelsB.safe())
    }

    /** Change layer gains without replacing or restarting the decks. */
    fun setLevels(levelsA: Levels, levelsB: Levels) {
        val old = decks
        decks = old.copy(aLevels = levelsA.safe(), bLevels = levelsB.safe())
    }

    fun clearDecks() {
        val old = decks
        decks = Decks(null, null, old.aLevels, old.bLevels)
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        rate = inputAudioFormat.sampleRate
        channels = inputAudioFormat.channelCount
        encoding = inputAudioFormat.encoding
        return if (channels > 0 && (encoding == C.ENCODING_PCM_16BIT || encoding == C.ENCODING_PCM_FLOAT)) {
            inputAudioFormat
        } else AudioProcessor.AudioFormat.NOT_SET
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        // Deck playheads are independent of the ExoPlayer timeline. A seek is explicit on the
        // deck buffer, so a deck B cue is not accidentally moved to deck A's song position.
        incompatibility = null
    }

    override fun onReset() {
        rate = 0
        channels = 0
        encoding = C.ENCODING_INVALID
        incompatibility = null
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val bytes = inputBuffer.remaining()
        if (bytes == 0) return
        val frameBytes = (if (encoding == C.ENCODING_PCM_FLOAT) 4 else 2) * channels
        val frames = bytes / frameBytes
        val current = decks
        val a = current.a
        val b = current.b
        val compatible = channels in 1..2 && (a == null || a.sampleRate == rate) && (b == null || b.sampleRate == rate)
        if ((a == null && b == null) || !compatible) {
            incompatibility = if (compatible || (a == null && b == null)) null else if (channels !in 1..2) "Live stem mixing supports mono or stereo output only" else "Deck sample rate must match output rate ($rate Hz)"
            val out = replaceOutputBuffer(bytes)
            out.put(inputBuffer)
            out.flip()
            return
        }

        incompatibility = null
        val out = replaceOutputBuffer(bytes)
        inputBuffer.position(inputBuffer.limit())
        var remaining = frames
        while (remaining > 0) {
            val count = minOf(remaining, chunkFrames)
            if (a != null) a.read(count, aMix, aVoice)
            else {
                java.util.Arrays.fill(aMix, 0, count * 2, 0f)
                java.util.Arrays.fill(aVoice, 0, count * 2, 0f)
            }
            if (b != null) b.read(count, bMix, bVoice)
            else {
                java.util.Arrays.fill(bMix, 0, count * 2, 0f)
                java.util.Arrays.fill(bVoice, 0, count * 2, 0f)
            }
            val ag = current.aLevels
            val bg = current.bLevels
            for (frame in 0 until count) {
                val i = frame * 2
                val leftA = (aMix[i] - aVoice[i]) * ag.music + aVoice[i] * ag.vocals
                val rightA = (aMix[i + 1] - aVoice[i + 1]) * ag.music + aVoice[i + 1] * ag.vocals
                val leftB = (bMix[i] - bVoice[i]) * bg.music + bVoice[i] * bg.vocals
                val rightB = (bMix[i + 1] - bVoice[i + 1]) * bg.music + bVoice[i + 1] * bg.vocals
                val left = softClip(leftA + leftB)
                val right = softClip(rightA + rightB)
                val outLeft = if (channels == 1) (left + right) * 0.5f else left
                if (encoding == C.ENCODING_PCM_FLOAT) {
                    out.putFloat(outLeft)
                    if (channels == 2) out.putFloat(right)
                } else {
                    out.putShort((outLeft * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                    if (channels == 2) out.putShort((right * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                }
            }
            remaining -= count
        }
        out.flip()
    }

    private fun softClip(sample: Float): Float = when {
        sample > 0.95f -> 0.95f + 0.05f * tanh((sample - 0.95f) / 0.05f)
        sample < -0.95f -> -0.95f + 0.05f * tanh((sample + 0.95f) / 0.05f)
        else -> sample
    }

    companion object {
        private const val DEFAULT_CHUNK_FRAMES = 1024
    }
}
