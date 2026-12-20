package com.aurix.studio.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.aurix.studio.R
import com.aurix.studio.data.model.Song
import com.aurix.studio.data.prefs.AiEqAmount
import com.aurix.studio.playback.AiEqState
import com.aurix.studio.playback.EqPresets
import com.aurix.studio.tr
import com.aurix.studio.ui.theme.LocalUi
import com.aurix.studio.ui.theme.Studio

/** The panel's curve goes this far up and down (dB). */
private const val SPAN_DB = 8f

/** What the AI Equalizer says it's doing. */
internal fun aiEqLine(on: Boolean, s: AiEqState, song: Song?): String = tr(
    when {
        !on -> R.string.off
        song == null || s.phase == AiEqState.Phase.WAITING -> R.string.ai_eq_waiting
        // The sound's already on to another song than the screen, or the other way round: that song's not been heard yet.
        s.phase == AiEqState.Phase.LISTENING || s.songId != song.id -> R.string.ai_eq_listening
        s.flat -> R.string.ai_eq_flat
        else -> R.string.ai_eq_tuned
    },
)

/**
 * The AI Equalizer at work: the song, the change being made to it now at each band (what the filters really do, never a
 * made-up curve), and how far it may go. Equipment, as the DJ console is: dark on light pages, left to right.
 */
@Composable
internal fun AiEqPanel(on: Boolean, amount: AiEqAmount, state: AiEqState, song: Song?, onAmount: (AiEqAmount) -> Unit, modifier: Modifier = Modifier) =
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        val ui = LocalUi.current
        val lamp = Studio.lamp(MaterialTheme.colorScheme.primary)
        val live = on && song != null && state.songId == song.id
        Column(
            modifier.widthIn(max = 560.dp).fillMaxWidth().clip(ui.card).background(Studio.PANEL).border(1.dp, Studio.EDGE, ui.card)
                .padding(horizontal = 12.dp, vertical = 14.dp).testTag("aiEqPanel"),
        ) {
            Text(aiEqLine(on, state, song), Modifier.testTag("aiEqLine"), style = MaterialTheme.typography.labelMedium, color = if (on) lamp else Studio.QUIET)
            if (song != null) {
                Text(song.title, style = MaterialTheme.typography.titleMedium, color = Studio.INK, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(song.artistText, style = MaterialTheme.typography.bodySmall, color = Studio.QUIET, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val bands = List(state.curve.size) { i -> animateFloatAsState(if (live) state.curve[i] else 0f, tween(if (ui.reduceMotion) 0 else 450), label = "band") }
            Curve(bands, if (on) lamp else Studio.QUIET, Modifier.fillMaxWidth().padding(top = 12.dp).height(150.dp))
            Row(Modifier.fillMaxWidth().padding(top = 4.dp).clearAndSetSemantics { }) {
                EqPresets.labels.forEach {
                    Text(it, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = Studio.QUIET, textAlign = TextAlign.Center, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
                }
            }
            Text(tr(R.string.strength), Modifier.padding(top = 14.dp, bottom = 6.dp), style = MaterialTheme.typography.labelMedium, color = Studio.QUIET)
            Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AiEqAmount.entries.forEach { a ->
                    val picked = a == amount
                    Box(
                        Modifier.weight(1f).heightIn(min = 48.dp).clip(ui.key).background(if (picked) Studio.KEY_LIT else Studio.WELL)
                            .then(if (picked && on) Modifier.border(1.5.dp, lamp, ui.key) else Modifier)
                            .selectable(picked, enabled = on, role = Role.RadioButton) { onAmount(a) }.padding(horizontal = 4.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(a.label, style = MaterialTheme.typography.labelLarge, color = if (picked && on) Studio.INK else Studio.QUIET, textAlign = TextAlign.Center) }
                }
            }
        }
    }

/** A bar for each band from the middle line, up or down, and the curve over them. The bands are read while drawing. */
@Composable
private fun Curve(bands: List<State<Float>>, lamp: Color, modifier: Modifier) {
    Canvas(modifier.clearAndSetSemantics { }) {
        val step = size.width / bands.size
        fun y(db: Float) = size.height / 2 - (db / SPAN_DB).coerceIn(-1f, 1f) * (size.height / 2 - 4.dp.toPx())
        for (db in listOf(-6f, 0f, 6f)) drawLine(if (db == 0f) Studio.KEY_LIT else Studio.EDGE, Offset(0f, y(db)), Offset(size.width, y(db)), 1.dp.toPx())
        val points = bands.mapIndexed { i, b -> Offset(step * (i + 0.5f), y(b.value)) }
        val w = step * 0.5f
        val zero = y(0f)
        for (p in points) drawRoundRect(
            lamp.copy(alpha = 0.35f), Offset(p.x - w / 2, minOf(p.y, zero)), Size(w, kotlin.math.abs(p.y - zero)), CornerRadius(2.dp.toPx()),
        )
        val line = Path().apply {
            moveTo(points.first().x, points.first().y)
            for (i in 1 until points.size) {
                val (a, b) = points[i - 1] to points[i]
                val middle = (a.x + b.x) / 2
                cubicTo(middle, a.y, middle, b.y, b.x, b.y)
            }
        }
        drawPath(line, lamp, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
    }
}
