package com.aurix.studio.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aurix.studio.R
import com.aurix.studio.data.ModelStore
import com.aurix.studio.data.model.Song
import com.aurix.studio.data.model.formatDuration
import com.aurix.studio.playback.mashup.SongStems
import com.aurix.studio.playback.mashup.Stem
import com.aurix.studio.playback.mashup.StemState
import com.aurix.studio.tr
import com.aurix.studio.ui.components.Artwork
import com.aurix.studio.ui.components.AurixButton
import com.aurix.studio.ui.components.AurixProgressBar
import com.aurix.studio.ui.components.AurixTextButton
import com.aurix.studio.ui.components.SubPage
import com.aurix.studio.ui.theme.AurixIcons
import com.aurix.studio.ui.theme.LocalContainer
import com.aurix.studio.ui.theme.LocalUi
import com.aurix.studio.ui.theme.Studio
import kotlinx.coroutines.launch

class StemScreenActions(
    val pick: () -> Unit = {}, val make: () -> Unit = {}, val stop: () -> Unit = {},
    val play: (SongStems, Stem) -> Unit = { _, _ -> }, val save: (SongStems, Stem) -> Unit = { _, _ -> }, val share: (SongStems, Stem) -> Unit = { _, _ -> }, val delete: (SongStems) -> Unit = {},
)

/** Stem Studio: a song's voice and its music, each as a file of its own. */
@Composable
fun StemScreen(bottomPadding: Dp) {
    val c = LocalContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by c.stemMaker.state.collectAsState()
    val made by c.stemMaker.made.collectAsState()
    val models by c.models.states.collectAsState()
    var song by remember { mutableStateOf<Song?>(null) }
    var picking by remember { mutableStateOf(false) }
    val needs = remember(models) { c.stemMaker.needs.takeIf { it.isNotEmpty() }?.let { ModelStore.Model.sizeText(*it.toTypedArray()) } }
    val sound = rememberMadeSound()
    KeepAwake(state is StemState.Working)
    fun name(s: SongStems, x: Stem) = "${s.song.title} (${stemName(x)})"
    StemScreenContent(song, state, made, needs, sound.playing, StemScreenActions(
        pick = { picking = true },
        make = { song?.let { sound.stop(); c.stemMaker.make(it) } },
        stop = { c.stemMaker.stop() },
        play = { s, x -> val id = s.id + x.name; if (c.player.isPlaying.value && sound.playing != id) c.player.togglePlay(); sound.toggle(id, c.stemMaker.fileOf(s, x)) },
        save = { s, x -> scope.launch { saveMade(context, c.stemMaker.fileOf(s, x), name(s, x)) } },
        share = { s, x -> shareMade(context, c.stemMaker.fileOf(s, x), name(s, x), "audio/mp4") },
        delete = { s -> sound.stop(); c.stemMaker.delete(s) },
    ), bottomPadding)
    if (picking) SongPickSheet(goesWith = null, taken = emptySet(), onPick = { song = it; picking = false }) { picking = false }
}

internal fun stemName(x: Stem) = tr(if (x == Stem.VOICE) R.string.voice_2 else R.string.instrumental)

@Composable
internal fun StemScreenContent(song: Song?, state: StemState, made: List<SongStems>, download: String?, playing: String?, act: StemScreenActions, bottomPadding: Dp) {
    val ui = LocalUi.current
    val lamps = songLamps(2)
    SubPage(tr(R.string.stems_title), bottomPadding, Modifier.testTag("stemScreen"), subtitle = tr(R.string.stems_info), horizontalPadding = 16.dp, spacing = ui.gap(14.dp)) {
        item(key = "song") {
            Row(
                Modifier.fillMaxWidth().testTag("stemPick").clip(ui.card).background(Studio.PANEL).border(1.dp, Studio.EDGE, ui.card).clickable(state !is StemState.Working, role = Role.Button, onClick = act.pick).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(Modifier.size(64.dp).clip(ui.key).background(Studio.WELL).border(2.dp, lamps[0], ui.key), contentAlignment = Alignment.Center) {
                    if (song != null) Artwork(LocalContainer.current.covers.art(song), Modifier.size(64.dp), shape = ui.key) else Icon(AurixIcons.Add, null, Modifier.size(26.dp), tint = lamps[0])
                }
                Column(Modifier.weight(1f)) {
                    Text(song?.title ?: tr(R.string.stems_pick), style = MaterialTheme.typography.titleMedium, color = Studio.INK, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (song != null) Text(song.artistText, style = MaterialTheme.typography.bodySmall, color = Studio.QUIET, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        item(key = "make") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (state is StemState.Working) {
                    Text(tr(state.stage.words), Modifier.testTag("stemWork").semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleMedium)
                    AurixProgressBar({ state.done }, Modifier.fillMaxWidth(), height = 6.dp)
                    AurixTextButton(act.stop, Modifier.testTag("stemStop")) { Text(tr(R.string.cancel)) }
                } else {
                    (state as? StemState.Failed)?.let { Text(it.message, Modifier.testTag("stemFailed").semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
                    AurixButton(act.make, Modifier.fillMaxWidth().testTag("stemMake"), enabled = song != null) { Named(AurixIcons.Mic, tr(R.string.stems_make)) }
                    download?.let { Faint(tr(R.string.mashup_download, it)) }
                }
                Faint(tr(R.string.mashup_keep_open))
            }
        }
        item(key = "line") { Text(tr(R.string.stems_yours), Modifier.padding(top = ui.gap(10.dp)), style = MaterialTheme.typography.titleLarge) }
        if (made.isEmpty()) item(key = "none") { Faint(tr(R.string.stems_none)) }
        items(made, key = { it.id }) { s -> StemCard(s, playing, lamps, act) }
        item(key = "rights") { Faint(tr(R.string.rights_note)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StemCard(s: SongStems, playing: String?, lamps: List<androidx.compose.ui.graphics.Color>, act: StemScreenActions) {
    val ui = LocalUi.current
    Column(Modifier.fillMaxWidth().testTag("stems:" + s.id).clip(ui.card).background(Studio.PANEL).border(1.dp, Studio.EDGE, ui.card).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column {
            Text(s.song.title, style = MaterialTheme.typography.titleMedium, color = Studio.INK, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${s.song.artist} · ${formatDuration(s.seconds.toInt())}", style = MaterialTheme.typography.bodySmall, color = Studio.QUIET, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        for ((i, x) in Stem.entries.withIndex()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val on = playing == s.id + x.name
            SmallKey(if (on) AurixIcons.Pause else AurixIcons.Play, tr(if (on) R.string.widget_pause else R.string.widget_play) + ": " + stemName(x), lamps[i], Modifier.testTag("stemPlay:" + x.name)) { act.play(s, x) }
            Text(stemName(x), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = Studio.INK)
            if (android.os.Build.VERSION.SDK_INT >= 29) SmallKey(AurixIcons.Download, tr(R.string.save) + ": " + stemName(x), null, Modifier.testTag("stemSave:" + x.name)) { act.save(s, x) }
            SmallKey(AurixIcons.Share, tr(R.string.share) + ": " + stemName(x), null, Modifier.testTag("stemShare:" + x.name)) { act.share(s, x) }
        }
        if (s.rough) Text(tr(R.string.mashup_rough), style = MaterialTheme.typography.bodySmall, color = Studio.QUIET)
        PanelKey(AurixIcons.Delete, tr(R.string.delete), Modifier.testTag("stemDelete")) { act.delete(s) }
    }
}

@Composable
private fun SmallKey(icon: androidx.compose.ui.graphics.vector.ImageVector, name: String, lamp: androidx.compose.ui.graphics.Color?, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.size(48.dp).clip(LocalUi.current.key).background(lamp ?: Studio.KEY).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = name }, contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(20.dp), tint = lamp?.let(Studio::inkOn) ?: Studio.INK)
    }
}
