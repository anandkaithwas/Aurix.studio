package com.aurix.studio.playback

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Timeline
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.aurix.studio.data.prefs.AiEqAmount
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sqrt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The AI Equalizer. It listens to each song as it plays ([BandMeter]), compares how its bass, voice and treble are
 * balanced with how a well-balanced recording is ([AiEqCurve]), and moves the sound part of the way there, a little at a
 * time. All of it happens on the phone, on the sound itself: nothing is sent anywhere.
 */
class AiEq {
    /** On, and how far it goes (from the settings; read on the audio thread). Null: off. */
    @Volatile var amount: AiEqAmount? = null

    private val _state = MutableStateFlow(AiEqState())
    val state: StateFlow<AiEqState> = _state
    internal fun show(s: AiEqState) { _state.value = s }

    /** What's been heard of the last songs, so that one played again starts tuned. */
    private val heard = object : LinkedHashMap<String, BandMeter>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, BandMeter>) = size > 300
    }
    internal fun meterOf(songId: String?): BandMeter = synchronized(heard) { if (songId == null) BandMeter() else heard.getOrPut(songId) { BandMeter() } }
}

/** What the AI Equalizer is doing to the song with [songId]: [curve], the change it makes at each of [AiEqCurve.HZ] (dB). */
data class AiEqState(val phase: Phase = Phase.WAITING, val songId: String? = null, val curve: List<Float> = List(AiEqCurve.HZ.size) { 0f }) {
    enum class Phase {
        /** Nothing has played yet, or what plays isn't music. */
        WAITING,
        /** A few seconds of the song are needed first. */
        LISTENING,
        TUNED,
    }

    /** The song needs next to nothing. */
    val flat: Boolean get() = curve.all { abs(it) < 0.75f }
}

/** From a song's balance to the change it gets. Pure: [AiEqTest] puts numbers through it. */
object AiEqCurve {
    /** The ten bands, an octave each, as the 10-band equalizer has them. */
    val HZ = doubleArrayOf(31.25, 62.5, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0)

    /**
     * How loud each band is in a well-balanced pop recording, against 1 kHz (dB, the whole octave's power): full in the
     * bass, falling toward the treble. A choice of ours, from how such recordings are commonly mixed.
     */
    internal val TARGET = doubleArrayOf(1.0, 6.5, 6.5, 4.5, 2.5, 0.0, -2.5, -5.0, -8.5, -15.0)

    /** Differences smaller than this are the song's own character and stay. */
    private const val KEEP_DB = 1.5
    /** A band this far under is hardly there at all (an old recording's treble): lifting it would only lift its noise. */
    private const val THIN_DB = 10.0
    private const val EMPTY_DB = 20.0
    /** The lowest and highest bands are lifted no more than this: small speakers rattle, and hiss comes up. */
    private const val EDGE_LIFT_DB = 2.0
    /** Filters an octave apart add to each other: each is set a little lower, so that together they make the curve asked for. */
    private const val OVERLAP = 0.78

    /** The change for a song whose bands are at [levels] (dB), at each of [HZ]. */
    fun gains(levels: DoubleArray, amount: AiEqAmount): DoubleArray {
        val apart = DoubleArray(HZ.size) { TARGET[it] - levels[it] }
        // Matched where voices and most instruments are, 125 Hz to 4 kHz.
        val match = (2..7).map { apart[it] }.sorted().let { (it[2] + it[3]) / 2 }
        val raw = DoubleArray(HZ.size) { i ->
            val d = apart[i] - match
            val past = sign(d) * (abs(d) - KEEP_DB).coerceAtLeast(0.0) * amount.share
            val there = 1 - ((d - THIN_DB) / (EMPTY_DB - THIN_DB)).coerceIn(0.0, 1.0)
            (past * there).coerceIn(-amount.maxDb, if (i == 0 || i == HZ.size - 1) minOf(EDGE_LIFT_DB, amount.maxDb) else amount.maxDb)
        }
        // Evened out between neighbours: a smooth tilt rather than a comb.
        return DoubleArray(HZ.size) { i -> raw[i] * 0.5 + raw[maxOf(0, i - 1)] * 0.25 + raw[minOf(HZ.size - 1, i + 1)] * 0.25 }
    }

    /**
     * The filters for [gains], with the level set back so that the song is no louder than before: its own loudness is
     * looked after elsewhere, and louder would only seem better.
     */
    fun profile(gains: DoubleArray, levels: DoubleArray?): EqProfile {
        val filters = gains.toList().mapIndexedNotNull { i, g -> if (abs(g) < 0.05) null else EqFilter(EqFilter.Type.PEAK, HZ[i], g * OVERLAP, 1.2) }
        val bare = EqProfile(NAME, 0.0, filters)
        if (filters.isEmpty()) return bare
        val curve = response(bare)
        val power = DoubleArray(HZ.size) { 10.0.pow((levels ?: TARGET)[it] / 10) }
        val change = 10 * log10(power.indices.sumOf { power[it] * 10.0.pow(curve[it] / 10) } / power.sum())
        return bare.copy(preampDb = -change.coerceAtLeast(0.0))
    }

    /** What [p]'s filters really do at each of [HZ], its overall level left out. */
    fun response(p: EqProfile, rate: Int = 48_000): DoubleArray = DoubleArray(HZ.size) { i -> p.copy(preampDb = 0.0).responseDb(HZ[i], rate) }

    const val NAME = "AI Equalizer"
}

/** How loud each of the ten bands has been in a song so far. */
class BandMeter {
    private val power = DoubleArray(AiEqCurve.HZ.size)
    /** How many stretches of sound have been measured (about ten a second). */
    @Volatile var blocks = 0
        private set

    /** Adds one stretch ([N] samples, one channel, -1 … 1). Near-silence counts for nothing. */
    fun add(samples: FloatArray, rate: Int, room: Room = Room()) {
        val re = room.re; val im = room.im
        var loud = 0.0
        for (i in 0 until N) { re[i] = samples[i] * WINDOW[i]; im[i] = 0f; loud += samples[i] * samples[i] }
        if (loud / N < 1e-6) return
        Fft.run(re, im)
        val step = rate.toDouble() / N
        for (b in power.indices) {
            val from = (AiEqCurve.HZ[b] / SQRT2 / step).toInt().coerceAtLeast(1)
            val to = (AiEqCurve.HZ[b] * SQRT2 / step).toInt().coerceIn(from + 1, N / 2)
            var sum = 0.0
            for (k in from until to) sum += re[k] * re[k] + im[k] * im[k]
            power[b] += sum
        }
        blocks++
    }

    /** Each band's level (dB, against one another), or null until there's enough to go by. */
    fun levels(): DoubleArray? = if (blocks < ENOUGH) null else DoubleArray(power.size) { 10 * log10(power[it] / blocks + 1e-12) }

    /** Where the sums are done: one for the whole ear, not one kept with every song. */
    class Room { val re = FloatArray(N); val im = FloatArray(N) }

    companion object {
        const val N = 4096
        /** About three seconds of sound. */
        const val ENOUGH = 30
        private val SQRT2 = sqrt(2.0)
        private val WINDOW = FloatArray(N) { (0.5 - 0.5 * cos(2 * PI * it / (N - 1))).toFloat() }
    }
}

/**
 * The AI Equalizer's ear in the player's sound: it passes the sound on untouched, measures a stretch of it ten times a
 * second, and sets [eq], the filters that come right after it. Everything here runs on the audio thread.
 */
@UnstableApi
class AiEqEar(private val ai: AiEq, private val eq: ParametricEqProcessor, private val isSong: (MediaItem) -> Boolean) : BaseAudioProcessor() {
    private var rate = 48_000
    private var channels = 2
    private var float = false
    private val block = FloatArray(BandMeter.N)
    private val room = BandMeter.Room()
    private var filled = 0
    /** Frames still to pass by before the next stretch. */
    private var skip = 0
    private var sinceStep = 0

    private var periodUid: Any? = null
    private var songId: String? = null
    private var music = true
    private var meter = BandMeter()
    /** The change in use now; it moves toward what the song asks for. */
    private val now = DoubleArray(AiEqCurve.HZ.size)
    private var was: AiEqAmount? = null
    private val playedOut = PlayedOut()

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val enc = inputAudioFormat.encoding
        if (enc != C.ENCODING_PCM_16BIT && enc != C.ENCODING_PCM_FLOAT) return AudioProcessor.AudioFormat.NOT_SET
        rate = inputAudioFormat.sampleRate
        channels = inputAudioFormat.channelCount
        float = enc == C.ENCODING_PCM_FLOAT
        filled = 0
        skip = 0
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val bytes = inputBuffer.remaining()
        if (bytes == 0) return
        val amount = ai.amount
        if (amount != was) {
            // Switched off: the sound is as it was at once (the filters fade out over 20 ms). On, or another amount: from here on.
            if (amount == null) { now.fill(0.0); apply() } else if (was == null && music) publish()
            was = amount
        }
        if (amount != null && music) listen(inputBuffer, bytes, amount)
        replaceOutputBuffer(bytes).put(inputBuffer).flip()
    }

    private fun listen(from: ByteBuffer, bytes: Int, amount: AiEqAmount) {
        val frameBytes = (if (float) 4 else 2) * channels
        val frames = bytes / frameBytes
        val start = from.position()
        var f = 0
        while (f < frames) {
            if (skip > 0) { val n = minOf(skip, frames - f); skip -= n; f += n; continue }
            var sum = 0f
            val at = start + f * frameBytes
            for (ch in 0 until channels) sum += if (float) from.getFloat(at + ch * 4) else from.getShort(at + ch * 2) / 32768f
            block[filled++] = sum / channels
            f++
            if (filled == block.size) {
                filled = 0
                skip = (rate / 10 - block.size).coerceAtLeast(0)
                meter.add(block, rate, room)
            }
        }
        sinceStep += frames
        if (sinceStep >= rate / 2) { sinceStep = 0; step(amount) }
    }

    /** Twice a second: a small step toward what the song asks for, so that nobody hears it being done. */
    private fun step(amount: AiEqAmount, jump: Boolean = false) {
        val levels = meter.levels() ?: return publish()
        val want = AiEqCurve.gains(levels, amount)
        var moved = false
        for (i in now.indices) {
            val by = if (jump) want[i] - now[i] else (want[i] - now[i]).coerceIn(-STEP_DB, STEP_DB)
            if (abs(by) >= 0.05 || jump) { now[i] += by; moved = true }
        }
        if (moved) apply(levels)
        publish()
    }

    private var shown = List(AiEqCurve.HZ.size) { 0f }

    private fun apply(levels: DoubleArray? = null) {
        val p = AiEqCurve.profile(now, levels)
        shown = AiEqCurve.response(p, rate).map { it.toFloat() }
        eq.configure(p.takeIf { it.filters.isNotEmpty() }, 1f)
        if (ai.amount == null) ai.show(AiEqState())
    }

    private fun publish() = ai.show(
        if (!music) AiEqState() else AiEqState(if (meter.blocks < BandMeter.ENOUGH) AiEqState.Phase.LISTENING else AiEqState.Phase.TUNED, songId, shown),
    )

    override fun onQueueEndOfStream() = playedOut.mark()

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        val uid = streamMetadata.periodUid
        if (uid != null && uid != periodUid) {
            val tl = streamMetadata.timeline
            val item = tl.getIndexOfPeriod(uid).takeIf { it != C.INDEX_UNSET }
                ?.let { tl.getWindow(tl.getPeriod(it, Timeline.Period()).windowIndex, Timeline.Window()).mediaItem }
            val id = item?.mediaId?.takeIf { it.isNotEmpty() }
            if (id == null || id != songId) newSong(id, item?.let { runCatching { isSong(it) }.getOrDefault(true) } ?: true)
        }
        periodUid = uid
        playedOut.clear()
        filled = 0
        skip = 0
    }

    private fun newSong(id: String?, isMusic: Boolean) {
        songId = id
        music = isMusic
        meter = ai.meterOf(id)
        sinceStep = 0
        val amount = ai.amount ?: return
        // An album played through goes on from the last song's sound, as the music does; anything else starts with its own:
        // tuned already if it was heard before, or as it is.
        when {
            !music -> { now.fill(0.0); apply() }
            playedOut.goesOn() -> {}
            meter.blocks >= BandMeter.ENOUGH -> step(amount, jump = true)
            else -> { now.fill(0.0); apply() }
        }
        publish()
    }

    override fun onReset() {
        periodUid = null
        songId = null
        filled = 0
        playedOut.clear()
    }

    private companion object {
        const val STEP_DB = 0.35
    }
}
