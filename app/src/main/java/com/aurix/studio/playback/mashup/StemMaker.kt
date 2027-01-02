package com.aurix.studio.playback.mashup

import android.util.Log
import com.aurix.studio.AppContainer
import com.aurix.studio.R
import com.aurix.studio.data.ModelStore
import com.aurix.studio.data.model.Song
import com.aurix.studio.playback.BackgroundBudget
import com.aurix.studio.playback.sing.PcmDecoder
import com.aurix.studio.playback.sing.Separation
import com.aurix.studio.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

/** A song taken apart: its voice and its music, each a file of its own. [rough]: the quick way, so some of one can be left in the other. */
@Serializable
data class SongStems(val id: String, val song: MashupOf, val seconds: Double, val madeAt: Long, val rough: Boolean = false)

enum class Stem { VOICE, MUSIC }

sealed interface StemState {
    data object Idle : StemState
    /** [done]: 0 to 1. */
    data class Working(val stage: MashupStage, val done: Float) : StemState
    data class Failed(val message: String) : StemState
}

/** Stem Studio: takes a song's voice out of it ([com.aurix.studio.playback.sing.Sing]) and keeps both halves as files. */
class StemMaker(private val c: AppContainer) {
    private val dir = File(c.app.filesDir, "stems")
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private val _state = MutableStateFlow<StemState>(StemState.Idle)
    val state: StateFlow<StemState> = _state
    private val _made = MutableStateFlow<List<SongStems>>(emptyList())
    val made: StateFlow<List<SongStems>> = _made

    init { scope.launch(Dispatchers.IO) { dir.listFiles { f -> f.name.endsWith(PART) }?.forEach { it.delete() }; refresh() } }

    fun fileOf(s: SongStems, stem: Stem) = File(dir, "${s.id}-${stem.name.lowercase()}.m4a")

    val needs: List<ModelStore.Model>
        get() = ModelStore.Model.singRuntime()?.takeIf { c.sing.fullEngine }?.let { listOf(it, ModelStore.Model.SING_MODEL) }.orEmpty().filter { !c.models.ready(it) }

    fun make(song: Song) {
        if (job?.isActive == true) return
        _state.value = StemState.Working(MashupStage.GETTING, 0f)
        job = scope.launch {
            _state.value = try { build(song); StemState.Idle } catch (e: CancellationException) {
                if (!isActive) return@launch
                StemState.Idle
            } catch (t: Throwable) {
                Log.w(TAG, "No stems of ${song.id}: $t")
                StemState.Failed((t as? Refused)?.message ?: tr(R.string.stems_failed))
            }
        }
    }

    fun stop() { job?.cancel(); _state.value = StemState.Idle }

    fun delete(s: SongStems) {
        _made.value = _made.value - s
        scope.launch(Dispatchers.IO) { for (x in Stem.entries) fileOf(s, x).delete(); File(dir, "${s.id}.json").delete() }
    }

    private class Refused(message: String) : IOException(message)

    private fun refresh() {
        _made.value = dir.listFiles { f -> f.name.endsWith(".json") }.orEmpty().mapNotNull { runCatching { json.decodeFromString<SongStems>(it.readText()) }.getOrNull() }
            .filter { s -> Stem.entries.all { fileOf(s, it).isFile } }.sortedByDescending { it.madeAt }
    }

    private suspend fun build(song: Song) {
        val work = File(c.app.cacheDir, "stems").apply { deleteRecursively(); mkdirs() }
        val id = System.currentTimeMillis().toString(36)
        val parts = Stem.entries.map { File(dir.apply { mkdirs() }, "$id-${it.name.lowercase()}$PART") }
        try {
            val missing = needs
            missing.forEachIndexed { i, m ->
                _state.value = StemState.Working(MashupStage.GETTING, i / (missing.size + 1f))
                if (!c.models.download(m)) throw Refused((c.models.states.value[m] as? ModelStore.State.Failed)?.message ?: tr(R.string.download_failed))
            }
            _state.value = StemState.Working(MashupStage.GETTING, missing.size / (missing.size + 1f))
            val uri = withContext(Dispatchers.IO) {
                c.warmUp(song.id, whole = true, cellular = true, forSing = true)
                c.audioOnPhone(song.id, File(work, "song")) ?: throw Refused(tr(R.string.this_song_isn_t_on_the))
            }
            _state.value = StemState.Working(MashupStage.VOICES, 0f)
            val watch = scope.launch { c.sing.progress.collect { p -> p[song.id]?.let { _state.value = StemState.Working(MashupStage.VOICES, it) } } }
            val voice = try { c.sing.vocalsFor(song) ?: throw IOException("no voice") } finally { watch.cancel() }
            var frames = 0L
            var rate = 0
            voice.use { v ->
                PcmDecoder(c.app, uri).use { dec ->
                    var files: List<AacFile>? = null
                    try {
                        while (true) {
                            kotlin.coroutines.coroutineContext.ensureActive()
                            BackgroundBudget.pace { job?.isActive != false }
                            val x = dec.read() ?: break
                            val out = files ?: run { rate = dec.sampleRate; parts.map { AacFile(it, rate) }.also { files = it } }
                            val sung = FloatArray(x.size)
                            v.read(frames, x.size / 2, sung)
                            out[0].write(sung)
                            out[1].write(FloatArray(x.size) { x[it] - sung[it] })
                            frames += x.size / 2
                            if (song.durationSec > 0) _state.value = StemState.Working(MashupStage.MIXING, (frames.toFloat() / rate / song.durationSec).coerceIn(0f, 1f))
                        }
                        if (frames == 0L) throw IOException("no sound")
                        files!!.forEach { it.finish() }
                    } finally { files?.forEach { it.close() } }
                }
            }
            val made = SongStems(id, MashupOf(song.id, song.title, song.artistText, song.thumbnail), frames.toDouble() / rate, System.currentTimeMillis(), voice.meta.method == Separation.QUICK.name)
            for ((i, s) in Stem.entries.withIndex()) if (!parts[i].renameTo(fileOf(made, s))) throw IOException("not kept")
            File(dir, "$id.json").writeText(json.encodeToString(SongStems.serializer(), made))
            _made.value = listOf(made) + _made.value
        } finally {
            parts.forEach { it.delete() }
            work.deleteRecursively()
        }
    }

    private companion object { const val TAG = "AurixStems"; const val PART = ".part" }
}
