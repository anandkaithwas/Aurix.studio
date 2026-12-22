package com.aurix.studio.playback.stem

import android.content.Context
import android.net.Uri
import com.aurix.studio.playback.sing.PcmDecoder
import com.aurix.studio.playback.sing.StemStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** A prepared deck and its backing PCM cache file; close it when detached from the mixer. */
class LiveStemDeck internal constructor(
    val buffer: PcmDeckBuffer,
    private val pcmFile: File,
) : AutoCloseable {
    override fun close() {
        buffer.close()
        pcmFile.delete()
    }
}

/**
 * Builds a live deck from the same decoded song and vocals Sing has already separated.
 *
 * Decoding and PCM file creation run on Dispatchers.IO. The resulting file is seekable, the stem
 * reader remains owned by the deck source, and PcmDeckBuffer performs subsequent reads ahead of
 * the audio callback. [outputRate] must come from PlaybackServices.liveStemSampleRate().
 */
object LiveStemDeckFactory {
    suspend fun create(
        context: Context,
        uri: Uri,
        vocals: StemStore.Reader,
        outputRate: Int,
        pcmCacheFile: File,
        capacitySeconds: Int = 3,
        chunkFrames: Int = 1024,
    ): LiveStemDeck = withContext(Dispatchers.IO) {
        require(outputRate > 0) { "The Media3 audio sink has not configured its sample rate yet" }
        require(capacitySeconds >= 1)
        pcmCacheFile.parentFile?.mkdirs()
        try {
            var decodedRate = 0
            PcmDecoder(context, uri).use { decoder ->
                BufferedOutputStream(pcmCacheFile.outputStream(), 1 shl 16).use { out ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val piece = decoder.read() ?: break
                        decodedRate = decoder.sampleRate
                        val bytes = ByteArray(piece.size * 2)
                        val shorts = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        for (sample in piece) {
                            shorts.put((sample * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                        }
                        out.write(bytes)
                    }
                }
            }
            require(decodedRate > 0) { "The song decoder produced no PCM" }
            require(vocals.meta.rate == decodedRate) {
                "Vocal stem rate ${vocals.meta.rate} Hz does not match decoded song rate $decodedRate Hz"
            }
            require(pcmCacheFile.length() >= StemStore.BYTES_PER_FRAME) { "The song decoded to an empty PCM file" }
            val source = PcmFileStemSource(pcmCacheFile, decodedRate, vocals)
            val buffer = PcmDeckBuffer(
                source = source,
                outputRate = outputRate,
                capacityFrames = outputRate * capacitySeconds,
                chunkFrames = chunkFrames,
            )
            LiveStemDeck(buffer, pcmCacheFile)
        } catch (t: Throwable) {
            runCatching { vocals.close() }
            pcmCacheFile.delete()
            throw t
        }
    }
}
