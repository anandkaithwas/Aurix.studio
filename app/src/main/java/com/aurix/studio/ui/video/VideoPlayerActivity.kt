package com.aurix.studio.ui.video

import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.util.Log
import android.util.Rational
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.aurix.studio.AppLanguage
import com.aurix.studio.container
import com.aurix.studio.data.local.PhoneVideo
import com.aurix.studio.data.local.SubtitleFile
import com.aurix.studio.data.local.SubtitleFiles
import com.aurix.studio.data.prefs.PipMode
import com.aurix.studio.ui.theme.AurixTheme
import com.aurix.studio.ui.theme.LocalContainer
import com.aurix.studio.ui.video.engine.EngineCodecs
import com.aurix.studio.ui.video.engine.EngineRenderers
import com.aurix.studio.ui.video.engine.FileExtractor
import com.aurix.studio.ui.video.engine.NativeVideo
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the player makes of a file it can't play, or can only play in part. */
internal object VideoProblems {
    fun of(code: Int): VideoProblem = when (code) {
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND, PlaybackException.ERROR_CODE_IO_NO_PERMISSION -> VideoProblem.GONE
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED, PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED, PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES, PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED -> VideoProblem.NO_DECODER
        else -> VideoProblem.DAMAGED
    }

    /** A format by the name people know it by. */
    fun name(mime: String?): String = when (mime) {
        null -> "?"
        "video/hevc" -> "HEVC (H.265)"; "video/avc" -> "H.264"; "video/av01" -> "AV1"; "video/dolby-vision" -> "Dolby Vision"
        "video/mp4v-es" -> "MPEG-4 (DivX, Xvid)"; "video/mpeg2" -> "MPEG-2"; "video/wvc1" -> "VC-1"
        "audio/ac3" -> "Dolby Digital (AC-3)"; "audio/eac3", "audio/eac3-joc" -> "Dolby Digital Plus"; "audio/true-hd" -> "Dolby TrueHD"; "audio/ac4" -> "Dolby AC-4"
        "audio/vnd.dts", "audio/vnd.dts.hd", "audio/vnd.dts.hd;profile=lbr" -> "DTS"
        else -> mime.substringAfter('/').removePrefix("x-aurix-").uppercase()
    }
}

/**
 * The player of the phone's own videos: a screen and a player of its own, apart from the music's, so nothing of the DJ,
 * the equalizer or the crossfade touches a film. Android's audio focus lets only one of the two be heard. It goes on where
 * a video was left ([com.aurix.studio.data.local.VideoPlaces]), and floats over other apps.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class VideoPlayerActivity : ComponentActivity() {
    override fun attachBaseContext(base: Context) = super.attachBaseContext(AppLanguage.wrap(base))

    private val c by lazy { container }
    private val videos get() = c.phoneVideos
    private lateinit var player: ExoPlayer
    private val renderers by lazy { EngineRenderers(this) }
    /** The file is read by our own engine, not by Media3's readers. */
    private var byEngine = false
    private var session: MediaSession? = null
    private var view: PlayerView? = null
    private val sound by lazy { getSystemService(AUDIO_SERVICE) as AudioManager }

    private var video: PhoneVideo? = null
    private var subtitles: List<SubtitleFile> = emptyList()
    private var opening: Job? = null
    private var turned = false
    private var shown by mutableStateOf(VideoShown())
    private var place by mutableLongStateOf(0L)
    private var inPip by mutableStateOf(false)
    private var shape = Rational(16, 9)
    private val canFloat by lazy { packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) }

    private val pickSubtitles = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(::useSubtitleFile) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        if (Build.VERSION.SDK_INT >= 28) window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        volumeControlStream = AudioManager.STREAM_MUSIC
        player = ExoPlayer.Builder(this, renderers)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            .setHandleAudioBecomingNoisy(true).setWakeMode(C.WAKE_MODE_LOCAL).build()
        player.addListener(listener)
        // The headset's key is for what's being watched, not for the music behind it.
        session = MediaSession.Builder(this, player).setId("aurix-video").build()
        open(intent)
        // In case Android ends the app without a word.
        lifecycleScope.launch { while (true) { delay(10_000); if (player.isPlaying) keepPlace() } }
        setContent {
            val settings by c.settings.flow.collectAsState()
            CompositionLocalProvider(LocalContainer provides c) {
                AurixTheme(settings, null) {
                    LaunchedEffect(Unit) { while (true) { place = player.currentPosition; delay(250) } }
                    if (inPip) Picture() else VideoPlayerContent(shown, { place }, actions) { Picture() }
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun Picture() = AndroidView(
        { context ->
            // One view for as long as the player lives: it keeps its picture as the screen turns into the small window.
            (view ?: PlayerView(context).apply { useController = false; player = this@VideoPlayerActivity.player; setShutterBackgroundColor(android.graphics.Color.BLACK); view = this })
                .also { (it.parent as? ViewGroup)?.removeView(it) }
        },
        Modifier.fillMaxSize(),
    ) { it.resizeMode = if (shown.fills && !inPip) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        keepPlace()
        open(intent)
    }

    /** The video the screen was opened with; the list it's from is made again where Android had closed the app meanwhile. */
    private fun open(intent: Intent) {
        val id = intent.getLongExtra(EXTRA_ID, -1)
        opening?.cancel()
        opening = lifecycleScope.launch {
            if (videos.playlist.none { it.id == id }) {
                if (videos.videos.value == null) videos.scan()
                val all = videos.videos.value.orEmpty()
                videos.playlist = all.firstOrNull { it.id == id }?.let { v -> all.filter { it.folder == v.folder } }.orEmpty()
            }
            val v = videos.playlist.firstOrNull { it.id == id } ?: intent.data?.let { opened(it) }?.also { videos.playlist = listOf(it) }
            if (v == null) shown = shown.copy(problem = VideoProblem.GONE, buffering = false) else load(v)
        }
    }

    private fun opened(uri: Uri) = PhoneVideo.opened(uri, fileName(uri) ?: uri.lastPathSegment.orEmpty())

    private fun show(v: PhoneVideo) {
        keepPlace()
        opening?.cancel()
        opening = lifecycleScope.launch { load(v) }
    }

    private suspend fun load(v: PhoneVideo) {
        video = v
        turned = false
        byEngine = EngineCodecs.readsFirst(v.fileName) && NativeVideo.available
        renderers.picturesByEngine = false
        val list = videos.playlist; val i = list.indexOf(v)
        shown = VideoShown(title = v.title, buffering = true, durationMs = v.durationMs, speed = shown.speed, fills = shown.fills, hasPrevious = i > 0, hasNext = i in 0 until list.size - 1, canFloat = canFloat)
        val kept = videos.places.of(v.key)
        val own = kept?.subtitle?.let(Uri::parse)?.let { u -> fileName(u)?.let { SubtitleFile(u, it, null) } }
        subtitles = listOfNotNull(own) + videos.subtitles(v)
        prepare(kept?.positionMs ?: 0, play = true)
    }

    private fun prepare(atMs: Long, play: Boolean) {
        val v = video ?: return
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().clearOverrides().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).build()
        val item = MediaItem.Builder().setUri(v.uri).setMediaId(v.key).setMediaMetadata(MediaMetadata.Builder().setTitle(v.title).build())
                .setSubtitleConfigurations(subtitles.mapIndexed { i, f ->
                    MediaItem.SubtitleConfiguration.Builder(f.uri).setMimeType(SubtitleFiles.mimeOf(f.name)).setLabel(f.label ?: f.name)
                        // The first one is shown by itself: a subtitle file beside a film is there to be read.
                        .setSelectionFlags(if (i == 0) C.SELECTION_FLAG_DEFAULT else 0).build()
                }).build()
        if (byEngine) player.setMediaSource(FileExtractor.source(this, item, v.fileName), atMs) else player.setMediaItem(item, atMs)
        player.setPlaybackSpeed(shown.speed)
        player.prepare()
        player.playWhenReady = play
    }

    /** What the document is called; null when it can't be had any more. */
    private fun fileName(uri: Uri): String? = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull()

    private fun useSubtitleFile(uri: Uri) {
        val v = video ?: return
        val name = fileName(uri)?.takeIf { SubtitleFiles.mimeOf(it) != null }
        if (name == null) { android.widget.Toast.makeText(this, com.aurix.studio.tr(com.aurix.studio.R.string.pv_damaged), android.widget.Toast.LENGTH_LONG).show(); return }
        // Still to be had the next time this film is opened.
        runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }.onSuccess { videos.places.subtitle(v.key, uri.toString()) }
        subtitles = listOf(SubtitleFile(uri, name, null)) + subtitles.filter { it.uri != uri }
        prepare(player.currentPosition, play = true)
    }

    private val listener = object : Player.Listener {
        override fun onEvents(p: Player, events: Player.Events) {
            shown = shown.copy(
                playing = p.isPlaying, buffering = p.playbackState == Player.STATE_BUFFERING && p.playerError == null,
                ended = p.playbackState == Player.STATE_ENDED, durationMs = p.duration.takeIf { it > 0 } ?: shown.durationMs,
            )
            if (p.isPlaying) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (events.contains(Player.EVENT_IS_PLAYING_CHANGED)) floatRules()
        }

        override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_ENDED) keepPlace() }

        override fun onPlayerError(error: PlaybackException) {
            Log.w("AurixVideos", "can't play ${video?.fileName}: ${error.errorCodeName}", error)
            val problem = VideoProblems.of(error.errorCode)
            // What Media3 can't read, and what the phone can't decode after all, is the engine's: from the same place on.
            val again = NativeVideo.available && when (problem) {
                VideoProblem.DAMAGED -> !byEngine.also { byEngine = true }
                VideoProblem.NO_DECODER -> !renderers.picturesByEngine.also { renderers.picturesByEngine = true }
                VideoProblem.GONE -> false
            }
            if (again) { prepare(player.currentPosition, player.playWhenReady); return }
            keepPlace()
            val format = (error as? androidx.media3.exoplayer.ExoPlaybackException)?.rendererFormat
            shown = shown.copy(problem = problem, undecoded = format?.let { VideoProblems.name(it.sampleMimeType) }, buffering = false, playing = false)
        }

        override fun onTracksChanged(tracks: Tracks) {
            fun missing(type: Int): Format? = tracks.groups.filter { it.type == type }.takeIf { g -> g.isNotEmpty() && g.none { it.isSupported } }?.first()?.getTrackFormat(0)
            val picture = missing(C.TRACK_TYPE_VIDEO); val noise = missing(C.TRACK_TYPE_AUDIO)
            val nothing = tracks.groups.isNotEmpty() && tracks.groups.none { (it.type == C.TRACK_TYPE_VIDEO || it.type == C.TRACK_TYPE_AUDIO) && it.isSupported }
            shown = shown.copy(
                subtitles = choices(tracks, C.TRACK_TYPE_TEXT), sounds = choices(tracks, C.TRACK_TYPE_AUDIO),
                undecoded = listOfNotNull(picture, noise).takeIf { it.isNotEmpty() }?.joinToString(", ") { VideoProblems.name(it.sampleMimeType) },
                problem = if (nothing) VideoProblem.NO_DECODER else shown.problem,
            )
        }

        override fun onVideoSizeChanged(size: VideoSize) {
            if (size.width <= 0 || size.height <= 0) return
            val w = (size.width * size.pixelWidthHeightRatio).toInt().coerceAtLeast(1)
            shape = Rational(w, size.height).let { r -> if (r.toFloat() > 2.39f) Rational(239, 100) else if (r.toFloat() < 1 / 2.39f) Rational(100, 239) else r }
            floatRules()
            // A wide film turns the screen on its side, once: after that it's the viewer's.
            if (!turned) { turned = true; requestedOrientation = if (w >= size.height) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT }
        }
    }

    private fun choices(tracks: Tracks, type: Int): List<TrackChoice> = tracks.groups.filter { it.type == type && it.isSupported }.mapIndexed { i, g ->
        val f = g.getTrackFormat(0)
        val language = f.language?.takeIf { it != C.LANGUAGE_UNDETERMINED }?.let { Locale.forLanguageTag(it).displayLanguage }?.takeIf { it.isNotBlank() }
        val label = listOfNotNull(language, f.label?.takeIf { it.isNotBlank() && !it.equals(language, ignoreCase = true) }).joinToString(" · ").ifBlank { "${i + 1}" }
        TrackChoice(label, g.isSelected) {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(type, false).setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, 0)).build()
        }
    }

    private val actions = VideoActions(
        back = ::finish,
        toggle = { if (shown.ended) { player.seekTo(0); player.play() } else if (player.isPlaying) player.pause() else player.play() },
        seekTo = { place = it; player.seekTo(it) },
        previous = { step(-1) },
        next = { step(1) },
        noSubtitles = { player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build() },
        openSubtitles = { runCatching { pickSubtitles.launch(arrayOf("*/*")) } },
        setSpeed = { player.setPlaybackSpeed(it); shown = shown.copy(speed = it) },
        setFills = { shown = shown.copy(fills = it) },
        turn = {
            requestedOrientation = if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        },
        float = { float() },
        brightness = {
            window.attributes.screenBrightness.takeIf { it >= 0 } ?: runCatching { Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f }.getOrDefault(0.5f).coerceIn(0f, 1f)
        },
        // Never all the way down to black: there'd be no finding the way back.
        setBrightness = { v -> window.attributes = window.attributes.apply { screenBrightness = v.coerceIn(0.01f, 1f) } },
        volume = { sound.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / sound.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) },
        setVolume = { v -> runCatching { sound.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(v * sound.getStreamMaxVolume(AudioManager.STREAM_MUSIC)), 0) } },
    )

    private fun step(by: Int) { val list = videos.playlist; list.getOrNull(list.indexOf(video) + by)?.let(::show) }

    private fun keepPlace() {
        val v = video ?: return
        // Another one may be on its way in.
        if (player.currentMediaItem?.mediaId != v.key || player.playbackState == Player.STATE_IDLE && player.currentPosition == 0L) return
        val length = player.duration.takeIf { it > 0 } ?: v.durationMs
        videos.places.save(v.key, if (player.playbackState == Player.STATE_ENDED) length else player.currentPosition, length)
    }

    // ---- The floating window

    private val floatsByItself get() = c.settings.current.behavior.pip == PipMode.AUTO && player.isPlaying

    private fun floatParams() = PictureInPictureParams.Builder().setAspectRatio(shape).apply { if (Build.VERSION.SDK_INT >= 31) setAutoEnterEnabled(floatsByItself) }.build()

    private fun floatRules() { if (canFloat) runCatching { setPictureInPictureParams(floatParams()) } }

    private fun float() { if (canFloat) runCatching { enterPictureInPictureMode(floatParams()) } }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < 31 && floatsByItself) float()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip = isInPictureInPictureMode
        // The small window was closed rather than made large again: nothing is left to come back to.
        if (!isInPictureInPictureMode && lifecycle.currentState == androidx.lifecycle.Lifecycle.State.CREATED) finish()
    }

    override fun onStop() {
        super.onStop()
        keepPlace()
        player.pause()
    }

    override fun onDestroy() {
        session?.release(); session = null
        view?.player = null; view = null
        player.removeListener(listener)
        player.release()
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_ID = "video"

        /** Opens [video]; Previous and Next go through [list]. */
        fun play(context: Context, video: PhoneVideo, list: List<PhoneVideo>) {
            context.container.phoneVideos.playlist = list
            context.startActivity(Intent(context, VideoPlayerActivity::class.java).putExtra(EXTRA_ID, video.id))
        }

        /** Opens a file picked by hand: Android doesn't count every kind of video as one (RMVB). */
        fun open(context: Context, uri: Uri) {
            context.container.phoneVideos.playlist = emptyList()
            context.startActivity(Intent(context, VideoPlayerActivity::class.java).setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        }
    }
}
