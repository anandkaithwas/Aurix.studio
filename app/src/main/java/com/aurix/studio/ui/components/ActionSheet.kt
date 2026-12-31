package com.aurix.studio.ui.components

import com.aurix.studio.ui.theme.AurixIcons
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.aurix.studio.ui.theme.Studio
import com.aurix.studio.ui.theme.onStudio
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.aurix.studio.ui.theme.LocalIsDark
import com.aurix.studio.ui.theme.LocalUi

/**
 * One choice in an [ActionSheet], as a tile ([QuickActions]) or a row ([ActionGroup]).
 * [value] is shown on the right of a row (a timer, a percentage); [active] lights it up (a mode
 * that's on); [keepOpen] runs it without closing the sheet; [danger] is for deleting things. [toggle], when set, makes it
 * a switch for a screen reader: it says the item's name, "On" or "Off", and that a tap changes it. [chip], when set, is
 * the short name of one of several like it (a song's artists), shown side by side as chips.
 */
@Immutable
class ActionItem(
    val icon: ImageVector,
    val label: String,
    val value: String? = null,
    val active: Boolean = false,
    val keepOpen: Boolean = false,
    val danger: Boolean = false,
    val toggle: Boolean? = null,
    val chip: String? = null,
    val onClick: () -> Unit,
)

/** A tap on [a]: a switch ([ActionItem.toggle]) says its state to a screen reader; anything else is a plain button. */
private fun Modifier.actionTap(a: ActionItem, onClick: () -> Unit): Modifier {
    val on = a.toggle ?: return clickable(onClickLabel = a.label, role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
    val state = com.aurix.studio.tr(if (on) com.aurix.studio.R.string.on_2 else com.aurix.studio.R.string.off)
    return toggleable(on, role = androidx.compose.ui.semantics.Role.Switch) { onClick() }
        .semantics { stateDescription = state }
}

fun SheetItem.toAction() = ActionItem(icon, label, danger = danger, onClick = onClick)

/**
 * The menus behind ⋯ and a long press: a studio panel ([Studio]), dark on every page like the DJ console, so nothing on it
 * depends on the cover behind (a white one used to wash the words out). The artwork ([art]) gives only the lamp's color.
 * [content] gets a `close { … }` that slides the sheet away and then runs the action.
 */
@Composable
fun ActionSheet(
    art: String?,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.(close: (then: () -> Unit) -> Unit) -> Unit,
) {
    val palette = rememberArtPalette(art)
    StudioInk {
        ArtworkAccent(palette) {
            AurixSheet(onDismiss, containerColor = Studio.PANEL, contentColor = Studio.INK, dragHandle = null) { close ->
                // Never the whole screen tall: a menu that reached the top (the player's, with an animated cover's two
                // extra rows) didn't follow the finger when pulled down, and stuck. Longer menus scroll inside.
                val maxHeight = LocalConfiguration.current.screenHeightDp.dp * 0.86f
                // The handle stays put while a long menu scrolls under it.
                Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 12.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(40.dp, 4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                }
                Column(Modifier.fillMaxWidth().heightIn(max = maxHeight).nestedScroll(KeepUpwardScroll).verticalScroll(rememberScrollState())) {
                    content(close)
                    Spacer(Modifier.height(22.dp))
                }
            }
        }
    }
}

/** [content] as on a studio panel: dark, in the hardware's own colors, whatever the page's theme. */
@Composable
internal fun StudioInk(content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    MaterialTheme(colorScheme = remember(scheme) { scheme.onStudio() }, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
        CompositionLocalProvider(LocalIsDark provides true, LocalFrosted provides false, LocalContentColor provides Studio.INK, content = content)
    }
}

/**
 * What's left of an upward scroll or fling once the menu has reached its end stays with the menu (#147): handed to the
 * sheet, a fast fling pushed the whole sheet up past its top, under the status bar, and it bounced back down. Downward
 * leftovers still go to the sheet, so pulling it down closes it as before. Add to playlist's list has it too (#401).
 */
internal val KeepUpwardScroll = object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
    override fun onPostScroll(consumed: androidx.compose.ui.geometry.Offset, available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource) =
        if (available.y < 0f) androidx.compose.ui.geometry.Offset(0f, available.y) else androidx.compose.ui.geometry.Offset.Zero

    override suspend fun onPostFling(consumed: androidx.compose.ui.unit.Velocity, available: androidx.compose.ui.unit.Velocity) =
        if (available.y < 0f) androidx.compose.ui.unit.Velocity(0f, available.y) else androidx.compose.ui.unit.Velocity.Zero
}

/** Runs [a]: straight away when it keeps the sheet open, else once the sheet has slid away. */
fun runAction(a: ActionItem, close: (() -> Unit) -> Unit) = if (a.keepOpen) a.onClick() else close(a.onClick)

/** What the sheet is about: its record looking out of its sleeve, its title and a quiet line, with keys ([actions]: like, share) on the right. */
@Composable
fun ActionHeader(
    art: String?,
    title: String,
    subtitle: String?,
    shape: Shape = LocalUi.current.art,
    placeholderIcon: ImageVector = AurixIcons.Song,
    actions: @Composable RowScope.() -> Unit = {},
) {
    // An artist's picture or an app's icon (another shape) is no record sleeve.
    val sleeve = shape == LocalUi.current.art
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(if (sleeve) 74.dp else 56.dp)) {
            if (sleeve) Record(art, turning = false, Modifier.align(Alignment.CenterEnd).size(50.dp))
            Artwork(art, Modifier.size(56.dp), shape, size = 544, placeholderIcon = placeholderIcon)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Studio.INK, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) Text(
                subtitle, style = MaterialTheme.typography.bodySmall, color = Studio.QUIET, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

/** A key for the header; [active] (a liked heart, its filled twin passed in) lights it. */
@Composable
fun SheetIconButton(icon: ImageVector, description: String, active: Boolean = false, onClick: () -> Unit) {
    val lamp = Studio.lamp(MaterialTheme.colorScheme.primary)
    val fill by animateColorAsState(if (active) lamp else Studio.KEY, tween(if (LocalUi.current.reduceMotion) 0 else 180), label = "sheetKey")
    Box(
        Modifier.padding(start = 8.dp).size(48.dp).clip(LocalUi.current.key).background(fill)
            .clickable(onClickLabel = description, role = androidx.compose.ui.semantics.Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, description, Modifier.size(22.dp), tint = if (active) Studio.inkOn(lamp) else Studio.INK) }
}

/** A lamp under a pad: lit when what it stands for is on. */
@Composable
private fun Led(on: Boolean, lamp: Color) {
    val color by animateColorAsState(if (on) lamp else Studio.LED_OFF, tween(if (LocalUi.current.reduceMotion) 0 else 180), label = "led")
    Box(Modifier.size(18.dp, 3.dp).clip(CircleShape).background(color))
}

/** The gap between pads, and a quick pad's own margin at its sides. */
private val PAD_GAP = 8.dp
private val QUICK_SIDE = 3.dp
/** The quick pads' words may shrink to this so that none is broken in two; past it they go two by two instead. */
private const val LEAST_WORD = 0.84f

/**
 * The sheet's main actions side by side, as the pads of a sampler: icon, name, and a lamp that's lit while it's on. A word is
 * never broken in two: where the longest doesn't fit, they're all set a little smaller, or the pads lie two by two.
 */
@Composable
fun QuickActions(items: List<ActionItem>, onPick: (ActionItem) -> Unit) {
    if (items.isEmpty()) return
    val lamp = Studio.lamp(MaterialTheme.colorScheme.primary)
    val style = MaterialTheme.typography.labelMedium
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        val density = LocalDensity.current
        val words = items.flatMap { (it.value ?: it.label).split(' ') }
        val longest = remember(words, style, density) { with(density) { words.maxOf { measurer.measure(it, style, softWrap = false).size.width }.toDp() + 1.dp } }
        fun fits(across: Int) = ((maxWidth - PAD_GAP * (across - 1)) / across - QUICK_SIDE * 2) / longest
        val across = if (items.size > 2 && fits(items.size) < LEAST_WORD) 2 else items.size
        val small = fits(across).coerceIn(LEAST_WORD, 1f)
        Column(verticalArrangement = Arrangement.spacedBy(PAD_GAP)) {
            items.chunked(across).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(PAD_GAP)) {
                    row.forEach { a -> QuickPad(a, lamp, style.copy(fontSize = style.fontSize * small), Modifier.weight(1f).fillMaxHeight()) { onPick(a) } }
                }
            }
        }
    }
}

@Composable
private fun QuickPad(a: ActionItem, lamp: Color, style: TextStyle, modifier: Modifier, onClick: () -> Unit) {
    val shape = LocalUi.current.tile
    Column(
        modifier.heightIn(min = 88.dp).clip(shape).background(Studio.KEY).border(1.dp, if (a.active) lamp else Studio.EDGE, shape)
            .actionTap(a, onClick).padding(start = QUICK_SIDE, end = QUICK_SIDE, top = 12.dp, bottom = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(a.icon, null, Modifier.size(24.dp), tint = if (a.active) lamp else Studio.INK)
        Spacer(Modifier.height(6.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            // Two lines: "Remove download" (#471) and longer words in other languages weren't cut short.
            Text(a.value ?: a.label, style = style, color = Studio.INK, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(7.dp))
        Led(a.active, lamp)
    }
}

/** Narrower than this (in units of the text's size) and the pads go one under another. */
private val TWO_PADS = 300.dp

/**
 * A group of actions as pads, two by two (one by one where large text leaves no room), so a long menu is half as long.
 * Several of a kind ([ActionItem.chip]: a song's artists) are chips in one place; a delete has a line of its own.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActionGroup(title: String?, items: List<ActionItem>, onPick: (ActionItem) -> Unit) {
    if (items.isEmpty()) return
    val ui = LocalUi.current
    val lamp = Studio.lamp(MaterialTheme.colorScheme.primary)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = if (title != null) 20.dp else 12.dp)) {
        val across = if (maxWidth / LocalDensity.current.fontScale < TWO_PADS) 1 else 2
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (title != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(3.dp, 14.dp).clip(CircleShape).background(lamp))
                Text(title, style = MaterialTheme.typography.titleSmall, color = Studio.INK)
            }
            padRows(items, across).forEach { row ->
                if (row.first().chip != null && row.size > 1) FlowRow(
                    Modifier.fillMaxWidth().clip(ui.tile).background(Studio.WELL).padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                ) { row.forEach { a -> ActionChip(a) { onPick(a) } } }
                else Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { a -> ActionPad(a, lamp, Modifier.weight(1f).fillMaxHeight()) { onPick(a) } }
                }
            }
        }
    }
}

/** How a group's [items] lie: in their order, [across] pads a line; several chips together where the first of them is; a delete alone. */
internal fun padRows(items: List<ActionItem>, across: Int): List<List<ActionItem>> {
    val chips = items.filter { it.chip != null }.takeIf { it.size > 1 }.orEmpty()
    val rows = ArrayList<List<ActionItem>>()
    var line = ArrayList<ActionItem>()
    // The chips wait for the line they fall in to be full, so they leave no gap in it.
    var waiting = false
    fun end() {
        if (line.isNotEmpty()) rows += line
        line = ArrayList()
        if (waiting) rows += chips
        waiting = false
    }
    for (a in items) when {
        a in chips -> if (a === chips.first()) { waiting = true; if (line.isEmpty()) end() }
        a.danger -> { end(); rows += listOf(a) }
        else -> { line += a; if (line.size == across) end() }
    }
    end()
    return rows
}

@Composable
private fun ActionChip(a: ActionItem, onClick: () -> Unit) {
    Row(
        Modifier.heightIn(min = 48.dp).clip(LocalUi.current.key).background(Studio.KEY)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = a.label, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = a.label }.padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(a.icon, null, Modifier.size(18.dp), tint = Studio.QUIET)
        Text(a.chip ?: a.label, Modifier.clearAndSetSemantics { }, style = MaterialTheme.typography.labelLarge, color = Studio.INK, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ActionPad(a: ActionItem, lamp: Color, modifier: Modifier, onClick: () -> Unit) {
    val shape = LocalUi.current.tile
    val ink = if (a.danger) Studio.HOT else Studio.INK
    Row(
        modifier.heightIn(min = 56.dp).clip(shape).background(Studio.KEY)
            .border(1.dp, if (a.active) lamp else Studio.EDGE, shape).actionTap(a, onClick)
            .padding(start = 12.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(a.icon, null, Modifier.size(20.dp), tint = when { a.danger -> Studio.HOT; a.active -> lamp; else -> Studio.QUIET })
        Column(Modifier.weight(1f)) {
            Text(a.label, style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (a.value != null) Text(
                a.value, style = MaterialTheme.typography.bodySmall, color = if (a.active) Studio.INK else Studio.QUIET, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (a.value == null && a.active) Icon(AurixIcons.Check, null, Modifier.size(18.dp), tint = lamp)
    }
}
