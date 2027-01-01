package com.aurix.studio.data.local

import android.content.Context
import com.aurix.studio.data.innertube.InnerTube
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable

/** How far into each of the phone's videos it was watched, kept on the phone: a film goes on where it was left. */
class VideoPlaces(context: Context) {
    /** [key]: [PhoneVideo.key]. [subtitle]: the subtitle file the viewer opened for it. The rest: what one of YouTube's is, which no list on the phone says. */
    @Serializable
    data class Place(val key: String, val positionMs: Long, val durationMs: Long, val at: Long, val subtitle: String? = null, val title: String? = null, val channel: String? = null, val picture: String? = null) {
        val share: Float get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    }

    private val prefs = context.getSharedPreferences("video_places", Context.MODE_PRIVATE)
    private val _places = MutableStateFlow(load())
    /** The videos begun and not finished, and those with a subtitle file of their own (at 0), last watched first. */
    val places: StateFlow<List<Place>> = _places

    private val seen = context.getSharedPreferences("videos_watched", Context.MODE_PRIVATE)
    private val _watched = MutableStateFlow(runCatching { InnerTube.json.decodeFromString(WATCHED, seen.getString("last", null) ?: "[]") }.getOrDefault(emptyList()))
    /** YouTube's videos really watched, finished ones too, the last one first: what more is suggested from. */
    val watched: StateFlow<List<Place>> = _watched

    private fun noteWatched(p: Place, positionMs: Long) {
        if (_watched.value.firstOrNull()?.key == p.key || !reallyWatched(positionMs, p.durationMs)) return
        _watched.value = (listOf(p) + _watched.value.filter { it.key != p.key }).take(WATCHED_MOST)
        seen.edit().putString("last", InnerTube.json.encodeToString(WATCHED, _watched.value)).apply()
    }

    private fun load() = prefs.all.values.mapNotNull { v -> (v as? String)?.let { runCatching { InnerTube.json.decodeFromString(Place.serializer(), it) }.getOrNull() } }.sortedByDescending { it.at }

    fun of(key: String): Place? = _places.value.firstOrNull { it.key == key }

    fun save(v: PhoneVideo, positionMs: Long, durationMs: Long) {
        val p = Place(v.key, worthKeeping(positionMs, durationMs), durationMs, System.currentTimeMillis(), of(v.key)?.subtitle)
        if (v.online == null) return put(p)
        p.copy(title = v.title, channel = v.channel, picture = v.picture).let { put(it); noteWatched(it, positionMs) }
    }

    /** Takes it off "Continue watching". */
    fun forget(key: String) { of(key)?.let { put(it.copy(positionMs = 0)) } }

    fun subtitle(key: String, uri: String) = put((of(key) ?: Place(key, 0, 0, System.currentTimeMillis())).copy(subtitle = uri))

    private fun put(p: Place) {
        val rest = _places.value.filter { it.key != p.key }
        val now = (if (p.positionMs == 0L && p.subtitle == null) rest else listOf(p) + rest).sortedByDescending { it.at }
        val kept = now.take(MOST)
        _places.value = kept
        prefs.edit().apply {
            remove(p.key)
            now.drop(MOST).forEach { remove(it.key) }
            if (kept.any { it.key == p.key }) putString(p.key, InnerTube.json.encodeToString(Place.serializer(), p))
        }.apply()
    }

    companion object {
        private const val MOST = 300
        private const val WATCHED_MOST = 50
        private val WATCHED = kotlinx.serialization.builtins.ListSerializer(Place.serializer())

        /** Half a minute of it, or a third of a short one: not just looked into. */
        fun reallyWatched(positionMs: Long, durationMs: Long): Boolean = positionMs >= if (durationMs > 0) minOf(30_000L, durationMs / 3) else 30_000L

        private const val BEGUN_MS = 10_000L

        /** The place to come back to: 0 where it has hardly begun, or only its end (the credits) is left. */
        fun worthKeeping(positionMs: Long, durationMs: Long): Long {
            val end = durationMs - (durationMs / 20).coerceIn(5_000L, 120_000L)
            return if (positionMs < minOf(BEGUN_MS, durationMs / 4) || durationMs > 0 && positionMs >= end) 0 else positionMs
        }
    }
}
