package com.aurix.studio.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aurix.studio.R
import com.aurix.studio.data.prefs.OpenIn
import com.aurix.studio.tr
import com.aurix.studio.ui.components.Record
import com.aurix.studio.ui.theme.AurixIcons
import com.aurix.studio.ui.theme.LocalUi
import com.aurix.studio.ui.theme.Studio
import com.aurix.studio.ui.theme.isNeutralSeed
import com.aurix.studio.ui.theme.rememberHaptics
import com.aurix.studio.ui.theme.toHsl
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch

/** How long the lights, the record and the film move for as the page comes: then they rest, and nothing is drawn any more. */
private const val SHOW_MS = 6_000
private const val LEAVE_MS = 420
/** The least a side may be: its name, its line and a piece of its picture. */
private val SIDE_LEAST = 224.dp
/** How much higher the slash between the two stands at its end than at its start. */
private val SLANT = 76.dp
/** What "Remember my choice" takes at the foot. */
private val FOOT = 60.dp

internal const val CHOOSER_TAG = "modeChooser"

/** A side's light: its lamp's hue at three strengths. */
internal class StageLight(lamp: Color, ifGrey: Float) {
    private val hue = if (isNeutralSeed(lamp.toArgb())) ifGrey else lamp.toHsl().first
    private fun at(turn: Float, s: Float, l: Float) = Color.hsl(((hue + turn) % 360f + 360f) % 360f, s, l)
    val deep = at(-22f, 0.85f, 0.10f)
    val body = at(-10f, 0.90f, 0.36f)
    val hot = at(6f, 0.96f, 0.55f)
    val glow = at(24f, 1f, 0.68f)
}

/**
 * "Music or video?" as the app opens: two stages of colored light, a record on one and a running film on the other, meeting
 * at a slash. The one picked sweeps over the other. [onPick] gets what was picked, and whether to remember it ([OpenIn];
 * Settings → Tabs & mini player asks again). The same whatever the theme, as it follows the welcome.
 */
@Composable
internal fun ModeChooser(onPick: (OpenIn, remember: Boolean) -> Unit) {
    val still = LocalUi.current.reduceMotion
    val scope = rememberCoroutineScope()
    val page = remember { Animatable(1f) }
    // Where the slash is, of the way from the one side's all to the other's: 0.5 between them.
    val slash = remember { Animatable(if (still) 0.5f else 1.25f) }
    val show = remember { Animatable(if (still) 1f else 0f) }
    var remembered by rememberSaveable { mutableStateOf(false) }
    var picked by remember { mutableStateOf<OpenIn?>(null) }
    LaunchedEffect(Unit) { if (picked == null) slash.animateTo(0.5f, spring(0.72f, Spring.StiffnessLow)) }
    LaunchedEffect(Unit) { show.animateTo(1f, tween(SHOW_MS, easing = LinearOutSlowInEasing)) }
    val haptics = rememberHaptics()
    fun pick(what: OpenIn) {
        if (picked != null) return
        picked = what
        haptics.click()
        scope.launch {
            if (!still) slash.animateTo(if (what == OpenIn.MUSIC) 1.25f else -0.25f, tween(LEAVE_MS, easing = FastOutSlowInEasing))
            page.animateTo(0f, tween(if (still) 0 else 140, easing = LinearEasing))
            onPick(what, remembered)
        }
    }
    val lamp = Studio.lamp(MaterialTheme.colorScheme.primary)
    val warm = remember(lamp) { StageLight(lamp, 14f) }
    val second = Studio.secondLamp(MaterialTheme.colorScheme.primary)
    val cool = remember(second) { StageLight(second, 190f) }
    // It takes every tap: what's under it isn't open yet.
    BoxWithConstraints(
        Modifier.fillMaxSize().testTag(CHOOSER_TAG).graphicsLayer { alpha = page.value }.background(warm.deep)
            .clickable(remember { MutableInteractionSource() }, indication = null, enabled = true, onClick = {}),
    ) {
        val wide = maxWidth > maxHeight
        val words = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val edges = WindowInsets.safeDrawing.asPaddingValues()
        val least = if (wide) SIDE_LEAST * words + edges.calculateTopPadding() + edges.calculateBottomPadding() + FOOT
        else SIDE_LEAST * words * 2 + edges.calculateTopPadding() + edges.calculateBottomPadding() + FOOT * words
        val high = maxOf(maxHeight, least)
        val across = maxWidth
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().height(high)) {
                // ---- The two stages, each all of the page; the slash says how much of the second is seen.
                Stage(warm.deep, Modifier.clearAndSetSemantics { }) {
                    if (wide) MusicStage(Modifier.width(across / 2 + SLANT / 2).height(high), warm, { show.value }, picked == null && !still)
                    else MusicStage(Modifier.fillMaxWidth().height(high / 2 + SLANT / 2), warm, { show.value }, picked == null && !still)
                }
                Stage(cool.body, Modifier.clearAndSetSemantics { }.graphicsLayer { clip = true; shape = Slash(slash.value, wide) }) {
                    if (wide) FilmStage(Modifier.align(Alignment.TopEnd).width(across / 2 + SLANT / 2).height(high), cool) { show.value }
                    else FilmStage(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(high / 2 + SLANT / 2), cool) { show.value }
                }
                Canvas(Modifier.fillMaxSize()) { slashLine(slash.value, wide, warm.glow) }

                // ---- What's read and tapped, over them.
                val start = edges.calculateStartPadding(LocalLayoutDirection.current); val end = edges.calculateEndPadding(LocalLayoutDirection.current)
                val seen = Modifier.graphicsLayer { alpha = if (picked == null) 1f else (1f - kotlin.math.abs(slash.value - 0.5f) * 3f).coerceIn(0f, 1f) }
                val foot = edges.calculateBottomPadding() + FOOT * (if (wide) 1f else words)
                Side(
                    tr(R.string.mode_music), tr(R.string.mode_music_info), "mode:music", warm, if (wide) Slash(0.5f, true, before = true, page = across to high) else Slash(0.5f, false, before = true, page = across to high),
                    seen.then(if (wide) Modifier.width(across / 2 + SLANT / 2).height(high) else Modifier.fillMaxWidth().height(high / 2 + SLANT / 2)),
                    if (wide) PaddingValues(start = start + 20.dp, end = SLANT + 16.dp, bottom = foot) else PaddingValues(start = start + 20.dp, end = end + 20.dp, bottom = SLANT * 0.62f),
                    // The slash climbs toward the key.
                    keyUp = if (wide) 0.dp else SLANT * 0.38f,
                ) { pick(OpenIn.MUSIC) }
                Side(
                    tr(R.string.video), tr(R.string.mode_video_info), "mode:video", cool, if (wide) Slash(0.5f, true, before = false, page = across to high) else Slash(0.5f, false, before = false, page = across to high),
                    seen.align(if (wide) Alignment.TopEnd else Alignment.BottomStart).then(if (wide) Modifier.width(across / 2 + SLANT / 2).height(high) else Modifier.fillMaxWidth().height(high / 2 + SLANT / 2)),
                    if (wide) PaddingValues(start = SLANT / 2 + 20.dp, end = end + 20.dp, bottom = foot) else PaddingValues(start = start + 20.dp, end = end + 20.dp, bottom = foot),
                ) { pick(OpenIn.VIDEO) }
                Text(
                    tr(R.string.mode_title), seen.padding(start = start + 20.dp, top = edges.calculateTopPadding() + 12.dp, end = end + 20.dp).semantics { heading() },
                    color = Color.White, style = MaterialTheme.typography.titleLarge,
                )
                Remember(remembered, seen.align(Alignment.BottomStart).padding(start = start + 12.dp, end = end + 12.dp, bottom = edges.calculateBottomPadding() + 4.dp)) { remembered = it }
            }
        }
    }
}

/** The page's part after the slash at [at] (0 all of it, 1 none), or [before] it. [page]: the whole page, where it cuts only one side's box out of it. */
private class Slash(private val at: Float, private val wide: Boolean, private val before: Boolean = false, private val page: Pair<Dp, Dp>? = null) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val half = SLANT.toPx() / 2
        val all = page?.let { Size(it.first.toPx(), it.second.toPx()) } ?: size
        // One side's box stands at the page's start (before the slash) or at its end.
        val dx = if (page != null && !before) all.width - size.width else 0f
        val dy = if (page != null && !before) all.height - size.height else 0f
        Outline.Generic(Path().apply {
            if (wide) {
                val m = all.width * at - dx; val far = if (before) -1f else size.width + 1f
                moveTo(m + half, -dy); lineTo(far, -dy); lineTo(far, all.height - dy); lineTo(m - half, all.height - dy)
            } else {
                val m = all.height * at - dy; val far = if (before) -1f else size.height + 1f
                moveTo(-dx, m + half); lineTo(-dx, far); lineTo(all.width - dx, far); lineTo(all.width - dx, m - half)
            }
            close()
        })
    }
}

/** The light along the slash. */
private fun DrawScope.slashLine(at: Float, wide: Boolean, glow: Color) {
    val half = SLANT.toPx() / 2
    val a = if (wide) Offset(size.width * at + half, 0f) else Offset(0f, size.height * at + half)
    val b = if (wide) Offset(size.width * at - half, size.height) else Offset(size.width, size.height * at - half)
    for ((w, alpha) in listOf(26f to 0.10f, 14f to 0.20f, 7f to 0.38f)) drawLine(glow.copy(alpha = alpha), a, b, w.dp.toPx())
    drawLine(Color.White, a, b, 2.5.dp.toPx())
}

@Composable
private fun Stage(color: Color, modifier: Modifier, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) =
    Box(modifier.fillMaxSize().background(color), content = content)

/** One of the two, over its stage: its name as large as it goes, and a key to say it opens. */
@Composable
private fun Side(title: String, info: String, tag: String, light: StageLight, shape: Shape, modifier: Modifier, inside: PaddingValues, keyUp: Dp = 0.dp, onClick: () -> Unit) {
    val ui = LocalUi.current
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val size by animateFloatAsState(if (pressed && !ui.reduceMotion) 0.96f else 1f, tween(120), label = "side")
    Box(
        modifier.clip(shape).clickable(touch, androidx.compose.foundation.LocalIndication.current, role = Role.Button, onClick = onClick).testTag(tag),
        contentAlignment = Alignment.BottomStart,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(inside).graphicsLayer { scaleX = size; scaleY = size },
            verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(Modifier.weight(1f)) {
                BasicText(
                    title, maxLines = 1, autoSize = TextAutoSize.StepBased(30.sp, 76.sp, 2.sp),
                    style = MaterialTheme.typography.displayLarge.copy(color = Color.White, fontWeight = androidx.compose.ui.text.font.FontWeight.Black),
                )
                Text(info, color = Color.White.copy(alpha = 0.92f), style = MaterialTheme.typography.bodyLarge)
            }
            Box(Modifier.padding(bottom = keyUp).size(60.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                Icon(AurixIcons.ArrowForward, null, Modifier.size(28.dp), tint = light.deep)
            }
        }
    }
}

/** The two stages side by side, meeting at the slash: the head of the tour, as of the first screen. They stand still. */
@Composable
internal fun TwoStages(modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    val warm = remember(accent) { StageLight(Studio.lamp(accent), 14f) }
    val cool = remember(accent) { StageLight(Studio.secondLamp(accent), 190f) }
    BoxWithConstraints(modifier.clearAndSetSemantics { }) {
        val part = Modifier.width(maxWidth / 2 + SLANT / 2).height(maxHeight)
        MusicStage(part, warm, { 1f }, turning = false)
        Box(Modifier.fillMaxSize().graphicsLayer { clip = true; shape = Slash(0.5f, true) }.background(cool.body)) { FilmStage(part.align(Alignment.TopEnd), cool) { 1f } }
        Canvas(Modifier.fillMaxSize()) { slashLine(0.5f, true, warm.glow) }
    }
}

/** Stage lights from behind a record, its sound going out in rings, and the arm on it. */
@Composable
private fun MusicStage(modifier: Modifier, light: StageLight, show: () -> Float, turning: Boolean) = BoxWithConstraints(modifier.clip(androidx.compose.ui.graphics.RectangleShape).background(Brush.verticalGradient(listOf(light.body, light.deep)))) {
    val disc = minOf(maxWidth * 0.86f, maxHeight * 0.92f)
    val x = maxWidth - disc * 0.40f
    val y = maxHeight * 0.40f
    Canvas(Modifier.fillMaxSize()) {
        val c = Offset(x.toPx(), y.toPx())
        val far = size.width + size.height
        drawRect(Brush.radialGradient(listOf(light.hot, light.body, Color.Transparent), c, size.width * 1.05f))
        rotate(-26f + 26f * show(), c) {
            val beam = Path()
            for (i in 0 until 16) {
                val a = Math.toRadians(i * 22.5).toFloat(); val w = Math.toRadians(if (i % 2 == 0) 6.5 else 3.0).toFloat()
                beam.moveTo(c.x, c.y); beam.lineTo(c.x + far * cos(a - w), c.y + far * sin(a - w)); beam.lineTo(c.x + far * cos(a + w), c.y + far * sin(a + w)); beam.close()
            }
            drawPath(beam, Brush.radialGradient(listOf(light.glow.copy(alpha = 0.75f), light.glow.copy(alpha = 0f)), c, size.width * 1.15f))
        }
        val r = disc.toPx() / 2
        for (i in 1..4) {
            val out = r * (1f + 0.17f * i * (0.55f + 0.45f * show()))
            drawCircle(Color.White.copy(alpha = 0.34f - 0.07f * i), out, c, style = Stroke((3.5f - 0.6f * i).dp.toPx()))
        }
        drawCircle(Brush.radialGradient(0.80f to Color.Black.copy(alpha = 0.55f), 1f to Color.Transparent, center = c + Offset(-6.dp.toPx(), 14.dp.toPx()), radius = r * 1.16f), r * 1.16f, c + Offset(-6.dp.toPx(), 14.dp.toPx()))
    }
    // Asked once it's over, not at every step of it.
    val moving by remember { derivedStateOf { show() < 1f } }
    Box(Modifier.offset(x - disc / 2, y - disc / 2).requiredSize(disc)) {
        Record(cover = null, turning = turning && moving, Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(light.body, light.deep))))
            Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.fillMaxSize().scale(1.3f))
        }
    }
    Foot(light)
}

/** A film running through, slanted like the slash: a sunset on the ghats, a city at night, hills; Play on the one in the middle. */
@Composable
private fun FilmStage(modifier: Modifier, light: StageLight, show: () -> Float) = BoxWithConstraints(modifier.background(Brush.verticalGradient(listOf(light.body, light.deep)))) {
    val high = minOf(maxHeight * 0.52f, maxWidth * 0.50f)
    // Drawn past its own half: as it sweeps up over the other it has to be there already.
    Canvas(Modifier.fillMaxSize()) {
        val c = Offset(size.width * 0.56f, size.height * 0.36f)
        drawRect(Brush.radialGradient(listOf(light.hot, light.body, light.body.copy(alpha = 0f)), c, size.width * 0.95f), Offset(-size.width, -size.height * 2), Size(size.width * 3, size.height * 3))
        // The projector's light, from the corner.
        val from = Offset(size.width * 1.05f, size.height * 1.02f)
        drawPath(Path().apply { moveTo(from.x, from.y); lineTo(-size.width * 0.2f, size.height * 0.05f); lineTo(size.width * 0.75f, -size.height * 0.1f); close() },
            Brush.radialGradient(listOf(light.glow.copy(alpha = 0.65f), light.glow.copy(alpha = 0.05f)), from, size.width * 1.2f))
        val strip = high.toPx(); val frame = strip * 1.28f; val gap = strip * 0.07f
        rotate(-Math.toDegrees(kotlin.math.atan2(SLANT.toPx().toDouble(), size.width.toDouble())).toFloat(), c) {
            val top = c.y - strip / 2
            drawRect(Color.Black.copy(alpha = 0.38f), Offset(-size.width, top + 12.dp.toPx()), Size(size.width * 3, strip))
            drawRect(Color(0xFF0A0A0D), Offset(-size.width, top), Size(size.width * 3, strip))
            val run = (1f - show()) * (frame + gap) * 3
            val first = c.x - frame / 2 + run
            val hole = strip * 0.065f
            var h = (first % (hole * 2.4f)) - size.width
            while (h < size.width * 2) {
                for (v in listOf(top + strip * 0.035f, top + strip * 0.90f)) drawRoundRect(light.glow.copy(alpha = 0.9f), Offset(h, v), Size(hole * 1.25f, hole), CornerRadius(hole * 0.28f))
                h += hole * 2.4f
            }
            for (i in -5..2) {
                val left = first + i * (frame + gap)
                if (left > size.width * 1.3f || left + frame < -size.width * 0.3f) continue
                scene(Math.floorMod(i, 3), Rect(Offset(left, top + strip * 0.135f), Size(frame, strip * 0.73f)))
            }
        }
        // Play stays where it is: the film runs under it.
        val r = strip * 0.235f
        drawCircle(Color.Black.copy(alpha = 0.30f), r * 1.22f, c)
        drawCircle(Color.White, r, c)
        val s = r * 0.52f
        drawPath(Path().apply { moveTo(c.x - s * 0.72f, c.y - s); lineTo(c.x + s * 1.08f, c.y); lineTo(c.x - s * 0.72f, c.y + s); close() }, light.deep)
    }
    Foot(light)
}

/** Under a side's words, so that they read on any light. */
@Composable
private fun Foot(light: StageLight) = Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.36f to Color.Transparent, 0.70f to light.deep.copy(alpha = 0.86f), 1f to light.deep)))

/** One picture of the film. */
private fun DrawScope.scene(which: Int, at: Rect) = clipRect(at.left, at.top, at.right, at.bottom) {
    translate(at.left, at.top) {
        val w = at.width; val h = at.height
        fun hills(base: Float, rise: Float, turn: Float, c: Color) = drawPath(Path().apply {
            moveTo(0f, h); lineTo(0f, h * base)
            for (k in 0..24) lineTo(w * k / 24f, h * (base - rise * (0.5f + 0.5f * sin(k * 0.52f + turn))))
            lineTo(w, h); close()
        }, c)
        when (which) {
            // Evening on the ghats: the sun going into the river, temple towers before it.
            0 -> {
                drawRect(Brush.verticalGradient(listOf(Color(0xFF3B1464), Color(0xFFE0457B), Color(0xFFFFB347)), 0f, h * 0.66f), size = Size(w, h))
                drawCircle(Color(0xFFFFF0B8), h * 0.20f, Offset(w * 0.5f, h * 0.56f))
                drawRect(Brush.verticalGradient(listOf(Color(0xFFB23A5E), Color(0xFF33104F)), h * 0.66f, h), Offset(0f, h * 0.66f), Size(w, h * 0.34f))
                for (k in 0..4) drawLine(Color(0xFFFFD98A).copy(alpha = 0.8f - 0.13f * k), Offset(w * (0.40f - 0.02f * k), h * (0.71f + 0.055f * k)), Offset(w * (0.60f + 0.02f * k), h * (0.71f + 0.055f * k)), h * 0.014f, StrokeCap.Round)
                val dusk = Color(0xFF230A3A)
                for ((x, t, b) in listOf(Triple(0.07f, 0.30f, 0.050f), Triple(0.19f, 0.20f, 0.065f), Triple(0.82f, 0.16f, 0.070f), Triple(0.95f, 0.32f, 0.052f))) {
                    // A tower bows out and closes at the top, on its porch; a flag over it.
                    drawPath(Path().apply {
                        moveTo(w * (x - b), h * 0.60f); cubicTo(w * (x - b), h * (t + 0.20f), w * (x - b * 0.45f), h * (t + 0.08f), w * (x - b * 0.16f), h * t)
                        lineTo(w * (x + b * 0.16f), h * t); cubicTo(w * (x + b * 0.45f), h * (t + 0.08f), w * (x + b), h * (t + 0.20f), w * (x + b), h * 0.60f); close()
                    }, dusk)
                    drawRect(dusk, Offset(w * (x - b * 1.35f), h * 0.58f), Size(w * b * 2.7f, h * 0.11f))
                    drawLine(dusk, Offset(w * x, h * t), Offset(w * x, h * (t - 0.11f)), h * 0.012f)
                    drawPath(Path().apply { moveTo(w * x, h * (t - 0.11f)); lineTo(w * (x + 0.042f), h * (t - 0.085f)); lineTo(w * x, h * (t - 0.055f)); close() }, Color(0xFFFF6A2B))
                }
                // The steps down to the water.
                for (k in 0..2) drawRect(dusk.copy(alpha = 1f - 0.25f * k), Offset(0f, h * (0.66f + 0.03f * k)), Size(w * (0.30f - 0.05f * k), h * 0.03f))
            }
            // A city at night.
            1 -> {
                drawRect(Brush.verticalGradient(listOf(Color(0xFF050B2C), Color(0xFF1B3FA8), Color(0xFF7A4FE0)), 0f, h), size = Size(w, h))
                drawCircle(Color(0xFFF4F7FF), h * 0.10f, Offset(w * 0.80f, h * 0.22f))
                val tops = floatArrayOf(0.52f, 0.34f, 0.60f, 0.42f, 0.24f, 0.56f, 0.38f, 0.50f, 0.64f)
                tops.forEachIndexed { k, t ->
                    val bw = w / tops.size
                    drawRect(Color(0xFF060A1E), Offset(k * bw, h * t), Size(bw * 0.92f, h))
                    var y = t + 0.07f; var n = k
                    while (y < 0.95f) { for (q in 0..1) if ((n * 7 + q * 5 + k * 3) % 4 != 0) drawRect(if ((n + q) % 3 == 0) Color(0xFF6BE8FF) else Color(0xFFFFD36B), Offset(k * bw + bw * (0.18f + 0.36f * q), h * y), Size(bw * 0.20f, h * 0.045f)); y += 0.10f; n++ }
                }
            }
            // Hills in the morning.
            else -> {
                drawRect(Brush.verticalGradient(listOf(Color(0xFF12B5C9), Color(0xFFBFF3D0), Color(0xFFFFF2A8)), 0f, h * 0.8f), size = Size(w, h))
                drawCircle(Color.White, h * 0.13f, Offset(w * 0.26f, h * 0.30f))
                hills(0.72f, 0.34f, 0.4f, Color(0xFF2FA58A)); hills(0.86f, 0.28f, 2.6f, Color(0xFF14705F)); hills(1.0f, 0.24f, 4.4f, Color(0xFF083D38))
            }
        }
    }
}

@Composable
private fun Remember(on: Boolean, modifier: Modifier, set: (Boolean) -> Unit) {
    val ui = LocalUi.current
    Row(
        modifier.heightIn(min = 48.dp).clip(ui.key).toggleable(on, role = Role.Checkbox, onValueChange = set).testTag("mode:remember").padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(24.dp).clip(ui.shape(7.dp)).background(if (on) Color.White else Color.Black.copy(alpha = 0.25f)).border(2.dp, Color.White, ui.shape(7.dp)), contentAlignment = Alignment.Center) {
            if (on) Icon(AurixIcons.Check, null, Modifier.size(17.dp), tint = Color.Black)
        }
        Text(tr(R.string.mode_remember), color = Color.White, style = MaterialTheme.typography.bodyLarge)
    }
}
