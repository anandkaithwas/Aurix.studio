package com.aurix.studio.playback

import android.util.Log
import com.aurix.studio.data.innertube.InnerTube
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File

/** A queue put on the rack: [SavedQueue] as queue.json has it, and what it was started from. */
@Serializable
internal data class RackedQueue(
    val at: Long, val queue: SavedQueue, val kind: String = QueueKind.OTHER.name, val seedId: String? = null, val originId: String? = null,
) {
    /** The same list as [other]: of the same album or playlist, or of the same songs. */
    fun same(other: RackedQueue): Boolean =
        if (originId != null || other.originId != null) originId == other.originId else queue.songs.map { it.id } == other.queue.songs.map { it.id }
    val row: RackRow get() = queue.songs.getOrNull(queue.index.coerceIn(0, queue.songs.lastIndex)).let { s ->
        RackRow(at, queue.title, queue.songs.size, queue.index, queue.positionMs, s?.title.orEmpty(), s?.artistText.orEmpty(), s)
    }
}

/** What the rack's list shows of one. */
data class RackRow(val id: Long, val title: String, val count: Int, val index: Int, val positionMs: Long, val song: String, val artist: String, val playing: com.aurix.studio.data.model.Song?)

/**
 * The Queue Rack: queues the listener moved on from, each kept whole (its songs, order, shuffle, repeat, what was queued by
 * hand, and the place in the song), to go back to. A file each in [dir]; the newest [MOST]. The playing queue isn't here:
 * that's queue.json, as ever.
 */
class QueueRack(private val dir: File, private val scope: CoroutineScope) {
    private val io = Dispatchers.IO.limitedParallelism(1)
    private val _rows = MutableStateFlow<List<RackRow>>(emptyList())
    /** Newest first. */
    val rows: StateFlow<List<RackRow>> = _rows

    init { scope.launch(io) { show(all()) } }

    private fun file(id: Long) = File(dir, "$id.json")
    private fun all(): List<RackedQueue> = dir.listFiles { f -> f.extension == "json" }.orEmpty().mapNotNull { f ->
        runCatching { InnerTube.json.decodeFromString(RackedQueue.serializer(), f.readText()) }.getOrElse { Log.w(TAG, "a kept queue couldn't be read: ${f.name}", it); f.delete(); null }
    }.sortedByDescending { it.at }
    private fun show(list: List<RackedQueue>) { _rows.value = list.map { it.row } }

    /** Keeps what [make] gives (asked off the main thread; null: nothing worth it), in place of the same list kept before. */
    internal fun keep(make: () -> RackedQueue?) = scope.launch(io) {
        runCatching {
            val q = make()?.takeIf { it.queue.songs.size >= LEAST } ?: return@runCatching
            val before = all()
            // Two in the same moment must not share a file.
            val new = q.copy(at = maxOf(q.at, (before.firstOrNull()?.at ?: 0) + 1))
            val (gone, stay) = before.partition { it.same(new) }
            dir.mkdirs()
            writeAtomically(file(new.at), InnerTube.json.encodeToString(RackedQueue.serializer(), new))
            (gone + stay.drop(MOST - 1)).forEach { file(it.at).delete() }
            show(listOf(new) + stay.take(MOST - 1))
        }.onFailure { Log.w(TAG, "a queue couldn't be kept", it) }
    }

    /** Takes a queue off the rack to play it; null when it's gone. */
    internal suspend fun take(id: Long): RackedQueue? = withContext(io) {
        val q = all().firstOrNull { it.at == id }
        file(id).delete()
        show(all())
        q
    }

    fun remove(id: Long) = scope.launch(io) { file(id).delete(); show(all()) }

    companion object {
        private const val TAG = "QueueRack"
        const val MOST = 10
        /** One song alone is no queue to go back to. */
        const val LEAST = 2
    }
}
