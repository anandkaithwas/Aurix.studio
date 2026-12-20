package com.aurix.studio.playback.mashup

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.nio.FloatBuffer

/**
 * Beat This! (JKU Linz, small model): hears where a song's beats are and which of them start a bar. Given the song as
 * mono at [RATE], it works on half a minute at a time, the pieces overlapping so none has to guess at its edges.
 */
object BeatFinder {
    const val RATE = 22_050
    internal const val HOP = 441
    internal const val FPS = 50.0
    internal const val WINDOW = 1_500
    internal const val EDGE = 6
    private const val BANDS = 128

    class Found(val beats: List<Double>, val downbeats: List<Double>)

    fun find(env: OrtEnvironment, options: OrtSession.SessionOptions, mel: ByteArray, modelPath: String, pcm: FloatArray, count: Int, progress: (Float) -> Unit, goOn: () -> Boolean): Found? {
        val frames = count / HOP
        if (frames < WINDOW / 2) return null
        val beat = FloatArray(frames) { -1000f }
        val down = FloatArray(frames) { -1000f }
        env.createSession(mel, options).use { melNet ->
            env.createSession(modelPath, options).use { net ->
                for (from in windows(frames)) {
                    if (!goOn()) return null
                    val spec = spectrogram(env, melNet, pcm, count, from)
                    OnnxTensor.createTensor(env, FloatBuffer.wrap(spec), longArrayOf(1, WINDOW.toLong(), BANDS.toLong())).use { input ->
                        net.run(mapOf("spectrogram" to input)).use { out ->
                            keep((out.get("beat").get() as OnnxTensor).floatBuffer, from, beat)
                            keep((out.get("downbeat").get() as OnnxTensor).floatBuffer, from, down)
                        }
                    }
                    progress(((from + WINDOW).toFloat() / frames).coerceIn(0f, 1f))
                }
            }
        }
        return Found(peaks(beat), peaks(down))
    }

    /** Where each half minute begins (the first one before the song, so its first frames aren't at an edge). */
    internal fun windows(frames: Int): List<Int> = generateSequence(-EDGE) { it + WINDOW - 2 * EDGE }.takeWhile { it < frames - EDGE }.toList()

    private fun keep(from: FloatBuffer, start: Int, into: FloatArray) {
        for (i in EDGE until WINDOW - EDGE) { val f = start + i; if (f in into.indices) into[f] = from.get(i) }
    }

    /** The [WINDOW] frames from [from] on, silence where the song isn't. */
    private fun spectrogram(env: OrtEnvironment, net: OrtSession, pcm: FloatArray, count: Int, from: Int): FloatArray {
        // A few frames more at each side: the spectrogram's own edges are mirrored, not heard.
        val pad = 4
        val sound = FloatArray((WINDOW + 2 * pad) * HOP)
        val at = (from - pad) * HOP
        val a = maxOf(0, at); val b = minOf(count, at + sound.size)
        if (b > a) System.arraycopy(pcm, a, sound, a - at, b - a)
        OnnxTensor.createTensor(env, FloatBuffer.wrap(sound), longArrayOf(1, sound.size.toLong())).use { input ->
            net.run(mapOf("audio_pcm" to input)).use { out ->
                val buf = (out.get(0) as OnnxTensor).floatBuffer
                val spec = FloatArray(WINDOW * BANDS)
                buf.position(pad * BANDS)
                buf.get(spec)
                return spec
            }
        }
    }

    /** The moments (s) where [x] is above 0 and the highest for three frames either side. */
    internal fun peaks(x: FloatArray): List<Double> {
        val out = ArrayList<Double>()
        var i = 0
        while (i < x.size) {
            if (x[i] > 0 && (maxOf(0, i - 3)..minOf(x.size - 1, i + 3)).all { x[it] <= x[i] }) { out += i / FPS; i += 3 }
            i++
        }
        return out
    }
}
