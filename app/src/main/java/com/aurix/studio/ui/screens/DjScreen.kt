package com.aurix.studio.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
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
import com.aurix.studio.ui.LocalNavigator
import com.aurix.studio.ui.Routes
import com.aurix.studio.ui.components.Artwork
import com.aurix.studio.ui.components.AurixButton
import com.aurix.studio.ui.components.AurixChip
import com.aurix.studio.ui.components.AurixOutlinedButton
import com.aurix.studio.ui.components.AurixProgressBar
import com.aurix.studio.ui.components.SubPage
import com.aurix.studio.ui.player.rememberPositionState
import com.aurix.studio.ui.player.rememberVisualizer
import com.aurix.studio.ui.theme.LocalContainer
import com.aurix.studio.ui.theme.LocalUi
import com.aurix.studio.ui.theme.AurixIcons
import com.aurix.studio.ui.theme.Studio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** The fewest songs a DJ set can be made of. */
private const val MIN_SET = 2

/** How many liked songs a first set is made of. */
private const val STARTERS = 50
/** How many songs of its own a mood brings into a set that's playing. */
private const val MOOD_SONGS = 12

/** Where starting a set has got to: the songs may have to be looked up first. */
enum class DjStart { IDLE, FINDING, FAILED }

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
    /** Songs a first set can be made of while nothing's queued: your own mix, what you've liked, or what you've played. */
    val starters: List<Song> = emptyList(),
    /** What [starters] are, as the listener knows them ("Liked songs"). */
    val startersFrom: String = "",
    val start: DjStart = DjStart.IDLE,
    /** The song on the deck that isn't playing: the next one, or the one a blend is leaving or reaching. */
    val onOtherDeck: Song? = upcoming.firstOrNull()?.song,
    /** Whether the left deck is the one playing. */
    val leftPlays: Boolean = true,
    /** Tempos and keys read so far, by song. */
    val readings: Map<String, DjReading> = emptyMap(),
    /** Keys and tempos are read over mobile data too. */
    val mobileData: Boolean = true,
    /** Who holds the decks: the DJ personality steering the set. */
    val personality: com.aurix.studio.playback.DjPersonality = com.aurix.studio.playback.DjPersonality.SMOOTH,
    /** How many of the next songs are split into their layers and ready for the decks (null: none asked for). */
    val decks: com.aurix.studio.playback.stem.DeckProgress? = null,
    /** The desk under the console: the decks' lanes, and the blend, the pads and the set by hand. */
    val desk: DjDeskState? = null,
    /** How the listener laid the page out. */
    val setup: com.aurix.studio.data.DjSetup = com.aurix.studio.data.DjSetup(),
    /** The set being played, for its report so far. */
    val set: com.aurix.studio.data.DjSet? = null,
) {
    /** Nothing on the decks: the console offers to start instead of its transport. */
    val idle: Boolean get() = current == null
}

/** What can be done on the AI DJ page. */
class DjScreenActions(
    val setOn: (Boolean) -> Unit = {},
    val setFlow: (DjFlow) -> Unit = {},
    val newSet: () -> Unit = {},
    /** Starts the AI DJ: with the queue there is, with the starters, or with songs looked up for it. */
    val start: () -> Unit = {},
    /** Keys and tempos may be read over mobile data too, or on Wi-Fi only. */
    val setMobileData: (Boolean) -> Unit = {},
    val previous: () -> Unit = {},
    val togglePlay: () -> Unit = {},
    val next: () -> Unit = {},
    val mashup: () -> Unit = {},
    val setPersonality: (com.aurix.studio.playback.DjPersonality) -> Unit = {},
    val desk: DjDeskActions = DjDeskActions(),
    val stems: () -> Unit = {},
    val reports: () -> Unit = {},
    val arrange: () -> Unit = {},
)

/** The AI DJ's own page: its console ([DjConsole]), what DJ mode is doing, and the whole set to come. */
@Composable
fun DjScreen(bottomPadding: Dp) {
    val c = LocalContainer.current
    val player = c.player
    val nav = LocalNavigator.current
    val settings by c.settings.flow.collectAsState()
    val on by c.dj.on.collectAsState()
    val progress by c.dj.progress.collectAsState()
    val decks by c.dj.decks.collectAsState()
    // Another console each time the page is opened, and each time the app is.
    val opens by c.opens.count.collectAsState()
    val setup by c.djSetup.flow.collectAsState()
    val set by c.djLog.live.collectAsState()
    // Unless the listener picked one to stay.
    val look = remember(opens, setup.theme) { DjTheme.of(setup.theme)?.look ?: DjConsoleLook.next(c.app) }
    val queue by player.queue.collectAsState()
    val current by player.currentSong.collectAsState()
    val playing by player.isPlaying.collectAsState()
    val upNext by player.upNext.collectAsState()
    val mixes by c.forYou.mixes.collectAsState()
    val liked by c.library.likedShown.collectAsState()
    val recent by c.library.recent.collectAsState()
    // Another mood than the usual one starts with songs of its own, looked up as it's picked; until they're in (or
    // offline) Start goes with what's on the phone, as always.
    val online by c.network.online.collectAsState()
    val mood = settings.djPersonality
    val moodSet by produceState<FirstSet?>(null, mood, current == null, online) {
        value = null
        if (mood != com.aurix.studio.playback.DjPersonality.SMOOTH && current == null && online) {
            val songs = runCatching { c.languages.moodSet(mood) }.getOrElse { if (it is CancellationException) throw it else emptyList() }
            if (songs.size >= MIN_SET) value = FirstSet(mood.label, null, songs.take(STARTERS))
        }
    }
    val usual = remember(mixes, liked, recent.size >= MIN_SET) { firstSet(mixes.orEmpty(), liked, recent) }
    val first = moodSet ?: usual
    var start by remember { mutableStateOf(DjStart.IDLE) }
    val scope = rememberCoroutineScope()
    val moodJob = remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val begin: () -> Unit = {
        when {
            queue.size >= MIN_SET -> { player.setDjMode(true); if (!playing) player.togglePlay() }
            // One song on its own: it goes on, and the set follows it.
            current != null && first != null -> { player.addToQueue(first.songs.filter { it.id != current?.id }, null); player.setDjMode(true); if (!playing) player.togglePlay() }
            first != null -> player.playDjSet(first.songs, QueueSource(QueueKind.PLAYLIST, first.title, originId = first.id))
            start != DjStart.FINDING -> {
                start = DjStart.FINDING
                scope.launch {
                    // Nothing played or liked yet: the four languages' own songs. Off the phone's network this comes back empty.
                    val found = runCatching { c.languages.firstSet() }.getOrElse { if (it is CancellationException) throw it else emptyList() }.take(STARTERS)
                    start = if (found.size >= MIN_SET) DjStart.IDLE else DjStart.FAILED
                    if (found.size >= MIN_SET) player.playDjSet(found, QueueSource(QueueKind.PLAYLIST, tr(R.string.dj_screen_title)))
                }
            }
        }
    }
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
            ids.associateWith { id -> DjReading(c.mixTempo.djBpm(id)?.roundToInt(), c.mixTempo.key(id)?.takeIf { it.sure }?.camelot, energyOf(c, id)) }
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
        layers = {
            val heard = c.mixState.layers
            val b = blend.value
            // The ending song's come first: on whichever deck it lies.
            val endingLeft = if (b == null) leftPlays else (player.currentSong.value?.id == b.fromId) == leftPlays
            if (heard == null || endingLeft) heard else heard.copyOfRange(4, 8) + heard.copyOfRange(0, 4)
        },
        placeMs = { player.position },
    )
    val (desk, deskActions) = rememberDesk(c, current, other, revision, mood, settings.djFlow, first?.songs.orEmpty(), onFailed = { start = DjStart.FAILED })
    // A connected keyboard's shortcuts, while this page is what's in front.
    val does by androidx.compose.runtime.rememberUpdatedState(deskActions.run)
    androidx.compose.runtime.DisposableEffect(hidden) {
        if (!hidden) c.djSetup.onAction = { does(it) }
        onDispose { c.djSetup.onAction = null }
    }
    DjScreenContent(
        DjScreenState(on, progress, settings.djFlow, queue.size, current, playing, upcoming, first?.songs.orEmpty(), first?.title.orEmpty(), start, other, leftPlays, readings, settings.djOnCellular, settings.djPersonality, decks, desk, setup, set),
        DjScreenActions(
            desk = deskActions,
            // Its switch starts it too: there's no other "on" with nothing queued.
            setOn = { if (it && queue.size < MIN_SET) begin() else player.setDjMode(it) },
            setFlow = { c.settings.setDjFlow(it) },
            newSet = { c.dj.newSet() },
            start = begin,
            setMobileData = { c.settings.setDjOnCellular(it) },
            previous = { player.previous() },
            togglePlay = { player.togglePlay() },
            next = { player.next() },
            mashup = { nav.go(Routes.MASHUP) },
            stems = { nav.go(Routes.STEMS) },
            reports = { nav.go(Routes.DJ_REPORTS) },
            arrange = { nav.go(Routes.DJ_SETUP) },
            setPersonality = { p ->
                c.settings.setDjPersonality(p)
                // Its own songs next, while a set plays.
                moodJob.value?.cancel()
                if (on && current != null) moodJob.value = c.scope.launch {
                    val songs = runCatching { c.languages.moodSet(p) }.getOrElse { if (it is CancellationException) throw it else emptyList() }
                    if (c.dj.on.value && c.settings.current.djPersonality == p) player.playDjMood(songs.take(MOOD_SONGS))
                }
            },
        ),
        bottomPadding,
        // Among the tabs it is a page of its own, with nowhere to go back to.
        showBack = com.aurix.studio.data.prefs.NavTab.DJ !in settings.navTabs,
        live = live,
        look = look,
    )
}

/** The songs of a first set, and what they're called. */
internal class FirstSet(val title: String, val id: String?, val songs: List<Song>)

/** A first set from what's on the phone: one of your own mixes, what you've liked, or what you've played. Null: nothing yet. */
internal fun firstSet(mixes: List<com.aurix.studio.data.foryou.Mix>, liked: List<Song>, recent: List<Song>): FirstSet? {
    mixes.firstOrNull { it.songs.size >= MIN_SET }?.let { return FirstSet(it.title, it.id, it.songs) }
    fun of(title: String, songs: List<Song>) = songs.filter { !it.isLive && !it.isEpisode }.distinctBy { it.id }
        .takeIf { it.size >= MIN_SET }?.let { FirstSet(title, null, it.shuffled().take(STARTERS)) }
    return of(tr(R.string.liked_songs), liked) ?: of(tr(R.string.recently_played), recent)
}

@Composable
internal fun DjScreenContent(s: DjScreenState, act: DjScreenActions, bottomPadding: Dp, showBack: Boolean = true, live: DjLive = DjLive(), look: DjConsoleLook = remember { DjConsoleLook.any() }) {
    val ui = LocalUi.current
    SubPage(
        tr(R.string.dj_screen_title), bottomPadding, Modifier.testTag("aiDjScreen"),
        horizontalPadding = PAGE_MARGIN, spacing = ui.gap(12.dp), showBack = showBack,
        // Started by its one key; this is how it's stopped, so it's here only while it's on.
        actions = { if (s.on) OnAirSwitch(true, enabled = true, onChange = act.setOn) },
    ) {
        item(key = "console") {
            // From one side of the screen to the other, past the page's own margins.
            DjConsole(s, act, live, Modifier.bleed(PAGE_MARGIN), look)
        }
        val panels = s.setup.layout.panels.distinct()
        // Why it couldn't start is said, with or without the panel it's usually said in.
        if (com.aurix.studio.data.DjPanel.MOODS !in panels && s.start == DjStart.FAILED) item(key = "failed") { Quiet(tr(R.string.dj_start_failed), Modifier.testTag("aiDjFailed").padding(horizontal = 8.dp)) }
        var i = 0
        var desks = 0
        while (i < panels.size) {
            val p = panels[i]
            if (p in DESK) {
                // What lies next to each other lies on one desk.
                val run = panels.drop(i).takeWhile { it in DESK }
                i += run.size
                val parts = deskParts(s, run)
                val firstDesk = desks++ == 0
                s.desk?.let { d -> if (parts.isNotEmpty()) item(key = "desk" + run.first().name) { DjDesk(s, d, act.desk, live, look, Modifier.bleed(PAGE_MARGIN), parts, says = firstDesk) } }
                continue
            }
            i++
            when (p) {
                com.aurix.studio.data.DjPanel.REPORT -> s.set?.takeIf { it.blends.isNotEmpty() }?.let { set -> item(key = "report") { LiveReport(set, Modifier.bleed(PAGE_MARGIN), act.reports) } }
                com.aurix.studio.data.DjPanel.MOODS -> item(key = "set") { SetControls(s, act, Modifier.padding(horizontal = 8.dp)) }
                com.aurix.studio.data.DjPanel.NEXT -> {
                    item(key = "make") { MakeKeys(act, Modifier.padding(horizontal = 8.dp)) }
                    if (!s.idle) item(key = "next") { Heading(tr(R.string.up_next)) }
                    if (s.idle) Unit else if (s.upcoming.isEmpty()) item(key = "end") { Quiet(tr(R.string.dj_screen_no_up_next), Modifier.padding(horizontal = 8.dp)) }
                    // Keyed by the queue's own ids: the same song can be in the queue twice.
                    else items(s.upcoming, key = { "song:" + it.uid }) { SongLine(it.song, s.readings[it.song.id]) }
                }
                else -> Unit
            }
        }
        // Always there: it's the way to the page that puts a panel back.
        if (com.aurix.studio.data.DjPanel.NEXT !in panels) item(key = "make") { MakeKeys(act, Modifier.padding(horizontal = 8.dp)) }
    }
}

private val PAGE_MARGIN = 12.dp

/** What DJ mode is doing, and what can be asked of it while it's on. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun SetControls(s: DjScreenState, act: DjScreenActions, modifier: Modifier) {
    val ui = LocalUi.current
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ui.gap(10.dp))) {
        Text(
            tr(if (s.on) R.string.dj_screen_active else if (s.idle) R.string.dj_start_title else R.string.dj_screen_inactive),
            style = MaterialTheme.typography.titleMedium,
        )
        if (s.start == DjStart.FAILED) Text(
            tr(R.string.dj_start_failed), Modifier.testTag("aiDjFailed").semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error,
        ) else if (!s.on) Quiet(tr(R.string.dj_start_info))
        // Something is playing without it: the same key, under the console, whose transport is in use.
        if (!s.on && !s.idle) AurixButton(onClick = act.start, Modifier.testTag("aiDjStart")) { Label(AurixIcons.Play, tr(R.string.dj_start)) }
        if (s.on) {
            if (s.progress != null && s.progress.all > 0) Text(DjStatus.of(s.progress), Modifier.testTag("aiDjStatus"), style = MaterialTheme.typography.bodyMedium)
            if (s.progress != null && s.progress.looked < s.progress.all) AurixProgressBar({ (s.progress.looked.toFloat() / s.progress.all).coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
            if (s.decks != null) Quiet(
                if (s.decks.ready == 0) tr(R.string.dj_decks_working) else tr(R.string.dj_decks_ready, s.decks.ready, s.decks.of), Modifier.testTag("aiDjDecks"),
            )
            s.decks?.next?.takeIf { it.fromId == s.current?.id && it.toId == s.upcoming.firstOrNull()?.song?.id }?.let { Text(blendText(it), Modifier.testTag("aiDjPlan"), style = MaterialTheme.typography.bodyMedium) }
            if (s.upcoming.size >= MIN_SET) AurixOutlinedButton(onClick = act.newSet) { Label(AurixIcons.Shuffle, tr(R.string.dj_screen_new_set)) }
        }
        // Who holds the decks: picked here, steering the set's choices and its blends' lengths. All of them in view.
        androidx.compose.foundation.layout.FlowRow(
            Modifier.testTag("aiDjPersonalities"),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            com.aurix.studio.playback.DjPersonality.entries.forEach { p ->
                AurixChip(s.personality == p, { act.setPersonality(p) }, p.label, Modifier.testTag("aiDjPersonality:" + p.name))
            }
        }
        ReadOver(s.mobileData, act.setMobileData)
    }
}

/** What the next blend will be, as it lies ready on the decks. */
private fun blendText(p: com.aurix.studio.playback.stem.BlendPlan): String = when {
    p.beats == null -> tr(R.string.dj_plan_clean)
    p.inKey == true -> tr(R.string.dj_plan_in_key, p.beats)
    else -> tr(R.string.dj_plan_drums, p.beats)
}

/** What songs may be fetched over to read their keys and tempos: the one choice, for the AI DJ and Mashup alike. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun ReadOver(mobileData: Boolean, set: (Boolean) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr(R.string.dj_data_title), style = MaterialTheme.typography.titleSmall)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AurixChip(mobileData, { set(true) }, tr(R.string.dj_data_any), Modifier.testTag("aiDjAnyData"))
            AurixChip(!mobileData, { set(false) }, tr(R.string.dj_data_wifi), Modifier.testTag("aiDjWifiOnly"))
        }
        Quiet(tr(R.string.dj_data_info))
    }
}

/** What the AI DJ makes to keep: a mashup. */
@Composable
private fun MakeKeys(act: DjScreenActions, modifier: Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        MakeKey(AurixIcons.Blend, tr(R.string.mashup_title), tr(R.string.mashup_info), "aiDjMashup", act.mashup)
        MakeKey(AurixIcons.Mic, tr(R.string.stems_title), tr(R.string.stems_info), "aiDjStems", act.stems)
        MakeKey(AurixIcons.Stats, tr(R.string.report_title), tr(R.string.report_info), "aiDjReports", act.reports)
        MakeKey(AurixIcons.Customize, tr(R.string.setup_title), tr(R.string.setup_info), "aiDjSetup", act.arrange)
    }
}

@Composable
private fun MakeKey(icon: ImageVector, title: String, info: String, tag: String, onClick: () -> Unit) {
    val lamp = Studio.lamp(MaterialTheme.colorScheme.primary)
    Row(
        Modifier.fillMaxWidth().clip(LocalUi.current.card).background(Studio.PANEL).border(1.dp, Studio.EDGE, LocalUi.current.card)
            .clickable(role = Role.Button, onClick = onClick).testTag(tag).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, Modifier.size(26.dp), tint = lamp)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Studio.INK)
            Text(info, style = MaterialTheme.typography.bodySmall, color = Studio.QUIET)
        }
        Icon(AurixIcons.ChevronRight, null, Modifier.size(22.dp), tint = Studio.QUIET)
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
        Artwork(LocalContainer.current.covers.art(song), Modifier.size(35.dp), shape = LocalUi.current.songArt)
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
