package com.aurix.studio.ui.video.engine

import java.nio.ByteBuffer

/** One picture out of a film, for the lists: where Android can't make one of its own. */
internal object StillPicture {
    class Still(val width: Int, val height: Int, val pixels: ByteBuffer)

    /** A picture from a tenth of the way into the file [fd], at most [widest] across. Null where there's none to be had. */
    fun of(fd: Int, name: String, widest: Int): Still? {
        if (!NativeVideo.available) return null
        val reader = NativeVideo.openReader(fd, name)
        if (reader == 0L) return null
        var decoder = 0L
        try {
            val about = IntArray(8)
            val i = (0 until NativeVideo.streams(reader)).firstOrNull { NativeVideo.stream(reader, it, about); about[0] == 1 } ?: return null
            decoder = NativeVideo.openDecoder(NativeVideo.parameters(reader, i), null, null, 0, 0, 1)
            if (decoder == 0L) return null
            // Films begin in the dark.
            NativeVideo.durationUs(reader).let { if (it > 0) NativeVideo.seekReader(reader, it / 10) }
            var packet = ByteBuffer.allocateDirect(256 * 1024)
            val info = LongArray(6)
            var sent = 0
            while (sent < MOST_PACKETS) {
                var n = NativeVideo.readPacket(reader, packet, info)
                if (n == -3) { packet = ByteBuffer.allocateDirect(info[0].toInt()); n = NativeVideo.readPacket(reader, packet, info) }
                if (n < 0) NativeVideo.send(decoder, null, 0, 0, false)
                else if (info[0].toInt() != i || n == 0) continue
                else { NativeVideo.send(decoder, packet, n, info[2], true); sent++ }
                if (NativeVideo.receivePicture(decoder, info) == 0) return still(info, widest)
                if (n < 0) return null
            }
            return null
        } finally {
            if (decoder != 0L) NativeVideo.closeDecoder(decoder)
            NativeVideo.closeReader(reader)
        }
    }

    private fun still(info: LongArray, widest: Int): Still? = try {
        // As wide as it's shown, whatever its dots' shape.
        val wide = if (info[4] > 0 && info[5] > 0) info[2].toDouble() * info[4] / info[5] else info[2].toDouble()
        val small = (widest / wide).coerceAtMost(1.0)
        val w = (wide * small).toInt().coerceAtLeast(2); val h = (info[3] * small).toInt().coerceAtLeast(2)
        val to = ByteBuffer.allocateDirect(w * h * 4)
        if (NativeVideo.pixels(info[0], to, w, h)) Still(w, h, to) else null
    } finally { NativeVideo.freePicture(info[0]) }

    private const val MOST_PACKETS = 300
}
