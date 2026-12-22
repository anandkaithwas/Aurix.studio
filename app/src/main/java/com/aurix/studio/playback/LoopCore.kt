package com.aurix.studio.playback

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicReference

/**
 * Beat Loop's arithmetic: a stretch of the song's sound, kept as it passes the first time and then given out again and
 * again in place of the song's next sound, which waits. It never seeks, so there's no gap where it starts over and
 * nothing to drift: every time round is exactly as many frames as the one before. The join is faded over [FADE_FRAMES]
 * from what leads up to the loop's start, as if the song had run on into it.
 *
 * Frames are the song's own, counted from its start. Set from any thread ([set], [clear]); fed on the playback thread.
 * What it gave out on top of the song is [extra] frames, so the player's place can be put right ([LoopProcessor]).
 */
class LoopCore {
    /** From [from] up to [to] (song frames) of the song the player knows by [song]. */
    data class Range(val from: Long, val to: Long, val song: Any? = null)
    private class Ask(val range: Range?)

    private val asked = AtomicReference<Ask?>(null)
    private var range: Range? = null
    /** Waiting for the time round under way to end. */
    private var next: Ask? = null

    private var frameBytes = 4
    private var channels = 2
    private var float = false

    private var rec = ByteArray(0)
    private var recFrames = 0
    /** Where in [rec] the next frame given again is; -1 while the song itself passes. */
    private var play = -1
    private val lead = ByteArray(FADE_FRAMES * 8 * 8)
    private var leadFrames = 0

    /** Frames given out again so far, on top of the song's. */
    @Volatile var extra = 0L
        private set
    /** Going round now: what comes in waits. */
    val repeating: Boolean get() = play >= 0
    /** The loop couldn't be kept (the player went elsewhere, or there's no memory for it). Reset by the one who reads it. */
    @Volatile var lost: Range? = null

    /** Every frame given out since the last [flush]. */
    var given = 0L
        private set
    /** Where, in frames given, a place in the song began ([song] -1: the song goes on as it would). */
    private class Mark(val at: Long, val song: Long)
    private val marks = ArrayDeque<Mark>()

    fun set(r: Range) { lost = null; asked.set(Ask(r)) }
    /** Lets the song go on once this time round is over. */
    fun clear() = asked.set(Ask(null))
    /** Whether anything is set or still going round. */
    val busy: Boolean get() = asked.get()?.range != null || range != null || play >= 0

    fun configure(channels: Int, float: Boolean) { this.channels = channels; this.float = float; frameBytes = channels * if (float) 4 else 2 }

    /** The player went elsewhere in the song, or to another: what was kept is of no use. The loop stays set. */
    fun flush() {
        rec = ByteArray(0); recFrames = 0; play = -1; leadFrames = 0; extra = 0; given = 0
        next?.let { range = it.range; next = null }
        synchronized(marks) { marks.clear() }
    }

    /**
     * Takes what it can of [input] (none while [repeating]) and gives sound into what [out] makes for a number of bytes.
     * [at]: the song frame [input] starts on, in the song [song]. Returns how many frames it gave again.
     */
    fun process(input: ByteBuffer, at: Long, song: Any?, out: (Int) -> ByteBuffer): Int {
        take()
        if (play >= 0) {
            val n = again(out)
            if (play >= 0 || n > 0) return n
        }
        val frames = input.remaining() / frameBytes
        if (frames == 0) return 0
        val r = range
        if (r == null) { pass(input, frames, out); return 0 }
        val want = at - r.from
        when {
            r.song != song -> lose()
            want < 0 -> { pass(input, minOf(frames.toLong(), -want).toInt(), out); return 0 }
            want == recFrames.toLong() -> { record(input, frames, r, out); return 0 }
            else -> lose()
        }
        pass(input, frames, out)
        return 0
    }

    /**
     * [bytes] of the song go by without it (live decks are heard instead): a loop ends at once, for what it kept would be
     * from long ago once it's asked again. What it gave again until now stays counted in [extra].
     */
    fun passBy(bytes: Int) {
        val ask = asked.getAndSet(null) ?: next
        val had = if (ask != null) ask.range else range
        if (play >= 0) { play = -1; mark(-1) }
        range = null; next = null
        if (rec.isNotEmpty()) rec = ByteArray(0)
        recFrames = 0; leadFrames = 0
        given += bytes / frameBytes
        if (had != null) lost = had
    }

    private fun lose() { lost = range; range = null; rec = ByteArray(0); recFrames = 0 }

    /** Takes up what was asked: at once where nothing is heard of it, else when this time round ends ([again]). */
    private fun take() {
        val ask = asked.getAndSet(null) ?: return
        val now = range
        val to = ask.range
        when {
            // Only its end moved: it's kept to from here on.
            now != null && to != null && to.from == now.from && to.song == now.song -> range = to
            play >= 0 -> next = ask
            else -> { range = to; rec = ByteArray(0); recFrames = 0 }
        }
    }

    private fun emit(out: (Int) -> ByteBuffer, frames: Int): ByteBuffer { given += frames; return out(frames * frameBytes) }

    private fun pass(input: ByteBuffer, frames: Int, out: (Int) -> ByteBuffer) {
        val o = emit(out, frames)
        // What leads up to a loop still to come, for its join.
        if (range != null) {
            val n = minOf(frames, FADE_FRAMES)
            val keep = minOf(leadFrames, FADE_FRAMES - n)
            if (keep > 0) lead.copyInto(lead, 0, (leadFrames - keep) * frameBytes, leadFrames * frameBytes)
            input.duplicate().apply { position(input.position() + (frames - n) * frameBytes) }.get(lead, keep * frameBytes, n * frameBytes)
            leadFrames = keep + n
        }
        val limit = input.limit()
        input.limit(input.position() + frames * frameBytes)
        o.put(input); input.limit(limit)
        o.flip()
    }

    private fun record(input: ByteBuffer, frames: Int, r: Range, out: (Int) -> ByteBuffer) {
        val length = (r.to - r.from).toInt()
        // Shortened below what's kept already: the rest is let pass, and it goes round from the next look.
        val n = minOf(frames, length - recFrames)
        if (n <= 0) { if (recFrames > 0) start(r); return }
        if (rec.size < length * frameBytes) {
            rec = try { rec.copyOf(length * frameBytes) } catch (e: OutOfMemoryError) { lose(); pass(input, frames, out); return }
        }
        input.get(rec, recFrames * frameBytes, n * frameBytes)
        val o = emit(out, n)
        o.put(rec, recFrames * frameBytes, n * frameBytes)
        o.flip()
        join(o, recFrames, n, length)
        recFrames += n
        if (recFrames == length) start(r)
    }

    private fun start(r: Range) { play = 0; mark(r.from) }
    private fun mark(song: Long) = synchronized(marks) { marks += Mark(given, song); while (marks.size > 64) marks.removeFirst() }

    private fun again(out: (Int) -> ByteBuffer): Int {
        val r = range ?: return 0.also { play = -1 }
        val ending = next != null
        val length = (r.to - r.from).toInt()
        // Let go of: on through all that's kept, to where the song waits. Made longer: to there too, and then kept further.
        val until = if (ending || length > recFrames) recFrames else length
        if (play >= until) return turn(r, ending, length)
        val n = minOf(CHUNK, until - play)
        val o = emit(out, n)
        o.put(rec, play * frameBytes, n * frameBytes)
        o.flip()
        if (!ending && until == length) join(o, play, n, length)
        play += n
        extra += n
        if (play >= until) turn(r, ending, length)
        return n
    }

    /** The end of a time round. */
    private fun turn(r: Range, ending: Boolean, length: Int): Int {
        when {
            ending -> {
                play = -1; mark(-1)
                range = next?.range; next = null
                rec = ByteArray(0); recFrames = 0; leadFrames = 0
            }
            length > recFrames -> play = -1
            else -> { play = 0; mark(r.from) }
        }
        return 0
    }

    /** Fades the loop's last frames in [o] (kept frames [first] on, [n] of them) into what led up to its start. */
    private fun join(o: ByteBuffer, first: Int, n: Int, length: Int) {
        val fade = minOf(leadFrames, length / 2)
        if (fade == 0 || first + n <= length - fade) return
        o.order(ByteOrder.nativeOrder())
        val l = ByteBuffer.wrap(lead).order(ByteOrder.nativeOrder())
        for (i in maxOf(0, length - fade - first) until n) {
            val k = first + i - (length - fade)
            val w = (k + 1f) / (fade + 1)
            for (c in 0 until channels) {
                val to = ((leadFrames - fade + k) * channels + c)
                if (float) { val p = (i * channels + c) * 4; o.putFloat(p, o.getFloat(p) * (1 - w) + l.getFloat(to * 4) * w) }
                else { val p = (i * channels + c) * 2; o.putShort(p, Math.round(o.getShort(p) * (1 - w) + l.getShort(to * 2) * w).toShort()) }
            }
        }
    }

    /** The song frame heard when [frame] frames given have been heard, or null where the song just plays on. */
    fun heard(frame: Long): Long? = synchronized(marks) {
        val m = marks.lastOrNull { it.at <= frame } ?: return null
        if (m.song < 0) null else m.song + (frame - m.at)
    }

    companion object {
        /** About 6 ms: no click, and too short to soften a drum. */
        const val FADE_FRAMES = 256
        private const val CHUNK = 2048
    }
}
