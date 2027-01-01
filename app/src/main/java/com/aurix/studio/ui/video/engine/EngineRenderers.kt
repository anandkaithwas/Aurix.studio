package com.aurix.studio.ui.video.engine

import android.content.Context
import android.os.Handler
import android.view.Surface
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.decoder.CryptoConfig
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.decoder.VideoDecoderOutputBuffer
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DecoderAudioRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.video.DecoderVideoRenderer
import androidx.media3.exoplayer.video.VideoRendererEventListener

/** The phone's own decoders, and after them the engine's for what they don't take. */
@OptIn(UnstableApi::class)
internal class EngineRenderers(context: Context) : DefaultRenderersFactory(context) {
    /** The phone's decoder said it could and then couldn't: pictures are the engine's from the next start on. */
    @Volatile var picturesByEngine = false

    init {
        setEnableDecoderFallback(true)
        setMediaCodecSelector { mime, secure, tunneling -> if (picturesByEngine && MimeTypes.isVideo(mime)) emptyList() else MediaCodecSelector.DEFAULT.getDecoderInfos(mime, secure, tunneling) }
    }

    override fun buildVideoRenderers(context: Context, mode: Int, selector: MediaCodecSelector, fallback: Boolean, handler: Handler, listener: VideoRendererEventListener, joiningMs: Long, out: ArrayList<Renderer>) {
        super.buildVideoRenderers(context, mode, selector, fallback, handler, listener, joiningMs, out)
        out += EngineVideoRenderer(joiningMs, handler, listener)
    }

    override fun buildAudioRenderers(context: Context, mode: Int, selector: MediaCodecSelector, fallback: Boolean, sink: AudioSink, handler: Handler, listener: AudioRendererEventListener, out: ArrayList<Renderer>) {
        super.buildAudioRenderers(context, mode, selector, fallback, sink, handler, listener, out)
        out += EngineAudioRenderer(handler, listener, sink)
    }
}

@OptIn(UnstableApi::class)
internal class EngineVideoRenderer(joiningMs: Long, handler: Handler, listener: VideoRendererEventListener) : DecoderVideoRenderer(joiningMs, handler, listener, 50) {
    private var screen = 0L
    private var on: Surface? = null
    private var refused: Surface? = null

    override fun getName() = "AurixVideoRenderer"

    override fun supportsFormat(format: Format): Int {
        val name = EngineCodecs.decoderFor(format)
        if (!MimeTypes.isVideo(format.sampleMimeType)) return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_TYPE)
        if (name == null || !NativeVideo.available || !NativeVideo.hasDecoder(name)) return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_SUBTYPE)
        if (format.cryptoType != C.CRYPTO_TYPE_NONE) return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_DRM)
        return RendererCapabilities.create(C.FORMAT_HANDLED, RendererCapabilities.ADAPTIVE_NOT_SEAMLESS, RendererCapabilities.TUNNELING_NOT_SUPPORTED)
    }

    override fun createDecoder(format: Format, crypto: CryptoConfig?) = PictureDecoder(format)
    override fun setDecoderOutputMode(mode: Int) {}

    override fun renderOutputBufferToSurface(b: VideoDecoderOutputBuffer, surface: Surface) {
        if (surface != on) { leave(); if (surface != refused) { screen = NativeVideo.openScreen(surface); if (screen != 0L) on = surface else refused = surface } }
        if (screen != 0L) NativeVideo.draw(screen, b.decoderPrivate)
        b.release()
    }

    private fun leave() { if (screen != 0L) NativeVideo.closeScreen(screen); screen = 0L; on = null }

    override fun handleMessage(type: Int, message: Any?) {
        // The surface is let go of before it's taken away, and one that was refused may be tried again.
        if (type == Renderer.MSG_SET_VIDEO_OUTPUT && message !== on) { leave(); refused = null }
        super.handleMessage(type, message)
    }

    override fun onDisabled() { leave(); refused = null; super.onDisabled() }
}

@OptIn(UnstableApi::class)
internal class EngineAudioRenderer(handler: Handler, listener: AudioRendererEventListener, sink: AudioSink) : DecoderAudioRenderer<SoundDecoder>(handler, listener, sink) {
    override fun getName() = "AurixAudioRenderer"

    override fun supportsFormatInternal(format: Format): Int {
        val name = EngineCodecs.decoderFor(format)
        return when {
            !MimeTypes.isAudio(format.sampleMimeType) -> C.FORMAT_UNSUPPORTED_TYPE
            name == null || !NativeVideo.available || !NativeVideo.hasDecoder(name) -> C.FORMAT_UNSUPPORTED_SUBTYPE
            format.cryptoType != C.CRYPTO_TYPE_NONE -> C.FORMAT_UNSUPPORTED_DRM
            else -> C.FORMAT_HANDLED
        }
    }

    override fun createDecoder(format: Format, crypto: CryptoConfig?) = SoundDecoder(format)
    override fun getOutputFormat(d: SoundDecoder): Format = Util.getPcmFormat(C.ENCODING_PCM_16BIT, d.channels.coerceAtLeast(1), d.rate.coerceAtLeast(8_000))
}
