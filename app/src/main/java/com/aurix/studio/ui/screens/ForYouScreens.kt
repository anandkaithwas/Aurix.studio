package com.aurix.studio.ui.screens

import com.aurix.studio.R
import com.aurix.studio.tr
import androidx.compose.foundation.horizontalScroll
import com.aurix.studio.ui.components.AurixTextButton
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.aurix.studio.data.db.ReleaseEntity
import com.aurix.studio.data.foryou.Excluded
import com.aurix.studio.data.foryou.Mix
import com.aurix.studio.data.foryou.ReleaseRadar
import com.aurix.studio.data.model.AlbumItem
import com.aurix.studio.data.model.hiRes
import com.aurix.studio.data.prefs.HomeSectionConfig
import com.aurix.studio.ui.LocalNavigator
import com.aurix.studio.ui.Routes
import com.aurix.studio.ui.components.Artwork
import com.aurix.studio.ui.components.AurixChip
import com.aurix.studio.ui.components.RoundAction
import com.aurix.studio.ui.components.SectionHeader
import com.aurix.studio.ui.components.SubPage
import com.aurix.studio.ui.theme.LocalContainer
import com.aurix.studio.ui.theme.LocalUi
import com.aurix.studio.ui.theme.AurixIcons
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

// ---------------------------------------------------------------------------- Mixes

/** A mix's picture: up to four of its covers in a square, washed in its color, with its name. */
@Composable
fun MixCover(mix: Mix, modifier: Modifier = Modifier, showTitle: Boolean = true) {
    val ui = LocalUi.current
    val tint = Color(mix.color)
    val covers = mix.covers
    Box(modifier.clip(ui.art).background(tint)) {
        if (covers.size >= 4) Column(Modifier.fillMaxSize()) {
            for (row in 0 until 2) Row(Modifier.weight(1f)) {
                for (col in 0 until 2) AsyncImage(hiRes(covers[row * 2 + col], 226), null, Modifier.weight(1f).fillMaxSize(), contentScale = ContentScale.Crop)
            }
        } else if (covers.isNotEmpty()) AsyncImage(hiRes(covers[0], 544), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.25f to Color.Transparent, 1f to tint.copy(alpha = 0.95f))))
        // Made by Prism: the split light along the bottom edge (Aura × Spectrum), as Prism signs its own covers.
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(com.aurix.studio.ui.theme.AurixTokens.spectrum))
        if (showTitle) Text(
            mix.title, color = Color.White, style = MaterialTheme.typography.titleMedium,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 12.dp, bottom = 14.dp),
        )
    }
}

/**
 * Home's "Made for you", all made on the phone: the time-of-day mix, the Daily Mixes and Release Radar, then [yours],
 * the mixes from your music (by genre, by artist, and what's ready offline, from songs you know).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MadeForYouSection(cfg: HomeSectionConfig, offline: Boolean = false, yours: List<Mix> = emptyList(), pick: LanguagePick? = null) {
    val c = LocalContainer.current
    val nav = LocalNavigator.current
    val mixes by c.forYou.mixes.collectAsState()
    // Made when due (once a day; the time-of-day one as the day moves on), in the app's scope so leaving Home
    // doesn't cut it short; Release Radar looks round when it's been a few days.
    LaunchedEffect(Unit) {
        c.scope.launch { runCatching { c.forYou.refresh() } }
        if (c.releaseRadar.due()) ReleaseRadar.runSoon(c.app)
    }
    val list = mixes ?: if (pick == null) return else emptyList()
    // Offline, each mix keeps to its songs that play without a connection (and one with too few of them waits).
    val shown = remember(list, offline, yours, pick) {
        val made = if (!offline) list.filter { it.songs.isNotEmpty() }
        else list.map { m -> m.copy(songs = m.songs.filter { c.availableOffline(it.id) }) }.filter { it.songs.size >= 5 }
        // Then the mixes from your music (already kept to what plays offline when offline).
        (made + yours).distinctBy { it.id }.let { all -> if (pick == null) all else if (offline) pick.mixes(all).filter { m -> m.songs.all { c.availableOffline(it.id) } } else pick.mixes(all) }
    }
    // Blends live in Library → Blend (and their own pages), not here: Made for you is Prism's own mixes.
    if (shown.isEmpty()) return
    SectionHeader(cfg.title, strapline = tr(R.string.made_on_your_phone_from_what))
    val playMix: (Mix) -> Unit = { mix ->
        // Kept to one language it isn't the mix its page has, so its queue doesn't say it is.
        c.player.playQueue(mix.songs, 0, com.aurix.studio.playback.QueueSource(com.aurix.studio.playback.QueueKind.PLAYLIST, mix.title, originId = mix.id.takeIf { pick == null }))
    }
    val openMix: (Mix) -> Unit = { mix -> if (pick == null) nav.go(Routes.mix(mix.id)) else playMix(mix) }
    if (cfg.style == com.aurix.studio.data.prefs.SectionStyle.HERO) return MixCards(shown, openMix, playMix)
    // Carousel (the default) is the row of covers below; the other styles show the same mixes their way.
    if (cfg.style != com.aurix.studio.data.prefs.SectionStyle.CAROUSEL) {
        StyledEntries(cfg.style, shown.map { mix ->
            HomeEntry(
                mix.id, mix.title, mix.subtitle,
                art = { m -> MixCover(mix, m, showTitle = false) },
                onLongClick = { playMix(mix) },
            ) { openMix(mix) }
        })
        return
    }
    val w = LocalUi.current.cardWidth
    LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(shown, key = { it.id }) { mix ->
            Column(
                Modifier.width(w).clip(LocalUi.current.tile)
                    .combinedClickable(
                        onClick = { openMix(mix) },
                        onLongClick = { playMix(mix) },
                    ).padding(4.dp),
            ) {
                MixCover(mix, Modifier.fillMaxWidth().aspectRatio(1f))
                Spacer(Modifier.height(8.dp))
                Text(mix.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// ---------------------------------------------------------------------------- New releases

private fun ReleaseEntity.asItem() = AlbumItem(id, title, "$kind · $artistName", thumbnail, playlistId)

private fun ReleaseEntity.dateText(today: LocalDate): String {
    val date = releaseDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return year.toString()
    val days = ChronoUnit.DAYS.between(date, today)
    return when {
        days < 0 -> tr(R.string.out, date.format(com.aurix.studio.localDates("EEEMMMd")))
        days == 0L -> tr(R.string.today)
        days == 1L -> tr(R.string.yesterday)
        days < 7 -> date.format(DateTimeFormatter.ofPattern("EEEE", Locale.getDefault()))
        else -> date.format(com.aurix.studio.localDates("MMMd"))
    }
}

/** Home's "New releases": the last month's, newest first. */
@Composable
fun NewReleasesSection(cfg: HomeSectionConfig) {
    val c = LocalContainer.current
    val nav = LocalNavigator.current
    val today = remember { LocalDate.now() }
    val recent by remember { c.db.releases().freshFlow(today.year - 1).map { list -> list.filter { ReleaseRadar.isRecent(it, today, 30) } } }
        .collectAsState(initial = emptyList())
    // #311: with the page's "Favorite artists only" on, Home's section keeps to them too.
    val favorites by c.artistPrefs.favorites.collectAsState()
    val starredOnly = remember { c.library.sortOf(ReleaseRadar.STARRED_ONLY) != null }
    val releases = if (starredOnly) ReleaseRadar.fromFavorites(recent, favorites.map { it.id }.toSet()) else recent
    if (releases.isEmpty()) return
    SectionHeader(cfg.title, strapline = tr(R.string.from_artists_you_listen_to), onMore = { nav.go(Routes.NEW_RELEASES) })
    StyledItems(cfg.style, releases.take(15).map { it.asItem() }) { nav.go(Routes.album(it.id)) }
}

/** Release Radar's page: what's come out lately from the listener's artists. */
@Composable
fun NewReleasesScreen(bottomPadding: Dp) {
    val c = LocalContainer.current
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val today = remember { LocalDate.now() }
    val running by c.releaseRadar.running.collectAsState()
    val releases by remember { c.db.releases().freshFlow(today.year - 1).map { list -> list.filter { ReleaseRadar.isRecent(it, today, 90) } } }
        .collectAsState(initial = null)
    fun age(r: ReleaseEntity): Long {
        val d = r.releaseDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: java.time.Instant.ofEpochMilli(r.firstSeenAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        return ChronoUnit.DAYS.between(d, today)
    }
    // Filters and order (Reddit 1.7: "just the albums out this week that I haven't saved"), kept between visits.
    var within by remember { mutableStateOf(ReleaseWithin.entries.firstOrNull { it.name == c.library.sortOf("releases:within") } ?: ReleaseWithin.QUARTER) }
    var kind by remember { mutableStateOf(ReleaseKind.entries.firstOrNull { it.name == c.library.sortOf("releases:kind") } ?: ReleaseKind.ALL) }
    var order by remember { mutableStateOf(ReleaseOrder.entries.firstOrNull { it.name == c.library.sortOf("releases:order") } ?: ReleaseOrder.NEWEST) }
    var hideSaved by remember { mutableStateOf(c.library.sortOf("releases:hide_saved") != null) }
    // #311 (1.8.1): only your favorite (starred) artists' releases, kept like the other filters; and one artist at a
    // time, picked from the artists you play most (for this visit only).
    var starredOnly by remember { mutableStateOf(c.library.sortOf(ReleaseRadar.STARRED_ONLY) != null) }
    var oneArtist by remember { mutableStateOf<String?>(null) }
    val favorites by c.artistPrefs.favorites.collectAsState()
    val starredIds = remember(favorites) { favorites.map { it.id }.toSet() }
    val mostPlayed by androidx.compose.runtime.produceState(emptyList<String>()) {
        val now = System.currentTimeMillis()
        value = runCatching { c.imports.taste.tasteTopArtists(now - 90L * 86_400_000, now, 60).mapNotNull { it.artistId } }.getOrDefault(emptyList())
    }
    val libraryAlbums by c.library.albums.collectAsState()
    val savedHere by c.prismLibrary.albums.collectAsState()
    val savedIds = remember(libraryAlbums, savedHere) {
        (libraryAlbums.map { it.id } + libraryAlbums.mapNotNull { (it as? com.aurix.studio.data.model.AlbumItem)?.playlistId } + savedHere.map { it.id }).toSet()
    }
    SubPage(
        tr(R.string.section_new_from_your_artists), bottomPadding, subtitle = tr(R.string.new_albums_singles_and_eps_from),
        actions = { RoundAction(AurixIcons.Refresh, tr(R.string.look_now), glass = true, enabled = !running) { scope.launch { c.releaseRadar.refresh() } } },
    ) {
        if (running) item("running") {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                com.aurix.studio.ui.components.AurixSpinner(Modifier.size(18.dp), stroke = 2.dp)
                Spacer(Modifier.width(12.dp))
                Text(tr(R.string.looking_round_your_artists), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val all = releases ?: return@SubPage
        val beforeArtist = all
            .filter { age(it) <= within.days }
            .filter { kind.accepts(it.kind) }
            .filter { !hideSaved || (it.id !in savedIds && (it.playlistId == null || it.playlistId !in savedIds)) }
            .let { if (starredOnly) ReleaseRadar.fromFavorites(it, starredIds) else it }
        val artistChoices = ReleaseRadar.artistsToPick(beforeArtist, mostPlayed)
        item("filters") {
            ReleaseFilters(
                within, kind, order, hideSaved,
                onWithin = { within = it; c.library.setSort("releases:within", it.name) },
                onKind = { kind = it; c.library.setSort("releases:kind", it.name) },
                onOrder = { order = it; c.library.setSort("releases:order", it.name) },
                onHideSaved = { hideSaved = it; c.library.setSort("releases:hide_saved", if (it) "on" else null) },
                starredOnly = starredOnly,
                onStarredOnly = { starredOnly = it; oneArtist = null; c.library.setSort(ReleaseRadar.STARRED_ONLY, if (it) "on" else null) },
                artists = artistChoices, oneArtist = oneArtist, onArtist = { oneArtist = it },
            )
        }
        val list = beforeArtist.filter { oneArtist == null || it.artistId == oneArtist }
        if (starredOnly && starredIds.isEmpty()) item("no-favorites") {
            Text(
                tr(R.string.no_favorite_artists_yet),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
        if (all.isNotEmpty() && list.isEmpty()) item("filtered-empty") {
            Text(
                tr(R.string.nothing_matches_these_filters_try_a),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
        // Sorted by artist or title: one list; newest first: grouped by week, month and earlier.
        if (order != ReleaseOrder.NEWEST) {
            val sorted = if (order == ReleaseOrder.ARTIST) list.sortedWith(compareBy<ReleaseEntity> { it.artistName.lowercase() }.thenBy { age(it) })
                else list.sortedBy { it.title.lowercase() }
            items(sorted, key = { it.id }) { r -> com.aurix.studio.ui.components.SwipeToQueue(r.asItem()) { ReleaseRow(r, today) { nav.go(Routes.album(r.id)) } } }
            return@SubPage
        }
        if (all.isEmpty() && !running) item("empty") {
            Text(
                tr(R.string.nothing_new_from_your_artists_in_all),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
        listOf(tr(R.string.this_week) to (Long.MIN_VALUE..7L), tr(R.string.this_month) to (8L..30L), tr(R.string.earlier) to (31L..Long.MAX_VALUE)).forEach { (title, range) ->
            val part = list.filter { age(it) in range }
            if (part.isEmpty()) return@forEach
            item("h:$title") {
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 6.dp))
            }
            items(part, key = { it.id }) { r -> com.aurix.studio.ui.components.SwipeToQueue(r.asItem()) { ReleaseRow(r, today) { nav.go(Routes.album(r.id)) } } }
        }
    }
}

private enum class ReleaseWithin(val label: String, val days: Long) { WEEK(tr(R.string.this_week), 7), MONTH(tr(R.string.this_month), 30), QUARTER(tr(R.string.t_3_months), 90) }
private enum class ReleaseKind(val label: String) {
    ALL(tr(R.string.all)), ALBUMS(tr(R.string.albums)), SINGLES(tr(R.string.singles_eps));
    fun accepts(kind: String) = this == ALL || (this == ALBUMS) == (kind == "Album")
}
private enum class ReleaseOrder(val label: String) { NEWEST(tr(R.string.newest)), ARTIST(tr(R.string.artist)), TITLE(tr(R.string.title)) }

/** The New releases page's filters: how far back, which kind, hide what's already in the library, and the order. */
@Composable
private fun ReleaseFilters(
    within: ReleaseWithin, kind: ReleaseKind, order: ReleaseOrder, hideSaved: Boolean,
    onWithin: (ReleaseWithin) -> Unit, onKind: (ReleaseKind) -> Unit, onOrder: (ReleaseOrder) -> Unit, onHideSaved: (Boolean) -> Unit,
    starredOnly: Boolean = false, onStarredOnly: (Boolean) -> Unit = {},
    artists: List<Pair<String, String>> = emptyList(), oneArtist: String? = null, onArtist: (String?) -> Unit = {},
) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        com.aurix.studio.ui.components.Segmented(ReleaseWithin.entries, within, { it.label }, Modifier.fillMaxWidth(), onWithin)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ReleaseKind.entries.forEach { k -> com.aurix.studio.ui.components.AurixChip(k == kind, { onKind(k) }, k.label) }
            com.aurix.studio.ui.components.AurixChip(hideSaved, { onHideSaved(!hideSaved) }, tr(R.string.not_in_my_library), icon = if (hideSaved) AurixIcons.Check else null)
            // #311: just the artists you've starred.
            com.aurix.studio.ui.components.AurixChip(
                starredOnly, { onStarredOnly(!starredOnly) }, tr(R.string.favorite_artists_only),
                icon = if (starredOnly) AurixIcons.Check else AurixIcons.Star,
            )
        }
        // #311: one artist at a time, the ones you play most first.
        if (artists.size > 1) Row(
            Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            com.aurix.studio.ui.components.AurixChip(oneArtist == null, { onArtist(null) }, tr(R.string.every_artist))
            artists.forEach { (id, name) -> com.aurix.studio.ui.components.AurixChip(oneArtist == id, { onArtist(if (oneArtist == id) null else id) }, name) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr(R.string.sort_by), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ReleaseOrder.entries.forEach { o -> com.aurix.studio.ui.components.AurixChip(o == order, { onOrder(o) }, o.label) }
        }
    }
}

@Composable
private fun ReleaseRow(r: ReleaseEntity, today: LocalDate, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(r.thumbnail, Modifier.size(41.dp), LocalUi.current.albumArt, placeholderIcon = AurixIcons.Album)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(r.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${r.kind} · ${r.artistName}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(r.dateText(today), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---------------------------------------------------------------------------- Exclusions

/** Settings → Recommendations & history → Exclusions: what's left out, each with a way to bring it back. */
@Composable
fun ExclusionsScreen(bottomPadding: Dp) {
    val c = LocalContainer.current
    val artists by c.exclusions.artists.collectAsState()
    val playlists by c.exclusions.playlists.collectAsState()
    val songs by c.exclusions.songs.collectAsState()
    SubPage(tr(R.string.exclusions), bottomPadding, subtitle = tr(R.string.what_aurix_leaves_out_of_your)) {
        fun section(title: String, note: String, list: List<Excluded>, artists: Boolean = false, bring: (Excluded) -> Unit) {
            item("h:$title") {
                Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 6.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (list.isEmpty()) item("e:$title") {
                Text(tr(R.string.none), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
            }
            items(list, key = { "$title:${it.id}" }) { e ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Artwork(e.thumbnail, Modifier.size(30.dp), if (artists) LocalUi.current.artistArt else LocalUi.current.songArt, placeholderIcon = AurixIcons.Song)
                    Spacer(Modifier.width(12.dp))
                    Text(e.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    AurixTextButton({ bring(e) }) { Text(tr(R.string.bring_back)) }
                }
            }
        }
        section(tr(R.string.artists_not_to_play), tr(R.string.never_in_radios_autoplay_smart_shuffle), artists, artists = true) { c.exclusions.setArtist(it, false) }
        section(tr(R.string.playlists_left_out_of_your_taste), tr(R.string.they_play_as_usual_but_don), playlists) { c.exclusions.setPlaylist(it, false) }
        section(tr(R.string.songs_left_out_of_your_taste), tr(R.string.the_same_for_single_songs), songs) { c.exclusions.setSong(it, false) }
    }
}
