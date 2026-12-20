package com.aurix.studio.playback.mashup

import android.content.Context
import android.util.Log
import com.aurix.studio.AppContainer
import com.aurix.studio.R
import com.aurix.studio.data.ModelStore
import com.aurix.studio.data.model.Song
import com.aurix.studio.playback.BackgroundBudget
import com.aurix.studio.playback.BeatTracker
import com.aurix.studio.playback.KeyDetector
import com.aurix.studio.playback.MusicKey
import com.aurix.studio.playback.Tempo
import com.aurix.studio.playback.VideoSync
import com.aurix.studio.playback.sing.PcmDecoder
import com.aurix.studio.playback.sing.Resampler
import com.aurix.studio.playback.sing.Separation
import com.aurix.studio.playback.sing.StemStore
import com.aurix.studio.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/** One of a mashup's two songs, as it's shown. */
@Serializable
data class MashupOf(val id: String, val title: String, val artist: String, val thumbnail: String? = null)

/** A part of a made mashup: what's heard from [atSec] on. */
@Serializable
data class MadePart(val atSec: Double, val part: Part)

/** A mashup that has been made: its file is [MashupMaker.fileOf]. [bars] is where its bars start (s), the end last. */
@Serializable
data class Mashup(
    val id: String, val madeAt: Long, val first: MashupOf, val second: MashupOf, val seconds: Double,
    val bars: List<Double>, val parts: List<MadePart>,
    /** The songs take turns instead of being laid over each other. */
    val turns: Boolean = false,
    /** A voice was told apart the quick way, so some music can be left in it. */
    val rough: Boolean = false,
) {
    val title: String get() = "${first.title} × ${second.title}"
}

/** What's being done for a mashup, in this order. */
enum class MashupStage { GETTING, LISTENING, VOICES, MIXING }

sealed interface MashupState {
    data object Idle : MashupState
    /** [done] is how far this stage is, 0..1. */
    data class Working(val stage: MashupStage, val done: Float) : MashupState
    data class Failed(val message: String) : MashupState
}

/** Makes two songs into one ([MashupPlan], [MashupRender]) and keeps what's been made, in the app's own files. */
class MashupMaker(private val c: AppContainer) {
    private val dir = File(c.app.filesDir, "mashups")
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    private val _state = MutableStateFlow<MashupState>(MashupState.Idle)
    val state: StateFlow<MashupState> = _state
    /**
     * The two songs picked on the page and the length, kept here and not on the page: the listener may look round the app
     * while a mashup is made and come back to it (the page is made anew then).
     */
    data class Picks(val first: Song? = null, val second: Song? = null, val length: MashupLength = MashupLength.SONG)
    private val _picks = MutableStateFlow(Picks())
    val picks: StateFlow<Picks> = _picks
    fun pick(p: Picks) { _picks.value = p }

    private val _made = MutableStateFlow<List<Mashup>>(emptyList())
    /** The mashups made so far, the newest first. */
    val made: StateFlow<List<Mashup>> = _made

    init { scope.launch(Dispatchers.IO) { refresh() } }

    fun fileOf(m: Mashup) = File(dir, "${m.id}.m4a")

    /** What has to be downloaded once before the first mashup (nothing where only the quick way runs here). */
    val needs: List<ModelStore.Model>
        get() = ModelStore.Model.singRuntime()?.takeIf { c.sing.fullEngine }?.let { listOf(it, ModelStore.Model.SING_MODEL, ModelStore.Model.BEATS) }.orEmpty().filter { !c.models.ready(it) }

    fun make(first: Song, second: Song, length: MashupLength) {
        if (job?.isActive == true) return
        _state.value = MashupState.Working(MashupStage.GETTING, 0f)
        // What's being made is what the page shows, whatever was picked meanwhile.
        _picks.value = Picks(first, second, length)
        job = scope.launch {
            _state.value = try {
                build(first, second, length)
                MashupState.Idle
            } catch (e: CancellationException) {
                MashupState.Idle.also { if (!isActive) return@launch }
            } catch (t: Throwable) {
                Log.w(TAG, "No mashup of ${first.id} and ${second.id}: $t")
                MashupState.Failed((t as? Refused)?.message ?: tr(R.string.mashup_failed))
            }
        }
    }

    /** Stops the mashup being made, or puts away why the last one failed. */
    fun stop() { job?.cancel(); _state.value = MashupState.Idle }

    fun delete(m: Mashup) {
        _made.value = _made.value - m
        scope.launch(Dispatchers.IO) { fileOf(m).delete(); File(dir, "${m.id}.json").delete() }
    }

    private fun refresh() {
        _made.value = dir.listFiles { f -> f.name.endsWith(".json") }.orEmpty()
            .mapNotNull { runCatching { json.decodeFromString<Mashup>(it.readText()) }.getOrNull() }
            .filter { fileOf(it).isFile }.sortedByDescending { it.madeAt }
    }

    /** Can't be done, for a reason worth telling. */
    private class Refused(message: String) : IOException(message)

    private suspend fun at(stage: MashupStage, done: Float) {
        currentCoroutineContext().ensureActive()
        _state.value = MashupState.Working(stage, done.coerceIn(0f, 1f))
    }

    private suspend fun build(first: Song, second: Song, length: MashupLength) {
        val songs = listOf(first, second)
        val work = File(c.app.cacheDir, "mashup").apply { deleteRecursively(); mkdirs() }
        val open = ArrayList<AutoCloseable>()
        try {
            val missing = needs
            missing.forEachIndexed { i, m ->
                at(MashupStage.GETTING, i.toFloat() / (missing.size + 2))
                if (!c.models.download(m)) throw Refused((c.models.states.value[m] as? ModelStore.State.Failed)?.message ?: tr(R.string.download_failed))
            }
            val uris = songs.mapIndexed { i, s ->
                at(MashupStage.GETTING, (missing.size + i).toFloat() / (missing.size + 2))
                withContext(Dispatchers.IO) {
                    // Asked for by name, so mobile data is used for it too (the page says so).
                    c.warmUp(s.id, whole = true, cellular = true, forSing = true)
                    c.audioOnPhone(s.id, File(work, "song$i")) ?: throw Refused(tr(R.string.this_song_isn_t_on_the))
                }
            }
            val heard = songs.mapIndexed { i, s ->
                at(MashupStage.LISTENING, i / 2f)
                val file = File(work, "song$i.pcm")
                val listened = withContext(Dispatchers.IO) { decode(uris[i], file) }
                at(MashupStage.LISTENING, i / 2f + 0.2f)
                val beats = beats(listened, i)
                Triple(file, listened, beats to s)
            }
            val voices = songs.mapIndexed { i, s ->
                at(MashupStage.VOICES, i / 2f)
                voice(s, i).also { open += it }
            }
            at(MashupStage.MIXING, 0f)
            val sources = heard.mapIndexed { i, (file, l, _) -> Files(file, l.rate, voices[i]).also { open += it } }
            val shaped = heard.mapIndexed { i, (_, l, b) -> shape(sources[i], l, b.first ?: throw Refused(tr(R.string.mashup_no_beat)), b.second) }
            val plan = MashupPlan.of(shaped[0].first, shaped[1].first, length) ?: throw Refused(tr(R.string.mashup_no_beat))
            Log.i(TAG, "plan: ${plan.blocks.size} parts, ${plan.seconds.toInt()} s, layered ${plan.layered}, keys ${plan.firstUp}/${plan.secondUp}")
            val id = System.currentTimeMillis().toString(36)
            val out = File(work, "$id.m4a")
            val render = MashupRender(plan, sources[0], sources[1], shaped[0].second, shaped[1].second)
            withContext(Dispatchers.Default) {
                AacFile(out, MashupRender.RATE).use { aac ->
                    var frames = 0L
                    while (true) {
                        ensureActive()
                        BackgroundBudget.pace { isActive }
                        val x = render.next() ?: break
                        aac.write(x)
                        frames += x.size / 2
                        _state.value = MashupState.Working(MashupStage.MIXING, frames.toFloat() / render.frames)
                    }
                    aac.finish()
                }
            }
            var t = 0.0
            val parts = plan.blocks.map { b -> MadePart(t, b.part).also { t += b.seconds } }
            fun of(s: Song) = MashupOf(s.id, s.title, s.artistText, s.thumbnail)
            val rough = plan.layered && voices.any { it.meta.method == Separation.QUICK.name }
            val m = Mashup(id, System.currentTimeMillis(), of(first), of(second), plan.seconds, plan.barStarts().toList(), parts, !plan.layered, rough)
            withContext(Dispatchers.IO) {
                dir.mkdirs()
                out.copyTo(fileOf(m), overwrite = true)
                File(dir, "$id.json").writeText(json.encodeToString(Mashup.serializer(), m))
            }
            _made.value = listOf(m) + _made.value
        } finally {
            open.forEach { runCatching { it.close() } }
            work.deleteRecursively()
        }
    }

    /** A song decoded: its sound for listening to (mono, [BeatFinder.RATE]), and how the file on disk is laid out. */
    private class Listened(val mono: FloatArray, val count: Int, val rate: Int, val key: MusicKey?)

    /** Decodes [uri] whole: into [file] as it is (16-bit stereo), and as quiet mono to listen to. */
    private suspend fun decode(uri: android.net.Uri, file: File): Listened {
        val ctx = currentCoroutineContext()
        var mono = FloatArray(BeatFinder.RATE * 300)
        var count = 0
        var rate = 0
        PcmDecoder(c.app, uri).use { dec ->
            BufferedOutputStream(file.outputStream(), 1 shl 16).use { out ->
                var down: Resampler? = null
                fun keep(x: FloatArray) {
                    if (count + x.size > mono.size) mono = mono.copyOf(maxOf(mono.size * 3 / 2, count + x.size))
                    System.arraycopy(x, 0, mono, count, x.size)
                    count += x.size
                }
                while (true) {
                    ctx.ensureActive()
                    BackgroundBudget.pace { ctx.isActive }
                    val piece = dec.read() ?: break
                    val r = down ?: run { rate = dec.sampleRate; Resampler(1, rate, BeatFinder.RATE).also { down = it } }
                    val bytes = ByteArray(piece.size * 2)
                    for (i in piece.indices) {
                        val s = (piece[i] * 32_767f).toInt().coerceIn(-32_768, 32_767)
                        bytes[i * 2] = s.toByte(); bytes[i * 2 + 1] = (s shr 8).toByte()
                    }
                    out.write(bytes)
                    keep(r.push(FloatArray(piece.size / 2) { (piece[it * 2] + piece[it * 2 + 1]) / 2 }))
                    if (count > BeatFinder.RATE * MAX_SECONDS) throw Refused(tr(R.string.mashup_no_beat))
                }
                down?.let { keep(it.finish()) }
            }
        }
        if (count < BeatFinder.RATE * 30) throw Refused(tr(R.string.mashup_no_beat))
        return Listened(mono, count, rate, KeyDetector.detect(mono, BeatFinder.RATE, count))
    }

    /** The song's bars, heard by [BeatFinder], or counted from its tempo where that can't run. */
    private suspend fun beats(l: Listened, i: Int): BarGrid? {
        val job = currentCoroutineContext()[Job]
        val model = File(c.models.dir(ModelStore.Model.BEATS), ModelStore.Model.BEATS.file)
        val found = if (!model.isFile) null else c.sing.withEngine { env, options ->
            val mel = c.app.assets.open("models/beat_mel.onnx").use { it.readBytes() }
            BeatFinder.find(env, options, mel, model.path, l.mono, l.count, { _state.value = MashupState.Working(MashupStage.LISTENING, i / 2f + 0.2f + it * 0.3f) }) { job?.isActive != false }
        }
        currentCoroutineContext().ensureActive()
        return found?.let { BarGrid.of(it.beats, it.downbeats) } ?: ownBars(l)
    }

    /** The bars by Aurix's own ear, beat by beat; by one tempo only when even that hears none. */
    private fun ownBars(l: Listened): BarGrid? {
        val bands = VideoSync.bandFeatures(l.mono, BeatFinder.RATE, l.count)
        val frameMs = (BeatFinder.RATE / 100) * 1000.0 / BeatFinder.RATE
        val offsetMs = VideoSync.WINDOW / 2 * 1000.0 / BeatFinder.RATE
        val tempo = Tempo.analyze(bands, frameMs, offsetMs) ?: return null
        return BeatTracker.track(bands, frameMs, offsetMs, tempo)?.let(BarGrid::of)
            ?: BarGrid.even(tempo.bpm, tempo.firstBeatMs / 1000.0, tempo.lastSoundMs / 1000.0)
    }

    private suspend fun voice(s: Song, i: Int): StemStore.Reader = coroutineScope {
        val watch = launch { c.sing.progress.collect { p -> p[s.id]?.let { _state.value = MashupState.Working(MashupStage.VOICES, (i + it) / 2f) } } }
        try { c.sing.vocalsFor(s) ?: throw IOException("No voice for ${s.id}") } finally { watch.cancel() }
    }

    /** What the plan needs to know of a song: where it's sung and how loud it is, bar by bar; and the gain that evens it out. */
    private suspend fun shape(src: Files, l: Listened, grid: BarGrid, song: Song): Pair<MashupSong, Float> {
        val voice = FloatArray(grid.count)
        val energy = FloatArray(grid.count)
        val hook = runCatching { c.bestParts.startMs(song) }.getOrElse { if (it is CancellationException) throw it else null }
        withContext(Dispatchers.IO) {
            val mix = FloatArray(4096 * 2); val alone = FloatArray(4096 * 2)
            for (b in 0 until grid.count) {
                ensureActive()
                var at = (grid.starts[b] * l.rate).toLong()
                val end = (grid.starts[b + 1] * l.rate).toLong()
                var m = 0.0; var v = 0.0; var n = 0
                // Every other 4096 frames is plenty to tell.
                while (at < end) {
                    src.read(at, 4096, mix, alone)
                    for (k in mix.indices) { m += mix[k] * mix[k]; v += alone[k] * alone[k] }
                    n += mix.size; at += 8192
                }
                energy[b] = sqrt(m / n.coerceAtLeast(1)).toFloat(); voice[b] = sqrt(v / n.coerceAtLeast(1)).toFloat()
            }
        }
        val loud = energy.sorted().let { it[(it.size * 0.7).toInt().coerceAtMost(it.size - 1)] }.coerceAtLeast(1e-4f)
        val sung = voice.sorted().let { it[(it.size * 0.9).toInt().coerceAtMost(it.size - 1)] }.coerceAtLeast(1e-4f)
        val known = MashupSong(grid, FloatArray(grid.count) { (voice[it] / sung).coerceAtMost(1f) }, FloatArray(grid.count) { (energy[it] / loud).coerceAtMost(1f) }, hook?.let { it / 1000.0 }, l.key)
        return known to (LEVEL / loud).coerceIn(0.3f, 4f)
    }

    /** A song on disk: its sound ([file]) and, lined up with it, its voice. */
    private class Files(file: File, override val rate: Int, private val voices: StemStore.Reader) : StemSource, AutoCloseable {
        private val channel = RandomAccessFile(file, "r").channel
        private val frames = channel.size() / 4
        private var bytes = ByteBuffer.allocate(0).order(ByteOrder.LITTLE_ENDIAN)

        override fun read(start: Long, frames: Int, mix: FloatArray, voice: FloatArray) {
            java.util.Arrays.fill(mix, 0, frames * 2, 0f)
            voices.read(start, frames, voice)
            val a = maxOf(0L, start)
            val b = minOf(this.frames, start + frames)
            if (b <= a) return
            val need = ((b - a) * 4).toInt()
            if (bytes.capacity() < need) bytes = ByteBuffer.allocate(need).order(ByteOrder.LITTLE_ENDIAN)
            bytes.clear(); bytes.limit(need)
            var at = a * 4
            while (bytes.hasRemaining()) { val r = channel.read(bytes, at); if (r <= 0) break; at += r }
            bytes.flip()
            var i = ((a - start) * 2).toInt()
            while (bytes.remaining() >= 2) mix[i++] = bytes.short / 32_768f
        }

        override fun close() { channel.close() }
    }

    companion object {
        private const val TAG = "AurixMashup"
        /** Longer than this isn't a song (and wouldn't fit in memory). */
        private const val MAX_SECONDS = 15 * 60
        /** How loud a song's fuller bars are made (RMS). */
        private const val LEVEL = 0.2f

        /** Copies [file] to the phone's Music or Movies folder, where other apps see it (Android 10 on). */
        fun keep(context: Context, file: File, name: String, video: Boolean): Boolean = runCatching {
            if (android.os.Build.VERSION.SDK_INT < 29) return false
            val store = android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY.let {
                if (video) android.provider.MediaStore.Video.Media.getContentUri(it) else android.provider.MediaStore.Audio.Media.getContentUri(it)
            }
            val folder = if (video) android.os.Environment.DIRECTORY_MOVIES else android.os.Environment.DIRECTORY_MUSIC
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name.replace(Regex("[\\\\/:*?\"<>|]"), " ").take(80) + if (video) ".mp4" else ".m4a")
                put(android.provider.MediaStore.MediaColumns.MIME_TYPE, if (video) "video/mp4" else "audio/mp4")
                put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "$folder/Aurix.Studio")
                put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val r = context.contentResolver
            val uri = r.insert(store, values) ?: return false
            try {
                r.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
                r.update(uri, android.content.ContentValues().apply { put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            } catch (t: Throwable) { r.delete(uri, null, null); throw t }
            true
        }.getOrElse { Log.w(TAG, "Couldn't keep ${file.name}: $it"); false }
    }
}
