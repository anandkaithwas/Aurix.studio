package com.aurix.studio.playback.stem

import com.aurix.studio.playback.sing.StemStore
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Reads a decoded stereo 16-bit PCM song file and its aligned vocals from Sing's persistent stem store.
 *
 * The source is seekable and may perform file I/O. Use it behind [PcmDeckBuffer], never directly
 * from the Media3 audio callback. The file format is the same little-endian stereo PCM written by
 * MashupMaker.decode.
 */
class PcmFileStemSource(
    file: File,
    override val rate: Int,
    private val vocals: StemStore.Reader,
) : StemSource, AutoCloseable {
    private val channel = RandomAccessFile(file, "r").channel
    override val totalFrames: Long = channel.size() / StemStore.BYTES_PER_FRAME
    private var bytes = ByteBuffer.allocate(0).order(ByteOrder.LITTLE_ENDIAN)

    init { require(rate > 0) }

    override fun read(start: Long, frames: Int, mix: FloatArray, voice: FloatArray) {
        require(frames >= 0 && mix.size >= frames * 2 && voice.size >= frames * 2)
        java.util.Arrays.fill(mix, 0, frames * 2, 0f)
        vocals.read(start, frames, voice)
        val from = maxOf(0L, start)
        val to = minOf(totalFrames, start + frames)
        if (to <= from) return
        val count = (to - from).toInt()
        val need = count * StemStore.BYTES_PER_FRAME.toInt()
        if (bytes.capacity() < need) bytes = ByteBuffer.allocate(need).order(ByteOrder.LITTLE_ENDIAN)
        bytes.clear()
        bytes.limit(need)
        var position = from * StemStore.BYTES_PER_FRAME
        while (bytes.hasRemaining()) {
            val n = channel.read(bytes, position)
            if (n <= 0) break
            position += n
        }
        bytes.flip()
        var out = ((from - start) * 2).toInt()
        while (bytes.remaining() >= 2 && out < frames * 2) mix[out++] = bytes.short / 32768f
    }

    override fun close() {
        runCatching { channel.close() }
        runCatching { vocals.close() }
    }
}
