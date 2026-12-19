package com.aurix.studio.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aurix.studio.R
import com.aurix.studio.playback.DjFlow
import com.aurix.studio.playback.DjStatus
import com.aurix.studio.tr
import com.aurix.studio.trp
import com.aurix.studio.ui.components.PrismOutlinedButton
import com.aurix.studio.ui.components.PrismSwitch
import com.aurix.studio.ui.theme.LocalContainer

/** Dedicated, discoverable control room for the queue-aware AI DJ engine. */
@Composable
fun AiDjScreen(bottomPadding: Dp) {
    val c = LocalContainer.current
    val enabled by c.dj.on.collectAsState()
    val progress by c.dj.progress.collectAsState()
    val queue by c.player.queue.collectAsState()
    val current by c.player.currentSong.collectAsState()
    val settings by c.settings.flow.collectAsState()
    val (status, offerMobileData) = DjStatus.of(progress)
    val tracks = queue.map { it.song }
    val canEnable = tracks.size >= 2

    LazyColumn(
        modifier = Modifier.fillMaxWidth().testTag("aiDjScreen"),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, top = 24.dp, bottom = bottomPadding + 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(tr(R.string.dj_screen_title), style = MaterialTheme.typography.headlineLarge)
                Text(tr(R.string.dj_screen_subtitle), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Card {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(if (enabled) tr(R.string.dj_screen_enabled) else tr(R.string.dj_screen_disabled), style = MaterialTheme.typography.titleLarge)
                            Text(
                                if (enabled) tr(R.string.dj_screen_enabled_hint)
                                else if (canEnable) tr(R.string.dj_screen_disabled_hint)
                                else tr(R.string.dj_screen_need_more),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        PrismSwitch(
                            checked = enabled,
                            onCheckedChange = c.player::setDjMode,
                            enabled = enabled || canEnable,
                            modifier = Modifier.testTag("aiDjToggle"),
                        )
                    }
                    Text(status, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("aiDjStatus"))
                    if (offerMobileData) {
                        PrismOutlinedButton(onClick = { c.dj.rescan(allowData = true) }) { Text(tr(R.string.dj_screen_allow_mobile)) }
                    }
                    if (enabled) {
                        PrismOutlinedButton(onClick = { c.dj.rescan() }) { Text(tr(R.string.dj_screen_rescan)) }
                    }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr(R.string.dj_screen_set_energy), style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DjFlow.entries.forEach { flow ->
                        FilterChip(
                            selected = settings.djFlow == flow,
                            onClick = { c.settings.setDjFlow(flow) },
                            label = { Text(flow.label) },
                        )
                    }
                }
                Text(tr(R.string.dj_screen_energy_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(tr(R.string.dj_screen_now_playing), style = MaterialTheme.typography.titleMedium)
                Text(current?.title ?: tr(R.string.nothing_playing_yet), style = MaterialTheme.typography.bodyMedium)
                current?.artistText?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item { Text(tr(R.string.dj_screen_upcoming, tracks.size), style = MaterialTheme.typography.titleMedium) }
        if (tracks.isEmpty()) {
            item {
                Text(
                    tr(R.string.dj_screen_empty_queue),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(tracks, key = { it.id }) { song ->
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(song.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                        Text(song.artistText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }
    }
}
