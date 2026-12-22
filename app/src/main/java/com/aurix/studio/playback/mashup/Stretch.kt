package com.aurix.studio.playback.mashup

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sqrt

/** Compatibility alias: Mashup and live DJ decks share the same seekable stem contract. */
typealias StemSource = com.aurix.studio.playback.stem.StemSource

/**
 * A run of a song at another speed and key: what's heard at each moment is wherever [sourceAt] says (mashup seconds to
 * the song's seconds), so every bar lands exactly where it should even when the singer's timing drifts. WSOLA: short
 * pieces of the song, each taken from where it carries on best from the one before, laid over one another. The voice is
 * cut at the very same places as the mix, so taking it out of the mix stays exact.
 */
class Stretch(private val src: StemSource, private val startSec: Double, semitones: Int, private val outRate: Int, private val sourceAt: (Double) -> Double) {
    private val pitch = 2.0.pow(semitones / 12.0)
    /** Frames of the stretched song that make one frame out. */
    private val step = pitch * src.rate / outRate
    private val size = (src.rate * 0.05).toInt() / 2 * 2
    private val hop = size / 2
    private val reach = (src.rate * 0.012).toInt()
    private val window = FloatArray(size) { (0.5 - 0.5 * cos(2 * PI * it / size)).toFloat() }

    // The stretched song from frame [madeFrom] on; everything before [madeTo] is final.
    private var mixOut = FloatArray(size * 8)
    private var voiceOut = FloatArray(size * 8)
    private var madeFrom = 0L
    private var madeTo = 0L
    private var piece = 0L
    private var last = 0L
    /** How far (frames of the song) the sound is from where [sourceAt] has it, by the last piece laid: it follows the wave. */
    var offBy = 0L
        private set
    private var outAt = 0L

    private val area = size + 2 * reach
    private val mixIn = FloatArray(area * 2)
    private val voiceIn = FloatArray(area * 2)
    private val tail = FloatArray(hop * 2)
    private val tailVoice = FloatArray(hop * 2)
    private val ref = FloatArray(hop)
    private val mono = FloatArray(area)

    /** The next [frames] frames, put into [mix] and [voice] (stereo). */
    fun next(frames: Int, mix: FloatArray, voice: FloatArray) {
        for (i in 0 until frames) {
            val x = outAt * step
            val k = floor(x).toLong()
            while (madeTo < k + 3) make()
            val f = (x - k).toFloat()
            val at = (k - madeFrom).toInt()
            for (ch in 0..1) {
                mix[i * 2 + ch] = between(mixOut, at, ch, f)
                voice[i * 2 + ch] = between(voiceOut, at, ch, f)
            }
            outAt++
        }
    }

    private fun between(b: FloatArray, at: Int, ch: Int, f: Float): Float {
        val p1 = b[at * 2 + ch]
        val p0 = if (at > 0) b[(at - 1) * 2 + ch] else p1
        val p2 = b[(at + 1) * 2 + ch]
        val p3 = b[(at + 2) * 2 + ch]
        return p1 + 0.5f * f * (p2 - p0 + f * (2 * p0 - 5 * p1 + 4 * p2 - p3 + f * (3 * (p1 - p2) + p3 - p0)))
    }

    /** One more piece. */
    private fun make() {
        val ideal = (sourceAt(startSec + piece * hop / step / outRate) * src.rate).toLong()
        src.read(ideal - reach, area, mixIn, voiceIn)
        var from = reach
        if (piece > 0) {
            src.read(last + hop, hop, tail, tailVoice)
            for (i in 0 until hop) ref[i] = tail[i * 2] + tail[i * 2 + 1]
            for (i in 0 until area) mono[i] = mixIn[i * 2] + mixIn[i * 2 + 1]
            from = follow()
        }
        val start = ideal - reach + from
        // Room for the piece, letting go of what's been played (one frame is kept for the curve between frames).
        val at = piece * hop
        val keep = (floor(outAt * step).toLong() - 1).coerceIn(madeFrom, at)
        val need = ((at + size - madeFrom) * 2).toInt()
        if (need > mixOut.size) {
            val drop = ((keep - madeFrom) * 2).toInt()
            for (b in arrayOf(mixOut, voiceOut)) { System.arraycopy(b, drop, b, 0, b.size - drop); b.fill(0f, b.size - drop) }
            madeFrom = keep
        }
        val o = ((at - madeFrom) * 2).toInt()
        for (i in 0 until size) {
            // The very first piece starts at full level: there's nothing before it to fade from.
            val w = if (piece == 0L && i < hop) 1f else window[i]
            for (ch in 0..1) {
                mixOut[o + i * 2 + ch] += mixIn[(from + i) * 2 + ch] * w
                voiceOut[o + i * 2 + ch] += voiceIn[(from + i) * 2 + ch] * w
            }
        }
        last = start
        offBy = start - ideal
        piece++
        madeTo = piece * hop
    }

    /** Where in [mono] the sound is most like [ref], the way the last piece would have gone on. */
    private fun follow(): Int {
        fun alike(from: Int, every: Int): Float {
            var xy = 0f
            var yy = 1e-9f
            var i = 0
            while (i < hop) { val y = mono[from + i]; xy += ref[i] * y; yy += y * y; i += every }
            return xy / sqrt(yy)
        }
        var best = reach
        var top = alike(best, 4)
        var d = 0
        // Nearly as alike and nearer to where the beat puts it is better: two songs' beats fall apart by what each is off.
        fun near(at: Int): Float = 1 - 0.12f * kotlin.math.abs(at - reach) / reach
        while (d <= 2 * reach) { val a = alike(d, 4).let { if (it > 0) it * near(d) else it }; if (a > top) { top = a; best = d }; d += 4 }
        top = alike(best, 2)
        for (j in (best - 3).coerceAtLeast(0)..(best + 3).coerceAtMost(2 * reach)) { val a = alike(j, 2); if (a > top) { top = a; best = j } }
        return best
    }
}
