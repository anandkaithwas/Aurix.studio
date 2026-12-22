package com.aurix.studio.playback.stem

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/**
 * The AI DJ's own sounds, worked out sample by sample as they play: nothing recorded, so nothing borrowed. [beat] tells
 * where each beat of the mix is (frames), as a roll and a dhol are played on them.
 */
class DjSounds(private val cues: List<Cue>, private val rate: Int, private val mixFrames: Long, private val beats: Int, private val beat: (Double) -> Double) {
    private class Hit(val at: Long, val kind: Int, val level: Float)

    private val hits: List<Hit> = cues.flatMap { c ->
        when (c.sound) {
            DjSound.IMPACT -> listOf(Hit((c.from * mixFrames).toLong(), IMPACT, c.level))
            DjSound.ROLL -> {
                // Two to a beat, then four in its second half.
                val from = c.from * beats; val to = c.to * beats
                val out = ArrayList<Hit>()
                var b = from
                while (b < to - 1e-6) { out += Hit(beat(b).toLong(), SNARE, c.level * (0.5f + 0.5f * ((b - from) / (to - from)).toFloat())); b += if (b < (from + to) / 2 - 1e-6) 0.5 else 0.25 }
                out
            }
            DjSound.DHOL -> {
                val out = ArrayList<Hit>()
                for (b in Math.ceil(c.from * beats).toInt() until (c.to * beats).toInt()) {
                    // Bass on the beat, and the treble side skipping in between: dha - na na, ta - na na.
                    out += Hit(beat(b.toDouble()).toLong(), if (b % 2 == 0) DHA else TA, c.level)
                    out += Hit(beat(b + 0.5).toLong(), TA, c.level * 0.55f)
                    out += Hit(beat(b + 0.75).toLong(), TA, c.level * 0.75f)
                }
                out
            }
            else -> emptyList()
        }
    }.sortedBy { it.at }
    private val sweeps = cues.filter { it.sound == DjSound.RISER || it.sound == DjSound.SWELL || it.sound == DjSound.SCRATCH }

    private var seed = 0x2545F491
    private fun noise(): Float { seed = seed xor (seed shl 13); seed = seed xor (seed ushr 17); seed = seed xor (seed shl 5); return seed / 2.1474836e9f }
    private var bandLow = FloatArray(sweeps.size)
    private var band = FloatArray(sweeps.size)
    private var turn = 0.0
    private var first = 0

    /** Whether anything is heard round [frame]: nothing to work out when not. */
    fun quiet(frame: Long, frames: Int): Boolean =
        sweeps.none { it.from * mixFrames < frame + frames && it.to * mixFrames > frame } && hits.none { it.at < frame + frames && it.at + rate > frame }

    /** The sounds at [frame] of the mix: called for one frame after another. */
    fun at(frame: Long): Float {
        var s = 0f
        for ((i, c) in sweeps.withIndex()) {
            val from = c.from * mixFrames; val to = c.to * mixFrames
            if (frame < from || frame >= to) continue
            val x = (frame - from) / (to - from)
            // Let go of over the last few milliseconds, so it never ends in a click.
            val end = ((to - frame) / (rate * 0.012)).coerceAtMost(1.0).toFloat()
            s += when (c.sound) {
                DjSound.SCRATCH -> {
                    // Four strokes: the pitch is how fast the hand moves.
                    val hand = sin(2 * PI * x * 2)
                    turn += (160 + 1_500 * abs(hand)) / rate
                    val tone = ((turn % 1.0) * 2 - 1).toFloat()
                    (tone * 0.55f + noise() * 0.45f) * abs(hand).toFloat() * c.level * end
                }
                else -> {
                    val soft = c.sound == DjSound.SWELL
                    val hz = if (soft) 350 + 900 * sin(PI * x) else 300 * Math.pow(26.0, x)
                    val f = (2 * sin(PI * hz / rate)).toFloat()
                    bandLow[i] += f * band[i]
                    band[i] += f * (noise() - bandLow[i] - 0.7f * band[i])
                    band[i] * (if (soft) sin(PI * x) else x * x).toFloat() * c.level * end
                }
            }
        }
        while (first < hits.size && hits[first].at + rate < frame) first++
        var h = first
        while (h < hits.size && hits[h].at <= frame) {
            val t = (frame - hits[h].at).toDouble() / rate
            s += hits[h].level * when (hits[h].kind) {
                IMPACT -> (sin(2 * PI * (42 * t + 14 * (1 - exp(-t * 9)))) * exp(-t * 4.2) + noise() * 0.35 * exp(-t * 16)).toFloat()
                SNARE -> (noise() * 0.8 * exp(-t * 34) + sin(2 * PI * 190 * t) * 0.4 * exp(-t * 40)).toFloat()
                DHA -> (sin(2 * PI * (72 * t + 1.6 * (1 - exp(-t * 30)))) * exp(-t * 11) + noise() * 0.18 * exp(-t * 90)).toFloat()
                else -> (sin(2 * PI * 410 * t) * 0.7 * exp(-t * 38) + noise() * 0.35 * exp(-t * 75)).toFloat()
            }
            h++
        }
        return s
    }

    private companion object { const val IMPACT = 0; const val SNARE = 1; const val DHA = 2; const val TA = 3 }
}
