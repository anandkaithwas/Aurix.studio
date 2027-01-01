package com.aurix.studio.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aurix.studio.R
import com.aurix.studio.data.innertube.SearchFilter
import com.aurix.studio.data.model.SongItem
import com.aurix.studio.tr
import com.aurix.studio.ui.Load
import com.aurix.studio.ui.components.AurixChip
import com.aurix.studio.ui.components.Artwork
import com.aurix.studio.ui.components.ErrorState
import com.aurix.studio.ui.components.LoadingState
import com.aurix.studio.ui.components.SubPage
import com.aurix.studio.ui.rememberLoad
import com.aurix.studio.ui.theme.LocalContainer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The kinds of videos the YouTube page opens on: a search each, on YouTube Music's video results. */
private val YOUTUBE_KINDS = listOf(
    Triple("trending", R.string.yt_search_trending, SearchFilter.VIDEOS),
    Triple("new", R.string.yt_search_new, SearchFilter.VIDEOS),
    Triple("live", R.string.yt_search_live, SearchFilter.LIVE),
    Triple("official", R.string.yt_search_official, SearchFilter.VIDEOS),
)

/**
 * The YouTube page (Home's YouTube tile): music videos in a two-column feed, like YouTube's own home.
 * A tap plays the song with its video where there is one. [onMusic]: it's the home of the app's video side
 * ([com.aurix.studio.ui.Routes.VIDEO_HOME]), whose key goes back to the music, under the keys between its [sides].
 */
@Composable
fun YouTubeScreen(bottomPadding: Dp, onMusic: (() -> Unit)? = null, sides: (@Composable () -> Unit)? = null) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    var kind by remember { mutableStateOf(YOUTUBE_KINDS.first()) }
    val labelRes = mapOf("trending" to R.string.yt_trending, "new" to R.string.yt_new, "live" to R.string.yt_live, "official" to R.string.videos)
    fun play(song: SongItem) {
        c.player.playTappedSingle(song.song)
        scope.launch {
            delay(350)
            if (!c.player.videoMode.value && !c.player.videoLoading.value && c.player.videoFailedFor.value != song.song.id) c.player.setVideoMode(true)
        }
    }
    val videos = rememberLoad("youtube:" + kind.first) {
        c.languages.videos(tr(kind.second), kind.third)
    }
    SubPage(
        tr(if (onMusic != null) R.string.video else R.string.youtube), bottomPadding, Modifier.testTag(if (onMusic != null) "videoHome" else "youTubeScreen"),
        horizontalPadding = 16.dp, spacing = 12.dp, showBack = onMusic == null,
        actions = { if (onMusic != null) com.aurix.studio.ui.components.RoundAction(com.aurix.studio.ui.theme.AurixIcons.Song, tr(R.string.mode_to_music), onClick = onMusic) },
    ) {
        if (sides != null) item(key = "sides") { sides() }
        item(key = "kinds") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                YOUTUBE_KINDS.forEach { k ->
                    AurixChip(kind == k, { kind = k }, tr(labelRes.getValue(k.first)))
                }
            }
        }
        when (val s = videos.state) {
            Load.Loading -> item(key = "loading") { LoadingState() }
            is Load.Err -> item(key = "err") { ErrorState(s.message) { videos.reload(false) } }
            is Load.Ok -> {
                val songs = s.value
                if (songs.isEmpty()) item(key = "none") {
                    Text(tr(R.string.videos_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    // Two columns of 16:9 video cards, as on YouTube's home.
                    items(songs.chunked(2)) { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { item ->
                                val song = item.song
                                Column(
                                    Modifier.weight(1f)
                                        .clickable(role = Role.Button, onClickLabel = song.title) { play(item) }
                                        .testTag("ytVideo:" + song.id),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Artwork(song.thumbnail, Modifier.fillMaxWidth().aspectRatio(16f / 9f), size = 320, placeholderIcon = com.aurix.studio.ui.theme.AurixIcons.Video)
                                    Text(song.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        listOfNotNull(song.artistText.takeIf { it.isNotBlank() }, song.durationSec.takeIf { it > 0 }?.let { "%d:%02d".format(it / 60, it % 60) }).joinToString(" · "),
                                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}
