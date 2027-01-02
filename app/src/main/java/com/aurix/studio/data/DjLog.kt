package com.aurix.studio.data

import android.util.Log
import com.aurix.studio.playback.Move
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.math.abs
import kotlin.math.ln

/** A song of a set, as it was read: what wasn't read is null. [energy] runs from 1, calm, to 10. */
@Serializable
data class SetSong(val id: String, val title: String, val artist: String, val atMs: Long, val bpm: Int? = null, val key: String? = null, val energy: Int? = null)

/** A blend as it was played. [apartMs]: how far apart the two songs' beats were, in the middle of all the looks at them. */
@Serializable
data class SetBlend(
    val fromId: String, val toId: String, val atMs: Long, val lengthMs: Long,
    /** A [Move]'s name; null on the decks, where the mood's recipe mixes, and for a plain crossfade. */
    val move: String? = null,
    /** Both songs ran at one tempo. */
    val matched: Boolean = false,
    val apartMs: Int? = null,
    /** Mixed layer by layer on the AI DJ's decks: in one piece, so its beats can't come apart. */
    val decks: Boolean = false,
    /** The listener picked how or when. */
    val byHand: Boolean = false,
)

/** One time the AI DJ was on. */
@Serializable
data class DjSet(val id: Long, val endedAt: Long, val mood: String, val songs: List<SetSong> = emptyList(), val blends: List<SetBlend> = emptyList()) {
    val lengthMs: Long get() = (endedAt - id).coerceAtLeast(0)
}

/** What a blend was given, 0 to 100, and for what; null where that wasn't known. */
data class BlendScore(val total: Int, val beats: Int?, val keys: Int?, val tempo: Int?, val energy: Int?)

/** What a set comes to. */
data class SetReport(
    val scores: List<BlendScore?>, val average: Int?, val best: Int?, val weakest: Int?,
    val slowest: Int?, val fastest: Int?,
    /** Blends with both keys known, and how many of those go together. */
    val keyed: Int, val inKey: Int,
    /** How many songs there were around each tempo (every [BPM_STEP] BPM from the first). */
    val tempos: List<Pair<Int, Int>>,
    /** What held the set back the most. */
    val advice: Advice?,
) {
    enum class Advice { BEATS, KEYS, TEMPO, ENERGY }
    companion object { const val BPM_STEP = 5 }
}

/** All the sets together. */
data class SetsSummary(val sets: Int, val blends: Int, val lengthMs: Long, val average: Int?, val move: Move?)

/** How a set is judged: by what was measured of it (the beats, the keys, the tempos, the energy), never by how it sounds. */
object DjScores {
    /** Two keys on the Camelot wheel ("8A") that go together; null where either isn't known. */
    fun keysFit(a: String?, b: String?): Boolean? {
        if (a == null || b == null) return null
        val apart = Math.floorMod((a.dropLast(1).toIntOrNull() ?: return null) - (b.dropLast(1).toIntOrNull() ?: return null), 12)
        // The same hour, or the next one on the same ring.
        return apart == 0 || (apart == 1 || apart == 11) && a.last() == b.last()
    }

    fun of(b: SetBlend, from: SetSong?, to: SetSong?): BlendScore? {
        // Up to 20 ms isn't heard as two beats; past 120 ms it's a clear stumble.
        val beats = when {
            !b.matched -> null
            b.decks -> 100
            else -> b.apartMs?.let { down(abs(it).toDouble(), 20.0, 120.0, 20) }
        }
        val keys = keysFit(from?.key, to?.key)?.let { if (it) 100 else if (b.decks) 75 else 40 }
        val tempo = if (from?.bpm == null || to?.bpm == null || from.bpm <= 0 || to.bpm <= 0) null else {
            // A song at half or double the other's speed counts as the same.
            val gap = abs(ln(to.bpm.toDouble() / from.bpm)).let { minOf(it, abs(it - ln(2.0))) }
            down(gap * 100, 3.0, 16.0, 35)
        }
        val energy = if (from?.energy == null || to?.energy == null) null else down(abs(to.energy - from.energy).toDouble(), 2.0, 7.0, 35)
        val known = listOf(beats to 4, keys to 3, tempo to 2, energy to 1).mapNotNull { (v, w) -> v?.let { it to w } }
        if (known.size < 2) return null
        return BlendScore(Math.round(known.sumOf { it.first * it.second }.toFloat() / known.sumOf { it.second }), beats, keys, tempo, energy)
    }

    /** 100 up to [good], down to [least] at [bad]. */
    private fun down(x: Double, good: Double, bad: Double, least: Int): Int = (100 - (100 - least) * ((x - good) / (bad - good)).coerceIn(0.0, 1.0)).let { Math.round(it).toInt() }

    fun report(s: DjSet): SetReport {
        val songs = s.songs.associateBy { it.id }
        val scores = s.blends.map { of(it, songs[it.fromId], songs[it.toId]) }
        val rated = scores.withIndex().filter { it.value != null }
        val fits = s.blends.mapNotNull { keysFit(songs[it.fromId]?.key, songs[it.toId]?.key) }
        val bpm = s.songs.mapNotNull { it.bpm }.sorted()
        val step = SetReport.BPM_STEP
        val tempos = if (bpm.isEmpty()) emptyList() else (bpm.first() / step * step..bpm.last() step step).map { at -> at to bpm.count { it in at until at + step } }
        fun mean(pick: (BlendScore) -> Int?) = rated.mapNotNull { pick(it.value!!) }.takeIf { it.isNotEmpty() }?.average()
        val advice = listOf(SetReport.Advice.BEATS to mean { it.beats }, SetReport.Advice.KEYS to mean { it.keys }, SetReport.Advice.TEMPO to mean { it.tempo }, SetReport.Advice.ENERGY to mean { it.energy })
            .filter { (_, v) -> v != null && v < 85 }.minByOrNull { it.second!! }?.first
        return SetReport(
            scores, rated.takeIf { it.isNotEmpty() }?.let { r -> Math.round(r.map { it.value!!.total }.average()).toInt() },
            rated.maxByOrNull { it.value!!.total }?.index, rated.takeIf { it.size > 1 }?.minByOrNull { it.value!!.total }?.index,
            bpm.firstOrNull(), bpm.lastOrNull(), fits.size, fits.count { it }, tempos, advice,
        )
    }

    fun summary(sets: List<DjSet>): SetsSummary {
        val scores = sets.flatMap { report(it).scores }.filterNotNull()
        val moves = sets.flatMap { it.blends }.mapNotNull { b -> Move.entries.firstOrNull { it.name == b.move } }
        return SetsSummary(
            sets.size, sets.sumOf { it.blends.size }, sets.sumOf { it.lengthMs }, scores.takeIf { it.isNotEmpty() }?.let { s -> Math.round(s.map { it.total }.average()).toInt() },
            moves.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key,
        )
    }
}

/**
 * The AI DJ's sets as they were played, the last [KEPT] of them, in files on this phone and nowhere else. Written after
 * each song and blend, so that one the app is closed in the middle of isn't lost.
 */
class DjLog(private val dir: File, private val scope: CoroutineScope, private val now: () -> Long = System::currentTimeMillis) {
    private val json = Json { ignoreUnknownKeys = true }
    private val writer = Dispatchers.IO.limitedParallelism(1)
    private val _sets = MutableStateFlow<List<DjSet>>(emptyList())
    /** The sets kept, the newest first; one without a blend isn't a set. */
    val sets: StateFlow<List<DjSet>> = _sets
    private val _live = MutableStateFlow<DjSet?>(null)
    /** The set being played. */
    val live: StateFlow<DjSet?> = _live

    init {
        scope.launch(writer) {
            val read = dir.listFiles { f -> f.name.endsWith(".json") }.orEmpty().mapNotNull { f -> runCatching { json.decodeFromString(DjSet.serializer(), f.readText()) }.getOrNull() }.sortedByDescending { it.id }
            for (old in read.drop(KEPT)) file(old.id).delete()
            _sets.value = (_sets.value + read.take(KEPT)).distinctBy { it.id }.sortedByDescending { it.id }
        }
    }

    private fun file(id: Long) = File(dir, "$id.json")

    /** The AI DJ was turned on. */
    fun begin(mood: String) { end(); _live.value = DjSet(now(), now(), mood) }

    /** And off. */
    fun end() { _live.value = null }

    /** [song] plays now. [read]: what's known of a song by now (the readings often come in after it has begun). */
    fun song(song: SetSong, read: (String) -> Triple<Int?, String?, Int?>) = change(read) { s -> if (s.songs.lastOrNull()?.id == song.id) s else s.copy(songs = s.songs.filter { it.id != song.id } + song.copy(atMs = now() - s.id)) }

    fun blend(b: SetBlend, read: (String) -> Triple<Int?, String?, Int?>) = change(read) { s ->
        // One begun in the set before this one isn't its own.
        if (s.songs.none { it.id == b.fromId } || s.songs.none { it.id == b.toId }) s else s.copy(blends = s.blends + b.copy(atMs = now() - s.id)) }

    private fun change(read: (String) -> Triple<Int?, String?, Int?>, with: (DjSet) -> DjSet) {
        val s = _live.value?.let(with) ?: return
        val next = s.copy(endedAt = now(), songs = s.songs.map { x -> if (x.bpm != null && x.key != null && x.energy != null) x else read(x.id).let { (bpm, key, energy) -> x.copy(bpm = x.bpm ?: bpm, key = x.key ?: key, energy = x.energy ?: energy) } })
        _live.value = next
        if (next.blends.isEmpty()) return
        _sets.value = (listOf(next) + _sets.value.filter { it.id != next.id }).take(KEPT)
        scope.launch(writer) { runCatching { dir.mkdirs(); file(next.id).writeText(json.encodeToString(DjSet.serializer(), next)) }.onFailure { Log.w("AurixDjLog", "set not kept: $it") } }
    }

    fun delete(id: Long) {
        _sets.value = _sets.value.filter { it.id != id }
        // The set being played goes on, as a new one.
        _live.value?.takeIf { it.id == id }?.let { begin(it.mood) }
        scope.launch(writer) { file(id).delete() }
    }

    companion object { const val KEPT = 60 }
}
