package com.aurix.studio.ui.theme

import android.content.Context
import android.os.SystemClock
import com.aurix.studio.data.prefs.AppSettings
import com.aurix.studio.data.prefs.ColorSource
import com.aurix.studio.data.prefs.LightStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** One of the color sets the app opens in: its accent, and the light that goes with it ([SpectrumPresets]). */
enum class ThemeSet(val accent: Int, val light: String) {
    CYAN(0xFF17D3E6.toInt(), "PRISM"),
    SUNSET(0xFFFF5F6D.toInt(), "SUNSET"),
    OCEAN(0xFF2F8CFF.toInt(), "OCEAN"),
    AURORA(0xFF8B7BFF.toInt(), "AURORA"),
    FOREST(0xFF3CC47C.toInt(), "FOREST"),
    EMBER(0xFFFF7A1A.toInt(), "EMBER"),
    CANDY(0xFFFF7EB3.toInt(), "CANDY"),
    NEON(0xFFB84DFF.toInt(), "NEON"),
    ICE(0xFF7CC4FF.toInt(), "ICE"),
    GOLD(0xFFF0B43C.toInt(), "GOLD"),
}

/**
 * New colors each time the app is opened. Only what's shown changes: the listener's own colors stay stored as they are,
 * and come back when it's switched off. Light or dark is never touched. Picking a color (or a Vibe) switches it off, so
 * the pick is seen.
 */
class ThemeShuffle(context: Context, private val now: () -> Long = SystemClock::elapsedRealtime, private val random: (Int) -> Int = { kotlin.random.Random.nextInt(it) }) {
    private val prefs = context.getSharedPreferences("theme_shuffle", Context.MODE_PRIVATE)
    private val _on = MutableStateFlow(prefs.getBoolean("on", true))
    val on: StateFlow<Boolean> = _on
    private val _look = MutableStateFlow<ThemeSet?>(null)
    /** The set worn now; null: the listener's own colors. */
    val look: StateFlow<ThemeSet?> = _look
    private var leftAt = -1L

    init { if (_on.value) next() }

    fun setOn(v: Boolean) {
        if (v == _on.value) return
        prefs.edit().putBoolean("on", v).apply()
        _on.value = v
        if (v) next() else _look.value = null
    }

    /** The app is out of sight. */
    fun left() { leftAt = now() }

    /** The app is in sight again: opened anew, unless it was only away for a moment (a photo picked, a screen turned). */
    fun opened() {
        val away = leftAt
        leftAt = -1L
        if (_on.value && away >= 0 && now() - away >= A_MOMENT_MS) next()
    }

    /** Any set but the last one worn, also across starts. */
    private fun next() {
        val last = ThemeSet.entries.firstOrNull { it.name == prefs.getString("last", null) }
        val others = ThemeSet.entries.filter { it != last }
        val set = others[random(others.size)]
        prefs.edit().putString("last", set.name).apply()
        _look.value = set
    }

    companion object {
        const val A_MOMENT_MS = 60_000L

        /** The look settings that are the listener's own colors: one of these changing is a pick. */
        val OWN = setOf("color_source", "accent", "accent_light", "light_style", "spectrum_preset", "spectrum_stops")

        /** [s] in [set]'s colors. */
        fun wear(s: AppSettings, set: ThemeSet?): AppSettings = if (set == null) s else s.copy(
            colorSource = ColorSource.CUSTOM, accent = set.accent, accentLight = 0, accentExact = false,
            lightStyle = LightStyle.SPECTRUM, spectrumPreset = set.light,
        )
    }
}
