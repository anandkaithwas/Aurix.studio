package com.aurix.studio.playback.stem

import android.net.Uri
import android.util.Log
import com.aurix.studio.AppContainer
import com.aurix.studio.data.model.Song
import com.aurix.studio.playback.BeatClock
import com.aurix.studio.playback.DjCall
import com.aurix.studio.playback.DjDeck
import com.aurix.studio.playback.DjPersonality
import com.aurix.studio.playback.DjScene
import com.aurix.studio.playback.DjSegment
import com.aurix.studio.playback.DjSkillBook
import com.aurix.studio.playback.DjTask
import com.aurix.studio.playback.MixMoves
import com.aurix.studio.playback.PhraseMap
import com.aurix.studio.playback.mashup.Stretch
import com.aurix.studio.playback.sing.PcmDecoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** How far the decks are with the songs coming up: [ready] of [of] taken apart and lined up; [working] on another. [next]: the blend out of the song playing. */
data class DeckProgress(val ready: Int, val of: Int, val working: Boolean, val next: BlendPlan? = null)

/** What the blend out of [fromId] into [toId] will be: over how many [beats] on one beat (null: the songs have none in common), and whether their keys go together (null: not known). */
data class BlendPlan(val fromId: String, val toId: String, val beats: Int?, val inKey: Boolean?)

/** One song into another, ready for the decks. Times are ms; [startMs] is in the ending song. */
class DeckReady internal constructor(val fromId: String, val toId: String, val mood: DjPersonality, private val set: DeckFiles, private val offByMs: Double, /** What the DJ's skills made of these two. */ val call: DjCall = DjCall.USUAL, private val inKey: Boolean? = null) {
    val plan: BlendPlan get() = BlendPlan(fromId, toId, if (set.timeline.matched) set.timeline.beats.size - 1 else null, inKey)
    val startMs: Long = Math.round(set.timeline.startMs)
    val exactStartMs: Double get() = set.timeline.startMs
    val mixMs: Long = Math.round(set.timeline.mixMs)
    val totalMs: Long = Math.round(set.timeline.totalMs)
    /** Where the next song is as it begins to be heard. */
    val inMs: Long = Math.round(set.timeline.nextAt(0.0)).coerceAtLeast(0)
    val matched: Boolean get() = set.timeline.matched

    /** Where the player has to be in the next song, [ms] after the start, to take over from the deck. */
    fun placeAt(ms: Long): Long = Math.round(ms + set.timeline.leadMs + offByMs)

    internal fun open(nextGain: Float) = DeckMixer(DeckSet(set.timeline, set.recipe, LayerFile(set.ending, set.rate), LayerFile(set.next, set.rate)), nextGain)
}

internal class DeckFiles(val timeline: DeckTimeline, val recipe: DjRecipe, val rate: Int, val ending: File, val next: File)

/** Layers on disk, 16 bits each, a little under full level: a part taken out of a loud song can peak above the whole. */
internal class LayerFile(file: File, override val rate: Int) : LayerSource {
    private val channel = RandomAccessFile(file, "r").channel
    override val totalFrames = channel.size() / FRAME
    private var bytes = ByteBuffer.allocate(0).order(ByteOrder.LITTLE_ENDIAN)

    override fun read(start: Long, frames: Int, out: FloatArray) {
        java.util.Arrays.fill(out, 0, frames * Layer.WIDTH, 0f)
        val n = minOf(frames.toLong(), totalFrames - start).toInt()
        if (n <= 0) return
        if (bytes.capacity() < n * FRAME) bytes = ByteBuffer.allocate(n * FRAME).order(ByteOrder.LITTLE_ENDIAN)
        bytes.clear(); bytes.limit(n * FRAME)
        var at = start * FRAME
        while (bytes.hasRemaining()) { val r = channel.read(bytes, at); if (r <= 0) break; at += r }
        bytes.flip()
        val s = bytes.asShortBuffer()
        for (i in 0 until s.remaining()) out[i] = s.get(i) / SCALE
    }

    override fun close() { channel.close() }

    companion object {
        private val FRAME = Layer.WIDTH * 2
        private const val SCALE = 32_767f / 1.6f

        fun write(out: java.io.OutputStream, x: FloatArray) {
            val b = ByteArray(x.size * 2)
            for (i in x.indices) { val v = Math.round(x[i] * SCALE).coerceIn(-32_768, 32_767); b[i * 2] = v.toByte(); b[i * 2 + 1] = (v shr 8).toByte() }
            out.write(b)
        }
    }
}

/** A stretch of a song decoded to disk with its voice beside it, read by the song's own frames ([from] is the first there). */
private class SongPart(val sound: File, val voice: File, val from: Long, override val rate: Int, val lengthMs: Double) : StemSource, AutoCloseable {
    private val channels = listOf(sound, voice).map { RandomAccessFile(it, "r").channel }
    private var bytes = ByteBuffer.allocate(0).order(ByteOrder.LITTLE_ENDIAN)

    override fun read(start: Long, frames: Int, mix: FloatArray, voice: FloatArray) { part(channels[0], start, frames, mix); part(channels[1], start, frames, voice) }

    private fun part(c: java.nio.channels.FileChannel, start: Long, frames: Int, out: FloatArray) {
        java.util.Arrays.fill(out, 0, frames * 2, 0f)
        val a = maxOf(start, from); val b = minOf(start + frames, from + c.size() / 4)
        if (b <= a) return
        val need = ((b - a) * 4).toInt()
        if (bytes.capacity() < need) bytes = ByteBuffer.allocate(need).order(ByteOrder.LITTLE_ENDIAN)
        bytes.clear(); bytes.limit(need)
        var at = (a - from) * 4
        while (bytes.hasRemaining()) { val r = c.read(bytes, at); if (r <= 0) break; at += r }
        bytes.flip()
        var i = ((a - start) * 2).toInt()
        while (bytes.remaining() >= 2) out[i++] = bytes.short / 32_768f
    }

    override fun close() { channels.forEach { runCatching { it.close() } } }
}

/**
 * Gets the AI DJ's hand-overs ready ahead of time: for the song playing into the next, and that one into the one after,
 * the stretch of each that will be heard is decoded, its voice told apart, the next song put on the first one's beats by
 * the mashup engine ([Stretch]), and both taken apart into their [Layer]s. What isn't ready in time is mixed the plain
 * way. Everything here is called on the main thread; the work isn't done there.
 */
class DjDecks(private val c: AppContainer, private val scope: CoroutineScope, /** The part of a song the set plays, once it's been measured. */ private val part: suspend (Song) -> DjSegment?) {
    private val dir = File(c.app.cacheDir, "decks")
    private val made = LinkedHashMap<String, DeckReady>()
    /** Pairs that can't be done (too short, no sound to be had): not tried round and round. */
    private val failed = HashSet<String>()
    private var wanted: List<Pair<Song, Song>> = emptyList()
    private var mood = DjPersonality.SMOOTH
    private var job: Job? = null
    private var building: Job? = null
    private var doing: String? = null
    private var cleared = false

    private val _progress = MutableStateFlow<DeckProgress?>(null)
    val progress: StateFlow<DeckProgress?> = _progress

    private fun key(from: String, to: String) = "$mood|$from|$to"

    fun ready(from: String, to: String): DeckReady? = made[key(from, to)]

    /** The set goes on with [songs], the one playing first: the hand-overs between them, in [mood]'s way. */
    fun prepare(songs: List<Song>, mood: DjPersonality) {
        this.mood = mood
        wanted = songs.zipWithNext().filter { (a, b) -> a.id != b.id }
        val keys = wanted.map { (a, b) -> key(a.id, b.id) }
        for (k in made.keys.filter { it !in keys }) { made.remove(k); val old = folder(k); scope.launch(Dispatchers.IO) { old.deleteRecursively() } }
        if (failed.size > 200) failed.clear()
        // One no longer coming up is let go of; the rest goes on.
        if (doing != null && doing !in keys) building?.cancel()
        say()
        if (job?.isActive != true) job = scope.launch { work() }
    }

    fun stop() {
        job?.cancel(); job = null; building?.cancel(); building = null; doing = null
        wanted = emptyList(); made.clear(); failed.clear()
        _progress.value = null
        scope.launch(Dispatchers.IO) { dir.deleteRecursively() }
    }

    private fun folder(key: String) = File(dir, Integer.toHexString(key.hashCode()))

    private fun say() { _progress.value = if (wanted.isEmpty()) null else DeckProgress(wanted.count { (a, b) -> key(a.id, b.id) in made }, wanted.size, doing != null, wanted.firstOrNull()?.let { (a, b) -> made[key(a.id, b.id)]?.plan }) }

    private suspend fun work() {
        // What an earlier run of the app left behind.
        if (!cleared) { cleared = true; withContext(Dispatchers.IO) { dir.deleteRecursively() } }
        while (true) {
            val (a, b) = wanted.firstOrNull { (a, b) -> key(a.id, b.id).let { it !in made && it !in failed } } ?: break
            val k = key(a.id, b.id)
            doing = k; say()
            val began = System.nanoTime()
            try {
                val r = scope.async { build(a, b, mood, folder(k)) }.also { building = it }.await()
                if (r == null) failed += k else {
                    made[k] = r
                    Log.i(TAG, "decks ready for ${a.id} -> ${b.id} in ${(System.nanoTime() - began) / 1_000_000} ms: $mood from ${r.startMs} ms for ${r.mixMs} ms, ${if (r.matched) "on the beat" else "without a common beat"}, skills: ${r.call}")
                }
            } catch (e: CancellationException) {
                if (job?.isActive != true) throw e
                withContext(Dispatchers.IO) { folder(k).deleteRecursively() }
            } catch (t: Throwable) {
                Log.w(TAG, "no decks for ${a.id} -> ${b.id}: $t")
                failed += k
                withContext(Dispatchers.IO) { folder(k).deleteRecursively() }
            }
            doing = null; say()
        }
        doing = null; say()
    }

    /** Another choice of network, or songs that have come to the phone: what couldn't be done may work now. */
    fun again() { failed.clear() }

    private suspend fun onPhone(s: Song): Boolean = withContext(Dispatchers.IO) {
        if (s.isLocal || c.availableOffline(s.id)) return@withContext true
        if (!c.djMayRead()) return@withContext false
        // One at a time: who else wants it meanwhile finds it here, rather than fetching it as well.
        fetching.withLock { c.warmUp(s.id, whole = true, cellular = c.settings.current.djOnCellular, forSing = true) }
        true
    }

    private val fetching = kotlinx.coroutines.sync.Mutex()

    /** The song saved whole, as the decks need it anyway, before it's measured: it's downloaded once, not once for each. */
    suspend fun bring(s: Song) { onPhone(s) }

    private suspend fun build(a: Song, b: Song, mood: DjPersonality, into: File): DeckReady? {
        for (s in listOf(a, b)) {
            if (!onPhone(s)) return null
            c.mixTempo.measure(s.id, network = false, edges = true, key = true, wave = true, beats = true)
        }
        val leaves = part(a); val comes = part(b)
        // The parts of the song that's told apart come out cleaner with the voice separator, fetched once, on Wi-Fi only.
        if (!c.sing.engineReady() && c.sing.fullEngine && c.network.online.value && !c.network.metered.value) c.sing.downloadEngine()
        return withContext(Dispatchers.IO) {
            into.deleteRecursively(); into.mkdirs()
            if (into.usableSpace < ROOM) throw IOException("no room for the decks")
            val ta = c.mixTempo.cached(a.id); val tb = c.mixTempo.cached(b.id)
            val uriA = c.audioOnPhone(a.id, File(into, "a.song")) ?: throw IOException("${a.id} isn't on the phone")
            val uriB = c.audioOnPhone(b.id, File(into, "b.song")) ?: throw IOException("${b.id} isn't on the phone")
            val lengthA = lengthMs(uriA); val lengthB = lengthMs(uriB)
            val leave = leaves?.endMs?.toDouble()?.coerceAtMost(lengthA)
                ?: ((ta?.lastSoundMs?.toDouble()?.takeIf { it in lengthA / 2..lengthA } ?: lengthA) - (ta?.fadeOutMs ?: 0L).coerceIn(0L, 12_000L))
            val clockA = BeatClock.of(c.waves.beats(a.id), ta)
            // The mood says how it mixes; what a DJ knows of two songs like these, how long and how loudly.
            val call = DjSkillBook.ask(DjTask.LAYERS, DjScene(mood, c.settings.current.djFlow, asDeck(a.id), asDeck(b.id)))
            val beats = call.beats(DjRecipe.beats(mood), clockA?.periodAt(leave - DeckTimeline.LONGEST_MS / 2), DeckTimeline.LONGEST_MS).coerceAtLeast(DjRecipe.least(mood))
            val clockB = BeatClock.of(c.waves.beats(b.id), tb)
            val time = DeckTimeline.of(
                clockA, leave, lengthA, clockB,
                (comes?.startMs ?: (tb?.firstSoundMs ?: 0L).coerceIn(0, 10_000)).toDouble(), lengthB, beats,
                if (call.onPhrase) PhraseMap.of(clockA, c.waves.shape(a.id)) else null, if (call.onPhrase) PhraseMap.of(clockB, c.waves.shape(b.id)) else null,
            ) ?: return@withContext null
            // Unknown keys count as clashing: better no two tunes at once than two that hurt.
            val apart = MixMoves.clash(c.mixTempo.key(a.id), c.mixTempo.key(b.id))
            val clash = (apart ?: 1.0) >= 0.5
            val ending = File(into, "ending"); val next = File(into, "next")
            var rate = 0
            var offBy = 0.0
            song(uriA, into, "a", time.startMs, time.startMs + time.mixMs + 500, lengthA).use { src ->
                rate = src.rate
                val first = time.framesAt(time.startMs, rate)
                layers(ending, rate, time.framesAt(time.mixMs, rate) + rate / 10) { at, n, mix, voice -> src.read(first + at, n, mix, voice) }
            }
            song(uriB, into, "b", time.nextAt(0.0), time.nextAt(time.totalMs) + 500, lengthB).use { src ->
                val stretch = Stretch(src, 0.0, 0, rate) { x -> time.nextAt(x * 1000) / 1000 }
                layers(next, rate, time.framesAt(time.totalMs, rate)) { _, n, mix, voice -> stretch.next(n, mix, voice) }
                offBy = stretch.offBy * 1000.0 / src.rate
            }
            into.listFiles()?.forEach { if (it != ending && it != next) it.delete() }
            val plain = if (time.matched) DjRecipe.of(mood, clash) else DjRecipe.apart(mood)
            // Cut where the singers breathe. Without a common beat the next song starts clean as it is.
            val recipe = plain.sung(voiceLine(ending, rate, time), if (time.matched) voiceLine(next, rate, time) else null, time.beats.size - 1, early = clash).softer(call.sounds)
            DeckReady(a.id, b.id, mood, DeckFiles(time, recipe, rate, ending, next), offBy, call, apart?.let { it < 0.5 })
        }
    }

    /** How loud the voice in [file] is all through the mix, eight times a beat. */
    private fun voiceLine(file: File, rate: Int, time: DeckTimeline): VoiceLine = LayerFile(file, rate).use { f ->
        val bins = (time.beats.size - 1) * 8
        val frames = time.framesAt(time.mixMs, rate)
        val x = FloatArray(PIECE * Layer.WIDTH)
        VoiceLine(FloatArray(bins) { i ->
            var at = frames * i / bins; val end = frames * (i + 1) / bins
            var sum = 0.0; val all = end - at
            while (at < end) {
                val n = minOf(PIECE.toLong(), end - at).toInt()
                f.read(at, n, x)
                for (k in 0 until n) { val v = x[k * Layer.WIDTH + Layer.VOCALS.ordinal * 2]; sum += v * v }
                at += n
            }
            kotlin.math.sqrt(sum / all.coerceAtLeast(1)).toFloat()
        })
    }

    private fun asDeck(id: String): DjDeck { val bpm = c.mixTempo.djBpm(id); return DjDeck(bpm, c.mixTempo.key(id), DjDeck.feel(c.mixTempo.djLoudness(id), bpm)) }

    private fun lengthMs(uri: Uri): Double = PcmDecoder(c.app, uri).use { it.totalFrames * 1000.0 / it.sampleRate }.also { if (it <= 0) throw IOException("no length") }

    /** [frames] frames of what [read] gives, in their layers, into [file]. */
    private suspend fun layers(file: File, rate: Int, frames: Long, read: (Long, Int, FloatArray, FloatArray) -> Unit) {
        val split = LayerSplitter(rate)
        val mix = FloatArray(PIECE * 2); val voice = FloatArray(PIECE * 2)
        BufferedOutputStream(file.outputStream(), 1 shl 16).use { out ->
            var at = 0L
            while (at < frames) {
                currentCoroutineContext().ensureActive()
                val n = minOf(PIECE.toLong(), frames - at).toInt()
                read(at, n, mix, voice)
                LayerFile.write(out, split.push(mix, voice, n))
                at += n
            }
            LayerFile.write(out, split.finish())
        }
    }

    /** The song at [uri] from [fromMs] to [toMs] and a little round it, with its voice. */
    private suspend fun song(uri: Uri, into: File, name: String, fromMs: Double, toMs: Double, lengthMs: Double): SongPart {
        val sound = File(into, "$name.pcm"); val voice = File(into, "$name.voice")
        val from = (fromMs - ROUND_MS).coerceAtLeast(0.0); val to = toMs + ROUND_MS
        var rate = 0; var first = -1L
        PcmDecoder(c.app, uri).use { dec ->
            // From well before: a decoder's first moments after a jump aren't to be trusted.
            if (from > 1_000) dec.seekTo(((from - 700) * 1000).toLong())
            BufferedOutputStream(sound.outputStream(), 1 shl 16).use { out ->
                var at = -1L
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val x = dec.read() ?: break
                    rate = dec.sampleRate
                    if (at < 0) at = if (from > 1_000) dec.firstFrame.coerceAtLeast(0) else 0
                    val n = x.size / 2
                    val a = maxOf(at, (from * rate / 1000).toLong()); val b = minOf(at + n, (to * rate / 1000).toLong())
                    if (b > a) { if (first < 0) first = a; out.write(shorts(x, ((a - at) * 2).toInt(), ((b - at) * 2).toInt())) }
                    at += n
                    if (at >= to * rate / 1000) break
                }
            }
        }
        if (first < 0 || rate == 0) throw IOException("nothing decoded")
        java.io.DataInputStream(sound.inputStream().buffered(1 shl 16)).use { inp ->
            BufferedOutputStream(voice.outputStream(), 1 shl 16).use { out ->
                val b = ByteArray(PIECE * 4)
                c.sing.voiceIn(rate, next = {
                    var n = 0
                    while (n < b.size) { val r = inp.read(b, n, b.size - n); if (r < 0) break; n += r }
                    if (n < 4) null else FloatArray(n / 4 * 2) { ((b[it * 2].toInt() and 0xFF) or (b[it * 2 + 1].toInt() shl 8)) / 32_768f }
                }) { out.write(shorts(it, 0, it.size)) }
            }
        }
        return SongPart(sound, voice, first, rate, lengthMs)
    }

    private fun shorts(x: FloatArray, from: Int, to: Int): ByteArray {
        val b = ByteArray((to - from) * 2)
        for (i in from until to) { val s = Math.round(x[i] * 32_768f).coerceIn(-32_768, 32_767); b[(i - from) * 2] = s.toByte(); b[(i - from) * 2 + 1] = (s shr 8).toByte() }
        return b
    }

    private companion object {
        const val TAG = "AurixDecks"
        const val PIECE = 8_192
        const val ROUND_MS = 1_000.0
        const val ROOM = 250L * 1_048_576
    }
}
