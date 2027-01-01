package com.aurix.studio.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aurix.studio.R
import com.aurix.studio.data.prefs.OpenIn
import com.aurix.studio.tr
import com.aurix.studio.ui.components.Record
import com.aurix.studio.ui.theme.AurixIcons
import com.aurix.studio.ui.theme.LocalUi
import com.aurix.studio.ui.theme.Studio
import com.aurix.studio.ui.theme.rememberHaptics
import kotlinx.coroutines.launch

/** The room the two decks stand in, as on the welcome screen. */
private val ROOM = Color(0xFF0B171C)
private const val TURNS_MS = 6_000L
private const val LEAVE_MS = 240
/** The least a deck may be: its words and a piece of its picture. */
private val DECK_LEAST = 168.dp

internal const val CHOOSER_TAG = "modeChooser"

/**
 * "Music or video?" as the app opens: two decks filling the screen, a record on one and a screen on the other. [onPick]
 * gets what was picked, and whether to remember it ([OpenIn]; Settings → Tabs & mini player asks again). Dark whatever the
 * theme, as it follows the welcome.
 */
@Composable
internal fun ModeChooser(onPick: (OpenIn, remember: Boolean) -> Unit) {
    val still = LocalUi.current.reduceMotion
    val scope = rememberCoroutineScope()
    val page = remember { Animatable(1f) }
    var remembered by rememberSaveable { mutableStateOf(false) }
    var picked by remember { mutableStateOf<OpenIn?>(null) }
    // The record turns as the page comes and then rests: turning for as long as it's up, it drew without an end.
    var resting by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) { kotlinx.coroutines.delay(TURNS_MS); resting = true }
    val haptics = rememberHaptics()
    fun pick(what: OpenIn) {
        if (picked != null) return
        picked = what
        haptics.click()
        scope.launch {
            page.animateTo(0f, tween(if (still) 0 else LEAVE_MS, easing = LinearEasing))
            onPick(what, remembered)
        }
    }
    val lamp = Studio.lamp(MaterialTheme.colorScheme.primary)
    val second = Studio.secondLamp(MaterialTheme.colorScheme.primary)
    // It takes every tap: what's under it isn't open yet.
    Box(
        Modifier.fillMaxSize().testTag(CHOOSER_TAG).graphicsLayer { alpha = page.value }.background(ROOM)
            .clickable(remember { MutableInteractionSource() }, indication = null, enabled = true, onClick = {}).safeDrawingPadding(),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth > maxHeight
            val words = LocalDensity.current.fontScale.coerceAtLeast(1f)
            // What the question and the switch under the decks take; the decks share the rest.
            val rest = maxHeight - (60.dp + 68.dp) * words - 28.dp
            val deck = (if (wide) rest else (rest - 12.dp) / 2).coerceAtLeast(DECK_LEAST * words)
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    tr(R.string.mode_title), Modifier.padding(start = 4.dp, top = 14.dp, bottom = 12.dp).semantics { heading() },
                    color = Studio.INK, style = MaterialTheme.typography.headlineMedium,
                )
                val music: @Composable (Modifier) -> Unit = { m ->
                    Deck(tr(R.string.mode_music), tr(R.string.mode_music_info), "mode:music", lamp, m, { pick(OpenIn.MUSIC) }) { w, h -> RecordOnDeck(w, h, lamp, turning = picked == null && !resting) }
                }
                val video: @Composable (Modifier) -> Unit = { m ->
                    Deck(tr(R.string.video), tr(R.string.mode_video_info), "mode:video", second, m, { pick(OpenIn.VIDEO) }) { w, h -> ScreenOnDeck(w, h, second) }
                }
                if (wide) Row(Modifier.fillMaxWidth().height(deck), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    music(Modifier.weight(1f).fillMaxHeight()); video(Modifier.weight(1f).fillMaxHeight())
                } else Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    music(Modifier.fillMaxWidth().height(deck)); video(Modifier.fillMaxWidth().height(deck))
                }
                Remember(remembered, lamp) { remembered = it }
            }
        }
    }
}

/** One of the two: its picture off to the end, its name large at the foot, and a lit key to say it opens. */
@Composable
private fun Deck(title: String, info: String, tag: String, lamp: Color, modifier: Modifier, onClick: () -> Unit, picture: @Composable (Dp, Dp) -> Unit) {
    val ui = LocalUi.current
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val size by animateFloatAsState(if (pressed && !ui.reduceMotion) 0.98f else 1f, tween(120), label = "deck")
    BoxWithConstraints(
        modifier.graphicsLayer { scaleX = size; scaleY = size }.clip(ui.card).background(Studio.PANEL).border(1.dp, if (pressed) lamp else Studio.EDGE, ui.card)
            .clickable(touch, androidx.compose.foundation.LocalIndication.current, role = Role.Button, onClick = onClick).testTag(tag),
    ) {
        val across = maxWidth
        val high = maxHeight
        Box(Modifier.fillMaxSize().clearAndSetSemantics { }) { picture(across, high) }
        // The words stand on the panel itself, never on the picture.
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.34f to Color.Transparent, 0.70f to Studio.PANEL)))
        Row(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 18.dp, end = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, color = Studio.INK, style = MaterialTheme.typography.displaySmall)
                Text(info, color = Studio.QUIET, style = MaterialTheme.typography.bodyMedium)
            }
            Box(Modifier.size(48.dp).clip(ui.key).background(lamp), contentAlignment = Alignment.Center) {
                Icon(AurixIcons.ArrowForward, null, Modifier.size(22.dp), tint = Studio.inkOn(lamp))
            }
        }
    }
}

/** The app's record, partly off the deck, turning. */
@Composable
private fun RecordOnDeck(wide: Dp, high: Dp, lamp: Color, turning: Boolean) {
    val across = minOf(wide * 0.86f, high * 1.16f)
    Box(Modifier.offset(x = wide - across * 0.86f, y = -across * 0.22f).requiredSize(across).border(3.dp, lamp, CircleShape).padding(7.dp)) {
        Record(cover = null, turning = turning, Modifier.fillMaxSize()) {
            Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.fillMaxSize().scale(1.35f))
        }
    }
}

/** A lit screen, partly off the deck: scan lines, the light it throws, and a Play mark. */
@Composable
private fun ScreenOnDeck(wide: Dp, high: Dp, lamp: Color) {
    val across = minOf(wide * 1.04f, high * 1.6f)
    Canvas(Modifier.offset(x = wide - across * 0.88f, y = -across * 0.05f).requiredSize(across, across * 9f / 16f)) {
        val r = CornerRadius(16.dp.toPx())
        val edge = 3.dp.toPx()
        drawRoundRect(Studio.VINYL, cornerRadius = r)
        drawRoundRect(
            Brush.radialGradient(listOf(lamp.copy(alpha = 0.55f), lamp.copy(alpha = 0.06f)), Offset(size.width * 0.5f, size.height * 0.45f), size.width * 0.62f),
            cornerRadius = r,
        )
        val step = 5.dp.toPx()
        var y = step * 2
        while (y < size.height - step) { drawLine(Studio.VINYL.copy(alpha = 0.28f), Offset(edge * 2, y), Offset(size.width - edge * 2, y), 1.5.dp.toPx()); y += step }
        drawRoundRect(lamp, Offset(edge / 2, edge / 2), Size(size.width - edge, size.height - edge), r, style = Stroke(edge))
        val h = size.height * 0.34f
        val cx = size.width * 0.5f; val cy = size.height * 0.46f
        drawPath(Path().apply { moveTo(cx - h * 0.38f, cy - h / 2); lineTo(cx + h * 0.52f, cy); lineTo(cx - h * 0.38f, cy + h / 2); close() }, Studio.INK)
    }
}

@Composable
private fun Remember(on: Boolean, lamp: Color, set: (Boolean) -> Unit) {
    val ui = LocalUi.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp).heightIn(min = 48.dp).clip(ui.key).toggleable(on, role = Role.Checkbox, onValueChange = set).testTag("mode:remember").padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(24.dp).clip(ui.shape(7.dp)).background(if (on) lamp else Studio.KEY).border(1.dp, if (on) lamp else Studio.QUIET, ui.shape(7.dp)), contentAlignment = Alignment.Center) {
            if (on) Icon(AurixIcons.Check, null, Modifier.size(17.dp), tint = Studio.inkOn(lamp))
        }
        Text(tr(R.string.mode_remember), color = Studio.INK, style = MaterialTheme.typography.bodyLarge)
    }
}
