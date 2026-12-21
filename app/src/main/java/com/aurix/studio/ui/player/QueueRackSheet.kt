package com.aurix.studio.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aurix.studio.R
import com.aurix.studio.data.model.formatDuration
import com.aurix.studio.playback.RackRow
import com.aurix.studio.tr
import com.aurix.studio.ui.components.Artwork
import com.aurix.studio.ui.components.AurixSheet
import com.aurix.studio.ui.theme.LocalContainer
import com.aurix.studio.ui.theme.LocalUi
import com.aurix.studio.ui.theme.AurixIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** The Queue Rack: the queues moved on from; a tap goes back to one where it was left. */
@Composable
fun QueueRackSheet(onDismiss: () -> Unit) {
    val c = LocalContainer.current
    val rows by c.queueRack.rows.collectAsState()
    AurixSheet(onDismiss) { close ->
        QueueRackContent(rows, onPlay = { id -> c.scope.launch(Dispatchers.Main) { c.player.playFromRack(id) }; close {} }, onRemove = { c.queueRack.remove(it) })
    }
}

@Composable
internal fun QueueRackContent(rows: List<RackRow>, onPlay: (Long) -> Unit, onRemove: (Long) -> Unit) {
    val faint = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(tr(R.string.queue_rack), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        Text(tr(if (rows.isEmpty()) R.string.queue_rack_empty else R.string.queue_rack_info), style = MaterialTheme.typography.bodyMedium, color = faint)
        LazyColumn(Modifier.weight(1f, fill = false)) {
            items(rows, key = { it.id }) { r ->
                Row(
                    Modifier.fillMaxWidth().clip(LocalUi.current.key).clickable(role = Role.Button) { onPlay(r.id) }.testTag("rack-${r.id}").padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    r.playing?.let { Artwork(LocalContainer.current.covers.art(it), Modifier.size(52.dp), shape = LocalUi.current.songArt) }
                    Column(Modifier.weight(1f)) {
                        Text(r.title.ifBlank { tr(R.string.queue) }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(r.song, style = MaterialTheme.typography.bodySmall, color = faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(tr(R.string.queue_rack_place, r.index + 1, r.count, formatDuration((r.positionMs / 1000).toInt())), style = MaterialTheme.typography.labelMedium, color = faint)
                    }
                    IconButton({ onRemove(r.id) }, Modifier.testTag("rackRemove-${r.id}")) { Icon(AurixIcons.Close, tr(R.string.remove), tint = faint) }
                }
            }
        }
    }
}
