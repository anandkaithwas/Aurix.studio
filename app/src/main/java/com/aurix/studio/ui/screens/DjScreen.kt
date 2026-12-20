package com.aurix.studio.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aurix.studio.R
import com.aurix.studio.data.model.Song
import com.aurix.studio.playback.DjFlow
import com.aurix.studio.playback.DjProgress
import com.aurix.studio.playback.DjStatus
import com.aurix.studio.playback.QueueEntry
import com.aurix.studio.playback.QueueKind
import com.aurix.studio.playback.QueueSource
import com.aurix.studio.tr
import com.aurix.studio.ui.components.Artwork
import com.aurix.studio.ui.components.ChoiceFlow
import com.aurix.studio.ui.components.PrismButton
import com.aurix.studio.ui.components.PrismOutlinedButton
import com.aurix.studio.ui.components.PrismSwitch
import com.aurix.studio.ui.components.PrismTextButton
import com.aurix.studio.ui.components.RoundAction
import com.aurix.studio.ui.components.SubPage
import com.aurix.studio.ui.theme.LocalContainer
import com.aurix.studio.ui.theme.LocalUi
import com.aurix.studio.ui.theme.PrismIcons

/** The fewest songs a DJ set can be made of. */
private const val MIN_SET = 2

/** How many liked songs a first set is made of. */
private const val STARTERS = 50

/** What the AI DJ page shows. */
data class DjScreenState(
    val on: Boolean = false,
    val progress: DjProgress? = null,
    val flow: DjFlow = DjFlow.STEADY,
    val queueSize: Int = 0,
    val current: Song? = null,
    val playing: Boolean = false,
    /** The songs still to come, in the order they'll play. */
    val upcoming: List<QueueEntry> = emptyList(),
    /** Songs a first set can be made of while nothing's queued: your own mix, or what you've liked. */
    val starters: List<Song> = emptyList(),
) {
    val canStart: Boolean get() = !canTurnOn && starters.size >= MIN_SET
    val canTurnOn: Boolean get() = queueSize >= MIN_SET
}

/** What can be done on the AI DJ page. */
class DjScreenActions(
    val setOn: (Boolean) -> Unit = {},
    val setFlow: (DjFlow) -> Unit = {},
    val newSet: () -> Unit = {},
    /** Queues the starters as a DJ set and plays it. */
    val start: () -> Unit = {},
    /** Looks at the songs again; true: mobile data may be used for it. */
    val rescan: (Boolean) -> Unit = {},
    val previous: () -> Unit = {},
    val togglePlay: () -> Unit = {},
    val next: () -> Unit = {},
)

/** The AI DJ's own page: DJ mode's switch and state, the set's energy, what's playing and the whole set to come. */
@Composable
fun DjScreen(bottomPadding: Dp) {
    val c = LocalContainer.current
    val player = c.player
    val settings by c.settings.flow.collectAsState()
    val on by c.dj.on.collectAsState()
    val progress by c.dj.progress.collectAsState()
    val queue by player.queue.collectAsState()
    val current by player.currentSong.collectAsState()
    val playing by player.isPlaying.collectAsState()
    val upNext by player.upNext.collectAsState()
    val mixes by c.forYou.mixes.collectAsState()
    val liked by c.library.likedShown.collectAsState()
    val mix = remember(mixes) { mixes.orEmpty().firstOrNull { it.songs.size >= MIN_SET } }
    val starters = remember(mix, liked) { mix?.songs ?: liked.shuffled().take(STARTERS) }
    val upcoming = remember(queue, upNext) { queue.associateBy { it.index }.let { byIndex -> upNext.mapNotNull(byIndex::get) } }
    DjScreenContent(
        DjScreenState(on, progress, settings.djFlow, queue.size, current, playing, upcoming, starters),
        DjScreenActions(
            setOn = player::setDjMode,
            setFlow = { c.settings.setDjFlow(it) },
            newSet = { c.dj.newSet() },
            start = { player.playDjSet(starters, QueueSource(QueueKind.PLAYLIST, mix?.title ?: tr(R.string.liked_songs), originId = mix?.id)) },
            rescan = { c.dj.rescan(allowData = it) },
            previous = { player.previous() },
            togglePlay = { player.togglePlay() },
            next = { player.next() },
        ),
        bottomPadding,
        // Among the tabs it is a page of its own, with nowhere to go back to.
        showBack = com.aurix.studio.data.prefs.NavTab.DJ !in settings.navTabs,
    )
}

@Composable
internal fun DjScreenContent(s: DjScreenState, act: DjScreenActions, bottomPadding: Dp, showBack: Boolean = true) {
    val ui = LocalUi.current
    SubPage(
        tr(R.string.dj_screen_title), bottomPadding, Modifier.testTag("aiDjScreen"),
        subtitle = tr(R.string.dj_screen_subtitle), horizontalPadding = 20.dp, spacing = ui.gap(14.dp), showBack = showBack,
    ) {
        item(key = "engine") { Engine(s, act) }
        item(key = "energy") {
            Column(verticalArrangement = Arrangement.spacedBy(ui.gap(10.dp))) {
                Heading(tr(R.string.dj_screen_energy_curve))
                ChoiceFlow(DjFlow.entries, { it == s.flow }, { it.label }, onSelect = act.setFlow)
                Quiet(tr(R.string.dj_screen_energy_info, DjFlow.STEADY.label, DjFlow.BUILD.label, DjFlow.WIND_DOWN.label))
            }
        }
        item(key = "now") {
            Column(verticalArrangement = Arrangement.spacedBy(ui.gap(10.dp))) {
                Heading(tr(R.string.widget_now_playing))
                if (s.current == null) Quiet(tr(R.string.widget_nothing)) else {
                    SongLine(s.current, 64.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        RoundAction(PrismIcons.Previous, tr(R.string.widget_previous), onClick = act.previous)
                        RoundAction(
                            if (s.playing) PrismIcons.Pause else PrismIcons.Play,
                            tr(if (s.playing) R.string.widget_pause else R.string.widget_play), onClick = act.togglePlay,
                        )
                        RoundAction(PrismIcons.Next, tr(R.string.widget_next), onClick = act.next)
                    }
                }
            }
        }
        item(key = "next") { Heading(tr(R.string.up_next)) }
        if (s.upcoming.isEmpty()) item(key = "end") { Quiet(tr(R.string.dj_screen_no_up_next)) }
        // Keyed by the queue's own ids: the same song can be in the queue twice.
        else items(s.upcoming, key = { "song:" + it.uid }) { SongLine(it.song, 48.dp) }
        item(key = "footer") { Quiet(tr(R.string.dj_screen_footer)) }
    }
}

/** DJ mode's switch, what it's doing, and what can be asked of it while it's on. */
@Composable
private fun Engine(s: DjScreenState, act: DjScreenActions) {
    val ui = LocalUi.current
    Card(Modifier.fillMaxWidth(), shape = ui.card, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(ui.gap(12.dp))) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(PrismIcons.Turntable, null, Modifier.size(30.dp), tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f)) {
                    Text(tr(R.string.dj_mode), style = MaterialTheme.typography.titleMedium)
                    Quiet(tr(if (s.on) R.string.dj_screen_active else R.string.dj_screen_inactive))
                }
                val name = tr(R.string.dj_mode)
                PrismSwitch(
                    checked = s.on, onCheckedChange = act.setOn, enabled = s.on || s.canTurnOn,
                    modifier = Modifier.testTag("aiDjToggle").semantics { contentDescription = name },
                )
            }
            Quiet(if (s.canTurnOn) tr(R.string.dj_screen_queue_ready, s.queueSize) else tr(R.string.a_dj_set_needs_more_than))
            if (s.canStart) PrismButton(onClick = act.start, Modifier.testTag("aiDjStart")) { Label(PrismIcons.Play, tr(R.string.dj_screen_new_set)) }
            if (s.on) {
                val (status, offerData) = DjStatus.of(s.progress)
                if (s.progress != null && s.progress.all > 0) Text(status, Modifier.testTag("aiDjStatus"), style = MaterialTheme.typography.bodyMedium)
                if (s.progress != null && s.progress.looked < s.progress.all) LinearProgressIndicator(
                    progress = { (s.progress.looked.toFloat() / s.progress.all).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(),
                )
                if (s.upcoming.size >= MIN_SET) PrismOutlinedButton(onClick = act.newSet) { Label(PrismIcons.Shuffle, tr(R.string.dj_screen_new_set)) }
                PrismTextButton(onClick = { act.rescan(offerData) }) {
                    Label(PrismIcons.Refresh, tr(if (offerData) R.string.use_mobile_data else R.string.dj_screen_rescan))
                }
            }
        }
    }
}

@Composable
private fun Label(icon: ImageVector, text: String) {
    Icon(icon, null, Modifier.size(18.dp))
    Spacer(Modifier.size(6.dp))
    Text(text)
}

@Composable
private fun Heading(text: String) = Text(text, Modifier.padding(top = LocalUi.current.gap(10.dp)), style = MaterialTheme.typography.titleLarge)

@Composable
private fun Quiet(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun SongLine(song: Song, cover: Dp) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Artwork(song.thumbnail, Modifier.size(cover), shape = LocalUi.current.songArt)
        Column(Modifier.weight(1f)) {
            Text(song.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                song.artistText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
