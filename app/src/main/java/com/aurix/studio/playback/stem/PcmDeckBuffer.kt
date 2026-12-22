package com.aurix.studio.playback.stem

import android.os.Process
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min

/**
 * One of the AI DJ's decks: a song's [Layer]s, read ahead into memory by a thread of its own so the player's audio
 * thread never waits on a file.
 *
 * [LayerSource.read] runs only on that thread; [read] never blocks and never allocates. The player always gets as many
 * frames as it asks for: where the reading fell behind, the rest is silence, and it goes on from where the player is by
 * then, so the two decks can't drift apart.
 */
class PcmDeckBuffer(
    private val source: LayerSource,
    capacityFrames: Int = source.rate * DEFAULT_BUFFER_SECONDS,
    private val chunkFrames: Int = DEFAULT_CHUNK_FRAMES,
    startFrame: Long = 0L,
) : AutoCloseable {
    private val capacity = capacityFrames.also {
        require(chunkFrames > 0) { "chunkFrames must be positive" }
        require(it >= chunkFrames * 2) { "capacityFrames must hold at least two producer chunks" }
    }
    private val ring = FloatArray(capacity * WIDTH)
    private val chunk = FloatArray(chunkFrames * WIDTH)

    private val publishLock = Any()
    /** Counts seeks: odd while one is being made, so [read] can tell that both playheads belong together. */
    @Volatile private var generation = 0L
    private val playhead = AtomicLong(startFrame.also { require(it >= 0L) })
    private val readFrame: Long get() = playhead.get()
    @Volatile private var writeFrame = startFrame
    @Volatile private var closed = false
    @Volatile var failure: Throwable? = null
        private set

    private val underflows = AtomicLong()
    /** Frames asked for before they had been read (past the end of the source, there are none to wait for). */
    val underflowFrames: Long get() = underflows.get()
    val bufferedFrames: Int get() = (writeFrame - readFrame).coerceIn(0L, capacity.toLong()).toInt()
    /** As much is read ahead as fits, or all there is. */
    val full: Boolean get() = bufferedFrames >= capacity - chunkFrames || writeFrame >= source.totalFrames
    val isEnded: Boolean get() = writeFrame >= source.totalFrames && readFrame >= source.totalFrames
    val capacityFrames: Int get() = capacity
    val sampleRate: Int get() = source.rate

    private val producer = Thread({ produce() }, "AurixDeck").apply {
        isDaemon = true
        start()
    }

    /** The next [frameCount] frames into [out], silent where there are none. Returns how many were there. */
    fun read(frameCount: Int, out: FloatArray): Int {
        require(frameCount in 0..capacity) { "A read cannot exceed the ring capacity" }
        val samples = frameCount * WIDTH
        require(out.size >= samples)
        java.util.Arrays.fill(out, 0, samples, 0f)
        if (frameCount == 0 || closed) return 0

        val version = generation
        if (version and 1L != 0L) return 0
        val start = readFrame
        val available = (writeFrame - start).coerceIn(0L, frameCount.toLong()).toInt()
        if (available > 0) {
            val firstFrame = (start % capacity).toInt()
            val first = min(available, capacity - firstFrame)
            System.arraycopy(ring, firstFrame * WIDTH, out, 0, first * WIDTH)
            if (available > first) System.arraycopy(ring, 0, out, first * WIDTH, (available - first) * WIDTH)
        }
        // A seek came in between: what was copied is from the old place, and the new playhead stays where it was put.
        if (version != generation || !playhead.compareAndSet(start, start + frameCount)) {
            java.util.Arrays.fill(out, 0, samples, 0f)
            return 0
        }
        val missing = min(source.totalFrames - start, frameCount.toLong()) - available
        if (missing > 0) underflows.addAndGet(missing)
        return available
    }

    private fun produce() {
        // It feeds what's being heard: above the work of getting later songs ready.
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO) }
        try {
            while (!closed && !Thread.currentThread().isInterrupted) {
                val version: Long
                val write: Long
                val room: Int
                // Both playheads at one moment: never one from before a seek and one from after it.
                synchronized(publishLock) {
                    val read = readFrame
                    // The player got ahead: what it's past can no longer be heard.
                    if (writeFrame < read) writeFrame = read
                    version = generation
                    write = writeFrame
                    room = capacity - (write - read).toInt()
                }
                val count = min(min(chunkFrames, room).toLong(), source.totalFrames - write).toInt()
                if (count <= 0) {
                    Thread.sleep(IDLE_SLEEP_MS)
                    continue
                }
                source.read(write, count, chunk)
                if (closed) break
                synchronized(publishLock) {
                    // A seek may have happened while the source was reading. Discard that stale chunk.
                    if (version == generation && write == writeFrame) {
                        val firstFrame = (write % capacity).toInt()
                        val first = min(count, capacity - firstFrame)
                        System.arraycopy(chunk, 0, ring, firstFrame * WIDTH, first * WIDTH)
                        if (count > first) System.arraycopy(chunk, first * WIDTH, ring, 0, (count - first) * WIDTH)
                        writeFrame = write + count
                    }
                }
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        } catch (t: Throwable) {
            // Closing interrupts a file read under way, which throws: that's no failure.
            if (!closed) failure = t
        } finally {
            runCatching { source.close() }
        }
    }

    /** On from [frame] of the source. Safe from any thread; a [read] under way gives silence. */
    fun seekTo(frame: Long) {
        require(frame >= 0L)
        synchronized(publishLock) {
            generation++
            playhead.set(frame)
            writeFrame = frame
            generation++
        }
    }

    /** Lets go of the file; doesn't wait for the thread, so it can be called from the main one. */
    override fun close() {
        if (closed) return
        closed = true
        producer.interrupt()
    }

    companion object {
        private val WIDTH = Layer.WIDTH
        private const val DEFAULT_BUFFER_SECONDS = 2
        private const val DEFAULT_CHUNK_FRAMES = 2048
        private const val IDLE_SLEEP_MS = 5L
    }
}
