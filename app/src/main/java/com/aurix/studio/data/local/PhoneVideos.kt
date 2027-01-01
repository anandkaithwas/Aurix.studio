package com.aurix.studio.data.local

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import com.aurix.studio.data.video.OnlineVideo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A video file on the phone, as Android's own list of them has it. */
data class PhoneVideo(
    val id: Long,
    val fileName: String,
    /** Where it is, storage and all: the same for every video of one folder. */
    val folder: String,
    val durationMs: Long,
    val size: Long,
    val width: Int,
    val height: Int,
    /** Seconds. */
    val addedAt: Long,
    /** Where it is, for one opened by hand (it's in no list of Android's) and for one of YouTube's ([OnlineVideo.address]). */
    val address: String? = null,
    /** One of YouTube's: by whom, its picture, and whether it's on air. */
    val channel: String = "",
    val picture: String? = null,
    val live: Boolean = false,
) {
    val uri: Uri get() = address?.let(Uri::parse) ?: ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
    /** Its id where it's one of YouTube's, not a file. */
    val online: String? get() = OnlineVideo.idOf(address)
    val title: String get() = if (online != null) fileName else fileName.substringBeforeLast('.', fileName).ifBlank { fileName }
    /** What its place is kept under: Android gives a deleted file's number to another one some day. */
    val key: String get() = address ?: "$id:$size"
    /** "1080p", by its shorter side; null where Android doesn't know. */
    val quality: String? get() = minOf(width, height).takeIf { it > 0 }?.let { "${it}p" }

    companion object {
        fun opened(uri: Uri, name: String) = PhoneVideo(-1, name, "", 0, 0, 0, 0, 0, uri.toString())

        /** One of YouTube's, for the same player. Its number is its id's, apart from Android's own (which go up from 0). */
        fun of(v: OnlineVideo) = PhoneVideo(-2L - (v.id.hashCode().toLong() and 0xffffffffL), v.title, "", v.seconds * 1000, 0, 0, 0, v.at, v.address, v.channel, v.picture, v.live)
    }
}

/** One folder with videos in it. */
data class VideoFolder(val path: String, val videos: List<PhoneVideo>) {
    val name: String get() = path.substringAfter(':').trimEnd('/').substringAfterLast('/').ifBlank { "/" }
    val size: Long get() = videos.sumOf { it.size }
}

/** The orders a list of videos can be in. */
enum class VideoSort { NEWEST, NAME, LENGTH, SIZE }

/** What may be seen of the phone's videos: all, only those the listener chose (Android 14 on), or none. */
enum class VideoAccess { ALL, SOME, NONE }

/** The lists of [PhoneVideos], worked out from its videos. */
object VideoLists {
    /** The folders, the one with the newest video first. */
    fun folders(videos: List<PhoneVideo>): List<VideoFolder> =
        videos.groupBy { it.folder }.map { (path, inIt) -> VideoFolder(path, inIt) }.sortedByDescending { f -> f.videos.maxOf { it.addedAt } }

    fun sorted(videos: List<PhoneVideo>, by: VideoSort): List<PhoneVideo> = when (by) {
        VideoSort.NEWEST -> videos.sortedByDescending { it.addedAt }
        VideoSort.NAME -> videos.sortedWith { a, b -> byName(a.title, b.title) }
        VideoSort.LENGTH -> videos.sortedByDescending { it.durationMs }
        VideoSort.SIZE -> videos.sortedByDescending { it.size }
    }

    /** Names as people count: "Part 2" comes before "Part 10". */
    fun byName(a: String, b: String): Int {
        val x = PIECES.findAll(a.lowercase()).map { it.value }.toList()
        val y = PIECES.findAll(b.lowercase()).map { it.value }.toList()
        for (i in 0 until minOf(x.size, y.size)) {
            val n = x[i].toBigIntegerOrNull(); val m = y[i].toBigIntegerOrNull()
            val c = if (n != null && m != null) n.compareTo(m) else x[i].compareTo(y[i])
            if (c != 0) return c
        }
        return x.size - y.size
    }

    /** Every word typed has to be in the name or the folder's. */
    fun matching(videos: List<PhoneVideo>, query: String): List<PhoneVideo> {
        val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return if (words.isEmpty()) videos else videos.filter { v -> "${v.title} ${v.folder}".lowercase().let { hay -> words.all { it in hay } } }
    }

    private val PIECES = Regex("\\d+|\\D+")
}

/** A subtitle file lying beside a video. [label]: what its name adds to the video's ("hi" in Film.hi.srt). */
data class SubtitleFile(val uri: Uri, val name: String, val label: String?)

/** Which files are a video's subtitles, by name. */
object SubtitleFiles {
    /** The kinds the player reads, by the name's ending. */
    fun mimeOf(name: String): String? = when (name.substringAfterLast('.', "").lowercase()) {
        "srt" -> "application/x-subrip"
        "vtt" -> "text/vtt"
        "ass", "ssa" -> "text/x-ssa"
        "ttml", "dfxp" -> "application/ttml+xml"
        else -> null
    }

    /** Whether [name] is [video]'s (Film.mp4: Film.srt, Film.hi.srt), and what it adds to the name; null when it isn't. */
    fun labelFor(video: String, name: String): String? {
        if (mimeOf(name) == null) return null
        val film = video.substringBeforeLast('.').lowercase()
        val own = name.substringBeforeLast('.').lowercase()
        return when { own == film -> ""; own.startsWith("$film.") || own.startsWith("${film}_") || own.startsWith("$film-") -> own.drop(film.length + 1); else -> null }
    }
}

/**
 * The phone's own videos, from Android's list of them: nothing is looked up online, and the files are never changed.
 * Read the first time the video side asks for them, and again when they change.
 */
class PhoneVideos(private val context: Context, private val scope: CoroutineScope) {
    private val _videos = MutableStateFlow<List<PhoneVideo>?>(null)
    /** Every video, newest first; null until they've been read. */
    val videos: StateFlow<List<PhoneVideo>?> = _videos
    private val scanning = Mutex()
    private var pending: Job? = null
    private var watching = false

    /** What the player goes through with Previous and Next: the list the video was picked from. */
    var playlist: List<PhoneVideo> = emptyList()

    val places = VideoPlaces(context)

    private fun has(p: String) = context.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    fun access(): VideoAccess = when {
        Build.VERSION.SDK_INT < 33 -> if (has(Manifest.permission.READ_EXTERNAL_STORAGE)) VideoAccess.ALL else VideoAccess.NONE
        has(Manifest.permission.READ_MEDIA_VIDEO) -> VideoAccess.ALL
        Build.VERSION.SDK_INT >= 34 && has(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> VideoAccess.SOME
        else -> VideoAccess.NONE
    }

    /** What to ask Android for. */
    fun permissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= 34 -> arrayOf(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_VIDEO)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    /** Reads them now, and from now on whenever one comes or goes. */
    fun start() {
        scope.launch { scan() }
        if (watching) return
        watching = true
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                // A file being copied says so many times over.
                pending?.cancel()
                pending = scope.launch { delay(2_000); scan() }
            }
        }
        runCatching { context.contentResolver.registerContentObserver(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, observer) }
    }

    suspend fun scan() = scanning.withLock {
        if (access() == VideoAccess.NONE) { _videos.value = null; return@withLock }
        withContext(Dispatchers.IO) { runCatching { read() }.onFailure { Log.w("AurixVideos", "couldn't read the videos: $it") }.getOrNull() }.let { _videos.value = it ?: _videos.value ?: emptyList() }
    }

    @Suppress("DEPRECATION")
    private fun read(): List<PhoneVideo> {
        val scoped = Build.VERSION.SDK_INT >= 29
        val columns = listOfNotNull(
            MediaStore.Video.Media._ID, MediaStore.Video.Media.DISPLAY_NAME, MediaStore.Video.Media.DURATION, MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.WIDTH, MediaStore.Video.Media.HEIGHT, MediaStore.Video.Media.DATE_ADDED,
            if (scoped) MediaStore.Video.Media.RELATIVE_PATH else MediaStore.Video.Media.DATA,
            if (scoped) MediaStore.Video.Media.VOLUME_NAME else null,
        ).toTypedArray()
        val out = ArrayList<PhoneVideo>()
        context.contentResolver.query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, columns, null, null, "${MediaStore.Video.Media.DATE_ADDED} DESC")?.use { c ->
            while (c.moveToNext()) {
                val path = c.getString(7).orEmpty()
                val size = c.getLong(3)
                if (size <= 0) continue
                out += PhoneVideo(
                    c.getLong(0), c.getString(1) ?: path.substringAfterLast('/'),
                    if (scoped) "${c.getString(8).orEmpty()}:$path" else path.substringBeforeLast('/'),
                    c.getLong(2), size, c.getInt(4), c.getInt(5), c.getLong(6),
                )
            }
        }
        return out
    }

    /** The subtitle files lying beside [video], as far as Android lets other apps' files be seen (the player can open one by hand too). */
    suspend fun subtitles(video: PhoneVideo): List<SubtitleFile> = withContext(Dispatchers.IO) {
        fun of(uri: Uri, name: String) = SubtitleFiles.labelFor(video.fileName, name)?.let { SubtitleFile(uri, name, it.ifBlank { null }) }
        runCatching {
            if (Build.VERSION.SDK_INT < 29) java.io.File(video.folder).listFiles().orEmpty().mapNotNull { of(Uri.fromFile(it), it.name) }
            else {
                val all = MediaStore.Files.getContentUri(video.folder.substringBefore(':').ifBlank { "external" })
                val out = ArrayList<SubtitleFile>()
                context.contentResolver.query(
                    all, arrayOf(MediaStore.Files.FileColumns._ID, MediaStore.Files.FileColumns.DISPLAY_NAME),
                    "${MediaStore.Files.FileColumns.RELATIVE_PATH} = ?", arrayOf(video.folder.substringAfter(':')), null,
                )?.use { c -> while (c.moveToNext()) of(ContentUris.withAppendedId(all, c.getLong(0)), c.getString(1).orEmpty())?.let { out += it } }
                out
            }
        }.getOrElse { emptyList() }.sortedBy { it.name }
    }
}
