package com.aurix.studio.playback.stem

import com.aurix.studio.playback.sing.Fft
import kotlin.math.PI
import kotlin.math.cos

/** The four layers a song is taken apart into for the AI DJ's decks, in the order they're kept. */
enum class Layer {
    /** The singing: the lyrics. */
    VOCALS,
    /** What sings along above: lead instruments, strings, keys. */
    MELODY,
    /** What holds it up: the bass and the low chords. */
    MUSIC,
    /** What's struck: drums, claps, tabla and dhol. */
    RHYTHM;

    companion object {
        val COUNT = entries.size
        /** Floats of one frame of all four, stereo each. */
        val WIDTH = COUNT * 2
    }
}

/**
 * Takes a song whose voice is known already apart into its [Layer]s, as it streams through. What's left without the
 * voice is parted by how it looks over time: a struck sound is a line across all pitches for a moment, a held note a line
 * along time at one pitch (median filtering, Fitzgerald 2010). Of the held part, the low end is the [Layer.MUSIC].
 *
 * The four always add up to the song exactly, as the last is what the others leave: with all of them up, it's the song
 * itself that's heard.
 */
class LayerSplitter(rate: Int) {
    private val fft = Fft(N)
    private val window = DoubleArray(N) { 0.5 - 0.5 * cos(2 * PI * it / N) }
    /** How much of a held sound at each pitch is low: all below [LOW_HZ], none an octave above. */
    private val low = FloatArray(BINS) { k -> (2 - k.toFloat() * rate / N / LOW_HZ).coerceIn(0f, 1f) }

    private class Frame(val re: DoubleArray, val im: DoubleArray, val level: FloatArray)
    /** The frames round the one being worked out, oldest first. */
    private val frames = ArrayDeque<Frame>()
    private var made = 0L

    /** The song without its voice, and the voice, from the first sample a frame still to come needs. */
    private var rest = FloatArray((N + PAD) * 4)
    private var voice = FloatArray((N + PAD) * 4)
    private var held = PAD
    /** Sums of the struck and the low part, from the next sample to give out on. */
    private val struck = DoubleArray(N * 2)
    private val deep = DoubleArray(N * 2)
    private var given = -PAD.toLong()
    private var fed = 0L
    private val tall = FloatArray(BINS)
    private val wide = FloatArray(MEDIAN)
    private var out = FloatArray(0)
    private var outFrames = 0
    /** Voice and rest of what's been taken into frames but not given out yet. */
    private var waitVoice = FloatArray(PAD * 2)
    private var waitRest = FloatArray(PAD * 2)
    private var waiting = PAD

    /** The next [n] frames (stereo) of the song and its voice; returns the layers ready by now, [Layer.WIDTH] floats a frame. */
    fun push(mix: FloatArray, voices: FloatArray, n: Int): FloatArray {
        fed += n
        return run(mix, voices, n)
    }

    /** The end of it: what's still inside, so that as much comes out in all as went in. */
    fun finish(): FloatArray {
        val need = N + HALF * HOP + HOP
        val silence = FloatArray(need * 2)
        val more = run(silence, silence, need)
        // As long as the song, no longer.
        val extra = given - fed
        return if (extra > 0) more.copyOf(((more.size / Layer.WIDTH - extra).coerceAtLeast(0) * Layer.WIDTH).toInt()) else more
    }

    private fun run(mix: FloatArray, voices: FloatArray, n: Int): FloatArray {
        outFrames = 0
        if ((held + n) * 2 > rest.size) { rest = rest.copyOf((held + n) * 4); voice = voice.copyOf((held + n) * 4) }
        for (i in 0 until n * 2) { rest[held * 2 + i] = mix[i] - voices[i]; voice[held * 2 + i] = voices[i] }
        if ((waiting + n) * 2 > waitRest.size) { waitRest = waitRest.copyOf((waiting + n) * 4); waitVoice = waitVoice.copyOf((waiting + n) * 4) }
        System.arraycopy(rest, held * 2, waitRest, waiting * 2, n * 2)
        System.arraycopy(voice, held * 2, waitVoice, waiting * 2, n * 2)
        waiting += n
        held += n
        var at = 0
        while (held - at >= N) { analyse(at); at += HOP }
        if (at > 0) { System.arraycopy(rest, at * 2, rest, 0, (held - at) * 2); held -= at }
        return out.copyOf(outFrames * Layer.WIDTH)
    }

    /** One frame in; once it has [HALF] more after it, the one in the middle is parted. */
    private fun analyse(at: Int) {
        val re = DoubleArray(N); val im = DoubleArray(N)
        // Both channels in one go: left as the real part, right as the imaginary one. The masks are real, so they stay apart.
        for (i in 0 until N) { re[i] = rest[(at + i) * 2] * window[i]; im[i] = rest[(at + i) * 2 + 1] * window[i] }
        fft.transform(re, im)
        val level = FloatArray(BINS)
        for (k in 0 until BINS) {
            val j = (N - k) and (N - 1)
            level[k] = kotlin.math.sqrt(re[k] * re[k] + im[k] * im[k] + re[j] * re[j] + im[j] * im[j]).toFloat()
        }
        val f = Frame(re, im, level)
        // Before the first one it's as it begins.
        if (frames.isEmpty()) repeat(HALF) { frames += Frame(EMPTY, EMPTY, level) }
        frames += f
        if (frames.size == HALF * 2 + 1) { part(frames[HALF]); frames.removeFirst() }
    }

    private fun part(f: Frame) {
        // Across the pitches of this moment …
        for (k in 0 until BINS) {
            for (d in -HALF..HALF) wide[d + HALF] = f.level[(k + d).coerceIn(0, BINS - 1)]
            tall[k] = median(wide)
        }
        val sRe = DoubleArray(N); val sIm = DoubleArray(N); val dRe = DoubleArray(N); val dIm = DoubleArray(N)
        for (k in 0 until BINS) {
            // … and along time at this pitch.
            for (d in 0..HALF * 2) wide[d] = frames[d].level[k]
            val along = median(wide)
            val p = tall[k] * tall[k]; val h = along * along
            val hit = if (p + h > 1e-12f) (p / (p + h)).toDouble() else 0.0
            val bass = (1 - hit) * low[k]
            val j = (N - k) and (N - 1)
            sRe[k] = f.re[k] * hit; sIm[k] = f.im[k] * hit; dRe[k] = f.re[k] * bass; dIm[k] = f.im[k] * bass
            if (j != k) { sRe[j] = f.re[j] * hit; sIm[j] = f.im[j] * hit; dRe[j] = f.re[j] * bass; dIm[j] = f.im[j] * bass }
        }
        fft.transform(sRe, sIm, inverse = true); fft.transform(dRe, dIm, inverse = true)
        for (i in 0 until N) {
            val w = window[i] / NORM
            struck[i * 2] += sRe[i] * w; struck[i * 2 + 1] += sIm[i] * w
            deep[i * 2] += dRe[i] * w; deep[i * 2 + 1] += dIm[i] * w
        }
        made++
        give()
    }

    /** The first [HOP] frames of the sums are final. */
    private fun give() {
        val skip = (-given).coerceIn(0, HOP.toLong()).toInt()
        val n = HOP - skip
        if (n > 0) {
            if ((outFrames + n) * Layer.WIDTH > out.size) out = out.copyOf((outFrames + n) * Layer.WIDTH * 2)
            var o = outFrames * Layer.WIDTH
            for (i in skip until HOP) for (ch in 0..1) {
                val at = i * 2 + ch
                val v = waitVoice[at]; val r = waitRest[at]
                val s = struck[at].toFloat(); val d = deep[at].toFloat()
                out[o + (i - skip) * Layer.WIDTH + Layer.VOCALS.ordinal * 2 + ch] = v
                out[o + (i - skip) * Layer.WIDTH + Layer.MELODY.ordinal * 2 + ch] = r - s - d
                out[o + (i - skip) * Layer.WIDTH + Layer.MUSIC.ordinal * 2 + ch] = d
                out[o + (i - skip) * Layer.WIDTH + Layer.RHYTHM.ordinal * 2 + ch] = s
            }
            o += n
            outFrames += n
        }
        given += HOP
        for (b in arrayOf(struck, deep)) { System.arraycopy(b, HOP * 2, b, 0, b.size - HOP * 2); java.util.Arrays.fill(b, b.size - HOP * 2, b.size, 0.0) }
        System.arraycopy(waitVoice, HOP * 2, waitVoice, 0, (waiting - HOP) * 2)
        System.arraycopy(waitRest, HOP * 2, waitRest, 0, (waiting - HOP) * 2)
        waiting -= HOP
    }

    private fun median(x: FloatArray): Float {
        // Few and mostly in order already: put in order by insertion.
        for (i in 1 until x.size) { val v = x[i]; var j = i - 1; while (j >= 0 && x[j] > v) { x[j + 1] = x[j]; j-- }; x[j + 1] = v }
        return x[x.size / 2]
    }

    companion object {
        private const val N = 2048
        private const val HOP = 512
        private const val BINS = N / 2 + 1
        /** Frames (and pitches) either side a sound is compared with: about a tenth of a second, and 180 Hz. */
        private const val HALF = 8
        private const val MEDIAN = HALF * 2 + 1
        /** Silence before the start, so the first sample is covered as the others are. */
        private const val PAD = N - HOP
        /** The squared window's sum where the frames overlap. */
        private const val NORM = 1.5
        private const val LOW_HZ = 260f
        private val EMPTY = DoubleArray(0)
    }
}
