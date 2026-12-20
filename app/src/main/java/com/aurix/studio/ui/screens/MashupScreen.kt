package com.aurix.studio.ui.screens

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aurix.studio.R
import com.aurix.studio.data.ModelStore
import com.aurix.studio.data.innertube.SearchFilter
import com.aurix.studio.data.model.Song
import com.aurix.studio.data.model.SongItem
import com.aurix.studio.data.model.formatDuration
import com.aurix.studio.playback.mashup.MadePart
import com.aurix.studio.playback.mashup.Mashup
import com.aurix.studio.playback.mashup.MashupLength
import com.aurix.studio.playback.mashup.MashupMaker
import com.aurix.studio.playback.mashup.MashupOf
import com.aurix.studio.playback.mashup.MashupStage
import com.aurix.studio.playback.mashup.MashupState
import com.aurix.studio.playback.mashup.Part
import com.aurix.studio.tr
import com.aurix.studio.ui.LocalNavigator
import com.aurix.studio.ui.Routes
import com.aurix.studio.ui.components.Artwork
import com.aurix.studio.ui.components.PrismButton
import com.aurix.studio.ui.components.PrismChip
import com.aurix.studio.ui.components.PrismOutlinedButton
import com.aurix.studio.ui.components.PrismProgressBar
import com.aurix.studio.ui.components.PrismSheet
import com.aurix.studio.ui.components.PrismTextButton
import com.aurix.studio.ui.components.SearchField
import com.aurix.studio.ui.components.SubPage
import com.aurix.studio.ui.theme.LocalContainer
import com.aurix.studio.ui.theme.LocalUi
import com.aurix.studio.ui.theme.PrismIcons
import com.aurix.studio.ui.theme.Studio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** What the mashup page shows. */
data class MashupScreenState(
    val first: Song? = null,
    val second: Song? = null,
    val length: MashupLength = MashupLength.SONG,
    val state: MashupState = MashupState.Idle,
    val made: List<Mashup> = emptyList(),
    /** The size of what has to be downloaded first ("60 MB download, …"), or null when it's all here. */
    val download: String? = null,
) {
    val ready: Boolean get() = first != null && second != null && first.id != second.id && state !is MashupState.Working
}

class MashupScreenActions(
    val pick: (first: Boolean) -> Unit = {},
    val setLength: (MashupLength) -> Unit = {},
    val make: () -> Unit = {},
    val stop: () -> Unit = {},
    val play: (Mashup) -> Unit = {},
    val seek: (Float) -> Unit = {},
    val save: (Mashup) -> Unit = {},
    val share: (Mashup) -> Unit = {},
    val video: (Mashup) -> Unit = {},
    val delete: (Mashup) -> Unit = {},
)

/** The AI DJ's mashups: pick two songs, and it makes one of them. */
@Composable
fun MashupScreen(bottomPadding: Dp) {
    val c = LocalContainer.current
    val nav = LocalNavigator.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by c.mashups.state.collectAsState()
    val made by c.mashups.made.collectAsState()
    val models by c.models.states.collectAsState()
    // The song playing is the likeliest first one.
    var first by remember { mutableStateOf(c.player.currentSong.value?.takeIf(c.sing::canSing)) }
    var second by remember { mutableStateOf<Song?>(null) }
    var length by rememberSaveable { mutableStateOf(MashupLength.SONG) }
    var picking by remember { mutableStateOf<Boolean?>(null) }
    val needs = remember(models) { c.mashups.needs.takeIf { it.isNotEmpty() }?.let { ModelStore.Model.sizeText(*it.toTypedArray()) } }
    val sound = rememberMadeSound()
    KeepAwake(state is MashupState.Working)
    MashupScreenContent(
        MashupScreenState(first, second, length, state, made, needs),
        MashupScreenActions(
            pick = { picking = it },
            setLength = { length = it },
            make = { val a = first; val b = second; if (a != null && b != null) { sound.stop(); c.mashups.make(a, b, length) } },
            stop = { c.mashups.stop() },
            play = { m -> if (c.player.isPlaying.value && sound.playing != m.id) c.player.togglePlay(); sound.toggle(m.id, c.mashups.fileOf(m)) },
            seek = sound::seek,
            save = { m -> scope.launch { saveMade(context, c.mashups.fileOf(m), m.title, video = false) } },
            share = { m -> shareMade(context, c.mashups.fileOf(m), m.title, "audio/mp4") },
            video = { m -> sound.stop(); nav.go(Routes.videoDj(m.id)) },
            delete = { m -> if (sound.id == m.id) sound.stop(); c.videoDj.fileOf(m).delete(); c.mashups.delete(m) },
        ),
        bottomPadding, sound.id, sound.playing != null, sound::share,
    )
    picking?.let { isFirst ->
        SongPickSheet(onPick = { s -> if (isFirst) first = s else second = s; picking = null }) { picking = null }
    }
}

@Composable
internal fun MashupScreenContent(
    s: MashupScreenState, act: MashupScreenActions, bottomPadding: Dp,
    /** The mashup on the player here, whether it's playing, and how far it is (read as it's drawn). */
    soundOf: String? = null, sounding: Boolean = false, played: () -> Float = { 0f },
) {
    val ui = LocalUi.current
    SubPage(tr(R.string.mashup_title), bottomPadding, Modifier.testTag("mashupScreen"), subtitle = tr(R.string.mashup_info), horizontalPadding = 16.dp, spacing = ui.gap(14.dp)) {
        item(key = "bench") { Bench(s, act) }
        when (val st = s.state) {
            is MashupState.Working -> item(key = "work") { Work(st, act.stop) }
            else -> item(key = "ask") { Ask(s, act) }
        }
        item(key = "line") { Text(tr(R.string.mashup_yours), Modifier.padding(top = ui.gap(10.dp)), style = MaterialTheme.typography.titleLarge) }
        if (s.made.isEmpty()) item(key = "none") { Faint(tr(R.string.mashup_none)) }
        items(s.made, key = { it.id }) { m -> MadeCard(m, act, soundOf == m.id, sounding && soundOf == m.id, played) }
        item(key = "rights") { Faint(tr(R.string.rights_note)) }
    }
}

/** The two songs side by side on the bench, each under its own lamp. */
@Composable
private fun Bench(s: MashupScreenState, act: MashupScreenActions) {
    val ui = LocalUi.current
    val accent = MaterialTheme.colorScheme.primary
    val enabled = s.state !is MashupState.Working
    Row(
        Modifier.fillMaxWidth().clip(ui.card).background(Studio.PANEL).border(1.dp, Studio.EDGE, ui.card).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Slot(s.first, tr(R.string.mashup_first), Studio.lamp(accent), enabled, Modifier.weight(1f).testTag("mashupFirst")) { act.pick(true) }
        Slot(s.second, tr(R.string.mashup_second), Studio.secondLamp(accent), enabled, Modifier.weight(1f).testTag("mashupSecond")) { act.pick(false) }
    }
}

@Composable
private fun Slot(song: Song?, name: String, lamp: Color, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val ui = LocalUi.current
    Column(
        modifier.clip(ui.key).clickable(enabled, onClickLabel = tr(R.string.change), role = Role.Button, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.fillMaxWidth().widthIn(max = 260.dp).aspectRatio(1f).clip(ui.key).background(Studio.WELL).border(2.dp, if (song != null) lamp else Studio.EDGE, ui.key), contentAlignment = Alignment.Center) {
            if (song != null) Artwork(LocalContainer.current.covers.art(song), Modifier.fillMaxSize(), shape = ui.key)
            else Icon(PrismIcons.Add, null, Modifier.size(34.dp), tint = lamp)
        }
        Text(song?.title ?: name, style = MaterialTheme.typography.titleSmall, color = Studio.INK, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(song?.artistText ?: "", style = MaterialTheme.typography.bodySmall, color = Studio.QUIET, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** How long, and go. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Ask(s: MashupScreenState, act: MashupScreenActions) {
    val ui = LocalUi.current
    Column(verticalArrangement = Arrangement.spacedBy(ui.gap(12.dp))) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((l, words) in listOf(MashupLength.REEL to R.string.mashup_reel, MashupLength.SONG to R.string.mashup_song, MashupLength.LONG to R.string.mashup_long))
                PrismChip(s.length == l, { act.setLength(l) }, tr(words))
        }
        (s.state as? MashupState.Failed)?.let { f ->
            Text(f.message, Modifier.testTag("mashupFailed").semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
        PrismButton(act.make, Modifier.fillMaxWidth().testTag("mashupMake"), enabled = s.ready) { Named(PrismIcons.Blend, tr(R.string.mashup_make)) }
        s.download?.let { Faint(tr(R.string.mashup_download, it)) }
        Faint(tr(R.string.mashup_keep_open))
    }
}

/** What's being done now: each stage, the one in hand with how far it really is. */
@Composable
private fun Work(w: MashupState.Working, stop: () -> Unit) {
    val ui = LocalUi.current
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().testTag("mashupWork"), verticalArrangement = Arrangement.spacedBy(ui.gap(10.dp))) {
        for (stage in MashupStage.entries) {
            val now = stage == w.stage
            val past = stage < w.stage
            Column(if (now) Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite } else Modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                        if (past) Icon(PrismIcons.Check, null, Modifier.size(18.dp), tint = scheme.onSurface)
                        else Canvas(Modifier.size(8.dp)) { drawCircle(scheme.onSurface.copy(alpha = if (now) 1f else 0.3f)) }
                    }
                    Text(tr(stage.words), style = if (now) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium, color = if (now || past) scheme.onSurface else scheme.onSurfaceVariant)
                }
                if (now) PrismProgressBar({ w.done }, Modifier.padding(start = 30.dp), height = 6.dp)
            }
        }
        Faint(tr(R.string.mashup_keep_open))
        PrismTextButton(stop, Modifier.testTag("mashupStop")) { Text(tr(R.string.cancel)) }
    }
}

private val MashupStage.words: Int get() = when (this) {
    MashupStage.GETTING -> R.string.mashup_stage_getting
    MashupStage.LISTENING -> R.string.mashup_stage_listening
    MashupStage.VOICES -> R.string.mashup_stage_voices
    MashupStage.MIXING -> R.string.mashup_stage_mixing
}

/** A mashup that's been made: how it's laid out, and what to do with it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MadeCard(m: Mashup, act: MashupScreenActions, here: Boolean, playing: Boolean, played: () -> Float) {
    val ui = LocalUi.current
    val lamp = Studio.lamp(MaterialTheme.colorScheme.primary)
    Column(
        Modifier.fillMaxWidth().clip(ui.card).background(Studio.PANEL).border(1.dp, Studio.EDGE, ui.card).padding(14.dp).testTag("mashup-${m.id}"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(52.dp).clip(ui.key).background(lamp).clickable(role = Role.Button) { act.play(m) }
                    .semantics { contentDescription = tr(if (playing) R.string.widget_pause else R.string.widget_play) },
                contentAlignment = Alignment.Center,
            ) { Icon(if (playing) PrismIcons.Pause else PrismIcons.Play, null, Modifier.size(26.dp), tint = Studio.inkOn(lamp)) }
            Column(Modifier.weight(1f)) {
                Text(m.title, style = MaterialTheme.typography.titleMedium, color = Studio.INK, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(formatDuration(m.seconds.toInt()), style = MaterialTheme.typography.bodySmall, color = Studio.QUIET)
            }
        }
        Weave(m, if (here) played else null, act.seek)
        if (m.turns) Text(tr(R.string.mashup_turns), style = MaterialTheme.typography.bodySmall, color = Studio.QUIET)
        if (m.rough) Text(tr(R.string.mashup_rough), style = MaterialTheme.typography.bodySmall, color = Studio.QUIET)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PanelKey(PrismIcons.Video, tr(R.string.video_dj)) { act.video(m) }
            if (android.os.Build.VERSION.SDK_INT >= 29) PanelKey(PrismIcons.Download, tr(R.string.save)) { act.save(m) }
            PanelKey(PrismIcons.Share, tr(R.string.share)) { act.share(m) }
            PanelKey(PrismIcons.Delete, tr(R.string.delete)) { act.delete(m) }
        }
    }
}

/**
 * How the mashup is put together, as it really is: a lane for each song, its music as the broad band and its voice as the
 * bright line on top. Tapping it goes there in the one that's playing.
 */
@Composable
internal fun Weave(m: Mashup, played: (() -> Float)?, seek: (Float) -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val lamps = listOf(Studio.lamp(accent), Studio.secondLamp(accent))
    Canvas(
        Modifier.fillMaxWidth().height(60.dp).clearAndSetSemantics { }
            .then(if (played != null) Modifier.pointerInput(m.id) { detectTapGestures { seek(it.x / size.width) } } else Modifier),
    ) {
        val lane = (size.height - 8.dp.toPx()) / 2
        val line = 5.dp.toPx()
        val r = CornerRadius(3.dp.toPx())
        for (first in listOf(true, false)) {
            val top = if (first) 0f else lane + 8.dp.toPx()
            val lamp = lamps[if (first) 0 else 1]
            drawRoundRect(Studio.WELL, Offset(0f, top), Size(size.width, lane), r)
            m.parts.forEachIndexed { i, p ->
                val (music, voice) = heard(p.part, first)
                if (!music && !voice) return@forEachIndexed
                val a = (p.atSec / m.seconds * size.width).toFloat()
                val b = ((m.parts.getOrNull(i + 1)?.atSec ?: m.seconds) / m.seconds * size.width).toFloat()
                val w = (b - a - 1.5.dp.toPx()).coerceAtLeast(1f)
                if (music) drawRoundRect(lamp.copy(alpha = 0.38f), Offset(a, top + line + 2.dp.toPx()), Size(w, lane - line - 2.dp.toPx()), r)
                if (voice) drawRoundRect(lamp, Offset(a, top), Size(w, line), r)
            }
        }
        if (played != null) { val x = played() * size.width; drawLine(Studio.INK, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx()) }
    }
}

/** Whether a song's music and its voice are heard in [part]. */
internal fun heard(part: Part, first: Boolean): Pair<Boolean, Boolean> = when (part) {
    Part.FIRST -> first to first
    Part.SECOND -> !first to !first
    Part.SECOND_OVER_FIRST -> first to !first
    Part.FIRST_OVER_SECOND -> !first to first
}

/** A key on a studio panel. */
@Composable
internal fun PanelKey(icon: ImageVector, text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.heightIn(min = 48.dp).clip(LocalUi.current.key).background(Studio.KEY).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = Studio.INK)
        Text(text, style = MaterialTheme.typography.labelLarge, color = Studio.INK)
    }
}

@Composable
internal fun Named(icon: ImageVector, text: String) {
    Icon(icon, null, Modifier.size(18.dp))
    Spacer(Modifier.size(8.dp))
    Text(text, textAlign = TextAlign.Center)
}

@Composable
internal fun Faint(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** Picks a song: what's been played and liked, or a search. */
@Composable
private fun SongPickSheet(onPick: (Song) -> Unit, onDismiss: () -> Unit) {
    val c = LocalContainer.current
    val recent by c.library.recent.collectAsState(emptyList())
    val liked by c.library.likedShown.collectAsState()
    val files by c.localMusic.tracks.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var again by remember { mutableStateOf(0) }
    // null: looking.
    val found by produceState<Result<List<Song>>?>(Result.success(emptyList()), query, again) {
        val words = query.trim()
        if (words.isEmpty()) { value = Result.success(emptyList()); return@produceState }
        value = null
        delay(350)
        value = withContext(Dispatchers.IO) {
            try { Result.success(c.ytm.search(words, SearchFilter.SONGS).items.filterIsInstance<SongItem>().map { it.song }) }
            catch (e: CancellationException) { throw e } catch (t: Throwable) { Result.failure(t) }
        }
    }
    val own = remember(recent, liked, files, query) {
        val words = query.trim()
        (recent + liked + files.map { it.song }).distinctBy { it.id }.filter(c.sing::canSing)
            .filter { words.isEmpty() || it.title.contains(words, true) || it.artistText.contains(words, true) }.take(if (words.isEmpty()) 60 else 5)
    }
    PrismSheet(onDismiss) { _ ->
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.9f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SearchField(query, tr(R.string.tv_search_hint), { query = it }, Modifier.testTag("mashupSearch"), container = MaterialTheme.colorScheme.surfaceContainerHigh)
            val result = found
            val all = (own + result?.getOrNull().orEmpty()).distinctBy { it.id }
            LazyColumn(Modifier.weight(1f)) {
                items(all, key = { it.id }) { s -> PickRow(s) { onPick(s) } }
                when {
                    result == null -> item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
                    result.isFailure -> item { PrismTextButton({ again++ }) { Text(tr(R.string.try_again)) } }
                    all.isEmpty() -> item { Box(Modifier.padding(vertical = 24.dp)) { Faint(tr(if (query.isBlank()) R.string.tv_search_hint else R.string.nothing_found)) } }
                }
            }
        }
    }
}

@Composable
private fun PickRow(s: Song, onClick: () -> Unit) {
    val ui = LocalUi.current
    Row(
        Modifier.fillMaxWidth().clip(ui.key).clickable(role = Role.Button, onClick = onClick).padding(vertical = ui.gap(7.dp), horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Artwork(LocalContainer.current.covers.art(s), Modifier.size(48.dp), shape = ui.songArt)
        Column(Modifier.weight(1f)) {
            Text(s.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(s.artistText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (s.durationSec > 0) Text(formatDuration(s.durationSec), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Plays a made mashup here on the page, apart from the app's own player. */
@Stable
internal class MadeSound {
    private var player: MediaPlayer? = null
    var id by mutableStateOf<String?>(null)
        private set
    /** The one playing now (null: paused, or none). */
    var playing by mutableStateOf<String?>(null)
        private set
    private var now by mutableFloatStateOf(0f)

    fun share(): Float = now

    fun toggle(of: String, file: File) {
        val p = player
        if (p != null && id == of) {
            if (playing != null) { p.pause(); playing = null } else { p.start(); playing = of }
            return
        }
        stop()
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                setDataSource(file.path)
                setOnCompletionListener { playing = null; seekTo(0); now = 0f }
                prepare()
                start()
            }
        }.getOrNull()
        if (player != null) { id = of; playing = of }
    }

    fun seek(share: Float) { player?.let { it.seekTo((it.duration * share.coerceIn(0f, 1f)).toInt()); tick() } }
    fun tick() { player?.let { now = runCatching { it.currentPosition.toFloat() / it.duration.coerceAtLeast(1) }.getOrDefault(0f) } }
    fun stop() { player?.release(); player = null; id = null; playing = null; now = 0f }
}

@Composable
internal fun rememberMadeSound(): MadeSound {
    val s = remember { MadeSound() }
    LaunchedEffect(s.playing) { while (s.playing != null) { s.tick(); delay(60) } }
    DisposableEffect(s) { onDispose { s.stop() } }
    // The app's own music starting again ends this.
    val c = LocalContainer.current
    val music by c.player.isPlaying.collectAsState()
    LaunchedEffect(music) { if (music && s.playing != null) { delay(400); if (c.player.isPlaying.value) s.stop() } }
    return s
}

/** Keeps the screen on while [on]. */
@Composable
internal fun KeepAwake(on: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, on) {
        if (on) view.keepScreenOn = true
        onDispose { if (on) view.keepScreenOn = false }
    }
}

internal suspend fun saveMade(context: Context, file: File, name: String, video: Boolean) {
    val ok = withContext(Dispatchers.IO) { MashupMaker.keep(context, file, name, video) }
    Toast.makeText(context, tr(if (ok) R.string.made_saved else R.string.made_not_saved), Toast.LENGTH_LONG).show()
}

internal fun shareMade(context: Context, file: File, name: String, mime: String) {
    runCatching {
        val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.share", file, name.replace(Regex("[\\\\/:*?\"<>|]"), " ").take(80) + "." + file.extension)
        val send = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, uri)
        context.startActivity(Intent.createChooser(send, name))
    }
}

/** Something to draw the page with: a made mashup with every kind of part. */
internal fun sampleMashup(id: String = "demo", turns: Boolean = false) = Mashup(
    id, 0, MashupOf("a", "First song", "One"), MashupOf("b", "Second song", "Two"), 96.0, List(49) { it * 2.0 },
    listOf(MadePart(0.0, Part.FIRST), MadePart(32.0, Part.SECOND_OVER_FIRST), MadePart(48.0, Part.SECOND), MadePart(80.0, Part.FIRST_OVER_SECOND)), turns,
)
