package com.aurix.studio.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.aurix.studio.R
import com.aurix.studio.data.foryou.Discover
import com.aurix.studio.data.model.BrowseItem
import com.aurix.studio.data.model.Song
import com.aurix.studio.data.prefs.HomeSectionConfig
import com.aurix.studio.data.prefs.HomeSections
import com.aurix.studio.playback.QueueKind
import com.aurix.studio.playback.QueueSource
import com.aurix.studio.tr
import com.aurix.studio.ui.LocalNavigator
import com.aurix.studio.ui.Routes
import com.aurix.studio.ui.components.SectionHeader
import com.aurix.studio.ui.theme.LocalContainer
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * New to you or Deep cuts on Home (1.8.2): the week's songs in the section's style, More for the mix's page. Made the first
 * time the section is seen each week, in the app's scope so leaving Home doesn't cut it short; until then, and with too
 * little to go on, the section stays away.
 */
@Composable
internal fun DiscoverMixSection(cfg: HomeSectionConfig, online: Boolean) {
    val c = LocalContainer.current
    val nav = LocalNavigator.current
    val id = if (cfg.key == HomeSections.NEW_TO_YOU) Discover.NEW else Discover.DEEP
    LaunchedEffect(id) { c.scope.launch { runCatching { c.discover.refresh(id) } } }
    val mixes by c.discover.mixes.collectAsState()
    val mix = mixes[id] ?: return
    // Offline, only what plays without a connection (new songs mostly don't).
    val songs = remember(mix, online) { if (online) mix.songs else mix.songs.filter { c.availableOffline(it.id) } }
    SongSection(
        cfg, cfg.titled(), mix.subtitle, songs,
        // A mix's queue: its skips and listens teach recommendations, as a Daily Mix's do.
        play = { list, i -> c.player.playTapped(list, i, QueueSource(QueueKind.PLAYLIST, mix.title, originId = mix.id)) },
        onMore = { nav.go(Routes.mix(mix.id)) },
    )
}

/** What was played a year ago today (1.8.2). With nothing played that day, there's no section at all. */
@Composable
internal fun OnThisDaySection(cfg: HomeSectionConfig, online: Boolean) {
    val c = LocalContainer.current
    val today = LocalDate.now()
    LaunchedEffect(today) { c.scope.launch { runCatching { c.discover.loadOnThisDay(today) } } }
    c.discover.onThisDayChanged.collectAsState().value
    val shown = c.discover.onThisDaySongs(today).filter { online || c.availableOffline(it.id) }
    if (shown.isEmpty()) return
    val day = remember(today) { today.minusYears(1).format(com.aurix.studio.localDates("yMMMd")) }
    SongSection(cfg, cfg.titled(), tr(R.string.on_this_day_line, day), shown)
}

/**
 * "Because you played": new songs from around one the listener played, a shelf each, the song over its shelf. Made in the
 * app's scope when the section is seen, so leaving Home doesn't cut it short. [refreshes]: Home was made anew.
 */
@Composable
internal fun BecauseSection(cfg: HomeSectionConfig, online: Boolean, refreshes: Int, fits: (Song) -> Boolean) {
    val c = LocalContainer.current
    val nav = LocalNavigator.current
    LaunchedEffect(refreshes, online) { c.scope.launch { runCatching { c.because.refresh() } } }
    val shelves by c.because.shelves.collectAsState()
    shelves.forEach { mix ->
        SongSection(
            cfg, mix.title, cfg.titled(), mix.songs.filter(fits),
            play = { list, i -> c.player.playTapped(list, i, QueueSource(QueueKind.PLAYLIST, mix.title, originId = mix.id)) },
            onMore = { nav.go(Routes.mix(mix.id)) },
        )
    }
}

/** YouTube's playlists of the artists the listener plays; one opens as any playlist does, and plays as songs. */
@Composable
internal fun PlaylistsForYouSection(cfg: HomeSectionConfig, refreshes: Int, pick: LanguagePick?, open: (BrowseItem) -> Unit) {
    val c = LocalContainer.current
    LaunchedEffect(refreshes) { c.scope.launch { runCatching { c.because.refreshPlaylists() } } }
    val lists by c.because.playlists.collectAsState()
    val shown = remember(lists, pick) { if (pick == null) lists else lists.filter(pick::takes) }
    if (shown.isEmpty()) return
    SectionHeader(cfg.titled(), strapline = tr(R.string.playlists_line))
    StyledItems(cfg.style, shown, open)
}
