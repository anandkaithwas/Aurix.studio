package com.aurix.studio.playback.mashup

import kotlin.math.roundToLong

/** How often the picture changes: every four bars, two, or one. */
enum class VideoPace(val bars: Int) { CALM(4), STEADY(2), FAST(1) }

/** A picture on screen from [fromUs] for [lengthUs]: [clip]'s number, from [inClipUs] on when it's a video. */
data class Shot(val clip: Int, val fromUs: Long, val lengthUs: Long, val inClipUs: Long)

/** Cuts pictures to a mashup's bars. Every time is a whole number of frames, so a long video never slides off the beat. */
object VideoCuts {
    const val FPS = 30

    fun frameUs(frame: Long): Long = frame * 1_000_000 / FPS

    /**
     * The shots for a mashup with bars at [bars] (s, the end last) whose parts begin at [parts] (s): a new picture every
     * [pace] bars and at every new part. [clips] are the lengths of what was chosen, in µs; a photo's is 0. A video goes on
     * from where it was left each time it comes round, and one that's too short is followed by the next.
     */
    fun plan(bars: List<Double>, parts: List<Double>, clips: List<Long>, pace: VideoPace): List<Shot> {
        if (clips.isEmpty() || bars.size < 2) return emptyList()
        fun frame(sec: Double) = (sec * FPS).roundToLong()
        val starts = parts.map(::frame).toSet()
        val cuts = ArrayList<Long>()
        var since = 0
        bars.dropLast(1).forEach { b ->
            val f = frame(b)
            if (cuts.isEmpty() || f in starts || since == pace.bars) { cuts += f; since = 0 }
            since++
        }
        cuts += frame(bars.last())
        val left = LongArray(clips.size)
        val out = ArrayList<Shot>()
        var clip = 0
        for (i in 0 until cuts.size - 1) {
            var at = cuts[i]
            val end = cuts[i + 1]
            while (at < end) {
                val k = clip++ % clips.size
                val whole = clips[k] * FPS / 1_000_000
                var take = end - at
                if (clips[k] > 0) {
                    // Too short to show at all (under half a second): as if it weren't there, unless nothing else is.
                    if (whole < FPS / 2) { if (clips.any { it == 0L || it * FPS / 1_000_000 >= FPS / 2 }) continue else return emptyList() }
                    if (left[k] + minOf(take, whole) > whole) left[k] = 0
                    take = minOf(take, whole)
                    // No sliver of a picture at the end of a shot: this one gives up a little instead.
                    if (end - at - take in 1 until FPS / 2 && take > FPS) take -= FPS / 2
                }
                out += Shot(k, frameUs(at), frameUs(at + take) - frameUs(at), frameUs(left[k]))
                if (clips[k] > 0) left[k] += take
                at += take
            }
        }
        return out
    }
}
