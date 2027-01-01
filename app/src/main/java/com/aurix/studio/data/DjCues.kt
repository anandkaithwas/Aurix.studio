package com.aurix.studio.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The places the listener marked in songs on the AI DJ's page, [PADS] to a song, kept on the phone and in its backups. */
class DjCues(context: Context) {
    private val prefs = context.getSharedPreferences("dj_cues", Context.MODE_PRIVATE)
    private val _stamp = MutableStateFlow(0)
    /** Bumped with each change. */
    val stamp: StateFlow<Int> = _stamp

    /** Song [id]'s cue points (ms), pad by pad; null where a pad is empty. */
    fun of(id: String): List<Long?> = decode(prefs.getString(id, null))

    /** Puts pad [pad]'s cue at [ms], or takes it away (null). */
    fun set(id: String, pad: Int, ms: Long?) {
        if (pad !in 0 until PADS) return
        val now = of(id).toMutableList().also { it[pad] = ms?.coerceAtLeast(0) }
        prefs.edit().apply { if (now.all { it == null }) remove(id) else putString(id, encode(now)) }.apply()
        _stamp.value++
    }

    companion object {
        const val PADS = 4
        internal fun encode(cues: List<Long?>): String = cues.joinToString(",") { it?.toString().orEmpty() }
        internal fun decode(s: String?): List<Long?> = s.orEmpty().split(',').let { p -> List(PADS) { p.getOrNull(it)?.toLongOrNull()?.takeIf { ms -> ms >= 0 } } }
    }
}
