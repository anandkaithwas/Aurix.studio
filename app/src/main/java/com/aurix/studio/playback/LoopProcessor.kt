package com.aurix.studio.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer

/**
 * Beat Loop in the player's own chain of effects ([LoopCore] does the work), just before [edges], which counts where in
 * which song the sound is. While it goes round, the player's place stands still at the loop's end (its sink takes what was
 * given again off the count: [EdgeSilenceProcessor.Chain]), so nothing that goes by it moves on early: the next song, a
 * blend, the play count. Where the song is really heard is [heardMs]. Let go of, the song goes on as if never held.
 */
@UnstableApi
class LoopProcessor(private val edges: EdgeSilenceProcessor, /** The loop couldn't be kept; on the playback thread. */ private val onLost: (LoopCore.Range) -> Unit = {}) : BaseAudioProcessor() {
    private val core = LoopCore()
    /** The live deck mixer has its own playheads; don't loop the decoder stream under it. */
    @Volatile var bypass = false
    @Volatile private var rate = 48_000

    /** The place in the song (ms) of the sound that comes in next, and which song: about what's heard in half a second. */
    @Volatile var aheadMs = 0L
        private set
    @Volatile var aheadIn: Any? = null
        private set
    /** Where in the loop the listener is (ms in the song); null when the song simply plays. */
    @Volatile var heardMs: Long? = null
        private set
    /** Set, or still going round. */
    val busy: Boolean get() = core.busy

    fun set(fromMs: Double, toMs: Double, song: Any?) =
        core.set(LoopCore.Range(Math.round(fromMs * rate / 1000), Math.round(toMs * rate / 1000), song))
    fun clear() = core.clear()

    /** What the player's count of skipped frames is off by: those given again, less a hair ([CREEP]). */
    val skipped: Long get() = -core.extra + if (core.repeating) core.extra / CREEP else 0

    val skippedMs: Long get() = -core.extra * 1000 / rate

    /** [frames] heard since the last flush, of those that left here: told by the chain as the player asks for its place. */
    internal fun heardFrames(frames: Long) {
        heardMs = core.heard(frames)?.let { it * 1000 / rate }
    }
    internal fun framesOf(us: Long): Long = us * rate / 1_000_000

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val enc = inputAudioFormat.encoding
        if (enc != C.ENCODING_PCM_16BIT && enc != C.ENCODING_PCM_FLOAT) return AudioProcessor.AudioFormat.NOT_SET
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (bypass) {
            val bytes = inputBuffer.remaining()
            core.passBy(bytes)
            if (bytes > 0) replaceOutputBuffer(bytes).put(inputBuffer).flip()
            aheadMs = edges.songFrame * 1000 / rate
            aheadIn = edges.songUid
            core.lost?.let { core.lost = null; onLost(it) }
            return
        }
        val n = core.process(inputBuffer, edges.songFrame, edges.songUid) { replaceOutputBuffer(it) }
        // The same sound again: it's where it was in the song for what counts it there.
        if (n > 0) edges.back(n)
        else { aheadMs = edges.songFrame * 1000 / rate; aheadIn = edges.songUid }
        core.lost?.let { core.lost = null; onLost(it) }
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        if (inputAudioFormat.sampleRate > 0) {
            rate = inputAudioFormat.sampleRate
            core.configure(inputAudioFormat.channelCount, inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT)
        }
        core.flush()
        heardMs = null
        streamMetadata.positionOffsetUs.let { if (it != C.TIME_UNSET) aheadMs = it / 1000 }
        aheadIn = streamMetadata.periodUid
    }

    override fun onReset() { core.flush(); heardMs = null; aheadIn = null }

    companion object {
        /**
         * The player takes a place that stands still for 10 s for a stuck one and stops with an error (Media3 1.9's
         * StuckPlayerDetector). So it moves on by a frame in this many while the loop goes round: half a millisecond a
         * second. Gone once the loop is let go of.
         */
        private const val CREEP = 2_000
    }
}
