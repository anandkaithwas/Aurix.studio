package com.aurix.studio.playback.mashup

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.OverlaySettings
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.aurix.studio.AppContainer
import com.aurix.studio.R
import com.aurix.studio.data.model.hiRes
import com.aurix.studio.tr
import com.google.common.collect.ImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.exp
import kotlin.math.roundToInt

/** How the video is wanted: upright for Reels and Shorts, or wide. */
data class VideoWish(val tall: Boolean = true, val pace: VideoPace = VideoPace.STEADY, val titles: Boolean = true)

sealed interface VideoState {
    data object Idle : VideoState
    data class Working(val mashup: String, val done: Float) : VideoState
    data class Failed(val mashup: String, val message: String) : VideoState
}

/**
 * Video DJ: the listener's own clips and photos cut to a mashup's bars, with a slow push in on each and a small kick on
 * the cut, the songs' names as they come in, and the mashup as its sound. Made on the phone (Media3 Transformer); the
 * pictures go nowhere else.
 */
@OptIn(UnstableApi::class)
class VideoDjMaker(private val c: AppContainer) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private val _state = MutableStateFlow<VideoState>(VideoState.Idle)
    val state: StateFlow<VideoState> = _state
    private val _revision = MutableStateFlow(0)
    /** Moves on when a video has been made ([fileOf] is there, or is another one). */
    val revision: StateFlow<Int> = _revision

    /** The video made for [m], if one has been (it's there once it's whole). */
    fun fileOf(m: Mashup) = File(File(c.app.filesDir, "mashups"), "${m.id}.mp4")

    fun make(m: Mashup, chosen: List<Uri>, wish: VideoWish) {
        if (job?.isActive == true) return
        _state.value = VideoState.Working(m.id, 0f)
        job = scope.launch {
            _state.value = try {
                build(m, chosen, wish)
                VideoState.Idle
            } catch (e: CancellationException) {
                VideoState.Idle
            } catch (t: Throwable) {
                Log.w(TAG, "No video for ${m.id}: $t", t)
                VideoState.Failed(m.id, tr(R.string.video_failed))
            }
        }
    }

    fun stop() { job?.cancel(); _state.value = VideoState.Idle }

    private class Source(val uri: Uri, /** 0: a photo. */ val lengthUs: Long)

    private suspend fun build(m: Mashup, chosen: List<Uri>, wish: VideoWish) {
        val work = File(c.app.cacheDir, "video_dj").apply { withContext(Dispatchers.IO) { deleteRecursively(); mkdirs() } }
        try {
            val sources = withContext(Dispatchers.IO) { chosen.mapNotNull { look(c.app, it) }.ifEmpty { covers(m, work) } }
            val shots = VideoCuts.plan(m.bars, m.parts.map { it.atSec }, sources.map { it.lengthUs }, wish.pace)
            if (shots.isEmpty()) throw IOException("Nothing to show")
            // Full HD for a short one; a long one at 720 lines, which a phone can make in a sensible time and size.
            val short = if (m.seconds <= 130) 1080 else 720
            val (w, h) = if (wish.tall) short to short * 16 / 9 else short * 16 / 9 to short
            val items = shots.mapIndexed { i, s ->
                val src = sources[s.clip]
                val media = MediaItem.Builder().setUri(src.uri)
                if (src.lengthUs == 0L) media.setImageDurationMs(s.lengthUs / 1000)
                else media.setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionUs(s.inClipUs).setEndPositionUs(s.inClipUs + s.lengthUs).build())
                val looks = listOf<Effect>(Presentation.createForWidthAndHeight(w, h, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP), Push(s.lengthUs, i % 2 == 1))
                EditedMediaItem.Builder(media.build()).setRemoveAudio(true).setFrameRate(VideoCuts.FPS)
                    .apply { if (src.lengthUs == 0L) setDurationUs(s.lengthUs) }
                    .setEffects(Effects(emptyList(), looks)).build()
            }
            val whole = ArrayList<Effect>()
            whole += Fade((m.seconds * 1_000_000).toLong())
            if (wish.titles) whole += OverlayEffect(ImmutableList.of<TextureOverlay>(Names(m, w)))
            val sound = EditedMediaItem.Builder(MediaItem.fromUri(c.mashups.fileOf(m).toUri())).build()
            val composition = Composition.Builder(EditedMediaItemSequence.withVideoFrom(items), EditedMediaItemSequence.withAudioFrom(listOf(sound)))
                .setEffects(Effects(emptyList(), whole))
                .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
                .build()
            val out = File(work, "out.mp4")
            export(m, composition, out)
            withContext(Dispatchers.IO) { out.copyTo(fileOf(m), overwrite = true) }
            _revision.value++
        } finally {
            withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) { work.deleteRecursively() }
        }
    }

    private suspend fun export(m: Mashup, composition: Composition, out: File) {
        val progress = ProgressHolder()
        var transformer: Transformer? = null
        val watch = scope.launch {
            while (true) {
                delay(400)
                if (transformer?.getProgress(progress) == Transformer.PROGRESS_STATE_AVAILABLE) _state.value = VideoState.Working(m.id, progress.progress / 100f)
            }
        }
        try {
            suspendCancellableCoroutine { done ->
                val t = Transformer.Builder(c.app).addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) { if (done.isActive) done.resume(Unit) }
                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) { if (done.isActive) done.resumeWithException(exportException) }
                }).build()
                transformer = t
                done.invokeOnCancellation { android.os.Handler(android.os.Looper.getMainLooper()).post { t.cancel() } }
                t.start(composition, out.path)
            }
        } finally { watch.cancel() }
    }

    /** With nothing chosen: the two songs' covers. */
    private fun covers(m: Mashup, work: File): List<Source> = listOf(m.first, m.second).mapIndexedNotNull { i, s ->
        val url = s.thumbnail ?: return@mapIndexedNotNull null
        val file = File(work, "cover$i.jpg")
        runCatching {
            if (url.startsWith("http")) c.http.newCall(Request.Builder().url(hiRes(url, 1200) ?: url).build()).execute().use { r ->
                if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
                file.outputStream().use { r.body.byteStream().copyTo(it) }
            } else c.app.contentResolver.openInputStream(url.toUri())!!.use { input -> file.outputStream().use { input.copyTo(it) } }
            Source(file.toUri(), 0)
        }.getOrNull()
    }

    /** A push in (or out) over the length of a shot, with a kick just after the cut. */
    private class Push(private val lengthUs: Long, private val out: Boolean) : MatrixTransformation {
        private var first = -1L
        private val matrix = Matrix()
        override fun getMatrix(presentationTimeUs: Long): Matrix {
            if (first < 0 || presentationTimeUs < first) first = presentationTimeUs
            val t = presentationTimeUs - first
            val x = (t.toFloat() / lengthUs).coerceIn(0f, 1f)
            val scale = 1.02f + 0.07f * (if (out) 1 - x else x) + 0.05f * exp(-t / 120_000f)
            return matrix.apply { setScale(scale, scale) }
        }
    }

    /** Up from black at the start, down to it at the end. */
    private class Fade(private val endUs: Long) : RgbMatrix {
        private val m = FloatArray(16)
        override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean): FloatArray {
            val x = minOf(presentationTimeUs / 600_000f, (endUs - presentationTimeUs) / 1_500_000f).coerceIn(0f, 1f)
            m.fill(0f); m[0] = x; m[5] = x; m[10] = x; m[15] = 1f
            return m
        }
    }

    /** The mashup's name at the start, then each song's as it takes over. */
    private class Names(m: Mashup, width: Int) : BitmapOverlay() {
        private class Line(val fromUs: Long, val toUs: Long, val bitmap: Bitmap)
        private val lines: List<Line>
        init {
            val out = ArrayList<Line>()
            out += Line(700_000, 5_000_000, draw(m.title, null, width))
            val one = draw(m.first.title, m.first.artist, width)
            val two = draw(m.second.title, m.second.artist, width)
            m.parts.zipWithNext { _, next -> next }.forEach { p ->
                val at = (p.atSec * 1_000_000).toLong()
                if (at < 5_500_000) return@forEach
                if (p.part == Part.FIRST) out += Line(at, at + 3_500_000, one) else if (p.part == Part.SECOND) out += Line(at, at + 3_500_000, two)
            }
            lines = out
        }

        private fun at(us: Long) = lines.lastOrNull { us >= it.fromUs } ?: lines.first()
        override fun getBitmap(presentationTimeUs: Long): Bitmap = at(presentationTimeUs).bitmap
        override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
            val l = at(presentationTimeUs)
            val a = minOf((presentationTimeUs - l.fromUs) / 400_000f, (l.toUs - presentationTimeUs) / 600_000f).coerceIn(0f, 1f)
            return StaticOverlaySettings.Builder().setAlphaScale(a).setBackgroundFrameAnchor(0f, -0.62f).setOverlayFrameAnchor(0f, 0f).build()
        }
    }

    companion object {
        private const val TAG = "AurixVideoDj"

        /** What [uri] is: a photo, or a video and how long it is. Null when it can't be read. */
        private fun look(context: Context, uri: Uri): Source? = runCatching {
            val type = context.contentResolver.getType(uri)
            // Some apps don't say what a file is: a picture is one whose size can be read.
            val photo = type?.startsWith("image/") ?: context.contentResolver.openInputStream(uri)!!.use { s ->
                android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { android.graphics.BitmapFactory.decodeStream(s, null, it) }.outWidth > 0
            }
            if (photo) return Source(uri, 0)
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(context, uri)
                val ms = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: return null
                // The last moments of a file can hold sound with no picture.
                Source(uri, (ms - 200).coerceAtLeast(1) * 1000)
            } finally { r.release() }
        }.getOrElse { Log.w(TAG, "Can't read $uri: $it"); null }

        /** Words for the picture: white with a soft shadow, at most two lines, within [width]. */
        internal fun draw(title: String, under: String?, width: Int): Bitmap {
            val unit = width / 100f * (if (width > 1300) 0.55f else 1f)
            val room = (width * 0.84f).roundToInt()
            fun paint(size: Float, bold: Boolean) = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE; textSize = size * unit; isFakeBoldText = bold
                setShadowLayer(1.6f * unit, 0f, 0.3f * unit, 0xC0000000.toInt())
            }
            fun lay(text: String, p: TextPaint, lines: Int) = StaticLayout.Builder.obtain(text, 0, text.length, p, room)
                .setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).setIncludePad(true).build()
            val a = lay(title, paint(6.4f, true), 2)
            val b = under?.takeIf { it.isNotBlank() }?.let { lay(it, paint(3.8f, false), 1) }
            val edge = (3 * unit).roundToInt()
            val bmp = Bitmap.createBitmap(room + edge * 2, a.height + (b?.height ?: 0) + edge * 2, Bitmap.Config.ARGB_8888)
            Canvas(bmp).apply {
                translate(edge.toFloat(), edge.toFloat()); a.draw(this)
                if (b != null) { translate(0f, a.height.toFloat()); b.draw(this) }
            }
            return bmp
        }
    }
}
