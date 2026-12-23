package com.aurix.studio.playback.stem

import com.aurix.studio.playback.DjPersonality
import com.aurix.studio.playback.DjPersonality.CHILL
import com.aurix.studio.playback.DjPersonality.DESI
import com.aurix.studio.playback.DjPersonality.PARTY
import com.aurix.studio.playback.DjPersonality.RETRO
import com.aurix.studio.playback.DjPersonality.SMOOTH
import com.aurix.studio.playback.stem.Layer.MELODY
import com.aurix.studio.playback.stem.Layer.MUSIC
import com.aurix.studio.playback.stem.Layer.RHYTHM
import com.aurix.studio.playback.stem.Layer.VOCALS

/** A fader's way through a mix: levels at places in it (0 its start, 1 its end), and straight lines between them. */
class Fader(private vararg val points: Pair<Double, Float>) {
    fun at(x: Double): Float {
        val i = points.indexOfLast { it.first <= x }
        if (i < 0) return points.first().second
        val (a, from) = points[i]
        val (b, to) = points.getOrNull(i + 1) ?: return from
        return if (b <= a) to else from + (to - from) * ((x - a) / (b - a)).toFloat()
    }
}

/** The sounds a DJ adds, all made here ([DjSounds]). */
enum class DjSound { /** Noise that opens up toward the drop. */ RISER, /** A soft breath of it, for a calm set. */ SWELL, /** A deep hit as the next song drops. */ IMPACT, /** A snare roll that doubles up. */ ROLL, /** The needle drawn back and forth. */ SCRATCH, /** A dhol's bass and treble strokes on the beat. */ DHOL }

/** [sound] from [from] to [to] of the mix, [level] loud. */
class Cue(val sound: DjSound, val from: Double, val to: Double, val level: Float)

/**
 * How the AI DJ takes one song into the next, layer by layer: a fader for each of the four [Layer]s on both decks, how
 * much of the ending voice goes into the echo, and the sounds on top. Every mood ([DjPersonality]) has its own way:
 *  - Smooth: the drums change places first, then the bass, then the tune; the voice sings out over the new song.
 *  - Party: strip it down, build it up with a roll, a beat of nothing, and drop.
 *  - Retro: a scratch and a cut, the old song's voice over the next one's beat.
 *  - Desi: dhol under both, and the two voices answering each other.
 *  - Chill: no hits and no hurry; the tunes melt into each other and the drums come last.
 */
class DjRecipe(val ending: List<Fader>, val next: List<Fader>, val echo: Fader, val cues: List<Cue>) {
    /** All eight faders at [x] of the mix into [out]: the ending deck's four, then the next one's. */
    fun levels(x: Double, out: FloatArray) {
        for (i in 0 until Layer.COUNT) { out[i] = ending[i].at(x); out[Layer.COUNT + i] = next[i].at(x) }
    }

    /** The same mix with the DJ's own sounds at [level] (0 … 1) of what they are. */
    fun softer(level: Float): DjRecipe = if (level >= 1f) this else DjRecipe(ending, next, echo, cues.map { Cue(it.sound, it.from, it.to, it.level * level) })

    companion object {
        /** How many beats a mood takes over it. */
        fun beats(mood: DjPersonality): Int = when (mood) { SMOOTH -> 32; PARTY -> 16; RETRO -> 16; DESI -> 32; CHILL -> 48 }

        private const val CUT = 0.004
        private fun out(from: Double, to: Double) = Fader(from to 1f, to to 0f)
        private fun into(from: Double, to: Double) = Fader(from to 0f, to to 1f)
        private fun deck(vararg f: Pair<Layer, Fader>) = f.toMap().let { m -> Layer.entries.map(m::getValue) }

        /** [clash]: the songs' keys don't agree (or aren't known), so their tunes are never heard together. */
        fun of(mood: DjPersonality, clash: Boolean): DjRecipe = when (mood) {
            SMOOTH -> DjRecipe(
                deck(RHYTHM to out(.25, .5), MUSIC to out(.4375, .5), MELODY to if (clash) out(.375, .5) else out(.5, .75), VOCALS to out(.75, .8125)),
                deck(RHYTHM to Fader(0.0 to 0f, .25 to .75f, .5 to 1f), MUSIC to into(.4375, .5), MELODY to if (clash) into(.8125, .9375) else into(.5, .75), VOCALS to into(.875, 1.0)),
                Fader(.6875 to 0f, .75 to .55f, .8125 to 0f), listOf(Cue(DjSound.SWELL, .75, 1.0, .10f)),
            )
            PARTY -> DjRecipe(
                deck(RHYTHM to out(.5, .5 + CUT), MUSIC to out(.5, .5 + CUT), MELODY to out(.25, .5), VOCALS to out(.875, .875 + CUT)),
                deck(
                    // A beat of nothing before the drop.
                    RHYTHM to Fader(0.0 to 0f, .0625 to .7f, .5 to 1f, .9375 to 1f, .9375 + CUT to 0f, 1 - CUT to 0f, 1.0 to 1f),
                    MUSIC to Fader(.5 to 0f, .5 + CUT to .9f, .75 to .9f, .75 + CUT to 0f, 1 - CUT to 0f, 1.0 to 1f), MELODY to into(1 - CUT, 1.0), VOCALS to into(1 - CUT, 1.0),
                ),
                Fader(.75 to 0f, .8125 to .9f, .875 to 0f),
                listOf(Cue(DjSound.RISER, .5, 1.0, .30f), Cue(DjSound.ROLL, .75, .9375, .28f), Cue(DjSound.IMPACT, 1.0, 1.0, .55f)),
            )
            RETRO -> DjRecipe(
                deck(RHYTHM to out(.5, .5 + CUT), MUSIC to out(.5, .5 + CUT), MELODY to out(.5, .5 + CUT), VOCALS to out(.75, .8125)),
                deck(RHYTHM to into(.5, .5 + CUT), MUSIC to into(.5, .5 + CUT), MELODY to if (clash) into(.8125, .875) else into(.75, .75 + CUT), VOCALS to into(1 - CUT, 1.0)),
                Fader(.6875 to 0f, .75 to .6f, .8125 to 0f), listOf(Cue(DjSound.SCRATCH, .4375, .5, .34f), Cue(DjSound.SCRATCH, .9375, 1.0, .34f)),
            )
            DESI -> DjRecipe(
                deck(
                    RHYTHM to Fader(.25 to 1f, .5 to .55f, .75 to .55f, .8125 to 0f), MUSIC to out(.25, .28125), MELODY to if (clash) out(.1875, .25) else out(.25, .5),
                    // Call …
                    VOCALS to Fader(.5 to 1f, .515625 to 0f, .609375 to 0f, .625 to 1f, .75 to 1f, .765625 to 0f),
                ),
                deck(
                    RHYTHM to Fader(0.0 to 0f, .0625 to .8f, .5 to 1f), MUSIC to into(.25, .28125), MELODY to if (clash) into(.75, .8125) else into(.5, .75),
                    // … and answer.
                    VOCALS to Fader(.484375 to 0f, .5 to 1f, .609375 to 1f, .625 to 0f, .734375 to 0f, .75 to 1f),
                ),
                Fader(.46875 to 0f, .5 to .45f, .515625 to 0f, .71875 to 0f, .75 to .45f, .765625 to 0f),
                listOf(Cue(DjSound.DHOL, .125, .9375, .32f), Cue(DjSound.IMPACT, 1.0, 1.0, .30f)),
            )
            CHILL -> DjRecipe(
                deck(RHYTHM to out(.0, .25), MUSIC to out(.3125, .5625), MELODY to if (clash) out(.375, .5625) else out(.5, .8125), VOCALS to out(.4375, .625)),
                deck(RHYTHM to into(.8125, 1.0), MUSIC to into(.4375, .6875), MELODY to if (clash) into(.625, .8125) else Fader(.25 to 0f, .5 to .7f, .875 to 1f), VOCALS to into(.75, .9375)),
                Fader(.375 to 0f, .5 to .5f, .625 to 0f), listOf(Cue(DjSound.SWELL, .3125, .8125, .07f)),
            )
        }

        /** Songs without a common beat: the one empties out into its echo, and the next starts clean. */
        fun apart(mood: DjPersonality): DjRecipe {
            val x = DeckTimeline.COMES_IN
            val starts = Layer.entries.map { into(x - CUT, x) }
            val cues = when (mood) {
                PARTY -> listOf(Cue(DjSound.RISER, .3, x, .28f), Cue(DjSound.IMPACT, x, x, .5f))
                RETRO -> listOf(Cue(DjSound.SCRATCH, x - .125, x, .34f))
                DESI -> listOf(Cue(DjSound.RISER, .45, x, .16f), Cue(DjSound.IMPACT, x, x, .35f))
                SMOOTH, CHILL -> listOf(Cue(DjSound.SWELL, .3, x, .10f))
            }
            return DjRecipe(deck(RHYTHM to out(.0, .25), MUSIC to out(.125, .375), MELODY to out(.25, .5625), VOCALS to out(.5, .625)), starts, Fader(.375 to 0f, .5 to .8f, .625 to 0f), cues)
        }
    }
}
