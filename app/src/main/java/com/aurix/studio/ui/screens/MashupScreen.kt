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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.key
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
import androidx.compose.ui.semantics.heading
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
import com.aurix.studio.playback.mashup.BeatFit
import com.aurix.studio.playback.mashup.KeyFit
import com.aurix.studio.playback.mashup.Mashup
import com.aurix.studio.playback.mashup.MashupComparison
import com.aurix.studio.playback.mashup.MashupLength
import com.aurix.studio.playback.mashup.MashupMaker
import com.aurix.studio.playback.mashup.MashupMatch
import com.aurix.studio.playback.mashup.MashupPick
import com.aurix.studio.playback.mashup.MashupPicksState
import com.aurix.studio.playback.mashup.MashupStage
import com.aurix.studio.playback.mashup.MashupState
import com.aurix.studio.playback.mashup.Part
import com.aurix.studio.tr
import com.aurix.studio.ui.LocalNavigator
import com.aurix.studio.ui.Routes
import com.aurix.studio.ui.components.Artwork
import com.aurix.studio.ui.components.AurixButton
import com.aurix.studio.ui.components.AurixChip
import com.aurix.studio.ui.components.AurixProgressBar
import com.aurix.studio.ui.components.AurixSheet
import com.aurix.studio.ui.components.AurixTextButton
import com.aurix.studio.ui.components.SearchField
import com.aurix.studio.ui.components.SubPage
import com.aurix.studio.ui.theme.LocalContainer
import com.aurix.studio.ui.theme.LocalUi
import com.aurix.studio.ui.theme.AurixIcons
import com.aurix.studio.ui.theme.Studio
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the mashup page shows. */
data class MashupScreenState(
    val songs: List<Song> = emptyList(),
    val length: MashupLength = MashupLength.SONG,
    val state: MashupState = MashupState.Idle,
    val made: List<Mashup> = emptyList(),
    /** The size of what has to be downloaded first ("60 MB download, …"), or null when it's all here. */
    val download: String? = null,
    /** How the songs go together (null until enough are picked). */
    val comparison: MashupComparison? = null,
) {
    // At least 2 songs are needed, more are optional
    val ready: Boolean get() = songs.size >= 2 && songs.distinctBy { it.id }.size >= 2 && state !is MashupState.Working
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

/** The AI DJ's mashups: pick songs, at least 2, more are optional, and it makes one of them. */
@Composable
fun MashupScreen(bottomPadding: Dp) {
    val c = LocalContainer.current
    val nav = LocalNavigator.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by c.mashups.state.collectAsState()
    val made by c.mashups.made.collectAsState()
    val models by c.models.states.collectAsState()
    // Songs list persisted across configurations, initialized from state or empty
    var songs by rememberSaveable { mutableStateOf<List<Song>>(state.mashups.needs.takeIf { it.isNotEmpty() }?.mapNull { null } ?: emptyList()) }
    var length by rememberSaveable { mutableStateOf(MashupLength.SONG) }
    // Which song is being picked (index into songs list, null: none). The page opens on the first one's, once.
    var picking by rememberSaveable { mutableStateOf<Int?>(null) }
    var opened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (!opened) { opened = true; if (state !is MashupState.Working) picking = 0 } }
    val comparison = produceState<MashupComparison?>(null) {
        value = null
        val candidateSongs = songs.isNotEmpty() ? songs : (state.mashups.needs.takeIf { it.isNotEmpty() }?.mapNull { null } ?: emptyList())
        if (candidateSongs.isNotEmpty() && candidateSongs.firstOrNull() != null) {
            c.mashupPicks.compare(candidateSongs.firstOrNull(), null).collect { value = it }
        }
    }
    val needs = remember(models) { c.mashups.needs.takeIf { it.isNotEmpty() }?.let { ModelStore.Model.sizeText(*it.toTypedArray()) } }
    val sound = rememberMadeSound()
    KeepAwake(state is MashupState.Working)
    MashupScreenContent(
        MashupScreenState(songs, length, state, made, needs, comparison),
        MashupScreenActions(
            pick = { isFirst ->
                // Map boolean to slot index: true = slot 0 (first), false = slot 1 (second)
                picking = if (isFirst) 0 else 1
            },
            setLength = { length = it },
            make = { if (songs.size >= 2) { sound.stop(); c.mashups.make(songs.toList(), length) } },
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
    picking?.let { idx ->
        key(idx) {
            SongPickSheet(
                goesWith = if (idx == 0) null else songs.getOrNull(idx - 1),
                onPick = { s ->
                    var newSongs = songs.toMutableList()
                    if (idx < newSongs.size) {
                        newSongs[idx] = s
                    } else {
                        newSongs.add(s)
                    }
                    // Ensure at least 2 songs, allow more
                    while (newSongs.size < 2) newSongs.add(null)
                    songs.value = newSongs
                },
            ) { if (picking == idx) picking = null }
        }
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
        if (s.comparison != null && s.state !is MashupState.Working) item(key = "match") { MatchPanel(s.comparison) }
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

/** Songs side by side on the bench, each under its own lamp. */
@Composable
private fun Bench(s: MashupScreenState, act: MashupScreenActions) {
    val ui = LocalUi.current
    val accent = MaterialTheme.colorScheme.primary
    val enabled = s.state !is MashupState.Working
    Row(
        Modifier.fillMaxWidth().clip(ui.card).background(Studio.PANEL).border(1.dp, Studio.EDGE, ui.card).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Show first two songs (or placeholders if fewer than 2)
        for (i in 0..1) {
            val song = if (i < s.songs.size) s.songs[i] else null
            // Map slot index to boolean: 0 = first (true), 1 = second (false)
            val isFirst = (i == 0)
            Slot(song, tr(R.string.mashup_first + when (i) { 0 -> ""; 1 -> "2"; else -> "" }), 
                Studio.lamp(accent), enabled, Modifier.weight(1f).testTag("mashupFirst${i}")) { act.pick(isFirst) }
        }
        // If fewer than 2 songs, show placeholder for missing one
        if (s.songs.size < 2) {
            Slot(null, tr(R.string.mashup_second), Studio.secondLamp(accent), enabled, Modifier.weight(1f).testTag("mashupPlaceholder")) { act.pick(false) }
        }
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
            else Icon(AurixIcons.Add, null, Modifier.size(29.dp), tint = lamp)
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
                AurixChip(s.length == l, { act.setLength(l) }, tr(words))
        }
        (s.state as? MashupState.Failed)?.let { f ->
            Text(f.message, Modifier.testTag("mashupFailed").semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
        AurixButton(act.make, Modifier.fillMaxWidth().testTag("mashupMake"), enabled = s.ready) { Named(AurixIcons.Blend, tr(R.string.mashup_make)) }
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
                        if (past) Icon(AurixIcons.Check, null, Modifier.size(18.dp), tint = scheme.onSurface)
                        else Canvas(Modifier.size(8.dp)) { drawCircle(scheme.onSurface.copy(alpha = if (now) 1f else 0.3f)) }
                    }
                    Text(tr(stage.words), style = if (now) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium, color = if (now || past) scheme.onSurface else scheme.onSurfaceVariant)
                }
                if (now) AurixProgressBar({ w.done }, Modifier.padding(start = 30.dp), height = 6.dp)
            }
        }
        Faint(tr(R.string.mashup_keep_open))
        AurixTextButton(stop, Modifier.testTag("mashupStop")) { Text(tr(R.string.cancel)) }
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
            ) { Icon(if (playing) AurixIcons.Pause else AurixIcons.Play, null, Modifier.size(26.dp), tint = Studio.inkOn(lamp)) }
            Column(Modifier.weight(1f)) {
                Text(m.title, style = MaterialTheme.typography.titleMedium, color = Studio.INK, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(formatDuration(m.seconds.toInt()), style = MaterialTheme.typography.bodySmall, color = Studio.QUIET)
            }
        }
        Weave(m, if (here) played else null, act.seek)
        if (m.turns) Text(tr(R.string.mashup_turns), style = MaterialTheme.typography.bodySmall, color = Studio.QUIET)
        if (m.rough) Text(tr(R.string.mashup_rough), style = MaterialTheme.typography.bodySmall, color = Studio.QUIET)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PanelKey(AurixIcons.Video, tr(R.string.video_dj)) { act.video(m) }
            if (android.os.Build.VERSION.SDK_INT >= 29) PanelKey(AurixIcons.Download, tr(R.string.save)) { act.save(m) }
            PanelKey(AurixIcons.Share, tr(R.string.share)) { act.share(m) }
            PanelKey(AurixIcons.Delete, tr(R.string.delete)) { act.delete(m) }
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

/** What the song picker shows. */
data class SongPickState(
    /** The first song, when the second one is being picked. */
    val goesWith: Song? = null,
    val query: String = "",
    val playing: Song? = null,
    val own: List<Song> = emptyList(),
    /** What the search found (null: looking). */
    val found: Result<List<Song>>? = Result.success(emptyList()),
    val picks: MashupPicksState? = null,
    /** The song tapped, with how it goes with the first one: nothing is picked until that's confirmed. */
    val considering: Song? = null,
    val comparison: MashupComparison? = null,
)

class SongPickActions(
    val search: (String) -> Unit = {}, val again: () -> Unit = {}, val tap: (Song) -> Unit = {},
    val use: (Song) -> Unit = {}, val back: () -> Unit = {},
)

/** Picks a song: what's been played and liked, or a search; for the second song, first those that go with the first. */
@Composable
private fun SongPickSheet(goesWith: Song?, onPick: (Song) -> Unit, onDismiss: () -> Unit) {
    val c = LocalContainer.current
    val recent by c.library.recent.collectAsState(emptyList())
    val liked by c.library.likedShown.collectAsState()
    val files by c.localMusic.tracks.collectAsState()
    val current by c.player.currentSong.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var again by remember { mutableStateOf(0) }
    var considering by remember { mutableStateOf<Song?>(null) }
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
    val picks by produceState<MashupPicksState?>(null, goesWith) {
        if (goesWith != null) { value = MashupPicksState(); c.mashupPicks.forSong(goesWith).collect { value = it } }
    }
    val comparison by produceState<MashupComparison?>(null, goesWith, considering) {
        value = null
        val b = considering
        if (goesWith != null && b != null) c.mashupPicks.compare(goesWith, b).collect { value = it }
    }
    val own = remember(recent, liked, files, query) {
        val words = query.trim()
        (recent + liked + files.map { it.song }).distinctBy { it.id }.filter(c.sing::canSing)
            .filter { words.isEmpty() || it.title.contains(words, true) || it.artistText.contains(words, true) }.take(if (words.isEmpty()) 60 else 5)
    }
    AurixSheet(onDismiss) { _ ->
        SongPickContent(
            SongPickState(goesWith, query, current?.takeIf { c.sing.canSing(it) && it.id != goesWith?.id }, own, found, picks, considering, comparison),
            SongPickActions({ query = it }, { again++ }, { s -> if (goesWith == null) onPick(s) else considering = s }, onPick, { considering = null }),
            Modifier.fillMaxHeight(0.9f),
        )
    }
}

@Composable
internal fun SongPickContent(s: SongPickState, act: SongPickActions, modifier: Modifier = Modifier) {
    val first = s.goesWith
    val second = s.considering
    if (first != null && second != null) { Consider(first, second, s.comparison, act, modifier); return }
    val words = s.query.isNotBlank()
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            if (first == null) tr(R.string.mashup_pick_first) else tr(R.string.mashup_pick_second, first.title),
            Modifier.testTag("mashupPickTitle").semantics { heading() }, style = MaterialTheme.typography.titleLarge, maxLines = 3, overflow = TextOverflow.Ellipsis,
        )
        SearchField(s.query, tr(R.string.search), act.search, Modifier.testTag("mashupSearch"), container = MaterialTheme.colorScheme.surfaceContainerHigh)
        LazyColumn(Modifier.weight(1f, fill = false)) {
            if (words) {
                val all = (s.own + s.found?.getOrNull().orEmpty()).filter { it.id != first?.id }.distinctBy { it.id }
                items(all, key = { it.id }) { PickRow(it) { act.tap(it) } }
                when {
                    s.found == null -> item { Looking() }
                    s.found.isFailure -> item { AurixTextButton(act.again) { Text(tr(R.string.try_again)) } }
                    all.isEmpty() -> item { Box(Modifier.padding(vertical = 24.dp)) { Faint(tr(R.string.nothing_found)) } }
                }
                return@LazyColumn
            }
            if (first == null) s.playing?.let { p ->
                item(key = "playing") { PickHeading(tr(R.string.now_playing)) }
                item(key = "now:" + p.id) { PickRow(p) { act.tap(p) } }
            }
            val shown = HashSet<String>()
            s.picks?.let { p ->
                item(key = "goes") { PickHeading(tr(R.string.mashup_goes_with)) }
                if (p.working) item(key = "reading") { Row(Modifier.padding(vertical = 6.dp).testTag("mashupReading"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp); Faint(tr(R.string.mashup_reading)) } }
                else if (p.picks.isEmpty()) item(key = "noPicks") { Faint(tr(R.string.mashup_no_picks)) }
                else if (p.waiting > 0) item(key = "waiting") { Faint(tr(R.string.mashup_waiting)) }
                val best = p.picks.take(SUGGESTED)
                shown += best.map { it.song.id }
                items(best, key = { "goes:" + it.song.id }) { m -> PickRow(m.song, m) { act.tap(m.song) } }
            }
            val mine = s.own.filter { it.id != first?.id && it.id !in shown && (first != null || it.id != s.playing?.id) }
            if (mine.isNotEmpty()) item(key = "mine") { PickHeading(tr(R.string.mashup_from_you)) }
            items(mine, key = { "mine:" + it.id }) { PickRow(it) { act.tap(it) } }
            if (mine.isEmpty() && s.picks == null && s.playing == null) item(key = "hint") { Box(Modifier.padding(vertical = 24.dp)) { Faint(tr(R.string.mashup_no_picks)) } }
        }
    }
}

private const val SUGGESTED = 20

@Composable
private fun Looking() = Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }

@Composable
private fun PickHeading(text: String) = Text(text, Modifier.padding(top = 10.dp, bottom = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleSmall)

/** The song tapped beside the first one, and how they'd go together: to use it, or look further. */
@Composable
private fun Consider(first: Song, second: Song, comparison: MashupComparison?, act: SongPickActions, modifier: Modifier) {
    androidx.activity.compose.BackHandler(onBack = act.back)
    val accent = MaterialTheme.colorScheme.primary
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("mashupConsider"), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                for ((s, lamp) in listOf(first to Studio.lamp(accent), second to Studio.secondLamp(accent))) Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Artwork(LocalContainer.current.covers.art(s), Modifier.fillMaxWidth().widthIn(max = 200.dp).aspectRatio(1f).border(2.dp, lamp, LocalUi.current.key), shape = LocalUi.current.key)
                    Text(s.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(s.artistText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (comparison == null) Looking() else MatchPanel(comparison)
        }
        AurixButton({ act.use(second) }, Modifier.fillMaxWidth().testTag("mashupUse")) { Named(AurixIcons.Check, tr(R.string.mashup_use)) }
        AurixTextButton(act.back, Modifier.fillMaxWidth().testTag("mashupOther")) { Text(tr(R.string.mashup_other)) }
    }
}

/** What's known of both songs, and what that means for a mashup of them. A value that isn't known is left out. */
@Composable
internal fun MatchPanel(c: MashupComparison) {
    val ui = LocalUi.current
    val accent = MaterialTheme.colorScheme.primary
    Column(
        Modifier.fillMaxWidth().clip(ui.card).background(Studio.PANEL).border(1.dp, Studio.EDGE, ui.card).padding(14.dp).testTag("mashupMatch"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(tr(if (c.reading) R.string.mashup_reading else c.match.grade.words), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleMedium, color = Studio.INK)
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            for ((f, lamp) in listOf(c.first to Studio.lamp(accent), c.second to Studio.secondLamp(accent))) {
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) { }) {
                    Text(f.bpm?.let { tr(R.string.transition_bpm, Math.round(it).toString()) } ?: "\u2013", style = MaterialTheme.typography.titleMedium, color = lamp)
                    f.key?.let { Text("${it.name}, ${it.camelot}", style = MaterialTheme.typography.bodySmall, color = Studio.QUIET) }
                    f.genre?.let { Text(com.aurix.studio.data.meta.Genres.shown(it), style = MaterialTheme.typography.bodySmall, color = Studio.QUIET) }
                }
            }
        }
        for (line in c.match.reasons()) Text(tr(line), style = MaterialTheme.typography.bodyMedium, color = Studio.INK)
        if (c.waiting) Text(tr(R.string.mashup_waiting), style = MaterialTheme.typography.bodySmall, color = Studio.QUIET)
    }
}

private val MashupMatch.Grade.words: Int get() = when (this) {
    MashupMatch.Grade.GREAT -> R.string.mashup_great
    MashupMatch.Grade.GOOD -> R.string.mashup_good
    MashupMatch.Grade.ROUGH -> R.string.mashup_rough_match
    MashupMatch.Grade.UNREAD -> R.string.mashup_unread
}

/** Why, the most telling first. */
internal fun MashupMatch.reasons(): List<Int> = listOfNotNull(
    when (beat) { BeatFit.SAME -> R.string.mashup_beat_same; BeatFit.MEETS -> R.string.mashup_beat_meets; BeatFit.APART -> R.string.mashup_beat_apart; null -> null },
    when (key) { KeyFit.SAME -> R.string.mashup_key_same; KeyFit.MOVED -> R.string.mashup_key_moved; KeyFit.DIFFERENT -> R.string.mashup_key_apart; null -> null },
    R.string.mashup_same_artist.takeIf { sameArtist }, R.string.mashup_same_genre.takeIf { sameGenre },
    R.string.mashup_same_language.takeIf { sameLanguage }, R.string.mashup_same_energy.takeIf { sameEnergy },
)

@Composable
private fun PickRow(s: Song, pick: MashupPick? = null, onClick: () -> Unit) {
    val ui = LocalUi.current
    val faint = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().clip(ui.key).clickable(role = Role.Button, onClick = onClick).testTag("pick-${s.id}").padding(vertical = ui.gap(7.dp), horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Artwork(LocalContainer.current.covers.art(s), Modifier.size(41.dp), shape = ui.songArt)
        Column(Modifier.weight(1f)) {
            Text(s.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(s.artistText, style = MaterialTheme.typography.bodySmall, color = faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (pick != null) Text(
                tr(pick.match.grade.words), style = MaterialTheme.typography.labelMedium,
                color = if (pick.match.grade == MashupMatch.Grade.GREAT) MaterialTheme.colorScheme.onSurface else faint,
            )
        }
        if (pick == null) { if (s.durationSec > 0) Text(formatDuration(s.durationSec), style = MaterialTheme.typography.labelMedium, color = faint) }
        else if (pick.facts.bpm != null || pick.facts.key != null) Column(horizontalAlignment = Alignment.End) {
            pick.facts.bpm?.let { Text(tr(R.string.transition_bpm, Math.round(it).toString()), style = MaterialTheme.typography.labelLarge, maxLines = 1) }
            pick.facts.key?.let { Text(it.camelot, style = MaterialTheme.typography.labelMedium, color = faint, maxLines = 1) }
        }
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
