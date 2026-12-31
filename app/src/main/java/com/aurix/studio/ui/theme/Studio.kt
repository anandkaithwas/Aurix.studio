package com.aurix.studio.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/**
 * The studio's hardware: the dark panels (the DJ console, the player deck on Home) that look the same on light and dark
 * pages, as equipment does. Ink on them is [INK] or [QUIET], never the page's own.
 */
object Studio {
    val PANEL = Color(0xFF0C2027)
    val EDGE = Color(0xFF1C363F)
    val KEY = Color(0xFF1A323B)
    val KEY_LIT = Color(0xFF26434D)
    val WELL = Color(0xFF132A32)
    val LED_OFF = Color(0xFF21363E)
    val INK = Color(0xFFE8EFF2)
    val QUIET = Color(0xFF9FB6BF)
    val METAL = Color(0xFFC9D3D8)
    val VINYL = Color(0xFF05090B)
    /** A meter's top lamps. */
    val HOT = Color(0xFFFF6A5E)
    private val AMBER = Color(0xFFFFB02E)
    private val CYAN = Color(0xFF17D3E6)

    /** The lamp color grown from the accent: bright enough to read on [PANEL]. A grey accent lights white. */
    fun lamp(accent: Color): Color {
        if (isNeutralSeed(accent.toArgb())) return INK
        val (h, s, _) = accent.toHsl()
        return readableOn(Color.hsl(h, s.coerceAtLeast(0.75f), 0.50f), PANEL)
    }

    /** The second deck's lamp: amber, or cyan where the accent is already close to amber. */
    fun secondLamp(accent: Color): Color {
        if (isNeutralSeed(accent.toArgb())) return AMBER
        val apart = kotlin.math.abs(accent.toHsl().first - AMBER.toHsl().first).let { minOf(it, 360f - it) }
        return if (apart < 40f) CYAN else AMBER
    }

    /** The lamp of the song at place [i] (2 on) of a mashup: its own hue, going round the wheel in steps that keep neighbors apart. */
    fun songLamp(accent: Color, i: Int): Color {
        val from = lamp(accent).toHsl().first
        return readableOn(Color.hsl((from + 65f + i * 137.5f) % 360f, 0.72f, 0.58f), PANEL)
    }

    /** Ink on a [lamp]-colored key: near-black or white, whichever reads better. */
    fun inkOn(c: Color): Color = if (contrastRatio(PANEL, c) >= contrastRatio(Color.White, c)) PANEL else Color.White

    /** [c], darkened (its hue kept) until white text on it reads: a record sleeve in a mood's or genre's color. */
    fun sleeve(c: Color): Color {
        val (h, s, l) = c.toHsl()
        var level = l.coerceIn(0.18f, 0.46f)
        while (level > 0.12f && contrastRatio(Color.White, Color.hsl(h, s, level)) < 4.5f) level -= 0.02f
        return Color.hsl(h, s, level)
    }
}

/** What's lit on a page: the tab you're on, the main action. The accent as a lamp, with [onSignal] on it. */
val ColorScheme.signal: Color get() = if (isNeutralSeed(primary.toArgb())) onSurface else Studio.lamp(primary)
val ColorScheme.onSignal: Color get() = if (isNeutralSeed(primary.toArgb())) surface else Studio.inkOn(signal)

/**
 * This theme on a studio panel: its accent as the lamp, everything else in the hardware's own colors, so what's written for
 * a page reads the same on [Studio.PANEL], whatever the page behind it is.
 */
fun ColorScheme.onStudio(): ColorScheme {
    val lamp = Studio.lamp(primary)
    return copy(
        primary = lamp, onPrimary = Studio.inkOn(lamp), surfaceTint = lamp,
        primaryContainer = Studio.KEY_LIT, onPrimaryContainer = Studio.INK,
        secondaryContainer = Studio.KEY_LIT, onSecondaryContainer = Studio.INK,
        background = Studio.PANEL, onBackground = Studio.INK, surface = Studio.PANEL, onSurface = Studio.INK,
        surfaceVariant = Studio.KEY, onSurfaceVariant = Studio.QUIET,
        surfaceContainerLowest = Studio.VINYL, surfaceContainerLow = Studio.PANEL, surfaceContainer = Studio.WELL,
        surfaceContainerHigh = Studio.KEY, surfaceContainerHighest = Studio.KEY_LIT,
        outline = Studio.QUIET, outlineVariant = Studio.EDGE, error = Studio.HOT, onError = Studio.PANEL,
    )
}
