package com.aurix.studio.ui.screens

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil3.compose.AsyncImage
import com.aurix.studio.R
import com.aurix.studio.playback.mashup.Mashup
import com.aurix.studio.playback.mashup.VideoPace
import com.aurix.studio.playback.mashup.VideoState
import com.aurix.studio.playback.mashup.VideoWish
import com.aurix.studio.tr
import com.aurix.studio.ui.LocalNavigator
import com.aurix.studio.ui.Routes
import com.aurix.studio.ui.components.PrismButton
import com.aurix.studio.ui.components.PrismChip
import com.aurix.studio.ui.components.PrismOutlinedButton
import com.aurix.studio.ui.components.PrismProgressBar
import com.aurix.studio.ui.components.PrismSwitch
import com.aurix.studio.ui.components.PrismTextButton
import com.aurix.studio.ui.components.SubPage
import com.aurix.studio.ui.theme.LocalContainer
import com.aurix.studio.ui.theme.LocalUi
import com.aurix.studio.ui.theme.PrismIcons
import com.aurix.studio.ui.theme.Studio
import kotlinx.coroutines.launch
import java.io.File

/** The most clips and photos one video is made of. */
private const val MOST = 60

/** What the Video DJ page shows. */
data class VideoDjScreenState(
    /** The mashup the video is for, or null when none has been made yet. */
    val mashup: Mashup? = null,
    val others: List<Mashup> = emptyList(),
    val chosen: List<Uri> = emptyList(),
    val wish: VideoWish = VideoWish(),
    val state: VideoState = VideoState.Idle,
    /** The video made, and a number that changes with each one. */
    val video: Pair<File, Int>? = null,
)

class VideoDjScreenActions(
    val choose: (Mashup) -> Unit = {},
    val pick: () -> Unit = {},
    val remove: (Int) -> Unit = {},
    val setWish: (VideoWish) -> Unit = {},
    val make: () -> Unit = {},
    val stop: () -> Unit = {},
    val save: () -> Unit = {},
    val share: () -> Unit = {},
    val toMashups: () -> Unit = {},
)

/** Video DJ: clips and photos cut to a mashup's beat. [id] is the mashup to start with. */
@Composable
fun VideoDjScreen(id: String?, bottomPadding: Dp) {
    val c = LocalContainer.current
    val nav = LocalNavigator.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val made by c.mashups.made.collectAsState()
    val state by c.videoDj.state.collectAsState()
    val revision by c.videoDj.revision.collectAsState()
    var picked by rememberSaveable { mutableStateOf(id) }
    var chosen by rememberSaveable { mutableStateOf<List<Uri>>(emptyList()) }
    var wish by remember { mutableStateOf(VideoWish()) }
    val mashup = made.firstOrNull { it.id == picked } ?: made.firstOrNull()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MOST)) { uris -> if (uris.isNotEmpty()) chosen = (chosen + uris).distinct().take(MOST) }
    KeepAwake(state is VideoState.Working)
    val file = remember(mashup, revision) { mashup?.let(c.videoDj::fileOf)?.takeIf { it.isFile } }
    VideoDjScreenContent(
        VideoDjScreenState(mashup, made, chosen, wish, state, file?.let { it to revision }),
        VideoDjScreenActions(
            choose = { picked = it.id },
            pick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
            remove = { i -> chosen = chosen.filterIndexed { k, _ -> k != i } },
            setWish = { wish = it },
            make = { mashup?.let { c.videoDj.make(it, chosen, wish) } },
            stop = { c.videoDj.stop() },
            save = { if (mashup != null && file != null) scope.launch { saveMade(context, file, mashup.title, video = true) } },
            share = { if (mashup != null && file != null) shareMade(context, file, mashup.title, "video/mp4") },
            toMashups = { nav.go(Routes.MASHUP) },
        ),
        bottomPadding,
        onPlay = { if (c.player.isPlaying.value) c.player.togglePlay() },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VideoDjScreenContent(s: VideoDjScreenState, act: VideoDjScreenActions, bottomPadding: Dp, onPlay: () -> Unit = {}) {
    val ui = LocalUi.current
    val working = s.state as? VideoState.Working
    SubPage(tr(R.string.video_dj), bottomPadding, Modifier.testTag("videoDjScreen"), subtitle = tr(R.string.video_dj_info), horizontalPadding = 16.dp, spacing = ui.gap(14.dp)) {
        val m = s.mashup
        if (m == null) {
            item(key = "none") {
                Column(verticalArrangement = Arrangement.spacedBy(ui.gap(12.dp))) {
                    Text(tr(R.string.mashup_none), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    PrismButton(act.toMashups, Modifier.testTag("videoToMashups")) { Named(PrismIcons.Blend, tr(R.string.mashup_make)) }
                }
            }
            return@SubPage
        }
        item(key = "mashup") {
            Column(
                Modifier.fillMaxWidth().clip(ui.card).background(Studio.PANEL).border(1.dp, Studio.EDGE, ui.card).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(m.title, style = MaterialTheme.typography.titleMedium, color = Studio.INK)
                Weave(m, null) { }
            }
        }
        if (s.others.size > 1 && working == null) item(key = "others") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { itemsIndexed(s.others, key = { _, o -> o.id }) { _, o -> PrismChip(o.id == m.id, { act.choose(o) }, o.title) } }
        }
        s.video?.takeIf { working == null }?.let { (file, revision) ->
            item(key = "video") { Preview(file, revision, onPlay) }
            item(key = "keep") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (android.os.Build.VERSION.SDK_INT >= 29) PrismButton(act.save) { Named(PrismIcons.Download, tr(R.string.save)) }
                    PrismOutlinedButton(act.share) { Named(PrismIcons.Share, tr(R.string.share)) }
                }
            }
        }
        if (working != null) {
            item(key = "work") {
                Column(Modifier.testTag("videoWork"), verticalArrangement = Arrangement.spacedBy(ui.gap(10.dp))) {
                    Text(tr(R.string.video_making, (working.done * 100).toInt()), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleMedium)
                    PrismProgressBar({ working.done }, height = 6.dp)
                    Faint(tr(R.string.mashup_keep_open))
                    PrismTextButton(act.stop) { Text(tr(R.string.cancel)) }
                }
            }
            return@SubPage
        }
        item(key = "pictures") { Pictures(s.chosen, act) }
        item(key = "look") {
            Column(verticalArrangement = Arrangement.spacedBy(ui.gap(10.dp))) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrismChip(s.wish.tall, { act.setWish(s.wish.copy(tall = true)) }, tr(R.string.video_tall))
                    PrismChip(!s.wish.tall, { act.setWish(s.wish.copy(tall = false)) }, tr(R.string.video_wide))
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((p, words) in listOf(VideoPace.CALM to R.string.video_calm, VideoPace.STEADY to R.string.video_steady, VideoPace.FAST to R.string.video_fast))
                        PrismChip(s.wish.pace == p, { act.setWish(s.wish.copy(pace = p)) }, tr(words))
                }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(s.wish.titles, role = Role.Switch) { act.setWish(s.wish.copy(titles = it)) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tr(R.string.video_titles), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    PrismSwitch(s.wish.titles, null)
                }
            }
        }
        item(key = "make") {
            Column(verticalArrangement = Arrangement.spacedBy(ui.gap(10.dp))) {
                (s.state as? VideoState.Failed)?.takeIf { it.mashup == m.id }?.let {
                    Text(it.message, Modifier.testTag("videoFailed").semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                }
                PrismButton(act.make, Modifier.fillMaxWidth().testTag("videoMake"), enabled = s.chosen.isNotEmpty()) { Named(PrismIcons.Video, tr(R.string.video_make)) }
                Faint(tr(R.string.rights_note))
            }
        }
    }
}

/** What the video is cut from, in the order it's shown. */
@Composable
private fun Pictures(chosen: List<Uri>, act: VideoDjScreenActions) {
    val ui = LocalUi.current
    Column(verticalArrangement = Arrangement.spacedBy(ui.gap(10.dp))) {
        PrismOutlinedButton(act.pick, Modifier.fillMaxWidth().testTag("videoPick")) { Named(PrismIcons.Photo, tr(R.string.video_pick)) }
        if (chosen.isEmpty()) Faint(tr(R.string.video_choose_first))
        else LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(chosen, key = { _, u -> u.toString() }) { i, u ->
                Box(Modifier.size(width = 76.dp, height = 104.dp).clip(ui.key).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                    AsyncImage(u, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    Box(
                        Modifier.align(Alignment.TopEnd).size(48.dp).clickable(role = Role.Button) { act.remove(i) }.semantics { contentDescription = tr(R.string.remove) }.padding(start = 16.dp, bottom = 16.dp, top = 4.dp, end = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) { Icon(PrismIcons.Close, null, Modifier.clip(ui.key).background(Studio.PANEL).padding(4.dp).size(18.dp), tint = Studio.INK) }
                }
            }
        }
    }
}

@Composable
private fun Preview(file: File, revision: Int, onPlay: () -> Unit) {
    var shape by remember(revision) { mutableStateOf(9f / 16) }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        androidx.compose.runtime.key(file.path, revision) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setMediaController(MediaController(ctx).also { it.setAnchorView(this) })
                        setVideoPath(file.path)
                        setOnPreparedListener { p -> if (p.videoHeight > 0) shape = p.videoWidth.toFloat() / p.videoHeight; onPlay(); start() }
                        setOnErrorListener { _, _, _ -> true }
                    }
                },
                onRelease = { it.stopPlayback() },
                modifier = Modifier.heightIn(max = 440.dp).aspectRatio(shape, matchHeightConstraintsFirst = shape < 1f).clip(LocalUi.current.card),
            )
        }
    }
}
