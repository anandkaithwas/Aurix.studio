package com.aurix.studio.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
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
import com.aurix.studio.ui.components.PrismButton
import com.aurix.studio.ui.components.PrismOutlinedButton
import com.aurix.studio.ui.components.PrismProgressBar
import com.aurix.studio.ui.components.PrismTextButton
import com.aurix.studio.ui.components.SubPage
import com.aurix.studio.ui.player.rememberPositionState
import com.aurix.studio.ui.player.rememberVisualizer
import com.aurix.studio.ui.theme.LocalContainer
import com.aurix.studio.ui.theme.LocalUi
import com.aurix.studio.ui.theme.PrismIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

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
    /** The song on the deck that isn't playing: the next one, or the one a blend is leaving or reaching. */
    val onOtherDeck: Song? = upcoming.firstOrNull()?.song,
    /** Whether the left deck is the one playing. */
    val leftPlays: Boolean = true,
    /** Tempos and keys read so far, by song. */
    val readings: Map<String, DjReading> = emptyMap(),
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

/** The AI DJ's own page: its console ([DjConsole]), what DJ mode is doing, and the whole set to come. */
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
    // A blend's two songs, not its progress: that moves many times a second and is read where it's drawn.
    val blend = c.mixState.blend.collectAsState()
    val blended by remember { derivedStateOf { blend.value?.let { it.fromId to it.toId } } }
    val other = remember(current, upcoming, queue, blended) {
        otherDeck(current, upcoming.firstOrNull()?.song, blended?.first, blended?.second) { id -> queue.firstOrNull { it.song.id == id }?.song }
    }
    val sides = remember { DeckSides() }
    val leftPlays = remember(current?.id, other?.id) { sides.leftPlays(current?.id, other?.id) }
    val revision by c.dj.revision.collectAsState()
    val readings by produceState(emptyMap<String, DjReading>(), current?.id, upcoming, revision) {
        val ids = (listOfNotNull(current?.id, other?.id) + upcoming.map { it.song.id }).distinct()
        value = withContext(Dispatchers.IO) {
            ids.associateWith { id -> DjReading(c.mixTempo.djBpm(id)?.roundToInt(), c.mixTempo.key(id)?.takeIf { it.sure }?.camelot) }
        }
    }
    val position = rememberPositionState(fast = false)
    val shown = com.aurix.studio.ui.theme.LocalAppSettings.current
    val hidden = com.aurix.studio.ui.components.LocalHiddenByPlayer.current()
    val levels = rememberVisualizer(playing && !hidden && !shown.reduceMotion && !shown.performanceMode)
    val live = DjLive(
        levels = levels,
        share = { blend.value?.let { b -> when (player.currentSong.value?.id) { b.toId -> b.progress; b.fromId -> 1f - b.progress; else -> 1f } } ?: 1f },
        blending = blended != null,
        played = { position.value.toFloat() / player.shownDuration.coerceAtLeast(1) },
    )
    DjScreenContent(
        DjScreenState(on, progress, settings.djFlow, queue.size, current, playing, upcoming, starters, other, leftPlays, readings),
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
        live = live,
    )
}

@Composable
internal fun DjScreenContent(s: DjScreenState, act: DjScreenActions, bottomPadding: Dp, showBack: Boolean = true, live: DjLive = DjLive()) {
    val ui = LocalUi.current
    SubPage(
        tr(R.string.dj_screen_title), bottomPadding, Modifier.testTag("aiDjScreen"),
        horizontalPadding = 12.dp, spacing = ui.gap(12.dp), showBack = showBack,
        actions = { OnAirSwitch(s.on, enabled = s.on || s.canTurnOn, act.setOn) },
    ) {
        item(key = "console") {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) { DjConsole(s, act, live) }
        }
        item(key = "set") { SetControls(s, act, Modifier.padding(horizontal = 8.dp)) }
        item(key = "next") { Heading(tr(R.string.up_next)) }
        if (s.upcoming.isEmpty()) item(key = "end") { Quiet(tr(R.string.dj_screen_no_up_next), Modifier.padding(horizontal = 8.dp)) }
        // Keyed by the queue's own ids: the same song can be in the queue twice.
        else items(s.upcoming, key = { "song:" + it.uid }) { SongLine(it.song, s.readings[it.song.id]) }
        item(key = "footer") { Quiet(tr(R.string.dj_screen_footer), Modifier.padding(horizontal = 8.dp)) }
    }
}

/** What DJ mode is doing, and what can be asked of it while it's on. */
@Composable
private fun SetControls(s: DjScreenState, act: DjScreenActions, modifier: Modifier) {
    val ui = LocalUi.current
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ui.gap(10.dp))) {
        Text(tr(if (s.on) R.string.dj_screen_active else R.string.dj_screen_inactive), style = MaterialTheme.typography.titleMedium)
        Quiet(if (s.canTurnOn) tr(R.string.dj_screen_queue_ready, s.queueSize) else tr(R.string.a_dj_set_needs_more_than))
        if (s.canStart) PrismButton(onClick = act.start, Modifier.testTag("aiDjStart")) { Label(PrismIcons.Play, tr(R.string.dj_screen_new_set)) }
        if (s.on) {
            val (status, offerData) = DjStatus.of(s.progress)
            if (s.progress != null && s.progress.all > 0) Text(status, Modifier.testTag("aiDjStatus"), style = MaterialTheme.typography.bodyMedium)
            if (s.progress != null && s.progress.looked < s.progress.all) PrismProgressBar({ (s.progress.looked.toFloat() / s.progress.all).coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
            if (s.upcoming.size >= MIN_SET) PrismOutlinedButton(onClick = act.newSet) { Label(PrismIcons.Shuffle, tr(R.string.dj_screen_new_set)) }
            PrismTextButton(onClick = { act.rescan(offerData) }) {
                Label(PrismIcons.Refresh, tr(if (offerData) R.string.use_mobile_data else R.string.dj_screen_rescan))
            }
        }
        Quiet(tr(R.string.dj_screen_energy_info, DjFlow.STEADY.label, DjFlow.BUILD.label, DjFlow.WIND_DOWN.label))
    }
}

@Composable
private fun Label(icon: ImageVector, text: String) {
    Icon(icon, null, Modifier.size(18.dp))
    Spacer(Modifier.size(6.dp))
    Text(text)
}

@Composable
private fun Heading(text: String) = Text(text, Modifier.padding(start = 8.dp, end = 8.dp, top = LocalUi.current.gap(10.dp)), style = MaterialTheme.typography.titleLarge)

@Composable
private fun Quiet(text: String, modifier: Modifier = Modifier) = Text(text, modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** A song to come, with its tempo and key at the end once they're read. */
@Composable
private fun SongLine(song: Song, reading: DjReading?) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Artwork(LocalContainer.current.covers.art(song), Modifier.size(52.dp), shape = LocalUi.current.songArt)
        Column(Modifier.weight(1f)) {
            Text(song.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                song.artistText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (reading?.bpm != null || reading?.key != null) Column(horizontalAlignment = Alignment.End) {
            reading.bpm?.let { Text(tr(R.string.transition_bpm, it.toString()), style = MaterialTheme.typography.labelLarge, maxLines = 1) }
            reading.key?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
        }
    }
}
