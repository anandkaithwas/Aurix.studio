package com.aurix.studio.ui.video.engine

import java.nio.ByteBuffer

/**
 * The video engine's native library (`tools/video-engine/aurixvideo.c`): FFmpeg's readers and decoders. Handles are
 * addresses, 0 for none; each is used by one thread at a time and closed by who opened it.
 */
internal object NativeVideo {
    /** What FFmpeg calls a time it doesn't know. */
    const val NO_TIME = Long.MIN_VALUE

    /** Whether the library is here and runs: without it the player goes on with what the phone has. */
    val available: Boolean by lazy {
        runCatching { System.getProperty("aurix.video.lib")?.let { System.load(it) } ?: System.loadLibrary("aurixvideo") }.isSuccess
    }

    @JvmStatic external fun openReader(fd: Int, name: String): Long
    @JvmStatic external fun closeReader(reader: Long)
    @JvmStatic external fun durationUs(reader: Long): Long
    @JvmStatic external fun formatName(reader: Long): String
    @JvmStatic external fun streams(reader: Long): Int
    /** kind (1 video, 2 audio), width, height, a dot's width and height, rate, channels, frames a second x1000. */
    @JvmStatic external fun stream(reader: Long, i: Int, out: IntArray)
    @JvmStatic external fun codecName(reader: Long, i: Int): String
    @JvmStatic external fun language(reader: Long, i: Int): String?
    @JvmStatic external fun parameters(reader: Long, i: Int): ByteArray
    @JvmStatic external fun header(reader: Long, i: Int): ByteArray
    /** A packet's size, -1 at the end, -2 on an error, -3 when [into] is too small (info[0] says what it takes). info: stream, shown at, decoded at (us), key frame. */
    @JvmStatic external fun readPacket(reader: Long, into: ByteBuffer, info: LongArray): Int
    @JvmStatic external fun seekReader(reader: Long, us: Long): Boolean

    @JvmStatic external fun hasDecoder(name: String): Boolean
    @JvmStatic external fun openDecoder(parameters: ByteArray?, name: String?, header: ByteArray?, rate: Int, channels: Int, threads: Int): Long
    @JvmStatic external fun closeDecoder(decoder: Long)
    @JvmStatic external fun flushDecoder(decoder: Long)
    /** 0 taken, 1 first take what's ready, -1 it can't go on. No [data]: that was all. */
    @JvmStatic external fun send(decoder: Long, data: ByteBuffer?, size: Int, us: Long, decodeOnly: Boolean): Int
    /** 0 and info (picture, its time, width, height, a dot's width and height), 1 none yet, 2 that was the last. */
    @JvmStatic external fun receivePicture(decoder: Long, info: LongArray): Int
    @JvmStatic external fun pixels(picture: Long, out: ByteBuffer, width: Int, height: Int): Boolean
    @JvmStatic external fun freePicture(picture: Long)
    /** 16-bit sound into [out] from byte [at]: how much, 0 for none yet, -n where it takes n bytes. */
    @JvmStatic external fun receiveSound(decoder: Long, out: ByteBuffer, at: Int): Int
    @JvmStatic external fun soundRate(decoder: Long): Int
    @JvmStatic external fun soundChannels(decoder: Long): Int

    @JvmStatic external fun openScreen(surface: android.view.Surface): Long
    @JvmStatic external fun closeScreen(screen: Long)
    @JvmStatic external fun draw(screen: Long, picture: Long): Boolean
    /** Only in the desktop copy, for the tests: how light a picture is in its middle. */
    @JvmStatic external fun lightness(picture: Long): Int
}
