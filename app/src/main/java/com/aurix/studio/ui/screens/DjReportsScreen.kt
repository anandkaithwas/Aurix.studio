package com.aurix.studio.ui.screens

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aurix.studio.R
import com.aurix.studio.data.DjScores
import com.aurix.studio.data.DjSet
import com.aurix.studio.data.SetBlend
import com.aurix.studio.data.SetReport
import com.aurix.studio.data.SetSong
import com.aurix.studio.data.SetsSummary
import com.aurix.studio.data.model.formatDuration
import com.aurix.studio.playback.DjPersonality
import com.aurix.studio.playback.Move
import com.aurix.studio.tr
import com.aurix.studio.ui.components.SubPage
import com.aurix.studio.ui.theme.AurixIcons
import com.aurix.studio.ui.theme.LocalContainer
import com.aurix.studio.ui.theme.LocalUi
import com.aurix.studio.ui.theme.Studio
import java.text.DateFormat
import java.util.Date
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The AI DJ's sets: all of them together, each in the history, and one opened with its charts. */
@Composable
fun DjReportsScreen(bottomPadding: Dp) {
    val c = LocalContainer.current
    val context = LocalContext.current
    val sets by c.djLog.sets.collectAsState()
    DjReportsContent(sets, { shareReport(context, it) }, { c.djLog.delete(it.id) }, bottomPadding)
}

@Composable
internal fun DjReportsContent(sets: List<DjSet>, share: (DjSet) -> Unit, delete: (DjSet) -> Unit, bottomPadding: Dp) {
    val ui = LocalUi.current
    var picked by rememberSaveable { mutableStateOf<Long?>(null) }
    val open = sets.firstOrNull { it.id == picked }
    BackHandler(open != null) { picked = null }
    val lamp = Studio.lamp(MaterialTheme.colorScheme.primary); val second = Studio.secondLamp(MaterialTheme.colorScheme.primary)
    SubPage(
        if (open != null) DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(open.id)) else tr(R.string.report_title), bottomPadding, Modifier.testTag("djReports"), subtitle = if (open != null) listOf(DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(open.id)), moodOf(open)).filter { it.isNotEmpty() }.joinToString(" · ") else tr(R.string.report_info),
        horizontalPadding = 16.dp, spacing = ui.gap(14.dp),
    ) {
        if (open == null) {
            if (sets.isEmpty()) { item(key = "none") { Faint(tr(R.string.report_none)) }; return@SubPage }
            item(key = "all") { Dashboard(DjScores.summary(sets), lamp) }
            item(key = "history") { Text(tr(R.string.report_history), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge) }
            items(sets, key = { it.id }) { s -> SetRow(s, lamp) { picked = s.id } }
            return@SubPage
        }
        val r = DjScores.report(open)
        item(key = "score") { ScorePanel(open, r, lamp) }
        item(key = "text") {
            Panel(tr(R.string.report_text), "djReportText") {
                for (line in reportLines(open, r)) Text(line, style = MaterialTheme.typography.bodyMedium, color = Studio.INK)
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PanelKey(AurixIcons.Share, tr(R.string.share), Modifier.testTag("djReportShare")) { share(open) }
                    PanelKey(AurixIcons.Delete, tr(R.string.delete), Modifier.testTag("djReportDelete")) { picked = null; delete(open) }
                }
            }
        }
        val energy = open.songs.mapNotNull { it.energy }
        if (energy.size >= 3) item(key = "energy") { Panel(tr(R.string.rule_energy), "djReportEnergy") { Curve(energy, lamp) } }
        if (r.tempos.isNotEmpty()) item(key = "bpm") { Panel(tr(R.string.report_tempos), "djReportBpm") { Tempos(r.tempos, lamp) } }
        if (open.songs.count { it.key != null } >= 2) item(key = "keys") {
            Panel(tr(R.string.report_keys), "djReportKeys") {
                Wheel(open.songs.mapNotNull { it.key }, lamp, second)
                if (r.keyed > 0) Text(tr(R.string.report_keys_line, r.inKey, r.keyed), style = MaterialTheme.typography.bodyMedium, color = Studio.INK)
            }
        }
        item(key = "blends") {
            val songs = open.songs.associateBy { it.id }
            Panel(tr(R.string.report_blends), "djReportBlends") { open.blends.forEachIndexed { i, b -> BlendLine(b, songs[b.fromId], songs[b.toId], r.scores[i]?.total, lamp) } }
        }
        item(key = "how") { Faint(tr(R.string.report_score_info)) }
    }
}

private fun dateOf(s: DjSet) = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(s.id))
private fun moodOf(s: DjSet) = DjPersonality.entries.firstOrNull { it.name == s.mood }?.label.orEmpty()
private fun length(ms: Long) = formatDuration((ms / 1000).toInt())

/** The set in words: what it was, its best and weakest blend, and one thing to do about the weakest side of it. */
internal fun reportLines(s: DjSet, r: SetReport): List<String> = buildList {
    val songs = s.songs.associateBy { it.id }
    fun blend(words: Int, i: Int) { val b = s.blends[i]; add(tr(words, songs[b.fromId]?.title.orEmpty(), songs[b.toId]?.title.orEmpty(), r.scores[i]!!.total)) }
    add(tr(R.string.report_line_count, s.songs.size, s.blends.size, length(s.lengthMs)))
    r.average?.let { add(tr(R.string.report_average) + ": $it") }
    r.best?.let { blend(R.string.report_line_best, it) }
    r.weakest?.takeIf { it != r.best }?.let { blend(R.string.report_line_weakest, it) }
    if (r.slowest != null && r.fastest != null) add(tr(R.string.report_line_tempo, r.slowest, r.fastest))
    if (r.keyed > 0) add(tr(R.string.report_keys_line, r.inKey, r.keyed))
    r.advice?.let {
        add(tr(when (it) { SetReport.Advice.BEATS -> R.string.report_tip_beats; SetReport.Advice.KEYS -> R.string.report_tip_keys; SetReport.Advice.TEMPO -> R.string.report_tip_tempo; SetReport.Advice.ENERGY -> R.string.report_tip_energy }))
    }
}

private fun shareReport(context: Context, s: DjSet) {
    val title = tr(R.string.dj_mix_name, dateOf(s))
    val text = (listOf(tr(R.string.app_name) + " · " + title) + reportLines(s, DjScores.report(s)) + "" + s.songs.map { "${length(it.atMs)}  ${it.title} – ${it.artist}" }).joinToString("\n")
    runCatching { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), title)) }
}

@Composable
private fun Panel(title: String?, tag: String, content: @Composable ColumnScope.() -> Unit) {
    val ui = LocalUi.current
    Column(Modifier.testTag(tag).fillMaxWidth().clip(ui.card).background(Studio.PANEL).border(1.dp, Studio.EDGE, ui.card).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        title?.let { Text(it, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, color = Studio.INK) }
        content()
    }
}

@Composable
private fun Figure(value: String, name: String, modifier: Modifier, color: Color = Studio.INK) {
    Column(modifier.semantics(mergeDescendants = true) { }.clip(LocalUi.current.smallArt).background(Studio.WELL).padding(10.dp)) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(name, style = MaterialTheme.typography.labelMedium, color = Studio.QUIET)
    }
}

@Composable
private fun Dashboard(t: SetsSummary, lamp: Color) = Panel(tr(R.string.report_all), "djDashboard") {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Figure(t.average?.toString() ?: "–", tr(R.string.report_average), Modifier.weight(1f), lamp)
        Figure(length(t.lengthMs), tr(R.string.report_time), Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Figure(t.sets.toString(), tr(R.string.report_sets), Modifier.weight(1f))
        Figure(t.blends.toString(), tr(R.string.report_blends), Modifier.weight(1f))
    }
    t.move?.let { Text(tr(R.string.report_effect, moveLabel(it)), style = MaterialTheme.typography.bodyMedium, color = Studio.QUIET) }
}

@Composable
private fun SetRow(s: DjSet, lamp: Color, open: () -> Unit) {
    val r = remember(s) { DjScores.report(s) }
    val ui = LocalUi.current
    Row(
        Modifier.fillMaxWidth().testTag("djSet:" + s.id).clip(ui.card).background(Studio.PANEL).border(1.dp, Studio.EDGE, ui.card).clickable(role = Role.Button, onClick = open).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(dateOf(s), style = MaterialTheme.typography.titleSmall, color = Studio.INK)
            Text(tr(R.string.report_line_count, s.songs.size, s.blends.size, length(s.lengthMs)), style = MaterialTheme.typography.bodySmall, color = Studio.QUIET)
        }
        Text(r.average?.toString() ?: "–", style = MaterialTheme.typography.headlineSmall, color = lamp)
    }
}

@Composable
private fun ScorePanel(s: DjSet, r: SetReport, lamp: Color) = Panel(tr(R.string.report_score), "djReportScore") {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Figure(r.average?.toString() ?: "–", tr(R.string.report_average), Modifier.weight(1f), lamp)
        Figure(length(s.lengthMs), tr(R.string.report_time), Modifier.weight(1f))
    }
    Scores(r.scores, lamp)
}

/** How many songs there were at each tempo. */
@Composable
private fun Tempos(t: List<Pair<Int, Int>>, lamp: Color) {
    val words = rememberTextMeasurer(); val small = MaterialTheme.typography.labelSmall.copy(color = Studio.QUIET)
    val said = t.filter { it.second > 0 }.joinToString { tr(R.string.transition_bpm, "${it.first}–${it.first + SetReport.BPM_STEP - 1}") + ": " + it.second }
    Canvas(Modifier.fillMaxWidth().height(110.dp).semantics { contentDescription = said }) {
        val foot = 18.dp.toPx(); val most = t.maxOf { it.second }; val step = size.width / maxOf(t.size, 5); val w = step * 0.72f
        // As many names as there's room for.
        val every = Math.ceil(30.dp.toPx() / step.toDouble()).toInt().coerceAtLeast(1)
        t.forEachIndexed { i, (bpm, n) ->
            val h = (size.height - foot) * n / most
            if (n > 0) drawRoundRect(lamp, Offset(i * step, size.height - foot - h), Size(w, h), CornerRadius(3.dp.toPx()))
            else drawRoundRect(Studio.LED_OFF, Offset(i * step, size.height - foot - 2.dp.toPx()), Size(w, 2.dp.toPx()))
            if (i % every == 0) drawText(words.measure(bpm.toString(), small), topLeft = Offset(i * step, size.height - foot + 2.dp.toPx()))
        }
    }
}

/** The Camelot wheel: the set's keys lit, neighbours on it go together. Major keys (B) outside, minor (A) inside. */
@Composable
private fun Wheel(keys: List<String>, lamp: Color, second: Color) {
    val words = rememberTextMeasurer(); val small = MaterialTheme.typography.labelSmall
    val count = keys.groupingBy { it }.eachCount()
    Canvas(Modifier.fillMaxWidth().height(210.dp).semantics { contentDescription = count.entries.joinToString { "${it.key}: ${it.value}" } }) {
        val r = size.minDimension / 2
        for ((ring, letter) in listOf('B', 'A').withIndex()) for (n in 1..12) {
            val a = -PI / 2 + 2 * PI * (n % 12) / 12
            val at = center + Offset(cos(a).toFloat(), sin(a).toFloat()) * (r * if (ring == 0) 0.84f else 0.54f)
            val c = count["$n$letter"] ?: 0
            val lit = if (ring == 0) second else lamp
            drawCircle(if (c > 0) lit else Studio.WELL, r * 0.135f, at)
            if (c > 1) drawCircle(Studio.INK, r * 0.135f, at, style = Stroke(1.5.dp.toPx()))
            // A label in the drawing, as large as its key has room for.
            val t = words.measure("$n$letter", small.copy(fontSize = (r * 0.115f).toSp(), color = if (c > 0) Studio.inkOn(lit) else Studio.QUIET))
            drawText(t, topLeft = at - Offset(t.size.width / 2f, t.size.height / 2f))
        }
    }
}

@Composable
private fun BlendLine(b: SetBlend, from: SetSong?, to: SetSong?, score: Int?, lamp: Color) {
    val how = listOfNotNull(
        b.move?.let { m -> Move.entries.firstOrNull { it.name == m } }?.let { moveLabel(it) },
        if (b.decks) tr(R.string.report_decks) else b.apartMs?.let { tr(R.string.report_apart, it) },
        if (from?.key != null && to?.key != null) "${from.key} → ${to.key}" else null,
        if (from?.bpm != null && to?.bpm != null) tr(R.string.transition_bpm, "${from.bpm} → ${to.bpm}") else null,
    ).joinToString(" · ").replaceFirstChar { it.uppercase() }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            Text("${from?.title.orEmpty()} → ${to?.title.orEmpty()}", style = MaterialTheme.typography.bodyMedium, color = Studio.INK, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (how.isNotEmpty()) Text(how, style = MaterialTheme.typography.bodySmall, color = Studio.QUIET)
        }
        Text(score?.toString() ?: "–", style = MaterialTheme.typography.titleMedium, color = if (score != null) lamp else Studio.QUIET)
    }
}
