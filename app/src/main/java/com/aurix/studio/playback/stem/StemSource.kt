package com.aurix.studio.playback.stem

/**
 * A seekable song source exposing its original stereo mix and the aligned vocal stem.
 *
 * Frames are measured at [rate]. Both output arrays are stereo/interleaved and must be filled
 * for the full requested range; samples outside the source are silence. Implementations may
 * perform file I/O, so callers must not invoke [read] from a real-time audio callback.
 */
interface StemSource {
    val rate: Int

    /** Known source length in frames; null when the source is an open-ended stream. */
    val totalFrames: Long? get() = null

    /** Reads [frames] frames beginning at absolute [start] into [mix] and [voice]. */
    fun read(start: Long, frames: Int, mix: FloatArray, voice: FloatArray)
}
