package com.aurix.studio.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aurix.studio.R
import com.aurix.studio.data.DjPanel
import com.aurix.studio.playback.BeatClock
import com.aurix.studio.playback.BeatLoop
import com.aurix.studio.playback.DjHands
import com.aurix.studio.playback.Move
import com.aurix.studio.playback.PhraseMap
import com.aurix.studio.playback.SongLoop
import com.aurix.studio.record.RecordState
import com.aurix.studio.record.RecordedMix
import com.aurix.studio.tr
import com.aurix.studio.ui.components.AurixChip
import com.aurix.studio.ui.theme.AurixIcons
import com.aurix.studio.ui.theme.LocalUi
import com.aurix.studio.ui.theme.Studio
import com.aurix.studio.ui.theme.onStudio
import kotlinx.coroutines.delay

/** What's known of a song on a deck, for its lane. Nothing known: an empty lane. */
class DeckSong(val id: String, /** How loud each second is, 0 to 1. */ val energy: FloatArray? = null, val lengthMs: Long = 0, val clock: BeatClock? = null, val lines: PhraseMap? = null)

/** What the desk under the console shows: the two decks' lanes, and the blend, the pads and the set in the listener's hands. */
data class DjDeskState(
    val playing: DeckSong? = null,
    val other: DeckSong? = null,
    /** Where the blend out of the song playing starts and how long it is (ms; 0: not known yet). Null: none planned. */
    val blendAtMs: Long? = null,
    val blendMs: Long = 0,
    val hands: DjHands = DjHands(),
    val cues: List<Long?> = emptyList(),
    val loop: SongLoop? = null,
    /** What the last pad or key couldn't do. */
    val said: Int? = null,
    val building: Boolean = false,
    val record: RecordState = RecordState.Idle,
    val canRecord: Boolean = true,
    val mixes: List<RecordedMix> = emptyList(),
    val mixPlaying: String? = null,
)

class DjDeskActions(
    val seekTo: (Float) -> Unit = {},
    val move: (Move?) -> Unit = {},
    val beats: (Int?) -> Unit = {},
    val stay: (Boolean) -> Unit = {},
    val mixNow: () -> Unit = {},
    val letGo: () -> Unit = {},
    val cue: (Int) -> Unit = {},
    val clearCue: (Int) -> Unit = {},
    val jump: (Int) -> Unit = {},
    val loop: (Int) -> Unit = {},
    val endLoop: () -> Unit = {},
    val build: (minutes: Int) -> Unit = {},
    val record: () -> Unit = {},
    val stopRecord: () -> Unit = {},
    val playMix: (RecordedMix) -> Unit = {},
    val saveMix: (RecordedMix) -> Unit = {},
    val shareMix: (RecordedMix) -> Unit = {},
    val deleteMix: (RecordedMix) -> Unit = {},
    /** A quick control, a gesture or a keyboard's key. */
    val run: (com.aurix.studio.playback.DjAction) -> Unit = {},
    val nextVisual: () -> Unit = {},
)

private enum class DeskTab(val label: Int, val panel: DjPanel) { BLEND(R.string.dj_tab_blend, DjPanel.BLEND), PADS(R.string.dj_tab_pads, DjPanel.PADS), SET(R.string.dj_tab_set, DjPanel.SET) }

/** The panels that lie together on the desk. */
internal val DESK = setOf(DjPanel.LANES, DjPanel.QUICK, DjPanel.VISUAL, DjPanel.BLEND, DjPanel.PADS, DjPanel.SET)

/** Those of [parts] there's something to show in now. */
internal fun deskParts(s: DjScreenState, parts: List<DjPanel>): List<DjPanel> = when {
    s.idle -> parts.filter { it == DjPanel.SET }
    !s.on -> parts - DjPanel.BLEND
    else -> parts
}

/** How long a set can be asked for (minutes). */
private val SET_MINUTES = listOf(15, 30, 60, 120)

@Composable
internal fun DjDesk(s: DjScreenState, d: DjDeskState, act: DjDeskActions, live: DjLive, look: DjConsoleLook, modifier: Modifier = Modifier, parts: List<DjPanel> = deskParts(s, com.aurix.studio.data.DjLayout.STANDARD.panels.filter { it in DESK }), says: Boolean = true) {
    val ui = LocalUi.current
    val accent = MaterialTheme.colorScheme.primary
    val first = remember(accent, look) { look.lamps.first?.let(Studio::lamp) ?: Studio.lamp(accent) }
    val second = remember(accent, look) { look.lamps.second?.let(Studio::lamp) ?: Studio.secondLamp(accent) }
    // Equipment, dark on light pages too: what's made for a page reads the same on it.
    MaterialTheme(colorScheme = MaterialTheme.colorScheme.onStudio(), typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
        Column(
            modifier.testTag("aiDjDesk").fillMaxWidth().clip(ui.card).background(Studio.PANEL).border(1.dp, Studio.EDGE, ui.card).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (s.idle) { SetPanel(s, d, act, first); return@Column }
            val lamp = if (s.leftPlays) first else second
            val tabs = DeskTab.entries.filter { it.panel in parts }
            var picked by rememberSaveable { mutableStateOf(DeskTab.BLEND) }
            val tab = picked.takeIf { it in tabs } ?: tabs.firstOrNull()
            val open = s.setup.layout.open || tabs.size < 2
            var tabbed = false
            val said: @Composable () -> Unit = { if (says) d.said?.let { Text(tr(it), Modifier.testTag("aiDjSaid").semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium, color = Studio.HOT) } }
            if (tabs.isEmpty()) said()
            for (p in parts) when (p) {
                DjPanel.LANES -> Lanes(s, d, act, live, first, second)
                DjPanel.QUICK -> QuickKeys(s.setup.quick, d.hands, d.loop, d.cues, d.record is RecordState.Recording, lamp, act.run)
                DjPanel.VISUAL -> DjVisualizer(s.setup.visual, live, first, second, act.nextVisual)
                DjPanel.BLEND, DjPanel.PADS, DjPanel.SET -> {
                    val own = tabs.first { it.panel == p }
                    if (!open && tabbed) continue
                    if (!open) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (t in tabs) TabKey(tr(t.label), t == tab, lamp, Modifier.weight(1f).testTag("aiDjTab:" + t.name)) { picked = t }
                    }
                    if (!tabbed) said()
                    tabbed = true
                    when (if (open) own else tab!!) {
                        DeskTab.BLEND -> BlendPanel(s, d, act, live, lamp)
                        DeskTab.PADS -> PadsPanel(d, act, lamp)
                        DeskTab.SET -> SetPanel(s, d, act, first)
                    }
                }
                else -> Unit
            }
        }
    }
}

// ---------------------------------------------------------------- The two decks

/** Each deck's song from end to end, the left deck's on top, and the beat and line the one playing is on. */
@Composable
private fun Lanes(s: DjScreenState, d: DjDeskState, act: DjDeskActions, live: DjLive, first: Color, second: Color) {
    val playing: @Composable (Color) -> Unit = { lamp -> Lane(d.playing, lamp, if (lamp == first) second else first, live, d, true, act.seekTo) }
    val waiting: @Composable (Color) -> Unit = { lamp -> Lane(d.other, lamp, lamp, live, d, false) {} }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (s.leftPlays) { playing(first); waiting(second) } else { waiting(first); playing(second) }
        LineClock(d.playing, live, if (s.leftPlays) first else second)
    }
}

@Composable
private fun Lane(song: DeckSong?, lamp: Color, otherLamp: Color, live: DjLive, d: DjDeskState, plays: Boolean, seek: (Float) -> Unit) {
    val go by rememberUpdatedState(seek)
    Canvas(
        Modifier.fillMaxWidth().height(38.dp).clip(LocalUi.current.smallArt).background(Studio.WELL)
            .then(if (plays) Modifier.pointerInput(song?.id) { detectTapGestures { go((it.x / size.width).coerceIn(0f, 1f)) } } else Modifier)
            .clearAndSetSemantics { testTag = if (plays) "aiDjLane" else "aiDjNextLane" },
    ) {
        val length = song?.lengthMs?.takeIf { it > 0 }?.toFloat()
        val played = if (plays) live.played().coerceIn(0f, 1f) else 0f
        fun x(ms: Double) = (ms / (length ?: 1f)).toFloat().coerceIn(0f, 1f) * size.width
        val shape = song?.energy?.takeIf { it.isNotEmpty() }
        val step = 3.dp.toPx(); val w = 2.dp.toPx()
        val n = (size.width / step).toInt()
        for (i in 0 until n) {
            val at = (i + 0.5f) / n
            // The seconds this bar stands for.
            val v = shape?.let { e -> val a = (i * e.size / n); val b = ((i + 1) * e.size / n).coerceAtLeast(a + 1); var m = 0f; for (k in a until minOf(b, e.size)) m = maxOf(m, e[k]); kotlin.math.sqrt(m) } ?: 0f
            val h = (size.height * 0.86f * v).coerceAtLeast(w)
            drawRoundRect(if (shape == null) Studio.LED_OFF else if (plays && at > played) lamp.copy(alpha = 0.38f) else if (plays) lamp else lamp.copy(alpha = 0.6f),
                Offset(i * step, (size.height - h) / 2), Size(w, h), CornerRadius(w / 2))
        }
        if (!plays || length == null) return@Canvas
        d.blendAtMs?.takeIf { it < length }?.let { from ->
            val a = x(from.toDouble()); val b = if (d.blendMs > 0) x((from + d.blendMs).toDouble()) else a + 2.dp.toPx()
            drawRect(otherLamp.copy(alpha = 0.34f), Offset(a, 0f), Size((b - a).coerceAtLeast(2.dp.toPx()), size.height))
            drawLine(otherLamp, Offset(a, 0f), Offset(a, size.height), 1.5.dp.toPx())
        }
        d.loop?.takeIf { it.songId == song.id }?.let { l ->
            val a = x(l.fromMs); val b = l.toMs?.let(::x) ?: (a + 1)
            drawRect(Studio.INK.copy(alpha = 0.22f), Offset(a, 0f), Size((b - a).coerceAtLeast(2.dp.toPx()), size.height))
        }
        // A flag for each cue.
        for (ms in d.cues) if (ms != null) {
            val at = x(ms.toDouble()); val f = 7.dp.toPx()
            drawLine(Studio.INK, Offset(at, 0f), Offset(at, size.height), 1.dp.toPx())
            drawPath(Path().apply { moveTo(at, 0f); lineTo(at + f, f / 2); lineTo(at, f); close() }, Studio.INK)
        }
        val now = played * size.width
        drawLine(Color.Black.copy(alpha = 0.45f), Offset(now, 0f), Offset(now, size.height), 4.dp.toPx())
        drawLine(Studio.INK, Offset(now, 0f), Offset(now, size.height), 2.dp.toPx())
    }
}

/**
 * The line of music the song is in, four bars of four beats: lit as far as it has come, as its own beats were heard. Dark
 * where the beat isn't clear.
 */
@Composable
private fun LineClock(song: DeckSong?, live: DjLive, lamp: Color) {
    Canvas(Modifier.fillMaxWidth().height(12.dp).clearAndSetSemantics { testTag = "aiDjLineClock" }) {
        live.levels?.frame; live.played()
        val ms = live.placeMs().toDouble()
        val beat = song?.lines?.takeIf { song.clock != null && song.clock.trustAt(ms) >= BeatClock.TRUSTED }?.beatIn(ms)
        val bar = 7.dp.toPx(); val gap = 3.dp.toPx()
        val w = (size.width - bar * 3 - gap * 12) / 16
        for (i in 0 until PhraseMap.BEATS) {
            val x = i * (w + gap) + (i / 4) * (bar - gap)
            val on = beat != null && i <= beat.toInt()
            val now = beat != null && i == beat.toInt()
            drawRoundRect(if (now) lamp else if (on) lamp.copy(alpha = 0.45f) else Studio.LED_OFF, Offset(x, if (now) 0f else size.height * 0.25f), Size(w, if (now) size.height else size.height * 0.5f), CornerRadius(2.dp.toPx()))
        }
    }
}

// ---------------------------------------------------------------- The blend

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BlendPanel(s: DjScreenState, d: DjDeskState, act: DjDeskActions, live: DjLive, lamp: Color) {
    val place by rememberUpdatedState(live.placeMs)
    val at by rememberUpdatedState(d.blendAtMs)
    // Said again as the seconds change, not as the song moves.
    val left by remember { derivedStateOf { live.played(); at?.let { ((it - place()) / 1000).coerceAtLeast(0).toInt() } } }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            when {
                live.blending -> tr(R.string.dj_blending_now)
                left != null -> tr(R.string.dj_blend_in, left!!.let { "%d:%02d".format(it / 60, it % 60) })
                else -> tr(R.string.dj_blend_unplanned)
            },
            Modifier.testTag("aiDjBlendIn"), style = MaterialTheme.typography.titleMedium, color = Studio.INK,
        )
        val a = s.readings[s.current?.id]; val b = s.readings[s.onOtherDeck?.id]
        if (a != null && b != null) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (a.bpm != null && b.bpm != null) Fact(tr(R.string.transition_bpm, "${a.bpm} → ${b.bpm}"))
            if (a.key != null && b.key != null) Fact("${a.key} → ${b.key}" + (a.goesWith(b)?.let { " · " + tr(if (it) R.string.dj_keys_fit else R.string.dj_keys_clash) } ?: ""))
            if (a.energy != null && b.energy != null) Fact(tr(R.string.dj_energy, "${a.energy} → ${b.energy}"))
        }
        val now = !live.blending && s.upcoming.isNotEmpty()
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DeskKey(AurixIcons.Blend, tr(R.string.dj_mix_now), lamp, enabled = now && !d.hands.now, tag = "aiDjMixNow", onClick = act.mixNow)
            AurixChip(d.hands.stay, { act.stay(!d.hands.stay) }, tr(R.string.dj_stay), Modifier.testTag("aiDjStay"))
            if (d.hands.any) DeskKey(AurixIcons.Close, tr(R.string.dj_let_go), null, tag = "aiDjLetGo", onClick = act.letGo)
        }
        Title(tr(R.string.dj_effect))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AurixChip(d.hands.move == null, { act.move(null) }, tr(R.string.automatic_2), Modifier.testTag("aiDjMove:AUTO"))
            for (m in DjHands.MOVES) AurixChip(d.hands.move == m, { act.move(m) }, moveLabel(m), Modifier.testTag("aiDjMove:" + m.name))
        }
        // An echo and a cut have lengths of their own.
        if (d.hands.move != Move.ECHO_OUT && d.hands.move != Move.CUT) {
            Title(tr(R.string.dj_length_beats))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AurixChip(d.hands.beats == null, { act.beats(null) }, tr(R.string.automatic_2), Modifier.testTag("aiDjBeats:AUTO"))
                for (n in DjHands.BEATS) AurixChip(d.hands.beats == n, { act.beats(n) }, n.toString(), Modifier.testTag("aiDjBeats:$n"))
            }
        }
    }
}

internal fun moveLabel(m: Move): String = tr(
    when (m) {
        Move.BLEND -> R.string.dj_tab_blend
        Move.BASS_SWAP -> R.string.transition_bass_swap
        Move.FILTER_OUT -> R.string.transition_filter_out
        Move.ECHO_OUT -> R.string.transition_echo_out
        Move.CUT -> R.string.transition_cut
    },
)

// ---------------------------------------------------------------- The pads

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PadsPanel(d: DjDeskState, act: DjDeskActions, lamp: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Title(tr(R.string.dj_cues))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            d.cues.forEachIndexed { i, ms ->
                val name = tr(R.string.dj_cue_n, i + 1); val clear = tr(R.string.dj_cue_clear)
                Column(
                    Modifier.weight(1f).testTag("aiDjCue:$i").heightIn(min = 54.dp).clip(LocalUi.current.key).background(if (ms != null) lamp else Studio.KEY)
                        .combinedClickable(role = Role.Button, onLongClickLabel = clear.takeIf { ms != null }, onLongClick = if (ms != null) ({ act.clearCue(i) }) else null) { act.cue(i) }
                        .semantics(mergeDescendants = true) {
                            contentDescription = name
                            if (ms != null) customActions = listOf(CustomAccessibilityAction(clear) { act.clearCue(i); true })
                        }.padding(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    val ink = if (ms != null) Studio.inkOn(lamp) else Studio.QUIET
                    Text((i + 1).toString(), style = MaterialTheme.typography.titleMedium, color = ink)
                    Text(ms?.let { "%d:%02d".format(it / 60_000, it / 1000 % 60) } ?: "+", style = MaterialTheme.typography.labelSmall, color = ink, maxLines = 1)
                }
            }
        }
        Quiet(tr(R.string.dj_cue_info))
        Title(tr(R.string.dj_jump))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (n in BeatLoop.JUMPS) PadKey(if (n > 0) "+$n" else "−${-n}", false, lamp, Modifier.weight(1f).testTag("aiDjJump:$n")) { act.jump(n) }
        }
        Title(tr(R.string.loop_next_beats))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (n in BeatLoop.PADS) PadKey(n.toString(), d.loop?.beats == n, lamp, Modifier.weight(1f).testTag("aiDjLoop:$n")) { if (d.loop?.beats == n) act.endLoop() else act.loop(n) }
        }
        if (d.loop != null) DeskKey(AurixIcons.Close, tr(R.string.loop_stop), null, tag = "aiDjLoopStop", onClick = act.endLoop)
    }
}

// ---------------------------------------------------------------- The set

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetPanel(s: DjScreenState, d: DjDeskState, act: DjDeskActions, lamp: Color) {
    var minutes by rememberSaveable { mutableStateOf(30) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val curve = remember(s.current?.id, s.upcoming, s.readings) { (listOfNotNull(s.current?.id) + s.upcoming.map { it.song.id }).take(24).mapNotNull { s.readings[it]?.energy } }
        if (curve.size >= 3) {
            Title(tr(R.string.dj_set_curve))
            Curve(curve, lamp)
        }
        Title(tr(R.string.dj_set_length))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (m in SET_MINUTES) AurixChip(minutes == m, { minutes = m }, tr(R.string.dj_minutes, m), Modifier.testTag("aiDjMinutes:$m"))
        }
        DeskKey(AurixIcons.Shuffle, tr(R.string.dj_set_build), lamp, enabled = !d.building, busy = d.building, tag = "aiDjBuild") { act.build(minutes) }
        Quiet(tr(R.string.dj_set_info))
        Title(tr(R.string.dj_record))
        val going = d.record as? RecordState.Recording
        if (going != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            var now by remember { mutableLongStateOf(android.os.SystemClock.elapsedRealtime()) }
            LaunchedEffect(going) { while (true) { now = android.os.SystemClock.elapsedRealtime(); delay(1_000) } }
            val sec = ((now - going.since) / 1000).coerceAtLeast(0)
            Box(Modifier.size(12.dp).background(Studio.HOT, CircleShape))
            Text(tr(R.string.dj_recording) + " · %d:%02d".format(sec / 60, sec % 60), Modifier.weight(1f).testTag("aiDjRecording"), style = MaterialTheme.typography.titleMedium, color = Studio.INK)
        }
        if (d.record == RecordState.Failed) Text(tr(R.string.dj_record_failed), Modifier.testTag("aiDjRecordFailed"), style = MaterialTheme.typography.bodyMedium, color = Studio.HOT)
        if (going != null) DeskKey(AurixIcons.Close, tr(R.string.dj_record_stop), Studio.HOT, tag = "aiDjRecordStop", onClick = act.stopRecord)
        else DeskKey(AurixIcons.Mic, tr(R.string.dj_record_start), null, enabled = d.canRecord && !s.idle && d.record != RecordState.Starting, tag = "aiDjRecord", onClick = act.record)
        Quiet(tr(if (d.canRecord) R.string.dj_record_info else R.string.dj_record_old))
        if (d.mixes.isNotEmpty()) {
            Title(tr(R.string.dj_recordings))
            for (m in d.mixes) MixRow(m, d.mixPlaying == m.id, act, lamp)
            Quiet(tr(R.string.rights_note))
        }
    }
}

/** How the set's energy goes, song by song, from what was measured of each. */
@Composable
internal fun Curve(energy: List<Int>, lamp: Color) {
    Canvas(Modifier.fillMaxWidth().height(56.dp).clip(LocalUi.current.smallArt).background(Studio.WELL).padding(horizontal = 12.dp, vertical = 9.dp).clearAndSetSemantics { testTag = "aiDjCurve" }) {
        fun at(i: Int) = Offset(size.width * i / (energy.size - 1), size.height * (1 - (energy[i] - 1) / 9f))
        val path = Path().apply { moveTo(at(0).x, at(0).y); for (i in 1 until energy.size) { val a = at(i - 1); val b = at(i); val m = (a.x + b.x) / 2; cubicTo(m, a.y, m, b.y, b.x, b.y) } }
        drawPath(path, lamp.copy(alpha = 0.55f), style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        for (i in energy.indices) drawCircle(if (i == 0) Studio.INK else lamp, (if (i == 0) 4.5.dp else 3.dp).toPx(), at(i))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MixRow(m: RecordedMix, playing: Boolean, act: DjDeskActions, lamp: Color) {
    Column(Modifier.testTag("aiDjMix:" + m.id), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val name = tr(if (playing) R.string.widget_pause else R.string.widget_play)
            Box(Modifier.size(48.dp).clip(LocalUi.current.key).background(lamp).clickable(role = Role.Button) { act.playMix(m) }.semantics { contentDescription = name }, contentAlignment = Alignment.Center) {
                Icon(if (playing) AurixIcons.Pause else AurixIcons.Play, null, Modifier.size(24.dp), tint = Studio.inkOn(lamp))
            }
            Column(Modifier.weight(1f)) {
                Text(m.title, style = MaterialTheme.typography.titleSmall, color = Studio.INK, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(com.aurix.studio.data.model.formatDuration(m.seconds.toInt()), style = MaterialTheme.typography.bodySmall, color = Studio.QUIET)
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (android.os.Build.VERSION.SDK_INT >= 29) PanelKey(AurixIcons.Download, tr(R.string.save)) { act.saveMix(m) }
            PanelKey(AurixIcons.Share, tr(R.string.share)) { act.shareMix(m) }
            PanelKey(AurixIcons.Delete, tr(R.string.delete)) { act.deleteMix(m) }
        }
    }
}

// ---------------------------------------------------------------- Parts

@Composable
private fun Title(text: String) = Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = Studio.INK)

@Composable
private fun Quiet(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = Studio.QUIET)

@Composable
private fun Fact(text: String) = Text(
    text, Modifier.clip(LocalUi.current.smallArt).background(Studio.WELL).padding(horizontal = 9.dp, vertical = 5.dp), style = MaterialTheme.typography.labelMedium, color = Studio.INK,
)

@Composable
private fun TabKey(text: String, picked: Boolean, lamp: Color, modifier: Modifier, onClick: () -> Unit) {
    val haptics = com.aurix.studio.ui.theme.rememberHaptics()
    Box(
        modifier.heightIn(min = 48.dp).clip(LocalUi.current.key).background(if (picked) Studio.KEY_LIT else Studio.WELL).then(if (picked) Modifier.border(1.5.dp, lamp, LocalUi.current.key) else Modifier)
            .selectable(picked, role = Role.Tab) { haptics.tick(); onClick() }.padding(horizontal = 6.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.labelLarge, color = if (picked) Studio.INK else Studio.QUIET, textAlign = TextAlign.Center) }
}

@Composable
internal fun PadKey(text: String, lit: Boolean, lamp: Color, modifier: Modifier, onClick: () -> Unit) {
    val haptics = com.aurix.studio.ui.theme.rememberHaptics()
    Box(
        modifier.heightIn(min = 48.dp).clip(LocalUi.current.key).background(if (lit) lamp else Studio.KEY).clickable(role = Role.Button) { haptics.click(); onClick() },
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.titleSmall, color = if (lit) Studio.inkOn(lamp) else Studio.INK, textAlign = TextAlign.Center) }
}

/** A key with words on it; [lamp]: the one to press, lit. */
@Composable
private fun DeskKey(icon: ImageVector, text: String, lamp: Color?, enabled: Boolean = true, busy: Boolean = false, tag: String, onClick: () -> Unit) {
    val haptics = com.aurix.studio.ui.theme.rememberHaptics()
    val fill = if (lamp != null && enabled) lamp else Studio.KEY
    val ink = if (!enabled) Studio.QUIET else if (lamp != null) Studio.inkOn(lamp) else Studio.INK
    Row(
        Modifier.testTag(tag).heightIn(min = 48.dp).clip(LocalUi.current.key).background(fill).clickable(enabled = enabled, role = Role.Button) { haptics.click(); onClick() }.padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = Studio.INK, trackColor = Studio.LED_OFF, strokeWidth = 2.dp)
        else Icon(icon, null, Modifier.size(18.dp), tint = ink)
        Text(text, style = MaterialTheme.typography.labelLarge, color = ink)
    }
}
