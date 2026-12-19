package com.aurix.studio.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aurix.studio.R
import com.aurix.studio.tr
import com.aurix.studio.playback.DjFlow
import com.aurix.studio.playback.DjStatus
import com.aurix.studio.ui.components.Artwork
import com.aurix.studio.ui.components.PrismButton
import com.aurix.studio.ui.components.PrismOutlinedButton
import com.aurix.studio.ui.components.PrismTextButton
import com.aurix.studio.ui.components.PrismSwitch
import com.aurix.studio.ui.components.SectionHeader
import com.aurix.studio.ui.theme.LocalContainer
import com.aurix.studio.ui.theme.PrismIcons

@Composable
fun DjScreen(bottomPadding: androidx.compose.ui.unit.Dp) {
    val c = LocalContainer.current
    val player = c.player
    val settings by c.settings.flow.collectAsState()
    val enabled by c.dj.on.collectAsState()
    val progress by c.dj.progress.collectAsState()
    val queue by player.queue.collectAsState()
    val current by player.currentSong.collectAsState()
    val playing by player.isPlaying.collectAsState()
    val upNext by player.upNext.collectAsState()
    val hasQueue = queue.size >= 2
    // Snapshot delegated Compose state once so Kotlin can smart-cast it safely.
    val currentProgress = progress
    val status = DjStatus.of(currentProgress)

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = bottomPadding + 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(PrismIcons.Turntable, null, Modifier.size(34.dp), tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(tr(R.string.dj_screen_title), style = MaterialTheme.typography.headlineMedium)
                Text(tr(R.string.dj_screen_subtitle), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr(R.string.dj_screen_engine), style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (enabled) tr(R.string.dj_screen_active) else tr(R.string.dj_screen_inactive),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    PrismSwitch(
                        checked = enabled,
                        onCheckedChange = { player.setDjMode(it) },
                        enabled = hasQueue || enabled,
                    )
                }
                Text(
                    if (hasQueue) tr(R.string.dj_screen_queue_ready, queue.size)
                    else tr(R.string.dj_screen_need_queue),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (enabled) {
                    Text(status.first, style = MaterialTheme.typography.bodyMedium)
                    if (currentProgress != null && currentProgress.all > 0) {
                        androidx.compose.material3.LinearProgressIndicator(
                            progress = { (currentProgress.looked.toFloat() / currentProgress.all).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            tr(R.string.dj_screen_analysis_counts, currentProgress.keyed, currentProgress.all),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (upNext.size >= 2) {
                        PrismOutlinedButton(onClick = { c.dj.newSet() }) {
                            Icon(PrismIcons.Shuffle, null, Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(tr(R.string.dj_screen_new_set))
                        }
                    }
                    if (status.second) {
                        PrismTextButton(onClick = { c.dj.rescan(allowData = true) }) {
                            Icon(PrismIcons.Refresh, null, Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(tr(R.string.dj_screen_use_mobile_data))
                        }
                    } else {
                        PrismTextButton(onClick = { c.dj.rescan() }) {
                            Icon(PrismIcons.Refresh, null, Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(tr(R.string.dj_screen_rescan))
                        }
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHeader(tr(R.string.dj_screen_energy_curve), strapline = tr(R.string.dj_screen_energy_info))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DjFlow.entries.forEach { flow ->
                    val selected = settings.djFlow == flow
                    if (selected) {
                        PrismButton(onClick = {}, modifier = Modifier.weight(1f), enabled = false) { Text(flow.label) }
                    } else {
                        PrismOutlinedButton(
                            onClick = { c.settings.setDjFlow(flow) },
                            modifier = Modifier.weight(1f),
                        ) { Text(flow.label) }
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHeader(tr(R.string.dj_screen_now_playing))
            if (current != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Artwork(current?.thumbnail, Modifier.size(72.dp))
                    Column(Modifier.weight(1f)) {
                        Text(current!!.title, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                        Text(current!!.artists.joinToString { it.name }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    PrismOutlinedButton(onClick = { player.previous() }) { Icon(PrismIcons.Previous, null); Text(tr(R.string.widget_previous)) }
                    PrismButton(onClick = { player.togglePlay() }) {
                        Icon(if (playing) PrismIcons.Pause else PrismIcons.Play, null)
                        Text(if (playing) tr(R.string.widget_pause) else tr(R.string.widget_play))
                    }
                    PrismOutlinedButton(onClick = { player.next() }) { Icon(PrismIcons.Next, null); Text(tr(R.string.widget_next)) }
                }
            } else {
                Text(tr(R.string.dj_screen_nothing_playing), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHeader(tr(R.string.dj_screen_up_next))
            val nextSongs = upNext.take(5).mapNotNull { index -> queue.getOrNull(index)?.song }
            if (nextSongs.isEmpty()) {
                Text(tr(R.string.dj_screen_no_up_next), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else nextSongs.forEachIndexed { index, song ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text((index + 1).toString(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Artwork(song.thumbnail, Modifier.size(48.dp))
                    Column(Modifier.weight(1f)) {
                        Text(song.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                        Text(song.artists.joinToString { it.name }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }

        Text(
            tr(R.string.dj_screen_footer),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}