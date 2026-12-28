package com.aurix.studio.ui.theme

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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/*
 * Aurix.Studio's own backgrounds, one for each of its Vibes ([com.aurix.studio.data.looks.BuiltInLooks]): the studio at
 * night and its tape room, and the places its music comes from. Flat shapes in a few inks, strongest at the top, where a
 * page has its title and not its lists. Each has a dark and a light palette: the page, then three inks.
 */

/** The kinds drawn here. */
internal val VIBE_KINDS = setOf(
    BackdropKind.SKYLINE, BackdropKind.REELS, BackdropKind.GHAT, BackdropKind.SARSON,
    BackdropKind.GARLAND, BackdropKind.SAWAN, BackdropKind.JAALI, BackdropKind.AKHADA,
)

/** The ones with something that moves: the rain falls, the river's light drifts. */
internal val VIBE_MOVING = setOf(BackdropKind.GHAT, BackdropKind.SAWAN)

/** Draws one of [VIBE_KINDS] at animation time [t] (0..1), always the same but for what moves. */
internal fun DrawScope.vibeDesign(kind: BackdropKind, colors: List<Color>, dark: Boolean, t: Float, density: Float) {
    // Lines and lamps as large as the picture is: on a small sleeve the same scene, not a corner of it in close-up.
    val d = maxOf(minOf(size.width, size.height) / 390f, density * 0.55f)
    val (base, a, b, c) = colors
    drawRect(base)
    val r = Random(kind.name.length * 7919 + 31)
    when (kind) {
        BackdropKind.SKYLINE -> skyline(r, base, a, b, c, d)
        BackdropKind.REELS -> reels(base, a, b, c)
        BackdropKind.GHAT -> ghat(r, base, a, b, c, dark, t, d)
        BackdropKind.SARSON -> sarson(r, a, b, c, d)
        BackdropKind.GARLAND -> garland(a, b, c, d)
        BackdropKind.SAWAN -> sawan(r, a, b, c, t, d)
        BackdropKind.JAALI -> jaali(a, b, c, d)
        BackdropKind.AKHADA -> akhada(r, a, b, c, d)
        else -> {}
    }
}

private fun DrawScope.light(color: Color, alpha: Float, at: Offset, radius: Float) =
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = alpha), Color.Transparent), at, radius), radius, at)

/** Night Session: the city from the studio's window, a few windows still lit. */
private fun DrawScope.skyline(r: Random, base: Color, lamp: Color, near: Color, moon: Color, d: Float) {
    val w = size.width; val h = size.height
    light(moon, 0.22f, Offset(w * 0.80f, h * 0.10f), w * 0.55f)
    drawCircle(moon.copy(alpha = 0.85f), w * 0.055f, Offset(w * 0.80f, h * 0.10f))
    // Two rows of houses: far ones paler, near ones in front.
    for (row in 0..1) {
        val ink = if (row == 0) lerp(base, near, 0.45f) else near
        var x = -w * 0.04f
        while (x < w) {
            val bw = w * (0.10f + r.nextFloat() * 0.11f)
            val top = h * (if (row == 0) 0.17f + r.nextFloat() * 0.12f else 0.27f + r.nextFloat() * 0.13f)
            drawRect(ink, Offset(x, top), Size(bw + 1f, h - top))
            if (r.nextFloat() < 0.35f) drawLine(ink, Offset(x + bw / 2, top), Offset(x + bw / 2, top - h * 0.03f), 1.5f * d)
            if (row == 1) {
                val cols = (bw / (11 * d)).toInt().coerceIn(1, 6)
                val step = bw / cols
                for (cx in 0 until cols) for (cy in 0 until 9) {
                    val y = top + (9 + cy * 13) * d
                    if (r.nextFloat() < 0.26f) drawRect(lamp.copy(alpha = 0.75f - cy * 0.06f), Offset(x + step * cx + step * 0.28f, y), Size(step * 0.42f, 5.5f * d))
                }
            }
            x += bw
        }
    }
}

/** Tape Room: two reels and the tape running between them. */
private fun DrawScope.reels(base: Color, metal: Color, tape: Color, mark: Color) {
    val w = size.width; val h = size.height
    fun reel(at: Offset, radius: Float, turn: Float) {
        drawCircle(tape.copy(alpha = 0.55f), radius * 0.80f, at)
        drawCircle(metal, radius, at, style = Stroke(radius * 0.045f))
        drawCircle(metal, radius * 0.34f, at)
        for (k in 0 until 3) {
            val an = turn + k * 2f * PI.toFloat() / 3f
            // The three windows of a reel.
            drawCircle(base, radius * 0.215f, Offset(at.x + cos(an) * radius * 0.60f, at.y + sin(an) * radius * 0.60f))
            drawCircle(metal, radius * 0.215f, Offset(at.x + cos(an) * radius * 0.60f, at.y + sin(an) * radius * 0.60f), style = Stroke(radius * 0.03f))
            drawCircle(base, radius * 0.045f, Offset(at.x + cos(an + 1f) * radius * 0.21f, at.y + sin(an + 1f) * radius * 0.21f))
        }
        drawCircle(mark, radius * 0.09f, at)
    }
    val left = Offset(w * 0.06f, h * 0.36f); val right = Offset(w * 0.90f, h * 0.15f)
    val rl = w * 0.33f; val rr = w * 0.42f
    // The tape: from one reel's edge, round a guide, to the other's.
    val guide = Offset(w * 0.62f, h * 0.44f)
    val path = Path().apply {
        moveTo(left.x + rl * 0.55f, left.y + rl * 0.58f); lineTo(guide.x, guide.y + w * 0.035f)
        quadraticTo(guide.x + w * 0.05f, guide.y + w * 0.035f, guide.x + w * 0.05f, guide.y - w * 0.02f)
        lineTo(right.x + rr * 0.05f, right.y + rr * 0.80f)
    }
    drawPath(path, tape, style = Stroke(w * 0.010f))
    drawCircle(metal, w * 0.030f, guide)
    drawCircle(base, w * 0.010f, guide)
    reel(right, rr, 0.5f); reel(left, rl, 1.3f)
}

/** Ganga Ghat: the sun over the river, a temple's towers, its light broken up on the water. */
private fun DrawScope.ghat(r: Random, base: Color, sun: Color, water: Color, stone: Color, dark: Boolean, t: Float, d: Float) {
    val w = size.width; val h = size.height
    val shore = h * 0.30f
    val at = Offset(w * 0.70f, h * 0.17f)
    light(sun, if (dark) 0.35f else 0.55f, at, w * 0.75f)
    drawCircle(sun, w * 0.12f, at)
    fun tower(x: Float, width: Float, height: Float) {
        val p = Path().apply {
            moveTo(x - width / 2, shore); lineTo(x - width / 2, shore - height * 0.35f)
            quadraticTo(x - width * 0.42f, shore - height * 0.80f, x, shore - height)
            quadraticTo(x + width * 0.42f, shore - height * 0.80f, x + width / 2, shore - height * 0.35f)
            lineTo(x + width / 2, shore); close()
        }
        drawPath(p, stone)
        drawLine(stone, Offset(x, shore - height), Offset(x, shore - height - h * 0.022f), 1.5f * d)
        // Its flag.
        drawPath(Path().apply {
            val y = shore - height - h * 0.022f
            moveTo(x, y); lineTo(x + width * 0.30f, y + h * 0.005f); lineTo(x, y + h * 0.011f); close()
        }, sun)
    }
    tower(w * 0.08f, w * 0.13f, h * 0.11f); tower(w * 0.23f, w * 0.17f, h * 0.17f); tower(w * 0.38f, w * 0.11f, h * 0.09f)
    drawRect(stone, Offset(0f, shore - h * 0.012f), Size(w * 0.52f, h * 0.012f))
    // The steps down to the water, each reaching a little less far.
    for (k in 0..3) drawRect(lerp(stone, base, 0.18f + k * 0.17f), Offset(0f, shore + k * h * 0.011f), Size(w * (0.60f - k * 0.055f), h * 0.0085f))
    // The river: short strokes, longer and further apart toward you, the sun's among them.
    var y = shore + h * 0.012f; var k = 0
    while (y < h) {
        val near = (y - shore) / (h - shore)
        val n = 5 - (near * 2).toInt()
        val drift = sin((t + k * 0.17f) * 2f * PI.toFloat()) * 5f * d
        val fade = (1f - near * 0.85f)
        repeat(n) {
            val len = w * (0.05f + r.nextFloat() * (0.09f + near * 0.12f)); val x = r.nextFloat() * w
            val clear = y > shore + h * 0.05f || x > w * 0.60f
            if (clear) drawLine(water.copy(alpha = 0.45f * fade), Offset(x + drift, y), Offset(x + drift + len, y), (1.2f + near * 1.6f) * d, StrokeCap.Round)
        }
        val half = w * (0.05f + near * 0.12f) * (0.5f + r.nextFloat() * 0.5f)
        drawLine(sun.copy(alpha = 0.75f * fade), Offset(at.x - half - drift, y), Offset(at.x + half - drift, y), (1.6f + near * 2f) * d, StrokeCap.Round)
        y += (7f + near * 22f) * d; k++
    }
}

/** Sarson: a mustard field in flower, its rows running to the horizon, two kites over it. */
private fun DrawScope.sarson(r: Random, flower: Color, leaf: Color, kite: Color, d: Float) {
    val w = size.width; val h = size.height
    val horizon = h * 0.25f
    val from = Offset(w * 0.42f, horizon)
    drawRect(Brush.verticalGradient(listOf(leaf.copy(alpha = 0.55f), leaf.copy(alpha = 0.10f)), horizon, h), Offset(0f, horizon), Size(w, h - horizon))
    // Trees along the field's end.
    for (k in 0..15) {
        val x = w * k / 15f; val s = w * (0.018f + 0.016f * r.nextFloat())
        drawCircle(leaf, s, Offset(x, horizon - s * 0.4f))
    }
    val rows = 13
    for (k in -rows..rows) {
        val foot = Offset(w * 0.42f + k * w * 0.21f, h)
        drawLine(leaf.copy(alpha = 0.40f), from + Offset(k * w * 0.012f, 0f), foot, 1.3f * d)
        // Flowers along the row: small and close far off, larger near.
        var q = 0.03f
        while (q < 1f) {
            val x = from.x + k * w * 0.012f + (foot.x - from.x - k * w * 0.012f) * q; val y = from.y + (h - from.y) * q
            if (x > -10f && x < w + 10f) drawCircle(
                flower.copy(alpha = 0.95f - q * 0.65f), (1.3f + q * 5f) * d, Offset(x + (r.nextFloat() - 0.5f) * 10f * d * q, y),
            )
            q += 0.018f + q * 0.10f
        }
    }
    fun kite(at: Offset, s: Float, ink: Color) {
        drawPath(Path().apply { moveTo(at.x, at.y - s); lineTo(at.x + s * 0.8f, at.y); lineTo(at.x, at.y + s); lineTo(at.x - s * 0.8f, at.y); close() }, ink)
        drawPath(Path().apply { moveTo(at.x, at.y + s); quadraticTo(at.x + s * 1.6f, at.y + s * 2.2f, at.x - s * 0.6f, horizon - s * 0.3f) }, ink.copy(alpha = 0.5f), style = Stroke(1f * d))
    }
    kite(Offset(w * 0.80f, h * 0.075f), w * 0.042f, kite); kite(Offset(w * 0.60f, h * 0.135f), w * 0.026f, leaf)
}

/** Baraat: marigold strings hung for a wedding. */
private fun DrawScope.garland(orange: Color, gold: Color, leaf: Color, d: Float) {
    val w = size.width; val h = size.height
    light(orange, 0.30f, Offset(w * 0.5f, 0f), w * 0.9f)
    val bead = w * 0.0185f
    fun flower(x: Float, y: Float, i: Int, alpha: Float) {
        val ink = if (i % 2 == 0) orange else gold
        drawCircle(ink.copy(alpha = alpha), bead, Offset(x, y))
        drawCircle(lerp(ink, Color.Black, 0.28f).copy(alpha = alpha), bead * 0.42f, Offset(x, y))
    }
    // The strings, shorter toward the middle: a doorway to come in by.
    val strings = 11
    for (k in 0 until strings) {
        val x = w * (k + 0.5f) / strings
        val side = kotlin.math.abs(k - (strings - 1) / 2f) / ((strings - 1) / 2f)
        val long = h * (0.11f + 0.30f * side * side)
        var y = 0f; var i = k
        while (y < long) { flower(x, y, i++, 0.92f - 0.45f * (y / h)); y += bead * 1.85f }
        // A leaf and a bell at its end.
        drawPath(Path().apply {
            moveTo(x, y - bead); quadraticTo(x + bead * 1.3f, y + bead, x, y + bead * 3f); quadraticTo(x - bead * 1.3f, y + bead, x, y - bead); close()
        }, leaf.copy(alpha = 0.85f))
    }
}

/** Sawan: the monsoon, rain on the slant and its rings in the puddles. */
private fun DrawScope.sawan(r: Random, rain: Color, cloud: Color, ring: Color, t: Float, d: Float) {
    val w = size.width; val h = size.height
    light(cloud, 0.75f, Offset(w * 0.18f, h * 0.02f), w * 0.62f)
    light(cloud, 0.60f, Offset(w * 0.78f, h * 0.05f), w * 0.70f)
    repeat(120) {
        val speed = 1 + r.nextInt(3)
        val len = (12f + r.nextFloat() * 34f) * d
        val x0 = r.nextFloat() * w * 1.25f
        // Each drop goes down the page a whole number of times, so the loop has no seam.
        val y = ((r.nextFloat() + t * speed) % 1f) * (h + len) - len
        val x = x0 - y * 0.16f
        drawLine(rain.copy(alpha = (0.14f + r.nextFloat() * 0.34f) * (1f - 0.6f * (y / h).coerceIn(0f, 1f))), Offset(x, y), Offset(x - len * 0.16f, y + len), (0.8f + speed * 0.35f) * d, StrokeCap.Round)
    }
    repeat(7) {
        val at = Offset(r.nextFloat() * w, h * (0.62f + r.nextFloat() * 0.34f)); val s = w * (0.05f + r.nextFloat() * 0.08f)
        for (k in 1..3) drawOval(ring.copy(alpha = 0.34f / k), Offset(at.x - s * k * 0.55f, at.y - s * k * 0.17f), Size(s * k * 1.1f, s * k * 0.34f), style = Stroke(1.2f * d))
    }
}

/** Mehfil: a lamp behind a carved screen, eight-pointed stars. */
private fun DrawScope.jaali(lamp: Color, screen: Color, spark: Color, d: Float) {
    val w = size.width; val h = size.height
    val at = Offset(w * 0.5f, h * 0.13f)
    light(lamp, 0.55f, at, w * 0.85f)
    val cell = w / 6f
    val path = Path(); val stars = Path()
    var row = 0
    while (row * cell < h + cell) {
        for (col in 0..6) {
            val x = col * cell; val y = row * cell; val s = cell * 0.335f
            // Two squares, one turned: the star. Lines join it to the next.
            for (k in 0 until 16) {
                val an = k * PI.toFloat() / 8f; val rad = if (k % 2 == 0) s * 1.18f else s * 0.86f
                val p = Offset(x + cos(an) * rad, y + sin(an) * rad)
                if (k == 0) stars.moveTo(p.x, p.y) else stars.lineTo(p.x, p.y)
            }
            stars.close()
            path.moveTo(x + s * 1.18f, y); path.lineTo(x + cell - s * 1.18f, y)
            path.moveTo(x, y + s * 1.18f); path.lineTo(x, y + cell - s * 1.18f)
            val m = Offset(x + cell / 2, y + cell / 2); val q = cell * 0.13f
            path.moveTo(m.x, m.y - q); path.lineTo(m.x + q, m.y); path.lineTo(m.x, m.y + q); path.lineTo(m.x - q, m.y); path.close()
        }
        row++
    }
    // Lit where the lamp is behind it, nearly gone down the page.
    val lit = Brush.radialGradient(0f to spark.copy(alpha = 0.95f), 0.35f to screen.copy(alpha = 0.75f), 1f to screen.copy(alpha = 0.16f), center = at, radius = hypot(w, h) * 0.62f)
    drawPath(stars, lit, style = Stroke(1.5f * d)); drawPath(path, lit, style = Stroke(1.5f * d))
}

/** Akhada: the wrestlers' ring in raked clay. */
private fun DrawScope.akhada(r: Random, clay: Color, ridge: Color, chalk: Color, d: Float) {
    val w = size.width; val h = size.height
    val at = Offset(w * 0.86f, h * 0.10f)
    light(clay, 0.60f, at, w * 1.05f)
    var rad = w * 0.16f; var k = 0
    while (rad < hypot(w, h)) {
        val fade = (1f - rad / hypot(w, h)).coerceIn(0.12f, 1f)
        drawCircle(ridge.copy(alpha = 0.55f * fade), rad, at, style = Stroke((if (k % 2 == 0) 9f else 3.5f) * d))
        rad += (if (k % 2 == 0) 15f else 18f) * d; k++
    }
    drawCircle(chalk.copy(alpha = 0.9f), w * 0.40f, at, style = Stroke(4.5f * d))
    drawCircle(chalk.copy(alpha = 0.9f), w * 0.075f, at)
    repeat(150) {
        val y = r.nextFloat(); val s = (0.8f + r.nextFloat() * 1.6f) * d
        drawRoundRect(chalk.copy(alpha = 0.30f * (1f - y * 0.8f)), Offset(r.nextFloat() * w, y * h), Size(s, s), CornerRadius(s / 2))
    }
}
