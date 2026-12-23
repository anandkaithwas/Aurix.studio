package com.aurix.studio.playback.stem

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.aurix.studio.playback.Move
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
    data class Levels(val music: Float = 1f, val vocals: Float = 1f, val bass: Float = 1f) {
        fun safe() = Levels(music.coerceIn(0f, 2f), vocals.coerceIn(0f, 2f), bass.coerceIn(0f, 2f))
    }

    private data class Decks(
        val a: PcmDeckBuffer?,
        val b: PcmDeckBuffer?,
        val aLevels: Levels,
        val bLevels: Levels,
        val aId: String? = null,
        val bId: String? = null,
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

    // Callback-owned rolling activity accumulators. Only primitive volatile fields are published;
    // the immutable snapshot object is assembled by the non-audio caller.
    private var activityFrames = 0
    private var aVoiceSquares = 0.0
    private var aMusicSquares = 0.0
    private var aBassSquares = 0.0
    private var bVoiceSquares = 0.0
    private var bMusicSquares = 0.0
    private var bBassSquares = 0.0
    private var aBassLeft = 0f
    private var aBassRight = 0f
    private var bBassLeft = 0f
    private var bBassRight = 0f
    @Volatile private var activityAtNanos = 0L
    @Volatile private var activityRate = 0
    @Volatile private var activityHasA = false
    @Volatile private var activityHasB = false
    @Volatile private var activityAVoice = 0f
    @Volatile private var activityAMusic = 0f
    @Volatile private var activityABass = 0f
    @Volatile private var activityBVoice = 0f
    @Volatile private var activityBMusic = 0f
    @Volatile private var activityBBass = 0f
    @Volatile private var activityUnderflows = 0L
    @Volatile private var activityUnderflowTotal = 0L
    @Volatile private var activityFailure = false
    private var lastPublishedUnderflows = 0L
    // Deck identity and filter state are owned by queueInput's audio thread.
    private var measuredDeckA: PcmDeckBuffer? = null
    private var measuredDeckB: PcmDeckBuffer? = null
    private var measuredDeckAId: String? = null
    private var measuredDeckBId: String? = null

    init { require(chunkFrames > 0) }

    /** Whether a live deck is installed in the output path. */
    val hasActiveDecks: Boolean get() = decks.a != null || decks.b != null
    /** True when the outgoing and incoming live PCM decks are both installed. */
    val hasTwoActiveDecks: Boolean get() = decks.a != null && decks.b != null
    fun hasDeckPair(outgoingId: String, incomingId: String): Boolean {
        val current = decks
        val outputRate = rate
        return current.a != null && current.b != null &&
            current.aId == outgoingId && current.bId == incomingId &&
            outputRate > 0 && current.a.sampleRate == outputRate && current.b.sampleRate == outputRate &&
            incompatibility == null
    }

    /**
     * Latest measured stem activity. Call from the playback/planning thread, never queueInput().
     * A snapshot is verified only when it is fresh, both deck readers are healthy, and the
     * measurement window had no PCM underruns. Unknown/stale measurements must not drive mixing.
     */
    fun activitySnapshot(nowNanos: Long = System.nanoTime(), maxAgeNanos: Long = 250_000_000L): StemActivitySnapshot {
        val at = activityAtNanos
        val current = decks
        val underflows = (current.a?.underflowFrames ?: 0L) + (current.b?.underflowFrames ?: 0L)
        val fresh = at > 0L && nowNanos >= at && nowNanos - at <= maxAgeNanos
        val healthy = !activityFailure && current.a?.failure == null && current.b?.failure == null
        val verified = fresh && healthy && activityUnderflows == 0L && underflows == activityUnderflowTotal &&
            (current.a == null || activityHasA) && (current.b == null || activityHasB)
        return StemActivitySnapshot(
            capturedAtNanos = at,
            sampleRate = activityRate,
            deckA = activityHasA,
            deckB = activityHasB,
            deckAVocalRms = activityAVoice,
            deckAInstrumentalRms = activityAMusic,
            deckABassRms = activityABass,
            deckBVocalRms = activityBVoice,
            deckBInstrumentalRms = activityBMusic,
            deckBBassRms = activityBBass,
            underflowFrames = maxOf(underflows, activityUnderflows),
            verified = verified
        )
    }

    /**
     * Attach or replace decks. Ownership and each deck's playhead remain with the caller: construct
     * with the desired start frame or call PcmDeckBuffer.seekTo before/after attaching.
     */
    fun setDecks(
        deckA: PcmDeckBuffer?,
        deckB: PcmDeckBuffer? = null,
        levelsA: Levels = Levels(),
        levelsB: Levels = Levels(),
        outgoingId: String? = null,
        incomingId: String? = null,
    ) {
        decks = Decks(deckA, deckB, levelsA.safe(), levelsB.safe(), outgoingId, incomingId)
        incompatibility = null
        activityAtNanos = 0L
        activityUnderflows = Long.MAX_VALUE
        lastPublishedUnderflows = (deckA?.underflowFrames ?: 0L) + (deckB?.underflowFrames ?: 0L)
    }

    /**
     * Apply one DJ handover frame to the two live decks. The caller is the MixEngine orchestration
     * loop, never the audio callback. Deck A is outgoing; deck B is incoming.
     *
     * Verified vocal overlap is handled conservatively by ducking only the incoming vocal layer.
     * BASS_SWAP exchanges the low-frequency component around the planned pivot while the full-band
     * instrumental crossfade continues independently.
     */
    fun applyTransition(
        move: Move?,
        progress: Float,
        pivot: Float,
        incomingMusic: Float,
        outgoingMusic: Float
    ) {
        val vocalRisk = activitySnapshot().vocalOverlapRisk()
        val levels = StemTransitionGains.calculate(move, progress, pivot, incomingMusic, outgoingMusic, vocalRisk)
        setLevels(levels.outgoing, levels.incoming)
    }

    /**
     * Cue the incoming deck in its own source timeline. It remains unconsumed while its gain is zero,
     * so repeated pre-roll checks cannot advance it before the handover.
     */
    fun cueIncoming(songId: String, positionMs: Long): Boolean {
        val current = decks
        val incoming = current.b ?: return false
        if (current.bId != songId || positionMs < 0L) return false
        incoming.seekTo((positionMs * incoming.sampleRate / 1000L).coerceAtLeast(0L))
        return true
    }

    /** Promote the incoming deck after a completed handover; the caller supplies the expected song id. */
    fun promoteIncomingDeck(songId: String): Boolean {
        val current = decks
        val incoming = current.b ?: return false
        if (current.bId != songId) return false
        decks = Decks(incoming, null, current.bLevels, current.aLevels, current.bId, null)
        activityAtNanos = 0L
        activityUnderflows = Long.MAX_VALUE
        lastPublishedUnderflows = incoming.underflowFrames
        return true
    }

    /** Change layer gains without replacing or restarting the decks. */
    fun setLevels(levelsA: Levels, levelsB: Levels) {
        val old = decks
        decks = old.copy(aLevels = levelsA.safe(), bLevels = levelsB.safe())
    }

    fun clearDecks() {
        val old = decks
        decks = Decks(null, null, old.aLevels, old.bLevels)
        incompatibility = null
        activityAtNanos = 0L
        activityUnderflows = Long.MAX_VALUE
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
        if (a !== measuredDeckA || b !== measuredDeckB ||
            current.aId != measuredDeckAId || current.bId != measuredDeckBId
        ) {
            measuredDeckA = a
            measuredDeckB = b
            measuredDeckAId = current.aId
            measuredDeckBId = current.bId
            aBassLeft = 0f; aBassRight = 0f
            bBassLeft = 0f; bBassRight = 0f
            activityFrames = 0
            aVoiceSquares = 0.0; aMusicSquares = 0.0; aBassSquares = 0.0
            bVoiceSquares = 0.0; bMusicSquares = 0.0; bBassSquares = 0.0
            activityAtNanos = 0L
        }
        val compatible = channels in 1..2 && (a == null || a.sampleRate == rate) && (b == null || b.sampleRate == rate)
        if ((a == null && b == null) || !compatible) {
            if (!compatible) incompatibility = if (channels !in 1..2) "Live stem mixing supports mono or stereo output only" else "Deck sample rate must match output rate ($rate Hz)"
            val out = replaceOutputBuffer(bytes)
            out.put(inputBuffer)
            out.flip()
            return
        }

        incompatibility = null
        val out = replaceOutputBuffer(bytes)
        inputBuffer.position(inputBuffer.limit())
        val bassAlpha = if (rate > 0) (1.0 - kotlin.math.exp(-2.0 * Math.PI * 150.0 / rate)).toFloat() else 0f
        var remaining = frames
        while (remaining > 0) {
            val count = minOf(remaining, chunkFrames)
            if (a != null) a.read(count, aMix, aVoice)
            else {
                java.util.Arrays.fill(aMix, 0, count * 2, 0f)
                java.util.Arrays.fill(aVoice, 0, count * 2, 0f)
            }
            if (a == null) {
                java.util.Arrays.fill(aMix, 0, count * 2, 0f)
                java.util.Arrays.fill(aVoice, 0, count * 2, 0f)
            }
            // Bass is a relative multiplier on the instrumental plane; it cannot make a muted deck audible alone.
            val incomingAudible = current.bLevels.music > 0f || current.bLevels.vocals > 0f
            if (b != null && incomingAudible) b.read(count, bMix, bVoice)
            if (b == null || !incomingAudible) {
                java.util.Arrays.fill(bMix, 0, count * 2, 0f)
                java.util.Arrays.fill(bVoice, 0, count * 2, 0f)
            }
            val ag = current.aLevels
            val bg = current.bLevels
            for (frame in 0 until count) {
                val i = frame * 2
                val aMusicL = aMix[i] - aVoice[i]
                val aMusicR = aMix[i + 1] - aVoice[i + 1]
                val bMusicL = bMix[i] - bVoice[i]
                val bMusicR = bMix[i + 1] - bVoice[i + 1]
                // Split the instrumental plane at 150 Hz. Bass gain is independent from the
                // full-band music gain, so a bass swap does not pull down the whole deck.
                aBassLeft += bassAlpha * (aMusicL - aBassLeft)
                aBassRight += bassAlpha * (aMusicR - aBassRight)
                bBassLeft += bassAlpha * (bMusicL - bBassLeft)
                bBassRight += bassAlpha * (bMusicR - bBassRight)
                val leftA = (aMusicL - aBassLeft) * ag.music + aBassLeft * ag.music * ag.bass + aVoice[i] * ag.vocals
                val rightA = (aMusicR - aBassRight) * ag.music + aBassRight * ag.music * ag.bass + aVoice[i + 1] * ag.vocals
                val leftB = (bMusicL - bBassLeft) * bg.music + bBassLeft * bg.music * bg.bass + bVoice[i] * bg.vocals
                val rightB = (bMusicR - bBassRight) * bg.music + bBassRight * bg.music * bg.bass + bVoice[i + 1] * bg.vocals
                aVoiceSquares += aVoice[i].toDouble() * aVoice[i] + aVoice[i + 1].toDouble() * aVoice[i + 1]
                aMusicSquares += aMusicL.toDouble() * aMusicL + aMusicR.toDouble() * aMusicR
                aBassSquares += aBassLeft.toDouble() * aBassLeft + aBassRight.toDouble() * aBassRight
                bVoiceSquares += bVoice[i].toDouble() * bVoice[i] + bVoice[i + 1].toDouble() * bVoice[i + 1]
                bMusicSquares += bMusicL.toDouble() * bMusicL + bMusicR.toDouble() * bMusicR
                bBassSquares += bBassLeft.toDouble() * bBassLeft + bBassRight.toDouble() * bBassRight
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
            activityFrames += count
            if (activityFrames >= (rate / 10).coerceAtLeast(1)) {
                val samples = activityFrames.toDouble() * 2.0
                activityAVoice = kotlin.math.sqrt(aVoiceSquares / samples).toFloat()
                activityAMusic = kotlin.math.sqrt(aMusicSquares / samples).toFloat()
                activityABass = kotlin.math.sqrt(aBassSquares / samples).toFloat()
                activityBVoice = kotlin.math.sqrt(bVoiceSquares / samples).toFloat()
                activityBMusic = kotlin.math.sqrt(bMusicSquares / samples).toFloat()
                activityBBass = kotlin.math.sqrt(bBassSquares / samples).toFloat()
                activityRate = rate
                activityHasA = a != null
                activityHasB = b != null
                val underflows = (a?.underflowFrames ?: 0L) + (b?.underflowFrames ?: 0L)
                activityUnderflows = underflows - lastPublishedUnderflows
                activityUnderflowTotal = underflows
                lastPublishedUnderflows = underflows
                activityFailure = a?.failure != null || b?.failure != null
                activityAtNanos = System.nanoTime()
                activityFrames = 0
                aVoiceSquares = 0.0; aMusicSquares = 0.0; aBassSquares = 0.0
                bVoiceSquares = 0.0; bMusicSquares = 0.0; bBassSquares = 0.0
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
