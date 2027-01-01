package com.aurix.studio.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aurix.studio.R
import com.aurix.studio.data.local.VideoPlaces
import com.aurix.studio.data.video.BecauseWatched
import com.aurix.studio.data.video.OnlineVideo
import com.aurix.studio.data.video.VideoFeed
import com.aurix.studio.data.video.VideoKind
import com.aurix.studio.data.video.VideoRules
import com.aurix.studio.tr
import com.aurix.studio.ui.components.Artwork
import com.aurix.studio.ui.components.AurixChip
import com.aurix.studio.ui.components.ErrorState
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
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive

/** What the page of YouTube's videos shows. */
internal data class OnlineState(
    val feed: VideoFeed = VideoFeed(),
    /** In the search field. */
    val text: String = "",
    /** The field is being typed in: what was searched for before, or what YouTube suggests, lies under it. */
    val typing: Boolean = false,
    val searches: List<String> = emptyList(),
    val suggestions: List<String> = emptyList(),
    /** Begun and not finished, the last one first. */
    val begun: List<Pair<OnlineVideo, Float>> = emptyList(),
    /** What's like the one watched last. */
    val because: BecauseWatched? = null,
)

internal class OnlineActions(
    val type: (String) -> Unit = {},
    val typing: (Boolean) -> Unit = {},
    val search: (String) -> Unit = {},
    val forget: (String) -> Unit = {},
    val kind: (VideoKind) -> Unit = {},
    val play: (OnlineVideo, List<OnlineVideo>) -> Unit = { _, _ -> },
    val drop: (OnlineVideo) -> Unit = {},
    val more: () -> Unit = {},
    val again: () -> Unit = {},
)

/** The video left on, as its place remembers it. */
internal fun begunOnline(places: List<VideoPlaces.Place>): List<Pair<OnlineVideo, Float>> = places.mapNotNull { p ->
    val id = OnlineVideo.idOf(p.key) ?: return@mapNotNull null
    if (p.positionMs <= 0) null else OnlineVideo(id, p.title.orEmpty(), p.channel.orEmpty(), p.picture, p.durationMs / 1000) to p.share
}.take(12)

/** YouTube on the video side: all of it, not only its music. What it opens on is of the languages the app suggests; search is everything. */
@Composable
internal fun OnlineVideosScreen(bottomPadding: Dp, onMusic: () -> Unit, sides: @Composable () -> Unit) {
    val c = LocalContainer.current
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val online = c.onlineVideos
    val feed by online.feed.collectAsState()
    val searches by online.searches.collectAsState()
    val places by c.phoneVideos.places.places.collectAsState()
    var text by rememberSaveable { mutableStateOf(feed.query.orEmpty()) }
    var typing by remember { mutableStateOf(false) }
    val suggestions by produceState(emptyList<String>(), text, typing) {
        if (!typing || text.isBlank()) { value = emptyList(); return@produceState }
        delay(250)
        val found = online.suggestions(text.trim()).take(8)
        currentCoroutineContext().ensureActive()
        value = found
    }
    LaunchedEffect(Unit) { online.open() }
    val because by online.because.collectAsState()
    val watched by c.phoneVideos.places.watched.collectAsState()
    // After the page's own videos, so as not to hold them up.
    LaunchedEffect(watched, feed.videos != null) { if (feed.videos != null) online.becauseOf(watched.mapNotNull { p -> OnlineVideo.idOf(p.key)?.let { it to p.title.orEmpty() } }) }
    fun search(q: String) { text = q; focus.clearFocus(); online.search(q) }
    BackHandler(typing || feed.query != null) { if (typing) { focus.clearFocus(); text = feed.query.orEmpty() } else { text = ""; online.endSearch() } }
    OnlineVideosContent(
        OnlineState(feed, text, typing, searches, suggestions, remember(places) { begunOnline(places) }, because),
        OnlineActions(
            type = { text = it; if (it.isEmpty() && !typing) online.endSearch() }, typing = { typing = it }, search = ::search, forget = online::forget,
            kind = { text = ""; online.kind(it) },
            play = { v, list ->
                // Only one of the two is heard: the music steps back before the video starts.
                if (c.player.isPlaying.value) c.player.togglePlay()
                VideoPlayerActivity.play(context, v, list)
            },
            drop = { c.phoneVideos.places.forget(it.address) }, more = online::more, again = online::again,
        ),
        bottomPadding, onMusic, sides,
    )
}

@Composable
internal fun OnlineVideosContent(s: OnlineState, act: OnlineActions, bottomPadding: Dp, onMusic: () -> Unit, sides: @Composable () -> Unit) {
    val f = s.feed
    val across = (LocalConfiguration.current.screenWidthDp / 420).coerceIn(1, 3)
    val list = rememberLazyListState()
    LaunchedEffect(f.kind, f.query) { list.scrollToItem(0) }
    SubPage(
        tr(R.string.video), bottomPadding, Modifier.testTag("videoHome"), state = list, horizontalPadding = 16.dp, spacing = 12.dp, showBack = false,
        actions = { RoundAction(AurixIcons.Song, tr(R.string.mode_to_music), onClick = onMusic) },
    ) {
        if (f.query == null && !s.typing) item(key = "sides") { sides() }
        item(key = "search") {
            SearchField(s.text, tr(R.string.ov_search), act.type, Modifier.onFocusChanged { act.typing(it.hasFocus) }.testTag("onlineSearch")) { if (s.text.isNotBlank()) act.search(s.text) }
        }
        if (s.typing) {
            val before = s.text.isBlank()
            if (before && s.searches.isNotEmpty()) item(key = "before") { Text(tr(R.string.recent_searches), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface) }
            items(if (before) s.searches else s.suggestions, key = { "q:$it" }) { q -> Suggestion(q, { act.search(q) }, if (before) ({ act.forget(q) }) else null) }
            return@SubPage
        }
        if (f.query == null) {
            item(key = "kinds") {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VideoKind.entries.forEach { k -> AurixChip(f.kind == k, { act.kind(k) }, kindName(k), Modifier.testTag("videoKind:" + k.name)) }
                }
            }
            if (f.kind == VideoKind.ALL && s.begun.isNotEmpty()) item(key = "begun") { Begun(s.begun, act) }
        }
        val videos = f.videos
        when {
            f.failed -> item(key = "failed") { ErrorState(tr(R.string.ov_failed)) { act.again() } }
            videos == null -> item(key = "loading") { LoadingState() }
            videos.isEmpty() -> item(key = "none") {
                Column(Modifier.fillMaxWidth().padding(vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(AurixIcons.Video, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(tr(R.string.ov_none), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                }
            }
            else -> {
                val rows = videos.chunked(across)
                // Under the first rows: it comes in later, and pushes nothing under a finger away.
                val lead = if (f.kind == VideoKind.ALL && f.query == null && s.because != null) minOf(2, rows.size) else rows.size
                val cards: @Composable (List<OnlineVideo>) -> Unit = { row ->
                    Row(Modifier.padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        row.forEach { v -> OnlineCard(v, Modifier.weight(1f)) { act.play(v, videos) } }
                        repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                items(rows.take(lead), key = { "v:" + it.first().id }) { cards(it) }
                if (lead < rows.size || rows.size == lead && f.kind == VideoKind.ALL && f.query == null) s.because?.let { b -> item(key = "because") { Because(b, act) } }
                items(rows.drop(lead), key = { "v:" + it.first().id }) { cards(it) }
                if (!f.ended) item(key = "more") {
                    if (f.stuck) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { AurixChip(false, act.more, tr(R.string.try_again)) }
                    else { LaunchedEffect(videos.size) { act.more() }; LoadingState() }
                }
            }
        }
    }
}

@Composable
private fun kindName(k: VideoKind): String = tr(
    when (k) {
        VideoKind.ALL -> R.string.all; VideoKind.NEWS -> R.string.ov_news; VideoKind.COMEDY -> R.string.ov_comedy; VideoKind.MOVIES -> R.string.ov_movies
        VideoKind.CRICKET -> R.string.ov_cricket; VideoKind.DEVOTIONAL -> R.string.ov_devotional; VideoKind.COOKING -> R.string.ov_cooking; VideoKind.TECH -> R.string.ov_tech
        VideoKind.LEARNING -> R.string.ov_learning; VideoKind.GAMING -> R.string.ov_gaming; VideoKind.MUSIC -> R.string.mode_music; VideoKind.LIVE -> R.string.live
    },
)

@Composable
private fun Suggestion(q: String, onClick: () -> Unit, onForget: (() -> Unit)?) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(LocalUi.current.key).clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(if (onForget != null) AurixIcons.History else AurixIcons.Search, null, Modifier.size(20.dp), tint = scheme.onSurfaceVariant)
        Text(q, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (onForget != null) Box(Modifier.size(48.dp).clip(LocalUi.current.key).clickable(role = Role.Button, onClick = onForget), contentAlignment = Alignment.Center) {
            Icon(AurixIcons.Close, "${tr(R.string.remove)}: $q", Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
        }
    }
}

/** The videos begun and not finished, on a studio panel: a tap goes on with one, its cross takes it off. */
@Composable
private fun Begun(all: List<Pair<OnlineVideo, Float>>, act: OnlineActions) {
    val ui = LocalUi.current
    Column(Modifier.fillMaxWidth().clip(ui.card).background(Studio.PANEL).padding(vertical = 14.dp).testTag("onlineBegun"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(tr(R.string.pv_continue), Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.labelLarge, color = Studio.lamp(MaterialTheme.colorScheme.primary))
        LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(all, key = { it.first.id }) { (v, share) ->
                Column(Modifier.width(188.dp).clip(ui.tile).clickable(role = Role.Button) { act.play(v, all.map { it.first }) }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(ui.tile)) {
                        Artwork(v.picture, Modifier.fillMaxSize(), RoundedCornerShape(0.dp), size = 360, placeholderIcon = AurixIcons.Video)
                        Box(
                            Modifier.align(Alignment.TopEnd).size(48.dp).clickable(role = Role.Button) { act.drop(v) }, contentAlignment = Alignment.Center,
                        ) { Box(Modifier.size(28.dp).clip(ui.key).background(Studio.VINYL.copy(alpha = 0.82f)), contentAlignment = Alignment.Center) { Icon(AurixIcons.Close, "${tr(R.string.remove)}: ${v.title}", Modifier.size(16.dp), tint = Studio.INK) } }
                        Watched(share, Modifier.align(Alignment.BottomStart))
                    }
                    Text(v.title, style = MaterialTheme.typography.bodyMedium, color = Studio.INK, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** "Because you watched": the video's title over what's like it. */
@Composable
private fun Because(b: BecauseWatched, act: OnlineActions) {
    val ui = LocalUi.current
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag("onlineBecause"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.padding(horizontal = 4.dp)) {
            Text(tr(R.string.ov_because), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            Text(b.of, style = MaterialTheme.typography.titleLarge, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(b.videos, key = { it.id }) { v -> OnlineCard(v, Modifier.width(232.dp)) { act.play(v, b.videos) } }
        }
    }
}

/** A video, its picture from side to side. */
@Composable
private fun OnlineCard(v: OnlineVideo, modifier: Modifier, onClick: () -> Unit) {
    val ui = LocalUi.current
    val scheme = MaterialTheme.colorScheme
    val locale = LocalConfiguration.current.locales[0]
    Column(modifier.clip(ui.card).clickable(role = Role.Button, onClick = onClick).testTag("onlineVideo:" + v.id), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(ui.card)) {
            Artwork(v.picture, Modifier.fillMaxSize(), RoundedCornerShape(0.dp), size = 720, placeholderIcon = AurixIcons.Video)
            val badge = if (v.live) tr(R.string.live) else if (v.seconds > 0) formatTime(v.seconds * 1000) else null
            if (badge != null) Text(
                badge, Modifier.align(Alignment.BottomEnd).padding(8.dp).clip(ui.key).background(if (v.live) Studio.HOT else Studio.VINYL.copy(alpha = 0.82f)).padding(horizontal = 7.dp, vertical = 3.dp),
                style = MaterialTheme.typography.labelMedium, color = if (v.live) Studio.PANEL else Studio.INK,
            )
        }
        Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(v.title, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(v.channel.ifBlank { null }, if (v.views > 0) tr(R.string.ov_views, VideoRules.count(v.views, locale)) else null, v.age.ifBlank { null }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
