package com.aurix.studio.playback.stem

import kotlin.math.sqrt
import kotlin.math.tanh

/** Two songs in their layers, and how to take the one into the other: everything a hand-over on the decks needs. */
class DeckSet(
    val timeline: DeckTimeline,
    val recipe: DjRecipe,
    /** The ending song from the timeline's start, and the next one as the timeline has it; both at one rate. */
    val ending: LayerSource,
    val next: LayerSource,
) {
    val rate: Int get() = ending.rate
}

/**
 * Plays a [DeckSet]: each deck's four layers through their faders, the ending voice into an echo, the DJ's sounds, all
 * added up. Runs on the player's audio thread: it reads only what the [PcmDeckBuffer]s have ready, and makes nothing new
 * as it plays.
 */
class DeckMixer(private val set: DeckSet, /** How much louder the next song has to be here to come out as it will on its own. */ private val nextGain: Float = 1f) : AutoCloseable {
    val rate = set.rate
    private val a = PcmDeckBuffer(set.ending)
    private val b = PcmDeckBuffer(set.next)
    private val mixFrames = set.timeline.framesAt(set.timeline.mixMs, rate)
    val totalFrames = set.timeline.framesAt(set.timeline.totalMs, rate)
    private val beats = set.timeline.beats
    private val sounds = DjSounds(set.recipe.cues, rate, mixFrames, beats.size - 1) { x ->
        val i = x.toInt().coerceIn(0, beats.size - 2)
        (beats[i] + (x - i) * (beats[i + 1] - beats[i])) * rate / 1000
    }
    // Three quarters of a beat behind, as dub has it.
    private val echo = FloatArray(((beats[1] - beats[0]).coerceIn(250.0, 1_200.0) * 0.75 * rate / 1000).toInt() * 2)
    private var echoAt = 0
    private val left = FloatArray(BLOCK * Layer.WIDTH)
    private val right = FloatArray(BLOCK * Layer.WIDTH)
    private val was = FloatArray(Layer.COUNT * 2)
    private val goes = FloatArray(Layer.COUNT * 2)
    private var at = 0L

    /** How loud each layer is heard now: the ending deck's four, then the next one's. For the console, read as it draws. */
    val heard = FloatArray(Layer.COUNT * 2)

    /** Both decks have as much read ahead as they hold. */
    val ready: Boolean get() = a.full && b.full
    val failed: Boolean get() = a.failure != null || b.failure != null
    /** Frames that came too late to be heard, on both decks. */
    val missed: Long get() = a.underflowFrames + b.underflowFrames

    fun seekTo(frame: Long) { at = frame; a.seekTo(frame); b.seekTo(frame); java.util.Arrays.fill(echo, 0f) }

    /** The next [frames] frames (stereo) into [out]. */
    fun next(frames: Int, out: FloatArray) {
        var done = 0
        while (done < frames) {
            val n = minOf(BLOCK, frames - done)
            block(n, out, done * 2)
            done += n
        }
    }

    private fun block(n: Int, out: FloatArray, o: Int) {
        a.read(n, left); b.read(n, right)
        val x0 = at.toDouble() / mixFrames; val x1 = (at + n).toDouble() / mixFrames
        set.recipe.levels(x0, was); set.recipe.levels(x1, goes)
        // Once the mix is over it's the next song alone, all of it.
        if (at >= mixFrames) for (i in was.indices) { val v = if (i < Layer.COUNT) 0f else 1f; was[i] = v; goes[i] = v }
        val send0 = if (at >= mixFrames) 0f else set.recipe.echo.at(x0); val send1 = if (at >= mixFrames) 0f else set.recipe.echo.at(x1)
        val quiet = sounds.quiet(at, n)
        val sum = peaks; java.util.Arrays.fill(sum, 0f)
        for (i in 0 until n) {
            val f = i.toFloat() / n
            val fx = if (quiet) 0f else sounds.at(at + i)
            val send = send0 + (send1 - send0) * f
            for (ch in 0..1) {
                var s = fx
                for (l in 0 until Layer.COUNT) {
                    val x = left[i * Layer.WIDTH + l * 2 + ch] * (was[l] + (goes[l] - was[l]) * f)
                    val y = right[i * Layer.WIDTH + l * 2 + ch] * (was[Layer.COUNT + l] + (goes[Layer.COUNT + l] - was[Layer.COUNT + l]) * f)
                    s += x + y * nextGain
                    sum[l] += x * x; sum[Layer.COUNT + l] += y * y
                }
                val back = echo[echoAt]
                echo[echoAt] = left[i * Layer.WIDTH + ch] * send + back * FEEDBACK
                echoAt = (echoAt + 1) % echo.size
                out[o + i * 2 + ch] = soft(s + back * WET)
            }
        }
        for (i in heard.indices) { val r = sqrt(sum[i] / (n * 2)); heard[i] = if (r > heard[i]) r else heard[i] * 0.9f + r * 0.1f }
        at += n
    }
    private val peaks = FloatArray(Layer.COUNT * 2)

    /** Peaks are rounded off rather than cut; everything under them is left exactly as it is. */
    private fun soft(x: Float): Float = when {
        x > 0.95f -> 0.95f + 0.05f * tanh((x - 0.95f) / 0.05f)
        x < -0.95f -> -0.95f + 0.05f * tanh((x + 0.95f) / 0.05f)
        else -> x
    }

    override fun close() { a.close(); b.close() }

    private companion object {
        const val BLOCK = 256
        const val FEEDBACK = 0.48f
        const val WET = 0.7f
    }
}
