package com.aurix.studio.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.aurix.studio.R
import com.aurix.studio.data.DjGesture
import com.aurix.studio.data.DjScores
import com.aurix.studio.data.DjSet
import com.aurix.studio.data.DjVisual
import com.aurix.studio.playback.DjAction
import com.aurix.studio.playback.SongLoop
import com.aurix.studio.playback.DjHands
import com.aurix.studio.tr
import com.aurix.studio.ui.theme.LocalUi
import com.aurix.studio.ui.theme.Studio
import com.aurix.studio.ui.theme.onStudio
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * A theme for the console: how it's laid out and its lamps, always the same instead of another each time. By names of
 * their own, the same in every language.
 */
internal enum class DjTheme(val label: Int, val design: DjConsoleDesign, val lamps: DjConsoleLamps) {
    CLUB(R.string.dj_theme_club, DjConsoleDesign.BATTLE, DjConsoleLamps.CLUB), ICE(R.string.dj_theme_ice, DjConsoleDesign.STUDIO, DjConsoleLamps.ICE),
    VINTAGE(R.string.dj_theme_vintage, DjConsoleDesign.CLASSIC, DjConsoleLamps.VINTAGE), NEON(R.string.dj_theme_neon, DjConsoleDesign.NEON, DjConsoleLamps.ORCHID),
    FESTIVAL(R.string.dj_theme_festival, DjConsoleDesign.BATTLE, DjConsoleLamps.ULTRA), LAGOON(R.string.dj_theme_lagoon, DjConsoleDesign.STUDIO, DjConsoleLamps.LAGOON),
    MEADOW(R.string.dj_theme_sarson, DjConsoleDesign.CLASSIC, DjConsoleLamps.MEADOW), LAVA(R.string.dj_theme_lava, DjConsoleDesign.NEON, DjConsoleLamps.LAVA);

    val look: DjConsoleLook get() = DjConsoleLook(design, lamps)
    companion object { fun of(name: String?): DjTheme? = entries.firstOrNull { it.name == name } }
}

/** What fingers do on the record that plays. Each can be done with a key too. */
internal fun Modifier.deckGestures(on: Set<DjGesture>, done: (DjGesture) -> Unit): Modifier = if (on.isEmpty()) this else composed {
    val say by rememberUpdatedState(done)
    val haptics = com.aurix.studio.ui.theme.rememberHaptics()
    fun fire(g: DjGesture) { if (g in on) { haptics.threshold(); say(g) } }
    testTag("aiDjPlayingDeck").pointerInput(on) {
        detectTapGestures(
            onDoubleTap = if (DjGesture.DOUBLE_TAP in on) ({ fire(DjGesture.DOUBLE_TAP) }) else null,
            onLongPress = if (DjGesture.LONG_PRESS in on) ({ fire(DjGesture.LONG_PRESS) }) else null,
        )
    }.pointerInput(on) {
        var far = 0f
        detectHorizontalDragGestures(onDragStart = { far = 0f }, onDragEnd = {
            if (far > SWIPE.toPx()) fire(DjGesture.SWIPE_RIGHT) else if (far < -SWIPE.toPx()) fire(DjGesture.SWIPE_LEFT)
        }) { change, by -> far += by; change.consume() }
    }
}
private val SWIPE = 36.dp

/** The keys the listener picked for under their thumb. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuickKeys(quick: List<DjAction>, hands: DjHands, loop: SongLoop?, cues: List<Long?>, recording: Boolean, lamp: Color, run: (DjAction) -> Unit) {
    FlowRow(Modifier.testTag("aiDjQuick"), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), maxItemsInEachRow = 3) {
        for (a in quick) {
            val lit = when (a) {
                DjAction.MIX_NOW -> hands.now; DjAction.STAY -> hands.stay; DjAction.LOOP -> loop != null; DjAction.RECORD -> recording
                DjAction.CUE_1, DjAction.CUE_2, DjAction.CUE_3, DjAction.CUE_4 -> cues.getOrNull(a.ordinal - DjAction.CUE_1.ordinal) != null
                else -> false
            }
            PadKey(a.label, lit, lamp, Modifier.weight(1f).testTag("aiDjQuick:" + a.name)) { run(a) }
        }
    }
}

/** The music as it's heard, drawn in the decks' two lamps; a tap draws it another way. Still when nothing plays, and with Reduce motion or Lite mode. */
@Composable
internal fun DjVisualizer(style: DjVisual, live: DjLive, first: Color, second: Color, change: () -> Unit) {
    val name = tr(R.string.visualizer)
    Canvas(
        Modifier.testTag("aiDjVisual").fillMaxWidth().height(if (style == DjVisual.RING) 168.dp else 104.dp).clip(LocalUi.current.smallArt).background(Studio.WELL)
            .clickable(onClickLabel = tr(R.string.change), role = Role.Button, onClick = change).semantics { contentDescription = name }.padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        live.levels?.frame
        val bands = live.levels?.bands
        val n = bands?.size?.coerceAtLeast(8) ?: 32
        drawMusic(style, FloatArray(n) { (bands?.getOrNull(it) ?: 0f).coerceIn(0f, 1f) }, first, second)
    }
}

private fun DrawScope.drawMusic(style: DjVisual, v: FloatArray, first: Color, second: Color) {
    val n = v.size
    val least = 2.dp.toPx()
    fun tint(i: Int) = lerp(first, second, i / (n - 1f))
    when (style) {
        DjVisual.BARS, DjVisual.MIRROR -> {
            val step = size.width / n; val w = step * 0.66f
            for (i in 0 until n) {
                val h = (size.height * v[i]).coerceAtLeast(least)
                drawRoundRect(tint(i), Offset(i * step + (step - w) / 2, if (style == DjVisual.BARS) size.height - h else (size.height - h) / 2), Size(w, h), CornerRadius(w / 2))
            }
        }
        DjVisual.WAVE -> for (side in listOf(-1f, 1f)) {
            val mid = size.height / 2
            fun at(i: Int) = Offset(size.width * i / (n - 1), mid + side * (v[i] * mid * 0.95f).coerceAtLeast(least / 2))
            val line = Path().apply { moveTo(at(0).x, at(0).y); for (i in 1 until n) { val a = at(i - 1); val b = at(i); val m = (a.x + b.x) / 2; cubicTo(m, a.y, m, b.y, b.x, b.y) } }
            val brush = Brush.horizontalGradient(listOf(first, second))
            drawPath(Path().apply { addPath(line); lineTo(size.width, mid); lineTo(0f, mid); close() }, brush, alpha = 0.28f)
            drawPath(line, brush, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        }
        DjVisual.RING -> {
            val r = size.minDimension * 0.27f; val room = size.minDimension / 2 - r
            // Each half the same, the low notes at the foot.
            for (half in listOf(-1, 1)) for (i in 0 until n) {
                val a = PI / 2 + half * PI * (i + 0.5) / n
                val d = Offset(cos(a).toFloat(), sin(a).toFloat())
                drawLine(tint(i), center + d * r, center + d * (r + (room * v[i]).coerceAtLeast(least)), (2 * PI * r / (2 * n) * 0.6f).toFloat(), StrokeCap.Round)
            }
            drawCircle(Studio.EDGE, r * 0.86f, style = Stroke(1.5.dp.toPx()))
        }
    }
}

/** The set so far: its last blend's score, the mean of all, and the keys. */
@Composable
internal fun LiveReport(set: DjSet, modifier: Modifier, open: () -> Unit) {
    val r = DjScores.report(set)
    val ui = LocalUi.current
    val lamp = Studio.lamp(MaterialTheme.colorScheme.primary)
    MaterialTheme(colorScheme = MaterialTheme.colorScheme.onStudio(), typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
        Column(
            modifier.testTag("aiDjLiveReport").fillMaxWidth().clip(ui.card).background(Studio.PANEL).clickable(role = Role.Button, onClick = open).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr(R.string.setup_live), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = Studio.INK)
                r.average?.let { Text(it.toString(), style = MaterialTheme.typography.headlineSmall, color = lamp) }
            }
            Scores(r.scores.takeLast(24), lamp)
            val last = set.blends.last(); val songs = set.songs.associateBy { it.id }
            Text("${songs[last.fromId]?.title.orEmpty()} → ${songs[last.toId]?.title.orEmpty()}" + (r.scores.last()?.let { " · ${it.total}" } ?: ""), style = MaterialTheme.typography.bodySmall, color = Studio.QUIET)
        }
    }
}

/** A bar for each blend, as high as its score. */
@Composable
internal fun Scores(scores: List<com.aurix.studio.data.BlendScore?>, lamp: Color) {
    Canvas(Modifier.fillMaxWidth().height(44.dp).clip(LocalUi.current.smallArt).background(Studio.WELL).padding(6.dp).semantics { }) {
        val slots = maxOf(scores.size, 12); val step = size.width / slots; val w = step * 0.7f
        scores.forEachIndexed { i, s ->
            val h = (size.height * (s?.total ?: 4) / 100f).coerceAtLeast(2.dp.toPx())
            drawRoundRect(if (s == null) Studio.LED_OFF else lamp.copy(alpha = 0.45f + 0.55f * s.total / 100f), Offset(i * step, size.height - h), Size(w, h), CornerRadius(2.dp.toPx()))
        }
    }
}
