package com.aurix.studio.ui

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * How often the app has been opened: what's to be new each time (Home's suggestions, the releases, the AI DJ's console)
 * goes by it. Coming back after a moment (a photo picked, the screen turned) isn't opening it.
 */
class AppOpens(context: Context, private val now: () -> Long = SystemClock::elapsedRealtime) {
    private val prefs = context.getSharedPreferences("app_opens", Context.MODE_PRIVATE)
    private val _count = MutableStateFlow(0)
    /** Openings since the app was started, this one included. */
    val count: StateFlow<Int> = _count
    /** Moves on with each opening, and when something new is asked for by hand; kept across starts. */
    @Volatile var turn = prefs.getInt("turn", 0)
        private set
    private var leftAt = -1L

    /** The app is out of sight. */
    fun left() { leftAt = now() }

    /** The app is in sight. True: opened anew. */
    fun opened(): Boolean {
        val away = leftAt
        leftAt = -1L
        if (_count.value > 0 && (away < 0 || now() - away < A_MOMENT_MS)) return false
        renew()
        _count.value++
        return true
    }

    fun renew() { turn = (turn + 1) and 0xFFFFFF; prefs.edit().putInt("turn", turn).apply() }

    companion object { const val A_MOMENT_MS = 30_000L }
}

/** The greeting's word for [hour] (0–23): it's morning from midnight on, afternoon from noon, evening from five. */
fun greetingFor(hour: Int): Int = when (hour) {
    in 0..11 -> com.aurix.studio.R.string.good_morning
    in 12..16 -> com.aurix.studio.R.string.good_afternoon
    else -> com.aurix.studio.R.string.good_evening
}
