package com.aurix.studio.ui.video.engine

import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi

/** Which of the engine's decoders a format takes, and how a file's streams are named on their way there. */
@OptIn(UnstableApi::class)
internal object EngineCodecs {
    /** What only the engine decodes travels under names of its own, with all its decoder wants to know in the format's data. */
    const val OWN_VIDEO = "video/x-aurix-"
    const val OWN_SOUND = "audio/x-aurix-"

    /** A packet whose time is when it's decoded: its file doesn't say when it's shown. Beside Media3's own flags. */
    const val DECODE_TIME = 0x00100000

    private val byMime = mapOf(
        MimeTypes.VIDEO_H264 to "h264", MimeTypes.VIDEO_H265 to "hevc", MimeTypes.VIDEO_VP8 to "vp8", MimeTypes.VIDEO_VP9 to "vp9",
        MimeTypes.VIDEO_MP4V to "mpeg4", MimeTypes.VIDEO_MPEG2 to "mpeg2video", MimeTypes.VIDEO_MPEG to "mpeg1video", MimeTypes.VIDEO_H263 to "h263",
        MimeTypes.VIDEO_VC1 to "vc1", MimeTypes.VIDEO_MJPEG to "mjpeg", MimeTypes.VIDEO_MP42 to "msmpeg4v2", MimeTypes.VIDEO_MP43 to "msmpeg4",
        MimeTypes.AUDIO_AC3 to "ac3", MimeTypes.AUDIO_E_AC3 to "eac3", MimeTypes.AUDIO_E_AC3_JOC to "eac3", MimeTypes.AUDIO_TRUEHD to "truehd",
        MimeTypes.AUDIO_DTS to "dca", MimeTypes.AUDIO_DTS_HD to "dca", MimeTypes.AUDIO_DTS_EXPRESS to "dca",
        MimeTypes.AUDIO_MPEG_L1 to "mp1float", MimeTypes.AUDIO_MPEG_L2 to "mp2float", MimeTypes.AUDIO_MPEG to "mp3float",
        MimeTypes.AUDIO_AAC to "aac", MimeTypes.AUDIO_OPUS to "opus", MimeTypes.AUDIO_AMR_NB to "amrnb", MimeTypes.AUDIO_AMR_WB to "amrwb",
    )

    fun own(f: Format): Boolean = f.sampleMimeType.orEmpty().let { it.startsWith(OWN_VIDEO) || it.startsWith(OWN_SOUND) }

    /** The decoder's name for [f]; null when the engine has none. */
    fun decoderFor(f: Format): String? = f.sampleMimeType?.let { m -> if (own(f)) m.substringAfter("x-aurix-") else byMime[m] }

    /** The codec's own header: Media3 keeps it in pieces. */
    fun header(f: Format): ByteArray? = when (f.sampleMimeType) {
        MimeTypes.VIDEO_VP8, MimeTypes.VIDEO_VP9 -> null
        // The first piece; what follows is for Android's decoder.
        MimeTypes.AUDIO_OPUS -> f.initializationData.firstOrNull()
        else -> f.initializationData.takeIf { it.isNotEmpty() }?.let { all -> ByteArray(all.sumOf { it.size }).also { out -> var at = 0; for (p in all) { p.copyInto(out, at); at += p.size } } }
    }

    /**
     * What a picture's stream is called for the player: what phones decode themselves keeps its usual name, so that the
     * phone's own decoder is asked first, where the file says when each picture is shown ([timed]).
     */
    fun videoMime(codec: String, timed: Boolean): String = when {
        !timed -> OWN_VIDEO + codec
        codec == "h264" -> MimeTypes.VIDEO_H264
        codec == "hevc" -> MimeTypes.VIDEO_H265
        codec == "vp8" -> MimeTypes.VIDEO_VP8
        codec == "vp9" -> MimeTypes.VIDEO_VP9
        // No decoder in the engine: the phone's or none.
        codec == "av1" -> MimeTypes.VIDEO_AV1
        else -> OWN_VIDEO + codec
    }

    /** Files of these kinds are the engine's from the start: Media3 reads none of them, or not all that's in them. */
    private val FIRST = setOf("avi", "divx", "wmv", "asf", "rm", "rmvb", "mpg", "mpeg", "mpe", "vob", "dat", "m1v", "m2v", "ogm", "ogv", "dv", "mxf", "wtv", "nsv", "f4v")

    fun readsFirst(fileName: String): Boolean = fileName.substringAfterLast('.', "").lowercase() in FIRST

    /** Enough threads to keep up with a film, and some of the phone left for the rest. */
    fun threads(): Int = Runtime.getRuntime().availableProcessors().coerceIn(1, 6)

    fun channels(f: Format): Int = f.channelCount.takeIf { it != Format.NO_VALUE } ?: 0
    fun rate(f: Format): Int = f.sampleRate.takeIf { it != Format.NO_VALUE } ?: 0
}
