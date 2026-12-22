package com.aurix.studio.playback.stem

import android.os.Process
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min

/**
 * A bounded single-producer/single-consumer PCM deck.
 *
 * [StemSource.read] runs only on the producer thread (it may read files); [read] never blocks and
 * never allocates. The consumer always advances by the requested number of frames. If production
 * falls behind, the missing output is silence and the producer skips forward to the new playhead
 * rather than replaying stale audio.
 *
 * Mix and vocal data stay separate in the ring so a later output processor can apply independent
 * gains without reopening or decoding the source. Capacity is fixed at construction.
 */
class PcmDeckBuffer(
    source: StemSource,
    outputRate: Int = source.rate,
    capacityFrames: Int = outputRate * DEFAULT_BUFFER_SECONDS,
    private val chunkFrames: Int = DEFAULT_CHUNK_FRAMES,
    startFrame: Long = 0L,
) : AutoCloseable {
    private val source: StemSource = if (outputRate == source.rate) source else ResampledStemSource(source, outputRate)
    private val capacity = capacityFrames.also {
        require(chunkFrames > 0) { "chunkFrames must be positive" }
        require(it >= chunkFrames * 2) { "capacityFrames must hold at least two producer chunks" }
    }
    private val mixRing = FloatArray(capacity * CHANNELS)
    private val vocalRing = FloatArray(capacity * CHANNELS)
    private val mixChunk = FloatArray(chunkFrames * CHANNELS)
    private val vocalChunk = FloatArray(chunkFrames * CHANNELS)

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
    /** Total frames requested while not yet available. */
    val underflowFrames: Long get() = underflows.get()

    /** Frames currently buffered (never greater than [capacityFrames]). */
    val bufferedFrames: Int get() = (writeFrame - readFrame).coerceIn(0L, capacity.toLong()).toInt()

    /** True once the known source end has been produced and the ring has drained. */
    val isEnded: Boolean get() = source.totalFrames?.let { writeFrame >= it && readFrame >= it } == true

    val capacityFrames: Int get() = capacity
    val sampleRate: Int get() = source.rate

    private val producer = Thread({ produce() }, "AurixStemDeck").apply {
        isDaemon = true
        start()
    }

    /**
     * Non-blocking stereo read. Both outputs are zero-filled before available frames are copied.
     * Returns the number of frames copied from the ring (less than requested on underrun).
     */
    fun read(frameCount: Int, mixOut: FloatArray, vocalsOut: FloatArray): Int {
        require(frameCount >= 0)
        require(frameCount <= capacity) { "A read cannot exceed the ring capacity" }
        val samples = frameCount * CHANNELS
        require(mixOut.size >= samples && vocalsOut.size >= samples)
        java.util.Arrays.fill(mixOut, 0, samples, 0f)
        java.util.Arrays.fill(vocalsOut, 0, samples, 0f)
        if (frameCount == 0 || closed) return 0

        val version = generation
        if (version and 1L != 0L) return 0
        val start = readFrame
        val available = (writeFrame - start).coerceAtLeast(0L).coerceAtMost(frameCount.toLong()).toInt()
        copyOut(mixRing, mixOut, start, available)
        copyOut(vocalRing, vocalsOut, start, available)

        // A seek came in between: what was copied is from the old place, and the new playhead stays where it was put.
        if (version != generation || !playhead.compareAndSet(start, start + frameCount)) {
            java.util.Arrays.fill(mixOut, 0, samples, 0f)
            java.util.Arrays.fill(vocalsOut, 0, samples, 0f)
            return 0
        }
        if (available < frameCount) underflows.addAndGet((frameCount - available).toLong())
        return available
    }

    private fun copyOut(ring: FloatArray, out: FloatArray, startFrame: Long, frames: Int) {
        if (frames == 0) return
        val firstFrame = (startFrame % capacity).toInt()
        val first = min(frames, capacity - firstFrame)
        System.arraycopy(ring, firstFrame * CHANNELS, out, 0, first * CHANNELS)
        val rest = frames - first
        if (rest > 0) System.arraycopy(ring, 0, out, first * CHANNELS, rest * CHANNELS)
    }

    private fun produce() {
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) }
        try {
            while (!closed && !Thread.currentThread().isInterrupted) {
                val version: Long
                val write: Long
                val room: Int
                // Both playheads at one moment: never one from before a seek and one from after it.
                synchronized(publishLock) {
                    val read = readFrame
                    // Consumer underrun: discard source time that can no longer be heard.
                    if (writeFrame < read) writeFrame = read
                    version = generation
                    write = writeFrame
                    room = capacity - (write - read).toInt()
                }
                if (room <= 0) {
                    Thread.sleep(IDLE_SLEEP_MS)
                    continue
                }
                val end = source.totalFrames
                if (end != null && write >= end) {
                    Thread.sleep(IDLE_SLEEP_MS)
                    continue
                }
                val count = min(chunkFrames, room).let { n ->
                    if (end == null) n else min(n.toLong(), end - write).toInt()
                }
                if (count <= 0) {
                    Thread.sleep(IDLE_SLEEP_MS)
                    continue
                }
                source.read(write, count, mixChunk, vocalChunk)
                if (closed) break
                synchronized(publishLock) {
                    // A seek may have happened while the source was reading. Discard that stale chunk.
                    if (version == generation && write == writeFrame) {
                        copyIn(mixRing, mixChunk, write, count)
                        copyIn(vocalRing, vocalChunk, write, count)
                        // Publish only after both stem planes have been copied.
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
            (source as? AutoCloseable)?.let { runCatching { it.close() } }
        }
    }

    private fun copyIn(ring: FloatArray, input: FloatArray, startFrame: Long, frames: Int) {
        val firstFrame = (startFrame % capacity).toInt()
        val first = min(frames, capacity - firstFrame)
        System.arraycopy(input, 0, ring, firstFrame * CHANNELS, first * CHANNELS)
        val rest = frames - first
        if (rest > 0) System.arraycopy(input, first * CHANNELS, ring, 0, rest * CHANNELS)
    }

    /**
     * Repositions this deck to an absolute source frame. Safe from any thread: any chunk
     * currently being read by the producer is discarded before it can be published, and a [read] under way gives silence.
     */
    fun seekTo(frame: Long) {
        require(frame >= 0L)
        synchronized(publishLock) {
            generation++
            playhead.set(frame)
            writeFrame = frame
            generation++
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        producer.interrupt()
        if (Thread.currentThread() !== producer) {
            runCatching { producer.join(CLOSE_JOIN_MS) }
        }
    }

    companion object {
        private const val CHANNELS = 2
        private const val DEFAULT_BUFFER_SECONDS = 3
        private const val DEFAULT_CHUNK_FRAMES = 1024
        private const val IDLE_SLEEP_MS = 2L
        private const val CLOSE_JOIN_MS = 250L
    }
}
