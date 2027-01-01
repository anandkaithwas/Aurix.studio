package com.aurix.studio.ui.video

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.aurix.studio.R
import com.aurix.studio.data.video.OnlineVideo
import com.aurix.studio.tr
import com.aurix.studio.ui.components.AurixSpinner
import com.aurix.studio.ui.player.formatTime
import com.aurix.studio.ui.theme.AurixIcons
import com.aurix.studio.ui.theme.LocalUi
import com.aurix.studio.ui.theme.Studio
import kotlinx.coroutines.delay

/** Why a video can't be played. */
enum class VideoProblem { GONE, DAMAGED, NO_DECODER, /** YouTube didn't give it, or the network. */ ONLINE }

/** One of a video's subtitles or sound tracks. */
class TrackChoice(val label: String, val selected: Boolean, val pick: () -> Unit)

/** What the player shows, all but the place in the video. */
data class VideoShown(
    val title: String = "",
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val durationMs: Long = 0,
    val ended: Boolean = false,
    val problem: VideoProblem? = null,
    /** What this phone has no decoder for ("HEVC"): all of it with [VideoProblem.NO_DECODER], else the picture or the sound alone. */
    val undecoded: String? = null,
    val subtitles: List<TrackChoice> = emptyList(),
    val sounds: List<TrackChoice> = emptyList(),
    val speed: Float = 1f,
    /** The picture fills the screen, its edges cut off. */
    val fills: Boolean = false,
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false,
    val canFloat: Boolean = false,
    /** One of YouTube's: on air or not, by whom, the heights it comes in and the one picked (null: the setting's), and what's like it. */
    val online: Boolean = false,
    val live: Boolean = false,
    val channel: String = "",
    val heights: List<Int> = emptyList(),
    val height: Int? = null,
    val like: List<OnlineVideo> = emptyList(),
    /** Why it won't play, in YouTube's words. */
    val said: String? = null,
)

/** What can be done in the player. Levels go from 0 to 1. */
class VideoActions(
    val back: () -> Unit = {},
    val toggle: () -> Unit = {},
    val seekTo: (Long) -> Unit = {},
    val previous: () -> Unit = {},
    val next: () -> Unit = {},
    val noSubtitles: () -> Unit = {},
    val openSubtitles: () -> Unit = {},
    val setSpeed: (Float) -> Unit = {},
    val setFills: (Boolean) -> Unit = {},
    val turn: () -> Unit = {},
    val float: () -> Unit = {},
    val brightness: () -> Float = { 0.5f },
    val setBrightness: (Float) -> Unit = {},
    val volume: () -> Float = { 0.5f },
    val setVolume: (Float) -> Unit = {},
    val setHeight: (Int?) -> Unit = {},
    val again: () -> Unit = {},
    val play: (OnlineVideo) -> Unit = {},
)

private enum class Panel { SUBTITLES, SOUND, SPEED, QUALITY, LIKE }

/** What a gesture is doing, for the middle of the screen. */
private sealed interface Hint {
    data class Seek(val toMs: Long, val byMs: Long) : Hint
    data class Level(val kind: VideoDrag, val level: Float) : Hint
}

private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
private const val CONTROLS_MS = 3_500L

/**
 * The video player's screen: [picture] (the video and its subtitles) under its gestures and the studio's own controls.
 * Everything over the picture is hardware: dark with its own ink, in the light theme too.
 */
@Composable
fun VideoPlayerContent(s: VideoShown, position: () -> Long, act: VideoActions, picture: @Composable () -> Unit) {
    var controls by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var panel by remember { mutableStateOf<Panel?>(null) }
    var hint by remember { mutableStateOf<Hint?>(null) }
    /** Counts touches: each gives the controls their time again. */
    var touched by remember { mutableIntStateOf(0) }
    val reader = LocalAccessibilityManager.current
    LaunchedEffect(controls, touched, s.playing, panel, locked) {
        if (!controls || panel != null || !s.playing && !locked) return@LaunchedEffect
        delay(reader?.calculateRecommendedTimeoutMillis(CONTROLS_MS, containsIcons = true, containsText = true, containsControls = true) ?: CONTROLS_MS)
        controls = false
    }
    // A double tap's sign goes by itself; a drag's goes as the finger is lifted.
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(hint, dragging) { if (hint != null && !dragging) { delay(650); hint = null } }
    androidx.activity.compose.BackHandler(panel != null || locked) { if (panel != null) panel = null else controls = true }

    // Time runs from left to right in every language, as on a tape deck.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(Modifier.fillMaxSize().background(Color.Black).testTag("videoPlayer")) {
            picture()
            Gestures(
                s, position, act, locked,
                // Locked, any touch brings the key that unlocks it, and never puts it away.
                onTap = { if (panel != null) panel = null else controls = locked || !controls; touched++ },
                onHint = { h, drag -> dragging = drag; if (h != null) hint = h },
            )
            hint?.let { HintView(it, Modifier.align(Alignment.Center)) }
            if (s.buffering && s.problem == null) AurixSpinner(Modifier.size(44.dp).align(Alignment.Center))
            if (s.problem != null) Problem(s, Modifier.align(Alignment.Center), act.again)
            val still = LocalUi.current.reduceMotion
            AnimatedVisibility(
                controls && hint == null || s.problem != null, Modifier.fillMaxSize(),
                enter = if (still) androidx.compose.animation.EnterTransition.None else fadeIn(androidx.compose.animation.core.tween(160)),
                exit = if (still) androidx.compose.animation.ExitTransition.None else fadeOut(androidx.compose.animation.core.tween(220)),
            ) {
                if (locked) Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                    Key(AurixIcons.Lock, tr(R.string.pv_unlock), Modifier.align(Alignment.CenterStart).padding(16.dp).size(56.dp).testTag("videoUnlock"), lit = true) { locked = false; touched++ }
                } else Controls(s, position, act, onLock = { locked = true }, onPanel = { panel = it }, onTouch = { touched++ })
            }
            AnimatedVisibility(panel != null, Modifier.align(Alignment.BottomEnd)) {
                // What it was while it goes.
                val shown = remember { panel }
                shown?.let { PanelView(it, s, act) { panel = null } }
            }
        }
    }
}

@Composable
private fun BoxScope.Gestures(s: VideoShown, position: () -> Long, act: VideoActions, locked: Boolean, onTap: () -> Unit, onHint: (Hint?, Boolean) -> Unit) {
    val shown by rememberUpdatedState(s)
    val tap by rememberUpdatedState(onTap)
    val say by rememberUpdatedState(onHint)
    val acts by rememberUpdatedState(act)
    val label = tr(R.string.video)
    Box(
        Modifier.matchParentSize().testTag("videoGestures").semantics { contentDescription = label }
            .pointerInput(locked) {
                if (locked) return@pointerInput
                val edge = 20.dp.toPx()
                var what: VideoDrag? = null
                var ok = false
                var start = Offset.Zero; var moved = Offset.Zero
                var fromMs = 0L; var toMs = 0L; var from = 0f
                detectDragGestures(
                    onDragStart = { at -> start = at; moved = Offset.Zero; what = null; ok = VideoGestures.starts(at.x, at.y, size.width.toFloat(), size.height.toFloat(), edge) && shown.problem == null },
                    onDragEnd = { if (ok && what == VideoDrag.SEEK) acts.seekTo(toMs); say(null, false) },
                    onDragCancel = { say(null, false) },
                ) { change, by ->
                    if (!ok) return@detectDragGestures
                    change.consume()
                    moved += by
                    val kind = what ?: VideoGestures.dragOf(start.x, size.width.toFloat(), moved.x, moved.y).also {
                        what = it
                        fromMs = position()
                        from = when (it) { VideoDrag.BRIGHTNESS -> acts.brightness(); VideoDrag.VOLUME -> acts.volume(); VideoDrag.SEEK -> 0f }
                    }
                    when (kind) {
                        VideoDrag.SEEK -> if (shown.durationMs > 0) { toMs = VideoGestures.seek(fromMs, moved.x, size.width.toFloat(), shown.durationMs); say(Hint.Seek(toMs, toMs - fromMs), true) } else ok = false
                        else -> {
                            val l = VideoGestures.level(from, moved.y, size.height.toFloat())
                            if (kind == VideoDrag.VOLUME) acts.setVolume(l) else acts.setBrightness(l)
                            say(Hint.Level(kind, l), true)
                        }
                    }
                }
            }
            .pointerInput(locked) {
                if (locked) detectTapGestures { tap() }
                else detectTapGestures(
                    onDoubleTap = { at ->
                        if (shown.problem == null) when (val t = VideoGestures.tapOf(at.x, size.width.toFloat())) {
                            VideoTap.PLAY -> acts.toggle()
                            else -> {
                                val by = if (t == VideoTap.BACK) -VideoGestures.STEP_MS else VideoGestures.STEP_MS
                                val from = position()
                                val to = (from + by).coerceIn(0, shown.durationMs.coerceAtLeast(0))
                                acts.seekTo(to); say(Hint.Seek(to, by), false)
                            }
                        }
                    },
                ) { tap() }
            },
    )
}

@Composable
private fun HintView(h: Hint, modifier: Modifier) {
    val lamp = Studio.lamp(MaterialTheme.colorScheme.primary)
    Column(
        modifier.clip(LocalUi.current.card).background(Studio.PANEL.copy(alpha = 0.88f)).padding(horizontal = 24.dp, vertical = 16.dp).testTag("videoHint"),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when (h) {
            is Hint.Seek -> {
                Text(formatTime(h.toMs), style = MaterialTheme.typography.headlineMedium, color = Studio.INK)
                Text((if (h.byMs < 0) "−" else "+") + formatTime(kotlin.math.abs(h.byMs)), style = MaterialTheme.typography.titleMedium, color = lamp)
            }
            is Hint.Level -> {
                val volume = h.kind == VideoDrag.VOLUME
                Icon(if (!volume) AurixIcons.Sun else if (h.level == 0f) AurixIcons.VolumeOff else AurixIcons.VolumeUp, tr(if (volume) R.string.volume else R.string.pv_brightness), Modifier.size(28.dp), tint = Studio.INK)
                Meter(h.level, lamp, Modifier.width(132.dp).height(8.dp))
            }
        }
    }
}

/** A level as a row of lamps, as on the DJ's console. */
@Composable
private fun Meter(level: Float, lamp: Color, modifier: Modifier) = Canvas(modifier) {
    val n = 16; val gap = 3.dp.toPx(); val w = (size.width - gap * (n - 1)) / n
    for (i in 0 until n) drawRoundRect(if (i < level * n) lamp else Studio.LED_OFF, Offset(i * (w + gap), 0f), Size(w, size.height), CornerRadius(w / 3))
}

@Composable
private fun Controls(s: VideoShown, position: () -> Long, act: VideoActions, onLock: () -> Unit, onPanel: (Panel) -> Unit, onTouch: () -> Unit) {
    val shade = Color.Black
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(120.dp).background(Brush.verticalGradient(listOf(shade.copy(alpha = 0.72f), Color.Transparent))))
        if (s.problem == null) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(200.dp).background(Brush.verticalGradient(listOf(Color.Transparent, shade.copy(alpha = 0.82f)))))
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Key(AurixIcons.ArrowBack, tr(R.string.back), Modifier.size(48.dp).testTag("videoBack"), onClick = act.back)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(s.title, style = MaterialTheme.typography.titleMedium, color = Studio.INK, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (s.channel.isNotBlank()) Text(s.channel, style = MaterialTheme.typography.bodySmall, color = Studio.QUIET, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (s.heights.size > 1 && !s.live) Key(AurixIcons.Settings, tr(R.string.quality), Modifier.size(48.dp).testTag("videoQuality")) { onPanel(Panel.QUALITY) }
                if (s.like.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    Key(AurixIcons.PlaylistPlay, tr(R.string.ov_like_this), Modifier.size(48.dp).testTag("videoLike")) { onPanel(Panel.LIKE) }
                }
            }
            if (s.problem == null && s.undecoded != null) Text(
                tr(R.string.pv_no_decoder, s.undecoded),
                Modifier.padding(top = 8.dp).clip(LocalUi.current.tile).background(Studio.PANEL).padding(horizontal = 14.dp, vertical = 10.dp).testTag("videoNotice").semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium, color = Studio.INK,
            )
            Spacer(Modifier.weight(1f))
            if (s.problem == null) {
                if (s.live) OnAir() else SeekBar(s.durationMs, position, { act.seekTo(it); onTouch() }, onTouch)
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Small(AurixIcons.Lock, tr(R.string.pv_lock), "videoLock") { onLock() }
                    Small(AurixIcons.Lyrics, tr(R.string.pv_subtitles), "videoSubtitles", lit = s.subtitles.any { it.selected }) { onPanel(Panel.SUBTITLES) }
                    if (s.sounds.size > 1) Small(AurixIcons.Headphones, tr(R.string.pv_audio_track), "videoSound") { onPanel(Panel.SOUND) }
                    Small(AurixIcons.Speed, tr(R.string.playback_speed_2), "videoSpeed", lit = s.speed != 1f) { onPanel(Panel.SPEED) }
                    Small(AurixIcons.AspectRatio, tr(if (s.fills) R.string.fit_video else R.string.pv_fill), "videoFill", lit = s.fills) { act.setFills(!s.fills); onTouch() }
                    Small(AurixIcons.Refresh, tr(R.string.pv_rotate), "videoTurn") { act.turn(); onTouch() }
                    if (s.canFloat) Small(AurixIcons.PictureInPicture, tr(R.string.floating), "videoFloat") { act.float() }
                }
            }
        }
        // The transport in the middle, under both thumbs.
        if (s.problem == null && !s.buffering) Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Key(AurixIcons.Previous, tr(R.string.widget_previous), Modifier.size(56.dp).testTag("videoPrevious"), enabled = s.hasPrevious) { act.previous(); onTouch() }
            Key(
                if (s.ended) AurixIcons.Refresh else if (s.playing) AurixIcons.Pause else AurixIcons.Play,
                tr(if (s.ended) R.string.pv_from_start else if (s.playing) R.string.widget_pause else R.string.widget_play),
                Modifier.size(76.dp).testTag("videoPlay"), lit = true,
            ) { act.toggle(); onTouch() }
            Key(AurixIcons.Next, tr(R.string.widget_next), Modifier.size(56.dp).testTag("videoNext"), enabled = s.hasNext) { act.next(); onTouch() }
        }
    }
}

/** A hardware key over the picture. [lit]: in the lamp's color. */
@Composable
private fun Key(icon: ImageVector, label: String, modifier: Modifier, lit: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val lamp = Studio.lamp(MaterialTheme.colorScheme.primary)
    Box(
        modifier.clip(LocalUi.current.key).background(if (lit) lamp else Studio.KEY.copy(alpha = if (enabled) 0.86f else 0.4f)).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(if (lit) 30.dp else 24.dp), tint = if (lit) Studio.inkOn(lamp) else Studio.INK.copy(alpha = if (enabled) 1f else 0.4f)) }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Small(icon: ImageVector, label: String, tag: String, lit: Boolean = false, onClick: () -> Unit) {
    val lamp = Studio.lamp(MaterialTheme.colorScheme.primary)
    Box(
        Modifier.weight(1f).widthIn(max = 72.dp).height(48.dp).clip(LocalUi.current.key).clickable(role = Role.Button, onClick = onClick).testTag(tag),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(23.dp), tint = if (lit) lamp else Studio.INK) }
}

/** The place in the video, as a fader. While it's drawn only the time changes; the video goes there as it's let go. */
@Composable
private fun SeekBar(durationMs: Long, position: () -> Long, onSeek: (Long) -> Unit, onTouch: () -> Unit) {
    var held by remember { mutableFloatStateOf(-1f) }
    val lamp = Studio.lamp(MaterialTheme.colorScheme.primary)
    val length by rememberUpdatedState(durationMs)
    val seek by rememberUpdatedState(onSeek)
    val touch by rememberUpdatedState(onTouch)
    fun share() = if (held >= 0) held else if (length > 0) (position().toFloat() / length).coerceIn(0f, 1f) else 0f
    val at = (share() * length).toLong()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(formatTime(at), style = MaterialTheme.typography.labelLarge, color = Studio.INK)
        Canvas(
            Modifier.weight(1f).height(48.dp).testTag("videoSeek")
                .semantics {
                    progressBarRangeInfo = ProgressBarRangeInfo(share(), 0f..1f)
                    stateDescription = "${formatTime(at)} / ${formatTime(length)}"
                    setProgress { seek((it.coerceIn(0f, 1f) * length).toLong()); true }
                }
                .pointerInput(Unit) { detectTapGestures { o -> if (length > 0) seek(((o.x / size.width).coerceIn(0f, 1f) * length).toLong()) } }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { held = (it.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = { if (length > 0 && held >= 0) seek((held * length).toLong()); held = -1f },
                        onDragCancel = { held = -1f },
                    ) { c, _ -> c.consume(); held = (c.position.x / size.width).coerceIn(0f, 1f); touch() }
                },
        ) {
            val y = size.height / 2; val h = 5.dp.toPx(); val x = share() * size.width
            drawRoundRect(Studio.INK.copy(alpha = 0.28f), Offset(0f, y - h / 2), Size(size.width, h), CornerRadius(h / 2))
            drawRoundRect(lamp, Offset(0f, y - h / 2), Size(x, h), CornerRadius(h / 2))
            val w = 14.dp.toPx(); val cap = 26.dp.toPx(); val left = (x - w / 2).coerceIn(0f, size.width - w)
            drawRoundRect(Studio.INK, Offset(left, y - cap / 2), Size(w, cap), CornerRadius(4.dp.toPx()))
            drawRoundRect(Studio.PANEL, Offset(left + w / 2 - 1.dp.toPx(), y - cap / 4), Size(2.dp.toPx(), cap / 2), CornerRadius(1.dp.toPx()))
        }
        Text(formatTime(durationMs), style = MaterialTheme.typography.labelLarge, color = Studio.QUIET)
    }
}

/** In the seek bar's place while it's on air: there's no going on or back in it. */
@Composable
private fun OnAir() = Row(Modifier.height(48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Box(Modifier.size(10.dp).clip(CircleShape).background(Studio.HOT))
    Text(tr(R.string.live), style = MaterialTheme.typography.labelLarge, color = Studio.INK)
}

@Composable
private fun Problem(s: VideoShown, modifier: Modifier, again: () -> Unit) {
    Column(
        modifier.padding(24.dp).widthIn(max = 420.dp).clip(LocalUi.current.card).background(Studio.PANEL).padding(24.dp).testTag("videoProblem").semantics { liveRegion = LiveRegionMode.Assertive },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(AurixIcons.Video, null, Modifier.size(34.dp), tint = Studio.QUIET)
        Text(
            when (s.problem) {
                VideoProblem.GONE -> tr(R.string.pv_gone)
                VideoProblem.ONLINE -> s.said?.takeIf { it.isNotBlank() } ?: tr(R.string.ov_failed)
                VideoProblem.NO_DECODER -> tr(R.string.pv_no_decoder, s.undecoded ?: tr(R.string.video))
                else -> tr(R.string.pv_damaged)
            },
            style = MaterialTheme.typography.bodyLarge, color = Studio.INK, textAlign = TextAlign.Center,
        )
        if (s.problem == VideoProblem.ONLINE) {
            val lamp = Studio.lamp(MaterialTheme.colorScheme.primary)
            Box(Modifier.heightIn(min = 48.dp).clip(LocalUi.current.key).background(lamp).clickable(role = Role.Button, onClick = again).padding(horizontal = 20.dp, vertical = 8.dp).testTag("videoAgain"), contentAlignment = Alignment.Center) {
                Text(tr(R.string.try_again), style = MaterialTheme.typography.labelLarge, color = Studio.inkOn(lamp))
            }
        }
    }
}

/** Subtitles, sound track or speed: a studio panel from the corner, over a picture that plays on. */
@Composable
private fun PanelView(p: Panel, s: VideoShown, act: VideoActions, close: () -> Unit) {
    val ui = LocalUi.current
    Column(
        Modifier.safeDrawingPadding().padding(12.dp).widthIn(max = 360.dp).fillMaxWidth().clip(ui.card).background(Studio.PANEL).padding(12.dp).testTag("videoPanel"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                tr(when (p) { Panel.SUBTITLES -> R.string.pv_subtitles; Panel.SOUND -> R.string.pv_audio_track; Panel.SPEED -> R.string.playback_speed_2; Panel.QUALITY -> R.string.quality; Panel.LIKE -> R.string.ov_like_this }),
                Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.titleMedium, color = Studio.INK,
            )
            Key(AurixIcons.Close, tr(R.string.close), Modifier.size(48.dp), onClick = close)
        }
        Column(Modifier.heightIn(max = 264.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            when (p) {
                Panel.SUBTITLES -> {
                    Choice(tr(R.string.off), s.subtitles.none { it.selected }) { act.noSubtitles(); close() }
                    s.subtitles.forEach { t -> Choice(t.label, t.selected) { t.pick(); close() } }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(ui.key).background(Studio.KEY).clickable(role = Role.Button) { close(); act.openSubtitles() }.padding(horizontal = 14.dp).testTag("videoSubtitleFile"),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(AurixIcons.Folder, null, Modifier.size(20.dp), tint = Studio.INK)
                        Text(tr(R.string.pv_subtitle_file), style = MaterialTheme.typography.labelLarge, color = Studio.INK)
                    }
                }
                Panel.SOUND -> s.sounds.forEach { t -> Choice(t.label, t.selected) { t.pick(); close() } }
                Panel.QUALITY -> {
                    Choice(tr(R.string.automatic_plain), s.height == null) { act.setHeight(null); close() }
                    s.heights.forEach { h -> Choice("${h}p", s.height == h) { act.setHeight(h); close() } }
                }
                Panel.LIKE -> s.like.forEach { v ->
                    Row(
                        Modifier.fillMaxWidth().clip(ui.key).clickable(role = Role.Button) { close(); act.play(v) }.padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        com.aurix.studio.ui.components.Artwork(v.picture, Modifier.width(104.dp).height(59.dp), ui.key, size = 320, placeholderIcon = AurixIcons.Video)
                        Column(Modifier.weight(1f)) {
                            Text(v.title, style = MaterialTheme.typography.bodyMedium, color = Studio.INK, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(listOf(v.channel, if (v.seconds > 0) formatTime(v.seconds * 1000) else "").filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = Studio.QUIET, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Panel.SPEED -> SPEEDS.forEach { v -> Choice(speedText(v), s.speed == v) { act.setSpeed(v); close() } }
            }
        }
    }
}

internal fun speedText(v: Float): String = (if (v == v.toInt().toFloat()) v.toInt().toString() else v.toString()) + "×"

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    val lamp = Studio.lamp(MaterialTheme.colorScheme.primary)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(LocalUi.current.key).background(if (selected) Studio.KEY_LIT else Color.Transparent)
            .selectable(selected, role = Role.RadioButton, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(if (selected) lamp else Studio.LED_OFF))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = Studio.INK, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
