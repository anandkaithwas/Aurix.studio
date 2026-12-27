package com.aurix.studio.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aurix.studio.R
import com.aurix.studio.data.foryou.Mix
import com.aurix.studio.data.lang.LanguageRule
import com.aurix.studio.data.lang.SuggestLanguage
import com.aurix.studio.data.lang.inTurn
import com.aurix.studio.data.model.BrowseItem
import com.aurix.studio.data.model.Shelf
import com.aurix.studio.data.model.Song
import com.aurix.studio.data.model.SongItem
import com.aurix.studio.tr
import com.aurix.studio.ui.Routes
import com.aurix.studio.ui.components.Artwork
import com.aurix.studio.ui.components.SectionHeader
import com.aurix.studio.ui.theme.AurixIcons
import com.aurix.studio.ui.theme.LocalUi
import com.aurix.studio.ui.theme.Studio
import com.aurix.studio.ui.theme.onSignal
import com.aurix.studio.ui.theme.signal

// The top of Home: the languages, the first songs, the large mix cards and the ways into the studio.

/** How many songs the top of Home has, and the fewest a mix keeps in one language to be shown there. */
internal const val HOME_QUICK = 4
private const val MIX_LEAST = 5

/** Sections whose songs can't be told by language before they're opened, so they wait while one is picked. */
internal val NO_LANGUAGE = com.aurix.studio.data.prefs.HomeSections.run {
    setOf(GREETING, GENRES, MOODS, SEASONAL, NEW_RELEASES, NEW_TO_YOU, DEEP_CUTS, ON_THIS_DAY)
}

/** Home in one language, as picked at its top. [own]: the songs of that language's own shelf, for what nothing else tells. */
internal class LanguagePick(val language: SuggestLanguage, own: List<Song>) {
    private val found = own.map { it.id }.toSet()
    /** Asked again on every redraw, and working it out reads the whole title. */
    private val known = HashMap<String, Boolean>()

    fun takes(song: Song): Boolean = known.getOrPut(song.id) {
        LanguageRule.language(song.title, song.artists.map { it.name })?.let { it == language } ?: (song.id in found)
    }

    fun takes(item: BrowseItem): Boolean =
        if (item is SongItem) takes(item.song) else LanguageRule.language(item.title, listOf(item.subtitle)) == language

    /** Its songs, less any that turn out to be in another of the four. */
    val songs: List<Song> = own.filter(::takes)

    /** [shelf] with only this language's in it; null when that leaves next to nothing. */
    fun of(shelf: Shelf): Shelf? = shelf.copy(items = shelf.items.filter(::takes)).takeIf { it.items.size >= 2 }

    /** The language's own songs as a mix, then each of [mixes] with enough of it, kept to it. */
    fun mixes(mixes: List<Mix>): List<Mix> = buildList {
        if (songs.size >= MIX_LEAST) add(
            Mix(
                "home:${language.name}", language.label, songs.map { it.primaryArtist }.distinct().take(3).joinToString(", "),
                emptyList(), mixes.firstOrNull()?.color ?: 0xFF26434D.toInt(), 0L, songs,
            ),
        )
        mixes.forEach { m ->
            val mine = m.songs.filter(::takes)
            if (mine.size >= MIX_LEAST) add(m.copy(title = "${language.label} · ${m.title}", songs = mine))
        }
    }
}

/** A language's own shelf among [shelves] (it goes by the language's name). */
internal fun ownSongs(shelves: List<Shelf>, language: SuggestLanguage): List<Song> =
    shelves.firstOrNull { it.title == language.label }?.items.orEmpty().filterIsInstance<SongItem>().map { it.song }

/** The first songs on Home: the listener's own picks, filled up from the languages' shelves. */
internal fun homeQuick(picks: List<Song>, shelves: List<Shelf>, pick: LanguagePick?): List<Song> {
    val more = pick?.songs ?: inTurn(SuggestLanguage.entries.map { ownSongs(shelves, it) })
    return ((if (pick == null) picks else picks.filter(pick::takes)) + more).distinctBy { it.id }.take(HOME_QUICK)
}

/** All, or one of the four languages: what the songs under it are in. The one picked is lit. */
@Composable
internal fun HomeLanguages(selected: SuggestLanguage?, onSelect: (SuggestLanguage?) -> Unit) {
    val ui = LocalUi.current
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(top = ui.gap(12.dp)).selectableGroup().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp).testTag("homeLanguages"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(null, SuggestLanguage.HINDI, SuggestLanguage.BHOJPURI, SuggestLanguage.PUNJABI, SuggestLanguage.HARYANVI).forEach { l ->
            val on = l == selected
            Box(
                Modifier.height(48.dp).clip(ui.key).background(if (on) scheme.signal else scheme.surfaceContainerHigh)
                    .selectable(on, role = Role.RadioButton) { onSelect(l) }.testTag("homeLanguage:${l?.name ?: "ALL"}").padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(l?.label ?: tr(R.string.all), style = MaterialTheme.typography.labelLarge, color = if (on) scheme.onSignal else scheme.onSurface, maxLines = 1)
            }
        }
    }
}

/** The first [HOME_QUICK] songs, two by two, or one by one where large text leaves no room for two. [songs] null: still being picked, so their places are kept. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HomeQuickSongs(songs: List<Song>?, art: (Song) -> String?, first: Modifier = Modifier, onMenu: (Song) -> Unit, onPlay: (Int) -> Unit) {
    if (songs?.isEmpty() == true) return
    val ui = LocalUi.current
    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = ui.gap(12.dp)).testTag("homeQuick")) {
        val across = if (maxWidth / LocalDensity.current.fontScale < 260.dp) 1 else 2
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (0 until (songs?.size ?: HOME_QUICK)).chunked(across).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { i ->
                        val s = songs?.get(i)
                        val place = Modifier.weight(1f).heightIn(min = 60.dp).fillMaxHeight().clip(ui.tile).background(scheme.surfaceContainerHigh)
                        if (s == null) Spacer(place)
                        else Row(
                            (if (i == 0) first else Modifier).then(place).combinedClickable(role = Role.Button, onLongClick = { onMenu(s) }) { onPlay(i) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Artwork(art(s), Modifier.size(60.dp), RoundedCornerShape(0.dp), size = 226)
                            Column(Modifier.weight(1f).padding(start = 10.dp, end = 8.dp, top = 5.dp, bottom = 5.dp)) {
                                Text(s.title, style = MaterialTheme.typography.labelLarge, color = scheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(s.artistText, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    if (row.size < across) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** The mixes as large cards, one at a time with the next one looking in: covers over a studio panel with its Play key. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MixCards(mixes: List<Mix>, onOpen: (Mix) -> Unit, onPlay: (Mix) -> Unit) {
    val ui = LocalUi.current
    val state = rememberLazyListState()
    LazyRow(
        Modifier.testTag("homeMixes"), state, PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
        flingBehavior = rememberSnapFlingBehavior(state, SnapPosition.Start),
    ) {
        items(mixes, key = { it.id }) { mix ->
            Column(
                Modifier.fillParentMaxWidth(0.8f).widthIn(max = 312.dp).clip(ui.card).background(Studio.PANEL)
                    .combinedClickable(onLongClick = { onPlay(mix) }) { onOpen(mix) },
            ) {
                Row(Modifier.fillMaxWidth().height(126.dp).background(Studio.sleeve(Color(mix.color)))) {
                    val covers = mix.covers.let { if (it.size >= 3) it.take(3) else it.take(1) }
                    covers.forEach { Artwork(it, Modifier.weight(1f).fillMaxHeight(), RoundedCornerShape(0.dp), size = if (covers.size == 1) 544 else 360) }
                }
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(mix.title, style = MaterialTheme.typography.titleLarge, color = Studio.INK, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(mix.subtitle, style = MaterialTheme.typography.bodySmall, color = Studio.QUIET, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Box(
                        Modifier.size(48.dp).clip(ui.key).background(Studio.KEY_LIT).clickable(role = Role.Button) { onPlay(mix) },
                        contentAlignment = Alignment.Center,
                    ) { Icon(AurixIcons.Play, "${tr(R.string.widget_play)}: ${mix.title}", Modifier.size(22.dp), tint = Studio.INK) }
                }
            }
        }
    }
}

/** The ways into the studio, as four quiet keys: nothing here is lit, the music above is. */
@Composable
internal fun HomeStudio(go: (String) -> Unit) {
    val ui = LocalUi.current
    val scheme = MaterialTheme.colorScheme
    data class Key(val tag: String, val title: String, val icon: ImageVector, val route: String)
    SectionHeader(tr(R.string.home_your_studio))
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            Key("homeTileDj", tr(R.string.dj_screen_title), AurixIcons.Turntable, Routes.DJ),
            Key("homeTileMashup", tr(R.string.mashup_title), AurixIcons.Blend, Routes.MASHUP),
            Key("homeTileEq", tr(R.string.equalizer), AurixIcons.Equalizer, Routes.EQ),
            Key("homeTileYoutube", tr(R.string.youtube), AurixIcons.Video, Routes.YOUTUBE),
        ).forEach { k ->
            Column(
                Modifier.weight(1f).heightIn(min = 80.dp).fillMaxHeight().clip(ui.tile).background(scheme.surfaceContainerHigh)
                    .clickable(role = Role.Button) { go(k.route) }.testTag(k.tag).padding(horizontal = 4.dp, vertical = 10.dp),
                Arrangement.spacedBy(6.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
            ) {
                Icon(k.icon, null, Modifier.size(26.dp), tint = scheme.onSurface)
                Text(k.title, style = MaterialTheme.typography.labelMedium, color = scheme.onSurface, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
