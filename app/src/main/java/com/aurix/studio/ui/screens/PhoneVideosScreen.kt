package com.aurix.studio.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.util.LruCache
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aurix.studio.R
import com.aurix.studio.data.AppCaches
import com.aurix.studio.data.local.PhoneVideo
import com.aurix.studio.data.local.VideoAccess
import com.aurix.studio.data.local.VideoFolder
import com.aurix.studio.data.local.VideoLists
import com.aurix.studio.data.local.VideoPlaces
import com.aurix.studio.data.local.VideoSort
import com.aurix.studio.tr
import com.aurix.studio.ui.components.AurixChip
import com.aurix.studio.ui.components.LoadingState
import com.aurix.studio.ui.components.RoundAction
import com.aurix.studio.ui.components.SearchField
import com.aurix.studio.ui.components.SubPage
import com.aurix.studio.ui.player.formatTime
import com.aurix.studio.ui.theme.AurixIcons
import com.aurix.studio.ui.theme.LocalContainer
import com.aurix.studio.ui.theme.LocalUi
import com.aurix.studio.ui.theme.Studio
import com.aurix.studio.ui.video.VideoPlayerActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The home of the app's video side: the phone's own videos and YouTube's, a key each. It opens on the one last looked at. */
@Composable
fun VideoHome(bottomPadding: Dp, onMusic: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("video_home", Context.MODE_PRIVATE) }
    var youtube by rememberSaveable { mutableStateOf(prefs.getBoolean("youtube", false)) }
    val sides: @Composable () -> Unit = { VideoSides(youtube) { youtube = it; prefs.edit().putBoolean("youtube", it).apply() } }
    if (youtube) OnlineVideosScreen(bottomPadding, onMusic, sides) else PhoneVideosScreen(bottomPadding, onMusic, sides)
}

/** "On this phone" and "YouTube", as a two-way switch on a studio panel. */
@Composable
internal fun VideoSides(youtube: Boolean, set: (Boolean) -> Unit) {
    val ui = LocalUi.current
    val lamp = Studio.lamp(MaterialTheme.colorScheme.primary)
    Row(Modifier.fillMaxWidth().clip(ui.tile).background(Studio.PANEL).padding(5.dp).height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        listOf(Triple(false, R.string.pv_on_phone, AurixIcons.Phone), Triple(true, R.string.youtube, AurixIcons.Globe)).forEach { (side, label, icon) ->
            val on = youtube == side
            val ink = if (on) Studio.inkOn(lamp) else Studio.INK
            Row(
                Modifier.weight(1f).heightIn(min = 48.dp).fillMaxHeight().clip(ui.key).background(if (on) lamp else Studio.KEY).selectable(on, role = Role.Tab) { set(side) }
                    .testTag(if (side) "videoSide:youtube" else "videoSide:phone").padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
            ) {
                // Large letters need the picture's room: a word is never cut in two.
                if (androidx.compose.ui.platform.LocalDensity.current.fontScale < 1.3f) Icon(icon, null, Modifier.size(20.dp), tint = ink)
                Text(tr(label), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** What the page of the phone's videos shows. */
internal data class PhoneVideosState(
    val access: VideoAccess = VideoAccess.ALL,
    /** Null: still being read. */
    val videos: List<PhoneVideo>? = null,
    val places: List<VideoPlaces.Place> = emptyList(),
    /** The folder open ("" is all of them); null: the folders. */
    val folder: String? = null,
    val query: String = "",
    val sort: VideoSort = VideoSort.NEWEST,
)

internal class PhoneVideosActions(
    val allow: () -> Unit = {},
    /** A file picked by hand. */
    val openFile: () -> Unit = {},
    val open: (String?) -> Unit = {},
    val search: (String) -> Unit = {},
    val sort: (VideoSort) -> Unit = {},
    val play: (PhoneVideo, List<PhoneVideo>) -> Unit = { _, _ -> },
)

@Composable
private fun PhoneVideosScreen(bottomPadding: Dp, onMusic: () -> Unit, sides: @Composable () -> Unit) {
    val c = LocalContainer.current
    val context = LocalContext.current
    val videos by c.phoneVideos.videos.collectAsState()
    val places by c.phoneVideos.places.places.collectAsState()
    var access by remember { mutableStateOf(c.phoneVideos.access()) }
    /** Counts what may have changed what's allowed: Android 14 lets other videos be picked without [access] changing. */
    var asked by remember { mutableStateOf(0) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { given ->
        access = c.phoneVideos.access(); asked++
        // Turned down for good, Android no longer shows its question: its settings are the way then.
        val activity = context as? android.app.Activity
        if (access == VideoAccess.NONE && activity != null && given.keys.none { activity.shouldShowRequestPermissionRationale(it) }) runCatching {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { if (c.player.isPlaying.value) c.player.togglePlay(); VideoPlayerActivity.open(context, uri) }
    }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) access = c.phoneVideos.access() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(access, asked) { if (access != VideoAccess.NONE) c.phoneVideos.start() }
    var folder by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(VideoSort.NEWEST) }
    BackHandler(folder != null || query.isNotEmpty()) { if (query.isNotEmpty()) query = "" else folder = null }
    PhoneVideosContent(
        PhoneVideosState(access, videos, places, folder, query, sort),
        PhoneVideosActions({ ask.launch(c.phoneVideos.permissions()) }, { runCatching { pick.launch(arrayOf("*/*")) } }, { folder = it }, { query = it }, { sort = it }) { v, list ->
            // Only one of the two is heard: the music steps back before the film starts.
            if (c.player.isPlaying.value) c.player.togglePlay()
            VideoPlayerActivity.play(context, v, list)
        },
        bottomPadding, onMusic, sides,
    )
}

@Composable
internal fun PhoneVideosContent(s: PhoneVideosState, act: PhoneVideosActions, bottomPadding: Dp, onMusic: () -> Unit, sides: @Composable () -> Unit) {
    val all = s.videos
    val places = remember(s.places) { s.places.associateBy { it.key } }
    val inFolder = remember(all, s.folder) { if (s.folder.isNullOrEmpty()) all.orEmpty() else all.orEmpty().filter { it.folder == s.folder } }
    val listed = remember(inFolder, s.query, s.sort) { VideoLists.sorted(VideoLists.matching(inFolder, s.query), s.sort) }
    val folders = remember(all) { VideoLists.folders(all.orEmpty()) }
    val begun = remember(all, s.places) { all?.associateBy { it.key }?.let { by -> s.places.firstNotNullOfOrNull { p -> if (p.positionMs > 0) by[p.key]?.let { it to p } else null } } }
    val inside = s.folder != null
    val across = (LocalConfiguration.current.screenWidthDp / 420).coerceIn(1, 3)
    val states = rememberLazyListState()
    LaunchedEffect(s.folder) { states.scrollToItem(0) }
    SubPage(
        if (!inside) tr(R.string.video) else if (s.folder.isEmpty()) tr(R.string.pv_all) else VideoFolder(s.folder, emptyList()).name,
        bottomPadding, Modifier.testTag("videoHome"), state = states, horizontalPadding = 16.dp, spacing = 12.dp, showBack = false,
        actions = {
            if (inside) RoundAction(AurixIcons.ArrowBack, tr(R.string.back), Modifier.testTag("videoFolderBack")) { act.open(null) }
            else {
                RoundAction(AurixIcons.Folder, tr(R.string.pv_open_file), Modifier.testTag("videoOpenFile"), onClick = act.openFile)
                Spacer(Modifier.width(8.dp))
                RoundAction(AurixIcons.Song, tr(R.string.mode_to_music), onClick = onMusic)
            }
        },
    ) {
        if (!inside) item(key = "sides") { sides() }
        when {
            s.access == VideoAccess.NONE -> item(key = "allow") { AllowVideos(act.allow) }
            all == null -> item(key = "loading") { LoadingState() }
            else -> {
                if (s.access == VideoAccess.SOME && !inside) item(key = "some") { OnlySome(act.allow) }
                if (all.isEmpty()) item(key = "none") { Nothing(tr(R.string.pv_none)) }
                else {
                    if (!inside && s.query.isBlank() && begun != null) item(key = "continue") { ContinueDeck(begun.first, begun.second) { act.play(begun.first, VideoLists.sorted(all.filter { it.folder == begun.first.folder }, VideoSort.NAME)) } }
                    item(key = "search") { SearchField(s.query, tr(R.string.pv_search), act.search, Modifier.testTag("videoSearch")) }
                    if (!inside && s.query.isBlank()) folderRows(folders, all, across, act.open)
                    else {
                        item(key = "sort") { SortKeys(s.sort, act.sort) }
                        if (listed.isEmpty()) item(key = "noMatch") { Nothing(tr(R.string.pv_none_found, s.query.trim())) }
                        items(listed.chunked(across), key = { "v:" + it.first().id }) { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                row.forEach { v -> VideoRow(v, places[v.key], Modifier.weight(1f)) { act.play(v, listed) } }
                                repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.folderRows(folders: List<VideoFolder>, all: List<PhoneVideo>, across: Int, open: (String) -> Unit) {
    val rows = (if (folders.size > 1) listOf(null) else emptyList<VideoFolder?>()) + folders
    items(rows.chunked(across), key = { "f:" + (it.first()?.path ?: "") }) { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            row.forEach { f ->
                if (f == null) FolderRow(tr(R.string.pv_all), all, Modifier.weight(1f).testTag("videoFolder:all")) { open("") }
                else FolderRow(f.name, f.videos, Modifier.weight(1f).testTag("videoFolder:" + f.name)) { open(f.path) }
            }
            repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** A folder as a sleeve: its newest picture, its name, and how many videos are in it. */
@Composable
private fun FolderRow(name: String, videos: List<PhoneVideo>, modifier: Modifier, onClick: () -> Unit) {
    val ui = LocalUi.current
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier.clip(ui.tile).background(scheme.surfaceContainerHigh).clickable(role = Role.Button, onClick = onClick).heightIn(min = 72.dp).padding(end = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        VideoPicture(remember(videos) { videos.maxBy { it.addedAt } }, Modifier.width(104.dp).height(72.dp))
        Column(Modifier.weight(1f).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(name, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(remember(videos) { AppCaches.size(videos.sumOf { it.size }) }, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Icon(AurixIcons.Video, tr(R.string.video), Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
            Text("${videos.size}", style = MaterialTheme.typography.labelLarge, color = scheme.onSurface)
        }
    }
}

@Composable
private fun VideoRow(v: PhoneVideo, place: VideoPlaces.Place?, modifier: Modifier, onClick: () -> Unit) {
    val ui = LocalUi.current
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier.clip(ui.tile).clickable(role = Role.Button, onClick = onClick).testTag("phoneVideo:" + v.id),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.width(144.dp).aspectRatio(16f / 9f).clip(ui.tile)) {
            VideoPicture(v, Modifier.fillMaxSize())
            if (v.durationMs > 0) Text(
                formatTime(v.durationMs), Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(ui.key).background(Studio.VINYL.copy(alpha = 0.82f)).padding(horizontal = 6.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall, color = Studio.INK,
            )
            if (place != null && place.positionMs > 0) Watched(place.share, Modifier.align(Alignment.BottomStart))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(v.title, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(v.quality, AppCaches.size(v.size)).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
    }
}

/** How much of it has been watched: a lit line along the picture's foot. */
@Composable
internal fun Watched(share: Float, modifier: Modifier) {
    val lamp = Studio.lamp(MaterialTheme.colorScheme.primary)
    Box(modifier.fillMaxWidth().height(4.dp).background(Studio.VINYL.copy(alpha = 0.7f))) { Box(Modifier.fillMaxWidth(share).height(4.dp).background(lamp)) }
}

/** The video left last, on a deck of its own: one tap goes on with it. */
@Composable
private fun ContinueDeck(v: PhoneVideo, place: VideoPlaces.Place, onClick: () -> Unit) {
    val ui = LocalUi.current
    val lamp = Studio.lamp(MaterialTheme.colorScheme.primary)
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    @Composable fun words(modifier: Modifier) = Row(modifier.padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(tr(R.string.pv_continue), style = MaterialTheme.typography.labelLarge, color = lamp)
            Text(v.title, style = MaterialTheme.typography.titleMedium, color = Studio.INK, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${formatTime(place.positionMs)} / ${formatTime(place.durationMs)}", style = MaterialTheme.typography.bodySmall, color = Studio.QUIET)
        }
        Box(Modifier.size(56.dp).clip(ui.key).background(lamp), contentAlignment = Alignment.Center) { Icon(AurixIcons.Play, null, Modifier.size(26.dp), tint = Studio.inkOn(lamp)) }
    }
    val deck = Modifier.fillMaxWidth().clip(ui.card).background(Studio.PANEL).clickable(role = Role.Button, onClick = onClick).testTag("videoContinue")
    if (wide) Row(deck, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(256.dp).aspectRatio(16f / 9f)) { VideoPicture(v, Modifier.fillMaxSize()); Watched(place.share, Modifier.align(Alignment.BottomStart)) }
        words(Modifier.weight(1f))
    } else Column(deck) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f)) { VideoPicture(v, Modifier.fillMaxSize()); Watched(place.share, Modifier.align(Alignment.BottomStart)) }
        words(Modifier.fillMaxWidth())
    }
}

@Composable
private fun SortKeys(sort: VideoSort, set: (VideoSort) -> Unit) = Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    VideoSort.entries.forEach {
        AurixChip(sort == it, { set(it) }, tr(when (it) { VideoSort.NEWEST -> R.string.newest; VideoSort.NAME -> R.string.name; VideoSort.LENGTH -> R.string.length; VideoSort.SIZE -> R.string.file_size }), Modifier.testTag("videoSort:" + it.name))
    }
}

@Composable
private fun AllowVideos(allow: () -> Unit) = Column(
    Modifier.fillMaxWidth().clip(LocalUi.current.card).background(Studio.PANEL).padding(20.dp).testTag("videoAllow"), verticalArrangement = Arrangement.spacedBy(10.dp),
) {
    Icon(AurixIcons.FolderFilled, null, Modifier.size(34.dp), tint = Studio.lamp(MaterialTheme.colorScheme.primary))
    Text(tr(R.string.pv_allow_title), style = MaterialTheme.typography.titleLarge, color = Studio.INK)
    Text(tr(R.string.pv_allow_info), style = MaterialTheme.typography.bodyMedium, color = Studio.QUIET)
    StudioKey(tr(R.string.lock_screen_allow), lit = true, allow)
}

@Composable
private fun OnlySome(more: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(LocalUi.current.tile).background(Studio.PANEL).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp).testTag("videoSome"),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    Text(tr(R.string.pv_some_only), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Studio.INK)
    StudioKey(tr(R.string.pv_pick_more), lit = false, more)
}

@Composable
private fun StudioKey(label: String, lit: Boolean, onClick: () -> Unit) {
    val lamp = Studio.lamp(MaterialTheme.colorScheme.primary)
    Box(
        Modifier.heightIn(min = 48.dp).clip(LocalUi.current.key).background(if (lit) lamp else Studio.KEY_LIT).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 18.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = MaterialTheme.typography.labelLarge, color = if (lit) Studio.inkOn(lamp) else Studio.INK) }
}

@Composable
private fun Nothing(text: String) = Column(
    Modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
) {
    Icon(AurixIcons.Video, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
}

/** The videos' own pictures, made by Android and kept while the app runs (at most 24 MB of them). */
private object VideoPictures {
    private val kept = object : LruCache<String, Bitmap>(24 * 1024) { override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024 }
    /** Three at once: each one opens a file. */
    private val few = Dispatchers.IO.limitedParallelism(3)

    fun now(v: PhoneVideo): Bitmap? = kept.get(v.key)

    /** By the player's own engine, for the kinds Android can't open. */
    private fun ours(context: Context, v: PhoneVideo): Bitmap? = runCatching {
        context.contentResolver.openFileDescriptor(v.uri, "r")?.use { f -> com.aurix.studio.ui.video.engine.StillPicture.of(f.fd, v.fileName, 512) }
            ?.let { s -> Bitmap.createBitmap(s.width, s.height, Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(s.pixels) } }
    }.getOrNull()

    suspend fun of(context: Context, v: PhoneVideo): Bitmap? = now(v) ?: withContext(few) {
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) context.contentResolver.loadThumbnail(v.uri, Size(512, 288), null)
            else @Suppress("DEPRECATION") MediaStore.Video.Thumbnails.getThumbnail(context.contentResolver, v.id, MediaStore.Video.Thumbnails.MINI_KIND, null)
        }.getOrNull().let { it ?: ours(context, v) }?.also { kept.put(v.key, it) }
    }
}

@Composable
private fun VideoPicture(v: PhoneVideo, modifier: Modifier) {
    val context = LocalContext.current
    val picture by produceState(VideoPictures.now(v), v.key) { value = VideoPictures.of(context, v) }
    Box(modifier.background(Studio.WELL), contentAlignment = Alignment.Center) {
        picture?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } ?: Icon(AurixIcons.Video, null, Modifier.size(26.dp), tint = Studio.LED_OFF)
    }
}
