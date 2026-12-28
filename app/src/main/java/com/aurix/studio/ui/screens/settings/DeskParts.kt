package com.aurix.studio.ui.screens.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.aurix.studio.ui.components.pageTitleStyle
import com.aurix.studio.ui.screens.InfoMark
import com.aurix.studio.ui.theme.AurixTokens
import com.aurix.studio.ui.theme.LocalUi
import com.aurix.studio.ui.theme.Studio

/*
 * Style Studio's desks as equipment (28 December 2026). A desk's page is a SettingsPageScaffold as any other, told which
 * desk it is; its groups are then units of a rack (a dark faceplate with a number, a name and a lamp, the rows on the
 * panel under it), the jump chips a strip of keys, the preview a monitor, and the rows' controls faders, keys and
 * switches. What the rows are, say and store is the kit's, unchanged: only how they're drawn is here.
 */

/** The desk whose page this is, or null on every other settings page. */
val LocalDesk = staticCompositionLocalOf<SettingsPageId?> { null }

/** Whether controls are drawn as a desk's: on a desk, unless the listener chose the plain ones (Classic controls). */
@Composable
internal fun deskControls(): Boolean = LocalDesk.current != null && !LocalUi.current.classicControls

/** How many of a unit's rows are not as the app comes: its lamp is lit while there is one. */
internal class UnitLamp { var changed by mutableIntStateOf(0) }

internal val LocalUnitLamp = staticCompositionLocalOf<UnitLamp?> { null }

/** Whether a unit's lamp is lit (tests). */
val SettingsUnitLit = SemanticsPropertyKey<Boolean>("settings_unit_lit")
var SemanticsPropertyReceiver.settingsUnitLit by SettingsUnitLit

/** The head of a desk's page: its sign on a key, its name, and in plain words what's on it. */
@Composable
internal fun DeskHead(desk: SettingsPageId, title: String) {
    Row(Modifier.padding(start = 4.dp, end = 4.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(50.dp).clip(LocalUi.current.tile).background(Studio.PANEL).border(1.dp, Studio.EDGE, LocalUi.current.tile), contentAlignment = Alignment.Center) {
            Icon(desk.icon, null, Modifier.size(26.dp), tint = Studio.lamp(MaterialTheme.colorScheme.primary))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, Modifier.testTag(SettingsTags.PAGE_TITLE).semantics { heading() }, style = pageTitleStyle())
            if (desk.plain.isNotBlank()) Text(desk.plain, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A unit's faceplate: its lamp, its name, and its number at the end (drawn, not read out: it only orders the rack). */
@Composable
internal fun UnitPlate(title: String, number: Int, lit: Boolean, open: Boolean, onInfo: (() -> Unit)?) {
    val lamp by animateColorAsState(if (lit) Studio.lamp(MaterialTheme.colorScheme.primary) else Studio.LED_OFF, tween(AurixTokens.Motion.STANDARD), label = "unitLamp")
    val measurer = rememberTextMeasurer()
    val digits = MaterialTheme.typography.labelMedium.copy(color = Studio.QUIET)
    val words = measurer.measure(number.toString().padStart(2, '0'), digits, maxLines = 1)
    val room = with(androidx.compose.ui.platform.LocalDensity.current) { words.size.width.toDp() to words.size.height.toDp() }
    Row(
        Modifier.fillMaxWidth().drawBehind { drawRect(Studio.PANEL) }.heightIn(min = 46.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.size(width = 16.dp, height = 5.dp).drawBehind { drawRoundRect(lamp, cornerRadius = CornerRadius(size.height / 2)) })
        Spacer(Modifier.width(12.dp))
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f, fill = false).semantics { heading() }, style = MaterialTheme.typography.titleMedium, color = Studio.INK)
            if (onInfo != null) InfoMark(open, title, ink = if (open) Studio.INK else Studio.QUIET, onClick = onInfo)
        }
        Spacer(Modifier.width(12.dp))
        Canvas(Modifier.size(room.first, room.second)) { drawText(words) }
    }
}

/** One key of the strip that jumps to a unit: lit while that unit is the one at the top. */
@Composable
internal fun DeskKey(on: Boolean, label: String, onClick: () -> Unit) {
    val ui = LocalUi.current
    val fill by animateColorAsState(if (on) Studio.KEY_LIT else Studio.KEY, tween(AurixTokens.Motion.QUICK), label = "key")
    Column(
        Modifier.height(40.dp).clip(ui.key).background(fill).semantics { selected = on }.clickable(onClick = onClick).padding(horizontal = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) Studio.INK else Studio.QUIET, maxLines = 1)
        KeyLamp(on)
    }
}

@Composable
private fun KeyLamp(on: Boolean) = Box(
    Modifier.padding(top = 3.dp).size(width = 14.dp, height = 3.dp).background(if (on) Studio.lamp(MaterialTheme.colorScheme.primary) else Studio.LED_OFF, RoundedCornerShape(50)),
)

/** Two to four choices as a row of keys, the picked one lit (a desk's `Segmented`). */
@Composable
internal fun <T> DeskKeys(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    val ui = LocalUi.current
    Row(Modifier.fillMaxWidth().height(52.dp).clip(ui.tile).background(Studio.PANEL).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { o ->
            val on = o == selected
            val fill by animateColorAsState(if (on) Studio.KEY_LIT else Studio.KEY, tween(AurixTokens.Motion.QUICK), label = "key")
            Column(
                Modifier.weight(1f).fillMaxHeight().clip(ui.key).background(fill).semantics { this.selected = on }.clickable { onSelect(o) }.padding(horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Text(label(o), style = MaterialTheme.typography.labelLarge, color = if (on) Studio.INK else Studio.QUIET, maxLines = 1, overflow = TextOverflow.Ellipsis)
                KeyLamp(on)
            }
        }
    }
}

/** A choice among many that wrap (a desk's chip): a key that grows with its words. */
@Composable
internal fun DeskChip(on: Boolean, label: String, modifier: Modifier, icon: ImageVector?, onClick: () -> Unit) {
    val ui = LocalUi.current
    val lamp = Studio.lamp(MaterialTheme.colorScheme.primary)
    val fill by animateColorAsState(if (on) Studio.KEY_LIT else Studio.PANEL, tween(AurixTokens.Motion.QUICK), label = "key")
    Row(
        modifier.heightIn(min = 36.dp).clip(ui.key).background(fill).border(if (on) 1.5.dp else 1.dp, if (on) lamp else Studio.EDGE, ui.key)
            .semantics { selected = on }.clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(18.dp), tint = lamp); Spacer(Modifier.width(6.dp)) }
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) Studio.INK else Studio.QUIET)
    }
}

/** A desk's switch: a cap in a well, and the lamp it uncovers when it's on. The row around it is what's tapped. */
@Composable
internal fun DeskSwitch(checked: Boolean) {
    val still = LocalUi.current.reduceMotion
    val x by animateDpAsState(if (checked) 25.dp else 3.dp, if (still) snap() else tween(AurixTokens.Motion.STANDARD), label = "cap")
    val lamp by animateColorAsState(if (checked) Studio.lamp(MaterialTheme.colorScheme.primary) else Studio.LED_OFF, tween(AurixTokens.Motion.STANDARD), label = "lamp")
    val body = RoundedCornerShape(8.dp)
    Box(Modifier.size(width = 52.dp, height = 28.dp).background(Studio.WELL, body).border(1.dp, Studio.KEY_LIT, body), contentAlignment = Alignment.CenterStart) {
        Box(Modifier.offset(x = if (checked) 9.dp else 37.dp).size(width = 6.dp, height = 12.dp).background(lamp, RoundedCornerShape(50)))
        Box(Modifier.offset(x = x).size(width = 24.dp, height = 22.dp).background(if (checked) Studio.METAL else Studio.QUIET, RoundedCornerShape(5.dp)), contentAlignment = Alignment.Center) {
            Box(Modifier.size(width = 2.dp, height = 12.dp).background(Studio.PANEL.copy(alpha = 0.55f)))
        }
    }
}

/** A desk's slider: a fader's cap in its groove, lit up to where it stands, with the marks beside it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DeskFader(
    value: Float, onValueChange: (Float) -> Unit, modifier: Modifier, enabled: Boolean,
    valueRange: ClosedFloatingPointRange<Float>, steps: Int, onValueChangeFinished: () -> Unit,
) {
    val lamp = Studio.lamp(MaterialTheme.colorScheme.primary)
    val mark = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    val cap = RoundedCornerShape(5.dp)
    Slider(
        value = value, onValueChange = onValueChange, modifier = modifier, enabled = enabled, valueRange = valueRange, steps = steps,
        onValueChangeFinished = onValueChangeFinished,
        thumb = {
            Box(Modifier.size(width = 20.dp, height = 30.dp).shadow(3.dp, cap).background(Studio.METAL, cap).border(1.dp, Studio.KEY, cap), contentAlignment = Alignment.Center) {
                Box(Modifier.size(width = 3.dp, height = 20.dp).background(Studio.PANEL, RoundedCornerShape(50)))
            }
        },
        track = { state ->
            val span = state.valueRange.endInclusive - state.valueRange.start
            val f = if (span <= 0f) 0f else ((state.value - state.valueRange.start) / span).coerceIn(0f, 1f)
            Canvas(Modifier.fillMaxWidth().height(30.dp)) {
                scale(if (layoutDirection == LayoutDirection.Rtl) -1f else 1f, 1f) {
                    val y = size.height / 2; val r = 4.dp.toPx()
                    drawLine(Studio.WELL, Offset(r, y), Offset(size.width - r, y), 8.dp.toPx(), StrokeCap.Round)
                    if (f > 0f) drawLine(lamp, Offset(r, y), Offset(r + (size.width - 2 * r) * f, y), 3.dp.toPx(), StrokeCap.Round)
                    // A mark at every step it has, or ten where it glides (or has too many to tell apart).
                    val gaps = if (state.steps in 1..19) state.steps + 1 else 10
                    for (i in 0..gaps) {
                        val x = r + (size.width - 2 * r) * i / gaps
                        val long = if (i == 0 || i == gaps || i * 2 == gaps) 5.dp.toPx() else 3.dp.toPx()
                        drawLine(mark, Offset(x, y + 9.dp.toPx()), Offset(x, y + 9.dp.toPx() + long), 1.dp.toPx())
                    }
                }
            }
        },
    )
}
