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
 * Aurix.Studio's own backgrounds, one for each of its Vibes ([com.aurix.studio.data.looks.BuiltInLooks], and the Vibe Crate's in themes/): the studio at
 * night and its tape room, and the places its music comes from. Flat shapes in a few inks, strongest at the top, where a
 * page has its title and not its lists. Each has a dark and a light palette: the page, then three inks.
 */

/** The kinds drawn here. */
internal val VIBE_KINDS = setOf(
    BackdropKind.SKYLINE, BackdropKind.REELS, BackdropKind.GHAT, BackdropKind.SARSON,
    BackdropKind.GARLAND, BackdropKind.SAWAN, BackdropKind.JAALI, BackdropKind.AKHADA,
    BackdropKind.TRUCK_ART, BackdropKind.PHULKARI, BackdropKind.JUGNU, BackdropKind.KOHRA, BackdropKind.CHAI_TAPRI, BackdropKind.DHABA,
)

/** The ones with something that moves: the rain falls, the river's light drifts, the fireflies come and go. */
internal val VIBE_MOVING = setOf(BackdropKind.GHAT, BackdropKind.SAWAN, BackdropKind.JUGNU)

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
        BackdropKind.TRUCK_ART -> truckArt(a, b, c, d)
        BackdropKind.PHULKARI -> phulkari(a, b, c)
        BackdropKind.JUGNU -> jugnu(r, base, a, b, c, t, d)
        BackdropKind.KOHRA -> kohra(r, base, a, b, c, d)
        BackdropKind.CHAI_TAPRI -> chaiTapri(base, a, b, c, d)
        BackdropKind.DHABA -> dhaba(base, a, b, c, d)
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

/** Truck Art: a lorry's painted board, a great flower on it and scallops along its top. */
private fun DrawScope.truckArt(pink: Color, yellow: Color, teal: Color, d: Float) {
    val w = size.width; val h = size.height
    light(teal, 0.35f, Offset(w * 0.75f, h * 0.14f), w * 0.8f)
    fun flower(at: Offset, s: Float, petals: Int, alpha: Float) {
        fun ring(n: Int, long: Float, wide: Float, turn: Float, ink: Color) {
            for (k in 0 until n) {
                val an = turn + k * 2f * PI.toFloat() / n
                val ux = cos(an); val uy = sin(an)
                fun p(along: Float, side: Float) = Offset(at.x + ux * along - uy * side, at.y + uy * along + ux * side)
                val tip = p(long, 0f); val l = p(long * 0.62f, wide); val m = p(long * 0.62f, -wide)
                drawPath(Path().apply { moveTo(at.x, at.y); quadraticTo(l.x, l.y, tip.x, tip.y); quadraticTo(m.x, m.y, at.x, at.y); close() }, ink.copy(alpha = alpha))
            }
        }
        ring(petals, s, s * 0.30f, 0f, pink)
        ring(petals, s * 0.80f, s * 0.20f, PI.toFloat() / petals, yellow)
        ring(petals, s * 0.52f, s * 0.15f, 0f, teal)
        drawCircle(yellow.copy(alpha = alpha), s * 0.17f, at)
        drawCircle(pink.copy(alpha = alpha), s * 0.09f, at)
        // Dots round it, one off each petal.
        for (k in 0 until petals * 2) {
            val an = k * PI.toFloat() / petals
            drawCircle((if (k % 2 == 0) teal else yellow).copy(alpha = alpha), s * 0.035f, Offset(at.x + cos(an) * s * 1.13f, at.y + sin(an) * s * 1.13f))
        }
    }
    flower(Offset(w * 0.78f, h * 0.18f), w * 0.27f, 12, 0.92f)
    flower(Offset(w * 0.15f, h * 0.27f), w * 0.105f, 8, 0.70f)
    // The scallops over it all, as on the board over a cab.
    val n = 9; val s = w / n / 2f
    for (k in 0 until n) {
        val at = Offset(s + k * s * 2f, h * 0.012f)
        drawCircle(teal, s, at); drawCircle(yellow, s * 0.72f, at); drawCircle(pink, s * 0.42f, at)
    }
    drawRect(pink, Offset.Zero, Size(w, h * 0.012f))
    // A painted chain under it, nearly gone where the lists are.
    val y = h * 0.40f; val q = w / 34f
    for (k in 0..11) {
        val x = w * (k + 0.5f) / 12f
        drawPath(Path().apply { moveTo(x, y - q); lineTo(x + q, y); lineTo(x, y + q); lineTo(x - q, y); close() }, (if (k % 2 == 0) pink else yellow).copy(alpha = 0.34f), style = Stroke(1.6f * d))
    }
}

/** Phulkari: diamonds of floss, each quarter stitched the other way so it catches the light. */
private fun DrawScope.phulkari(rose: Color, orange: Color, gold: Color) {
    val w = size.width; val h = size.height
    val cell = w / 5f; val inks = listOf(rose, gold, orange)
    var row = 0
    while (row * cell * 0.5f < h + cell) {
        val y = row * cell * 0.5f
        val fade = (1f - y / (h * 0.55f)).coerceIn(0.13f, 1f)
        val stitches = Path()
        val from = if (row % 2 == 0) 0f else cell / 2
        for (col in 0..5) {
            val x = from + col * cell
            // Four small diamonds make the large one.
            for (k in 0 until 4) {
                val q = cell * 0.225f
                val cx = x + (if (k == 0) -q else if (k == 1) q else 0f); val cy = y + (if (k == 2) -q else if (k == 3) q else 0f)
                val half = cell * 0.195f; val lines = 6
                for (i in -lines..lines) {
                    val off = half * i / lines; val long = half - kotlin.math.abs(off)
                    if (k < 2) { stitches.moveTo(cx - long, cy + off); stitches.lineTo(cx + long, cy + off) } else { stitches.moveTo(cx + off, cy - long); stitches.lineTo(cx + off, cy + long) }
                }
            }
        }
        drawPath(stitches, inks[row % 3].copy(alpha = 0.85f * fade), style = Stroke(w * 0.0042f, cap = StrokeCap.Round))
        row++
    }
    light(gold, 0.16f, Offset(w * 0.8f, 0f), w * 0.8f)
}

/** Jugnu: fireflies over the tall grass, each with its own slow light. */
private fun DrawScope.jugnu(r: Random, base: Color, glow: Color, grass: Color, haze: Color, t: Float, d: Float) {
    val w = size.width; val h = size.height
    val ground = h * 0.36f
    light(haze, 0.95f, Offset(w * 0.55f, ground), w * 0.95f)
    // Trees far off, then the grass in front of them.
    for (k in 0..9) drawCircle(lerp(base, grass, 0.55f), w * (0.05f + r.nextFloat() * 0.06f), Offset(w * k / 9f, ground - h * 0.012f))
    drawRect(Brush.verticalGradient(0f to grass, 0.45f to lerp(grass, base, 0.75f), 1f to base, startY = ground, endY = h), Offset(0f, ground), Size(w, h - ground))
    repeat(70) {
        val x = r.nextFloat() * w; val long = h * (0.03f + r.nextFloat() * 0.075f); val lean = (r.nextFloat() - 0.5f) * w * 0.09f
        drawPath(Path().apply { moveTo(x, ground + 2 * d); quadraticTo(x, ground - long * 0.6f, x + lean, ground - long) }, grass, style = Stroke((1.2f + r.nextFloat() * 1.4f) * d, cap = StrokeCap.Round))
    }
    val turn = 2f * PI.toFloat()
    repeat(30) {
        val x = r.nextFloat() * w; val y = h * (0.03f + r.nextFloat() * 0.40f)
        val phase = r.nextFloat(); val times = 1 + r.nextInt(3); val wide = (6f + r.nextFloat() * 12f) * d; val s = (1.5f + r.nextFloat() * 1.7f) * d
        // Whole turns only, so the loop has no seam.
        val on = 0.5f + 0.5f * sin((t * times + phase) * turn)
        val at = Offset(x + cos((t + phase) * turn) * wide, y + sin((t + phase) * 2f * turn) * wide * 0.4f)
        drawCircle(glow.copy(alpha = 0.07f + 0.07f * on), s * 6f, at)
        drawCircle(glow.copy(alpha = 0.10f + 0.20f * on), s * 2.8f, at)
        drawCircle(glow.copy(alpha = 0.30f + 0.70f * on), s, at)
    }
}

/** Kohra: rows of trees going into the fog, and a sun that hardly gets through. */
private fun DrawScope.kohra(r: Random, base: Color, near: Color, far: Color, sun: Color, d: Float) {
    val w = size.width; val h = size.height
    val at = Offset(w * 0.72f, h * 0.12f)
    light(sun, 0.55f, at, w * 0.50f)
    drawCircle(sun.copy(alpha = 0.80f), w * 0.075f, at)
    for (row in 0..2) {
        val foot = h * (0.235f + row * 0.060f)
        val ink = lerp(base, lerp(far, near, row / 2f), 0.40f + row * 0.25f)
        val n = 24 - row * 6; val tall = h * (0.055f + row * 0.026f)
        // A row of poplars, close together: pointed, widest low down, their feet in the undergrowth.
        val trees = Path()
        for (k in 0..n) {
            val x = w * (k + (r.nextFloat() - 0.5f) * 0.7f) / n; val high = tall * (0.55f + r.nextFloat() * 0.6f); val half = high * (0.13f + r.nextFloat() * 0.05f)
            trees.moveTo(x, foot - high)
            trees.cubicTo(x + half * 0.7f, foot - high * 0.70f, x + half * 1.3f, foot - high * 0.25f, x + half * 0.5f, foot)
            trees.lineTo(x - half * 0.5f, foot)
            trees.cubicTo(x - half * 1.3f, foot - high * 0.25f, x - half * 0.7f, foot - high * 0.70f, x, foot - high)
            trees.close()
        }
        drawPath(trees, ink)
        drawRect(ink, Offset(0f, foot - tall * 0.16f), Size(w, tall * 0.16f + h * 0.012f))
        // The fog lies at each row's foot.
        val top = foot - tall * 0.42f; val end = foot + h * 0.013f
        drawRect(Brush.verticalGradient(listOf(base.copy(alpha = 0f), base), top, end), Offset(0f, top), Size(w, end - top + 1f))
    }
    // Two birds.
    for ((x, y, s) in listOf(Triple(0.30f, 0.085f, 0.022f), Triple(0.385f, 0.110f, 0.015f))) drawPath(Path().apply {
        moveTo(w * (x - s), h * y - w * s * 0.35f); quadraticTo(w * (x - s * 0.4f), h * y - w * s * 0.55f, w * x, h * y); quadraticTo(w * (x + s * 0.4f), h * y - w * s * 0.55f, w * (x + s), h * y - w * s * 0.35f)
    }, near, style = Stroke(1.5f * d, cap = StrokeCap.Round))
}

/** Chai Tapri: two clay cups on the stall's shelf, their steam, and the rings they leave. */
private fun DrawScope.chaiTapri(base: Color, clay: Color, steam: Color, chai: Color, d: Float) {
    val w = size.width; val h = size.height
    val shelf = h * 0.335f
    light(clay, 0.28f, Offset(w * 0.72f, h * 0.20f), w * 0.75f)
    fun cup(x: Float, s: Float) {
        val top = shelf - s * 1.05f
        // Steam first, behind the rim.
        for (k in -1..1) {
            val sx = x + k * s * 0.27f; val up = s * (0.85f + 0.35f * (1 - k * k))
            drawPath(Path().apply {
                moveTo(sx, top - s * 0.10f)
                cubicTo(sx + s * 0.24f, top - up * 0.35f, sx - s * 0.24f, top - up * 0.65f, sx + s * 0.06f, top - up)
            }, steam.copy(alpha = 0.50f), style = Stroke(s * 0.045f, cap = StrokeCap.Round))
        }
        drawPath(Path().apply {
            moveTo(x - s * 0.50f, top); lineTo(x - s * 0.31f, shelf - s * 0.05f); quadraticTo(x, shelf + s * 0.06f, x + s * 0.31f, shelf - s * 0.05f); lineTo(x + s * 0.50f, top); close()
        }, clay)
        // The potter's turns.
        for (k in 1..3) {
            val y = top + s * 0.25f * k; val half = s * (0.50f - 0.047f * k)
            drawPath(Path().apply { moveTo(x - half, y); quadraticTo(x, y + s * 0.12f, x + half, y) }, lerp(clay, Color.Black, 0.22f).copy(alpha = 0.55f), style = Stroke(s * 0.022f))
        }
        drawOval(lerp(clay, Color.White, 0.22f), Offset(x - s * 0.53f, top - s * 0.13f), Size(s * 1.06f, s * 0.26f))
        drawOval(chai, Offset(x - s * 0.43f, top - s * 0.085f), Size(s * 0.86f, s * 0.19f))
    }
    drawRect(lerp(base, clay, 0.38f), Offset(0f, shelf - h * 0.004f), Size(w, h * 0.010f))
    cup(w * 0.55f, w * 0.18f); cup(w * 0.80f, w * 0.26f)
    // The checked cloth hanging from the shelf.
    val q = w / 18f
    for (row in 0..2) for (col in 0 until 18) if ((row + col) % 2 == 0) drawRect(clay.copy(alpha = 0.20f - row * 0.055f), Offset(col * q, shelf + h * 0.006f + row * q), Size(q, q))
    for ((x, y, s) in listOf(Triple(0.16f, 0.60f, 0.13f), Triple(0.27f, 0.655f, 0.13f), Triple(0.86f, 0.86f, 0.16f))) {
        drawCircle(chai.copy(alpha = 0.13f), w * s, Offset(w * x, h * y), style = Stroke(3.5f * d)); drawCircle(chai.copy(alpha = 0.08f), w * s * 0.93f, Offset(w * x, h * y), style = Stroke(1.2f * d))
    }
}

/** Dhaba: the highway at night, bulbs strung over the yard and a neon arrow that says stop here. */
private fun DrawScope.dhaba(base: Color, neon: Color, road: Color, bulb: Color, d: Float) {
    val w = size.width; val h = size.height
    val far = Offset(w * 0.24f, h * 0.31f)
    light(neon, 0.30f, Offset(w * 0.74f, h * 0.18f), w * 0.70f)
    light(bulb, 0.22f, far, w * 0.45f)
    // The road, its line broken up and longer toward you.
    drawPath(Path().apply { moveTo(far.x - w * 0.008f, far.y); lineTo(far.x + w * 0.008f, far.y); lineTo(w * 1.05f, h); lineTo(-w * 0.15f, h); close() }, road)
    drawRect(road, Offset(0f, far.y - 1f * d), Size(w, 2f * d))
    val foot = Offset(w * 0.45f, h)
    var q = 0.03f
    while (q < 1f) {
        val e = (q + 0.02f + q * 0.10f).coerceAtMost(1f)
        drawLine(bulb.copy(alpha = 0.55f - 0.38f * q), Offset(far.x + (foot.x - far.x) * q, far.y + (foot.y - far.y) * q), Offset(far.x + (foot.x - far.x) * e, far.y + (foot.y - far.y) * e), (1f + 6f * q) * d)
        q = e + 0.03f + q * 0.14f
    }
    // Somebody's tail lights.
    for (x in listOf(0.252f, 0.276f)) { drawCircle(neon.copy(alpha = 0.30f), 5f * d, Offset(w * x, h * 0.328f)); drawCircle(neon, 1.8f * d, Offset(w * x, h * 0.328f)) }
    // Neon: the same line three times, wide and faint to thin and white-hot.
    fun tube(p: Path, ink: Color) {
        drawPath(p, ink.copy(alpha = 0.16f), style = Stroke(13f * d, cap = StrokeCap.Round))
        drawPath(p, ink.copy(alpha = 0.90f), style = Stroke(4.2f * d, cap = StrokeCap.Round))
        drawPath(p, lerp(ink, Color.White, 0.65f), style = Stroke(1.4f * d, cap = StrokeCap.Round))
    }
    val x0 = w * 0.56f; val x1 = w * 0.93f; val y0 = h * 0.125f; val y1 = h * 0.225f; val k = w * 0.045f
    tube(Path().apply {
        moveTo(x0 + k, y0); lineTo(x1 - k, y0); quadraticTo(x1, y0, x1, y0 + k); lineTo(x1, y1 - k); quadraticTo(x1, y1, x1 - k, y1)
        lineTo(x0 + k, y1); quadraticTo(x0, y1, x0, y1 - k); lineTo(x0, y0 + k); quadraticTo(x0, y0, x0 + k, y0)
    }, neon)
    // On the sign, a note; beside it, the arrow round to the door.
    val mid = (y0 + y1) / 2
    tube(Path().apply { moveTo(w * 0.725f, mid + h * 0.018f); lineTo(w * 0.725f, mid - h * 0.026f); lineTo(w * 0.795f, mid - h * 0.032f); lineTo(w * 0.795f, mid + h * 0.012f) }, bulb)
    for ((x, y) in listOf(w * 0.709f to mid + h * 0.018f, w * 0.779f to mid + h * 0.012f)) { drawCircle(bulb.copy(alpha = 0.18f), w * 0.034f, Offset(x, y)); drawCircle(bulb, w * 0.018f, Offset(x, y)) }
    tube(Path().apply {
        moveTo(w * 0.80f, y1 + h * 0.022f); quadraticTo(w * 0.80f, y1 + h * 0.052f, w * 0.66f, y1 + h * 0.052f)
        moveTo(w * 0.70f, y1 + h * 0.036f); lineTo(w * 0.655f, y1 + h * 0.052f); lineTo(w * 0.70f, y1 + h * 0.068f)
    }, neon)
    // Two strings of bulbs across the top.
    for ((from, to, sag) in listOf(Triple(Offset(-w * 0.02f, h * 0.030f), Offset(w * 0.52f, h * 0.022f), h * 0.050f), Triple(Offset(w * 0.52f, h * 0.022f), Offset(w * 1.02f, h * 0.040f), h * 0.042f))) {
        val m = Offset((from.x + to.x) / 2, (from.y + to.y) / 2 + sag * 2)
        drawPath(Path().apply { moveTo(from.x, from.y); quadraticTo(m.x, m.y, to.x, to.y) }, lerp(road, bulb, 0.30f), style = Stroke(1.2f * d))
        for (i in 1..8) {
            val s = i / 9f; val o = 1 - s
            val at = Offset(o * o * from.x + 2 * o * s * m.x + s * s * to.x, o * o * from.y + 2 * o * s * m.y + s * s * to.y + 4f * d)
            drawCircle(bulb.copy(alpha = 0.14f), 10f * d, at); drawCircle(bulb.copy(alpha = 0.30f), 5.5f * d, at); drawCircle(lerp(bulb, Color.White, 0.35f), 2.8f * d, at)
        }
    }
}
