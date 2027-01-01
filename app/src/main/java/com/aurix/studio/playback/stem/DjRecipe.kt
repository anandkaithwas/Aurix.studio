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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * A fader's way through a mix: levels at places in it (0 its start, 1 its end). Between two of them it goes the way a DJ's
 * crossfader does, at equal power: as one comes up where another goes down, the two together stay as loud as either. In
 * straight lines both are at half there, and every change of drums or bass left a dip.
 */
class Fader(internal vararg val points: Pair<Double, Float>) {
    fun at(x: Double): Float {
        val i = points.indexOfLast { it.first <= x }
        if (i < 0) return points.first().second
        val (a, from) = points[i]
        val (b, to) = points.getOrNull(i + 1) ?: return from
        if (b <= a) return to
        val t = (x - a) / (b - a) * (PI / 2)
        return if (to > from) from + (to - from) * sin(t).toFloat() else to + (from - to) * cos(t).toFloat()
    }
}

/**
 * Where a song's voice is heard in a mix: its level in [level], evenly spaced over the whole of it. Singers breathe, and
 * that's where a DJ cuts: [pauseNear] finds the breath.
 */
class VoiceLine(private val level: FloatArray) {
    private val loud = level.sorted().let { if (it.isEmpty()) 0f else it[(it.size * 9 / 10).coerceAtMost(it.size - 1)] }

    /** The pause nearest [x], at most [within] off ([early]: only before it); null when it sings all through (or not at all, so it's no matter). */
    fun pauseNear(x: Double, within: Double, early: Boolean = false): Double? {
        if (loud < SILENT) return null
        fun pause(i: Int) = i in 0 until level.size - 1 && level[i] < loud * BREATH && level[i + 1] < loud * BREATH
        val at = (x * level.size).toInt()
        if (pause(at)) return x
        for (d in 1..(within * level.size).toInt()) for (i in intArrayOf(at - d, at + d)) if (!(early && i > at) && pause(i)) return i.toDouble() / level.size
        return null
    }

    private companion object { const val SILENT = 0.004f; const val BREATH = 0.16f }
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

    private class Edge(val next: Boolean, val i: Int, val rises: Boolean, val from: Double, val to: Double)

    /**
     * The same mix with its voices cut where the singers breathe ([ending], [following]: null where that's not known) rather
     * than on a count: a word is never cut in two. Each place a voice comes or goes at moves to the nearest pause, at most
     * [WAIT] of the [beats] off; a voice that answers the other moves along with it. [early]: only ever sooner (the songs' keys
     * clash, and the next one's tune waits for the voice to be gone).
     */
    fun sung(ending: VoiceLine?, following: VoiceLine?, beats: Int, early: Boolean = false): DjRecipe {
        fun edges(f: Fader, next: Boolean) = f.points.toList().zipWithNext().mapIndexedNotNull { i, (p, q) ->
            // What comes in on the drop itself stays there.
            if (p.second == q.second || q.first - p.first <= CUT + 1e-9 && q.first >= 1 - 1e-9) null else Edge(next, i, q.second > p.second, p.first, q.first)
        }
        val v = Layer.VOCALS.ordinal
        val all = (edges(this.ending[v], false) + edges(next[v], true)).sortedBy { it.from }
        // One voice going as the other comes is one change, made in the pause of the one that goes.
        val groups = ArrayList<MutableList<Edge>>()
        for (e in all) { val g = groups.lastOrNull(); if (g != null && g.size == 1 && g[0].next != e.next && abs(g[0].from - e.from) < 0.04) g += e else groups += mutableListOf(e) }
        val points = listOf(this.ending[v].points.toMutableList(), next[v].points.toMutableList())
        val echoes = echo.points.toMutableList()
        var least = 0.0
        for ((k, g) in groups.withIndex()) {
            val lead = g.firstOrNull { !it.rises } ?: g[0]
            val most = (groups.getOrNull(k + 1)?.minOf { it.from } ?: 1.0)
            // Where the two answer each other a turn may be longer or shorter, never lost: at most half the way to the next.
            val within = minOf(WAIT / beats, if (most < 1) (most - lead.from) / 2 else 1.0)
            val by = (if (lead.next) following else ending)?.pauseNear(lead.from, within, early && !lead.next)?.minus(lead.from)
            if (by == null) { least = g.maxOf { it.to }; continue }
            for (e in g) {
                // In a pause there's nothing to fade: half a beat is enough.
                val long = minOf(e.to - e.from, 0.5 / beats)
                val from = (e.from + by).coerceIn(least, maxOf(least, most - long)).coerceAtMost(1 - long)
                val p = points[if (e.next) 1 else 0]
                p[e.i] = from to p[e.i].second; p[e.i + 1] = (from + long) to p[e.i + 1].second
                // The echo is of the last words: it goes where they go.
                if (!e.next && !e.rises) for (i in echoes.indices) if (echo.points[i].first in e.from - 0.13..e.to + 0.01) echoes[i] = (echo.points[i].first + from - e.from).coerceIn(0.0, 1.0) to echoes[i].second
            }
            least = g.maxOf { e -> points[if (e.next) 1 else 0][e.i + 1].first }
        }
        fun List<Fader>.with(f: List<Pair<Double, Float>>) = mapIndexed { i, old -> if (i == v) Fader(*f.toTypedArray()) else old }
        // The echo may have been moved over itself.
        for (i in 1 until echoes.size) if (echoes[i].first < echoes[i - 1].first) echoes[i] = echoes[i - 1].first to echoes[i].second
        return DjRecipe(this.ending.with(points[0]), next.with(points[1]), Fader(*echoes.toTypedArray()), cues)
    }

    companion object {
        /** How many beats a voice's coming or going may wait for a pause, or go ahead to one. */
        private const val WAIT = 4.0

        /** The fewest beats a mood's way still makes sense in: under these its rolls, scratches and answers last half a beat. */
        fun least(mood: DjPersonality): Int = when (mood) { SMOOTH, PARTY, RETRO -> 16; CHILL -> 24; DESI -> 32 }

        /** How many beats a mood takes over it. */
        fun beats(mood: DjPersonality): Int = when (mood) { SMOOTH -> 32; PARTY -> 16; RETRO -> 16; DESI -> 32; CHILL -> 48 }

        private const val CUT = 0.004
        private fun out(from: Double, to: Double) = Fader(from to 1f, to to 0f)
        private fun into(from: Double, to: Double) = Fader(from to 0f, to to 1f)
        private fun deck(vararg f: Pair<Layer, Fader>) = f.toMap().let { m -> Layer.entries.map(m::getValue) }

        /**
         * [clash]: the songs' keys don't agree (or aren't known), so nothing of the one that has a pitch (voice, tune, bass) is
         * heard over anything of the other that has: a voice over another song's bass is as sour as two tunes. They meet on
         * the drums, which have none.
         */
        fun of(mood: DjPersonality, clash: Boolean): DjRecipe = if (clash) clashing(mood) else when (mood) {
            SMOOTH -> DjRecipe(
                deck(RHYTHM to out(.25, .5), MUSIC to out(.4375, .5), MELODY to out(.5, .75), VOCALS to out(.75, .8125)),
                deck(RHYTHM to Fader(0.0 to 0f, .25 to .75f, .5 to 1f), MUSIC to into(.4375, .5), MELODY to into(.5, .75), VOCALS to into(.875, 1.0)),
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
                deck(RHYTHM to into(.5, .5 + CUT), MUSIC to into(.5, .5 + CUT), MELODY to into(.75, .75 + CUT), VOCALS to into(1 - CUT, 1.0)),
                Fader(.6875 to 0f, .75 to .6f, .8125 to 0f), listOf(Cue(DjSound.SCRATCH, .4375, .5, .34f), Cue(DjSound.SCRATCH, .9375, 1.0, .34f)),
            )
            DESI -> DjRecipe(
                deck(
                    RHYTHM to Fader(.25 to 1f, .5 to .55f, .75 to .55f, .8125 to 0f), MUSIC to out(.25, .28125), MELODY to out(.25, .5),
                    // Call …
                    VOCALS to Fader(.5 to 1f, .515625 to 0f, .609375 to 0f, .625 to 1f, .75 to 1f, .765625 to 0f),
                ),
                deck(
                    RHYTHM to Fader(0.0 to 0f, .0625 to .8f, .5 to 1f), MUSIC to into(.25, .28125), MELODY to into(.5, .75),
                    // … and answer.
                    VOCALS to Fader(.484375 to 0f, .5 to 1f, .609375 to 1f, .625 to 0f, .734375 to 0f, .75 to 1f),
                ),
                Fader(.46875 to 0f, .5 to .45f, .515625 to 0f, .71875 to 0f, .75 to .45f, .765625 to 0f),
                listOf(Cue(DjSound.DHOL, .125, .9375, .32f), Cue(DjSound.IMPACT, 1.0, 1.0, .30f)),
            )
            CHILL -> DjRecipe(
                deck(RHYTHM to out(.0, .25), MUSIC to out(.3125, .5625), MELODY to out(.5, .8125), VOCALS to out(.4375, .625)),
                deck(RHYTHM to into(.8125, 1.0), MUSIC to into(.4375, .6875), MELODY to Fader(.25 to 0f, .5 to .7f, .875 to 1f), VOCALS to into(.75, .9375)),
                Fader(.375 to 0f, .5 to .5f, .625 to 0f), listOf(Cue(DjSound.SWELL, .3125, .8125, .07f)),
            )
        }

        /** [of] where the keys clash: all that has a pitch in the ending song is over before any of the next one's begins. */
        private fun clashing(mood: DjPersonality): DjRecipe = when (mood) {
            SMOOTH -> DjRecipe(
                deck(RHYTHM to out(.375, .625), MUSIC to out(.4375, .5), MELODY to out(.25, .5), VOCALS to out(.4375, .5)),
                deck(RHYTHM to Fader(0.0 to 0f, .25 to .75f, .5 to 1f), MUSIC to into(.5, .5625), MELODY to into(.5625, .75), VOCALS to into(.75, .875)),
                Fader(.375 to 0f, .4375 to .55f, .5 to 0f), listOf(Cue(DjSound.SWELL, .375, .625, .10f)),
            )
            // The old voice over the new drums alone, and everything else on the drop.
            PARTY -> DjRecipe(
                deck(RHYTHM to out(.5, .5 + CUT), MUSIC to out(.5, .5 + CUT), MELODY to out(.25, .5), VOCALS to out(.875, .875 + CUT)),
                deck(
                    RHYTHM to Fader(0.0 to 0f, .0625 to .7f, .5 to 1f, .9375 to 1f, .9375 + CUT to 0f, 1 - CUT to 0f, 1.0 to 1f),
                    MUSIC to into(1 - CUT, 1.0), MELODY to into(1 - CUT, 1.0), VOCALS to into(1 - CUT, 1.0),
                ),
                Fader(.75 to 0f, .8125 to .7f, .875 to 0f),
                listOf(Cue(DjSound.RISER, .5, 1.0, .30f), Cue(DjSound.ROLL, .75, .9375, .28f), Cue(DjSound.IMPACT, 1.0, 1.0, .55f)),
            )
            RETRO -> DjRecipe(
                deck(RHYTHM to out(.5, .5 + CUT), MUSIC to out(.5, .5 + CUT), MELODY to out(.5, .5 + CUT), VOCALS to out(.6875, .75)),
                deck(RHYTHM to into(.5, .5 + CUT), MUSIC to into(.75, .75 + CUT), MELODY to into(.8125, .875), VOCALS to into(1 - CUT, 1.0)),
                Fader(.625 to 0f, .6875 to .5f, .75 to 0f), listOf(Cue(DjSound.SCRATCH, .4375, .5, .34f), Cue(DjSound.SCRATCH, .9375, 1.0, .34f)),
            )
            // No answering each other in two keys: the dhol carries it from the one to the other.
            DESI -> DjRecipe(
                deck(RHYTHM to Fader(.25 to 1f, .5 to .55f, .625 to .55f, .75 to 0f), MUSIC to out(.4375, .5), MELODY to out(.25, .4375), VOCALS to out(.4375, .5)),
                deck(RHYTHM to Fader(0.0 to 0f, .0625 to .8f, .5 to 1f), MUSIC to into(.5625, .59375), MELODY to into(.625, .8125), VOCALS to into(.75, .8125)),
                Fader(.375 to 0f, .4375 to .45f, .5 to 0f), listOf(Cue(DjSound.DHOL, .125, .9375, .32f), Cue(DjSound.IMPACT, 1.0, 1.0, .30f)),
            )
            CHILL -> DjRecipe(
                deck(RHYTHM to out(.0, .25), MUSIC to out(.3125, .5), MELODY to out(.3125, .5), VOCALS to out(.375, .46875)),
                deck(RHYTHM to into(.8125, 1.0), MUSIC to into(.5, .6875), MELODY to into(.5, .75), VOCALS to into(.75, .9375)),
                Fader(.3125 to 0f, .40625 to .5f, .46875 to 0f), listOf(Cue(DjSound.SWELL, .3125, .8125, .07f)),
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
