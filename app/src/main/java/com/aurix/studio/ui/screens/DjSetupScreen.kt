package com.aurix.studio.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aurix.studio.R
import com.aurix.studio.data.DjGesture
import com.aurix.studio.data.DjLayout
import com.aurix.studio.data.DjPanel
import com.aurix.studio.data.DjSetup
import com.aurix.studio.data.DjVisual
import com.aurix.studio.playback.DjAction
import com.aurix.studio.tr
import com.aurix.studio.ui.components.AurixChip
import com.aurix.studio.ui.components.AurixSheet
import com.aurix.studio.ui.components.AurixSwitch
import com.aurix.studio.ui.components.AurixTextButton
import com.aurix.studio.ui.components.SubPage
import com.aurix.studio.ui.theme.AurixIcons
import com.aurix.studio.ui.theme.LocalContainer
import com.aurix.studio.ui.theme.LocalUi
import com.aurix.studio.ui.theme.Studio

internal val DjPanel.label: String get() = tr(
    when (this) {
        DjPanel.LANES -> R.string.setup_lanes; DjPanel.QUICK -> R.string.setup_quick; DjPanel.VISUAL -> R.string.visualizer; DjPanel.BLEND -> R.string.dj_tab_blend
        DjPanel.PADS -> R.string.dj_tab_pads; DjPanel.SET -> R.string.dj_tab_set; DjPanel.REPORT -> R.string.setup_live; DjPanel.MOODS -> R.string.setup_moods; DjPanel.NEXT -> R.string.up_next
    },
)
private val DjVisual.label: String get() = tr(when (this) { DjVisual.BARS -> R.string.bars; DjVisual.WAVE -> R.string.wave; DjVisual.RING -> R.string.ring; DjVisual.MIRROR -> R.string.setup_mirror })
private val DjGesture.label: String get() = tr(when (this) { DjGesture.DOUBLE_TAP -> R.string.double_tap; DjGesture.LONG_PRESS -> R.string.long_press; DjGesture.SWIPE_LEFT -> R.string.swipe_left; DjGesture.SWIPE_RIGHT -> R.string.swipe_right })

/** How the AI DJ's page is laid out and worked: its panels, its console's theme, gestures, a keyboard's shortcuts and the quick controls. */
@Composable
fun DjSetupScreen(bottomPadding: Dp) {
    val store = LocalContainer.current.djSetup
    val s by store.flow.collectAsState()
    DjSetupContent(s, store::change, { store.onKey = it }, bottomPadding)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DjSetupContent(s: DjSetup, change: ((DjSetup) -> DjSetup) -> Unit, listen: (((Int) -> Unit)?) -> Unit, bottomPadding: Dp) {
    val ui = LocalUi.current
    var gesture by remember { mutableStateOf<DjGesture?>(null) }
    var waiting by remember { mutableStateOf<DjAction?>(null) }
    DisposableEffect(waiting) {
        val a = waiting
        listen(if (a == null) null else { code -> change { it.key(a, code) }; waiting = null })
        onDispose { listen(null) }
    }
    SubPage(tr(R.string.setup_title), bottomPadding, Modifier.testTag("djSetup"), subtitle = tr(R.string.setup_info), horizontalPadding = 16.dp, spacing = ui.gap(14.dp)) {
        item(key = "layouts") {
            SetupGroup(tr(R.string.layout)) {
                Chips {
                    for ((name, l) in DjLayout.BUILT_IN) AurixChip(s.layout == l, { change { it.copy(layout = l) } }, name, Modifier.testTag("djLayout:$name"))
                    s.saved.forEachIndexed { i, l -> AurixChip(s.layout == l, { change { it.copy(layout = l) } }, tr(R.string.setup_mine, i + 1), Modifier.testTag("djLayout:$i")) }
                }
                val kept = DjLayout.BUILT_IN.any { it.second == s.layout } || s.layout in s.saved
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!kept && s.saved.size < DjSetup.MOST_SAVED) AurixTextButton({ change { it.copy(saved = it.saved + it.layout) } }, Modifier.testTag("djLayoutSave")) { Text(tr(R.string.setup_save)) }
                    if (s.layout in s.saved) AurixTextButton({ change { it.copy(saved = it.saved - it.layout) } }, Modifier.testTag("djLayoutDelete")) { Text(tr(R.string.delete)) }
                }
            }
        }
        item(key = "panels") {
            SetupGroup(tr(R.string.setup_panels)) {
                Column {
                    for (p in s.layout.panels + (DjPanel.entries - s.layout.panels.toSet())) PanelRow(p, s, change)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(tr(R.string.setup_open), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    val name = tr(R.string.setup_open)
                    AurixSwitch(s.layout.open, { v -> change { it.copy(layout = it.layout.copy(open = v)) } }, Modifier.testTag("djOpen").semantics { contentDescription = name })
                }
            }
        }
        item(key = "themes") {
            SetupGroup(tr(R.string.setup_theme)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AurixChip(s.theme == null, { change { it.copy(theme = null) } }, tr(R.string.setup_theme_new), Modifier.testTag("djTheme:NEW"))
                    for (row in DjTheme.entries.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (t in row) ThemeCard(t, s.theme == t.name, Modifier.weight(1f)) { change { it.copy(theme = t.name) } }
                    }
                }
            }
        }
        item(key = "visual") {
            SetupGroup(tr(R.string.visualizer)) { Chips { for (v in DjVisual.entries) AurixChip(s.visual == v, { change { it.copy(visual = v) } }, v.label, Modifier.testTag("djVisual:" + v.name)) } }
        }
        item(key = "quick") {
            SetupGroup(tr(R.string.setup_quick)) {
                Faint(tr(R.string.setup_quick_info, DjSetup.MOST_QUICK))
                Chips {
                    for (a in DjAction.entries) AurixChip(a in s.quick, {
                        change { if (a in it.quick) it.copy(quick = it.quick - a) else if (it.quick.size < DjSetup.MOST_QUICK) it.copy(quick = it.quick + a) else it }
                    }, a.label, Modifier.testTag("djQuick:" + a.name))
                }
            }
        }
        item(key = "gestures") {
            SetupGroup(tr(R.string.setup_gestures)) { Column { for (g in DjGesture.entries) Line(g.label, s.gestures[g]?.label ?: tr(R.string.nothing), Modifier.testTag("djGesture:" + g.name)) { gesture = g } } }
        }
        item(key = "keys") {
            SetupGroup(tr(R.string.setup_keys)) {
                Faint(tr(R.string.setup_keys_info))
                Column {
                    for (a in DjAction.entries) Line(
                        a.label, if (waiting == a) tr(R.string.setup_press) else s.keys.entries.firstOrNull { it.value == a }?.let { DjSetup.nameOf(it.key) } ?: tr(R.string.none), Modifier.testTag("djKey:" + a.name)
                    ) { waiting = if (waiting == a) null else a }
                }
                waiting?.takeIf { it in s.keys.values }?.let { a -> AurixTextButton({ change { it.key(a, null) }; waiting = null }, Modifier.testTag("djKeyClear")) { Text(tr(R.string.remove) + ": " + a.label) } }
            }
        }
        item(key = "reset") { AurixTextButton({ change { DjSetup(saved = it.saved) } }, Modifier.testTag("djReset")) { Text(tr(R.string.reset)) } }
    }
    gesture?.let { g ->
        AurixSheet({ gesture = null }) { close ->
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
                Text(g.label, Modifier.padding(bottom = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                for (a in listOf<DjAction?>(null) + DjAction.entries) Row(
                    Modifier.fillMaxWidth().testTag("djPick:" + (a?.name ?: "NONE")).heightIn(min = 48.dp).selectable(s.gestures[g] == a, role = Role.RadioButton) {
                        change { it.copy(gestures = if (a == null) it.gestures - g else it.gestures + (g to a)) }; close { gesture = null }
                    }, verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(a?.label ?: tr(R.string.nothing), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    if (s.gestures[g] == a) Icon(AurixIcons.Check, null, Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
internal fun SetupGroup(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        content()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(content: @Composable () -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }

@Composable
private fun PanelRow(p: DjPanel, s: DjSetup, change: ((DjSetup) -> DjSetup) -> Unit) {
    val at = s.layout.panels.indexOf(p); val on = at >= 0
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(p.label, Modifier.weight(1f).alpha(if (on) 1f else 0.6f), style = MaterialTheme.typography.bodyLarge)
        if (on) {
            Arrow(AurixIcons.ChevronUp, tr(R.string.move_up) + ": " + p.label, at > 0, Modifier.testTag("djUp:" + p.name)) { change { it.move(p, -1) } }
            Arrow(AurixIcons.ChevronDown, tr(R.string.move_down) + ": " + p.label, at < s.layout.panels.lastIndex, Modifier.testTag("djDown:" + p.name)) { change { it.move(p, 1) } }
        }
        Spacer(Modifier.size(8.dp))
        val name = p.label
        AurixSwitch(on, { v -> change { it.show(p, v) } }, Modifier.testTag("djPanel:" + p.name).semantics { contentDescription = name })
    }
}

@Composable
private fun Arrow(icon: ImageVector, name: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.size(48.dp).alpha(if (enabled) 1f else 0.3f).clip(LocalUi.current.key).clickable(enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = name }, contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(22.dp))
    }
}

@Composable
private fun Line(name: String, value: String, modifier: Modifier, onClick: () -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Button, onClick = onClick), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(value, Modifier.widthIn(max = 160.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End)
    }
}

/** A console in small: its two records under its own lamps. */
@Composable
private fun ThemeCard(t: DjTheme, picked: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val ui = LocalUi.current
    val a = Studio.lamp(t.lamps.first ?: MaterialTheme.colorScheme.primary); val b = Studio.lamp(t.lamps.second ?: MaterialTheme.colorScheme.primary)
    Column(
        modifier.testTag("djTheme:" + t.name).clip(ui.key).background(Studio.PANEL).border(if (picked) 2.dp else 1.dp, if (picked) a else Studio.EDGE, ui.key)
            .selectable(picked, role = Role.RadioButton, onClick = onClick).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Canvas(Modifier.fillMaxWidth().height(44.dp)) {
            val r = size.height / 2
            for ((x, lamp) in listOf(r to a, size.width - r to b)) {
                drawCircle(androidx.compose.ui.graphics.Color.Black, r, Offset(x, r)); drawCircle(lamp, r - 1.dp.toPx(), Offset(x, r), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx())); drawCircle(lamp, r * 0.28f, Offset(x, r))
            }
            val left = r * 2 + 10.dp.toPx(); val w = size.width - 2 * left
            for (i in 0 until 6) { val h = size.height * (0.3f + 0.1f * ((i * 3) % 5)); drawRoundRect(if (i < 3) a else b, Offset(left + w * i / 6, (size.height * 0.72f - h).coerceAtLeast(0f)), Size(w / 9, h), CornerRadius(2.dp.toPx())) }
            drawRoundRect(Studio.LED_OFF, Offset(left, size.height * 0.84f), Size(w, 3.dp.toPx()), CornerRadius(2.dp.toPx()))
            drawRoundRect(Studio.INK, Offset(left + w * 0.3f, size.height * 0.76f), Size(6.dp.toPx(), size.height * 0.24f), CornerRadius(2.dp.toPx()))
        }
        Text(tr(t.label), style = MaterialTheme.typography.labelLarge, color = Studio.INK)
    }
}
