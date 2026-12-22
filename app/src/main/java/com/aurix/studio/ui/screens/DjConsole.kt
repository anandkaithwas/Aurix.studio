package com.aurix.studio.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.aurix.studio.R
import com.aurix.studio.data.model.Song
import com.aurix.studio.playback.DjFlow
import com.aurix.studio.tr
import com.aurix.studio.trp
import com.aurix.studio.ui.components.Record
import com.aurix.studio.ui.player.VisualizerState
import com.aurix.studio.ui.theme.LocalContainer
import com.aurix.studio.ui.theme.LocalUi
import com.aurix.studio.ui.theme.AurixIcons
import com.aurix.studio.ui.theme.Studio
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What's been read of a song: its tempo and its key on the Camelot wheel ("8A"). Null: not read, or not clear. */
data class DjReading(val bpm: Int? = null, val key: String? = null)

/**
 * The console's moving parts. The lambdas are read while drawing only, so a moving needle or lamp redraws itself and
 * nothing around it.
 */
class DjLive(
    /** The sound as it plays, for the meters; null when there's none to show (paused, Reduce motion, Lite mode). */
    val levels: VisualizerState? = null,
    /** How much of what's heard is the playing deck: 1, or less while two songs blend. */
    val share: () -> Float = { 1f },
    val blending: Boolean = false,
    /** How far through the song playing is, 0 to 1. */
    val played: () -> Float = { 0f },
    /** How loud each layer is while the decks mix two songs: the left deck's vocals, melody, music and rhythm, then the right one's. Null: they aren't. */
    val layers: () -> FloatArray? = { null },
)

/**
 * Which deck plays. A song that was waiting on the other deck starts there, as on two turntables; anything else picked
 * goes on the deck that's playing.
 */
class DeckSides {
    private var left = true
    private var playing: String? = null
    private var waiting: String? = null
    private var waitedBefore: String? = null

    /** True: the left deck plays [current], with [other] on the right one. */
    fun leftPlays(current: String?, other: String?): Boolean {
        // The queue moves up a moment before or after the song changes, so the one waiting before counts too.
        if (current != null && current != playing && (current == waiting || current == waitedBefore)) left = !left
        playing = current
        if (other != waiting) { waitedBefore = waiting; waiting = other }
        return left
    }
}

/**
 * What lies on the deck that isn't playing: the other half of a blend ([from] into [to]) while there is one, else the
 * song coming up.
 */
internal fun otherDeck(current: Song?, next: Song?, from: String?, to: String?, songs: (String) -> Song?): Song? {
    val blended = when (current?.id) { null -> null; to -> from?.let(songs); from -> to?.let(songs); else -> null }
    return (blended ?: next)?.takeIf { it.id != current?.id }
}

/**
 * The AI DJ's console: two decks with the song playing and the one after it, their tempos and keys, the sound on the
 * meters, the crossfader, the transport and the set's energy. Equipment: dark on light pages too, and laid out left to
 * right in every language, as its decks, fader and transport are.
 */
@Composable
internal fun DjConsole(
    s: DjScreenState, act: DjScreenActions, live: DjLive, modifier: Modifier = Modifier,
    // Picked once per screen entry. Recomposition and playback updates never reshuffle the layout.
    look: DjConsoleLook = remember { DjConsoleLook.any() },
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    // Four fifths of the size it was drawn at, all of it alike; what's pressed is drawn taller to stay a finger's size.
    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Ltr,
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density * CONSOLE_SCALE, density.fontScale),
    ) { Panel(s, act, live, modifier.fillMaxWidth(CONSOLE_SCALE), look) }
}

/** The console is this much of the size it was designed at. */
private const val CONSOLE_SCALE = 0.8f

@Composable
private fun Panel(s: DjScreenState, act: DjScreenActions, live: DjLive, modifier: Modifier, look: DjConsoleLook) {
    val design = look.design
    val ui = LocalUi.current
    val accent = MaterialTheme.colorScheme.primary
    // Keep Compose constraints and density consistent on compact screens.
    val consoleModifier = modifier.widthIn(max = 448.dp).fillMaxWidth().padding(horizontal = 8.dp)
    val first = remember(accent, look) { look.lamps.first?.let(Studio::lamp) ?: Studio.lamp(accent) }
    val second = remember(accent, look) { look.lamps.second?.let(Studio::lamp) ?: Studio.secondLamp(accent) }
    val other = s.onOtherDeck
    val leftSong = if (s.leftPlays) s.current else other
    val rightSong = if (s.leftPlays) other else s.current
    Column(
            consoleModifier.clip(ui.card).background(Studio.PANEL).border(1.dp, Studio.EDGE, ui.card)
                .padding(if (design == DjConsoleDesign.NEON) 9.dp else 12.dp)
                .testTag("aiDjConsole:${design.name}"),
            verticalArrangement = Arrangement.spacedBy(ui.gap(if (design == DjConsoleDesign.BATTLE) 7.dp else 10.dp)),
        ) {
            when (design) {
                DjConsoleDesign.CLASSIC -> {
                    DeckHeadings(s, leftSong, rightSong, first, second, live)
                    DeckPair(leftSong, rightSong, s, live, first, second, meterHeight = 80.dp)
                    Readings(s, leftSong, rightSong)
                    Scope(live, if (s.leftPlays) first else second, Modifier.fillMaxWidth().height(36.dp))
                    Layers(s, live, first, second)
                    Fader(s, other, live, first, second, act)
                    Transport(s, first, act)
                    Energy(s, first, act)
                }
                DjConsoleDesign.BATTLE -> {
                    DeckHeadings(s, leftSong, rightSong, first, second, live)
                    DeckPair(leftSong, rightSong, s, live, first, second, meterHeight = 96.dp)
                    Readings(s, leftSong, rightSong)
                    Transport(s, first, act)
                    Layers(s, live, first, second)
                    Fader(s, other, live, first, second, act)
                    Scope(live, if (s.leftPlays) first else second, Modifier.fillMaxWidth().height(28.dp))
                    Energy(s, first, act)
                }
                DjConsoleDesign.STUDIO -> {
                    Text(tr(R.string.dj_console_live_mix_performance), style = MaterialTheme.typography.labelMedium, color = first)
                    Scope(live, if (s.leftPlays) first else second, Modifier.fillMaxWidth().height(48.dp))
                    DeckHeadings(s, leftSong, rightSong, first, second, live)
                    DeckPair(leftSong, rightSong, s, live, first, second, meterHeight = 72.dp)
                    Readings(s, leftSong, rightSong)
                    Layers(s, live, first, second)
                    Fader(s, other, live, first, second, act)
                    Transport(s, first, act)
                    Energy(s, first, act)
                }
                DjConsoleDesign.NEON -> {
                    Text(tr(R.string.dj_console_dual_deck_aurix), style = MaterialTheme.typography.labelMedium, color = second)
                    if (s.idle) ReadyTitle(s, Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Deck(leftSong, s.leftPlays || live.blending, s, live, first, false, Modifier.fillMaxWidth())
                            DeckTitle(leftSong, s.leftPlays, live.blending, first, Modifier.fillMaxWidth(), TextAlign.Center)
                            Reading(s.readings[leftSong?.id], Arrangement.Center, Modifier.fillMaxWidth())
                        }
                        Meters(s.leftPlays, live, first, second, Modifier.padding(top = 12.dp).size(width = 18.dp, height = 150.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Deck(rightSong, !s.leftPlays || live.blending, s, live, second, true, Modifier.fillMaxWidth())
                            DeckTitle(rightSong, !s.leftPlays, live.blending, second, Modifier.fillMaxWidth(), TextAlign.Center)
                            Reading(s.readings[rightSong?.id], Arrangement.Center, Modifier.fillMaxWidth())
                        }
                    }
                    Scope(live, if (s.leftPlays) first else second, Modifier.fillMaxWidth().height(30.dp))
                    Layers(s, live, first, second)
                    Fader(s, other, live, first, second, act)
                    Transport(s, first, act)
                    Energy(s, first, act)
                }
            }
        }
}

/** Distinct physical console arrangements. */
internal enum class DjConsoleDesign { CLASSIC, BATTLE, STUDIO, NEON }

/** The colors of the two decks' lamps; [ACCENT]: grown from the app's own. */
internal enum class DjConsoleLamps(val first: Color?, val second: Color?) {
    ACCENT(null, null), LAGOON(Color(0xFF17D3E6), Color(0xFFFF7A3D)), ORCHID(Color(0xFFFF4FA3), Color(0xFF9BE15D)),
    ULTRA(Color(0xFF9A7BFF), Color(0xFFFFC23C)), MEADOW(Color(0xFF3DDC84), Color(0xFFFF6FB5)), LAVA(Color(0xFFFF5A4D), Color(0xFF5AC8FF)),
}

/** What the console looks like this time: how it's laid out, and its lamps. */
internal data class DjConsoleLook(val design: DjConsoleDesign, val lamps: DjConsoleLamps = DjConsoleLamps.ACCENT) {
    companion object {
        /** Any look but one that shares its layout or its lamps with [last]. */
        fun any(last: DjConsoleLook? = null, random: kotlin.random.Random = kotlin.random.Random): DjConsoleLook = DjConsoleLook(
            DjConsoleDesign.entries.filter { it != last?.design }.random(random), DjConsoleLamps.entries.filter { it != last?.lamps }.random(random),
        )

        /** Another look than the last one shown on this phone, also across starts. */
        fun next(context: android.content.Context): DjConsoleLook {
            val prefs = context.getSharedPreferences("dj_console", android.content.Context.MODE_PRIVATE)
            val last = prefs.getString("last", null)?.split('/')?.let { v ->
                val d = DjConsoleDesign.entries.firstOrNull { it.name == v.getOrNull(0) }
                val l = DjConsoleLamps.entries.firstOrNull { it.name == v.getOrNull(1) }
                if (d != null && l != null) DjConsoleLook(d, l) else null
            }
            return any(last).also { prefs.edit().putString("last", "${it.design.name}/${it.lamps.name}").apply() }
        }
    }
}

/**
 * The four layers each song is split into, and how loud each is heard as the decks mix them (left deck's bar on the left):
 * the real mixing, so dark between hand-overs. [DjScreenState.decks] says how many of the next songs are ready for it.
 */
@Composable
private fun Layers(s: DjScreenState, live: DjLive, first: Color, second: Color) {
    if (!s.on || s.idle) return
    Column(Modifier.testTag("aiDjLayers"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((i, name) in listOf(R.string.dj_layer_vocals, R.string.dj_layer_melody, R.string.dj_layer_music, R.string.dj_layer_rhythm).withIndex()) {
                Column(Modifier.weight(1f).clip(LocalUi.current.smallArt).background(Studio.WELL).padding(horizontal = 6.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tr(name), Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelSmall, color = Studio.QUIET, textAlign = TextAlign.Center)
                    Canvas(Modifier.fillMaxWidth().height(12.dp).clearAndSetSemantics { }) {
                        // Drawn again with each step of the song's place, as the meters are with the sound.
                        live.played(); live.levels?.frame
                        val heard = live.layers()
                        val h = 4.dp.toPx()
                        for (deck in 0..1) {
                            val y = deck * (h + 4.dp.toPx())
                            val v = heard?.getOrNull(deck * 4 + i)?.let { kotlin.math.sqrt((it * 3f).coerceIn(0f, 1f)) } ?: 0f
                            drawRoundRect(Studio.LED_OFF, Offset(0f, y), Size(size.width, h), CornerRadius(h / 2))
                            if (v > 0.02f) drawRoundRect(if (deck == 0) first else second, Offset(0f, y), Size(size.width * v, h), CornerRadius(h / 2))
                        }
                    }
                }
            }
        }
        val decks = s.decks
        if (decks != null) Text(
            if (decks.ready == 0) tr(R.string.dj_decks_working) else tr(R.string.dj_decks_ready, decks.ready, decks.of),
            Modifier.testTag("aiDjDecks"), style = MaterialTheme.typography.labelMedium, color = if (decks.ready > 0) Studio.INK else Studio.QUIET,
        )
    }
}

@Composable
private fun DeckHeadings(s: DjScreenState, left: Song?, right: Song?, first: Color, second: Color, live: DjLive) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (s.idle) ReadyTitle(s, Modifier.weight(1f))
        else DeckTitle(left, s.leftPlays, live.blending, first, Modifier.weight(1f), TextAlign.Start)
        if (!s.idle) DeckTitle(right, !s.leftPlays, live.blending, second, Modifier.weight(1f), TextAlign.End)
    }
}

@Composable
private fun DeckPair(left: Song?, right: Song?, s: DjScreenState, live: DjLive, first: Color, second: Color, meterHeight: androidx.compose.ui.unit.Dp) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Deck(left, s.leftPlays || live.blending, s, live, first, false, Modifier.weight(1f))
        Meters(s.leftPlays, live, first, second, Modifier.size(width = 20.dp, height = meterHeight))
        Deck(right, !s.leftPlays || live.blending, s, live, second, true, Modifier.weight(1f))
    }
}

@Composable
private fun Readings(s: DjScreenState, left: Song?, right: Song?) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Reading(s.readings[left?.id], Arrangement.Start, Modifier.weight(1f))
        Reading(s.readings[right?.id], Arrangement.End, Modifier.weight(1f))
    }
}

@Composable
private fun Fader(s: DjScreenState, other: Song?, live: DjLive, first: Color, second: Color, act: DjScreenActions) {
    val haptics = com.aurix.studio.ui.theme.rememberHaptics()
    Crossfader(s.leftPlays, live, first, second, enabled = other != null,
        onAcross = { haptics.threshold(); act.next() },
        Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(36.dp))
}

@Composable
private fun Transport(s: DjScreenState, first: Color, act: DjScreenActions) {
    val haptics = com.aurix.studio.ui.theme.rememberHaptics()
    if (s.idle) StartKey(s.start == DjStart.FINDING, first) { haptics.click(); act.start() }
    else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Key(AurixIcons.Previous, tr(R.string.widget_previous), true, Studio.KEY, Studio.INK, Modifier.weight(1f), act.previous)
        Key(if (s.playing) AurixIcons.Pause else AurixIcons.Play,
            tr(if (s.playing) R.string.widget_pause else R.string.widget_play),
            true, first, Studio.inkOn(first), Modifier.weight(1.5f), act.togglePlay)
        Key(AurixIcons.Next, tr(R.string.widget_next), true, Studio.KEY, Studio.INK, Modifier.weight(1f), act.next)
    }
}

@Composable
private fun Energy(s: DjScreenState, first: Color, act: DjScreenActions) {
    val haptics = com.aurix.studio.ui.theme.rememberHaptics()
    Text(tr(R.string.dj_screen_energy_curve), style = MaterialTheme.typography.labelMedium, color = Studio.QUIET)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        DjFlow.entries.forEach { flow ->
            EnergyPad(flow, flow == s.flow, first, Modifier.weight(1f)) { haptics.tick(); act.setFlow(flow) }
        }
    }
}

/** A machine's switch ([name]: the AI DJ's, the AI Equalizer's), a lamp on a key: lit while it's on. */
@Composable
internal fun OnAirSwitch(on: Boolean, enabled: Boolean, name: String = tr(R.string.dj_mode), tag: String = "aiDjToggle", onChange: (Boolean) -> Unit) {
    val ui = LocalUi.current
    val lamp = Studio.lamp(MaterialTheme.colorScheme.primary)
    val fill by animateColorAsState(if (on) lamp else Studio.KEY, tween(if (ui.reduceMotion) 0 else 220), label = "air")
    val ink = if (on) Studio.inkOn(lamp) else Studio.INK
    Row(
        Modifier.testTag(tag).semantics { contentDescription = name }.minimumInteractiveComponentSize()
            .toggleable(on, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .alpha(if (enabled) 1f else 0.5f).heightIn(min = 42.dp).clip(ui.key).background(fill).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(9.dp).background(if (on) ink else Studio.QUIET.copy(alpha = 0.6f), CircleShape))
        Text(tr(if (on) R.string.on_2 else R.string.off), style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1)
    }
}

/** Over the empty decks: ready, and with what. */
@Composable
private fun ReadyTitle(s: DjScreenState, modifier: Modifier) {
    Column(modifier) {
        Text(tr(R.string.dj_ready), style = MaterialTheme.typography.titleMedium, color = Studio.INK)
        if (s.starters.isNotEmpty()) Text(
            trp(R.plurals.n_songs, s.starters.size) + " · " + s.startersFrom, style = MaterialTheme.typography.bodySmall, color = Studio.QUIET,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The one key that starts the AI DJ, in the transport's place while nothing is on the decks. */
@Composable
private fun StartKey(finding: Boolean, lamp: Color, onClick: () -> Unit) {
    val ink = if (finding) Studio.INK else Studio.inkOn(lamp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(LocalUi.current.tile).background(if (finding) Studio.KEY else lamp)
            .clickable(enabled = !finding, role = Role.Button, onClick = onClick).testTag("aiDjStart")
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        if (finding) CircularProgressIndicator(Modifier.size(22.dp), color = lamp, trackColor = Studio.LED_OFF, strokeWidth = 2.5.dp)
        else Icon(AurixIcons.Play, null, Modifier.size(26.dp), tint = ink)
        Text(tr(if (finding) R.string.dj_finding else R.string.dj_start), Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium, color = ink)
    }
}

@Composable
private fun DeckTitle(song: Song?, plays: Boolean, blending: Boolean, lamp: Color, modifier: Modifier, align: TextAlign) {
    Column(modifier) {
        // While two songs blend both are heard.
        val label = if (song == null) "" else tr(if (plays || blending) R.string.playing_now else R.string.widget_next)
        Text(label, Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelMedium, color = lamp, textAlign = align, maxLines = 1)
        Text(
            song?.title.orEmpty(), Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium,
            color = Studio.INK, textAlign = align, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text(
            song?.artistText.orEmpty(), Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = Studio.QUIET,
            textAlign = align, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** How far the arm is turned away from the record while it isn't played. */
private const val REST = -3f

/** One turntable: the record set down as its song changes, and the arm, over the grooves while [heard]. */
@Composable
private fun Deck(song: Song?, heard: Boolean, s: DjScreenState, live: DjLive, lamp: Color, mirrored: Boolean, modifier: Modifier) {
    val still = LocalUi.current.reduceMotion
    val hidden = com.aurix.studio.ui.components.LocalHiddenByPlayer.current()
    val spinning = song != null && heard && s.playing
    val down = remember(song?.id) { Animatable(if (still || song == null) 1f else 0f) }
    LaunchedEffect(down) { down.animateTo(1f, tween(420)) }
    val lowered by animateFloatAsState(if (spinning) 1f else 0f, if (still) tween(0) else spring(dampingRatio = 0.8f, stiffness = 70f), label = "arm")
    val ring by animateColorAsState(if (spinning) lamp else Studio.EDGE, tween(if (still) 0 else 300), label = "ring")
    Box(modifier.aspectRatio(1f)) {
        // A little smaller than the deck, on the side away from the meters: the arm has its own room to rest in.
        Box(Modifier.fillMaxSize(0.94f).align(if (mirrored) Alignment.CenterEnd else Alignment.CenterStart).border(2.dp, ring, CircleShape).padding(4.dp)) {
            Record(
                song?.let { LocalContainer.current.covers.art(it) }, turning = spinning && !hidden,
                Modifier.fillMaxSize().graphicsLayer {
                    val up = 1f - down.value
                    scaleX = 1f + 0.10f * up; scaleY = scaleX; alpha = 1f - 0.7f * up; translationY = -10.dp.toPx() * up
                },
            )
        }
        val side = heard
        Canvas(Modifier.fillMaxSize().graphicsLayer { scaleX = if (mirrored) -1f else 1f }) {
            val w = size.minDimension
            val pivot = Offset(size.width - w * 0.07f, w * 0.08f)
            // In over the outer grooves as it's lowered, then slowly toward the label as the song plays.
            val over = 7f + 14f * (if (side) live.played().coerceIn(0f, 1f) else 0f)
            rotate(REST + (over - REST) * lowered, pivot) {
                val elbow = Offset(pivot.x, pivot.y + w * 0.44f)
                val needle = Offset(pivot.x - w * 0.05f, pivot.y + w * 0.60f)
                drawLine(Color.Black.copy(alpha = 0.4f), pivot + Offset(3f, 4f), elbow + Offset(3f, 4f), w * 0.03f, StrokeCap.Round)
                drawLine(Studio.METAL, pivot, elbow, w * 0.024f, StrokeCap.Round)
                drawLine(Studio.METAL, elbow, needle, w * 0.024f, StrokeCap.Round)
                rotate(18f, needle) {
                    drawRoundRect(Studio.INK, Offset(needle.x - w * 0.035f, needle.y - w * 0.03f), Size(w * 0.07f, w * 0.11f), CornerRadius(w * 0.012f))
                }
            }
            drawCircle(Studio.KEY_LIT, w * 0.07f, pivot)
            drawCircle(Studio.METAL, w * 0.035f, pivot)
        }
    }
}

/** A column of lamps for each deck: the beat as heard, shared between the two as they blend. */
@Composable
private fun Meters(leftPlays: Boolean, live: DjLive, first: Color, second: Color, modifier: Modifier) {
    Canvas(modifier.clearAndSetSemantics { }) {
        live.levels?.frame
        val level = live.levels?.level?.floatValue ?: 0f
        val share = live.share().coerceIn(0f, 1f)
        val lamps = 13
        val gap = 3.dp.toPx()
        val w = (size.width - gap * 2) / 2
        val h = (size.height - gap * (lamps - 1)) / lamps
        for (side in 0..1) {
            val lit = (level * (if ((side == 0) == leftPlays) share else 1f - share) * lamps).toInt()
            for (i in 0 until lamps) drawRoundRect(
                if (i >= lit) Studio.LED_OFF else if (i >= lamps - 2) Studio.HOT else if (side == 0) first else second,
                Offset(side * (w + gap * 2), size.height - h - i * (h + gap)), Size(w, h), CornerRadius(1.dp.toPx()),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Reading(r: DjReading?, side: Arrangement.Horizontal, modifier: Modifier) {
    FlowRow(modifier, horizontalArrangement = side, itemVerticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.padding(end = if (side == Arrangement.Start) 10.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(r?.bpm?.toString() ?: "–", style = MaterialTheme.typography.headlineSmall, color = if (r?.bpm != null) Studio.INK else Studio.QUIET, maxLines = 1)
            Text(tr(R.string.rule_bpm), Modifier.padding(start = 4.dp), style = MaterialTheme.typography.labelMedium, color = Studio.QUIET, maxLines = 1)
        }
        if (r?.key != null) {
            val name = tr(R.string.key) + " " + r.key
            Text(
                r.key, Modifier.padding(start = if (side == Arrangement.Start) 0.dp else 10.dp).clip(LocalUi.current.smallArt).background(Studio.KEY)
                    .padding(horizontal = 8.dp, vertical = 4.dp).semantics { contentDescription = name },
                style = MaterialTheme.typography.labelLarge, color = Studio.INK, maxLines = 1,
            )
        }
    }
}

/** The sound's bands, low to high, mirrored about a line, over how far the song has played. */
@Composable
private fun Scope(live: DjLive, lamp: Color, modifier: Modifier) {
    Canvas(modifier.clearAndSetSemantics { }) {
        live.levels?.frame
        val bands = live.levels?.bands
        val n = bands?.size ?: 28
        val line = 3.dp.toPx()
        val room = size.height - line - 6.dp.toPx()
        val step = size.width / n
        val w = step * 0.6f
        for (i in 0 until n) {
            val v = bands?.get(i)?.coerceIn(0f, 1f) ?: 0f
            val h = (room * v).coerceAtLeast(w)
            drawRoundRect(
                if (v > 0.02f) lamp.copy(alpha = 0.45f + 0.55f * v) else Studio.LED_OFF,
                Offset(i * step + (step - w) / 2, (room - h) / 2), Size(w, h), CornerRadius(w / 2),
            )
        }
        val y = size.height - line / 2
        drawLine(Studio.LED_OFF, Offset(line / 2, y), Offset(size.width - line / 2, y), line, StrokeCap.Round)
        val f = live.played().coerceIn(0f, 1f)
        if (f > 0f) drawLine(lamp, Offset(line / 2, y), Offset((size.width * f).coerceAtLeast(line / 2), y), line, StrokeCap.Round)
    }
}

/** How far across the crossfader must be let go for the next song to start. */
private const val ACROSS = 0.6f

/**
 * The crossfader rests on the deck that plays and crosses over by itself with each blend. Drawn across by hand, it brings
 * in the other deck's song ([onAcross], as Next does). TalkBack has the Next key for that.
 */
@Composable
private fun Crossfader(leftPlays: Boolean, live: DjLive, first: Color, second: Color, enabled: Boolean, onAcross: () -> Unit, modifier: Modifier) {
    val still = LocalUi.current.reduceMotion
    val scope = rememberCoroutineScope()
    // 0 on the left deck, 1 on the right one; [pulled]: how far toward the other deck a finger has it.
    val rest = remember { Animatable(if (leftPlays) 0f else 1f) }
    val pulled = remember { Animatable(0f) }
    val travel = remember { FloatArray(1) { 1f } }
    val grabs = remember { IntArray(1) }
    val across by rememberUpdatedState(onAcross)
    LaunchedEffect(leftPlays) {
        val target = if (leftPlays) 0f else 1f
        if (still || live.blending || pulled.value > 0f) rest.snapTo(target) else rest.animateTo(target, spring(dampingRatio = 0.9f, stiffness = 120f))
        pulled.snapTo(0f)
    }
    val sign = if (leftPlays) 1f else -1f
    Canvas(
        modifier.clearAndSetSemantics { testTag = "aiDjCrossfader" }
            .onSizeChanged { travel[0] = it.width.coerceAtLeast(1).toFloat() }
            .draggable(
                rememberDraggableState { dx -> scope.launch { pulled.snapTo((pulled.value + sign * dx / travel[0]).coerceIn(0f, 1f)) } },
                Orientation.Horizontal, enabled = enabled && !live.blending,
                onDragStarted = { grabs[0]++ },
                onDragStopped = {
                    val grab = grabs[0]
                    if (pulled.value >= ACROSS) {
                        pulled.animateTo(1f, tween(120))
                        across()
                        // Back, if the song didn't change after all (the end of the queue, nothing to play it with).
                        delay(2_500)
                    }
                    if (grab == grabs[0]) pulled.animateTo(0f, tween(if (still) 0 else 220))
                },
            ),
    ) {
        val knob = Size(34.dp.toPx(), 36.dp.toPx())
        val line = 5.dp.toPx()
        val mid = size.height / 2
        drawLine(
            Brush.horizontalGradient(0f to first, 0.45f to Studio.LED_OFF, 0.55f to Studio.LED_OFF, 1f to second),
            Offset(line / 2, mid), Offset(size.width - line / 2, mid), line, StrokeCap.Round,
        )
        val toward = maxOf(1f - live.share().coerceIn(0f, 1f), pulled.value)
        val at = (rest.value + sign * toward).coerceIn(0f, 1f)
        val x = (size.width - knob.width) * at
        val top = mid - knob.height / 2
        drawRoundRect(Color.Black.copy(alpha = 0.35f), Offset(x, top + 4.dp.toPx()), knob, CornerRadius(8.dp.toPx()))
        drawRoundRect(if (enabled) Studio.INK else Studio.QUIET, Offset(x, top), knob, CornerRadius(7.dp.toPx()))
        val cx = x + knob.width / 2
        drawLine(Studio.PANEL, Offset(cx, top + 7.dp.toPx()), Offset(cx, top + knob.height - 7.dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
    }
}

@Composable
private fun Key(icon: ImageVector, name: String, enabled: Boolean, fill: Color, ink: Color, modifier: Modifier, onClick: () -> Unit) {
    val haptics = com.aurix.studio.ui.theme.rememberHaptics()
    Box(
        modifier.alpha(if (enabled) 1f else 0.45f).height(52.dp).clip(LocalUi.current.tile).background(fill)
            .clickable(enabled = enabled, onClickLabel = name, role = Role.Button, onClick = { haptics.click(); onClick() }),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, name, Modifier.size(22.dp), tint = ink) }
}

/** One of the set's shapes, drawn as the line the energy follows. */
@Composable
private fun EnergyPad(flow: DjFlow, picked: Boolean, lamp: Color, modifier: Modifier, onClick: () -> Unit) {
    val ui = LocalUi.current
    val fill by animateColorAsState(if (picked) Studio.KEY_LIT else Studio.WELL, tween(if (ui.reduceMotion) 0 else 180), label = "pad")
    Column(
        modifier.heightIn(min = 60.dp).clip(ui.key).background(fill).then(if (picked) Modifier.border(1.5.dp, lamp, ui.key) else Modifier)
            .selectable(picked, role = Role.RadioButton, onClick = onClick).padding(horizontal = 4.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Canvas(Modifier.size(width = 44.dp, height = 14.dp)) {
            val (from, to) = when (flow) { DjFlow.STEADY -> 0.5f to 0.5f; DjFlow.BUILD -> 0.9f to 0.1f; DjFlow.WIND_DOWN -> 0.1f to 0.9f }
            val path = Path().apply {
                moveTo(0f, size.height * from)
                cubicTo(size.width * 0.45f, size.height * from, size.width * 0.55f, size.height * to, size.width, size.height * to)
            }
            drawPath(path, if (picked) lamp else Studio.QUIET, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            flow.label,
            Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.labelMedium,
            color = if (picked) Studio.INK else Studio.QUIET,
            textAlign = TextAlign.Center,
        )
    }
}
