package com.aurix.studio.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.aurix.studio.R
import com.aurix.studio.data.lang.SuggestLanguage
import com.aurix.studio.data.model.MoodItem
import com.aurix.studio.tr
import com.aurix.studio.ui.theme.GlassSurface
import com.aurix.studio.ui.theme.LocalUi
import com.aurix.studio.ui.theme.PrismIcons
import com.aurix.studio.ui.theme.Studio
import com.aurix.studio.ui.theme.lit
import kotlin.math.abs
import kotlinx.coroutines.launch

/** Search's four keys, one for each language the app suggests music in, named as its readers write it. A tap searches for its songs. */
@Composable
internal fun LanguageKeys(onPick: (SuggestLanguage) -> Unit, modifier: Modifier = Modifier) {
    // With large text four don't fit beside each other: two rows of two.
    val columns = if (LocalDensity.current.fontScale > 1.3f) 2 else 4
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SuggestLanguage.entries.chunked(columns).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { l ->
                    GlassSurface(Modifier.weight(1f).fillMaxHeight(), shape = LocalUi.current.tile, elevation = 0.dp, inPage = true) {
                        Column(
                            Modifier.fillMaxWidth().fillMaxHeight().heightIn(min = 68.dp).clickable(role = Role.Button) { onPick(l) }.testTag("language:" + l.name)
                                .padding(horizontal = 4.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                        ) {
                            Text(l.own, style = MaterialTheme.typography.titleMedium, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
                            Text(l.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
                        }
                    }
                }
            }
        }
    }
}

/** How much of the dial one mood takes: the next ones show at its sides. */
private const val STATION = 0.46f

/** Marks between two moods on the dial. */
private const val TICKS = 14

/**
 * The moods as stations on a radio's dial: swiped, or stepped through with the keys, the one under the needle is opened
 * with the lit key. With no [moods] yet it's the same size, switched off, so the page doesn't jump when they come.
 */
@Composable
internal fun MoodTuner(moods: List<MoodItem>, onMood: (MoodItem) -> Unit, modifier: Modifier = Modifier) = androidx.compose.runtime.key(moods.isEmpty()) {
    // Equipment, as the DJ console is: left to right in every language, and dark on light pages too.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        val ui = LocalUi.current
        val lamp = Studio.lamp(MaterialTheme.colorScheme.primary)
        val needle = Studio.secondLamp(MaterialTheme.colorScheme.primary)
        // Opens on the second one, so that both sides of the needle have a station.
        val dial = rememberPagerState(initialPage = if (moods.size > 2) 1 else 0) { moods.size }
        val scope = rememberCoroutineScope()
        fun tune(to: Int) {
            if (moods.isEmpty()) return
            val page = to.mod(moods.size)
            scope.launch { if (ui.reduceMotion || abs(page - dial.currentPage) > 1) dial.scrollToPage(page) else dial.animateScrollToPage(page) }
        }
        Column(
            modifier.widthIn(max = 560.dp).fillMaxWidth().clip(ui.card).background(Studio.PANEL).padding(vertical = 12.dp).testTag("moodTuner"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(tr(R.string.tune_to_a_mood), style = MaterialTheme.typography.labelMedium, color = Studio.QUIET)
            val style = MaterialTheme.typography.titleLarge
            // Two lines' height always: a long name wraps without the panel changing size as it's tuned.
            val room = with(LocalDensity.current) { (if (style.lineHeight.isSp) style.lineHeight else style.fontSize * 1.3f).toDp() * 2 }
            BoxWithConstraints(Modifier.fillMaxWidth().height(room)) {
                val station = maxWidth * STATION
                if (moods.isNotEmpty()) HorizontalPager(
                    dial, pageSize = PageSize.Fixed(station), contentPadding = PaddingValues(horizontal = (maxWidth - station) / 2),
                    beyondViewportPageCount = 1, key = { moods[it].let { m -> m.id + "|" + m.params + "|" + it } },
                ) { page ->
                    val here = page == dial.currentPage
                    Box(
                        Modifier.fillMaxWidth().height(room).clickable(onClickLabel = moods[page].title) { if (here) onMood(moods[page]) else tune(page) }
                            .padding(horizontal = 6.dp)
                            .graphicsLayer {
                                val away = abs(page - dial.currentPage - dial.currentPageOffsetFraction).coerceIn(0f, 1f)
                                alpha = 1f - 0.5f * away; scaleX = 1f - 0.14f * away; scaleY = scaleX
                            },
                        contentAlignment = Alignment.Center,
                    ) { Text(moods[page].title, style = style, color = Studio.INK, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                }
            }
            Canvas(Modifier.fillMaxWidth().height(30.dp).clearAndSetSemantics { }) {
                val step = size.width * STATION / TICKS
                val at = if (moods.isEmpty()) 0f else dial.currentPage + dial.currentPageOffsetFraction
                val middle = size.width / 2
                // The marks move with the dial; the needle stays.
                val first = kotlin.math.floor((at * TICKS * step - middle) / step).toInt()
                for (i in first..first + (size.width / step).toInt() + 2) {
                    val x = middle + i * step - at * TICKS * step
                    val long = i.mod(TICKS) == 0
                    drawLine(
                        if (long) Studio.QUIET else Studio.KEY_LIT, Offset(x, if (long) 4.dp.toPx() else 10.dp.toPx()),
                        Offset(x, 20.dp.toPx()), 1.5.dp.toPx(), StrokeCap.Round,
                    )
                }
                drawLine(if (moods.isEmpty()) Studio.LED_OFF else needle, Offset(middle, 2.dp.toPx()), Offset(middle, size.height - 2.dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
            }
            Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TunerKey(PrismIcons.Previous, tr(R.string.widget_previous), moods.size > 1, Modifier.width(60.dp)) { tune(dial.currentPage - 1) }
                val mood = moods.getOrNull(dial.currentPage)
                val name = mood?.title.orEmpty()
                val on = mood != null
                Box(
                    Modifier.weight(1f).heightIn(min = 52.dp).clip(ui.tile).background(if (on) lamp else Studio.KEY)
                        .clickable(enabled = on, role = Role.Button) { mood?.let(onMood) }.testTag("moodTunerOpen")
                        .semantics { contentDescription = name }.padding(horizontal = 10.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(tr(R.string.open), style = MaterialTheme.typography.titleMedium, color = if (on) Studio.inkOn(lamp) else Studio.QUIET) }
                TunerKey(PrismIcons.Next, tr(R.string.widget_next), moods.size > 1, Modifier.width(60.dp)) { tune(dial.currentPage + 1) }
            }
        }
    }
}

@Composable
private fun TunerKey(icon: ImageVector, name: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) = Box(
    modifier.alpha(if (enabled) 1f else 0.45f).height(52.dp).clip(LocalUi.current.tile).background(Studio.KEY).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    contentAlignment = Alignment.Center,
) { Icon(icon, name, Modifier.size(24.dp), tint = Studio.INK) }

/** A genre on Search: a record's spine on the shelf, in its color. */
@Composable
internal fun GenreSpine(mood: MoodItem, modifier: Modifier = Modifier, onClick: () -> Unit) {
    GlassSurface(modifier, shape = LocalUi.current.key, elevation = 0.dp, inPage = true) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(9.dp).fillMaxHeight().background(Studio.sleeve(Color(mood.color or 0xFF000000).lit())))
            Text(
                mood.title, Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp), style = MaterialTheme.typography.titleSmall,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
