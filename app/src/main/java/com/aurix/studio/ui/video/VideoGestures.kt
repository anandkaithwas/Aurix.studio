package com.aurix.studio.ui.video

import kotlin.math.abs
import kotlin.math.roundToLong

/** What a finger drawn over the video does: along it seeks, up and down on the left is the brightness, on the right the volume. */
enum class VideoDrag { SEEK, BRIGHTNESS, VOLUME }

/** What a double tap does, by where it is: a third of the picture each. */
enum class VideoTap { BACK, PLAY, AHEAD }

/** The player's gestures, as plain sums. */
object VideoGestures {
    const val STEP_MS = 10_000L
    /** From one side of the picture to the other, at most; a short video is gone through whole. */
    private const val ACROSS_MS = 120_000L
    /** Up or down this much of the picture's height goes from nothing to all. */
    private const val TRAVEL = 0.7f

    /** What a drag from [startX] is, by its first way ([dx], [dy]) over a picture [width] wide. */
    fun dragOf(startX: Float, width: Float, dx: Float, dy: Float): VideoDrag =
        if (abs(dx) > abs(dy)) VideoDrag.SEEK else if (startX < width / 2) VideoDrag.BRIGHTNESS else VideoDrag.VOLUME

    /** A drag that starts at the very edge is Android's (Back, the status bar), not the player's. */
    fun starts(x: Float, y: Float, width: Float, height: Float, edge: Float): Boolean = x in edge..width - edge && y in edge..height - edge

    fun tapOf(x: Float, width: Float): VideoTap = when { x < width / 3 -> VideoTap.BACK; x > width * 2 / 3 -> VideoTap.AHEAD; else -> VideoTap.PLAY }

    /** Where a drag of [dx] leads from [fromMs]. */
    fun seek(fromMs: Long, dx: Float, width: Float, durationMs: Long): Long {
        if (width <= 0 || durationMs <= 0) return fromMs
        return (fromMs + (dx / width * minOf(ACROSS_MS, durationMs)).roundToLong()).coerceIn(0, durationMs)
    }

    /** A level (0 to 1) after a drag of [dy] (down is positive). */
    fun level(from: Float, dy: Float, height: Float): Float = if (height <= 0) from else (from - dy / (height * TRAVEL)).coerceIn(0f, 1f)
}
